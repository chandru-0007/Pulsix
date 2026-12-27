# Anti-Gravity Project Log — Pulsix (`d:\Android`)

## Entry 1 — 2026-12-27 11:36 IST

### User Prompt
> hii this my new project that i create for my selt i have wired headphoned .in the head phones have 3 buttons and one for pause and plat if i press twice next sonf will plat and two others foe vol up and down so i deide configure this so i made andriod app (in java) to cutomize the buttons dor what ever i decide so could u made that one (and that support all tupes of phone and wired phoned ) and one the its deonst afftect the phones normal fun (bcz dirst time i chande vol up and down butt to play next and prev track that affect the phone original vol up anf doen button)

---

### Root Causes Found in Existing `Pulsix` App
1. **Saved customization settings were ignored by the service**: `ConfigureActivity` wrote spinner choices into `SharedPreferences("PulsixSettings")`, while `PulsixAccessibilityService` hardcoded `playPause`, `next`, `restartCurrent`, `toggleRepeat`, `next`, and `previous` instead of reading user settings.
2. **Incomplete `isExternal()` filtering for wired headphones across OEMs**: `PulsixAccessibilityService` previously rejected every `InputDevice` where `!device.isExternal()`. While USB-C DAC wired headsets report `isExternal() == true`, many Android phones expose 3.5mm analog headset jacks (`Button Jack`, `sec_jack`, `ACCDET`) as motherboard-integrated (`isExternal() == false`), causing them to be ignored — whereas removing the filter hijacked the phone's own side volume buttons (`gpio-keys`, `qpnp_pon`, `sec_key`, `mtk-kpd`).
3. **Limited gesture & action support**: Only Play Single/Long and Volume Up/Down single taps existed, `ConfigureActivity` missed `KEYCODE_HEADSETHOOK` (79), and `PulsixMediaController.toggleRepeat()` failed when players did not expose `PlaybackStateCompat.ACTION_SET_REPEAT_MODE` or had no Notification Access fallback.

---

### Work Done

#### Core Models, Settings & Gesture Engine
- Created `app/src/main/java/com/pulsix/app/ButtonAction.java` — 22 assignable actions (`NONE`, `SYSTEM_DEFAULT`, `DO_NOTHING`, `PLAY_PAUSE`, `NEXT_TRACK`, `PREVIOUS_TRACK`, `RESTART_TRACK`, `FAST_FORWARD`, `REWIND`, `STOP_PLAYBACK`, `TOGGLE_REPEAT`, `TOGGLE_SHUFFLE`, `VOLUME_UP`, `VOLUME_DOWN`, `MUTE_MEDIA`, `VOICE_ASSISTANT`, `TOGGLE_TORCH`, `TAKE_SCREENSHOT`, `LAUNCH_APP`, `GLOBAL_BACK`, `GLOBAL_HOME`, `GLOBAL_NOTIFICATIONS`).
- Created `app/src/main/java/com/pulsix/app/LogicalButton.java` — Maps Android keycodes (`KEYCODE_HEADSETHOOK`, `KEYCODE_MEDIA_PLAY_PAUSE`, `KEYCODE_MEDIA_PLAY`, `KEYCODE_MEDIA_PAUSE`, `KEYCODE_VOLUME_UP`, `KEYCODE_VOLUME_DOWN`, `KEYCODE_MEDIA_NEXT`, `KEYCODE_MEDIA_PREVIOUS`) into logical buttons.
- Created `app/src/main/java/com/pulsix/app/PressGesture.java` — Supports `SINGLE`, `DOUBLE`, `TRIPLE`, and `LONG` press per button.
- Created `app/src/main/java/com/pulsix/app/PulsixSettings.java` — Persists per-button/per-gesture actions, launch app package names, tap/long-press timing, safety toggles, learned device descriptors, presets (`Track Skipper` and `All Normal`), and migrates legacy spinner indices.
- Created `app/src/main/java/com/pulsix/app/InputDeviceSnapshot.java` — Captures `InputDevice` ID, name, descriptor, `isExternal`, `isVirtual`, sources, keyboard type, and key capabilities (`KEYCODE_HEADSETHOOK`, `KEYCODE_MEDIA_PLAY_PAUSE`, `KEYCODE_POWER`).
- Created `app/src/main/java/com/pulsix/app/HeadphoneDeviceClassifier.java` — Multi-layer classifier protecting phone built-in buttons and call controls while supporting 3.5mm TRRS jacks (even when `isExternal() == false`), USB-C headsets/DACs, Bluetooth exclusion in wired-only mode, and calibrated descriptor whitelists/blacklists.
- Created `app/src/main/java/com/pulsix/app/ButtonGestureDetector.java` — Zero-lag single-tap execution when double/triple tap are unassigned, instant long-press triggering at hold threshold, volume hold-repeat, and multi-button tap flushing.

#### Audio Monitoring, Media Control & Accessibility Service
- Created `app/src/main/java/com/pulsix/app/WiredAudioMonitor.java` — Tracks wired audio connections (`TYPE_WIRED_HEADSET`, `TYPE_WIRED_HEADPHONES`, `TYPE_USB_HEADSET`, `TYPE_USB_DEVICE`, `TYPE_LINE_ANALOG`), Bluetooth connections, and active call/ringtone state (`AudioManager.getMode()`).
- Created `app/src/main/java/com/pulsix/app/ActionExecutor.java` — Executes media actions, volume changes, flashlight toggle via `CameraManager.setTorchMode`, voice assistant, accessibility global actions (screenshot, back, home, notifications), and app launching.
- Created `app/src/main/java/com/pulsix/app/LiveKeyEventBus.java` — Bridges `PulsixAccessibilityService` and `ConfigureActivity` for live inspection and 1-tap calibration.
- Updated `app/src/main/java/com/pulsix/app/PulsixMediaController.java` — Prioritizes actively playing sessions, adds `fastForward()`, `rewind()`, `stop()`, `toggleShuffle()`, resilient `toggleRepeat()`, and falls back to `AudioManager.dispatchMediaKeyEvent` when Notification Access is off or no session is active.
- Updated `app/src/main/java/com/pulsix/app/PulsixAccessibilityService.java` — Wires `WiredAudioMonitor`, `HeadphoneDeviceClassifier`, `ButtonGestureDetector`, `ActionExecutor`, `PulsixSettings`, and `LiveKeyEventBus`; enforces `FLAG_REQUEST_FILTER_KEY_EVENTS` programmatically and resets gestures on unplug/interrupt.
- Updated `app/src/main/java/com/pulsix/app/PulsixNotificationListener.java` and `app/src/main/java/com/pulsix/app/PulsixDiagnosticLog.java` — Added status helpers and device/service header metadata.

#### UI, Resources & Manifest
- Updated `app/src/main/java/com/pulsix/app/MainActivity.java` and `app/src/main/res/layout/activity_main.xml` — Live dashboard showing wired headphone connection state, Accessibility Service status, Notification Access status, Battery Optimization status, active button mapping summary, and phone side-button protection badge.
- Updated `app/src/main/java/com/pulsix/app/ConfigureActivity.java` and `app/src/main/res/layout/activity_configure.xml` — Full customizer for Play/Pause, Headphone Volume Up, Headphone Volume Down (all 4 gestures each), optional dedicated Next/Prev buttons, quick presets, installed app picker, safety switches, tap/long-press speed selectors, 1-tap headphone & phone-button calibration, connected device inspector, player tester, and diagnostic log viewer.
- Created `app/src/main/res/drawable/bg_card.xml`, `bg_card_accent.xml`, `bg_row_item.xml`, and `bg_log_box.xml`.
- Updated `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/strings.xml`, and `app/src/main/res/xml/pulsix_accessibility_service.xml` — Added `<queries>` for launcher apps and descriptive accessibility metadata.

#### Unit Tests & Build Verification
- Added `app/src/test/java/com/pulsix/app/HeadphoneDeviceClassifierTest.java` (8 unit tests) and `app/src/test/java/com/pulsix/app/ButtonGestureDetectorTest.java` (5 unit tests).
- Verified `./gradlew.bat testDebugUnitTest assembleDebug`: **BUILD SUCCESSFUL**, **14/14 unit tests passed** (5 in `ButtonGestureDetectorTest`, 8 in `HeadphoneDeviceClassifierTest`, 1 in `ExampleUnitTest`; 0 skipped, 0 failures, 0 errors), and debug APK generated at `app/build/intermediates/apk/debug/app-debug.apk`.
- Verified `./gradlew.bat lintDebug` earlier (zero lint errors) and resolved the remaining `DefaultLocale` warning before the final test/APK run.

---

### Summary & Response Overview
Upgraded the existing **Pulsix** Java Android project in `d:\Android` into a full wired-headphone button customizer supporting Single, Double, Triple, and Long press on all 3 wired headphone buttons (Play/Pause/Hook, Volume Up, and Volume Down, plus optional dedicated Next/Prev keys) with 20+ customizable actions (media controls, volume/mute, flashlight, screenshot, voice assistant, navigation, and app launch). To support different Android phones and both 3.5mm analog and USB-C wired headphones without affecting the phone's normal side volume buttons or call controls, Pulsix combines `AudioManager` wired-connection & call-state detection, cross-OEM `InputDevice` capability/driver classification, and 1-tap device calibration.

---

## Entry 2 — 2026-12-27 12:07 IST

### User Prompt
> create a repo in mu github and push it in proper way and with read me

### Clarification Confirmed
- GitHub account: `chandru-0007`
- Visibility: `Public`
- Repository name: `Pulsix`

### Work Done
- Audited `.idea/` and root directory files to ensure no personal device serials (`deploymentTargetSelector.xml`), local SDK paths (`local.properties`), build outputs (`build/`, `*.apk`, `*.aab`), or `avd/` files are committed.
- Updated `.gitignore` to exclude `/.idea/deploymentTargetSelector.xml`, `/avd`, `*.apk`, `*.aab`, and `*.log` in addition to standard Android/Gradle ignore rules.
- Created `README.md` documenting Pulsix's purpose, phone/headphone compatibility architecture, button customization features, file structure, permissions/setup steps, and build/test commands.
- Initialized Git on branch `main`, created a clean initial commit, created the public GitHub repository `chandru-0007/Pulsix`, and pushed `main` to `origin`.

### Summary & Response Overview
Cleaned up `.gitignore`, authored `README.md`, initialized a clean `main` branch commit excluding machine-local/build artifacts, created `https://github.com/chandru-0007/Pulsix` (Public), and pushed the Pulsix Android Java project cleanly.

---

## Entry 3 — 2026-12-27 12:15 IST

### User Prompt
> give a spectfic button to download the apk (if i clcik that  that will download)

### Work Done
- Built a fresh debug-signed APK (`D:\Android\app\build\outputs\apk\debug\app-debug.apk`, 12,431,789 bytes) via `.\gradlew.bat assembleDebug`.
- Added a clickable **Download APK** badge button and Download section in `README.md` linked directly to `https://github.com/chandru-0007/Pulsix/releases/latest/download/Pulsix-v1.0.apk`.
- Committed and pushed the updated `README.md` and `anti-gravity.md` to `main`.
- Published GitHub Release `v1.0` on `chandru-0007/Pulsix` with `Pulsix-v1.0.apk` attached so clicking the button immediately downloads the APK.

### Summary & Response Overview
Published GitHub Release `v1.0` (`Pulsix-v1.0.apk`) and added a direct 1-click **Download APK** button to `README.md` pointing to `https://github.com/chandru-0007/Pulsix/releases/latest/download/Pulsix-v1.0.apk`.

---

## Entry 4 — 2026-12-27 12:33 IST

### User Prompt
> change the UI   i need that Dark blck color with innovatibe anf creative way i yse anf thers are some issyse in UI like text overlappinh that kinf of stuff

### Work Done
- **Pitch-Black AMOLED Theme (`#000000`) & Custom Visual Drawables**:
  - Updated `values/colors.xml`, `values/themes.xml`, and `values-night/themes.xml` to `Theme.Material3.Dark.NoActionBar` on pure pitch-black `#000000` with explicit dark status/navigation bars (`setAppearanceLightStatusBars(false)` / `setAppearanceLightNavigationBars(false)`).
  - Created custom vector icons (`ic_wired_headphone.xml`, `ic_shield_lock.xml`) and OLED card/pill/remote drawables (`bg_card.xml`, `bg_card_accent.xml`, `bg_remote_pod.xml`, `bg_remote_btn.xml`, `bg_remote_btn_center.xml`, `bg_row_item.xml`, `bg_log_box.xml`, `bg_pill_mint.xml`, `bg_pill_amber.xml`, `bg_pill_muted.xml`, `bg_tab_selected.xml`, `bg_tab_unselected.xml`).
- **Interactive Wired Inline Remote Visualizer (`MainActivity` + `activity_main.xml`)**:
  - Designed a stylized 3-button wired inline remote pod (`[ + ] Volume Up`, `[ ● ] Play / Pause / Hook`, `[ − ] Volume Down`) where tapping any button jumps directly to that button's customization section.
  - Added live `● WIRED ACTIVE` / `● STANDBY` badge, Phone Side Protection shield banner, and System Setup checklist.
- **3-Tab Pulsix Studio & Text-Overlap Fixes (`ConfigureActivity` + `activity_configure.xml`)**:
  - Reorganized customizer into 3 clean tabs: **Buttons**, **Test & Calibrate**, and **Safety & Timing**, plus a quick remote jump strip.
  - Fixed edge-to-edge inset overlap by applying `systemBars` padding to the fixed root container (`#000000`) with `clipToPadding="false"` on the inner `ScrollView`.
  - Fixed cramped/clipped button labels by replacing fixed `40dp`/`46dp` Material button heights with `wrap_content` + `minHeight` + `insetTop/Bottom="0dp"`.
  - Fixed row label/action collisions by giving left/right columns balanced `0.42f` / `0.58f` weights with `maxLines="2"` and `ellipsize="end"`, and separating safety switch titles/subtitles from the `SwitchCompat` control.
- **Verification**:
  - Re-ran `.\gradlew.bat testDebugUnitTest assembleDebug`: **BUILD SUCCESSFUL**, **14/14 unit tests passed**.
  - Installed and launched on the `Pixel_8` Android emulator and visually inspected screenshots of `MainActivity` and all 3 `ConfigureActivity` tabs (`Buttons`, `Test & Calibrate`, `Safety & Timing`), confirming zero text overlap and clean rendering.
  - Pushed updated source to `main` and refreshed the `Pulsix-v1.0.apk` asset on GitHub Release `v1.0`.

### Summary & Response Overview
Redesigned **Pulsix** with a true pitch-black (`#000000`) OLED aesthetic featuring an interactive 3-button inline remote visualizer on Home and a 3-tab Studio customizer, fixed edge-to-edge, button-height, switch-row, and gesture-row text overlap issues, verified across all screens on the `Pixel_8` emulator, and updated both GitHub `main` and the `v1.0` APK download release.

