param([switch]$TestsOnly)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$framework=Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319'
if(-not (Test-Path -LiteralPath (Join-Path $framework 'csc.exe'))){$framework=Join-Path $env:WINDIR 'Microsoft.NET\Framework\v4.0.30319'}
$csc=Join-Path $framework 'csc.exe'
if(-not (Test-Path -LiteralPath $csc)){throw 'Windows .NET Framework 4.x C# compiler not found.'}
$out=Join-Path $root 'build\tray'
New-Item -ItemType Directory -Force -Path $out|Out-Null
$core=Join-Path $PSScriptRoot 'Core.cs'
$channel=Join-Path $PSScriptRoot 'Channel.cs'
$releaseKey=Join-Path $PSScriptRoot 'ReleaseKey.cs'
$remote=Join-Path $PSScriptRoot 'Remote.cs'
$tray=Join-Path $PSScriptRoot 'Tray.cs'
$tests=Join-Path $PSScriptRoot 'Tests.cs'
$resources=@()
foreach($name in @('status_bridge.py','dot_status_watcher.ps1','dot_ping.ps1')){
    $resources+=('/resource:'+(Join-Path $root ('pc\'+$name))+',RookTray.'+$name)
}
$common=@('/nologo','/langversion:5','/optimize+','/platform:anycpu','/r:System.dll','/r:System.Core.dll','/r:System.Web.Extensions.dll','/r:Microsoft.CSharp.dll')+$resources
$testExe=Join-Path $out 'TrayManager.Tests.exe'
$fixture=('/resource:'+(Join-Path $PSScriptRoot 'signed-manifest-test.json')+',RookTray.SignedManifestFixture')
& $csc @common $fixture /target:exe "/out:$testExe" $core $channel $releaseKey $remote $tests
if($LASTEXITCODE -ne 0){throw 'Tray test compile failed'}
& $testExe
if($LASTEXITCODE -ne 0){throw 'Tray tests failed'}
if($TestsOnly){return}
$exe=Join-Path $out 'Rook-Companion-Tray.exe'
& $csc @common /r:System.Windows.Forms.dll /r:System.Drawing.dll /target:winexe "/out:$exe" $core $channel $releaseKey $remote $tray
if($LASTEXITCODE -ne 0){throw 'Tray build failed'}
$hash=(Get-FileHash -LiteralPath $exe -Algorithm SHA256).Hash.ToLowerInvariant()
$size=(Get-Item -LiteralPath $exe).Length
@{version='0.2.2';file='Rook-Companion-Tray.exe';size=$size;sha256=$hash}|ConvertTo-Json|Set-Content -LiteralPath (Join-Path $out 'tray-checksum.json') -Encoding ASCII
Write-Output ("TRAY_READY {0} {1} SHA256 {2}" -f $exe,$size,$hash)
