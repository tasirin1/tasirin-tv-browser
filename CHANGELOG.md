# Changelog

Semua perubahan penting dicatat di sini. Format mengikuti
[Keep a Changelog](https://keepachangelog.com/id/1.1.0/).

## [Unreleased]

## [0.1.14] - 2026-12-14

### Added

- Isi otomatis kata sandi lokal: WebView lama tidak punya autofill
  berguna, jadi formulir login dideteksi sendiri (kolom
  `type=password`). Sesudah pengguna menekan masuk, ditawarkan simpan;
  nama pengguna + kata sandi disimpan terenkripsi AES-256-GCM dengan
  kunci Android Keystore, hanya per host persis, tidak pernah dikirim
  ke mana pun atau dicatat ke log. Bila enkripsi gagal, simpan ditolak
  (tidak ada teks polos). Halaman login host yang sama dibuka lagi:
  ditawarkan isi (atau hapus tersimpan). Pengaturan punya "Hapus semua
  kata sandi". Penangkapan lewat `evaluateJavascript` berkala, tanpa
  JavascriptInterface.

### Changed

- Kursor pointer virtual digambar ulang: panah modern halus vektor
  dengan bayangan lembut, isi putih tepi gelap kontras di latar terang
  maupun gelap, ukuran tetap mengikuti pengaturan.

## [0.1.13] - 2026-12-14

### Fixed

- Tangkapan layar STB pengguna v0.1.12: diagnostik akhir "Server
  menjawab error 403" (jalur dicoba otomatis `/`, `/index.htm`,
  `/login.htm`) dan error JS halaman akar tidak tampil, karena vonis
  akhir datang dari jalur HTTP error, bukan halaman kosong. Bukti akar
  final hilang tertimpa rantai cadangan. Kini diagnostik akhir apa pun
  untuk host lokal (halaman kosong, error HTTP, pengawas menggantung)
  wajib menyertakan error JS terakhir bila ada
  (`LogikaUrl.sisipanErrorJsLokal`). Rantai `.htm` tidak lagi
  mengaburkan: halaman akar kosong yang disertai error JS langsung
  divonis diagnostik kosong + error JS tanpa mencoba `.htm`
  (`LogikaUrl.jalurAdminSesudahKosong`); cadangan `.htm` hanya untuk
  akar kosong tanpa error JS sama sekali.

## [0.1.12] - 2026-12-14

### Fixed

- Koreksi pengguna: alamat admin routernya `http://192.168.0.1/#networkMap`
  (tangkapan layar HP), bukan `.htm`. Admin TP-Link WR820N adalah SPA satu
  halaman dengan rute hash; HTML akar 2240 byte kosong di WebView STB
  Android 6 karena JS SPA-nya gagal jalan, bukan pengalih `.htm`. Jalur
  `/index.htm`/`/login.htm` v0.1.11 dipertahankan sebagai cadangan umum
  admin lama lain, tetapi kemungkinan tidak menolong untuk router ini.
  Kini error konsol JS ditangkap lewat `onConsoleMessage` (level ERROR:
  pesan + sumber + baris, disimpan per muatan pengguna, tidak hilang
  tertimpa rantai jalur cadangan) dan ditampilkan di halaman diagnostik
  kosong sebagai bukti akar. Polyfill API runtime ringan
  (Object.assign, includes, startsWith/endsWith, Array.from) disuntik
  hanya untuk host lokal; jujur soal batasnya, polyfill tidak bisa
  menambal sintaks JS modern yang gagal parse. Bila errornya sintaks,
  diagnostik menyarankan membuka admin router dari HP. Pengaturan
  WebView yang membantu sudah ada sebelumnya: DOM storage, database,
  mixed content khusus lokal, cookie pihak ketiga lokal.

## [0.1.11] - 2026-12-14

### Fixed

- Diagnostik v0.1.10 di STB pengguna membuktikan pemeriksa kosong kini
  bekerja: `http://192.168.0.1/` selesai dimuat tetapi kosong (teks 0,
  unsur berisi 0, frame kosong 0, HTML 2240 byte, gateway terbaca
  192.168.0.1). Halaman akar admin lama isinya skrip pengalih yang gagal
  jalan di WebView Android 6, sedangkan `/index.htm` manual tampil utuh
  dan login TP-Link di HP sempurna. Kini halaman lokal jalur admin lama
  yang divonis kosong (atau gagal/error HTTP, mis. 404) dicoba otomatis
  berurutan sekali per jalur: `/` ke `/index.htm` lalu `/login.htm`,
  hanya host lokal, tidak pernah mundur/loop, bilah alamat mengikuti
  jalur yang tampil. Bila semua jalur kosong/gagal, diagnostik tetap
  muncul dan menyebutkan jalur yang sudah dicoba otomatis.

## [0.1.10] - 2026-12-14

### Fixed

- Ketik `tplinkwifi.net` di v0.1.9: bilah alamat sudah berubah ke
  192.168.0.1 (arahan gateway benar) tapi halaman tetap putih dan
  diagnostik tak muncul. Bukti pembanding: admin Tenda tampil utuh di
  v0.1.4 (UA desktop + cache normal), putih sejak v0.1.7 mengganti host
  lokal ke UA bawaan WebView STB tua + `LOAD_NO_CACHE`. Kini UA desktop
  + cache normal untuk semua host termasuk lokal. Pemeriksa halaman
  kosong lama juga terbukti tak bisa memvonis frameset: frame kosong
  dihitung unsur isi dan HTML frameset > 300 byte, jadi syarat kosong
  tak pernah tercapai, dan `evaluateJavascript` yang tak menjawab/null
  ditelan diam. Kini isi frame se-origin diperiksa rekursif, frame
  kosong tidak dihitung isi, vonis lokal tidak diselamatkan panjang
  HTML, evaluate yang tak menjawab dalam 2 detik atau menjawab rusak
  untuk host lokal jadi diagnostik, dan dua kali kosong beruntun baru
  divonis. Redirect sesama host (`/` ke `/index.htm`) ditegaskan lolos
  PopupGuard dan selesai redirect sesama host ikut menghentikan
  pengawas + memicu pemeriksa kosong.

## [0.1.9] - 2026-12-14

### Fixed

- Ronde ke-4 `tplinkwifi.net` masih "Opening..." putih sesudah 1 menit di
  v0.1.8 dan halaman error diagnostik tak pernah muncul. Akar terbukti
  dari kode: pengawas menggantung dibatalkan tanpa syarat oleh
  `onProgressChanged >= 100` dan `onPageFinished` URL apa pun — muatan
  yang "selesai" tapi putih (frameset admin lama gagal render) dan
  callback basi muatan sebelumnya membatalkannya, jadi pengawas tak
  pernah menembak. Kini pengawas hanya dibatalkan `onPageFinished` URL
  yang sedang diawasi atau muat baru (generasi muatan), progres 100
  tidak lagi membatalkannya, dan halaman selesai-tapi-kosong diperiksa
  isinya sesudah jeda render lalu ditampilkan sebagai error diagnostik.
  Jalur yang melewati `muat()` ditutup: `goBack`/`goForward` (tombol +
  Back remote) memeriksa entri riwayat — domain router lama dimuat
  ulang lewat arahan gateway + pengawas — dan redirect di
  `shouldOverrideUrlLoading` kini lewat `muat()`. Bilah alamat selalu
  langsung menampilkan tujuan akhir sejak Enter ditekan.

## [0.1.8] - 2026-12-14

### Fixed

- Ketik `tplinkwifi.net` masih menggantung "Opening..." di v0.1.7 padahal
  `http://192.168.0.1/index.htm` (admin Tenda) terbuka. Dua akar:
  (1) gateway dibaca dari `activeNetwork` — bila VPN aktif, itu jaringan
  VPN dan domain router diarahkan ke alamat ujung terowongan yang
  menggantung, bukan router sungguhan; kini semua jaringan diperiksa,
  VPN dilewati, Wi-Fi/Ethernet didahulukan. (2) Pengawas muatan
  menggantung tertipu progres basi: `webView.progress` masih 100 dari
  halaman sebelumnya selama muatan baru belum bergerak, dan bendera
  halaman error lama tak di-reset — pengawas diam saja. Kini progres
  dilacak per muatan dan di-reset tiap `muat()`, bendera error di-reset,
  dan tombol muat ulang lewat `muat()` (arahan + pengawas ikut jalan).

## [0.1.7] - 2026-12-14

### Fixed

- Halaman admin router lama (192.168.0.1 WR820N menggantung putih kosong,
  padahal LAN/http lokal lain seperti remote Download Manager terbuka):
  host lokal/LAN kini memakai user-agent bawaan WebView perangkat (bukan
  desktop Chrome 131 — halaman lama bisa menyajikan varian berbeda atau
  menggantung untuk UA modern) dan cache dimatikan khusus LAN
  (`LOAD_NO_CACHE`, subresource frame basi bisa menggantung muatan).
  Situs umum tetap UA desktop + cache normal.

## [0.1.6] - 2026-12-14

### Fixed

- Pengawas muatan menggantung kini benar-benar menembak: tenggat 20 detik
  dihitung dari muat pertama, `onPageStarted` redirect berantai (halaman
  admin router tplinkwifi.net yang masih menggantung di "Opening...") hanya
  memperbarui URL yang diawasi dan tidak lagi me-reset timer tanpa batas.
  Halaman error pengawas kini berisi diagnostik: URL awal, URL akhir,
  progres terakhir, dan gateway yang terbaca — membedakan gateway salah
  arah vs halaman routernya sendiri yang menggantung.

## [0.1.5] - 2026-12-14

### Fixed

- Error SSL situs umum (mis. dnsleaktest.com, error 3 SSL_UNTRUSTED di STB
  Android 6 bergudang CA tua) tidak lagi langsung dihentikan: kini dialog
  peringatan jelas berisi host, jenis error Bahasa Indonesia, dan risiko
  koneksi bisa disadap, dengan pilihan Lanjut/Batal. Lanjut diingat per
  host (SharedPreferences) supaya tak ditanya berulang; Batal menampilkan
  halaman error seperti sebelumnya. Tidak ada proceed diam-diam tanpa
  persetujuan pengguna, dan dialog SSL tidak dipotong pengawas menggantung.

## [0.1.4] - 2026-12-14

### Fixed

- Domain lokal router (tplinkwifi.net, routerlogin.net, fritz.box, dll.)
  tidak lagi diandalkan ke DNS: diarahkan langsung ke IP gateway jaringan
  aktif (Wi-Fi maupun kabel LAN, dibaca dari rute bawaan LinkProperties),
  cadangan 192.168.0.1 bila gateway tak terbaca. Bilah alamat menampilkan
  IP hasil arahan apa adanya. Nama router yang tak ter-resolve DNS di STB
  sebelumnya membuat muatan menggantung jadi halaman putih kosong.
- Pengawas muatan menggantung: halaman utama yang tidak selesai dalam
  20 detik kini dihentikan dan ditampilkan sebagai halaman error jelas
  (sebab dugaan, tombol Coba lagi, saran membuka IP router langsung),
  bukan putih kosong selamanya. Dialog login/SSL menunggu pengguna tidak
  dipotong pengawas; unduhan dan video tidak diganggu.

## [0.1.3] - 2026-12-14

### Fixed

- Kegagalan memuat halaman tidak lagi tampil putih kosong tanpa keterangan:
  `onReceivedError`/`onReceivedHttpError` kini menampilkan halaman error
  jelas (sebab, kode, URL, tombol Coba lagi). Untuk alamat lokal/router
  ditambah petunjuk mencoba IP router langsung (mis. 192.168.0.1) bila
  nama seperti tplinkwifi.net tidak ter-resolve DNS di jaringan itu.
- Login HTTP Basic Auth admin router lama kini didukung
  (`onReceivedHttpAuthRequest`): dialog nama pengguna/kata sandi, bukan
  berhenti di halaman 401 kosong.
- Error SSL perangkat LAN (sertifikat self-signed router) ditanyakan ke
  pengguna (Lanjut/Batal); situs umum tetap dihentikan dengan keterangan.
- Host lokal/LAN: mixed content diizinkan khusus LAN, wide-viewport/
  overview dimatikan supaya halaman admin lama berbasis frame tampil
  ukuran wajar, cookie pihak ketiga dipaksa nyala untuk sesi login router.

## [0.1.2] - 2026-12-14

### Fixed

- Domain lokal router (tplinkwifi.net, routerlogin.net, fritz.box, dll.)
  dan nama host LAN tanpa titik dibuka via http apa adanya, sama seperti
  IP lokal: tidak dipaksa https, tidak diblokir PopupGuard.

## [0.1.1] - 2026-12-14

### Fixed

- Kursor pointer sekarang bisa mengklik tombol UI dan bilah alamat:
  sentuhan palsu disuntikkan ke akar layar (hit-test menjangkau semua
  tombol), bukan hanya ke WebView.
- Alamat IP lokal/LAN (192.168.x.x, 10.x, 172.16-31.x, localhost, .local)
  dibuka via http apa adanya: tidak dipaksa https, tidak diblokir
  PopupGuard. Contoh: halaman router 192.168.0.1 kini terbuka.

## [0.1.0] - 2026-12-14

### Added

- Layar awal: kolom alamat/pencarian, baris kartu Bookmark & Riwayat (Room).
- Layar browsing landscape: bar tab (tambah/tutup/ganti, maks 10 tab),
  bilah alamat + bintang bookmark, tombol kembali/maju/muat ulang/beranda.
- Kursor pointer virtual D-pad: gerak tombol arah, tahan meluncur dengan
  akselerasi, gulir di tepi, OK = klik; ukuran & kecepatan bisa diatur.
- WebView sistem: JavaScript + DOM storage, zoom, wide viewport,
  user-agent desktop Chrome modern, cookie pihak ketiga, cache normal,
  upload berkas, video fullscreen, unduhan via DownloadManager.
- PopupGuard: blokir pengalihan domain lain tanpa klik pengguna, panel izin
  per domain (Selalu Izinkan / Izinkan Sekali / Selalu Blokir).
- Pengaturan: mesin pencari (Google/Bing/DuckDuckGo), ukuran & kecepatan
  pointer, simpan riwayat, paksa HTTPS, cookie pihak ketiga.
- Logo globe biru + panah kursor (adaptive icon + mipmap fallback).
- minSdk 23 (Android 6, STB B860H), targetSdk 34. Tanpa iklan/billing.
