using System;
using System.Collections.Generic;
using System.IO;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;

namespace RookTray {
 /** One fixed local request queue fed by the authenticated opt-in bridge. */
 internal sealed class Remote {
  private readonly string root;private readonly Manager manager;
  private readonly Func<PcManifest> check;
  private readonly Func<PcManifest,PcPackage> fetch;
  public Remote(string root,Manager manager,Func<PcManifest> check=null,Func<PcManifest,PcPackage> fetch=null){
   this.root=root;this.manager=manager;this.check=check??Channel.Check;this.fetch=fetch??Channel.Fetch;
  }
  private Dictionary<string,object> Read(string name){string path=Path.Combine(root,name);Policy.CheckNoReparse(path);return File.Exists(path)?Policy.Json(path,1024):new Dictionary<string,object>();}
  private void Record(string id,string state,int version=0,string hash=null){
   var value=new Dictionary<string,object>{{"id",id},{"state",state},{"time",Policy.UnixNow()}};
   if(version>0)value["version"]=version;if(hash!=null)value["manifestSha256"]=hash;
   WriteAtomic("pc-update-result.json",value);
  }
  private void WriteAtomic(string name,Dictionary<string,object> value){
   byte[] bytes=Encoding.UTF8.GetBytes(new JavaScriptSerializer().Serialize(value));
   string path=Path.Combine(root,name),temp=Path.Combine(root,"."+name+"-"+Guid.NewGuid().ToString("N")+".tmp");
   Policy.CheckRoot(root);Policy.CheckNoReparse(path);
   try{
    using(var file=new FileStream(temp,FileMode.CreateNew,FileAccess.Write,FileShare.None)){file.Write(bytes,0,bytes.Length);file.Flush(true);}
    for(int attempt=0;;attempt++){
     try{if(File.Exists(path))File.Replace(temp,path,null);else File.Move(temp,path);break;}
     catch(IOException){if(attempt==4)throw;Thread.Sleep(60);}
    }
   }finally{if(File.Exists(temp))File.Delete(temp);}
  }
  private void Heartbeat(){WriteAtomic("pc-update-manager.json",new Dictionary<string,object>{{"v",1},{"time",Policy.UnixNow()}});}
  public void ClearHeartbeat(){
   try{string path=Path.Combine(root,"pc-update-manager.json");Policy.CheckRoot(root);Policy.CheckNoReparse(path);if(File.Exists(path))File.Delete(path);}catch{}
  }
  private static bool Id(string s){return s!=null&&Regex.IsMatch(s,@"\A[A-Za-z0-9_-]{22}\z");}
  private static bool Hash(string s){return s!=null&&Regex.IsMatch(s,@"\A[a-f0-9]{64}\z");}
  public string Poll(){
   if(!manager.UpdatesEnabled()){ClearHeartbeat();return null;}
   string id=null;bool claimed=false;
   try{
    Heartbeat();
    var req=Read("pc-update-request.json");id=Policy.Field(req,"id");string kind=Policy.Field(req,"kind");
    if(!Id(id)||(kind!="check"&&kind!="install")||req.Count!=(kind=="check"?3:5))return null;
    double created=Convert.ToDouble(req["time"],System.Globalization.CultureInfo.InvariantCulture),age=Policy.UnixNow()-created;
    if(Double.IsNaN(age)||age<0)return null;
    if(Policy.Field(Read("pc-update-result.json"),"id")==id)return null; // No retry after an uncertain claim.
    double ttl=kind=="check"?45:120;
    if(age>ttl){Record(id,"expired");return "Phone update request expired.";}
    int expected=0;string digest=null;
    if(kind=="install"){
     object value=req["version"];if(!(value is int))return null;expected=(int)value;digest=Policy.Field(req,"manifestSha256");
     if(expected<1||expected>1000000||!Hash(digest))return null;
    }
    Record(id,"processing");claimed=true;
    int installed=manager.PcVersion();
    if(kind=="install"&&Health.ActivePing(root)){Record(id,"busy");return "Phone update deferred while a pet refresh is active.";}
    PcManifest manifest=check();
    if(kind=="check"){
     if(manifest.Version<Channel.BundledVersion&&manifest.Version>installed){Record(id,"unavailable");return "The signed channel is older than this tray manager.";}if(manifest.Version<=installed){Record(id,"up_to_date",installed);return "Phone PC update check: current.";}
     Record(id,"available",manifest.Version,manifest.EnvelopeHash);return "Signed PC update v"+manifest.Version+" available.";
    }
    if(manifest.Version!=expected||manifest.EnvelopeHash!=digest||manifest.Version<=installed){
     Record(id,"unconfirmed");return "Phone update not installed: channel changed or version is not newer.";
    }
    PcPackage package=fetch(manifest);
    if(Policy.UnixNow()-created>ttl){Record(id,"expired");return "Phone update expired before any PC changes.";}
    if(Health.ActivePing(root)){Record(id,"busy");return "Phone update deferred while a pet refresh is active.";}
    manager.InstallVerified(package);
    Record(id,"installed",manifest.Version);return "Signed PC update v"+manifest.Version+" installed; pairing retained.";
   }catch(Exception e){
    if(claimed&&Id(id)){try{Record(id,"failed");}catch{}}
    return "Phone PC update did not finish: "+e.Message;
   }finally{try{if(manager.UpdatesEnabled())Heartbeat();else ClearHeartbeat();}catch{}}
  }
 }
}
