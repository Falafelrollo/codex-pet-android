# Optional, read-only status adapter for one visible ChatGPT Dot chat on Windows.
# Status-only by default. Optional fixed ping requires explicit enablement and never accepts arbitrary commands.
param(
    [Parameter(Mandatory=$true)][ValidateLength(1,80)][string]$DotName,
    [ValidateRange(0,86400)][int]$DurationSeconds=0,
    [switch]$ProbeOnly,
    [switch]$IncludeDetails,
    [switch]$EnablePing
)
$ErrorActionPreference='Stop'
# The adjacent helper also provides read-only resync. Keep status-only/manual
# setups working if the older optional helper is absent.
$ResyncSupported=$false
if(-not $ProbeOnly){
    $helper=Join-Path $PSScriptRoot 'dot_ping.ps1'
    if(Test-Path -LiteralPath $helper -PathType Leaf){. $helper;$ResyncSupported=[bool](Get-Command Get-ResyncPending,Process-Resync -ErrorAction SilentlyContinue|Measure-Object|Where-Object Count -eq 2)}
    elseif($EnablePing){throw 'The fixed ping helper is missing'}
}
Add-Type -AssemblyName UIAutomationClient,UIAutomationTypes
$ae=[System.Windows.Automation.AutomationElement]
$types=[System.Windows.Automation.ControlType]
$documentCondition=[System.Windows.Automation.PropertyCondition]::new($ae::ControlTypeProperty,$types::Document)
$nameCondition=[System.Windows.Automation.PropertyCondition]::new($ae::NameProperty,$DotName)
$dotDocument=[System.Windows.Automation.AndCondition]::new($documentCondition,$nameCondition)
$barCondition=[System.Windows.Automation.PropertyCondition]::new($ae::ControlTypeProperty,$types::StatusBar)
$iconCondition=[System.Windows.Automation.PropertyCondition]::new($ae::ControlTypeProperty,$types::Image)
$textCondition=[System.Windows.Automation.PropertyCondition]::new($ae::ControlTypeProperty,$types::Text)
$barClass='relative flex max-w-full min-w-0 items-center justify-center gap-1 text-sm leading-5'
$known=@('Working','Thinking','Using browser','Using computer','Using tools','Searching the web')
# Windows readers may briefly hold a lease file without delete sharing.
# Retry only the same local write/delete for a bounded time. A failed
# publication never refreshes its previous timestamp or stops the watcher.
function Clear-StatusRecord([string]$Path) {
    if(-not $Path){return $true}
    for($i=0;$i -lt 4;$i++){
        try{[IO.File]::Delete($Path);return $true}
        catch{if($i -lt 3){Start-Sleep -Milliseconds 75}}
    }
    return $false
}
function Write-StatusRecord([string]$Path,[string]$Temp,[string]$Json) {
    try{
        [IO.File]::WriteAllText($Temp,$Json,[Text.UTF8Encoding]::new($false))
        for($i=0;$i -lt 4;$i++){
            try{
                if([IO.File]::Exists($Path)){[IO.File]::Replace($Temp,$Path,[NullString]::Value)}
                else{[IO.File]::Move($Temp,$Path)}
                return $true
            }catch{if($i -lt 3){Start-Sleep -Milliseconds 75}}
        }
        return $false
    }catch{return $false}
    finally{[void](Clear-StatusRecord $Temp)}
}
function Read-Activity {
    # Query only a single visible Document with the exact selected Dot name.
    # No new chat contents are inspected for diagnostics.
    $docs=@()
    foreach($p in (Get-Process ChatGPT -ErrorAction SilentlyContinue | Where-Object MainWindowHandle -ne 0)){
        try {
            $root=$ae::FromHandle($p.MainWindowHandle)
            foreach($doc in $root.FindAll([System.Windows.Automation.TreeScope]::Descendants,$dotDocument)){
                if(-not $doc.Current.IsOffscreen){$docs+=,$doc}
            }
        } catch { return [pscustomobject]@{outcome='uia_error';activity='';detail=''} }
    }
    if($docs.Count -eq 0){return [pscustomobject]@{outcome='target_missing';activity='';detail=''}}
    if($docs.Count -ne 1){return [pscustomobject]@{outcome='ambiguous';activity='';detail=''}}
    $labels=@();$details=@();$headerSeen=$false
    foreach($bar in $docs[0].FindAll([System.Windows.Automation.TreeScope]::Descendants,$barCondition)){
        $c=$bar.Current
        if($c.IsOffscreen -or $c.ClassName -ne $barClass){continue}
        $parent=[System.Windows.Automation.TreeWalker]::ControlViewWalker.GetParent($bar)
        if(-not $parent -or $parent.Current.ClassName -notmatch '(^|\s)pointer-events-none(\s|$)' -or $parent.Current.ClassName -notmatch '(^|\s)header-[A-Za-z0-9_]+(\s|$)'){continue}
        $headerSeen=$true
        foreach($icon in $bar.FindAll([System.Windows.Automation.TreeScope]::Descendants,$iconCondition)){
            $label=$icon.Current.Name
            if($known -ccontains $label){$labels+= $label}
        }
        if($IncludeDetails){
            foreach($text in $parent.FindAll([System.Windows.Automation.TreeScope]::Descendants,$textCondition)){
                $c=$text.Current
                if($c.IsOffscreen -or $c.Name -eq $DotName){continue}
                $d=($c.Name -replace '\s+',' ').Trim()
                if($d.Length -gt 0 -and $d.Length -le 80 -and $d -notmatch '://|@|[/\\]|[A-Za-z0-9_-]{32,}' -and $d -notin @('Working','Idle','Waiting','Ready','Interrupted')){$details+=$d}
            }
        }
    }
    if($labels.Count -eq 1){return [pscustomobject]@{outcome='sampled';activity=$labels[0];detail=if($details.Count -eq 1){$details[0]}else{''}}}
    # The header can legitimately be absent when idle. Do not equate this
    # diagnostic with actual idle or infer a new Working state from other UI.
    if($headerSeen){return [pscustomobject]@{outcome='header_unrecognized';activity='';detail=''}}
    return [pscustomobject]@{outcome='no_activity';activity='';detail=''}
}
$sha=[Security.Cryptography.SHA256]::Create()
$id=([BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes("dot-ui-v1:"+$DotName)))).Replace('-','').ToLowerInvariant()
$sha.Dispose()
$mutex=[Threading.Mutex]::new($false,"Local\RookCompanion-DotWatcher-$id")
$owns=$false
$pingMutex=$null
try {
    if(-not $ProbeOnly){
        try{$owns=$mutex.WaitOne(0)}catch [Threading.AbandonedMutexException]{$owns=$true}
        if(-not $owns){throw "A watcher for this Dot is already running"}
        if($EnablePing){$pingMutex=Enter-PingConsumer}
    }
    $folder=Join-Path $env:LOCALAPPDATA 'RookCompanion\status\dot-events'
    $healthFolder=Join-Path (Split-Path -Parent $folder) 'watcher-health'
    if(-not $ProbeOnly){
        $statusRoot=Split-Path -Parent $folder
        if(-not (Test-Path -LiteralPath (Join-Path $statusRoot 'status_bridge.py') -PathType Leaf)){throw "Set up the PC status bridge first"}
        New-Item -ItemType Directory -Path $folder,$healthFolder -Force|Out-Null
    }
    $eventPath=Join-Path $folder "$id.json"
    $tempPath=Join-Path $folder "$id.tmp"
    $healthPath=Join-Path $healthFolder "$id.json"
    $healthTemp=Join-Path $healthFolder "$id.tmp"
    $end=if($DurationSeconds -gt 0){(Get-Date).AddSeconds($DurationSeconds)}else{[datetime]::MaxValue}
    function Sample-Activity {
        try{$sample=Read-Activity}catch{$sample=[pscustomobject]@{outcome='uia_error';activity='';detail=''}}
        if(-not $ProbeOnly){
            try{
                if($sample.activity){
                    # Renew only an explicitly observed 10-second lease.
                    $record=@{activity=$sample.activity;time=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0}
                    if($IncludeDetails -and $sample.detail){$record.detail=$sample.detail}
                    $record=$record|ConvertTo-Json -Compress
                    if(-not (Write-StatusRecord $eventPath $tempPath $record)){throw 'Status publication failed'}
                }elseif(-not (Clear-StatusRecord $eventPath)){throw 'Status cleanup failed'}
            }catch{$sample=[pscustomobject]@{outcome='sample_error';activity='';detail=''}}
            # Heartbeat conveys only an allowlisted sample outcome and time,
            # even for a normal idle/missing/ambiguous window. Never a hook.
            try{
                $health=@{sample=$sample.outcome;time=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0}|ConvertTo-Json -Compress
                [void](Write-StatusRecord $healthPath $healthTemp $health)
            }catch{}
        }
        return $sample
    }
    $last='__start__'
    while((Get-Date) -lt $end){
        $resynced=$null
        if($ResyncSupported){$resynced=Process-Resync $statusRoot {Sample-Activity}}
        if($null -ne $resynced){$activity=$resynced.activity}else{try{$activity=Sample-Activity}catch{$activity=$null}}
        if($EnablePing -and -not $ProbeOnly){Process-Ping $statusRoot $DotName}
        $summary=if($activity -and $activity.activity){$activity.activity}elseif($activity){$activity.outcome}else{'sample_error'}
        if($summary -ne $last){Write-Output $summary;$last=$summary}
        # Normal UI polling remains 2s; a pending status-only resync wakes just
        # this wait loop within 250ms. It never wakes/unlocks the monitor or PC.
        if($ResyncSupported){
            for($i=0;$i -lt 8 -and (Get-Date) -lt $end;$i++){
                Start-Sleep -Milliseconds 250
                if(Get-ResyncPending $statusRoot){break}
            }
        }else{Start-Sleep -Seconds 2}
    }
}finally{
    try{
        if($owns){
            if(-not $ProbeOnly){
                # Cleanup is advisory; the ten-second leases expire if locked.
                [void](Clear-StatusRecord $eventPath)
                [void](Clear-StatusRecord $tempPath)
                [void](Clear-StatusRecord $healthPath)
                [void](Clear-StatusRecord $healthTemp)
            }
        }
    }finally{
        if($pingMutex){$pingMutex.ReleaseMutex();$pingMutex.Dispose()}
        if($owns){$mutex.ReleaseMutex()}
        $mutex.Dispose()
    }
}
