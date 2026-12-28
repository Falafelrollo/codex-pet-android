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
 private boolean importing,resumed;private final Handler h=new Handler(Looper.getMainLooper());private final ExecutorService io=Executors.newSingleThreadExecutor();
 private final Runnable tick=new Runnable(){public void run(){if(resumed){refresh();h.postDelayed(this,700);}}};
 private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
 private GradientDrawable box(int color,int r){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r));return b;}
 private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
 private void add(LinearLayout l,View v,int height,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(top);l.addView(v,p);}
 private Button button(String label,boolean primary){Button b=new Button(this);b.setAllCaps(false);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(primary?BG:FG);b.setText(label);b.setBackground(box(primary?ACCENT:PANEL,13));b.setStateListAnimator(null);return b;}
 private LinearLayout card(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(16),dp(14),dp(16),dp(14));l.setBackground(box(PANEL,18));return l;}
 @Override public void onCreate(Bundle state){super.onCreate(state);prefs=getSharedPreferences(PetOverlayService.PREFS,MODE_PRIVATE);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(18),dp(20),dp(26));root.setBackgroundColor(BG);scroll.addView(root);setContentView(scroll);
  add(root,text("ROOK / PERSONAL COMPANION",12,ACCENT,true),-2,0);add(root,text("Your little companion",27,FG,true),-2,5);
  add(root,text("A floating pet for your Android phone",14,MUTED,false),-2,5);
  LinearLayout hero=card();hero.setGravity(Gravity.CENTER_HORIZONTAL);preview=new PetView(this);LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(138),dp(150));size.gravity=Gravity.CENTER;hero.addView(preview,size);
  status=text("",14,FG,true);status.setGravity(Gravity.CENTER);add(hero,status,-2,6);add(root,hero,-2,18);
  importButton=button("Import pet sprite sheet",true);add(root,importButton,52,16);importButton.setOnClickListener(v->choose());
  show=button("Show pet over apps",true);hide=button("Hide pet",false);LinearLayout actions=new LinearLayout(this);actions.addView(show,new LinearLayout.LayoutParams(0,dp(52),1));LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,dp(52),1);hp.leftMargin=dp(10);actions.addView(hide,hp);add(root,actions,-2,10);
  show.setOnClickListener(v->showPet());hide.setOnClickListener(v->{stopService(new Intent(this,PetOverlayService.class));refresh();});
  add(root,text("Drag to move. Tap to wave or jump. Hold the pet, or tap Hide in its notification, to dismiss it.",13,MUTED,false),-2,9);
  LinearLayout options=card();add(options,text("Appearance",18,FG,true),-2,0);
  sizeText=text("",14,MUTED,false);add(options,sizeText,-2,10);SeekBar bar=new SeekBar(this);bar.setMax(72);bar.setProgress(PetModel.size(prefs.getInt("size",80))-48);bar.setContentDescription("Pet size");add(options,bar,43,3);
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int n,boolean user){sizeText.setText("Pet size: "+(48+n)+" dp");if(user)prefs.edit().putInt("size",48+n).apply();}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
  sizeText.setText("Pet size: "+PetModel.size(prefs.getInt("size",80))+" dp");
  Switch animate=toggle("Animate pet","animate",true);animate.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("animate",on).apply();preview.setAnimate(on);});add(options,animate,48,3);
  Switch roam=toggle("Gentle roaming","roam",false);add(options,roam,48,3);
  add(options,text("Animation preview (manual, not connected to Codex)",13,MUTED,false),-2,12);
  String[] names={"Idle","Walk right","Walk left","Wave","Jump","Failed","Waiting","Working","Review"};
  Spinner demo=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);demo.setAdapter(adapter);demo.setSelection(PetModel.fromIndex(prefs.getInt("demo",0)).ordinal());add(options,demo,48,3);
  demo.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> v){}public void onItemSelected(AdapterView<?> a,View v,int i,long id){prefs.edit().putInt("demo",i).apply();preview.setBase(PetModel.fromIndex(i));}});
  preview.setBase(PetModel.fromIndex(prefs.getInt("demo",0)));preview.setAnimate(prefs.getBoolean("animate",true));add(root,options,-2,18);
  add(root,text("PRIVATE BY DESIGN",12,ACCENT,true),-2,18);
  add(root,text("No internet or screen access. Only the small floating pet receives touch input. Android controls whether overlays are visible on sensitive screens. This prototype does not read Codex or ChatGPT conversations.",13,MUTED,false),-2,6);refresh();
 }
 private Switch toggle(String label,String key,boolean def){Switch s=new Switch(this);s.setText(label);s.setTextColor(FG);s.setTextSize(15);s.setPadding(0,0,dp(5),0);s.setChecked(prefs.getBoolean(key,def));s.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(key,on).apply());return s;}
 private void choose(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/png","image/webp"});startActivityForResult(i,4);}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
  if(request!=4||result!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();importing=true;status.setText("Importing sprite sheet...");refresh();io.submit(()->{
   try{SpriteAtlas.importSheet(this,uri);runOnUiThread(()->{if(isDestroyed())return;importing=false;prefs.edit().putLong("atlas_revision",System.currentTimeMillis()).apply();preview.reload();refresh();Toast.makeText(this,"Pet imported",Toast.LENGTH_SHORT).show();});}
   catch(Exception e){runOnUiThread(()->{if(isDestroyed())return;importing=false;refresh();new AlertDialog.Builder(this).setTitle("Could not import pet").setMessage(e.getMessage()==null?"Choose a valid transparent sprite sheet.":e.getMessage()).setPositiveButton("OK",null).show();});}
  });
 }
 private void showPet(){
  if(SpriteAtlas.get(this)==null){choose();return;}
  if(!Settings.canDrawOverlays(this)){
   new AlertDialog.Builder(this).setTitle("Allow display over other apps").setMessage("Android requires this permission for the floating character. Enable Rook Companion in system settings, return here, and tap Show pet.")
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
  status.setText(importing?"Importing sprite sheet...":!has?"Import a pet sprite sheet":running?"Rook is floating":allowed?"Ready to show":"Overlay permission needed");
  show.setText(!has?"Choose pet":!allowed?"Allow overlay":"Show pet");show.setEnabled(!importing&&!running);hide.setEnabled(running);importButton.setEnabled(!importing);
  show.setAlpha(show.isEnabled()?1f:.5f);hide.setAlpha(hide.isEnabled()?1f:.5f);
 }
 @Override protected void onResume(){super.onResume();resumed=true;refresh();h.post(tick);}
 @Override protected void onPause(){super.onPause();resumed=false;h.removeCallbacks(tick);}
 @Override protected void onDestroy(){h.removeCallbacksAndMessages(null);io.shutdownNow();super.onDestroy();}
}
