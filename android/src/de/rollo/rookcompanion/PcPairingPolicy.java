package de.rollo.rookcompanion;
import java.net.URI;
import java.io.*;
final class PcPairingPolicy {
 static byte[] readPairing(InputStream in)throws IOException{
  if(in==null)throw new IOException("Pairing file unavailable");
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[256];int n;
  while((n=in.read(buffer,0,Math.min(buffer.length,4097-bytes.size())))!=-1){
   if(n==0||bytes.size()+n>4096)throw new IOException("Invalid pairing file size");
   bytes.write(buffer,0,n);
  }
  return bytes.toByteArray();
 }
 static boolean valid(String url,String token){
  try{URI u=URI.create(url);String h=u.getHost();return "https".equals(u.getScheme())&&h!=null&&h.toLowerCase(java.util.Locale.ROOT).endsWith(".ts.net")&&u.getPort()==8443&&"/v1/status".equals(u.getPath())&&u.getUserInfo()==null&&u.getQuery()==null&&u.getFragment()==null&&token.matches("[A-Za-z0-9_-]{43}");}catch(Exception e){return false;}
 }
}
