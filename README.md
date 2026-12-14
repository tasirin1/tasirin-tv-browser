# Tasirin TV Browser

<p align="center"><img src="docs/logo.png" width="120" alt="Logo Tasirin TV Browser"></p>

Browser web untuk Android TV / STB (Android 6 ke atas), dirancang buat remote:
kursor pointer virtual digerakkan tombol arah D-pad, tombol OK untuk klik.
Tanpa iklan, tanpa langganan.

## Fitur

- **Pointer virtual** — tombol arah menggerakkan kursor, tahan untuk meluncur
  (makin lama makin cepat), mentok tepi atas/bawah halaman ikut digulir,
  OK menyuntikkan klik ke halaman. Ukuran & kecepatan bisa diatur.
- **Tab banyak** — satu tab satu WebView, tambah/tutup/ganti dari bar tab.
- **Layar awal** — baris kartu Bookmark & Riwayat, kolom alamat/pencarian.
- **Bookmark & riwayat** tersimpan lokal (Room), bintang di bilah alamat.
- **PopupGuard** — pengalihan ke domain lain yang tidak dipicu klik pengguna
  diblokir dan ditanyakan dulu: Selalu Izinkan / Izinkan Sekali / Selalu Blokir.
- **Video fullscreen** HTML5, **unduhan** lewat DownloadManager sistem,
  **upload berkas** dari web.
- Mesin pencari Google/Bing/DuckDuckGo, user-agent desktop, paksa HTTPS
  (opsional), cookie pihak ketiga bisa dimatikan, simpan riwayat bisa dimatikan.
- Mesin WebView bawaan sistem — ringan untuk STB lama.

## Pasang

Unduh APK dari [Releases](https://github.com/tasirin1/tasirin-tv-browser/releases),
lalu pasang di STB/TV (izinkan pasang dari sumber tidak dikenal bila diminta).

## Bangun sendiri

Build penuh lewat GitHub Actions (lihat `.github/workflows/build.yml`):
unit test logika murni + `assembleDebug`. Tag `vX.Y.Z` membuat GitHub Release
berisi satu APK.

## Lisensi

Open source. Ditulis ulang bersih dari nol; perilaku terinspirasi browser TV
pada umumnya, tanpa menyalin kode/aset aplikasi lain.
