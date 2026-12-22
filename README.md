<div align="center">

<img src="app-tv/src/main/res/drawable/idlix_logo.png" alt="IDLIX Player Logo" width="140" />

# IDLIX Player

**Nonton film & serial di Android TV dan HP seperti layanan streaming premium — tanpa iklan web, tanpa buffering browser, dan bisa ditonton offline.**

Native Android TV (Leanback + D-Pad) & Android Mobile (Material 3 + Offline HLS), terhubung otomatis ke Fastify Media Gateway di laptop, Raspberry Pi, atau VPS Anda.

<p>
  <a href="https://github.com/Novantama/IDLIX-Player/releases/latest"><img src="https://img.shields.io/badge/Release-v1.0.16-e50914?style=for-the-badge&logo=github" alt="Latest Release v1.0.16" /></a>
  <a href="https://github.com/Novantama/IDLIX-Player/releases"><img src="https://img.shields.io/badge/Platform-Android%20TV%20%7C%20Mobile-brightgreen?style=for-the-badge&logo=android" alt="Platforms" /></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.0%20%2B%20Compose-7F52FF?style=for-the-badge&logo=kotlin" alt="Kotlin Compose" /></a>
  <a href="https://fastify.dev"><img src="https://img.shields.io/badge/Backend-Fastify%20TS-orange?style=for-the-badge&logo=fastify" alt="Fastify Backend" /></a>
  <a href="https://github.com/Novantama/IDLIX-Player/actions"><img src="https://img.shields.io/badge/Build-GitHub%20Actions-2088FF?style=for-the-badge&logo=githubactions" alt="CI Build" /></a>
</p>

<br />

[**Unduh APK TV (v1.0.16)**](https://github.com/Novantama/IDLIX-Player/releases/download/v1.0.16/IDLIX-TV-Modified.Auto-Detect.apk) &nbsp;•&nbsp;
[**Unduh APK Mobile (v1.0.16)**](https://github.com/Novantama/IDLIX-Player/releases/download/v1.0.16/IDLIX-Mobile-Modified.Auto-Detect.apk) &nbsp;•&nbsp;
[**Semua Rilis**](https://github.com/Novantama/IDLIX-Player/releases) &nbsp;•&nbsp;
[**Panduan TV**](docs/PANDUAN_INSTALASI_TV.md) &nbsp;•&nbsp;
[**Panduan Linux / VPS**](docs/PANDUAN_LINUX.md)

</div>

---

## Kenapa IDLIX Player?

Menonton lewat browser di TV atau HP sering menyebalkan: popup iklan, navigasi remote kaku, subtitle berantakan, dan tidak bisa disimpan untuk perjalanan. **IDLIX Player** mengganti semua itu dengan dua aplikasi native yang memang dirancang untuk layarnya masing-masing.

| Kebutuhan | Browser Biasa | IDLIX Player |
| :--- | :--- | :--- |
| **Navigasi di TV** | Kursor mouse lambat & sulit diklik | **Native Leanback D-Pad** + Channel & Watch Next di beranda TV |
| **Performa Video** | Berat di WebView / browser | **Media3 ExoPlayer** dengan hardware decoding (`MediaCodec`) |
| **Kecepatan Putar** | Tidak selalu tersedia | **Playback Speed 0.5x / 1x / 2x** di TV & Mobile |
| **Nonton Tanpa Internet** | Tidak bisa | **Unduhan Offline HLS** di Mobile (kualitas terbaik + subtitle lokal) |
| **Subtitle Indonesia** | Kadang hilang / tidak sinkron | **Auto-load `.vtt`**, pencarian **SubDL**, & editor posisi subtitle |
| **Koneksi ke Server** | Ketik IP & port manual | **1-Click Auto-Detect Server** di jaringan Wi-Fi lokal |
| **Pembaruan Aplikasi** | Cari & unduh ulang manual | **Auto-Update Hybrid** (jalur cepat LAN + fallback GitHub Releases) |

---

## Unduh & Rilis Terbaru

Semua file installer terbaru tersedia di [GitHub Releases](https://github.com/Novantama/IDLIX-Player/releases/latest):

| Platform | Versi | File Installer | Ukuran | Status |
| :--- | :---: | :--- | :---: | :---: |
| **Android TV / Google TV** | **v1.0.16** | [`IDLIX-TV-Modified.Auto-Detect.apk`](https://github.com/Novantama/IDLIX-Player/releases/download/v1.0.16/IDLIX-TV-Modified.Auto-Detect.apk) | 21,2 MB | ![Latest](https://img.shields.io/badge/Latest-v1.0.16-success) |
| **Android Mobile (HP / Tablet)** | **v1.0.16** | [`IDLIX-Mobile-Modified.Auto-Detect.apk`](https://github.com/Novantama/IDLIX-Player/releases/download/v1.0.16/IDLIX-Mobile-Modified.Auto-Detect.apk) | 22,4 MB | ![Latest](https://img.shields.io/badge/Latest-v1.0.16-success) |
| **Backend API Gateway** | **Active** | [`Backend API/`](Backend%20API/) | — | ![Ready](https://img.shields.io/badge/Service-Ready-blue) |

> **Info:** Metadata versi dan tautan unduhan otomatis dibaca dari [`releases.ini`](releases.ini). Jika Anda sudah memasang versi sebelumnya, cukup buka **Pengaturan → Cek Update** langsung dari aplikasi.

---

## Yang Baru

- **v1.0.16 — Upstream z4, Akun & Sesi Perangkat, Turnstile Native, dan SubDL BYOK**
  - Migrasi upstream default ke **`z4.idlixku.com`** lengkap dengan `buildRedeemCandidateUrls()` dan pesan error limit (`guest`/`network`/`account_daily`) yang informatif.
  - **Halaman Akun Khusus (TV & Mobile)** dengan badge VIP/tier, daftar sesi perangkat aktif, cabut sesi tertentu, logout perangkat lain, dan dialog konfirmasi saat batas perangkat penuh (`AUTH_DEVICE_LIMIT_REACHED`).
  - **Verifikasi Cloudflare Turnstile Native** (`TurnstileVerificationActivity` di proses terisolasi `:verify`) sehingga aman untuk TV & HP tanpa membuat proses utama crash.
  - **Perbaikan *Continue Watching* Mobile** agar mengetuk kartu serial TV langsung membuka season/episode terakhir dan memutarnya otomatis.
  - **Persistensi & SafeBounds Subtitle** (`synchronized` + `.commit()`, `minYForSize`, serta dukungan WebVTT `LINE_TYPE_NUMBER`).
  - **SubDL BYOK Toggle** (pisahkan *Key Bawaan* vs *API Key Pribadi* tanpa mengekspos default key di UI).
- **v1.0.15 — Offline Download HLS (Mobile)**
  - Unduh film dan episode serial dalam kualitas terbaik langsung ke penyimpanan internal aplikasi, lengkap dengan **subtitle lokal dan poster**.
  - Unduhan berjalan lewat **foreground service** dengan notifikasi progres yang mendukung **Jeda / Batal** dan otomatis melanjutkan dari segmen terakhir jika terputus.
  - Tab baru **Unduhan Offline** di menu **Library** dengan ringkasan pemakaian ruang, kontrol jeda/lanjut/hapus, dan tombol **Hapus Semua**.
  - **Player Offline layar penuh** tanpa butuh koneksi internet maupun server backend (posisi tontonan dan Playback Speed tetap tersimpan).
- **v1.0.14 — Playback Speed & Tampilan Player TV**
  - Tambah pengaturan **Playback Speed (0.5x / 1x / 2x)** di Android TV (panel samping ramah remote) dan Mobile (tombol cepat + bottom sheet).
  - Kontrol player TV dipindahkan ke baris bawah agar area video lebih lega, plus pembaruan ikon/badge **TV Channels & Watch Next**.
- **v1.0.13 — Android TV Channels & Dashboard Update**
  - Integrasi penuh **Android TV Channels**, baris **Watch Next**, dan **deep links** langsung dari layar utama TV.
  - Tombol **cek & update satu klik** dari GitHub langsung di Web Dashboard, serta perbaikan proxy M3U8 dan error stall di Web Player.
- **v1.0.11 – v1.0.12 — Akun Mobile & Audit Stabilitas**
  - Dukungan **login akun IDLIX** langsung di Pengaturan Mobile dan perbaikan stabilitas lintas modul `core`, `app-mobile`, dan `app-tv`.

---

## Fitur Utama

### Android TV Client (`app-tv`)
- **Native Leanback & D-Pad Friendly**: Dirancang khusus untuk layar besar 10-foot, bebas WebView, mulus digerakkan pakai remote TV.
- **TV Channels, Watch Next & Deep Links**: Film pilihan dan riwayat tontonan muncul langsung di beranda Android TV / Google TV.
- **Player TV Bersih & Cepat**: Kontrol di baris bawah, hardware decoding `MediaCodec`, **Playback Speed 0.5x / 1x / 2x**, serta `Token Query Preserving` agar segmen HLS tetap stabil.
- **Manajemen Subtitle Lengkap**: Subtitle Indonesia otomatis, pencarian manual via **SubDL**, dan kustomisasi tampilan/posisi subtitle.

### Android Mobile Client (`app-mobile`)
- **Material 3 & Edge-to-Edge**: Tampilan gelap modern yang rapi di berbagai ukuran layar dan notch.
- **Unduhan Offline HLS**: Unduh untuk ditonton di pesawat, perjalanan, atau saat Wi-Fi mati—lengkap dengan tab khusus di Library dan player offline bebas jaringan.
- **Dual-Mode Player + Picture-in-Picture**: Mulai inline 16:9 di halaman detail, geser ke fullscreen landscape, atau lanjutkan dalam mode floating **PiP** saat membuka aplikasi lain.
- **Gesture Sentuh Praktis**: Double-tap kiri/kanan untuk mundur/maju 10 detik, geser vertikal kiri untuk kecerahan, dan kanan untuk volume.
- **Login Akun & Riwayat Tontonan**: Sinkronisasi status akun langsung dari menu Pengaturan dan lanjutkan tontonan terakhir kapan saja.

### Backend API Gateway & Web Player (`Backend API`)
- **Live Dashboard (`http://localhost:5376`)**: Pantau status server, alamat IP jaringan lokal, dan cek pembaruan GitHub dalam satu klik.
- **Integrated Web Player (`http://localhost:5376/player`)**: Ingin menonton langsung di laptop tanpa HP atau TV? Buka saja browser Anda.
- **Auto-Detect LAN & Docker Ready**: Pemindaian paralel subnet lokal (`192.168.x.1..254:5376`) memudahkan perangkat klien terhubung tanpa setting manual, dan server siap dijalankan di Windows, Linux, Raspberry Pi, maupun VPS Docker.

---

## Arsitektur Sistem

```mermaid
flowchart TD
    subgraph ClientDevices ["Perangkat Klien"]
        TV["Android TV (app-tv)<br>ExoPlayer + Leanback + Channels"]
        Mobile["Android Mobile (app-mobile)<br>ExoPlayer + Material 3 + Offline Store"]
    end

    subgraph LocalBackend ["Laptop / PC / VPS (Port 5376)"]
        Server["Fastify Media Gateway"]
        Engine["Media Session & Playback Engine"]
        Cache["In-Memory LRU Cache"]
        WebUI["Dashboard & Web Player (/player)"]
    end

    subgraph MediaProviders ["Penyedia Media & Layanan"]
        Catalog["IDLIX Media Services"]
        CDN["CDN HLS Stream & Subtitles"]
        SubDL["SubDL Subtitle API"]
    end

    TV -->|"1. Auto-Detect Server (Port 5376)"| Server
    Mobile -->|"1. Auto-Detect Server (Port 5376)"| Server

    Server <--> Cache
    Server <--> Engine
    Server --- WebUI

    Engine -->|"2. Query Katalog & Resolve HLS"| Catalog
    Server -->|"3. Return Master Playlist + Subtitle"| TV
    Server -->|"3. Return Master Playlist + Subtitle"| Mobile

    TV -.->|"Streaming HLS"| CDN
    Mobile -.->|"Streaming / Unduh Segmen HLS Offline"| CDN
    TV -.->|"Cari Subtitle (Opsional)"| SubDL
    Mobile -.->|"Cari Subtitle (Opsional)"| SubDL
```

---

## Mulai Cepat (3 Langkah)

### 1. Jalankan Server Backend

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

Saat aktif, terminal akan menampilkan alamat akses lokal untuk laptop dan perangkat TV/HP:
```text
 > Akses Laptop (Local) : http://localhost:5376
 > Akses Android TV/HP  : http://192.168.1.xxx:5376
```
Panduan lengkap systemd 24/7 dan VPS tersedia di [`docs/PANDUAN_LINUX.md`](docs/PANDUAN_LINUX.md).

### 2. Pasang APK di TV atau HP
- Unduh APK terbaru dari tabel [Unduh & Rilis Terbaru](#unduh--rilis-terbaru) (atau gunakan salinan di folder `APK_Installers/`).
- Untuk TV, kirim file lewat *Send Files to TV* atau flashdisk. Panduan lengkap ada di [`docs/PANDUAN_INSTALASI_TV.md`](docs/PANDUAN_INSTALASI_TV.md).

### 3. Hubungkan Otomatis
1. Pastikan TV/HP berada di **Wi-Fi yang sama** dengan server (atau gunakan IP/domain VPS).
2. Buka **Pengaturan (Settings)** di aplikasi → tekan **"Auto-Detect Server"**.
3. Status berubah menjadi **Connected** — selamat menonton!

---

## Struktur Proyek

```text
IDLIX-Player/
├── 1-JALANKAN-SERVER.bat       # Peluncur backend 1-klik (Windows)
├── 2-UPDATE-VERSI-APK.bat      # Script bump versi & update releases.ini
├── 3-BUILD-APK-LOKAL.bat       # Build APK TV & Mobile lokal sekaligus
├── install-linux.sh            # Installer dependensi otomatis (Linux)
├── run-server.sh               # Peluncur backend (Linux / VPS)
├── docker-compose.yml          # Container Docker universal
├── releases.ini                # Manifest versi & link auto-update
│
├── Backend API/                # Fastify TypeScript Gateway, Dashboard & Web Player
├── app-tv/                     # Native Android TV (Leanback, Channels, Watch Next)
├── app-mobile/                 # Native Android Mobile (Material 3, PiP, Offline HLS)
├── core/
│   ├── data/                   # Shared Retrofit API, Auto-Detect LAN, Stores & Models
│   └── player-ui/              # Shared Subtitle Overlay & Position Editor
├── docs/                       # Panduan instalasi TV & Linux/VPS
├── APK_Installers/             # Paket APK siap pasang
└── .github/workflows/          # CI/CD GitHub Actions (JDK 21)
```

---

## Build dari Source

```bash
# Build kedua APK debug (TV & Mobile)
./gradlew assembleDebug

# Jalankan unit test semua modul
./gradlew test

# Atau build per modul
./gradlew :app-tv:assembleDebug
./gradlew :app-mobile:assembleDebug
```

Setiap push ke branch `main` juga otomatis menjalankan workflow CI di [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) menggunakan Ubuntu & JDK 21 Temurin.

---

## FAQ & Troubleshooting

<details>
<summary><strong>Di mana file unduhan offline Mobile disimpan?</strong></summary>
<p>
File disimpan di penyimpanan internal aplikasi (<code>filesDir/offline_downloads/&lt;contentId&gt;/</code>) sehingga tidak perlu izin penyimpanan tambahan. Konsekuensinya, file tidak muncul di File Manager biasa dan akan ikut terhapus jika aplikasi di-uninstall atau datanya dibersihkan.
</p>
</details>

<details>
<summary><strong>Video tidak berputar atau gagal memuat master playlist HLS?</strong></summary>
<p>
1. Pastikan server backend sedang menyala (<code>1-JALANKAN-SERVER.bat</code> / <code>./run-server.sh</code> / Docker).<br>
2. Periksa file <code>.env</code> lokal di server sudah terisi dengan benar.<br>
3. Pastikan aplikasi TV/HP sudah menggunakan rilis terbaru (<strong>v1.0.16</strong>).
</p>
</details>

<details>
<summary><strong>Tombol Auto-Detect Server tidak menemukan laptop?</strong></summary>
<p>
1. Pastikan laptop dan TV/HP terhubung ke Wi-Fi / router yang sama.<br>
2. Izinkan port <code>5376</code> (Node.js) di Windows Firewall.<br>
3. Jika tetap tidak terdeteksi, masukkan alamat IP server secara manual di menu Pengaturan (misal <code>http://192.168.1.xxx:5376</code>).
</p>
</details>

<details>
<summary><strong>Bisa menonton langsung di laptop tanpa HP atau TV?</strong></summary>
<p>
Bisa. Saat server aktif, buka <a href="http://localhost:5376/player">http://localhost:5376/player</a> di browser laptop Anda.
</p>
</details>

---

## Keamanan & Lisensi

- **Kredensial Aman**: File rahasia lokal (`.env`, `local.properties`, keystore) diabaikan sepenuhnya oleh [`.gitignore`](.gitignore).
- **Pengembang**: [Novantama](https://github.com/Novantama) • [IDLIX-Player](https://github.com/Novantama/IDLIX-Player)
- **Referensi**: Beberapa fitur klien mengadaptasi ide dari komunitas open-source Android TV (termasuk `samdgea/idlix-androidtv`).
- **Disclaimer**: Proyek ini dibuat secara independen untuk tujuan riset arsitektur aplikasi Android multi-platform dan streaming HLS. Seluruh hak cipta konten media dimiliki oleh penyedia masing-masing.
