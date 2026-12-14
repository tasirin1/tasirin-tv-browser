package com.tasirin.tvbrowser

import com.tasirin.tvbrowser.data.LogikaSandi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogikaSandiTest {

    @Test
    fun kunciHostPersisTanpaPort() {
        assertEquals("192.168.0.1", LogikaSandi.kunciHost("http://192.168.0.1/#networkMap"))
        assertEquals("contoh.com", LogikaSandi.kunciHost("https://Contoh.com:8443/login"))
        assertNull(LogikaSandi.kunciHost("about:blank"))
        assertNull(LogikaSandi.kunciHost(null))
    }

    @Test
    fun tawarkanSimpanHanyaBilaBeda() {
        assertTrue(LogikaSandi.tawarkanSimpan("192.168.0.1", "", "rahasia", null, null))
        assertFalse(LogikaSandi.tawarkanSimpan("192.168.0.1", "", "rahasia", "", "rahasia"))
        assertTrue(LogikaSandi.tawarkanSimpan("192.168.0.1", "", "baru", "", "lama"))
        assertFalse(LogikaSandi.tawarkanSimpan("192.168.0.1", "", "", null, null))
        assertFalse(LogikaSandi.tawarkanSimpan(null, "", "rahasia", null, null))
    }

    @Test
    fun tawarkanIsiHanyaHostSamaKolomKosong() {
        assertTrue(LogikaSandi.tawarkanIsi("192.168.0.1", "rahasia", true))
        assertFalse(LogikaSandi.tawarkanIsi("192.168.0.1", "rahasia", false))
        assertFalse(LogikaSandi.tawarkanIsi("192.168.0.1", null, true))
        assertFalse(LogikaSandi.tawarkanIsi(null, "rahasia", true))
    }
}
