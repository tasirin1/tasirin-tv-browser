package com.tasirin.tvbrowser.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Pengelola kata sandi lokal: nama pengguna + kata sandi per host,
 * terenkripsi AES-256-GCM dengan kunci di Android Keystore (minSdk 23
 * mendukungnya). Yang disimpan di SharedPreferences hanya IV +
 * ciphertext Base64; kata sandi tidak pernah dikirim ke mana pun dan
 * tidak pernah dicatat ke log. Bila Keystore/enkripsi gagal, simpan
 * MENOLAK (false) — tidak ada cadangan teks polos.
 */
class PenyimpanSandi(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("sandi_tersimpan", Context.MODE_PRIVATE)

    data class Kredensial(val namaPengguna: String, val kataSandi: String)

    fun simpan(host: String, namaPengguna: String, kataSandi: String): Boolean {
        return try {
            val polos = JSONObject()
                .put("u", namaPengguna).put("p", kataSandi)
                .toString().toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance(TRANSFORMASI)
            cipher.init(Cipher.ENCRYPT_MODE, kunci())
            val hasil = cipher.doFinal(polos)
            val gabungan = cipher.iv + hasil
            sp.edit().putString(
                host, Base64.encodeToString(gabungan, Base64.NO_WRAP)
            ).apply()
            true
        } catch (e: Exception) {
            false
        }
    }

    fun ambil(host: String): Kredensial? {
        val tersimpan = sp.getString(host, null) ?: return null
        return try {
            val gabungan = Base64.decode(tersimpan, Base64.NO_WRAP)
            val iv = gabungan.copyOfRange(0, PANJANG_IV)
            val hasil = gabungan.copyOfRange(PANJANG_IV, gabungan.size)
            val cipher = Cipher.getInstance(TRANSFORMASI)
            cipher.init(
                Cipher.DECRYPT_MODE, kunci(), GCMParameterSpec(128, iv)
            )
            val obj = JSONObject(String(cipher.doFinal(hasil), Charsets.UTF_8))
            Kredensial(obj.optString("u"), obj.optString("p"))
        } catch (e: Exception) {
            null
        }
    }

    fun hapus(host: String) {
        sp.edit().remove(host).apply()
    }

    fun hapusSemua() {
        sp.edit().clear().apply()
    }

    val jumlah: Int get() = sp.all.size

    private fun kunci(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val ALIAS = "tasirin_sandi"
        private const val TRANSFORMASI = "AES/GCM/NoPadding"
        private const val PANJANG_IV = 12
    }
}
