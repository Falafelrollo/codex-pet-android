"""Local-only status adapter; never reads chat transcripts or prompt text."""
import hashlib, hmac, json, os, re, secrets, sys, tempfile, time
from pathlib import Path
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ROOT = Path(os.environ.get("LOCALAPPDATA", str(Path.home()))) / "RookCompanion" / "status"
EVENTS = {"UserPromptSubmit":"working", "PreToolUse":"working", "PostToolUse":"working",
          "PermissionRequest":"waiting", "Stop":"ready", "Interrupt":"interrupted", "SessionEnd":"idle"}
MAX_AGE = {"working":7200, "waiting":3600, "ready":60, "interrupted":60, "idle":0}
RANK = {"waiting":4, "working":3, "interrupted":2, "ready":1}
DOT_ACTIVITY = {"Using browser","Using computer","Using tools","Thinking","Searching the web","Working"}
DOT_LEASE_SECONDS = 10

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
        os.replace(temp,path)
    finally:
        if os.path.exists(temp): os.unlink(temp)

def record(data, root=ROOT, now=None):
    if not isinstance(data,dict): return
    session=data.get("session_id")
    state=EVENTS.get(data.get("hook_event_name"))
    if not isinstance(session,str) or not session or len(session)>1024 or state is None: return
    path=root/"events"/(hashlib.sha256(session.encode()).hexdigest()+".json")
    if state=="idle":
        path.unlink(missing_ok=True)
    else:
        atomic(path,{"state":state,"time":time.time() if now is None else now})

def status(root=ROOT, now=None):
    now=time.time() if now is None else now
    best="idle"; best_time=0
    for p in (root/"events").glob("*.json"):
        if not re.fullmatch(r"[a-f0-9]{64}\.json", p.name): continue
        try:
            if p.stat().st_size>256: continue
            d=json.loads(p.read_text(encoding="utf-8"))
            state=d["state"]; age=now-float(d["time"])
            if state not in RANK or age<0 or age>MAX_AGE[state]: continue
            if (RANK[state],float(d["time"]))>(RANK.get(best,0),best_time):
                best,best_time=state,float(d["time"])
        except (OSError,ValueError,TypeError,KeyError): pass
    activity = None; detail = ""
    # Separate short-lived records from the optional, read-only desktop watcher.
    # Unknown or stale activity is ignored; the native waiting hook retains priority.
    for p in (root/"dot-events").glob("*.json"):
        if not re.fullmatch(r"[a-f0-9]{64}\.json", p.name): continue
        try:
            if p.stat().st_size>512: continue
            d=json.loads(p.read_text(encoding="utf-8-sig"))
            label=d["activity"]; observed=float(d["time"]); age=now-observed
            if label not in DOT_ACTIVITY or not 0<=age<=DOT_LEASE_SECONDS: continue
            if (RANK["working"],observed)>(RANK.get(best,0),best_time):
                best,best_time,activity="working",observed,label
                detail=clean_detail(d.get("detail"))
        except (OSError,ValueError,TypeError,KeyError): pass
    result={"v":1,"state":best}
    if activity is not None: result["activity"]=activity
    if activity is not None and detail: result["detail"]=detail
    return result

def token(root=ROOT):
    root.mkdir(parents=True,exist_ok=True)
    p=root/"token.json"
    if not p.exists(): atomic(p,{"token":secrets.token_urlsafe(32)})
    value=json.loads(p.read_text(encoding="utf-8"))["token"]
    if not re.fullmatch(r"[A-Za-z0-9_-]{43}",value): raise ValueError("Invalid pairing token")
    return value

def serve(root=ROOT, port=8782):
    key=token(root)
    class Handler(BaseHTTPRequestHandler):
        def log_message(self,*args): pass
        def do_GET(self):
            if self.path!="/v1/status":
                self.send_error(404);return
            supplied=self.headers.get("Authorization","")
            if not hmac.compare_digest(supplied.encode(),("Bearer "+key).encode()):
                self.send_error(401);return
            body=json.dumps(status(root),separators=(",",":")).encode()
            self.send_response(200);self.send_header("Content-Type","application/json")
            self.send_header("Cache-Control","no-store");self.send_header("Content-Length",str(len(body)));self.end_headers();self.wfile.write(body)
    ThreadingHTTPServer(("127.0.0.1",port),Handler).serve_forever()

if __name__=="__main__":
    if len(sys.argv)==2 and sys.argv[1]=="hook":
        try:
            raw=sys.stdin.buffer.read(2*1024*1024+1)
            if len(raw)<=2*1024*1024: record(json.loads(raw))
        except Exception: pass  # Status is advisory: never block Codex.
    elif len(sys.argv)==2 and sys.argv[1]=="serve": serve()
    else: raise SystemExit("Use hook or serve")
