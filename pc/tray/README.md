# Rook Companion Tray for Windows

The optional tray manager is a standalone .NET Framework 4.x WinForms executable for Windows 10/11. It manages the existing private PC status bridge and the optional Dot watcher, not OpenReader or any Windows display/lock setting.

## Getting started

1. Download [Rook Companion Tray v0.2.1](https://github.com/Falafelrollo/codex-pet-android/releases/download/tray-v0.2.1/Rook-Companion-Tray.exe) and its [checksum](https://github.com/Falafelrollo/codex-pet-android/releases/download/tray-v0.2.1/tray-checksum.json). Verify the SHA-256 before running; the executable is not Authenticode-signed. Do not disable Windows security checks.
2. Keep the executable in a stable private folder (especially if you enable tray startup), then open it as your normal logged-in user. No administrator access is needed.
3. On a PC with existing Rook Companion tasks, the manager recognizes their exact script/action, user and logon trigger, and loads their settings. It refuses to modify a same-named task with unrecognized configuration or an unknown script. If you have been running either helper manually, stop that console before switching to managed startup; the manager never terminates arbitrary processes.
4. For a fresh setup, install Python 3.8+ yourself, select its local python.exe or pythonw.exe, and choose **Install / update bundled scripts**. The manager embeds the three known PC scripts and does not download executable code.
5. Enter the exact displayed Dot name, choose whether each task starts at sign-in, and use **Apply task settings**. Detailed captions, fixed double-tap refresh and signed updates requested by your paired phone are optional and off by default for a fresh setup. If you also check **Start tray manager at sign-in**, the manager registers its own current executable in your user startup settings; it does not change Windows power or locking behavior.
6. Start the bridge and (optionally) the watcher with their separate buttons. The bridge's task health and authenticated loopback status are distinct from the watcher task and its last recognized activity. A running watcher can legitimately report no activity when the selected chat is idle, not visible, or unknown to the accessibility adapter. PC bundle v17 and tray v0.2.2 show a separate recent sample heartbeat and safe reason, so stale/no-sample status is distinguishable from a successful no-indicator sample. Android v0.17 single tap requests a new read-only sample without restarting or waking any process.

The manager preserves the current pairing token and does not change Tailscale, native Codex hooks, or the user's pairing files. For a new phone connection, follow the existing [PC pairing instructions](../README.md). For native Codex lifecycle events, add the documented base and optional extended hooks separately. The optional Dot watcher never supplies native Codex approval decisions.

Closing the manager window hides it in the tray. Right-click its tray icon to reopen or exit. Exiting the manager does not stop either helper task. It does stop processing phone-requested PC updates, so keep it running if you use that feature. To stop auto-start, clear the matching sign-in checkboxes and apply; to remove everything, use the [uninstall guide](../README.md#disable-or-uninstall).

## Updating

Download the newer verified tray executable manually, exit the previous tray instance, and run the new file from the same stable location. **Install / update bundled scripts** explicitly copies only the embedded known bridge, watcher and ping helper. It pauses only recognized running Rook tasks, refuses to proceed during a queued/processing fixed ping, backs up previous script bytes, checks the installed hashes and restarts the previous running tasks. If health verification fails, it attempts to restore the previous scripts and task states. If rollback cannot finish, it reports that rather than touching other tasks. Unrecognized existing scripts are protected and must be reviewed manually.

## Signed PC script updates from the Android app

After installing the new manager and its bundled scripts, enable **Allow signed PC updates from paired phone** and apply task settings. Consider enabling tray startup too, since the manager must be running to process the request. On Android v0.14 or newer, open PC Codex status and tap **Check PC bridge for updates**. A check only reads the signed release channel. The bridge checks a short-lived local tray heartbeat, so a stopped manager reports unavailable instead of accepting a new update request. If a newer script bundle is available, Android shows the version and asks before requesting installation. No installation occurs from a check alone.

The private bridge accepts an authenticated, empty check request and an empty install request bound to the exact check ID, version and signed manifest SHA-256. The manager re-fetches the same manifest, rejects a changed channel, verifies its RSA-SHA256 signature against the pinned Rook Companion release certificate, verifies the exact bundle size/hash and three permitted script names/hashes, and refuses downgrade or same-version remote installation. It will not accept arbitrary URLs, commands or file paths. It refuses to modify the PC scripts while a fixed refresh is queued/processing. While it restarts the known bridge and watcher, the Android app retries only result reads, never the installation submission. A failed health check triggers script restoration and a restart of the previous running tasks where possible. If the manager is forcibly terminated mid-update, the previous files are in the backup-tray-* folder and the manager will protect unrecognized partial installations; inspect the backup before restarting.

The remote updater installs **only the three PC scripts**, not Python, the tray executable, Tailscale, Codex or the phone app. The tray EXE must still be updated manually. Pairing data stays local and is not included in the bundle. Disable the option and apply task settings to turn the endpoint off again.

The release channel is fixed: the public signed manifest is the pc-update.json asset on the repository's pc-channel release, and the bundle is Rook-PC-Update.json attached to the per-version pc-v14-style release. PC versions are monotonically increasing integers, independent of future Android-only releases. Each release manifest signs the channel name, version, exact bundle SHA-256/size and each script SHA-256. The public certificate is checked into the source; the private signing key is never bundled.

## Build and tests

From the repository root, run Windows PowerShell:

    .\pc\tray\Build.ps1

The stock Windows .NET Framework C# compiler builds the EXE without a .NET SDK, NuGet packages, Python runtime bundle or signing private keys. The script runs isolated policy, bundle and rollback tests before building, and writes the executable plus SHA-256 metadata under build/tray. Use -TestsOnly to run just the isolated tests. No tasks or settings are changed by the build. The checked-in signed manifest test fixture contains only a public signature and checksums, so CI can validate the pinned certificate and reject tampering without signing keys.

For maintainers only, after building with the next declared PC version, make the signed channel files using the **existing Rook release signing identity**:

    python pc/tray/make_pc_update.py --jdk-bin "C:/path/to/jdk/bin" --version 14

This produces build/tray/pc-update.json (signed envelope) and build/tray/Rook-PC-Update.json (exact scripts) without exporting the private key. Check both locally using:

    .\build\tray\TrayManager.Tests.exe --verify-release build/tray/pc-update.json build/tray/Rook-PC-Update.json

The verification path tests the real signed package, tamper rejection, explicit confirmation binding, active-ping protection, rollback/version checks and installation into a temporary isolated fixture. It never uses the real task definitions or pairing data. Publish the exact bundle first under the immutable pc-v14 release, then replace the small signed pc-update.json asset on the separate pc-channel release. Do not mark the PC-version or channel release as the latest Android APK release.
