package com.tasirin.tvbrowser.data

/**
 * Logika murni isi otomatis kata sandi — diuji unit test tanpa Android.
 * Kata sandi hanya per host persis (bukan domain induk): sandi router
 * 192.168.0.1 tidak pernah ditawarkan ke host lain, termasuk subdomain.
 */
object LogikaSandi {

    /** Kunci simpan = host persis huruf kecil; null bila URL tak terbaca. */
    fun kunciHost(url: String?): String? = LogikaUrl.host(url)

    /**
     * Tawarkan simpan sesudah pengguna menekan masuk: hanya bila ada
     * kata sandi terisi dan beda dari yang sudah tersimpan untuk host
     * ini (sama persis = tidak perlu ditanya lagi).
     */
    fun tawarkanSimpan(
        host: String?,
        namaPengguna: String,
        kataSandi: String,
        tersimpanNama: String?,
        tersimpanSandi: String?
    ): Boolean {
        if (host.isNullOrBlank() || kataSandi.isEmpty()) return false
        return !(namaPengguna == (tersimpanNama ?: "") && kataSandi == tersimpanSandi)
    }

    /**
     * Tawarkan isi saat halaman login host yang sama dibuka lagi: hanya
     * bila ada sandi tersimpan untuk host persis ini dan kolom sandi di
     * halaman masih kosong (jangan timpa ketikan pengguna).
     */
    fun tawarkanIsi(
        host: String?,
        tersimpanSandi: String?,
        kolomSandiKosong: Boolean
    ): Boolean =
        !host.isNullOrBlank() && !tersimpanSandi.isNullOrEmpty() && kolomSandiKosong
}
