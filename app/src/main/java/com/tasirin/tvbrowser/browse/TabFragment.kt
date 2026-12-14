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
import android.webkit.ConsoleMessage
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
import org.json.JSONObject
import org.json.JSONTokener
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.tasirin.tvbrowser.R
import com.tasirin.tvbrowser.data.BasisData
import com.tasirin.tvbrowser.data.Bookmark
import com.tasirin.tvbrowser.data.GatewayJaringan
import com.tasirin.tvbrowser.data.LogikaUrl
import com.tasirin.tvbrowser.data.LogikaSandi
import com.tasirin.tvbrowser.data.PenyimpanSandi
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
        penyimpanSandi = PenyimpanSandi(requireContext())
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

    // Jalur admin lama yang sudah dicoba otomatis pada rantai muatan ini
    // ("/" kosong -> /index.htm -> /login.htm). Di-reset tiap muat baru
    // dari pengguna; muat cadangan meneruskan rantai yang sama supaya
    // tidak loop dan diagnostik bisa menyebut jalur yang sudah dicoba.
    private val jalurAdminDicoba = mutableSetOf<String>()

    // Error konsol JS terakhir pada muatan pengguna ini (pesan + sumber +
    // baris, sudah diformat LogikaUrl.formatErrorJs). Inilah bukti akar
    // halaman SPA admin router yang putih: tanpa ini sebabnya hanya
    // dugaan. Di-reset tiap muat baru dari pengguna; rantai jalur admin
    // cadangan tidak me-resetnya, supaya error halaman akar tidak hilang
    // tertimpa percobaan /index.htm yang mungkin 404 tanpa error JS.
    private var errorJsTerakhir: String? = null

    // Isi otomatis kata sandi lokal terenkripsi (PenyimpanSandi).
    // WebView lama tidak punya autofill berguna, jadi halaman login
    // dideteksi sendiri: JS penangkap dipasang di halaman yang punya
    // kolom type=password, hasil tangkapan (sesudah pengguna menekan
    // masuk) dibaca berkala lewat evaluateJavascript — tanpa
    // JavascriptInterface yang bisa dipanggil halaman mana pun.
    // Kata sandi tidak pernah dicatat ke log atau dikirim ke mana pun.
    private lateinit var penyimpanSandi: PenyimpanSandi
    private var hostDitawariIsi: String? = null
    private var dialogSandiTampil = false

    private val pemeriksaLogin = object : Runnable {
        override fun run() {
            if (!::webView.isInitialized || menampilkanError) return
            periksaFormulirLogin()
            penangan.postDelayed(this, JEDA_PERIKSA_LOGIN_MS)
        }
    }

    fun muat(url: String, rantaiAdmin: Boolean = false) {
        if (!rantaiAdmin) {
            jalurAdminDicoba.clear()
            errorJsTerakhir = null
        }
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
        hostDitawariIsi = null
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
                "${GatewayJaringan.baca(requireContext()) ?: "tidak terbaca"}." +
                LogikaUrl.sisipanErrorJsLokal(urlAkhir, errorJsTerakhir)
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
            jalurAdminDicoba.clear()
            errorJsTerakhir = null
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
            jalurAdminDicoba.clear()
            errorJsTerakhir = null
            target?.let { mulaiPengawas(it, tenggatBaru = true) }
            webView.goForward()
        }
        return true
    }

    /**
     * Halaman "selesai" tapi putih kosong (frameset admin lama yang gagal
     * render di WebView STB tua) lolos dari pengawas menggantung karena
     * onPageFinished/progres 100 datang normal. Sesudah selesai, beri
     * jeda render lalu periksa isi dokumen TERMASUK isi frame se-origin:
     * pemeriksa lama menghitung unsur frame sebagai isi dan menuntut
     * HTML < 300 byte, padahal frameset kosong memenuhi keduanya, jadi
     * diagnostik tak pernah muncul di perangkat. Pemeriksa ini juga
     * membuktikan dirinya: evaluateJavascript yang tak menjawab dalam
     * BATAS_EVALUATE_MS, atau menjawab null/rusak, untuk host lokal
     * dianggap halaman kosong dan ditampilkan sebagai diagnostik,
     * bukan diam selamanya. Dua kali kosong beruntun baru divonis,
     * supaya frame yang lambat dimuat tidak salah vonis.
     */
    private fun periksaHalamanKosong(url: String, generasi: Int, percobaan: Int = 1) {
        penangan.postDelayed({
            if (generasi != generasiMuatan || menampilkanError) return@postDelayed
            if (!::webView.isInitialized) return@postDelayed
            // Redirect sesudah selesai (mis. / ke /index.htm) mengubah URL;
            // periksa URL yang sekarang tampil bila masih satu host.
            val urlKini = webView.url ?: return@postDelayed
            if (urlKini != url && !LogikaUrl.satuHost(urlKini, url)) return@postDelayed
            val lokal = LogikaUrl.urlLokal(urlKini)
            var terjawab = false
            val batasEvaluate = Runnable {
                if (terjawab) return@Runnable
                terjawab = true
                if (generasi != generasiMuatan || menampilkanError) return@Runnable
                if (lokal) {
                    vonisKosong(urlKini, generasi, percobaan,
                        "pemeriksaan isi halaman tidak dijawab WebView " +
                            "dalam ${BATAS_EVALUATE_MS / 1000} detik")
                }
            }
            penangan.postDelayed(batasEvaluate, BATAS_EVALUATE_MS)
            webView.evaluateJavascript(JS_PERIKSA_ISI) { hasil ->
                if (terjawab) return@evaluateJavascript
                terjawab = true
                penangan.removeCallbacks(batasEvaluate)
                if (generasi != generasiMuatan || menampilkanError) return@evaluateJavascript
                val angka = hasil?.trim('"')?.split(',')
                    ?.mapNotNull { it.toIntOrNull() }
                if (angka == null || angka.size != 4) {
                    if (lokal) {
                        vonisKosong(urlKini, generasi, percobaan,
                            "pemeriksaan isi halaman menjawab tidak " +
                                "terbaca (${hasil ?: "null"})")
                    }
                    return@evaluateJavascript
                }
                val (teks, unsurIsi, frameKosong, html) = angka
                if (LogikaUrl.halamanKosong(lokal, teks, unsurIsi, frameKosong, html)) {
                    vonisKosong(urlKini, generasi, percobaan,
                        "teks $teks, unsur berisi $unsurIsi, frame kosong " +
                            "$frameKosong, HTML $html byte")
                }
            }
        }, JEDA_PERIKSA_KOSONG_MS)
    }

    /**
     * Coba jalur admin lama berikutnya (/index.htm, lalu /login.htm) bila
     * halaman lokal ini kosong/gagal. True bila cadangan dimulai.
     * Ini cadangan umum untuk admin lama berbasis .htm; admin TP-Link
     * WR820N pengguna adalah SPA rute hash (#networkMap), jadi jalur ini
     * kemungkinan tidak menolong di sana — error JS konsol yang ditangkap
     * adalah bukti sebabnya, bukan jalur .htm.
     */
    private fun cobaJalurAdminBerikutnya(
        url: String, sesudahKosong: Boolean = false
    ): Boolean {
        // Sesudah vonis kosong: ada error JS = sebab terbukti di akar,
        // langsung diagnostik; rantai .htm hanya bila tanpa error JS.
        val berikut = if (sesudahKosong) {
            LogikaUrl.jalurAdminSesudahKosong(url, jalurAdminDicoba, errorJsTerakhir)
        } else {
            LogikaUrl.jalurAdminBerikutnya(url, jalurAdminDicoba)
        } ?: return false
        jalurAdminDicoba.add(LogikaUrl.jalur(url))
        muat(berikut, rantaiAdmin = true)
        return true
    }

    /** Daftar jalur admin yang sudah dicoba, urut, untuk diagnostik. */
    private fun jalurAdminSudahDicoba(urlKini: String): String {
        val semua = jalurAdminDicoba + LogikaUrl.jalur(urlKini)
        return LogikaUrl.JALUR_ADMIN_LAMA.filter { it in semua }
            .joinToString(", ")
    }

    private fun vonisKosong(url: String, generasi: Int, percobaan: Int, rincian: String) {
        if (percobaan < 2) {
            periksaHalamanKosong(url, generasi, percobaan + 1)
            return
        }
        if (cobaJalurAdminBerikutnya(url, sesudahKosong = true)) return
        val dicoba = jalurAdminSudahDicoba(url)
        val lokal = LogikaUrl.urlLokal(url)
        tampilkanError(
            url,
            "Halaman tampil kosong",
            "Halaman selesai dimuat tetapi isinya kosong ($rincian). " +
                "Halaman admin lama bisa gagal render di WebView STB ini. " +
                (if (dicoba.isNotEmpty()) {
                    "Jalur admin yang sudah dicoba otomatis: $dicoba. "
                } else {
                    ""
                }) +
                (errorJsTerakhir?.let { "Error JS terakhir: $it " } ?: "") +
                (if (lokal) {
                    LogikaUrl.saranHalamanKosongLokal(errorJsTerakhir) + " "
                } else {
                    ""
                }) +
                "Diagnostik: URL $url, gateway terbaca " +
                "${GatewayJaringan.baca(requireContext()) ?: "tidak terbaca"}."
        )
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
            // UA desktop + cache normal untuk SEMUA host, termasuk lokal.
            // Bukti perangkat pengguna: admin Tenda tampil utuh di v0.1.4
            // (UA desktop), lalu putih kosong sejak v0.1.7 mengganti host
            // lokal ke UA bawaan WebView STB tua + LOAD_NO_CACHE. Jangan
            // diulang: varian mobile/frameset lama yang disajikan ke UA
            // perangkat gagal render di WebView ini.
            userAgentString = USER_AGENT_DESKTOP
            cacheMode = WebSettings.LOAD_DEFAULT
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

    /**
     * Baca keadaan formulir login halaman kini: ada kolom kata sandi?
     * kosong? ada tangkapan sesudah menekan masuk? Lalu tawarkan isi
     * (host sama, kolom kosong) atau tawarkan simpan (tangkapan beda
     * dari tersimpan). Dialog tidak ditumpuk.
     */
    private fun periksaFormulirLogin() {
        val url = webView.url ?: return
        val host = LogikaSandi.kunciHost(url) ?: return
        webView.evaluateJavascript(JS_DETEKSI_LOGIN) { hasil ->
            if (!isAdded || dialogSandiTampil || menampilkanError) return@evaluateJavascript
            if (LogikaSandi.kunciHost(webView.url) != host) return@evaluateJavascript
            val teks = try {
                JSONTokener(hasil ?: "null").nextValue() as? String
            } catch (e: Exception) {
                null
            } ?: return@evaluateJavascript
            val obj = try {
                JSONObject(teks)
            } catch (e: Exception) {
                return@evaluateJavascript
            }
            val tangkap = obj.optJSONObject("tangkap")
            if (tangkap != null) {
                val nama = tangkap.optString("u")
                val sandi = tangkap.optString("p")
                val tersimpan = penyimpanSandi.ambil(host)
                if (LogikaSandi.tawarkanSimpan(
                        host, nama, sandi,
                        tersimpan?.namaPengguna, tersimpan?.kataSandi
                    )
                ) {
                    tawarkanSimpanSandi(host, nama, sandi)
                }
                return@evaluateJavascript
            }
            if (obj.optBoolean("ada") && hostDitawariIsi != host) {
                val tersimpan = penyimpanSandi.ambil(host)
                if (LogikaSandi.tawarkanIsi(
                        host, tersimpan?.kataSandi, obj.optBoolean("kosong")
                    ) && tersimpan != null
                ) {
                    hostDitawariIsi = host
                    tawarkanIsiSandi(host, tersimpan)
                }
            }
        }
    }

    private fun tawarkanSimpanSandi(host: String, nama: String, sandi: String) {
        dialogSandiTampil = true
        AlertDialog.Builder(requireContext())
            .setTitle("Simpan kata sandi?")
            .setMessage(
                "Simpan kata sandi untuk $host di perangkat ini? " +
                    "Tersimpan terenkripsi, hanya untuk host ini."
            )
            .setPositiveButton("Simpan") { _, _ ->
                dialogSandiTampil = false
                val berhasil = penyimpanSandi.simpan(host, nama, sandi)
                Toast.makeText(
                    requireContext(),
                    if (berhasil) {
                        "Kata sandi $host tersimpan"
                    } else {
                        "Enkripsi tidak tersedia, kata sandi tidak disimpan"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton("Jangan") { _, _ -> dialogSandiTampil = false }
            .setOnCancelListener { dialogSandiTampil = false }
            .show()
    }

    private fun tawarkanIsiSandi(
        host: String, tersimpan: PenyimpanSandi.Kredensial
    ) {
        dialogSandiTampil = true
        AlertDialog.Builder(requireContext())
            .setTitle("Isi kata sandi tersimpan?")
            .setMessage("Isi kata sandi tersimpan untuk $host?")
            .setPositiveButton("Isi") { _, _ ->
                dialogSandiTampil = false
                val js = JS_ISI_LOGIN
                    .replace("__NAMA__", JSONObject.quote(tersimpan.namaPengguna))
                    .replace("__SANDI__", JSONObject.quote(tersimpan.kataSandi))
                webView.evaluateJavascript(js, null)
            }
            .setNegativeButton("Nanti") { _, _ -> dialogSandiTampil = false }
            .setNeutralButton("Hapus tersimpan") { _, _ ->
                dialogSandiTampil = false
                penyimpanSandi.hapus(host)
                Toast.makeText(
                    requireContext(),
                    "Kata sandi $host dihapus", Toast.LENGTH_SHORT
                ).show()
            }
            .setOnCancelListener { dialogSandiTampil = false }
            .show()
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
        penangan.removeCallbacks(pemeriksaLogin)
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
            // Polyfill API runtime ringan khusus host lokal (lihat
            // JS_POLYFILL_LOKAL): hanya menambah API yang belum ada,
            // tidak mengubah situs umum. Sintaks JS modern tetap tidak
            // bisa ditambal dengan cara ini.
            if (LogikaUrl.urlLokal(url)) {
                view.evaluateJavascript(JS_POLYFILL_LOKAL, null)
            }
            mulaiPengawas(url)
        }

        override fun onPageFinished(view: WebView, url: String) {
            super.onPageFinished(view, url)
            // Hanya selesai URL yang SEDANG diawasi yang membatalkan
            // pengawas. onPageFinished basi (muatan sebelumnya, halaman
            // error about:blank) tidak boleh membatalkannya — itulah
            // sebab pengawas tak pernah menembak di perangkat.
            // Redirect HTTP/meta sesama host (mis. / ke /index.htm) bisa
            // selesai dengan URL akhir yang beda dari yang diawasi tanpa
            // onPageStarted perantara; itu tetap selesai muatan ini.
            if (urlDiawasi != null &&
                (url == urlDiawasi || LogikaUrl.satuHost(url, urlDiawasi))
            ) {
                hentikanPengawas()
                periksaHalamanKosong(url, generasiMuatan)
            }
            if (!kolomUrl.hasFocus() && !menampilkanError) kolomUrl.setText(url)
            // Mulai periksa formulir login halaman ini (deteksi kolom
            // kata sandi + tangkapan sesudah menekan masuk).
            penangan.removeCallbacks(pemeriksaLogin)
            if (url != "about:blank") {
                penangan.postDelayed(pemeriksaLogin, JEDA_PERIKSA_LOGIN_MS)
            }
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
            // Jalur admin lama yang gagal (mis. /index.htm tidak ada di
            // router ini) jangan berhenti di error: coba jalur berikutnya.
            if (cobaJalurAdminBerikutnya(url)) return
            val dicoba = jalurAdminSudahDicoba(url)
            tampilkanError(
                url,
                "Halaman gagal dibuka",
                "${LogikaUrl.pesanError(error.errorCode)} " +
                    "(kode ${error.errorCode}: ${error.description})" +
                    (if (jalurAdminDicoba.isNotEmpty()) {
                        " Jalur admin yang sudah dicoba otomatis: $dicoba."
                    } else {
                        ""
                    }) +
                    LogikaUrl.sisipanErrorJsLokal(url, errorJsTerakhir)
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
                val url = request.url.toString()
                // 404 di satu jalur admin lama (mis. router tanpa
                // /index.htm) bukan vonis akhir: coba jalur berikutnya.
                if (cobaJalurAdminBerikutnya(url)) return
                val dicoba = jalurAdminSudahDicoba(url)
                tampilkanError(
                    url,
                    "Server menjawab error ${errorResponse.statusCode}",
                    ("HTTP ${errorResponse.statusCode} " +
                        "${errorResponse.reasonPhrase ?: ""}").trim() +
                        (if (jalurAdminDicoba.isNotEmpty()) {
                            " Jalur admin yang sudah dicoba otomatis: $dicoba."
                        } else {
                            ""
                        }) +
                        LogikaUrl.sisipanErrorJsLokal(url, errorJsTerakhir)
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
        // Tangkap error JS halaman (terutama SPA admin router yang putih
        // di WebView STB tua): pesan + sumber + baris disimpan per muatan
        // dan ditampilkan di diagnostik halaman kosong. Tanpa ini sebab
        // halaman putih hanya dugaan. Hanya level ERROR yang disimpan;
        // log/warning konsol tidak menimpa bukti errornya.
        override fun onConsoleMessage(pesanKonsol: ConsoleMessage): Boolean {
            if (pesanKonsol.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                LogikaUrl.formatErrorJs(
                    pesanKonsol.message(),
                    pesanKonsol.sourceId(),
                    pesanKonsol.lineNumber()
                )?.let { errorJsTerakhir = it }
            }
            return false
        }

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
        private const val BATAS_EVALUATE_MS = 2_000L
        private const val JEDA_PERIKSA_LOGIN_MS = 1_500L

        // Deteksi formulir login + penangkap sesudah menekan masuk.
        // Penangkap dipasang sekali per halaman (submit formulir, klik
        // tombol masuk/login, Enter di kolom sandi) dan menyimpan
        // tangkapan di variabel halaman; pembacaan berikutnya mengambil
        // lalu menghapusnya. Tanpa JavascriptInterface.
        private const val JS_DETEKSI_LOGIN =
            "(function(){try{" +
                "var p=document.querySelector('input[type=password]');" +
                "if(!p)return JSON.stringify({ada:false});" +
                "if(!window.__tasirinLoginPasang){window.__tasirinLoginPasang=1;" +
                "var tangkap=function(){try{" +
                "var pw=document.querySelector('input[type=password]');" +
                "if(!pw||!pw.value)return;" +
                "var u=document.querySelector('input[autocomplete=username]')" +
                "||document.querySelector('input[type=email]')" +
                "||document.querySelector('input[type=text]');" +
                "window.__tasirinTangkap={u:u?u.value:'',p:pw.value};" +
                "}catch(e){}};" +
                "document.addEventListener('submit',tangkap,true);" +
                "document.addEventListener('click',function(e){try{" +
                "var t=e.target;var b=t&&t.closest?" +
                "t.closest('button,input[type=submit],input[type=button]'):null;" +
                "if(!b)return;" +
                "var teks=((b.innerText||b.value||'')+'').toLowerCase();" +
                "if(b.type==='submit'||teks.indexOf('login')>=0||" +
                "teks.indexOf('log in')>=0||teks.indexOf('masuk')>=0||" +
                "teks.indexOf('sign in')>=0)tangkap();" +
                "}catch(err){}},true);" +
                "document.addEventListener('keydown',function(e){try{" +
                "if(e.key==='Enter'&&e.target&&e.target.type==='password')" +
                "tangkap();}catch(err){}},true);" +
                "}" +
                "var t=window.__tasirinTangkap||null;" +
                "window.__tasirinTangkap=null;" +
                "return JSON.stringify({ada:true,kosong:!p.value,tangkap:t});" +
                "}catch(e){return JSON.stringify({ada:false});}})()"

        // Isi kolom nama pengguna + kata sandi, picu event input/change
        // supaya halaman SPA menyadari isinya (setter asli React dsb.).
        private const val JS_ISI_LOGIN =
            "(function(){try{" +
                "function isi(el,v){if(!el)return;" +
                "var d=Object.getOwnPropertyDescriptor(" +
                "window.HTMLInputElement.prototype,'value');" +
                "if(d&&d.set)d.set.call(el,v);else el.value=v;" +
                "el.dispatchEvent(new Event('input',{bubbles:true}));" +
                "el.dispatchEvent(new Event('change',{bubbles:true}));}" +
                "var u=document.querySelector('input[autocomplete=username]')" +
                "||document.querySelector('input[type=email]')" +
                "||document.querySelector('input[type=text]');" +
                "isi(u,__NAMA__);" +
                "isi(document.querySelector('input[type=password]'),__SANDI__);" +
                "}catch(e){}})()"

        // Polyfill API runtime ES5/ES6 awal yang sering dipakai halaman
        // admin SPA, disuntik hanya untuk host lokal saat halaman mulai
        // dimuat. Jujur soal batasnya: ini hanya menambah API yang belum
        // ada (Object.assign, String/Array includes, startsWith/endsWith,
        // Array.from sederhana); sintaks modern (mis. optional chaining)
        // gagal parse sebelum polyfill apa pun bisa jalan, jadi halaman
        // yang error sintaks tetap tidak akan tampil di WebView STB tua.
        private const val JS_POLYFILL_LOKAL =
            "(function(){try{" +
                "if(!Object.assign){Object.assign=function(t){for(var i=1;i<arguments.length;i++){var s=arguments[i];for(var k in s){if(Object.prototype.hasOwnProperty.call(s,k))t[k]=s[k];}}return t;};}" +
                "if(!String.prototype.includes){String.prototype.includes=function(x){return this.indexOf(x)!==-1;};}" +
                "if(!String.prototype.startsWith){String.prototype.startsWith=function(x){return this.indexOf(x)===0;};}" +
                "if(!String.prototype.endsWith){String.prototype.endsWith=function(x){return this.slice(-x.length)===x;};}" +
                "if(!Array.prototype.includes){Array.prototype.includes=function(x){return this.indexOf(x)!==-1;};}" +
                "if(!Array.from){Array.from=function(a){return Array.prototype.slice.call(a);};}" +
                "}catch(e){}})()"

        // Hitung teks terlihat dokumen utama + frame se-origin (rekursif),
        // unsur yang benar-benar berisi, dan frame yang kosong. Frame
        // beda-origin yang tak bisa dibaca dihitung berisi (jangan salah
        // vonis halaman yang isinya memang dari origin lain).
        private const val JS_PERIKSA_ISI =
            "(function(){var teks=0,isi=0,kosong=0;" +
                "function jalan(d){try{" +
                "if(d.body&&d.body.innerText)teks+=d.body.innerText.trim().length;" +
                "isi+=d.querySelectorAll('video,canvas,img').length;" +
                "var f=d.querySelectorAll('frame,iframe');" +
                "for(var i=0;i<f.length;i++){var sebelum=teks;" +
                "try{var fd=f[i].contentDocument;" +
                "if(fd)jalan(fd);else isi++;" +
                "}catch(e){isi++;}" +
                "if(teks===sebelum)kosong++;}" +
                "}catch(e){isi++;}}" +
                "jalan(document);" +
                "var html=document.documentElement?" +
                "document.documentElement.innerHTML.length:0;" +
                "return teks+','+isi+','+kosong+','+html;})()"
        private const val USER_AGENT_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun buat(url: String): TabFragment = TabFragment().apply {
            arguments = Bundle().apply { putString(ARG_URL, url) }
        }
    }
}
