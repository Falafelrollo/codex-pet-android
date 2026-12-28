# Optional PC status setup

Codex Pet Companion can animate in response to lifecycle events from Codex on your own PC. The bridge exposes only coarse status, never transcripts, prompts or remote commands. Phone notifications do not require this setup.

Existing Rook Companion installations keep the same PC bridge, storage path, hooks and pairing for compatibility. No migration is required.

## 1. Start the bridge on Windows

Install Python 3 and [Tailscale](https://tailscale.com/download). Connect your phone and PC to the same private tailnet, then copy [`status_bridge.py`](status_bridge.py) to a stable per-user application directory, such as `%LOCALAPPDATA%/RookCompanion/status`.

Start it with:

```powershell
python status_bridge.py serve
```

For ongoing use, create a Windows Task Scheduler task that runs at your sign-in, using your own user account and `pythonw.exe` with the full script path followed by `serve`. Set no execution time limit. Do not start the long-running bridge as a child of Codex.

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

Locate `%USERPROFILE%/.codex/hooks.json`. Preserve any existing hooks or other configuration. The bridge accepts these seven lifecycle events:

| Event | Reaction |
| --- | --- |
| UserPromptSubmit | Working |
| PreToolUse | Working |
| PostToolUse | Working |
| PermissionRequest | Waiting |
| Stop | Completion wave |
| Interrupt | Interrupted animation |
| SessionEnd | Remove that session's current status |

For each event, use the same command with the actual full paths to your Python executable and status script. This example shows **one** event in the JSON schema; repeat its handler for the other six events, merging into existing arrays as needed.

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
    ]
  }
}
```

Replace the example paths before saving. With three-second timeouts the SessionEnd and Interrupt hooks stay within Codex's limits. Review the commands and trust the companion hooks in **Codex Settings → Hooks**; do not bypass the trust mechanism.

Codex versions and task types may differ in which hooks they execute. Stop does not guarantee task success; certain failures may not cause a hook to fire.

## 4. Pair the phone

The running status bridge creates `token.json` in `%LOCALAPPDATA%/RookCompanion/status`. Create a separate JSON file named `Rook-PC-pairing.json` containing the private Tailscale HTTPS address and the actual token value from that file:

```json
{
  "url": "https://YOUR-PC.YOUR-TAILNET.ts.net:8443/v1/status",
  "token": "YOUR_43_CHARACTER_PAIRING_TOKEN"
}
```

Use the HTTPS hostname shown in `tailscale serve status`, including port 8443 and `/v1/status`. The example above is not a real pairing file.

Transfer the file privately to the phone. Open Codex Pet Companion, tap **Import PC pairing file**, enable **Follow PC Codex status** and show the pet. Keep both devices connected to Tailscale. Never commit or publicly share the pairing file.

## What travels across the connection?

Only a version and coarse status, for example:

```json
{"v":1,"state":"working"}
```

The bridge records hashed session identifiers, coarse states and timestamps locally. Expired states are ignored. The phone polls only while the overlay is enabled and the screen is on. The connection is authenticated with a unique bearer token, HTTPS and the existing private tailnet.

## Disable or uninstall

Turn off **Follow PC Codex status** on the phone. Stop and remove the companion scheduled task and remove only the seven companion hook handlers from your hook configuration. Then disable the dedicated Serve endpoint:

```powershell
tailscale serve --https=8443 off
```

Do not reset all Serve configuration, because other apps may rely on it. If you no longer want the connection, forget it on the phone and delete the private token and pairing files.
