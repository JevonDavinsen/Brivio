# Brivio

Aplikasi Android *personalized checklist* untuk penelitian pre-thesis "Pengembangan Aplikasi Android Brivio dengan Personalized Checklist untuk Membantu Pengguna Mempersiapkan Barang Berdasarkan Aktivitas".

Teknologi: Kotlin, Jetpack Compose (Material 3), Room, MVVM. Semua data disimpan di perangkat dan semua rekomendasi dihitung di perangkat.

Tampilan (sejak v0.3.0): gaya bersih terinspirasi iOS dengan latar abu-abu muda, kartu putih membulat, aksen indigo–ungu–pink, serta mode gelap. Semua warna, font, dan bentuk diatur di `ui/theme/Theme.kt`, sedangkan komponen bersama (judul besar, lencana emoji, centang bulat, pil) ada di `ui/components/Components.kt`. Font yang dipakai adalah Inter (`res/font/inter_*.ttf`, lisensi SIL Open Font License 1.1).

## Fitur

Aplikasi punya 4 tab: **Beranda**, **Barang**, **Riwayat**, dan **Analisis**.

| Fitur | Isi | Lokasi kode |
|---|---|---|
| **Dashboard** | Beranda menampilkan sesi minggu ini, rata-rata kesiapan (10 sesi terakhir), persentase barang terpakai, satu temuan (mis. "Payung sudah 2 kali ketinggalan"), checklist yang belum selesai, pengingat review, Quick Checklist, dan daftar aktivitas | `ui/home`, `analysis/Insights.kt` (`dashboard`, `insight`) |
| **Activity Management** | Buat, ubah, dan hapus aktivitas (nama, emoji, daftar barang). Ada template awal Kuliah, Kerja, Olahraga, Belanja. Quick Checklist bisa disimpan jadi aktivitas baru | `ui/edit`, `data/Templates.kt` |
| **Item Management** | Tab Barang: semua barang, pencarian, tambah barang, ganti nama (nama tidak boleh dobel), atur barang dipakai di aktivitas mana, hapus barang (riwayat tetap tersimpan). Tiap barang menampilkan dibawa, dipakai, dan ketinggalan berapa kali | `ui/items`, `BrivioRepository` (`addCatalogItem`, `updateCatalogItem`, `archiveItem`) |
| **Interactive Checklist & Readiness Indicator** | Checklist dimulai dengan 1 ketukan, centang barang, tambah barang manual, indikator kesiapan (x/y, %), dan konfirmasi jika berangkat sebelum semua dicentang. Urutan "Sering / Kadang / Lainnya" berdasarkan skor F (aktif setelah 2 sesi, yaitu mulai sesi ke-3) | `ui/checklist`, `reco/Recommender.kt` (`FrequencyScorer`) |
| **Personalized Recommendation (Apriori)** | "Biasanya kamu juga membawa …" (support ≥ 0,30, confidence ≥ 0,60, lift > 1, aktif setelah 3 sesi, yaitu mulai sesi ke-4). Transaksinya memakai barang yang benar-benar dipakai. Ada juga saran hapus (W ≥ 0,60) dan saran Quick Checklist | `reco/Recommender.kt` (`Apriori`), `ChecklistViewModel` |
| **Activity History** | Daftar sesi yang sudah selesai, filter per aktivitas, ringkasan tiap sesi (siap x/y, dipakai, ketinggalan, nilai, catatan). Sesi lama bisa dibuka lagi | `ui/history` |
| **Post-Activity Review** | Setelah berangkat: (1) tandai barang yang tidak terpakai, (2) barang yang ketinggalan (dari checklist atau barang lain) dan opsi menambahkannya ke daftar aktivitas, (3) nilai kesiapan 1–5 dan catatan. Semua opsional, bisa dilewati | `ui/usage`, `BrivioRepository.submitReview` |
| **Personalized Data Analysis** | Tab Analisis per aktivitas atau semua: ringkasan, tren kesiapan, pola pemakaian per barang (F, kelompok, tanda 🗑️ untuk W tinggi), dan barang yang sering ketinggalan. Aturan Apriori tidak ditampilkan sebagai daftar; hasilnya muncul sebagai saran di checklist | `ui/analysis`, `analysis/Insights.kt` (`analyze`) |

Semua ambang ada di satu tempat, yaitu `Thresholds` di `app/src/main/java/com/brivio/app/reco/Recommender.kt`.

## Persiapan uji responden

- **Layar pertama**: berisi panduan singkat dan info privasi (semua data tetap di HP), lalu tombol Mulai. Kodenya ada di `ui/onboarding`.
- **Data penelitian**: aplikasi tidak mengirim data ke mana pun. Data penelitian dikumpulkan lewat Google Form, termasuk persetujuan responden.
- **Pengingat review**: notifikasi muncul 3 jam setelah Berangkat, hanya kalau sesi belum direview. Di build debug jedanya 1 menit supaya mudah dites. Notifikasi dibatalkan otomatis setelah review disimpan atau dilewati, dan kalau diketuk langsung membuka layar Review. Di Android 13+, izin notifikasi diminta setelah tombol Mulai. Kodenya ada di `reminder/ReviewReminder.kt`, dan jedanya diatur lewat `REVIEW_REMINDER_MINUTES` di `app/build.gradle.kts`.
- **Kunci rilis**: tidak disertakan di repo ini. Tanpa folder `keystore/`, build rilis otomatis memakai kunci debug.
- Setiap kirim versi baru ke responden, naikkan `versionCode` dan `versionName` di `app/build.gradle.kts`.

## Database

Database versi 2 menambahkan kolom review dan arsip barang. Migrasi dari versi 1 sudah disediakan, jadi data di HP yang sudah memasang versi lama tetap aman.

## Evaluasi (Bab 6.10)

Relevansi rekomendasi dan lama penyesuaian dinilai dari jawaban Google Form (butir R1–R5 dan pertanyaan "mulai terasa pas").

## Build

Butuh JDK 17 dan Android SDK (platform 35, build-tools 34).

```
./gradlew testDebugUnitTest   # unit test frekuensi dan Apriori (termasuk contoh laptop → charger di laporan)
./gradlew assembleDebug       # APK uji internal: app/build/outputs/apk/debug/app-debug.apk (pengingat 1 menit)
./gradlew assembleRelease     # APK untuk responden: app/build/outputs/apk/release/app-release.apk (memakai kunci debug kalau `keystore/` tidak ada)
```

Project ini juga bisa langsung dibuka di Android Studio.
