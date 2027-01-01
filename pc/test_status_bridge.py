import json,tempfile,unittest,threading,http.client
from pathlib import Path
from status_bridge import record,status,token,PingQueue,PcUpdateQueue,make_server,dot_refresh,dot_event,ResyncQueue,atomic
class StatusTest(unittest.TestCase):
 def test_events(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d)
   def post(s,event,t=100):
    record({"session_id":s,"hook_event_name":event,"prompt":"PRIVATE","transcript_path":"PRIVATE"},root,t)
   self.assertEqual(status(root,100)["state"],"idle")
   post("secret1","UserPromptSubmit"); self.assertEqual(status(root,100)["state"],"working")
   post("secret2","PermissionRequest");self.assertEqual(status(root,100)["state"],"waiting")
   post("secret2","SessionEnd");self.assertEqual(status(root,100)["state"],"working")
   post("secret1","Stop");self.assertEqual(status(root,100)["state"],"ready")
   self.assertEqual(status(root,161)["state"],"idle")
   post("secret1","Interrupt");self.assertEqual(status(root,101)["state"],"interrupted")
   for f in (root/"events").glob("*.json"):
    self.assertNotIn("PRIVATE",f.read_text());self.assertNotIn("secret",f.name)
   self.assertEqual(token(root),token(root))
 def test_extended_activity(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d)
   def post(event,t=100,**fields):
    record({"session_id":"private-parent","hook_event_name":event,"prompt":"PRIVATE","tool_input":{"password":"PRIVATE"},"agent_transcript_path":"PRIVATE",**fields},root,t)
   post("PreModelRequest");self.assertEqual(status(root,100)["activity"],"Thinking")
   post("PostModelRequest",101);self.assertNotIn("activity",status(root,101))
   post("PreToolUse",102,tool_name="Bash");self.assertEqual(status(root,102)["activity"],"Using terminal")
   post("PreToolUse",103,tool_name="apply_patch");self.assertEqual(status(root,103)["activity"],"Editing files")
   post("PreToolUse",104,tool_name="mcp__browser__search");self.assertEqual(status(root,104)["activity"],"Researching")
   post("PostToolUse",105,tool_name="Bash");self.assertNotIn("activity",status(root,105))
   post("PreToolUse",106,tool_name="PRIVATE");self.assertNotIn("activity",status(root,106))
   post("SubagentStart",107,agent_id="private-child");self.assertEqual(status(root,107)["activity"],"Coordinating subagents")
   post("PreModelRequest",108,agent_id="private-child");self.assertEqual(status(root,108)["activity"],"Coordinating subagents")
   post("SubagentStart",109,agent_id="other-child")
   post("SubagentStop",110,agent_id="private-child");self.assertEqual(status(root,110)["activity"],"Coordinating subagents")
   post("PermissionRequest",111);self.assertEqual(status(root,111),{"v":1,"state":"waiting"})
   post("SubagentStop",112,agent_id="other-child");self.assertEqual(status(root,112),{"v":1,"state":"waiting"})
   post("PreCompact",113);self.assertEqual(status(root,113)["activity"],"Compacting context")
   post("PostCompact",114);self.assertNotIn("activity",status(root,114))
   post("PreModelRequest",115);dot_refresh("idle",root,115)
   self.assertEqual(status(root,116)["activity"],"Thinking")
   post("SubagentStart",117,agent_id="private-child");post("Stop",118)
   self.assertEqual(status(root,118),{"v":1,"state":"ready"})
   self.assertFalse(any((root/"subagents").glob("*.json")))
   for f in root.rglob("*.json"):
    self.assertNotIn("PRIVATE",f.read_text());self.assertNotIn("private",f.name)
   post("SessionEnd",119);self.assertEqual(status(root,119),{"v":1,"state":"idle"})
 def test_reaction_and_hook_priority(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d);folder=root/"dot-events";folder.mkdir();p=folder/("a"*64+".json")
   p.write_text(json.dumps({"activity":"Using browser","time":101}))
   record({"session_id":"native","hook_event_name":"PreToolUse","tool_name":"Bash"},root,100)
   self.assertEqual(status(root,102)["activity"],"Using terminal")
   dot_event("update",root,102);first=status(root,103)
   self.assertEqual(first["reaction"],"update");self.assertEqual(status(root,104)["reaction_id"],first["reaction_id"])
   record({"session_id":"native","hook_event_name":"PermissionRequest"},root,105)
   self.assertNotIn("reaction",status(root,106))
   record({"session_id":"native","hook_event_name":"SessionEnd"},root,107)
   self.assertEqual(status(root,108)["reaction"],"update")
   dot_event("celebrate",root,109);self.assertNotEqual(status(root,110)["reaction_id"],first["reaction_id"])
   self.assertNotIn("reaction",status(root,230))
   with self.assertRaises(ValueError):dot_event("arbitrary",root,231)
 def test_dot_activity(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d); folder=root/"dot-events";folder.mkdir(); p=folder/("a"*64+".json")
   p.write_text(json.dumps({"activity":"Using browser","time":100}))
   self.assertEqual(status(root,101),{"v":1,"state":"working","activity":"Using browser"})
   self.assertEqual(status(root,111),{"v":1,"state":"idle"})
   p.write_text(json.dumps({"activity":"Using browser","time":100,"detail":"Verifying status text"}))
   self.assertEqual(status(root,101)["detail"],"Verifying status text")
   p.write_text(json.dumps({"activity":"Using browser","time":100,"detail":"https://private.example"}))
   self.assertNotIn("detail",status(root,101))
   p.write_text(json.dumps({"activity":"Using browser","time":100,"detail":"Read C:/private/file"}))
   self.assertNotIn("detail",status(root,101))
   record({"session_id":"native","hook_event_name":"PermissionRequest"},root,101)
   self.assertEqual(status(root,102),{"v":1,"state":"waiting"})
   record({"session_id":"native","hook_event_name":"SessionEnd"},root,102)
   p.write_text(json.dumps({"activity":"PRIVATE","time":103}))
   self.assertEqual(status(root,104),{"v":1,"state":"idle"})
 def test_dot_refresh(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d); folder=root/"dot-events";folder.mkdir(); p=folder/("a"*64+".json")
   p.write_text(json.dumps({"activity":"Using browser","time":100}))
   dot_refresh("idle",root,101)
   self.assertEqual(status(root,102),{"v":1,"state":"idle"})
   record({"session_id":"native","hook_event_name":"PermissionRequest"},root,101)
   self.assertEqual(status(root,102),{"v":1,"state":"waiting"})
   record({"session_id":"native","hook_event_name":"SessionEnd"},root,102)
   dot_refresh("waiting",root,103)
   self.assertEqual(status(root,104),{"v":1,"state":"waiting"})
   dot_refresh("working",root,105)
   self.assertEqual(status(root,106),{"v":1,"state":"working"})
   p.write_text(json.dumps({"activity":"Using browser","time":121}))
   self.assertEqual(status(root,121),{"v":1,"state":"working","activity":"Using browser"})
   with self.assertRaises(ValueError):dot_refresh("made_up",root,123)
   self.assertEqual(status(root,140),{"v":1,"state":"idle"})
 def test_ping_queue(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d); q=PingQueue(root)
   code,p=q.submit(100);self.assertEqual(code,202);pid=p["id"]
   self.assertEqual(q.get(pid,101)[1]["state"],"queued")
   self.assertEqual(q.submit(105)[0],429);self.assertEqual(q.get("invalid",105)[0],404)
   self.assertEqual(q.get(pid,121)[1]["state"],"expired")
   q.result_file.write_text(json.dumps({"id":pid,"state":"sent"}))
   self.assertEqual(q.get(pid,122)[1]["state"],"sent")
   code,p2=q.submit(145);self.assertEqual(code,202);self.assertNotEqual(p2["id"],pid)
   self.assertEqual(q.get(pid,145)[0],404)
   q.result_file.write_text(json.dumps({"id":p2["id"],"state":"processing"}))
   self.assertEqual(q.get(p2["id"],166)[1]["state"],"unconfirmed")
 def test_ping_http(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d);key=token(root)
   for enabled in (False,True):
    server=make_server(root,0,enabled);worker=threading.Thread(target=server.serve_forever,daemon=True);worker.start()
    try:
     def request(method,path,body=None,authenticated=True):
      c=http.client.HTTPConnection("127.0.0.1",server.server_port,timeout=2)
      try:
       headers={"Authorization":"Bearer "+key} if authenticated else {}
       c.request(method,path,body,headers);r=c.getresponse();data=r.read();return r.status,data
      finally:c.close()
     self.assertEqual(request("GET","/v1/status")[0],200)
     if not enabled:self.assertEqual(request("POST","/v1/ping")[0],404)
     else:
      self.assertEqual(request("POST","/v1/ping",authenticated=False)[0],401)
      self.assertEqual(request("POST","/v1/ping",b"arbitrary prompt")[0],400)
      code,data=request("POST","/v1/ping")
      self.assertEqual(code,202);pid=json.loads(data)["id"]
      self.assertEqual(json.loads(request("GET","/v1/ping/"+pid)[1])["state"],"queued")
      self.assertEqual(request("POST","/v1/ping")[0],429)
    finally:server.shutdown();server.server_close();worker.join(2)
 def test_pc_update_queue_confirmation(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d);q=PcUpdateQueue(root);sha="a"*64
   self.assertEqual(q.submit("check",now=100),(503,{"v":1,"state":"manager_offline"}))
   marker=root/"pc-update-manager.json";marker.write_text(json.dumps({"v":1,"time":100}))
   code,p=q.submit("check",now=100);self.assertEqual(code,202);pid=p["id"]
   self.assertEqual(q.submit("check",now=101)[0],429)
   self.assertEqual(q.get(pid,101)[1]["state"],"queued")
   q.result_file.write_text(json.dumps({"id":pid,"state":"available","version":14,"manifestSha256":sha,"time":103}))
   self.assertEqual(q.get(pid,104)[1]["manifestSha256"],sha)
   self.assertEqual(q.submit("install",(pid,15,sha),104)[0],409)
   self.assertEqual(q.submit("install",(pid,14,"b"*64),104)[0],409)
   self.assertEqual(q.submit("install",("A"*22,14,sha),104)[0],409)
   code,p=q.submit("install",(pid,14,sha),104);self.assertEqual(code,202);install=p["id"]
   self.assertEqual(q.read(q.request_file)["version"],14)
   self.assertEqual(q.submit("install",(pid,14,sha),105)[0],429)
   q.result_file.write_text(json.dumps({"id":install,"state":"installed","version":14,"time":110}))
   self.assertEqual(q.get(install,111)[1],{"v":1,"id":install,"state":"installed","version":14})
   self.assertEqual(q.submit("install",(pid,14,sha),111)[0],409)
   self.assertEqual(q.submit("check",now=121),(503,{"v":1,"state":"manager_offline"}))
   marker.write_text(json.dumps({"v":1,"time":122}))
   code,p=q.submit("check",now=122);self.assertEqual(code,202)
   self.assertEqual(q.get(p["id"],168)[1]["state"],"expired")
 def test_pc_update_http_guards(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d);key=token(root)
   for enabled in (False,True):
    server=make_server(root,0,False,enabled);worker=threading.Thread(target=server.serve_forever,daemon=True);worker.start()
    try:
     def request(method,path,body=None,authenticated=True):
      c=http.client.HTTPConnection("127.0.0.1",server.server_port,timeout=2)
      try:
       headers={"Authorization":"Bearer "+key} if authenticated else {}
       c.request(method,path,body,headers);r=c.getresponse();data=r.read();return r.status,data
      finally:c.close()
     path="/v1/pc-update/check"
     if not enabled:self.assertEqual(request("POST",path)[0],404)
     else:
      self.assertEqual(request("POST",path,authenticated=False)[0],401)
      self.assertEqual(request("POST",path,b"arbitrary URL")[0],400)
      self.assertEqual(request("POST","/v1/pc-update/install/command")[0],400)
      code,data=request("POST",path);self.assertEqual(code,503);self.assertEqual(json.loads(data)["state"],"manager_offline")
      (root/"pc-update-manager.json").write_text(json.dumps({"v":1,"time":__import__("time").time()}))
      code,data=request("POST",path);self.assertEqual(code,202);pid=json.loads(data)["id"]
      self.assertEqual(request("GET","/v1/pc-update/"+pid,authenticated=False)[0],401)
      self.assertEqual(json.loads(request("GET","/v1/pc-update/"+pid)[1])["state"],"queued")
      sha="a"*64
      q=PcUpdateQueue(root);q.result_file.write_text(json.dumps({"id":pid,"state":"available","version":14,"manifestSha256":sha,"time":__import__("time").time()}))
      self.assertEqual(request("POST","/v1/pc-update/install/"+pid+"/15/"+sha)[0],409)
      self.assertEqual(request("POST","/v1/pc-update/install/"+pid+"/14/"+sha,b"bad")[0],400)
      code,data=request("POST","/v1/pc-update/install/"+pid+"/14/"+sha)
      self.assertEqual(code,202)
     self.assertEqual(request("POST","/v1/ping")[0],404)
    finally:server.shutdown();server.server_close();worker.join(2)
 def test_resync_queue_coalesces_and_never_fakes_activity(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d);q=ResyncQueue(root)
   record({"session_id":"fixture","hook_event_name":"PermissionRequest"},root,100)
   original=(root/"events")
   record_bytes={f.name:f.read_bytes() for f in original.glob("*.json")}
   code,first=q.submit(100);self.assertEqual(code,202);pid=first["id"]
   self.assertEqual(q.submit(101)[1]["id"],pid)
   self.assertEqual(q.submit(105)[1]["id"],pid)
   self.assertEqual(q.get(pid,105)[1]["state"],"queued")
   q.result_file.write_text(json.dumps({"id":pid,"state":"no_activity"}))
   self.assertEqual(q.get(pid,106)[1]["state"],"no_activity")
   self.assertEqual(status(root,106)["state"],"waiting")
   self.assertEqual(record_bytes,{f.name:f.read_bytes() for f in original.glob("*.json")})
   self.assertFalse((root/"dot-refresh.json").exists())
   code,new=q.submit(107);self.assertEqual(code,202);self.assertNotEqual(new["id"],pid)
   self.assertEqual(q.get(new["id"],116)[1]["state"],"unavailable")
   self.assertEqual(q.get(pid,116)[0],404)
   self.assertEqual(q.get("invalid",116)[0],404)
   code,third=q.submit(117);self.assertEqual(code,202)
   q.result_file.write_text(json.dumps({"id":third["id"],"state":"sampled"}))
   self.assertEqual(q.submit(118)[1]["id"],third["id"])
   self.assertEqual(q.get(third["id"],118)[1]["state"],"sampled")
 def test_resync_http_auth_and_fixed_empty_request(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d);key=token(root)
   # Resync works in status-only mode; double-tap remains independently disabled.
   server=make_server(root,0,False,False);worker=threading.Thread(target=server.serve_forever,daemon=True);worker.start()
   try:
    def request(method,path,body=None,authenticated=True):
     c=http.client.HTTPConnection("127.0.0.1",server.server_port,timeout=2)
     try:
      headers={"Authorization":"Bearer "+key} if authenticated else {}
      c.request(method,path,body,headers);r=c.getresponse();data=r.read();return r.status,data
     finally:c.close()
    self.assertEqual(request("POST","/v1/resync",authenticated=False)[0],401)
    self.assertEqual(request("POST","/v1/resync",b"arbitrary command")[0],400)
    self.assertEqual(request("POST","/v1/resync/command")[0],404)
    self.assertEqual(request("POST","/v1/ping")[0],404)
    code,data=request("POST","/v1/resync");self.assertEqual(code,202);pid=json.loads(data)["id"]
    self.assertEqual(request("GET","/v1/resync/"+pid,authenticated=False)[0],401)
    self.assertEqual(json.loads(request("GET","/v1/resync/"+pid)[1])["state"],"queued")
    self.assertEqual(json.loads(request("POST","/v1/resync")[1])["id"],pid)
    q=ResyncQueue(root);q.result_file.write_text(json.dumps({"id":pid,"state":"no_activity"}))
    self.assertEqual(json.loads(request("GET","/v1/resync/"+pid)[1])["state"],"no_activity")
    self.assertEqual(json.loads(request("GET","/v1/status")[1])["state"],"idle")
   finally:server.shutdown();server.server_close();worker.join(2)
 def test_atomic_retry_on_windows_sharing_violation(self):
  with tempfile.TemporaryDirectory() as d:
   import os
   from unittest.mock import patch
   path=Path(d)/"record.json";path.write_text('{"time":100}')
   real_replace=os.replace;calls=[]
   def release_after_two(src,dst):
    calls.append(1)
    if len(calls)<3:raise PermissionError("fixture sharing violation")
    return real_replace(src,dst)
   with patch("status_bridge.os.replace",side_effect=release_after_two):atomic(path,{"time":110})
   self.assertEqual(len(calls),3);self.assertEqual(json.loads(path.read_text())["time"],110)
   with patch("status_bridge.os.replace",side_effect=PermissionError("fixture locked")):
    with self.assertRaises(PermissionError):atomic(path,{"time":120})
   self.assertEqual(json.loads(path.read_text())["time"],110)
   self.assertEqual(sorted(f.name for f in Path(d).iterdir()),["record.json"])
if __name__=="__main__":unittest.main()
