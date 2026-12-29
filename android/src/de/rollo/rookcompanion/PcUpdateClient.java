package de.rollo.rookcompanion;

import java.io.*;
import java.net.*;
import org.json.JSONObject;

final class PcUpdateClient {
 static final class Offer {
  final String url,token,id,digest;final int version;
  Offer(String u,String t,String i,int v,String d){url=u;token=t;id=i;version=v;digest=d;}
  boolean matches(String u,String t){return url.equals(u)&&token.equals(t);}
 }
 static final class Result {
  final String state;final Offer offer;final int version;
  Result(String s,Offer o,int v){state=s;offer=o;version=v;}
 }
 private static Result state(String s){return new Result(s,null,0);}
 private static boolean id(String s){return s!=null&&s.matches("[A-Za-z0-9_-]{22}");}
 private static boolean hash(String s){return s!=null&&s.matches("[a-f0-9]{64}");}
 static Result check(String url,String token)throws Exception{
  if(!PcStatusClient.valid(url,token))return state("pair_first");
  return request(url,token,"/v1/pc-update/check",65000,true);
 }
 static Result install(Offer offer)throws Exception{
  if(offer==null||!PcStatusClient.valid(offer.url,offer.token)||!id(offer.id)||!hash(offer.digest)||offer.version<1||offer.version>1000000)return state("unconfirmed");
  return request(offer.url,offer.token,"/v1/pc-update/install/"+offer.id+"/"+offer.version+"/"+offer.digest,170000,false);
 }
 private static Result request(String url,String token,String path,long wait,boolean check)throws Exception{
  URI base=URI.create(url);
  JSONObject ack=exchange(base.resolve(path),token,true);
  String initial=ack.optString("state","");
  if(!"queued".equals(initial))return state(initial);
  String requestId=ack.optString("id","");
  if(!id(requestId))return state("unconfirmed");
  JSONObject result=PcUpdateWaitPolicy.await(()->exchange(base.resolve("/v1/pc-update/"+requestId),token,false),
    ()->android.os.SystemClock.elapsedRealtime(),ms->Thread.sleep(ms),j->{
     String s=j.optString("state","");
     return !("queued".equals(s)||"processing".equals(s)||"retry".equals(s));
    },wait);
  if(result==null)return state("unconfirmed");
  String s=result.optString("state","");
  if("available".equals(s)&&check){
   int version=result.optInt("version",0);String digest=result.optString("manifestSha256","");
   if(version<1||version>1000000||!hash(digest)||!requestId.equals(result.optString("id","")))return state("unconfirmed");
   return new Result(s,new Offer(url,token,requestId,version,digest),version);
  }
  if("installed".equals(s)||"up_to_date".equals(s)){
   int version=result.optInt("version",0);
   if(version<=0||version>1000000)return state("unconfirmed");
   return new Result(s,null,version);
  }
  return state(s);
 }
 private static JSONObject exchange(URI uri,String token,boolean post)throws Exception{
  HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection();c.setInstanceFollowRedirects(false);
  c.setConnectTimeout(4000);c.setReadTimeout(4000);c.setRequestProperty("Authorization","Bearer "+token);
  try{
   if(post){c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(0);try(OutputStream out=c.getOutputStream()){}}
   int code=c.getResponseCode();
   if(code==404)return new JSONObject().put("state",post?"disabled":"retry");
   if(code==429)return new JSONObject().put("state","busy");
   if(code==409)return new JSONObject().put("state","unconfirmed");
   if(code==410)return new JSONObject().put("state","expired");
   if(code==401)return new JSONObject().put("state","pair_first");
   if(code!=200&&code!=202&&code!=503)throw new IOException("PC updater unavailable.");
   ByteArrayOutputStream data=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[128];int n;while((n=in.read(b))!=-1){if(data.size()+n>1024)throw new IOException("PC update response too large");data.write(b,0,n);}}
   JSONObject j=new JSONObject(data.toString("UTF-8"));if(j.getInt("v")!=1)throw new IOException("Invalid PC update response");return j;
  }finally{c.disconnect();}
 }
 static String failure(String state){
  if("manager_offline".equals(state))return "The Windows tray manager is not ready. Open it on the PC and leave it running, then check again.";
  if("disabled".equals(state))return "Enable signed phone updates in the Windows tray manager first.";
  if("busy".equals(state))return "The PC is handling another update or refresh. Try again after it completes.";
  if("pair_first".equals(state))return "Pair with the PC first or check its pairing file.";
  if("expired".equals(state)||"unconfirmed".equals(state))return "The result could not be confirmed. Keep the Windows tray manager running and check the PC version before retrying.";
  if("failed".equals(state)||"unavailable".equals(state))return "The PC update was not completed. Check the Windows tray manager for details.";
  return "Could not reach the PC updater. Keep the Windows tray manager running.";
 }
}
