const CACHE_NAME = 'idlix-pwa-shell-v204';
const SHELL_ASSETS = [
  '/manifest.webmanifest',
  '/icons/icon-192.png',
  '/icons/icon-512.png',
  '/icons/icon-maskable-512.png',
  '/icons/apple-touch-icon.png',
];

const OFFLINE_HTML = `<!DOCTYPE html>
<html lang="id">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <meta name="theme-color" content="#141414">
  <title>IDLIX Player — Offline</title>
  <style>
    body {
      margin: 0;
      min-height: 100vh;
      display: grid;
      place-items: center;
      background: #141414;
      color: #ffffff;
      font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
      text-align: center;
      padding: 24px;
    }
    .card {
      max-width: 420px;
      background: #1f1f1f;
      border: 1px solid rgba(255,255,255,0.12);
      border-radius: 14px;
      padding: 28px 24px;
    }
    h1 { color: #e50914; margin: 0 0 10px; font-size: 1.4rem; }
    p { color: #b3b3b3; line-height: 1.5; margin: 0 0 20px; font-size: 0.95rem; }
    button {
      background: #e50914;
      color: #fff;
      border: none;
      border-radius: 8px;
      padding: 10px 20px;
      font-weight: 700;
      cursor: pointer;
      font-size: 0.9rem;
    }
  </style>
</head>
<body>
  <div class="card">
    <h1>Tidak Ada Koneksi</h1>
    <p>IDLIX Web Player membutuhkan koneksi ke server backend lokal Anda untuk memuat katalog dan memutar stream.</p>
    <button type="button" onclick="location.reload()">Coba Lagi</button>
  </div>
</body>
</html>`;

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(SHELL_ASSETS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) =>
        Promise.all(
          keys
            .filter((key) => key !== CACHE_NAME)
            .map((key) => caches.delete(key))
        )
      )
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;

  let url;
  try {
    url = new URL(req.url);
  } catch (_) {
    return;
  }

  // Only handle same-origin requests
  if (url.origin !== self.location.origin) return;

  const p = url.pathname;
  // NEVER cache API responses, auth cookies, health checks, or HLS manifests/segments
  if (
    p.startsWith('/api/') ||
    p === '/health' ||
    p.startsWith('/auth/') ||
    p.startsWith('/watch/')
  ) {
    return;
  }

  // Cache-first for static PWA icons and manifest
  if (p.startsWith('/icons/') || p === '/manifest.webmanifest') {
    event.respondWith(
      caches.match(req).then((cached) => {
        if (cached) return cached;
        return fetch(req).then((res) => {
          if (res && res.ok) {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(req, copy)).catch(() => {});
          }
          return res;
        });
      })
    );
    return;
  }

  // Network-first for /player shell navigation
  if (p === '/player' || (req.mode === 'navigate' && p.startsWith('/player'))) {
    event.respondWith(
      fetch(req)
        .then((res) => {
          if (res && res.ok) {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put('/player', copy)).catch(() => {});
          }
          return res;
        })
        .catch(async () => {
          const cached = await caches.match('/player');
          if (cached) return cached;
          return new Response(OFFLINE_HTML, {
            status: 503,
            headers: { 'Content-Type': 'text/html; charset=utf-8' },
          });
        })
    );
  }
});
