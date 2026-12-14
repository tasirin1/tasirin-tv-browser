package com.tasirin.tvbrowser.data

import android.content.Context
import androidx.preference.PreferenceManager

/** Pembungkus SharedPreferences pengaturan + aturan domain PopupGuard. */
class Prefs(context: Context) {
    private val sp = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    val mesinCari: String get() = sp.getString("mesin_cari", "google") ?: "google"
    val ukuranPointer: Int get() = sp.getInt("ukuran_pointer", 5).coerceIn(3, 12)
    val kecepatanPointer: Int get() = sp.getInt("kecepatan_pointer", 5).coerceIn(1, 10)
    val simpanRiwayat: Boolean get() = sp.getBoolean("simpan_riwayat", true)
    val paksaHttps: Boolean get() = sp.getBoolean("paksa_https", false)
    val cookiePihakKetiga: Boolean get() = sp.getBoolean("cookie_pihak_ketiga", true)

    fun domainDiizinkan(domain: String): Boolean =
        sp.getStringSet(KUNCI_IZIN, emptySet())?.contains(domain) == true

    fun domainDiblokir(domain: String): Boolean =
        sp.getStringSet(KUNCI_BLOKIR, emptySet())?.contains(domain) == true

    fun izinkanDomain(domain: String) {
        val izin = (sp.getStringSet(KUNCI_IZIN, emptySet()) ?: emptySet()).toMutableSet()
        val blokir = (sp.getStringSet(KUNCI_BLOKIR, emptySet()) ?: emptySet()).toMutableSet()
        izin.add(domain)
        blokir.remove(domain)
        sp.edit().putStringSet(KUNCI_IZIN, izin).putStringSet(KUNCI_BLOKIR, blokir).apply()
    }

    fun blokirDomain(domain: String) {
        val izin = (sp.getStringSet(KUNCI_IZIN, emptySet()) ?: emptySet()).toMutableSet()
        val blokir = (sp.getStringSet(KUNCI_BLOKIR, emptySet()) ?: emptySet()).toMutableSet()
        blokir.add(domain)
        izin.remove(domain)
        sp.edit().putStringSet(KUNCI_IZIN, izin).putStringSet(KUNCI_BLOKIR, blokir).apply()
    }

    /** Host yang sertifikat SSL bermasalahnya sudah diizinkan pengguna. */
    fun sslDiizinkan(host: String): Boolean =
        sp.getStringSet(KUNCI_SSL, emptySet())?.contains(host) == true

    fun izinkanSsl(host: String) {
        val set = (sp.getStringSet(KUNCI_SSL, emptySet()) ?: emptySet()).toMutableSet()
        set.add(host)
        sp.edit().putStringSet(KUNCI_SSL, set).apply()
    }

    companion object {
        private const val KUNCI_IZIN = "domain_selalu_izinkan"
        private const val KUNCI_BLOKIR = "domain_selalu_blokir"
        private const val KUNCI_SSL = "host_ssl_diizinkan"
    }
}
