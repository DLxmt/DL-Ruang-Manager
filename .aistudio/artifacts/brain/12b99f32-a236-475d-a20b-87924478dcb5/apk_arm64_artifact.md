# Artifacts APK ARM64 (`arm64-v8a`) — DL Ruang Manager

> **Catatan Lingkungan AI Studio:** Agent di kolom chat hanya dapat membuat Artifact teks/dokumen dan tidak dapat mengirim file biner `.apk` langsung sebagai lampiran chat. Untuk mendapatkan file `.apk` biner untuk HP ARM64 Anda, gunakan salah satu dari 2 cara resmi di bawah ini (keduanya sudah siap pakai).

---

## Cara 1: Unduh APK Langsung dari Menu AI Studio
APK hasil build proyek (`app-debug.apk`) **sudah menyertakan pustaka native `arm64-v8a`** (`libandroidx.graphics.path.so`, `libdatastore_shared_counter.so`) sehingga langsung dapat dipasang di perangkat Android ARM64.
1. Buka menu **Settings / Pengaturan** di pojok atas AI Studio.
2. Pilih **Generate APK / AAB** untuk mengunduh file `.apk`.

---

## Cara 2: Unduh Artifact Khusus `arm64-v8a` via GitHub Actions
Workflow CI sudah disiapkan pada `.github/workflows/build-arm64-apk.yml` lengkap dengan pemulihan `debug.keystore` otomatis, build `-Parm64Only=true`, dan checksum SHA-256:
1. Pilih **Push to GitHub** dari menu AI Studio.
2. Buka tab **Actions** pada repositori GitHub Anda (workflow **Build ARM64 APK Artifacts** berjalan otomatis saat push, atau klik **Run workflow**).
3. Unduh Artifact **`dl-ruang-manager-arm64-v8a-apk`** (berisi `dl-ruang-manager-arm64-v8a-debug.apk`, `output-metadata.json`, dan `.sha256`).
4. *(Opsional)* Jika Anda menambahkan GitHub Secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, dan `KEY_PASSWORD`, workflow juga otomatis menghasilkan Artifact **`dl-ruang-manager-arm64-v8a-release-apk`**.

---

## Cara 3: Build Lokal Khusus `arm64-v8a`
Jika mengekspor proyek sebagai ZIP ke komputer lokal:
```bash
./gradlew :app:assembleDebug -Parm64Only=true
```
File output: `app/build/outputs/apk/debug/app-debug.apk` (hanya berisi ABI `arm64-v8a`).
