# Pulsix — Wired Headphone Button Customizer (Android / Java)

**Every Press Has a Purpose.**

[![Download Pulsix APK](https://img.shields.io/badge/Download_APK-Pulsix_v1.0-4ADE80?style=for-the-badge&logo=android&logoColor=white)](https://github.com/chandru-0007/Pulsix/releases/latest/download/Pulsix-v1.0.apk)

Pulsix is an Android application written in Java that lets you freely customize the inline buttons on **3-button wired headphones** (Play/Pause/Hook, Volume Up, and Volume Down) across **Single**, **Double**, **Triple**, and **Long** press gestures — **without affecting your phone's built-in side Volume buttons or normal call controls**.

---

## Download APK

Click the button below on your phone or PC to download the installable Android APK directly:

[![Download Pulsix v1.0 APK](https://img.shields.io/badge/⬇_Download_Pulsix_v1.0.apk-181D2B?style=for-the-badge&logo=android&logoColor=4ADE80)](https://github.com/chandru-0007/Pulsix/releases/latest/download/Pulsix-v1.0.apk)

- Direct download link: `https://github.com/chandru-0007/Pulsix/releases/latest/download/Pulsix-v1.0.apk`
- Releases page: https://github.com/chandru-0007/Pulsix/releases

---

## Why Pulsix?

Standard remappers either miss 3.5mm analog wired headphones on phones where the audio jack driver reports `isExternal() == false`, or they globally intercept `KEYCODE_VOLUME_UP` / `KEYCODE_VOLUME_DOWN` and accidentally override the phone's own physical volume buttons.

Pulsix solves both with a multi-layer hardware classifier + live audio monitoring + 1-tap calibration:
- **Phone side buttons stay normal:** Built-in chassis key drivers (`gpio-keys`, `qpnp_pon`, `sec_key`, `mtk-kpd`, and internal power-key devices) are explicitly ignored.
- **Unplugged protection:** When no wired audio device is connected, Pulsix passes all button events through untouched.
- **Call protection:** During incoming ringtones or active calls (`MODE_RINGTONE`, `MODE_IN_CALL`, `MODE_IN_COMMUNICATION`), normal phone/headset call controls are preserved.
- **Supports both 3.5mm & USB-C wired headphones:** Works out of the box with Qualcomm (`Button Jack`), Samsung (`sec_jack`), MediaTek (`ACCDET`), USB-C headsets, and USB-C-to-3.5mm DAC adapters — plus 1-tap manual device calibration for uncommon OEM kernels.

---

## Features

### Per-Button, Per-Gesture Customization
Customize **Single Press**, **Double Press**, **Triple Press**, and **Long Press** independently for:
- **Play / Pause (Middle / Hook Button)** (`KEYCODE_MEDIA_PLAY_PAUSE`, `KEYCODE_HEADSETHOOK`, `KEYCODE_MEDIA_PLAY`, `KEYCODE_MEDIA_PAUSE`)
- **Headphone Volume Up (`+`)** (`KEYCODE_VOLUME_UP` from wired headphones only)
- **Headphone Volume Down (`-`)** (`KEYCODE_VOLUME_DOWN` from wired headphones only)
- **Dedicated Next / Previous Keys** (optional, for headsets emitting `KEYCODE_MEDIA_NEXT` / `KEYCODE_MEDIA_PREVIOUS`)

### Available Actions
- **Media:** Play / Pause, Next Track, Previous Track, Restart Current Song, Fast Forward (+10s), Rewind (-10s), Stop Playback, Toggle Repeat Mode, Toggle Shuffle
- **Audio:** Volume Up, Volume Down, Mute / Unmute Media
- **Utilities & System:** Open Voice Assistant, Toggle Flashlight (Torch), Take Screenshot, Launch Any Installed App, System Back, System Home, Open Notifications
- **Pass-Through / Block:** `Normal / Phone Default` (native handling) or `Do Nothing (Block Button)`

### Smart Timing & Diagnostics
- **Zero-lag single press:** Fires immediately on button release whenever Double and Triple press are unassigned on that button.
- **Instant long-press feedback:** Fires at the configured hold threshold (`400ms`–`1000ms`), with smooth repeat while held when mapped to Volume Up/Down.
- **1-Tap Calibration & Device Inspector:** Bind any unrecognized wired headset descriptor, explicitly lock your phone's side volume buttons, inspect connected `AudioDeviceInfo` / `InputDevice` entries, and export diagnostic logs.

---

## Architecture & Key Files

```text
app/src/main/java/com/pulsix/app/
├── MainActivity.java                 # Home dashboard (hero status, 3-button overview, setup checklist)
├── ConfigureActivity.java            # 3-tab Pulsix Studio (Buttons, Test & Calibrate, Safety & Timing)
├── ButtonEditBottomSheet.java        # Action picker bottom sheet with instant Test Action
├── ButtonActionPickerHelper.java     # Shared action formatting, picker & app launcher selector
├── PulsixAccessibilityService.java   # Key-event interception, filtering & gesture routing
├── PulsixNotificationListener.java   # NotificationListenerService for MediaSessionManager access
├── HeadphoneDeviceClassifier.java    # OEM-agnostic wired headphone vs. built-in button classifier
├── InputDeviceSnapshot.java          # Immutable InputDevice capability snapshot
├── ButtonGestureDetector.java        # Multi-tap & long-press state machine
├── WiredAudioMonitor.java            # AudioManager wired/Bluetooth/call state monitor
├── PulsixMediaController.java        # MediaController + AudioManager fallback media dispatcher
├── ActionExecutor.java               # Executes media, volume, torch, global actions & app launch
├── PulsixSettings.java               # SharedPreferences persistence, presets & calibration store
├── LiveKeyEventBus.java              # In-process tester & calibration event bridge
├── ButtonAction.java                 # Action catalog enum
├── LogicalButton.java                # Keycode-to-logical-button mapping
├── PressGesture.java                 # Gesture types (SINGLE, DOUBLE, TRIPLE, LONG)
└── PulsixDiagnosticLog.java          # On-device diagnostic logging
```

---

## Requirements & Permissions

- **Android:** API 29+ (Android 10+; `compileSdk = 37`, `targetSdk = 37`)
- **Language / Build:** Java 11, Gradle Kotlin DSL, AndroidX (`AppCompat`, `Material`, `ConstraintLayout`, `androidx.media`)
- **Runtime Dangerous Permissions:** None required
- **System Services Enabled by User in Settings:**
  1. **Accessibility Service (`Pulsix Button Control`)** — required to intercept wired headphone hardware keys globally (`FLAG_REQUEST_FILTER_KEY_EVENTS`).
  2. **Notification Access (`Pulsix Media Access`)** *(optional)* — enables direct `MediaSessionManager` control for Repeat, Shuffle, and Seek/Restart; basic Play/Pause/Next/Previous still work via `AudioManager.dispatchMediaKeyEvent` fallback.
  3. **Unrestricted Battery Usage** *(recommended on Xiaomi, Samsung, Oppo, Vivo, OnePlus)* — prevents the OS from stopping the Accessibility Service in the background.

---

## Build & Test

### Build Debug APK
```bash
# Windows
.\gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```
The generated APK will be output at `app/build/outputs/apk/debug/app-debug.apk`.

### Run Unit Tests & Lint
```bash
# Windows
.\gradlew.bat testDebugUnitTest lintDebug

# macOS / Linux
./gradlew testDebugUnitTest lintDebug
```

---

## Phone Setup Guide

1. Install the APK on your Android phone (or deploy directly from Android Studio).
2. Open **Pulsix** and tap **Enable** next to **Button Control Service** to turn on **Pulsix Button Control** in Accessibility Settings. *(On Android 13+ sideloaded APKs, if the toggle is restricted, go to Phone Settings → Apps → Pulsix → `⋮` menu → **Allow restricted settings** first.)*
3. *(Optional)* Enable **Media Player Access** for Repeat/Shuffle/Restart and set Battery to **Unrestricted**.
4. Plug in your wired headphones, tap **Customize Buttons**, pick a preset or tap any gesture row to assign actions, tap **Save Changes**, and verify everything in the **Test & Calibrate** tab.

> **Android OS Note:** By Android security design, global `AccessibilityService` key filtering works while the display is awake/on; when the screen is completely off, some OEM Android builds restrict intercepting Volume keys from user-space accessibility services.

---

## License

This project is open for personal use and customization.
