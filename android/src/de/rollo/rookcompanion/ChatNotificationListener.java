package de.rollo.rookcompanion;
import android.app.Notification;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.app.NotificationManager;
import android.os.SystemClock;
final public class ChatNotificationListener extends NotificationListenerService {
 private long last=-30000;
 static boolean allowed(android.content.Context c){
  ComponentName component=new ComponentName(c,ChatNotificationListener.class);
  if(android.os.Build.VERSION.SDK_INT>=27)
   return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(component);
  // Android 8.0 does not expose the API 27 permission query. Read the
  // system setting instead, matching only this exact listener component.
  String enabled=android.provider.Settings.Secure.getString(c.getContentResolver(),"enabled_notification_listeners");
  return NotificationPolicy.enabledListener(enabled,component.flattenToString(),component.flattenToShortString());
 }
 @Override public void onNotificationPosted(StatusBarNotification sbn){
  if(sbn==null||!NotificationPolicy.CHATGPT.equals(sbn.getPackageName()))return;
  SharedPreferences p=getSharedPreferences(PetOverlayService.PREFS,MODE_PRIVATE);
  if(!p.getBoolean("chat_notifications",false)||!PetOverlayService.running)return;
  Notification n=sbn.getNotification();if(n==null)return;
  if(!NotificationPolicy.react(sbn.getPackageName(),sbn.isOngoing(),(n.flags&Notification.FLAG_GROUP_SUMMARY)!=0,sbn.getPostTime(),System.currentTimeMillis()))return;
  long now=SystemClock.elapsedRealtime();if(now-last<4000)return;last=now;
  // No notification title, body, extras or conversation data are read or stored.
  PetOverlayService.notificationReaction();
 }
}
