# Brivio iOS (SwiftUI)

Brivio versi iPhone **v0.4**. Isinya sama dengan versi Android v0.4: algoritma, ambang batas, teks, dan alur layarnya.

**Baru di v0.4:**
- 📅 Saran barang khas hari itu di checklist ("Tiap Senin kamu bawa Charger laptop"). `WeekdayPattern` di `Reco/Recommender.swift`.
- ⏰ Notifikasi pengingat pagi 15 menit sebelum jam berangkat rutin. `RoutineTime` + `Reminder/MorningReminder.swift`. iOS tidak menjalankan kode tepat sebelum notifikasi muncul, jadi notifikasi 7 hari ke depan dijadwalkan sekaligus dan disusun ulang tiap aplikasi dibuka, tiap Berangkat, dan tiap checklist dimulai.

> **Status: belum pernah di-compile.** Kode ini ditulis di laptop Windows. Di sana tidak ada Xcode, jadi belum pernah di-build atau dijalankan. Wajar kalau di build pertama muncul beberapa error kecil. Perbaiki di Xcode, lalu jalankan unit test-nya.

## Isi folder

| Folder | Isi | Padanan di Android |
|---|---|---|
| `Brivio/Data` | Model data, template aktivitas, `BrivioStore` (penyimpanan JSON lokal) | `data/` (Room + Repository) |
| `Brivio/Reco` | `Thresholds`, `FrequencyScorer`, `Apriori`, `WeekdayPattern`, `RoutineTime` | `reco/Recommender.kt` |
| `Brivio/Analysis` | `Insights` (Beranda, Riwayat, Analisis, Kelola Barang) | `analysis/Insights.kt` |
| `Brivio/UI` | Semua layar SwiftUI dan `ChecklistModel` | `ui/` |
| `Brivio/Reminder` | Notifikasi lokal pengingat review (3 jam; 1 menit di build Debug) | `reminder/ReviewReminder.kt` |
| `Brivio/App` | Titik masuk app, tab bar, navigasi | `MainActivity.kt` |
| `BrivioTests` | Unit test hasil port dari `RecommenderTest.kt` dan `InsightsTest.kt`, ditambah satu tes alur review | `src/test` |

Semua data tersimpan di satu berkas `brivio.json` di folder Documents app dan tidak dikirim ke mana pun. Ini sama seperti versi Android.

## Build di MacBook

Yang dibutuhkan: macOS dengan **Xcode 15 atau lebih baru**. Target minimal iOS 17.

### Cara A: XcodeGen (paling cepat)

```bash
brew install xcodegen
cd source/ios
xcodegen generate
open Brivio.xcodeproj
```

### Cara B: tanpa XcodeGen

1. Di Xcode, pilih File → New → Project → iOS **App**.
   - Nama `Brivio`, Interface SwiftUI, Language Swift.
   - Centang **Include Tests**.
   - Simpan di luar folder ini.
2. Hapus `ContentView.swift`, file `BrivioApp.swift` bawaan, dan `Assets.xcassets` bawaan.
3. Seret isi folder `Brivio/` ke target app. Pilih *Copy items if needed* dan *Create groups*.
4. Seret isi `BrivioTests/` ke target test. Hapus file test bawaan.
5. Di target app, buka General → Minimum Deployments dan set ke **iOS 17.0**.

### Menjalankan

- **Simulator:** pilih iPhone mana saja, lalu tekan ⌘R.
- **Unit test:** tekan ⌘U. Semua tes harus hijau. Hasil Apriori-nya harus sama dengan Android: aturan laptop → charger dengan support 0,70, confidence 0,78, dan lift ≈ 1,11.
- **iPhone sendiri:** colok iPhone ke Mac.
  1. Buka Signing & Capabilities, lalu pilih Team (Apple ID pribadi/gratis juga bisa).
  2. Di iPhone, aktifkan Developer Mode.
  3. Run.
  4. Kalau pakai Apple ID gratis, app-nya hanya jalan **7 hari**, lalu harus di-run ulang dari Xcode.

## Membagikan ke responden iPhone

Responden iPhone tidak bisa memasang file seperti APK. Ada dua pilihan:

1. **TestFlight.** Butuh akun Apple Developer Program berbayar (USD 99/tahun).
   - Upload build lewat Xcode → Product → Archive → Distribute → TestFlight.
   - Di App Store Connect, aktifkan *Public Link*.
   - Responden memasang app TestFlight, lalu membuka link tersebut.
   - Build berlaku 90 hari.
   - Build pertama untuk penguji eksternal perlu ditinjau singkat oleh Apple (biasanya 1–2 hari).
2. **Pasang langsung dari Xcode** ke iPhone yang dicolok ke Mac. Hanya praktis untuk beberapa orang, dan dengan Apple ID gratis app-nya kedaluwarsa setelah 7 hari.

Di paper, versi iOS dicatat sebagai **pengembangan selanjutnya** dan tidak termasuk dalam penelitian ini. Data uji coba (3–9 Des 2026) tetap dari APK Android.

## Hal yang beda dari Android

- **Penyimpanan:** Room/SQLite diganti satu berkas JSON. Strukturnya sama: activities, items, activity_items, sessions, session_items, suggestion_logs.
- **Pengingat:** WorkManager diganti notifikasi lokal (`UNUserNotificationCenter`). Pengingat dibatalkan begitu review diisi atau dilewati.
- **Pengurutan:** semua pengurutan dibuat stabil (urutan asli jadi penentu kalau nilainya seri), supaya hasilnya sama dengan `sortedWith` di Kotlin.
- **Hapus barang dari checklist:** tekan lama pada baris barang.
- **Ubah urutan barang di Ubah Aktivitas:** seret barangnya.
