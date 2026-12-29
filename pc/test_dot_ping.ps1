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
