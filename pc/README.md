# Optional PC status setup

Codex Pet Companion can animate in response to lifecycle events from Codex on your own PC. The bridge exposes coarse status by default, never transcripts or arbitrary remote commands. The separate fixed-ping endpoint and signed phone-requested update channel are opt-in. Phone notifications do not require this setup.

Existing Rook Companion installations keep the same PC bridge, storage path, hooks and pairing for compatibility. No migration is required.

## Optional Windows tray manager

Use the [Rook Companion Tray manager](tray/README.md) to install known bundled PC scripts, configure sign-in tasks, and monitor/start/stop the bridge and watcher. It preserves current pairing and does not change Tailscale or other Windows settings. The manual setup below remains supported.

## 0. Install Tailscale on both devices

- PC: [Tailscale for Windows](https://tailscale.com/download/windows).
- Phone: [Tailscale for Android](https://tailscale.com/download/android). Open the app and accept its VPN setup prompt.

Sign in with the same Tailscale account on both devices. Make sure both appear in your private tailnet and leave Tailscale connected on the phone for PC status. See the [Tailscale Android setup guide](https://tailscale.com/docs/install/android) if you need help. Phone-only notification reactions do not require Tailscale.

## 1. Start the bridge on Windows

Install Python 3.8+ on your PC. With Tailscale installed and connected on both devices, copy [`status_bridge.py`](status_bridge.py) to a stable per-user application directory, such as `%LOCALAPPDATA%/RookCompanion/status`.

From the directory where you copied the script, start it with:

```powershell
python status_bridge.py serve
```

For ongoing use, create a Windows Task Scheduler task that runs at your sign-in, using your own user account and `pythonw.exe` with the full script path followed by `serve`. Set no execution time limit. Use the user's normal interactive account, not an elevated administrator account. Do not start the long-running bridge as a child of Codex.

The listener binds to `127.0.0.1:8782`. If that port is in use, resolve the conflict before launching.

## 2. Enable private HTTPS

First check your current configuration:

```powershell
tailscale serve status
```

If HTTPS port 8443 is unused, configure it separately from any existing Serve endpoints:

```powershell
tailscale serve --bg --https=8443 http://127.0.0.1:8782
```

Follow any Tailscale authorization instructions for Serve. Do not use Funnel, public port forwarding or expose the loopback HTTP listener to the internet. Existing Serve endpoints (for example, another app on 443) should be left intact.

## 3. Add and review Codex hooks

Locate `%USERPROFILE%/.codex/hooks.json`. Preserve any existing hooks or other configuration. The bridge accepts these base lifecycle events:

| Event | Reaction |
| --- | --- |
| UserPromptSubmit | Working |
| PreToolUse | Working |
| PostToolUse | Working |
| PermissionRequest | Waiting |
| Stop | Completion wave |
| Interrupt | Interrupted animation |
| SessionEnd | Remove that session's current status |

For each event, use the same command with the actual full paths to your Python executable and status script. This is a seven-event base example for a new hooks file. If you already have hooks, merge only these handlers into your existing event arrays, without replacing the other entries.

```json
{
  "hooks": {
    "UserPromptSubmit": [
      {
        "hooks": [
          {
            "type": "command",
            "command": "& 'C:/path/to/python.exe' 'C:/path/to/status_bridge.py' hook",
            "timeout": 3
          }
        ]
      }
    ],
    "PreToolUse": [
      {
        "hooks": [
          {
            "type": "command",
            "command": "& 'C:/path/to/python.exe' 'C:/path/to/status_bridge.py' hook",
            "timeout": 3
          }
        ]
      }
    ],
    "PostToolUse": [
      {
        "hooks": [
          {
            "type": "command",
            "command": "& 'C:/path/to/python.exe' 'C:/path/to/status_bridge.py' hook",
            "timeout": 3
          }
        ]
      }
    ],
    "PermissionRequest": [
      {
        "hooks": [
          {
            "type": "command",
            "command": "& 'C:/path/to/python.exe' 'C:/path/to/status_bridge.py' hook",
            "timeout": 3
          }
        ]
      }
    ],
    "Stop": [
      {
        "hooks": [
          {
            "type": "command",
            "command": "& 'C:/path/to/python.exe' 'C:/path/to/status_bridge.py' hook",
            "timeout": 3
          }
        ]
      }
    ],
    "Interrupt": [
      {
        "hooks": [
          {
            "type": "command",
            "command": "& 'C:/path/to/python.exe' 'C:/path/to/status_bridge.py' hook",
            "timeout": 3
          }
        ]
      }
    ],
    "SessionEnd": [
      {
        "hooks": [
          {
            "type": "command",
            "command": "& 'C:/path/to/python.exe' 'C:/path/to/status_bridge.py' hook",
            "timeout": 3
          }
        ]
      }
    ]
  }
}
```

Replace the example paths before saving. With three-second timeouts the SessionEnd and Interrupt hooks stay within Codex's limits. Review the commands and trust the companion hooks in **Codex Settings → Hooks**; do not bypass the trust mechanism.

### Optional extended animation hooks (PC v15, Android v0.15)

Add the following six event arrays with the same command handler and timeout as above, preserving all other hooks. Review and trust the new handlers in Codex Settings → Hooks. Older Codex versions may not support all of them; omit unsupported events. No tool arguments, model text or transcript contents are stored or sent.

| Additional event | Reaction |
| --- | --- |
| PreModelRequest | Thinking while a model request is active |
| PostModelRequest | Return to working |
| SubagentStart | Coordinate subagents while at least one tracked child is active |
| SubagentStop | Clear the child marker without marking the parent ready |
| PreCompact | Compacting context |
| PostCompact | Return to working |

The existing PreToolUse hook also classifies known terminal, editing and research tool names; PostToolUse returns to working. Hosted web search does not always emit a native tool hook. The phone polls every three seconds, so fast transitions may be missed. PC v16 gives specific verified native activity priority over inferred Dot UI activity. Sleep is an optional phone-side idle animation, not a hook or a statement about the remote system.

Codex versions and task types may differ in which hooks they execute. Stop does not guarantee task success; certain failures may not cause a hook to fire. Existing ChatGPT conversations and cloud-only tasks are not automatically observed by this PC hook setup.

## 4. Pair the phone

The running status bridge creates `token.json` in `%LOCALAPPDATA%/RookCompanion/status`. Create a separate JSON file named `Rook-PC-pairing.json` containing the private Tailscale HTTPS address and the actual token value from that file:

```json
{
  "url": "https://YOUR-PC.YOUR-TAILNET.ts.net:8443/v1/status",
  "token": "YOUR_43_CHARACTER_PAIRING_TOKEN"
}
```

Use the HTTPS hostname shown in `tailscale serve status`, including port 8443 and `/v1/status`. The example above is not a real pairing file.

Or create the same file directly with PowerShell once the service is running and Tailscale Serve is configured:

```powershell
$root = Join-Path $env:LOCALAPPDATA 'RookCompanion/status'
$dns = (tailscale status --json | ConvertFrom-Json).Self.DNSName.TrimEnd('.')
$key = (Get-Content (Join-Path $root 'token.json') -Raw | ConvertFrom-Json).token
$pair = Join-Path (Split-Path -Parent $root) 'Rook-PC-pairing.json'
@{url = "https://${dns}:8443/v1/status"; token = $key} | ConvertTo-Json | Set-Content -LiteralPath $pair -Encoding ASCII
```

This writes the pairing file under your local RookCompanion directory, not into the Git repository. The token grants access to the status endpoint and, only if you explicitly enable ping, the fixed-ping endpoint and/or signed PC update request channel. Keep it private.

Transfer the file privately to the phone. Open Codex Pet Companion, tap **Import PC pairing file**, enable **Follow PC Codex status** and show the pet. Keep both devices connected to Tailscale. Never commit or publicly share the pairing file.

## Verify the connection

After importing the pairing file, show the pet and check that PC Codex status reads **Connected to PC**. Start a small native Codex task and watch for Working, then a completion wave. The optional Attention bubble appears for Waiting and opens ChatGPT on tap, but cannot approve requests. The status bridge is advisory and does not change Codex permission decisions. If the pet connects but always stays idle, check whether Codex actually ran the trusted hooks.

## What travels across the connection?

By default, the bridge returns only a version and coarse status, for example:

```json
{"v":1,"state":"working"}
```

The bridge records hashed session identifiers, coarse states and timestamps locally. If the optional Dot watcher is enabled, it can also return an allowlisted generic activity label. With the separately opted-in detail option it can send a short visible activity description; the filters do not guarantee that the caption contains no private information. Leave details disabled for status-only privacy. With optional ping enabled, the bridge also accepts the authenticated empty ping request and returns its request ID and result; it never accepts arbitrary prompt text.

When multiple sessions are active, Waiting takes priority, followed by Working, Interrupted and Ready. Inactive records expire: Working after two hours, Waiting after one hour, Ready and Interrupted after one minute. SessionEnd removes the relevant record immediately. The phone polls only while the overlay is enabled and the screen is on. The connection is authenticated with a unique bearer token, HTTPS and the existing private tailnet.

## Disable or uninstall

Turn off **Double-tap to ping your Dot** and **Follow PC Codex status** on the phone. Disable the optional signed phone update endpoint in the tray manager and exit the manager; remove only its own startup entry if enabled. Stop and remove the separate Dot watcher task (if installed) and the companion PC status bridge task. Remove only the companion hook handlers from your hook configuration. If either helper runs manually, stop that console too. Then disable the dedicated Serve endpoint:

```powershell
tailscale serve --https=8443 off
```

Do not reset all Serve configuration, because other apps may rely on it. If you no longer want the connection, forget it on the phone and delete the private token and pairing files. Delete the companion's local runtime files if no longer needed, but preserve your signing key if you build the Android app locally.

To rotate a possibly exposed token, stop both the bridge and optional watcher, delete only the local token, exported pairing files and any pending ping or PC update request/result files, then restart the bridge to generate a fresh token. Recreate the pairing JSON using step 4, import it on the phone, and restart the watcher if you still want it. The bridge loads its token at startup; deleting a file without stopping the bridge does not revoke the previous token.

## Optional Dot status watcher

This experimental Windows adapter follows only a **single visible Dot chat** in the ChatGPT desktop app. It is separate from the native Codex hooks. It checks the public Windows accessibility tree for the exact selected Dot name and the known live activity icon, not messages or screenshots. Only a fixed allowlist of generic labels (for example Using browser) is published by default. Add `-IncludeDetails` to optionally forward the short visible activity caption from the same header; links, email-like strings, paths and token-like strings are discarded. No message bodies are read or stored. Unknown activity, a closed/minimized window, a different chat or a changed UI may produce no signal. In status-only mode it never clicks, types or sends messages, and it does not infer a Dot approval from a generic activity indicator.

Use the updated `status_bridge.py` (it retains the existing pairing token). Copy `dot_status_watcher.ps1` and `dot_ping.ps1` beside it, then run the watcher from PowerShell as your normal logged-in Windows user:

```powershell
.\dot_status_watcher.ps1 -DotName "Rook"
```

Replace Rook with the exact displayed name of your own Dot. Stop the console with Ctrl+C. For a finite read-only check, add `-ProbeOnly -DurationSeconds 20`. The bridge expires watcher records after ten seconds even if the watcher exits unexpectedly. Other Codex sessions and their genuine approval hooks remain independent. No Android setting or new network port is necessary; the optional **Small status caption** uses the existing paired connection. Enable or turn it off in the phone app's PC settings.

For automatic startup, use a separate Windows Task Scheduler task triggered at your sign-in, running PowerShell with the full watcher script path and your chosen `-DotName` (plus optional switches). Run only under your normal interactive account, without an execution time limit. Do not start it as an elevated administrator or run it while no user is logged in. Restart the helper after a script update; an older running process cannot pick up the new code.

Leave the selected desktop chat open if you want live status. This is a best-effort UI integration rather than an official Dot event API; it cannot track a closed Dot chat or reliably identify every kind of pending approval.


## Single-tap read-only status resync

Android v0.17 with PC bundle v17 sends one authenticated, empty single-tap request to the paired bridge. It wakes only the watcher's own polling wait within approximately 250ms, checks the already selected visible Dot's existing accessibility activity indicator, renews an explicitly observed activity lease or removes an absent one, and acknowledges the sample. It cannot send a message, unlock/wake the display, restart the tray, execute a remote command or create artificial Working. Independent native Codex hooks and explicit Dot refreshes are not changed.

Rapid requests coalesce; a request expires after eight seconds. Android waits briefly, then fetches the actual combined status even if the sample was not confirmed. Older bridges still support the ordinary status read. The new watcher publishes a privacy-safe heartbeat containing only a hashed watcher filename, timestamp and an allowlisted sample outcome (recognized activity, no live indicator, selected Dot missing/ambiguous, unknown header, accessibility error, or record-write error). The tray manager can distinguish an active idle/no-indicator sample from a missing/stale sample. The heartbeat is never treated as work, and it expires after ten seconds. Short local file-sharing conflicts use bounded retries; a stuck file never gets a fabricated fresh timestamp, and the watcher continues its loop.

## Optional fixed double-tap ping

Off by default. Enable serve --enable-ping on the existing local status bridge, run the watcher with -EnablePing (keep the adjacent dot_ping.ps1 helper), then enable **Double-tap to ping your Dot** in the paired Android app. Only one ping-enabled watcher can consume the paired user's request queue; extra ping-enabled watchers fail at startup rather than risk routing one request to multiple Dots. Status-only watchers for other Dots do not consume ping requests. A deliberate double tap submits one authenticated, empty request through the private PC connection. The watcher attempts only the fixed status-refresh message "Pet refresh: run Rook Companion dot-refresh with actual state (working/waiting/idle). React only." to the exact selected open Dot chat, using Windows accessibility controls. It checks for a Dot-specific profile or exact sender/transcript marker, a uniquely identified empty composer, inactive PC input and the exact fixed text before invoking Send once. It refuses to overwrite an existing draft or send to an unknown/closed chat. It allows up to six seconds for the desktop composer to update (within the 20-second request expiry), including when the monitor is off but the PC is awake and unlocked. A locked PC or unavailable accessibility controls still cannot be used reliably. No arbitrary message, destination, URL, command, approval or chat history is accepted or sent. Requests expire after 20 seconds and are rate-limited to one per 45 seconds. Android v0.12 and newer wait up to 25 seconds to retrieve the result and retries only status reads, never the request itself. The Dot can use the local status_bridge.py dot-refresh idle|working|waiting command to publish a 15-second actual-state snapshot; it supersedes inferred Dot activity but never independent native Codex events. It should not count the refresh itself as other work or invent an approval. A reaction is enough after a verified update. If delivery cannot be confirmed, check ChatGPT before repeating; the adapter never retries an uncertain send. If you resumed using the PC during staging, it will not delete text while you are typing. Clear any leftover fixed refresh draft yourself before retrying, without discarding your own draft. This is an experimental desktop UI integration: if the layout or language changes, it fails safely rather than guessing at controls. Use the existing long press to open ChatGPT manually instead.

## Explicit Dot reactions (PC v16 / Android v0.16)

A local trusted caller can request a short one-shot reaction on the paired pet:

    python status_bridge.py dot-event update
    python status_bridge.py dot-event finished
    python status_bridge.py dot-event celebrate

Only those three literal labels are accepted. This writes a small expiring local record with an opaque ID; the existing authenticated read-only status endpoint returns it for up to two minutes, unless a genuine Waiting status has priority. The Android app consumes each ID once, including across service restarts. No remote command endpoint, prompt content, notification text, credentials, or app-update action is involved. Call only for real update requests, completed work or milestones; this is not an automatic cloud Dot lifecycle integration. Native Stop indicates a completed turn, not assured success. The phone must be able to reach the PC to receive these explicit reactions.

## Optional signed phone-requested PC updates

Android v0.14 adds an optional **Check PC bridge for updates** control. Install the [Windows tray manager](tray/README.md) and its bundled scripts, enable **Allow signed PC updates from paired phone**, then apply the task settings. The manager needs to stay running. The bridge's separate --enable-updates switch exposes only fixed authenticated queue requests; the manager validates the signed release channel, protects active fixed refresh requests, verifies exact script hashes, and manages the targeted stop/start with backup and health checks. The user must confirm the specific version on Android before any install request. No arbitrary URLs, commands, tray executable updates or unrelated Windows task modifications are accepted.
