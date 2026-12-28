package de.rollo.rookcompanion;
import java.net.URI;
final class UpdatePolicy {
 static final String REPO="https://github.com/Falafelrollo/codex-pet-android";
 static final String META=REPO+"/releases/latest/download/update.json";
 static String apkUrl(String version){if(version==null||!version.matches("[0-9]+[.][0-9]+(?:[.][0-9]+)?"))throw new IllegalArgumentException("Invalid version");return REPO+"/releases/download/v"+version+"/Codex-Pet-Companion.apk";}
 static boolean allowedRedirect(String url){
  try{URI u=URI.create(url);String host=u.getHost();return "https".equals(u.getScheme())&&u.getUserInfo()==null&&u.getPort()==-1&&("github.com".equals(host)||"release-assets.githubusercontent.com".equals(host)||"objects.githubusercontent.com".equals(host));}catch(Exception e){return false;}
 }
 static boolean valid(int installed,int next,long bytes,String sha){return next>installed&&bytes>0&&bytes<=32L*1024*1024&&sha!=null&&sha.matches("[a-f0-9]{64}");}
}
