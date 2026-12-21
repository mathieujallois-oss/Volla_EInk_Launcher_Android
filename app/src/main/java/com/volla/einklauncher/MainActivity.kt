package com.volla.einklauncher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        private const val REQ_CONTACTS = 8011
        private const val GOOGLE_TTS_PKG = "com.google.android.tts"
        private val TTS_SPEEDS = floatArrayOf(0.8f, 0.9f, 1.0f, 1.15f, 1.3f, 1.5f, 1.8f)
    }

    private lateinit var rootContainer: FrameLayout
    private lateinit var bottomDivider: View
    private lateinit var bottomDockBar: LinearLayout
    private lateinit var tabSpringboard: TextView
    private lateinit var tabCollections: TextView
    private lateinit var tabApps: TextView
    private lateinit var tabBooks: TextView
    private lateinit var tabSettings: TextView
    private lateinit var btnEInkSwitch: TextView

    private lateinit var pageSpringboard: View
    private lateinit var pageCollections: View
    private lateinit var pageApps: View
    private lateinit var pageBooks: View
    private lateinit var pageSettings: View

    private lateinit var tvClock: TextView
    private lateinit var tvDate: TextView
    private lateinit var weatherBox: View
    private lateinit var tvWeatherIcon: TextView
    private lateinit var tvWeatherTemp: TextView
    private lateinit var tvWeatherCity: TextView

    private lateinit var dailyWisdomCard: View
    private lateinit var tvHoroscopeSign: TextView
    private lateinit var tvHoroscopeHeader: TextView
    private lateinit var tvHoroscopePreview: TextView
    private lateinit var wisdomDivider: View
    private lateinit var tvQuoteText: TextView
    private lateinit var tvQuoteAuthor: TextView

    private lateinit var springboardBox: View
    private lateinit var etSpringboard: EditText
    private lateinit var btnClearSpringboard: TextView
    private lateinit var tvSpringboardSection: TextView
    private lateinit var rvSpringboard: RecyclerView

    private lateinit var subContacts: TextView
    private lateinit var subNotes: TextView
    private lateinit var subNews: TextView
    private lateinit var collInputBar: View
    private lateinit var etCollInput: EditText
    private lateinit var btnCollAdd: TextView
    private lateinit var btnCollHelper: TextView
    private lateinit var rvCollections: RecyclerView
    private lateinit var collLayoutManager: LinearLayoutManager

    private lateinit var appSearchBox: View
    private lateinit var etAppFilter: EditText
    private lateinit var btnClearAppFilter: TextView
    private lateinit var btnAppAlphaJump: TextView
    private lateinit var chipAppFreq: TextView
    private lateinit var chipAppAll: TextView
    private lateinit var chipAppPersonal: TextView
    private lateinit var chipAppWork: TextView
    private lateinit var rvApps: RecyclerView
    private lateinit var appsLayoutManager: LinearLayoutManager

    // EPUB & Google TTS views
    private lateinit var bookLibraryContainer: View
    private lateinit var tvBooksHeader: TextView
    private lateinit var tvBooksEmpty: TextView
    private lateinit var rvBookLibrary: RecyclerView
    private lateinit var btnImportEpub: TextView

    private lateinit var bookReaderContainer: View
    private lateinit var btnBackToLibrary: TextView
    private lateinit var tvReaderTitle: TextView
    private lateinit var btnReaderChapters: TextView
    private lateinit var readerDivider: View
    private lateinit var rvReaderParagraphs: RecyclerView
    private lateinit var readerLayoutManager: LinearLayoutManager
    private lateinit var ttsControlBar: View
    private lateinit var btnTtsPrev: TextView
    private lateinit var btnTtsPlayPause: TextView
    private lateinit var btnTtsNext: TextView
    private lateinit var btnTtsSpeed: TextView
    private lateinit var btnTtsVoice: TextView
    private lateinit var btnChapterPrev: TextView
    private lateinit var tvChapterProgress: TextView
    private lateinit var btnChapterNext: TextView

    // Settings views
    private lateinit var tvSetTitle: TextView
    private lateinit var tvSetSystemHeader: TextView
    private lateinit var tvEInkSystemHint: TextView
    private lateinit var btnSetEInkMax: TextView
    private lateinit var btnSetFontStyle: TextView
    private lateinit var btnSetTextSize: TextView
    private lateinit var btnSetTheme: TextView
    private lateinit var btnSetDotSide: TextView
    private lateinit var btnSetWeatherCity: TextView
    private lateinit var btnSetZodiac: TextView
    private lateinit var btnSetShowWisdom: TextView
    private lateinit var btnSetSearchEngine: TextView
    private lateinit var btnOpenTtsSettings: TextView
    private lateinit var btnCopyAdbEInk: TextView
    private lateinit var btnOpenDisplaySettings: TextView
    private lateinit var btnOpenUsagePerm: TextView
    private lateinit var btnSetDefaultHome: TextView

    // Windows Phone Alphabet Jump Grid Overlay
    private lateinit var overlayAlphabetGrid: FrameLayout
    private lateinit var tvAlphaTitle: TextView
    private lateinit var gridAlphaTiles: GridLayout
    private lateinit var btnCloseAlpha: TextView

    // Red Dot views
    private lateinit var redDotScrim: FrameLayout
    private lateinit var llRedDotMenu: LinearLayout
    private lateinit var btnRedDot: TextView

    private lateinit var springboardAdapter: SpringboardAdapter
    private lateinit var appListAdapter: AppListAdapter
    private lateinit var collectionAdapter: CollectionAdapter
    private lateinit var bookLibraryAdapter: CollectionAdapter
    private lateinit var epubParagraphAdapter: EpubParagraphAdapter

    private lateinit var palette: Palette
    private var activeTab = 0 // 0=Accueil, 1=Collections, 2=Applis, 3=Livres, 4=Settings
    private var activeCollSub = 0 // 0=Contacts, 1=Notes, 2=News
    private var activeAppFilterMode = 0 // 0=A-Z, 1=Récentes, 2=Perso, 3=Pro
    private var quoteOffset = 0

    private var allApps: List<AppItem> = emptyList()
    private var recentApps: List<AppItem> = emptyList()
    private var appHeaderPositions: Map<String, Int> = emptyMap()
    private var contactHeaderPositions: Map<String, Int> = emptyMap()
    private var contacts: List<ContactItem> = emptyList()
    private var notes: MutableList<NoteItem> = mutableListOf()
    private var rssArticles: List<RssArticle> = emptyList()
    private var currentWeather: WeatherSnapshot? = null
    private var rssLoading = false
    private var lastWeatherFetchMs = 0L

    // EPUB & TTS state
    private var books: MutableList<EpubBookMeta> = mutableListOf()
    private var openBookMeta: EpubBookMeta? = null
    private var openParsedEpub: ParsedEpub? = null
    private var currentChapterIdx = 0
    private var currentParagraphIdx = 0
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsPlaying = false
    private var ttsEngineName = "Google"

    // Red Dot gesture state
    private data class QuickMenuAction(val label: String, val execute: () -> Unit)
    private var redDotActions: List<QuickMenuAction> = emptyList()
    private val redDotItemViews = mutableListOf<TextView>()
    private var hoveredMenuIdx = -1
    private var dotDownX = 0f
    private var dotDownY = 0f
    private var dotDragged = false

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val clockRunnable = object : Runnable {
        override fun run() {
            updateClock()
            mainHandler.postDelayed(this, 15000)
        }
    }

    private val pickEpubLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: return@registerForActivityResult
            importEpubFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()
        setContentView(R.layout.activity_main)

        palette = EInkController.buildPalette(this)
        bindViews()
        setupBottomBar()
        setupHomeHeaderAndWisdom()
        setupSpringboard()
        setupCollections()
        setupApps()
        setupBooksAndTts()
        setupSettings()
        setupAlphabetOverlay()
        setupRedDotGesture()
        setupBackHandler()

        notes = PrefsManager.loadNotes(this)
        books = PrefsManager.loadBooks(this)
        currentWeather = PrefsManager.loadCachedWeather(this)
        loadDeviceData()
        applyThemeToUi()
        renderWeatherWidget()
        renderDailyWisdom()
        showTab(0)
        refreshWeatherAsync(force = false)
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveFullscreen()
        updateClock()
        mainHandler.post(clockRunnable)
        loadDeviceData()
        renderDailyWisdom()
        applyThemeToUi()
        refreshWeatherAsync(force = false)
    }

    override fun onPause() {
        super.onPause()
        mainHandler.removeCallbacks(clockRunnable)
    }

    override fun onDestroy() {
        stopTtsPlayback()
        try { tts?.shutdown() } catch (_: Exception) {}
        tts = null
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveFullscreen()
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    overlayAlphabetGrid.visibility == View.VISIBLE -> overlayAlphabetGrid.visibility = View.GONE
                    redDotScrim.visibility == View.VISIBLE -> closeRedDotMenu()
                    activeTab == 3 && bookReaderContainer.visibility == View.VISIBLE -> closeBookReader()
                    activeTab != 0 -> showTab(0)
                    etSpringboard.text.isNotEmpty() -> etSpringboard.setText("")
                    else -> { /* Stay on launcher home */ }
                }
            }
        })
    }

    private fun bindViews() {
        rootContainer = findViewById(R.id.rootContainer)
        bottomDivider = findViewById(R.id.bottomDivider)
        bottomDockBar = findViewById(R.id.bottomDockBar)
        tabSpringboard = findViewById(R.id.tabSpringboard)
        tabCollections = findViewById(R.id.tabCollections)
        tabApps = findViewById(R.id.tabApps)
        tabBooks = findViewById(R.id.tabBooks)
        tabSettings = findViewById(R.id.tabSettings)
        btnEInkSwitch = findViewById(R.id.btnEInkSwitch)

        pageSpringboard = findViewById(R.id.pageSpringboard)
        pageCollections = findViewById(R.id.pageCollections)
        pageApps = findViewById(R.id.pageApps)
        pageBooks = findViewById(R.id.pageBooks)
        pageSettings = findViewById(R.id.pageSettings)

        tvClock = findViewById(R.id.tvClock)
        tvDate = findViewById(R.id.tvDate)
        weatherBox = findViewById(R.id.weatherBox)
        tvWeatherIcon = findViewById(R.id.tvWeatherIcon)
        tvWeatherTemp = findViewById(R.id.tvWeatherTemp)
        tvWeatherCity = findViewById(R.id.tvWeatherCity)

        dailyWisdomCard = findViewById(R.id.dailyWisdomCard)
        tvHoroscopeSign = findViewById(R.id.tvHoroscopeSign)
        tvHoroscopeHeader = findViewById(R.id.tvHoroscopeHeader)
        tvHoroscopePreview = findViewById(R.id.tvHoroscopePreview)
        wisdomDivider = findViewById(R.id.wisdomDivider)
        tvQuoteText = findViewById(R.id.tvQuoteText)
        tvQuoteAuthor = findViewById(R.id.tvQuoteAuthor)

        springboardBox = findViewById(R.id.springboardBox)
        etSpringboard = findViewById(R.id.etSpringboard)
        btnClearSpringboard = findViewById(R.id.btnClearSpringboard)
        tvSpringboardSection = findViewById(R.id.tvSpringboardSection)
        rvSpringboard = findViewById(R.id.rvSpringboard)

        subContacts = findViewById(R.id.subContacts)
        subNotes = findViewById(R.id.subNotes)
        subNews = findViewById(R.id.subNews)
        collInputBar = findViewById(R.id.collInputBar)
        etCollInput = findViewById(R.id.etCollInput)
        btnCollAdd = findViewById(R.id.btnCollAdd)
        btnCollHelper = findViewById(R.id.btnCollHelper)
        rvCollections = findViewById(R.id.rvCollections)

        appSearchBox = findViewById(R.id.appSearchBox)
        etAppFilter = findViewById(R.id.etAppFilter)
        btnClearAppFilter = findViewById(R.id.btnClearAppFilter)
        btnAppAlphaJump = findViewById(R.id.btnAppAlphaJump)
        chipAppFreq = findViewById(R.id.chipAppFreq)
        chipAppAll = findViewById(R.id.chipAppAll)
        chipAppPersonal = findViewById(R.id.chipAppPersonal)
        chipAppWork = findViewById(R.id.chipAppWork)
        rvApps = findViewById(R.id.rvApps)

        bookLibraryContainer = findViewById(R.id.bookLibraryContainer)
        tvBooksHeader = findViewById(R.id.tvBooksHeader)
        tvBooksEmpty = findViewById(R.id.tvBooksEmpty)
        rvBookLibrary = findViewById(R.id.rvBookLibrary)
        btnImportEpub = findViewById(R.id.btnImportEpub)

        bookReaderContainer = findViewById(R.id.bookReaderContainer)
        btnBackToLibrary = findViewById(R.id.btnBackToLibrary)
        tvReaderTitle = findViewById(R.id.tvReaderTitle)
        btnReaderChapters = findViewById(R.id.btnReaderChapters)
        readerDivider = findViewById(R.id.readerDivider)
        rvReaderParagraphs = findViewById(R.id.rvReaderParagraphs)
        ttsControlBar = findViewById(R.id.ttsControlBar)
        btnTtsPrev = findViewById(R.id.btnTtsPrev)
        btnTtsPlayPause = findViewById(R.id.btnTtsPlayPause)
        btnTtsNext = findViewById(R.id.btnTtsNext)
        btnTtsSpeed = findViewById(R.id.btnTtsSpeed)
        btnTtsVoice = findViewById(R.id.btnTtsVoice)
        btnChapterPrev = findViewById(R.id.btnChapterPrev)
        tvChapterProgress = findViewById(R.id.tvChapterProgress)
        btnChapterNext = findViewById(R.id.btnChapterNext)

        tvSetTitle = findViewById(R.id.tvSetTitle)
        tvSetSystemHeader = findViewById(R.id.tvSetSystemHeader)
        tvEInkSystemHint = findViewById(R.id.tvEInkSystemHint)
        btnSetEInkMax = findViewById(R.id.btnSetEInkMax)
        btnSetFontStyle = findViewById(R.id.btnSetFontStyle)
        btnSetTextSize = findViewById(R.id.btnSetTextSize)
        btnSetTheme = findViewById(R.id.btnSetTheme)
        btnSetDotSide = findViewById(R.id.btnSetDotSide)
        btnSetWeatherCity = findViewById(R.id.btnSetWeatherCity)
        btnSetZodiac = findViewById(R.id.btnSetZodiac)
        btnSetShowWisdom = findViewById(R.id.btnSetShowWisdom)
        btnSetSearchEngine = findViewById(R.id.btnSetSearchEngine)
        btnOpenTtsSettings = findViewById(R.id.btnOpenTtsSettings)
        btnCopyAdbEInk = findViewById(R.id.btnCopyAdbEInk)
        btnOpenDisplaySettings = findViewById(R.id.btnOpenDisplaySettings)
        btnOpenUsagePerm = findViewById(R.id.btnOpenUsagePerm)
        btnSetDefaultHome = findViewById(R.id.btnSetDefaultHome)

        overlayAlphabetGrid = findViewById(R.id.overlayAlphabetGrid)
        tvAlphaTitle = findViewById(R.id.tvAlphaTitle)
        gridAlphaTiles = findViewById(R.id.gridAlphaTiles)
        btnCloseAlpha = findViewById(R.id.btnCloseAlpha)

        redDotScrim = findViewById(R.id.redDotScrim)
        llRedDotMenu = findViewById(R.id.llRedDotMenu)
        btnRedDot = findViewById(R.id.btnRedDot)
    }

    // ==================== BOTTOM NAVIGATION & E-INK ====================
    private fun setupBottomBar() {
        tabSpringboard.setOnClickListener { showTab(0) }
        tabCollections.setOnClickListener { showTab(1) }
        tabApps.setOnClickListener { showTab(2) }
        tabBooks.setOnClickListener { showTab(3) }
        tabSettings.setOnClickListener { showTab(4) }

        btnEInkSwitch.setOnClickListener {
            vibrateSoft()
            cycleEInkMode()
        }
        btnEInkSwitch.setOnLongClickListener {
            vibrateSoft()
            showEInkModePicker()
            true
        }
    }

    private fun cycleEInkMode() {
        val next = (PrefsManager.getEInkMode(this) + 1) % 3
        setEInkMode(next)
    }

    private fun setEInkMode(mode: Int) {
        PrefsManager.setEInkMode(this, mode)
        val enableMono = mode != PrefsManager.EINK_OFF
        val sysOk = EInkController.applySystemMonochrome(this, enableMono)
        applyThemeToUi()
        val label = when (mode) {
            PrefsManager.EINK_WHITE -> if (sysOk) "E-Ink Blanc + monochrome système" else "E-Ink Blanc activé"
            PrefsManager.EINK_BLACK -> if (sysOk) "E-Ink Noir + monochrome système" else "E-Ink Noir activé"
            else -> "Mode standard activé"
        }
        Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
    }

    private fun showEInkModePicker() {
        val options = arrayOf(
            "Standard (thème Volla)",
            "E-Ink Blanc (tout en blanc)",
            "E-Ink Noir (tout en noir)",
            "Ouvrir Affichage / NXTPAPER"
        )
        AlertDialog.Builder(this)
            .setTitle("Mode d'affichage E-Ink")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> setEInkMode(PrefsManager.EINK_OFF)
                    1 -> setEInkMode(PrefsManager.EINK_WHITE)
                    2 -> setEInkMode(PrefsManager.EINK_BLACK)
                    3 -> openDisplaySettings()
                }
            }
            .show()
    }

    // ==================== WINDOWS PHONE ALPHABET JUMP OVERLAY ====================
    private fun setupAlphabetOverlay() {
        overlayAlphabetGrid.setOnClickListener { overlayAlphabetGrid.visibility = View.GONE }
        btnCloseAlpha.setOnClickListener { overlayAlphabetGrid.visibility = View.GONE }
    }

    private fun showAlphabetJumpGrid(
        title: String,
        headerMap: Map<String, Int>,
        onJumpToIndex: (Int) -> Unit
    ) {
        tvAlphaTitle.text = title
        tvAlphaTitle.setTextColor(palette.textMuted)
        tvAlphaTitle.typeface = palette.typefaceBold

        btnCloseAlpha.setTextColor(palette.textPrimary)
        btnCloseAlpha.typeface = palette.typefaceBold
        styleBox(btnCloseAlpha, 12)

        gridAlphaTiles.removeAllViews()
        val tileSize = dp(60)
        val margin = dp(5)

        for (letter in AlphabetHelper.ALL_LETTERS) {
            val targetPos = headerMap[letter]
            val available = targetPos != null
            val tile = TextView(this).apply {
                text = letter
                gravity = Gravity.CENTER
                typeface = palette.typefaceBold
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * palette.fontScale)
                setTextColor(if (available) palette.accentText else palette.textMuted)
                alpha = if (available) 1f else 0.30f
                background = GradientDrawable().apply {
                    cornerRadius = dp(6).toFloat()
                    setColor(if (available) palette.accent else palette.surface)
                    setStroke(palette.strokeWidthPx, if (available) palette.accent else palette.border)
                }
                layoutParams = GridLayout.LayoutParams().apply {
                    width = tileSize
                    height = tileSize
                    setMargins(margin, margin, margin, margin)
                }
                isEnabled = available
                setOnClickListener {
                    if (targetPos != null) {
                        vibrateSoft()
                        overlayAlphabetGrid.visibility = View.GONE
                        onJumpToIndex(targetPos)
                    }
                }
            }
            gridAlphaTiles.addView(tile)
        }

        overlayAlphabetGrid.setBackgroundColor(palette.bg)
        overlayAlphabetGrid.visibility = View.VISIBLE
    }

    // ==================== CLOCK, DATE, WEATHER, HOROSCOPE & QUOTE ====================
    private fun setupHomeHeaderAndWisdom() {
        tvClock.setOnClickListener { vibrateSoft(); openClockApp() }
        tvDate.setOnClickListener { vibrateSoft(); openCalendarApp() }

        weatherBox.setOnClickListener {
            vibrateSoft()
            if (!launchInstalledWeatherApp()) showWeatherDetailDialog()
        }
        weatherBox.setOnLongClickListener {
            vibrateSoft()
            showWeatherDetailDialog()
            true
        }

        tvHoroscopeSign.setOnClickListener { vibrateSoft(); showZodiacPicker() }
        tvHoroscopePreview.setOnClickListener { vibrateSoft(); showFullHoroscopeDialog() }
        tvQuoteText.setOnClickListener { vibrateSoft(); quoteOffset++; renderDailyWisdom() }
        tvQuoteAuthor.setOnClickListener { vibrateSoft(); quoteOffset++; renderDailyWisdom() }
    }

    private fun openClockApp() {
        val intents = listOf(
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(AlarmClock.ACTION_SET_ALARM),
            packageManager.getLaunchIntentForPackage("com.google.android.deskclock"),
            packageManager.getLaunchIntentForPackage("com.android.deskclock")
        )
        for (it in intents) {
            if (it != null) {
                try { startActivity(it); return } catch (_: Exception) {}
            }
        }
        val clockApp = allApps.firstOrNull {
            it.label.contains("horloge", true) || it.label.contains("clock", true) || it.packageName.contains("clock", true)
        }
        if (clockApp != null && AppRepository.launchApp(this, clockApp)) return
        Toast.makeText(this, "Application Horloge introuvable", Toast.LENGTH_SHORT).show()
    }

    private fun openCalendarApp() {
        try {
            val builder = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
            android.content.ContentUris.appendId(builder, System.currentTimeMillis())
            startActivity(Intent(Intent.ACTION_VIEW).setData(builder.build()))
            return
        } catch (_: Exception) {}

        val calApp = allApps.firstOrNull {
            !it.isWorkProfile && (
                it.label.contains("agenda", true) || it.label.contains("calendrier", true) ||
                    it.label.contains("calendar", true) || it.packageName.contains("calendar", true)
                )
        } ?: allApps.firstOrNull {
            it.label.contains("agenda", true) || it.packageName.contains("calendar", true)
        }
        if (calApp != null && AppRepository.launchApp(this, calApp)) return
        Toast.makeText(this, "Application Agenda introuvable", Toast.LENGTH_SHORT).show()
    }

    private fun launchInstalledWeatherApp(): Boolean {
        val weatherApp = allApps.firstOrNull {
            it.label.contains("météo", true) || it.label.contains("meteo", true) ||
                it.label.contains("weather", true) || it.packageName.contains("weather", true)
        }
        return weatherApp != null && AppRepository.launchApp(this, weatherApp)
    }

    private fun refreshWeatherAsync(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastWeatherFetchMs < 20 * 60 * 1000L && currentWeather != null) return
        lastWeatherFetchMs = now
        val city = PrefsManager.getWeatherCity(this)
        val lat = PrefsManager.getWeatherLat(this)
        val lon = PrefsManager.getWeatherLon(this)
        executor.execute {
            val fetched = WeatherRepository.fetchWeather(city, lat, lon)
            if (fetched != null) {
                PrefsManager.saveCachedWeather(this, fetched)
                mainHandler.post {
                    currentWeather = fetched
                    renderWeatherWidget()
                }
            }
        }
    }

    private fun renderWeatherWidget() {
        val w = currentWeather
        if (w == null) {
            tvWeatherIcon.text = "☁"
            tvWeatherTemp.text = "--°C"
            tvWeatherCity.text = PrefsManager.getWeatherCity(this)
        } else {
            tvWeatherIcon.text = WeatherRepository.weatherGlyph(w.weatherCode)
            tvWeatherTemp.text = "${w.tempC}°C"
            tvWeatherCity.text = w.city
        }
    }

    private fun showWeatherDetailDialog() {
        val w = currentWeather
        val city = PrefsManager.getWeatherCity(this)
        val msg = if (w != null) {
            "${WeatherRepository.weatherGlyph(w.weatherCode)}  ${WeatherRepository.weatherLabelFr(w.weatherCode)}\n\n" +
                "Température actuelle : ${w.tempC}°C\n" +
                "Min / Max du jour : ${w.minC}°C / ${w.maxC}°C\n" +
                "Vent : ${w.windKmh} km/h\n" +
                "Mis à jour à ${w.updatedAt}"
        } else {
            "Aucune donnée météo en cache pour $city."
        }
        AlertDialog.Builder(this)
            .setTitle("Météo — $city")
            .setMessage(msg)
            .setPositiveButton("Actualiser") { _, _ ->
                Toast.makeText(this, "Mise à jour météo…", Toast.LENGTH_SHORT).show()
                refreshWeatherAsync(force = true)
            }
            .setNeutralButton("Changer de ville") { _, _ -> showChangeCityDialog() }
            .setNegativeButton("Fermer", null)
            .show()
    }

    private fun showChangeCityDialog() {
        val input = EditText(this).apply {
            setText(PrefsManager.getWeatherCity(this@MainActivity))
            hint = "Nom de la ville"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Ville pour la Météo")
            .setView(input)
            .setPositiveButton("Valider") { _, _ ->
                val query = input.text.toString().trim()
                if (query.isEmpty()) return@setPositiveButton
                Toast.makeText(this, "Recherche de $query…", Toast.LENGTH_SHORT).show()
                executor.execute {
                    val geo = WeatherRepository.geocodeCity(query)
                    if (geo != null) {
                        PrefsManager.setWeatherLocation(this, geo.first, geo.second, geo.third)
                        val fetched = WeatherRepository.fetchWeather(geo.first, geo.second, geo.third)
                        if (fetched != null) PrefsManager.saveCachedWeather(this, fetched)
                        mainHandler.post {
                            currentWeather = fetched
                            renderWeatherWidget()
                            renderSettingsTexts()
                            Toast.makeText(this, "Météo réglée sur ${geo.first}", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        mainHandler.post { Toast.makeText(this, "Ville introuvable", Toast.LENGTH_SHORT).show() }
                    }
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun renderDailyWisdom() {
        val typing = etSpringboard.text?.isNotEmpty() == true
        val show = PrefsManager.isShowWisdom(this) && !typing
        dailyWisdomCard.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return

        val h = DailyContent.getTodayHoroscope(PrefsManager.getZodiacIndex(this))
        tvHoroscopeSign.text = "${h.signLabel} ▾"
        tvHoroscopePreview.text = h.summary

        val q = DailyContent.getTodayQuote(quoteOffset)
        tvQuoteText.text = "« ${q.text} »"
        tvQuoteAuthor.text = "— ${q.author}"
    }

    private fun showZodiacPicker() {
        AlertDialog.Builder(this)
            .setTitle("Signe astrologique")
            .setItems(DailyContent.ZODIAC_SIGNS) { _, which ->
                PrefsManager.setZodiacIndex(this, which)
                renderDailyWisdom()
                renderSettingsTexts()
            }
            .show()
    }

    private fun showFullHoroscopeDialog() {
        val h = DailyContent.getTodayHoroscope(PrefsManager.getZodiacIndex(this))
        val msg = "${h.summary}\n\n" +
            "Relations :\n${h.love}\n\n" +
            "Activité & Travail :\n${h.work}\n\n" +
            "Conseil du jour :\n${h.advice}"
        AlertDialog.Builder(this)
            .setTitle("Horoscope — ${h.signLabel}")
            .setMessage(msg)
            .setNeutralButton("Changer de signe") { _, _ -> showZodiacPicker() }
            .setPositiveButton("Fermer", null)
            .show()
    }

    // ==================== TAB SWITCHING & DATA ====================
    private fun showTab(tab: Int) {
        activeTab = tab
        pageSpringboard.visibility = if (tab == 0) View.VISIBLE else View.GONE
        pageCollections.visibility = if (tab == 1) View.VISIBLE else View.GONE
        pageApps.visibility = if (tab == 2) View.VISIBLE else View.GONE
        pageBooks.visibility = if (tab == 3) View.VISIBLE else View.GONE
        pageSettings.visibility = if (tab == 4) View.VISIBLE else View.GONE
        updateTabStyles()
        when (tab) {
            0 -> { renderDailyWisdom(); renderSpringboard() }
            1 -> renderCollections()
            2 -> renderAppsList()
            3 -> renderBooksTab()
            4 -> renderSettingsTexts()
        }
    }

    private fun loadDeviceData() {
        allApps = AppRepository.loadAllApps(this)
        recentApps = AppRepository.getRecentlyOpenedApps(this, allApps, 12)
        if (ContactsRepository.hasPermission(this)) {
            contacts = ContactsRepository.loadContacts(this)
        }
        renderSpringboard()
        if (activeTab == 1) renderCollections()
        if (activeTab == 2) renderAppsList()
    }

    // ==================== SPRINGBOARD (RECENTLY OPENED APPS ON HOME) ====================
    private fun setupSpringboard() {
        rvSpringboard.layoutManager = LinearLayoutManager(this)
        springboardAdapter = SpringboardAdapter(emptyList(), palette)
        rvSpringboard.adapter = springboardAdapter

        etSpringboard.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                btnClearSpringboard.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                renderDailyWisdom()
                renderSpringboard()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        etSpringboard.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                val actions = buildSpringboardActions(etSpringboard.text.toString().trim())
                if (actions.isNotEmpty()) {
                    actions.first().onExecute()
                    true
                } else false
            } else false
        }

        btnClearSpringboard.setOnClickListener { etSpringboard.setText("") }
    }

    private fun renderSpringboard() {
        val q = etSpringboard.text?.toString()?.trim() ?: ""
        tvSpringboardSection.text = if (q.isEmpty()) "DERNIÈRES APPLICATIONS OUVERTES" else "ACTIONS INTELLIGENTES"
        springboardAdapter.update(buildSpringboardActions(q), palette)
    }

    private fun buildSpringboardActions(raw: String): List<SpringboardAction> {
        if (raw.isEmpty()) {
            return recentApps.take(10).map { app ->
                SpringboardAction(
                    glyph = if (app.isWorkProfile) "■" else "›",
                    title = app.label,
                    subtitle = if (app.isWorkProfile) "Dernière ouverte • PRO" else "Dernière ouverte",
                    icon = app.icon,
                    onExecute = { AppRepository.launchApp(this, app) }
                )
            }
        }

        val actions = mutableListOf<SpringboardAction>()
        val lower = raw.lowercase(Locale.FRANCE)

        val digitsOnly = raw.replace(Regex("[\\s.\\-()]"), "")
        if (digitsOnly.matches(Regex("^\\+?\\d{4,15}$"))) {
            actions.add(SpringboardAction("☎", "Appeler $raw", "Composeur téléphonique") { dialNumber(raw) })
            actions.add(SpringboardAction("✉", "Envoyer un SMS à $raw", "Message texte") { sendSms(raw, "") })
        }

        val contactQuery = if (raw.startsWith("@")) raw.substring(1).trim() else raw
        if (contactQuery.length >= 2) {
            val matchedContacts = contacts.filter {
                it.name.contains(contactQuery, ignoreCase = true) ||
                    it.phone.replace(" ", "").contains(contactQuery)
            }.take(3)
            for (c in matchedContacts) {
                actions.add(SpringboardAction("☎", "Appeler ${c.name}", c.phone) { dialNumber(c.phone) })
                actions.add(SpringboardAction("✉", "SMS à ${c.name}", c.phone) { sendSms(c.phone, "") })
            }
            if (raw.startsWith("@") && !ContactsRepository.hasPermission(this)) {
                actions.add(SpringboardAction("@", "Autoriser l'accès aux Contacts", "Requis pour appeler par @nom") {
                    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
                })
            }
        }

        val matchedApps = allApps.filter { it.label.contains(raw, ignoreCase = true) }.take(4)
        for (app in matchedApps) {
            actions.add(
                SpringboardAction(
                    glyph = "›",
                    title = "Ouvrir ${app.label}",
                    subtitle = if (app.isWorkProfile) "Application Pro" else "Application",
                    icon = app.icon,
                    onExecute = {
                        etSpringboard.setText("")
                        AppRepository.launchApp(this, app)
                    }
                )
            )
        }

        val looksLikeUrl = lower.startsWith("http://") || lower.startsWith("https://") ||
            Regex("^[a-z0-9\\-]+\\.[a-z]{2,}(/.*)?$").matches(lower)
        if (looksLikeUrl) {
            val fullUrl = if (lower.startsWith("http")) raw else "https://$raw"
            actions.add(SpringboardAction("↗", "Ouvrir l'adresse", fullUrl) { openUrl(fullUrl) })
            actions.add(SpringboardAction("◈", "S'abonner au flux RSS", "Ajouter aux Actualités") {
                addRssFeedUrl(fullUrl)
                etSpringboard.setText("")
            })
        }

        actions.add(SpringboardAction("✎", "Créer une note", "« $raw »") {
            addQuickNote(raw)
            etSpringboard.setText("")
        })

        actions.add(SpringboardAction("◷", "Créer un événement Agenda", raw) {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, raw)
            }
            try { startActivity(intent) } catch (_: Exception) {
                Toast.makeText(this, "Aucune appli Agenda trouvée", Toast.LENGTH_SHORT).show()
            }
        })

        val engine = PrefsManager.getSearchEngine(this)
        actions.add(SpringboardAction("⌕", "Rechercher sur $engine", "Recherche web privée") {
            val enc = URLEncoder.encode(raw, "UTF-8")
            openUrl(PrefsManager.getSearchUrl(this, enc))
            etSpringboard.setText("")
        })

        return actions
    }

    // ==================== COLLECTIONS (CONTACTS WINDOWS PHONE JUMP LIST + NOTES + RSS) ====================
    private fun setupCollections() {
        collLayoutManager = LinearLayoutManager(this)
        rvCollections.layoutManager = collLayoutManager
        collectionAdapter = CollectionAdapter(emptyList(), palette) { _ ->
            if (activeCollSub == 0 && contactHeaderPositions.isNotEmpty()) {
                showAlphabetJumpGrid("CONTACTS — ALLER À LA LETTRE", contactHeaderPositions) { idx ->
                    collLayoutManager.scrollToPositionWithOffset(idx, 0)
                }
            }
        }
        rvCollections.adapter = collectionAdapter

        subContacts.setOnClickListener { activeCollSub = 0; etCollInput.setText(""); renderCollections() }
        subNotes.setOnClickListener { activeCollSub = 1; etCollInput.setText(""); renderCollections() }
        subNews.setOnClickListener {
            activeCollSub = 2
            etCollInput.setText("")
            renderCollections()
            if (rssArticles.isEmpty() && !rssLoading) refreshRssFeeds()
        }

        etCollInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (activeTab == 1 && activeCollSub == 0) renderCollections()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnCollAdd.setOnClickListener {
            if (activeCollSub == 0) {
                if (contactHeaderPositions.isNotEmpty()) {
                    showAlphabetJumpGrid("CONTACTS — ALLER À LA LETTRE", contactHeaderPositions) { idx ->
                        collLayoutManager.scrollToPositionWithOffset(idx, 0)
                    }
                }
                return@setOnClickListener
            }
            val txt = etCollInput.text.toString().trim()
            if (txt.isEmpty()) return@setOnClickListener
            if (activeCollSub == 1) {
                addQuickNote(txt)
                etCollInput.setText("")
                renderCollections()
            } else if (activeCollSub == 2) {
                val url = if (txt.startsWith("http")) txt else "https://$txt"
                addRssFeedUrl(url)
                etCollInput.setText("")
            }
        }
    }

    private fun renderCollections() {
        updateCollectionSubTabs()
        when (activeCollSub) {
            0 -> { // Contacts with Windows Phone Alphabet Headers + Jump Grid!
                if (!ContactsRepository.hasPermission(this)) {
                    collInputBar.visibility = View.GONE
                    btnCollHelper.visibility = View.VISIBLE
                    btnCollHelper.text = "Autoriser l'accès aux Contacts"
                    btnCollHelper.setOnClickListener {
                        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
                    }
                    contactHeaderPositions = emptyMap()
                    collectionAdapter.update(emptyList(), palette)
                } else {
                    btnCollHelper.visibility = View.GONE
                    collInputBar.visibility = View.VISIBLE
                    etCollInput.setHint(R.string.contact_filter_hint)
                    btnCollAdd.text = "A–Z"

                    val q = etCollInput.text?.toString()?.trim() ?: ""
                    val filtered = if (q.isEmpty()) contacts else contacts.filter {
                        it.name.contains(q, ignoreCase = true) || it.phone.replace(" ", "").contains(q)
                    }

                    val rows = mutableListOf<CollectionListRow>()
                    val headerMap = mutableMapOf<String, Int>()
                    var lastLetter = ""
                    for (c in filtered) {
                        val letter = AlphabetHelper.bucketLetter(c.name)
                        if (letter != lastLetter) {
                            headerMap[letter] = rows.size
                            rows.add(CollectionListRow.LetterHeader(letter))
                            lastLetter = letter
                        }
                        rows.add(
                            CollectionListRow.Item(
                                title = if (c.starred) "★ ${c.name}" else c.name,
                                subtitle = c.phone,
                                onRowClick = { dialNumber(c.phone) },
                                action1Label = "☎",
                                onAction1 = { dialNumber(c.phone) },
                                action2Label = "✉",
                                onAction2 = { sendSms(c.phone, "") }
                            )
                        )
                    }
                    contactHeaderPositions = headerMap
                    collectionAdapter.update(rows, palette)
                }
            }
            1 -> {
                collInputBar.visibility = View.VISIBLE
                etCollInput.setHint(R.string.note_hint)
                btnCollAdd.text = "Noter"
                btnCollHelper.visibility = View.GONE
                val sorted = notes.sortedByDescending { it.pinned }
                val rows = sorted.map { note ->
                    CollectionListRow.Item(
                        title = if (note.pinned) "★ ${note.text}" else note.text,
                        subtitle = note.createdAt,
                        onRowClick = {
                            note.pinned = !note.pinned
                            PrefsManager.saveNotes(this, notes)
                            renderCollections()
                        },
                        action1Label = if (note.pinned) "★" else "☆",
                        onAction1 = {
                            note.pinned = !note.pinned
                            PrefsManager.saveNotes(this, notes)
                            renderCollections()
                        },
                        action2Label = "✕",
                        onAction2 = {
                            notes.removeAll { it.id == note.id }
                            PrefsManager.saveNotes(this, notes)
                            renderCollections()
                        }
                    )
                }
                collectionAdapter.update(rows, palette)
            }
            else -> {
                collInputBar.visibility = View.VISIBLE
                etCollInput.setHint(R.string.rss_hint)
                btnCollAdd.text = "Suivre"
                btnCollHelper.visibility = View.VISIBLE
                btnCollHelper.text = if (rssLoading) "Chargement des flux RSS…" else "↻ Actualiser les flux (${PrefsManager.loadRssFeeds(this).size} sources)"
                btnCollHelper.setOnClickListener { refreshRssFeeds() }
                btnCollHelper.setOnLongClickListener { showManageFeedsDialog(); true }
                val rows = rssArticles.map { art ->
                    CollectionListRow.Item(
                        title = art.title,
                        subtitle = "${art.source}${if (art.pubDate.isNotBlank()) " · ${art.pubDate}" else ""}",
                        onRowClick = { openUrl(art.link) }
                    )
                }
                collectionAdapter.update(rows, palette)
            }
        }
    }

    private fun refreshRssFeeds() {
        rssLoading = true
        if (activeTab == 1 && activeCollSub == 2) renderCollections()
        val feeds = PrefsManager.loadRssFeeds(this)
        executor.execute {
            val fetched = RssRepository.fetchFeeds(feeds)
            mainHandler.post {
                rssLoading = false
                rssArticles = fetched
                if (activeTab == 1 && activeCollSub == 2) renderCollections()
            }
        }
    }

    private fun addRssFeedUrl(url: String) {
        val feeds = PrefsManager.loadRssFeeds(this)
        if (!feeds.contains(url)) {
            feeds.add(0, url)
            PrefsManager.saveRssFeeds(this, feeds)
        }
        Toast.makeText(this, "Flux RSS ajouté", Toast.LENGTH_SHORT).show()
        refreshRssFeeds()
    }

    private fun showManageFeedsDialog() {
        val feeds = PrefsManager.loadRssFeeds(this)
        if (feeds.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("Supprimer un flux RSS")
            .setItems(feeds.toTypedArray()) { _, which ->
                feeds.removeAt(which)
                PrefsManager.saveRssFeeds(this, feeds)
                refreshRssFeeds()
            }
            .setNegativeButton("Fermer", null)
            .show()
    }

    private fun addQuickNote(text: String) {
        val dateStr = SimpleDateFormat("dd/MM · HH:mm", Locale.FRANCE).format(Date())
        notes.add(0, NoteItem(UUID.randomUUID().toString(), text, false, dateStr))
        PrefsManager.saveNotes(this, notes)
        Toast.makeText(this, "Note enregistrée", Toast.LENGTH_SHORT).show()
    }

    // ==================== APPS VIEW (WINDOWS PHONE ALPHABET HEADERS & JUMP GRID) ====================
    private fun setupApps() {
        appsLayoutManager = LinearLayoutManager(this)
        rvApps.layoutManager = appsLayoutManager
        appListAdapter = AppListAdapter(
            rows = emptyList(),
            pinnedKeys = PrefsManager.getPinnedApps(this).toSet(),
            palette = palette,
            onHeaderClick = { _ -> openAppsAlphabetJump() },
            onClick = { app -> AppRepository.launchApp(this, app) },
            onLongClick = { app -> showAppLongPressMenu(app) }
        )
        rvApps.adapter = appListAdapter

        etAppFilter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                btnClearAppFilter.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                renderAppsList()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        btnClearAppFilter.setOnClickListener { etAppFilter.setText("") }

        btnAppAlphaJump.setOnClickListener {
            vibrateSoft()
            if (activeAppFilterMode == 1) {
                activeAppFilterMode = 0
                renderAppsList()
            }
            openAppsAlphabetJump()
        }

        chipAppAll.setOnClickListener { activeAppFilterMode = 0; renderAppsList() }
        chipAppFreq.setOnClickListener { activeAppFilterMode = 1; renderAppsList() }
        chipAppPersonal.setOnClickListener { activeAppFilterMode = 2; renderAppsList() }
        chipAppWork.setOnClickListener { activeAppFilterMode = 3; renderAppsList() }
    }

    private fun openAppsAlphabetJump() {
        if (appHeaderPositions.isEmpty()) return
        showAlphabetJumpGrid("APPLICATIONS — ALLER À LA LETTRE", appHeaderPositions) { idx ->
            appsLayoutManager.scrollToPositionWithOffset(idx, 0)
        }
    }

    private fun renderAppsList() {
        updateAppFilterChips()
        val q = etAppFilter.text?.toString()?.trim() ?: ""
        val base = when (activeAppFilterMode) {
            1 -> {
                val recKeys = recentApps.map { it.uniqueKey() }.toSet()
                recentApps + allApps.filterNot { recKeys.contains(it.uniqueKey()) }
            }
            2 -> allApps.filter { !it.isWorkProfile }
            3 -> allApps.filter { it.isWorkProfile }
            else -> allApps
        }
        val filtered = if (q.isEmpty()) base else base.filter { it.label.contains(q, ignoreCase = true) }

        val rows = mutableListOf<AppListRow>()
        val headerMap = mutableMapOf<String, Int>()
        val showAlphabetHeaders = (activeAppFilterMode != 1) && q.isEmpty()

        if (showAlphabetHeaders) {
            var lastLetter = ""
            for (app in filtered) {
                val letter = AlphabetHelper.bucketLetter(app.label)
                if (letter != lastLetter) {
                    headerMap[letter] = rows.size
                    rows.add(AppListRow.LetterHeader(letter))
                    lastLetter = letter
                }
                rows.add(AppListRow.AppEntry(app))
            }
        } else {
            for (app in filtered) rows.add(AppListRow.AppEntry(app))
        }

        appHeaderPositions = headerMap
        appListAdapter.update(rows, PrefsManager.getPinnedApps(this).toSet(), palette)
    }

    private fun showAppLongPressMenu(app: AppItem) {
        val isPinned = PrefsManager.getPinnedApps(this).contains(app.uniqueKey())
        val pinLabel = if (isPinned) "Retirer du Point Rouge" else "Épingler au Point Rouge"
        AlertDialog.Builder(this)
            .setTitle(if (app.isWorkProfile) "${app.label} [PRO]" else app.label)
            .setItems(arrayOf(pinLabel, "Informations de l'application")) { _, which ->
                when (which) {
                    0 -> {
                        val added = PrefsManager.togglePinnedApp(this, app.uniqueKey())
                        Toast.makeText(
                            this,
                            if (added) "Épinglée au Point Rouge" else "Retirée du Point Rouge",
                            Toast.LENGTH_SHORT
                        ).show()
                        renderAppsList()
                    }
                    1 -> startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
                    )
                }
            }
            .show()
    }

    // ==================== EPUB READER & GOOGLE TTS AUDIO ====================
    private fun setupBooksAndTts() {
        rvBookLibrary.layoutManager = LinearLayoutManager(this)
        bookLibraryAdapter = CollectionAdapter(emptyList(), palette) {}
        rvBookLibrary.adapter = bookLibraryAdapter

        readerLayoutManager = LinearLayoutManager(this)
        rvReaderParagraphs.layoutManager = readerLayoutManager
        epubParagraphAdapter = EpubParagraphAdapter(emptyList(), -1, palette) { paraIdx ->
            vibrateSoft()
            currentParagraphIdx = paraIdx
            saveOpenBookProgress()
            if (ttsPlaying) {
                speakCurrentParagraph()
            } else {
                renderReaderChapter()
            }
        }
        rvReaderParagraphs.adapter = epubParagraphAdapter

        btnImportEpub.setOnClickListener {
            vibrateSoft()
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/epub+zip", "application/octet-stream", "*/*"))
            }
            pickEpubLauncher.launch(intent)
        }

        btnBackToLibrary.setOnClickListener {
            vibrateSoft()
            closeBookReader()
        }

        btnReaderChapters.setOnClickListener {
            vibrateSoft()
            showChaptersDialog()
        }

        btnTtsPlayPause.setOnClickListener {
            vibrateSoft()
            if (ttsPlaying) {
                stopTtsPlayback()
            } else {
                startTtsPlayback()
            }
        }

        btnTtsPrev.setOnClickListener {
            vibrateSoft()
            if (currentParagraphIdx > 0) {
                currentParagraphIdx--
                saveOpenBookProgress()
                if (ttsPlaying) speakCurrentParagraph() else renderReaderChapter()
            }
        }

        btnTtsNext.setOnClickListener {
            vibrateSoft()
            val paras = currentChapterParagraphs()
            if (currentParagraphIdx < paras.lastIndex) {
                currentParagraphIdx++
                saveOpenBookProgress()
                if (ttsPlaying) speakCurrentParagraph() else renderReaderChapter()
            }
        }

        btnTtsSpeed.setOnClickListener {
            vibrateSoft()
            val cur = PrefsManager.getTtsRate(this)
            val idx = TTS_SPEEDS.indexOfFirst { kotlin.math.abs(it - cur) < 0.05f }
            val nextRate = TTS_SPEEDS[(idx + 1) % TTS_SPEEDS.size]
            PrefsManager.setTtsRate(this, nextRate)
            tts?.setSpeechRate(nextRate)
            updateTtsButtons()
            if (ttsPlaying) speakCurrentParagraph()
        }

        btnTtsVoice.setOnClickListener {
            vibrateSoft()
            ensureTtsInitialized { showVoicePickerDialog() }
        }

        btnChapterPrev.setOnClickListener {
            vibrateSoft()
            if (currentChapterIdx > 0) {
                currentChapterIdx--
                currentParagraphIdx = 0
                saveOpenBookProgress()
                renderReaderChapter()
                if (ttsPlaying) speakCurrentParagraph()
            }
        }

        btnChapterNext.setOnClickListener {
            vibrateSoft()
            val epub = openParsedEpub ?: return@setOnClickListener
            if (currentChapterIdx < epub.chapters.lastIndex) {
                currentChapterIdx++
                currentParagraphIdx = 0
                saveOpenBookProgress()
                renderReaderChapter()
                if (ttsPlaying) speakCurrentParagraph()
            }
        }
    }

    private fun epubStorageDir(): File = File(filesDir, "epubs").apply { mkdirs() }

    private fun importEpubFromUri(uri: Uri) {
        Toast.makeText(this, "Importation du livre EPUB…", Toast.LENGTH_SHORT).show()
        executor.execute {
            try {
                val origName = queryDisplayName(uri) ?: "livre_${System.currentTimeMillis()}.epub"
                val id = UUID.randomUUID().toString()
                val destFile = File(epubStorageDir(), "${id}.epub")
                contentResolver.openInputStream(uri)?.use { inp ->
                    FileOutputStream(destFile).use { out -> inp.copyTo(out) }
                } ?: throw IllegalStateException("Fichier illisible")

                val parsed = EpubParser.parse(destFile)
                val title = parsed.title.ifBlank { origName.removeSuffix(".epub") }
                val meta = EpubBookMeta(
                    id = id,
                    fileName = destFile.name,
                    title = title,
                    author = parsed.author,
                    chapterCount = parsed.chapters.size,
                    lastChapter = 0,
                    lastParagraph = 0
                )
                mainHandler.post {
                    books.add(0, meta)
                    PrefsManager.saveBooks(this, books)
                    openBookInReader(meta, parsed)
                }
            } catch (e: Exception) {
                mainHandler.post {
                    Toast.makeText(this, "Erreur lecture EPUB : ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun renderBooksTab() {
        if (openParsedEpub != null && openBookMeta != null) {
            bookLibraryContainer.visibility = View.GONE
            bookReaderContainer.visibility = View.VISIBLE
            renderReaderChapter()
        } else {
            bookLibraryContainer.visibility = View.VISIBLE
            bookReaderContainer.visibility = View.GONE
            tvBooksEmpty.visibility = if (books.isEmpty()) View.VISIBLE else View.GONE
            val rows = books.map { b ->
                val sub = buildString {
                    if (b.author.isNotBlank()) append(b.author).append(" · ")
                    append("Chap. ${b.lastChapter + 1}/${b.chapterCount}")
                }
                CollectionListRow.Item(
                    title = b.title,
                    subtitle = sub,
                    onRowClick = { loadAndOpenBook(b) },
                    action1Label = "Lire",
                    onAction1 = { loadAndOpenBook(b) },
                    action2Label = "✕",
                    onAction2 = { deleteBook(b) }
                )
            }
            bookLibraryAdapter.update(rows, palette)
        }
    }

    private fun loadAndOpenBook(meta: EpubBookMeta) {
        val file = File(epubStorageDir(), meta.fileName)
        if (!file.exists()) {
            Toast.makeText(this, "Fichier EPUB introuvable", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Ouverture de ${meta.title}…", Toast.LENGTH_SHORT).show()
        executor.execute {
            try {
                val parsed = EpubParser.parse(file)
                mainHandler.post { openBookInReader(meta, parsed) }
            } catch (e: Exception) {
                mainHandler.post { Toast.makeText(this, "Erreur : ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun openBookInReader(meta: EpubBookMeta, parsed: ParsedEpub) {
        stopTtsPlayback()
        openBookMeta = meta
        openParsedEpub = parsed
        currentChapterIdx = meta.lastChapter.coerceIn(0, parsed.chapters.lastIndex)
        val paras = parsed.chapters[currentChapterIdx].paragraphs
        currentParagraphIdx = meta.lastParagraph.coerceIn(0, (paras.size - 1).coerceAtLeast(0))
        renderBooksTab()
        readerLayoutManager.scrollToPositionWithOffset(currentParagraphIdx, dp(40))
    }

    private fun closeBookReader() {
        stopTtsPlayback()
        saveOpenBookProgress()
        openParsedEpub = null
        openBookMeta = null
        renderBooksTab()
    }

    private fun deleteBook(meta: EpubBookMeta) {
        AlertDialog.Builder(this)
            .setTitle("Supprimer ce livre ?")
            .setMessage(meta.title)
            .setPositiveButton("Supprimer") { _, _ ->
                try { File(epubStorageDir(), meta.fileName).delete() } catch (_: Exception) {}
                books.removeAll { it.id == meta.id }
                PrefsManager.saveBooks(this, books)
                renderBooksTab()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun currentChapterParagraphs(): List<String> {
        val epub = openParsedEpub ?: return emptyList()
        val ch = epub.chapters.getOrNull(currentChapterIdx) ?: return emptyList()
        return ch.paragraphs
    }

    private fun renderReaderChapter() {
        val epub = openParsedEpub ?: return
        val ch = epub.chapters.getOrNull(currentChapterIdx) ?: return
        tvReaderTitle.text = ch.title
        tvChapterProgress.text = "Chap. ${currentChapterIdx + 1} / ${epub.chapters.size}  (§ ${currentParagraphIdx + 1}/${ch.paragraphs.size})"
        epubParagraphAdapter.update(ch.paragraphs, currentParagraphIdx, palette)
        updateTtsButtons()
    }

    private fun saveOpenBookProgress() {
        val meta = openBookMeta ?: return
        meta.lastChapter = currentChapterIdx
        meta.lastParagraph = currentParagraphIdx
        PrefsManager.saveBooks(this, books)
    }

    private fun showChaptersDialog() {
        val epub = openParsedEpub ?: return
        val names = epub.chapters.mapIndexed { i, c -> "${i + 1}. ${c.title}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Chapitres — ${epub.title}")
            .setItems(names) { _, which ->
                currentChapterIdx = which
                currentParagraphIdx = 0
                saveOpenBookProgress()
                renderReaderChapter()
                readerLayoutManager.scrollToPositionWithOffset(0, 0)
                if (ttsPlaying) speakCurrentParagraph()
            }
            .show()
    }

    private fun ensureTtsInitialized(onReady: () -> Unit) {
        if (ttsReady && tts != null) {
            onReady()
            return
        }
        // Try Google TTS engine first (just like Librera's Google voice option)
        tts = TextToSpeech(this, { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsEngineName = "Voix Google"
                configureTtsAndRun(onReady)
            } else {
                // Fallback to system default TTS engine
                try { tts?.shutdown() } catch (_: Exception) {}
                tts = TextToSpeech(this) { status2 ->
                    if (status2 == TextToSpeech.SUCCESS) {
                        ttsEngineName = "Voix système"
                        configureTtsAndRun(onReady)
                    } else {
                        mainHandler.post {
                            Toast.makeText(this, "Synthèse vocale indisponible sur cet appareil", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }, GOOGLE_TTS_PKG)
    }

    private fun configureTtsAndRun(onReady: () -> Unit) {
        val engine = tts ?: return
        ttsReady = true
        engine.language = Locale.FRANCE
        engine.setSpeechRate(PrefsManager.getTtsRate(this))
        val savedVoice = PrefsManager.getTtsVoice(this)
        if (savedVoice != null) {
            val match = try { engine.voices?.firstOrNull { it.name == savedVoice } } catch (_: Exception) { null }
            if (match != null) {
                try { engine.voice = match } catch (_: Exception) {}
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    if (!ttsPlaying) return@post
                    advanceTtsAfterParagraph()
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    ttsPlaying = false
                    updateTtsButtons()
                }
            }
        })
        mainHandler.post { onReady() }
    }

    private fun startTtsPlayback() {
        if (openParsedEpub == null) return
        ensureTtsInitialized {
            ttsPlaying = true
            updateTtsButtons()
            speakCurrentParagraph()
        }
    }

    private fun stopTtsPlayback() {
        ttsPlaying = false
        try { tts?.stop() } catch (_: Exception) {}
        updateTtsButtons()
    }

    private fun speakCurrentParagraph() {
        val paras = currentChapterParagraphs()
        if (paras.isEmpty()) {
            stopTtsPlayback()
            return
        }
        currentParagraphIdx = currentParagraphIdx.coerceIn(0, paras.lastIndex)
        saveOpenBookProgress()
        renderReaderChapter()
        readerLayoutManager.scrollToPositionWithOffset(currentParagraphIdx, dp(50))

        val text = paras[currentParagraphIdx]
        val params = Bundle()
        tts?.setSpeechRate(PrefsManager.getTtsRate(this))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "para_${currentChapterIdx}_${currentParagraphIdx}")
    }

    private fun advanceTtsAfterParagraph() {
        val epub = openParsedEpub ?: return
        val paras = currentChapterParagraphs()
        if (currentParagraphIdx < paras.lastIndex) {
            currentParagraphIdx++
            speakCurrentParagraph()
        } else if (currentChapterIdx < epub.chapters.lastIndex) {
            currentChapterIdx++
            currentParagraphIdx = 0
            speakCurrentParagraph()
        } else {
            stopTtsPlayback()
            Toast.makeText(this, "Fin du livre atteinte", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showVoicePickerDialog() {
        val engine = tts ?: return
        val voices: List<Voice> = try {
            engine.voices
                ?.filter { it.locale.language.equals("fr", ignoreCase = true) }
                ?.sortedBy { it.name }
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        val labels = mutableListOf<String>()
        voices.forEachIndexed { i, v ->
            val quality = if (v.quality >= Voice.QUALITY_HIGH) "HD" else "Std"
            val offline = if (v.isNetworkConnectionRequired) "En ligne" else "Hors ligne"
            labels.add("Français ${i + 1} ($quality · $offline) — ${v.name.takeLast(14)}")
        }
        labels.add("⚙ Ouvrir réglages Synthèse vocale Google")

        AlertDialog.Builder(this)
            .setTitle("Voix de lecture ($ttsEngineName)")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which < voices.size) {
                    val chosen = voices[which]
                    try { engine.voice = chosen } catch (_: Exception) {}
                    PrefsManager.setTtsVoice(this, chosen.name)
                    Toast.makeText(this, "Voix sélectionnée", Toast.LENGTH_SHORT).show()
                    if (ttsPlaying) speakCurrentParagraph()
                } else {
                    openTtsSystemSettings()
                }
            }
            .setNegativeButton("Fermer", null)
            .show()
    }

    private fun openTtsSystemSettings() {
        try {
            startActivity(Intent("com.android.settings.TTS_SETTINGS"))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    private fun updateTtsButtons() {
        btnTtsPlayPause.text = if (ttsPlaying) "⏸ Pause" else "▶ Lire ($ttsEngineName)"
        val rate = PrefsManager.getTtsRate(this)
        btnTtsSpeed.text = String.format(Locale.US, "%.2gx", rate)
    }

    // ==================== SETTINGS (FONT FORMAT, TEXT SIZE, E-INK, ETC.) ====================
    private fun setupSettings() {
        btnSetEInkMax.setOnClickListener { showEInkModePicker() }

        btnSetFontStyle.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Format / Police de texte")
                .setItems(PrefsManager.FONT_LABELS) { _, which ->
                    PrefsManager.setFontStyle(this, which)
                    applyThemeToUi()
                }
                .show()
        }

        btnSetTextSize.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Taille du texte")
                .setItems(PrefsManager.TEXT_SIZE_LABELS) { _, which ->
                    PrefsManager.setTextSizeIndex(this, which)
                    applyThemeToUi()
                }
                .show()
        }

        btnSetTheme.setOnClickListener {
            val next = !PrefsManager.isDarkTheme(this)
            PrefsManager.setDarkTheme(this, next)
            if (PrefsManager.getEInkMode(this) != PrefsManager.EINK_OFF) {
                setEInkMode(PrefsManager.EINK_OFF)
            } else {
                applyThemeToUi()
            }
        }

        btnSetDotSide.setOnClickListener {
            PrefsManager.setDotOnLeft(this, !PrefsManager.isDotOnLeft(this))
            applyThemeToUi()
        }

        btnSetWeatherCity.setOnClickListener { showChangeCityDialog() }
        btnSetZodiac.setOnClickListener { showZodiacPicker() }

        btnSetShowWisdom.setOnClickListener {
            PrefsManager.setShowWisdom(this, !PrefsManager.isShowWisdom(this))
            renderDailyWisdom()
            renderSettingsTexts()
        }

        btnSetSearchEngine.setOnClickListener {
            val engines = PrefsManager.SEARCH_ENGINES
            val cur = engines.indexOf(PrefsManager.getSearchEngine(this)).coerceAtLeast(0)
            PrefsManager.setSearchEngine(this, engines[(cur + 1) % engines.size])
            renderSettingsTexts()
        }

        btnOpenTtsSettings.setOnClickListener { openTtsSystemSettings() }

        btnCopyAdbEInk.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("ADB E-Ink", EInkController.ADB_GRANT_CMD))
            Toast.makeText(this, "Commande copiée dans le presse-papiers", Toast.LENGTH_LONG).show()
        }

        btnOpenDisplaySettings.setOnClickListener { openDisplaySettings() }
        btnOpenUsagePerm.setOnClickListener { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        btnSetDefaultHome.setOnClickListener { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
    }

    private fun renderSettingsTexts() {
        val einkMode = PrefsManager.getEInkMode(this)
        val einkLabel = when (einkMode) {
            PrefsManager.EINK_WHITE -> "E-Ink Blanc (tout en blanc)"
            PrefsManager.EINK_BLACK -> "E-Ink Noir (tout en noir)"
            else -> "Standard"
        }
        val dark = PrefsManager.isDarkTheme(this)
        val dotLeft = PrefsManager.isDotOnLeft(this)
        val hasSys = EInkController.hasSystemSecureWrite(this)

        btnSetEInkMax.text = "Mode E-Ink : $einkLabel"
        btnSetFontStyle.text = "Police / Format : ${PrefsManager.FONT_LABELS[PrefsManager.getFontStyle(this)]}"
        btnSetTextSize.text = "Taille du texte : ${PrefsManager.TEXT_SIZE_LABELS[PrefsManager.getTextSizeIndex(this)]}"
        btnSetTheme.text = "Thème standard : ${if (dark) "Sombre" else "Clair"}"
        btnSetDotSide.text = "Point Rouge : ${if (dotLeft) "À gauche" else "À droite"}"
        btnSetWeatherCity.text = "Ville Météo : ${PrefsManager.getWeatherCity(this)}"
        btnSetZodiac.text = "Signe astrologique : ${DailyContent.ZODIAC_SIGNS[PrefsManager.getZodiacIndex(this)]}"
        btnSetShowWisdom.text = "Horoscope & Citation : ${if (PrefsManager.isShowWisdom(this)) "Affichés" else "Masqués"}"
        btnSetSearchEngine.text = "Recherche web privée : ${PrefsManager.getSearchEngine(this)}"

        tvEInkSystemHint.text = if (hasSys) {
            "Permission monochrome système active : E-Ink Blanc ou Noir bascule aussi tout Android en niveaux de gris matériel."
        } else {
            "Le bouton E-INK bascule entre Standard, E-Ink Blanc et E-Ink Noir. Pour étendre le monochrome à TOUTES les applis Android, exécutez une fois la commande ADB/Shizuku ci-dessous ou ouvrez Affichage / NXTPAPER."
        }
    }

    // ==================== VOLLA RED DOT (PURE TEXT — NO ICONS!) ====================
    @SuppressLint("ClickableViewAccessibility")
    private fun setupRedDotGesture() {
        redDotScrim.setOnClickListener { closeRedDotMenu() }

        btnRedDot.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dotDownX = event.rawX
                    dotDownY = event.rawY
                    dotDragged = false
                    hoveredMenuIdx = -1
                    vibrateSoft()
                    openRedDotMenu()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dist = kotlin.math.hypot((event.rawX - dotDownX).toDouble(), (event.rawY - dotDownY).toDouble())
                    if (dist > dp(16)) dotDragged = true
                    if (dotDragged) updateRedDotHover(event.rawX, event.rawY)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dotDragged) {
                        val idx = hoveredMenuIdx
                        closeRedDotMenu()
                        if (idx in redDotActions.indices) {
                            vibrateSoft()
                            redDotActions[idx].execute()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    closeRedDotMenu()
                    true
                }
                else -> false
            }
        }
    }

    private fun openRedDotMenu() {
        // Pure text only — no small icons!
        val actions = mutableListOf<QuickMenuAction>()
        actions.add(QuickMenuAction("E-Ink Blanc") { setEInkMode(PrefsManager.EINK_WHITE) })
        actions.add(QuickMenuAction("E-Ink Noir") { setEInkMode(PrefsManager.EINK_BLACK) })
        actions.add(QuickMenuAction("Mode Standard") { setEInkMode(PrefsManager.EINK_OFF) })
        actions.add(QuickMenuAction("Téléphone") { dialNumber("") })
        actions.add(QuickMenuAction("Messages") { sendSms("", "") })
        actions.add(QuickMenuAction("Appareil photo") {
            try { startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) } catch (_: Exception) {}
        })
        actions.add(QuickMenuAction("Nouvelle note") {
            showTab(1)
            activeCollSub = 1
            renderCollections()
            etCollInput.requestFocus()
        })
        actions.add(QuickMenuAction("Lire mes EPUB") { showTab(3) })

        val appByKey = allApps.associateBy { it.uniqueKey() }
        for (key in PrefsManager.getPinnedApps(this)) {
            val app = appByKey[key] ?: continue
            actions.add(QuickMenuAction(app.label) { AppRepository.launchApp(this, app) })
        }

        redDotActions = actions
        llRedDotMenu.removeAllViews()
        redDotItemViews.clear()

        llRedDotMenu.background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(palette.bg)
            setStroke(palette.strokeWidthPx, palette.border)
        }

        val leftSide = PrefsManager.isDotOnLeft(this)
        val lpMenu = llRedDotMenu.layoutParams as FrameLayout.LayoutParams
        lpMenu.gravity = Gravity.BOTTOM or (if (leftSide) Gravity.START else Gravity.END)
        llRedDotMenu.layoutParams = lpMenu

        actions.forEachIndexed { idx, act ->
            val tv = TextView(this).apply {
                text = act.label
                typeface = palette.typefaceBold
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f * palette.fontScale)
                setTextColor(palette.textPrimary)
                setPadding(dp(16), dp(11), dp(16), dp(11))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(palette.surface)
                    if (palette.isEInkMax) setStroke(palette.strokeWidthPx, palette.border)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx < actions.size - 1) bottomMargin = dp(6)
                }
                setOnClickListener {
                    closeRedDotMenu()
                    act.execute()
                }
            }
            redDotItemViews.add(tv)
            llRedDotMenu.addView(tv)
        }

        redDotScrim.setBackgroundColor(palette.scrim)
        redDotScrim.visibility = View.VISIBLE
    }

    private fun updateRedDotHover(rawX: Float, rawY: Float) {
        var found = -1
        val loc = IntArray(2)
        for (i in redDotItemViews.indices) {
            val v = redDotItemViews[i]
            v.getLocationOnScreen(loc)
            if (rawX >= loc[0] - dp(20) && rawX <= loc[0] + v.width + dp(20) &&
                rawY >= loc[1] && rawY <= loc[1] + v.height
            ) {
                found = i
                break
            }
        }
        if (found != hoveredMenuIdx) {
            hoveredMenuIdx = found
            if (found != -1) vibrateSoft()
            for (i in redDotItemViews.indices) {
                val tv = redDotItemViews[i]
                val sel = i == hoveredMenuIdx
                tv.setTextColor(if (sel) palette.accentText else palette.textPrimary)
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(if (sel) palette.accent else palette.surface)
                    if (palette.isEInkMax) setStroke(palette.strokeWidthPx, palette.border)
                }
            }
        }
    }

    private fun closeRedDotMenu() {
        redDotScrim.visibility = View.GONE
        hoveredMenuIdx = -1
    }

    // ==================== THEME, TYPOGRAPHY & E-INK STYLING ====================
    private fun styleText(tv: TextView, baseSp: Float, bold: Boolean = false, color: Int = palette.textPrimary) {
        tv.typeface = if (bold) palette.typefaceBold else palette.typeface
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * palette.fontScale)
        tv.setTextColor(color)
    }

    private fun applyThemeToUi() {
        palette = EInkController.buildPalette(this)
        rootContainer.setBackgroundColor(palette.bg)
        bottomDivider.setBackgroundColor(palette.border)
        bottomDockBar.setBackgroundColor(palette.bg)

        // Header: Clock, Date, Weather
        styleText(tvClock, 48f, bold = false, color = palette.textPrimary)
        styleText(tvDate, 14f, bold = true, color = palette.textSecondary)
        styleBox(weatherBox, 14)
        tvWeatherIcon.setTextColor(palette.textPrimary)
        styleText(tvWeatherTemp, 14.5f, bold = true, color = palette.textPrimary)
        styleText(tvWeatherCity, 10.5f, bold = false, color = palette.textMuted)

        // Daily Wisdom Card
        styleBox(dailyWisdomCard, 14)
        styleText(tvHoroscopeSign, 11f, bold = true, color = palette.accentText)
        tvHoroscopeSign.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(palette.accent)
        }
        styleText(tvHoroscopeHeader, 10f, bold = true, color = palette.textMuted)
        styleText(tvHoroscopePreview, 12.5f, bold = false, color = palette.textPrimary)
        wisdomDivider.setBackgroundColor(palette.border)
        styleText(tvQuoteText, 12.5f, bold = false, color = palette.textPrimary)
        styleText(tvQuoteAuthor, 11f, bold = true, color = palette.textMuted)

        styleText(tvSpringboardSection, 10.5f, bold = true, color = palette.textMuted)

        styleBox(springboardBox, 16)
        styleText(etSpringboard, 14.5f, bold = false, color = palette.textPrimary)
        etSpringboard.setHintTextColor(palette.textMuted)
        btnClearSpringboard.setTextColor(palette.textSecondary)

        styleBox(appSearchBox, 12)
        styleText(etAppFilter, 14f, bold = false, color = palette.textPrimary)
        etAppFilter.setHintTextColor(palette.textMuted)
        btnClearAppFilter.setTextColor(palette.textSecondary)
        styleText(btnAppAlphaJump, 12.5f, bold = true, color = palette.accentText)
        btnAppAlphaJump.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(palette.accent)
        }

        styleBox(etCollInput, 12)
        styleText(etCollInput, 14f, bold = false, color = palette.textPrimary)
        etCollInput.setHintTextColor(palette.textMuted)
        styleText(btnCollAdd, 12.5f, bold = true, color = palette.accentText)
        btnCollAdd.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(palette.accent)
        }
        styleBox(btnCollHelper, 12)
        styleText(btnCollHelper, 12.5f, bold = true, color = palette.textPrimary)

        // EPUB Library & Reader styling
        styleText(tvBooksHeader, 11f, bold = true, color = palette.textMuted)
        styleText(tvBooksEmpty, 13.5f, bold = false, color = palette.textMuted)
        styleText(btnImportEpub, 14f, bold = true, color = palette.accentText)
        btnImportEpub.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(palette.accent)
        }
        styleBox(btnBackToLibrary, 10)
        styleText(btnBackToLibrary, 12f, bold = true, color = palette.textPrimary)
        styleText(tvReaderTitle, 13.5f, bold = true, color = palette.textPrimary)
        styleBox(btnReaderChapters, 10)
        styleText(btnReaderChapters, 12f, bold = true, color = palette.textPrimary)
        readerDivider.setBackgroundColor(palette.border)

        styleBox(ttsControlBar, 14)
        for (b in listOf(btnTtsPrev, btnTtsNext, btnTtsSpeed, btnTtsVoice, btnChapterPrev, btnChapterNext)) {
            styleBox(b, 10)
            styleText(b, 12f, bold = true, color = palette.textPrimary)
        }
        styleText(btnTtsPlayPause, 12.5f, bold = true, color = palette.accentText)
        btnTtsPlayPause.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(palette.accent)
        }
        styleText(tvChapterProgress, 11.5f, bold = false, color = palette.textMuted)

        // Bottom dock reorder if Red Dot on left
        reorderBottomDock(PrefsManager.isDotOnLeft(this))

        btnEInkSwitch.text = when (palette.einkMode) {
            PrefsManager.EINK_WHITE -> "BLANC"
            PrefsManager.EINK_BLACK -> "NOIR"
            else -> "E-INK"
        }
        val einkActive = palette.isEInkMax
        btnEInkSwitch.typeface = palette.typefaceBold
        btnEInkSwitch.setTextColor(if (einkActive) palette.accentText else palette.textPrimary)
        btnEInkSwitch.background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(if (einkActive) palette.accent else palette.surface)
            setStroke(palette.strokeWidthPx, if (einkActive) palette.accent else palette.border)
        }

        btnRedDot.setTextColor(palette.accentText)
        btnRedDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(palette.accent)
        }

        // Settings cards
        styleText(tvSetTitle, 11.5f, bold = true, color = palette.textMuted)
        styleText(tvSetSystemHeader, 11.5f, bold = true, color = palette.textMuted)
        styleBox(tvEInkSystemHint, 12)
        styleText(tvEInkSystemHint, 12f, bold = false, color = palette.textSecondary)
        for (btn in listOf(
            btnSetEInkMax, btnSetFontStyle, btnSetTextSize, btnSetTheme,
            btnSetDotSide, btnSetWeatherCity, btnSetZodiac, btnSetShowWisdom,
            btnSetSearchEngine, btnOpenTtsSettings, btnCopyAdbEInk,
            btnOpenDisplaySettings, btnOpenUsagePerm, btnSetDefaultHome
        )) {
            styleBox(btn, 12)
            styleText(btn, 13.5f, bold = false, color = palette.textPrimary)
        }

        updateTabStyles()
        updateCollectionSubTabs()
        updateAppFilterChips()
        renderSettingsTexts()
        renderSpringboard()
        if (activeTab == 1) renderCollections()
        if (activeTab == 2) renderAppsList()
        if (activeTab == 3) renderBooksTab()
    }

    private fun reorderBottomDock(dotLeft: Boolean) {
        val currentFirstIsDot = bottomDockBar.getChildAt(0) == btnRedDot
        if (currentFirstIsDot == dotLeft) return
        bottomDockBar.removeAllViews()
        if (dotLeft) {
            bottomDockBar.addView(btnRedDot)
            bottomDockBar.addView(btnEInkSwitch)
            bottomDockBar.addView(tabSpringboard)
            bottomDockBar.addView(tabCollections)
            bottomDockBar.addView(tabApps)
            bottomDockBar.addView(tabBooks)
            bottomDockBar.addView(tabSettings)
        } else {
            bottomDockBar.addView(tabSpringboard)
            bottomDockBar.addView(tabCollections)
            bottomDockBar.addView(tabApps)
            bottomDockBar.addView(tabBooks)
            bottomDockBar.addView(tabSettings)
            bottomDockBar.addView(btnEInkSwitch)
            bottomDockBar.addView(btnRedDot)
        }
    }

    private fun styleBox(v: View, radiusDp: Int) {
        v.background = GradientDrawable().apply {
            cornerRadius = dp(radiusDp).toFloat()
            setColor(palette.surface)
            setStroke(palette.strokeWidthPx, palette.border)
        }
    }

    private fun updateTabStyles() {
        val tabs = listOf(tabSpringboard, tabCollections, tabApps, tabBooks, tabSettings)
        tabs.forEachIndexed { idx, tv ->
            val sel = idx == activeTab
            tv.typeface = if (sel) palette.typefaceBold else palette.typeface
            tv.setTextColor(if (sel) palette.accentText else palette.textMuted)
            tv.background = if (sel) {
                GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(palette.accent)
                }
            } else null
        }
    }

    private fun updateCollectionSubTabs() {
        val subs = listOf(subContacts, subNotes, subNews)
        subs.forEachIndexed { idx, tv ->
            val sel = idx == activeCollSub
            styleText(tv, 12.5f, bold = true, color = if (sel) palette.accentText else palette.textPrimary)
            tv.background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (sel) palette.accent else palette.surface)
                setStroke(palette.strokeWidthPx, if (sel) palette.accent else palette.border)
            }
        }
    }

    private fun updateAppFilterChips() {
        val chips = listOf(chipAppAll, chipAppFreq, chipAppPersonal, chipAppWork)
        chips.forEachIndexed { idx, tv ->
            val sel = idx == activeAppFilterMode
            styleText(tv, 11.5f, bold = true, color = if (sel) palette.accentText else palette.textPrimary)
            tv.background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (sel) palette.accent else palette.surface)
                setStroke(palette.strokeWidthPx, if (sel) palette.accent else palette.border)
            }
        }
    }

    // ==================== SYSTEM INTENTS & HELPERS ====================
    private fun updateClock() {
        val now = Date()
        tvClock.text = SimpleDateFormat("HH:mm", Locale.FRANCE).format(now)
        tvDate.text = SimpleDateFormat("EEEE d MMMM", Locale.FRANCE)
            .format(now)
            .replaceFirstChar { it.uppercase() }
    }

    private fun dialNumber(num: String) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num"))
        try { startActivity(intent) } catch (_: Exception) {}
    }

    private fun sendSms(num: String, body: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$num")).apply {
            if (body.isNotEmpty()) putExtra("sms_body", body)
        }
        try { startActivity(intent) } catch (_: Exception) {}
    }

    private fun openUrl(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {
            Toast.makeText(this, "Impossible d'ouvrir le lien", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openDisplaySettings() {
        try { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CONTACTS && ContactsRepository.hasPermission(this)) {
            contacts = ContactsRepository.loadContacts(this)
            renderCollections()
            renderSpringboard()
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrateSoft() {
        try {
            val vib = getSystemService(VIBRATOR_SERVICE) as? Vibrator ?: return
            vib.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
