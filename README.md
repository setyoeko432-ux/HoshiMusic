# HoshiMusic

Pemutar musik Android **100% lokal, pribadi, tanpa iklan, tanpa akun, dan tanpa koneksi internet**. Semua lagu, lirik, playlist, dan pengaturan audio tersimpan sepenuhnya di perangkat Anda.

---

## Ringkasan Build Saat Ini

| Info | Detail |
|---|---|
| **Versi Aplikasi** | 1.5.0 (Build 23) |
| **Kompatibilitas** | Android 8.0 (Oreo) ke atas |
| **Target Sistem** | Android 16 (SDK 36) |
| **Tampilan** | Material 3 Expressive (Warm Amber + dukungan Material You) |
| **Privasi** | Tanpa izin internet & tanpa pencadangan cloud |

---

## Apa yang Baru & Unggulan di Build Ini

- **Tampilan Material 3 Expressive**: Antarmuka **Beranda**, **Koleksi**, **Pencarian**, dan **Pengaturan** kini tampil lebih rapi dengan kartu tonal bertingkat, sudut membulat modern, serta warna *Status Bar*, *Top App Bar*, dan *Navigation Bar* yang seragam dengan nuansa khas Warm Amber.
- **Mode Perangkat Ringan (*Low Device Feature*)**: Opsi baru di **Pengaturan → Antarmuka** untuk memangkas beberapa animasi, bayangan, dan efek blur agar navigasi *swipe* tetap mulus di perangkat berspesifikasi ringan tanpa mengurangi kualitas suara atau fitur.
- **Pemutaran Bluetooth Lebih Stabil**: Mengatasi masalah lagu yang tiba-tiba mempercepat sendiri atau terputus sesaat saat diputar melalui perangkat Bluetooth.
- **Beranda & Playlist Lebih Hidup**:
  - **Sering Diputar** hadir dalam format *Quick Picks* geser horizontal lengkap dengan tombol **Putar semua**.
  - **Playlist** kini menampilkan kolase sampul 2×2, tombol **Quick Play**, **Koleksi Pintar** (*Lagu Favorit* & *Baru Ditambahkan*), ubah nama playlist, serta pilih banyak lagu sekaligus dari dalam detail playlist.
- **Navigasi & Gestur Lebih Nyaman**: Perbaikan gestur geser pada *MiniPlayer*, daftar lagu (geser untuk favorit/antrean), dan halaman lirik agar tidak saling bentrok saat menggulir.

---

## Fitur Utama

### Pemutaran Musik Lokal
- Memindai file musik dari penyimpanan perangkat secara otomatis, atau memilih folder musik khusus.
- Mendukung beragam format audio: **MP3, FLAC, WAV, M4A, AAC, OGG, Opus, ALAC, WMA, DSF, DFF** (termasuk kualitas Lossless & Hi-Res).
- Kontrol lengkap: putar/jeda, lanjut/sebelumnya, acak (*shuffle*), ulang (*repeat*), kecepatan pemutaran, *gapless playback*, normalisasi volume (*ReplayGain*), serta antrean lagu yang bisa diatur ulang.

### Mesin Audio & Equalizer
- **12 Preset Audio Siap Pakai** (*Bass Boost*, *Crystal Air*, *Bright*, *Vocal Clarity*, *V-Shaped*, dll.) yang karakternya terasa jelas.
- **Parametric Equalizer 16-Band (AutoEq)** dengan profil kustom yang bisa disimpan per perangkat/rute audio.
- **Spatial Audio 3 Mode** (*Standar*, *Lebar/Stage*, *Studio/Close*), **Ambience**, **Bass Boost**, **Preamp**, dan **Limiter**.
- **Boutique Bypass** untuk melewati efek bawaan sistem ponsel agar suara lebih murni.
- **Mode Berkendara (*Car Mode*)** dengan kontrol audio yang ringkas dan fokus.

### Lirik Cerdas, Karaoke & Terjemahan
- Mendukung file lirik `.lrc` (sinkron per baris & per kata/karaoke) serta lirik tertanam di dalam file lagu.
- **Romanisasi Otomatis** untuk lagu berbahasa Jepang (beserta tampilan *Furigana*), Mandarin, Korea, dan lainnya.
- **Terjemahan Bilingual** (lirik asli + terjemahan) dengan ketuk dua kali pada lirik untuk berganti tampilan dengan cepat.
- **Workbench Editor** untuk mengoreksi lirik dan terjemahan secara langsung.

### Koleksi & Playlist
- **Koleksi Pintar**: Akses instan ke *Lagu Favorit* dan *Baru Ditambahkan*.
- **Kelola Playlist**: Buat, ubah nama, hapus, tambahkan banyak lagu sekaligus, simpan antrean, serta **Impor/Ekspor file `.m3u` / `.m3u8`**.
- **Manajemen Pustaka**: Pencarian cepat, filter lagu pendek, sembunyikan folder tertentu, dan informasi detail format audio.

### Privasi Penuh
- Aplikasi **tidak memiliki izin akses internet** sama sekali—lagu dan riwayat putar Anda tidak pernah dikirim ke mana pun.
- Seluruh data tersimpan lokal dan tidak dicadangkan ke cloud.

---

## Cara Menggunakan

| Tab | Fungsi |
|---|---|
| **Beranda** | Ringkasan lagu terbaru, *Quick Picks* lagu yang sering diputar, dan kartu playlist Anda |
| **Koleksi** | Daftar seluruh lagu, album, artis, folder, dan pengelolaan playlist |
| **Pengaturan** | Tema (*Warm Amber* / *Material You*), **Low Device Feature**, Equalizer/DSP, lirik, dan audio Bluetooth |
| **Koreksi** | Editor lirik dan terjemahan (*Translation Workbench*) |

> **Tips:** Jika menggunakan ponsel dengan spesifikasi ringan atau ingin transisi yang terasa lebih instan, aktifkan **Low Device Feature** di **Pengaturan → Antarmuka**.

---

## Build dari Kode Sumber (Opsional)

Untuk membangun APK sendiri di komputer:
1. Buka proyek di **Android Studio** versi stabil terbaru (dengan Android NDK `26.1.10909125` terpasang).
2. Jalankan perintah berikut di terminal proyek:
   ```bash
   ./gradlew :app:assembleDebug
   ```
3. Untuk menjalankan pengujian unit:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

## Lisensi

MIT License — lihat [LICENSE](LICENSE).
