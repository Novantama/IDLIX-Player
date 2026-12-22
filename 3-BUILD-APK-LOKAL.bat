@echo off
chcp 65001 >nul
cls
title IDLIX Player - Kompilasi APK Lokal
color 0A

echo ======================================================================
echo             IDLIX PLAYER - KOMPILASI APK LOKAL (GRADLE)
echo ======================================================================
echo.
echo Sedang menyiapkan environment Java 21 dan Android SDK...
set "JAVA_HOME=C:\Program Files\Microsoft\jdk-21.0.13.102-hotspot"
set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"

echo.
echo Memulai kompilasi APK Release (R8) Mobile dan Android TV...
call "%~dp0gradlew.bat" assembleRelease

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Kompilasi gagal! Periksa pesan error di atas.
    pause
    exit /b %ERRORLEVEL%
)

echo.
echo Menyalin file APK ke folder APK_Installers...
if not exist "%~dp0APK_Installers\Mobile_HP" mkdir "%~dp0APK_Installers\Mobile_HP"
if not exist "%~dp0APK_Installers\Android_TV" mkdir "%~dp0APK_Installers\Android_TV"
for /f "usebackq delims=" %%V in (`powershell -NoProfile -Command "[regex]::Match((Get-Content '%~dp0app-mobile\build.gradle.kts' -Raw), 'versionName\s*=\s*\"([^\"]+)\"').Groups[1].Value"`) do set "MOBILE_VER=%%V"
for /f "usebackq delims=" %%V in (`powershell -NoProfile -Command "[regex]::Match((Get-Content '%~dp0app-tv\build.gradle.kts' -Raw), 'versionName\s*=\s*\"([^\"]+)\"').Groups[1].Value"`) do set "TV_VER=%%V"
if "%MOBILE_VER%"=="" set "MOBILE_VER=1.0.18"
if "%TV_VER%"=="" set "TV_VER=1.0.18"
copy /Y "%~dp0app-mobile\build\outputs\apk\release\app-mobile-release.apk" "%~dp0APK_Installers\Mobile_HP\Idlix-Mobile-v%MOBILE_VER%.apk" >nul
copy /Y "%~dp0app-tv\build\outputs\apk\release\app-tv-release.apk" "%~dp0APK_Installers\Android_TV\Idlix-TV-v%TV_VER%.apk" >nul

echo.
echo ======================================================================
echo [BERHASIL] Kompilasi selesai 100%% di laptop ini!
echo.
echo APK Mobile: APK_Installers\Mobile_HP\Idlix-Mobile-v%MOBILE_VER%.apk
echo APK TV    : APK_Installers\Android_TV\Idlix-TV-v%TV_VER%.apk
echo ======================================================================
echo.
pause
