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
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.view.inputmethod.EditorInfo
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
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
import com.tasirin.tvbrowser.data.GatewayJaringan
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
    // UA bawaan WebView perangkat, ditangkap sebelum ditimpa UA desktop.
    // Halaman admin router lama bisa menyajikan varian berbeda (atau
    // menggantung) untuk UA desktop Chrome modern di WebView STB tua.
    private var userAgentBawaan: String? = null

    private fun aturWebView() {
        userAgentBawaan = webView.settings.userAgentString
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            // Halaman admin router lama sering memuat subresource http dari
            // halaman https (mixed content); mode longgar hanya dinyalakan
            // untuk host lokal/LAN di sesuaikanUntukHost(), situs umum tetap
            // mode kompatibilitas bawaan.
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            textZoom = 100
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
            kembali()
        }
        tampilan.findViewById<ImageButton>(R.id.tombolMaju).setOnClickListener {
            maju()
        }
        tampilan.findViewById<ImageButton>(R.id.tombolMuatUlang).setOnClickListener {
            // Lewat muat() supaya arahan domain router + pengawas ikut jalan;
            // reload() mentah melewati keduanya.
            val url = webView.url
            if (url != null && url != "about:blank") muat(url) else webView.reload()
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
        // Domain lokal router diarahkan langsung ke IP gateway: nama seperti
        // tplinkwifi.net hanya hidup bila DNS jaringan mengenalnya, di STB
        // lain muatannya menggantung jadi halaman putih. Bilah alamat
        // menampilkan IP hasil arahan apa adanya (jujur, tidak menyamar).
        val diarahkan = LogikaUrl.arahkanDomainRouter(
            url, GatewayJaringan.baca(requireContext())
        )
        val tujuan = if (prefs.paksaHttps) LogikaUrl.paksaHttps(diarahkan) else diarahkan
        // Bilah alamat langsung menampilkan tujuan akhir sejak Enter
        // ditekan (mis. tplinkwifi.net berubah jadi IP gateway), supaya
        // pengguna melihat sendiri arahan bekerja atau gateway-nya salah.
        if (::kolomUrl.isInitialized) kolomUrl.setText(tujuan)
        // Muatan baru: bendera error lama dan progres basi halaman
        // sebelumnya tidak boleh menelan pengawas muatan ini. Tanpa ini,
        // sesudah satu halaman error, muatan berikutnya yang menggantung
        // (mis. DNS tplinkwifi.net) tak pernah menampilkan error.
        menampilkanError = false
        progresTerakhir = 0
        sesuaikanUntukHost(tujuan)
        // Muatan baru dari pengguna = tenggat pengawas baru.
        mulaiPengawas(tujuan, tenggatBaru = true)
        webView.loadUrl(tujuan)
    }

    // Pengawas muatan menggantung: halaman utama yang tak selesai dalam
    // BATAS_MUAT_MS ditampilkan sebagai error jelas, bukan putih kosong
    // selamanya. Dimulai di onPageStarted, dibatalkan saat halaman selesai,
    // error, atau dialog login/SSL menunggu pengguna. Unduhan dan video
    // tidak diganggu: keduanya berjalan sesudah halaman selesai dimuat.
    private val penangan = Handler(Looper.getMainLooper())
    private var urlDiawasi: String? = null
    private var tenggatPengawas = 0L

    // Progres muatan yang SEDANG diawasi, di-reset tiap muat(). Jangan
    // memakai webView.progress langsung: nilainya masih 100 dari halaman
    // sebelumnya selama muatan baru belum bergerak (mis. DNS menggantung),
    // sehingga pengawas mengira halaman sudah selesai dan diam saja.
    private var progresTerakhir = 0

    // Generasi muatan: naik tiap muat(). Pengawas dan pemeriksa halaman
    // kosong hanya berlaku untuk generasi yang membuatnya; callback basi
    // dari muatan sebelumnya tidak boleh membatalkan/menimpa muatan baru.
    private var generasiMuatan = 0

    private val pengawasMenggantung = Runnable {
        val url = urlDiawasi ?: return@Runnable
        urlDiawasi = null
        tenggatPengawas = 0L
        if (!::webView.isInitialized || menampilkanError) return@Runnable
        val urlAkhir = webView.url ?: url
        webView.stopLoading()
        progres.visibility = View.GONE
        tampilkanError(
            urlAkhir,
            "Halaman terlalu lama dimuat",
            "Muatan tidak selesai dalam ${BATAS_MUAT_MS / 1000} detik " +
                "(menggantung). Server mungkin tidak menjawab, atau nama " +
                "host tidak ter-resolve di jaringan ini. Untuk router, " +
                "coba buka alamat IP-nya langsung, mis. 192.168.0.1.\n" +
                "Diagnostik: URL awal $url, URL akhir $urlAkhir, " +
                "progres terakhir $progresTerakhir%, gateway terbaca " +
                "${GatewayJaringan.baca(requireContext()) ?: "tidak terbaca"}."
        )
    }

    /**
     * Tenggat dihitung dari muat PERTAMA. onPageStarted redirect berantai
     * (halaman admin router sering begitu) hanya memperbarui URL yang
     * diawasi, TIDAK me-reset timer — kalau di-reset, pengawas tak pernah
     * menembak dan halaman menggantung selamanya di "Opening...".
     */
    private fun mulaiPengawas(url: String, tenggatBaru: Boolean = false) {
        if (url == "about:blank") return
        if (tenggatBaru) generasiMuatan++
        val sekarang = android.os.SystemClock.uptimeMillis()
        if (!tenggatBaru && urlDiawasi != null && tenggatPengawas > sekarang) {
            urlDiawasi = url
            return
        }
        penangan.removeCallbacks(pengawasMenggantung)
        urlDiawasi = url
        tenggatPengawas = sekarang + BATAS_MUAT_MS
        penangan.postDelayed(pengawasMenggantung, BATAS_MUAT_MS)
    }

    private fun hentikanPengawas() {
        penangan.removeCallbacks(pengawasMenggantung)
        urlDiawasi = null
        tenggatPengawas = 0L
    }

    /**
     * Kembali/maju riwayat WebView. Entri lama domain router
     * (tplinkwifi.net dari bookmark/riwayat sebelum arahan gateway ada)
     * TIDAK boleh dimuat mentah oleh goBack/goForward — itu melewati
     * arahan + pengawas dan menggantung putih selamanya. Entri seperti
     * itu dimuat ulang lewat muat().
     */
    fun kembali(): Boolean {
        if (!::webView.isInitialized || !webView.canGoBack()) return false
        val daftar = webView.copyBackForwardList()
        val target = daftar.getItemAtIndex(daftar.currentIndex - 1)?.url
        if (target != null && LogikaUrl.domainRouter(LogikaUrl.host(target))) {
            muat(target)
        } else {
            // Muatan riwayat tetap diawasi: tenggat baru dari sekarang.
            menampilkanError = false
            progresTerakhir = 0
            target?.let { mulaiPengawas(it, tenggatBaru = true) }
            webView.goBack()
        }
        return true
    }

    fun maju(): Boolean {
        if (!::webView.isInitialized || !webView.canGoForward()) return false
        val daftar = webView.copyBackForwardList()
        val target = daftar.getItemAtIndex(daftar.currentIndex + 1)?.url
        if (target != null && LogikaUrl.domainRouter(LogikaUrl.host(target))) {
            muat(target)
        } else {
            menampilkanError = false
            progresTerakhir = 0
            target?.let { mulaiPengawas(it, tenggatBaru = true) }
            webView.goForward()
        }
        return true
    }

    /**
     * Halaman "selesai" tapi putih kosong (frameset admin lama yang gagal
     * render di WebView STB tua) lolos dari pengawas menggantung karena
     * onPageFinished/progres 100 datang normal. Sesudah selesai, beri
     * jeda render lalu periksa isi dokumen: nyaris kosong tanpa
     * frame/video/gambar = tampilkan error diagnostik, bukan putih.
     */
    private fun periksaHalamanKosong(url: String, generasi: Int) {
        penangan.postDelayed({
            if (generasi != generasiMuatan || menampilkanError) return@postDelayed
            if (!::webView.isInitialized || webView.url != url) return@postDelayed
            webView.evaluateJavascript(
                "(function(){var d=document;var b=d.body;" +
                    "var teks=b?b.innerText.trim().length:0;" +
                    "var unsur=d.querySelectorAll('frame,iframe,video,canvas,img').length;" +
                    "var html=d.documentElement?d.documentElement.innerHTML.length:0;" +
                    "return teks+','+unsur+','+html;})()"
            ) { hasil ->
                if (generasi != generasiMuatan || menampilkanError) return@evaluateJavascript
                val angka = hasil?.trim('"')?.split(',')?.mapNotNull { it.toIntOrNull() }
                if (angka == null || angka.size != 3) return@evaluateJavascript
                val (teks, unsur, html) = angka
                if (teks == 0 && unsur == 0 && html < 300) {
                    tampilkanError(
                        url,
                        "Halaman tampil kosong",
                        "Halaman selesai dimuat tetapi isinya kosong " +
                            "(teks 0, unsur 0, HTML $html byte). Halaman " +
                            "admin lama bisa gagal render di WebView STB " +
                            "ini. Diagnostik: URL $url, gateway terbaca " +
                            "${GatewayJaringan.baca(requireContext()) ?: "tidak terbaca"}."
                    )
                }
            }
        }, JEDA_PERIKSA_KOSONG_MS)
    }

    /**
     * Host lokal/LAN (admin router dll.): izinkan mixed content dan matikan
     * wide-viewport/overview supaya halaman lama berbasis frame tampil ukuran
     * wajar, bukan menyusut/tergeser keluar layar. Situs umum kembali ke
     * pengaturan desktop biasa.
     */
    private fun sesuaikanUntukHost(url: String) {
        val lokal = LogikaUrl.urlLokal(url)
        with(webView.settings) {
            mixedContentMode = if (lokal) {
                WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            } else {
                WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
            useWideViewPort = !lokal
            loadWithOverviewMode = !lokal
            // Host lokal: UA bawaan WebView (halaman admin lama ramah UA
            // perangkat, bisa menggantung untuk UA desktop modern) dan
            // tanpa cache (subresource frame lama yang basi bisa menggantung
            // muatan). Situs umum: UA desktop + cache normal.
            userAgentString = if (lokal) {
                userAgentBawaan ?: USER_AGENT_DESKTOP
            } else {
                USER_AGENT_DESKTOP
            }
            cacheMode = if (lokal) {
                WebSettings.LOAD_NO_CACHE
            } else {
                WebSettings.LOAD_DEFAULT
            }
        }
        // Cookie selalu diterima; pihak ketiga mengikuti pengaturan, dan
        // untuk LAN dipaksa nyala (sesi login router membutuhkannya).
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(
            webView, lokal || prefs.cookiePihakKetiga
        )
    }

    private var menampilkanError = false

    /** Tampilkan sebab kegagalan, jangan halaman putih kosong. */
    private fun tampilkanError(url: String, judul: String, rincian: String) {
        if (url == "about:blank" || menampilkanError) return
        menampilkanError = true
        webView.loadDataWithBaseURL(
            null, LogikaUrl.htmlError(url, judul, rincian), "text/html", "UTF-8", null
        )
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
        hentikanPengawas()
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
            // Tautan ke domain lokal router juga diarahkan ke IP gateway.
            val diarahkan = LogikaUrl.arahkanDomainRouter(
                url, GatewayJaringan.baca(requireContext())
            )
            if (diarahkan != url) {
                // Lewat muat(): bilah alamat, penyesuaian host, dan
                // pengawas ikut jalan (loadUrl mentah melewati semuanya).
                muat(diarahkan)
                return true
            }
            if (prefs.paksaHttps && url.startsWith("http://", true)) {
                val naik = LogikaUrl.paksaHttps(url)
                if (naik != url) {
                    muat(naik)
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

        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
            super.onPageStarted(view, url, favicon)
            // Halaman error kita sendiri dimuat sebagai about:blank; jangan
            // reset bendera untuk itu, supaya bilah alamat tetap alamat asli.
            if (url != "about:blank") menampilkanError = false
            sesuaikanUntukHost(url)
            mulaiPengawas(url)
        }

        override fun onPageFinished(view: WebView, url: String) {
            super.onPageFinished(view, url)
            // Hanya selesai URL yang SEDANG diawasi yang membatalkan
            // pengawas. onPageFinished basi (muatan sebelumnya, halaman
            // error about:blank) tidak boleh membatalkannya — itulah
            // sebab pengawas tak pernah menembak di perangkat.
            if (url == urlDiawasi) {
                hentikanPengawas()
                periksaHalamanKosong(url, generasiMuatan)
            }
            if (!kolomUrl.hasFocus() && !menampilkanError) kolomUrl.setText(url)
            cekBintang(url)
            catatRiwayat(url, view.title)
            saatJudulBerubah?.invoke(judulTab())
        }

        // Tanpa handler ini kegagalan apa pun (DNS, koneksi, timeout) tampil
        // sebagai halaman putih kosong tanpa keterangan.
        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError
        ) {
            super.onReceivedError(view, request, error)
            if (!request.isForMainFrame) return
            hentikanPengawas()
            val url = request.url.toString()
            tampilkanError(
                url,
                "Halaman gagal dibuka",
                "${LogikaUrl.pesanError(error.errorCode)} " +
                    "(kode ${error.errorCode}: ${error.description})"
            )
        }

        override fun onReceivedHttpError(
            view: WebView,
            request: WebResourceRequest,
            errorResponse: WebResourceResponse
        ) {
            super.onReceivedHttpError(view, request, errorResponse)
            if (!request.isForMainFrame) return
            // 401 ditangani dialog login di onReceivedHttpAuthRequest.
            if (errorResponse.statusCode == 401) return
            if (errorResponse.statusCode >= 400) {
                tampilkanError(
                    request.url.toString(),
                    "Server menjawab error ${errorResponse.statusCode}",
                    "HTTP ${errorResponse.statusCode} ${errorResponse.reasonPhrase ?: ""}".trim()
                )
            }
        }

        // Admin router lama memakai HTTP Basic Auth; tanpa handler ini
        // WebView berhenti di halaman 401 kosong.
        override fun onReceivedHttpAuthRequest(
            view: WebView,
            handler: HttpAuthHandler,
            host: String,
            realm: String
        ) {
            // Dialog menunggu pengguna: jangan dipotong pengawas menggantung.
            hentikanPengawas()
            val konteks = requireContext()
            val masukanNama = EditText(konteks).apply { hint = "Nama pengguna" }
            val masukanSandi = EditText(konteks).apply {
                hint = "Kata sandi"
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            val wadah = android.widget.LinearLayout(konteks).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(48, 24, 48, 0)
                addView(masukanNama)
                addView(masukanSandi)
            }
            AlertDialog.Builder(konteks)
                .setTitle("Login ke $host")
                .setView(wadah)
                .setPositiveButton("Masuk") { _, _ ->
                    handler.proceed(
                        masukanNama.text.toString(), masukanSandi.text.toString()
                    )
                    view.url?.let { mulaiPengawas(it) }
                }
                .setNegativeButton(R.string.batal) { _, _ ->
                    handler.cancel()
                    tampilkanError(
                        view.url ?: "http://$host",
                        "Login dibatalkan",
                        "Halaman ini butuh nama pengguna dan kata sandi (HTTP 401)."
                    )
                }
                .setOnCancelListener { handler.cancel() }
                .show()
        }

        override fun onReceivedSslError(
            view: WebView,
            handler: SslErrorHandler,
            error: SslError
        ) {
            val url = error.url ?: view.url ?: ""
            val host = LogikaUrl.host(url) ?: url
            // Host yang sudah pernah diizinkan pengguna: lanjut tanpa
            // ditanya berulang. Selain itu JANGAN proceed diam-diam.
            if (prefs.sslDiizinkan(host)) {
                handler.proceed()
                return
            }
            // Dialog menunggu pengguna: jangan dipotong pengawas menggantung.
            hentikanPengawas()
            val lokal = LogikaUrl.urlLokal(url)
            val sebab = LogikaUrl.pesanErrorSsl(error.primaryError)
            AlertDialog.Builder(requireContext())
                .setTitle("Sertifikat SSL bermasalah")
                .setMessage(
                    "Host: $host\n$sebab (error SSL ${error.primaryError})\n\n" +
                        (if (lokal) {
                            "Umum di router/perangkat LAN bersertifikat " +
                                "self-signed. "
                        } else {
                            "Di STB lama ini sering karena gudang " +
                                "sertifikatnya sudah tua. "
                        }) +
                        "Peringatan: bila lanjut, koneksi ke host ini bisa " +
                        "disadap atau dipalsukan pihak lain. Pilihanmu " +
                        "diingat untuk host ini."
                )
                .setPositiveButton("Lanjut") { _, _ ->
                    prefs.izinkanSsl(host)
                    handler.proceed()
                    mulaiPengawas(url)
                }
                .setNegativeButton(R.string.batal) { _, _ ->
                    handler.cancel()
                    tampilkanError(
                        url, "Sertifikat SSL bermasalah",
                        "$sebab Koneksi dihentikan demi keamanan " +
                            "(error SSL ${error.primaryError})."
                    )
                }
                .setOnCancelListener {
                    handler.cancel()
                    tampilkanError(
                        url, "Sertifikat SSL bermasalah",
                        "$sebab Koneksi dihentikan demi keamanan " +
                            "(error SSL ${error.primaryError})."
                    )
                }
                .show()
        }
    }

    private inner class KlienChrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progresTerakhir = newProgress
            // Progres 100 TIDAK membatalkan pengawas: halaman putih
            // frameset melaporkan 100 normal. Hanya onPageFinished URL
            // yang diawasi (atau muat baru) yang membatalkannya.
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
        private const val BATAS_MUAT_MS = 20_000L
        private const val JEDA_PERIKSA_KOSONG_MS = 4_000L
        private const val USER_AGENT_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun buat(url: String): TabFragment = TabFragment().apply {
            arguments = Bundle().apply { putString(ARG_URL, url) }
        }
    }
}
