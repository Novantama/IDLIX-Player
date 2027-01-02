# IDLIX-Player Native iOS & iPadOS (`app-ios`)

Aplikasi native SwiftUI + AVPlayer untuk iPhone & iPad (iOS 16.0+) dengan fitur setara `IDLIX-Player v2.0.4`.

## Fitur Utama

- **Hybrid Mode**:
  - **Direct Mode (default)**: terhubung langsung ke `https://z4.idlixku.com` tanpa server backend, lengkap dengan `UpstreamResolver` (auto-failover mirror & deteksi halaman blokir ISP) dan fallback verifikasi **Cloudflare Turnstile** via `WKWebView`.
  - **Backend API Mode**: arahkan ke server Backend API lokal (`http://192.168.1.x:5376`) atau VPS/Worker Anda, lengkap dengan pemindai LAN `:5376` dan proxy HLS/subtitle.
- **Beranda v2.0.4**: Hero Carousel, Lanjutkan Menonton (sinkronisasi online), Daftar Saya (sinkronisasi online), Rekomendasi Untukmu, Top 10 Film Hari Ini (#1–#10), Top 10 Serial TV Hari Ini (#1–#10), dan baris kurasi resmi `/api/homepage?view=web-v1`.
- **Katalog & Pencarian**: Film & Serial TV dengan filter genre, sort, pagination infinite-scroll, serta pencarian real-time (debounced) & riwayat pencarian.
- **Detail Konten**: Metadata lengkap, cast/pemeran, pemilihan season & episode, tombol Bookmark (sinkronisasi Daftar Saya), dan prompt Episode Berikutnya.
- **Native AVPlayer**: Picture-in-Picture (PiP), AirPlay (`AVRoutePickerView`), kecepatan putar `0.25x–5x`, HLS token query-preserving `AVAssetResourceLoaderDelegate`, Auto-Refresh Claim anti-putus, subtitle overlay kustom, dan **SubDL BYOK** (dengan ekstraksi ZIP bawaan `Compression` framework).
- **Akun & Multi-Profil**: Login (termasuk handling batas perangkat), manajemen sesi perangkat aktif, multi-profil tontonan dengan proteksi PIN, dan notifikasi rilis baru.
- **Layout Adaptif**: `TabView` 5 tab untuk iPhone, `NavigationSplitView` sidebar untuk iPad.

## Build Unsigned `.ipa` via GitHub Actions

Workflow `.github/workflows/build-ios.yml` berjalan otomatis di `macos-latest` ketika ada perubahan di `app-ios/**` pada branch `main` (atau lewat tombol **Run workflow** manual).

Artifact yang dihasilkan:
- `Idlix-iOS-v2.0.4-unsigned.ipa`

## Sideload ke iPhone / iPad

Karena artifact `.ipa` bersifat **unsigned**, Anda dapat memasangnya menggunakan:
- **AltStore** / **SideStore** (dengan Apple ID gratis, refresh tiap 7 hari)
- **Sideloadly** (macOS / Windows)
- **TrollStore** (pada versi iOS yang mendukung)

## Build Lokal di macOS

```bash
brew install xcodegen
cd app-ios
xcodegen generate
open IdlixIOS.xcodeproj
```
