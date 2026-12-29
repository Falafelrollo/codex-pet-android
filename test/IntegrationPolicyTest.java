package de.rollo.rookcompanion;
final class IntegrationPolicyTest {
 public static void main(String[] args)throws Exception{
  long t=100000;
  String full="de.rollo.rookcompanion/de.rollo.rookcompanion.ChatNotificationListener",shortName="de.rollo.rookcompanion/.ChatNotificationListener";
  assert NotificationPolicy.enabledListener("other/.Listener:"+full,full,shortName);
  assert NotificationPolicy.enabledListener(shortName+":other/.Listener",full,shortName);
  assert !NotificationPolicy.enabledListener(null,full,shortName);
  assert !NotificationPolicy.enabledListener("other"+full+":"+shortName+"Fake",full,shortName);
  assert !NotificationPolicy.enabledListener("de.rollo.rookcompanion/.OtherListener",full,shortName);
  assert PcPairingPolicy.readPairing(new java.io.ByteArrayInputStream(new byte[4096])).length==4096;
  try{PcPairingPolicy.readPairing(new java.io.ByteArrayInputStream(new byte[4097]));throw new AssertionError("Oversized pairing accepted");}catch(java.io.IOException expected){}
  try{PcPairingPolicy.readPairing(null);throw new AssertionError("Missing input accepted");}catch(java.io.IOException expected){}
  assert NotificationPolicy.react("com.openai.chatgpt",false,false,t,t);
  assert !NotificationPolicy.react("com.android.messaging",false,false,t,t);
  assert !NotificationPolicy.react("com.openai.chatgpt",true,false,t,t);
  assert !NotificationPolicy.react("com.openai.chatgpt",false,true,t,t);
  assert !NotificationPolicy.react("com.openai.chatgpt",false,false,t-31000,t);
  assert UpdatePolicy.allowedRedirect(UpdatePolicy.META);
  assert UpdatePolicy.allowedRedirect("https://release-assets.githubusercontent.com/test");
  assert !UpdatePolicy.allowedRedirect("http://github.com/test");
  assert !UpdatePolicy.allowedRedirect("https://github.com.evil.example/test");
  assert !UpdatePolicy.allowedRedirect("https://evil@github.com/test");
  assert !UpdatePolicy.allowedRedirect("https://github.com:123/test");
  assert UpdatePolicy.valid(1,2,30000,"a".repeat(64));
  assert !UpdatePolicy.valid(2,1,30000,"a".repeat(64));
  assert !UpdatePolicy.valid(1,2,0,"a".repeat(64));
  assert !UpdatePolicy.valid(1,2,40000000,"a".repeat(64));
  assert !UpdatePolicy.valid(1,2,30000,"abc");
  assert UpdatePolicy.apkUrl("0.2").endsWith("/v0.2/Codex-Pet-Companion.apk");
  try{UpdatePolicy.apkUrl("../bad");throw new AssertionError();}catch(IllegalArgumentException expected){}
  String token="a".repeat(43);
  assert PcPairingPolicy.valid("https://pc.example.ts.net:8443/v1/status",token);
  assert !PcPairingPolicy.valid("https://pc.example.ts.net.evil.example:8443/v1/status",token);
  assert !PcPairingPolicy.valid("http://pc.example.ts.net:8443/v1/status",token);
  assert !PcPairingPolicy.valid("https://pc.example.ts.net:443/v1/status",token);
  assert !PcPairingPolicy.valid("https://pc.example.ts.net:8443/v1/status?x=y",token);
  assert !PcPairingPolicy.valid("https://pc.example.ts.net:8443/v1/status","wrong");
  System.out.println("Notification isolation and update policy checks passed");
 }
}
