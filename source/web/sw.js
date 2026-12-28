/* Service worker Brivio: menyimpan file aplikasi supaya tetap bisa dibuka tanpa internet.
   Strategi network-first: versi terbaru dipakai kalau ada internet, salinan tersimpan kalau offline.
   Data pengguna TIDAK lewat sini; data ada di localStorage browser. */
const CACHE = 'brivio-v0.4-web-1';
const FILES = [
  './',
  './index.html',
  './styles.css',
  './manifest.webmanifest',
  './js/app.js',
  './js/store.js',
  './js/reco.js',
  './js/insights.js',
  './fonts/inter_400.ttf',
  './fonts/inter_500.ttf',
  './fonts/inter_600.ttf',
  './fonts/inter_700.ttf',
  './fonts/inter_800.ttf',
  './icons/icon-192.png',
  './icons/icon-512.png',
  './icons/apple-touch-icon.png',
];

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(FILES)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', (e) => {
  e.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  );
});

self.addEventListener('fetch', (e) => {
  const req = e.request;
  if (req.method !== 'GET' || new URL(req.url).origin !== location.origin) return;
  e.respondWith(
    fetch(req)
      .then((res) => {
        if (res.ok) {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put(req, copy));
        }
        return res;
      })
      .catch(() => caches.match(req, { ignoreSearch: true }).then((r) => r || caches.match('./index.html'))),
  );
});
