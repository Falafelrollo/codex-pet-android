"""Local-only status adapter; never reads chat transcripts or prompt text."""
import hashlib, hmac, json, os, re, secrets, sys, tempfile, time, threading
from pathlib import Path
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ROOT = Path(os.environ.get("LOCALAPPDATA", str(Path.home()))) / "RookCompanion" / "status"
EVENTS = {"UserPromptSubmit":"working", "PreToolUse":"working", "PostToolUse":"working",
          "PermissionRequest":"waiting", "Stop":"ready", "Interrupt":"interrupted", "SessionEnd":"idle",
          "PreModelRequest":"working", "PostModelRequest":"working", "PreCompact":"working", "PostCompact":"working"}
MAX_AGE = {"working":7200, "waiting":3600, "ready":60, "interrupted":60, "idle":0}
RANK = {"waiting":4, "working":3, "interrupted":2, "ready":1}
DOT_ACTIVITY = {"Using browser","Using computer","Using tools","Thinking","Searching the web","Working"}
NATIVE_ACTIVITY = {"Thinking","Researching","Using terminal","Editing files","Coordinating subagents","Compacting context"}
DOT_LEASE_SECONDS = 10
DOT_REFRESH_SECONDS = 15
REACTIONS = {"update","finished","celebrate"}
REACTION_TTL = 120

def clean_detail(value):
    # Only the optional visible activity caption, never a path, URL, email or apparent token.
    if not isinstance(value,str): return ""
    value=" ".join(value.split())
    if not value or len(value)>80 or any(ord(c)<32 or ord(c)==127 for c in value): return ""
    if "://" in value or "@" in value or "/" in value or chr(92) in value or re.search(r"[A-Za-z0-9_-]{32,}",value): return ""
    if value.lower() in {"working","idle","waiting","ready","interrupted"}: return ""
    return value

def atomic(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, temp = tempfile.mkstemp(dir=path.parent, prefix=".tmp-")
    try:
        with os.fdopen(fd,"w",encoding="utf-8") as f: json.dump(value,f)
        # A Windows reader may briefly deny delete/replace sharing. This
        # bounded retry protects fixed request files and hook writes too.
        for attempt in range(4):
            try:os.replace(temp,path);break
            except PermissionError:
                if attempt==3:raise
                time.sleep(0.03)
    finally:
        if os.path.exists(temp): os.unlink(temp)

def hook_activity(data):
    event=data.get("hook_event_name")
    if event=="PreModelRequest": return "Thinking"
    if event=="PreCompact": return "Compacting context"
    if event!="PreToolUse": return ""
    tool=data.get("tool_name")
    # Only known tool identifiers, never arguments or tool output.
    if not isinstance(tool,str):return ""
    if tool in {"Bash","exec_command"}:return "Using terminal"
    if tool in {"apply_patch","Edit","Write"}:return "Editing files"
    if tool in {"WebSearch","web_search","mcp__codex_apps__chat_search_web_run"}:return "Researching"
    if tool.startswith(("mcp__browser__","mcp__chrome__","mcp__edge__","mcp__cua_repl__")):return "Researching"
    if tool in {"Agent","spawn_agent"}:return "Coordinating subagents"
    return ""

def active_subagents(root, sid, now):
    for p in (root/"subagents").glob(sid+"-*.json"):
        if not re.fullmatch(r"[a-f0-9]{64}-[a-f0-9]{64}\.json",p.name):continue
        try:
            if p.stat().st_size>128:continue
            age=now-float(json.loads(p.read_text(encoding="utf-8"))["time"])
            if 0<=age<=MAX_AGE["working"]:return True
        except (OSError,ValueError,TypeError,KeyError):pass
    return False

def record(data, root=ROOT, now=None):
    if not isinstance(data,dict): return
    session=data.get("session_id")
    event=data.get("hook_event_name")
    if not isinstance(session,str) or not session or len(session)>1024 or not isinstance(event,str): return
    now=time.time() if now is None else now
    sid=hashlib.sha256(session.encode()).hexdigest()
    path=root/"events"/(sid+".json")
    agent=data.get("agent_id")
    marker=(root/"subagents"/(sid+"-"+hashlib.sha256(agent.encode()).hexdigest()+".json")) if isinstance(agent,str) and 0<len(agent)<=1024 else None
    if event in {"SubagentStart","SubagentStop"}:
        if marker is None:return
        if event=="SubagentStop":marker.unlink(missing_ok=True);return
        atomic(marker,{"time":now})
        # The parent is already active. Never overwrite its waiting/terminal state.
        if not path.exists():atomic(path,{"state":"working","time":now})
        return
    state=EVENTS.get(event)
    if state is None:return
    # Model requests from a registered child must not change the parent's phase.
    if event in {"PreModelRequest","PostModelRequest"} and marker is not None and marker.exists():return
    if event in {"Stop","Interrupt","SessionEnd"}:
        for p in (root/"subagents").glob(sid+"-*.json"):
            if re.fullmatch(r"[a-f0-9]{64}-[a-f0-9]{64}\.json",p.name):p.unlink(missing_ok=True)
    if state=="idle":path.unlink(missing_ok=True);return
    value={"state":state,"time":now}
    activity=hook_activity(data)
    if activity:value["activity"]=activity
    atomic(path,value)

def dot_refresh(state,root=ROOT,now=None):
    """Short-lived explicit Dot status snapshot; local CLI only, never a native hook."""
    if state not in {"idle","working","waiting"}: raise ValueError("Invalid Dot refresh state")
    atomic(root/"dot-refresh.json",{"state":state,"time":time.time() if now is None else now})

def read_dot_refresh(root,now):
    try:
        p=root/"dot-refresh.json"
        if p.stat().st_size>256:return None
        d=json.loads(p.read_text(encoding="utf-8"))
        state=d["state"];observed=float(d["time"])
        if state in {"idle","working","waiting"} and 0<=now-observed<=DOT_REFRESH_SECONDS:return state,observed
    except (OSError,ValueError,TypeError,KeyError):pass
    return None

def dot_event(reaction,root=ROOT,now=None):
    """Fixed local notification reaction; never accepts arbitrary text or commands."""
    if reaction not in REACTIONS:raise ValueError("Invalid Dot reaction")
    atomic(root/"dot-event.json",{"reaction":reaction,"id":secrets.token_urlsafe(16),"time":time.time() if now is None else now})

def with_reaction(result,root,now):
    if result["state"]=="waiting":return result
    try:
        p=root/"dot-event.json"
        if p.stat().st_size>256:return result
        d=json.loads(p.read_text(encoding="utf-8"));reaction=d["reaction"];rid=d["id"]
        age=now-float(d["time"])
        if isinstance(reaction,str) and reaction in REACTIONS and isinstance(rid,str) and re.fullmatch(r"[A-Za-z0-9_-]{22}",rid) and 0<=age<=REACTION_TTL:
            result={**result,"reaction":reaction,"reaction_id":rid}
    except (OSError,ValueError,TypeError,KeyError):pass
    return result

def status(root=ROOT, now=None):
    now=time.time() if now is None else now
    best="idle"; best_time=0; activity=None; detail=""
    for p in (root/"events").glob("*.json"):
        if not re.fullmatch(r"[a-f0-9]{64}\.json", p.name): continue
        try:
            if p.stat().st_size>256: continue
            d=json.loads(p.read_text(encoding="utf-8"))
            state=d["state"]; age=now-float(d["time"])
            if state not in RANK or age<0 or age>MAX_AGE[state]: continue
            if (RANK[state],float(d["time"]))>(RANK.get(best,0),best_time):
                best,best_time=state,float(d["time"])
                label=d.get("activity")
                activity=label if state=="working" and isinstance(label,str) and label in NATIVE_ACTIVITY else None
                if state=="working" and active_subagents(root,p.stem,now) and activity!="Compacting context":
                    activity="Coordinating subagents"
        except (OSError,ValueError,TypeError,KeyError): pass
    # A deliberate short manual refresh supersedes the inferred Dot watcher only.
    # Independent native Codex events remain authoritative even when the Dot is idle.
    refresh=read_dot_refresh(root,now)
    if refresh is not None:
        state,observed=refresh
        if state in RANK and (RANK[state],observed)>(RANK.get(best,0),best_time):
            best,best_time,activity=state,observed,None
        result={"v":1,"state":best}
        if activity is not None:result["activity"]=activity
        return with_reaction(result,root,now)
    # Separate short-lived records from the optional, read-only desktop watcher.
    # Unknown or stale activity is ignored; the native waiting hook retains priority.
    specific_native = best=="working" and activity in NATIVE_ACTIVITY
    for p in (root/"dot-events").glob("*.json"):
        if not re.fullmatch(r"[a-f0-9]{64}\.json", p.name): continue
        try:
            if p.stat().st_size>512: continue
            d=json.loads(p.read_text(encoding="utf-8-sig"))
            label=d["activity"]; observed=float(d["time"]); age=now-observed
            if label not in DOT_ACTIVITY or not 0<=age<=DOT_LEASE_SECONDS: continue
            # Specific native work wins over inferred UI activity; waiting keeps highest rank.
            if specific_native:continue
            if (RANK["working"],observed)>(RANK.get(best,0),best_time):
                best,best_time,activity="working",observed,label
                detail=clean_detail(d.get("detail"))
        except (OSError,ValueError,TypeError,KeyError): pass
    result={"v":1,"state":best}
    if activity is not None: result["activity"]=activity
    if activity is not None and detail: result["detail"]=detail
    return with_reaction(result,root,now)

def token(root=ROOT):
    root.mkdir(parents=True,exist_ok=True)
    p=root/"token.json"
    if not p.exists(): atomic(p,{"token":secrets.token_urlsafe(32)})
    value=json.loads(p.read_text(encoding="utf-8"))["token"]
    if not re.fullmatch(r"[A-Za-z0-9_-]{43}",value): raise ValueError("Invalid pairing token")
    return value

PING_ID = re.compile(r"[A-Za-z0-9_-]{22}\Z")
PING_RESULTS = {"processing","sent","needs_chat","draft_present","pc_in_use","not_supported","unconfirmed","expired","failed"}
PING_TTL = 20
PING_COOLDOWN = 45

class PingQueue:
    """One bounded, rate-limited fixed intent. No user-supplied prompt or command."""
    def __init__(self,root):
        self.root=root
        self.request_file=root/"ping-request.json"
        self.result_file=root/"ping-result.json"
        self.lock=threading.Lock()
    def read(self,p):
        try:
            if p.stat().st_size>256:return {}
            d=json.loads(p.read_text(encoding="utf-8-sig"))
            return d if isinstance(d,dict) else {}
        except (OSError,ValueError,TypeError):return {}
    def submit(self,now=None):
        now=time.time() if now is None else now
        with self.lock:
            old=self.read(self.request_file)
            try:
                if 0<=now-float(old["time"])<PING_COOLDOWN:return 429,{"v":1,"state":"cooldown"}
            except (KeyError,ValueError,TypeError):pass
            pid=secrets.token_urlsafe(16)
            atomic(self.request_file,{"id":pid,"time":now})
            return 202,{"v":1,"state":"queued","id":pid}
    def get(self,pid,now=None):
        now=time.time() if now is None else now
        if not PING_ID.fullmatch(pid):return 404,{"v":1,"state":"not_found"}
        req=self.read(self.request_file)
        if req.get("id")!=pid:return 404,{"v":1,"state":"not_found"}
        try:age=now-float(req["time"])
        except (KeyError,ValueError,TypeError):return 404,{"v":1,"state":"not_found"}
        if age<0 or age>120:return 410,{"v":1,"state":"expired"}
        result=self.read(self.result_file)
        state=result.get("state") if result.get("id")==pid else None
        if state not in PING_RESULTS:state="queued" if age<=PING_TTL else "expired"
        elif state=="processing" and age>PING_TTL:state="unconfirmed"
        return 200,{"v":1,"state":state,"id":pid}

# Single-tap resync is a bounded request to sample the existing read-only
# watcher, never a request to fabricate status or restart a process.
RESYNC_TTL=8
RESYNC_COOLDOWN=3
RESYNC_RESULTS={"sampled","no_activity","target_missing","ambiguous","header_unrecognized","uia_error","sample_error"}
class ResyncQueue:
    def __init__(self,root):
        self.request_file=root/"resync-request.json"
        self.result_file=root/"resync-result.json"
        self.lock=threading.Lock()
    def read(self,p):
        try:
            if p.stat().st_size>256:return {}
            d=json.loads(p.read_text(encoding="utf-8-sig"))
            return d if isinstance(d,dict) else {}
        except (OSError,ValueError,TypeError):return {}
    def submit(self,now=None):
        now=time.time() if now is None else now
        with self.lock:
            request=self.read(self.request_file);result=self.read(self.result_file)
            old=request.get("id")
            try:
                age=now-float(request["time"])
                completed=result.get("id")==old and isinstance(result.get("state"),str) and result.get("state") in RESYNC_RESULTS
                if isinstance(old,str) and PING_ID.fullmatch(old) and 0<=age<=RESYNC_TTL and (age<RESYNC_COOLDOWN or not completed):
                    # Coalesce rapid presses and all requests already awaiting a sample.
                    return 202,{"v":1,"state":"queued","id":old}
            except (KeyError,ValueError,TypeError):pass
            pid=secrets.token_urlsafe(16)
            atomic(self.request_file,{"id":pid,"time":now})
            return 202,{"v":1,"state":"queued","id":pid}
    def get(self,pid,now=None):
        now=time.time() if now is None else now
        if not PING_ID.fullmatch(pid):return 404,{"v":1,"state":"not_found"}
        req=self.read(self.request_file)
        if req.get("id")!=pid:return 404,{"v":1,"state":"not_found"}
        try:age=now-float(req["time"])
        except (KeyError,ValueError,TypeError):return 404,{"v":1,"state":"not_found"}
        if not 0<=age<=30:return 410,{"v":1,"state":"expired"}
        result=self.read(self.result_file)
        state=result.get("state") if result.get("id")==pid else None
        if not isinstance(state,str) or state not in RESYNC_RESULTS:state="queued" if age<=RESYNC_TTL else "unavailable"
        return 200,{"v":1,"state":state,"id":pid}

PC_UPDATE_STATES = {"processing","available","up_to_date","installed","failed","busy","unavailable","expired","unconfirmed"}
PC_UPDATE_TTL = {"check":45,"install":120}
PC_UPDATE_HASH = re.compile(r"[a-f0-9]{64}\Z")

class PcUpdateQueue:
    """Fixed signed-channel requests consumed by the separately running tray manager."""
    def __init__(self,root):
        self.root=root;self.request_file=root/"pc-update-request.json";self.result_file=root/"pc-update-result.json";self.lock=threading.Lock()
    def read(self,p):
        try:
            if p.stat().st_size>1024:return {}
            d=json.loads(p.read_text(encoding="utf-8-sig"))
            return d if isinstance(d,dict) else {}
        except (OSError,ValueError,TypeError):return {}
    def manager_alive(self,now):
        marker=self.read(self.root/"pc-update-manager.json")
        try:return marker.get("v")==1 and 0<=now-float(marker["time"])<=20
        except (KeyError,ValueError,TypeError):return False
    def submit(self,kind,confirmed=None,now=None):
        now=time.time() if now is None else now
        with self.lock:
            old=self.read(self.request_file);result=self.read(self.result_file)
            try:
                age=now-float(old["time"])
                if 0<=age<=PC_UPDATE_TTL[old["kind"]] and (old.get("id")!=result.get("id") or result.get("state")=="processing"):
                    return 429,{"v":1,"state":"busy"}
            except (KeyError,ValueError,TypeError):pass
            if not self.manager_alive(now):return 503,{"v":1,"state":"manager_offline"}
            request={"id":secrets.token_urlsafe(16),"kind":kind,"time":now}
            if kind=="install":
                if confirmed is None:return 400,{"v":1,"state":"invalid"}
                check_id,version,digest=confirmed
                try:
                    valid=(old.get("id")==check_id and old.get("kind")=="check" and result.get("id")==check_id and
                           result.get("state")=="available" and 0<=now-float(result["time"])<=300 and
                           type(result.get("version")) is int and result["version"]==version and result.get("manifestSha256")==digest)
                except (KeyError,ValueError,TypeError):valid=False
                if not valid:return 409,{"v":1,"state":"unconfirmed"}
                request.update({"version":version,"manifestSha256":digest})
            elif kind!="check":return 400,{"v":1,"state":"invalid"}
            atomic(self.request_file,request)
            return 202,{"v":1,"state":"queued","id":request["id"]}
    def get(self,pid,now=None):
        now=time.time() if now is None else now
        if not PING_ID.fullmatch(pid):return 404,{"v":1,"state":"not_found"}
        req=self.read(self.request_file)
        if req.get("id")!=pid:return 404,{"v":1,"state":"not_found"}
        try:age=now-float(req["time"]);ttl=PC_UPDATE_TTL[req["kind"]]
        except (KeyError,ValueError,TypeError):return 404,{"v":1,"state":"not_found"}
        if age<0 or age>300:return 410,{"v":1,"state":"expired"}
        result=self.read(self.result_file)
        state=result.get("state") if result.get("id")==pid else None
        if state not in PC_UPDATE_STATES:state="queued" if age<=ttl else "expired"
        elif state=="processing" and age>ttl+30:state="unconfirmed"
        out={"v":1,"state":state,"id":pid}
        if state=="available":
            version=result.get("version");digest=result.get("manifestSha256")
            if type(version) is not int or not 1<=version<=1000000 or not isinstance(digest,str) or not PC_UPDATE_HASH.fullmatch(digest):
                out["state"]="unconfirmed"
            else:out.update({"version":version,"manifestSha256":digest})
        elif state in {"up_to_date","installed"}:
            version=result.get("version")
            if type(version) is int and 0<=version<=1000000:out["version"]=version
        return 200,out

def make_server(root=ROOT, port=8782, enable_ping=False,enable_updates=False):
    key=token(root);pings=PingQueue(root);updates=PcUpdateQueue(root);resync=ResyncQueue(root)
    class Handler(BaseHTTPRequestHandler):
        def log_message(self,*args): pass
        def authorized(self):
            supplied=self.headers.get("Authorization","")
            return hmac.compare_digest(supplied.encode(),("Bearer "+key).encode())
        def send_json(self,code,value):
            body=json.dumps(value,separators=(",",":")).encode()
            self.send_response(code);self.send_header("Content-Type","application/json")
            self.send_header("Cache-Control","no-store");self.send_header("Content-Length",str(len(body)));self.end_headers();self.wfile.write(body)
        def do_GET(self):
            if self.path!="/v1/status" and not self.path.startswith("/v1/resync/") and not (enable_ping and self.path.startswith("/v1/ping/")) and not (enable_updates and self.path.startswith("/v1/pc-update/")):
                self.send_error(404);return
            if not self.authorized():self.send_error(401);return
            if self.path=="/v1/status":self.send_json(200,status(root))
            elif self.path.startswith("/v1/resync/"):
                code,value=resync.get(self.path[len("/v1/resync/"):]);self.send_json(code,value)
            elif self.path.startswith("/v1/ping/"):
                code,value=pings.get(self.path[len("/v1/ping/"):]);self.send_json(code,value)
            else:
                code,value=updates.get(self.path[len("/v1/pc-update/"):]);self.send_json(code,value)
        def do_POST(self):
            if self.path=="/v1/resync":kind="resync"
            elif enable_ping and self.path=="/v1/ping":kind="ping"
            elif enable_updates and self.path=="/v1/pc-update/check":kind="check"
            elif enable_updates and self.path.startswith("/v1/pc-update/install/"):kind="install"
            else:self.send_error(404);return
            if not self.authorized():self.send_error(401);return
            # Empty requests. Installation is bound to the exact signed manifest
            # returned by a preceding check, not an arbitrary URL or command.
            if self.headers.get("Transfer-Encoding") or self.headers.get("Content-Length","0")!="0":self.send_error(400);return
            if kind=="resync":code,value=resync.submit()
            elif kind=="ping":code,value=pings.submit()
            elif kind=="check":code,value=updates.submit("check")
            else:
                parts=self.path[len("/v1/pc-update/install/"):].split("/")
                if len(parts)!=3 or not PING_ID.fullmatch(parts[0]) or not re.fullmatch(r"[1-9][0-9]{0,6}",parts[1]) or not PC_UPDATE_HASH.fullmatch(parts[2]) or int(parts[1])>1000000:
                    self.send_error(400);return
                code,value=updates.submit("install",(parts[0],int(parts[1]),parts[2]))
            self.send_json(code,value)
    return ThreadingHTTPServer(("127.0.0.1",port),Handler)

def serve(root=ROOT, port=8782, enable_ping=False,enable_updates=False):
    make_server(root,port,enable_ping,enable_updates).serve_forever()

if __name__=="__main__":
    if len(sys.argv)==2 and sys.argv[1]=="hook":
        try:
            raw=sys.stdin.buffer.read(2*1024*1024+1)
            if len(raw)<=2*1024*1024:
                data=json.loads(raw);record(data)
                if isinstance(data,dict) and data.get("hook_event_name") in {"SubagentStop","Stop"}:print("{}")
        except Exception: pass  # Status is advisory: never block Codex.
    elif len(sys.argv)>=2 and sys.argv[1]=="serve" and len(set(sys.argv[2:]))==len(sys.argv[2:]) and set(sys.argv[2:])<={"--enable-ping","--enable-updates"}:
        serve(enable_ping="--enable-ping" in sys.argv[2:],enable_updates="--enable-updates" in sys.argv[2:])
    elif len(sys.argv)==3 and sys.argv[1]=="dot-refresh":
        dot_refresh(sys.argv[2]);print("dot-refresh:",sys.argv[2])
    elif len(sys.argv)==3 and sys.argv[1]=="dot-event":
        dot_event(sys.argv[2]);print("dot-event:",sys.argv[2])
    else: raise SystemExit("Use hook, serve [--enable-ping] [--enable-updates], dot-refresh idle|working|waiting, or dot-event update|finished|celebrate")
