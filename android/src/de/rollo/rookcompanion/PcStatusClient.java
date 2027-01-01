package de.rollo.rookcompanion;
import android.content.SharedPreferences;
import java.net.*;
import java.io.*;
import org.json.JSONObject;
final class PcStatusClient {
 static boolean valid(String url,String token){return PcPairingPolicy.valid(url,token);}
 static final class Result {
  final PetModel.State state,reaction;final String caption,reactionId;
  Result(PetModel.State state,String activity,String detail,String reaction,String id){this.state=PetModel.activityState(state,activity);caption=PetModel.statusCaption(state,activity,detail);this.reaction=PetModel.reactionState(reaction);this.reactionId=PetModel.validReactionId(id)?id:"";}
 }
 static String resync(String url,String token)throws Exception{
  if(!valid(url,token))return "unavailable";
  URI base=URI.create(url);
  JSONObject response=pingRequest(base.resolve("/v1/resync"),token,true);
  String state=response.optString("state","");
  if("disabled".equals(state))return "unsupported"; // Older status bridge: ordinary GET still works.
  if(!"queued".equals(state))return "unavailable";
  String id=response.optString("id","");
  if(!id.matches("[A-Za-z0-9_-]{22}"))return "unavailable";
  return ResyncPolicy.await(()->pingRequest(base.resolve("/v1/resync/"+id),token,false).optString("state",""),
      android.os.SystemClock::elapsedRealtime,Thread::sleep);
 }
 static String ping(String url,String token)throws Exception{
  if(!valid(url,token))return "needs_pairing";
  URI base=URI.create(url);
  JSONObject response=pingRequest(base.resolve("/v1/ping"),token,true);
  String state=response.optString("state","");
  if(!"queued".equals(state))return state;
  String id=response.optString("id","");
  if(!id.matches("[A-Za-z0-9_-]{22}"))return "unconfirmed";
  // Only retry reads for this fixed request, never repeat the POST.
  return PingWaitPolicy.await(() -> pingRequest(base.resolve("/v1/ping/"+id),token,false).optString("state",""),
      android.os.SystemClock::elapsedRealtime,Thread::sleep);
 }
 private static JSONObject pingRequest(URI uri,String token,boolean post)throws Exception{
  HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(4000);c.setReadTimeout(4000);c.setRequestProperty("Authorization","Bearer "+token);
  try{
   if(post){c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(0);try(OutputStream out=c.getOutputStream()){}}
   int code=c.getResponseCode();
   if(code==404)return new JSONObject().put("state",post?"disabled":"unconfirmed");
   if(code==429)return new JSONObject().put("state","cooldown");
   if(code==410)return new JSONObject().put("state","expired");
   if(code!=200&&code!=202)throw new IOException("PC ping unavailable");
   ByteArrayOutputStream b=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] a=new byte[128];int n;while((n=in.read(a))!=-1){if(b.size()+n>1024)throw new IOException("Ping response too large");b.write(a,0,n);}}
   JSONObject j=new JSONObject(b.toString("UTF-8"));if(j.getInt("v")!=1)throw new IOException("Invalid response");return j;
  }finally{c.disconnect();}
 }
 static Result fetch(String url,String token)throws Exception{
  if(!valid(url,token))throw new IOException("Invalid pairing");
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(4000);c.setReadTimeout(4000);c.setRequestProperty("Authorization","Bearer "+token);
  try{if(c.getResponseCode()!=200)throw new IOException("PC not available");
   ByteArrayOutputStream b=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] a=new byte[128];int n;while((n=in.read(a))!=-1){if(b.size()+n>1024)throw new IOException("Status too large");b.write(a,0,n);}}
   JSONObject j=new JSONObject(b.toString("UTF-8"));if(j.getInt("v")!=1)throw new IOException("Invalid status");
   PetModel.State state;switch(j.getString("state")){case "working":state=PetModel.State.WORKING;break;case "waiting":state=PetModel.State.WAITING;break;case "ready":state=PetModel.State.FINISHED;break;case "interrupted":state=PetModel.State.FAILED;break;case "idle":state=PetModel.State.IDLE;break;default:throw new IOException("Unknown status");}
   return new Result(state,j.optString("activity",""),j.optString("detail",""),j.optString("reaction",""),j.optString("reaction_id",""));
  }finally{c.disconnect();}
 }
}
