# Moto Local 1.1.0

Copyright (c) 2026 Evan H Sausage. All rights reserved in original project materials.

![Moto Local launcher artwork](assets/moto-local-icon.png)

Native Android companion and local Termux harness for the existing gpt-offline
Qwen 1.5B installation. No cloud inference. Native UI is a separate app, not a
copy or replacement of proprietary Moto AI. Requires Android 12+.

## Termux
In Download, extract the ZIP, then:

    cd /sdcard/Download/moto-local-v1.1.0
    bash install.sh
    gpt-moto serve

The new command does not replace `gpt` or the earlier `gpt-device`. The server
accepts only authenticated same-device loopback requests on 127.0.0.1:18654.
Keep the Termux process open. The session token is random and expires when
you stop the service. Enter it manually in the companion. Never share it.

Start native app, tap Pair, enter the printed token and tap Send for Qwen chat.
Diagnose creates a local evidence snapshot. It uses fixed diagnostic actions,
not arbitrary model-generated shell commands. The existing coding command
`gpt agent` remains available separately in Termux.

## Native Android build
On a computer with JDK 17, Gradle 8.9, Android SDK platform 35 and build tools:

    gradle -p android :app:assembleDebug --no-daemon

The result should be android/app/build/outputs/apk/debug/app-debug.apk.
Alternatively, put the extracted project contents at the root of your own
GitHub repository and manually run the included Build Android companion
workflow to produce the debug APK artifact. Review source and verify your
own build before installing. Debug signing is not production signing.
This package contains source, not a prebuilt APK.

## Motorola assistant shortcut
Android 16 Edge 2025 documentation lists only Moto AI actions for its
dedicated side AI key. The app declares ACTION_ASSIST and has an Assistant
button to request Android's assistant role if supported. In Settings >
Gestures > Power key > Press & hold, select Digital assistant if available.
Another documented gesture is Quick launch (double-tap back) with an app.
If your firmware's AI Key settings actually offer an app picker, select
Moto Local there; otherwise the dedicated AI key requirement remains
unmet. Do not enable Android Test Harness Mode on your daily phone:
it erases user data. No key interception or firmware/policy bypass.

## Device actions
    gpt-moto diagnose --ai "PVT2, DNS changes and missing passkeys"
    gpt-moto chat "What is Android Credential Manager?"
    gpt-moto open credentials

For supported repairs, the companion must use an existing, explicitly
authorized local wireless ADB connection. Run adb devices and pass its exact
localhost or 127.0.0.1 transport to gpt-moto --adb-local before the serve command.
No ADB pairing, discovery, connection or root acquisition is performed.
Repairs are restricted to automatic time/time-zone preferences and require
review then explicit confirmation. Settings read-back verifies the preference,
not necessarily effective clock behavior. Journal IDs enable CLI rollback.
No passkey extraction or deletion, protected app interaction, device-owner
removal, firmware changes, unrestricted Accessibility or arbitrary shell
execution. Network observations are passive and cannot prove compromise.

## Data and limitations
Private metadata snapshots and SHA-256 sidecars are in ~/.local/state/gpt-moto.
They contain selected settings, setting names and visible numeric TCP endpoint
metadata. They are not immutable logs. Restricted visibility is reported as
unknown. No raw authentication logs, credentials, account identifiers or private
keys are exported. Voice input uses on-device recognition only if available;
microphone use requires a user tap and OS permission. No camera.
Prompt text is sent to the existing local Qwen runtime; chat history remains in
the app process and is lost on activity destruction. The native assistant role,
side-key support, app build, physical-device diagnostics and repairs must be
tested on your actual hardware. The model cannot certify security or automatically
recover missing passkeys.

## Publish and build on GitHub

From a fresh extracted project folder, with Git and GitHub CLI installed:

    gh auth status
    bash publish-and-build.sh

If you are not signed in, use `gh auth login --hostname github.com --web`
in your own terminal. The script uses that authenticated account to create
a NEW PRIVATE `moto-local` repository. It refuses existing repositories and
does not send credentials to this project. The first push triggers GitHub
Actions, waits for the exact commit's build and downloads the APK and SHA-256
manifest to `dist/`. An optional first argument selects a different new
repository name. If GitHub Actions is unavailable or blocked by account
settings, the script stops and prints the repository or run URL.

The APK is a debug build, signed by the CI runner, not a production release
with a persistent signing key. It includes Android manifest author and
copyright metadata, packaged APP-METADATA.json, original launcher artwork,
and the copyright notice in the About dialog. Build output includes
the exact source commit, APK signature verification and checksums.
