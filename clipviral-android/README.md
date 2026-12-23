# ClipViral — Auto Video Clipper APK (100% Offline)

Aplikasi Android **native (Kotlin + Jetpack Compose + Media3 Transformer)** yang otomatis memotong bagian **paling viral** dari video panjang **tanpa edit manual**, tanpa API key, dan tanpa kuota internet!

## Fitur Utama

- **Deteksi Viral Otomatis (100% On-Device / Offline)**
  - **Audio Energy & Peaks** (`MediaExtractor` + `MediaCodec`): mencari lonjakan suara, puncak reaksi, dan energi tinggi.
  - **Visual Motion & Scene Cuts** (`MediaMetadataRetriever`): mendeteksi adegan aktif & transisi cepat.
  - **Smart Silence Snapping**: menggeser titik potong ±2,5 detik ke jeda hening terdekat agar kata tidak terpotong di tengah kalimat.
  - **Hook Boost**: memberi skor ekstra untuk klip dengan pembuka 3 detik pertama yang kuat.
- **Peta Energi Viral (Waveform Timeline)**: grafik energi seluruh video yang menyorot segmen-segmen klip terbaik.
- **Auto-Generate Judul, Skor Viral, Caption & Hashtag**: tinggal klik salin untuk paste ke TikTok / Reels / Shorts.
- **Dual Output Rasio**:
  - **9:16 Vertikal** (auto center-crop siap upload TikTok/Reels/Shorts)
  - **Rasio Asli** (potong cepat mempertahankan rasio video asli)
- **Batch Export ke Galeri (`Movies/ClipViral/`)**: pilih banyak atau semua klip sekaligus, pantau progress, lalu langsung **Share**!
- **Preview Loop per Klip**: putar tepat rentang klip pakai ExoPlayer (lengkap dengan simulasi tampilan 9:16).

## Cara Build `.APK` Otomatis via GitHub Actions (Tanpa Install Android Studio!)

1. Buat repository baru di [GitHub](https://github.com/new) (boleh **Private** atau **Public**).
2. Upload seluruh isi folder `clipviral-android/` ke repository tersebut (pastikan folder `.github/workflows/build-apk.yml` ikut ter-upload).
   - Via Git (jika ada):
     ```bash
     git init
     git add .
     git commit -m "Initial ClipViral Android app"
     git branch -M main
     git remote add origin https://github.com/USERNAME/clipviral.git
     git push -u origin main
     ```
3. Buka tab **Actions** di repository GitHub kamu.
4. Workflow **Build ClipViral APK** akan berjalan otomatis (~2–4 menit).
5. Setelah centang hijau, klik workflow run tersebut → gulir ke bagian **Artifacts** → download **`ClipViral-APK`**.
6. Ekstrak file `.zip`, pindahkan `ClipViral-auto-clipper.apk` ke HP Android, lalu install! *(Aktifkan izin "Install dari sumber tidak dikenal" bila diminta).*

> **Catatan**: Jika ingin memicu build manual kapan saja, di tab **Actions** pilih **Build ClipViral APK** → klik **Run workflow**.

## Cara Buka / Build Manual di Android Studio (Opsional)

1. Buka folder `clipviral-android/` di Android Studio (Koala / Ladybug / terbaru).
2. Tunggu Gradle sync selesai (Android Studio akan memakai JDK 17 & Android SDK 35).
3. Klik **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. File APK tersedia di `app/build/outputs/apk/debug/app-debug.apk`.

## Struktur Proyek

```
clipviral-android/
├── .github/workflows/build-apk.yml   # Build APK otomatis di cloud
├── app/src/main/java/com/clipviral/app/
│   ├── data/Models.kt                # Model video, klip, preset & state export
│   ├── engine/
│   │   ├── AudioAnalyzer.kt          # Analisis RMS, peak, ZCR & jeda hening audio
│   │   ├── SceneAnalyzer.kt          # Deteksi gerakan & scene cut visual + thumbnail
│   │   ├── ViralDetector.kt          # Scoring gabungan + snapping + seleksi top-K
│   │   ├── CaptionGenerator.kt       # Auto judul, alasan viral, caption & hashtag
│   │   └── VideoExporter.kt          # Media3 Transformer trim + crop 9:16 + simpan Galeri
│   └── ui/
│       ├── MainViewModel.kt          # Orkestrasi scan, preview, share & batch export
│       ├── screens/HomeScreen.kt     # Antarmuka utama zero-edit
│       └── components/               # Waveform, ClipCard, ViralScoreRing, PreviewDialog
```

## Troubleshooting Cepat

- **Video sangat panjang (>30 menit)**: `AudioAnalyzer` otomatis beralih ke mode sampling cepat agar tidak freeze atau kehabisan memori.
- **Video tanpa suara**: otomatis memakai analisis gerakan visual & pergantian adegan saja.
- **Export gagal pada format eksotis (mis. AV1/MKV tertentu)**: konversi dulu sumber video ke MP4 (H.264/AAC) di HP, karena hardware encoder Media3 Transformer paling kompatibel dengan MP4 H.264.
