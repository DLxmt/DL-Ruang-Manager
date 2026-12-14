<div align="center">

# DL Ruang Manager

**Satu ruang, banyak AI, satu tim.**

Kelola akun AI-mu dan gabungkan mereka dalam grup multi-AI
yang bekerja bersama — berdiskusi, meninjau, meneruskan tugas,
atau dipimpin seorang Komandan.

![Platform](https://img.shields.io/badge/Android-ARM64-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF)
![Versi](https://img.shields.io/badge/versi-1.2.0--bridge-blue)

</div>

## Konsep

DL Ruang Manager memperlakukan setiap akun AI sebagai **anggota tim**.
Setiap anggota punya peran, handle `@nama`, dan salurannya sendiri.
Kamu cukup memberi satu perintah ke grup, lalu memilih cara tim bekerja:

| Mode | Cara kerja |
|---|---|
| **Paralel** | Satu pesan ke semua anggota, masing-masing menjawab sendiri |
| **Tinjauan** | Berurutan: draf → ditinjau → disempurnakan |
| **Relai A2A** | Anggota meneruskan hasil ke anggota berikutnya |
| **Komandan** | Anggota pertama membagi tugas, tim bekerja paralel, Komandan merangkum hasil akhir |

Sebut `@nama` untuk menugaskan anggota tertentu, atau `@semua` untuk seluruh tim.

## Fitur

- **Grup multi-AI** dengan saluran, peran, skill bersama, dan Global Notebook
- **Router gambar** — perintah “buatkan gambar …” atau `/gambar …` otomatis
  diarahkan ke model gambar, ukuran mengikuti orientasi (9:16, 16:9, persegi)
- **Tes koneksi API** — cek endpoint, API key, dan ketersediaan model
  chat/gambar sebelum grup dijalankan
- **Browser terisolasi per akun** — sesi web tiap akun terpisah satu sama lain
- **Status jujur** — anggota yang belum terhubung ditandai jelas,
  tidak berpura-pura menjawab
- **Cadangan `.dlam` terenkripsi** kata sandi, bisa dipindah antarperangkat

## Keamanan

- API key, cookie, dan kredensial lain **terenkripsi AES-256-GCM**
  dengan kunci Android Keystore
- Database dan pengaturan tidak ikut backup cloud/transfer perangkat
- HTTP biasa diblokir kecuali localhost; Safe Browsing WebView aktif
- Balasan simulasi tidak pernah dihitung sebagai pemakaian kuota

## Batas yang jujur

Anggota **API OpenAI-kompatibel** (endpoint `/v1` + API key) menjawab
langsung. Akun **Muse** menjawab lewat **jembatan sesi web**: login dulu
di tab Browser dengan akun itu, lalu perintah grup diketikkan ke sesi
muse.ai-nya dan balasannya dibaca kembali ke grup. Ini otomatisasi
tampilan web — bisa perlu perbaikan bila muse.ai berubah, dan sesi yang
kedaluwarsa harus login ulang. Akun web lain (Hark, Cue, Xiaodou,
ChatGPT web) masih **simulasi lokal berlabel jelas**.

## Mulai

1. Tambahkan akun API: **Akun → + → OpenAI API**, isi Base URL, API key,
   Model Chat, dan Model Gambar.
2. Ketuk **Tes Koneksi API** sampai hasilnya hijau.
3. Buat grup, undang anggota, pilih mode, lalu kirim perintah pertama.

## Build

APK debug ARM64 dibangun otomatis oleh GitHub Actions setiap push ke
`main` — unduh artifact `dl-ruang-manager-arm64-v8a-apk` dari tab
**Actions**. APK release hanya dibangun bila secrets keystore tersedia.
Untuk build lokal, buka proyek ini di Android Studio lalu Run.

---

<div align="center">
<sub>DL Ruang Manager — ruang kerja tim AI-mu, di genggaman.</sub>
</div>
