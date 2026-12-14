# AGENTS.md — tasirin-tv-browser

Browser web Android TV/STB, Kotlin satu modul, minSdk 23, targetSdk 34.

## Aturan repo

- UI Bahasa Indonesia, komentar kode Indonesia.
- Tanpa iklan, tanpa billing, tanpa SDK pelacak. Izin hanya INTERNET,
  ACCESS_NETWORK_STATE, WRITE_EXTERNAL_STORAGE (maxSdk 28).
- WebView sistem saja; jangan bawa mesin browser sendiri. Ringan untuk
  STB lama: hindari Compose dan library berat.
- Jangan install SDK/toolchain lokal; build penuh lewat GitHub Actions.
  Verifikasi lokal hanya baca/grep/parse XML.
- Commit gaya `feat:`/`fix:`/`docs:`/`chore:`. Satu maraton = satu versi
  rilis: kumpulkan perbaikan, rilis sekali di akhir (bump versi + tag
  `vX.Y.Z`, Release berisi tepat 1 APK).
- Perubahan kode wajib entri CHANGELOG (Keep a Changelog).
- Audit = baca-saja + temuan `file:baris` + level; perbaiki = akar masalah,
  patch minimal, build gagal didahulukan.
