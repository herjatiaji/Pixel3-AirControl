@echo off
title Install & Aktifkan Pixel3 AirControl + Cek Voice Access
color 0b

set ADB=C:\Users\HERJATI AJI\AppData\Local\Microsoft\WinGet\Packages\Genymobile.scrcpy_Microsoft.Winget.Source_8wekyb3d8bbwe\scrcpy-win64-v4.0\adb.exe
set APK=%~dp0app\build\outputs\apk\debug\app-debug.apk
set PKG=com.herjati.aircontrol
set SVC=com.herjati.aircontrol/com.herjati.aircontrol.AirControlAccessibilityService

echo ================================================================
echo         INSTALL ^& AKTIFKAN PIXEL3 AIRCONTROL VIA ADB
echo ================================================================
echo.

"%ADB%" start-server
"%ADB%" devices -l
echo.

if not exist "%APK%" (
    echo [ERROR] APK belum ditemukan di: %APK%
    pause
    exit /b 1
)

echo [1/4] Menginstall Pixel3 AirControl APK...
"%ADB%" -s 89PX0CPRV install -r -g "%APK%"
if errorlevel 1 (
    echo [ERROR] Gagal install! Pastikan Pixel 3 tercolok ^& USB Debugging aktif.
    pause
    exit /b 1
)

echo [2/4] Memberikan izin Kamera dan Mikrofon otomatis...
"%ADB%" -s 89PX0CPRV shell pm grant %PKG% android.permission.CAMERA
"%ADB%" -s 89PX0CPRV shell pm grant %PKG% android.permission.RECORD_AUDIO

echo [3/4] Mengaktifkan Accessibility Service secara otomatis...
for /f "delims=" %%i in ('"%ADB%" -s 89PX0CPRV shell settings get secure enabled_accessibility_services') do set CUR=%%i
if "%CUR%"=="null" set CUR=
echo %CUR% | findstr /C:"%SVC%" >nul
if errorlevel 1 (
    if "%CUR%"=="" (
        "%ADB%" -s 89PX0CPRV shell settings put secure enabled_accessibility_services "%SVC%"
    ) else (
        "%ADB%" -s 89PX0CPRV shell settings put secure enabled_accessibility_services "%CUR%:%SVC%"
    )
)
"%ADB%" -s 89PX0CPRV shell settings put secure accessibility_enabled 1

echo [4/4] Membuka dashboard Pixel3 AirControl di HP...
"%ADB%" -s 89PX0CPRV shell am start -n %PKG%/.MainActivity

echo.
echo [BONUS] Mengecek Google Voice Access di Pixel 3...
"%ADB%" -s 89PX0CPRV shell pm list packages com.google.android.apps.accessibility.voiceaccess | findstr voiceaccess >nul
if errorlevel 1 (
    echo Google Voice Access belum terinstall. Kamu bisa klik tombol "Buka / Install Google Voice Access" di app.
) else (
    echo Google Voice Access SUDAH terinstall!
)

echo.
echo SELESAI! Kursor Gyro ^& Kontrol Tombol Volume sudah langsung aktif di Pixel 3.
pause
