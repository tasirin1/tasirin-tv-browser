package com.tasirin.tvbrowser

import com.tasirin.tvbrowser.data.LogikaUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogikaUrlTest {

    @Test
    fun alamatLangsung() {
        assertEquals("https://contoh.com", LogikaUrl.normalisasi("contoh.com", "google"))
        assertEquals(
            "https://contoh.com/x",
            LogikaUrl.normalisasi("https://contoh.com/x", "google")
        )
    }

    @Test
    fun kataJadiPencarian() {
        assertEquals(
            "https://www.google.com/search?q=halo+dunia",
            LogikaUrl.normalisasi("halo dunia", "google")
        )
        assertTrue(LogikaUrl.normalisasi("halo", "duckduckgo").startsWith("https://duckduckgo.com/"))
        assertTrue(LogikaUrl.normalisasi("halo", "bing").contains("bing.com"))
    }

    @Test
    fun satuDomainSubdomain() {
        assertTrue(LogikaUrl.satuDomain("https://www.contoh.com/a", "https://contoh.com/b"))
        assertFalse(LogikaUrl.satuDomain("https://contoh.com", "https://lain.com"))
        assertTrue(LogikaUrl.satuDomain("https://www.contoh.co.id", "https://contoh.co.id"))
    }

    @Test
    fun paksaHttps() {
        assertEquals("https://contoh.com", LogikaUrl.paksaHttps("http://contoh.com"))
        assertEquals("https://contoh.com", LogikaUrl.paksaHttps("https://contoh.com"))
    }

    @Test
    fun ipLokalHttpApaAdanya() {
        assertEquals("http://192.168.0.1", LogikaUrl.normalisasi("192.168.0.1", "google"))
        assertEquals(
            "http://192.168.0.1:8080/admin",
            LogikaUrl.normalisasi("192.168.0.1:8080/admin", "google")
        )
        assertEquals("http://10.0.0.5", LogikaUrl.normalisasi("10.0.0.5", "google"))
        assertEquals("http://172.16.0.1", LogikaUrl.normalisasi("172.16.0.1", "google"))
        assertEquals("http://localhost:8080", LogikaUrl.normalisasi("localhost:8080", "google"))
        // IP publik tetap https.
        assertEquals("https://8.8.8.8", LogikaUrl.normalisasi("8.8.8.8", "google"))
        assertTrue(LogikaUrl.hostLokal("192.168.1.1"))
        assertFalse(LogikaUrl.hostLokal("contoh.com"))
        assertFalse(LogikaUrl.hostLokal("172.32.0.1"))
        assertEquals(
            "http://tplinkwifi.net",
            LogikaUrl.normalisasi("tplinkwifi.net", "google")
        )
        assertEquals(
            "http://routerlogin.net",
            LogikaUrl.normalisasi("routerlogin.net", "google")
        )
        assertEquals(
            "http://tplinkwifi.net",
            LogikaUrl.paksaHttps("http://tplinkwifi.net")
        )
    }

    @Test
    fun paksaHttpsLewatiLokal() {
        assertEquals(
            "http://192.168.0.1",
            LogikaUrl.paksaHttps("http://192.168.0.1")
        )
        assertEquals("https://contoh.com", LogikaUrl.paksaHttps("http://contoh.com"))
    }

    @Test
    fun pesanErrorJelas() {
        // -2 = ERROR_HOST_LOOKUP (DNS), dugaan utama tplinkwifi.net putih.
        assertTrue(LogikaUrl.pesanError(-2).contains("DNS"))
        assertTrue(LogikaUrl.pesanError(-6).contains("menyambung"))
        assertTrue(LogikaUrl.pesanError(-8).contains("timeout"))
        assertTrue(LogikaUrl.pesanError(-99).contains("-99"))
    }

    @Test
    fun htmlErrorBerisiSebabDanPetunjukLokal() {
        val html = LogikaUrl.htmlError(
            "http://tplinkwifi.net", "Halaman gagal dibuka", "DNS gagal"
        )
        assertTrue(html.contains("Halaman gagal dibuka"))
        assertTrue(html.contains("DNS gagal"))
        assertTrue(html.contains("192.168.0.1"))
        assertTrue(html.contains("Coba lagi"))
        // Situs umum tidak diberi petunjuk router.
        val umum = LogikaUrl.htmlError("https://contoh.com", "Gagal", "x")
        assertFalse(umum.contains("192.168.0.1"))
        // URL jahat tidak bisa menyuntik HTML.
        val jahat = LogikaUrl.htmlError(
            "http://x/\"><script>alert(1)</script>", "Gagal", "x"
        )
        assertFalse(jahat.contains("<script>"))
    }

    @Test
    fun domainRouterDiarahkanKeGateway() {
        // Gateway terbaca: nama router diganti IP gateway, path dipertahankan.
        assertEquals(
            "http://192.168.0.1/",
            LogikaUrl.arahkanDomainRouter("http://tplinkwifi.net/", "192.168.0.1")
        )
        assertEquals(
            "http://192.168.1.1/admin?x=1",
            LogikaUrl.arahkanDomainRouter(
                "http://routerlogin.net/admin?x=1", "192.168.1.1"
            )
        )
        // https ke router tetap diturunkan http ke gateway.
        assertEquals(
            "http://10.0.0.1/",
            LogikaUrl.arahkanDomainRouter("https://fritz.box/", "10.0.0.1")
        )
        // Subdomain domain router ikut diarahkan, port dipertahankan.
        assertEquals(
            "http://192.168.0.1:8080/",
            LogikaUrl.arahkanDomainRouter(
                "http://www.tplinkwifi.net:8080/", "192.168.0.1"
            )
        )
    }

    @Test
    fun domainRouterCadanganBilaGatewayTakTerbaca() {
        assertEquals(
            "http://192.168.0.1/",
            LogikaUrl.arahkanDomainRouter("http://tplinkwifi.net/", null)
        )
        // Gateway tak valid / IP publik tidak dipakai, jatuh ke cadangan.
        assertEquals(
            "http://192.168.0.1/",
            LogikaUrl.arahkanDomainRouter("http://tplinkwifi.net/", "8.8.8.8")
        )
        assertEquals(
            "http://192.168.0.1/",
            LogikaUrl.arahkanDomainRouter("http://tplinkwifi.net/", "0.0.0.0")
        )
        assertFalse(LogikaUrl.ipGatewayValid("192.168.0.0"))
        assertFalse(LogikaUrl.ipGatewayValid("bukan-ip"))
        assertTrue(LogikaUrl.ipGatewayValid("172.16.0.1"))
    }

    @Test
    fun urlBukanDomainRouterTakDiubah() {
        assertEquals(
            "https://google.com/",
            LogikaUrl.arahkanDomainRouter("https://google.com/", "192.168.0.1")
        )
        assertEquals(
            "http://192.168.0.1/",
            LogikaUrl.arahkanDomainRouter("http://192.168.0.1/", "192.168.1.1")
        )
        assertTrue(LogikaUrl.domainRouter("tplinkwifi.net"))
        assertFalse(LogikaUrl.domainRouter("contoh.com"))
    }

    @Test
    fun ketikanTplinkwifiSampaiKeGateway() {
        // Rantai persis bilah alamat/layar awal: normalisasi lalu arahan.
        fun rantai(ketikan: String, gateway: String?) =
            LogikaUrl.arahkanDomainRouter(
                LogikaUrl.normalisasi(ketikan, "google"), gateway
            )
        assertEquals("http://192.168.0.1/", rantai("tplinkwifi.net", "192.168.0.1"))
        assertEquals("http://192.168.0.1/", rantai("www.tplinkwifi.net", "192.168.0.1"))
        assertEquals("http://192.168.0.1/", rantai("TPLINKWIFI.NET", "192.168.0.1"))
        assertEquals("http://192.168.0.1/", rantai("http://tplinkwifi.net", null))
        assertEquals("http://192.168.0.1/", rantai("https://tplinkwifi.net/", null))
    }

    @Test
    fun pesanErrorSslJelas() {
        assertTrue(LogikaUrl.pesanErrorSsl(3).contains("tidak dipercaya"))
        assertTrue(LogikaUrl.pesanErrorSsl(1).contains("kedaluwarsa"))
        assertTrue(LogikaUrl.pesanErrorSsl(2).contains("tidak cocok"))
        assertTrue(LogikaUrl.pesanErrorSsl(99).contains("99"))
    }

    @Test
    fun redirectSesamaHostLokalDikenali() {
        // Admin router / ke /index.htm: satu host, jangan ditelan penjaga.
        assertTrue(LogikaUrl.satuHost("http://192.168.0.1/index.htm", "http://192.168.0.1/"))
        assertFalse(LogikaUrl.satuHost("http://192.168.0.1/", "http://192.168.1.1/"))
        assertFalse(LogikaUrl.satuHost("https://contoh.com/", null))
    }

    @Test
    fun framesetLokalKosongDivonisKosong() {
        // Frameset admin gagal render: teks 0, frame ada tapi kosong,
        // HTML frameset jauh di atas 300 byte. Pemeriksa lama menuntut
        // unsur 0 dan HTML < 300 sehingga tak pernah memvonis ini.
        assertTrue(LogikaUrl.halamanKosong(
            lokal = true, teks = 0, unsurIsi = 0, frameKosong = 3, html = 1200
        ))
        // Frame yang benar-benar berisi teks bukan halaman kosong.
        assertFalse(LogikaUrl.halamanKosong(
            lokal = true, teks = 120, unsurIsi = 0, frameKosong = 1, html = 1200
        ))
        assertFalse(LogikaUrl.halamanKosong(
            lokal = true, teks = 0, unsurIsi = 2, frameKosong = 0, html = 1200
        ))
        // Situs umum tetap konservatif: HTML besar tanpa teks belum divonis.
        assertFalse(LogikaUrl.halamanKosong(
            lokal = false, teks = 0, unsurIsi = 0, frameKosong = 0, html = 5000
        ))
        assertTrue(LogikaUrl.halamanKosong(
            lokal = false, teks = 0, unsurIsi = 0, frameKosong = 0, html = 100
        ))
    }

    @Test
    fun jalurAdminLamaBerurutanTanpaLoop() {
        // Akar "/" kosong (skrip pengalih gagal di WebView tua) -> index,
        // index kosong -> login, login kosong -> berhenti (diagnostik).
        assertEquals(
            "http://192.168.0.1/index.htm",
            LogikaUrl.jalurAdminBerikutnya("http://192.168.0.1/", emptySet())
        )
        assertEquals(
            "http://192.168.0.1/login.htm",
            LogikaUrl.jalurAdminBerikutnya(
                "http://192.168.0.1/index.htm", setOf("/")
            )
        )
        assertEquals(
            null,
            LogikaUrl.jalurAdminBerikutnya(
                "http://192.168.0.1/login.htm", setOf("/", "/index.htm")
            )
        )
        // Jalur yang sudah dicoba dilewati, tidak pernah mundur.
        assertEquals(
            "http://192.168.0.1/login.htm",
            LogikaUrl.jalurAdminBerikutnya(
                "http://192.168.0.1/", setOf("/index.htm")
            )
        )
        assertEquals(
            null,
            LogikaUrl.jalurAdminBerikutnya(
                "http://192.168.0.1/index.htm", setOf("/login.htm")
            )
        )
        // Port dipertahankan, query lama dibuang.
        assertEquals(
            "http://192.168.0.1:8080/index.htm",
            LogikaUrl.jalurAdminBerikutnya(
                "http://192.168.0.1:8080/?x=1", emptySet()
            )
        )
        // Situs umum dan jalur lokal bukan admin tidak disentuh.
        assertEquals(
            null,
            LogikaUrl.jalurAdminBerikutnya("https://contoh.com/", emptySet())
        )
        assertEquals(
            null,
            LogikaUrl.jalurAdminBerikutnya(
                "http://192.168.0.100:8080/remote", emptySet()
            )
        )
    }

    @Test
    fun formatErrorJsUntukDiagnostik() {
        // Pesan + sumber + baris, persis bukti akar SPA admin yang putih.
        assertEquals(
            "Uncaught SyntaxError: Unexpected token . (http://192.168.0.1/js/app.js:1)",
            LogikaUrl.formatErrorJs(
                "Uncaught SyntaxError: Unexpected token .",
                "http://192.168.0.1/js/app.js", 1
            )
        )
        assertEquals(
            "Error biasa",
            LogikaUrl.formatErrorJs("  Error biasa  ", null, 0)
        )
        assertEquals(null, LogikaUrl.formatErrorJs("", "app.js", 3))
        assertEquals(null, LogikaUrl.formatErrorJs(null, null, 0))
        // Pesan raksasa dipotong supaya diagnostik tetap terbaca.
        val panjang = LogikaUrl.formatErrorJs("x".repeat(1000), null, 0)!!
        assertTrue(panjang.length <= 400)
        assertTrue(panjang.endsWith("..."))
    }

    @Test
    fun saranHalamanKosongJujurSoalSintaksModern() {
        // Error sintaks = bukti JS terlalu modern, sarankan buka dari HP.
        val sintaks = LogikaUrl.saranHalamanKosongLokal(
            "Uncaught SyntaxError: Unexpected token . (app.js:1)"
        )
        assertTrue(sintaks.contains("terlalu modern"))
        assertTrue(sintaks.contains("dari HP"))
        // Tanpa error sintaks, saran tidak mengklaim kepastian.
        val belum = LogikaUrl.saranHalamanKosongLokal(null)
        assertTrue(belum.contains("kemungkinan"))
    }

    @Test
    fun errorJsTidakHilangDariDiagnostikAkhir() {
        val error = "Uncaught SyntaxError: Unexpected token . (app.js:1)"
        // Diagnostik akhir lokal (kosong/HTTP/pengawas) menyertakan error JS.
        assertEquals(
            " Error JS terakhir: $error",
            LogikaUrl.sisipanErrorJsLokal("http://192.168.0.1/login.htm", error)
        )
        // Tanpa error JS tidak ada sisipan; situs umum tidak disisipi.
        assertEquals("", LogikaUrl.sisipanErrorJsLokal("http://192.168.0.1/", null))
        assertEquals("", LogikaUrl.sisipanErrorJsLokal("https://contoh.com/", error))
        assertTrue(LogikaUrl.errorJsSintaks(error))
        assertFalse(LogikaUrl.errorJsSintaks("TypeError: x is not a function"))
        assertFalse(LogikaUrl.errorJsSintaks(null))
    }

    @Test
    fun akarKosongDenganErrorJsTidakCobaHtm() {
        val sintaks = "Uncaught SyntaxError: Unexpected token . (app.js:1)"
        // Akar kosong + error JS: sebab terbukti, langsung diagnostik.
        assertEquals(
            null,
            LogikaUrl.jalurAdminSesudahKosong(
                "http://192.168.0.1/", emptySet(), sintaks
            )
        )
        // Error JS non-sintaks pun menahan rantai .htm.
        assertEquals(
            null,
            LogikaUrl.jalurAdminSesudahKosong(
                "http://192.168.0.1/", emptySet(), "TypeError: gagal"
            )
        )
        // Akar kosong tanpa error JS: cadangan .htm tetap jalan.
        assertEquals(
            "http://192.168.0.1/index.htm",
            LogikaUrl.jalurAdminSesudahKosong(
                "http://192.168.0.1/", emptySet(), null
            )
        )
    }

    @Test
    fun mesinCariDikenali() {
        assertTrue(LogikaUrl.domainMesinCari("https://www.google.com/search?q=x"))
        assertFalse(LogikaUrl.domainMesinCari("https://contoh.com"))
    }
}
