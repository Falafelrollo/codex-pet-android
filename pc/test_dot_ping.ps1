$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'dot_ping.ps1')
function Assert($truth,$message){if(-not $truth){throw $message}}
Assert (Test-EmptyComposer 'Send a message' 'Send a message' $false) 'Known placeholder rejected'
Assert (-not (Test-EmptyComposer 'Send a message' 'Send a message' $true)) 'Enabled draft accepted'
Assert (-not (Test-EmptyComposer 'draft' 'draft' $false)) 'Draft accepted'
Assert (Test-ExactPing $FixedDotPing $FixedDotPing) 'Fixed message rejected'
Assert (-not (Test-ExactPing $FixedDotPing 'other')) 'Modified text accepted'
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
