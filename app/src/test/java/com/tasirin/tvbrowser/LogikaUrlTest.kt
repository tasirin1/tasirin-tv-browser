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
    fun mesinCariDikenali() {
        assertTrue(LogikaUrl.domainMesinCari("https://www.google.com/search?q=x"))
        assertFalse(LogikaUrl.domainMesinCari("https://contoh.com"))
    }
}
