# Pixel3 AirControl

Aplikasi Android berbasis **`AccessibilityService`** untuk mengoperasikan HP Android yang **layar sentuhnya (touchscreen) mati** tetapi layarnya masih hidup — tanpa memerlukan akses root.

Dikembangkan & diuji langsung pada **Google Pixel 3 (`blueline`, Android 12)**, dan kompatibel untuk Android 9+ (`minSdk 28`).

---

## Fitur Utama

1. **Mode Gyroscope (*Air-Mouse*)**
   - Menggeser kursor virtual secara halus dengan memiringkan/memutar HP menggunakan sensor `TYPE_GYROSCOPE` (dilengkapi *deadzone* & *exponential smoothing*).
   - **Edge-Swipe otomatis:** geser kursor ke 7% paling ujung tepi kiri/kanan layar (muncul indikator panah `←` / `→`) lalu tekan `Vol-` 1x untuk **Swipe Kiri / Kanan**.
2. **Mode Gesture Tangan (*Air-Swipe* — MediaPipe Hand Landmarker Offline)**
   - Menggunakan kamera depan + **MediaPipe Hand Landmarker** (`hand_landmarker.task`) dengan akselerasi TFLite XNNPACK 100% offline.
   - Lambaikan tangan ke **Kanan / Kiri / Atas / Bawah** untuk Swipe Kanan / Kiri / Scroll Bawah / Scroll Atas (dilengkapi cooldown anti-*bounce* 0,8 detik).
   - **Pinch** (jempol + telunjuk bertemu ~0,2 detik) untuk **Klik / Tap**.
3. **Mode Kamera Wajah (ML Kit Face Detection Offline)**
   - Gerak kepala (yaw & pitch) mengarahkan kursor; **senyum lebar** atau **kedip lama (~0,5 detik)** untuk klik.
4. **Voice Command Bahasa Indonesia (`SpeechRecognizer` `id-ID`)**
   - Membuka aplikasi, mengetik langsung ke kolom input/chat (`ACTION_SET_TEXT`), mengetuk tombol berdasarkan teks di layar (`AccessibilityNodeInfo`), scroll, navigasi sistem, hingga jepret kamera.
5. **Auto-Scroll (Mode Baca & Reels/TikTok/Shorts)**
   - Scroll otomatis untuk membaca artikel/feed atau swipe video tiap interval detik tertentu (bisa diatur di dashboard).
6. **Auto-Yield & Auto-Resume Kamera + Instant Shutter**
   - Saat aplikasi kamera dibuka (`Google Camera`, `Open Camera`, kamera WA, QRIS, video call), layanan kamera latar belakang otomatis *pause* & menyerahkan akses kamera sepenuhnya ke aplikasi kamera (pindah sementara ke Gyro), lalu otomatis aktif kembali setelah keluar kamera.
   - Di dalam aplikasi kamera, `Vol-` 1x otomatis menekan tombol **Shutter**, dan `Vol+` 3x langsung toggle **`GYRO` ↔ `VOLUME NORMAL`** tanpa terjebak konflik kamera.
7. **Micro-HUD Minimalis**
   - Lencana status mungil semi-transparan (`~19dp`) di pojok kanan atas yang tidak menghalangi header aplikasi, plus notifikasi aksi singkat 1,5 detik.

---

## Kontrol Tombol Volume

| Kombinasi Tombol | Aksi |
|---|---|
| **`Vol+` (1x klik)** | **Klik / Tap** di posisi kursor |
| **`Vol+` (2x klik cepat)** | **Reset Kursor ke Tengah** *(+ kalibrasi ulang wajah di Mode Kamera)* |
| **`Vol+` (3x klik cepat)** | **Ganti Mode** (`GYRO` → `GESTURE TANGAN` → `KAMERA WAJAH` → `VOLUME NORMAL`). Di dalam aplikasi Kamera langsung toggle `GYRO` ↔ `VOLUME NORMAL`. Di mode `VOLUME NORMAL`, tekan `Vol+` 3x cepat lagi untuk membangunkan kursor |
| **`Vol+` (tahan ~0,6 dtk)** | **Mulai / Matikan Voice Command** (Bahasa Indonesia) |
| **`Vol-` (1x klik)** | **Scroll Bawah** *(tepi kiri/kanan 7% = **Swipe Kiri/Kanan**; di aplikasi Kamera = **Jepret Shutter**; saat Auto-Scroll aktif = **Stop**)* |
| **`Vol-` (2x klik cepat)** | **Scroll Atas** |
| **`Vol-` (3x klik cepat)** | **Beranda (Home)** |
| **`Vol-` (tahan ~0,6 dtk)** | **Kembali (Back)** |

---

## Daftar Perintah Suara (Bahasa Indonesia)

Tahan **`Vol+`** hingga HP bergetar singkat, lalu ucapkan:

| Kategori | Contoh Perintah | Aksi |
|---|---|---|
| **Klik & Tahan** | `"klik"`, `"tekan"`, `"tap"`, `"pilih"` | Klik di posisi kursor |
| | `"tahan"`, `"long press"` | Tekan lama (*long press*) di posisi kursor |
| | `"klik [teks tombol]"` *(mis. `"klik kirim"`, `"klik cari"`)* | Cari elemen di layar berdasarkan teks & klik |
| **Ketik & Kirim** | `"ketik [kalimat]"`, `"tulis [kalimat]"` | Masukkan teks ke kolom input aktif |
| | `"kirim"`, `"send"` | Tekan tombol Kirim / Send |
| **Buka Aplikasi** | `"buka wa"`, `"buka youtube"`, `"buka tiktok"`, `"buka chrome"`, `"buka pengaturan"` | Cari & buka aplikasi terinstall (mendukung alias `wa`, `ig`, `yt`, `fb`, `playstore`, `galeri`, dll.) |
| **Scroll & Swipe** | `"bawah"`, `"atas"`, `"kiri"`, `"kanan"`, `"lanjut"` | Scroll / swipe layar |
| **Auto-Scroll** | `"auto scroll"` / `"auto baca"`, `"tiktok"` / `"reels"`, `"berhenti"` | Mulai/hentikan Auto-Scroll |
| **Kamera** | `"foto"`, `"jepret"`, `"potret"`, `"rekam"` | Tekan tombol shutter / rekam kamera |
| **Navigasi** | `"kembali"`, `"beranda"`, `"aplikasi"`, `"notifikasi"`, `"kunci layar"` | Aksi navigasi sistem |
| **Mode & Kursor** | `"mode gyro"`, `"mode tangan"`, `"mode kamera"`, `"mode normal"`, `"tengah"` | Ganti mode atau reset kursor ke tengah |

---

## Struktur Proyek

```text
app/src/main/
├── assets/
│   └── hand_landmarker.task                # Model MediaPipe Hand Landmarker (offline)
├── java/com/herjati/aircontrol/
│   ├── AirControlAccessibilityService.kt   # Inti layanan Accessibility, volume key interceptor, gesture, voice parser, auto-yield kamera
│   ├── AirControlBridge.kt                 # Bridge komunikasi antara Service & UI
│   ├── AutoScrollController.kt             # Engine Auto-Scroll (mode Baca & Reels/TikTok)
│   ├── CameraHeadService.kt                # Foreground service Kamera Wajah (CameraX + ML Kit Face Detection)
│   ├── ControlConfig.kt                    # Penyimpanan preferensi mode & sensitivitas
│   ├── CursorOverlayView.kt                # Kursor overlay, Edge-Swipe indicator, & micro-HUD
│   ├── GyroController.kt                   # Engine air-mouse berbasis sensor Gyroscope
│   ├── HandGestureService.kt               # Foreground service Gesture Tangan (CameraX + MediaPipe Hand Landmarker)
│   ├── MainActivity.kt                     # Dashboard kontrol & pengaturan sensitivitas
│   └── VoiceCommandController.kt           # Engine SpeechRecognizer Bahasa Indonesia
└── res/
    ├── layout/activity_main.xml
    └── xml/accessibility_service_config.xml
```

---

## Cara Build & Install (Tanpa Menyentuh Layar HP)

### Prasyarat
- JDK 17 / 21 (mis. JetBrains Runtime bawaan Android Studio)
- Android SDK (`compileSdk 35`, `minSdk 28`, `targetSdk 34`)
- Gradle 8.10.2+
- USB Debugging aktif di HP Android

### 1. Build APK
```bash
gradle assembleDebug
```
APK hasil build akan berada di `app/build/outputs/apk/debug/app-debug.apk`.

### 2. Install & Aktifkan Otomatis via ADB
Di Windows, cukup jalankan `INSTALL_DAN_AKTIFKAN_PIXEL3.bat`, atau jalankan manual lewat ADB:

```bash
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.herjati.aircontrol android.permission.CAMERA
adb shell pm grant com.herjati.aircontrol android.permission.RECORD_AUDIO
adb shell settings put secure enabled_accessibility_services com.herjati.aircontrol/com.herjati.aircontrol.AirControlAccessibilityService
adb shell settings put secure accessibility_enabled 1
adb shell am start -n com.herjati.aircontrol/.MainActivity
```

### 3. Kontrol / Tes via Broadcast ADB (Opsional)
```bash
adb shell am broadcast -a com.herjati.aircontrol.ACTION_CMD --es cmd "mode tangan"
adb shell am broadcast -a com.herjati.aircontrol.ACTION_CMD --es cmd "buka wa"
```

---

## Tech Stack
- **Kotlin** & **Android AccessibilityService API**
- **CameraX** (`camera-core`, `camera-camera2`, `camera-lifecycle`)
- **Google ML Kit Face Detection** (offline)
- **Google MediaPipe Hand Landmarker** (`tasks-vision`, TFLite XNNPACK offline)
- **Android `SpeechRecognizer`** (`id-ID`)
