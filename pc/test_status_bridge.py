import json,tempfile,unittest
from pathlib import Path
from status_bridge import record,status,token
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
if __name__=="__main__":unittest.main()
