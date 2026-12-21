package com.volla.einklauncher

import android.Manifest
import android.annotation.SuppressLint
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
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        private const val REQ_CONTACTS = 8011
    }

    private lateinit var rootContainer: FrameLayout
    private lateinit var bottomDivider: View
    private lateinit var bottomDockBar: LinearLayout
    private lateinit var tabSpringboard: TextView
    private lateinit var tabCollections: TextView
    private lateinit var tabApps: TextView
    private lateinit var tabSettings: TextView
    private lateinit var btnEInkSwitch: TextView

    private lateinit var pageSpringboard: View
    private lateinit var pageCollections: View
    private lateinit var pageApps: View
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

    private lateinit var appSearchBox: View
    private lateinit var etAppFilter: EditText
    private lateinit var btnClearAppFilter: TextView
    private lateinit var chipAppFreq: TextView
    private lateinit var chipAppAll: TextView
    private lateinit var chipAppPersonal: TextView
    private lateinit var chipAppWork: TextView
    private lateinit var rvApps: RecyclerView

    private lateinit var tvSetTitle: TextView
    private lateinit var tvSetSystemHeader: TextView
    private lateinit var tvEInkSystemHint: TextView
    private lateinit var btnSetEInkMax: TextView
    private lateinit var btnSetTheme: TextView
    private lateinit var btnSetDotSide: TextView
    private lateinit var btnSetWeatherCity: TextView
    private lateinit var btnSetZodiac: TextView
    private lateinit var btnSetShowWisdom: TextView
    private lateinit var btnSetSearchEngine: TextView
    private lateinit var btnCopyAdbEInk: TextView
    private lateinit var btnOpenDisplaySettings: TextView
    private lateinit var btnOpenUsagePerm: TextView
    private lateinit var btnSetDefaultHome: TextView

    private lateinit var redDotScrim: FrameLayout
    private lateinit var llRedDotMenu: LinearLayout
    private lateinit var btnRedDot: TextView

    private lateinit var springboardAdapter: SpringboardAdapter
    private lateinit var appListAdapter: AppListAdapter
    private lateinit var collectionAdapter: CollectionAdapter

    private lateinit var palette: Palette
    private var activeTab = 0 // 0=Springboard, 1=Collections, 2=Apps, 3=Settings
    private var activeCollSub = 0 // 0=Contacts, 1=Notes, 2=News
    private var activeAppFilterMode = 0 // 0=Freq, 1=A-Z, 2=Personal, 3=Work
    private var quoteOffset = 0

    private var allApps: List<AppItem> = emptyList()
    private var frequentApps: List<AppItem> = emptyList()
    private var contacts: List<ContactItem> = emptyList()
    private var notes: MutableList<NoteItem> = mutableListOf()
    private var rssArticles: List<RssArticle> = emptyList()
    private var currentWeather: WeatherSnapshot? = null
    private var rssLoading = false
    private var lastWeatherFetchMs = 0L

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
        setupSettings()
        setupRedDotGesture()
        setupBackHandler()

        notes = PrefsManager.loadNotes(this)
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
                    redDotScrim.visibility == View.VISIBLE -> closeRedDotMenu()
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
        tabSettings = findViewById(R.id.tabSettings)
        btnEInkSwitch = findViewById(R.id.btnEInkSwitch)

        pageSpringboard = findViewById(R.id.pageSpringboard)
        pageCollections = findViewById(R.id.pageCollections)
        pageApps = findViewById(R.id.pageApps)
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
        chipAppFreq = findViewById(R.id.chipAppFreq)
        chipAppAll = findViewById(R.id.chipAppAll)
        chipAppPersonal = findViewById(R.id.chipAppPersonal)
        chipAppWork = findViewById(R.id.chipAppWork)
        rvApps = findViewById(R.id.rvApps)

        tvSetTitle = findViewById(R.id.tvSetTitle)
        tvSetSystemHeader = findViewById(R.id.tvSetSystemHeader)
        tvEInkSystemHint = findViewById(R.id.tvEInkSystemHint)
        btnSetEInkMax = findViewById(R.id.btnSetEInkMax)
        btnSetTheme = findViewById(R.id.btnSetTheme)
        btnSetDotSide = findViewById(R.id.btnSetDotSide)
        btnSetWeatherCity = findViewById(R.id.btnSetWeatherCity)
        btnSetZodiac = findViewById(R.id.btnSetZodiac)
        btnSetShowWisdom = findViewById(R.id.btnSetShowWisdom)
        btnSetSearchEngine = findViewById(R.id.btnSetSearchEngine)
        btnCopyAdbEInk = findViewById(R.id.btnCopyAdbEInk)
        btnOpenDisplaySettings = findViewById(R.id.btnOpenDisplaySettings)
        btnOpenUsagePerm = findViewById(R.id.btnOpenUsagePerm)
        btnSetDefaultHome = findViewById(R.id.btnSetDefaultHome)

        redDotScrim = findViewById(R.id.redDotScrim)
        llRedDotMenu = findViewById(R.id.llRedDotMenu)
        btnRedDot = findViewById(R.id.btnRedDot)
    }

    // ==================== BOTTOM NAVIGATION & E-INK (WHITE / BLACK / STD) ====================
    private fun setupBottomBar() {
        tabSpringboard.setOnClickListener { showTab(0) }
        tabCollections.setOnClickListener { showTab(1) }
        tabApps.setOnClickListener { showTab(2) }
        tabSettings.setOnClickListener { showTab(3) }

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
            PrefsManager.EINK_WHITE -> if (sysOk) "E-Ink Blanc (tout en blanc + monochrome système)" else "E-Ink Blanc activé"
            PrefsManager.EINK_BLACK -> if (sysOk) "E-Ink Noir (tout en noir + monochrome système)" else "E-Ink Noir activé"
            else -> "Mode standard activé"
        }
        Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
    }

    private fun showEInkModePicker() {
        val options = arrayOf(
            "Standard (thème Volla)",
            "☀ E-Ink Blanc (fond blanc, encre noire)",
            "☾ E-Ink Noir (fond noir, encre blanche)",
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

    // ==================== CLOCK, DATE, WEATHER, HOROSCOPE & QUOTE ====================
    private fun setupHomeHeaderAndWisdom() {
        tvClock.setOnClickListener {
            vibrateSoft()
            openClockApp()
        }

        tvDate.setOnClickListener {
            vibrateSoft()
            openCalendarApp()
        }

        weatherBox.setOnClickListener {
            vibrateSoft()
            if (!launchInstalledWeatherApp()) {
                showWeatherDetailDialog()
            }
        }
        weatherBox.setOnLongClickListener {
            vibrateSoft()
            showWeatherDetailDialog()
            true
        }

        tvHoroscopeSign.setOnClickListener {
            vibrateSoft()
            showZodiacPicker()
        }

        tvHoroscopePreview.setOnClickListener {
            vibrateSoft()
            showFullHoroscopeDialog()
        }

        tvQuoteText.setOnClickListener {
            vibrateSoft()
            quoteOffset++
            renderDailyWisdom()
        }
        tvQuoteAuthor.setOnClickListener {
            vibrateSoft()
            quoteOffset++
            renderDailyWisdom()
        }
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
                try {
                    startActivity(it)
                    return
                } catch (_: Exception) {}
            }
        }
        val clockApp = allApps.firstOrNull {
            it.label.contains("horloge", true) ||
                it.label.contains("clock", true) ||
                it.packageName.contains("deskclock", true) ||
                it.packageName.contains("clock", true)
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
                it.label.contains("agenda", true) ||
                    it.label.contains("calendrier", true) ||
                    it.label.contains("calendar", true) ||
                    it.packageName.contains("calendar", true)
                )
        } ?: allApps.firstOrNull {
            it.label.contains("agenda", true) || it.packageName.contains("calendar", true)
        }
        if (calApp != null && AppRepository.launchApp(this, calApp)) return
        Toast.makeText(this, "Application Agenda introuvable", Toast.LENGTH_SHORT).show()
    }

    private fun launchInstalledWeatherApp(): Boolean {
        val weatherApp = allApps.firstOrNull {
            it.label.contains("météo", true) ||
                it.label.contains("meteo", true) ||
                it.label.contains("weather", true) ||
                it.packageName.contains("weather", true) ||
                it.packageName.contains("meteo", true)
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
            "Aucune donnée météo en cache pour $city.\nVérifiez votre connexion puis appuyez sur Actualiser."
        }

        AlertDialog.Builder(this)
            .setTitle("Météo — $city")
            .setMessage(msg)
            .setPositiveButton("Actualiser") { _, _ ->
                Toast.makeText(this, "Mise à jour météo…", Toast.LENGTH_SHORT).show()
                refreshWeatherAsync(force = true)
            }
            .setNeutralButton("Changer de ville") { _, _ ->
                showChangeCityDialog()
            }
            .setNegativeButton("Fermer", null)
            .show()
    }

    private fun showChangeCityDialog() {
        val input = EditText(this).apply {
            setText(PrefsManager.getWeatherCity(this@MainActivity))
            hint = "Nom de la ville (ex : Beauvais, Paris…)"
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
                        mainHandler.post {
                            Toast.makeText(this, "Ville introuvable (vérifiez la connexion)", Toast.LENGTH_SHORT).show()
                        }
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
            .setTitle("Choisir votre signe astrologique")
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
            "♥ Relations :\n${h.love}\n\n" +
            "◆ Activité & Travail :\n${h.work}\n\n" +
            "✦ Conseil du jour :\n${h.advice}"
        AlertDialog.Builder(this)
            .setTitle("Horoscope — ${h.signLabel}")
            .setMessage(msg)
            .setNeutralButton("Changer de signe") { _, _ -> showZodiacPicker() }
            .setPositiveButton("Fermer", null)
            .show()
    }

    private fun showTab(tab: Int) {
        activeTab = tab
        pageSpringboard.visibility = if (tab == 0) View.VISIBLE else View.GONE
        pageCollections.visibility = if (tab == 1) View.VISIBLE else View.GONE
        pageApps.visibility = if (tab == 2) View.VISIBLE else View.GONE
        pageSettings.visibility = if (tab == 3) View.VISIBLE else View.GONE
        updateTabStyles()
        when (tab) {
            0 -> {
                renderDailyWisdom()
                renderSpringboard()
            }
            1 -> renderCollections()
            2 -> renderAppsList()
            3 -> renderSettingsTexts()
        }
    }

    private fun loadDeviceData() {
        allApps = AppRepository.loadAllApps(this)
        frequentApps = AppRepository.getFrequentApps(this, allApps, 12)
        if (ContactsRepository.hasPermission(this)) {
            contacts = ContactsRepository.loadContacts(this)
        }
        renderSpringboard()
        if (activeTab == 1) renderCollections()
        if (activeTab == 2) renderAppsList()
    }

    // ==================== SPRINGBOARD (INTELLIGENT TEXT FIELD) ====================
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
        tvSpringboardSection.text = if (q.isEmpty()) "APPLICATIONS FRÉQUENTES" else "ACTIONS INTELLIGENTES"
        springboardAdapter.update(buildSpringboardActions(q), palette)
    }

    private fun buildSpringboardActions(raw: String): List<SpringboardAction> {
        if (raw.isEmpty()) {
            return frequentApps.take(8).map { app ->
                SpringboardAction(
                    glyph = if (app.isWorkProfile) "■" else "›",
                    title = app.label,
                    subtitle = if (app.isWorkProfile) "Application professionnelle" else "Ouvrir l'application",
                    onExecute = { AppRepository.launchApp(this, app) }
                )
            }
        }

        val actions = mutableListOf<SpringboardAction>()
        val lower = raw.lowercase(Locale.FRANCE)

        val digitsOnly = raw.replace(Regex("[\\s.\\-()]"), "")
        if (digitsOnly.matches(Regex("^\\+?\\d{4,15}$"))) {
            actions.add(SpringboardAction("☎", "Appeler $raw", "Ouvrir le composeur téléphonique") { dialNumber(raw) })
            actions.add(SpringboardAction("✉", "Envoyer un SMS à $raw", "Nouveau message texte") { sendSms(raw, "") })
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
                actions.add(SpringboardAction("@", "Autoriser l'accès aux Contacts", "Requis pour appeler et écrire par @nom") {
                    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
                })
            }
        }

        val matchedApps = allApps.filter { it.label.contains(raw, ignoreCase = true) }.take(4)
        for (app in matchedApps) {
            actions.add(
                SpringboardAction(
                    glyph = if (app.isWorkProfile) "■" else "▸",
                    title = "Ouvrir ${app.label}",
                    subtitle = if (app.isWorkProfile) "Application Pro" else "Application",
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

        actions.add(
            SpringboardAction("✎", "Créer une note", "« $raw »") {
                addQuickNote(raw)
                etSpringboard.setText("")
            }
        )

        actions.add(
            SpringboardAction("◷", "Créer un événement Agenda", raw) {
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, raw)
                }
                try { startActivity(intent) } catch (_: Exception) {
                    Toast.makeText(this, "Aucune appli Agenda trouvée", Toast.LENGTH_SHORT).show()
                }
            }
        )

        val engine = PrefsManager.getSearchEngine(this)
        actions.add(
            SpringboardAction("⌕", "Rechercher sur $engine", "Recherche web privée") {
                val enc = URLEncoder.encode(raw, "UTF-8")
                openUrl(PrefsManager.getSearchUrl(this, enc))
                etSpringboard.setText("")
            }
        )

        return actions
    }

    // ==================== COLLECTIONS ====================
    private fun setupCollections() {
        rvCollections.layoutManager = LinearLayoutManager(this)
        collectionAdapter = CollectionAdapter(emptyList(), palette)
        rvCollections.adapter = collectionAdapter

        subContacts.setOnClickListener { activeCollSub = 0; renderCollections() }
        subNotes.setOnClickListener { activeCollSub = 1; renderCollections() }
        subNews.setOnClickListener {
            activeCollSub = 2
            renderCollections()
            if (rssArticles.isEmpty() && !rssLoading) refreshRssFeeds()
        }

        btnCollAdd.setOnClickListener {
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
            0 -> {
                collInputBar.visibility = View.GONE
                if (!ContactsRepository.hasPermission(this)) {
                    btnCollHelper.visibility = View.VISIBLE
                    btnCollHelper.text = "Autoriser l'accès aux Contacts"
                    btnCollHelper.setOnClickListener {
                        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
                    }
                    collectionAdapter.update(emptyList(), palette)
                } else {
                    btnCollHelper.visibility = View.GONE
                    val rows = contacts.map { c ->
                        CollectionRowModel(
                            title = if (c.starred) "★ ${c.name}" else c.name,
                            subtitle = c.phone,
                            onRowClick = { dialNumber(c.phone) },
                            action1Label = "☎",
                            onAction1 = { dialNumber(c.phone) },
                            action2Label = "✉",
                            onAction2 = { sendSms(c.phone, "") }
                        )
                    }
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
                    CollectionRowModel(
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
                btnCollHelper.setOnLongClickListener {
                    showManageFeedsDialog()
                    true
                }
                val rows = rssArticles.map { art ->
                    CollectionRowModel(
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

    // ==================== APPS VIEW ====================
    private fun setupApps() {
        rvApps.layoutManager = LinearLayoutManager(this)
        appListAdapter = AppListAdapter(
            items = emptyList(),
            pinnedKeys = PrefsManager.getPinnedApps(this).toSet(),
            palette = palette,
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

        chipAppFreq.setOnClickListener { activeAppFilterMode = 0; renderAppsList() }
        chipAppAll.setOnClickListener { activeAppFilterMode = 1; renderAppsList() }
        chipAppPersonal.setOnClickListener { activeAppFilterMode = 2; renderAppsList() }
        chipAppWork.setOnClickListener { activeAppFilterMode = 3; renderAppsList() }
    }

    private fun renderAppsList() {
        updateAppFilterChips()
        val q = etAppFilter.text?.toString()?.trim() ?: ""
        val base = when (activeAppFilterMode) {
            0 -> {
                val freqKeys = frequentApps.map { it.uniqueKey() }.toSet()
                frequentApps + allApps.filterNot { freqKeys.contains(it.uniqueKey()) }
            }
            2 -> allApps.filter { !it.isWorkProfile }
            3 -> allApps.filter { it.isWorkProfile }
            else -> allApps
        }
        val filtered = if (q.isEmpty()) base else base.filter { it.label.contains(q, ignoreCase = true) }
        appListAdapter.update(filtered, PrefsManager.getPinnedApps(this).toSet(), palette)
    }

    private fun showAppLongPressMenu(app: AppItem) {
        val isPinned = PrefsManager.getPinnedApps(this).contains(app.uniqueKey())
        val pinLabel = if (isPinned) "Retirer du Point Rouge" else "Épingler au Point Rouge ●"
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
                    1 -> {
                        startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
                        )
                    }
                }
            }
            .show()
    }

    // ==================== SETTINGS ====================
    private fun setupSettings() {
        btnSetEInkMax.setOnClickListener { showEInkModePicker() }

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
            val next = !PrefsManager.isDotOnLeft(this)
            PrefsManager.setDotOnLeft(this, next)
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
            PrefsManager.EINK_WHITE -> "E-Ink BLANC ☀ (tout en blanc)"
            PrefsManager.EINK_BLACK -> "E-Ink NOIR ☾ (tout en noir)"
            else -> "Standard (Volla)"
        }
        val dark = PrefsManager.isDarkTheme(this)
        val dotLeft = PrefsManager.isDotOnLeft(this)
        val hasSys = EInkController.hasSystemSecureWrite(this)

        btnSetEInkMax.text = "Mode E-Ink : $einkLabel"
        btnSetTheme.text = "Thème standard : ${if (dark) "Sombre" else "Clair"}"
        btnSetDotSide.text = "Barre du bas — Point Rouge : ${if (dotLeft) "À gauche" else "À droite"}"
        btnSetWeatherCity.text = "Ville Météo : ${PrefsManager.getWeatherCity(this)}"
        btnSetZodiac.text = "Signe astrologique : ${DailyContent.ZODIAC_SIGNS[PrefsManager.getZodiacIndex(this)]}"
        btnSetShowWisdom.text = "Horoscope & Citation sur l'accueil : ${if (PrefsManager.isShowWisdom(this)) "Oui" else "Non"}"
        btnSetSearchEngine.text = "Recherche web privée : ${PrefsManager.getSearchEngine(this)}"

        tvEInkSystemHint.text = if (hasSys) {
            "✓ Permission monochrome système active : E-Ink Blanc ou Noir passe aussi tout Android en niveaux de gris matériel."
        } else {
            "Le bouton E-INK en bas bascule entre Standard, E-Ink Blanc ☀ et E-Ink Noir ☾. Pour passer également TOUTES les autres applis Android en monochrome matériel, accordez la permission via ADB/Shizuku ci-dessous ou ouvrez Affichage / NXTPAPER."
        }
    }

    // ==================== VOLLA RED DOT (TOUCH-DRAG-RELEASE FROM BOTTOM DOCK) ====================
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
                    if (dotDragged) {
                        updateRedDotHover(event.rawX, event.rawY)
                    }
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
        val actions = mutableListOf<QuickMenuAction>()
        actions.add(QuickMenuAction("☀ E-Ink Blanc (Papier)") { setEInkMode(PrefsManager.EINK_WHITE) })
        actions.add(QuickMenuAction("☾ E-Ink Noir (Encre)") { setEInkMode(PrefsManager.EINK_BLACK) })
        actions.add(QuickMenuAction("○ Mode Standard") { setEInkMode(PrefsManager.EINK_OFF) })
        actions.add(QuickMenuAction("☎ Téléphone") { dialNumber("") })
        actions.add(QuickMenuAction("✉ Messages") { sendSms("", "") })
        actions.add(QuickMenuAction("◎ Appareil photo") {
            try { startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) } catch (_: Exception) {}
        })
        actions.add(QuickMenuAction("✎ Nouvelle note") {
            showTab(1)
            activeCollSub = 1
            renderCollections()
            etCollInput.requestFocus()
        })

        val appByKey = allApps.associateBy { it.uniqueKey() }
        for (key in PrefsManager.getPinnedApps(this)) {
            val app = appByKey[key] ?: continue
            actions.add(QuickMenuAction("▸ ${app.label}") { AppRepository.launchApp(this, app) })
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
                textSize = 14f
                setTextColor(palette.textPrimary)
                setPadding(dp(14), dp(11), dp(14), dp(11))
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

    // ==================== THEME & E-INK (WHITE / BLACK / STD) STYLING ====================
    private fun applyThemeToUi() {
        palette = EInkController.buildPalette(this)
        rootContainer.setBackgroundColor(palette.bg)
        bottomDivider.setBackgroundColor(palette.border)
        bottomDockBar.setBackgroundColor(palette.bg)

        // Header: Clock, Date, Weather
        tvClock.setTextColor(palette.textPrimary)
        tvDate.setTextColor(palette.textSecondary)
        styleBox(weatherBox, 14)
        tvWeatherIcon.setTextColor(palette.textPrimary)
        tvWeatherTemp.setTextColor(palette.textPrimary)
        tvWeatherCity.setTextColor(palette.textMuted)

        // Daily Wisdom Card (Horoscope + French Quote)
        styleBox(dailyWisdomCard, 14)
        tvHoroscopeSign.setTextColor(palette.accentText)
        tvHoroscopeSign.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(palette.accent)
        }
        tvHoroscopeHeader.setTextColor(palette.textMuted)
        tvHoroscopePreview.setTextColor(palette.textPrimary)
        wisdomDivider.setBackgroundColor(palette.border)
        tvQuoteText.setTextColor(palette.textPrimary)
        tvQuoteAuthor.setTextColor(palette.textMuted)

        tvSpringboardSection.setTextColor(palette.textMuted)

        styleBox(springboardBox, 16)
        etSpringboard.setTextColor(palette.textPrimary)
        etSpringboard.setHintTextColor(palette.textMuted)
        btnClearSpringboard.setTextColor(palette.textSecondary)

        styleBox(appSearchBox, 12)
        etAppFilter.setTextColor(palette.textPrimary)
        etAppFilter.setHintTextColor(palette.textMuted)
        btnClearAppFilter.setTextColor(palette.textSecondary)

        styleBox(etCollInput, 12)
        etCollInput.setTextColor(palette.textPrimary)
        etCollInput.setHintTextColor(palette.textMuted)
        btnCollAdd.setTextColor(palette.accentText)
        btnCollAdd.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(palette.accent)
        }
        styleBox(btnCollHelper, 12)
        btnCollHelper.setTextColor(palette.textPrimary)

        // Reorder bottom dock if Red Dot is set to left side
        reorderBottomDock(PrefsManager.isDotOnLeft(this))

        // E-Ink Switch label & styling (STD / ☀ BLANC / ☾ NOIR)
        btnEInkSwitch.text = when (palette.einkMode) {
            PrefsManager.EINK_WHITE -> "☀ BLANC"
            PrefsManager.EINK_BLACK -> "☾ NOIR"
            else -> "E-INK"
        }
        val einkActive = palette.isEInkMax
        btnEInkSwitch.setTextColor(if (einkActive) palette.accentText else palette.textPrimary)
        btnEInkSwitch.background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(if (einkActive) palette.accent else palette.surface)
            setStroke(palette.strokeWidthPx, if (einkActive) palette.accent else palette.border)
        }

        // Signature Volla Red Dot in Bottom Dock
        btnRedDot.setTextColor(palette.accentText)
        btnRedDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(palette.accent)
        }

        // Settings cards
        tvSetTitle.setTextColor(palette.textMuted)
        tvSetSystemHeader.setTextColor(palette.textMuted)
        styleBox(tvEInkSystemHint, 12)
        tvEInkSystemHint.setTextColor(palette.textSecondary)
        for (btn in listOf(
            btnSetEInkMax, btnSetTheme, btnSetDotSide, btnSetWeatherCity,
            btnSetZodiac, btnSetShowWisdom, btnSetSearchEngine,
            btnCopyAdbEInk, btnOpenDisplaySettings, btnOpenUsagePerm, btnSetDefaultHome
        )) {
            styleBox(btn, 12)
            btn.setTextColor(palette.textPrimary)
        }

        updateTabStyles()
        updateCollectionSubTabs()
        updateAppFilterChips()
        renderSettingsTexts()
        renderSpringboard()
        if (activeTab == 1) renderCollections()
        if (activeTab == 2) renderAppsList()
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
            bottomDockBar.addView(tabSettings)
        } else {
            bottomDockBar.addView(tabSpringboard)
            bottomDockBar.addView(tabCollections)
            bottomDockBar.addView(tabApps)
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
        val tabs = listOf(tabSpringboard, tabCollections, tabApps, tabSettings)
        tabs.forEachIndexed { idx, tv ->
            val sel = idx == activeTab
            tv.setTextColor(if (sel) palette.accentText else palette.textMuted)
            tv.background = if (sel) {
                GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(palette.accent)
                }
            } else null
        }
    }

    private fun updateCollectionSubTabs() {
        val subs = listOf(subContacts, subNotes, subNews)
        subs.forEachIndexed { idx, tv ->
            val sel = idx == activeCollSub
            tv.setTextColor(if (sel) palette.accentText else palette.textPrimary)
            tv.background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (sel) palette.accent else palette.surface)
                setStroke(palette.strokeWidthPx, if (sel) palette.accent else palette.border)
            }
        }
    }

    private fun updateAppFilterChips() {
        val chips = listOf(chipAppFreq, chipAppAll, chipAppPersonal, chipAppWork)
        chips.forEachIndexed { idx, tv ->
            val sel = idx == activeAppFilterMode
            tv.setTextColor(if (sel) palette.accentText else palette.textPrimary)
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
        try {
            startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        } catch (_: Exception) {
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
