using System;
using System.Collections.Generic;
using System.IO;
using System.Text;
using System.Web.Script.Serialization;

namespace RookTray {
 sealed class FakeTasks:ITasks {
  public TaskInfo[] infos={new TaskInfo(),new TaskInfo()};
  public List<string> Calls=new List<string>();
  public bool FailNextWatcherStart,FailWatcherConfigure;
  private static TaskInfo Copy(TaskInfo i){return new TaskInfo{Exists=i.Exists,Recognized=i.Recognized,Running=i.Running,Enabled=i.Enabled,Startup=i.Startup,Python=i.Python,Dot=i.Dot,Ping=i.Ping,Details=i.Details,Updates=i.Updates,Xml=i.Xml};}
  public TaskInfo Read(bool watcher){return Copy(infos[watcher?1:0]);}
  public void Start(bool watcher){Calls.Add(watcher?"start-w":"start-b");if(watcher&&FailNextWatcherStart){FailNextWatcherStart=false;throw new IOException("Simulated watcher start failure");}infos[watcher?1:0].Running=true;}
  public void Stop(bool watcher){Calls.Add(watcher?"stop-w":"stop-b");infos[watcher?1:0].Running=false;}
  public void Configure(bool watcher,Config c){
   Calls.Add(watcher?"configure-w":"configure-b");if(watcher&&FailWatcherConfigure){FailWatcherConfigure=false;throw new IOException("Simulated config failure");}
   infos[watcher?1:0]=new TaskInfo{Exists=true,Recognized=true,Enabled=true,Startup=watcher?c.WatcherStartup:c.BridgeStartup,Python=c.Python,Dot=c.Dot,Details=c.Details,Ping=c.Ping,Updates=c.Updates,Xml="configured"};
  }
  public void Restore(bool watcher,TaskInfo previous){Calls.Add(watcher?"restore-w":"restore-b");infos[watcher?1:0]=Copy(previous);infos[watcher?1:0].Running=false;}
 }
 internal static class TrayTests {
  static int checks;
  static void Assert(bool value,string label){checks++;if(!value)throw new Exception(label);}
  static void Fails(Action run,string label){try{run();}catch(InvalidOperationException){checks++;return;}catch(IOException){checks++;return;}throw new Exception(label);}
  static string MakeRoot(){string path=Path.Combine(Path.GetTempPath(),"RookTrayTest-"+Guid.NewGuid().ToString("N"));Directory.CreateDirectory(path);return path;}
  static void Clean(string path){string canonical=Path.GetFullPath(path),temp=Path.GetFullPath(Path.GetTempPath()).TrimEnd(Path.DirectorySeparatorChar)+Path.DirectorySeparatorChar;
   if(!canonical.StartsWith(temp+"RookTrayTest-",StringComparison.OrdinalIgnoreCase)||Path.GetDirectoryName(canonical).TrimEnd(Path.DirectorySeparatorChar)!=temp.TrimEnd(Path.DirectorySeparatorChar))throw new Exception("Test cleanup refused.");
   Directory.Delete(canonical,true);
  }
  static void VerifyRelease(string manifestPath,string bundlePath){
   byte[] signed=File.ReadAllBytes(manifestPath),bundle=File.ReadAllBytes(bundlePath);
   PcManifest manifest=Channel.Parse(signed);PcPackage package=Channel.Package(manifest,bundle);
   Assert(manifest.Version==Channel.BundledVersion,"Incorrect signed PC version");
   var damaged=(byte[])bundle.Clone();damaged[damaged.Length/2]^=1;Fails(()=>Channel.Package(manifest,damaged),"Tampered bundle accepted");
   var outer=new JavaScriptSerializer().Deserialize<Dictionary<string,object>>(Encoding.UTF8.GetString(signed));
   byte[] signature=Convert.FromBase64String((string)outer["signature"]);signature[0]^=1;outer["signature"]=Convert.ToBase64String(signature);
   Fails(()=>Channel.Parse(Encoding.UTF8.GetBytes(new JavaScriptSerializer().Serialize(outer))),"Tampered signature accepted");
   string root=MakeRoot();
   try{
    File.WriteAllText(Path.Combine(root,"token.json"),"fixture-private-pairing");
    var fake=new FakeTasks();fake.infos[0]=new TaskInfo{Exists=true,Recognized=true,Running=true,Enabled=true,Updates=true};
    fake.infos[1]=new TaskInfo{Exists=true,Recognized=true,Running=true,Enabled=true};
    var manager=new Manager(root,fake,()=>fake.Read(false).Running?"Connected: idle":"Bridge not responding");
    var remote=new Remote(root,manager,()=>manifest,m=>package);
    string request=Path.Combine(root,"pc-update-request.json"),result=Path.Combine(root,"pc-update-result.json");
    var serializer=new JavaScriptSerializer();string checkId="AAAAAAAAAAAAAAAAAAAAAA",installId="BBBBBBBBBBBBBBBBBBBBBB";
    File.WriteAllText(request,serializer.Serialize(new {id=checkId,kind="check",time=Policy.UnixNow()}));
    remote.Poll();Assert(File.Exists(Path.Combine(root,"pc-update-manager.json")),"Tray manager availability heartbeat missing");var reply=Policy.Json(result,1024);Assert(Policy.Field(reply,"state")=="available"&&Policy.Field(reply,"manifestSha256")==manifest.EnvelopeHash,"Check did not return exact signed manifest");
    File.WriteAllText(request,serializer.Serialize(new {id=installId,kind="install",time=Policy.UnixNow(),version=manifest.Version,manifestSha256=new string('b',64)}));
    remote.Poll();Assert(Policy.Field(Policy.Json(result,1024),"state")=="unconfirmed","Changed manifest accepted");Assert(manager.PcVersion()==0,"Wrong manifest changed scripts");
    installId="CCCCCCCCCCCCCCCCCCCCCC";
    File.WriteAllText(request,serializer.Serialize(new {id=installId,kind="install",time=Policy.UnixNow(),version=manifest.Version,manifestSha256=manifest.EnvelopeHash}));
    File.WriteAllText(Path.Combine(root,"ping-request.json"),serializer.Serialize(new {id="DDDDDDDDDDDDDDDDDDDDDD",time=Policy.UnixNow()}));
    remote.Poll();Assert(Policy.Field(Policy.Json(result,1024),"state")=="busy","Updater did not protect active ping");
    File.Delete(Path.Combine(root,"ping-request.json"));installId="EEEEEEEEEEEEEEEEEEEEEE";
    File.WriteAllText(request,serializer.Serialize(new {id=installId,kind="install",time=Policy.UnixNow(),version=manifest.Version,manifestSha256=manifest.EnvelopeHash}));
    remote.Poll();Assert(Policy.Field(Policy.Json(result,1024),"state")=="installed","Signed bundle not installed into isolated fixture");
    Assert(manager.PcVersion()==manifest.Version,"Signed version not retained");
    foreach(string name in Policy.ScriptNames)Assert(Policy.Digest(Policy.ReadBounded(Path.Combine(root,name),262144))==manifest.Files[name],"Installed signed script differs");
    Assert(File.ReadAllText(Path.Combine(root,"token.json"))=="fixture-private-pairing","Signed updater altered pairing");
    Assert(fake.Read(false).Running&&fake.Read(true).Running,"Signed updater did not restore running tasks");
    Fails(()=>manager.InstallVerified(package),"Same-version reinstall/downgrade accepted");
    var callCount=fake.Calls.Count;remote.Poll();Assert(fake.Calls.Count==callCount,"Duplicate remote installation retried");
    remote.ClearHeartbeat();Assert(!File.Exists(Path.Combine(root,"pc-update-manager.json")),"Tray availability heartbeat not removed on exit");
   }finally{Clean(root);}
   Console.WriteLine("Signed production package verified, tamper rejected, confirmation-bound update and rollback guards tested in isolated fixture ("+checks+" assertions).");
  }
  public static int Main(string[] args){
   try{
    if(args.Length==3&&args[0]=="--verify-release"){VerifyRelease(args[1],args[2]);return 0;}
    if(args.Length==1&&args[0]=="--live-channel"){
     var manifest=Channel.Check();Channel.Fetch(manifest);
     Console.WriteLine("Live TLS channel and signed bundle verified v"+manifest.Version);return 0;
    }
    if(Array.IndexOf(args,"--live-readonly")>=0){
     var snap=new Manager(Policy.Root,new Scheduler(Policy.Root)).Read();
     Console.WriteLine("Bridge: "+snap.Bridge.Label+"; Watcher: "+snap.Watcher.Label+"; "+snap.Health+"; Scripts: "+snap.Files);
     return snap.Bridge.Recognized&&snap.Watcher.Recognized&&snap.ScriptsSafe?0:1;
    }
    string root=MakeRoot();
    try{
     Assert(Policy.DotName("Rook"),"Dot name rejected");
     Channel.UseModernTls();
     Assert(System.Net.ServicePointManager.SecurityProtocol==System.Net.SecurityProtocolType.Tls12,"Modern TLS not selected");
     Assert(Channel.AllowedUrl(Channel.ManifestUrl)&&Channel.AllowedUrl(Channel.BundleUrl(14)),"Known channel host rejected");
     Assert(!Channel.AllowedUrl("http://github.com/x")&&!Channel.AllowedUrl("https://github.com.evil.example/x")&&!Channel.AllowedUrl("https://user@github.com/x"),"Unsafe channel redirect accepted");
     Fails(()=>Channel.Parse(Encoding.UTF8.GetBytes("{}")),"Unsigned manifest accepted");
     byte[] known;
     using(var fixture=System.Reflection.Assembly.GetExecutingAssembly().GetManifestResourceStream("RookTray.SignedManifestFixture"))
      known=Policy.ReadBounded(fixture,Channel.ManifestLimit);
     PcManifest verified=Channel.Parse(known);Assert(verified.Version==14,"Pinned signed manifest fixture rejected");
     var fixtureJson=new JavaScriptSerializer().Deserialize<Dictionary<string,object>>(Encoding.UTF8.GetString(known));
     byte[] sig=Convert.FromBase64String((string)fixtureJson["signature"]);sig[0]^=1;fixtureJson["signature"]=Convert.ToBase64String(sig);
     Fails(()=>Channel.Parse(Encoding.UTF8.GetBytes(new JavaScriptSerializer().Serialize(fixtureJson))),"Tampered signed fixture accepted");
     Assert(Policy.DotName("Rook 2"),"Named Dot rejected");
     Assert(!Policy.DotName("-EnablePing")&&!Policy.DotName("Rook\" -EnablePing")&&!Policy.DotName("Rook\n"),"Unsafe Dot name accepted");
     Assert(!Policy.PythonPath("python.exe")&&!Policy.PythonPath(@"C:python.exe")&&!Policy.PythonPath(@"\\host\python.exe"),"Nonlocal Python accepted");
     Assert(Policy.PythonPath(@"C:\Python\pythonw.exe"),"Local Python rejected");
     var cfg=new Config{Python=@"C:\Python\pythonw.exe",Dot="Rook 2",Ping=true,Details=true,Updates=true};
     var info=new TaskInfo();
     Assert(Policy.ParseAction(false,cfg.Python,Policy.ActionArgs(false,root,cfg),"",root,info)&&info.Ping&&info.Updates,"Bridge settings rejected");
     Assert(!Policy.ParseAction(false,cfg.Python,Policy.ActionArgs(false,root,cfg)+" --unknown","",root,new TaskInfo()),"Arbitrary bridge option accepted");
     Assert(!Policy.ParseAction(false,@"C:\Windows\cmd.exe",Policy.ActionArgs(false,root,cfg),"",root,new TaskInfo()),"Wrong executable accepted");
     Assert(!Policy.ParseAction(false,cfg.Python,Policy.ActionArgs(false,root,cfg),@"C:\Elsewhere",root,new TaskInfo()),"Unrecognized working directory accepted");
     info=new TaskInfo();string action=Policy.ActionArgs(true,root,cfg);
     Assert(Policy.ParseAction(true,Policy.PowerShell,action,"",root,info)&&info.Dot==cfg.Dot&&info.Ping&&info.Details,"Watcher settings rejected");
     Assert(!Policy.ParseAction(true,Policy.PowerShell,action.Replace("-NoProfile ",""),"",root,new TaskInfo()),"Profile-running watcher accepted");
     Assert(!Policy.ParseAction(true,Policy.PowerShell,action+" -EnablePing","",root,new TaskInfo()),"Duplicate watcher option accepted");
     Assert(!Policy.ParseAction(true,Policy.PowerShell,action+" -Command whoami","",root,new TaskInfo()),"Arbitrary command accepted");
     var watcherInfo=new TaskInfo{Exists=true,Recognized=true,Running=true,Dot="Rook"};
     Assert(Health.Watcher(root,watcherInfo).Contains("No recent sample"),"Missing heartbeat was treated as observed idle");
     string healthFolder=Path.Combine(root,"watcher-health");Directory.CreateDirectory(healthFolder);
     string healthPath=Path.Combine(healthFolder,Policy.Digest(Encoding.UTF8.GetBytes("dot-ui-v1:Rook"))+".json");
     var healthSerializer=new JavaScriptSerializer();
     File.WriteAllText(healthPath,healthSerializer.Serialize(new {sample="no_activity",time=Policy.UnixNow()-1}));
     Assert(Health.Watcher(root,watcherInfo).Contains("no live indicator"),"Fresh no-indicator sample not recognized");
     File.WriteAllText(healthPath,healthSerializer.Serialize(new {sample="target_missing",time=Policy.UnixNow()-1}));
     Assert(Health.Watcher(root,watcherInfo).Contains("open selected Dot"),"Missing target not diagnosed");
     File.WriteAllText(healthPath,healthSerializer.Serialize(new {sample="uia_error",time=Policy.UnixNow()-1}));
     Assert(Health.Watcher(root,watcherInfo).Contains("accessibility check failed"),"UIA error not diagnosed");
     File.WriteAllText(healthPath,healthSerializer.Serialize(new {sample="no_activity",time=Policy.UnixNow()-20}));
     Assert(Health.Watcher(root,watcherInfo).Contains("No recent sample"),"Stale heartbeat accepted");
     File.WriteAllText(healthPath,healthSerializer.Serialize(new {sample="no_activity",time=Policy.UnixNow()+5}));
     Assert(Health.Watcher(root,watcherInfo).Contains("No recent sample"),"Future heartbeat accepted");
     bool current;string label;
     Assert(Bundle.Safe(root,out current,out label)&&!current,"Blank installation rejected");
     var fake=new FakeTasks();var manager=new Manager(root,fake,()=>fake.Read(false).Running?"Connected: idle":"Bridge not responding");
     fake.infos[0]=new TaskInfo{Exists=true,Recognized=false};Fails(()=>manager.Install(),"Unrecognized task modified");Assert(fake.Calls.Count==0,"Unknown task interacted with");
     fake.infos[0]=new TaskInfo();
     var unmanaged=new Manager(root,fake,()=>"Connected: idle");Fails(()=>unmanaged.Install(),"Unmanaged running bridge modified");
     Assert(fake.Calls.Count==0,"Unmanaged bridge task interacted with");
     File.WriteAllText(Path.Combine(root,"status_bridge.py"),"unknown file");
     Fails(()=>manager.Install(),"Unknown script overwritten");Assert(File.ReadAllText(Path.Combine(root,"status_bridge.py"))=="unknown file","Unknown script changed");
     File.Delete(Path.Combine(root,"status_bridge.py"));
     File.WriteAllText(Path.Combine(root,"token.json"),"fixture-not-a-token");
     manager.Install();Assert(Bundle.Safe(root,out current,out label)&&current,"Fresh bundle not installed");
     Assert(File.ReadAllText(Path.Combine(root,"token.json"))=="fixture-not-a-token","Pairing altered");
     foreach(string name in Policy.ScriptNames)Assert(Policy.Digest(Policy.ReadBounded(Path.Combine(root,name),262144))==Policy.Digest(Bundle.Embedded(name)),"Embedded bundle mismatch");
     Assert(fake.Calls.Count==0,"Fresh install unexpectedly created tasks");
     string request=Path.Combine(root,"ping-request.json"),result=Path.Combine(root,"ping-result.json");
     File.WriteAllText(request,new JavaScriptSerializer().Serialize(new {id="AAAAAAAAAAAAAAAAAAAAAA",time=Policy.UnixNow()}));
     Assert(Health.ActivePing(root),"Queued ping not protected");File.WriteAllText(result,"{\"id\":\"AAAAAAAAAAAAAAAAAAAAAA\",\"state\":\"sent\"}");
     Assert(!Health.ActivePing(root),"Completed ping incorrectly blocked");
     File.Delete(request);File.Delete(result);
     // Simulate repairing an incomplete recognized installation while tasks run.
     File.Delete(Path.Combine(root,"dot_ping.ps1"));
     fake.infos[0]=new TaskInfo{Exists=true,Recognized=true,Running=true,Enabled=true,Startup=true,Ping=true};
     fake.infos[1]=new TaskInfo{Exists=true,Recognized=true,Running=true,Enabled=true,Startup=true,Ping=true,Details=true};
     fake.FailNextWatcherStart=true;Fails(()=>manager.Install(),"Failed watcher start did not roll back");
     Assert(!File.Exists(Path.Combine(root,"dot_ping.ps1")),"New file not removed on rollback");
     Assert(fake.Read(false).Running&&fake.Read(true).Running,"Previous tasks not restored");
     Assert(File.ReadAllText(Path.Combine(root,"token.json"))=="fixture-not-a-token","Rollback altered pairing");
     manager.Install();
     Assert(fake.Read(false).Ping&&fake.Read(true).Ping&&fake.Read(true).Details&&fake.Read(false).Startup&&fake.Read(true).Startup,"Script install altered existing flags/startup");
     // Configure uses selected local interpreter. Test an executable fixture; it is never run.
     string python=Path.Combine(root,"python.exe");File.WriteAllBytes(python,new byte[]{0});
     cfg.Python=python;cfg.BridgeStartup=true;cfg.WatcherStartup=false;
     fake.infos[0].Xml="old-bridge";fake.infos[1].Xml="old-watcher";
     fake.FailWatcherConfigure=true;Fails(()=>manager.Configure(cfg),"Failed config did not roll back");
     Assert(fake.Read(false).Xml=="old-bridge"&&fake.Read(true).Xml=="old-watcher","Task definitions not restored");
     Assert(fake.Read(false).Startup&&fake.Read(true).Startup&&fake.Read(false).Ping&&fake.Read(true).Ping&&fake.Read(true).Details,"Startup and opt-in flags were not rolled back");
     manager.Configure(cfg);Assert(fake.Read(false).Startup&&!fake.Read(true).Startup&&fake.Read(true).Ping,"Task settings not applied");
     Assert(fake.Read(false).Running&&fake.Read(true).Running,"Existing tasks not restarted");
    }finally{Clean(root);}
    Console.WriteLine("Tray policy / bundle / task rollback checks passed ("+checks+" assertions).");return 0;
   }catch(Exception e){Console.Error.WriteLine(e.Message);return 1;}
  }
 }
}
