<div align="center">

<img src="app-tv/src/main/res/drawable/idlix_logo.png" alt="IDLIX Player Logo" width="132" />

<br />

<sub>ANDROID TV &nbsp;•&nbsp; ANDROID MOBILE &nbsp;•&nbsp; iPHONE & iPAD (iOS) &nbsp;•&nbsp; WEB PLAYER &nbsp;•&nbsp; SELF-HOSTED GATEWAY</sub>

# IDLIX Player

### Nonton film & serial di TV, HP, iPhone/iPad, dan laptop — tanpa popup iklan, tanpa kursor remote, dan jalan meski offline.

Tiga aplikasi native (**Leanback D-Pad** untuk Android TV, **Material 3** untuk Android Mobile, dan **SwiftUI + AVPlayer** untuk iPhone & iPad) yang langsung **Plug & Play** tanpa server — plus opsi **Fastify Media Gateway & Web Player / PWA** self-hosted bagi yang ingin kontrol penuh di jaringan lokal atau VPS.

<br />

<p>
  <a href="https://github.com/Novantama/IDLIX-Player/releases/latest"><img src="https://img.shields.io/badge/Release-v2.0.4-e50914?style=for-the-badge&logo=github" alt="Latest Release v2.0.4" /></a>
  <a href="https://github.com/Novantama/IDLIX-Player/releases"><img src="https://img.shields.io/badge/Platform-TV%20%7C%20Android%20%7C%20iOS%20%7C%20Web-00c853?style=for-the-badge" alt="Platforms" /></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.0%20%2B%20Compose-7F52FF?style=for-the-badge&logo=kotlin" alt="Kotlin Compose" /></a>
  <a href="app-ios/"><img src="https://img.shields.io/badge/SwiftUI-iOS%2016%2B%20%2F%20iPadOS-0A84FF?style=for-the-badge&logo=swift" alt="SwiftUI iOS" /></a>
  <a href="https://fastify.dev"><img src="https://img.shields.io/badge/Gateway-Fastify%20TS-ff6d00?style=for-the-badge&logo=fastify" alt="Fastify Backend" /></a>
  <a href="docker-compose.yml"><img src="https://img.shields.io/badge/Docker-Ready-2496ED?style=for-the-badge&logo=docker" alt="Docker Ready" /></a>
  <a href="https://github.com/Novantama/IDLIX-Player/actions"><img src="https://img.shields.io/badge/CI-GitHub%20Actions-2088FF?style=for-the-badge&logo=githubactions" alt="CI Build" /></a>
</p>

<br />

<p>
  <a href="https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-TV-v2.0.4.apk"><img src="https://img.shields.io/badge/⬇_Unduh_APK_TV-v2.0.4_(4,1_MB)-e50914?style=for-the-badge" alt="Unduh APK Android TV" /></a>
  &nbsp;
  <a href="https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-Mobile-v2.0.4.apk"><img src="https://img.shields.io/badge/⬇_Unduh_APK_Mobile-v2.0.4_(4,4_MB)-1f6feb?style=for-the-badge" alt="Unduh APK Android Mobile" /></a>
  &nbsp;
  <a href="https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-iOS-v2.0.4-unsigned.ipa"><img src="https://img.shields.io/badge/⬇_Unduh_IPA_iOS%2FiPadOS-v2.0.4_(1,4_MB)-111827?style=for-the-badge&logo=apple" alt="Unduh IPA iOS/iPadOS" /></a>
</p>

<p>
  <a href="https://github.com/Novantama/IDLIX-Player/releases"><strong>Semua Rilis</strong></a> &nbsp;•&nbsp;
  <a href="#mulai-cepat-3-langkah"><strong>Mulai Cepat</strong></a> &nbsp;•&nbsp;
  <a href="docs/PANDUAN_INSTALASI_TV.md"><strong>Panduan TV</strong></a> &nbsp;•&nbsp;
  <a href="docs/PANDUAN_LINUX.md"><strong>Panduan Linux / VPS</strong></a>
</p>

</div>

<br />

<div align="center">

| 📺 Native 10-Foot TV UI | ✈️ Offline HLS Download | 🛡️ Anti-Blokir & Stabil | ⚡ 1-Klik Auto-Detect |
| :---: | :---: | :---: | :---: |
| D-Pad remote, TV Channels, **Watch Next**, & deep link langsung dari beranda | Simpan film & episode + subtitle lokal ke HP, tonton tanpa kuota | **DNS-over-HTTPS** (Google / Cloudflare / AdGuard) + Turnstile `:verify` terisolasi | Pindai subnet Wi-Fi (`:5376`) otomatis — tidak perlu hafal alamat IP |

</div>

---

## Kenapa Pindah dari Browser?

Menonton dari browser TV atau HP biasanya berujung pada tab iklan yang membuka sendiri, kursor remote yang terseret lambat, subtitle menghilang di tengah adegan, dan tontonan terputus begitu sinyal hilang. **IDLIX Player** mengganti alur rapuh itu dengan klien native yang memang dibuat untuk layarnya masing-masing.

| Masalah di Browser | Solusi di IDLIX Player |
| :--- | :--- |
| **Navigasi TV pakai kursor mouse** | **Leanback D-Pad** penuh + baris **Android TV Channels & Watch Next** di layar utama TV |
| **Video patah-patah / WebView berat** | **Media3 ExoPlayer** dengan hardware decoding (`MediaCodec`) & **Playback Speed 0.5x / 1x / 2x** |
| **Tidak bisa nonton di jalan / pesawat** | **Unduhan Offline HLS** di Mobile lewat foreground service (jeda/lanjut/hapus) + **Player Offline** |
| **Lanjut nonton serial harus cari manual** | **Continue Watching** Mobile otomatis membuka season & episode terakhir dan langsung memutar |
| **Subtitle hilang, kecil, atau keluar layar** | Auto-load `.vtt`, pencarian **SubDL BYOK** (key bawaan atau pribadi), editor posisi dengan **`.commit()`**, & dukungan WebVTT `LINE_TYPE_NUMBER` |
| **Batas perangkat login membingungkan** | **Halaman Akun & Sesi Perangkat** di TV/HP: cek tier VIP, cabut sesi tertentu, logout perangkat lain, & dialog konfirmasi batas perangkat |
| **Terkena blokir ISP / verifikasi keamanan** | **DoH** bawaan di klien & gateway + **Turnstile native** di proses `:verify` terisolasi agar aplikasi utama tidak crash |
| **Setup IP & update aplikasi ribet** | **1-Click Auto-Detect LAN** + **Auto-Update Hybrid** (jalur cepat Wi-Fi lokal + fallback GitHub Releases) |

---

## Unduh & Rilis Terbaru

Semua file installer resmi tersedia di [GitHub Releases](https://github.com/Novantama/IDLIX-Player/releases/latest):

| Platform | Versi | File Installer | Ukuran | Status |
| :--- | :---: | :--- | :---: | :---: |
| **Android TV / Google TV** | **v2.0.4** | [`Idlix-TV-v2.0.4.apk`](https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-TV-v2.0.4.apk) | 4,1 MB | ![Latest](https://img.shields.io/badge/Latest-v2.0.4-success) |
| **Android Mobile (HP / Tablet)** | **v2.0.4** | [`Idlix-Mobile-v2.0.4.apk`](https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-Mobile-v2.0.4.apk) | 4,4 MB | ![Latest](https://img.shields.io/badge/Latest-v2.0.4-success) |
| **iPhone / iPad (iOS 16+, unsigned)** | **v2.0.4** | [`Idlix-iOS-v2.0.4-unsigned.ipa`](https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-iOS-v2.0.4-unsigned.ipa) | 1,4 MB | ![Latest](https://img.shields.io/badge/Latest-v2.0.4-success) |
| **Backend API & Web Player** | **Active** | [`Backend API/`](Backend%20API/) | — | ![Ready](https://img.shields.io/badge/Service-Ready-blue) |

> **Sudah terpasang versi lama?** Buka **Pengaturan → Cek Update** langsung dari TV atau HP — manifest versi dan tautan unduhan dibaca otomatis dari [`releases.ini`](releases.ini).
>
> **Catatan Migrasi v2.0.0:** Mulai **v2.0.0**, seluruh APK dibangun dalam mode **Release (R8 minified)** sehingga ukuran menyusut ~81% (dari ~22 MB menjadi ~4 MB). Pengguna yang sebelumnya memakai APK lama berakhiran package `.debug` cukup melakukan *uninstall* satu kali sebelum memasang APK Release v2.0.0.

---

## Fitur Utama per Platform

### 📺 Android TV Client (`app-tv`)
- **Pengalaman 10-Foot Asli** — UI gelap Leanback ramah D-Pad tanpa WebView untuk browsing, sehingga pindah kategori, season, dan episode terasa ringan di TV box spesifikasi menengah.
- **TV Channels, Watch Next & Deep Links** — Film pilihan dan tontonan yang belum selesai langsung tampil di beranda Android TV / Google TV; tekan sekali untuk langsung lanjut memutar.
- **Player TV Bersih & Cepat** — Kontrol dipusatkan di baris bawah agar layar video lega, lengkap dengan `MediaCodec` hardware decoding, **Playback Speed 0.5x / 1x / 2x**, dan `Token Query Preserving` agar segmen HLS tidak putus.
- **Akun, Sesi Perangkat & Turnstile Aman** — Halaman **Akun** khusus ramah remote menampilkan status VIP/tier, daftar perangkat yang sedang login, tombol cabut sesi, serta verifikasi keamanan Turnstile di proses `:verify` terpisah.
- **Kustomisasi Subtitle Presisi** — Auto-load Bahasa Indonesia, pencarian manual **SubDL** (mode *Key Bawaan* atau *API Key Pribadi / BYOK*), serta editor posisi, warna, kotak latar, dan ukuran font yang langsung tersimpan ke disk (`.commit()`).

### 📱 Android Mobile Client (`app-mobile`)
- **Unduhan Offline HLS Sungguhan** — Unduh film atau episode beserta subtitle lokal dan poster melalui foreground service dengan notifikasi progres (**Jeda / Batal**). Kelola ruang penyimpanan di tab **Unduhan Offline** pada menu **Library** dan putar langsung lewat **Player Offline** tanpa internet maupun server backend.
- **Continue Watching Sekali Ketuk** — Mengetuk kartu riwayat tontonan serial otomatis memilih season dan episode terakhir lalu langsung memulai pemutaran.
- **Dual-Mode Player + Picture-in-Picture** — Mulai secara inline 16:9 di halaman detail, perbesar ke fullscreen landscape, atau lanjutkan dalam jendela **PiP** saat berpindah aplikasi.
- **Gesture Sentuh Praktis** — Double-tap kiri/kanan untuk mundur/maju 10 detik, geser vertikal kiri untuk kecerahan, dan kanan untuk volume.
- **Akun, Sesi & SubDL BYOK** — Halaman **Akun** menampilkan profil, tier/resolusi, dan kontrol sesi perangkat aktif; pengaturan SubDL memisahkan key bawaan dari API key pribadi Anda.

### 🍎 iPhone & iPad Client (`app-ios`)
- **Native SwiftUI + AVPlayer (iOS 16.0+, Tanpa Library Pihak Ketiga)** — Ringan (~1,4 MB), dengan layout adaptif: `TabView` 5 tab untuk iPhone dan `NavigationSplitView` sidebar untuk iPad.
- **Hybrid Mode (Direct & Backend API)** — Langsung terhubung ke `https://z4.idlixku.com` dengan failover mirror otomatis (`UpstreamResolver`) dan fallback verifikasi **Cloudflare Turnstile** via `WKWebView`, atau arahkan ke Backend API lokal/VPS (`:5376`).
- **Fitur Setara v2.0.4** — Hero Carousel, Continue Watching & Daftar Saya online, Rekomendasi Untukmu, Top 10 Film & Serial (`#1`–`#10`), baris kurasi, Multi-Profil + PIN, Notifikasi rilis baru, dan manajemen sesi perangkat aktif.
- **Pemutar Native Lengkap** — Picture-in-Picture (PiP), AirPlay (`AVRoutePickerView`), kecepatan `0.25x–5x`, HLS token query-preserving (`AVAssetResourceLoaderDelegate`), Auto-Refresh Claim, subtitle overlay kustom, dan **SubDL BYOK** (ekstraksi ZIP native via `Compression`).
- **Sideload Mudah** — Unduh [`Idlix-iOS-v2.0.4-unsigned.ipa`](https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-iOS-v2.0.4-unsigned.ipa) dan pasang lewat **AltStore**, **SideStore**, **Sideloadly**, atau **TrollStore**. Panduan lengkap di [`app-ios/README.md`](app-ios/README.md).

### 🖥️ Backend API Gateway & Web Player (`Backend API`)
- **Web Player / PWA Desktop & Mobile (`/player`)** — Buka `http://localhost:5376/player` (atau pasang sebagai **Progressive Web App** standalone di Windows, macOS, dan iOS) dengan fitur setara v2.0.4: Continue Watching & Daftar Saya online, **Rekomendasi Untukmu**, **Top 10 Trending (`#1`–`#10`)** & beranda kurasi, **Multi-Profil Tontonan** (termasuk PIN), **Notifikasi & badge belum dibaca**, **Auto-Refresh Stream Claim**, kontrol **Kecepatan 0.25x–5x**, drawer **Opsi Player** (Kualitas HLS, Track Audio, Lompat Waktu, Info Video), serta pengaturan **Custom Backend / Proxy URL (VPS / Cloudflare Worker)** (juga via query `?api=https://...`).
- **Live Dashboard (`/`)** — Pantau status sesi upstream, alamat IP jaringan lokal untuk klien TV/HP/iOS, tombol unduhan **TV APK**, **Mobile APK**, dan **iOS / iPadOS IPA** (`/api/update/ipa/ios`), pengaturan DoH/SubDL, serta tombol **Cek & Update 1-Klik** langsung dari GitHub.
- **Full Auth & Playback Proxy** — Mendukung proxy endpoint autentikasi penuh (`/api/auth/me`, `/refresh`, `/logout`, `/sessions`, `/sessions/revoke`, `/sessions/logout-others`), upstream terbaru `z4.idlixku.com`, dan penerusan token verifikasi Turnstile.
- **Siap Jalan di Mana Saja** — Windows (1-klik `.bat`), Linux / Raspberry Pi (`systemd` 24/7), atau VPS via **Docker Compose**.

---

## Yang Baru

### **v2.0.4** — Adaptasi Penuh 6 Fitur Web IDLIX (Watchlist Sync, Auto-Refresh Stream, Rekomendasi, Top 10, Multi-Profil & Notifikasi)
- **Sinkronisasi Online *Daftar Saya / Watchlist* (HP ↔ TV ↔ Web Player)** — Terintegrasi ke `/api/users/{username}/watchlist` dan `POST`/`DELETE /api/watchlist` lengkap dengan tab **Daftar Saya** di Library Mobile dan halaman **Daftar Saya** khusus D-Pad di Android TV.
- **Auto-Refresh Stream Tanpa Putus (`/api/watch/session/refresh-claim`)** — Saat URL HLS kedaluwarsa (`HTTP 401/403/410`), player otomatis memperbarui claim dan melanjutkan pemutaran dari detik terakhir (dibatasi aman maks. 2x per menit).
- **Baris *Rekomendasi Untukmu* (`/api/watch-progress/recommendations`)** — Rekomendasi personal tampil langsung di beranda TV & Mobile saat login.
- **Top 10 Trending Badge & Beranda Kurasi Resmi** — Terhubung ke `/api/homepage?view=web-v1` dan `/api/trending/ranks` dengan badge peringkat `#1`–`#10` pada kartu poster.
- **Multi-Profil Tontonan (`/api/viewing-profiles`)** — Pemilih profil keluarga/anak (termasuk dukungan PIN) di halaman Akun Mobile & TV; otomatis menyegarkan riwayat, watchlist, dan rekomendasi sesuai profil aktif.
- **Notifikasi & Rilis Baru (`/api/me/signals` & `/api/notifications`)** — Ikon lonceng dengan badge belum dibaca + bottom sheet di Mobile dan panel notifikasi di halaman Akun TV, dengan navigasi langsung ke detail film/serial.

<details>
<summary><strong>Riwayat rilis sebelumnya (v1.0.11 – v2.0.3)</strong></summary>

- **v2.0.3 — Sinkronisasi Online Lanjutkan Menonton, Opsi Pemutar Lengkap & Unduhan Batch**:
  - **Sinkronisasi Online Lanjutkan Menonton (HP ↔ TV ↔ Web Player)** — Terintegrasi langsung dengan API resmi akun IDLIX (`/api/watch-progress`) saat pengguna login: auto-pull saat membuka beranda/riwayat, resume dari posisi terakhir lintas perangkat, auto-push progress ter-throttle (`PATCH`) & force flush saat pause/tutup player, serta propagasi hapus riwayat (`DELETE`).
  - **Kecepatan Putar `0.25x` – `5x`** — Diperluas menjadi 9 opsi (`0.25x`, `0.5x`, `0.75x`, `1x`, `1.25x`, `1.5x`, `2x`, `3x`, `5x`) dengan daftar *scrollable* di TV & Mobile.
  - **Opsi Pemutar (Kualitas, Audio, Lompat Waktu & Info Video)** — Panel baru di Mobile (`PlayerOptionsBottomSheet`) dan drawer ramah D-Pad di TV (`TvPlayerOptionsModal`) untuk memilih resolusi video, trek audio, lompat ke timestamp tertentu, dan melihat detail teknis stream.
  - **Kunci Layar Pemutar (Mobile)** — Menonaktifkan gestur dan tap tak disengaja selama menonton; ketuk layar untuk membuka tombol **Ketuk untuk Buka Kunci Layar**.
  - **Peningkatan Unduhan Offline (Mobile)** — Tambahan **Unduh Season** (semua episode sekaligus), kontrol **Jeda Semua / Lanjutkan Semua**, dan tab filter (`Semua`, `Aktif`, `Selesai`) di halaman Unduhan.

- **v2.0.2 — Perbaikan Crash Pemutaran Tanpa Login (Android TV) & Hardening Turnstile**:
  - **Isolasi Proses `:verify` (`IdlixTvApp`)** — Membatasi inisialisasi `PlayerAppearanceStore`, `TvChannelSyncWorker` (`WorkManager`), dan observer Watch Next hanya di proses utama sehingga proses verifikasi Turnstile (`:verify`) tidak lagi memicu crash saat pengguna belum login memutar video.
  - **Hardening `TurnstileVerificationActivity` & `TurnstileVerificationView`** — Menonaktifkan `hardwareAccelerated` pada WebView verifikasi untuk mencegah crash EGL/GPU di TV, membungkus setup `CookieManager` & `WebView` dengan `try/catch`, menambahkan handler `onRenderProcessGone()`, serta mem-post callback error melalui `mainHandler`.
  - **Peluncuran Verifikasi Lebih Aman** — Membungkus `turnstileLauncher.launch(intent)` dengan `try/catch` di Android TV (`PlayerScreen`) & Mobile (`DetailScreen`) agar kegagalan membuka aktivitas verifikasi tidak menutup aplikasi.

- **v2.0.1 — Auto-Detect & Failover Mirror Upstream Otomatis**:
  - **Failover Otomatis Transparan (`UpstreamFailoverInterceptor`)** — Mendeteksi error jaringan, `5xx`, halaman blokir ISP (`text/html`), maupun redirect 301 `POST -> GET` lalu otomatis beralih ke mirror aktif secara *single-flight* tanpa mengganggu error `4xx` JSON (login/limit).
  - **Pencarian Mirror 2-Tahap (`UpstreamResolver`)** — Memindai paralel mirror bawaan (`z1`–`z6`, `idlixku.com`), membangkitkan *sibling domain* otomatis, dan fallback ke remote config `[Upstream]` di `releases.ini` agar perpindahan domain acak cukup diedit di GitHub tanpa update APK.
  - **Mode Self-Hosted Tetap Terlindungi & Auto-Detect Lebih Pintar** — URL LAN/VPS (`:5376`) dikunci agar tidak tertimpa failover; tombol **Auto-Detect Server** memindai LAN lalu otomatis fallback mencari mirror IDLIX aktif.
  - **Bebas Hardcoded Domain** — `AuthRepository`, `IdlixRepository`, `AppUpdateManager`, `TurnstileVerificationActivity`, serta header CDN player TV & Mobile kini dinamis mengikuti origin aktif (`ApiClient.getUpstreamOrigin()`).

- **v2.0.0 — Audit & Perapian GUI Menyeluruh + APK Release R8 (~4 MB)**:
  - **APK Release R8 (~81% Lebih Kecil)** — Android TV turun menjadi **4,0 MB** dan Mobile menjadi **4,3 MB**, ditandatangani dengan release keystore produksi (`idlix_release`) tanpa debug overhead.
  - **Detail Screen Lebih Bersih (Mobile)** — Menghapus tombol merah ganda **Play / "Sedang Diputar"** (tombol Play sudah tersedia langsung di area video). Baris tombol **Download**, **Subtitle**, **My List**, dan **Share** diseragamkan (`46.dp`, `RoundedCornerShape(8.dp)`, `13.sp SemiBold`, ikon hapus terbingkai rapi).
  - **Audit & Penyeragaman Tombol Mobile** — Seluruh tombol di **Account**, **Settings**, **Appearance**, **Color Picker**, **Position Editor**, **Home**, **Library**, **Subtitle Sheet**, **Update Dialog**, dan **Player Overlay** diseragamkan tinggi minimum `44–46.dp`, radius `8.dp`, font `12–13.sp SemiBold`, ikon `18.dp`, serta `maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis`.
  - **Perbaikan Layar Sempit (360dp) & Inset Sistem** — Memperbaiki grid 3 kolom (`Search`, `Movies`, `Series`), *spinner* paginasi lonjong, label bottom navigation, swatch Color Picker yang terpotong, serta menambahkan `navigationBarsPadding()` pada **Account**, **Settings**, **Color Picker**, dan **Playback Speed Sheet**.
  - **Perbaikan Bahasa (EN/ID) & Fokus TV** — Memperbaiki resource `values/strings.xml` yang sempat berisi Bahasa Indonesia, mengekstrak teks hardcoded ke `strings.xml`, dan memperbaiki kontras fokus D-Pad pada tombol DNS & Save All di **Android TV Settings**.

- **v1.0.18 — Perapian Laci Subtitle Mobile**:
  - Tab 1 baris (`Trek` & `Tampilan`) dengan `maxLines = 1`, `softWrap = false`, dan ellipsis.
  - Kartu Bahasa Indonesia diseragamkan menjadi **Indonesia**, badge `ID`/`EN` diperbaiki, dan ditambah `navigationBarsPadding()`.
  - Android TV disinkronkan ke `v1.0.18` (`versionCode = 19`).

- **v1.0.17 — Perapian UI Mobile (Search Bar & Kartu Subtitle)**:
  - **Kolom Search 1 Baris (Mobile)** — Placeholder tidak lagi turun menjadi 2 baris (`maxLines = 1`, `softWrap = false`, ellipsis) dan ruang ikon hapus di kanan tidak dicadangkan saat kolom kosong.
  - **Kartu Subtitle 1 Baris (Mobile)** — Tata letak ikon `CC`, label **Subtitles**, pill bahasa aktif, dan tombol **Ganti →** dibuat rata satu baris dengan tinggi & jarak seragam.
  - **Fix Format Pesan Tes API Key SubDL** — Memperbaiki format string `%1$d` dan `%1$s` di resource bahasa Mobile agar tombol **Tes Key** tidak crash.
  - **Android TV** — Sinkronisasi versi ke `v1.0.17` (`versionCode = 18`) dan peningkatan stabilitas.

- **v1.0.16 — Upstream `z4`, Akun & Sesi Perangkat, Turnstile Native, dan SubDL BYOK**
- **Upstream `z4.idlixku.com` & Pesan Limit Informatif** — Migrasi default ke `z4.idlixku.com`, tambahan `buildRedeemCandidateUrls()` untuk fallback redeem HLS, serta pesan error Bahasa Indonesia untuk batas tontonan (`guest`, `network`, `account_daily`).
- **Halaman Akun Khusus & Manajemen Sesi (TV & Mobile)** — Tampilkan profil & badge VIP/tier, daftar sesi perangkat aktif, cabut sesi tertentu, logout perangkat lain, dan dialog konfirmasi saat batas perangkat penuh (`AUTH_DEVICE_LIMIT_REACHED`).
- **Verifikasi Cloudflare Turnstile Native (`:verify`)** — Berjalan di proses terisolasi sehingga kendala WebView/EGL di perangkat TV tidak pernah menjatuhkan proses aplikasi utama.
- **Perbaikan *Continue Watching* Mobile** — Kartu serial TV di Home & Library kini langsung memuat season/episode terakhir dan memutar otomatis.
- **Persistensi & SafeBounds Subtitle** — `PlayerAppearanceStore` memakai `synchronized` + `.commit()` serta `minYForSize`, ditambah dukungan WebVTT `LINE_TYPE_NUMBER` (termasuk `line:-1`).
- **SubDL BYOK Toggle** — Default API key tidak lagi diekspos di UI; tersedia pilihan *Key Bawaan* atau *API Key Sendiri* di TV & Mobile.
- **Backend API Auth Proxy** — Endpoint `/api/auth/me`, `/refresh`, `/sessions`, `/sessions/revoke`, `/sessions/logout-others`, dan pass-through `verificationToken` pada `/api/watch/session/claim`.
- **Contract & Regression Unit Tests** — Ditambahkan `AuthContractTest`, `PlayerAppearanceStoreTest`, `Z3PlaybackContractTest`, serta pengujian BYOK di `SubdlSearchTest` dan `LINE_TYPE_NUMBER` di `CueRepositionerTest`.
- **v1.0.15 — Offline Download HLS (Mobile)**: Unduhan film/episode kualitas terbaik beserta subtitle lokal & poster via foreground service, tab **Unduhan Offline** di Library (jeda/lanjut/hapus/hapus semua), dan Player Offline bebas jaringan.
- **v1.0.14 — Playback Speed & Tampilan Player TV**: Kontrol kecepatan putar `0.5x / 1x / 2x` di TV & Mobile, baris kontrol TV dipindah ke bawah agar area video lebih lega, plus pembaruan ikon TV Channels & Watch Next.
- **v1.0.13 — Android TV Channels & Dashboard Update**: Integrasi penuh Android TV Channels, Watch Next, deep links, tombol update GitHub 1-klik di Dashboard, dan perbaikan proxy M3U8 di Web Player.
- **v1.0.11 – v1.0.12 — Akun Mobile & Audit Stabilitas**: Integrasi awal login akun Mobile dan perbaikan stabilitas lintas modul `core`, `app-mobile`, dan `app-tv`.

</details>

---

## Arsitektur Sistem

```mermaid
flowchart TD
    subgraph ClientDevices ["Perangkat Klien"]
        TV["Android TV (app-tv)<br>ExoPlayer + Leanback + Channels + :verify"]
        Mobile["Android Mobile (app-mobile)<br>ExoPlayer + Material 3 + Offline HLS + :verify"]
        iOS["iPhone & iPad (app-ios)<br>SwiftUI + AVPlayer + PiP/AirPlay + Turnstile"]
    end

    subgraph LocalBackend ["Laptop / PC / Raspberry Pi / VPS (Port 5376)"]
        Server["Fastify Media Gateway"]
        Engine["Session, Auth Proxy & Playback Engine"]
        Cache["In-Memory LRU Cache"]
        WebUI["Dashboard (/) & Web Player (/player)"]
    end

    subgraph MediaProviders ["Layanan Media & Subtitle"]
        Catalog["IDLIX Media Services (z4)"]
        CDN["CDN HLS Stream & Subtitles"]
        SubDL["SubDL API (Default / BYOK)"]
    end

    TV -->|"1. Auto-Detect Server (:5376)"| Server
    Mobile -->|"1. Auto-Detect Server (:5376)"| Server
    iOS -->|"1. Auto-Detect Server (:5376)"| Server

    Server <--> Cache
    Server <--> Engine
    Server --- WebUI

    Engine -->|"2. Katalog, Auth & Resolve HLS"| Catalog
    Server -->|"3. Master Playlist + Subtitle"| TV
    Server -->|"3. Master Playlist + Subtitle"| Mobile

    TV -.->|"Streaming HLS"| CDN
    Mobile -.->|"Streaming / Unduh Segmen HLS"| CDN
    TV -.->|"Cari Subtitle"| SubDL
    Mobile -.->|"Cari Subtitle"| SubDL
```

---

## Mulai Cepat

### Cara 1 — Plug & Play (Tanpa Server / Direkomendasikan)

Tidak perlu menyalakan laptop atau menyiapkan server. APK Android TV dan Mobile sudah siap terhubung langsung ke `z4.idlixku.com` dengan **DNS-over-HTTPS (DoH)** bawaan:

1. **Unduh & pasang APK** terbaru dari tombol di bagian atas atau tabel [Unduh & Rilis Terbaru](#unduh--rilis-terbaru).
   - Untuk Android TV, kirim file lewat *Send Files to TV* atau flashdisk. Panduan lengkap tersedia di [`docs/PANDUAN_INSTALASI_TV.md`](docs/PANDUAN_INSTALASI_TV.md).
2. **Buka aplikasi & langsung tonton** — katalog, subtitle, riwayat tontonan, dan login akun langsung bekerja.

### Cara 2 — Mode Self-Hosted Gateway & Web Player (Opsional / Pro)

Gunakan mode ini jika Anda ingin menonton lewat **Web Player desktop (`/player`)**, memantau **Live Dashboard (`/`)**, atau menjalankan proxy lokal/VPS sendiri:

1. **Jalankan Server Backend**:
   - **Windows**: klik dua kali [`1-JALANKAN-SERVER.bat`](1-JALANKAN-SERVER.bat).
   - **Linux / Raspberry Pi / VPS**:
     ```bash
     chmod +x install-linux.sh run-server.sh && ./install-linux.sh
     ./run-server.sh
     ```
   - **Docker (Universal)**:
     ```bash
     docker compose up -d
     ```
   Setelah aktif, terminal menampilkan alamat untuk laptop dan perangkat TV/HP:
   ```text
    > Akses Laptop (Local) : http://localhost:5376
    > Akses Android TV/HP  : http://192.168.1.xxx:5376
   ```
   Panduan layanan 24/7 (`systemd`) dan VPS tersedia di [`docs/PANDUAN_LINUX.md`](docs/PANDUAN_LINUX.md).

2. **Hubungkan dalam 1 Klik**:
   - Pastikan TV/HP berada di **Wi-Fi yang sama** dengan server (atau masukkan IP/domain VPS Anda).
   - Buka **Pengaturan → Auto-Detect Server** hingga status berubah menjadi **Connected**.

---

## Struktur Proyek

```text
IDLIX-Player/
├── 1-JALANKAN-SERVER.bat       # Peluncur backend 1-klik (Windows)
├── 2-UPDATE-VERSI-APK.bat      # Bump versi & update releases.ini
├── 3-BUILD-APK-LOKAL.bat       # Build APK TV & Mobile lokal sekaligus
├── install-linux.sh            # Installer dependensi otomatis (Linux)
├── run-server.sh               # Peluncur backend (Linux / VPS)
├── docker-compose.yml          # Container Docker universal
├── releases.ini                # Manifest versi & tautan auto-update
│
├── Backend API/                # Fastify TypeScript Gateway, Dashboard & Web Player
├── app-tv/                     # Native Android TV (Leanback, Channels, Watch Next, Account)
├── app-mobile/                 # Native Android Mobile (Material 3, PiP, Offline HLS, Account)
├── app-ios/                    # Native iPhone & iPad (SwiftUI, AVPlayer, PiP, AirPlay, XcodeGen)
├── core/
│   ├── data/                   # Shared Retrofit API, Auth/CookieJar, DoH, Auto-Detect & Stores
│   └── player-ui/              # Shared Subtitle Overlay, Position Editor & Turnstile (:verify)
├── docs/                       # Panduan instalasi TV & Linux/VPS
├── APK_Installers/             # Folder output APK/IPA lokal (diabaikan git)
└── .github/workflows/          # CI/CD GitHub Actions (Android JDK 21 & iOS macos-latest)
```

---

## Build & Test dari Source

```bash
# Build kedua APK Release produksi (R8 minify + shrink resources)
./gradlew assembleRelease

# Build kedua APK Debug (TV & Mobile)
./gradlew assembleDebug

# Jalankan seluruh unit test di semua modul
./gradlew test

# Build per modul (Release)
./gradlew :app-tv:assembleRelease
./gradlew :app-mobile:assembleRelease

# Build Backend API TypeScript
cd "Backend API" && npm run build

# Generate & buka project iOS/iPadOS (khusus macOS dengan XcodeGen)
cd app-ios && xcodegen generate && open IdlixIOS.xcodeproj
```

> **Penandatanganan Release Lokal:** Gradle membaca `storeFile`, `storePassword`, `keyAlias`, dan `keyPassword` dari `local.properties` (atau env var `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` di CI). Jika tidak dikonfigurasi, build Release lokal otomatis fallback ke debug keystore default Android agar tetap menghasilkan APK yang siap dipasang.

Setiap push ke branch `main` otomatis menjalankan unit test dan build Release APK melalui [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) (Ubuntu & JDK 21 Temurin), serta build & pengujian **iOS/iPadOS unsigned `.ipa`** melalui [`.github/workflows/build-ios.yml`](.github/workflows/build-ios.yml) (`macos-latest`, otomatis diunggah ke GitHub Release yang sesuai).

---

## FAQ & Troubleshooting

<details>
<summary><strong>Di mana file unduhan offline Mobile disimpan?</strong></summary>
<p>
File disimpan di penyimpanan internal aplikasi (<code>filesDir/offline_downloads/&lt;contentId&gt;/</code>) sehingga tidak membutuhkan izin penyimpanan tambahan. File tidak muncul di File Manager biasa dan akan ikut terhapus jika aplikasi di-uninstall atau data aplikasinya dibersihkan.
</p>
</details>

<details>
<summary><strong>Video tidak berputar atau gagal mengambil master playlist HLS?</strong></summary>
<p>
1. Pastikan server backend sedang aktif (<code>1-JALANKAN-SERVER.bat</code> / <code>./run-server.sh</code> / Docker).<br>
2. Cek konfigurasi <code>.env</code> di server (default upstream: <code>https://z4.idlixku.com</code>).<br>
3. Pastikan aplikasi TV/HP/iOS sudah diperbarui ke <strong>v2.0.4</strong>.<br>
4. Jika muncul kendala blokir ISP, ubah provider <strong>DNS-over-HTTPS</strong> di Pengaturan ke Cloudflare atau AdGuard.
</p>
</details>

<details>
<summary><strong>Tombol Auto-Detect Server tidak menemukan laptop?</strong></summary>
<p>
1. Pastikan laptop dan TV/HP terhubung ke Wi-Fi / router yang sama.<br>
2. Izinkan port <code>5376</code> (Node.js) di Windows Firewall.<br>
3. Jika router mengisolasi perangkat LAN (AP Isolation), masukkan alamat server secara manual di Pengaturan (misal <code>http://192.168.1.xxx:5376</code>).
</p>
</details>

<details>
<summary><strong>Bisa menonton langsung di laptop tanpa HP atau TV?</strong></summary>
<p>
Bisa. Saat server aktif, buka <a href="http://localhost:5376/player">http://localhost:5376/player</a> di browser laptop Anda.
</p>
</details>

<details>
<summary><strong>Bagaimana cara memasang versi iPhone / iPad (`.ipa` unsigned)?</strong></summary>
<p>
Unduh <code>Idlix-iOS-v2.0.4-unsigned.ipa</code> dari <a href="https://github.com/Novantama/IDLIX-Player/releases/latest">GitHub Releases</a> (atau tombol <strong>Download iOS / iPadOS IPA</strong> di Dashboard Backend), lalu sideload ke iPhone atau iPad menggunakan <strong>AltStore</strong>, <strong>SideStore</strong>, <strong>Sideloadly</strong>, atau <strong>TrollStore</strong>.
</p>
</details>

<details>
<summary><strong>Bagaimana cara memakai API key SubDL sendiri (BYOK)?</strong></summary>
<p>
Buka <strong>Pengaturan → SubDL</strong> di TV atau HP, pilih mode <strong>API Key Sendiri (BYOK)</strong>, masukkan API key dari akun subdl.com Anda, tekan <strong>Tes Key</strong>, lalu simpan. Kuota pencarian subtitle menjadi pribadi dan tidak terganggu pemakaian bersama.
</p>
</details>

---

## Keamanan & Lisensi

- **Kredensial Terlindungi**: File lokal seperti `.env`, `local.properties`, keystore, dan file `.apk` diabaikan penuh oleh [`.gitignore`](.gitignore).
- **Pengembang**: [Novantama](https://github.com/Novantama) • [IDLIX-Player](https://github.com/Novantama/IDLIX-Player)
- **Disclaimer**: Proyek ini dikembangkan secara independen untuk keperluan riset arsitektur aplikasi Android multi-platform, gateway streaming HLS, dan manajemen sesi perangkat. Seluruh hak cipta konten media dimiliki oleh penyedia masing-masing.
