package de.rollo.rookcompanion;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.util.DisplayMetrics;
import java.util.Random;
public final class PetOverlayService extends Service {
 static final String SHOW="show",HIDE="hide",PREFS="pet_settings";
 static volatile boolean running;
 private static PetOverlayService instance;
 static void notificationReaction(){PetOverlayService s=instance;if(s!=null)s.h.post(()->{if(s.attached&&s.screen&&!s.touching&&s.prefs.getBoolean("chat_notifications",false)){s.endWalk();s.pet.play(PetModel.State.WAVE,3);s.scheduleRoam();}});}
 private static final String CHANNEL="rook_overlay";private static final int NOTICE=12;
 private WindowManager windows;private WindowManager.LayoutParams layout;private PetView pet;
 private SharedPreferences prefs;private boolean attached,screen=true,dragging,touching,walk=false;
 private int maxX,maxY,downX,downY;private float rawX,rawY;private long walkAt;private int walkFrom,walkTo;
 private final Handler h=new Handler(Looper.getMainLooper());private final Random random=new Random();
 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private final Runnable hold=()->{if(touching&&!dragging){saveLocation();stopSelf();}};
 private final Runnable roam=new Runnable(){public void run(){
  if(!attached||!screen||!prefs.getBoolean("roam",false))return;
  if(!touching&&prefs.getBoolean("animate",true)){
   walkFrom=layout.x;walkTo=PetModel.clamp(layout.x+(random.nextBoolean()?1:-1)*dp(64+random.nextInt(72)),maxX);
   if(walkTo==walkFrom)walkTo=PetModel.clamp(layout.x+(layout.x<=maxX/2?dp(90):-dp(90)),maxX);
   if(walkTo!=walkFrom){walk=true;walkAt=SystemClock.uptimeMillis();pet.setBase(walkTo>walkFrom?PetModel.State.WALK_RIGHT:PetModel.State.WALK_LEFT);h.post(step);}
  }
  h.postDelayed(this,14000+random.nextInt(11000));
 }};
 private final Runnable step=new Runnable(){public void run(){
  if(!attached||!walk||touching||!screen){endWalk();return;}
  float f=Math.min(1,(SystemClock.uptimeMillis()-walkAt)/1200f);layout.x=PetModel.clamp(Math.round(walkFrom+(walkTo-walkFrom)*f),maxX);
  move();if(f<1)h.postDelayed(this,50);else{endWalk();saveLocation();}
 }};
 private final SharedPreferences.OnSharedPreferenceChangeListener settings=(p,k)->h.post(()->{if(attached){if("size".equals(k)){endWalk();fit(true);}if("atlas_revision".equals(k))pet.reload();if("demo".equals(k)||"animate".equals(k)||"roam".equals(k)){endWalk();applySettings();}}});
 private final BroadcastReceiver display=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
  screen=Intent.ACTION_SCREEN_ON.equals(i.getAction());if(pet!=null)pet.setRenderEnabled(screen);
  if(!screen){h.removeCallbacks(roam);endWalk();}else scheduleRoam();
 }};
 @Override public void onCreate(){super.onCreate();prefs=getSharedPreferences(PREFS,MODE_PRIVATE);
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Rook floating pet",NotificationManager.IMPORTANCE_LOW));
  prefs.registerOnSharedPreferenceChangeListener(settings);
  IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);registerReceiver(display,f);
  screen=getSystemService(PowerManager.class).isInteractive();
 }
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null||HIDE.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
  PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  PendingIntent hide=PendingIntent.getService(this,2,new Intent(this,PetOverlayService.class).setAction(HIDE),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  startForeground(NOTICE,new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_view)
    .setContentTitle("Rook is floating").setContentText("Tap for settings, or hold the pet to hide.").setContentIntent(open)
    .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Hide pet",hide).build()).setOngoing(true).setOnlyAlertOnce(true).build());
  if(attached)return START_NOT_STICKY;
  if(!Settings.canDrawOverlays(this)||SpriteAtlas.get(this)==null){stopSelf();return START_NOT_STICKY;}
  try{
   windows=getSystemService(WindowManager.class);pet=new PetView(this);
   layout=new WindowManager.LayoutParams(dp(80),dp(87),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
       WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
   layout.gravity=Gravity.TOP|Gravity.LEFT;layout.setTitle("Rook floating companion");
   fit(false);pet.setOnTouchListener((v,e)->touch(e));windows.addView(pet,layout);attached=true;running=true;instance=this;
   pet.setRenderEnabled(screen);applySettings();pet.play(PetModel.State.WAVE,1);
  }catch(Exception e){stopSelf();}
  return START_NOT_STICKY;
 }
 private void fit(boolean update){
  DisplayMetrics m=new DisplayMetrics();windows.getDefaultDisplay().getMetrics(m);
  int width=dp(PetModel.size(prefs.getInt("size",80))),height=Math.round(width*208f/192f);
  layout.width=width;layout.height=height;maxX=Math.max(0,m.widthPixels-width-dp(4));maxY=Math.max(0,m.heightPixels-height-dp(12));
  layout.x=PetModel.fromRatio(prefs.getFloat("x",.95f),maxX);layout.y=PetModel.fromRatio(prefs.getFloat("y",.35f),maxY);if(update)move();
 }
 private boolean touch(MotionEvent e){
  switch(e.getActionMasked()){
   case MotionEvent.ACTION_DOWN:
    endWalk();touching=true;dragging=false;rawX=e.getRawX();rawY=e.getRawY();downX=layout.x;downY=layout.y;h.postDelayed(hold,ViewConfiguration.getLongPressTimeout()+200);return true;
   case MotionEvent.ACTION_MOVE:
    float dx=e.getRawX()-rawX,dy=e.getRawY()-rawY;
    if(!dragging&&(Math.abs(dx)>dp(5)||Math.abs(dy)>dp(5))){dragging=true;h.removeCallbacks(hold);pet.clearTemporary();}
    if(dragging){layout.x=PetModel.clamp(downX+Math.round(dx),maxX);layout.y=PetModel.clamp(downY+Math.round(dy),maxY);
     if(Math.abs(dx)>dp(3))pet.setBase(dx>0?PetModel.State.WALK_RIGHT:PetModel.State.WALK_LEFT);move();}
    return true;
   case MotionEvent.ACTION_UP:
    h.removeCallbacks(hold);if(touching&&!dragging)pet.play(random.nextBoolean()?PetModel.State.WAVE:PetModel.State.JUMP,1);
    touching=false;dragging=false;saveLocation();pet.setBase(demo());scheduleRoam();return true;
   case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_POINTER_DOWN:
    h.removeCallbacks(hold);touching=false;dragging=false;saveLocation();pet.setBase(demo());return true;
   default:return true;
  }
 }
 private PetModel.State demo(){return PetModel.fromIndex(prefs.getInt("demo",0));}
 private void move(){if(attached)try{windows.updateViewLayout(pet,layout);}catch(Exception e){stopSelf();}}
 private void saveLocation(){if(layout!=null)prefs.edit().putFloat("x",PetModel.ratio(layout.x,maxX)).putFloat("y",PetModel.ratio(layout.y,maxY)).apply();}
 private void endWalk(){walk=false;h.removeCallbacks(step);if(pet!=null)pet.setBase(demo());}
 private void applySettings(){pet.setAnimate(prefs.getBoolean("animate",true));pet.setBase(demo());scheduleRoam();}
 private void scheduleRoam(){h.removeCallbacks(roam);if(attached&&screen&&prefs.getBoolean("roam",false)&&prefs.getBoolean("animate",true))h.postDelayed(roam,12000);}
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(attached){endWalk();fit(true);}}
 @Override public void onDestroy(){
  running=false;if(instance==this)instance=null;h.removeCallbacksAndMessages(null);if(attached){saveLocation();try{windows.removeViewImmediate(pet);}catch(Exception ignored){}attached=false;}
  if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(settings);try{unregisterReceiver(display);}catch(Exception ignored){}stopForeground(true);super.onDestroy();
 }
}
