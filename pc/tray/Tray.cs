using System;
using System.Drawing;
using System.IO;
using System.Reflection;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Win32;

namespace RookTray {
 internal static class Startup {
  private const string KeyName="Software\\Microsoft\\Windows\\CurrentVersion\\Run", ValueName="Rook Companion Tray";
  private static string Expected{get{return Policy.Quote(Application.ExecutablePath)+" --tray";}}
  public static int State(){
   using(var key=Registry.CurrentUser.OpenSubKey(KeyName)){
    if(key==null)return 0;object value=key.GetValue(ValueName,null,RegistryValueOptions.DoNotExpandEnvironmentNames);
    if(value==null)return 0;
    return value is string&&String.Equals((string)value,Expected,StringComparison.OrdinalIgnoreCase)?1:-1;
   }
  }
  public static void Set(bool enabled){
   if(State()<0)throw new InvalidOperationException("The existing Rook tray startup entry points somewhere else; it is protected. Review it in Windows first.");
   using(var key=Registry.CurrentUser.CreateSubKey(KeyName)){
    if(enabled)key.SetValue(ValueName,Expected,RegistryValueKind.String);
    else key.DeleteValue(ValueName,false);
   }
  }
 }
 internal sealed class TrayForm:Form {
  private readonly NotifyIcon icon;
  private readonly Manager manager=new Manager(Policy.Root,new Scheduler(Policy.Root));
  private readonly Remote remote;
  private readonly Label bridge=new Label(),watcher=new Label(),files=new Label(),message=new Label();
  private readonly TextBox python=new TextBox(),dot=new TextBox();
  private readonly CheckBox bridgeBoot=new CheckBox(),watcherBoot=new CheckBox(),details=new CheckBox(),ping=new CheckBox(),phoneUpdates=new CheckBox(),trayBoot=new CheckBox();
  private readonly Button apply=new Button(),install=new Button(),startBridge=new Button(),stopBridge=new Button(),startWatcher=new Button(),stopWatcher=new Button();
  private readonly System.Windows.Forms.Timer timer=new System.Windows.Forms.Timer();
  private bool busy,exiting,loaded,startedInTray;
  private bool initialConfigLoaded;
  public TrayForm(bool hidden){
   startedInTray=hidden;remote=new Remote(Policy.Root,manager);
   Text="Rook Companion Tray";Icon=SystemIcons.Application;MinimumSize=new Size(650,610);Size=new Size(685,655);
   StartPosition=FormStartPosition.CenterScreen;
   var layout=new TableLayoutPanel{Dock=DockStyle.Fill,ColumnCount=1,RowCount=8,Padding=new Padding(16),AutoScroll=true};
   layout.RowStyles.Add(new RowStyle(SizeType.Absolute,35));
   layout.RowStyles.Add(new RowStyle(SizeType.Absolute,72));
   layout.RowStyles.Add(new RowStyle(SizeType.Absolute,60));
   layout.RowStyles.Add(new RowStyle(SizeType.Absolute,58));
   layout.RowStyles.Add(new RowStyle(SizeType.Absolute,50));
   layout.RowStyles.Add(new RowStyle(SizeType.Absolute,112));
   layout.RowStyles.Add(new RowStyle(SizeType.Absolute,65));
   layout.RowStyles.Add(new RowStyle(SizeType.Percent,100));
   Controls.Add(layout);
   layout.Controls.Add(new Label{Text="ROOK COMPANION / PC",Dock=DockStyle.Fill,Font=new Font(Font.FontFamily,15,FontStyle.Bold)},0,0);
   var state=new TableLayoutPanel{Dock=DockStyle.Fill,ColumnCount=2,RowCount=1};
   state.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,50));state.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,50));
   ConfigureLabel(bridge,"Status bridge: checking...");ConfigureLabel(watcher,"Dot watcher: checking...");
   state.Controls.Add(bridge,0,0);state.Controls.Add(watcher,1,0);layout.Controls.Add(state,0,1);
   var scriptRow=Row();ConfigureLabel(files,"Scripts: checking...");files.AutoSize=false;files.Width=315;files.Height=48;
   ButtonStyle(install,"Install / update bundled scripts",175);install.Click+=(s,e)=>Install();scriptRow.Controls.Add(files);scriptRow.Controls.Add(install);
   var reload=new Button{Text="Refresh",Width=80,Height=30};reload.Click+=(s,e)=>RefreshState(false);scriptRow.Controls.Add(reload);layout.Controls.Add(scriptRow,0,2);
   var pythonRow=Row();pythonRow.Controls.Add(new Label{Text="Python executable",AutoSize=true,Margin=new Padding(0,8,6,0)});
   python.Width=350;pythonRow.Controls.Add(python);
   var choose=new Button{Text="Browse…",Width=90,Height=28};choose.Click+=(s,e)=>ChoosePython();pythonRow.Controls.Add(choose);
   layout.Controls.Add(pythonRow,0,3);
   var dotRow=Row();dotRow.Controls.Add(new Label{Text="Dot name",AutoSize=true,Margin=new Padding(0,7,10,0)});dot.Width=235;dotRow.Controls.Add(dot);
   var reloadConfig=new Button{Text="Read current task settings",Width=195,Height=29};
   reloadConfig.Click+=(s,e)=>{initialConfigLoaded=false;RefreshState(true);};dotRow.Controls.Add(reloadConfig);layout.Controls.Add(dotRow,0,4);
   var options=new FlowLayoutPanel{Dock=DockStyle.Fill,WrapContents=true,FlowDirection=FlowDirection.LeftToRight};
   Check(bridgeBoot,"Start bridge at sign-in");Check(watcherBoot,"Start watcher at sign-in");
   Check(details,"Share short activity details (optional)");Check(ping,"Enable fixed double-tap refresh (optional)");
   Check(phoneUpdates,"Allow signed PC updates from paired phone (optional)");Check(trayBoot,"Start tray manager at sign-in");trayBoot.CheckedChanged+=(s,e)=>{if(loaded&&StateSafe())message.Text="Tray startup will be changed when you apply settings.";};
   options.Controls.Add(bridgeBoot);options.Controls.Add(watcherBoot);options.Controls.Add(details);options.Controls.Add(ping);options.Controls.Add(phoneUpdates);options.Controls.Add(trayBoot);layout.Controls.Add(options,0,5);
   var controls=Row();ButtonStyle(apply,"Apply task settings",142);apply.Click+=(s,e)=>Apply();controls.Controls.Add(apply);
   ButtonStyle(startBridge,"Start bridge",94);startBridge.Click+=(s,e)=>Operation("Starting bridge…",()=>{manager.StartOne(false);return "Bridge started.";});
   ButtonStyle(stopBridge,"Stop bridge",91);stopBridge.Click+=(s,e)=>Operation("Stopping bridge…",()=>{manager.StopOne(false);return "Bridge stopped.";});
   ButtonStyle(startWatcher,"Start watcher",100);startWatcher.Click+=(s,e)=>Operation("Starting watcher…",()=>{manager.StartOne(true);return "Watcher started.";});
   ButtonStyle(stopWatcher,"Stop watcher",96);stopWatcher.Click+=(s,e)=>Operation("Stopping watcher…",()=>{manager.StopOne(true);return "Watcher stopped.";});
   controls.Controls.Add(startBridge);controls.Controls.Add(stopBridge);controls.Controls.Add(startWatcher);controls.Controls.Add(stopWatcher);layout.Controls.Add(controls,0,6);
   ConfigureLabel(message,"Local status only. Close this window to keep the tray icon. No Tailscale, lock, display, or unrelated task settings are changed.");
   layout.Controls.Add(message,0,7);
   icon=new NotifyIcon{Icon=SystemIcons.Application,Text="Rook Companion",Visible=true};
   icon.DoubleClick+=(s,e)=>ShowWindow();
   var menu=new ContextMenuStrip();
   menu.Items.Add("Open Rook Companion",null,(s,e)=>ShowWindow());menu.Items.Add("Refresh status",null,(s,e)=>RefreshState(false));
   menu.Items.Add(new ToolStripSeparator());menu.Items.Add("Exit tray manager",null,(s,e)=>{if(busy){MessageBox.Show("Wait for the current operation to finish.","Rook Companion");return;}exiting=true;Close();});
   icon.ContextMenuStrip=menu;
   FormClosing+=(s,e)=>{if(!exiting&&e.CloseReason==CloseReason.UserClosing){e.Cancel=true;Hide();}};
   FormClosed+=(s,e)=>{timer.Stop();remote.ClearHeartbeat();icon.Visible=false;icon.Dispose();};
   Shown+=(s,e)=>{loaded=true;if(startedInTray)Hide();RefreshState(true);};
   timer.Interval=5000;timer.Tick+=(s,e)=>RefreshState(false);timer.Start();
   SetButtons(null);
  }
  private bool StateSafe(){try{return Startup.State()>=0;}catch{return false;}}
  private static FlowLayoutPanel Row(){return new FlowLayoutPanel{Dock=DockStyle.Fill,FlowDirection=FlowDirection.LeftToRight,WrapContents=true,Margin=new Padding(0)};}
  private static void ConfigureLabel(Label label,string text){label.Text=text;label.Dock=DockStyle.Fill;label.Margin=new Padding(0,5,4,0);}
  private static void ButtonStyle(Button button,string title,int width){button.Text=title;button.Width=width;button.Height=30;button.Margin=new Padding(0,2,4,2);}
  private static void Check(CheckBox box,string title){box.Text=title;box.AutoSize=true;box.Margin=new Padding(0,3,14,3);}
  private void ShowWindow(){if(IsDisposed)return;Show();WindowState=FormWindowState.Normal;Activate();RefreshState(false);}
  private void ChoosePython(){
   using(var dialog=new OpenFileDialog{Title="Choose Python 3 executable",Filter="Python executable|python.exe;pythonw.exe|Executables|*.exe",CheckFileExists=true,Multiselect=false}){
    if(dialog.ShowDialog(this)!=DialogResult.OK)return;
    if(!Policy.PythonPath(dialog.FileName)){MessageBox.Show(this,"Choose a local python.exe or pythonw.exe.","Invalid executable");return;}
    string peer=Path.Combine(Path.GetDirectoryName(dialog.FileName),"pythonw.exe");python.Text=File.Exists(peer)?peer:dialog.FileName;
   }
  }
  private void LoadConfig(Snapshot state){
   if(initialConfigLoaded)return;
   initialConfigLoaded=true;
   python.Text=state.Bridge.Recognized?state.Bridge.Python:"";
   dot.Text=state.Watcher.Recognized?state.Watcher.Dot:"Rook";
   bridgeBoot.Checked=state.Bridge.Exists?state.Bridge.Startup:true;watcherBoot.Checked=state.Watcher.Exists?state.Watcher.Startup:true;
   details.Checked=state.Watcher.Recognized&&state.Watcher.Details;
   ping.Checked=state.Bridge.Recognized&&state.Bridge.Ping&&state.Watcher.Recognized&&state.Watcher.Ping;
   phoneUpdates.Checked=state.Bridge.Recognized&&state.Bridge.Updates;
   try{int startup=Startup.State();trayBoot.Checked=startup==1;trayBoot.Enabled=startup>=0;if(startup<0)message.Text="Existing tray startup entry is unrecognized and protected.";}catch{trayBoot.Enabled=false;}
   if(state.Bridge.Recognized&&state.Watcher.Recognized&&state.Bridge.Ping!=state.Watcher.Ping)message.Text="Bridge and watcher ping settings differ. Review and apply to synchronize.";
  }
  private void SetButtons(Snapshot s){
   bool safe=s!=null&&s.ScriptsSafe&&(!s.Bridge.Exists||s.Bridge.Recognized)&&(!s.Watcher.Exists||s.Watcher.Recognized)&&!busy;
   install.Enabled=safe&&!s.FilesCurrent;apply.Enabled=safe&&s.FilesCurrent;
   startBridge.Enabled=safe&&s.Bridge.Recognized&&!s.Bridge.Running&&s.Bridge.Enabled;
   startWatcher.Enabled=safe&&s.Watcher.Recognized&&!s.Watcher.Running&&s.Watcher.Enabled;
   stopBridge.Enabled=!busy&&s!=null&&s.Bridge.Recognized&&s.Bridge.Running;
   stopWatcher.Enabled=!busy&&s!=null&&s.Watcher.Recognized&&s.Watcher.Running;
  }
  private void Render(Snapshot s){
   bridge.Text="Status bridge: "+s.Bridge.Label+"\n"+s.Health;
   watcher.Text="Dot watcher: "+s.Watcher.Label+"\n"+s.Observation;
   files.Text=s.Files+"\n"+s.Updater;icon.Text=("Rook: "+s.Health+" / "+s.Watcher.Label).Substring(0,Math.Min(63,("Rook: "+s.Health+" / "+s.Watcher.Label).Length));
   if(!s.ScriptsSafe||s.Bridge.Exists&&!s.Bridge.Recognized||s.Watcher.Exists&&!s.Watcher.Recognized){
    message.Text="Unrecognized files or task configuration detected. No automatic changes are permitted.";
   }
   LoadConfig(s);SetButtons(s);
  }
  private void RefreshState(bool config){
   if(busy||IsDisposed)return;busy=true;SetButtons(null);
   Task.Factory.StartNew(()=>{
    string result=remote.Poll();Snapshot snapshot=manager.Read();if(result!=null)snapshot.Updater=result;return snapshot;
   },CancellationToken.None,TaskCreationOptions.None,TaskScheduler.Default).ContinueWith(task=>{
    if(IsDisposed)return;
    busy=false;
    if(task.IsFaulted){message.Text="Could not read local Rook status: "+task.Exception.GetBaseException().Message;SetButtons(null);}
    else Render(task.Result);
   },TaskScheduler.FromCurrentSynchronizationContext());
  }
  private void Operation(string title,Func<string> action){
   if(busy)return;busy=true;timer.Stop();SetButtons(null);message.Text=title;
   Task.Factory.StartNew(action,CancellationToken.None,TaskCreationOptions.None,TaskScheduler.Default).ContinueWith(task=>{
    if(IsDisposed)return;busy=false;
    message.Text=task.IsFaulted?task.Exception.GetBaseException().Message:task.Result;
    if(task.IsFaulted)MessageBox.Show(this,message.Text,"Rook Companion",MessageBoxButtons.OK,MessageBoxIcon.Warning);
    timer.Start();RefreshState(false);
   },TaskScheduler.FromCurrentSynchronizationContext());
  }
  private void Install(){
   if(MessageBox.Show(this,"Install the scripts embedded in this manager? Only recognized Rook tasks will be paused and restored. Existing pairing and previous scripts are preserved. No files are downloaded.","Install bundled PC scripts",MessageBoxButtons.YesNo,MessageBoxIcon.Question)!=DialogResult.Yes)return;
   Operation("Installing bundled scripts…",()=>manager.Install());
  }
  private void Apply(){
   var config=new Config{Python=python.Text.Trim(),Dot=dot.Text.Trim(),BridgeStartup=bridgeBoot.Checked,WatcherStartup=watcherBoot.Checked,Details=details.Checked,Ping=ping.Checked,Updates=phoneUpdates.Checked};
   bool changeTray=trayBoot.Enabled,boot=trayBoot.Checked;
   if(!Policy.PythonPath(config.Python)||!File.Exists(config.Python)||!Policy.DotName(config.Dot)){MessageBox.Show(this,"Select python.exe / pythonw.exe and a Dot name of 1–80 letters, digits or ordinary name punctuation.","Invalid settings");return;}
   if(MessageBox.Show(this,"Apply these settings to the two recognized Rook tasks? Any running Rook tasks will briefly stop and restart. Ping, detailed captions and paired-phone signed update requests are opt-in. No other tasks will be changed.","Apply Rook task settings",MessageBoxButtons.YesNo,MessageBoxIcon.Question)!=DialogResult.Yes)return;
   Operation("Applying task settings…",()=>{
    string result=manager.Configure(config);
    if(changeTray){try{Startup.Set(boot);}catch(Exception e){return result+" Tray startup was not changed: "+e.Message;}}
    return result;
   });
  }
 }
 internal static class Program {
  [STAThread]private static void Main(string[] args){
   bool owns=false;
   using(var mutex=new System.Threading.Mutex(false,"Global\\RookCompanion-Tray-"+System.Security.Principal.WindowsIdentity.GetCurrent().User.Value)){
    try{try{owns=mutex.WaitOne(0);}catch(AbandonedMutexException){owns=true;}
     if(!owns){MessageBox.Show("Rook Companion is already in your system tray.","Rook Companion");return;}
     Application.EnableVisualStyles();Application.SetCompatibleTextRenderingDefault(false);
     Application.Run(new TrayForm(Array.IndexOf(args,"--tray")>=0));
    }finally{if(owns)mutex.ReleaseMutex();}
   }
  }
 }
}
