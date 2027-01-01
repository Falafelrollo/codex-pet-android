using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Net;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Security.Principal;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;

namespace RookTray {
 internal static class Policy {
  public const string BridgeName="Rook Companion - PC status", WatcherName="Rook Companion - Dot watcher";
  public static readonly string Root=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"RookCompanion","status");
  public static readonly string PowerShell=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.System),"WindowsPowerShell","v1.0","powershell.exe");
  public static readonly string[] ScriptNames={"status_bridge.py","dot_status_watcher.ps1","dot_ping.ps1"};
  public static bool SamePath(string a,string b) {
   try{return !String.IsNullOrEmpty(a)&&Regex.IsMatch(a,@"\A[A-Za-z]:[\\/]")&&String.Equals(Path.GetFullPath(a),Path.GetFullPath(b),StringComparison.OrdinalIgnoreCase);}
   catch{return false;}
  }
  public static bool PythonPath(string path) {
   try{if(!Regex.IsMatch(path,@"\A[A-Za-z]:[\\/]"))return false;
    string name=Path.GetFileName(path);return String.Equals(name,"python.exe",StringComparison.OrdinalIgnoreCase)||String.Equals(name,"pythonw.exe",StringComparison.OrdinalIgnoreCase);}
   catch{return false;}
  }
  public static bool DotName(string name) {return name!=null&&Regex.IsMatch(name,@"\A[\p{L}\p{N}][\p{L}\p{N} ._'()\-]{0,79}\z")&&name==name.Trim();}
  public static string Quote(string value) {
   if(value==null||value.IndexOfAny(new char[]{'"','\r','\n','\0'})>=0||value.EndsWith("\\",StringComparison.Ordinal))throw new ArgumentException("Unsupported argument.");
   return "\""+value+"\"";
  }
  [DllImport("shell32.dll",SetLastError=true,CharSet=CharSet.Unicode)]
  private static extern IntPtr CommandLineToArgvW(string command,out int argc);
  [DllImport("kernel32.dll")]private static extern IntPtr LocalFree(IntPtr pointer);
  public static string[] Args(string text) {
   int count;IntPtr argv=CommandLineToArgvW("rook "+(text??""),out count);
   if(argv==IntPtr.Zero)throw new InvalidOperationException("Cannot parse task action.");
   try{var args=new string[Math.Max(0,count-1)];for(int i=1;i<count;i++)args[i-1]=Marshal.PtrToStringUni(Marshal.ReadIntPtr(argv,i*IntPtr.Size));return args;}
   finally{LocalFree(argv);}
  }
  public static bool OwnAccount(string value) {
   try{SecurityIdentifier sid=value.StartsWith("S-1-",StringComparison.OrdinalIgnoreCase)?new SecurityIdentifier(value):(SecurityIdentifier)new NTAccount(value).Translate(typeof(SecurityIdentifier));
    using(var identity=WindowsIdentity.GetCurrent())return sid.Equals(identity.User);}
   catch{return false;}
  }
  public static string OwnName {get{using(var id=WindowsIdentity.GetCurrent())return id.Name;}}
  public static bool ParseAction(bool watcher,string exe,string args,string directory,string root,TaskInfo info) {
   if(!String.IsNullOrEmpty(directory)&&!SamePath(directory,root))return false;
   string[] a;try{a=Args(args);}catch{return false;}
   if(!watcher){
    if(!PythonPath(exe))return false;
    int i=a.Length>0&&a[0]=="-B"?1:0;
    if(a.Length-i<2||a.Length-i>4||!SamePath(a[i],Path.Combine(root,"status_bridge.py"))||a[i+1]!="serve")return false;
    for(int j=i+2;j<a.Length;j++){
     if(a[j]=="--enable-ping"&&!info.Ping)info.Ping=true;
     else if(a[j]=="--enable-updates"&&!info.Updates)info.Updates=true;
     else return false;
    }
    info.Python=exe;return true;
   }
   if(!SamePath(exe,PowerShell))return false;
   if(a.Length==0||a[0]!="-NoProfile")return false;int n=1;
   if(a.Length>n+1&&a[n]=="-WindowStyle"&&a[n+1]=="Hidden")n+=2;
   if(a.Length<n+4||a[n]!="-File"||!SamePath(a[n+1],Path.Combine(root,"dot_status_watcher.ps1"))||a[n+2]!="-DotName"||!DotName(a[n+3]))return false;
   info.Dot=a[n+3];n+=4;
   for(;n<a.Length;n++){
    if(a[n]=="-IncludeDetails"&&!info.Details)info.Details=true;
    else if(a[n]=="-EnablePing"&&!info.Ping)info.Ping=true;
    else return false;
   }
   return true;
  }
  public static string ActionArgs(bool watcher,string root,Config config) {
   return watcher?"-NoProfile -WindowStyle Hidden -File "+Quote(Path.Combine(root,"dot_status_watcher.ps1"))+" -DotName "+Quote(config.Dot)+(config.Details?" -IncludeDetails":"")+(config.Ping?" -EnablePing":""):
    "-B "+Quote(Path.Combine(root,"status_bridge.py"))+" serve"+(config.Ping?" --enable-ping":"")+(config.Updates?" --enable-updates":"");
  }
  public static string Hex(byte[] value) {return BitConverter.ToString(value).Replace("-","").ToLowerInvariant();}
  public static string Digest(byte[] bytes) {using(var sha=SHA256.Create())return Hex(sha.ComputeHash(bytes));}
  public static string ScriptDigest(byte[] bytes) {
   string text=new UTF8Encoding(false,true).GetString(bytes);
   if(text.Length>0&&text[0]=='\uFEFF')text=text.Substring(1);
   return Digest(Encoding.UTF8.GetBytes(text.Replace("\r\n","\n")));
  }
  public static byte[] ReadBounded(string path,int limit) {
   using(var stream=new FileStream(path,FileMode.Open,FileAccess.Read,FileShare.ReadWrite|FileShare.Delete)) {
    if(stream.Length>limit)throw new IOException("File is too large.");
    return ReadBounded(stream,limit);
   }
  }
  public static byte[] ReadBounded(Stream stream,int limit) {
   using(var output=new MemoryStream()){
    byte[] buffer=new byte[4096];int read;
    while((read=stream.Read(buffer,0,Math.Min(buffer.Length,limit+1-(int)output.Length)))>0){
     if(output.Length+read>limit)throw new IOException("Response is too large.");
     output.Write(buffer,0,read);
    }
    return output.ToArray();
   }
  }
  public static Dictionary<string,object> Json(string path,int cap) {
   return new JavaScriptSerializer().Deserialize<Dictionary<string,object>>(Encoding.UTF8.GetString(ReadBounded(path,cap)));
  }
  public static string Field(Dictionary<string,object> d,string key) {object v;return d!=null&&d.TryGetValue(key,out v)?v as string:null;}
  public static double UnixNow(){return (DateTime.UtcNow-new DateTime(1970,1,1,0,0,0,DateTimeKind.Utc)).TotalSeconds;}
  public static void CheckNoReparse(string path) {
   if((File.Exists(path)||Directory.Exists(path))&&(File.GetAttributes(path)&FileAttributes.ReparsePoint)!=0)throw new IOException("A Rook file or folder is a link. No changes were made: "+Path.GetFileName(path));
  }
  public static void CheckRoot(string root){
   CheckNoReparse(Path.GetDirectoryName(root));CheckNoReparse(root);
   foreach(string script in ScriptNames)CheckNoReparse(Path.Combine(root,script));CheckNoReparse(Path.Combine(root,Channel.InstalledName));
  }
 }
 internal sealed class Config {
  public string Python,Dot;public bool Details,Ping,Updates,BridgeStartup,WatcherStartup;
 }
 internal sealed class TaskInfo {
  public bool Exists,Recognized,Running,Startup,Enabled,Ping,Details,Updates;public string Python,Dot,Reason,Xml;
  public string Label {get{return !Exists?"Not configured":!Recognized?"UNRECOGNIZED (protected)":Running?"Running":!Enabled?"Disabled":"Stopped";}}
 }
 internal sealed class Snapshot {
  public TaskInfo Bridge,Watcher;public string Health,Observation,Files,Updater;public bool ScriptsSafe,FilesCurrent;
 }
 internal static class Bundle {
  // Previous public v0.11/v0.12/v0.13 script digests, normalized only for BOM and CRLF.
  private static readonly Dictionary<string,string[]> Known=new Dictionary<string,string[]>{
   {"status_bridge.py",new[]{"bd74cd58a0466c807475ef51cf338adda7ba2660b2359d9304d8e781951f103c","b807b95990d3896ce889c124abc39fc7586be6de933a0c26b35c236721999262"}},
   {"dot_status_watcher.ps1",new[]{"db587458afbf9268c81f094ce5f68b8b7ab08ff5b06f49c20f06d639163a818f","45b584a0e3c9b786bf3f858b5b006d6325a939c65ba93d2588a90ef84930171f"}},
   {"dot_ping.ps1",new[]{"9730e06df1eb165cca74c38a296c1bed5003761a9556f6c162d00f377e1b1b69","1540d958483cccb654fe8bc593da7703574b3febb40869bd1a107f24a47f5459","01abe48729e254556d1ed51c055becc1216c974d1c7d2c41c84d30b7e461d181"}}
  };
  public static byte[] Embedded(string name) {
   if(!Known.ContainsKey(name))throw new InvalidOperationException("Unexpected script name.");
   using(Stream stream=Assembly.GetExecutingAssembly().GetManifestResourceStream("RookTray."+name)){
    if(stream==null)throw new InvalidOperationException("Missing embedded script.");
    return Policy.ReadBounded(stream,256*1024);
   }
  }
  public static bool KnownBytes(string name,byte[] data) {
   string[] versions;if(!Known.TryGetValue(name,out versions))return false;
   string hash=Policy.ScriptDigest(data);
   return Array.IndexOf(versions,hash)>=0||Policy.Digest(data)==Policy.Digest(Embedded(name))||hash==Policy.ScriptDigest(Embedded(name));
  }
  private static bool Trusted(PcManifest installed,string name,byte[] bytes){
   return installed==null?KnownBytes(name,bytes):Policy.Digest(bytes)==installed.Files[name];
  }
  public static int Version(string root) {
   PcManifest installed=Channel.Installed(root);if(installed!=null)return installed.Version;
   int matching=0,present=0;
   foreach(string name in Policy.ScriptNames){
    string path=Path.Combine(root,name);if(!File.Exists(path))continue;
    present++;byte[] bytes=Policy.ReadBounded(path,256*1024);
    if(!KnownBytes(name,bytes))throw new IOException("Unrecognized PC script.");
    if(Policy.ScriptDigest(bytes)==Policy.ScriptDigest(Embedded(name)))matching++;
   }
   return matching==Policy.ScriptNames.Length?Channel.BundledVersion:present>0?13:0;
  }
  public static bool TrustedBytes(string root,string name,byte[] bytes){return Trusted(Channel.Installed(root),name,bytes);}
  public static bool Safe(string root,out bool allCurrent,out string description) {
   allCurrent=true;int present=0;
   try{
    Policy.CheckRoot(root);PcManifest installed=Channel.Installed(root);
    foreach(string name in Policy.ScriptNames){
     string path=Path.Combine(root,name);
     if(!File.Exists(path)){allCurrent=false;continue;}
     present++;byte[] bytes=Policy.ReadBounded(path,256*1024);
     if(!Trusted(installed,name,bytes)){allCurrent=false;description="Unknown "+name+" (protected)";return false;}
     if(installed==null&&Policy.ScriptDigest(bytes)!=Policy.ScriptDigest(Embedded(name)))allCurrent=false;
    }
    if(installed!=null&&installed.Version<Channel.BundledVersion)allCurrent=false;
    description=allCurrent?(installed==null?"Bundled scripts installed":"Signed PC bundle v"+installed.Version+" installed"):present==0?"No scripts installed":"Recognized earlier / incomplete scripts";
    return true;
   }catch(Exception e){allCurrent=false;description="Script check failed: "+e.Message;return false;}
  }
 }
 internal static class Health {
  public static string Bridge(string root) {
   try{
    string token=Policy.Field(Policy.Json(Path.Combine(root,"token.json"),1024),"token");
    if(token==null||!Regex.IsMatch(token,@"\A[A-Za-z0-9_-]{43}\z"))return "Pairing token unavailable";
    var request=(HttpWebRequest)WebRequest.Create("http://127.0.0.1:8782/v1/status");
    request.Method="GET";request.Proxy=null;request.AllowAutoRedirect=false;request.Timeout=1500;request.ReadWriteTimeout=1500;
    request.Headers[HttpRequestHeader.Authorization]="Bearer "+token;
    using(var response=(HttpWebResponse)request.GetResponse())
    using(var stream=response.GetResponseStream()){
     if(response.StatusCode!=HttpStatusCode.OK)return "Bridge unavailable";
     var d=new JavaScriptSerializer().Deserialize<Dictionary<string,object>>(Encoding.UTF8.GetString(Policy.ReadBounded(stream,1024)));
     object v;string state=Policy.Field(d,"state");
     if(!d.TryGetValue("v",out v)||Convert.ToInt32(v)!=1||Array.IndexOf(new[]{"idle","working","waiting","ready","interrupted"},state)<0)return "Invalid status response";
     return "Connected: "+state;
    }
   }catch{return "Bridge not responding";}
  }
  public static string Watcher(string root,TaskInfo info) {
   if(!info.Running||!info.Recognized||!Policy.DotName(info.Dot))return "No active watcher";
   try{
    string id=Policy.Digest(Encoding.UTF8.GetBytes("dot-ui-v1:"+info.Dot));
    var data=Policy.Json(Path.Combine(root,"dot-events",id+".json"),512);
    string label=Policy.Field(data,"activity");double age=Policy.UnixNow()-Convert.ToDouble(data["time"],System.Globalization.CultureInfo.InvariantCulture);
    if(age>=0&&age<=10&&Array.IndexOf(new[]{"Using browser","Using computer","Using tools","Thinking","Searching the web","Working"},label)>=0)return label;
   }catch{}
   try{
    string id=Policy.Digest(Encoding.UTF8.GetBytes("dot-ui-v1:"+info.Dot));
    var marker=Policy.Json(Path.Combine(root,"watcher-health",id+".json"),256);
    string sample=Policy.Field(marker,"sample");double age=Policy.UnixNow()-Convert.ToDouble(marker["time"],System.Globalization.CultureInfo.InvariantCulture);
    if(age>=0&&age<=10){
     switch(sample){
      case "no_activity":return "Sampled; no live indicator";
      case "target_missing":return "Sampled; open selected Dot on PC";
      case "ambiguous":return "Sampled; multiple Dot views";
      case "header_unrecognized":return "Sampled; activity unrecognized";
      case "uia_error":return "Sampled; accessibility check failed";
      case "sample_error":return "Sampled; status write failed";
      case "sampled":return "Recent recognized watcher sample";
     }
    }
   }catch{}
   return "No recent sample (old or stalled watcher)";
  }
  public static bool ActivePing(string root) {
   string path=Path.Combine(root,"ping-request.json");
   if(!File.Exists(path))return false;
   try{
    var req=Policy.Json(path,256);string id=Policy.Field(req,"id");
    if(id==null||!Regex.IsMatch(id,@"\A[A-Za-z0-9_-]{22}\z"))return true;
    double age=Policy.UnixNow()-Convert.ToDouble(req["time"],System.Globalization.CultureInfo.InvariantCulture);
    if(Double.IsNaN(age)||age<0)return true;if(age>25)return false;
    string resultPath=Path.Combine(root,"ping-result.json");
    if(!File.Exists(resultPath))return true;
    var result=Policy.Json(resultPath,256);if(Policy.Field(result,"id")!=id)return true;
    string state=Policy.Field(result,"state");
    return state==null||Array.IndexOf(new[]{"sent","needs_chat","draft_present","pc_in_use","not_supported","unconfirmed","expired","failed"},state)<0;
   }catch{return true;}
  }
 }
 internal interface ITasks {
  TaskInfo Read(bool watcher);
  void Start(bool watcher);
  void Stop(bool watcher);
  void Configure(bool watcher,Config config);
  void Restore(bool watcher,TaskInfo previous);
 }
 internal sealed class Scheduler : ITasks {
  private readonly string root;
  public Scheduler(string root){this.root=root;}
  private dynamic Folder(){Type t=Type.GetTypeFromProgID("Schedule.Service");if(t==null)throw new InvalidOperationException("Windows Task Scheduler unavailable.");dynamic s=Activator.CreateInstance(t);s.Connect();return s.GetFolder("\\");}
  private static string Name(bool watcher){return watcher?Policy.WatcherName:Policy.BridgeName;}
  private dynamic Find(dynamic folder,bool watcher){
   try{return folder.GetTask(Name(watcher));}
   catch(COMException e){if((uint)e.ErrorCode==0x80070002u)return null;throw;}
  }
  private TaskInfo Inspect(dynamic task,bool watcher){
   var info=new TaskInfo();if(task==null)return info;
   info.Exists=true;info.Running=(int)task.State==4;info.Enabled=(bool)task.Enabled;
   try{
    dynamic d=task.Definition,p=d.Principal,actions=d.Actions,triggers=d.Triggers;
    if((int)p.LogonType!=3||(int)p.RunLevel!=0||!Policy.OwnAccount((string)p.UserId)||(int)actions.Count!=1||(int)triggers.Count>1){info.Reason="Task principal, action or trigger differs.";return info;}
    dynamic action=actions[1];if((int)action.Type!=0||!Policy.ParseAction(watcher,(string)action.Path,(string)action.Arguments,(string)action.WorkingDirectory,root,info)){info.Reason="Task action differs.";return info;}
    if((int)triggers.Count==1){dynamic trigger=triggers[1];if((int)trigger.Type!=9||!Policy.OwnAccount((string)trigger.UserId)){info.Reason="Task logon trigger differs.";return info;}info.Startup=(bool)trigger.Enabled;}
    info.Xml=(string)task.Xml;info.Recognized=true;return info;
   }catch{info.Reason="Task could not be verified.";return info;}
  }
  public TaskInfo Read(bool watcher){dynamic f=Folder();return Inspect(Find(f,watcher),watcher);}
  private dynamic Require(dynamic folder,bool watcher,bool allowMissing){
   dynamic task=Find(folder,watcher);var info=Inspect(task,watcher);
   if(!info.Exists&&allowMissing)return null;
   if(!info.Recognized)throw new InvalidOperationException(Name(watcher)+" is missing or unrecognized; no changes made.");
   return task;
  }
  public void Start(bool watcher){
   bool current;string label;if(!Bundle.Safe(root,out current,out label))throw new InvalidOperationException(label);
   dynamic f=Folder(),t=Require(f,watcher,false);if((int)t.State==4)return;
   TaskInfo info=Inspect(t,watcher);
   if(!File.Exists(Path.Combine(root,"status_bridge.py"))||
      watcher&&(!File.Exists(Path.Combine(root,"dot_status_watcher.ps1"))||info.Ping&&!File.Exists(Path.Combine(root,"dot_ping.ps1"))))
    throw new InvalidOperationException("Install the required bundled scripts first.");
   if(!(bool)t.Enabled)throw new InvalidOperationException("Task disabled. Apply task setup to enable it.");
   t.Run(null);
  }
  public void Stop(bool watcher){dynamic f=Folder(),t=Require(f,watcher,false);if((int)t.State==4)t.Stop(0);}
  public void Configure(bool watcher,Config c){
   if(!Policy.PythonPath(c.Python)||!File.Exists(c.Python)||!Policy.DotName(c.Dot))throw new InvalidOperationException("Choose a local Python executable and valid Dot name.");
   dynamic f=Folder(),t=Require(f,watcher,true);dynamic def;
   if(t!=null){
    if((int)t.State==4)throw new InvalidOperationException("Stop the recognized task before editing.");
    def=t.Definition;
   }else{
    dynamic service=Activator.CreateInstance(Type.GetTypeFromProgID("Schedule.Service"));service.Connect();def=service.NewTask(0);
    def.RegistrationInfo.Description="Rook Companion local private status helper";
    def.Principal.UserId=Policy.OwnName;def.Principal.LogonType=3;def.Principal.RunLevel=0;
    def.Settings.ExecutionTimeLimit="PT0S";def.Settings.MultipleInstances=2;def.Settings.StartWhenAvailable=true;
    def.Settings.DisallowStartIfOnBatteries=false;def.Settings.StopIfGoingOnBatteries=false;
    def.Settings.RestartInterval="PT1M";def.Settings.RestartCount=3;
   }
   def.Settings.Enabled=true;
   def.Actions.Clear();dynamic action=def.Actions.Create(0);
   action.Path=watcher?Policy.PowerShell:c.Python;action.Arguments=Policy.ActionArgs(watcher,root,c);action.WorkingDirectory=root;
   def.Triggers.Clear();if(watcher?c.WatcherStartup:c.BridgeStartup){dynamic trigger=def.Triggers.Create(9);trigger.UserId=Policy.OwnName;trigger.Enabled=true;}
   f.RegisterTaskDefinition(Name(watcher),def,6,Policy.OwnName,null,3,null);
   if(!Read(watcher).Recognized)throw new InvalidOperationException("Task registration could not be verified.");
  }
  public void Restore(bool watcher,TaskInfo previous){
   dynamic f=Folder(),t=Require(f,watcher,true);
   if(previous.Exists){
    if(!previous.Recognized||String.IsNullOrEmpty(previous.Xml))throw new InvalidOperationException("Previous task was not verified.");
    f.RegisterTask(Name(watcher),previous.Xml,6,Policy.OwnName,null,3,null);
    if(!Read(watcher).Recognized)throw new IOException("Previous task could not be verified after restore.");
   }else if(t!=null)f.DeleteTask(Name(watcher),0);
  }
 }
 internal sealed class Manager {
  private readonly string root;private readonly ITasks tasks;private readonly Func<string> health;
  public Manager(string root,ITasks tasks,Func<string> health=null){this.root=root;this.tasks=tasks;this.health=health??(()=>Health.Bridge(root));}
  public Snapshot Read(){
   var s=new Snapshot{Bridge=tasks.Read(false),Watcher=tasks.Read(true)};
   bool current;string label;s.ScriptsSafe=Bundle.Safe(root,out current,out label);s.FilesCurrent=current;s.Files=label;
   s.Health=health();s.Observation=Health.Watcher(root,s.Watcher);s.Updater=s.Bridge.Recognized&&s.Bridge.Updates?"Phone PC updates enabled while tray manager runs":"Phone PC updates off";return s;
  }
  private void Guard(TaskInfo info){if(info.Exists&&!info.Recognized)throw new InvalidOperationException("A Rook-named task is unrecognized. It is protected; inspect Task Scheduler manually.");}
  private void NoPing(){if(Health.ActivePing(root))throw new InvalidOperationException("A fixed pet ping is queued or processing. Wait briefly, then retry.");}
  private void Wait(bool watcher,bool running,int milliseconds){
   var timer=Stopwatch.StartNew();
   do{var info=tasks.Read(watcher);Guard(info);if(info.Running==running)return;Thread.Sleep(200);}
   while(timer.ElapsedMilliseconds<milliseconds);
   throw new InvalidOperationException("Task did not reach expected state: "+(watcher?Policy.WatcherName:Policy.BridgeName));
  }
  private void Start(bool watcher,bool checkHealth){
   tasks.Start(watcher);Wait(watcher,true,6000);
   if(!watcher&&checkHealth){var timer=Stopwatch.StartNew();while(timer.ElapsedMilliseconds<8000){if(health().StartsWith("Connected:",StringComparison.Ordinal))return;Thread.Sleep(250);}throw new IOException("Bridge did not answer an authenticated health check.");}
  }
  private void Stop(bool watcher){tasks.Stop(watcher);Wait(watcher,false,6000);}
  public void StartOne(bool watcher){var info=tasks.Read(watcher);Guard(info);if(!info.Exists)throw new InvalidOperationException("Apply task setup first.");Start(watcher,true);}
  public void StopOne(bool watcher){var info=tasks.Read(watcher);Guard(info);NoPing();if(info.Exists&&info.Running)Stop(watcher);}
  private void Quiesce(TaskInfo bridge,TaskInfo watcher){
   if(!bridge.Running&&health().StartsWith("Connected:",StringComparison.Ordinal))
    throw new InvalidOperationException("The private bridge is responding outside its recognized running task. Stop the manual bridge first.");
   NoPing();
   // Stop the bridge first so no new queue request can be accepted while scripts change.
   if(bridge.Running){Stop(false);try{NoPing();}catch{Start(false,false);throw;}}
   if(watcher.Running){try{Stop(true);}catch{if(bridge.Running)Start(false,false);throw;}}
  }
  private void Resume(TaskInfo bridge,TaskInfo watcher,bool checkHealth){
   if(watcher.Running)Start(true,false);if(bridge.Running)Start(false,checkHealth);
  }
  private void StopRunning(){
   var b=tasks.Read(false);var w=tasks.Read(true);Guard(b);Guard(w);
   NoPing();if(b.Running){Stop(false);NoPing();}if(w.Running)Stop(true);
  }
  public string Install(){
   bool current;string label;if(!Bundle.Safe(root,out current,out label))throw new InvalidOperationException(label);
   if(Bundle.Version(root)>Channel.BundledVersion)throw new IOException("A newer signed PC bundle is installed; this manager cannot downgrade it.");
   if(current)return "Already on a current trusted script version.";
   var files=new Dictionary<string,byte[]>();foreach(string name in Policy.ScriptNames)files[name]=Bundle.Embedded(name);
   return InstallCore(files,null);
  }
  public string InstallVerified(PcPackage package){
   if(package==null||package.Manifest.Version<Channel.BundledVersion||package.Manifest.Version<=Bundle.Version(root))throw new IOException("PC update would not increase the installed version.");
   return InstallCore(package.Files,package.Manifest.Envelope);
  }
  public int PcVersion(){return Bundle.Version(root);}
  public bool UpdatesEnabled(){var info=tasks.Read(false);return info.Recognized&&info.Updates&&info.Running;}
  private string InstallCore(Dictionary<string,byte[]> files,byte[] signedManifest){
   var b=tasks.Read(false);var w=tasks.Read(true);Guard(b);Guard(w);
   bool current;string label;if(!Bundle.Safe(root,out current,out label))throw new InvalidOperationException(label);
   Quiesce(b,w);
   var originals=new Dictionary<string,byte[]>();var changed=new List<string>();
   string backup=null;
   try{
    Policy.CheckRoot(root);Directory.CreateDirectory(root);
    foreach(string name in Policy.ScriptNames){
     string path=Path.Combine(root,name);
     if(File.Exists(path)){byte[] old=Policy.ReadBounded(path,256*1024);if(!Bundle.TrustedBytes(root,name,old))throw new IOException("Script changed since verification: "+name);originals[name]=old;}else originals[name]=null;
    }
    string installedPath=Path.Combine(root,Channel.InstalledName);
    originals[Channel.InstalledName]=File.Exists(installedPath)?Policy.ReadBounded(installedPath,Channel.ManifestLimit):null;
    backup=Path.Combine(root,"backup-tray-"+DateTime.UtcNow.ToString("yyyyMMdd-HHmmss")+"-"+Guid.NewGuid().ToString("N").Substring(0,8));
    Directory.CreateDirectory(backup);
    foreach(string name in originals.Keys)if(originals[name]!=null)File.WriteAllBytes(Path.Combine(backup,name),originals[name]);
    foreach(string name in Policy.ScriptNames){
     byte[] next=files[name];
     Replace(root,name,next);changed.Add(name);
     if(Policy.Digest(Policy.ReadBounded(Path.Combine(root,name),256*1024))!=Policy.Digest(next))throw new IOException("Installed script checksum mismatch.");
    }
    if(signedManifest!=null){Replace(root,Channel.InstalledName,signedManifest);changed.Add(Channel.InstalledName);}
    else if(File.Exists(installedPath)){Policy.CheckNoReparse(installedPath);File.Delete(installedPath);changed.Add(Channel.InstalledName);}
    if(!Bundle.Safe(root,out current,out label)||!current)throw new IOException("Installed bundle did not pass trust check.");
    Resume(b,w,true);
    return "PC scripts installed. Existing pairing retained. Previous running tasks restored.";
   }catch(Exception e){
    try{
     if(changed.Count>0)StopRunning();
     foreach(string name in changed){
      if(originals[name]==null)File.Delete(Path.Combine(root,name));else Replace(root,name,originals[name]);
     }
     Resume(b,w,false);
    }catch(Exception rollback){throw new IOException("Installation failed and rollback could not finish. Inspect Rook tasks before retrying: "+rollback.Message,e);}
    throw new IOException("Installation failed; previous scripts/tasks restored. "+e.Message,e);
   }
  }
  private static void Replace(string root,string name,byte[] bytes){
   Policy.CheckRoot(root);string path=Path.Combine(root,name),temp=Path.Combine(root,"."+name+"."+Guid.NewGuid().ToString("N")+".tmp");
   try{using(var file=new FileStream(temp,FileMode.CreateNew,FileAccess.Write,FileShare.None)){file.Write(bytes,0,bytes.Length);file.Flush(true);}
    if(File.Exists(path))File.Replace(temp,path,null);else File.Move(temp,path);}
   finally{if(File.Exists(temp))File.Delete(temp);}
  }
  public string Configure(Config config){
   if(!Policy.PythonPath(config.Python)||!File.Exists(config.Python)||!Policy.DotName(config.Dot))throw new InvalidOperationException("Choose an existing python.exe / pythonw.exe and a valid Dot name.");
   bool current;string label;if(!Bundle.Safe(root,out current,out label)||!current)throw new InvalidOperationException("Install the bundled scripts first. "+label);
   var b=tasks.Read(false);var w=tasks.Read(true);Guard(b);Guard(w);
   Quiesce(b,w);
   try{
    tasks.Configure(false,config);tasks.Configure(true,config);
    // Existing running tasks keep running. Fresh/stopped tasks stay stopped until Start.
    Resume(b,w,true);
    return "Task settings saved. Existing running tasks restored; use Start for stopped tasks.";
   }catch(Exception e){
    try{
     StopRunning();
     tasks.Restore(false,b);tasks.Restore(true,w);
     Resume(b,w,false);
    }catch(Exception rollback){throw new IOException("Task setup failed; rollback incomplete: "+rollback.Message,e);}
    throw new IOException("Task setup failed; previous task actions restored. "+e.Message,e);
   }
  }
 }
}
