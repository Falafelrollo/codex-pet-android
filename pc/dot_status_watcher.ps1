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
if($EnablePing -and -not $ProbeOnly){. (Join-Path $PSScriptRoot 'dot_ping.ps1')}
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
function Read-Activity {
    # Query only a single visible Document with the exact selected Dot name.
    $docs=@()
    foreach($p in (Get-Process ChatGPT -ErrorAction SilentlyContinue | Where-Object MainWindowHandle -ne 0)){
        try {
            $root=$ae::FromHandle($p.MainWindowHandle)
            foreach($doc in $root.FindAll([System.Windows.Automation.TreeScope]::Descendants,$dotDocument)){
                if(-not $doc.Current.IsOffscreen){$docs+=,$doc}
            }
        } catch { return $null }
    }
    if($docs.Count -ne 1){return $null}
    $labels=@();$details=@()
    foreach($bar in $docs[0].FindAll([System.Windows.Automation.TreeScope]::Descendants,$barCondition)){
        $c=$bar.Current
        if($c.IsOffscreen -or $c.ClassName -ne $barClass){continue}
        $parent=[System.Windows.Automation.TreeWalker]::ControlViewWalker.GetParent($bar)
        if(-not $parent -or $parent.Current.ClassName -notmatch '(^|\s)pointer-events-none(\s|$)' -or $parent.Current.ClassName -notmatch '(^|\s)header-[A-Za-z0-9_]+(\s|$)'){continue}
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
    if($labels.Count -eq 1){return [pscustomobject]@{activity=$labels[0];detail=if($details.Count -eq 1){$details[0]}else{''}}}
    return $null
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
    if(-not $ProbeOnly){
        $statusRoot=Split-Path -Parent $folder
        if(-not (Test-Path -LiteralPath (Join-Path $statusRoot 'status_bridge.py') -PathType Leaf)){throw "Set up the PC status bridge first"}
        New-Item -ItemType Directory -Path $folder -Force|Out-Null
    }
    $eventPath=Join-Path $folder "$id.json"
    $tempPath=Join-Path $folder "$id.tmp"
    $end=if($DurationSeconds -gt 0){(Get-Date).AddSeconds($DurationSeconds)}else{[datetime]::MaxValue}
    $last='__start__'
    while((Get-Date) -lt $end){
        $activity=$null
        try{$activity=Read-Activity}catch{}
        if(-not $ProbeOnly){
            if($activity){
                # Renew a real 10-second lease; the updated bridge ignores expired data.
                $record=@{activity=$activity.activity;time=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0}
                if($IncludeDetails -and $activity.detail){$record.detail=$activity.detail}
                $record=$record|ConvertTo-Json -Compress
                [IO.File]::WriteAllText($tempPath,$record,[Text.UTF8Encoding]::new($false))
                Move-Item -LiteralPath $tempPath -Destination $eventPath -Force
            }elseif(Test-Path -LiteralPath $eventPath){Remove-Item -LiteralPath $eventPath -Force}
        }
        if($EnablePing -and -not $ProbeOnly){Process-Ping $statusRoot $DotName}
        $summary=if($activity){$activity.activity}else{'No recognized activity'}
        if($summary -ne $last){Write-Output $summary;$last=$summary}
        Start-Sleep -Seconds 2
    }
}finally{
    try{
        if($owns){
            if(-not $ProbeOnly){
                if($eventPath -and (Test-Path -LiteralPath $eventPath)){Remove-Item -LiteralPath $eventPath -Force}
                if($tempPath -and (Test-Path -LiteralPath $tempPath)){Remove-Item -LiteralPath $tempPath -Force}
            }
        }
    }finally{
        if($pingMutex){$pingMutex.ReleaseMutex();$pingMutex.Dispose()}
        if($owns){$mutex.ReleaseMutex()}
        $mutex.Dispose()
    }
}
