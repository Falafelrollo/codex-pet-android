package de.rollo.rookcompanion;
final class NotificationPolicy {
 static final String CHATGPT="com.openai.chatgpt";
 static boolean react(String pkg,boolean ongoing,boolean summary,long posted,long now){
  return CHATGPT.equals(pkg)&&!ongoing&&!summary&&posted>0&&posted<=now+5000&&now-posted<=30000;
 }
}
