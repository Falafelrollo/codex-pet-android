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
 private final int BG=0xff0e1424,PANEL=0xff1a2540,CONTROL=0xff293a59,ACCENT=0xff8daaff,FG=0xffe6edff,MUTED=0xffa6b5d3;
 private SharedPreferences prefs;private LinearLayout root;private ScrollView scroll;private TextView status,sizeText;private Button show,hide,importButton;private PetView preview;
 private final java.util.ArrayList<SettingsSection> sections=new java.util.ArrayList<>();
 private int expandedSections;
 private SettingsSection pcSection,notificationSection;
 private boolean importing,resumed,pairingImport;
 private Button updateButton,pcUpdateButton,pairButton,forgetButton;private Switch notificationToggle,holdAction,switchBack;private TextView switchStatus;private Button usageAccess;
 private AlertDialog updateDialog,pcUpdateDialog;private final Runnable updateListener=this::refreshUpdates,pcUpdateListener=this::refreshPcUpdates;
 private final Handler h=new Handler(Looper.getMainLooper());private final ExecutorService io=Executors.newSingleThreadExecutor();
 private final Runnable tick=new Runnable(){public void run(){if(resumed){refresh();h.postDelayed(this,700);}}};
 private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
 private GradientDrawable box(int color,int r){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r));return b;}
 private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
 private void add(LinearLayout l,View v,int height,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(top);l.addView(v,p);}
 private Button button(String label,boolean primary){Button b=new Button(this);b.setAllCaps(false);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(primary?BG:FG);b.setText(label);b.setBackground(box(primary?ACCENT:CONTROL,13));b.setStateListAnimator(null);return b;}
 private LinearLayout card(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(16),dp(14),dp(16),dp(14));l.setBackground(box(PANEL,18));return l;}
 // Keep section state in the Activity bundle, not in pet preferences.
 private final class SettingsSection {
  final Button header;final LinearLayout body;final String title;final int mask;
  String summary;
  SettingsSection(LinearLayout parent,String title,String summary,boolean framed,int top){
   this.title=title;this.summary=summary;mask=1<<sections.size();sections.add(this);
   LinearLayout container=framed?card():new LinearLayout(MainActivity.this);
   container.setOrientation(1);
   if(framed)container.setPadding(dp(13),dp(5),dp(13),dp(5));
   header=button("",false);header.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
   header.setMinHeight(dp(52));header.setMinimumHeight(dp(52));header.setPadding(dp(3),dp(8),dp(3),dp(8));
   header.setTextSize(15);header.setBackground(new android.graphics.drawable.RippleDrawable(
     android.content.res.ColorStateList.valueOf(0x338daaff),box(PANEL,12),null));
   add(container,header,-2,0);
   body=new LinearLayout(MainActivity.this);body.setOrientation(1);body.setPadding(dp(3),0,dp(3),dp(7));
   add(container,body,-2,0);
   header.setOnClickListener(v->{expandedSections^=mask;render();});
   render();add(parent,container,-2,top);
  }
  void setSummary(String value){if(!summary.equals(value)){summary=value;render();}}
  void render(){
   boolean open=(expandedSections&mask)!=0;
   String headline=(open?"▾  ":"▸  ")+title;
   android.text.SpannableString label=new android.text.SpannableString(headline+(summary.isEmpty()?"":"\n"+summary));
   if(!summary.isEmpty()){
    int start=headline.length()+1;
    label.setSpan(new android.text.style.ForegroundColorSpan(MUTED),start,label.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    label.setSpan(new android.text.style.RelativeSizeSpan(.84f),start,label.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    label.setSpan(new android.text.style.StyleSpan(Typeface.NORMAL),start,label.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
   }
   header.setText(label);
   header.setContentDescription(title+(summary.isEmpty()?"":". "+summary)+(open?". Expanded":". Collapsed"));
   body.setVisibility(open?View.VISIBLE:View.GONE);
  }
 }
 private LinearLayout section(String title,String summary){
  return new SettingsSection(root,title,summary,true,10).body;
 }
 @Override protected void onSaveInstanceState(Bundle out){
  super.onSaveInstanceState(out);out.putInt("expanded_sections",expandedSections);out.putInt("settings_scroll",scroll.getScrollY());
 }
 @Override public void onCreate(Bundle state){super.onCreate(state);prefs=getSharedPreferences(PetOverlayService.PREFS,MODE_PRIVATE);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  expandedSections=state==null?0:state.getInt("expanded_sections",0);
  scroll=new ScrollView(this);scroll.setFillViewport(true);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(16),dp(18),dp(24));root.setBackgroundColor(BG);scroll.addView(root);setContentView(scroll);
  add(root,text("ROOK COMPANION",12,ACCENT,true),-2,0);
  add(root,text("Your little companion",25,FG,true),-2,4);
  LinearLayout hero=card();hero.setGravity(Gravity.CENTER_HORIZONTAL);preview=new PetView(this);LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(110),dp(119));size.gravity=Gravity.CENTER;hero.addView(preview,size);
  status=text("",14,FG,true);status.setGravity(Gravity.CENTER);add(hero,status,-2,4);
  LinearLayout audition=new SettingsSection(hero,"Animation preview","",false,4).body;
  String[] names={"Idle","Walk right","Walk left","Wave","Jump","Failed","Waiting","Working","Review","Thinking","Researching","Coding / tools","Subagents","Compacting","Sleeping","Update available","Finished","Celebrate"};
  Spinner demo=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);demo.setAdapter(adapter);demo.setSelection(PetModel.fromIndex(prefs.getInt("demo",0)).ordinal());demo.setContentDescription("Manual animation");add(audition,demo,48,1);
  add(audition,text("Preview all states. When PC status is off, this also sets the floating pet's animation.",12,MUTED,false),-2,3);
  demo.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> v){}public void onItemSelected(AdapterView<?> a,View v,int i,long id){prefs.edit().putInt("demo",i).apply();preview.setBase(PetModel.fromIndex(i));}});
  preview.setBase(PetModel.fromIndex(prefs.getInt("demo",0)));preview.setAnimate(prefs.getBoolean("animate",true));
  add(root,hero,-2,12);
  show=button("Show pet over apps",true);hide=button("Hide pet",false);LinearLayout actions=new LinearLayout(this);actions.addView(show,new LinearLayout.LayoutParams(0,dp(52),1));LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,dp(52),1);hp.leftMargin=dp(10);actions.addView(hide,hp);add(root,actions,-2,10);
  show.setOnClickListener(v->showPet());hide.setOnClickListener(v->{stopService(new Intent(this,PetOverlayService.class));refresh();});
  add(root,text("Drag to move • Tap to interact • Hold for shortcut",12,MUTED,false),-2,8);
  add(root,text("SETTINGS",12,ACCENT,true),-2,16);
  LinearLayout options=section("Appearance","Size, animation, artwork and icon");
  importButton=button("Import pet sprite sheet",false);add(options,importButton,-2,4);importButton.setMinHeight(dp(48));importButton.setOnClickListener(v->choose());
  sizeText=text("",14,MUTED,false);add(options,sizeText,-2,10);SeekBar bar=new SeekBar(this);bar.setMax(72);bar.setProgress(PetModel.size(prefs.getInt("size",80))-48);bar.setContentDescription("Pet size");add(options,bar,43,3);
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int n,boolean user){sizeText.setText("Pet size: "+(48+n)+" dp");if(user)prefs.edit().putInt("size",48+n).apply();}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
  sizeText.setText("Pet size: "+PetModel.size(prefs.getInt("size",80))+" dp");
  Switch animate=toggle("Animate pet","animate",true);animate.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("animate",on).apply();preview.setAnimate(on);});add(options,animate,-2,3);animate.setMinHeight(dp(48));
  add(options,text("HOME-SCREEN SHORTCUT",11,ACCENT,true),-2,12);
  Button pin=button("Use my pet as home-screen icon",false);add(options,pin,-2,10);pin.setMinHeight(dp(48));
  pin.setOnClickListener(v->{if(SpriteAtlas.get(this)==null){choose();return;}
   try{if(PetShortcut.pin(this))Toast.makeText(this,"Confirm the home-screen shortcut if prompted.",Toast.LENGTH_LONG).show();
    else Toast.makeText(this,"This launcher does not support pet shortcuts.",Toast.LENGTH_LONG).show();}
   catch(Exception e){Toast.makeText(this,"Could not create the home-screen shortcut.",Toast.LENGTH_LONG).show();}
  });
  Button customIcon=button("Import custom home-screen icon",false);add(options,customIcon,-2,8);customIcon.setMinHeight(dp(48));
  customIcon.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/png","image/jpeg","image/webp"});startActivityForResult(i,7);});
  Button applyIcon=button("Use imported home-screen icon",false);add(options,applyIcon,-2,8);applyIcon.setMinHeight(dp(48));
  applyIcon.setOnClickListener(v->{if(HomeIconStore.get(this)==null){customIcon.performClick();return;}pinCustomIcon();});
  add(options,text("Pin a shortcut using your pet or your own picture. The app drawer keeps the default icon.",12,MUTED,false),-2,5);
  LinearLayout behavior=section("Behavior & gestures","Roaming, sleep and tap actions");
  Switch roam=toggle("Gentle roaming","roam",false);add(behavior,roam,-2,3);roam.setMinHeight(dp(48));
  add(behavior,text("IDLE & SLEEP",11,ACCENT,true),-2,10);
  Switch sleep=toggle("Sleep when idle","pet_sleep",true);add(behavior,sleep,-2,3);sleep.setMinHeight(dp(48));
  Button idleTimer=durationButton("Idle before sleep",PetVisibilityPolicy.IDLE_SECONDS,PetVisibilityPolicy.DEFAULT_IDLE_SECONDS);
  add(behavior,idleTimer,-2,2);
  Switch autoHide=toggle("Auto-hide while sleeping","auto_hide_sleep",false);add(behavior,autoHide,-2,8);autoHide.setMinHeight(dp(48));
  Button hideTimer=durationButton("Sleep before hiding",PetVisibilityPolicy.HIDE_SECONDS,PetVisibilityPolicy.DEFAULT_HIDE_SECONDS);
  add(behavior,hideTimer,-2,2);
  Runnable timerControls=()->{
   boolean on=sleep.isChecked();
   enabled(idleTimer,on);enabled(autoHide,on);enabled(hideTimer,on&&autoHide.isChecked());
  };
  timerControls.run();
  sleep.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("pet_sleep",on).apply();timerControls.run();});
  autoHide.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("auto_hide_sleep",on).apply();timerControls.run();});
  add(behavior,text("New PC activity or enabled ChatGPT notifications reveal an auto-hidden pet. Hide pet stops monitoring.",12,MUTED,false),-2,4);
  add(behavior,text("TAP ACTIONS",11,ACCENT,true),-2,12);
  Switch ping=toggle("Double-tap to refresh Dot status","double_tap_ping",false);add(behavior,ping,-2,3);ping.setMinHeight(dp(48));
  add(behavior,text("Single tap resyncs the watcher. Double tap requests a fixed status refresh via the open Dot chat; requires the PC ping adapter. Never replaces an existing draft.",12,MUTED,false),-2,4);
  add(behavior,text("LONG PRESS",11,ACCENT,true),-2,12);
  holdAction=toggle("Hold pet to open ChatGPT","hold_opens_chatgpt",true);add(behavior,holdAction,-2,3);holdAction.setMinHeight(dp(48));
  add(behavior,text("Turn off to make a long press hide the pet instead.",12,MUTED,false),-2,4);
  switchBack=toggle("Switch back to previous app",AppSwitch.ENABLED,false);add(behavior,switchBack,-2,3);switchBack.setMinHeight(dp(48));
  add(behavior,text("Long-press again in ChatGPT to return to the last app. Optional Usage Access is used only on a hold; no history is stored or sent.",12,MUTED,false),-2,4);
  switchStatus=text("",12,MUTED,false);add(behavior,switchStatus,-2,4);
  usageAccess=button("Allow Usage Access",false);add(behavior,usageAccess,-2,5);usageAccess.setMinHeight(dp(48));
  usageAccess.setOnClickListener(v->{
   new AlertDialog.Builder(this).setTitle("Optional Usage Access").setMessage("Android grants access to app usage history. Codex Pet Companion only queries recent foreground package changes after a long hold to identify ChatGPT and the last launchable app. It does not read app contents, save history or transmit it. You can revoke this permission at any time.").setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->{
    try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}catch(RuntimeException e){Toast.makeText(this,"Open Usage Access in Android settings.",Toast.LENGTH_LONG).show();}
   }).show();
  });
  pcSection=new SettingsSection(root,"PC Codex status","Pair your PC for live activity",true,10);LinearLayout pc=pcSection.body;
  add(pc,text("Private Tailscale connection for short activity updates. No chat messages or commands are read.",13,MUTED,false),-2,5);
  Switch pcToggle=toggle("Follow PC Codex status","pc_status",false);add(pc,pcToggle,-2,3);pcToggle.setMinHeight(dp(48));
  Switch caption=toggle("Small status caption","status_caption",true);add(pc,caption,-2,3);caption.setMinHeight(dp(48));
  Switch attention=toggle("Attention bubble","attention_bubble",true);add(pc,attention,-2,3);attention.setMinHeight(dp(48));
  add(pc,text("When the PC reports Waiting, tap the bubble to open ChatGPT. Approvals stay in ChatGPT.",12,MUTED,false),-2,4);
  add(pc,text("PAIRING",11,ACCENT,true),-2,12);
  pairButton=button("Import PC pairing file",false);add(pc,pairButton,-2,8);pairButton.setMinHeight(dp(48));pairButton.setOnClickListener(v->{if(pairingImport)return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,6);});
  forgetButton=button("Forget PC connection",false);add(pc,forgetButton,-2,8);forgetButton.setMinHeight(dp(48));forgetButton.setOnClickListener(v->{if(pairingImport)return;prefs.edit().remove("pc_url").remove("pc_token").putBoolean("pc_status",false).apply();pcToggle.setChecked(false);refresh();});
  notificationSection=new SettingsSection(root,"Notifications","ChatGPT notification reactions",true,10);LinearLayout integration=notificationSection.body;
  add(integration,text("Waves on new ChatGPT notifications, even without the PC. Live status comes from the PC connection.",13,MUTED,false),-2,5);
  notificationToggle=toggle("React to ChatGPT notifications","chat_notifications",false);add(integration,notificationToggle,-2,4);notificationToggle.setMinHeight(dp(48));
  Button access=button("Notification access settings",false);add(integration,access,-2,8);access.setMinHeight(dp(48));access.setOnClickListener(v->notificationAccess());
  notificationToggle.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("chat_notifications",on).apply();if(on&&!ChatNotificationListener.allowed(this))notificationAccess();refresh();});
  LinearLayout updates=section("Updates","Android app and PC bridge");
  try{add(updates,text("Android app · v"+getPackageManager().getPackageInfo(getPackageName(),0).versionName,13,MUTED,false),-2,3);}catch(Exception ignored){}
  updateButton=button("Check GitHub for updates",true);add(updates,updateButton,-2,6);updateButton.setMinHeight(dp(48));updateButton.setOnClickListener(v->checkUpdate());
  add(updates,text("PC BRIDGE",11,ACCENT,true),-2,14);
  pcUpdateButton=button("Check PC bridge for updates",false);add(updates,pcUpdateButton,-2,5);pcUpdateButton.setMinHeight(dp(48));
  add(updates,text("Requires a paired PC and signed phone updates enabled in the tray manager. Only Rook PC scripts restart.",12,MUTED,false),-2,4);
  pcUpdateButton.setOnClickListener(v->{
   String url=prefs.getString("pc_url",""),token=prefs.getString("pc_token","");
   if(!PcStatusClient.valid(url,token)){Toast.makeText(this,"Pair with PC first",Toast.LENGTH_SHORT).show();return;}
   PcUpdateCoordinator.check(url,token);
  });
  LinearLayout privacy=section("About & privacy","Permissions and local data");
  add(privacy,text("No screen access. Notification access is restricted in code to the ChatGPT package and event metadata; no titles, messages or conversations are read or stored. Optional Usage Access checks recent foreground app package names only on a long press. Internet is used for GitHub updates and the private PC connection. Android may hide overlays on sensitive screens.",13,MUTED,false),-2,4);
  refresh();
  if(state!=null){int y=state.getInt("settings_scroll",0);scroll.post(()->scroll.scrollTo(0,y));}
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
 private void enabled(View view,boolean enabled){view.setEnabled(enabled);view.setAlpha(enabled?1f:.5f);}
 private String durationText(String title,String key,int fallback){return title+": "+PetVisibilityPolicy.durationLabel(prefs.getInt(key,fallback));}
 private Button durationButton(String title,String key,int fallback){
  Button result=button(durationText(title,key,fallback),false);result.setMinHeight(dp(48));
  result.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);result.setPadding(dp(13),dp(8),dp(13),dp(8));
  result.setOnClickListener(v->{
   int current=PetVisibilityPolicy.boundedSeconds(prefs.getInt(key,fallback));
   LinearLayout dialogBody=new LinearLayout(this);dialogBody.setOrientation(1);dialogBody.setPadding(dp(20),dp(10),dp(20),0);
   add(dialogBody,text("Choose a duration from 5 seconds to 120 minutes.",13,MUTED,false),-2,0);
   LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER);
   NumberPicker minutes=new NumberPicker(this);minutes.setMinValue(0);minutes.setMaxValue(PetVisibilityPolicy.MAX_SECONDS/60);minutes.setWrapSelectorWheel(false);minutes.setValue(current/60);minutes.setContentDescription("Minutes");
   NumberPicker seconds=new NumberPicker(this);seconds.setMinValue(0);seconds.setMaxValue(59);seconds.setWrapSelectorWheel(false);seconds.setValue(current%60);seconds.setContentDescription("Seconds");
   LinearLayout minColumn=new LinearLayout(this);minColumn.setOrientation(1);minColumn.setGravity(Gravity.CENTER);
   TextView minLabel=text("Minutes",13,FG,true);minLabel.setGravity(Gravity.CENTER);add(minColumn,minLabel,-2,5);minColumn.addView(minutes,new LinearLayout.LayoutParams(-2,-2));
   LinearLayout secColumn=new LinearLayout(this);secColumn.setOrientation(1);secColumn.setGravity(Gravity.CENTER);
   TextView secLabel=text("Seconds",13,FG,true);secLabel.setGravity(Gravity.CENTER);add(secColumn,secLabel,-2,5);secColumn.addView(seconds,new LinearLayout.LayoutParams(-2,-2));
   row.addView(minColumn,new LinearLayout.LayoutParams(0,-2,1));row.addView(secColumn,new LinearLayout.LayoutParams(0,-2,1));add(dialogBody,row,-2,5);
   TextView error=text("",13,0xffffa7a7,false);add(dialogBody,error,-2,3);error.setVisibility(View.GONE);
   AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(dialogBody).setNegativeButton("Cancel",null).setNeutralButton("Default",null).setPositiveButton("Save",null).create();
   dialog.setOnShowListener(d->{
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(b->{minutes.clearFocus();seconds.clearFocus();minutes.setValue(fallback/60);seconds.setValue(fallback%60);error.setVisibility(View.GONE);});
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
     minutes.clearFocus();seconds.clearFocus();
     int value=minutes.getValue()*60+seconds.getValue();
     if(!PetVisibilityPolicy.validSeconds(value)){error.setText("Enter 5 seconds to 120 minutes.");error.setVisibility(View.VISIBLE);return;}
     prefs.edit().putInt(key,value).apply();result.setText(durationText(title,key,fallback));dialog.dismiss();
    });
   });
   dialog.show();
  });
  return result;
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
  if(pcSection!=null){
   String value=pairingImport?"Importing pairing file...":!prefs.getBoolean("pc_status",false)?"PC status off":!PetOverlayService.running?"Show the pet to connect":PetOverlayService.pcConnection;
   pcSection.setSummary(value);
  }
  if(pairButton!=null)pairButton.setEnabled(!pairingImport);if(forgetButton!=null)forgetButton.setEnabled(!pairingImport);
  if(notificationSection!=null){
   String value=!prefs.getBoolean("chat_notifications",false)?"Reactions off":ChatNotificationListener.allowed(this)?"Ready for ChatGPT notifications":"Notification access needed";
   notificationSection.setSummary(value);
  }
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
