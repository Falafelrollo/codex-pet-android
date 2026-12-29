package de.rollo.rookcompanion;

/** Reduce recent foreground events to the current app and last eligible non-chat app. */
final class AppSwitchPolicy {
 static final String CHATGPT="com.openai.chatgpt";
 private String current="",previous="";
 void resumed(String pkg,boolean eligible){
  if(pkg==null||pkg.isEmpty())return;
  current=pkg;
  if(eligible&&!CHATGPT.equals(pkg))previous=pkg;
 }
 String target(){
  if(!CHATGPT.equals(current))return CHATGPT;
  return previous;
 }
 boolean hasCurrent(){return !current.isEmpty();}
 boolean returning(){return CHATGPT.equals(current);}
}
