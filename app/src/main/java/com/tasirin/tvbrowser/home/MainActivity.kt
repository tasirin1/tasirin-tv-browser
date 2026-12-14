package com.tasirin.tvbrowser.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tasirin.tvbrowser.R
import com.tasirin.tvbrowser.browse.BrowseActivity
import com.tasirin.tvbrowser.data.BasisData
import com.tasirin.tvbrowser.data.LogikaUrl
import com.tasirin.tvbrowser.data.Prefs
import com.tasirin.tvbrowser.settings.SettingsActivity

/** Layar awal: kolom alamat/pencarian + baris kartu Bookmark dan Riwayat. */
class MainActivity : AppCompatActivity() {

    private lateinit var kolomAlamat: EditText
    private lateinit var barisBookmark: RecyclerView
    private lateinit var barisRiwayat: RecyclerView
    private lateinit var teksKosongBookmark: TextView
    private lateinit var teksKosongRiwayat: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        kolomAlamat = findViewById(R.id.kolomAlamat)
        barisBookmark = findViewById(R.id.barisBookmark)
        barisRiwayat = findViewById(R.id.barisRiwayat)
        teksKosongBookmark = findViewById(R.id.teksKosongBookmark)
        teksKosongRiwayat = findViewById(R.id.teksKosongRiwayat)

        for (baris in listOf(barisBookmark, barisRiwayat)) {
            baris.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            baris.isFocusable = false
        }

        findViewById<View>(R.id.tombolBuka).setOnClickListener { bukaDariKolom() }
        kolomAlamat.setOnEditorActionListener { _, aksi, _ ->
            if (aksi == EditorInfo.IME_ACTION_SEARCH || aksi == EditorInfo.IME_ACTION_GO) {
                bukaDariKolom()
                true
            } else {
                false
            }
        }
        findViewById<ImageButton>(R.id.tombolPengaturan).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        kolomAlamat.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        muatKartu()
    }

    private fun bukaDariKolom() {
        val teks = kolomAlamat.text.toString()
        if (teks.isBlank()) return
        buka(LogikaUrl.normalisasi(teks, Prefs(this).mesinCari))
    }

    private fun buka(url: String) {
        startActivity(
            Intent(this, BrowseActivity::class.java).putExtra(BrowseActivity.EXTRA_URL, url)
        )
    }

    private fun muatKartu() {
        val db = BasisData.ambil(this)
        BasisData.executor.execute {
            val bookmarks = db.bookmarkDao().semua()
            val riwayat = db.riwayatDao().semua()
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                teksKosongBookmark.visibility =
                    if (bookmarks.isEmpty()) View.VISIBLE else View.GONE
                teksKosongRiwayat.visibility =
                    if (riwayat.isEmpty()) View.VISIBLE else View.GONE
                barisBookmark.adapter = AdapterKartu(
                    bookmarks.map { Kartu(it.judul, it.url) },
                    saatKlik = { buka(it.url) },
                    saatTekanLama = { kartu ->
                        BasisData.executor.execute {
                            db.bookmarkDao().hapusUrl(kartu.url)
                            runOnUiThread { muatKartu() }
                        }
                    }
                )
                barisRiwayat.adapter = AdapterKartu(
                    riwayat.map { Kartu(it.judul, it.url) },
                    saatKlik = { buka(it.url) },
                    saatTekanLama = { kartu ->
                        BasisData.executor.execute {
                            db.riwayatDao().hapus(
                                com.tasirin.tvbrowser.data.Riwayat(kartu.url, kartu.judul)
                            )
                            runOnUiThread { muatKartu() }
                        }
                    }
                )
            }
        }
    }

    data class Kartu(val judul: String, val url: String)

    private class AdapterKartu(
        private val daftar: List<Kartu>,
        private val saatKlik: (Kartu) -> Unit,
        private val saatTekanLama: (Kartu) -> Unit
    ) : RecyclerView.Adapter<AdapterKartu.Pemegang>() {

        class Pemegang(tampilan: View) : RecyclerView.ViewHolder(tampilan) {
            val judul: TextView = tampilan.findViewById(R.id.judulKartu)
            val url: TextView = tampilan.findViewById(R.id.urlKartu)
        }

        override fun onCreateViewHolder(induk: ViewGroup, tipe: Int): Pemegang {
            val tampilan = LayoutInflater.from(induk.context)
                .inflate(R.layout.item_kartu, induk, false)
            return Pemegang(tampilan)
        }

        override fun onBindViewHolder(pemegang: Pemegang, posisi: Int) {
            val kartu = daftar[posisi]
            pemegang.judul.text = kartu.judul
            pemegang.url.text = kartu.url
            pemegang.itemView.setOnClickListener { saatKlik(kartu) }
            pemegang.itemView.setOnLongClickListener {
                saatTekanLama(kartu)
                true
            }
        }

        override fun getItemCount(): Int = daftar.size
    }
}
