# Codex Pet Companion

**A little animated desktop companion, now on Android.**

Your pet floats over your other apps, reacts to ChatGPT notifications and can follow the activity of Codex running on your own PC. You can drag it around, customize the size and keep it nearby while reading, browsing or working.

> Independent companion project. Not an official OpenAI or Tailscale product. No built-in pet artwork is distributed.

## Get started

[**Download Codex Pet Companion for Android**](https://github.com/Falafelrollo/codex-pet-android/releases/latest/download/Codex-Pet-Companion.apk) · [Releases and changelog](https://github.com/Falafelrollo/codex-pet-android/releases)

Requires Android 8 (API 26) or newer. No PC connection is required to use the floating pet.

1. Download and install the APK. Android may ask you to allow installation from the browser or file manager you used.
2. Open **Codex Pet Companion** and choose **Import pet sprite sheet**. Select a compatible transparent PNG or WebP that you have permission to use.
3. Tap **Show pet over apps** and grant the Android display-over-other-apps permission when requested.
4. Return to the app and tap **Show pet over apps** again.

### Meet your companion

| Control | What it does |
| --- | --- |
| Tap the pet | Wave or jump |
| Drag | Move it anywhere on the screen |
| Long press | Open ChatGPT by default; switch to Hide pet in Appearance |
| Appearance | Adjust size, animation and gentle roaming |
| Use my pet as home-screen icon | Pin a shortcut using your imported sprite |
| Import custom home-screen icon | Import a PNG, JPEG or WebP (up to 5 MB) for the shortcut |
| Animation preview | Try the available animation states manually |
| Persistent notification | Open settings or hide the pet |

The default launcher icon is an original blue robot. The optional home-screen shortcut uses the sprite you imported locally or a separate image you choose; the app drawer keeps the default icon.

Android can hide overlays on sensitive screens. The app respects that behavior.

## Two ways to connect

Both integrations are optional and can be used together. The companion still works as a standalone animated pet when both are disabled.

| | Phone notifications | PC Codex status |
| --- | --- | --- |
| Requirements | ChatGPT Android app | Codex, Python and Tailscale on your PC |
| Reaction | Waves on new ChatGPT notifications | Working, waiting, completion and interruption animations |
| PC needed | No | Yes |
| Reads chat content | No | No |

### 1. Phone notifications

1. Open Codex Pet Companion.
2. Turn on **React to ChatGPT notifications**.
3. Open Android's **Notification access** settings and allow Codex Pet Companion.
4. Show the pet and keep ChatGPT notifications enabled. New qualifying ChatGPT notifications trigger a wave.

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

1. Set up the [PC status bridge](pc/README.md) on your Windows computer.
2. Review and trust the companion lifecycle hooks in **Codex Settings → Hooks**.
3. Connect the phone and PC to your private Tailscale network.
4. Transfer the private pairing JSON to your phone. In the app, select **Import PC pairing file**.
5. Enable **Follow PC Codex status** and show the pet.

When the PC reports Waiting, an optional **Needs your attention** bubble appears near the pet. Tap it to open the official ChatGPT app, then review the pending request there. Long-press the bubble to dismiss it until the status changes. The companion never approves or denies requests itself.

The bridge sends only a coarse status. It cannot read conversations, execute commands remotely or guarantee that every task event will produce a hook. The PC must be online.

## Updating

Open Codex Pet Companion and tap **Check GitHub for updates**. If a newer release is available, choose to download it. Before opening Android's installer, the app verifies the APK's size, SHA-256 hash, package identity and signing certificate against the current installation. Confirm the installation in Android.

Existing installs from the earlier Rook Companion releases can update in place. Your imported sprite and settings are preserved when you install a correctly signed update over the existing app. If a browser download gets stuck, try another browser or download from the [release page](https://github.com/Falafelrollo/codex-pet-android/releases/latest).

## Sprite sheets

The app supports transparent sprite atlases with 192 × 208 pixel cells in an eight-column grid:

| Layout | Image size |
| --- | --- |
| v1 | 1536 × 1872 px |
| v2 | 1536 × 2288 px |

The project does not package or redistribute OpenAI's built-in sprite artwork. Supply your own atlas or another atlas you are authorized to use. The artwork is imported into private app storage; updates do not need to download it again.

## Privacy and permissions

- Display over other apps: necessary for the floating character.
- Foreground service and notification: keep the overlay running and provide a Hide control.
- Optional notification access: reacts to ChatGPT notification metadata only; no notification content is stored or transmitted.
- Internet: GitHub updates and the optional authenticated, private PC status connection.
- Install unknown apps: needed only for installing an update with Android's installer.

No accessibility automation, screen capture, broad storage, microphone or contact access. The PC connection is read-only, uses a dedicated token, and should never be exposed publicly via Tailscale Funnel. Keep pairing files private.

## Troubleshooting

| Problem | What to check |
| --- | --- |
| Pet is not visible | Import a valid sprite and allow display over other apps. Then tap Show pet. |
| No notification reaction | Check that ChatGPT notification permission and the companion's notification access are enabled. A foreground chat may not emit a notification. |
| PC unavailable | Check that the PC is awake, the status bridge is running and both devices are connected to Tailscale. |
| PC status does not change | Check the seven companion hooks in Codex Settings and ensure the paired PC is running a Codex task that emits those hooks. |
| Hook timeout warning | Codex may cap SessionEnd and Interrupt hooks at three seconds. The short companion hooks can use that limit. |
| APK download hangs | Open the release page in another browser. For future releases use the in-app updater. |

## Build and contribute

Install Python, Android SDK platform 35, Android build-tools and JDK 17+ on Windows. From the repository root:

```powershell
python build.py --sdk <Android SDK directory> --jdk <JDK home>
```

A portable toolchain with the same layout as the OpenReader Remote toolchain can be used with `python build.py --toolchain <path>`. The build runs the Java tests, compiles the APK and signs with a separate local development key. Output is in `build/`.

Local development builds signed with a different key cannot update the published release in place. Signing keys, pairing tokens, private state and sprite art must never be committed.

Found a bug or have an idea? [Open an issue](https://github.com/Falafelrollo/codex-pet-android/issues).
