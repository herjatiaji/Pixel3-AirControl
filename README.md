# Pixel3 AirControl

An Android **`AccessibilityService`** application designed to operate an Android smartphone with a **dead touchscreen** (display still working) completely hands-free or via hardware buttons — **no root required**.

Built and tested on **Google Pixel 3 (`blueline`, Android 12)**, compatible with Android 9+ (`minSdk 28`).

---

## Key Features

1. **Gyroscope Air-Mouse Mode**
   - Smooth virtual cursor controlled by tilting/rotating the phone using `Sensor.TYPE_GYROSCOPE` with deadzone filtering, exponential smoothing, and boosted vertical (`Y`) gain so the top app navbar is effortless to reach.
   - **Smart Top-Navbar Jump (`Vol+` 2x):** Double-click `Vol+` once to recenter the cursor; double-click `Vol+` again from center to jump directly to the top navbar (`y = 4.5%`) — making top Back/Search/Menu buttons and Notifications reachable without tilting your wrist uncomfortably.
   - **Edge-Swipe & Top Edge-Pull:** Move the cursor to the outermost 7% left/right edge (`←` / `→`) and click `Vol-` 1x to swipe left/right — or move/jump to the top 7% edge (`↓`) and click `Vol-` 1x for **Notifications** (click again / 2x for **Quick Settings**).
2. **Hand Air-Gesture Mode (Offline MediaPipe Hand Landmarker)**
   - Uses the front camera with **MediaPipe Hand Landmarker** (`hand_landmarker.task`) accelerated by TFLite XNNPACK, running 100% offline.
   - Wave your hand **Right / Left / Up / Down** to swipe right, swipe left, scroll down (next video), or scroll up (previous video), with an automatic 0.8s anti-bounce cooldown.
   - **Pinch** (thumb + index finger held ~0.2s) to tap/click at the cursor position.
3. **Face / Head Camera Mode (Offline ML Kit Face Detection)**
   - Head yaw & pitch steer the floating cursor; **big smile** or **long blink (~0.5s)** triggers a tap.
4. **Voice Commands (`SpeechRecognizer`, Indonesian `id-ID` + English aliases)**
   - Open installed apps, type directly into active input/chat fields (`ACTION_SET_TEXT`), click on-screen UI elements by text (`AccessibilityNodeInfo`), scroll, navigate system actions, and trigger camera shutter.
5. **Auto-Scroll (Reading & Reels/TikTok/Shorts Modes)**
   - Automatic scrolling for reading articles/feeds or interval swiping for short-form videos, with configurable speed in the dashboard.
6. **Automatic Camera Auto-Yield, Auto-Resume & Instant Shutter**
   - Automatically pauses background hand/face tracking and releases camera access whenever a camera, QR scanner, or video-call app (`Google Camera`, `Open Camera`, WhatsApp Camera/Call, etc.) is opened, switching temporarily to Gyro mode — and automatically resumes once you exit the camera app.
   - Inside camera apps, **`Vol-` (1x click)** triggers the **Shutter / Record** button directly, and **`Vol+` (3x quick clicks)** toggles cleanly between **`GYRO` ↔ `VOLUME NORMAL`** without camera contention.
7. **Minimalist Status-Bar Micro-HUD**
   - Ultra-compact, semi-transparent status badge (`~17dp` tall) tucked inside the empty center of Pixel 3's top status bar so it never blocks top-left (`←`/`☰`) or top-right (`🔍`/`⋮`) app navbar buttons, briefly expanding for 1.5s on actions/voice feedback.

---

## Volume Button Controls

| Button Action | Behavior |
|---|---|
| **`Vol+` (1x click)** | **Tap / Click** at the current cursor position |
| **`Vol+` (2x quick clicks)** | **Smart Recenter / Jump to Top Navbar** — 1st double-click recenters cursor; 2nd double-click (from center) jumps directly to the top navbar (`↓` ready for Notifications/Quick Settings & top buttons) |
| **`Vol+` (3x quick clicks)** | **Cycle Control Mode** (`GYRO` → `HAND GESTURE` → `FACE CAMERA` → `VOLUME NORMAL`). Inside camera apps, toggles directly between `GYRO` ↔ `VOLUME NORMAL`. While in `VOLUME NORMAL`, press `Vol+` 3x quickly again to re-enable AirControl |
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
| **Launch Apps** | `"buka [app]"` / `"open [app]"` *(e.g. `"buka wa"`, `"buka youtube"`, `"buka chrome"`)* | Fuzzy-match and launch any installed app (supports shortcuts like `wa`, `ig`, `yt`, `fb`, `playstore`, `pengaturan`, `galeri`) |
| **Scroll & Swipe** | `"bawah"`, `"atas"`, `"kiri"`, `"kanan"`, `"lanjut"`, `"next"` | Scroll or swipe in the requested direction |
| **Auto-Scroll** | `"auto scroll"` / `"auto baca"`, `"tiktok"` / `"reels"` / `"shorts"`, `"berhenti"` / `"stop"` | Start Reading/Video Auto-Scroll or stop it |
| **Camera** | `"foto"`, `"jepret"`, `"potret"`, `"rekam"`, `"shutter"` | Trigger the camera shutter / record button |
| **System Navigation** | `"kembali"` / `"back"`, `"beranda"` / `"home"`, `"aplikasi"` / `"recent"`, `"notifikasi"`, `"pengaturan cepat"` / `"quick settings"`, `"kunci layar"` | Trigger Android global system actions |
| **Mode & Cursor** | `"mode gyro"`, `"mode tangan"`, `"mode kamera"`, `"mode normal"`, `"tengah"` / `"reset"` | Switch control mode or recenter cursor |

---

## Project Structure

```text
app/src/main/
├── assets/
│   └── hand_landmarker.task                # Offline MediaPipe Hand Landmarker model
├── java/com/herjati/aircontrol/
│   ├── AirControlAccessibilityService.kt   # Core AccessibilityService, volume key handler, gesture dispatcher, voice parser, camera auto-yield
│   ├── AirControlBridge.kt                 # Lightweight service-to-UI bridge
│   ├── AutoScrollController.kt             # Reading & Reels/TikTok auto-scroll engine
│   ├── CameraHeadService.kt                # Front-camera head/face gesture foreground service (CameraX + ML Kit)
│   ├── ControlConfig.kt                    # SharedPreferences-backed settings & sensitivity config
│   ├── CursorOverlayView.kt                # Floating cursor, edge-swipe indicator, and minimalist micro-HUD
│   ├── GyroController.kt                   # Gyroscope air-mouse controller
│   ├── HandGestureService.kt               # Front-camera 4-way hand swipe & pinch foreground service (CameraX + MediaPipe)
│   ├── MainActivity.kt                     # Control dashboard & sensitivity sliders
│   └── VoiceCommandController.kt           # Android SpeechRecognizer wrapper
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
adb shell pm grant com.herjati.aircontrol android.permission.CAMERA
adb shell pm grant com.herjati.aircontrol android.permission.RECORD_AUDIO
adb shell settings put secure enabled_accessibility_services com.herjati.aircontrol/com.herjati.aircontrol.AirControlAccessibilityService
adb shell settings put secure accessibility_enabled 1
adb shell am start -n com.herjati.aircontrol/.MainActivity
```

### 3. Remote Testing via ADB Broadcast (Optional)
```bash
adb shell am broadcast -a com.herjati.aircontrol.ACTION_CMD --es cmd "mode tangan"
adb shell am broadcast -a com.herjati.aircontrol.ACTION_CMD --es cmd "buka wa"
```

---

## Tech Stack
- **Kotlin** & **Android AccessibilityService API**
- **CameraX** (`camera-core`, `camera-camera2`, `camera-lifecycle`)
- **Google ML Kit Face Detection** (on-device offline)
- **Google MediaPipe Hand Landmarker** (`tasks-vision`, TFLite XNNPACK offline)
- **Android `SpeechRecognizer`**
