package com.tasirin.tvbrowser.browse

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.tasirin.tvbrowser.R
import com.tasirin.tvbrowser.data.BasisData
import com.tasirin.tvbrowser.data.Bookmark
import com.tasirin.tvbrowser.data.LogikaUrl
import com.tasirin.tvbrowser.data.Prefs
import com.tasirin.tvbrowser.data.Riwayat

/** Satu tab = satu WebView + bilah alamatnya sendiri. */
class TabFragment : Fragment() {

    lateinit var webView: WebView
        private set
    lateinit var penjaga: PopupGuard
        private set

    private lateinit var prefs: Prefs
    private lateinit var kolomUrl: EditText
    private lateinit var progres: ProgressBar
    private lateinit var tombolBintang: ImageButton
    private lateinit var tombolIzin: ImageButton
    private lateinit var panelIzin: View
    private lateinit var teksIzin: TextView
    private lateinit var wadahVideo: FrameLayout
    private lateinit var kontenTab: View

    private var urlAwal: String = "about:blank"
    private var urlTerakhirDicatat: String? = null
    private var domainTerblokir: String? = null
    private var urlTerblokir: String? = null
    private var tampilanVideo: View? = null
    private var callbackVideo: WebChromeClient.CustomViewCallback? = null
    private var callbackPilihBerkas: ValueCallback<Array<Uri>>? = null

    /** Dipanggil activity saat judul halaman berubah (judul tab). */
    var saatJudulBerubah: ((String) -> Unit)? = null

    val panelTerbuka: Boolean get() = ::panelIzin.isInitialized && panelIzin.visibility == View.VISIBLE
    val videoFullscreen: Boolean get() = tampilanVideo != null

    private val pemilihBerkas = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { hasil ->
        val callback = callbackPilihBerkas
        callbackPilihBerkas = null
        if (callback == null) return@registerForActivityResult
        var uris: Array<Uri>? = null
        if (hasil.resultCode == Activity.RESULT_OK) {
            val data = hasil.data
            val klip = data?.clipData
            uris = when {
                klip != null -> Array(klip.itemCount) { klip.getItemAt(it).uri }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
        }
        callback.onReceiveValue(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        urlAwal = arguments?.getString(ARG_URL) ?: "about:blank"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val tampilan = inflater.inflate(R.layout.fragment_tab, container, false)
        prefs = Prefs(requireContext())
        penjaga = PopupGuard(prefs)
        kolomUrl = tampilan.findViewById(R.id.kolomUrl)
        progres = tampilan.findViewById(R.id.progres)
        tombolBintang = tampilan.findViewById(R.id.tombolBintang)
        tombolIzin = tampilan.findViewById(R.id.tombolIzin)
        panelIzin = tampilan.findViewById(R.id.panelIzin)
        teksIzin = tampilan.findViewById(R.id.teksIzin)
        wadahVideo = tampilan.findViewById(R.id.wadahVideo)
        kontenTab = tampilan.findViewById(R.id.kontenTab)

        webView = WebView(requireContext())
        webView.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        tampilan.findViewById<FrameLayout>(R.id.wadahWeb).addView(webView)
        aturWebView()
        aturBilahAlamat(tampilan)
        aturPanelIzin(tampilan)
        if (urlAwal != "about:blank") muat(urlAwal)
        return tampilan
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun aturWebView() {
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            // Cache normal (bukan LOAD_NO_CACHE seperti aplikasi aslinya).
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            // User-agent desktop Chrome modern supaya situs membuka versi desktop.
            userAgentString = USER_AGENT_DESKTOP
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, prefs.cookiePihakKetiga)

        webView.setOnTouchListener { _, _ ->
            penjaga.catatKlikPengguna()
            false
        }
        webView.webViewClient = KlienWeb()
        webView.webChromeClient = KlienChrome()
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            konfirmasiUnduh(url, userAgent, contentDisposition, mimeType)
        }
    }

    private fun aturBilahAlamat(tampilan: View) {
        tampilan.findViewById<ImageButton>(R.id.tombolKembali).setOnClickListener {
            if (webView.canGoBack()) webView.goBack()
        }
        tampilan.findViewById<ImageButton>(R.id.tombolMaju).setOnClickListener {
            if (webView.canGoForward()) webView.goForward()
        }
        tampilan.findViewById<ImageButton>(R.id.tombolMuatUlang).setOnClickListener {
            webView.reload()
        }
        tampilan.findViewById<ImageButton>(R.id.tombolBeranda).setOnClickListener {
            (activity as? BrowseActivity)?.keBeranda()
        }
        kolomUrl.setOnEditorActionListener { _, aksi, _ ->
            if (aksi == EditorInfo.IME_ACTION_SEARCH || aksi == EditorInfo.IME_ACTION_GO) {
                muat(LogikaUrl.normalisasi(kolomUrl.text.toString(), prefs.mesinCari))
                kolomUrl.clearFocus()
                true
            } else {
                false
            }
        }
        tombolBintang.setOnClickListener { alihBookmark() }
        tombolIzin.setOnClickListener {
            val domain = domainTerblokir
                ?: LogikaUrl.domainInduk(LogikaUrl.host(webView.url))
            if (domain != null) tampilkanPanelIzin(domain, urlTerblokir)
        }
    }

    private fun aturPanelIzin(tampilan: View) {
        tampilan.findViewById<View>(R.id.tombolSelaluIzinkan).setOnClickListener {
            domainTerblokir?.let { prefs.izinkanDomain(it) }
            val url = urlTerblokir
            tutupPanel()
            if (url != null) muat(url)
        }
        tampilan.findViewById<View>(R.id.tombolIzinkanSekali).setOnClickListener {
            val url = urlTerblokir
            tutupPanel()
            if (url != null) {
                penjaga.catatKlikPengguna()
                muat(url)
            }
        }
        tampilan.findViewById<View>(R.id.tombolSelaluBlokir).setOnClickListener {
            domainTerblokir?.let { prefs.blokirDomain(it) }
            tutupPanel()
        }
        tampilan.findViewById<View>(R.id.tombolTutupPanel).setOnClickListener { tutupPanel() }
    }

    fun muat(url: String) {
        val tujuan = if (prefs.paksaHttps) LogikaUrl.paksaHttps(url) else url
        webView.loadUrl(tujuan)
    }

    fun judulTab(): String {
        if (!::webView.isInitialized) return "Tab baru"
        return webView.title?.takeIf { it.isNotBlank() }
            ?: LogikaUrl.host(webView.url) ?: "Tab baru"
    }

    private fun tampilkanPanelIzin(domain: String, url: String?) {
        domainTerblokir = domain
        urlTerblokir = url
        teksIzin.text = "Situs ini mau pindah ke domain lain:\n$domain\n\nIzinkan?"
        panelIzin.visibility = View.VISIBLE
        panelIzin.findViewById<View>(R.id.tombolIzinkanSekali).requestFocus()
    }

    private fun tutupPanel() {
        panelIzin.visibility = View.GONE
        domainTerblokir = null
        urlTerblokir = null
        tombolIzin.clearAnimation()
    }

    private fun alihBookmark() {
        val url = webView.url ?: return
        if (url == "about:blank") return
        val judul = webView.title?.takeIf { it.isNotBlank() } ?: url
        val db = BasisData.ambil(requireContext())
        BasisData.executor.execute {
            val sudahAda = db.bookmarkDao().hitungUrl(url) > 0
            if (sudahAda) {
                db.bookmarkDao().hapusUrl(url)
            } else {
                db.bookmarkDao().tambah(Bookmark(judul = judul, url = url))
            }
            activity?.runOnUiThread {
                perbaruiBintang(!sudahAda)
                Toast.makeText(
                    requireContext(),
                    if (sudahAda) "Bookmark dihapus" else "Bookmark ditambah",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun perbaruiBintang(sudahBookmark: Boolean) {
        tombolBintang.setImageResource(
            if (sudahBookmark) R.drawable.ic_star else R.drawable.ic_star_border
        )
    }

    private fun cekBintang(url: String) {
        val db = BasisData.ambil(requireContext())
        BasisData.executor.execute {
            val ada = db.bookmarkDao().hitungUrl(url) > 0
            activity?.runOnUiThread { if (isAdded) perbaruiBintang(ada) }
        }
    }

    private fun catatRiwayat(url: String, judul: String?) {
        if (!prefs.simpanRiwayat) return
        if (url == "about:blank" || url == urlTerakhirDicatat) return
        urlTerakhirDicatat = url
        val db = BasisData.ambil(requireContext())
        BasisData.executor.execute {
            db.riwayatDao().catat(
                Riwayat(url = url, judul = judul?.takeIf { it.isNotBlank() } ?: url)
            )
        }
    }

    private fun konfirmasiUnduh(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        val nama = URLUtil.guessFileName(url, contentDisposition, mimeType)
        AlertDialog.Builder(requireContext())
            .setTitle("Unduh berkas?")
            .setMessage(nama)
            .setPositiveButton(R.string.unduh) { _, _ ->
                mulaiUnduh(url, userAgent, mimeType, nama)
            }
            .setNegativeButton(R.string.batal, null)
            .show()
    }

    private fun mulaiUnduh(url: String, userAgent: String?, mimeType: String?, nama: String) {
        try {
            val permintaan = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mimeType)
                .setTitle(nama)
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, nama)
            CookieManager.getInstance().getCookie(url)?.let {
                permintaan.addRequestHeader("Cookie", it)
            }
            if (!userAgent.isNullOrBlank()) {
                permintaan.addRequestHeader("User-Agent", userAgent)
            }
            val pengelola = requireContext()
                .getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            pengelola.enqueue(permintaan)
            Toast.makeText(requireContext(), "Mengunduh $nama", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Unduhan gagal dimulai", Toast.LENGTH_SHORT).show()
        }
    }

    fun keluarFullscreenVideo() {
        if (tampilanVideo == null) return
        wadahVideo.removeView(tampilanVideo)
        wadahVideo.visibility = View.GONE
        kontenTab.visibility = View.VISIBLE
        tampilanVideo = null
        callbackVideo?.onCustomViewHidden()
        callbackVideo = null
        (activity as? BrowseActivity)?.aturBarTabTampil(true)
    }

    override fun onDestroyView() {
        keluarFullscreenVideo()
        webView.stopLoading()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
        super.onDestroyView()
    }

    private inner class KlienWeb : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest
        ): Boolean {
            val url = request.url.toString()
            // Navigasi programatik/subframe jangan diganggu.
            if (!request.isForMainFrame) return false
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                // Skema lain (intent:, market:, tel:) serahkan ke sistem bila bisa.
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    true
                } catch (e: Exception) {
                    true
                }
            }
            if (prefs.paksaHttps && url.startsWith("http://", true)) {
                val naik = LogikaUrl.paksaHttps(url)
                if (naik != url) {
                    view.loadUrl(naik)
                    return true
                }
            }
            // Klik pengguna sungguhan (gesture) selalu diizinkan.
            if (request.hasGesture()) {
                penjaga.catatKlikPengguna()
                return false
            }
            return when (val keputusan = penjaga.nilai(url, view.url)) {
                is PopupGuard.Keputusan.Izinkan -> false
                is PopupGuard.Keputusan.Blokir -> {
                    tampilkanPanelIzin(keputusan.domain, keputusan.url)
                    tombolIzin.startAnimation(
                        AnimationUtils.loadAnimation(requireContext(), android.R.anim.fade_in)
                    )
                    true
                }
            }
        }

        override fun onPageFinished(view: WebView, url: String) {
            super.onPageFinished(view, url)
            if (!kolomUrl.hasFocus()) kolomUrl.setText(url)
            cekBintang(url)
            catatRiwayat(url, view.title)
            saatJudulBerubah?.invoke(judulTab())
        }
    }

    private inner class KlienChrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progres.progress = newProgress
            progres.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            saatJudulBerubah?.invoke(judulTab())
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (tampilanVideo != null) {
                callback.onCustomViewHidden()
                return
            }
            tampilanVideo = view
            callbackVideo = callback
            wadahVideo.addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            wadahVideo.visibility = View.VISIBLE
            kontenTab.visibility = View.GONE
            (activity as? BrowseActivity)?.aturBarTabTampil(false)
        }

        override fun onHideCustomView() {
            keluarFullscreenVideo()
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams
        ): Boolean {
            callbackPilihBerkas?.onReceiveValue(null)
            callbackPilihBerkas = filePathCallback
            val intent = fileChooserParams.createIntent()
            return try {
                pemilihBerkas.launch(intent)
                true
            } catch (e: Exception) {
                callbackPilihBerkas = null
                false
            }
        }
    }

    companion object {
        private const val ARG_URL = "url"
        private const val USER_AGENT_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun buat(url: String): TabFragment = TabFragment().apply {
            arguments = Bundle().apply { putString(ARG_URL, url) }
        }
    }
}
