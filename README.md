# Pixel3 AirControl

A **lightweight, battery-optimized Android `AccessibilityService` app** designed to operate an Android smartphone with a **dead touchscreen** (display still working) using **low-power Gyroscope air-mouse**, **Volume button shortcuts**, **Auto-Scroll**, and **Voice Commands** — **no root and no camera tracking required**.

Built and tested on **Google Pixel 3 (`blueline`, Android 12)**, compatible with Android 9+ (`minSdk 28`).

---

## Battery-First Design (v2.0 Lite)

Optimized specifically for aging small-battery phones like the Pixel 3 (~2,000–2,900 mAh):
- **Zero Camera / ML overhead:** No CameraX, ML Kit, or MediaPipe services — zero camera contention with Google Camera / WhatsApp / QR apps and a tiny APK footprint.
- **Adaptive Gyroscope Rate (60 Hz Active / ~12.5 Hz Idle):** Runs at buttery-smooth 60 Hz (`16,666 µs`) while moving to match the Pixel 3's 60 Hz OLED 1:1, then automatically downshifts to ~12.5 Hz (`80,000 µs`) with zero redraws after 3 seconds of stillness.
- **Hardware-Accelerated Overlay:** GPU-rendered cursor overlay (no full-screen software bitmap rasterization) for smooth 60 FPS with minimal CPU usage.
- **Auto-Hide Idle Cursor:** Automatically hides the cursor after 12 seconds of stillness (e.g., while reading or watching videos) and wakes instantly on tilt or button press.
- **Minimal Accessibility Wakeups:** Listens only to `typeWindowStateChanged` (dropped `typeWindowContentChanged`), eliminating >95% of background IPC wakeups during scrolling/playback.
- **Instant Full Sleep (`VOL NORMAL`):** Unregisters the gyroscope completely (`0%` sensor drain) and stops when the screen turns off.

---

## Key Features

1. **Gyroscope Air-Mouse Mode**
   - Smooth virtual cursor controlled by tilting/rotating the phone with deadzone filtering, exponential smoothing, and a `1.35x` vertical gain boost for effortless top-navbar reach.
   - **Smart 2-Step `Vol+` 2x (Center ↔ Top Navbar):** Double-click `Vol+` once to recenter the cursor; double-click `Vol+` again from center to jump straight to the top navbar (`y = 4.5%`, `↓` indicator ready).
   - **Edge-Swipe & Top Edge-Pull:**
     - Left/Right outermost 7% edge (`←` / `→`) + `Vol-` 1x → **Swipe Left / Swipe Right**.
     - Top 7% edge (`↓`) + `Vol-` 1x → **Open Notifications** (click `Vol-` again or `Vol-` 2x → **Quick Settings**).
2. **Instant Camera Shutter**
   - Inside camera apps (`Google Camera`, `Open Camera`), **`Vol-` 1x** triggers the **Shutter / Record** button directly, or press **`Vol+` 3x** to switch to `VOL NORMAL` for native hardware shutter buttons.
3. **Voice Commands (`SpeechRecognizer`, Indonesian `id-ID` + English aliases)**
   - Runs **on-demand** when holding `Vol+` (zero idle mic drain). Open apps, type directly into active chat/input fields (`ACTION_SET_TEXT`), click buttons by visible text (`AccessibilityNodeInfo`), scroll, navigate, and snap photos.
4. **Auto-Scroll (Reading & Reels/TikTok/Shorts Modes)**
   - Smooth reading scroll or timed video swipes with configurable interval.
5. **Minimalist Status-Bar Micro-HUD**
   - Ultra-compact, semi-transparent status badge (`~17dp` tall) tucked inside the empty center of Pixel 3's top status bar so it never blocks top-left (`←`/`☰`) or top-right (`🔍`/`⋮`) navbar buttons.

---

## Volume Button Controls

| Button Action | Behavior |
|---|---|
| **`Vol+` (1x click)** | **Tap / Click** at the current cursor position |
| **`Vol+` (2x quick clicks)** | **Smart Recenter / Top Navbar Jump** — 1st double-click recenters cursor; 2nd double-click (from center) jumps directly to the top navbar (`↓`) |
| **`Vol+` (3x quick clicks)** | **Toggle `GYRO` ↔ `VOL NORMAL` (Sleep)** — disables gyro for 0% sensor drain & restores normal volume buttons; press `Vol+` 3x quickly again to wake AirControl |
| **`Vol+` (hold ~0.6s)** | **Start / Stop Voice Command** listening |
| **`Vol-` (1x click)** | **Scroll Down** *(top 7% edge `↓` = **Notifications** / 2nd click = **Quick Settings**; left/right 7% edge `←`/`→` = **Swipe Left/Right**; inside Camera apps = **Shutter / Record**; while Auto-Scroll is active = **Stop Auto-Scroll**)* |
| **`Vol-` (2x quick clicks)** | **Scroll Up** *(at top 7% edge `↓` = **Quick Settings**)* |
| **`Vol-` (3x quick clicks)** | **Home** |
| **`Vol-` (hold ~0.6s)** | **Back** |

---

## Voice Commands

Hold **`Vol+`** until the phone briefly vibrates, then speak a command *(default recognizer locale is `id-ID`; common English aliases are also supported)*:

| Category | Spoken Keywords | Action |
|---|---|---|
| **Click & Long Press** | `"klik"`, `"tekan"`, `"tap"`, `"pilih"` | Tap at the current cursor position |
| | `"tahan"`, `"long press"` | Long press at the current cursor position |
| | `"klik [label]"` / `"tap [label]"` *(e.g. `"klik kirim"`, `"klik cari"`)* | Find matching UI node by text/description and click it |
| **Type & Send** | `"ketik [message]"`, `"tulis [message]"` | Insert spoken text into the active/focused text field |
| | `"kirim"`, `"send"` | Click the Send button (or tap at cursor) |
| **Launch Apps** | `"buka [app]"` / `"open [app]"` *(e.g. `"buka wa"`, `"buka youtube"`, `"buka chrome"`)* | Fuzzy-match and launch any installed app (supports `wa`, `ig`, `yt`, `fb`, `playstore`, `pengaturan`, `galeri`) |
| **Scroll & Swipe** | `"bawah"`, `"atas"`, `"kiri"`, `"kanan"`, `"lanjut"`, `"next"` | Scroll or swipe in the requested direction |
| **Auto-Scroll** | `"auto scroll"` / `"auto baca"`, `"tiktok"` / `"reels"` / `"shorts"`, `"berhenti"` / `"stop"` | Start Reading/Video Auto-Scroll or stop it |
| **Camera** | `"foto"`, `"jepret"`, `"potret"`, `"rekam"`, `"shutter"` | Trigger the camera shutter / record button |
| **System Navigation** | `"kembali"` / `"back"`, `"beranda"` / `"home"`, `"aplikasi"` / `"recent"`, `"notifikasi"`, `"pengaturan cepat"` / `"quick settings"`, `"kunci layar"` | Trigger Android global system actions |
| **Mode & Cursor** | `"mode gyro"`, `"mode normal"` / `"diam"`, `"tengah"` / `"reset"`, `"navbar"` | Switch mode, recenter cursor, or jump to top navbar |

---

## Project Structure

```text
app/src/main/
├── java/com/herjati/aircontrol/
│   ├── AirControlAccessibilityService.kt   # Core AccessibilityService, volume key handler, gestures, voice parser, idle sleep
│   ├── AirControlBridge.kt                 # Lightweight service-to-UI bridge
│   ├── AutoScrollController.kt             # Reading & Reels/TikTok auto-scroll engine
│   ├── ControlConfig.kt                    # SharedPreferences-backed settings & sensitivity config
│   ├── CursorOverlayView.kt                # Floating cursor, edge indicators, and status-bar micro-HUD
│   ├── GyroController.kt                   # Adaptive Gyroscope air-mouse controller (60 Hz active / 12.5 Hz idle)
│   ├── MainActivity.kt                     # Control dashboard & sensitivity sliders
│   └── VoiceCommandController.kt           # On-demand Android SpeechRecognizer wrapper
└── res/
    ├── layout/activity_main.xml
    └── xml/accessibility_service_config.xml
```

---

## Build & Zero-Touch ADB Installation

### Prerequisites
- JDK 17 or 21 (e.g., Android Studio JetBrains Runtime)
- Android SDK (`compileSdk 35`, `minSdk 28`, `targetSdk 34`)
- Gradle 8.10.2+
- USB Debugging enabled on the target Android device

### 1. Build the Debug APK
```bash
gradle assembleDebug
```
The compiled APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.

### 2. Install & Enable Automatically via ADB (No Touch Needed)
On Windows, run `INSTALL_DAN_AKTIFKAN_PIXEL3.bat`, or execute the ADB commands manually:

```bash
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.herjati.aircontrol android.permission.RECORD_AUDIO
adb shell settings put secure enabled_accessibility_services com.herjati.aircontrol/com.herjati.aircontrol.AirControlAccessibilityService
adb shell settings put secure accessibility_enabled 1
adb shell am start -n com.herjati.aircontrol/.MainActivity
```

### 3. Remote Testing via ADB Broadcast (Optional)
```bash
adb shell am broadcast -a com.herjati.aircontrol.ACTION_CMD --es cmd "buka wa"
adb shell am broadcast -a com.herjati.aircontrol.ACTION_CMD --es cmd "mode normal"
```

---

## Tech Stack
- **Kotlin** & **Android AccessibilityService API**
- **Android SensorManager** (`TYPE_GYROSCOPE` with `SENSOR_DELAY_UI`)
- **Android `SpeechRecognizer`** (on-demand)
