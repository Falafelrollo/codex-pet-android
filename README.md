# Codex Pet Companion

**A lightweight floating pet for Android, with optional live PC Codex status.**

Your pet floats over your other apps, reacts to ChatGPT notifications and can follow the activity of Codex running on your own PC. You can drag it around, customize the size and keep it nearby while reading, browsing or working.

> Independent companion project. Not an official OpenAI or Tailscale product. No built-in pet artwork is distributed.

## Get started

[**Download Codex Pet Companion for Android**](https://github.com/Falafelrollo/codex-pet-android/releases/latest/download/Codex-Pet-Companion.apk) · [Releases and changelog](https://github.com/Falafelrollo/codex-pet-android/releases)

Requires Android 8 (API 26) or newer. No PC connection or API key is required to use the floating pet. You do need a compatible sprite sheet: the download does not contain pet artwork.

1. Download and install the APK. Android may ask you to allow installation from the browser or file manager you used.
2. Open **Codex Pet Companion** and open **Appearance → Import pet sprite sheet** (or tap **Choose pet**). Select a compatible transparent PNG or WebP that you have permission to use.
3. Tap **Show pet** and grant the Android display-over-other-apps permission when requested.
4. Return to the app and tap **Show pet** again. Allow the foreground notification if Android asks, so you can easily hide the pet.

### Meet your companion

The main screen keeps the pet preview and Show/Hide controls visible. Expand the relevant settings section for appearance, behavior, PC status, notifications, updates, or privacy. Animation preview is available directly below the pet.

| Control | What it does |
| --- | --- |
| Tap the pet | Wave or jump; with PC status enabled, resync the desktop watcher and show the actual current PC status |
| Double tap (opt-in) | Enable in Behavior & gestures to request one fixed Dot status refresh via the selected open chat and paired PC; never send arbitrary text |
| Drag | Move it anywhere on the screen |
| Long press | Open ChatGPT; optionally switch back to the last app when ChatGPT is already foreground. Turn off **Hold pet to open ChatGPT** to hide instead |
| Appearance | Adjust pet size, animation, sprite sheet and home-screen icon |
| Behavior & gestures | Adjust roaming, sleep, automatic hiding and the long-press action |
| Use my pet as home-screen icon | Pin a shortcut using your imported sprite |
| Import custom home-screen icon | Import a PNG, JPEG or WebP (up to 5 MB) and pin it as a shortcut |
| Use imported home-screen icon | Reapply a previously imported picture |
| Attention bubble | Tap to open ChatGPT when the PC reports Waiting |
| Small status caption | Optional compact pill only when there is extra information, such as Using browser or PC offline; hidden for basic animation states |
| Animation preview | Try all 18 animation states manually |
| Sleep when idle | Optional sleeping animation after the adjustable idle period (default 2 minutes) |
| Auto-hide while sleeping | Optional hide after an adjustable sleep period (default 10 minutes); reveals on genuine activity or Show now |
| Persistent notification | Open settings or hide the pet |

The default launcher icon is an original blue robot. The optional **My pet** home-screen shortcut uses your imported sprite or a separate image. It is an additional shortcut, not a replacement for the installed APK icon: Android launchers may display a small app badge. The app drawer keeps the default icon. To remove an unwanted shortcut, remove it from the home screen rather than uninstalling the app.

Under **Behavior & gestures**, enable **Sleep when idle** and optionally **Auto-hide while sleeping**. Tap **Idle before sleep** or **Sleep before hiding** to choose a duration from 5 seconds to 120 minutes (defaults: 2 and 10 minutes). The two intervals are consecutive: at the defaults, the pet disappears after 12 minutes of idle time. Changes apply to the current idle period without restarting the companion. This detaches the overlay and stops drawing, while the foreground service continues listening for enabled ChatGPT notifications and polling the paired PC when the phone screen is on. A new qualifying notification or genuine PC activity/reaction reveals the pet again. Waiting and ongoing work stay visible; an idle response or lost connection alone does not wake a hidden pet. Use **Show now** in the app or foreground notification for manual recovery; explicit **Hide pet** stops the service and its polling until you start it again. The option is off by default and requires Sleep to be enabled.

Android can hide overlays on sensitive screens. The app respects that behavior.

## Two ways to connect

Both integrations are optional and can be used together. The companion still works as a standalone animated pet when both are disabled.

| | Phone notifications | PC Codex status |
| --- | --- | --- |
| Requirements | ChatGPT Android app | Codex and Python on PC; Tailscale installed on **both PC and phone** |
| Reaction | Waves on new ChatGPT notifications | Working, waiting, completion and interruption animations |
| PC needed | No | Yes |
| Reads chat content | No | No |

### 1. Phone notifications

1. Open Codex Pet Companion.
2. Open **Notifications** and turn on **React to ChatGPT notifications**.
3. Open Android's **Notification access** settings and allow Codex Pet Companion.
4. Show the pet and keep ChatGPT notifications enabled. New qualifying ChatGPT notifications trigger a wave.

On some sideloaded Android installations, notification access is restricted. If Android blocks the setting, consult the [Android help guide to restricted settings](https://support.google.com/android/answer/12623953). Only enable notification access for an app you trust; it is optional.

Android gives a notification listener broad access at the system level. The app immediately ignores packages other than the official ChatGPT app and never reads notification text. Reactions happen locally. It cannot detect live reasoning or working status from the phone alone, or react to events for which no notification was posted.

### 2. Live PC Codex status

Use this if you want your pet to respond while Codex is working on your PC. Tailscale is a recommended third-party dependency for the private connection; no public relay is operated by this project.

```mermaid
flowchart LR
    A[Codex lifecycle hooks] --> B[Local status bridge]
    B --> C[Private Tailscale HTTPS]
    C --> D[Codex Pet Companion]
    E[ChatGPT Android notifications] --> D
```

1. Install Tailscale on [Windows](https://tailscale.com/download/windows) **and on your Android phone** ([Android download](https://tailscale.com/download/android)).
2. Sign in on both devices with the same Tailscale account and connect to the same private tailnet. Accept the Android VPN permission request, and leave Tailscale connected while using PC status.
3. Set up the [PC status bridge](pc/README.md) on Windows, optionally using the [Windows tray manager](pc/tray/README.md).
4. Review and trust the companion lifecycle hooks in **Codex Settings → Hooks**.
5. Transfer the private pairing JSON to your phone. In the app, open **PC Codex status** and select **Import PC pairing file**.
6. Enable **Follow PC Codex status** and show the pet. The PC must be online and reachable through Tailscale.

Tailscale is not needed for standalone pet mode or phone-only ChatGPT notification reactions.

When the PC reports Waiting, an optional **Needs your attention** bubble appears near the pet. Tap it to open the official ChatGPT app, then review the pending request there. Long-press the bubble to dismiss it until the status changes. The companion never approves or denies requests itself.

A single tap on the pet while PC status is enabled requests a fresh read-only watcher sample, then checks and briefly displays the paired PC's actual status (idle, working, waiting, ready, interrupted, or unavailable). Android v0.17 and PC bundle v17 support this resync. It does not restart the tray or watcher, send a chat message, wake the monitor, invent Working, or alter independent native hooks. If the watcher cannot respond promptly, the ordinary status check still runs; older PC bridges report that a PC update is needed. A deliberate double tap remains the separate opt-in fixed Dot status refresh.

The optional Windows [Dot status watcher](pc/README.md#optional-dot-status-watcher) observes only the chosen open Dot chat's explicit activity indicator via Windows accessibility. Its status-only mode never reads message bodies or sends prompts; it forwards allowlisted generic activity labels, optionally including the short visible activity caption if explicitly enabled. The optional small caption can show a label such as Using browser. Native Codex hooks and an explicit manual Dot refresh are the verified Waiting sources; the automatic desktop activity watcher does not infer approvals.

Android v0.15 adds thinking, researching, terminal/editing, subagents, context compaction and sleeping animations. Older sprite sheets still work: the app animates the imported character itself with original pixel-style props; no artwork is bundled. With PC v15, additional trusted native hooks reliably identify the documented lifecycle events when emitted. Short events can finish between phone polls. Dot watcher activity remains limited to the exact recognized visible activity labels (for instance Thinking or Using browser); never treat it as native hook telemetry.

Android v0.16 and PC v16 add Update available, Finished and Celebrate reactions as short one-shot animations, using the existing imported sprite. A trusted local caller can publish a fixed reaction with the PC bridge; it never includes message content or a command. Native Codex turn completion uses the Finished animation (not a guarantee of success). A genuine waiting/approval state has priority, and specific native work is preferred over inferred Dot UI activity. Phone-only notification waves remain unchanged.

The bridge sends coarse status and optional short activity descriptions. Detailed captions might reveal private work context, so leave that option off if you want coarse status only. With explicit opt-in, its separate fixed-ping endpoint accepts only an empty request. It cannot read conversations or execute arbitrary remote commands, or guarantee that every task event will produce a hook. The PC must be online, and its native Codex session must emit the configured hooks. Ordinary ChatGPT conversations and cloud-only tasks do not automatically emit these PC lifecycle events. Opening ChatGPT from the pet does not automatically select a specific chat or approve an action.

**Forget PC connection** removes the saved pairing from the phone; disabling **Follow PC Codex status** stops polling without forgetting it.

## Updating

Open Codex Pet Companion open **Updates**, and tap **Check GitHub for updates**. If a newer release is available, choose to download it. Before opening Android's installer, the app verifies the APK's size, SHA-256 hash, package identity and signing certificate against the current installation. Confirm the installation in Android.

Existing installs from the earlier Rook Companion releases can update in place. Both APK names in older releases are kept compatible; the `Rook-Companion.apk` asset is an identical compatibility alias. Download `Codex-Pet-Companion.apk` for a new installation. Your imported sprite, custom shortcut image, settings and pairing are preserved when you install a correctly signed update over the existing app. If a browser download gets stuck, try another browser or download from the [release page](https://github.com/Falafelrollo/codex-pet-android/releases/latest).

### Optional PC updates

Android v0.14 and newer offer **Check PC bridge for updates** when paired (under **Updates** from v0.19). Install the [Windows tray manager](pc/tray/README.md), explicitly enable phone-requested signed PC updates, and keep the tray manager running. The phone asks before installing a specific verified version; the PC manager updates only the paired Rook bridge/watcher scripts, not the tray executable or unrelated apps. See the [security and update details](pc/tray/README.md#signed-pc-script-updates-from-the-android-app).

## Sprite sheets

The app supports transparent sprite atlases with 192 × 208 pixel cells in an eight-column grid:

| Layout | Image size |
| --- | --- |
| v1 | 1536 × 1872 px |
| v2 | 1536 × 2288 px |
| Extended v3 (optional) | 1536 × 3536 px |
| Extended v4 (optional) | 1536 × 4160 px |

The extended grid preserves all v1/v2 rows, including the two reserved v2 look-direction rows. Rows 12–17 (one-based) are optional custom artwork for Thinking, Researching, Coding, Subagents, Compacting, Sleeping, respectively; each uses six frames, left to right, with transparent unused cells. Importing the v3 sheet requires all six additional rows to be populated. V4 adds rows 18–20 (one-based) for Update available, Finished and Celebrate, six frames each. Older sheets use the original imported sprite with animated, code-drawn props for any missing extended rows.

The project does not package or redistribute OpenAI's built-in sprite artwork. Supply your own atlas or another compatible atlas you are authorized to use. PNG or WebP, transparent background, maximum 20 MB; the required animation frames must be present. The artwork is imported into private app storage; updates do not need to download it again. A separate custom shortcut image can be imported under Appearance and is never added to the release APK.

## Switch between ChatGPT and the previous app

Under **Behavior & gestures**, keep **Hold pet to open ChatGPT** enabled and turn on **Switch back to previous app**. Choose **Allow Usage Access**, grant access for Codex Pet Companion in Android Settings, and return. While using another app, hold the pet to open ChatGPT; hold again in ChatGPT to return to the most recently foregrounded launchable app. Android may reopen an app at its launcher screen if it no longer has a retained task. The attention bubble always opens ChatGPT, never switches away.

This feature is optional and uses no accessibility service. Without Usage Access, holding the pet continues to open ChatGPT as before.

## Privacy and permissions

- Display over other apps: necessary for the floating character.
- Foreground service and notification: keep the overlay running and provide a Hide control.
- Optional local file selection: import your chosen sprite, shortcut image or PC pairing file without broad storage permission.
- Optional Usage Access: recent foreground package names are checked locally only when a long hold requests app switching; no history is retained or transmitted. Android grants broader usage access, so enable only if you want this feature.
- Optional notification access: reacts to ChatGPT notification metadata only; no notification content is stored or transmitted.
- Internet: GitHub updates and the optional authenticated, private PC status connection.
- Install unknown apps: needed only for installing an update with Android's installer.

No Android accessibility service, screen capture, broad storage, microphone or contact access. The PC connection is read-only by default; the fixed-ping feature is explicitly opt-in. The desktop adapter uses only the selected chat's visible accessibility controls for that fixed message. Both use a dedicated token and should never be exposed publicly via Tailscale Funnel. Keep pairing files private.

## Troubleshooting

| Problem | What to check |
| --- | --- |
| Pet is not visible | Import a valid sprite and allow display over other apps. Then tap Show pet. |
| No notification reaction | Check that ChatGPT notification permission and the companion's notification access are enabled. A foreground chat may not emit a notification. |
| PC unavailable | Check that the PC is awake, the status bridge is running and both devices are connected to Tailscale. |
| PC status does not change | Check that the companion hooks are trusted in Codex Settings and the paired PC is running a native Codex task that emits those hooks. A ChatGPT chat alone will not change native PC status. |
| Attention bubble is missing | Enable Attention bubble under PC Codex status and check the connection. A current Waiting event is required. |
| Home-screen icon is duplicated or badged | The custom icon is an Android pinned shortcut. The original app icon remains; remove the shortcut if you prefer the default. |
| No ChatGPT launch on long press | Check that the official ChatGPT Android app is installed and Hold pet to open ChatGPT is enabled under Behavior & gestures. |
| Hook timeout warning | Codex may cap SessionEnd and Interrupt hooks at three seconds. The short companion hooks can use that limit. |
| APK download hangs | Open the release page in another browser. For future releases use the in-app updater. |

## Build and contribute

Install Python, Android SDK platform 35, Android build-tools and JDK 17+ on Windows. From the repository root:

```powershell
python build.py --sdk "C:/path/to/Android/Sdk" --jdk "C:/path/to/jdk"
```

A portable toolchain with the same layout as the OpenReader Remote toolchain can be used with `python build.py --toolchain <path>`. The build runs the Java tests, compiles the APK and signs with a separate local development key. Output is `build/Codex-Pet-Companion.apk`, the legacy-name compatibility copy and `build/update.json`. Edit the example paths to match your own SDK and JDK. The public CI workflow runs automatically on every branch push and pull request. It checks the Python bridge on Windows with both Python 3.8 (the minimum supported runtime) and 3.13, runs the Java policy and mocked PowerShell tests with JDK 17, builds the tray executable without launching it, and compiles Android API 35 resources, Java and DEX without signing an APK. Builds stay on disposable GitHub runners; no keys, private assets, APK uploads, releases or installs are involved. It does not replace physical Android, live PC connection or Windows accessibility testing. You can also run them locally with JDK 17+, Python and Windows PowerShell:

    python -B test/run_java_tests.py
    python -B -m unittest discover -s pc -p test_status_bridge.py
    .\pc\test_dot_ping.ps1

The PowerShell tests mock the composer and use a temporary queue and named mutex; they do not send a real chat message.

Local development builds signed with a different key cannot update the published release in place. Signing keys, pairing tokens, private state and sprite art must never be committed.

Found a bug or have an idea? [Open an issue](https://github.com/Falafelrollo/codex-pet-android/issues).

## Acknowledgements

Developed by Falafelrollo with Rook (ChatGPT).

## License

Codex Pet Companion is licensed under the [Apache License, Version 2.0](LICENSE) (SPDX: Apache-2.0). See [NOTICE](NOTICE). Imported sprite sheets and custom icon artwork are not covered by this license. The official Codex pet artwork is not bundled or redistributed. Third-party software and trademarks retain their respective rights. The Android build includes the project license and notice.
