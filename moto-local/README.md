# Moto Local 2.0

Independent Android assistant targeting the Motorola Edge 2025 on Android 16. Copyright © 2026 Evan H Sausage.

## First run

1. Download the **moto-local-android-16** ZIP from a successful [build](https://github.com/SecTrollz/gpt-offline/actions/workflows/moto-local.yml) while signed into GitHub. Extract the ZIP. Install **moto-local-offline-debug.apk** for normal use. The other APK is for the existing Termux service. Each has separate app storage.
2. Open **Engines**. Check Moto AI, Moto AI Services and Action Core, then **Test system inference**. The latter sends a fixed greeting to Android AICore. It does not send your messages to Motorola. The app does not automatically download weights.
3. Keep the Motorola AI key for Moto AI. Choose **Engines → Choose provider → Moto AI** to make the Send button open draft review instead of local chat. To bring over a draft, use **More → Send draft to Moto AI** and review the text. The app checks for standard Android process-text and share actions. If unavailable, **Show draft for the AI key** opens only that draft for up to a minute. Hold the physical key yourself. This makes the text visible to screen capture. The Motorola feature must support screen context, and Motorola may process it in the cloud.
4. In **Hardware**, save a baseline, test accelerators and export the report if desired. The report includes build and hardware details. Review it before sharing. It omits conversations, coordinates, serial numbers, network addresses and notifications.
5. For a second shortcut, use Settings → Gestures → Quick Launch to pick Moto Local where offered. Add the widget or Quick Settings tile. **Tools → Assistant setup** is optional and may replace your default Android assistant. The assistant session requests neither screenshots nor view hierarchy.
6. Test in airplane mode with any needed language packs already installed. Compare [physical device checks](DEVICE-CHECKS.md) with the results on your phone.

### Which AI is doing the work?

| Path | What it actually does |
| --- | --- |
| Motorola | Uses public launcher and text actions if present, or manual AI-key handoff. Moto AI Services and Action Core being present does not grant a third-party app direct access to their private models. The app does not use private service calls, accessibility interception or root. |
| Automatic chat | Tries the [on-device Android Prompt API](https://developers.google.com/ml-kit/genai/prompt/android/get-started) first. Device support and system quotas vary. If the service is unavailable, chat can use an imported Qwen model. Once generation starts a failed request is never silently replayed on a different provider. |
| Offline fallback | Import an original GGUF from Downloads or USB using **Engines**. Browser links are optional and leave the app. SHA-256 checks allow the official Qwen2.5 Instruct 0.5B or 1.5B Q4_K_M only. No model weights ship in the APK. Without an accessible system model or imported weights, free-form chat has no generator. |
| Camera and documents | The stock camera controls available lenses. Bundled ML Kit labels images and recognizes Latin text on photos and individual PDF pages. **Ask about text** uses labels and OCR only. **Ask system AI about image** requires multimodal support. |
| Voice | Dictation and foreground wake phrase use the Android on-device recognizer. Use a local TTS voice to read an answer. Meeting mode restarts recognition across pauses, can miss words and stops after 15 minutes or when you leave. Get consent before use. It does not save raw audio. |
| Creation | Studio renders abstract landscape wallpapers from a seed and optional AI palette. For Motorola's generative Image Studio, open Moto AI where supported. |

**Offline edition** has no Android internet permission. The phone's separate services, system pickers, camera, keyboard and external apps have their own permissions and policies. System model installation may download data. **Bridge edition** includes network permission for the local Termux connection and a different application ID. Only the explicit Termux page sends requests to 127.0.0.1.

### Memory and device tools

Chat stays in the current activity. The model receives the last exchange in clipped form. Use **More** to save a draft or last exchange explicitly. **Memory** stores text including OCR, coordinates, notes and transcripts in an authenticated encrypted file protected by the Android Keystore. Unlock with a strong biometric or device credential. Search ranks phrases and word overlap. Related words can expand the query with a local model without submitting notes. Original photos and PDF files are not archived. Use **Backup** and a long unique passphrase before uninstalling. Restore merges by timestamp. Retention applies at unlock. Uninstalling or resetting device credentials can destroy access.

**Tools → Catch up** requires Android notification access. This system grant covers all apps. Select a single source for an on-demand extractive briefing. Only clearable active notifications are eligible. Likely passcodes and secret items are filtered heuristically. Review the draft before asking the local model. Revoke access in Android settings anytime. Location is one-shot. NDEF tags use a small list of commands with confirmation. Bluetooth, volume, app permissions, network, calendar and date settings remain under Android control.

The optional charging job keeps the last twelve temperature, battery and available-storage readings in app preferences. The saved hardware baseline is also in app preferences, separate from encrypted Memory. Turn off charging checks to clear the readings. No continuous sensor collection or assistant microphone service runs in the background.

## Existing Termux installation

Use **moto-local-bridge-debug.apk** only if you already have the compatible gpt-offline runtime and want the original diagnostics. This repository does not include that older runtime. In a fresh copy of this folder in Termux, run:

    bash install.sh
    gpt-moto serve

If already installed, just start the service. Keep it open. Choose **Engines → Use existing Termux AI engine → Pair** and enter the one-session token. Never share it. Regular chat and system inference need no token. The original CLI also supports:

    gpt-moto diagnose --ai "Explain the current device readings"
    gpt-moto chat "What is Android Credential Manager?"
    gpt-moto open credentials

Only automatic time and time-zone changes are supported by the optional repair tool. They require an existing authorized local ADB transport and explicit review. The CLI keeps private diagnostic snapshots and rollback records under ~/.local/state/gpt-moto. Visibility of device information depends on Android permissions.

## Build and signing

Linux x86-64, JDK 17, Gradle 8.11.1, SDK 36, build tools 35.0.0, NDK 28.2.13676358, CMake 3.22 or newer, Ninja, host GCC/G++ and Git are required. From this folder:

    export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
    ./android/native.sh
    gradle -p android :app:testOfflineDebugUnitTest :app:assembleOfflineDebug :app:assembleBridgeDebug
    (cd termux && python -m unittest -v test_moto)

The native script checks pinned llama.cpp, Vulkan and SPIR-V revisions. APKs are under android/app/build/outputs/apk. Native execution targets arm64-v8a with ARMv8.2-A dot product and Vulkan. The x86_64 emulator validation uses -PvirtualTest and skips the arm64 engine. Do not distribute emulator builds.

GitHub Actions verifies debug signatures, alignment, package permissions, native payloads and checksums. Run `sha256sum -c SHA256SUMS` in the extracted artifact. Debug signing keys can differ between builds. A signature mismatch prevents an in-place update. **Back up Memory before removing an older installation.** Keep a private signing key for production updates. To sign locally, set MOTO_KEYSTORE to an absolute path outside the repository and supply MOTO_STORE_PASSWORD, MOTO_KEY_ALIAS and MOTO_KEY_PASSWORD through the build environment. Run `gradle -p android :app:assembleOfflineRelease`. Without those credentials the release is unsigned. Never commit a keystore or password.

[Motorola hardware](https://en-us.support.motorola.com/app/answers/detail/a_id/186716/) · [AI key](https://help.motorola.com/hc/7166/16/na/en-us/CG1839279351.html) · [Moto AI Services](https://play.google.com/store/apps/details?id=com.motorola.aiservices) · [Action Core](https://play.google.com/store/apps/details?id=com.motorola.actioncore)
