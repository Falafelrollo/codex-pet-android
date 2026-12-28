package de.rollo.rookcompanion;
import java.net.URI;
final class PcPairingPolicy {
 static boolean valid(String url,String token){
  try{URI u=URI.create(url);String h=u.getHost();return "https".equals(u.getScheme())&&h!=null&&h.toLowerCase(java.util.Locale.ROOT).endsWith(".ts.net")&&u.getPort()==8443&&"/v1/status".equals(u.getPath())&&u.getUserInfo()==null&&u.getQuery()==null&&u.getFragment()==null&&token.matches("[A-Za-z0-9_-]{43}");}catch(Exception e){return false;}
 }
}
