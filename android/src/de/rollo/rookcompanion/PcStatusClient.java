package de.rollo.rookcompanion;
import android.content.SharedPreferences;
import java.net.*;
import java.io.*;
import org.json.JSONObject;
final class PcStatusClient {
 static boolean valid(String url,String token){return PcPairingPolicy.valid(url,token);}
 static final class Result {
  final PetModel.State state;final String caption;
  Result(PetModel.State state,String activity,String detail){this.state=state;caption=PetModel.statusCaption(state,activity,detail);}
 }
 static Result fetch(String url,String token)throws Exception{
  if(!valid(url,token))throw new IOException("Invalid pairing");
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(4000);c.setReadTimeout(4000);c.setRequestProperty("Authorization","Bearer "+token);
  try{if(c.getResponseCode()!=200)throw new IOException("PC not available");
   ByteArrayOutputStream b=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] a=new byte[128];int n;while((n=in.read(a))!=-1){if(b.size()+n>1024)throw new IOException("Status too large");b.write(a,0,n);}}
   JSONObject j=new JSONObject(b.toString("UTF-8"));if(j.getInt("v")!=1)throw new IOException("Invalid status");
   PetModel.State state;switch(j.getString("state")){case "working":state=PetModel.State.WORKING;break;case "waiting":state=PetModel.State.WAITING;break;case "ready":state=PetModel.State.WAVE;break;case "interrupted":state=PetModel.State.FAILED;break;case "idle":state=PetModel.State.IDLE;break;default:throw new IOException("Unknown status");}
   return new Result(state,j.optString("activity",""),j.optString("detail",""));
  }finally{c.disconnect();}
 }
}
