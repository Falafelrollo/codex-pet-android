# Rook Companion

An independent Android floating pet companion. [Download the latest APK](https://github.com/Falafelrollo/codex-pet-android/releases/latest/download/Rook-Companion.apk). Import your own transparent Codex-compatible 192 x 208-cell sprite atlas, then allow display over other apps and show the companion. Drag it to move, tap to wave/jump, or hold to hide. Settings offer size, animation, optional roaming and manual animation previews.

This project does not include or redistribute OpenAI's built-in pet art. Import only sprite sheets you are authorized to use. It supports v1 (1536 x 1872) and v2 (1536 x 2288) layouts. Manual status previews are local demos. Optional ChatGPT notification reactions wave when the official Android app posts a new notification. Android grants broad notification-listener access; Rook filters by package before processing and never reads notification text or transmits notification data. This does not detect live Codex work. Internet access is used only for checking and downloading GitHub releases. No Accessibility, screen capture, contact, microphone or broad storage permission. The foreground notification offers Hide. Android may hide overlays on sensitive screens; the app respects that.

## Updating

Open Rook Companion and tap **Check GitHub for updates**. The app checks the release version, downloads the APK only on request, verifies size, SHA-256, package identity and the installed signing certificate, then opens Android's installer. Android always requires installation approval. Your imported sprite and settings remain intact.

## Build on Windows

Install Android SDK platform 35, build-tools, and JDK 17+, then run `python build.py --sdk <Android SDK> --jdk <JDK home>`. A portable toolchain with the same layout as the OpenReader Remote toolchain can be used via `python build.py --toolchain <path>`. The build signs with a separate local development key, outside this repository. APK output is under build/. No signing credentials, sprite artwork or APKs are tracked in the source repository.
