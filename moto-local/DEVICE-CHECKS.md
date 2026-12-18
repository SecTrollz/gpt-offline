# Edge 2025 acceptance checklist

Use a stock phone. Nothing here requires root, a bootloader change, USB debugging, a factory reset, or sending a private report to GitHub. The tests below are **pending on the physical phone**. An emulator has no Motorola firmware or MediaTek accelerator.

| Phase | Try on the handset | What counts as success |
| --- | --- | --- |
| 0 · Discover | Open Hardware and export a baseline. Compare with About phone. | Build, Android version, reported SoC, advertised RAM, available RAM and low threshold are distinct. A RAM Boost number is never a model budget. Record any missing lenses, sensors or vendor-only capabilities as restricted or unknown. |
| 1 · Inference | Check Engines before installing anything. Test system inference. If unsupported, import a verified file and ask a question in airplane mode. | AICore responds to the fixed probe or reports unavailability. The fallback streams an answer and stops on request. No Termux login for either path. |
| 2 · Assistant | Try widget, tile, Quick Launch, optional assistant role, corner swipe, power hold and headset. Open a harmless draft and try the physical AI key from the review screen. | A supported gesture opens the assistant. Moto AI stays on its own key. Record which stock shortcuts and context actions the firmware permits. Screenshots remain blocked outside the explicitly exposed draft. |
| 3 · Acceleration | Run Hardware → Test accelerators with the same model in a cool idle state three times. | Record prompt-to-last-token rates and check answers for correctness. The simple NNAPI add check reports only the operation tested. Vulkan is requested on a visible device. Confirm GPU execution with a device profiler before claiming GPU residency. No claim of Qwen on NPU. |
| 4 · Voice | Test the microphone, offline language pack, foreground wake phrase, Stop, speech output, headphones, Bluetooth and locking. | No microphone use before consent or after leaving. No cloud speech fallback. A denied permission leaves typed input available. |
| 5 · Vision | Scan a printed sign, a photo shared from the Motorola camera and a multi-page PDF. | Compare Latin text with the original. Test the lenses exposed by the stock app. Verify Next and Previous. Confirm the answer source is the image or extracted text as intended. |
| 6 · Memory | Unlock, save two samples, search, export, delete and restore. Try a wrong passphrase on test data. | Memory locks on leaving or timeout. An altered or wrong-key backup cannot replace notes. Repeated restore does not duplicate records. |
| 7 · Briefings | Grant access only if desired, select an app, then revoke. With consent, dictate a sample meeting and tap More → Extract key sentences. | No automatic saving. Verify sensitive items are excluded before sharing. Check for gaps across pauses. |
| 8 · Sensors | Start readings, rotate and cover the phone, stop, compare baselines, save a location, run a shortcut. | Visible sensor values change. Unsupported readings remain absent. No location is stored without explicit save. |
| 9 · Accessories | Tap a text tag containing moto:scan, reject it, try again and accept. Connect a USB drive and a Bluetooth headset. | Only confirmed actions open. Unknown tags do nothing. Check audio routes, file picker and the OS audio output setting. |
| 10 · Creation | Ask about a photo, draw a wallpaper and export PNG. | Direct image prompting requires capable system AI. Otherwise labels and OCR remain usable. A rendered wallpaper is not proof of diffusion support. |
| 11 · Power and updates | Try Battery Saver, charging checks and re-opening after reboot. Use the same owner signing certificate for upgrade tests. | Charging history stays bounded. Workload is reduced or refused when needed. Check idle battery drain over a normal day. Verify encrypted notes before and after the upgrade. Never intentionally overheat the phone. |

## System boundaries

Android services control always-on hotwords, keyguard and headset routing. Motorola controls the AI key, proprietary model access, charging wattage, sensor hub, modem, some lenses, display tuning and Dolby processing. The app can use the capabilities Android advertises. It cannot force unavailable functions or verify sealed hardware from a software report.

The phone setup checklist covers foreground dictation and extractive summaries, lexical search, OS-managed connections, manual camera selection and explicit NFC shortcuts. Background wake-word DSP integration, continuous meeting audio, semantic embeddings, automatic file crawling, offline map data, full image diffusion and direct control of Motorola firmware are outside this build.
