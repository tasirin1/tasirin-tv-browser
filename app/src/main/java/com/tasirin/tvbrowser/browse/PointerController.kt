package com.tasirin.tvbrowser.browse

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import com.tasirin.tvbrowser.data.Prefs
import kotlin.math.max
import kotlin.math.min

/**
 * Kursor pointer virtual: digerakkan tombol arah remote, OK = klik
 * (suntik sentuhan ke WebView), tahan arah = meluncur makin cepat,
 * mentok tepi atas/bawah = halaman ikut digulir.
 */
class PointerController(
    private val akar: View,
    private val pointer: ImageView,
    private val prefs: Prefs,
    private val webAktif: () -> View?,
    private val saatKlik: () -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var x = 0f
    private var y = 0f
    private var arahX = 0
    private var arahY = 0
    private var langkahMeluncur = 0
    private var sudahTampil = false

    private val peluncur = object : Runnable {
        override fun run() {
            if (arahX == 0 && arahY == 0) return
            langkahMeluncur++
            // Akselerasi bertahap: makin lama ditahan makin cepat.
            val faktor = 1f + min(langkahMeluncur, 20) * 0.35f
            gerak(arahX * langkahDasar() * faktor, arahY * langkahDasar() * faktor, dariTahan = true)
            handler.postDelayed(this, JEDA_MELUNCUR_MS)
        }
    }

    private fun langkahDasar(): Float = 4f + prefs.kecepatanPointer * 2.4f

    private fun tampilkan() {
        val ukuran = (14 + prefs.ukuranPointer * 4)
        val skala = akar.resources.displayMetrics.density
        pointer.layoutParams = pointer.layoutParams.apply {
            width = (ukuran * skala).toInt()
            height = (ukuran * skala).toInt()
        }
        if (!sudahTampil) {
            x = akar.width / 2f
            y = akar.height / 2f
            sudahTampil = true
        }
        pointer.visibility = View.VISIBLE
        gambarUlang()
    }

    fun sembunyikan() {
        pointer.visibility = View.GONE
        berhentiMeluncur()
    }

    private fun gambarUlang() {
        pointer.translationX = x
        pointer.translationY = y
        pointer.bringToFront()
    }

    private fun gerak(dx: Float, dy: Float, dariTahan: Boolean) {
        tampilkan()
        val lebar = max(akar.width - pointer.width, 0).toFloat()
        val tinggi = max(akar.height - pointer.height, 0).toFloat()
        val xBaru = (x + dx).coerceIn(0f, lebar)
        val yBaru = (y + dy).coerceIn(0f, tinggi)
        // Mentok tepi atas/bawah saat ditahan: gulir halaman.
        if (dariTahan && dy != 0f && yBaru == y) {
            webAktif()?.scrollBy(0, (dy * 3).toInt())
        }
        x = xBaru
        y = yBaru
        gambarUlang()
    }

    private fun berhentiMeluncur() {
        arahX = 0
        arahY = 0
        langkahMeluncur = 0
        handler.removeCallbacks(peluncur)
    }

    /** Tangani tombol arah/OK. True bila tombol dipakai pointer. */
    fun tanganiTombol(event: KeyEvent): Boolean {
        val dx: Int
        val dy: Int
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { dx = -1; dy = 0 }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { dx = 1; dy = 0 }
            KeyEvent.KEYCODE_DPAD_UP -> { dx = 0; dy = -1 }
            KeyEvent.KEYCODE_DPAD_DOWN -> { dx = 0; dy = 1 }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (event.action == KeyEvent.ACTION_UP) klik()
                return true
            }
            else -> return false
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    gerak(dx * langkahDasar() * 2, dy * langkahDasar() * 2, dariTahan = false)
                    arahX = dx
                    arahY = dy
                    langkahMeluncur = 0
                    handler.removeCallbacks(peluncur)
                    handler.postDelayed(peluncur, JEDA_AWAL_TAHAN_MS)
                }
            }
            KeyEvent.ACTION_UP -> berhentiMeluncur()
        }
        return true
    }

    /**
     * Suntik sentuhan palsu di posisi ujung pointer ke AKAR layar, supaya
     * hit-test Android menjangkau tombol UI dan bilah alamat di luar
     * WebView juga (sebelumnya hanya ke WebView: klik tombol/alamat mati).
     */
    private fun klik() {
        tampilkan()
        saatKlik()
        val sekarang = SystemClock.uptimeMillis()
        val turun = MotionEvent.obtain(
            sekarang, sekarang, MotionEvent.ACTION_DOWN, x, y, 0
        )
        val naik = MotionEvent.obtain(
            sekarang, sekarang + 80, MotionEvent.ACTION_UP, x, y, 0
        )
        turun.source = InputDevice.SOURCE_TOUCHSCREEN
        naik.source = InputDevice.SOURCE_TOUCHSCREEN
        akar.dispatchTouchEvent(turun)
        akar.dispatchTouchEvent(naik)
        turun.recycle()
        naik.recycle()
    }

    companion object {
        private const val JEDA_AWAL_TAHAN_MS = 220L
        private const val JEDA_MELUNCUR_MS = 50L
    }
}
