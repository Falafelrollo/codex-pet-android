package de.rollo.rookcompanion;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Process;
import java.util.HashSet;
import java.util.Set;

/** Usage Access is optional. Only invoked after a long hold; nothing is persisted or sent. */
final class AppSwitch {
 static final String ENABLED="hold_switch_back";
 static boolean allowed(Context c){
  try{
   AppOpsManager a=c.getSystemService(AppOpsManager.class);
   return a!=null&&(Build.VERSION.SDK_INT>=29?
       a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName()):
       a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName()))==AppOpsManager.MODE_ALLOWED;
  }catch(RuntimeException e){return false;}
 }
 static AppSwitchPolicy recent(Context c){
  AppSwitchPolicy result=new AppSwitchPolicy();
  if(!allowed(c))return result;
  try{
   UsageStatsManager manager=c.getSystemService(UsageStatsManager.class);
   if(manager==null)return result;
   PackageManager pm=c.getPackageManager();
   Set<String> homes=new HashSet<>();
   Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
   for(ResolveInfo info:pm.queryIntentActivities(home,0))if(info.activityInfo!=null)homes.add(info.activityInfo.packageName);
   ResolveInfo resolved=pm.resolveActivity(home,PackageManager.MATCH_DEFAULT_ONLY);
   if(resolved!=null&&resolved.activityInfo!=null)homes.add(resolved.activityInfo.packageName);
   Set<String> excluded=new HashSet<>(homes);
   excluded.add(c.getPackageName());excluded.add("android");excluded.add("com.android.systemui");
   excluded.add("com.android.permissioncontroller");excluded.add("com.google.android.permissioncontroller");
   // The app does not read activity names, notification contents or any screen data.
   // Keep only the two packages needed to choose a destination. Only query on a hold.
   long now=System.currentTimeMillis();
   // Start with a short recent interval. Consult older events only when a
   // long foreground session left no usable recent destination.
   for(long horizon:new long[]{10L*60*1000,2L*60*60*1000,24L*60*60*1000}){
    result=scan(manager,pm,excluded,now-horizon,now);
    if(result.hasCurrent()&&(!result.returning()||!result.target().isEmpty()))return result;
   }
  }catch(RuntimeException ignored){return new AppSwitchPolicy();}
  return result;
 }
 private static AppSwitchPolicy scan(UsageStatsManager manager,PackageManager pm,Set<String> excluded,long begin,long end){
   AppSwitchPolicy result=new AppSwitchPolicy();
   UsageEvents events=manager.queryEvents(begin,end);
   if(events==null)return result;
   UsageEvents.Event event=new UsageEvents.Event();
   // Only check launchability once per distinct package in this transient query.
   Set<String> launchable=new HashSet<>(),unlaunchable=new HashSet<>();
   while(events.hasNextEvent()){
    if(!events.getNextEvent(event)||event.getEventType()!=UsageEvents.Event.MOVE_TO_FOREGROUND)continue;
    String pkg=event.getPackageName();
    if(pkg==null||pkg.isEmpty())continue;
    boolean eligible=false;
    if(!excluded.contains(pkg)&&!AppSwitchPolicy.CHATGPT.equals(pkg)){
     if(!launchable.contains(pkg)&&!unlaunchable.contains(pkg)){
      if(pm.getLaunchIntentForPackage(pkg)!=null)launchable.add(pkg);else unlaunchable.add(pkg);
     }
     eligible=launchable.contains(pkg);
    }
    result.resumed(pkg,eligible);
   }
  return result;
 }
}
