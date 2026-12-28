# Rook Companion

An independent Android floating pet prototype. Import your own transparent Codex-compatible 192 x 208-cell sprite atlas, then allow display over other apps and show the companion. Drag it to move, tap to wave/jump, or hold to hide. Settings offer size, animation, optional roaming and manual animation previews.

This project does not include or redistribute OpenAI's built-in pet art. Import only sprite sheets you are authorized to use. It supports v1 (1536 x 1872) and v2 (1536 x 2288) layouts. The existing Codex pet is not connected automatically; manual status previews are local demos. There is no Internet, Accessibility, screen capture, contact, microphone or broad storage permission. The foreground notification offers Hide. Android may hide overlays on sensitive screens; the app respects that.

## Build on Windows

Install Android SDK platform 35, build-tools, and JDK 17+, then run `python build.py --sdk <Android SDK> --jdk <JDK home>`. A portable toolchain with the same layout as the OpenReader Remote toolchain can be used via `python build.py --toolchain <path>`. The build signs with a separate local development key, outside this repository. APK output is under build/. No signing credentials, sprite artwork or APKs are tracked in the source repository.
