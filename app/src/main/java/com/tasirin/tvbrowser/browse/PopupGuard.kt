package com.tasirin.tvbrowser.browse

import com.tasirin.tvbrowser.data.LogikaUrl
import com.tasirin.tvbrowser.data.Prefs

/**
 * Penjaga pengalihan/pop-up: lompatan ke domain lain hanya diblokir bila
 * TIDAK dipicu klik pengguna baru-baru ini, supaya login SSO/pembayaran
 * yang memang diklik tidak ikut terblokir.
 */
class PopupGuard(private val prefs: Prefs) {

    /** Waktu klik pengguna terakhir (pointer OK atau sentuhan asli). */
    @Volatile
    var waktuKlikTerakhir: Long = 0L

    fun catatKlikPengguna() {
        waktuKlikTerakhir = System.currentTimeMillis()
    }

    sealed class Keputusan {
        object Izinkan : Keputusan()
        data class Blokir(val domain: String, val url: String) : Keputusan()
    }

    fun nilai(urlTujuan: String, urlHalamanSekarang: String?): Keputusan {
        // Skema non-web (intent:, market:, dll.) tidak kita tangani di sini.
        if (!urlTujuan.startsWith("http://", true) &&
            !urlTujuan.startsWith("https://", true)
        ) {
            return Keputusan.Izinkan
        }
        // Redirect sesama host (mis. admin router / ke /index.htm) bukan
        // pop-up, jangan pernah ditelan penjaga.
        if (LogikaUrl.satuHost(urlTujuan, urlHalamanSekarang)) return Keputusan.Izinkan
        // Perangkat lokal/LAN (router dll.) selalu boleh, bukan pop-up.
        if (LogikaUrl.urlLokal(urlTujuan)) return Keputusan.Izinkan
        val domain = LogikaUrl.domainInduk(LogikaUrl.host(urlTujuan))
            ?: return Keputusan.Izinkan
        if (prefs.domainDiizinkan(domain)) return Keputusan.Izinkan
        if (prefs.domainDiblokir(domain)) return Keputusan.Blokir(domain, urlTujuan)
        if (LogikaUrl.satuDomain(urlTujuan, urlHalamanSekarang)) return Keputusan.Izinkan
        if (LogikaUrl.domainMesinCari(urlTujuan) || LogikaUrl.domainMesinCari(urlHalamanSekarang)) {
            return Keputusan.Izinkan
        }
        // Halaman pertama tab (belum ada halaman sekarang) selalu boleh.
        if (urlHalamanSekarang.isNullOrBlank() || urlHalamanSekarang == "about:blank") {
            return Keputusan.Izinkan
        }
        val sejakKlik = System.currentTimeMillis() - waktuKlikTerakhir
        if (sejakKlik in 0..JENDELA_KLIK_MS) return Keputusan.Izinkan
        return Keputusan.Blokir(domain, urlTujuan)
    }

    companion object {
        const val JENDELA_KLIK_MS = 1500L
    }
}
