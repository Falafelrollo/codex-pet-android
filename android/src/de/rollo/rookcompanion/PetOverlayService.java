package de.rollo.rookcompanion;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.widget.TextView;
import android.widget.Toast;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.util.DisplayMetrics;
import java.util.Random;
import java.util.concurrent.*;
public final class PetOverlayService extends Service {
 static final String SHOW="show",HIDE="hide",PREFS="pet_settings";
 static volatile boolean running,autoHidden;
 private static volatile PetOverlayService instance;
 static void notificationReaction(){PetOverlayService s=instance;if(s!=null)s.h.post(s::onChatNotification);}
 private boolean pendingNotification;
 private void onChatNotification(){
  if(!attached||!prefs.getBoolean("chat_notifications",false))return;
  if(!screen){if(autoHideEnabled())pendingNotification=true;return;}
  if(touching)return;
  if(!signalWake())return;
  endWalk();pet.play(PetModel.State.WAVE,3);scheduleRoam();
 }
 private static final String CHANNEL="rook_overlay";private static final int NOTICE=12;
 private WindowManager windows;private WindowManager.LayoutParams layout,bubbleLayout;private PetView pet;private TextView bubble;private boolean attentionDismissed,pcConnected;private int displayWidth,displayHeight;
 private SharedPreferences prefs;private boolean attached,screen=true,dragging,touching,walk=false,holdFired;
 private final ExecutorService pcIo=Executors.newSingleThreadExecutor(),switchIo=Executors.newSingleThreadExecutor(),pingIo=Executors.newSingleThreadExecutor();
 private boolean pingBusy;private long firstTap=-1;
 private long idleAt=SystemClock.uptimeMillis();
 private final Runnable sleepCheck=()->{
  if(!sleepEligible())return;
  if(PetVisibilityPolicy.hideDue(autoHideEnabled(),SystemClock.uptimeMillis()-idleAt,idleSeconds(),hideSeconds())){setAutoHidden(true);return;}
  pet.setBase(demo());scheduleSleep();
 };
 private int idleSeconds(){return prefs.getInt(PetVisibilityPolicy.IDLE_SECONDS,PetVisibilityPolicy.DEFAULT_IDLE_SECONDS);}
 private int hideSeconds(){return prefs.getInt(PetVisibilityPolicy.HIDE_SECONDS,PetVisibilityPolicy.DEFAULT_HIDE_SECONDS);}
 private boolean autoHideEnabled(){return prefs.getBoolean("pet_sleep",true)&&prefs.getBoolean("auto_hide_sleep",false);}
 private boolean sleepEligible(){return attached&&screen&&!autoHidden&&!touching&&!walk&&pet!=null&&prefs.getBoolean("pet_sleep",true)&&baseState()==PetModel.State.IDLE;}
 private void wakePet(){idleAt=SystemClock.uptimeMillis();scheduleSleep();if(pet!=null&&!touching&&!walk)pet.setBase(demo());}
 private boolean signalWake(){boolean wasHidden=autoHidden;if(wasHidden&&!setAutoHidden(false))return false;wakePet();if(wasHidden)scheduleRoam();return true;}
 private void scheduleSleep(){
  h.removeCallbacks(sleepCheck);
  if(!sleepEligible())return;
  long delay=PetVisibilityPolicy.nextDelay(autoHideEnabled(),SystemClock.uptimeMillis()-idleAt,idleSeconds(),hideSeconds());
  if(delay>=0)h.postDelayed(sleepCheck,delay);
 }
 // Auto-hide detaches ONLY the overlay window. The explicitly started service,
 // notification listener and PC polling keep running. Manual Hide still stops all of them.
 private boolean setAutoHidden(boolean hidden){
  if(!attached)return false;
  if(autoHidden==hidden)return true;
  try{
   if(hidden){saveLocation();pet.clearTemporary();pet.setRenderEnabled(false);removeAttention();windows.removeViewImmediate(pet);autoHidden=true;
    h.removeCallbacks(roam);h.removeCallbacks(step);h.removeCallbacks(sleepCheck);h.removeCallbacks(singleTap);firstTap=-1;
   }else{
    if(!Settings.canDrawOverlays(this)){stopSelf();return false;}
    fit(false);windows.addView(pet,layout);autoHidden=false;pet.setRenderEnabled(screen);
   }
   getSystemService(NotificationManager.class).notify(NOTICE,foregroundNotice());return true;
  }catch(RuntimeException e){stopSelf();return false;}
 }
 private final Runnable singleTap=()->{firstTap=-1;checkPcOnTap();};private int switchEpoch;private boolean switchBusy;
 private String pcCaption="";private boolean captionShown;
 private PetModel.State pcState=PetModel.State.IDLE;private boolean pcBusy,pcCheckRequested;private int pcEpoch,pcFailures;
 private final ResyncPolicy.Pending resyncRequests=new ResyncPolicy.Pending();
 static volatile String pcConnection="Not connected";
 private final Runnable pcPoll=new Runnable(){public void run(){
  if(!attached||!screen||!prefs.getBoolean("pc_status",false)||pcBusy)return;
  String url=prefs.getString("pc_url",""),key=prefs.getString("pc_token","");
  if(!PcStatusClient.valid(url,key)){resyncRequests.reset();pcConnection="Pair with PC first";pcCaption="Pair first";applyCaption();finishPcCheck("Pair with PC first");return;}
  int epoch=pcEpoch;boolean resync=resyncRequests.begin();pcBusy=true;pcIo.execute(()->{
   // A tap asks the PC watcher to sample immediately, then fetches the real
   // combined status even when an older/unavailable watcher cannot answer.
   String outcome="unavailable";if(resync)try{outcome=PcStatusClient.resync(url,key);}catch(Exception ignored){}
   PcStatusClient.Result state=null;try{state=PcStatusClient.fetch(url,key);}catch(Exception ignored){}
   PcStatusClient.Result result=state;String refresh=outcome;h.post(()->{pcBusy=false;if(resync)resyncRequests.finish();if(!attached)return;
    if(epoch==pcEpoch&&screen&&prefs.getBoolean("pc_status",false)){
     pcConnected=result!=null;pcConnection=result==null?"PC unavailable; retrying":"Connected to PC";pcFailures=result==null?Math.min(5,pcFailures+1):0;
     PetModel.State previous=pcState;pcState=result==null?PetModel.State.IDLE:result.state;pcCaption=result==null?"PC offline":result.caption;applyCaption();
     if(previous!=pcState){attentionDismissed=false;if(!autoHidden)wakePet();}
     if(PetVisibilityPolicy.statusWakes(result!=null,pcState,previous,autoHidden)&&!signalWake())return;
     if(pcState!=PetModel.State.IDLE&&walk&&!touching)endWalk();
     if(pcState==PetModel.State.WAITING&&previous!=pcState)pet.clearTemporary();
     updateAttention();if(resync)finishPcCheck(ResyncPolicy.label(result==null?null:result.state,refresh));
     if(!touching&&!walk){pet.setBase(demo());boolean reacted=false;
      if(result!=null&&pcState!=PetModel.State.WAITING&&result.reaction!=null&&!result.reactionId.isEmpty()&&!result.reactionId.equals(prefs.getString("last_reaction_id",""))){
       if(!signalWake())return;prefs.edit().putString("last_reaction_id",result.reactionId).apply();pet.play(result.reaction,3);scheduleRoam();reacted=true;
      }
      if(!reacted&&pcState==PetModel.State.FINISHED&&previous!=pcState)pet.play(PetModel.State.FINISHED,3);
     }
    }
    schedulePc(resyncRequests.waiting()?0:pcFailures==0?3000:Math.min(60000,3000L<<pcFailures));
   });
  });
 }};
 private void schedulePc(long delay){h.removeCallbacks(pcPoll);if(attached&&screen&&prefs.getBoolean("pc_status",false)&&!pcBusy)h.postDelayed(pcPoll,delay);}
 private void finishPcCheck(String message){if(pcCheckRequested){pcCheckRequested=false;if(screen&&attached)Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}}
 private void checkPcOnTap(){if(prefs.getBoolean("pc_status",false)){pcCheckRequested=true;pcFailures=0;resyncRequests.request();schedulePc(0);}}
 private void handleTap(){
  boolean linked=prefs.getBoolean("pc_status",false);
  pet.play(linked||random.nextBoolean()?PetModel.State.WAVE:PetModel.State.JUMP,1);
  if(!linked||!prefs.getBoolean("double_tap_ping",false)){firstTap=-1;h.removeCallbacks(singleTap);checkPcOnTap();return;}
  long now=SystemClock.elapsedRealtime();int window=ViewConfiguration.getDoubleTapTimeout();
  if(GesturePolicy.doubleTap(firstTap,now,window)){firstTap=-1;h.removeCallbacks(singleTap);pingRook();}
  else{firstTap=now;h.removeCallbacks(singleTap);h.postDelayed(singleTap,window);}
 }
 private void pingRook(){
  if(pingBusy)return;
  String url=prefs.getString("pc_url",""),key=prefs.getString("pc_token","");
  if(!PcStatusClient.valid(url,key)){Toast.makeText(this,"Pair with PC first",Toast.LENGTH_SHORT).show();return;}
  pingBusy=true;Toast.makeText(this,"Pinging your Dot...",Toast.LENGTH_SHORT).show();
  int epoch=pcEpoch;
  pingIo.submit(()->{String state;try{state=PcStatusClient.ping(url,key);}catch(Exception e){state="unconfirmed";}
   String result=state;h.post(()->{pingBusy=false;if(!attached||epoch!=pcEpoch)return;Toast.makeText(this,PingFeedback.label(result),Toast.LENGTH_LONG).show();schedulePc(0);});});
 }
 private boolean captionEnabled(){return prefs.getBoolean("pc_status",false)&&prefs.getBoolean("status_caption",true);}
 private boolean captionVisible(){return captionEnabled()&&!pcCaption.isEmpty();}
 private void applyCaption(){
  if(pet==null||layout==null)return;
  boolean show=captionVisible();
  int spriteWidth=dp(PetModel.size(prefs.getInt("size",80)));int width=show?Math.max(spriteWidth,PetView.captionWidth(this,pcCaption)):spriteWidth;
  if(attached&&(show!=captionShown||width!=layout.width)){
   if(touching)return;
   // Resize only when a useful caption appears/disappears, preserving the pet center and top.
   int center=layout.x+layout.width/2,top=layout.y;
   fit(false);layout.x=PetModel.clamp(center-layout.width/2,maxX);layout.y=PetModel.clamp(top,maxY);move();
  }else if(show==captionShown)pet.setCaption(show?pcCaption:"");
 }
 private void resetPc(){idleAt=SystemClock.uptimeMillis();pcCaption="";pcCheckRequested=false;resyncRequests.reset();pcEpoch++;pcState=PetModel.State.IDLE;pcConnected=false;attentionDismissed=false;scheduleSleep();updateAttention();pcFailures=0;pcConnection=prefs.getBoolean("pc_status",false)?"Connecting to PC":"PC status off";if(attached)applyCaption();if(pet!=null&&!touching&&!walk)pet.setBase(demo());schedulePc(0);}
 private int maxX,maxY,downX,downY;private float rawX,rawY;private long walkAt;private int walkFrom,walkTo;
 private final Handler h=new Handler(Looper.getMainLooper());private final Random random=new Random();
 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private final Runnable hold=()->{
  if(!GesturePolicy.hold(touching,dragging,holdFired)||!attached||!screen)return;
  holdFired=true;saveLocation();touching=false;dragging=false;pet.setBase(demo());applyCaption();
  if(prefs.getBoolean("hold_opens_chatgpt",true)){holdChatGPT();scheduleRoam();}
  else stopSelf();
 };
 private final Runnable roam=new Runnable(){public void run(){
  if(!attached||autoHidden||!screen||!prefs.getBoolean("roam",false))return;
  if(!touching&&prefs.getBoolean("animate",true)&&demo()==PetModel.State.IDLE){
   walkFrom=layout.x;walkTo=PetModel.clamp(layout.x+(random.nextBoolean()?1:-1)*dp(64+random.nextInt(72)),maxX);
   if(walkTo==walkFrom)walkTo=PetModel.clamp(layout.x+(layout.x<=maxX/2?dp(90):-dp(90)),maxX);
   if(walkTo!=walkFrom){walk=true;walkAt=SystemClock.uptimeMillis();pet.setBase(walkTo>walkFrom?PetModel.State.WALK_RIGHT:PetModel.State.WALK_LEFT);h.post(step);}
  }
  h.postDelayed(this,14000+random.nextInt(11000));
 }};
 private final Runnable step=new Runnable(){public void run(){
  if(!attached||autoHidden||!walk||touching||!screen){endWalk();return;}
  float f=Math.min(1,(SystemClock.uptimeMillis()-walkAt)/1200f);layout.x=PetModel.clamp(Math.round(walkFrom+(walkTo-walkFrom)*f),maxX);
  move();if(f<1)h.postDelayed(this,50);else{endWalk();saveLocation();}
 }};
 private final SharedPreferences.OnSharedPreferenceChangeListener settings=(p,k)->h.post(()->{if(attached){if("size".equals(k)){endWalk();fit(true);}if("atlas_revision".equals(k))pet.reload();if("pc_status".equals(k)||"pc_url".equals(k)||"pc_token".equals(k))resetPc();if("attention_bubble".equals(k))updateAttention();if("status_caption".equals(k)){endWalk();applyCaption();}if("pet_sleep".equals(k)||"auto_hide_sleep".equals(k)){if(!autoHideEnabled()&&autoHidden){if(!signalWake())return;}else wakePet();endWalk();scheduleRoam();}if(PetVisibilityPolicy.isTimerKey(k)&&!autoHidden){endWalk();scheduleRoam();}if("demo".equals(k)||"animate".equals(k)||"roam".equals(k)){wakePet();endWalk();applySettings();}}});
 private final BroadcastReceiver display=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
  screen=Intent.ACTION_SCREEN_ON.equals(i.getAction());if(pet!=null)pet.setRenderEnabled(screen&&!autoHidden);
  if(!screen){firstTap=-1;h.removeCallbacks(singleTap);pcCheckRequested=false;resyncRequests.reset();switchEpoch++;switchBusy=false;h.removeCallbacks(hold);touching=false;dragging=false;holdFired=false;h.removeCallbacks(roam);h.removeCallbacks(sleepCheck);h.removeCallbacks(pcPoll);pcConnected=false;removeAttention();endWalk();}else{
   if(pendingNotification){pendingNotification=false;onChatNotification();}
   if(!autoHidden){wakePet();scheduleRoam();}
   schedulePc(0);
  }
 }};
 @Override public void onCreate(){super.onCreate();prefs=getSharedPreferences(PREFS,MODE_PRIVATE);
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Codex Pet Companion",NotificationManager.IMPORTANCE_LOW));
  prefs.registerOnSharedPreferenceChangeListener(settings);
  IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);registerReceiver(display,f);
  screen=getSystemService(PowerManager.class).isInteractive();
 }
 @Override public IBinder onBind(Intent i){return null;}
 private Notification foregroundNotice(){
  PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  PendingIntent hide=PendingIntent.getService(this,2,new Intent(this,PetOverlayService.class).setAction(HIDE),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  PendingIntent show=PendingIntent.getService(this,3,new Intent(this,PetOverlayService.class).setAction(SHOW),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  Notification.Builder notice=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_view)
    .setContentTitle(autoHidden?"Pet hidden · watching for activity":"Pet is floating")
    .setContentText(autoHidden?"Show now or stop the companion.":"Tap for settings or select Hide pet.").setContentIntent(open);
  if(autoHidden)notice.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_view,"Show now",show).build());
  return notice.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Hide pet",hide).build()).setOngoing(true).setOnlyAlertOnce(true).build();
 }
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null||HIDE.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
  if(!attached)autoHidden=false;
  startForeground(NOTICE,foregroundNotice());
  if(attached){if(signalWake()){updateAttention();scheduleRoam();schedulePc(0);}return START_NOT_STICKY;}
  if(!Settings.canDrawOverlays(this)||SpriteAtlas.get(this)==null){stopSelf();return START_NOT_STICKY;}
  try{
   windows=getSystemService(WindowManager.class);pet=new PetView(this);
   layout=new WindowManager.LayoutParams(dp(80),dp(87),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
       WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
   layout.gravity=Gravity.TOP|Gravity.LEFT;layout.setTitle("Codex Pet Companion");
   fit(false);pet.setOnTouchListener((v,e)->touch(e));windows.addView(pet,layout);attached=true;running=true;instance=this;
   pet.setRenderEnabled(screen);applySettings();resetPc();pet.play(PetModel.State.WAVE,1);
  }catch(Exception e){stopSelf();}
  return START_NOT_STICKY;
 }
 private void fit(boolean update){
  DisplayMetrics m=new DisplayMetrics();windows.getDefaultDisplay().getMetrics(m);displayWidth=m.widthPixels;displayHeight=m.heightPixels;
  int spriteWidth=dp(PetModel.size(prefs.getInt("size",80))),height=Math.round(spriteWidth*208f/192f);
  captionShown=captionVisible();int width=captionShown?Math.max(spriteWidth,PetView.captionWidth(this,pcCaption)):spriteWidth;if(captionShown)height+=PetView.captionHeight(this);pet.setCaption(captionShown?pcCaption:"");
  layout.width=width;layout.height=height;maxX=Math.max(0,m.widthPixels-width-dp(4));maxY=Math.max(0,m.heightPixels-height-dp(12));
  layout.x=PetModel.fromRatio(prefs.getFloat("x",.95f),maxX);layout.y=PetModel.fromRatio(prefs.getFloat("y",.35f),maxY);if(update)move();
 }
 private boolean touch(MotionEvent e){
  switch(e.getActionMasked()){
   case MotionEvent.ACTION_DOWN:
    wakePet();endWalk();touching=true;dragging=false;holdFired=false;rawX=e.getRawX();rawY=e.getRawY();downX=layout.x;downY=layout.y;h.postDelayed(hold,ViewConfiguration.getLongPressTimeout()+200);return true;
   case MotionEvent.ACTION_MOVE:
    if(!GesturePolicy.move(touching,holdFired))return true;
    float dx=e.getRawX()-rawX,dy=e.getRawY()-rawY;
    if(!dragging&&(Math.abs(dx)>dp(5)||Math.abs(dy)>dp(5))){dragging=true;h.removeCallbacks(hold);pet.clearTemporary();}
    if(dragging){layout.x=PetModel.clamp(downX+Math.round(dx),maxX);layout.y=PetModel.clamp(downY+Math.round(dy),maxY);
     if(Math.abs(dx)>dp(3))pet.setBase(dx>0?PetModel.State.WALK_RIGHT:PetModel.State.WALK_LEFT);move();}
    return true;
   case MotionEvent.ACTION_UP:
    h.removeCallbacks(hold);if(GesturePolicy.tap(touching,dragging,holdFired))handleTap();
    touching=false;dragging=false;holdFired=false;wakePet();saveLocation();pet.setBase(demo());applyCaption();scheduleRoam();return true;
   case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_POINTER_DOWN:
    h.removeCallbacks(hold);touching=false;dragging=false;holdFired=false;wakePet();saveLocation();pet.setBase(demo());applyCaption();return true;
   default:return true;
  }
 }
 private PetModel.State baseState(){return prefs.getBoolean("pc_status",false)?(pcState==PetModel.State.FINISHED?PetModel.State.IDLE:pcState):PetModel.fromIndex(prefs.getInt("demo",0));}
 private PetModel.State demo(){PetModel.State state=baseState();
  if(PetModel.shouldSleep(prefs.getBoolean("pet_sleep",true),state==PetModel.State.IDLE,screen,SystemClock.uptimeMillis()-idleAt,idleSeconds()))return PetModel.State.SLEEPING;return state;}
 private void move(){if(attached&&!autoHidden)try{windows.updateViewLayout(pet,layout);positionAttention();}catch(Exception e){stopSelf();}}
 private void updateAttention(){
  boolean visible=AttentionPolicy.visible(attached&&!autoHidden,screen,prefs!=null&&prefs.getBoolean("attention_bubble",true),pcConnected,pcState==PetModel.State.WAITING,attentionDismissed);
  if(!visible){removeAttention();return;}
  if(bubble!=null){positionAttention();return;}
  try{
   int width=Math.min(dp(180),displayWidth),height=dp(55);
   TextView v=new TextView(this);v.setText("Needs your attention\nOpen ChatGPT");
   v.setTextColor(0xffe6edff);v.setTextSize(13);v.setGravity(Gravity.CENTER);v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
   v.setContentDescription("Needs your attention. Open ChatGPT to review.");v.setClickable(true);
   GradientDrawable background=new GradientDrawable();background.setColor(0xff25395b);background.setCornerRadius(dp(14));background.setStroke(dp(1),0xff8daaff);v.setBackground(background);
   bubbleLayout=new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
   bubbleLayout.gravity=Gravity.TOP|Gravity.LEFT;bubbleLayout.setTitle("Companion attention");
   bubbleLayout.x=AttentionPolicy.x(layout.x,layout.width,width,displayWidth);
   bubbleLayout.y=AttentionPolicy.y(layout.y,layout.height,height,displayHeight,dp(6));
   v.setOnClickListener(clicked->openChatGPT());v.setOnLongClickListener(clicked->{attentionDismissed=true;removeAttention();return true;});
   windows.addView(v,bubbleLayout);bubble=v;
  }catch(Exception e){removeAttention();}
 }
 private void positionAttention(){if(bubble==null||bubbleLayout==null)return;
  try{bubbleLayout.width=Math.min(dp(180),displayWidth);bubbleLayout.x=AttentionPolicy.x(layout.x,layout.width,bubbleLayout.width,displayWidth);bubbleLayout.y=AttentionPolicy.y(layout.y,layout.height,bubbleLayout.height,displayHeight,dp(6));windows.updateViewLayout(bubble,bubbleLayout);}catch(Exception e){removeAttention();}
 }
 private void removeAttention(){if(bubble!=null){try{windows.removeViewImmediate(bubble);}catch(Exception ignored){}bubble=null;}bubbleLayout=null;}
 private void holdChatGPT(){
  if(!prefs.getBoolean(AppSwitch.ENABLED,false)||!AppSwitch.allowed(this)){openChatGPT();return;}
  if(switchBusy)return;
  switchBusy=true;final int request=++switchEpoch;
  switchIo.submit(()->{
   AppSwitchPolicy choice=AppSwitch.recent(this);
   h.post(()->{
    if(request!=switchEpoch)return;
    switchBusy=false;
    if(!attached||!screen||!prefs.getBoolean("hold_opens_chatgpt",true))return;
    if(!prefs.getBoolean(AppSwitch.ENABLED,false)||!AppSwitch.allowed(this)){openChatGPT();return;}
    if(!choice.returning()){openChatGPT();return;}
    String previous=choice.target();
    if(previous.isEmpty()){Toast.makeText(this,"No previous app available.",Toast.LENGTH_SHORT).show();return;}
    try{
     Intent launch=getPackageManager().getLaunchIntentForPackage(previous);
     if(launch==null){Toast.makeText(this,"Previous app is no longer available.",Toast.LENGTH_SHORT).show();return;}
     launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
     startActivity(launch);
    }catch(RuntimeException e){Toast.makeText(this,"Could not return to the previous app.",Toast.LENGTH_SHORT).show();}
   });
  });
 }
 private void openChatGPT(){
  try{
   Intent intent=getPackageManager().getLaunchIntentForPackage(NotificationPolicy.CHATGPT);
   if(intent==null){Toast.makeText(this,"Open ChatGPT to review the request.",Toast.LENGTH_LONG).show();return;}
   intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(intent);
   attentionDismissed=true;removeAttention();
  }catch(Exception e){Toast.makeText(this,"Could not open ChatGPT. Open it manually.",Toast.LENGTH_LONG).show();}
 }
 private void saveLocation(){if(layout!=null)prefs.edit().putFloat("x",PetModel.ratio(layout.x,maxX)).putFloat("y",PetModel.ratio(layout.y,maxY)).apply();}
 private void endWalk(){walk=false;h.removeCallbacks(step);if(pet!=null)pet.setBase(demo());scheduleSleep();}
 private void applySettings(){pet.setAnimate(prefs.getBoolean("animate",true));pet.setBase(demo());scheduleRoam();}
 private void scheduleRoam(){h.removeCallbacks(roam);if(attached&&!autoHidden&&screen&&prefs.getBoolean("roam",false)&&prefs.getBoolean("animate",true))h.postDelayed(roam,12000);}
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(attached){endWalk();fit(true);}}
 @Override public void onDestroy(){
  running=false;if(instance==this)instance=null;pcIo.shutdownNow();switchIo.shutdownNow();pingIo.shutdownNow();switchEpoch++;pcConnection="Pet not running";h.removeCallbacksAndMessages(null);removeAttention();if(attached){saveLocation();if(!autoHidden)try{windows.removeViewImmediate(pet);}catch(Exception ignored){}attached=false;}autoHidden=false;
  if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(settings);try{unregisterReceiver(display);}catch(Exception ignored){}stopForeground(true);super.onDestroy();
 }
}
