package com.tasirin.tvbrowser.data

import java.net.URI
import java.net.URLEncoder

/** Logika murni alamat/pencarian/domain — diuji unit test tanpa Android. */
object LogikaUrl {

    private val MESIN_CARI = mapOf(
        "google" to "https://www.google.com/search?q=",
        "bing" to "https://www.bing.com/search?q=",
        "duckduckgo" to "https://duckduckgo.com/?q="
    )

    private val DOMAIN_LOKAL_ROUTER = setOf(
        "tplinkwifi.net", "tplinkrepeater.net", "routerlogin.net",
        "routerlogin.com", "myrouter.local", "fritz.box", "speedport.ip",
        "gateway.2wire.net", "setuprouter.com", "www.routerlogin.net"
    )

    private val DOMAIN_MESIN_CARI = setOf(
        "google.com", "bing.com", "duckduckgo.com", "baidu.com"
    )

    /** Ubah ketikan pengguna jadi URL: alamat langsung atau pencarian. */
    fun normalisasi(masukan: String, mesinCari: String): String {
        val teks = masukan.trim()
        if (teks.isEmpty()) return "about:blank"
        if (teks.startsWith("http://", true) || teks.startsWith("https://", true) ||
            teks.startsWith("about:", true)
        ) {
            return teks
        }
        // IP lokal / localhost / nama .local: perangkat LAN umumnya hanya
        // http (router, STB) — jangan dipaksa https.
        if (!teks.contains(' ') && (teks.contains('.') || teks.contains(':')) &&
            hostLokal(teks.substringBefore('/').substringBefore(':'))
        ) {
            return "http://$teks"
        }
        // Terlihat seperti domain (ada titik, tanpa spasi) → anggap alamat.
        if (!teks.contains(' ') && teks.contains('.') && !teks.startsWith(".")) {
            return "https://$teks"
        }
        val template = MESIN_CARI[mesinCari] ?: MESIN_CARI.getValue("google")
        return template + URLEncoder.encode(teks, "UTF-8")
    }

    /** Host dari URL, huruf kecil, tanpa port; null bila tidak terbaca. */
    fun host(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return try {
            URI(url).host?.lowercase()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Domain induk sederhana: dua label terakhir (mis. www.contoh.com → contoh.com).
     * Cukup untuk membedakan lompatan domain; bukan daftar public-suffix lengkap.
     */
    fun domainInduk(host: String?): String? {
        if (host.isNullOrBlank()) return null
        val bagian = host.split('.').filter { it.isNotEmpty() }
        if (bagian.size <= 2) return host
        // Domain dua tingkat umum Indonesia/Inggris: contoh.co.id → contoh.co.id.
        val ekor = bagian.takeLast(2).joinToString(".")
        return if (ekor in setOf("co.id", "or.id", "ac.id", "go.id", "co.uk", "com.au")) {
            bagian.takeLast(3).joinToString(".")
        } else {
            ekor
        }
    }

    /** True bila dua URL masih satu domain induk (subdomain dianggap sama). */
    fun satuDomain(urlA: String?, urlB: String?): Boolean {
        val a = domainInduk(host(urlA)) ?: return false
        val b = domainInduk(host(urlB)) ?: return false
        return a == b
    }

    fun domainMesinCari(url: String?): Boolean =
        domainInduk(host(url)) in DOMAIN_MESIN_CARI

    /** True bila host adalah alamat lokal/LAN (IP privat, loopback, .local). */
    fun hostLokal(host: String?): Boolean {
        val h = host?.lowercase()?.trim('[', ']') ?: return false
        if (h == "localhost" || h.endsWith(".local")) return true
        // Domain lokal router umum: hanya hidup di LAN, umumnya http saja.
        if (h in DOMAIN_LOKAL_ROUTER || DOMAIN_LOKAL_ROUTER.any { h.endsWith(".$it") }) {
            return true
        }
        // Host tanpa titik (nama perangkat LAN, mis. "router", "stb") = lokal.
        if (!h.contains('.')) return true
        val bagian = h.split('.')
        if (bagian.size != 4) return false
        val oktet = bagian.map { it.toIntOrNull() ?: return false }
        if (oktet.any { it !in 0..255 }) return false
        return oktet[0] == 10 || oktet[0] == 127 ||
            (oktet[0] == 192 && oktet[1] == 168) ||
            (oktet[0] == 172 && oktet[1] in 16..31) ||
            (oktet[0] == 169 && oktet[1] == 254)
    }

    /** True bila URL menunjuk perangkat lokal/LAN. */
    fun urlLokal(url: String?): Boolean = hostLokal(host(url))

    /** Naikkan http ke https; URL lokal/LAN dan URL lain dibiarkan. */
    fun paksaHttps(url: String): String =
        if (url.startsWith("http://", true) && !urlLokal(url)) {
            "https://" + url.substring(7)
        } else {
            url
        }
}
