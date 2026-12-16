# Engine Chess (Android) — asisten catur dengan Stockfish

Aplikasi Android dengan **jendela mengambang**. Saat kamu menekan tombol kamera/**Analyze now**,
aplikasi memotret layar **satu kali**, mencari papan catur, membaca posisi bidak, menjalankan
**Stockfish** di HP (offline), lalu menggambar **panah / kotak 3 langkah terbaik + persentase menang**
di atas papan.

Fungsi yang sama dengan video contoh:

| Fitur | Keterangan |
|---|---|
| Panel mengambang (bisa diseret) | Side, Player level (Elo 1350–3400), Analyze now, Flip, Clear, Stop, Area, Volume |
| Tombol minimize `–` | Panel mengecil jadi tombol kamera bulat. Ketuk = Analyze, tekan lama = buka panel |
| Side: White / Black | Giliran siapa yang dihitung; Flip untuk papan yang dilihat dari sisi hitam |
| Player level (Elo) | ≥ 2850 = Stockfish penuh; di bawahnya Stockfish bermain selevel Elo itu |
| Speed | Instant 0,3 dtk · Fast 1 dtk · Smart 2,5 dtk · Deep 8 dtk |
| Markers | Arrows / Squares; Good only / All three; warna; tampilkan persentase |
| Volume buttons | Turun = analisa/jeda · Naik = hapus panah · Tahan Naik = ganti White/Black |
| Area | Seret kotak di sekitar papan bila deteksi otomatis gagal (tekan lama = reset) |
| Tidak membaca isi aplikasi lain | `canRetrieveWindowContent=false`; hanya potret layar saat Analyze ditekan |

Tambahan (belum ada di video): tombol **Calibrate** supaya app bisa belajar tema bidak apa pun.

## Pembaruan v1.1

- **Deteksi lebih akurat:** tepi petak diabaikan (garis antar-petak tidak lagi terbaca bidak), warna bidak
  ditentukan dengan membandingkan histogram kecerahan dengan templat jenis yang sama, ratu/raja dibedakan
  lewat goresan detail. Diuji pada tema papan lain (hijau, cokelat, biru), gambar ber-noise + JPEG, papan
  bergeser, dan resolusi kecil.
- **Validasi posisi sebelum ke engine:** raja harus 1 per sisi, tidak bersebelahan, jumlah pion/bidak/promosi
  masuk akal, pihak yang tidak jalan tidak boleh sedang skak. Bacaan yang meragukan diperbaiki otomatis
  (menukar 1–2 petak ke alternatif terbaik); bila tetap tidak sah, analisa dibatalkan dengan pesan jelas.
  Bila giliran salah tetapi giliran lawan membuat posisi sah, Side otomatis dibalik.
- **FEN:** en passant dibaca dari perbandingan dengan posisi sebelumnya, hak rok diingat selama game.
- **Stockfish:** pemuatan library aman (tidak crash bila gagal), sinkronisasi `isready` sebelum tiap analisa,
  Hash 32 MB, thread dibatasi, mode Smart/Deep berhenti lebih awal bila langkah terbaik sudah stabil
  (hemat baterai). Slider Elo kini benar-benar berpengaruh: di bawah 2850, langkah "manusiawi" pilihan
  Stockfish menjadi rekomendasi utama.
- **Panel/Service:** posisi dijepit ke layar, ikut berputar, batas 1 screenshot/detik, watchdog bila macet,
  jalur cepat deteksi papan (2 ms bila papan tidak pindah).
- **UI:** panel punya batang peluang menang, info kedalaman/evaluasi, dan pratinjau papan hasil bacaan
  (tombol Board). Layar utama punya status layanan dan kartu *Last analysis* (papan, FEN, Copy FEN,
  Open in Lichess).
- **Tes:** `tools/run_tests.sh` menjalankan 40 tes inti di JVM (butuh `kotlinc`).

## Cara mendapatkan APK

Tidak ada Android SDK di tempat project ini dibuat, jadi **APK belum pernah dikompilasi di sini**.
Pilih salah satu:

**A. Android Studio (paling mudah di komputer)**
1. Install Android Studio (Hedgehog atau lebih baru).
2. `File > Open` → pilih folder `EngineChess`.
3. Saat diminta, install **NDK 26.1.10909125** dan **CMake 3.22.1** (SDK Manager > SDK Tools).
4. `Build > Build APK(s)` lalu pasang `app/build/outputs/apk/debug/app-debug.apk`.

**B. GitHub Actions (tanpa komputer, cukup browser/HP)**
1. Buat repo GitHub baru, upload isi folder ini (termasuk folder `.github`).
2. Tab **Actions** → **Build APK** → **Run workflow**.
3. Setelah selesai, unduh APK dari **Artifacts**.

Persyaratan HP: **Android 11 atau lebih baru** (butuh `takeScreenshot` milik layanan aksesibilitas), arm64.

## Cara pakai

1. Pasang APK, buka **Engine Chess**, ketuk **Start**.
2. Aktifkan **Engine Chess** di Pengaturan Aksesibilitas.
   Android 13+: bila tombolnya abu-abu, buka *Info aplikasi → ⋮ → Izinkan setelan terbatas*, lalu ulangi.
3. Ketuk **Start** lagi → panel mengambang muncul di atas aplikasi catur.
4. **Pertama kali:** mulai game baru (posisi awal, 32 bidak terlihat), atur Side/Flip sesuai sisi
   yang ada di bawah, lalu ketuk **Calibrate**. (Bawaan sudah disetel untuk bidak Chess.com.)
5. Ketuk **Analyze now** atau tombol kamera. Panah hijau = terbaik, kuning = kedua, merah = ketiga.

Etika: pakai untuk analisis, latihan, dan lawan bot. Memakai engine di partai manusia
(terutama rated) melanggar aturan fair play situs catur dan dianggap curang.

## Cara kerja (singkat)

```
takeScreenshot ─► BoardDetector (cari kotak 8x8 dari 2 warna petak berselang-seling)
              ─► CellAnalyzer (tiap petak → siluet 32x32 + kecerahan isi)
              ─► TemplateSet (cocokkan siluet dengan templat hasil kalibrasi → jenis & warna bidak)
              ─► FEN (+ hak rok dari letak raja/benteng, diingat antar analisa)
              ─► Stockfish 11 via JNI (UCI, MultiPV 3, movetime sesuai Speed)
              ─► MarkerView (panah/kotak + % menang, rumus Lichess dari centipawn)
```

Kode pengolah gambar (`app/src/main/java/com/enginechess/core`) murni Kotlin tanpa API Android,
sudah diuji di JVM pada frame video contoh (posisi awal dan posisi tengah permainan terbaca benar,
juga saat gambar diperbesar ke 1080 px). Pembungkus Stockfish (`app/src/main/cpp/sf_core.cpp`) sudah
diuji di Linux (UCI, MultiPV, bestmove).

## Batasan yang perlu kamu tahu

- Kode UI/layanan Android (folder `service/`, `ui/`) belum bisa dikompilasi atau dijalankan di sini.
  Kalau ada error build atau perilaku aneh di HP, kirim pesan errornya dan akan saya perbaiki.
- En passant tidak dibaca (FEN memakai `-`). Hak rok dibaca dari posisi raja/benteng dan diingat
  selama game, jadi setelah rok manual yang terlewat bisa saja keliru sebentar.
- Papan harus terlihat penuh dan tidak tertutup. Tema papan dua warna rata (Chess.com, Lichess, dsb.)
  paling cocok; tema bergradasi/tekstur bisa gagal → pakai **Area**.
- Stockfish 11 (klasik, tanpa NNUE) dipakai karena sumbernya bisa dikompilasi sederhana
  tanpa file jaringan saraf; kekuatannya tetap level grandmaster. Versi lebih baru bisa
  dipasang belakangan dengan mengganti folder `cpp/stockfish` + file NNUE.
- Hanya arm64-v8a dan x86_64 (emulator). HP 32-bit lama tidak didukung.

## Lisensi

Stockfish: GPLv3 (lihat `app/src/main/cpp/stockfish/Copying.txt`). Karena itu project ini ikut
dibagikan dengan source-nya.


## Otak baru: Fast Checkmate (v1.2)
Pilih **Brain** di layar utama atau di panel mengambang: *Standard* (Stockfish biasa) atau *Fast Checkmate* (tujuan: menang secepat mungkin).
Cara kerja: Stockfish mencari 6 kandidat (MultiPV, kekuatan penuh). Mat paksa tercepat selalu dipilih. Jika belum ada mat, kandidat yang masih aman
(evaluasi tidak turun lebih dari 0,8-1,5 pion dari terbaik, dan tidak pernah memilih langkah yang membuat posisi kalah) diurutkan ulang
dengan bonus skak beruntun, tangkapan, dan tekanan ke petak di sekitar raja lawan (variasi dimainkan di papan). Level Elo diabaikan.
Kode: `core/FastCheckmate.kt` (dites di `tools/CoreSelfTest.kt`).

## Deteksi banyak tema bidak (v1.3)
Templat bawaan sekarang berisi bidak Chess.com (dari video) + **41 set bidak Lichess** (cburnett, merida, alpha, companion, california, cardinal, celtic,
chessnut, fantasy, gioco, governor, kosal, leipzig, maestro, mpchess, pixel, reillycraig, staunty, tatiana, anarcandy, dubrovny, letter, shapes, dan lain-lain).
Aplikasi memilih otomatis tema yang paling cocok dengan papan di layar (satu tema per papan, tidak dicampur), lalu membaca bidak.
Perbaikan lain: siluet bidak gelap besar (raja/kuda hitam) tidak lagi "terbalik" saat warna papan berbeda; warna bidak dihitung dari bagian dalam saja.
Hasil uji dengan 41 tema x 5 warna papan (brown, green, blue, purple, gray): 444 dari 451 posisi terbaca persis. Sisa kesalahan: bidak putih yang
nyaris sewarna dengan petak terang (mis. tema pirouetti di papan biru).
Tema di luar daftar (mis. tema 3D/kaca Chess.com selain default): jalankan **Calibrate** pada posisi awal, templat pribadi diprioritaskan.
Alat pembuat templat: `tools/theme_gen.py` (render) + `tools/ThemeTool.kt` (gen/eval).

## Tanpa Aksesibilitas (v1.4)
Izin **Aksesibilitas tidak dipakai lagi**. Sekarang:
- Jendela mengambang memakai izin **"Tampilkan di atas aplikasi lain"** (SYSTEM_ALERT_WINDOW).
- Potret layar memakai **MediaProjection** (dialog "mulai merekam layar" muncul setiap kali menekan Start; di Android 14+ memang wajib begitu).
  Layar hanya diambil satu bingkai setiap menekan Analyze; di antara itu tidak ada perekaman.
- Layanan berjalan sebagai layanan latar depan dengan notifikasi (ada tombol Stop). Tombol close (✕) di panel juga menghentikan semuanya.
- Konsekuensi: tombol volume tidak bisa lagi dipakai sebagai pintasan (itu hanya bisa lewat Aksesibilitas). Pengaturan "Volume buttons" dihapus;
  tombol di panel diganti pengalih Arrows/Squares.
