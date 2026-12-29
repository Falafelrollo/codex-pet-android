package de.rollo.rookcompanion;

public class AppSwitchPolicyTest {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 public static void main(String[] args){
  AppSwitchPolicy p=new AppSwitchPolicy();
  check(p.target().equals(AppSwitchPolicy.CHATGPT),"missing events opens chat");
  p.resumed("example.reader",true);
  check(p.target().equals(AppSwitchPolicy.CHATGPT),"reader opens chat");
  p.resumed(AppSwitchPolicy.CHATGPT,false);
  check(p.returning()&&p.target().equals("example.reader"),"chat returns to reader");
  p.resumed(AppSwitchPolicy.CHATGPT,false);
  check(p.target().equals("example.reader"),"chat activity changes retain previous");
  p.resumed("example.home",false);
  check(!p.returning()&&p.target().equals(AppSwitchPolicy.CHATGPT),"home opens chat");
  p.resumed("example.companion",false);
  p.resumed(AppSwitchPolicy.CHATGPT,false);
  check(p.target().equals("example.reader"),"excluded apps not selected");
  p.resumed("example.browser",true);
  p.resumed(AppSwitchPolicy.CHATGPT,false);
  check(p.target().equals("example.browser"),"most recent eligible app");
  p.resumed("example.permission",false);
  p.resumed(AppSwitchPolicy.CHATGPT,false);
  check(p.target().equals("example.browser"),"permission dialogs excluded");
  AppSwitchPolicy empty=new AppSwitchPolicy();
  empty.resumed(AppSwitchPolicy.CHATGPT,false);
  check(empty.returning()&&empty.target().isEmpty(),"no previous app safely stays");
  System.out.println("App switch policy tests passed");
 }
}
