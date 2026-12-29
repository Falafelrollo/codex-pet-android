package de.rollo.rookcompanion;
import android.content.Context;
import android.content.pm.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import org.json.JSONObject;
final class GitUpdater {
 static final class Release {final int code;final String version,sha;final long size;Release(int c,String v,String h,long s){code=c;version=v;sha=h;size=s;}}
 static int installed(Context c)throws Exception{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionCode;}
 static InputStream connect(String url)throws Exception{
  for(int i=0;i<6;i++){if(!UpdatePolicy.allowedRedirect(url))throw new IOException("Untrusted update address");HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setRequestProperty("User-Agent","CodexPetCompanion");int code=c.getResponseCode();
   if(code>=300&&code<400){String location=c.getHeaderField("Location");c.disconnect();if(location==null)throw new IOException("Invalid redirect");url=new URL(new URL(url),location).toString();continue;}
   if(code!=200){c.disconnect();throw new IOException("GitHub returned HTTP "+code);}
   return new FilterInputStream(c.getInputStream()){public void close()throws IOException{try{super.close();}finally{c.disconnect();}}};
  }throw new IOException("Too many redirects");
 }
 static Release check(Context c)throws Exception{
  ByteArrayOutputStream data=new ByteArrayOutputStream();try(InputStream in=connect(UpdatePolicy.META)){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(data.size()+n>16384)throw new IOException("Update metadata too large");data.write(b,0,n);}}
  JSONObject j=new JSONObject(data.toString("UTF-8"));int code=j.getInt("versionCode");if(code<=installed(c))return null;
  Release r=new Release(code,j.getString("versionName"),j.getString("sha256"),j.getLong("size"));UpdatePolicy.apkUrl(r.version);
  if(!UpdatePolicy.valid(installed(c),r.code,r.size,r.sha))throw new IOException("Invalid release metadata");return r;
 }
 static void download(Context c,Release r)throws Exception{
  File dest=new File(c.getCacheDir(),"verified-update.apk");
  MessageDigest digest=MessageDigest.getInstance("SHA-256");long size=0;
  File tmp=File.createTempFile("pending-update-",".apk",c.getCacheDir());
  try{
   try(InputStream in=connect(UpdatePolicy.apkUrl(r.version));OutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){size+=n;if(size>r.size)throw new IOException("Update size mismatch");digest.update(b,0,n);out.write(b,0,n);}}
   StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
   if(size!=r.size||!r.sha.equals(hex.toString()))throw new IOException("Update checksum mismatch");
   PackageManager pm=c.getPackageManager();PackageInfo current=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES),next=pm.getPackageArchiveInfo(tmp.getAbsolutePath(),PackageManager.GET_SIGNATURES);
   if(next==null||!c.getPackageName().equals(next.packageName)||next.versionCode!=r.code||next.versionCode<=current.versionCode||current.signatures==null||current.signatures.length!=1||next.signatures==null||next.signatures.length!=1||!current.signatures[0].equals(next.signatures[0]))throw new IOException("Update package or signing certificate mismatch");
   // Stage only a fully verified file, without deleting a previous valid APK first.
   try{Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
   catch(AtomicMoveNotSupportedException e){Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING);}
  }finally{if(tmp.exists())tmp.delete();}
 }
}
