using System;
using System.Collections.Generic;
using System.IO;
using System.Net;
using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using System.Text.RegularExpressions;
using System.Web.Script.Serialization;

namespace RookTray {
 internal sealed class PcManifest {
  public int Version,Size;public string Hash,EnvelopeHash;
  public Dictionary<string,string> Files;
  public byte[] Envelope;
 }
 internal sealed class PcPackage {
  public PcManifest Manifest;public Dictionary<string,byte[]> Files;
 }
 internal static class Channel {
  public const int BundledVersion=15;
  public const string Id="rook-companion-pc-v1",InstalledName="pc-release.json";
  public const string ManifestUrl="https://github.com/Falafelrollo/codex-pet-android/releases/download/pc-channel/pc-update.json";
  public const int ManifestLimit=16384,BundleLimit=1024*1024;
  private static Dictionary<string,object> Object(byte[] bytes){
   return new JavaScriptSerializer().Deserialize<Dictionary<string,object>>(new UTF8Encoding(false,true).GetString(bytes));
  }
  private static void Fields(Dictionary<string,object> obj,params string[] names){
   if(obj==null||obj.Count!=names.Length)throw new IOException("Unexpected signed channel fields.");
   foreach(string name in names)if(!obj.ContainsKey(name))throw new IOException("Missing signed channel field.");
  }
  private static int Int(Dictionary<string,object> d,string name){
   object value=d[name];if(!(value is int))throw new IOException("Invalid channel number.");return (int)value;
  }
  private static string Text(Dictionary<string,object> d,string key) {
   string value=Policy.Field(d,key);if(value==null)throw new IOException("Invalid channel text.");return value;
  }
  private static string Hash(Dictionary<string,object> d,string key){
   string value=Text(d,key);if(!Regex.IsMatch(value,@"\A[a-f0-9]{64}\z"))throw new IOException("Invalid channel checksum.");return value;
  }
  public static PcManifest Parse(byte[] envelope,byte[] certificate=null) {
   if(envelope==null||envelope.Length>ManifestLimit)throw new IOException("Manifest too large.");
   var outer=Object(envelope);Fields(outer,"payload","signature");
   byte[] payload=Convert.FromBase64String(Text(outer,"payload")),signature=Convert.FromBase64String(Text(outer,"signature"));
   if(payload.Length>8192||signature.Length<256||signature.Length>512)throw new IOException("Invalid manifest signature size.");
   using(var cert=new X509Certificate2(certificate??Convert.FromBase64String(ReleaseKey.CertificateBase64)))
   using(var rsa=cert.PublicKey.Key as RSACryptoServiceProvider){
    if(rsa==null||rsa.KeySize<2048||!rsa.VerifyData(payload,CryptoConfig.MapNameToOID("SHA256"),signature))throw new IOException("Manifest signature verification failed.");
   }
   var data=Object(payload);Fields(data,"channel","version","bundleSize","bundleSha256","files");
   if(Text(data,"channel")!=Id)throw new IOException("Unexpected PC update channel.");
   int version=Int(data,"version"),size=Int(data,"bundleSize");
   if(version<1||version>1000000||size<=0||size>BundleLimit)throw new IOException("Invalid PC version or bundle size.");
   var scripts=data["files"] as Dictionary<string,object>;Fields(scripts,Policy.ScriptNames);
   var hashes=new Dictionary<string,string>();
   foreach(string name in Policy.ScriptNames)hashes[name]=Hash(scripts,name);
   return new PcManifest{Version=version,Size=size,Hash=Hash(data,"bundleSha256"),Files=hashes,Envelope=(byte[])envelope.Clone(),EnvelopeHash=Policy.Digest(envelope)};
  }
  public static PcPackage Package(PcManifest manifest,byte[] bytes){
   if(bytes==null||bytes.Length!=manifest.Size||Policy.Digest(bytes)!=manifest.Hash)throw new IOException("PC bundle size or SHA-256 mismatch.");
   var package=Object(bytes);Fields(package,Policy.ScriptNames);
   var files=new Dictionary<string,byte[]>();
   foreach(string name in Policy.ScriptNames){
    byte[] content=Convert.FromBase64String(Text(package,name));
    if(content.Length==0||content.Length>256*1024||Policy.Digest(content)!=manifest.Files[name])throw new IOException("PC script checksum mismatch.");
    // The manager installs only these three named plain files, never paths from the package.
    new UTF8Encoding(false,true).GetString(content);files[name]=content;
   }
   return new PcPackage{Manifest=manifest,Files=files};
  }
  public static PcManifest Installed(string root){
   string path=Path.Combine(root,InstalledName);
   Policy.CheckNoReparse(path);return File.Exists(path)?Parse(Policy.ReadBounded(path,ManifestLimit)):null;
  }
  public static bool AllowedUrl(string address){
   Uri u;if(!Uri.TryCreate(address,UriKind.Absolute,out u)||u.Scheme!="https"||!u.IsDefaultPort||u.UserInfo.Length!=0)return false;
   return u.Host=="github.com"||u.Host=="release-assets.githubusercontent.com"||u.Host=="objects.githubusercontent.com";
  }
  // Framework 4.x compiled executables can default to old TLS even on Windows 10.
  // Limit this process's public channel fetches to TLS 1.2; no OS settings change.
  public static void UseModernTls(){ServicePointManager.SecurityProtocol=SecurityProtocolType.Tls12;}
  public static byte[] Download(string address,int limit){
   UseModernTls();
   for(int i=0;i<6;i++){
    if(!AllowedUrl(address))throw new IOException("Untrusted PC update redirect.");
    var request=(HttpWebRequest)WebRequest.Create(address);request.AllowAutoRedirect=false;
    request.Timeout=12000;request.ReadWriteTimeout=15000;request.UserAgent="RookCompanionTray";
    using(var response=(HttpWebResponse)request.GetResponse()){
     int code=(int)response.StatusCode;
     if(code>=300&&code<400){string next=response.Headers["Location"];if(String.IsNullOrEmpty(next))throw new IOException("Invalid PC update redirect.");address=new Uri(new Uri(address),next).AbsoluteUri;continue;}
     if(code!=200||response.ContentLength>limit)throw new IOException("PC update download unavailable.");
     using(var stream=response.GetResponseStream())return Policy.ReadBounded(stream,limit);
    }
   }
   throw new IOException("Too many PC update redirects.");
  }
  public static string BundleUrl(int version){
   if(version<1||version>1000000)throw new ArgumentException("Invalid PC version.");
   return "https://github.com/Falafelrollo/codex-pet-android/releases/download/pc-v"+version+"/Rook-PC-Update.json";
  }
  public static PcManifest Check(){return Parse(Download(ManifestUrl,ManifestLimit));}
  public static PcPackage Fetch(PcManifest manifest){return Package(manifest,Download(BundleUrl(manifest.Version),manifest.Size));}
 }
}
