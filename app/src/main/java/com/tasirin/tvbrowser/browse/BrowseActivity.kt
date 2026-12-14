package com.tasirin.tvbrowser.browse

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.tasirin.tvbrowser.R
import com.tasirin.tvbrowser.data.Prefs
import com.tasirin.tvbrowser.home.MainActivity
import com.tasirin.tvbrowser.settings.SettingsActivity

/**
 * Layar browsing landscape: bar tab di atas, satu fragment per tab,
 * pointer virtual digerakkan remote D-pad.
 */
class BrowseActivity : AppCompatActivity() {

    private val tabs = mutableListOf<TabFragment>()
    private var indeksAktif = -1
    private lateinit var daftarTab: LinearLayout
    private lateinit var barTab: View
    private lateinit var pointerController: PointerController

    private val tabAktif: TabFragment? get() = tabs.getOrNull(indeksAktif)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browse)
        daftarTab = findViewById(R.id.daftarTab)
        barTab = findViewById(R.id.barTab)

        val akar = findViewById<View>(R.id.akarBrowse)
        val pointer = findViewById<ImageView>(R.id.pointer)
        pointerController = PointerController(
            akar = akar,
            pointer = pointer,
            prefs = Prefs(this),
            webAktif = { tabAktif?.webView },
            saatKlik = { tabAktif?.penjaga?.catatKlikPengguna() }
        )

        findViewById<ImageButton>(R.id.tombolTabBaru).setOnClickListener {
            tambahTab("about:blank")
        }
        findViewById<ImageButton>(R.id.tombolBerandaTab).setOnClickListener { keBeranda() }
        findViewById<ImageButton>(R.id.tombolPengaturanTab).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        val url = intent.getStringExtra(EXTRA_URL) ?: "about:blank"
        tambahTab(url)
    }

    fun keBeranda() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }

    fun aturBarTabTampil(tampil: Boolean) {
        barTab.visibility = if (tampil) View.VISIBLE else View.GONE
        if (!tampil) pointerController.sembunyikan()
    }

    private fun tambahTab(url: String) {
        if (tabs.size >= MAKS_TAB) {
            Toast.makeText(this, "Maksimal $MAKS_TAB tab", Toast.LENGTH_SHORT).show()
            return
        }
        val fragment = TabFragment.buat(url)
        fragment.saatJudulBerubah = { gambarUlangBarTab() }
        tabs.add(fragment)
        supportFragmentManager.beginTransaction()
            .add(R.id.wadahTab, fragment)
            .commitNow()
        gantiTab(tabs.lastIndex)
    }

    private fun gantiTab(indeks: Int) {
        if (indeks !in tabs.indices) return
        indeksAktif = indeks
        val transaksi = supportFragmentManager.beginTransaction()
        tabs.forEachIndexed { i, fragment ->
            if (i == indeks) transaksi.show(fragment) else transaksi.hide(fragment)
        }
        transaksi.commitNow()
        gambarUlangBarTab()
    }

    private fun tutupTab(indeks: Int) {
        if (indeks !in tabs.indices) return
        val fragment = tabs.removeAt(indeks)
        supportFragmentManager.beginTransaction().remove(fragment).commitNow()
        if (tabs.isEmpty()) {
            tambahTab("about:blank")
            return
        }
        gantiTab(indeks.coerceAtMost(tabs.lastIndex))
    }

    private fun gambarUlangBarTab() {
        daftarTab.removeAllViews()
        tabs.forEachIndexed { indeks, fragment ->
            val wadah = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_tombol)
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ).apply { marginEnd = 6 }
                setPadding(14, 0, 6, 0)
                alpha = if (indeks == indeksAktif) 1f else 0.65f
                setOnClickListener { gantiTab(indeks) }
            }
            val judul = TextView(this).apply {
                text = fragment.judulTab().take(24)
                setTextColor(getColor(R.color.teks))
                textSize = 14f
                maxLines = 1
            }
            val tombolTutup = ImageButton(this).apply {
                setImageResource(R.drawable.ic_close)
                setBackgroundResource(R.drawable.bg_tombol)
                contentDescription = getString(R.string.tutup_tab)
                layoutParams = LinearLayout.LayoutParams(36, 36)
                setOnClickListener { tutupTab(indeks) }
            }
            wadah.addView(judul)
            wadah.addView(tombolTutup)
            daftarTab.addView(wadah)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val tab = tabAktif
        // Back: keluar fullscreen dulu, lalu riwayat web, lalu tutup layar.
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            if (tab?.videoFullscreen == true) {
                tab.keluarFullscreenVideo()
                return true
            }
            if (tab?.panelTerbuka == true) {
                // Panel ditutup lewat tombolnya; Back diserahkan ke fokus biasa.
                return super.dispatchKeyEvent(event)
            }
            if (currentFocus is EditText) {
                currentFocus?.clearFocus()
                return true
            }
            // Lewat kembali(): entri riwayat domain router lama dimuat
            // ulang lewat arahan gateway + pengawas, bukan goBack mentah.
            if (tab != null && tab.kembali()) {
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        // Saat mengetik alamat atau panel izin terbuka, D-pad = fokus biasa.
        if (currentFocus is EditText || tab?.panelTerbuka == true || tab?.videoFullscreen == true) {
            return super.dispatchKeyEvent(event)
        }
        if (pointerController.tanganiTombol(event)) return true
        return super.dispatchKeyEvent(event)
    }

    companion object {
        const val EXTRA_URL = "url"
        private const val MAKS_TAB = 10
    }
}
