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

    /** True bila dua URL satu host persis (redirect sesama host, mis. / ke /index.htm). */
    fun satuHost(urlA: String?, urlB: String?): Boolean {
        val a = host(urlA) ?: return false
        val b = host(urlB) ?: return false
        return a == b
    }

    /**
     * Vonis halaman selesai-tapi-putih dari hasil pemeriksaan isi dokumen.
     * [teks] = panjang teks terlihat (dokumen utama + frame se-origin),
     * [unsurIsi] = unsur yang benar-benar berisi (video/canvas/gambar/
     * frame berteks), [frameKosong] = frame yang ada tapi isinya kosong,
     * [html] = panjang HTML dokumen utama.
     *
     * Frameset admin lama yang gagal render punya frame + HTML > 300 byte
     * walau layarnya putih total, jadi untuk host lokal frame kosong tidak
     * dihitung isi dan panjang HTML tidak menyelamatkannya. Situs umum
     * tetap konservatif (hanya HTML nyaris kosong) supaya aplikasi web
     * yang lambat menggambar tidak diganti halaman error.
     */
    fun halamanKosong(
        lokal: Boolean, teks: Int, unsurIsi: Int, frameKosong: Int, html: Int
    ): Boolean {
        if (teks > 0 || unsurIsi > 0) return false
        return if (lokal) true else html < 300
    }

    /** True bila URL menunjuk perangkat lokal/LAN. */
    fun urlLokal(url: String?): Boolean = hostLokal(host(url))

    /** Jalur (path) URL, "/" bila kosong/tak terbaca. */
    fun jalur(url: String?): String {
        if (url.isNullOrBlank()) return "/"
        return try {
            URI(url).rawPath?.takeIf { it.isNotEmpty() } ?: "/"
        } catch (e: Exception) {
            "/"
        }
    }

    // Jalur umum halaman admin router lama, urut dari akar, sebagai
    // cadangan umum saja. Koreksi pengguna 2026-12-14: admin TP-Link
    // WR820N bukan .htm melainkan SPA satu halaman rute hash
    // (http://192.168.0.1/#networkMap); HTML akar 2240 byte kosong di
    // WebView STB Android 6 karena JS SPA-nya gagal jalan, jadi jalur
    // .htm kemungkinan tidak menolong untuk router itu. Tetap dipertahankan
    // untuk admin lama lain yang memang memakai .htm.
    val JALUR_ADMIN_LAMA = listOf("/", "/index.htm", "/login.htm")

    /**
     * Jalur admin lama berikutnya yang belum dicoba untuk [url] lokal yang
     * kosong/gagal, atau null bila bukan host lokal, jalurnya bukan jalur
     * admin lama, atau semua jalur sesudahnya sudah dicoba. Hanya maju
     * mengikuti urutan [JALUR_ADMIN_LAMA] (tidak pernah mundur/loop), dan
     * query/fragment lama dibuang. Port eksplisit dipertahankan.
     */
    fun jalurAdminBerikutnya(url: String, sudahDicoba: Set<String>): String? {
        if (!urlLokal(url)) return null
        val uri = try {
            URI(url)
        } catch (e: Exception) {
            return null
        }
        val hostUrl = uri.host ?: return null
        val path = uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
        val posisi = JALUR_ADMIN_LAMA.indexOf(path)
        if (posisi < 0) return null
        val dicoba = sudahDicoba + path
        val berikut = JALUR_ADMIN_LAMA.drop(posisi + 1)
            .firstOrNull { it !in dicoba } ?: return null
        val skema = uri.scheme?.lowercase() ?: "http"
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return "$skema://$hostUrl$port$berikut"
    }

    /**
     * Format satu error konsol JS untuk diagnostik: pesan + sumber + baris.
     * Null bila pesan kosong. Dibatasi panjangnya supaya halaman error
     * tetap terbaca di TV dan pesan raksasa tidak menenggelamkan sebab lain.
     */
    fun formatErrorJs(pesan: String?, sumber: String?, baris: Int): String? {
        val inti = pesan?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val lokasi = when {
            !sumber.isNullOrBlank() && baris > 0 -> " ($sumber:$baris)"
            !sumber.isNullOrBlank() -> " ($sumber)"
            baris > 0 -> " (baris $baris)"
            else -> ""
        }
        val utuh = inti + lokasi
        return if (utuh.length <= 400) utuh else utuh.take(397) + "..."
    }

    /** True bila error JS adalah error sintaks (bukti skrip terlalu modern). */
    fun errorJsSintaks(errorJs: String?): Boolean {
        val e = errorJs?.lowercase() ?: return false
        return listOf(
            "syntaxerror", "unexpected token", "unexpected identifier",
            "unexpected reserved", "invalid or unexpected"
        ).any { it in e }
    }

    /**
     * Sisipan error JS untuk diagnostik akhir host lokal. Diagnostik
     * akhir apa pun (halaman kosong, error HTTP, pengawas menggantung)
     * wajib menyertakannya bila ada: bukti akar halaman SPA admin yang
     * putih tidak boleh hilang tertimpa vonis akhir rantai cadangan
     * (bukti perangkat v0.1.12: vonis akhir 403 /login.htm, error JS
     * halaman akar tidak tampil). Situs umum tidak disisipi.
     */
    fun sisipanErrorJsLokal(url: String?, errorJs: String?): String {
        if (!urlLokal(url) || errorJs.isNullOrBlank()) return ""
        return " Error JS terakhir: $errorJs"
    }

    /**
     * Jalur admin cadangan sesudah halaman lokal divonis kosong. Bila
     * halaman akar kosong DAN ada error JS (apalagi sintaks), sebabnya
     * sudah terbukti di akar: langsung diagnostik kosong + error JS,
     * jangan coba .htm yang hanya mengaburkan bukti (rantai .htm
     * v0.1.12 berakhir 403 dan error JS akar hilang dari vonis akhir).
     * Cadangan .htm hanya untuk akar kosong tanpa error JS sama sekali.
     */
    fun jalurAdminSesudahKosong(
        url: String, sudahDicoba: Set<String>, errorJs: String?
    ): String? {
        if (!errorJs.isNullOrBlank()) return null
        return jalurAdminBerikutnya(url, sudahDicoba)
    }

    /**
     * Saran jujur untuk halaman lokal yang tampil kosong. Error sintaks JS
     * (mis. "Unexpected token") adalah bukti skrip admin memakai sintaks
     * yang tidak dikenal WebView STB lama; itu tidak bisa ditambal polyfill
     * (polyfill hanya menambah API runtime, bukan sintaks baru), jadi jalan
     * yang masuk akal membuka admin dari HP. Tanpa error sintaks, sebabnya
     * belum terbukti dan saran tidak boleh mengklaim kepastian.
     */
    fun saranHalamanKosongLokal(errorJs: String?): String {
        return if (errorJsSintaks(errorJs)) {
            "Error JS di atas menunjukkan skrip admin router memakai " +
                "sintaks yang terlalu modern untuk WebView STB ini; itu " +
                "tidak bisa ditambal dari browser. Buka halaman admin " +
                "router ini dari HP saja."
        } else {
            "Kalau halaman admin ini tampil normal di HP, kemungkinan " +
                "skripnya terlalu modern untuk WebView STB ini; buka dari " +
                "HP saja untuk mengaturnya."
        }
    }

    /** True bila host adalah domain lokal router yang dikenal. */
    fun domainRouter(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return h in DOMAIN_LOKAL_ROUTER || DOMAIN_LOKAL_ROUTER.any { h.endsWith(".$it") }
    }

    /** True bila teks adalah alamat IPv4 privat/loopback yang masuk akal jadi gateway. */
    fun ipGatewayValid(ip: String?): Boolean {
        if (ip.isNullOrBlank()) return false
        val bagian = ip.split('.')
        if (bagian.size != 4) return false
        val oktet = bagian.map { it.toIntOrNull() ?: return false }
        if (oktet.any { it !in 0..255 }) return false
        // 0.0.0.0 dan alamat jaringan/broadcast bukan gateway.
        if (oktet[3] == 0 || oktet[3] == 255) return false
        return hostLokal(ip)
    }

    /**
     * Domain lokal router (tplinkwifi.net dll.) jangan diandalkan ke DNS:
     * nama itu hanya ter-resolve bila DNS jaringan mengenalnya, di STB lain
     * muatannya menggantung jadi halaman putih. Arahkan langsung ke IP
     * gateway jaringan saat ini; bila gateway tak terbaca, cadangan
     * 192.168.0.1. Skema dipaksa http (admin router umumnya http saja),
     * path/query/fragment dipertahankan, port eksplisit dipertahankan.
     * URL lain dikembalikan apa adanya.
     */
    fun arahkanDomainRouter(url: String, gateway: String?): String {
        val hostUrl = host(url) ?: return url
        if (!domainRouter(hostUrl)) return url
        val ip = if (ipGatewayValid(gateway)) gateway!! else "192.168.0.1"
        val uri = try {
            URI(url)
        } catch (e: Exception) {
            return url
        }
        val port = if (uri.port > 0) ":${uri.port}" else ""
        val path = uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
        val query = uri.rawQuery?.let { "?$it" } ?: ""
        val fragment = uri.rawFragment?.let { "#$it" } ?: ""
        return "http://$ip$port$path$query$fragment"
    }

    /** Naikkan http ke https; URL lokal/LAN dan URL lain dibiarkan. */
    fun paksaHttps(url: String): String =
        if (url.startsWith("http://", true) && !urlLokal(url)) {
            "https://" + url.substring(7)
        } else {
            url
        }

    /**
     * Penjelasan Bahasa Indonesia untuk kode error WebView
     * (WebViewClient.ERROR_*). Kode tak dikenal tetap ditampilkan apa adanya
     * supaya kegagalan tidak pernah jadi halaman putih tanpa keterangan.
     */
    fun pesanError(kode: Int): String = when (kode) {
        -2 -> "Alamat tidak ditemukan (DNS gagal). Nama host tidak ter-resolve " +
            "di jaringan ini."
        -6 -> "Tidak bisa menyambung ke server (koneksi ditolak/gagal)."
        -7 -> "Koneksi terputus di tengah jalan."
        -8 -> "Waktu habis menunggu server menjawab (timeout)."
        -10 -> "Skema alamat tidak didukung."
        -11 -> "Sertifikat SSL bermasalah."
        -12 -> "Alamat tidak valid."
        -13 -> "Berkas tidak ditemukan di server."
        -14 -> "Terlalu banyak pengalihan (redirect loop)."
        -15 -> "Terlalu banyak permintaan, coba lagi nanti."
        -1 -> "Error tidak dikenal dari WebView."
        else -> "Error WebView kode $kode."
    }

    /**
     * Penjelasan Bahasa Indonesia untuk kode error SSL
     * (SslError.SSL_*): 0 belum valid, 1 kedaluwarsa, 2 nama host tidak
     * cocok, 3 tidak tepercaya, 4 tanggal tidak valid, 5 otoritas tidak
     * tepercaya. Di STB Android 6 gudang CA tua, kode 3/5 umum untuk situs
     * modern — pengguna yang memutuskan lanjut, bukan diam-diam diteruskan.
     */
    fun pesanErrorSsl(kode: Int): String = when (kode) {
        0 -> "Sertifikat belum berlaku (tanggal mulai di masa depan)."
        1 -> "Sertifikat sudah kedaluwarsa."
        2 -> "Nama host tidak cocok dengan sertifikat."
        3 -> "Sertifikat tidak dipercaya perangkat ini (gudang sertifikat " +
            "STB lama mungkin sudah tua)."
        4 -> "Tanggal sertifikat tidak valid."
        5 -> "Otoritas penerbit sertifikat tidak dipercaya perangkat ini."
        else -> "Error SSL kode $kode."
    }

    private fun lolosHtml(teks: String): String = teks
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;")

    /**
     * Halaman error yang jelas (judul, sebab, kode, URL, tombol coba lagi)
     * menggantikan halaman putih kosong saat pemuatan gagal. Untuk host
     * lokal/router ditambah petunjuk mencoba alamat IP-nya langsung,
     * karena nama seperti tplinkwifi.net hanya ter-resolve bila DNS
     * jaringan mengenalnya.
     */
    fun htmlError(url: String, judul: String, rincian: String): String {
        val urlAman = lolosHtml(url)
        val petunjukLokal = if (urlLokal(url)) {
            "<p>Ini alamat lokal/router. Kalau nama host-nya tidak " +
                "ter-resolve, coba buka alamat IP router langsung, " +
                "mis. <b>192.168.0.1</b> atau <b>192.168.1.1</b>.</p>"
        } else {
            ""
        }
        return """
            <!DOCTYPE html><html lang="id"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>${lolosHtml(judul)}</title>
            <style>body{font-family:sans-serif;background:#10233f;color:#eaf2ff;
            padding:48px;line-height:1.5}h1{font-size:28px}
            code{word-break:break-all;color:#9fc3ff}
            a{display:inline-block;margin-top:16px;padding:12px 28px;
            background:#1e88e5;color:#fff;border-radius:8px;
            text-decoration:none;font-size:18px}</style></head>
            <body><h1>${lolosHtml(judul)}</h1>
            <p>${lolosHtml(rincian)}</p>
            <p><code>$urlAman</code></p>
            $petunjukLokal
            <a href="$urlAman">Coba lagi</a>
            </body></html>
        """.trimIndent()
    }
}
