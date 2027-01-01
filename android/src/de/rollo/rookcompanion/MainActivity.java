package de.rollo.rookcompanion;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
public final class MainActivity extends Activity {
 private final int BG=0xff0e1424,PANEL=0xff1a2540,ACCENT=0xff8daaff,FG=0xffe6edff,MUTED=0xffa6b5d3;
 private SharedPreferences prefs;private LinearLayout root;private TextView status,sizeText;private Button show,hide,importButton;private PetView preview;
 private boolean importing,resumed,pairingImport;private TextView notificationStatus,pcStatus;
 private Button updateButton,pcUpdateButton,pairButton,forgetButton;private Switch notificationToggle,holdAction,switchBack;private TextView switchStatus;private Button usageAccess;
 private AlertDialog updateDialog,pcUpdateDialog;private final Runnable updateListener=this::refreshUpdates,pcUpdateListener=this::refreshPcUpdates;
 private final Handler h=new Handler(Looper.getMainLooper());private final ExecutorService io=Executors.newSingleThreadExecutor();
 private final Runnable tick=new Runnable(){public void run(){if(resumed){refresh();h.postDelayed(this,700);}}};
 private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
 private GradientDrawable box(int color,int r){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r));return b;}
 private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
 private void add(LinearLayout l,View v,int height,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(top);l.addView(v,p);}
 private Button button(String label,boolean primary){Button b=new Button(this);b.setAllCaps(false);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(primary?BG:FG);b.setText(label);b.setBackground(box(primary?ACCENT:PANEL,13));b.setStateListAnimator(null);return b;}
 private LinearLayout card(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(16),dp(14),dp(16),dp(14));l.setBackground(box(PANEL,18));return l;}
 @Override public void onCreate(Bundle state){super.onCreate(state);prefs=getSharedPreferences(PetOverlayService.PREFS,MODE_PRIVATE);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(18),dp(20),dp(26));root.setBackgroundColor(BG);scroll.addView(root);setContentView(scroll);
  add(root,text("CODEX / PET COMPANION",12,ACCENT,true),-2,0);add(root,text("Your little companion",27,FG,true),-2,5);
  add(root,text("A floating pet for your Android phone",14,MUTED,false),-2,5);
  LinearLayout hero=card();hero.setGravity(Gravity.CENTER_HORIZONTAL);preview=new PetView(this);LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(138),dp(150));size.gravity=Gravity.CENTER;hero.addView(preview,size);
  status=text("",14,FG,true);status.setGravity(Gravity.CENTER);add(hero,status,-2,6);add(root,hero,-2,18);
  importButton=button("Import pet sprite sheet",true);add(root,importButton,52,16);importButton.setOnClickListener(v->choose());
  show=button("Show pet over apps",true);hide=button("Hide pet",false);LinearLayout actions=new LinearLayout(this);actions.addView(show,new LinearLayout.LayoutParams(0,dp(52),1));LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,dp(52),1);hp.leftMargin=dp(10);actions.addView(hide,hp);add(root,actions,-2,10);
  show.setOnClickListener(v->showPet());hide.setOnClickListener(v->{stopService(new Intent(this,PetOverlayService.class));refresh();});
  add(root,text("Drag to move. Tap to wave or jump. Hold to open ChatGPT (adjustable in Appearance). Hide the pet here or in its notification.",13,MUTED,false),-2,9);
  LinearLayout options=card();add(options,text("Appearance",18,FG,true),-2,0);
  sizeText=text("",14,MUTED,false);add(options,sizeText,-2,10);SeekBar bar=new SeekBar(this);bar.setMax(72);bar.setProgress(PetModel.size(prefs.getInt("size",80))-48);bar.setContentDescription("Pet size");add(options,bar,43,3);
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int n,boolean user){sizeText.setText("Pet size: "+(48+n)+" dp");if(user)prefs.edit().putInt("size",48+n).apply();}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
  sizeText.setText("Pet size: "+PetModel.size(prefs.getInt("size",80))+" dp");
  Switch animate=toggle("Animate pet","animate",true);animate.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("animate",on).apply();preview.setAnimate(on);});add(options,animate,48,3);
  Switch roam=toggle("Gentle roaming","roam",false);add(options,roam,48,3);
  Switch sleep=toggle("Sleep after 2 minutes idle","pet_sleep",true);add(options,sleep,48,3);
  Switch autoHide=toggle("Hide after 10 minutes sleeping","auto_hide_sleep",false);add(options,autoHide,48,3);
  autoHide.setEnabled(sleep.isChecked());autoHide.setAlpha(sleep.isChecked()?1f:.5f);
  sleep.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("pet_sleep",on).apply();autoHide.setEnabled(on);autoHide.setAlpha(on?1f:.5f);});
  add(options,text("The pet reappears on new PC activity or ChatGPT notifications while the companion is running. Show now brings it back manually; Hide pet stops the service.",12,MUTED,false),-2,4);
  holdAction=toggle("Hold pet to open ChatGPT","hold_opens_chatgpt",true);add(options,holdAction,48,3);
  add(options,text("Turn off to make a long press hide the pet instead.",12,MUTED,false),-2,4);
  switchBack=toggle("Switch back to previous app",AppSwitch.ENABLED,false);add(options,switchBack,48,3);
  add(options,text("When ChatGPT is already foreground, hold the pet again to return to the last app. Requires optional Usage Access. The app checks recent foreground package names only on a hold; no history is stored or sent.",12,MUTED,false),-2,4);
  switchStatus=text("",12,MUTED,false);add(options,switchStatus,-2,4);
  usageAccess=button("Allow Usage Access",false);add(options,usageAccess,48,5);
  usageAccess.setOnClickListener(v->{
   new AlertDialog.Builder(this).setTitle("Optional Usage Access").setMessage("Android grants access to app usage history. Codex Pet Companion only queries recent foreground package changes after a long hold to identify ChatGPT and the last launchable app. It does not read app contents, save history or transmit it. You can revoke this permission at any time.").setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->{
    try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}catch(RuntimeException e){Toast.makeText(this,"Open Usage Access in Android settings.",Toast.LENGTH_LONG).show();}
   }).show();
  });
  Button pin=button("Use my pet as home-screen icon",false);add(options,pin,48,10);
  pin.setOnClickListener(v->{if(SpriteAtlas.get(this)==null){choose();return;}
   try{if(PetShortcut.pin(this))Toast.makeText(this,"Confirm the home-screen shortcut if prompted.",Toast.LENGTH_LONG).show();
    else Toast.makeText(this,"This launcher does not support pet shortcuts.",Toast.LENGTH_LONG).show();}
   catch(Exception e){Toast.makeText(this,"Could not create the home-screen shortcut.",Toast.LENGTH_LONG).show();}
  });
  Button customIcon=button("Import custom home-screen icon",false);add(options,customIcon,48,8);
  customIcon.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/png","image/jpeg","image/webp"});startActivityForResult(i,7);});
  Button applyIcon=button("Use imported home-screen icon",false);add(options,applyIcon,48,8);
  applyIcon.setOnClickListener(v->{if(HomeIconStore.get(this)==null){customIcon.performClick();return;}pinCustomIcon();});
  add(options,text("Pin a shortcut using your pet or your own picture. The app drawer keeps the default icon.",12,MUTED,false),-2,5);
  add(options,text("Animation preview (manual, not connected to Codex)",13,MUTED,false),-2,12);
  String[] names={"Idle","Walk right","Walk left","Wave","Jump","Failed","Waiting","Working","Review","Thinking","Researching","Coding / tools","Subagents","Compacting","Sleeping","Update available","Finished","Celebrate"};
  Spinner demo=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);demo.setAdapter(adapter);demo.setSelection(PetModel.fromIndex(prefs.getInt("demo",0)).ordinal());add(options,demo,48,3);
  demo.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> v){}public void onItemSelected(AdapterView<?> a,View v,int i,long id){prefs.edit().putInt("demo",i).apply();preview.setBase(PetModel.fromIndex(i));}});
  preview.setBase(PetModel.fromIndex(prefs.getInt("demo",0)));preview.setAnimate(prefs.getBoolean("animate",true));add(root,options,-2,18);
  LinearLayout integration=card();add(integration,text("ChatGPT notifications",18,FG,true),-2,0);
  add(integration,text("Your pet waves when ChatGPT posts a new notification. It cannot see live thinking or completion if no notification arrives.",13,MUTED,false),-2,5);
  notificationToggle=toggle("React to ChatGPT notifications","chat_notifications",false);add(integration,notificationToggle,48,4);
  notificationStatus=text("",13,MUTED,false);add(integration,notificationStatus,-2,3);
  Button access=button("Notification access settings",false);add(integration,access,48,8);access.setOnClickListener(v->notificationAccess());
  notificationToggle.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("chat_notifications",on).apply();if(on&&!ChatNotificationListener.allowed(this))notificationAccess();refresh();});
  add(root,integration,-2,18);
  LinearLayout pc=card();add(pc,text("PC Codex status",18,FG,true),-2,0);
  add(pc,text("Optional private Tailscale connection. Receives only a short status, never chat texts or commands.",13,MUTED,false),-2,5);
  Switch pcToggle=toggle("Follow PC Codex status","pc_status",false);add(pc,pcToggle,48,3);
  Switch caption=toggle("Small status caption","status_caption",true);add(pc,caption,48,3);
  Switch ping=toggle("Double-tap to ping your Dot","double_tap_ping",false);add(pc,ping,48,3);
  add(pc,text("Optional: a deliberate double tap requests one fixed ping to your open Dot chat via the paired PC. Requires enabling the PC ping adapter; never replaces an existing draft.",12,MUTED,false),-2,4);
  Switch attention=toggle("Attention bubble","attention_bubble",true);add(pc,attention,48,3);
  add(pc,text("When the PC reports Waiting, tap the bubble to open ChatGPT. Approvals stay in ChatGPT.",12,MUTED,false),-2,4);
  pcStatus=text("",13,MUTED,false);add(pc,pcStatus,-2,4);
  pairButton=button("Import PC pairing file",false);add(pc,pairButton,48,8);pairButton.setOnClickListener(v->{if(pairingImport)return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,6);});
  forgetButton=button("Forget PC connection",false);add(pc,forgetButton,48,8);forgetButton.setOnClickListener(v->{if(pairingImport)return;prefs.edit().remove("pc_url").remove("pc_token").putBoolean("pc_status",false).apply();pcToggle.setChecked(false);refresh();});
  pcUpdateButton=button("Check PC bridge for updates",false);add(pc,pcUpdateButton,48,8);
  add(pc,text("Requires the Windows tray manager with signed phone updates enabled. Check first, then confirm installation. Only the Rook PC scripts restart.",12,MUTED,false),-2,4);
  pcUpdateButton.setOnClickListener(v->{
   String url=prefs.getString("pc_url",""),token=prefs.getString("pc_token","");
   if(!PcStatusClient.valid(url,token)){Toast.makeText(this,"Pair with PC first",Toast.LENGTH_SHORT).show();return;}
   PcUpdateCoordinator.check(url,token);
  });
  add(root,pc,-2,18);
  LinearLayout updates=card();add(updates,text("App updates",18,FG,true),-2,0);
  try{add(updates,text("Installed: v"+getPackageManager().getPackageInfo(getPackageName(),0).versionName,13,MUTED,false),-2,5);}catch(Exception ignored){}
  updateButton=button("Check GitHub for updates",true);add(updates,updateButton,48,10);updateButton.setOnClickListener(v->checkUpdate());add(root,updates,-2,18);
  add(root,text("PRIVATE BY DESIGN",12,ACCENT,true),-2,18);
  add(root,text("No screen access. Optional notification access is restricted in code to ChatGPT package and event metadata; no titles, messages, other apps or conversations are read or stored. Internet is used for GitHub updates and the optional private PC status connection. Android may hide overlays on sensitive screens.",13,MUTED,false),-2,6);refresh();
 }
 private void notificationAccess(){new AlertDialog.Builder(this).setTitle("Notification access").setMessage("Android grants notification listeners access to all notifications. The companion immediately ignores every app except ChatGPT and never reads notification text. Reactions happen locally. You can revoke access at any time.").setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))).show();}
 private void refreshPcUpdates(){
  if(!resumed||isDestroyed()||pcUpdateButton==null)return;
  UpdateSession<PcUpdateClient.Offer> session=PcUpdateCoordinator.session;
  UpdateSession.Phase phase=session.phase();
  pcUpdateButton.setEnabled(!session.busy());
  pcUpdateButton.setText(phase==UpdateSession.Phase.CHECKING?"Checking PC update channel...":phase==UpdateSession.Phase.DOWNLOADING?"Updating PC bridge...":"Check PC bridge for updates");
  if(pcUpdateDialog!=null)return;
  AlertDialog.Builder builder;
  switch(phase){
   case AVAILABLE:
    PcUpdateClient.Offer offer=session.release();
    if(!offer.matches(prefs.getString("pc_url",""),prefs.getString("pc_token",""))){PcUpdateCoordinator.clear();return;}
    builder=new AlertDialog.Builder(this).setTitle("Signed PC bridge update v"+offer.version)
     .setMessage("Install this verified PC script bundle? The Windows tray manager briefly restarts only the Rook helpers and keeps your pairing. Keep the PC awake. Active refresh requests are protected.")
     .setNegativeButton("Later",(d,w)->PcUpdateCoordinator.clear()).setPositiveButton("Install PC update",(d,w)->{
      if(offer.matches(prefs.getString("pc_url",""),prefs.getString("pc_token","")))PcUpdateCoordinator.install(offer);else PcUpdateCoordinator.clear();
     });break;
   case UP_TO_DATE:
    builder=new AlertDialog.Builder(this).setTitle("PC bridge is up to date").setMessage("Installed PC version: "+PcUpdateCoordinator.reportedVersion).setPositiveButton("Done",(d,w)->PcUpdateCoordinator.clear());break;
   case READY:
    builder=new AlertDialog.Builder(this).setTitle("PC update installed").setMessage("Verified PC version "+PcUpdateCoordinator.reportedVersion+". Pairing was retained.").setPositiveButton("Done",(d,w)->PcUpdateCoordinator.clear());break;
   case FAILED:
    builder=new AlertDialog.Builder(this).setTitle("PC update not completed").setMessage(session.error()).setPositiveButton("Done",(d,w)->PcUpdateCoordinator.clear());break;
   default:return;
  }
  pcUpdateDialog=builder.create();pcUpdateDialog.setOnCancelListener(d->PcUpdateCoordinator.clear());
  pcUpdateDialog.setOnDismissListener(d->{if(pcUpdateDialog==d){pcUpdateDialog=null;refreshPcUpdates();}});pcUpdateDialog.show();
 }
 private void checkUpdate(){UpdateCoordinator.check(this);}
 private void refreshUpdates(){
  if(!resumed||isDestroyed()||updateButton==null)return;
  UpdateSession<GitUpdater.Release> session=UpdateCoordinator.session;
  UpdateSession.Phase phase=session.phase();
  updateButton.setEnabled(!session.busy());
  updateButton.setText(phase==UpdateSession.Phase.CHECKING?"Checking GitHub...":phase==UpdateSession.Phase.DOWNLOADING?"Downloading and verifying...":"Check GitHub for updates");
  if(updateDialog!=null)return;
  AlertDialog.Builder builder;
  switch(phase){
   case AVAILABLE:
    GitUpdater.Release r=session.release();
    builder=new AlertDialog.Builder(this).setTitle("Codex Pet Companion v"+r.version)
      .setMessage("A newer signed APK is available on GitHub. Download and verify before installing?")
      .setNegativeButton("Later",(d,w)->UpdateCoordinator.clear()).setPositiveButton("Download",(d,w)->downloadUpdate(r));break;
   case UP_TO_DATE:
    builder=new AlertDialog.Builder(this).setTitle("You're up to date").setPositiveButton("Done",(d,w)->UpdateCoordinator.clear());break;
   case FAILED:
    builder=new AlertDialog.Builder(this).setTitle("Update not installed").setMessage(session.error()).setPositiveButton("Done",(d,w)->UpdateCoordinator.clear());break;
   case READY:
    UpdateCoordinator.clear();
    try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateProvider.APK,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}
    catch(Exception e){new AlertDialog.Builder(this).setTitle("Update not installed").setMessage("Could not open Android's installer. Check for the update again.").setPositiveButton("Done",null).show();}
    return;
   default:return;
  }
  updateDialog=builder.create();
  updateDialog.setOnCancelListener(d->UpdateCoordinator.clear());
  updateDialog.setOnDismissListener(d->{if(updateDialog==d){updateDialog=null;refreshUpdates();}});
  updateDialog.show();
 }
 private void downloadUpdate(GitUpdater.Release r){
  if(!getPackageManager().canRequestPackageInstalls()){
   UpdateCoordinator.clear();
   new AlertDialog.Builder(this).setTitle("Allow app updates").setMessage("Android requires permission to install updates from Codex Pet Companion. Enable it and check again.")
    .setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())))).show();return;
  }
  UpdateCoordinator.download(this,r);
 }
 private Switch toggle(String label,String key,boolean def){Switch s=new Switch(this);s.setText(label);s.setTextColor(FG);s.setTextSize(15);s.setPadding(0,0,dp(5),0);s.setChecked(prefs.getBoolean(key,def));s.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(key,on).apply());return s;}
 private void choose(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/png","image/webp"});startActivityForResult(i,4);}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
  if(request==7&&result==RESULT_OK&&data!=null&&data.getData()!=null){
   Uri iconUri=data.getData();io.submit(()->{try{HomeIconStore.importIcon(this,iconUri);runOnUiThread(()->{if(!isDestroyed()){Toast.makeText(this,"Custom icon saved",Toast.LENGTH_SHORT).show();pinCustomIcon();}});}
    catch(Exception e){runOnUiThread(()->{if(!isDestroyed())new AlertDialog.Builder(this).setTitle("Icon import failed").setMessage(e.getMessage()==null?"Choose a valid picture.":e.getMessage()).setPositiveButton("Done",null).show();});}});return;
  }
  if(request==6&&result==RESULT_OK&&data!=null&&data.getData()!=null){
   if(pairingImport)return;
   Uri pairUri=data.getData();pairingImport=true;refresh();
   io.submit(()->{
    try{
     byte[] raw;
     try(java.io.InputStream in=getContentResolver().openInputStream(pairUri)){raw=PcPairingPolicy.readPairing(in);}
     org.json.JSONObject j=new org.json.JSONObject(new String(raw,java.nio.charset.StandardCharsets.UTF_8));String url=j.getString("url"),key=j.getString("token");
     if(!PcStatusClient.valid(url,key))throw new java.io.IOException("Invalid pairing file");
     runOnUiThread(()->{
      if(isDestroyed())return;pairingImport=false;
      prefs.edit().putString("pc_url",url).putString("pc_token",key).putBoolean("pc_status",true).apply();
      recreate();Toast.makeText(this,"PC paired. Show pet to connect.",Toast.LENGTH_LONG).show();
     });
    }catch(Exception e){runOnUiThread(()->{
     if(isDestroyed())return;pairingImport=false;refresh();
     new AlertDialog.Builder(this).setTitle("Pairing failed").setMessage("Choose the private PC pairing file from your PC.").setPositiveButton("Done",null).show();
    });}
   });return;
  }
  if(request!=4||result!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();importing=true;status.setText("Importing sprite sheet...");refresh();io.submit(()->{
   try{SpriteAtlas.importSheet(this,uri);runOnUiThread(()->{if(isDestroyed())return;importing=false;prefs.edit().putLong("atlas_revision",System.currentTimeMillis()).apply();preview.reload();refresh();Toast.makeText(this,"Pet imported",Toast.LENGTH_SHORT).show();});}
   catch(Exception e){runOnUiThread(()->{if(isDestroyed())return;importing=false;refresh();new AlertDialog.Builder(this).setTitle("Could not import pet").setMessage(e.getMessage()==null?"Choose a valid transparent sprite sheet.":e.getMessage()).setPositiveButton("OK",null).show();});}
  });
 }
 private void pinCustomIcon(){try{if(PetShortcut.pin(this,true))Toast.makeText(this,"Confirm Add to Home screen if prompted.",Toast.LENGTH_LONG).show();else Toast.makeText(this,"This launcher does not support custom shortcuts.",Toast.LENGTH_LONG).show();}catch(Exception e){Toast.makeText(this,"Could not create the shortcut.",Toast.LENGTH_LONG).show();}}
 private void showPet(){
  if(SpriteAtlas.get(this)==null){choose();return;}
  if(!Settings.canDrawOverlays(this)){
   new AlertDialog.Builder(this).setTitle("Allow display over other apps").setMessage("Android requires this permission for the floating character. Enable Codex Pet Companion in system settings, return here, and tap Show pet.")
    .setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->{
     try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception e){startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));}
    }).show();return;
  }
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!prefs.getBoolean("asked_notification",false)){
   prefs.edit().putBoolean("asked_notification",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},5);return;
  }
  launchPet();
 }
 @Override public void onRequestPermissionsResult(int r,String[] permissions,int[] results){super.onRequestPermissionsResult(r,permissions,results);if(r==5)launchPet();}
 private void launchPet(){try{startForegroundService(new Intent(this,PetOverlayService.class).setAction(PetOverlayService.SHOW));}catch(Exception e){Toast.makeText(this,"Could not start the pet. Check overlay permission.",Toast.LENGTH_LONG).show();}}
 private void refresh(){
  boolean has=SpriteAtlas.get(this)!=null,allowed=Settings.canDrawOverlays(this),running=PetOverlayService.running;
  status.setText(importing?"Importing sprite sheet...":!has?"Import a pet sprite sheet":running?(PetOverlayService.autoHidden?"Pet hidden · watching for activity":"Pet is floating"):allowed?"Ready to show":"Overlay permission needed");
  show.setText(!has?"Choose pet":!allowed?"Allow overlay":running&&PetOverlayService.autoHidden?"Show now":"Show pet");show.setEnabled(!importing&&(!running||PetOverlayService.autoHidden));hide.setEnabled(running);importButton.setEnabled(!importing);
  if(switchBack!=null){
   boolean holdOn=prefs.getBoolean("hold_opens_chatgpt",true),switchOn=prefs.getBoolean(AppSwitch.ENABLED,false),granted=AppSwitch.allowed(this);
   switchBack.setEnabled(holdOn);usageAccess.setVisibility(holdOn&&switchOn&&!granted?View.VISIBLE:View.GONE);
   switchStatus.setText(!holdOn?"Long hold hides the pet":!switchOn?"App switching off":granted?"App switching ready":"Usage Access needed; long hold still opens ChatGPT");
  }
  if(pcStatus!=null)pcStatus.setText(pairingImport?"Importing pairing file...":!prefs.getBoolean("pc_status",false)?"PC status off":!PetOverlayService.running?"Show the pet to connect":PetOverlayService.pcConnection);
  if(pairButton!=null)pairButton.setEnabled(!pairingImport);if(forgetButton!=null)forgetButton.setEnabled(!pairingImport);
  if(notificationStatus!=null)notificationStatus.setText(!prefs.getBoolean("chat_notifications",false)?"Reactions off":ChatNotificationListener.allowed(this)?"Ready for ChatGPT notifications":"Notification access needed");
  show.setAlpha(show.isEnabled()?1f:.5f);hide.setAlpha(hide.isEnabled()?1f:.5f);
 }
 @Override protected void onResume(){super.onResume();resumed=true;refresh();h.post(tick);UpdateCoordinator.listen(updateListener);PcUpdateCoordinator.listen(pcUpdateListener);}
 @Override protected void onPause(){
  resumed=false;UpdateCoordinator.unlisten(updateListener);PcUpdateCoordinator.unlisten(pcUpdateListener);
  if(updateDialog!=null){AlertDialog dialog=updateDialog;updateDialog=null;dialog.dismiss();}
  if(pcUpdateDialog!=null){AlertDialog dialog=pcUpdateDialog;pcUpdateDialog=null;dialog.dismiss();}
  h.removeCallbacks(tick);super.onPause();
 }
 @Override protected void onDestroy(){UpdateCoordinator.unlisten(updateListener);PcUpdateCoordinator.unlisten(pcUpdateListener);h.removeCallbacksAndMessages(null);io.shutdownNow();super.onDestroy();}
}
