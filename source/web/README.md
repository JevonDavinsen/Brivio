# Brivio Web (PWA)

Brivio versi web **v0.4**, bisa dipakai di iPhone dan Android lewat browser: https://brivio-app.netlify.app

HTML, CSS, dan JavaScript biasa tanpa framework dan tanpa proses build. Semua data disimpan di browser pengguna.

## Isi folder

| Folder | Isi |
|---|---|
| `index.html`, `styles.css` | Halaman dan tampilan |
| `js/` | Logika aplikasi dan rekomendasi (frekuensi dan Apriori) |
| `sw.js`, `manifest.webmanifest` | Mode offline dan pemasangan ke layar utama |
| `tests/` | Tes logika |

## Menjalankan

```
python -m http.server 8000
```

Lalu buka http://localhost:8000.
