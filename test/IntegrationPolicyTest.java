package de.rollo.rookcompanion;
final class IntegrationPolicyTest {
 public static void main(String[] args){
  long t=100000;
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
  assert UpdatePolicy.apkUrl("0.2").endsWith("/v0.2/Rook-Companion.apk");
  try{UpdatePolicy.apkUrl("../bad");throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("Notification isolation and update policy checks passed");
 }
}
