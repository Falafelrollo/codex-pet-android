import json,tempfile,unittest,threading,http.client
from pathlib import Path
from status_bridge import record,status,token,PingQueue,PcUpdateQueue,make_server,dot_refresh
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
if __name__=="__main__":unittest.main()
