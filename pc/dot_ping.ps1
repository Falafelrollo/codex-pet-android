# Opt-in fixed-ping adapter. No arbitrary text or target is accepted from the network.
$FixedDotPing='Pet refresh: run Rook Companion dot-refresh with actual state (working/waiting/idle). React only.'
# All Dot names in this user's bridge share the same request/result files.
# Use a per-user global mutex across interactive sessions, held for the life
# of the ping-enabled watcher. Status-only watchers remain independent.
function Enter-PingConsumer([string]$MutexName=("Global\RookCompanion-DotPingConsumer-"+[Security.Principal.WindowsIdentity]::GetCurrent().User.Value)){
    $mutex=[Threading.Mutex]::new($false,$MutexName)
    try{
        $owns=$false
        try{$owns=$mutex.WaitOne(0)}catch [Threading.AbandonedMutexException]{$owns=$true}
        if(-not $owns){throw "Another ping-enabled Dot watcher is already running"}
        return $mutex
    }catch{$mutex.Dispose();throw}
}
function Test-EmptyComposer([string]$Value,[string]$Text,[bool]$SendEnabled){
    if($SendEnabled){return $false}
    $v=$Value.Trim();$t=$Text.Trim()
    return ($v -ceq '' -or $v -ceq 'Send a message') -and ($t -ceq '' -or $t -ceq 'Send a message')
}
function Test-ExactPing([string]$Value,[string]$Text){
    return $Value.Trim() -ceq $FixedDotPing -and $Text.Trim() -ceq $FixedDotPing
}
# Accessibility Value/Text can update on different frames, especially when
# the desktop display is off. Only tolerate the known placeholder/fixed text.
function Test-PendingPing([string]$Value,[string]$Text){
    $v=$Value.Trim();$t=$Text.Trim()
    return ($v -ceq '' -or $v -ceq 'Send a message' -or $v -ceq $FixedDotPing) -and ($t -ceq '' -or $t -ceq 'Send a message' -or $t -ceq $FixedDotPing)
}
function Get-PingControls([string]$Name){
    $ae=[System.Windows.Automation.AutomationElement]
    $types=[System.Windows.Automation.ControlType]
    $docCond=[System.Windows.Automation.AndCondition]::new(
        [System.Windows.Automation.PropertyCondition]::new($ae::ControlTypeProperty,$types::Document),
        [System.Windows.Automation.PropertyCondition]::new($ae::NameProperty,$Name))
    $docs=@()
    foreach($p in (Get-Process ChatGPT -ErrorAction SilentlyContinue|Where-Object MainWindowHandle -ne 0)){
        try {
            $root=$ae::FromHandle($p.MainWindowHandle)
            foreach($d in $root.FindAll([System.Windows.Automation.TreeScope]::Descendants,$docCond)){
                if(-not $d.Current.IsOffscreen){$docs+=,$d}
            }
        } catch {return $null}
    }
    if($docs.Count -ne 1){return $null}
    $doc=$docs[0]
    # Require the explicit Dot profile button, not an ordinary chat with the same title.
    $button=[System.Windows.Automation.PropertyCondition]::new($ae::ControlTypeProperty,$types::Button)
    $profileCond=[System.Windows.Automation.AndCondition]::new($button,[System.Windows.Automation.PropertyCondition]::new($ae::NameProperty,("Open "+$Name+"'s profile")))
    $profiles=@($doc.FindAll([System.Windows.Automation.TreeScope]::Descendants,$profileCond))
    $header=$false
    if($profiles.Count -eq 1){
        $profile=$profiles[0]
        for($i=0;$i -lt 6 -and $profile;$i++){
            if($profile.Current.ClassName -match '(^|\s)header-[A-Za-z0-9_]+(\s|$)' -and $profile.Current.ClassName -match 'pointer-events-none'){$header=$true;break}
            $profile=[System.Windows.Automation.TreeWalker]::ControlViewWalker.GetParent($profile)
        }
    }
    if(-not $header){
        # The profile is intermittently absent when idle. Require the exact Dot sender
        # row and Dot messenger typing indicator within the same named document instead.
        $typing=$false;$sender=$false
        $bars=$doc.FindAll([System.Windows.Automation.TreeScope]::Descendants,[System.Windows.Automation.PropertyCondition]::new($ae::ControlTypeProperty,$types::StatusBar))
        foreach($bar in $bars){if($bar.Current.ClassName -ceq 'typing-indicator'){
            $parent=[System.Windows.Automation.TreeWalker]::ControlViewWalker.GetParent($bar)
            if($parent.Current.ClassName -match 'messages-scroll'){$typing=$true}
        }}
        $senderCond=[System.Windows.Automation.AndCondition]::new([System.Windows.Automation.PropertyCondition]::new($ae::ControlTypeProperty,$types::Group),[System.Windows.Automation.PropertyCondition]::new($ae::NameProperty,$Name))
        foreach($row in $doc.FindAll([System.Windows.Automation.TreeScope]::Descendants,$senderCond)){
            if($row.Current.ClassName -match '(^|\s)message-row(\s|$)'){
                $parent=[System.Windows.Automation.TreeWalker]::ControlViewWalker.GetParent($row)
                if($parent.Current.ClassName -match 'messages-scroll'){$sender=$true;break}
            }
        }
        if(-not ($typing -and $sender)){return $null}
    }
    $editCond=[System.Windows.Automation.AndCondition]::new(
        [System.Windows.Automation.PropertyCondition]::new($ae::ControlTypeProperty,$types::Edit),
        [System.Windows.Automation.PropertyCondition]::new($ae::NameProperty,'Message'))
    $edits=@($doc.FindAll([System.Windows.Automation.TreeScope]::Descendants,$editCond)|Where-Object {-not $_.Current.IsOffscreen -and $_.Current.ClassName -match '(^|\s)ProseMirror(\s|$)' -and $_.Current.IsEnabled})
    $sendCond=[System.Windows.Automation.AndCondition]::new($button,[System.Windows.Automation.PropertyCondition]::new($ae::NameProperty,'Send'))
    $sends=@($doc.FindAll([System.Windows.Automation.TreeScope]::Descendants,$sendCond)|Where-Object {-not $_.Current.IsOffscreen -and $_.Current.ClassName -match 'button-composer'})
    if($edits.Count -ne 1 -or $sends.Count -ne 1){return $null}
    $edit=$edits[0];$send=$sends[0]
    $v=$null;$t=$null;$invoke=$null
    if(-not $edit.TryGetCurrentPattern([System.Windows.Automation.ValuePattern]::Pattern,[ref]$v) -or $v.Current.IsReadOnly){return $null}
    if(-not $edit.TryGetCurrentPattern([System.Windows.Automation.TextPattern]::Pattern,[ref]$t)){return $null}
    if(-not $send.TryGetCurrentPattern([System.Windows.Automation.InvokePattern]::Pattern,[ref]$invoke)){return $null}
    return [pscustomobject]@{docId=($doc.GetRuntimeId() -join ',');editId=($edit.GetRuntimeId() -join ',');value=$v;text=$t;send=$send;invoke=$invoke}
}
function Same-Composer($a,$b){
    return $null -ne $a -and $null -ne $b -and $a.docId -ceq $b.docId -and $a.editId -ceq $b.editId
}
function Is-Empty($c){
    return $c -and (Test-EmptyComposer $c.value.Current.Value $c.text.DocumentRange.GetText(100) $c.send.Current.IsEnabled)
}
function Is-Ping($c){
    return $c -and (Test-ExactPing $c.value.Current.Value $c.text.DocumentRange.GetText(100))
}
function PC-Idle {
    # Only elapsed time since last input; no input contents or input history are captured.
    if(-not ('RookCompanion.InputIdle' -as [type])){
        Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
namespace RookCompanion {
 public static class InputIdle {
  [StructLayout(LayoutKind.Sequential)] struct Info { public uint Size; public uint Tick; }
  [DllImport("user32.dll")] static extern bool GetLastInputInfo(ref Info i);
  public static bool IsIdle() {
   var i = new Info { Size = (uint)Marshal.SizeOf(typeof(Info)) };
   return GetLastInputInfo(ref i) && unchecked((uint)Environment.TickCount - i.Tick) >= 1500;
  }
 }
}
"@
    }
    return [RookCompanion.InputIdle]::IsIdle()
}
function Send-FixedPing([string]$Name,[double]$Deadline){
    $original=$null;$staged=$false;$sentAttempted=$false
    try {
        for($i=0;$i -lt 3;$i++){$original=Get-PingControls $Name;if($original){break};Start-Sleep -Milliseconds 250}
        if(-not $original){return 'needs_chat'}
        if(-not (Is-Empty $original)){return 'draft_present'}
        if(-not (PC-Idle)){return 'pc_in_use'}
        # Check the same exact empty composer immediately before setting a fixed message.
        $check=Get-PingControls $Name
        if(-not (Same-Composer $original $check) -or -not (Is-Empty $check)){return 'draft_present'}
        if(-not (PC-Idle)){return 'pc_in_use'}
        if([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0 -gt $Deadline){return 'expired'}
        $staged=$true
        $check.value.SetValue($FixedDotPing)
        $ready=$null
        # A monitor-off desktop can process UI updates more slowly. Wait up to
        # six seconds, but never beyond the original request's expiry.
        for($i=0;$i -lt 24;$i++){
            Start-Sleep -Milliseconds 250
            if([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0 -gt $Deadline){return 'expired'}
            if(-not (PC-Idle)){return 'unconfirmed'}
            $current=Get-PingControls $Name
            if(-not (Same-Composer $original $current)){return 'unconfirmed'}
            if((Is-Ping $current) -and $current.send.Current.IsEnabled){$ready=$current;break}
            if(-not (Test-PendingPing $current.value.Current.Value $current.text.DocumentRange.GetText(100))){return 'draft_present'}
        }
        if(-not $ready){return 'not_supported'}
        $final=Get-PingControls $Name
        if(-not (Same-Composer $original $final) -or -not (Is-Ping $final) -or -not $final.send.Current.IsEnabled){return 'draft_present'}
        if(-not (PC-Idle)){return 'unconfirmed'}
        if([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0 -gt $Deadline){return 'expired'}
        $sentAttempted=$true
        $final.invoke.Invoke()
        # Never retry: only confirm if the same chat returns to an empty composer.
        for($i=0;$i -lt 8;$i++){
            Start-Sleep -Milliseconds 200
            $after=Get-PingControls $Name
            if((Same-Composer $original $after) -and (Is-Empty $after)){return 'sent'}
        }
        return 'unconfirmed'
    }catch{
        return 'unconfirmed'
    }finally{
        # Clean up only the exact text we staged in the same composer, never
        # after an attempted send or when the user has resumed using the PC.
        if($staged -and -not $sentAttempted -and $original){
            try{
                $c=Get-PingControls $Name
                if((Same-Composer $original $c) -and (Is-Ping $c) -and (PC-Idle)){$c.value.SetValue('')}
            }catch{}
        }
    }
}

function Write-PingResult([string]$Root,[string]$Id,[string]$State){
    $dst=Join-Path $Root 'ping-result.json';$tmp=Join-Path $Root 'ping-result.tmp'
    $record=@{id=$Id;state=$State}|ConvertTo-Json -Compress
    [IO.File]::WriteAllText($tmp,$record,[Text.UTF8Encoding]::new($false))
    Move-Item -LiteralPath $tmp -Destination $dst -Force
}
function Process-Ping([string]$Root,[string]$Name,[scriptblock]$SendAction={param($n,$deadline) Send-FixedPing $n $deadline}){
    # One writer (the global ping-consumer mutex) claims an eligible request before any UI action.
    $request=Join-Path $Root 'ping-request.json';$result=Join-Path $Root 'ping-result.json'
    if(-not (Test-Path -LiteralPath $request -PathType Leaf)){return}
    try {
        if((Get-Item -LiteralPath $request).Length -gt 256){return}
        $r=Get-Content -LiteralPath $request -Raw|ConvertFrom-Json
        if($r.id -isnot [string] -or $r.id -notmatch '^[A-Za-z0-9_-]{22}$'){return}
        $age=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0-[double]$r.time
        if($age -lt 0){return}
        if(Test-Path -LiteralPath $result -PathType Leaf){
            $old=Get-Content -LiteralPath $result -Raw|ConvertFrom-Json
            if($old.id -ceq $r.id){return}
        }
        if($age -gt 20){Write-PingResult $Root $r.id 'expired';return}
        Write-PingResult $Root $r.id 'processing'
        # No retries if the watcher/host exits after this point.
        try{ $state=& $SendAction $Name ([double]$r.time+20)}catch{$state='unconfirmed'}
        if($state -notin @('sent','needs_chat','draft_present','pc_in_use','not_supported','unconfirmed','failed','expired')){$state='unconfirmed'}
        Write-PingResult $Root $r.id $state
    }catch{}
}

# Single-tap resync only asks a watcher for one immediate read-only sample.
# Never touch native hooks, manual refreshes, the chat composer or PC display.
function Get-ResyncPending([string]$Root) {
    $request=Join-Path $Root 'resync-request.json'
    $result=Join-Path $Root 'resync-result.json'
    try {
        if(-not (Test-Path -LiteralPath $request -PathType Leaf) -or (Get-Item -LiteralPath $request).Length -gt 256){return $null}
        $r=Get-Content -LiteralPath $request -Raw|ConvertFrom-Json
        if($r.id -isnot [string] -or $r.id -cnotmatch '^[A-Za-z0-9_-]{22}$'){return $null}
        $age=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0-[double]$r.time
        if([double]::IsNaN($age) -or $age -lt 0 -or $age -gt 8){return $null}
        if(Test-Path -LiteralPath $result -PathType Leaf){
            if((Get-Item -LiteralPath $result).Length -gt 256){return $null}
            $old=Get-Content -LiteralPath $result -Raw|ConvertFrom-Json
            if($old.id -ceq $r.id -and $old.state -in @('sampled','no_activity','target_missing','ambiguous','header_unrecognized','uia_error','sample_error')){return $null}
        }
        return $r
    }catch{return $null}
}
function Process-Resync([string]$Root,[scriptblock]$Sample,[string]$MutexName=("Global\RookCompanion-Resync-"+[Security.Principal.WindowsIdentity]::GetCurrent().User.Value)) {
    if(-not (Get-ResyncPending $Root)){return $null}
    $mutex=[Threading.Mutex]::new($false,$MutexName);$owns=$false
    try {
        try{$owns=$mutex.WaitOne(0)}catch [Threading.AbandonedMutexException]{$owns=$true}
        if(-not $owns){return $null}
        $r=Get-ResyncPending $Root
        if(-not $r){return $null}
        # Only the existing status sampler is invoked. The return indicates
        # whether explicit activity was recognized, not a fabricated idle event.
        $activity=& $Sample
        $state=if($activity -and $activity.activity){'sampled'}elseif($activity -and $activity.outcome -in @('no_activity','target_missing','ambiguous','header_unrecognized','uia_error','sample_error')){$activity.outcome}else{'no_activity'}
        $record=@{id=$r.id;state=$state}|ConvertTo-Json -Compress
        $dst=Join-Path $Root 'resync-result.json'
        $tmp=Join-Path $Root ('.resync-'+[guid]::NewGuid().ToString('N')+'.tmp')
        try {
            [IO.File]::WriteAllText($tmp,$record,[Text.UTF8Encoding]::new($false))
            for($i=0;$i -lt 3;$i++){
                try{Move-Item -LiteralPath $tmp -Destination $dst -Force;break}
                catch{if($i -eq 2){throw};Start-Sleep -Milliseconds 50}
            }
        }finally{if(Test-Path -LiteralPath $tmp){Remove-Item -LiteralPath $tmp -Force}}
        return [pscustomobject]@{activity=$activity}
    }catch{return $null}
    finally{if($owns){$mutex.ReleaseMutex()};$mutex.Dispose()}
}
