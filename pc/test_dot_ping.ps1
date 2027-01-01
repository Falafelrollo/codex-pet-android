$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'dot_ping.ps1')
function Assert($truth,$message){if(-not $truth){throw $message}}
# A different process must not acquire the same queue consumer lock. Use a
# random TEST mutex, never the live watcher mutex, and do not drive ChatGPT.
$testMutexName="Global\RookCompanion-PingTest-"+[guid]::NewGuid().ToString()
$testHelper=Join-Path $PSScriptRoot 'dot_ping.ps1'
function Try-TestConsumer([string]$helper,[string]$name){
    $job=Start-Job -ArgumentList $helper,$name -ScriptBlock {
        param($helper,$name)
        $ErrorActionPreference='Stop'
        . $helper
        try{
            $mutex=Enter-PingConsumer $name
            try{'acquired'}finally{$mutex.ReleaseMutex();$mutex.Dispose()}
        }catch{
            if($_.Exception.Message -like '*Another ping-enabled Dot watcher is already running*'){'blocked'}else{throw}
        }
    }
    try{
        if(-not (Wait-Job -Job $job -Timeout 30)){throw 'Ping mutex test timed out'}
        return Receive-Job -Job $job -ErrorAction Stop
    }finally{if($job.State -eq 'Running'){Stop-Job -Job $job};Remove-Job -Job $job -Force}
}
$testMutex=Enter-PingConsumer $testMutexName
try{Assert ((Try-TestConsumer $testHelper $testMutexName) -eq 'blocked') 'Second ping consumer was allowed'}
finally{$testMutex.ReleaseMutex();$testMutex.Dispose()}
Assert ((Try-TestConsumer $testHelper $testMutexName) -eq 'acquired') 'Ping consumer lock did not release'
Write-Output 'Cross-process ping queue consumer exclusivity passed.'
Assert (Test-EmptyComposer 'Send a message' 'Send a message' $false) 'Known placeholder rejected'
Assert (-not (Test-EmptyComposer 'Send a message' 'Send a message' $true)) 'Enabled draft accepted'
Assert (-not (Test-EmptyComposer 'draft' 'draft' $false)) 'Draft accepted'
Assert (Test-ExactPing $FixedDotPing $FixedDotPing) 'Fixed message rejected'
Assert (-not (Test-ExactPing $FixedDotPing 'other')) 'Modified text accepted'
Assert (Test-PendingPing $FixedDotPing 'Send a message') 'Delayed text update rejected'
Assert (Test-PendingPing 'Send a message' $FixedDotPing) 'Delayed value update rejected'
Assert (-not (Test-PendingPing $FixedDotPing 'user draft')) 'User draft accepted during wait'
# Mock only the local composer: no ChatGPT access and no actual send.
& {
    $script:mockValue='';$script:mockText='';$script:mockEnabled=$false
    $script:mockTicks=0;$script:mockInvokes=0;$script:mockClears=0;$script:mockMode='slow'
    $value=[pscustomobject]@{Current=[pscustomobject]@{Value=''}}
    $value|Add-Member ScriptMethod SetValue {param($v) $script:mockValue=$v;if($v -eq ''){$script:mockText='';$script:mockEnabled=$false;$script:mockClears++}}
    $range=[pscustomobject]@{}
    $range|Add-Member ScriptMethod GetText {param($n) $script:mockText}
    $invoke=[pscustomobject]@{}
    $invoke|Add-Member ScriptMethod Invoke {$script:mockInvokes++;$script:mockValue='';$script:mockText='';$script:mockEnabled=$false}
    function Get-PingControls($name){
        $value.Current.Value=$script:mockValue
        [pscustomobject]@{docId='doc';editId='edit';value=$value;text=[pscustomobject]@{DocumentRange=$range};send=[pscustomobject]@{Current=[pscustomobject]@{IsEnabled=$script:mockEnabled}};invoke=$invoke}
    }
    function PC-Idle {return $true}
    function Start-Sleep($Milliseconds){
        $script:mockTicks++
        if($script:mockMode -eq 'slow' -and $script:mockTicks -ge 10 -and $script:mockValue -ne ''){$script:mockText=$script:mockValue;$script:mockEnabled=$true}
        if($script:mockMode -eq 'timeout' -and $script:mockValue -ne ''){$script:mockText=$script:mockValue}
        if($script:mockMode -eq 'draft'){$script:mockText='user draft';$script:mockValue='user draft'}
    }
    $deadline=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0+20
    Assert ((Send-FixedPing 'Rook' $deadline) -eq 'sent') 'Slow composer did not send'
    Assert ($script:mockInvokes -eq 1) 'Slow composer did not send once'
    $script:mockMode='timeout';$script:mockTicks=0
    Assert ((Send-FixedPing 'Rook' $deadline) -eq 'not_supported') 'Unready composer sent'
    Assert ($script:mockClears -eq 1 -and $script:mockValue -eq '') 'Exact staged draft not cleared'
    $script:mockMode='draft';$script:mockTicks=0
    Assert ((Send-FixedPing 'Rook' $deadline) -eq 'draft_present') 'Modified draft was not detected'
    Assert ($script:mockValue -eq 'user draft' -and $script:mockClears -eq 1 -and $script:mockInvokes -eq 1) 'Modified draft cleared or sent'
}
$root=Join-Path ([IO.Path]::GetTempPath()) ('rook-ping-test-'+[guid]::NewGuid().ToString())
New-Item -ItemType Directory -Path $root|Out-Null
$request=Join-Path $root 'ping-request.json';$result=Join-Path $root 'ping-result.json'
try{
 $script:attempts=0;$now=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0
 $testAction={param($name,$deadline) $script:attempts++;Assert ($name -eq 'Rook') 'Wrong target';Assert ($deadline -ge $now) 'Missing deadline';return 'sent'}
 @{id='AAAAAAAAAAAAAAAAAAAAAA';time=$now}|ConvertTo-Json -Compress|Set-Content -LiteralPath $request -Encoding utf8
 Process-Ping $root 'Rook' $testAction
 Process-Ping $root 'Rook' $testAction
 Assert ($script:attempts -eq 1) 'Duplicate send'
 Assert ((Get-Content -LiteralPath $result -Raw|ConvertFrom-Json).state -eq 'sent') 'Missing result'
 @{id='BBBBBBBBBBBBBBBBBBBBBB';time=$now-22}|ConvertTo-Json -Compress|Set-Content -LiteralPath $request -Encoding utf8
 Process-Ping $root 'Rook' $testAction
 Assert ($script:attempts -eq 1) 'Expired send'
 Assert ((Get-Content -LiteralPath $result -Raw|ConvertFrom-Json).state -eq 'expired') 'Missing expired result'
 # Simulate a process crash after claim; the request may never be sent again.
 @{id='CCCCCCCCCCCCCCCCCCCCCC';time=$now}|ConvertTo-Json -Compress|Set-Content -LiteralPath $request -Encoding utf8
 Write-PingResult $root 'CCCCCCCCCCCCCCCCCCCCCC' 'processing'
 Process-Ping $root 'Rook' $testAction
 Assert ($script:attempts -eq 1) 'Uncertain request retried'
 Write-Output 'Fixed ping safety tests passed: draft, placeholder, exact text, target, deadline, duplicate and uncertainty guards.'
}finally{
 foreach($p in @($request,$result,(Join-Path $root 'ping-result.tmp'))){if(Test-Path -LiteralPath $p){Remove-Item -LiteralPath $p -Force}}
 Remove-Item -LiteralPath $root
}

# The single-tap resync consumer exercises only a mocked status sampler.
$resyncRoot=Join-Path ([IO.Path]::GetTempPath()) ('rook-resync-test-'+[guid]::NewGuid().ToString())
New-Item -ItemType Directory -Path $resyncRoot|Out-Null
$resyncRequest=Join-Path $resyncRoot 'resync-request.json'
$resyncResult=Join-Path $resyncRoot 'resync-result.json'
$resyncMutex="Global\RookCompanion-ResyncTest-"+[guid]::NewGuid().ToString()
$native=Join-Path $resyncRoot 'native-fixture.json'
try{
    Set-Content -LiteralPath $native -Value 'unchanged native event' -Encoding ASCII
    $script:resyncSamples=0
    $now=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()/1000.0
    @{id='AAAAAAAAAAAAAAAAAAAAAA';time=$now}|ConvertTo-Json -Compress|Set-Content -LiteralPath $resyncRequest -Encoding utf8
    Assert ([bool](Get-ResyncPending $resyncRoot)) 'New resync not recognized'
    $sample={ $script:resyncSamples++;[pscustomobject]@{activity='Using browser';detail='fixture'} }
    $r=Process-Resync $resyncRoot $sample $resyncMutex
    Assert ($r.activity.activity -eq 'Using browser') 'Observed activity not returned'
    Assert ((Get-Content -LiteralPath $resyncResult -Raw|ConvertFrom-Json).state -eq 'sampled') 'Resync sample result missing'
    Process-Resync $resyncRoot $sample $resyncMutex|Out-Null
    Assert ($script:resyncSamples -eq 1) 'Duplicate resync sampled'
    @{id='BBBBBBBBBBBBBBBBBBBBBB';time=$now}|ConvertTo-Json -Compress|Set-Content -LiteralPath $resyncRequest -Encoding utf8
    $r=Process-Resync $resyncRoot {$script:resyncSamples++} $resyncMutex
    Assert ($null -ne $r -and $null -eq $r.activity) 'No-activity result invalid'
    Assert ((Get-Content -LiteralPath $resyncResult -Raw|ConvertFrom-Json).state -eq 'no_activity') 'No-activity result fabricated working'
    @{id='CCCCCCCCCCCCCCCCCCCCCC';time=$now-20}|ConvertTo-Json -Compress|Set-Content -LiteralPath $resyncRequest -Encoding utf8
    Assert (-not (Get-ResyncPending $resyncRoot)) 'Expired request accepted'
    Process-Resync $resyncRoot $sample $resyncMutex|Out-Null
    Assert ($script:resyncSamples -eq 2) 'Expired resync sampled'
    @{id='DDDDDDDDDDDDDDDDDDDDDD';time=$now}|ConvertTo-Json -Compress|Set-Content -LiteralPath $resyncRequest -Encoding utf8
    $missing=Process-Resync $resyncRoot {[pscustomobject]@{outcome='target_missing';activity='';detail=''}} $resyncMutex
    Assert ($missing.activity.outcome -eq 'target_missing') 'Missing target not reported'
    Assert ((Get-Content -LiteralPath $resyncResult -Raw|ConvertFrom-Json).state -eq 'target_missing') 'Missing target outcome lost'
    @{id='EEEEEEEEEEEEEEEEEEEEEE';time=$now}|ConvertTo-Json -Compress|Set-Content -LiteralPath $resyncRequest -Encoding utf8
    Process-Resync $resyncRoot {[pscustomobject]@{outcome='uia_error';activity='';detail=''}} $resyncMutex|Out-Null
    Assert ((Get-Content -LiteralPath $resyncResult -Raw|ConvertFrom-Json).state -eq 'uia_error') 'UIA error outcome lost'
    Assert ((Get-Content -LiteralPath $native -Raw).Trim() -eq 'unchanged native event') 'Native event modified'
    Assert (-not (Test-Path -LiteralPath (Join-Path $resyncRoot 'dot-refresh.json'))) 'Manual refresh fabricated'
    Write-Output 'Single-tap read-only watcher resync tests passed: observed/no activity, duplicate, expiry and native preservation.'
}finally{
    foreach($p in @($resyncRequest,$resyncResult,$native)){if(Test-Path -LiteralPath $p){Remove-Item -LiteralPath $p -Force}}
    Remove-Item -LiteralPath $resyncRoot
}

# Load just the watcher record helpers by AST, never execute the watcher or UIA.
$tokens=$null;$errors=$null
$ast=[System.Management.Automation.Language.Parser]::ParseFile((Join-Path $PSScriptRoot 'dot_status_watcher.ps1'),[ref]$tokens,[ref]$errors)
Assert ($errors.Count -eq 0) 'Watcher parser errors'
foreach($name in @('Clear-StatusRecord','Write-StatusRecord')){
    $fn=$ast.Find({param($node) $node -is [System.Management.Automation.Language.FunctionDefinitionAst] -and $node.Name -eq $name},$true)
    Assert ([bool]$fn) 'Watcher record helper missing'
    . ([scriptblock]::Create($fn.Extent.Text))
}
$leaseRoot=Join-Path ([IO.Path]::GetTempPath()) ('rook-lease-test-'+[guid]::NewGuid().ToString())
New-Item -ItemType Directory -Path $leaseRoot|Out-Null
$lease=Join-Path $leaseRoot 'lease.json';$tmp=Join-Path $leaseRoot 'lease.tmp'
try{
    $old='{"activity":"Working","time":100}'
    $next='{"activity":"Using browser","time":110}'
    Assert (Write-StatusRecord $lease $tmp $old) 'Initial lease write failed'
    # Exact Windows conflict: reader permits reads but denies deletion/replace.
    $reader=[IO.File]::Open($lease,[IO.FileMode]::Open,[IO.FileAccess]::Read,[IO.FileShare]::Read)
    try{
        Assert (-not (Write-StatusRecord $lease $tmp $next)) 'Locked lease write unexpectedly succeeded'
        Assert (-not (Clear-StatusRecord $lease)) 'Locked lease deletion unexpectedly succeeded'
        Assert ((Get-Content -LiteralPath $lease -Raw) -ceq $old) 'Locked lease timestamp fabricated/refreshed'
    }finally{$reader.Dispose()}
    Assert (Write-StatusRecord $lease $tmp $next) 'Watcher could not recover after reader released'
    Assert ((Get-Content -LiteralPath $lease -Raw) -ceq $next) 'Recovered lease differs'
    Assert (Clear-StatusRecord $lease) 'Watcher cleanup failed after release'
    Assert (-not (Test-Path -LiteralPath $lease)) 'Lease still exists'
    Write-Output 'Windows lease read-handle race passed: bounded failed write/delete, unchanged expiry, recovery after release.'
}finally{
    [void](Clear-StatusRecord $lease);[void](Clear-StatusRecord $tmp)
    Remove-Item -LiteralPath $leaseRoot
}
