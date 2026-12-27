package org.einklauncher.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ComponentName
import android.content.ContentUris
import android.content.IntentFilter
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Telephony
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.text.Editable
import android.text.Layout
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.widget.ImageViewCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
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
        private const val TAB_SPRINGBOARD = 0
        private const val TAB_APPS = 1
        private const val TAB_COLLECTIONS = 2
        private const val TAB_BOOKS = 3
        private const val TAB_SETTINGS = 4
        private const val TAB_CONTACTS = 5
        private const val TAB_HUB = 6
        private const val TAB_ACTIVE_FRAMES = 7

        private const val APP_FILTER_ALL = 0
        private const val APP_FILTER_FREQ = 1
        private const val APP_FILTER_PERSONAL = 2
        private const val APP_FILTER_WORK = 3

        private const val COLL_NOTES = 0
        private const val COLL_NEWS = 1
        private const val COLL_SPORTS = 2
        private const val BOOKS_SUB_EPUB = 0
        private const val BOOKS_SUB_GB = 1

        private const val REQ_CONTACTS = 1001
        private const val REQ_CALENDAR = 1002
        private const val REQ_ACTIVITY_RECOGNITION = 1003
        private const val REQ_LOCATION_SPEED = 1004
        private const val REQ_SMS = 1005
        private const val GOOGLE_TTS_PKG = "com.google.android.tts"
        private val TTS_SPEEDS = floatArrayOf(0.85f, 1.0f, 1.15f, 1.30f, 1.50f)
    }

    private data class QuickMenuAction(val label: String, val execute: () -> Unit)

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var palette: Palette
    private var activeTab = TAB_SPRINGBOARD
    private var homeFeedFilter = "Tout"
    // SMS non lus de l'accueil : cache chargé en arrière-plan.
    private var unreadSmsCache: List<LiveNotifItem> = emptyList()
    private var unreadSmsLoading = false
    private var unreadSmsDirty = true
    private var unreadSmsLoadedMs = 0L
    private var pendingSetupIndex = -1
    private var previousTabBeforeContacts = TAB_SPRINGBOARD
    private var previousTabBeforeHub = TAB_SPRINGBOARD
    private var activeAppFilterMode = APP_FILTER_PERSONAL
    private var activeCollSub = COLL_NEWS
    private var activeBooksSub = BOOKS_SUB_EPUB

    // Data
    private var allApps: List<AppItem> = emptyList()
    private var contacts: List<ContactItem> = emptyList()
    private var notes: MutableList<NoteItem> = mutableListOf()
    private var rssArticles: List<RssArticle> = emptyList()
    private var books: MutableList<EpubBookMeta> = mutableListOf()
    private var gbRoms: MutableList<GbRomMeta> = mutableListOf()
    private var retroGames: MutableList<RetroGameMeta> = mutableListOf()
    private var activeGameConsoleFilter: String = "all"
    private var weatherSnapshot: WeatherSnapshot? = null
    private var quoteDayOffset = 0
    private var batteryPct = -1
    private var batteryCharging = false
    private var readingSessionStartMs = 0L
    private var sportMatches: List<SportMatch> = emptyList()
    private var sportsLoading = false
    private var lastSportsFetchMs = 0L
    private var lastRssFetchMs = 0L

    // Live MediaSession / Album Art state
    private var mediaSessionManager: MediaSessionManager? = null
    private var activeMediaController: MediaController? = null
    private var mediaSessionsListenerRegistered = false
    private var lastLoadedArtUri: String? = null
    private val remoteArtCache = HashMap<String, Bitmap>()
    private val mediaGrayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    private val activeSessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        mainHandler.post { attachBestMediaController(controllers ?: emptyList()) }
    }

    private val mediaControllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            mainHandler.post { updateMusicShortcutLabel() }
        }
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            mainHandler.post { updateMusicShortcutLabel() }
        }
        override fun onSessionDestroyed() {
            mainHandler.post { refreshActiveMediaSessions() }
        }
    }
    private var nextCalendarEvent: UpcomingCalendarEvent? = null
    private var lastCutoutTopPx = 0
    private var lastCutoutCenterWidthPx = 0
    private var lastCutoutLeftInsetPx = 0
    private var lastCutoutRightInsetPx = 0
    private var lastImeBottomPx = 0

    // Gentle tilt parallax sensor for bubbles
    private var sensorManager: SensorManager? = null
    private var tiltSensor: Sensor? = null
    private var tiltRegistered = false
    private var filteredTiltX = 0f
    private var filteredTiltY = 0f

    // Daily Step Counter & Instant Bike GPS Speedometer
    private var stepCounterSensor: Sensor? = null
    private var stepDetectorSensor: Sensor? = null
    private var stepSensorRegistered = false
    private var stepSensorAvailable = false
    private var todayStepsCount = 0L

    private var locationManager: LocationManager? = null
    private var bikeSpeedActive = false
    private var bikeSpeedRegistered = false
    private var currentBikeSpeedKmh: Float? = null
    private var maxBikeSpeedKmh = 0f
    private var lastSpeedLocation: Location? = null

    private val stepSensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null) return
            when (event.sensor.type) {
                Sensor.TYPE_STEP_COUNTER -> {
                    val raw = event.values[0].toLong()
                    todayStepsCount = PrefsManager.recordHardwareStepCounter(this@MainActivity, raw)
                    updateFitnessBarUi()
                }
                Sensor.TYPE_STEP_DETECTOR -> {
                    todayStepsCount = PrefsManager.incrementDetectorSteps(this@MainActivity)
                    updateFitnessBarUi()
                }
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private val bikeLocationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (location.hasAccuracy() && location.accuracy > 35f) return
            var rawKmh: Float? = null
            if (location.hasSpeed()) {
                rawKmh = location.speed * 3.6f
            } else {
                val prev = lastSpeedLocation
                if (prev != null) {
                    val dtSec = (location.time - prev.time) / 1000f
                    if (dtSec in 0.5f..8f) {
                        val distM = location.distanceTo(prev)
                        rawKmh = (distM / dtSec) * 3.6f
                    }
                }
            }
            lastSpeedLocation = location
            if (rawKmh == null || rawKmh.isNaN() || rawKmh > 110f) return
            val clamped = if (rawKmh < 1.2f) 0f else rawKmh
            val prevSpeed = currentBikeSpeedKmh
            val smoothed = if (prevSpeed == null || clamped == 0f) clamped else (prevSpeed * 0.30f + clamped * 0.70f)
            currentBikeSpeedKmh = smoothed
            if (smoothed > maxBikeSpeedKmh) maxBikeSpeedKmh = smoothed
            updateFitnessBarUi()
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {
            updateFitnessBarUi()
        }
        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER && bikeSpeedActive) {
                stopBikeSpeedGps(clearToggle = true)
                Toast.makeText(this@MainActivity, "GPS désactivé", Toast.LENGTH_SHORT).show()
            }
        }
    }
    private val tiltListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val homeBubblesActive = activeTab == TAB_SPRINGBOARD && scrollWatchBubbles.visibility == View.VISIBLE
            val afBubblesActive = activeTab == TAB_ACTIVE_FRAMES && afShowBubbles &&
                ::afBubblesView.isInitialized && afBubblesView.visibility == View.VISIBLE
            if (event == null || (!homeBubblesActive && !afBubblesActive)) return

            val rot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display?.rotation ?: Surface.ROTATION_0
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay.rotation
            }
            val (rx, ry) = when (rot) {
                Surface.ROTATION_90 -> event.values[1] to event.values[0]
                Surface.ROTATION_180 -> event.values[0] to -event.values[1]
                Surface.ROTATION_270 -> -event.values[1] to -event.values[0]
                else -> -event.values[0] to event.values[1]
            }
            val gx = (rx / 5f).coerceIn(-1f, 1f)
            val gy = (ry / 5f).coerceIn(-1f, 1f)
            filteredTiltX += (gx - filteredTiltX) * 0.24f
            filteredTiltY += (gy - filteredTiltY) * 0.24f

            if (homeBubblesActive) {
                watchBubblesView.setTiltOffset(filteredTiltX, filteredTiltY)
            }
            if (afBubblesActive) {
                afBubblesView.setTiltOffset(filteredTiltX, filteredTiltY)
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    // EPUB & TTS State
    private var openBookMeta: EpubBookMeta? = null
    private var openBookParsed: ParsedEpub? = null
    private var currentChapterIdx = 0
    private var currentParagraphIdx = 0
    private var currentPages: List<EpubPageSlice> = emptyList()
    private var currentPageIdx = 0
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsPlaying = false
    private var readerChromeVisible = false

    // Game Boy / GBC Emulator State
    private var openGbRomMeta: GbRomMeta? = null
    private var gbCore: GameBoyCore? = null
    @Volatile
    private var gbRunning = false
    private var gbThread: Thread? = null
    private lateinit var gbLibraryAdapter: CollectionAdapter

    // Adapters & LayoutManagers
    private lateinit var springboardAdapter: SpringboardAdapter
    private lateinit var appListAdapter: AppListAdapter
    private lateinit var appGridPagerAdapter: AppGridPagerAdapter
    private lateinit var collectionAdapter: CollectionAdapter
    private lateinit var contactsAdapter: CollectionAdapter
    private lateinit var bookLibraryAdapter: CollectionAdapter
    private lateinit var epubParagraphAdapter: EpubParagraphAdapter
    private lateinit var sportMatchAdapter: SportMatchAdapter

    private lateinit var appsLinearLM: LinearLayoutManager
    private lateinit var contactsLM: LinearLayoutManager
    private lateinit var readerLM: LinearLayoutManager
    private val appHeaderPositions = LinkedHashMap<String, Int>()
    private val contactHeaderPositions = LinkedHashMap<String, Int>()

    // Views — Root & Backgrounds
    private lateinit var rootContainer: FrameLayout
    private lateinit var mainForegroundColumn: LinearLayout
    private lateinit var ivWallpaper: ImageView
    private lateinit var vWallpaperScrim: View
    private lateinit var matrixRainView: MatrixRainView
    private lateinit var cyberpunkBgView: CyberpunkBgView
    private lateinit var themeArtBgView: ThemeArtBgView
    private var cachedWallpaperBitmap: Bitmap? = null
    private var currentKpopPhoto: KpopLoadedPhoto? = null
    private var kpopLoading = false

    // Pages
    private lateinit var pageSpringboard: View
    private lateinit var pageApps: View
    private lateinit var pageCollections: View
    private lateinit var pageBooks: View
    private lateinit var pageSettings: ScrollView
    private lateinit var pageContacts: View
    private lateinit var pageHub: FrameLayout
    private lateinit var homeActiveFramesContainer: FrameLayout

    // Springboard Views
    private lateinit var tvClock: TextView
    private lateinit var tvDate: TextView
    private lateinit var tvBatteryHome: TextView
    private lateinit var homeCutoutTopBar: LinearLayout
    private lateinit var homeCutoutSpacer: View
    private lateinit var tvSaintOfDay: TextView
    private lateinit var tvNextCalendarEvent: TextView
    private lateinit var weatherBox: View
    private lateinit var tvWeatherIcon: TextView
    private lateinit var tvWeatherTemp: TextView
    private lateinit var tvWeatherCity: TextView
    private lateinit var homeAiContainer: View
    private lateinit var etHomeAiQuestion: EditText
    private lateinit var btnHomeAiSend: TextView
    private lateinit var btnHomeAiPinned: TextView
    private lateinit var musicShortcutBar: View
    private lateinit var musicThumbFrame: FrameLayout
    private lateinit var ivMusicThumb: ImageView
    private lateinit var musicInfoBox: LinearLayout
    private lateinit var btnMusicOpen: TextView
    private lateinit var tvMusicSub: TextView
    private lateinit var btnMusicPrev: TextView
    private lateinit var btnMusicPlayPause: TextView
    private lateinit var btnMusicNext: TextView
    private lateinit var dailyWisdomCard: View
    private lateinit var tvQuoteText: TextView
    private lateinit var tvQuoteAuthor: TextView
    private lateinit var wisdomDivider: View
    private lateinit var tvHoroscopeHeader: TextView
    private lateinit var tvHoroscopeSign: TextView
    private lateinit var tvHoroscopePreview: TextView
    private lateinit var homeFitnessBar: LinearLayout
    private lateinit var tvStepsCount: TextView
    private lateinit var fitnessDivider: View
    private lateinit var btnBikeSpeed: TextView
    private lateinit var scrollWatchBubbles: ScrollView
    private lateinit var watchBubblesView: BubblesView
    private lateinit var tvKpopPhotoCaption: TextView
    private lateinit var homeFavDockContainer: LinearLayout

    // Apps Views
    private lateinit var chipAppAll: TextView
    private lateinit var chipAppFreq: TextView
    private lateinit var chipAppPersonal: TextView
    private lateinit var chipAppWork: TextView
    private lateinit var btnAppLayoutToggle: TextView
    private lateinit var btnAppAlphaJump: TextView
    private lateinit var rvApps: RecyclerView
    private lateinit var fastScrollApps: FastScrollAlphabetView
    private lateinit var tvFastScrollPopup: TextView
    private lateinit var appsPagedContainer: View
    private lateinit var vpAppsPages: ViewPager2
    private lateinit var tvAppsPageIndicator: TextView
    private var pagedRowsEffective = 5
    private lateinit var appSearchBox: View
    private lateinit var etAppFilter: EditText
    private lateinit var btnClearAppFilter: TextView
    private lateinit var appsContentArea: View
    private lateinit var appsSmartSection: View
    private lateinit var tvAppsSmartHeader: TextView
    private lateinit var rvAppSmartActions: RecyclerView

    // Collections Views (Notes & News)
    private lateinit var subNotes: TextView
    private lateinit var subNews: TextView
    private lateinit var subSport: TextView
    private lateinit var sportsContentContainer: View
    private lateinit var btnCollHelper: TextView
    private lateinit var rvCollections: RecyclerView
    private lateinit var collInputBar: View
    private lateinit var etCollInput: EditText
    private lateinit var btnCollAdd: TextView

    // Contacts Page Views (opened via Red Dot)
    private lateinit var btnContactsBack: TextView
    private lateinit var tvContactsTitle: TextView
    private lateinit var btnContactsAlphaJump: TextView
    private lateinit var rvContacts: RecyclerView
    private lateinit var contactSearchBox: View
    private lateinit var etContactFilter: EditText
    private lateinit var btnClearContactFilter: TextView

    // Books Views
    private lateinit var bookLibraryContainer: View
    private lateinit var tvBooksHeader: TextView
    private lateinit var readingStatsCard: View
    private lateinit var tvReadingStatsTitle: TextView
    private lateinit var tvReadingStatsBody: TextView
    private lateinit var tvBooksEmpty: TextView
    private lateinit var rvBookLibrary: RecyclerView
    private lateinit var btnImportEpub: TextView
    private lateinit var subBooksFromBooks: TextView
    private lateinit var subGbFromBooks: TextView
    private lateinit var gbLibraryContainer: View
    private lateinit var tvGbHeader: TextView
    private lateinit var btnConfigEmulators: TextView
    private lateinit var hsvGameConsoleFilters: android.widget.HorizontalScrollView
    private lateinit var llGameConsoleFilters: LinearLayout
    private lateinit var tvGbEmpty: TextView
    private lateinit var rvGbLibrary: RecyclerView
    private lateinit var btnImportGbRom: TextView
    private lateinit var subBooksFromGb: TextView
    private lateinit var subGbFromGb: TextView
    private lateinit var gbPlayerContainer: View
    private lateinit var gbCutoutTopBar: LinearLayout
    private lateinit var gbCutoutSpacer: View
    private lateinit var btnGbBack: TextView
    private lateinit var tvGbTitle: TextView
    private lateinit var tvGbClock: TextView
    private lateinit var gbScreenView: GameBoyScreenView
    private lateinit var btnGbSaveState: TextView
    private lateinit var btnGbLoadState: TextView
    private lateinit var btnGbPalette: TextView
    private lateinit var btnGbMute: TextView
    private lateinit var btnGbReset: TextView
    private lateinit var gbDpadView: GameBoyDpadView
    private lateinit var btnGbB: TextView
    private lateinit var btnGbA: TextView
    private lateinit var btnGbSelect: TextView
    private lateinit var btnGbStart: TextView
    private lateinit var bookReaderContainer: View
    private lateinit var btnBackToLibrary: TextView
    private lateinit var tvReaderTitle: TextView
    private lateinit var tvReaderClock: TextView
    private lateinit var readerCutoutTopBar: LinearLayout
    private lateinit var readerCutoutSpacer: View
    private lateinit var btnReaderModeToggle: TextView
    private lateinit var btnReaderChapters: TextView
    private lateinit var readerDivider: View
    private lateinit var rvReaderParagraphs: RecyclerView
    private lateinit var pagedReaderContainer: View
    private lateinit var tvPagedContent: TextView
    private lateinit var zonePagePrev: View
    private lateinit var zonePageMenu: View
    private lateinit var zonePageNext: View
    private lateinit var readerToolbarPanel: LinearLayout
    private lateinit var btnReaderTypography: TextView
    private lateinit var readerThinFooter: LinearLayout
    private lateinit var readerProgressTrack: FrameLayout
    private lateinit var readerProgressFill: View
    private lateinit var tvReaderMenuHint: TextView
    private lateinit var btnChapterPrev: TextView
    private lateinit var tvChapterProgress: TextView
    private lateinit var btnChapterNext: TextView
    private lateinit var ttsControlBar: View
    private lateinit var btnTtsPrev: TextView
    private lateinit var btnTtsPlayPause: TextView
    private lateinit var btnTtsNext: TextView
    private lateinit var btnTtsSpeed: TextView
    private lateinit var btnTtsVoice: TextView

    // Settings Views
    private lateinit var tvSetTitle: TextView
    private lateinit var btnSetTheme: TextView
    private lateinit var btnSetEInkMax: TextView
    private lateinit var btnSetFontStyle: TextView
    private lateinit var btnSetTextSize: TextView
    private lateinit var btnSetFlatUi: TextView
    private lateinit var btnSetDockStyle: TextView
    private lateinit var btnSetDockOrder: TextView
    private lateinit var btnSetHoldPageNav: TextView
    private lateinit var btnSetImmersiveFullscreen: TextView
    private lateinit var btnSetCameraPill: TextView
    private lateinit var btnSetCustomAccent: TextView
    private lateinit var btnSetCustomTextColor: TextView
    private lateinit var btnSetCustomBgColor: TextView
    private lateinit var btnSetWallpaperImage: TextView
    private lateinit var btnSetWallpaperBlur: TextView
    private lateinit var btnSetThemeAnim: TextView
    private lateinit var tvSetAppsHeader: TextView
    private lateinit var btnSetAppLayout: TextView
    private lateinit var btnSetGridSize: TextView
    private lateinit var btnSetShowIcons: TextView
    private lateinit var btnSetIconPack: TextView
    private lateinit var btnSetHiddenApps: TextView
    private lateinit var btnSetDotSide: TextView
    private lateinit var btnSetSecondDot: TextView
    private lateinit var btnSetSecondDotApps: TextView
    private lateinit var btnSetMusicShortcut: TextView
    private lateinit var btnSetMusicApp: TextView
    private lateinit var btnSetRecentBubbles: TextView
    private lateinit var btnSetBubbleColor: TextView
    private lateinit var btnSetHomeFavDock: TextView

    private lateinit var tvSportsHeader: TextView
    private lateinit var tvSportsUpdated: TextView
    private lateinit var tvSportsEmpty: TextView
    private lateinit var rvSports: RecyclerView
    private lateinit var btnSportsDrawer: TextView
    private lateinit var llSportLeagues: LinearLayout
    private lateinit var btnSportTopRefresh: TextView
    private lateinit var sportsDrawerScrim: View
    private lateinit var sportsDrawerPanel: LinearLayout
    private lateinit var tvSportsDrawerTitle: TextView
    private lateinit var sportsDrawerList: LinearLayout
    private var sportsDrawerOpen = false
    private lateinit var tvSetReadingHeader: TextView
    private lateinit var btnSetEpubMode: TextView
    private lateinit var btnSetEpubVolumeKeys: TextView
    private lateinit var btnSetWeatherCity: TextView
    private lateinit var btnSetZodiac: TextView
    private lateinit var btnSetShowWisdom: TextView
    private lateinit var btnSetShowFitness: TextView
    private lateinit var btnSetSearchEngine: TextView
    private lateinit var btnSetRssFeeds: TextView
    private lateinit var btnSetGeminiKey: TextView
    // Historique de la fenêtre IA, en session uniquement (rôle, texte).
    private val geminiHistory = mutableListOf<Pair<String, String>>()
    // Modèles Gemini résolus via ListModels, par ordre de préférence, mémorisés pour la session.
    private var geminiModels: List<String> = emptyList()
    // Vrai dès qu'un modèle refuse l'historique multi-tours : on envoie alors un seul message.
    private var geminiSingleTurnOnly = false
    private lateinit var tvSetSystemHeader: TextView
    private lateinit var btnSetDefaultHome: TextView
    private lateinit var btnOpenUsagePerm: TextView
    private lateinit var btnOpenNotifPerm: TextView
    private lateinit var btnOpenDisplaySettings: TextView
    private lateinit var btnOpenTtsSettings: TextView
    private lateinit var btnCopyAdbEInk: TextView
    private lateinit var tvEInkSystemHint: TextView

    // Bottom Dock & Overlays
    private lateinit var bottomDivider: View
    private lateinit var bottomDockBar: LinearLayout
    private var chromeHidden = false
    private val chromeShowRunnable = Runnable { setChromeHidden(false) }
    // Haut de l'accueil en surimpression (heure/date) + progression
    // d'animation indépendante des vues : sur les Active Frames, l'accueil
    // est GONE et son animateur ne tourne pas, d'où l'effet absent.
    private var chromeTopOverlay: LinearLayout? = null
    private var chromeAnimator: android.animation.ValueAnimator? = null
    private var chromeProgress = 0f
    private var chromeHeaderHeightPx = 0
    private lateinit var pageActiveFrames: LinearLayout
    private lateinit var tvActiveFramesPageTitle: TextView
    private lateinit var btnAfModeToggle: TextView
    private lateinit var btnAfBubbleSize: TextView
    private lateinit var afCardsHost: FrameLayout
    private lateinit var afBubblesView: BubblesView
    private lateinit var dockCenterActions: LinearLayout
    private lateinit var btnDockHome: FrameLayout
    private lateinit var ivDockHome: ImageView
    private lateinit var btnDockSearch: FrameLayout
    private lateinit var tvDockSearch: TextView
    private lateinit var btnDockEInk: FrameLayout
    private lateinit var tvDockEInk: TextView
    private var homeTarotWidget: HomeTarotWidget? = null
    private lateinit var universalSearchBox: LinearLayout
    private var universalSearchOpen = false
    private lateinit var etUniversalSearch: EditText
    private lateinit var btnClearUniversalSearch: TextView
    private var afShowBubbles = false
    private lateinit var btnAddAppFolder: TextView
    private lateinit var btnSmartSortToggle: TextView
    private lateinit var btnAppTextMode: TextView
    private lateinit var btnHomeRssPrev: TextView
    private lateinit var btnHomeRssNext: TextView
    private lateinit var tvHomeRssHeader: TextView
    private lateinit var tvHomeRssItem1: TextView
    private lateinit var tvHomeRssItem2: TextView
    private lateinit var btnHomeSportPrev: TextView
    private lateinit var btnHomeSportNext: TextView
    private lateinit var tvHomeSportHeader: TextView
    private lateinit var tvHomeSportItem1: TextView
    private lateinit var tvHomeSportItem2: TextView
    private var homeRssOffset = 0
    private var homeSportOffset = 0
    private var homeAutoFetched = false
    private lateinit var homeEpubCard: LinearLayout
    private lateinit var tvHomeEpubTitle: TextView
    private lateinit var tvHomeEpubStats: TextView
    private lateinit var btnHomeAddEpub: TextView
    private lateinit var homeGamesCard: LinearLayout
    private lateinit var tvHomeGamesTitle: TextView
    private lateinit var tvHomeGamesStats: TextView
    private lateinit var btnHomeAddGame: TextView
    private lateinit var btnCollBackHome: TextView
    private lateinit var btnBooksBackHome: TextView
    private lateinit var btnDockBackHome: TextView
    private lateinit var afColsSelector: LinearLayout
    private lateinit var btnAfColS: TextView
    private lateinit var btnAfColM: TextView
    private lateinit var btnAfColL: TextView
    private lateinit var btnAfColXL: TextView
    private lateinit var btnCameraFontSecret: View
    private lateinit var fontSliderPanel: LinearLayout
    private lateinit var tvFontSliderLabel: TextView
    private lateinit var seekGlobalFont: SeekBar
    private lateinit var btnCloseFontSlider: TextView
    private lateinit var hubSpacingSliderRow: LinearLayout
    private lateinit var tvHubSpacingLabel: TextView
    private lateinit var seekHubSpacing: SeekBar
    private lateinit var afSizeSliderPanel: LinearLayout
    private lateinit var tvAfSizeSliderLabel: TextView
    private lateinit var seekAfSize: SeekBar
    private lateinit var btnCloseAfSizeSlider: TextView
    private lateinit var btnSecondDot: FrameLayout
    private lateinit var tvSecondDotGlyph: TextView
    private lateinit var ivSecondDotPill: ImageView
    private lateinit var tabSpringboard: FrameLayout
    private lateinit var ivTabSpringboard: ImageView
    private lateinit var tvTabSpringboard: TextView
    private lateinit var indTabSpringboard: View
    private lateinit var tabApps: FrameLayout
    private lateinit var ivTabApps: ImageView
    private lateinit var tvTabApps: TextView
    private lateinit var indTabApps: View
    private lateinit var tabCollections: FrameLayout
    private lateinit var ivTabCollections: ImageView
    private lateinit var tvTabCollections: TextView
    private lateinit var indTabCollections: View
    private lateinit var tabBooks: FrameLayout
    private lateinit var ivTabBooks: ImageView
    private lateinit var tvTabBooks: TextView
    private lateinit var indTabBooks: View
    private lateinit var btnEInkSwitch: FrameLayout
    private lateinit var ivEInkSwitch: ImageView
    private lateinit var tvEInkSwitch: TextView
    private lateinit var tabSettings: FrameLayout
    private lateinit var ivTabSettings: ImageView
    private lateinit var tvTabSettings: TextView
    private lateinit var indTabSettings: View
    private lateinit var btnRedDot: FrameLayout
    private lateinit var tvRedDotGlyph: TextView
    private lateinit var ivRedDotPill: ImageView
    private lateinit var redDotScrim: FrameLayout
    private lateinit var redDotCard: FrameLayout
    private lateinit var redDotScrollView: ScrollView
    private lateinit var llRedDotMenu: LinearLayout

    // v2 Hold-Drag-Release state for Red Dot & 2nd Dot
    private var activeFloatingActions: List<QuickMenuAction> = emptyList()
    private val floatingMenuItemViews = mutableListOf<TextView>()
    private var activeFloatingAccent: Int = 0
    private var hoveredMenuIdx = -1
    private var dotDownX = 0f
    private var dotDownY = 0f
    private var dotDragged = false
    private lateinit var overlayAlphabetGrid: FrameLayout
    private lateinit var tvAlphaTitle: TextView
    private lateinit var btnCloseAlpha: TextView
    private lateinit var gridAlphaTiles: GridLayout
    private lateinit var tvHoldNavToast: TextView

    // Continuous hold-finger-on-screen page cycling state
    private var holdNavPending = false
    private var holdNavActive = false
    private var holdNavDownX = 0f
    private var holdNavDownY = 0f
    private val holdNavRunnable = object : Runnable {
        override fun run() {
            if (!holdNavPending && !holdNavActive) return
            if (!holdNavActive) {
                holdNavActive = true
                holdNavPending = false
                // Cancel child view touch/long-click cleanly
                val now = SystemClock.uptimeMillis()
                val cancelEv = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, holdNavDownX, holdNavDownY, 0)
                super@MainActivity.dispatchTouchEvent(cancelEv)
                cancelEv.recycle()
            }
            advanceToNextPageByHold()
            mainHandler.postDelayed(this, 750L)
        }
    }
    private val hideHoldToastRunnable = Runnable {
        tvHoldNavToast.visibility = View.GONE
    }

    private val pickEpubLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importEpubFromUri(uri)
    }

    private val pickGbRomLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importGbRomFromUri(uri)
    }

    private val pickWallpaperLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) importWallpaperFromUri(uri)
    }

    private val pickKpopPhotosLauncher = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (!uris.isNullOrEmpty()) importKpopCustomPhotos(uris)
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (level >= 0 && scale > 0) {
                batteryPct = (level * 100) / scale
                batteryCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
                updateBatteryDisplay()
            }
        }
    }

    private val clockRunnable = object : Runnable {
        override fun run() {
            updateClock()
            flushReadingSessionDelta()
            if (activeTab == TAB_COLLECTIONS && activeCollSub == COLL_SPORTS && System.currentTimeMillis() - lastSportsFetchMs >= 60_000L) {
                refreshSportsAsync(notifyUser = false)
            }
            maybeAutoRotateKpopPhoto(isResumeTrigger = false)
            mainHandler.postDelayed(this, 15_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Thème Sailfish par défaut, appliqué une fois à la mise à jour.
        if (!PrefsManager.isSailfishDefaultApplied(this)) {
            PrefsManager.setSailfishDefaultApplied(this)
            PrefsManager.setThemePreset(this, PrefsManager.THEME_SAILFISH)
            PrefsManager.setIconMaskMode(this, IconMasks.MODE_SAILFISH)
            PrefsManager.setFlatUi(this, true)
            PrefsManager.setWallpaperEnabled(this, false)
        }
        // Premier démarrage : icônes affichées, police Pure, grille d'icônes.
        if (!PrefsManager.isPureDefaultApplied(this)) {
            PrefsManager.setPureDefaultApplied(this)
            PrefsManager.setShowAppIcons(this, true)
            PrefsManager.setFontStyle(this, PrefsManager.FONT_PURE)
            PrefsManager.setAppLayoutMode(this, PrefsManager.APP_LAYOUT_GRID_SCROLL)
        }
        // MeeGo comme lanceur d'origine : thème + masque, appliqué une fois.
        if (!PrefsManager.isMeegoDefaultApplied(this)) {
            PrefsManager.setMeegoDefaultApplied(this)
            PrefsManager.setThemePreset(this, PrefsManager.THEME_MEEGO)
            PrefsManager.setIconMaskMode(this, IconMasks.MODE_MEEGO)
            PrefsManager.setFlatUi(this, true)
            PrefsManager.setWallpaperEnabled(this, false)
        }
        // Grille façon MeeGo : 4 colonnes, appliqué une fois.
        if (!PrefsManager.isMeegoGridApplied(this)) {
            PrefsManager.setMeegoGridApplied(this)
            PrefsManager.setAppGridCols(this, 4)
        }
        val uiPrefs = getSharedPreferences("eink_ui", MODE_PRIVATE)
        // Le masque d'icônes suit le thème automatiquement.
        val autoMask = when (PrefsManager.getThemePreset(this)) {
            PrefsManager.THEME_RETHING -> IconMasks.MODE_NOTHING
            PrefsManager.THEME_MATRIX -> IconMasks.MODE_MATRIX
            PrefsManager.THEME_MEEGO -> IconMasks.MODE_MEEGO
            PrefsManager.THEME_SAILFISH -> IconMasks.MODE_SAILFISH
            else -> -1
        }
        if (autoMask >= 0 && PrefsManager.getIconMaskMode(this) != autoMask) {
            PrefsManager.setIconMaskMode(this, autoMask)
        }
        if (!uiPrefs.getBoolean("folders_cleared_v1", false)) {
            PrefsManager.saveAppFolders(this, emptyMap())
            uiPrefs.edit().putBoolean("folders_cleared_v1", true).apply()
        }
        if (!uiPrefs.getBoolean("paged_rows_v2", false)) {
            PrefsManager.setAppGridRows(this, 6)
            uiPrefs.edit().putBoolean("paged_rows_v2", true).apply()
        }
        if (!uiPrefs.getBoolean("paged_grid_v1", false)) {
            PrefsManager.setAppLayoutMode(this, PrefsManager.APP_LAYOUT_GRID_PAGED)
            uiPrefs.edit().putBoolean("paged_grid_v1", true).apply()
        }
        if (!uiPrefs.getBoolean("system_recents_v1", false)) {
            PrefsManager.setRecentsRedirectEnabled(this, false)
            uiPrefs.edit().putBoolean("system_recents_v1", true).apply()
        }
        palette = EInkController.buildPalette(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        tiltSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        stepCounterSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        stepDetectorSensor = if (stepCounterSensor == null) sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) else null
        stepSensorAvailable = (stepCounterSensor != null || stepDetectorSensor != null)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        todayStepsCount = PrefsManager.getTodaySteps(this)
        bindViews()
        setupBottomBar()
        setupHomeHeaderAndWisdom()
        setupSpringboard()
        setupChromeAutoHide()
        setupApps()
        setupCollections()
        setupContactsPage()
        setupBooksAndTts()
        setupGameBoy()
        setupSports()
        setupSettings()
        setupAlphabetOverlay()
        setupBackHandler()

        applyThemeToUi()
        showTab(TAB_SPRINGBOARD)
        if (!PrefsManager.isSetupChecklistShown(this)) {
            window.decorView.postDelayed({ showSetupChecklist() }, 600L)
        }
        loadDeviceData()
        refreshWeatherAsync(false)
    }

    override fun onResume() {
        super.onResume()
        unreadSmsDirty = true
        enableImmersiveFullscreen()
        // Swipe haut maintenu depuis une application, intercepté par le
        // service d'accessibilité : ouvrir les fenêtres E-Ink, pas l'accueil.
        if (pendingSetupIndex >= 0) {
            val idx = pendingSetupIndex
            pendingSetupIndex = -1
            window.decorView.postDelayed({ showSetupChecklistFrom(idx) }, 350L)
        }
        val pendingFramesAt = ActiveFrameService.pendingOpenFramesAt
        if (pendingFramesAt != 0L) {
            ActiveFrameService.pendingOpenFramesAt = 0L
            if (System.currentTimeMillis() - pendingFramesAt < 4000L &&
                PrefsManager.isRecentsRedirectEnabled(this)
            ) {
                window.decorView.post {
                    showTab(TAB_ACTIVE_FRAMES)
                    animateFramesArrival()
                }
            }
        }
        window.decorView.post { nextSlide(false); updateTiltSensorState() }
        window.decorView.postDelayed({ rebindNotificationListener() }, 2500)
        try {
            ContextCompat.registerReceiver(
                this,
                batteryReceiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Exception) {}
        if (openBookMeta != null && activeTab == TAB_BOOKS && activeBooksSub == BOOKS_SUB_EPUB) {
            readingSessionStartMs = System.currentTimeMillis()
        }
        if (activeTab == TAB_BOOKS && activeBooksSub == BOOKS_SUB_GB && gbCore != null && gbPlayerContainer.visibility == View.VISIBLE) {
            startGbLoop()
        }
        updateClock()
        clearHoldNavState(hideImmediately = true)
        mainHandler.removeCallbacks(clockRunnable)
        mainHandler.post(clockRunnable)
        if (matrixRainView.visibility == View.VISIBLE && PrefsManager.isThemeAnimEnabled(this)) {
            matrixRainView.setActive(true)
        }
        loadDeviceData()
        startMediaSessionTracking()
        MediaNotificationListener.setChangeListener {
            if (activeTab == TAB_HUB && ::pageHub.isInitialized) {
                renderHubPage(animateDir = 0)
            } else if (activeTab == TAB_SPRINGBOARD) {
                renderHomeFeed()
                if (::homeActiveFramesContainer.isInitialized &&
                    PrefsManager.getHomeRecentMode(this) == PrefsManager.HOME_RECENT_ACTIVE_FRAMES
                ) {
                    renderHomeActiveFrames()
                }
            }
        }
        ActiveFrameStore.setUpdateListener {
            if (activeTab == TAB_SPRINGBOARD && ::homeActiveFramesContainer.isInitialized) {
                val mode = PrefsManager.getHomeRecentMode(this)
                if (mode == PrefsManager.HOME_RECENT_ACTIVE_FRAMES) {
                    renderHomeActiveFrames()
                } else if (mode == PrefsManager.HOME_RECENT_CARDS && PrefsManager.getRecentStyle(this) == 3) {
                    renderRecentStrip(true)
                }
            }
        }
        if (activeTab == TAB_HUB && ::pageHub.isInitialized) {
            renderHubPage(animateDir = 0)
        }
        applyHomeCustomization()
        renderHomeFeed()
        applyEdgeGestureExclusion()
        refreshAdaptiveColorsFromWallpaper()
        maybeAutoRotateKpopPhoto(isResumeTrigger = true)
        todayStepsCount = PrefsManager.getTodaySteps(this)
        updateStepSensorState()
        updateBikeSpeedKeepScreenOn()
        updateFitnessBarUi()
        updateTiltSensorState()
    }

    private var headerPages: List<View> = emptyList()
    private var cameraBands: List<CameraBand> = emptyList()
    private val headerTick = object : Runnable {
        override fun run() {
            headerPages.forEach { it.invalidate() }
            mainHandler.postDelayed(this, 15_000L)
        }
    }

    private fun renderHomeFavDock(showWhenIdle: Boolean) {
        val dock = homeFavDockContainer
        val bar = findViewById<android.widget.LinearLayout>(R.id.bottomDockBar)
        val column = bar.parent as android.view.ViewGroup
        val dockMode = ::dockCenterActions.isInitialized
        if (dockMode) {
            // Le dock prend la place des boutons Accueil / Recherche / E-Ink,
            // entre les deux pastilles latérales : une seule rangée en bas.
            if (dock.parent !== bar) {
                (dock.parent as? android.view.ViewGroup)?.removeView(dock)
                val centerIdx = bar.indexOfChild(dockCenterActions).coerceAtLeast(0)
                bar.addView(dock, centerIdx, android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            dockCenterActions.visibility = View.GONE
        } else if (dock.parent !== column) {
            (dock.parent as android.view.ViewGroup).removeView(dock)
            column.addView(dock, column.indexOfChild(bar), android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        // Un seul dock : retirer tout doublon eventuel dans la barre et
        // forcer la largeur restante a chaque rendu.
        for (i in bar.childCount - 1 downTo 0) {
            val child = bar.getChildAt(i)
            if (child !== dock && child.id == R.id.homeFavDockContainer) bar.removeViewAt(i)
        }
        if (dock.parent === bar) {
            dock.layoutParams = android.widget.LinearLayout.LayoutParams(
                0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        dock.removeAllViews()
        if (!showWhenIdle || universalSearchOpen ||
            !PrefsManager.isShowHomeFavDock(this)) {
            dock.visibility = View.GONE
            return
        }
        dock.visibility = View.VISIBLE
        dock.background = null
        dock.setPadding(dp(6), dp(2), dp(6), dp(2))
        val byKey = allApps.associateBy { it.uniqueKey() }
        val apps = PrefsManager.getHomeFavDockApps(this).distinct()
            .mapNotNull { byKey[it] }.distinctBy { it.uniqueKey() }.take(8)
        val style = PrefsManager.getDockAppStyle(this)
        fun cell() = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            dock.addView(this, android.widget.LinearLayout.LayoutParams(0, dp(if (style == 2) 52 else 40), 1f))
        }
        fun label(value: String) = TextView(this).apply {
            text = value
            maxLines = 1
            gravity = android.view.Gravity.CENTER
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = 10f
            typeface = palette.typeface
            setTextColor(palette.textPrimary)
        }
        if (apps.isEmpty()) cell().apply {
            addView(label("+ Choisir les applications du dock"))
            setOnClickListener { showHomeFavDockPicker() }
        }
        for (app in apps) cell().apply {
            if (style != 1) addView(android.widget.ImageView(context).apply {
                setImageDrawable(app.icon?.constantState?.newDrawable()?.mutate() ?: app.icon)
                // Gris cuit dans le bitmap (IconMasks), aucun filtre de vue.
            }, android.widget.LinearLayout.LayoutParams(dp(32), dp(32)))
            if (style != 0) addView(label(app.label))
            setOnClickListener { AppRepository.launchApp(this@MainActivity, app) }
            setOnLongClickListener { showHomeFavDockPicker(); true }
        }
    }

    private fun showHomeFavDockPicker() {
        val sorted = allApps.sortedBy { it.label.lowercase(Locale.FRANCE) }
        if (sorted.isEmpty()) return
        val current = PrefsManager.getHomeFavDockApps(this).toMutableSet()
        val labels = sorted.map { if (it.isWorkProfile) "${it.label} [PRO]" else it.label }.toTypedArray()
        val checked = BooleanArray(sorted.size) { i -> current.contains(sorted[i].uniqueKey()) }

        AlertDialog.Builder(this)
            .setTitle("Dock d'applis favorites (max 6)")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val key = sorted[which].uniqueKey()
                if (isChecked) {
                    if (current.size >= 6) {
                        Toast.makeText(this, "Maximum 6 applications dans le dock", Toast.LENGTH_SHORT).show()
                    }
                    current.add(key)
                } else {
                    current.remove(key)
                }
            }
            .setPositiveButton("OK") { _, _ ->
                PrefsManager.setHomeFavDockApps(this, current.toList())
                renderSpringboard()
                if (::fastScrollApps.isInitialized) { fastScrollApps.visibility = View.GONE; fastScrollApps.alpha = 0f }
        renderSettingsTexts()
            }
            .setNeutralButton(if (PrefsManager.isShowHomeFavDock(this)) "Masquer" else "Afficher") { _, _ ->
                PrefsManager.setShowHomeFavDock(this, !PrefsManager.isShowHomeFavDock(this))
                renderSpringboard()
                renderSettingsTexts()
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    override fun onPause() {
        super.onPause()
        flushReadingSessionDelta()
        readingSessionStartMs = 0L
        stopTiltSensor()
        stopStepSensor()
        stopBikeSpeedGps(clearToggle = false)
        stopMediaSessionTracking()
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
        clearHoldNavState(hideImmediately = true)
        mainHandler.removeCallbacks(clockRunnable)
        matrixRainView.setActive(false)
        saveOpenBookProgress()
        stopGbLoop(saveRam = true)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveFullscreen()
    }

    override fun onDestroy() {
        stopStepSensor()
        stopBikeSpeedGps(clearToggle = true)
        stopGbLoop(saveRam = true)
        gbCore?.releaseAudio()
        MediaNotificationListener.setChangeListener(null)
        ActiveFrameStore.setUpdateListener(null)
        stopMediaSessionTracking()
        stopTtsPlayback()
        tts?.shutdown()
        tts = null
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    // ==================== CONTINUOUS HOLD-FINGER PAGE NAVIGATION ====================

    private fun clearHoldNavState(hideImmediately: Boolean) {
        mainHandler.removeCallbacks(holdNavRunnable)
        mainHandler.removeCallbacks(hideHoldToastRunnable)
        holdNavPending = false
        holdNavActive = false
        if (hideImmediately) {
            if (::tvHoldNavToast.isInitialized) {
                tvHoldNavToast.visibility = View.GONE
            }
        } else if (::tvHoldNavToast.isInitialized && tvHoldNavToast.visibility == View.VISIBLE) {
            mainHandler.postDelayed(hideHoldToastRunnable, 160L)
        }
    }

    private var edgeSwipeStartX = 0f
    private var edgeSwipeStartY = 0f
    private var edgeSwipeStartMs = 0L
    private var edgeSwipeSide = 0 // -1 = left edge (go left), +1 = right edge (go right)
    private var edgeSwipeDragging = false
    private var edgeSwipeCurrentTab = -1
    private var edgeSwipeTargetTab = -1
    private var hubDrawerCloseTracking = false
    private var hubDrawerCloseStartX = 0f
    private var hubDrawerCloseStartY = 0f

    private fun applyEdgeGestureExclusion() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ::rootContainer.isInitialized) {
            rootContainer.post {
                val w = rootContainer.width
                val h = rootContainer.height
                if (w > 0 && h > 0) {
                    val bandH = dp(190).coerceAtMost(h / 2)
                    val topY = ((h - bandH) * 0.62f).toInt().coerceAtLeast(dp(60))
                    val edgeW = dp(36)
                    rootContainer.systemGestureExclusionRects = listOf(
                        Rect(0, topY, edgeW, (topY + bandH).coerceAtMost(h)),
                        Rect((w - edgeW).coerceAtLeast(0), topY, w, (topY + bandH).coerceAtMost(h))
                    )
                }
            }
        }
    }

    private fun buildHorizontalPageSequence(): List<Int> =
        listOf(TAB_SPRINGBOARD, TAB_ACTIVE_FRAMES, TAB_APPS)

    private fun pageViewForTab(tab: Int): View = when (tab) {
        TAB_HUB -> pageHub
        TAB_SPRINGBOARD -> pageSpringboard
        TAB_APPS -> pageApps
        TAB_COLLECTIONS -> pageCollections
        TAB_BOOKS -> pageBooks
        TAB_ACTIVE_FRAMES -> pageActiveFrames
        TAB_SETTINGS -> pageSettings
        else -> pageContacts
    }

    private fun prepareTabViewContent(tab: Int) {
        when (tab) {
            TAB_HUB -> renderHubPage(animateDir = 0)
            TAB_SPRINGBOARD -> renderSpringboard()
            TAB_APPS -> renderAppsList()
            TAB_COLLECTIONS -> renderCollections()
            TAB_BOOKS -> renderBooksTab()
            TAB_ACTIVE_FRAMES -> renderActiveFramesPage3()
            TAB_SETTINGS -> renderSettingsTexts()
        }
    }

    private fun renderHubPage(animateDir: Int = 0) {
        if (!::pageHub.isInitialized) return
        val visible = visibleApps()
        val recents = AppRepository.getRecentlyOpenedApps(this, visible, 12)
        HubOverlay.renderInto(
            ctx = this,
            container = pageHub,
            basePalette = palette,
            allApps = visible,
            recentApps = recents,
            hasNotifAccess = hasMediaNotificationAccess(),
            onOpenApp = { app -> AppRepository.launchApp(this, app) },
            onOpenCalendar = { openCalendarApp() },
            onOpenSettings = { showTab(TAB_SETTINGS) },
            onOpenWeather = { showWeatherDetailDialog() },
            animateDirection = animateDir,
            topInsetPx = 0,
            textScale = 1.0f,
            spacingFactor = PrefsManager.getHubSpacingFactor(this)
        )
    }

    private fun openAppInfo(pkg: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$pkg")
            }
            startActivity(intent)
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) {}
        }
    }

    private fun renderHomeActiveFrames() {
        if (!::homeActiveFramesContainer.isInitialized) return
        val allRecent = AppRepository.getRecentlyOpenedApps(this, visibleApps(), 18)
        val apps = allRecent.filter { it.uniqueKey() !in hiddenRecents }
        ActiveFramesPage.renderInto(
            ctx = this,
            container = homeActiveFramesContainer,
            palette = palette,
            apps = apps,
            onOpenApp = { app -> AppRepository.launchApp(this, app) },
            onCloseApp = { app ->
                hiddenRecents.add(app.uniqueKey())
                renderHomeActiveFrames()
            },
            onClearAll = {
                apps.forEach { hiddenRecents.add(it.uniqueKey()) }
                renderHomeActiveFrames()
            },
            onOpenAppInfo = { app -> openAppInfo(app.packageName) },
            embeddedOnHome = true,
            hasHiddenFrames = allRecent.isNotEmpty() && apps.isEmpty(),
            onRestoreAll = {
                hiddenRecents.clear()
                renderHomeActiveFrames()
            },
            onScroll = { dy, atTop -> onChromeScroll(dy, atTop) }
        )
    }

    private fun isInsideBottomDock(rawX: Float, rawY: Float): Boolean {
        if (!::bottomDockBar.isInitialized || !bottomDockBar.isShown) return false
        val loc = IntArray(2)
        bottomDockBar.getLocationOnScreen(loc)
        return rawX >= loc[0] && rawX <= loc[0] + bottomDockBar.width &&
            rawY >= loc[1] && rawY <= loc[1] + bottomDockBar.height
    }

    private fun isEdgeSwipeAllowedNow(): Boolean {
        // Hub swipe always enabled so Settings remains reachable
        if (redDotScrim.visibility == View.VISIBLE) return false
        if (overlayAlphabetGrid.visibility == View.VISIBLE) return false
        if (activeTab == TAB_BOOKS && (openBookParsed != null || gbPlayerContainer.visibility == View.VISIBLE)) return false
        return true
    }

    /** Vrai si le doigt est sur les bulles ou sur une zone qui défile déjà à l'horizontale. */
    private fun isOverHorizontalContent(view: View, x: Int, y: Int): Boolean {
        val area = android.graphics.Rect()
        if (!view.isShown || !view.getGlobalVisibleRect(area) || !area.contains(x, y)) return false
        if (view === scrollWatchBubbles || view is android.widget.SeekBar || view is android.widget.EditText) return true
        if (view.canScrollHorizontally(1) || view.canScrollHorizontally(-1)) return true
        return view is android.view.ViewGroup &&
            (0 until view.childCount).any { isOverHorizontalContent(view.getChildAt(it), x, y) }
    }

    private var bottomSwipeX = 0f
    private var bottomSwipeY = -1f
    private var bottomSwipeDragging = false
    private var bottomSwipeStartMs = 0L
    private var pulleyStartX = 0f
    private var pulleyStartY = -1f
    private var pulleyDragging = false
    private var pulleyItems: List<Pair<String, () -> Unit>> = emptyList()
    private var pulleySelected = -1
    private var pulleyOverlay: LinearLayout? = null

    /** Colonne d'un bouton latéral : le glissement y sert à choisir dans son menu. */
    private fun isAboveDockDot(x: Float): Boolean =
        listOf(R.id.btnRedDot, R.id.btnSecondDot).any { id ->
            val dot = findViewById<View>(id) ?: return@any false
            val at = IntArray(2)
            dot.getLocationOnScreen(at)
            dot.isShown && x >= at[0] - dp(16) && x <= at[0] + dot.width + dp(16)
        }

    /**
     * Glissement vers le haut parti du bas de l'écran, façon MeeGo/Sailfish :
     * la page des fenêtres suit le doigt en montant, l'écran actuel recule
     * en parallaxe, et tout se pose en douceur au relâcher.
     */
    private var slideHomeStartX = 0f
    private var slideHomeStartY = 0f
    private var slideHomeDone = false

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // Slide vers la droite dans une sous-page (Jeux, Loisirs...) :
        // retour à l'accueil, façon MeeGo/webOS.
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                slideHomeStartX = ev.rawX; slideHomeStartY = ev.rawY
                slideHomeDone = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!slideHomeDone && activeTab != TAB_SPRINGBOARD &&
                    slideHomeStartX < dp(80)) {
                    val dx = ev.rawX - slideHomeStartX
                    val dy = kotlin.math.abs(ev.rawY - slideHomeStartY)
                    if (dx > dp(110) && dx > dy * 1.6f) {
                        slideHomeDone = true
                        showTab(TAB_SPRINGBOARD)
                        return true
                    }
                }
            }
        }
        if (handlePulleyTouch(ev)) return true
        val h = (rootContainer.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                bottomSwipeX = ev.rawX
                bottomSwipeDragging = false
                bottomSwipeStartMs = SystemClock.uptimeMillis()
                bottomSwipeY = if (activeTab != TAB_ACTIVE_FRAMES &&
                    ev.rawY > rootContainer.height - dp(110) && !isAboveDockDot(ev.rawX)
                ) ev.rawY else -1f
            }
            MotionEvent.ACTION_MOVE -> {
                if (bottomSwipeY >= 0f) {
                    val up = bottomSwipeY - ev.rawY
                    if (!bottomSwipeDragging && up > dp(24) &&
                        up > kotlin.math.abs(ev.rawX - bottomSwipeX) * 1.5f
                    ) {
                        bottomSwipeDragging = true
                        renderActiveFramesPage3()
                        pageActiveFrames.animate().cancel()
                        pageActiveFrames.visibility = View.VISIBLE
                        pageActiveFrames.alpha = 0f
                        pageActiveFrames.scaleX = 0.94f
                        pageActiveFrames.scaleY = 0.94f
                        pageActiveFrames.translationY = h * 0.08f
                        // La fenêtre actuelle reste devant : c'est elle qui
                        // rétrécit en carte, façon MeeGo.
                        pageViewForTab(activeTab).bringToFront()
                        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                        dispatchPages(cancel)
                        cancel.recycle()
                    }
                    if (bottomSwipeDragging) {
                        if (palette.isEInkMax) return true
                        // Réversible : redescendre le doigt ramène la fenêtre
                        // à sa taille, on reste sur la page en cours.
                        val progress = (up / (h * 0.38f)).coerceIn(0f, 1f)
                        val w = rootContainer.width.toFloat()
                        val outgoing = pageViewForTab(activeTab)
                        val sc = 1f - 0.58f * progress
                        outgoing.scaleX = sc
                        outgoing.scaleY = sc
                        outgoing.translationX = -w * 0.30f * progress
                        outgoing.translationY = -up.coerceAtLeast(0f) * 0.45f - h * 0.10f * progress
                        outgoing.alpha = 1f - 0.10f * progress
                        pageActiveFrames.alpha = progress
                        val isc = 0.94f + 0.06f * progress
                        pageActiveFrames.scaleX = isc
                        pageActiveFrames.scaleY = isc
                        pageActiveFrames.translationY = h * 0.08f * (1f - progress)
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (bottomSwipeDragging) {
                    val up = bottomSwipeY - ev.rawY
                    val dt = (SystemClock.uptimeMillis() - bottomSwipeStartMs).coerceAtLeast(1L)
                    val velocity = up / dt
                    val progress = (up / (h * 0.38f)).coerceIn(0f, 1f)
                    val commit = ev.actionMasked == MotionEvent.ACTION_UP &&
                        (progress > 0.45f || (up > dp(60) && velocity > 0.5f))
                    val outgoing = pageViewForTab(activeTab)
                    val w = rootContainer.width.toFloat()
                    bottomSwipeDragging = false
                    bottomSwipeY = -1f
                    if (commit && palette.isEInkMax) {
                        vibrateSoft()
                        pageActiveFrames.alpha = 1f
                        pageActiveFrames.scaleX = 1f
                        pageActiveFrames.scaleY = 1f
                        pageActiveFrames.translationY = 0f
                        showTab(TAB_ACTIVE_FRAMES, animate = false)
                    } else if (commit) {
                        vibrateSoft()
                        // La fenêtre finit de se poser comme une carte,
                        // puis les vraies cartes prennent le relais.
                        outgoing.animate()
                            .scaleX(0.40f).scaleY(0.40f)
                            .translationX(-w * 0.30f).translationY(-h * 0.38f)
                            .alpha(0f)
                            .setDuration(280L).setInterpolator(DecelerateInterpolator(1.6f))
                            .withEndAction {
                                outgoing.translationX = 0f
                                outgoing.translationY = 0f
                                outgoing.scaleX = 1f
                                outgoing.scaleY = 1f
                                outgoing.alpha = 1f
                                showTab(TAB_ACTIVE_FRAMES, animate = false)
                                animateFramesArrival()
                            }.start()
                        pageActiveFrames.animate()
                            .translationY(0f).scaleX(1f).scaleY(1f).alpha(1f)
                            .setDuration(280L).setInterpolator(DecelerateInterpolator(1.6f)).start()
                    } else if (palette.isEInkMax) {
                        if (activeTab != TAB_ACTIVE_FRAMES) pageActiveFrames.visibility = View.GONE
                        pageActiveFrames.alpha = 1f
                        pageActiveFrames.scaleX = 1f
                        pageActiveFrames.scaleY = 1f
                        pageActiveFrames.translationY = 0f
                    } else {
                        // Redescendu ou relâché trop tôt : la fenêtre reprend
                        // sa place, on reste dessus.
                        outgoing.animate()
                            .translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).alpha(1f)
                            .setDuration(240L).setInterpolator(DecelerateInterpolator(1.5f)).start()
                        pageActiveFrames.animate()
                            .alpha(0f).scaleX(0.94f).scaleY(0.94f).translationY(h * 0.08f)
                            .setDuration(220L).setInterpolator(DecelerateInterpolator(1.4f))
                            .withEndAction {
                                if (activeTab != TAB_ACTIVE_FRAMES) pageActiveFrames.visibility = View.GONE
                                pageActiveFrames.translationY = 0f
                                pageActiveFrames.scaleX = 1f
                                pageActiveFrames.scaleY = 1f
                                pageActiveFrames.alpha = 1f
                            }.start()
                    }
                    return true
                }
                bottomSwipeY = -1f
            }
        }
        return dispatchPages(ev)
    }

    /** Les cartes se posent en cascade, comme dans le multitâche MeeGo. */
    private fun animateFramesArrival() {
        if (palette.isEInkMax) return
        // Bulles : elles jaillissent en rebondissant, comme des bulles de savon.
        if (afShowBubbles && ::afBubblesView.isInitialized && afBubblesView.visibility == View.VISIBLE) {
            afBubblesView.animate().cancel()
            afBubblesView.alpha = 0f
            afBubblesView.scaleX = 0.55f
            afBubblesView.scaleY = 0.55f
            afBubblesView.translationY = -dp(320).toFloat()
            afBubblesView.animate()
                .alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(760L)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.7f))
                .start()
            return
        }
        if (!::afCardsHost.isInitialized) return
        if (afCardsHost.visibility != View.VISIBLE) return
        val cards = mutableListOf<View>()
        fun walk(view: View, depth: Int) {
            if (cards.size >= 18) return
            if (view is FrameLayout && depth >= 3) {
                cards.add(view)
                return
            }
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) walk(view.getChildAt(i), depth + 1)
            }
        }
        walk(afCardsHost, 0)
        cards.forEachIndexed { index, card ->
            card.animate().cancel()
            card.alpha = 0f
            card.translationY = dp(34).toFloat()
            card.scaleX = 0.9f
            card.scaleY = 0.9f
            card.rotationX = 38f
            card.cameraDistance = dp(900).toFloat()
            card.animate()
                .alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).rotationX(0f)
                .setStartDelay(index * 34L)
                .setDuration(380L)
                .setInterpolator(DecelerateInterpolator(1.7f))
                .start()
        }
    }


    // ==================== MODE GESTES SAILFISH (PULLEY) ====================
    // Activé dans Paramètres > Navigation : presque tous les boutons sont
    // masqués, la navigation se fait au pulley (glisser vers le bas) et aux
    // swipes. Désactivé : tous les boutons reviennent.

    private fun applyPulleyOnlyMode() {
        val hide = PrefsManager.isPulleyOnlyMode(this)
        val ids = listOf(
            R.id.bottomDockBar, R.id.bottomDivider,
            R.id.btnAfModeToggle, R.id.afColsSelector, R.id.btnAfBubbleSize,
            R.id.btnHomeRssPrev, R.id.btnHomeRssNext,
            R.id.btnHomeSportPrev, R.id.btnHomeSportNext
        )
        for (id in ids) {
            findViewById<View>(id)?.visibility = if (hide) View.GONE else View.VISIBLE
        }
        if (!hide && activeTab == TAB_ACTIVE_FRAMES) renderActiveFramesPage3()
    }

    // ==================== CONFIGURATION / AUTORISATIONS ====================

    private fun isDefaultHomeApp(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = packageManager.resolveActivity(intent, 0)
        return resolved?.activityInfo?.packageName == packageName
    }

    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as? android.app.AppOpsManager ?: return false
        val mode = appOps.checkOpNoThrow(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName
        )
        return mode == android.app.AppOpsManager.MODE_ALLOWED
    }

    private fun hasPerm(perm: String): Boolean =
        checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    /** Menu de configuration : tout ce qu'il faut activer pour que le lanceur fonctionne. */
    private fun showSetupChecklist() = showSetupChecklistFrom(0)

    private fun showSetupChecklistFrom(fromIndex: Int) {
        PrefsManager.setSetupChecklistShown(this)
        val items = listOf(
            Triple(
                "Lanceur par défaut",
                "Le bouton Accueil et le swipe vers le haut arrivent ici",
                isDefaultHomeApp()
            ) to { try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } catch (_: Exception) {} },
            Triple(
                "Accès aux notifications",
                "Centre de notifications, vignette et Play/Pause de la musique",
                hasMediaNotificationAccess()
            ) to { openNotificationListenerSettings() },
            Triple(
                "Accès d'utilisation",
                "Applications récentes et fenêtres ouvertes",
                hasUsageAccess()
            ) to { try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) {} },
            Triple(
                "Contacts",
                "Recherche de contacts dans Rédiger et page Contacts",
                hasPerm(Manifest.permission.READ_CONTACTS)
            ) to { ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS) },
            Triple(
                "Calendrier",
                "Prochain événement sur l'écran d'accueil",
                hasPerm(Manifest.permission.READ_CALENDAR)
            ) to { ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CALENDAR), REQ_CALENDAR) },
            Triple(
                "Localisation",
                "Météo locale et vitesse vélo",
                hasPerm(Manifest.permission.ACCESS_FINE_LOCATION) || hasPerm(Manifest.permission.ACCESS_COARSE_LOCATION)
            ) to {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    REQ_LOCATION_SPEED
                )
            },
            Triple(
                "Activité physique",
                "Compteur de pas sur l'écran d'accueil",
                hasPerm(Manifest.permission.ACTIVITY_RECOGNITION)
            ) to { ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), REQ_ACTIVITY_RECOGNITION) },
            Triple(
                "Aperçus d'écran et multitâche (Accessibilité)",
                "Active « Active Frames (aperçus d'écran) » : vignettes réelles et swipe haut vers tes fenêtres",
                ActiveFrameStore.isServiceEnabled(this)
            ) to { showActiveFramesPermissionHelp() }
        )
        // Si l'étape reprise vient d'être activée, passer directement à la suivante.
        var start = fromIndex
        while (start < items.size && items[start].first.third) start++
        showSetupStep(items, start)
    }

    /** Guide pas à pas : un service à la fois, avec le chemin exact. */
    private fun showSetupStep(
        items: List<Pair<Triple<String, String, Boolean>, () -> Unit>>,
        index: Int
    ) {
        if (index >= items.size) {
            val done = items.count { it.first.third }
            AlertDialog.Builder(this)
                .setTitle("Configuration terminée ($done/${items.size})")
                .setMessage(
                    "Tout est prêt. Tu pourras relancer ce guide à tout moment " +
                        "dans Paramètres > Système et autorisations > Configuration et autorisations."
                )
                .setPositiveButton("Commencer", null)
                .showSafely()
            return
        }
        val (info, action) = items[index]
        val (title, desc, ok) = info
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(24), px(8), px(24), px(4))
        }
        col.addView(TextView(this).apply {
            text = "Étape ${index + 1} sur ${items.size}" +
                if (ok) "  ·  déjà activé ✓" else ""
            setTextColor(palette.accent)
            typeface = palette.typefaceBold
            textSize = TypeScale.META * palette.fontScale
        })
        col.addView(TextView(this).apply {
            text = desc + "\n\nLe bouton ci-dessous t'emmène directement au bon endroit " +
                "dans les paramètres du téléphone. Active le service, puis reviens ici " +
                "avec le bouton Retour et touche « Suivant »."
            setTextColor(palette.textPrimary)
            typeface = palette.typeface
            textSize = TypeScale.BODY * palette.fontScale
            setPadding(0, px(10), 0, 0)
        })
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(col)
            .setPositiveButton(if (index == items.lastIndex) "Terminer" else "Suivant") { _, _ ->
                showSetupStep(items, index + 1)
            }
            .setNeutralButton(if (ok) "Vérifier" else "Ouvrir le réglage") { _, _ ->
                pendingSetupIndex = index
                action()
            }
            .setNegativeButton("Passer") { _, _ -> showSetupStep(items, index + 1) }
            .showSafely()
    }

    private val homeElements = listOf(
        "ia" to "IA",
        "musique" to "Lecteur de musique",
        "citation" to "Citation et horoscope",
        "tarot" to "Tirage tarot",
        "evenements" to "Événements (centre de messages)"
    )

    private fun homeElementView(key: String): View? = when (key) {
        "ia" -> findViewById(R.id.homeAiContainer)
        "musique" -> findViewById(R.id.musicShortcutBar)
        "citation" -> findViewById(R.id.dailyWisdomCard)
        "tarot" -> findViewById(R.id.homeTarotWidget)
        "evenements" -> findViewById(R.id.homeFeedContainer)
        else -> null
    }

    private fun applyHomeCustomization() {
        val order = PrefsManager.getHomeOrder(this).filter { k -> homeElements.any { it.first == k } } +
            homeElements.map { it.first }.filter { it !in PrefsManager.getHomeOrder(this) }
        // Chaque titre voyage avec son bloc, sinon il reste orphelin quand
        // l'ordre personnalisé déplace l'élément. Réorganisation idempotente :
        // cette fonction est appelée à chaque onResume, donc on retire d'abord
        // tous les blocs, puis on les réinsère en séquence juste avant les
        // modules fixes (Actualités, Sport, livre, jeu). L'ancienne version
        // réinsérait en place un par un : à chaque appel, un bloc glissait
        // après les modules, d'où le titre « Tirage tarot » seul en haut et
        // les cartes 1 CARTE / 3 CARTES tout en bas de l'accueil.
        val parent = findViewById<LinearLayout>(R.id.pageSpringboardContent) ?: return
        val titleIds = mapOf(
            "ia" to R.id.tvAiTitle,
            "musique" to R.id.tvMusicTitle,
            "citation" to R.id.tvQuoteTitle,
            "tarot" to R.id.tvTarotTitle
        )
        val units = order.mapNotNull { k ->
            homeElementView(k)?.let { v ->
                Triple(k, titleIds[k]?.let { findViewById<View>(it) }, v)
            }
        }
        for ((_, title, v) in units) {
            (title?.parent as? android.view.ViewGroup)?.removeView(title)
            (v.parent as? android.view.ViewGroup)?.removeView(v)
        }
        var slot = parent.indexOfChild(findViewById<View>(R.id.homeModulesGrid))
            .takeIf { it >= 0 } ?: parent.childCount
        for ((key, title, v) in units) {
            if (title != null) {
                parent.addView(title, slot); slot++
                title.visibility = if (PrefsManager.isHomeElementOn(this, key)) View.VISIBLE else View.GONE
            }
            parent.addView(v, slot); slot++
            if (key != "evenements") {
                v.visibility = if (PrefsManager.isHomeElementOn(this, key)) View.VISIBLE else View.GONE
            }
        }
        findViewById<TextView>(R.id.tvTarotTitle)?.apply {
            textSize = TypeScale.PAGE_TITLE * palette.fontScale
            typeface = palette.typeface
            setTextColor(palette.textSecondary)
        }
        findViewById<View>(R.id.tvTarotTitle)?.visibility =
            if (PrefsManager.isHomeElementOn(this, "tarot")) View.VISIBLE else View.GONE
        if (!PrefsManager.isHomeElementOn(this, "evenements")) {
            findViewById<View>(R.id.homeFeedContainer)?.visibility = View.GONE
        }
    }

    private fun showHomeCustomizeDialog() {
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val order = (PrefsManager.getHomeOrder(this).filter { k -> homeElements.any { it.first == k } } +
            homeElements.map { it.first }.filter { it !in PrefsManager.getHomeOrder(this) }).toMutableList()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(8), px(20), px(4))
        }
        fun rebuild() {
            col.removeAllViews()
            for ((i, key) in order.withIndex()) {
                val label = homeElements.first { it.first == key }.second
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(0, px(8), 0, px(8))
                }
                row.addView(TextView(this).apply {
                    text = label
                    setTextColor(palette.textPrimary)
                    typeface = palette.typeface
                    textSize = TypeScale.BODY * palette.fontScale
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(TextView(this).apply {
                    text = "↑"
                    setTextColor(palette.accent)
                    textSize = 20f
                    setPadding(px(10), 0, px(4), 0)
                    setOnClickListener {
                        if (i > 0) { order[i] = order[i - 1].also { order[i - 1] = key }
                            PrefsManager.setHomeOrder(this@MainActivity, order); rebuild(); applyHomeCustomization() }
                    }
                })
                row.addView(TextView(this).apply {
                    text = "↓"
                    setTextColor(palette.accent)
                    textSize = 20f
                    setPadding(px(4), 0, px(10), 0)
                    setOnClickListener {
                        if (i < order.lastIndex) { order[i] = order[i + 1].also { order[i + 1] = key }
                            PrefsManager.setHomeOrder(this@MainActivity, order); rebuild(); applyHomeCustomization() }
                    }
                })
                row.addView(android.widget.Switch(this).apply {
                    isChecked = PrefsManager.isHomeElementOn(this@MainActivity, key)
                    thumbTintList = android.content.res.ColorStateList.valueOf(palette.accent)
                    trackTintList = android.content.res.ColorStateList.valueOf(palette.border)
                    setOnCheckedChangeListener { _, on ->
                        PrefsManager.setHomeElementOn(this@MainActivity, key, on)
                        applyHomeCustomization(); renderHomeFeed()
                    }
                })
                col.addView(row)
            }
        }
        rebuild()
        AlertDialog.Builder(this)
            .setTitle("Personnaliser l'accueil")
            .setView(col)
            .setPositiveButton("Terminé", null)
            .showSafely()
    }

    // ==================== MENU PULLEY SAILFISH ====================
    // Glisser vers le bas depuis le haut de la page : le menu descend en
    // suivant le doigt, l'option surlignée dépend de la distance parcourue,
    // et relâcher active l'option où l'on s'est arrêté.

    /** Focus immédiat + clavier automatique à l'activation d'une recherche. */
    private fun openKeyboardFor(field: EditText) {
        field.post {
            field.requestFocus()
            field.setSelection(field.text.length)
            WindowInsetsControllerCompat(window, field).show(WindowInsetsCompat.Type.ime())
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE)
                as? android.view.inputmethod.InputMethodManager
            imm?.showSoftInput(field, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
        // Deuxième essai après la mise en page, si le premier arrive trop tôt.
        field.postDelayed({
            if (field.isShown && field.hasFocus()) {
                WindowInsetsControllerCompat(window, field).show(WindowInsetsCompat.Type.ime())
            }
        }, 150L)
    }

    private fun showAppsDisplayMenu() {
        val items = arrayOf(
            "Perso", "Pro", "Toutes",
            "Tri intelligent", "Texte / Icônes",
            "Grille / Liste", "Aller à une lettre", "Choisir les applications du dock"
        )
        AlertDialog.Builder(this)
            .setTitle("Affichage des applications")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> chipAppPersonal.performClick()
                    1 -> chipAppWork.performClick()
                    2 -> chipAppAll.performClick()
                    3 -> findViewById<View>(R.id.btnSmartSortToggle).performClick()
                    4 -> findViewById<View>(R.id.btnAppTextMode).performClick()
                    5 -> findViewById<View>(R.id.btnAppLayoutToggle).performClick()
                    6 -> findViewById<View>(R.id.btnAppAlphaJump).performClick()
                    7 -> showHomeFavDockPicker()
                }
            }
            .showSafely()
    }

    private fun pulleyItemsForCurrentPage(): List<Pair<String, () -> Unit>> {
        // Ordre homogène partout : Accueil en premier, puis les actions de
        // la page, puis Recherche, Réglages rapides (E-Ink y est),
        // Applications. L'IA vit sur l'accueil, plus dans le pulley.
        val accueil: Pair<String, () -> Unit> = "Accueil" to { btnDockHome.performClick(); Unit }
        val recherche: Pair<String, () -> Unit> = "Recherche" to { btnDockSearch.performClick(); Unit }
        val rapides: Pair<String, () -> Unit> = "Réglages rapides" to { showMeegoQuickSettings() }
        val applications: Pair<String, () -> Unit> = "Applications" to { showTab(TAB_APPS) }
        val notifications: Pair<String, () -> Unit> = "Notifications" to { showTab(TAB_HUB) }
        val pageActions: List<Pair<String, () -> Unit>> = when (activeTab) {
            TAB_ACTIVE_FRAMES -> listOf(
                (if (afShowBubbles) "Vue Cartes" else "Vue Bulles") to { btnAfModeToggle.performClick(); Unit }
            )
            TAB_APPS -> listOf(
                "Affichage" to { showAppsDisplayMenu() },
                "Rechercher" to {
                    findViewById<View>(R.id.appSearchBox).visibility = View.VISIBLE
                    openKeyboardFor(etAppFilter)
                    Unit
                }
            )
            else -> emptyList()
        }
        val tail = mutableListOf<Pair<String, () -> Unit>>()
        if (activeTab != TAB_APPS) tail.add(recherche)
        if (PrefsManager.isCurrentAppPageEnabled(this)) {
            tail.add("Application en cours" to { showCurrentAppPage() })
        }
        tail.add(rapides)
        if (activeTab != TAB_APPS) tail.add(applications)
        return listOf(accueil) + pageActions + tail
    }

    /** Page Application en cours : aperçu plein écran rafraîchi, toucher = basculer. */
    private fun showCurrentAppPage() {
        val recent = AppRepository.getRecentlyOpenedApps(this, visibleApps(), 10)
            .firstOrNull { it.packageName != packageName }
        if (recent == null) {
            Toast.makeText(this, "Aucune application récente", Toast.LENGTH_SHORT).show()
            return
        }
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(8), px(16), px(8))
        }
        col.addView(TextView(this).apply {
            text = recent.label
            setTextColor(palette.textPrimary)
            typeface = palette.typeface
            textSize = TypeScale.PAGE_TITLE * palette.fontScale
        })
        val img = android.widget.ImageView(this).apply {
            if (palette.isEInkMax) colorFilter = mediaGrayscaleFilter
            adjustViewBounds = true
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            setOnClickListener {
                try {
                    packageManager.getLaunchIntentForPackage(recent.packageName)?.let { startActivity(it) }
                } catch (_: Exception) {}
            }
        }
        fun refresh() {
            val bmp = ActiveFrameStore.getBitmap(this, recent.packageName)
            if (bmp != null) img.setImageBitmap(bmp)
        }
        refresh()
        col.addView(img, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, px(520)))
        col.addView(TextView(this).apply {
            text = "Toucher l'aperçu pour ouvrir l'application"
            setTextColor(palette.textSecondary)
            typeface = palette.typeface
            gravity = android.view.Gravity.CENTER
            setPadding(0, px(10), 0, 0)
        })
        val dlg = android.app.AlertDialog.Builder(this)
            .setView(col)
            .setNegativeButton("Fermer", null)
            .showSafely()
        val refresher = object : Runnable {
            override fun run() {
                if (dlg.isShowing) {
                    refresh()
                    mainHandler.postDelayed(this, 1500L)
                }
            }
        }
        mainHandler.postDelayed(refresher, 1500L)
    }


    /** Saisie de la clé API Gemini, stockée en local uniquement. */
    private fun showGeminiKeyDialog() {
        val input = EditText(this).apply {
            hint = "Colle ta clé API Gemini (AIza…)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(PrefsManager.getGeminiApiKey(this@MainActivity))
            setSelection(text.length)
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textSecondary)
        }
        AlertDialog.Builder(this)
            .setTitle("Clé API Gemini")
            .setMessage("Clé gratuite sur aistudio.google.com/apikey. Elle reste sur ton téléphone, jamais dans le code.")
            .setView(input)
            .setPositiveButton("Enregistrer") { _, _ ->
                PrefsManager.setGeminiApiKey(this, input.text.toString()); geminiModels = emptyList(); geminiSingleTurnOnly = false
                Toast.makeText(this, "Clé Gemini enregistrée", Toast.LENGTH_SHORT).show()
                renderSettingsTexts()
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    /** Fenêtre IA : saisie, réponse directe, historique en session, réponses épinglées persistantes. */
    private fun showGeminiWindow(initialQuestion: String = "", startPinned: Boolean = false) {
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        var showingPinned = startPinned
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(4), px(20), px(8))
        }
        fun pillButton(label: String, filled: Boolean): TextView = TextView(this).apply {
            text = label
            gravity = android.view.Gravity.CENTER
            setTextColor(if (filled) palette.accentText else palette.accent)
            typeface = palette.typefaceBold
            textSize = TypeScale.BODY * palette.fontScale
            setPadding(px(14), px(8), px(14), px(8))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = px(14).toFloat()
                if (filled) setColor(palette.accent)
                else {
                    setColor(palette.surface)
                    setStroke(px(1), palette.border)
                }
            }
        }
        fun smallButton(label: String): TextView = TextView(this).apply {
            text = label
            gravity = android.view.Gravity.CENTER
            setTextColor(palette.accent)
            typeface = palette.typefaceBold
            textSize = TypeScale.META * palette.fontScale
            setPadding(px(12), px(6), px(12), px(6))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = px(12).toFloat()
                setColor(palette.surface)
                setStroke(px(1), palette.border)
            }
        }
        fun bodyText(value: String, bold: Boolean = false, secondary: Boolean = false): TextView =
            TextView(this).apply {
                text = value
                setTextColor(if (secondary) palette.textSecondary else palette.textPrimary)
                typeface = if (bold) palette.typefaceBold else palette.typeface
                textSize = TypeScale.BODY * palette.fontScale
                setTextIsSelectable(true)
            }
        fun copyToClipboard(value: String) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE)
                as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("IA", value))
            Toast.makeText(this, "Copié", Toast.LENGTH_SHORT).show()
        }
        fun isErrorAnswer(value: String): Boolean =
            value.startsWith("Erreur Gemini") || value.startsWith("Tous les modèles") ||
                value.startsWith("Impossible de joindre") || value.startsWith("Pas de réseau") ||
                value.startsWith("Aucun modèle") || value.startsWith("Réponse vide") ||
                value.startsWith("Gemini met trop") || value.startsWith("Aucune clé")

        val tabDiscussion = pillButton("Discussion", true)
        val tabPinned = pillButton("Épinglés", false)
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        tabRow.addView(tabDiscussion, LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = px(8) })
        tabRow.addView(tabPinned, LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(tabRow)

        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            addView(content)
            isVerticalScrollBarEnabled = false
        }
        col.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, px(420)).apply { topMargin = px(10) })
        val divider = View(this).apply { setBackgroundColor(palette.border) }
        col.addView(divider, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, px(1)).apply {
                topMargin = px(8); bottomMargin = px(8)
            })
        val input = EditText(this).apply {
            hint = "Ta demande…"
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textSecondary)
            typeface = palette.typeface
            textSize = TypeScale.BODY * palette.fontScale
            maxLines = 3
        }
        val send = pillButton("Envoyer", true)
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        inputRow.addView(input, LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = px(10) })
        inputRow.addView(send)
        col.addView(inputRow)

        fun refreshTabs() {
            val count = PrefsManager.getGeminiPinned(this).size
            tabPinned.text = if (count > 0) "Épinglés ($count)" else "Épinglés"
            fun style(tab: TextView, active: Boolean) {
                tab.setTextColor(if (active) palette.accentText else palette.accent)
                tab.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = px(14).toFloat()
                    if (active) setColor(palette.accent)
                    else {
                        setColor(palette.surface)
                        setStroke(px(1), palette.border)
                    }
                }
            }
            style(tabDiscussion, !showingPinned)
            style(tabPinned, showingPinned)
            inputRow.visibility = if (showingPinned) View.GONE else View.VISIBLE
            divider.visibility = if (showingPinned) View.GONE else View.VISIBLE
        }

        fun renderDiscussion(pending: String? = null) {
            content.removeAllViews()
            if (geminiHistory.isEmpty() && pending == null) {
                content.addView(bodyText(
                    if (PrefsManager.getGeminiApiKey(this).isBlank())
                        "Aucune clé API configurée.\n\nVa dans Paramètres, ligne « Clé API Gemini (IA) », et colle ta clé gratuite de aistudio.google.com/apikey. Ensuite reviens ici et pose ta question."
                    else "Pose ta question ci-dessous, la réponse s'affichera ici. Épingle celles que tu veux garder, tu les retrouveras dans « Épinglés »."))
            }
            val pinned = PrefsManager.getGeminiPinned(this)
            for (i in geminiHistory.indices) {
                val (role, text) = geminiHistory[i]
                val block = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, px(6), 0, px(6))
                }
                block.addView(bodyText(
                    (if (role == "user") "Toi : " else "IA : ") + text,
                    bold = role == "user"))
                if (role == "model" && !isErrorAnswer(text)) {
                    val question = if (i > 0 && geminiHistory[i - 1].first == "user")
                        geminiHistory[i - 1].second else ""
                    val already = pinned.any { it.first == question && it.second == text }
                    val actions = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    val pinBtn = smallButton(if (already) "Épinglé ✓" else "Épingler")
                    pinBtn.isEnabled = !already
                    pinBtn.setOnClickListener {
                        PrefsManager.addGeminiPinned(this, question, text)
                        Toast.makeText(this, "Réponse épinglée", Toast.LENGTH_SHORT).show()
                        refreshTabs()
                        renderDiscussion()
                    }
                    val copyBtn = smallButton("Copier")
                    copyBtn.setOnClickListener { copyToClipboard(text) }
                    actions.addView(pinBtn, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = px(6); rightMargin = px(8)
                        })
                    actions.addView(copyBtn, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(6) })
                    block.addView(actions)
                }
                content.addView(block)
                if (i < geminiHistory.lastIndex) {
                    content.addView(View(this).apply { setBackgroundColor(palette.border) },
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, px(1)))
                }
            }
            if (pending != null) {
                content.addView(bodyText(pending).apply { setPadding(0, px(6), 0, px(6)) })
            }
            scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }

        fun renderPinned() {
            content.removeAllViews()
            val pinned = PrefsManager.getGeminiPinned(this)
            if (pinned.isEmpty()) {
                content.addView(bodyText(
                    "Aucune réponse épinglée pour le moment.\n\nDans Discussion, touche « Épingler » sous une réponse pour la garder ici, même après avoir fermé le lanceur."))
                return
            }
            val dateFmt = java.text.SimpleDateFormat(
                "dd/MM/yyyy HH:mm", java.util.Locale.FRENCH)
            for (index in pinned.indices) {
                val (question, answer, date) = pinned[index]
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(px(14), px(12), px(14), px(12))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = px(14).toFloat()
                        setColor(palette.surface)
                        setStroke(px(1), palette.border)
                    }
                }
                if (question.isNotBlank()) card.addView(bodyText(question, bold = true))
                card.addView(bodyText(dateFmt.format(java.util.Date(date)),
                    secondary = true).apply {
                    textSize = TypeScale.META * palette.fontScale
                    setPadding(0, px(2), 0, px(6))
                })
                card.addView(bodyText(answer))
                val actions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                val copyBtn = smallButton("Copier")
                copyBtn.setOnClickListener { copyToClipboard(answer) }
                val removeBtn = smallButton("Retirer l'épingle")
                removeBtn.setOnClickListener {
                    PrefsManager.removeGeminiPinned(this, index)
                    Toast.makeText(this, "Épingle retirée", Toast.LENGTH_SHORT).show()
                    refreshTabs()
                    renderPinned()
                }
                actions.addView(copyBtn, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = px(8); rightMargin = px(8)
                    })
                actions.addView(removeBtn, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(8) })
                card.addView(actions)
                content.addView(card, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(10) })
            }
            scroll.post { scroll.scrollTo(0, 0) }
        }

        tabDiscussion.setOnClickListener {
            showingPinned = false
            refreshTabs()
            renderDiscussion()
        }
        tabPinned.setOnClickListener {
            showingPinned = true
            refreshTabs()
            renderPinned()
        }
        refreshTabs()
        if (showingPinned) renderPinned() else renderDiscussion()
        val dlg = AlertDialog.Builder(this)
            .setTitle("IA")
            .setView(col)
            .setNegativeButton("Fermer", null)
            .showSafely()
        if (!showingPinned) {
            input.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE)
                as? android.view.inputmethod.InputMethodManager
            input.postDelayed({
                imm?.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }, 250L)
        }
        send.setOnClickListener {
            val question = input.text.toString().trim()
            if (question.isEmpty()) return@setOnClickListener
            if (PrefsManager.getGeminiApiKey(this).isBlank()) {
                renderDiscussion("Aucune clé API configurée : Paramètres, ligne « Clé API Gemini (IA) », colle ta clé puis reviens ici.")
                return@setOnClickListener
            }
            input.setText("")
            geminiHistory.add("user" to question)
            renderDiscussion("IA : …")
            send.isEnabled = false
            Thread {
                val answer = askGemini(question)
                mainHandler.post {
                    geminiHistory.add("model" to answer)
                    if (dlg.isShowing && !showingPinned) renderDiscussion()
                    send.isEnabled = true
                }
            }.start()
        }
        // Question saisie sur l'accueil : envoyée aussitôt dans la fenêtre,
        // réponse et épinglage comme d'habitude.
        if (initialQuestion.isNotBlank()) {
            input.setText(initialQuestion)
            send.performClick()
        }
    }

    /** Interroge ListModels et classe les modèles generateContent par ordre de préférence. */
    private fun resolveGeminiModels(key: String): Pair<List<String>, String> {
        var conn: java.net.HttpURLConnection? = null
        try {
            val url = java.net.URL(
                "https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000")
            conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("x-goog-api-key", key)
            }
            val code = conn.responseCode
            val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val apiMessage = try {
                    org.json.JSONObject(raw).optJSONObject("error")?.optString("message") ?: ""
                } catch (_: Exception) { "" }
                return emptyList<String>() to ("Erreur Gemini $code (liste des modèles)" +
                    if (apiMessage.isNotBlank()) " : $apiMessage" else "")
            }
            val models = org.json.JSONObject(raw).optJSONArray("models")
                ?: return emptyList<String>() to "Aucun modèle Gemini renvoyé pour cette clé."
            val scored = mutableListOf<Pair<Int, String>>()
            val scoredFallback = mutableListOf<Pair<Int, String>>()
            for (i in 0 until models.length()) {
                val m = models.optJSONObject(i) ?: continue
                val name = m.optString("name").removePrefix("models/")
                if (name.isBlank()) continue
                val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                var supports = false
                for (j in 0 until methods.length()) {
                    if (methods.optString(j) == "generateContent") supports = true
                }
                if (!supports) continue
                val lower = name.lowercase()
                var score = 0
                if ("flash" in lower) score += 1000
                val vm = Regex("gemini-(\\d+)\\.(\\d+)").find(lower)
                if (vm != null) {
                    score += vm.groupValues[1].toInt() * 100 + vm.groupValues[2].toInt() * 10
                }
                if ("preview" in lower || "exp" in lower) score -= 50
                if ("lite" in lower) score -= 10
                if ("thinking" in lower) score -= 5
                if ("tts" in lower || "image" in lower || "audio" in lower || "live" in lower) {
                    scoredFallback.add(score to name)
                } else {
                    scored.add(score to name)
                }
            }
            val sorted = (if (scored.isNotEmpty()) scored else scoredFallback)
                .sortedByDescending { it.first }.map { it.second }
            return if (sorted.isNotEmpty()) sorted to ""
            else emptyList<String>() to "Aucun modèle Gemini compatible generateContent pour cette clé."
        } catch (e: java.net.UnknownHostException) {
            return emptyList<String>() to "Pas de réseau : vérifie ta connexion puis réessaie."
        } catch (e: java.net.SocketTimeoutException) {
            return emptyList<String>() to "Gemini met trop de temps à répondre, réessaie."
        } catch (e: Exception) {
            return emptyList<String>() to "Impossible de joindre Gemini : ${e.message ?: "erreur inconnue"}"
        } finally {
            conn?.disconnect()
        }
    }

    /** Appel Gemini en HTTPS, modèle résolu via ListModels au premier appel. */
    private fun askGemini(question: String): String {
        val key = PrefsManager.getGeminiApiKey(this)
        // Historique utile : on écarte les anciens messages d'erreur affichés dans la fenêtre,
        // ils ne doivent pas repartir comme contexte.
        val history = geminiHistory.dropLast(1).takeLast(10).filterNot { (role, text) ->
            role == "model" && (text.startsWith("Clé API refusée") ||
                text.startsWith("Erreur Gemini") || text.startsWith("Tous les modèles") ||
                text.startsWith("Gemini n'a pas pu") || text.startsWith("Pas de réseau") ||
                text.startsWith("Impossible de joindre Gemini") ||
                text.startsWith("Réponse vide de Gemini") ||
                text.startsWith("Aucun modèle Gemini") ||
                text.startsWith("Gemini met trop de temps"))
        }
        fun bodyFor(singleTurn: Boolean): String {
            val contents = org.json.JSONArray()
            if (singleTurn || history.isEmpty()) {
                // Un seul message : le contexte est fusionné en texte avant la demande.
                val merged = if (history.isEmpty()) question else buildString {
                    append("Voici le contexte de notre échange :\n\n")
                    for ((role, text) in history) {
                        append(if (role == "user") "Toi : " else "IA : ")
                        append(text)
                        append("\n\n")
                    }
                    append("Nouvelle demande : ")
                    append(question)
                    append("\n\nRéponds uniquement à cette dernière demande, en tenant compte du contexte.")
                }
                contents.put(org.json.JSONObject()
                    .put("role", "user")
                    .put("parts", org.json.JSONArray().put(
                        org.json.JSONObject().put("text", merged))))
            } else {
                for ((role, text) in history) {
                    contents.put(org.json.JSONObject()
                        .put("role", role)
                        .put("parts", org.json.JSONArray().put(
                            org.json.JSONObject().put("text", text))))
                }
                contents.put(org.json.JSONObject()
                    .put("role", "user")
                    .put("parts", org.json.JSONArray().put(
                        org.json.JSONObject().put("text", question))))
            }
            return org.json.JSONObject()
                .put("systemInstruction", org.json.JSONObject().put("parts",
                    org.json.JSONArray().put(org.json.JSONObject().put("text",
                        "Tu es un assistant intégré à un lanceur Android. Réponds en français, de façon claire et concise, sauf si on te demande une autre langue."))))
                .put("contents", contents)
                .toString()
        }
        // Modèles classés par préférence ; en cas de 503/429/404, on essaie le suivant.
        if (geminiModels.isEmpty()) {
            val (resolved, error) = resolveGeminiModels(key)
            if (resolved.isEmpty()) return error
            geminiModels = resolved
        }
        var lastError = ""
        var lastErrorCode = 0
        for (model in geminiModels) {
            var singleTurn = geminiSingleTurnOnly || history.isEmpty()
            // Au plus deux essais par modèle : multi-tours, puis un seul message fusionné
            // si le modèle refuse l'historique multi-tours (erreur 400 « Multiturn chat »).
            while (true) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    val url = java.net.URL(
                        "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                    conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 60000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("x-goog-api-key", key)
                    }
                    conn.outputStream.use {
                        it.write(bodyFor(singleTurn).toByteArray(Charsets.UTF_8))
                    }
                    val code = conn.responseCode
                    val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                    if (code in 200..299) {
                        val parts = org.json.JSONObject(raw)
                            .optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts")
                        val sb = StringBuilder()
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                sb.append(parts.optJSONObject(i)?.optString("text") ?: "")
                            }
                        }
                        val answer = sb.toString().trim()
                        if (answer.isNotBlank()) {
                            // Le modèle qui répond passe en tête pour la prochaine question.
                            geminiModels = listOf(model) + geminiModels.filter { it != model }
                            if (singleTurn && history.isNotEmpty()) geminiSingleTurnOnly = true
                            return answer
                        }
                        lastError = "Réponse vide de Gemini, réessaie."
                        lastErrorCode = code
                        break
                    }
                    val apiMessage = try {
                        org.json.JSONObject(raw).optJSONObject("error")?.optString("message") ?: ""
                    } catch (_: Exception) { "" }
                    val multiturnRefused = code == 400 &&
                        (apiMessage.contains("multiturn", ignoreCase = true) ||
                            apiMessage.contains("multi-turn", ignoreCase = true) ||
                            apiMessage.contains("multi turn", ignoreCase = true))
                    if (multiturnRefused && !singleTurn) {
                        // Même modèle, nouvel essai en un seul message avec contexte fusionné.
                        singleTurn = true
                        continue
                    }
                    if (code == 401 || code == 403 ||
                        (code == 400 && apiMessage.contains("api key", ignoreCase = true))) {
                        return "Clé API refusée (erreur $code). " +
                            "Vérifie la clé dans Paramètres, ligne « Clé API Gemini (IA) »." +
                            if (apiMessage.isNotBlank()) "\n\nDétail : $apiMessage" else ""
                    }
                    // 400 (dont multiturn même en un seul message), 404, 429, 500, 503 :
                    // ce n'est pas la clé, on tente le modèle suivant.
                    lastError = "Erreur Gemini $code" +
                        if (apiMessage.isNotBlank()) " : $apiMessage" else ""
                    lastErrorCode = code
                    break
                } catch (e: java.net.UnknownHostException) {
                    return "Pas de réseau : vérifie ta connexion puis réessaie."
                } catch (e: java.net.SocketTimeoutException) {
                    lastError = "Gemini met trop de temps à répondre, réessaie."
                    lastErrorCode = 0
                    break
                } catch (e: Exception) {
                    return "Impossible de joindre Gemini : ${e.message ?: "erreur inconnue"}"
                } finally {
                    conn?.disconnect()
                }
            }
        }
        if (lastError.isNotBlank()) {
            return if (lastErrorCode == 400) {
                "Gemini n'a pas pu traiter la demande avec les modèles disponibles. " +
                    "Ta clé n'est pas en cause pour cette erreur, réessaie dans un instant." +
                    "\n\nDétail : $lastError"
            } else {
                "Tous les modèles Gemini sont saturés pour le moment. " +
                    "Réessaie dans un instant.\n\nDétail : $lastError"
            }
        }
        return "Aucun modèle Gemini disponible pour cette clé."
    }

    /** Panneau de réglages rapides façon MeeGo : liste noire, lignes + chevron. */
    private fun showMeegoQuickSettings() {
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(4), px(20), px(8))
        }
        var quickDialog: AlertDialog? = null
        fun row(label: String, action: () -> Unit): TextView {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, px(9), 0, px(9))
                setOnClickListener { action() }
            }
            val labelView = TextView(this).apply {
                text = label
                setTextColor(palette.textPrimary)
                typeface = palette.typeface
                textSize = TypeScale.TITLE * palette.fontScale
            }
            line.addView(labelView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            line.addView(TextView(this).apply {
                text = "›"
                setTextColor(palette.textSecondary)
                typeface = palette.typeface
                textSize = TypeScale.TITLE * palette.fontScale
            })
            col.addView(line)
            col.addView(View(this).apply { setBackgroundColor(palette.border) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))
            return labelView
        }
        // Visuel téléphone : batterie + profil sonore en cours
        val audio = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        val notifManager = getSystemService(Context.NOTIFICATION_SERVICE)
            as? android.app.NotificationManager
        fun dndActive(): Boolean {
            val filter = notifManager?.currentInterruptionFilter ?: return false
            return filter != android.app.NotificationManager.INTERRUPTION_FILTER_ALL &&
                filter != android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }
        fun profileLabel(): String = when {
            dndActive() -> "Ne pas déranger"
            audio?.ringerMode == android.media.AudioManager.RINGER_MODE_VIBRATE -> "Vibreur"
            audio?.ringerMode == android.media.AudioManager.RINGER_MODE_SILENT -> "Silencieux"
            else -> "Sonnerie"
        }
        fun profileIndex(): Int = when {
            dndActive() -> 2
            audio?.ringerMode == android.media.AudioManager.RINGER_MODE_VIBRATE -> 1
            audio?.ringerMode == android.media.AudioManager.RINGER_MODE_NORMAL -> 0
            else -> -1
        }
        val battIntent = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
        val battPct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val phoneCard = TextView(this).apply {
            gravity = android.view.Gravity.CENTER
            setTextColor(palette.textPrimary)
            typeface = palette.typeface
            textSize = TypeScale.TITLE * palette.fontScale
            setPadding(px(12), px(10), px(12), px(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = px(18).toFloat()
                setColor(palette.surface)
                setStroke(px(1), palette.border)
            }
        }
        fun refreshPhoneCard() {
            // Pictogrammes sobres façon MeeGo : aucun emoji, juste le trait.
            val bars = if (battPct >= 0) "▰".repeat((battPct + 19) / 20).padEnd(5, '▱') else "▱▱▱▱▱"
            val modeGlyph = when {
                dndActive() -> "∅"
                audio?.ringerMode == android.media.AudioManager.RINGER_MODE_VIBRATE -> "≋"
                audio?.ringerMode == android.media.AudioManager.RINGER_MODE_SILENT -> "∅"
                else -> "♪"
            }
            phoneCard.text = "Batterie  $bars  ${if (battPct >= 0) "$battPct %" else "—"}\n$modeGlyph  Profil : ${profileLabel()}"
        }
        refreshPhoneCard()
        col.addView(phoneCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = px(10)
        })
        fun einkLabel(): String = when (PrefsManager.getEInkMode(this)) {
            PrefsManager.EINK_BLACK -> "E-Ink noir"
            PrefsManager.EINK_WHITE -> "E-Ink blanc"
            else -> "Couleur"
        }
        row("Affichage : ${einkLabel()}") {
            quickDialog?.dismiss()
            val modes = arrayOf("E-Ink noir", "E-Ink blanc", "Couleur")
            val checked = when (PrefsManager.getEInkMode(this)) {
                PrefsManager.EINK_BLACK -> 0
                PrefsManager.EINK_WHITE -> 1
                else -> 2
            }
            AlertDialog.Builder(this)
                .setTitle("Affichage")
                .setSingleChoiceItems(modes, checked) { d, which ->
                    d.dismiss()
                    setEInkMode(when (which) {
                        0 -> PrefsManager.EINK_BLACK
                        1 -> PrefsManager.EINK_WHITE
                        else -> PrefsManager.EINK_OFF
                    })
                }
                .setNegativeButton("Fermer", null)
                .showSafely()
            Unit
        }
        var profileRowLabel: TextView? = null
        profileRowLabel = row("Profil : ${profileLabel()}") {
            val profiles = arrayOf("Sonnerie", "Vibreur", "Ne pas déranger")
            AlertDialog.Builder(this)
                .setTitle("Profil")
                .setSingleChoiceItems(profiles, profileIndex()) { d, which ->
                    d.dismiss()
                    try {
                        when (which) {
                            0, 1 -> {
                                if (dndActive() &&
                                    notifManager?.isNotificationPolicyAccessGranted == true) {
                                    notifManager.setInterruptionFilter(
                                        android.app.NotificationManager.INTERRUPTION_FILTER_ALL)
                                }
                                audio?.ringerMode = if (which == 0)
                                    android.media.AudioManager.RINGER_MODE_NORMAL
                                else
                                    android.media.AudioManager.RINGER_MODE_VIBRATE
                            }
                            else -> {
                                if (notifManager?.isNotificationPolicyAccessGranted == true) {
                                    notifManager.setInterruptionFilter(
                                        android.app.NotificationManager.INTERRUPTION_FILTER_NONE)
                                } else {
                                    Toast.makeText(this,
                                        "Autorise Ne pas déranger pour ce profil",
                                        Toast.LENGTH_LONG).show()
                                    try {
                                        startActivity(Intent(
                                            Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                    } catch (_: Exception) {}
                                }
                            }
                        }
                    } catch (_: Exception) {
                        try { startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                        catch (_: Exception) {}
                    }
                    profileRowLabel?.text = "Profil : ${profileLabel()}"
                    refreshPhoneCard()
                }
                .setNegativeButton("Fermer", null)
                .showSafely()
            Unit
        }
        row("Mode avion") { try { startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) } catch (_: Exception) {} }
        row("Localisation") { try { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Exception) {} }
        var torchOn = false
        row("Lampe torche") {
            try {
                val cm = getSystemService(android.hardware.camera2.CameraManager::class.java)
                val id = cm?.cameraIdList?.firstOrNull()
                if (cm != null && id != null) {
                    torchOn = !torchOn
                    cm.setTorchMode(id, torchOn)
                }
            } catch (_: Exception) {}
        }
        val scroll = ScrollView(this).apply { addView(col) }
        quickDialog = AlertDialog.Builder(this)
            .setTitle("Réglages rapides")
            .setView(scroll)
            .setPositiveButton("Fermer", null)
            .showSafely()
    }

    /** Charge les SMS non lus en arrière-plan, puis redessine l'accueil. */
    private fun loadUnreadSmsAsync() {
        if (unreadSmsLoading || !hasPerm(Manifest.permission.READ_SMS)) return
        if (!unreadSmsDirty && System.currentTimeMillis() - unreadSmsLoadedMs < 30_000L) return
        unreadSmsLoading = true
        ioExecutor.execute {
            val loaded = try { queryUnreadSms() } catch (_: Exception) { emptyList() }
            mainHandler.post {
                unreadSmsLoading = false
                unreadSmsDirty = false
                unreadSmsLoadedMs = System.currentTimeMillis()
                val changed = loaded.map { it.key } != unreadSmsCache.map { it.key }
                unreadSmsCache = loaded
                if (changed && activeTab == TAB_SPRINGBOARD) renderHomeFeed()
            }
        }
    }

    private fun queryUnreadSms(): List<LiveNotifItem> {
        val smsPkg = try { Telephony.Sms.getDefaultSmsPackage(this) } catch (_: Exception) { null }
            ?: "com.google.android.apps.messaging"
        val canLookupContact = hasPerm(Manifest.permission.READ_CONTACTS)
        val nameCache = HashMap<String, String>()
        fun contactName(address: String): String {
            if (address.isBlank()) return "SMS"
            nameCache[address]?.let { return it }
            var name = address
            if (canLookupContact) {
                try {
                    val uri = Uri.withAppendedPath(
                        ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
                    contentResolver.query(uri,
                        arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            c.getString(0)?.takeIf { it.isNotBlank() }?.let { name = it }
                        }
                    }
                } catch (_: Exception) {}
            }
            nameCache[address] = name
            return name
        }
        val out = ArrayList<LiveNotifItem>()
        contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY,
                Telephony.Sms.DATE, Telephony.Sms.THREAD_ID),
            Telephony.Sms.READ + " = 0", null, Telephony.Sms.DATE + " DESC"
        )?.use { c ->
            val iId = c.getColumnIndex(Telephony.Sms._ID)
            val iAddr = c.getColumnIndex(Telephony.Sms.ADDRESS)
            val iBody = c.getColumnIndex(Telephony.Sms.BODY)
            val iDate = c.getColumnIndex(Telephony.Sms.DATE)
            val iThread = c.getColumnIndex(Telephony.Sms.THREAD_ID)
            while (c.moveToNext() && out.size < 30) {
                val address = if (iAddr >= 0) c.getString(iAddr).orEmpty() else ""
                val body = if (iBody >= 0) c.getString(iBody).orEmpty() else ""
                if (body.isBlank() && address.isBlank()) continue
                out.add(LiveNotifItem(
                    key = "sms:" + (if (iId >= 0) c.getLong(iId) else out.size.toLong()),
                    packageName = smsPkg,
                    appLabel = "Messages",
                    title = contactName(address),
                    text = body,
                    postTime = if (iDate >= 0) c.getLong(iDate) else 0L,
                    contentIntent = null,
                    category = "sms",
                    isMessaging = true,
                    smsAddress = address,
                    smsThreadId = if (iThread >= 0) c.getLong(iThread) else -1L
                ))
            }
        }
        return out
    }

    private fun openSmsConversation(item: LiveNotifItem) {
        unreadSmsDirty = true
        val smsPkg = item.packageName.takeIf { it.isNotBlank() }
        val address = item.smsAddress
        val attempts = ArrayList<Intent>()
        if (address.isNotBlank()) {
            attempts.add(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:" + Uri.encode(address)))
                .apply { smsPkg?.let { setPackage(it) } })
            attempts.add(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(address))))
        }
        if (item.smsThreadId >= 0) {
            attempts.add(Intent(Intent.ACTION_VIEW,
                ContentUris.withAppendedId(Uri.parse("content://mms-sms/conversations"), item.smsThreadId))
                .apply { smsPkg?.let { setPackage(it) } })
        }
        for (intent in attempts) {
            try { startActivity(intent); return } catch (_: Exception) {}
        }
        smsPkg?.let { pkg ->
            try { packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) } }
            catch (_: Exception) {}
        }
    }

    /** Flux MeeGo sur l'accueil : notifications, SMS non lus, Telegram et
     *  WhatsApp (via leurs notifications), toucher pour ouvrir. */
    private fun renderHomeFeed() {
        val container = findViewById<LinearLayout>(R.id.homeFeedContainer) ?: return
        if (!PrefsManager.isHomeElementOn(this, "evenements")) { container.visibility = View.GONE; return }
        loadUnreadSmsAsync()
        val notifs = MediaNotificationListener.getSnapshot()
            .filter { it.title.isNotBlank() || it.text.isNotBlank() }
        // Anti-doublon SMS : si la notification du même SMS est déjà là
        // (même texte, ou même contact à quelques minutes près depuis
        // l'appli SMS), on ne garde que la notification, cliquable aussi.
        fun norm(t: String) = t.lowercase(Locale.FRANCE).filter { it.isLetterOrDigit() }
        val smsItems = unreadSmsCache.filter { sms ->
            val body = norm(sms.text)
            notifs.none { n ->
                val nText = norm(n.text)
                val sameText = body.length >= 4 && nText.isNotEmpty() &&
                    (nText.contains(body) || body.contains(nText))
                val sameContactNear = n.packageName == sms.packageName &&
                    kotlin.math.abs(n.postTime - sms.postTime) < 10 * 60_000L &&
                    ((norm(n.title).isNotEmpty() && norm(sms.title).isNotEmpty() &&
                        (norm(n.title).contains(norm(sms.title)) ||
                            norm(sms.title).contains(norm(n.title)))) ||
                        (sms.smsAddress.isNotBlank() &&
                            n.title.filter { it.isDigit() }.takeLast(9) ==
                            sms.smsAddress.filter { it.isDigit() }.takeLast(9) &&
                            sms.smsAddress.filter { it.isDigit() }.length >= 9))
                sameText || sameContactNear
            }
        }
        val items = (notifs + smsItems)
            .filter {
                when (homeFeedFilter) {
                    "Messages" -> it.isMessaging
                    "En cours" -> it.isOngoing
                    else -> true
                }
            }
            .sortedByDescending { it.postTime }
            .take(12)
        val needSmsPerm = !hasPerm(Manifest.permission.READ_SMS) && homeFeedFilter != "En cours"
        val needNotifAccess = !hasMediaNotificationAccess() && homeFeedFilter != "En cours"
        container.removeAllViews()
        if (items.isEmpty() && !needSmsPerm && !needNotifAccess) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        container.addView(TextView(this).apply {
            text = "Événements"
            setTextColor(palette.textSecondary)
            typeface = palette.typeface
            textSize = TypeScale.TITLE * palette.fontScale
            setPadding(px(4), px(8), 0, px(2))
        })
        // Accès comptes fusionné (vue tiroir) : pastilles tactiles.
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (label in listOf("Tout", "Messages", "En cours")) {
            chips.addView(TextView(this).apply {
                text = label
                setTextColor(palette.accentText)
                typeface = palette.typefaceBold
                textSize = TypeScale.META * palette.fontScale
                setPadding(px(12), px(6), px(12), px(6))
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = px(16).toFloat()
                    setColor(palette.accent)
                }
                setOnClickListener { homeFeedFilter = label; renderHomeFeed() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = px(8) })
        }
        container.addView(chips, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = px(6); bottomMargin = px(4) })
        // Autorisations manquantes, demandées proprement au toucher.
        fun permRow(label: String, action: () -> Unit) {
            container.addView(TextView(this).apply {
                text = label
                setTextColor(palette.accent)
                typeface = palette.typefaceBold
                textSize = TypeScale.META * palette.fontScale
                setPadding(px(4), px(10), px(4), px(10))
                setOnClickListener { action() }
            })
            container.addView(View(this).apply { setBackgroundColor(palette.border) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))
        }
        if (needSmsPerm) permRow("SMS non lus : autoriser l'accès aux SMS ›") {
            val prefs = getSharedPreferences("home_feed_perms", Context.MODE_PRIVATE)
            val asked = prefs.getBoolean("sms_asked", false)
            if (asked && !shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)) {
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")))
                } catch (_: Exception) {}
            } else {
                prefs.edit().putBoolean("sms_asked", true).apply()
                ActivityCompat.requestPermissions(
                    this, arrayOf(Manifest.permission.READ_SMS), REQ_SMS)
            }
        }
        if (needNotifAccess) permRow(
            "Telegram, WhatsApp et autres messages : autoriser l'accès aux notifications ›"
        ) { openNotificationListenerSettings() }
        var lastDay = ""
        for (n in items) {
            val day = run {
                val cal = java.util.Calendar.getInstance()
                val today = cal.get(java.util.Calendar.DAY_OF_YEAR)
                val year = cal.get(java.util.Calendar.YEAR)
                cal.timeInMillis = n.postTime
                when {
                    cal.get(java.util.Calendar.YEAR) == year &&
                        cal.get(java.util.Calendar.DAY_OF_YEAR) == today -> "Aujourd'hui"
                    cal.get(java.util.Calendar.YEAR) == year &&
                        cal.get(java.util.Calendar.DAY_OF_YEAR) == today - 1 -> "Hier"
                    else -> java.text.SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(java.util.Date(n.postTime))
                }
            }
            if (day != lastDay) {
                lastDay = day
                container.addView(TextView(this).apply {
                    text = day
                    setTextColor(palette.textSecondary)
                    typeface = palette.typeface
                    textSize = TypeScale.PAGE_TITLE * palette.fontScale
                    setPadding(px(4), px(16), 0, px(4))
                })
            }
            if (n.isOngoing) container.addView(TextView(this).apply {
                text = "● Activité en cours · ${n.appLabel}"
                setTextColor(palette.accent)
                typeface = palette.typefaceBold
                textSize = TypeScale.META * palette.fontScale
                setPadding(px(4), px(6), 0, 0)
            })
            val isSms = n.key.startsWith("sms:")
            val unread = isSms || !MediaNotificationListener.isRead(this, n)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(4), px(8), px(4), px(8))
                setOnClickListener {
                    if (isSms) {
                        openSmsConversation(n)
                    } else {
                        MediaNotificationListener.markRead(this@MainActivity, n)
                        // Ouvre l'application associée (Telegram, WhatsApp…).
                        var opened = false
                        try {
                            val pi = n.contentIntent
                            if (pi != null) {
                                val opts = android.app.ActivityOptions.makeBasic()
                                if (android.os.Build.VERSION.SDK_INT >= 34) {
                                    opts.setPendingIntentBackgroundActivityStartMode(
                                        android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                                }
                                pi.send(this@MainActivity, 0, null, null, null, null, opts.toBundle())
                                opened = true
                            }
                        } catch (_: Exception) { opened = false }
                        if (!opened) {
                            val launch = packageManager.getLaunchIntentForPackage(n.packageName)
                            if (launch != null) startActivity(launch)
                        }
                    }
                }
                setOnLongClickListener { homeFeedFilter = "Tout"; renderHomeFeed(); true }
            }
            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(TextView(this).apply {
                text = (if (unread) "● " else "") +
                    (if (n.title.isNotBlank()) n.title else n.appLabel) +
                    (if (isSms) " · SMS" else "")
                setTextColor(palette.textPrimary)
                typeface = palette.typefaceBold
                textSize = TypeScale.BODY * palette.fontScale
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            titleRow.addView(TextView(this).apply {
                text = if (day == "Aujourd'hui" || day == "Hier")
                    java.text.SimpleDateFormat("HH:mm", Locale.FRANCE).format(java.util.Date(n.postTime))
                else java.text.SimpleDateFormat("d/MM HH:mm", Locale.FRANCE).format(java.util.Date(n.postTime))
                setTextColor(palette.textSecondary)
                typeface = palette.typeface
                textSize = TypeScale.META * palette.fontScale
                setPadding(px(8), 0, 0, 0)
            })
            row.addView(titleRow)
            if (n.text.isNotBlank()) row.addView(TextView(this).apply {
                text = n.text
                setTextColor(palette.textSecondary)
                typeface = palette.typeface
                textSize = TypeScale.META * palette.fontScale
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            container.addView(row)
            container.addView(View(this).apply { setBackgroundColor(palette.border) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))
        }
    }

    private fun buildPulleyOverlay(): LinearLayout {
        pulleyOverlay?.let { rootContainer.removeView(it) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(palette.surface)
                if (palette.strokeWidthPx > 0) setStroke(palette.strokeWidthPx, palette.border)
            }
            elevation = dp(12).toFloat()
        }
        for ((label, _) in pulleyItems) {
            box.addView(TextView(this).apply {
                text = label
                // Même échelle typographique que les pages.
                textSize = TypeScale.TITLE * palette.fontScale
                typeface = palette.typeface
                gravity = Gravity.CENTER
                val padV = (9 * palette.fontScale).toInt().coerceAtLeast(6)
                setPadding(dp(14), dp(padV), dp(14), dp(padV))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(4) })
        }
        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ).apply {
            marginStart = dp(22)
            marginEnd = dp(22)
            topMargin = dp(8)
        }
        rootContainer.addView(box, lp)
        box.bringToFront()
        pulleyOverlay = box
        return box
    }

    private fun updatePulleySelection(selected: Int) {
        val box = pulleyOverlay ?: return
        if (selected == pulleySelected) return
        pulleySelected = selected
        // L'option ne s'active qu'au relâchement du doigt, comme sur Sailfish.
        if (selected >= 0) vibrateSoft()
        for (i in 0 until box.childCount) {
            val tv = box.getChildAt(i) as? TextView ?: continue
            val isSel = i == selected
            tv.setTextColor(if (isSel) palette.accentText else palette.textPrimary)
            tv.typeface = if (isSel) palette.typefaceBold else palette.typeface
            tv.background = if (isSel) GradientDrawable().apply {
                cornerRadius = dp(13).toFloat()
                setColor(palette.accent)
            } else null
            tv.scaleX = if (isSel) 1.03f else 1f
            tv.scaleY = if (isSel) 1.03f else 1f
        }
    }

    private fun closePulley(action: (() -> Unit)?) {
        val box = pulleyOverlay
        val page = pageViewForTab(activeTab)
        pulleyDragging = false
        pulleyStartY = -1f
        pulleySelected = -1
        if (palette.isEInkMax) {
            if (box != null) rootContainer.removeView(box)
            if (pulleyOverlay === box) pulleyOverlay = null
            page.translationY = 0f
        } else {
            box?.animate()?.translationY(-dp(90).toFloat())?.alpha(0f)
                ?.setDuration(200L)?.setInterpolator(DecelerateInterpolator(1.4f))
                ?.withEndAction {
                    rootContainer.removeView(box)
                    if (pulleyOverlay === box) pulleyOverlay = null
                }?.start()
            page.animate().translationY(0f).setDuration(220L)
                .setInterpolator(DecelerateInterpolator(1.4f)).start()
        }
        if (action != null) {
            vibrateSoft()
            mainHandler.postDelayed({ action() }, 120L)
        }
    }

    /** Vrai si la zone défilante de la page est tout en haut. */
    private fun isCurrentPageAtTop(): Boolean {
        fun check(view: View): Boolean? {
            if (!view.isShown) return null
            if (view is android.widget.ScrollView) return view.scrollY <= 0
            if (view is androidx.recyclerview.widget.RecyclerView) return !view.canScrollVertically(-1)
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) check(view.getChildAt(i))?.let { return it }
            }
            return null
        }
        return check(pageViewForTab(activeTab)) ?: true
    }

    private fun handlePulleyTouch(ev: MotionEvent): Boolean {
        // Actif aussi en mode E-Ink : affichage net, sans animations.
        if (redDotScrim.visibility == View.VISIBLE || overlayAlphabetGrid.visibility == View.VISIBLE) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pulleyStartX = ev.rawX
                pulleyDragging = false
                pulleySelected = -1
                // Départ facile : zone haute élargie, ou n'importe où sur la
                // page quand son contenu est déjà tout en haut (façon Sailfish).
                pulleyStartY = if (!isInsideBottomDock(ev.rawX, ev.rawY) &&
                    (ev.rawY < dp(230) || isCurrentPageAtTop())
                ) ev.rawY else -1f
            }
            MotionEvent.ACTION_MOVE -> {
                if (pulleyStartY >= 0f) {
                    val down = ev.rawY - pulleyStartY
                    if (!pulleyDragging && down > dp(16) &&
                        down > kotlin.math.abs(ev.rawX - pulleyStartX) * 1.15f
                    ) {
                        pulleyDragging = true
                        // Annule appui long (menu d'application) et hold-nav :
                        // le geste appartient désormais au pulley.
                        clearHoldNavState(hideImmediately = true)
                        pulleyItems = pulleyItemsForCurrentPage()
                        val box = buildPulleyOverlay()
                        if (palette.isEInkMax) {
                            box.translationY = dp(6).toFloat()
                            box.alpha = 1f
                        } else {
                            box.translationY = -dp(60).toFloat()
                            box.alpha = 0f
                        }
                        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                        dispatchPages(cancel)
                        cancel.recycle()
                    }
                    if (pulleyDragging) {
                        val box = pulleyOverlay ?: return true
                        val reveal = (down - dp(16)).coerceAtLeast(0f)
                        if (!palette.isEInkMax) {
                            box.translationY = (-dp(60) + reveal * 0.55f).coerceAtMost(dp(6).toFloat())
                            box.alpha = (reveal / dp(60)).coerceIn(0f, 1f)
                            pageViewForTab(activeTab).translationY = reveal * 0.28f
                        }
                        // Pas de sélection proportionnel à la taille de police.
                        val itemStep = dp((44 * palette.fontScale).toInt().coerceAtLeast(36)).toFloat()
                        val selected = if (reveal < dp(14)) -1
                            else ((reveal - dp(14)) / itemStep).toInt()
                                .coerceIn(0, pulleyItems.lastIndex)
                        updatePulleySelection(selected)
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pulleyDragging) {
                    val selected = pulleySelected
                    val action = if (ev.actionMasked == MotionEvent.ACTION_UP && selected in pulleyItems.indices)
                        pulleyItems[selected].second else null
                    closePulley(action)
                    return true
                }
                pulleyStartY = -1f
            }
        }
        return false
    }

    fun openHomeHub(v: View) = showTab(TAB_HUB)

    fun openHomeRss(v: View) {
        showTab(TAB_COLLECTIONS)
        findViewById<View>(R.id.subNews).performClick()
    }

    fun openHomeSport(v: View) {
        showTab(TAB_COLLECTIONS)
        findViewById<View>(R.id.subSport).performClick()
    }

    fun openHomeNotes(v: View) {
        showTab(TAB_COLLECTIONS)
        findViewById<View>(R.id.subNotes).performClick()
    }

    fun openHomeBooks(v: View) {
        activeBooksSub = BOOKS_SUB_EPUB
        showTab(TAB_BOOKS)
    }

    fun openHomeGames(v: View) {
        activeBooksSub = BOOKS_SUB_GB
        showTab(TAB_BOOKS)
    }

    fun openHomeSettings(v: View) {
        showTab(TAB_SETTINGS)
    }

    private fun updateDockCenterMode() {
        if (!::universalSearchBox.isInitialized || !::btnDockBackHome.isInitialized || !::dockCenterActions.isInitialized) return
        btnDockBackHome.visibility = View.GONE
        if (universalSearchOpen) {
            dockCenterActions.visibility = View.GONE
            if (::homeFavDockContainer.isInitialized) homeFavDockContainer.visibility = View.GONE
            universalSearchBox.visibility = View.VISIBLE
            btnClearUniversalSearch.visibility = View.VISIBLE
            styleBox(universalSearchBox, palette.surface, !palette.flatUi, 20f)
            etUniversalSearch.setTextColor(palette.textPrimary)
            etUniversalSearch.setHintTextColor(palette.textMuted)
            btnClearUniversalSearch.setTextColor(palette.textSecondary)
        } else {
            universalSearchBox.visibility = View.GONE
            dockCenterActions.visibility = View.GONE
            renderHomeFavDock(true)
            styleBox(btnDockHome, palette.surface, !palette.flatUi, 18f)
            styleBox(btnDockSearch, palette.surface, !palette.flatUi, 18f)
            ivDockHome.setColorFilter(if (activeTab == TAB_SPRINGBOARD) palette.accent else palette.textPrimary)
            tvDockSearch.setTextColor(palette.textPrimary)
            tvDockSearch.typeface = palette.typefaceBold
            if (::btnDockEInk.isInitialized && ::tvDockEInk.isInitialized) {
                val mode = PrefsManager.getEInkMode(this)
                val label = when (mode) {
                    PrefsManager.EINK_WHITE -> "E-Ink blanc"
                    PrefsManager.EINK_BLACK -> "E-Ink noir"
                    else -> "E-Ink"
                }
                val isActive = mode != PrefsManager.EINK_OFF
                tvDockEInk.text = label
                styleBox(btnDockEInk, if (isActive) palette.accent else palette.surface, !isActive && !palette.flatUi, 18f)
                tvDockEInk.setTextColor(if (isActive) palette.accentText else palette.textPrimary)
                tvDockEInk.typeface = palette.typefaceBold
                tvDockEInk.letterSpacing = palette.letterSpacingExtra
                tvDockEInk.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.CONTROL * palette.fontScale)
            }
            if (::btnDockEInk.isInitialized) {
                for (button in listOf<View>(btnDockHome, btnDockSearch, btnDockEInk)) {
                    val lp = button.layoutParams as android.widget.LinearLayout.LayoutParams
                    lp.width = 0
                    lp.weight = 1f
                    lp.height = dp(38)
                    lp.setMargins(dp(4), 0, dp(4), 0)
                    button.minimumWidth = 0
                    button.layoutParams = lp
                }
                styleBox(btnDockHome, palette.surface, !palette.flatUi, 19f)
                styleBox(btnDockSearch, palette.surface, !palette.flatUi, 19f)
                if (PrefsManager.getEInkMode(this) == PrefsManager.EINK_OFF) styleBox(btnDockEInk, palette.surface, !palette.flatUi, 19f)
            }
        }
    }

    private var epubCoverCache: Pair<String, android.graphics.Bitmap?>? = null

    private fun epubCoverBitmap(book: EpubBookMeta): android.graphics.Bitmap? {
        epubCoverCache?.let { if (it.first == book.fileName) return it.second }
        var bmp: android.graphics.Bitmap? = null
        try {
            val file = java.io.File(java.io.File(filesDir, "epubs"), book.fileName)
            if (file.exists()) {
                java.util.zip.ZipFile(file).use { zip ->
                    val entries = zip.entries().toList()
                    val cover = entries.firstOrNull {
                        val n = it.name.lowercase()
                        n.contains("cover") && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png"))
                    } ?: entries.firstOrNull {
                        val n = it.name.lowercase()
                        n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")
                    }
                    if (cover != null) {
                        bmp = zip.getInputStream(cover).use {
                            android.graphics.BitmapFactory.decodeStream(it)
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        epubCoverCache = book.fileName to bmp
        return bmp
    }

    private fun gameTileBitmap(title: String): android.graphics.Bitmap {
        val size = 132
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val hue = (title.hashCode() and 0xFF) / 255f * 360f
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.45f))
        canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 24f, 24f, paint)
        paint.color = android.graphics.Color.WHITE
        paint.textSize = 56f
        paint.typeface = palette.typefaceBold
        paint.textAlign = android.graphics.Paint.Align.CENTER
        val initial = title.trim().firstOrNull()?.uppercase() ?: "?"
        canvas.drawText(initial, size / 2f, size / 2f + 20f, paint)
        return bmp
    }

    private fun renderHomeNewsAndSport() {
        if (!::tvHomeRssItem1.isInitialized) return
        if (!homeAutoFetched) {
            homeAutoFetched = true
            if (rssArticles.isEmpty() || System.currentTimeMillis() - lastRssFetchMs > 30 * 60_000L) refreshRssFeeds()
            if (sportMatches.isEmpty() || System.currentTimeMillis() - lastSportsFetchMs > 10 * 60_000L) refreshSportsAsync(false)
        }

        for (b in listOf(btnHomeRssPrev, btnHomeRssNext, btnHomeSportPrev, btnHomeSportNext, btnHomeAddEpub, btnHomeAddGame)) {
            styleBox(b, palette.surface, !palette.flatUi, 14f)
            b.setTextColor(palette.textPrimary)
        }
        if (::btnCollBackHome.isInitialized) {
            styleBox(btnCollBackHome, palette.accent, false, 16f)
            btnCollBackHome.setTextColor(palette.accentText)
        }
        if (::btnBooksBackHome.isInitialized) {
            styleBox(btnBooksBackHome, palette.accent, false, 16f)
            btnBooksBackHome.setTextColor(palette.accentText)
        }
        for (h in listOf(tvHomeRssHeader, tvHomeSportHeader,
            findViewById<TextView>(R.id.tvAiTitle),
            findViewById<TextView>(R.id.tvMusicTitle),
            findViewById<TextView>(R.id.tvQuoteTitle),
            findViewById<TextView>(R.id.tvTarotTitle),
            findViewById<TextView>(R.id.tvActivityTitle))) {
            // Alignement strict : même retrait à gauche pour tous les titres.
            h.setPadding(dp(4), h.paddingTop, 0, h.paddingBottom)
            (h.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let {
                it.marginStart = 0; h.layoutParams = it
            }
            h.setTextColor(palette.textSecondary)
            h.typeface = palette.typeface
            h.textSize = TypeScale.PAGE_TITLE * palette.fontScale
            h.letterSpacing = 0f
        }
        for (b in listOf(btnHomeRssPrev, btnHomeRssNext, btnHomeSportPrev, btnHomeSportNext)) {
            b.visibility = View.GONE
        }

        // 1. Actualités : 1er flux RSS affiché, clic -> page tous les flux
        val newsLines = PrefsManager.getHomeNewsLines(this)
        styleBox(tvHomeRssItem1, palette.surface, !palette.flatUi, 12f)
        tvHomeRssItem1.setTextColor(palette.textPrimary)
        tvHomeRssItem1.maxLines = 5
        tvHomeRssItem1.ellipsize = android.text.TextUtils.TruncateAt.END
        tvHomeRssItem1.text = if (rssArticles.isNotEmpty()) {
            val fr = listOf("france", "lemonde", "le monde", "figaro", "libération", "liberation", "bfm", "franceinfo", "rfi", "afp")
            val sorted = rssArticles.sortedByDescending { a -> fr.any { a.source.lowercase().contains(it) } }
            sorted.take(5).joinToString("\n") { "• ${it.title}" }
        } else "Chargement des actualités RSS..."
        tvHomeRssItem1.setOnClickListener { openHomeRss(it) }
        tvHomeRssItem2.visibility = View.GONE

        // 2. Sport : 1er résultat affiché, clic -> page Sport
        styleBox(tvHomeSportItem1, palette.surface, !palette.flatUi, 12f)
        tvHomeSportItem1.setTextColor(palette.textPrimary)
        tvHomeSportItem1.maxLines = 5
        tvHomeSportItem1.ellipsize = android.text.TextUtils.TruncateAt.END
        tvHomeSportItem1.text = if (sportMatches.isNotEmpty()) {
            sportMatches.take(5).joinToString("\n") { s1 ->
                if (s1.state == "news") "• ${s1.homeTeam} · ${s1.leagueName}"
                else {
                    val hasScore = s1.homeScore.isNotBlank() && s1.homeScore != "-" &&
                        s1.awayScore.isNotBlank() && s1.awayScore != "-"
                    val scoreStr = if (hasScore) "${s1.homeScore} - ${s1.awayScore}" else "vs"
                    "${s1.homeTeam} $scoreStr ${s1.awayTeam} · ${s1.leagueName}"
                }
            }
        } else "Chargement des résultats sportifs..."
        tvHomeSportItem1.setOnClickListener { openHomeSport(it) }
        tvHomeSportItem2.visibility = View.GONE

        // 3. EPUB : dernier livre ouvert + stats + bouton "+"
        styleBox(homeEpubCard, palette.surface, !palette.flatUi, 12f)
        tvHomeEpubTitle.setTextColor(palette.textPrimary)
        tvHomeEpubStats.setTextColor(palette.textSecondary)
        val lastBook = books.lastOrNull()
        val todayStr = formatDurationFr(PrefsManager.getReadingTodaySeconds(this))
        val pages = PrefsManager.getReadingPagesTotal(this)
        val epubCover = findViewById<android.widget.ImageView>(R.id.ivHomeEpubCover)
        epubCover.colorFilter = if (palette.isEInkMax) mediaGrayscaleFilter else null
        if (lastBook != null) {
            val cover = epubCoverBitmap(lastBook)
            if (cover != null) {
                epubCover.setImageBitmap(cover)
                epubCover.visibility = View.VISIBLE
            } else epubCover.visibility = View.GONE
            tvHomeEpubTitle.text = "📚 ${lastBook.title}"
            tvHomeEpubStats.text = "Aujourd'hui : $todayStr · $pages p. · ${books.size} livre(s)"
        } else {
            epubCover.visibility = View.GONE
            tvHomeEpubTitle.text = "📚 EPUB · Aucun livre"
            tvHomeEpubStats.text = "Appuyer sur + pour importer un EPUB"
        }

        // 4. Jeux : dernier jeu + stats + bouton "+"
        styleBox(homeGamesCard, palette.surface, !palette.flatUi, 12f)
        tvHomeGamesTitle.setTextColor(palette.textPrimary)
        tvHomeGamesStats.setTextColor(palette.textSecondary)
        if (retroGames.isEmpty()) retroGames = PrefsManager.loadRetroGames(this)
        val lastRom = retroGames.firstOrNull()
        val gameCover = findViewById<android.widget.ImageView>(R.id.ivHomeGameCover)
        gameCover.colorFilter = if (palette.isEInkMax) mediaGrayscaleFilter else null
        if (lastRom != null) {
            // Vignette = capture d'écran du jeu en cours (Active Frame de
            // l'émulateur, ou du lanceur pour le cœur Game Boy intégré).
            val emuPkg = PrefsManager.getEmulatorPackage(this, lastRom.systemId)
            val shotFile = java.io.File(filesDir, "game_shot.png")
            val shot = (if (shotFile.exists()) android.graphics.BitmapFactory.decodeFile(shotFile.absolutePath) else null)
                ?: ActiveFrameStore.getBitmap(this, emuPkg)
            gameCover.setImageBitmap(shot ?: gameTileBitmap(lastRom.title))
            gameCover.visibility = View.VISIBLE
            tvHomeGamesTitle.text = "🎮 ${lastRom.title}"
            tvHomeGamesStats.text = "${retroGames.size} jeu(x) installé(s) · Appuyer pour jouer"
        } else {
            gameCover.visibility = View.GONE
            tvHomeGamesTitle.text = "🎮 Jeux · Aucune ROM"
            tvHomeGamesStats.text = "Appuyer sur + pour ajouter un jeu"
        }

        // 6. Harmonisation des polices sur tout l'Accueil
        if (::pageSpringboard.isInitialized) {
            harmonizeFontsRecursive(pageSpringboard)
        }
    }

    private fun updateHubSpacingSliderVisibility() {
        if (!::hubSpacingSliderRow.isInitialized) return
        val isHub = activeTab == TAB_HUB
        hubSpacingSliderRow.visibility = if (isHub) View.VISIBLE else View.GONE
        if (isHub) {
            val mode = PrefsManager.getHubSpacingMode(this)
            seekHubSpacing.progress = mode
            tvHubSpacingLabel.text = "Espace : ${PrefsManager.HUB_SPACING_LABELS[mode]}"
            tvHubSpacingLabel.setTextColor(palette.textPrimary)
            tvHubSpacingLabel.typeface = palette.typefaceBold
        }
    }

    private fun applyGlobalFontScaleRecursive(view: View, scale: Float) {
        if (view is TextView && view.id != R.id.tvFontSliderLabel && view.id != R.id.btnCloseFontSlider && view.id != R.id.tvHubSpacingLabel && view.id != R.id.tvDockEInk) {
            val baseSp = (view.getTag(R.id.seekGlobalFont) as? Float) ?: run {
                val sp = view.textSize / resources.displayMetrics.scaledDensity
                view.setTag(R.id.seekGlobalFont, sp)
                sp
            }
            view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, (baseSp * scale).coerceIn(9f, 44f))
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyGlobalFontScaleRecursive(view.getChildAt(i), scale)
            }
        }
    }

    private fun harmonizeFontsRecursive(view: View) {
        if (view is TextView) {
            val isBold = view.typeface?.isBold == true
            view.typeface = if (isBold) palette.typefaceBold else palette.typeface
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                harmonizeFontsRecursive(view.getChildAt(i))
            }
        }
    }


    private fun showCreateFolderDialog() {
        val input = EditText(this).apply {
            hint = "Nom du dossier (ex: Travail, Réseaux...)"
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("Nouveau dossier d’applications")
            .setView(input)
            .setPositiveButton("Choisir les applis") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                val alreadyFoldered = PrefsManager.loadAppFolders(this).values.flatten().toSet()
                val vis = visibleApps().filter { it.uniqueKey() !in alreadyFoldered }
                val labels = vis.map { it.label }.toTypedArray()
                val checked = BooleanArray(vis.size)
                AlertDialog.Builder(this)
                    .setTitle("Dossier : $name")
                    .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
                    .setPositiveButton("Enregistrer") { _, _ ->
                        val selectedKeys = vis.filterIndexed { idx, _ -> checked[idx] }.map { it.uniqueKey() }
                        val folders = PrefsManager.loadAppFolders(this)
                        folders[name] = selectedKeys.toMutableList()
                        PrefsManager.saveAppFolders(this, folders)
                        renderAppsList()
                    }
                    .setNegativeButton("Annuler", null)
                    .showSafely()
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    fun openActiveFramesPage3() {
        vibrateSoft()
        showTab(TAB_ACTIVE_FRAMES)
    }

    private fun showActiveFramesPermissionHelp() {
        val enabled = ActiveFrameStore.isServiceEnabled(this)
        AlertDialog.Builder(this)
            .setTitle("Aperçus des applications en cours")
            .setMessage(
                if (enabled) {
                    "Le service « Active Frames (aperçus d'écran) » est actif. " +
                    "Android ne permet pas de photographier les autres applications en arrière-plan : " +
                    "l'aperçu de chaque application est capturé pendant que vous l'utilisez, " +
                    "puis affiché ici quand vous revenez à l'accueil. Ouvrez une application quelques secondes, puis revenez sur cette page. " +
                    "Astuce : depuis une application, un swipe vers le haut maintenu ouvre directement cette page au lieu du multitâche système."
                } else {
                    "Dans les réglages d'accessibilité qui vont s'ouvrir, activez le service " +
                    "« Active Frames (aperçus d'écran) » (pas le clavier). " +
                    "Si Android bloque l'activation (« paramètres restreints »), allez dans " +
                    "Paramètres > Applications > E-Ink Launcher > ⋮ > Autoriser les paramètres restreints, " +
                    "puis revenez activer le service. Ensuite, ouvrez une application quelques secondes : " +
                    "son aperçu réel apparaîtra sur cette page."
                }
            )
            .setPositiveButton("Ouvrir les réglages") { _, _ ->
                ActiveFrameStore.openAccessibilitySettings(this)
            }
            .setNegativeButton("Fermer", null)
            .showSafely()
    }

    private fun renderActiveFramesPage3() {
        if (!::pageActiveFrames.isInitialized) return
        val canPreview = ActiveFrameStore.isServiceEnabled(this)
        val hasPreview = ActiveFrameService.captures > 0 || ActiveFrameStore.hasAnyCapture(this)
        tvActiveFramesPageTitle.visibility = if (canPreview && hasPreview) View.GONE else View.VISIBLE
        if (!canPreview || !hasPreview) {
            tvActiveFramesPageTitle.text = when {
                !canPreview -> "Activer les aperçus ›"
                !ActiveFrameService.connected -> "Service arrêté : désactivez puis réactivez ›"
                ActiveFrameService.lastError != 0 -> "Capture refusée (code ${ActiveFrameService.lastError}) ›"
                else -> "Ouvrez une application : son aperçu apparaîtra ici"
            }
            tvActiveFramesPageTitle.setOnClickListener { showActiveFramesPermissionHelp() }
            styleText(tvActiveFramesPageTitle, TypeScale.CONTROL, true, palette.accent)
        }
        val activeCols = PrefsManager.getActiveFramesCols(this)
        afColsSelector.visibility = View.INVISIBLE
        listOf(1 to btnAfColS, 2 to btnAfColM, 3 to btnAfColL, 4 to btnAfColXL).forEach { (cols, btn) ->
            val sel = cols == activeCols
            styleBox(btn, if (sel) palette.accent else palette.surface, !sel && !palette.flatUi, 12f)
            btn.setTextColor(if (sel) palette.accentText else palette.textPrimary)
            btn.typeface = palette.typefaceBold
        }

        btnAfModeToggle.text = if (afShowBubbles) "Cartes" else "Bulles"
        stylePillButton(btnAfModeToggle, false)
        // Contour forcé : en flatUi, la pastille surface sur fond quasi identique
        // devenait invisible en haut à droite.
        styleBox(btnAfModeToggle, palette.surface, true, 16f)
        btnAfModeToggle.setTextColor(palette.textPrimary)
        // Bouton Cartes/Bulles retiré : le choix vit dans le pulley.
        btnAfModeToggle.visibility = View.GONE
        btnAfModeToggle.gravity = android.view.Gravity.CENTER
        btnAfModeToggle.minHeight = dp(44)
        btnAfModeToggle.minWidth = dp(88)
        // Sans baselineAligned=false, l'alignement des baselines des vues
        // invisibles de la rangée poussait ce bouton hors de la zone visible.
        (btnAfModeToggle.parent as? android.widget.LinearLayout)?.let { row ->
            row.setBaselineAligned(false)
            row.gravity = android.view.Gravity.CENTER_VERTICAL
        }
        (btnAfModeToggle.layoutParams as? android.widget.LinearLayout.LayoutParams)?.gravity =
            android.view.Gravity.CENTER_VERTICAL

        val sizeLabel = when (PrefsManager.getBubbleSize(this)) {
            0 -> "Taille : S"
            1 -> "Taille : M"
            2 -> "Taille : L"
            else -> "Taille : XL"
        }
        btnAfBubbleSize.text = sizeLabel
        btnAfBubbleSize.visibility = View.GONE
        styleBox(btnAfBubbleSize, palette.surface, !palette.flatUi, 14f)
        btnAfBubbleSize.setTextColor(palette.textPrimary)

        if (afShowBubbles) {
            afCardsHost.visibility = View.GONE
            afBubblesView.visibility = View.VISIBLE
            val apps = AppRepository.getRecentlyOpenedApps(this, visibleApps(), 14)
            afBubblesView.render(
                apps = apps,
                palette = palette,
                showIcons = PrefsManager.isShowAppIcons(this),
                colorMode = PrefsManager.getBubbleColorMode(this),
                customBubbleColor = PrefsManager.getBubbleCustomColor(this),
                onClick = { app -> AppRepository.launchApp(this, app) },
                onLongClick = { app -> showAppLongPressMenu(app) },
                holeMode = true,
                previews = apps.mapNotNull { app ->
                    ActiveFrameStore.getBitmap(this, app.packageName)?.let { app.uniqueKey() to it }
                }.toMap()
            )
            updateTiltSensorState()
        } else {
            afBubblesView.visibility = View.GONE
            afCardsHost.visibility = View.VISIBLE
            val allRecent = AppRepository.getRecentlyOpenedApps(this, visibleApps(), 18)
            val apps = allRecent.filter { it.uniqueKey() !in hiddenRecents }
            ActiveFramesPage.renderInto(
                ctx = this,
                container = afCardsHost,
                palette = palette,
                apps = apps,
                onOpenApp = { app -> AppRepository.launchApp(this, app) },
                onCloseApp = { app ->
                    hiddenRecents.add(app.uniqueKey())
                    renderActiveFramesPage3()
                },
                onClearAll = {
                    apps.forEach { hiddenRecents.add(it.uniqueKey()) }
                    renderActiveFramesPage3()
                },
                onOpenAppInfo = { app -> openAppInfo(app.packageName) },
                embeddedOnHome = false,
                hasHiddenFrames = allRecent.isNotEmpty() && apps.isEmpty(),
                onRestoreAll = {
                    hiddenRecents.clear()
                    renderActiveFramesPage3()
                },
                columns = activeCols,
                onScroll = { dy, atTop -> onChromeScroll(dy, atTop) }
            )
        }
    }

    private fun dispatchPages(ev: MotionEvent): Boolean {
        val screenW = (rootContainer.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels).toFloat()

        // A. Swipe left to close open Hub side drawer
        if (activeTab == TAB_HUB && HubOverlay.isDrawerOpen()) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    hubDrawerCloseStartX = ev.rawX
                    hubDrawerCloseStartY = ev.rawY
                    hubDrawerCloseTracking = true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (hubDrawerCloseTracking) {
                        val dx = ev.rawX - hubDrawerCloseStartX
                        val dy = kotlin.math.abs(ev.rawY - hubDrawerCloseStartY)
                        if (dx < -dp(36) && -dx > dy * 1.3f) {
                            hubDrawerCloseTracking = false
                            HubOverlay.closeDrawer(palette)
                            val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                            super.dispatchTouchEvent(cancel)
                            cancel.recycle()
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> hubDrawerCloseTracking = false
            }
            return super.dispatchTouchEvent(ev)
        }

        // B. Global Ripe-style EDGE SWIPE NAVIGATION:
        //    - Left edge -> pull right = go to the page on the LEFT (or open Hub drawer when already on Hub)
        //    - Right edge -> pull left = go to the page on the RIGHT
        if (isEdgeSwipeAllowedNow()) {
            val edgeZone = dp(56).toFloat()
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    edgeSwipeStartX = ev.rawX
                    edgeSwipeStartY = ev.rawY
                    edgeSwipeStartMs = SystemClock.uptimeMillis()
                    edgeSwipeDragging = false
                    edgeSwipeSide = 0
                    if (!isInsideBottomDock(ev.rawX, ev.rawY)) {
                        if (ev.rawX <= edgeZone) edgeSwipeSide = -1
                        else if (ev.rawX >= screenW - edgeZone) edgeSwipeSide = 1
                        else if (!isOverHorizontalContent(rootContainer, ev.rawX.toInt(), ev.rawY.toInt())) edgeSwipeSide = 2
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (edgeSwipeSide != 0) {
                        val dx = ev.rawX - edgeSwipeStartX
                        val dy = kotlin.math.abs(ev.rawY - edgeSwipeStartY)
                        if (!edgeSwipeDragging) {
                            // départ au milieu de l'écran : le sens du geste décide de la page
                            if (edgeSwipeSide == 2 && kotlin.math.abs(dx) > dp(40) && kotlin.math.abs(dx) > dy * 2f) {
                                edgeSwipeSide = if (dx > 0) -1 else 1
                            }
                            if (dy > dp(32) && dy > kotlin.math.abs(dx)) {
                                edgeSwipeSide = 0
                            } else if (edgeSwipeSide == -1 && dx > dp(22) && dx > dy * 1.3f) {
                                // Left edge pulled right
                                val seq = buildHorizontalPageSequence()
                                val idx = seq.indexOf(activeTab)
                                if (activeTab == TAB_HUB) {
                                    edgeSwipeSide = 0
                                    clearHoldNavState(hideImmediately = true)
                                    vibrateSoft()
                                    HubOverlay.openDrawer(palette)
                                    val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                                    super.dispatchTouchEvent(cancel)
                                    cancel.recycle()
                                    return true
                                } else if (idx > 0) {
                                    edgeSwipeDragging = true
                                    edgeSwipeCurrentTab = activeTab
                                    edgeSwipeTargetTab = seq[idx - 1]
                                    clearHoldNavState(hideImmediately = true)
                                    prepareTabViewContent(edgeSwipeTargetTab)
                                    val incoming = pageViewForTab(edgeSwipeTargetTab)
                                    val outgoing = pageViewForTab(edgeSwipeCurrentTab)
                                    if (!palette.isEInkMax) {
                                        incoming.animate().cancel()
                                        outgoing.animate().cancel()
                                        incoming.visibility = View.VISIBLE
                                        incoming.translationX = (-screenW + dx).coerceAtMost(0f)
                                        incoming.alpha = 1f
                                        outgoing.translationX = dx
                                    }
                                    val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                                    super.dispatchTouchEvent(cancel)
                                    cancel.recycle()
                                    return true
                                } else {
                                    edgeSwipeSide = 0
                                }
                            } else if (edgeSwipeSide == 1 && dx < -dp(22) && -dx > dy * 1.3f) {
                                // Right edge pulled left
                                val seq = buildHorizontalPageSequence()
                                val idx = seq.indexOf(activeTab)
                                if (idx in 0 until seq.lastIndex) {
                                    edgeSwipeDragging = true
                                    edgeSwipeCurrentTab = activeTab
                                    edgeSwipeTargetTab = seq[idx + 1]
                                    clearHoldNavState(hideImmediately = true)
                                    prepareTabViewContent(edgeSwipeTargetTab)
                                    val incoming = pageViewForTab(edgeSwipeTargetTab)
                                    val outgoing = pageViewForTab(edgeSwipeCurrentTab)
                                    if (!palette.isEInkMax) {
                                        incoming.animate().cancel()
                                        outgoing.animate().cancel()
                                        incoming.visibility = View.VISIBLE
                                        incoming.translationX = (screenW + dx).coerceAtLeast(0f)
                                        incoming.alpha = 1f
                                        outgoing.translationX = dx
                                    }
                                    val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                                    super.dispatchTouchEvent(cancel)
                                    cancel.recycle()
                                    return true
                                } else {
                                    edgeSwipeSide = 0
                                }
                            }
                        } else {
                            if (!palette.isEInkMax) {
                                val incoming = pageViewForTab(edgeSwipeTargetTab)
                                val outgoing = pageViewForTab(edgeSwipeCurrentTab)
                                if (edgeSwipeSide == -1) {
                                    val clamped = dx.coerceIn(0f, screenW)
                                    incoming.translationX = -screenW + clamped
                                    outgoing.translationX = clamped
                                } else {
                                    val clamped = dx.coerceIn(-screenW, 0f)
                                    incoming.translationX = screenW + clamped
                                    outgoing.translationX = clamped
                                }
                            }
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (edgeSwipeDragging) {
                        val dx = ev.rawX - edgeSwipeStartX
                        val absDx = kotlin.math.abs(dx)
                        val dt = (SystemClock.uptimeMillis() - edgeSwipeStartMs).coerceAtLeast(1L)
                        val velocity = absDx / dt
                        val rightDir = (edgeSwipeSide == -1 && dx > 0f) || (edgeSwipeSide == 1 && dx < 0f)
                        val shouldCommit = ev.actionMasked == MotionEvent.ACTION_UP && rightDir &&
                            (absDx > screenW * 0.16f || (absDx > dp(30) && velocity > 0.24f))
                        val side = edgeSwipeSide
                        val fromTab = edgeSwipeCurrentTab
                        val toTab = edgeSwipeTargetTab
                        edgeSwipeSide = 0
                        edgeSwipeDragging = false
                        edgeSwipeCurrentTab = -1
                        edgeSwipeTargetTab = -1

                        val incoming = pageViewForTab(toTab)
                        val outgoing = pageViewForTab(fromTab)
                        if (shouldCommit) {
                            vibrateSoft()
                            if (palette.isEInkMax) {
                                incoming.translationX = 0f
                                outgoing.translationX = 0f
                                showTab(toTab)
                            } else {
                                val outEnd = if (side == -1) screenW else -screenW
                                incoming.animate().translationX(0f).setDuration(180L).setInterpolator(DecelerateInterpolator())
                                    .withEndAction {
                                        outgoing.translationX = 0f
                                        incoming.translationX = 0f
                                        showTab(toTab, animate = false)
                                    }.start()
                                outgoing.animate().translationX(outEnd).setDuration(180L).start()
                            }
                        } else {
                            if (palette.isEInkMax) {
                                incoming.visibility = View.GONE
                                incoming.translationX = 0f
                                outgoing.translationX = 0f
                            } else {
                                val inCancelEnd = if (side == -1) -screenW else screenW
                                incoming.animate().translationX(inCancelEnd).setDuration(160L).setInterpolator(DecelerateInterpolator())
                                    .withEndAction {
                                        incoming.visibility = View.GONE
                                        incoming.translationX = 0f
                                    }.start()
                                outgoing.animate().translationX(0f).setDuration(160L).start()
                            }
                        }
                        return true
                    }
                    edgeSwipeSide = 0
                }
            }
        }

        if (!PrefsManager.isHoldPageNavEnabled(this)) {
            if (::tvHoldNavToast.isInitialized && tvHoldNavToast.visibility == View.VISIBLE) {
                tvHoldNavToast.visibility = View.GONE
            }
            return super.dispatchTouchEvent(ev)
        }
        val x = ev.rawX
        val y = ev.rawY
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                clearHoldNavState(hideImmediately = true)
                if (canStartHoldNavAt(x, y)) {
                    holdNavDownX = x
                    holdNavDownY = y
                    holdNavPending = true
                    mainHandler.postDelayed(holdNavRunnable, 380L)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (holdNavActive) {
                    return true
                }
                if (holdNavPending) {
                    val dist = kotlin.math.hypot((x - holdNavDownX).toDouble(), (y - holdNavDownY).toDouble())
                    if (dist > dp(14)) {
                        holdNavPending = false
                        mainHandler.removeCallbacks(holdNavRunnable)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasActive = holdNavActive
                clearHoldNavState(hideImmediately = !wasActive)
                if (wasActive) {
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun canStartHoldNavAt(rawX: Float, rawY: Float): Boolean = false
    private fun canStartHoldNavAtLegacy(rawX: Float, rawY: Float): Boolean {
        // Never interrupt overlays, open EPUB reading, dock, fast-scroll, bubbles, or text inputs
        if (redDotScrim.visibility == View.VISIBLE) return false
        if (overlayAlphabetGrid.visibility == View.VISIBLE) return false
        if (activeTab == TAB_BOOKS && (openBookParsed != null || gbPlayerContainer.visibility == View.VISIBLE)) return false

        val excludedViews = listOf<View>(
            bottomDockBar,
            fastScrollApps,
            appSearchBox,
            collInputBar,
            contactSearchBox,
            homeFavDockContainer,
            watchBubblesView,
            homeActiveFramesContainer,
            musicShortcutBar,
            tvKpopPhotoCaption,
            homeFitnessBar
        )
        val loc = IntArray(2)
        for (v in excludedViews) {
            if (v.visibility != View.VISIBLE || !v.isShown) continue
            v.getLocationOnScreen(loc)
            if (rawX >= loc[0] && rawX <= loc[0] + v.width &&
                rawY >= loc[1] && rawY <= loc[1] + v.height
            ) {
                return false
            }
        }
        return true
    }

    private fun buildHoldPageCycle(): List<Pair<Int, String>> {
        val cycle = mutableListOf<Pair<Int, String>>()
        val order = PrefsManager.getDockOrder(this)
        for (key in order) {
            when (key) {
                "home" -> cycle.add(TAB_SPRINGBOARD to "Accueil")
                "apps" -> cycle.add(TAB_APPS to "Applications")
                "collections" -> cycle.add(TAB_COLLECTIONS to "Actualités · Sport")
                "books" -> cycle.add(TAB_BOOKS to "Livres · Jeux")
            }
        }
        if (cycle.isEmpty()) {
            cycle.add(TAB_SPRINGBOARD to "Accueil")
        }
        return cycle
    }

    private fun advanceToNextPageByHold() {
        val cycle = buildHoldPageCycle()
        val curIdx = cycle.indexOfFirst { it.first == activeTab }
        val next = cycle[(curIdx + 1) % cycle.size]
        vibrateSoft()
        showTab(next.first)
        mainHandler.removeCallbacks(hideHoldToastRunnable)
        tvHoldNavToast.text = "→ ${next.second}"
        tvHoldNavToast.visibility = View.VISIBLE
        // Failsafe auto-hide so the indicator pill can NEVER stay stuck even if a dialog or gesture intercepts ACTION_UP
        mainHandler.postDelayed(hideHoldToastRunnable, 950L)
    }

    // ==================== SAFE DIALOG HELPER (NEVER CLIPS BOTTOM BUTTONS) ====================

    private fun showCameraHaloSettings() {
        val enabled = PrefsManager.isCameraHaloEnabled(this)
        val overlayOk = HaloOverlay.canShow(this)
        val items = arrayOf(
            "Halo caméra : ${if (enabled) "Activé" else "Désactivé"}",
            "Couleur : ${PrefsManager.HALO_COLOR_LABELS[PrefsManager.getCameraHaloColorIdx(this)]}",
            "Durée : ${PrefsManager.HALO_DURATION_LABELS[PrefsManager.getCameraHaloDurationIdx(this)]}",
            "Réveiller l'écran en veille : ${if (PrefsManager.isCameraHaloWake(this)) "Oui" else "Non"}",
            if (overlayOk) "Superposition : autorisée" else "Autoriser la superposition (nécessaire)",
            "Tester le halo"
        )
        AlertDialog.Builder(this)
            .setTitle("Halo caméra (notifications)")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> { PrefsManager.setCameraHaloEnabled(this, !enabled); renderSettingsTexts(); showCameraHaloSettings() }
                    1 -> AlertDialog.Builder(this)
                        .setTitle("Couleur du halo")
                        .setSingleChoiceItems(PrefsManager.HALO_COLOR_LABELS,
                            PrefsManager.getCameraHaloColorIdx(this)) { d, i ->
                            PrefsManager.setCameraHaloColorIdx(this, i)
                            d.dismiss(); renderSettingsTexts(); HaloOverlay.show(this)
                        }
                        .setNegativeButton("Fermer", null)
                        .showSafely()
                    2 -> AlertDialog.Builder(this)
                        .setTitle("Durée du halo")
                        .setSingleChoiceItems(PrefsManager.HALO_DURATION_LABELS,
                            PrefsManager.getCameraHaloDurationIdx(this)) { d, i ->
                            PrefsManager.setCameraHaloDurationIdx(this, i)
                            d.dismiss(); renderSettingsTexts()
                        }
                        .setNegativeButton("Fermer", null)
                        .showSafely()
                    3 -> { PrefsManager.setCameraHaloWake(this, !PrefsManager.isCameraHaloWake(this)); showCameraHaloSettings() }
                    4 -> if (!overlayOk) {
                        try {
                            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")))
                        } catch (_: Exception) {
                            try { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) } catch (_: Exception) {}
                        }
                    }
                    5 -> if (overlayOk) HaloOverlay.show(this)
                        else Toast.makeText(this,
                            "Autorise d'abord la superposition pour voir le halo",
                            Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Fermer", null)
            .showSafely()
    }

    private fun AlertDialog.Builder.showSafely(): AlertDialog {
        val dialog = this.create()
        dialog.show()
        dialog.window?.decorView?.let { applyEinkGrayscaleLayer(it) }
        // Modèle grande fenêtre (Réglages rapides) pour tous les sous-menus :
        // pleine largeur, hauteur adaptée, tout visible sans défilement interne.
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(palette.bg)
            if (palette.strokeWidthPx > 0) setStroke(palette.strokeWidthPx, palette.border)
        })
        for (which in listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) {
            dialog.getButton(which)?.setTextColor(palette.accent)
        }
        dialog.findViewById<TextView>(android.R.id.title)?.apply {
            setTextColor(palette.textPrimary)
            typeface = palette.typefaceBold
        }
        dialog.findViewById<TextView>(android.R.id.message)?.setTextColor(palette.textPrimary)
        val dm = resources.displayMetrics
        val dialogW = (dm.widthPixels * 0.96f).toInt()
        val maxDialogH = (dm.heightPixels * 0.94f).toInt()
        dialog.window?.let { w ->
            w.setLayout(dialogW, WindowManager.LayoutParams.WRAP_CONTENT)
            w.decorView.post {
                val lv = dialog.listView
                if (lv != null && lv.adapter != null) {
                    // Lignes modèle Réglages rapides : libellé à gauche,
                    // chevron › aligné à droite, coche si choix actif.
                    val orig = lv.adapter
                    val labels = (0 until orig.count).map { orig.getItem(it)?.toString() ?: "" }
                    val checkedPos = (0 until orig.count).filter { lv.isItemChecked(it) }
                    val choiceMode = lv.choiceMode
                    lv.adapter = object : android.widget.ArrayAdapter<String>(
                        this@MainActivity, android.R.layout.simple_list_item_1, labels) {
                        override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                            val row = LinearLayout(this@MainActivity).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = android.view.Gravity.CENTER_VERTICAL
                                setPadding(dp(20), dp(8), dp(20), dp(8))
                                minimumHeight = dp(52)
                            }
                            val isChecked = lv.isItemChecked(position)
                            if (choiceMode != android.widget.AbsListView.CHOICE_MODE_NONE) {
                                row.addView(TextView(this@MainActivity).apply {
                                    text = if (isChecked) "●" else "○"
                                    setTextColor(if (isChecked) palette.accent else palette.textSecondary)
                                    textSize = 15f
                                    setPadding(0, 0, dp(14), 0)
                                })
                            }
                            row.addView(TextView(this@MainActivity).apply {
                                text = labels[position]
                                setTextColor(palette.textPrimary)
                                typeface = if (isChecked) palette.typefaceBold else palette.typeface
                                textSize = if (labels.size > 12) 15f else 17f
                            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                            row.addView(TextView(this@MainActivity).apply {
                                text = "›"
                                setTextColor(palette.textSecondary)
                                typeface = palette.typeface
                                textSize = 20f
                            })
                            return row
                        }
                    }
                    checkedPos.forEach { lv.setItemChecked(it, true) }
                }
                if (lv != null) {
                    // Filets accent et lignes compactes selon le nombre d'entrées,
                    // pour que tout tienne sans scroller dans la fenêtre.
                    lv.divider = android.graphics.drawable.ColorDrawable(palette.border)
                    lv.dividerHeight = dp(1)
                    val count = lv.adapter?.count ?: 0
                    val avail = (dm.heightPixels * 0.78f).toInt()
                    val rowH = if (count > 0) minOf(dp(56), maxOf(dp(36), avail / count)) else dp(56)
                    for (i in 0 until lv.childCount) {
                        val child = lv.getChildAt(i)
                        child.minimumHeight = rowH
                        child.setPadding(dp(20), dp(6), dp(20), dp(6))
                        if (child is TextView) {
                            child.setTextColor(palette.textPrimary)
                            child.typeface = palette.typeface
                            child.textSize = if (count > 12) 15f else 17f
                            child.gravity = android.view.Gravity.CENTER_VERTICAL
                        }
                    }
                    val lp = lv.layoutParams
                    lp.height = if (count > 0) minOf(avail, count * rowH + count * dp(1)) else lp.height
                    lv.layoutParams = lp
                    lv.isVerticalScrollBarEnabled = false
                }
                w.decorView.post {
                    if (w.decorView.height > maxDialogH) {
                        w.setLayout(dialogW, maxDialogH)
                    }
                }
            }
        }
        return dialog
    }

    // ==================== VOLUME KEYS FOR EPUB READING ====================

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (handleGbHardwareKey(keyCode, true)) return true
        if (shouldInterceptVolumeKeysForEpub() && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                epubGoNext()
            } else {
                epubGoPrev()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (handleGbHardwareKey(keyCode, false)) return true
        if (shouldInterceptVolumeKeysForEpub() && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun shouldInterceptVolumeKeysForEpub(): Boolean {
        return activeTab == TAB_BOOKS &&
            bookReaderContainer.visibility == View.VISIBLE &&
            openBookParsed != null && !ttsPlaying &&
            PrefsManager.isEpubVolumeTurn(this)
    }

    private fun setupImmersiveInsetsListener() {
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            lastCutoutTopPx = cutout.top
            lastImeBottomPx = ime.bottom
            lastCutoutLeftInsetPx = cutout.left
            lastCutoutRightInsetPx = cutout.right

            var centerHoleW = 0
            val dc = insets.displayCutout
            if (dc != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val screenW = resources.displayMetrics.widthPixels
                for (r in dc.boundingRects) {
                    if (r.top < dp(60) && r.height() > 0) {
                        val cx = r.centerX()
                        if (cx in (screenW / 3)..(screenW * 2 / 3)) {
                            centerHoleW = maxOf(centerHoleW, r.width() + dp(14))
                        } else if (cx < screenW / 3) {
                            lastCutoutLeftInsetPx = maxOf(lastCutoutLeftInsetPx, r.right + dp(6))
                        } else {
                            lastCutoutRightInsetPx = maxOf(lastCutoutRightInsetPx, (screenW - r.left) + dp(6))
                        }
                    }
                }
            }
            lastCutoutCenterWidthPx = if (lastCutoutTopPx > 0 && centerHoleW == 0 && lastCutoutLeftInsetPx == 0 && lastCutoutRightInsetPx == 0) {
                dp(44)
            } else {
                centerHoleW
            }

            applyCutoutAwareLayout()
            insets
        }
    }

    private fun effectiveTopCameraInsetPx(): Int {
        val immersive = PrefsManager.isImmersiveFullscreen(this)
        if (!immersive) return 0
        val cutoutBase = maxOf(lastCutoutTopPx, if (lastCutoutCenterWidthPx > 0) dp(24) else 0)
        return if (cutoutBase > 0) cutoutBase else dp(8)
    }

    private var headerRetries = 0

    private fun applyCutoutAwareLayout() {
        val immersive = PrefsManager.isImmersiveFullscreen(this)
        val inGbPlayer = activeTab == TAB_BOOKS && activeBooksSub == BOOKS_SUB_GB && gbCore != null
        val inReader = activeTab == TAB_BOOKS && ((activeBooksSub == BOOKS_SUB_EPUB && openBookMeta != null && openBookParsed != null) || inGbPlayer)

        // le contenu commence tout en haut : les en-têtes contournent la caméra
        val uniformTop = if (immersive) dp(2) else 0
        mainForegroundColumn.setPadding(0, uniformTop, 0, if (immersive) lastImeBottomPx else 0)

        pageSpringboard.setPadding(dp(4), 0, dp(4), dp(72))
        pageApps.setPadding(dp(4), 0, dp(4), dp(8))
        pageCollections.setPadding(dp(4), 0, dp(4), dp(8))
        pageSettings.setPadding(dp(6), 0, dp(6), dp(72))
        pageContacts.setPadding(dp(4), 0, dp(4), dp(8))
        if (::bookLibraryContainer.isInitialized) {
            bookLibraryContainer.setPadding(dp(4), 0, dp(4), dp(8))
        }
        val bandHeight = if (immersive) maxOf(lastCutoutTopPx, dp(40)) else 0
        val headerViews = listOf(R.id.tvClock, R.id.tvBatteryHome, R.id.tvDate, R.id.tvSaintOfDay)
            .map { findViewById<View>(it) }
        var headerHeight = 0
        val overlayH = chromeTopOverlay?.height ?: 0
        if (immersive && overlayH > 0) {
            headerHeight = overlayH + dp(4)
        } else if (immersive) {
            var current: View = headerViews[2]
            var bottom = current.height
            while (current !== pageSpringboard) {
                bottom += current.top
                current = current.parent as? View ?: break
            }
            headerHeight = if (headerViews[2].height > 0) bottom + dp(8) else bandHeight + dp(36)
        }
        chromeHeaderHeightPx = headerHeight
        headerPages = listOf(pageApps, pageCollections, pageBooks, pageSettings, pageContacts, pageHub, pageActiveFrames)
        // Hub et multitâche : leurs boutons montent à droite de l'heure, sans marge au-dessus
        HubOverlay.headerHeight = headerHeight
        val bands = mutableListOf<CameraBand>()
        for (page in headerPages) {
            val show = immersive && !(page === pageBooks && inReader)
            val own = page === pageHub || page === pageActiveFrames
            // Espace du haut anime avec l'heure : quand elle s'efface, le
            // contenu remonte jusqu'en haut, sans bande sombre vide.
            page.setPadding(page.paddingLeft,
                if (show && !own) (headerHeight * (1f - chromeProgress)).toInt() else 0,
                page.paddingRight, page.paddingBottom)
            page.foreground = if (show) {
                CameraBand(pageSpringboard, headerViews).also { band ->
                    band.chromeAlpha = 1f - chromeProgress
                    band.chromeOffsetY = -chromeProgress * ((chromeTopOverlay?.height ?: dp(96)) + dp(20)).toFloat()
                    bands.add(band)
                }
            } else null
        }
        cameraBands = bands
        if (::bottomDockBar.isInitialized && bottomDockBar.parent === rootContainer) {
            val lp = bottomDockBar.layoutParams as? FrameLayout.LayoutParams
            if (lp != null && lp.bottomMargin != lastImeBottomPx) {
                lp.bottomMargin = lastImeBottomPx
                bottomDockBar.layoutParams = lp
            }
            val dlp = bottomDivider.layoutParams as? FrameLayout.LayoutParams
            if (dlp != null && dlp.bottomMargin != dp(56) + lastImeBottomPx) {
                dlp.bottomMargin = dp(56) + lastImeBottomPx
                bottomDivider.layoutParams = dlp
            }
        }
        // Rangée du bouton Bulles/Cartes : centrée dans la bande d'en-tête,
        // à droite de l'heure. Le titre vit désormais sous cette rangée, donc
        // plus de padding géant qui décalait le bouton par les baselines.
        if (::btnAfModeToggle.isInitialized) {
            (btnAfModeToggle.parent as? android.widget.LinearLayout)?.let { row ->
                row.setBaselineAligned(false)
                // Hauteur reelle de la rangee (pas seulement minimumHeight) :
                // les enfants de 30dp et les paddings gardaient une bande
                // sombre au niveau de la camera quand l'heure s'effacait.
                // A progression 1, hauteur 0 : les cartes touchent le bord.
                if (immersive && headerHeight > 0) {
                    val lp = row.layoutParams
                    lp.height = (headerHeight * (1f - chromeProgress)).toInt()
                    row.layoutParams = lp
                    row.alpha = 1f - chromeProgress
                    row.setPadding(row.paddingLeft, 0, row.paddingRight, 0)
                } else {
                    val lp = row.layoutParams
                    lp.height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                    row.layoutParams = lp
                    row.alpha = 1f
                }
                row.minimumHeight = 0
                row.gravity = android.view.Gravity.CENTER_VERTICAL
            }
        }
        if (::tvActiveFramesPageTitle.isInitialized) {
            tvActiveFramesPageTitle.setPadding(dp(8), 0, dp(8), dp(6))
        }
        // l'accueil doit être mesuré avant de pouvoir être recopié
        if (immersive && headerViews[2].height == 0 && headerRetries < 3) {
            headerRetries++
            pageSpringboard.post { applyCutoutAwareLayout() }
        }
        mainHandler.removeCallbacks(headerTick)
        mainHandler.postDelayed(headerTick, 15_000L)
        renderHomeFavDock(true)
        // la première ligne de l'accueil et du lecteur occupe la bande : la suite passe sous la caméra
        homeCutoutTopBar.minimumHeight = bandHeight
        readerCutoutTopBar.minimumHeight = bandHeight
        if (activeTab == TAB_HUB && ::pageHub.isInitialized) {
            renderHubPage(animateDir = 0)
        }

        val spacerW = if (immersive) lastCutoutCenterWidthPx else dp(8)
        homeCutoutSpacer.layoutParams = (homeCutoutSpacer.layoutParams as LinearLayout.LayoutParams).apply {
            width = spacerW
        }
        homeCutoutTopBar.setPadding(
            dp(10) + (if (immersive) lastCutoutLeftInsetPx else 0),
            0,
            dp(10) + (if (immersive) lastCutoutRightInsetPx else 0),
            dp(2)
        )

        readerCutoutSpacer.layoutParams = (readerCutoutSpacer.layoutParams as LinearLayout.LayoutParams).apply {
            width = spacerW
        }
        readerCutoutTopBar.setPadding(
            dp(12) + (if (immersive) lastCutoutLeftInsetPx else 0),
            if (immersive && lastCutoutTopPx > 0) dp(2) else 0,
            dp(16) + (if (immersive) lastCutoutRightInsetPx else 0),
            dp(3)
        )
        gbCutoutSpacer.layoutParams = (gbCutoutSpacer.layoutParams as LinearLayout.LayoutParams).apply {
            width = spacerW
        }
        gbCutoutTopBar.setPadding(
            dp(12) + (if (immersive) lastCutoutLeftInsetPx else 0),
            if (immersive && lastCutoutTopPx > 0) dp(2) else 0,
            dp(16) + (if (immersive) lastCutoutRightInsetPx else 0),
            dp(4)
        )
        gbPlayerContainer.setPadding(0, dp(2), 0, if (immersive) dp(18) else dp(10))

        if (::redDotCard.isInitialized) {
            val lpCard = redDotCard.layoutParams as FrameLayout.LayoutParams
            lpCard.bottomMargin = dp(68) + lastImeBottomPx
            redDotCard.layoutParams = lpCard
        }
    }

    private fun updateTiltSensorState() {
        val homeBubblesActive = activeTab == TAB_SPRINGBOARD &&
            scrollWatchBubbles.visibility == View.VISIBLE &&
            !palette.isEInkMax
        val afBubblesActive = activeTab == TAB_ACTIVE_FRAMES && afShowBubbles
        val shouldRun = (homeBubblesActive || afBubblesActive) && tiltSensor != null
        if (shouldRun && !tiltRegistered) {
            try {
                sensorManager?.registerListener(tiltListener, tiltSensor, SensorManager.SENSOR_DELAY_GAME)
                tiltRegistered = true
            } catch (_: Exception) {}
        } else if (!shouldRun && tiltRegistered) {
            stopTiltSensor()
        }
    }


    // ==================== DAILY STEPS & INSTANT BIKE SPEED (GPS) ====================

    private fun hasActivityRecognitionPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun updateStepSensorState() {
        val sensor = stepCounterSensor ?: stepDetectorSensor
        val shouldRun = PrefsManager.isShowFitnessBar(this) &&
            sensor != null &&
            hasActivityRecognitionPermission()
        if (shouldRun && !stepSensorRegistered) {
            try {
                sensorManager?.registerListener(stepSensorListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                stepSensorRegistered = true
            } catch (_: Exception) {}
        } else if (!shouldRun && stepSensorRegistered) {
            stopStepSensor()
        }
    }

    private fun stopStepSensor() {
        if (stepSensorRegistered) {
            try { sensorManager?.unregisterListener(stepSensorListener) } catch (_: Exception) {}
            stepSensorRegistered = false
        }
    }

    private fun formatStepsFr(count: Long): String {
        val s = count.toString()
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (i > 0 && (s.length - i) % 3 == 0) sb.append(' ')
            sb.append(s[i])
            i++
        }
        return sb.toString()
    }

    private fun onStepsClicked() {
        if (!stepSensorAvailable) {
            Toast.makeText(this, "Aucun capteur podomètre matériel détecté sur ce téléphone", Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasActivityRecognitionPermission() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), REQ_ACTIVITY_RECOGNITION)
            return
        }
        val steps = PrefsManager.getTodaySteps(this)
        val distKm = steps * 0.00075
        val sensorName = if (stepCounterSensor != null) "Compteur matériel" else "Détecteur de pas"
        val msg = "Pas aujourd'hui : ${formatStepsFr(steps)}\n" +
            "Distance estimée : ~${String.format(Locale.FRANCE, "%.2f", distKm)} km\n" +
            "Capteur : $sensorName\n\n" +
            "Astuce : le décompte démarre à l'installation / au début de journée et conserve le total même en cas de redémarrage."
        AlertDialog.Builder(this)
            .setTitle("Podomètre du jour")
            .setMessage(msg)
            .setPositiveButton("OK", null)
            .setNeutralButton("Réinitialiser") { _, _ ->
                PrefsManager.resetTodaySteps(this)
                todayStepsCount = 0L
                updateFitnessBarUi()
                Toast.makeText(this, "Compteur de pas remis à zéro", Toast.LENGTH_SHORT).show()
            }
            .showSafely()
    }

    private fun toggleBikeSpeedGps() {
        if (!hasLocationPermission()) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                REQ_LOCATION_SPEED
            )
            return
        }
        if (bikeSpeedActive) {
            stopBikeSpeedGps(clearToggle = true)
            updateFitnessBarUi()
            Toast.makeText(this, "Compteur vitesse vélo arrêté", Toast.LENGTH_SHORT).show()
            return
        }
        val lm = locationManager ?: run {
            Toast.makeText(this, "GPS indisponible sur cet appareil", Toast.LENGTH_SHORT).show()
            return
        }
        val gpsEnabled = try { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) } catch (_: Exception) { false }
        if (!gpsEnabled) {
            Toast.makeText(this, "Activez la localisation / GPS pour mesurer la vitesse", Toast.LENGTH_LONG).show()
            try { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Exception) {}
            return
        }
        startBikeSpeedGps()
    }

    @SuppressLint("MissingPermission")
    private fun startBikeSpeedGps() {
        val lm = locationManager ?: return
        if (!hasLocationPermission()) return
        try {
            lastSpeedLocation = null
            currentBikeSpeedKmh = null
            bikeSpeedActive = true
            if (!bikeSpeedRegistered) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 800L, 0f, bikeLocationListener, Looper.getMainLooper())
                bikeSpeedRegistered = true
            }
            updateBikeSpeedKeepScreenOn()
            updateFitnessBarUi()
            Toast.makeText(this, "Compteur GPS actif (en extérieur pour la vitesse vélo)", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            bikeSpeedActive = false
            bikeSpeedRegistered = false
            updateBikeSpeedKeepScreenOn()
            Toast.makeText(this, "Impossible de démarrer le GPS", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopBikeSpeedGps(clearToggle: Boolean) {
        if (bikeSpeedRegistered) {
            try { locationManager?.removeUpdates(bikeLocationListener) } catch (_: Exception) {}
            bikeSpeedRegistered = false
        }
        if (clearToggle) {
            bikeSpeedActive = false
            currentBikeSpeedKmh = null
            lastSpeedLocation = null
        }
        updateBikeSpeedKeepScreenOn()
    }

    private fun updateBikeSpeedKeepScreenOn() {
        val keepOn = bikeSpeedActive && activeTab == TAB_SPRINGBOARD
        if (keepOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun showBikeSpeedInfoDialog() {
        val curStr = currentBikeSpeedKmh?.let { String.format(Locale.FRANCE, "%.1f km/h", it) } ?: "-- km/h"
        val maxStr = String.format(Locale.FRANCE, "%.1f km/h", maxBikeSpeedKmh)
        val status = if (bikeSpeedActive) "Actif (écran maintenu allumé sur l'accueil)" else "En pause (appuyer pour démarrer)"
        AlertDialog.Builder(this)
            .setTitle("Vitesse instantanée vélo (GPS)")
            .setMessage("État : $status\nVitesse actuelle : $curStr\nPointe max session : $maxStr")
            .setPositiveButton("OK", null)
            .setNeutralButton("Reset max") { _, _ ->
                maxBikeSpeedKmh = 0f
                Toast.makeText(this, "Vitesse max remise à zéro", Toast.LENGTH_SHORT).show()
            }
            .showSafely()
    }

    private fun updateFitnessBarUi() {
        if (!::homeFitnessBar.isInitialized) return
        if (!PrefsManager.isShowFitnessBar(this)) {
            homeFitnessBar.visibility = View.GONE
            return
        }

        tvStepsCount.text = when {
            !stepSensorAvailable -> "Pas : N/D"
            !hasActivityRecognitionPermission() -> "Pas : Autoriser"
            else -> "Pas : ${formatStepsFr(todayStepsCount)}"
        }

        btnBikeSpeed.text = when {
            !hasLocationPermission() -> "Vélo : GPS"
            !bikeSpeedActive -> "Vélo : -- km/h"
            currentBikeSpeedKmh == null -> "Vélo : GPS…"
            else -> "Vélo : ${String.format(Locale.FRANCE, "%.1f", currentBikeSpeedKmh)} km/h"
        }

        btnBikeSpeed.setTextColor(if (bikeSpeedActive) palette.accent else palette.textPrimary)
    }

    private fun stopTiltSensor() {
        if (tiltRegistered) {
            try { sensorManager?.unregisterListener(tiltListener) } catch (_: Exception) {}
            tiltRegistered = false
        }
    }

    private fun enableImmersiveFullscreen() {
        val immersive = PrefsManager.isImmersiveFullscreen(this)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !palette.isDark
        controller.isAppearanceLightNavigationBars = !palette.isDark

        if (immersive) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
            }
            controller.show(WindowInsetsCompat.Type.systemBars())
            mainForegroundColumn.setPadding(0, 0, 0, 0)
        }
        ViewCompat.requestApplyInsets(rootContainer)
    }

    // ==================== VIEW BINDING ====================

    private fun bindViews() {
        rootContainer = findViewById(R.id.rootContainer)
        mainForegroundColumn = findViewById(R.id.mainForegroundColumn)
        setupImmersiveInsetsListener()
        ivWallpaper = findViewById(R.id.ivWallpaper)
        vWallpaperScrim = findViewById(R.id.vWallpaperScrim)
        matrixRainView = findViewById(R.id.matrixRainView)
        cyberpunkBgView = findViewById(R.id.cyberpunkBgView)
        themeArtBgView = findViewById(R.id.themeArtBgView)

        pageSpringboard = findViewById(R.id.pageSpringboard)
        pageApps = findViewById(R.id.pageApps)
        pageCollections = findViewById(R.id.pageCollections)
        pageBooks = findViewById(R.id.pageBooks)
        pageSettings = findViewById(R.id.pageSettings)
        pageContacts = findViewById(R.id.pageContacts)
        pageHub = findViewById(R.id.pageHub)
        homeActiveFramesContainer = findViewById(R.id.homeActiveFramesContainer)

        tvClock = findViewById(R.id.tvClock)
        tvDate = findViewById(R.id.tvDate)
        tvBatteryHome = findViewById(R.id.tvBatteryHome)
        homeCutoutTopBar = findViewById(R.id.homeCutoutTopBar)
        homeCutoutSpacer = findViewById(R.id.homeCutoutSpacer)
        tvSaintOfDay = findViewById(R.id.tvSaintOfDay)
        tvNextCalendarEvent = findViewById(R.id.tvNextCalendarEvent)
        weatherBox = findViewById(R.id.weatherBox)
        tvWeatherIcon = findViewById(R.id.tvWeatherIcon)
        tvWeatherTemp = findViewById(R.id.tvWeatherTemp)
        tvWeatherCity = findViewById(R.id.tvWeatherCity)

        homeAiContainer = findViewById(R.id.homeAiContainer)
        etHomeAiQuestion = findViewById(R.id.etHomeAiQuestion)
        btnHomeAiSend = findViewById(R.id.btnHomeAiSend)
        btnHomeAiPinned = findViewById(R.id.btnHomeAiPinned)
        fun submitHomeAiQuestion() {
            val question = etHomeAiQuestion.text.toString().trim()
            etHomeAiQuestion.setText("")
            etHomeAiQuestion.clearFocus()
            showGeminiWindow(question)
        }
        btnHomeAiSend.setOnClickListener { vibrateSoft(); submitHomeAiQuestion() }
        btnHomeAiPinned.setOnClickListener { vibrateSoft(); showGeminiWindow(startPinned = true) }
        etHomeAiQuestion.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                actionId == EditorInfo.IME_ACTION_SEARCH) {
                submitHomeAiQuestion(); true
            } else false
        }
        musicShortcutBar = findViewById(R.id.musicShortcutBar)
        musicThumbFrame = findViewById(R.id.musicThumbFrame)
        ivMusicThumb = findViewById(R.id.ivMusicThumb)
        musicInfoBox = findViewById(R.id.musicInfoBox)
        btnMusicOpen = findViewById(R.id.btnMusicOpen)
        tvMusicSub = findViewById(R.id.tvMusicSub)
        musicThumbFrame.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(8).toFloat())
            }
        }
        musicThumbFrame.clipToOutline = true
        btnMusicPrev = findViewById(R.id.btnMusicPrev)
        btnMusicPlayPause = findViewById(R.id.btnMusicPlayPause)
        btnMusicNext = findViewById(R.id.btnMusicNext)

        dailyWisdomCard = findViewById(R.id.dailyWisdomCard)
        tvQuoteText = findViewById(R.id.tvQuoteText)
        tvQuoteAuthor = findViewById(R.id.tvQuoteAuthor)
        wisdomDivider = findViewById(R.id.wisdomDivider)
        tvHoroscopeHeader = findViewById(R.id.tvHoroscopeHeader)
        tvHoroscopeSign = findViewById(R.id.tvHoroscopeSign)
        tvHoroscopePreview = findViewById(R.id.tvHoroscopePreview)
        homeFitnessBar = findViewById(R.id.homeFitnessBar)
        tvStepsCount = findViewById(R.id.tvStepsCount)
        fitnessDivider = findViewById(R.id.fitnessDivider); fitnessDivider.visibility = View.GONE
        btnBikeSpeed = findViewById(R.id.btnBikeSpeed)

        scrollWatchBubbles = findViewById(R.id.scrollWatchBubbles)
        watchBubblesView = findViewById(R.id.watchBubblesView)
        tvKpopPhotoCaption = findViewById(R.id.tvKpopPhotoCaption)
        homeFavDockContainer = findViewById(R.id.homeFavDockContainer)
        tvKpopPhotoCaption.setOnClickListener {
            vibrateSoft()
            loadNextKpopPhotoAsync(advance = true, notifyUser = true)
        }
        tvKpopPhotoCaption.setOnLongClickListener {
            vibrateSoft()
            showKpopPhotosSettingsDialog()
            true
        }

        chipAppAll = findViewById(R.id.chipAppAll)
        chipAppFreq = findViewById(R.id.chipAppFreq)
        chipAppPersonal = findViewById(R.id.chipAppPersonal)
        chipAppWork = findViewById(R.id.chipAppWork)
        btnAppLayoutToggle = findViewById(R.id.btnAppLayoutToggle)
        btnAppAlphaJump = findViewById(R.id.btnAppAlphaJump)
        rvApps = findViewById(R.id.rvApps)
        fastScrollApps = findViewById(R.id.fastScrollApps)
        tvFastScrollPopup = findViewById(R.id.tvFastScrollPopup)
        appsPagedContainer = findViewById(R.id.appsPagedContainer)
        vpAppsPages = findViewById(R.id.vpAppsPages)
        tvAppsPageIndicator = findViewById(R.id.tvAppsPageIndicator)
        appSearchBox = findViewById(R.id.appSearchBox)
        etAppFilter = findViewById(R.id.etAppFilter)
        btnClearAppFilter = findViewById(R.id.btnClearAppFilter)
        appsContentArea = findViewById(R.id.appsContentArea)
        appsSmartSection = findViewById(R.id.appsSmartSection)
        tvAppsSmartHeader = findViewById(R.id.tvAppsSmartHeader)
        rvAppSmartActions = findViewById(R.id.rvAppSmartActions)

        subNotes = findViewById(R.id.subNotes)
        subNews = findViewById(R.id.subNews)
        subSport = findViewById(R.id.subSport)
        sportsContentContainer = findViewById(R.id.sportsContentContainer)
        btnCollHelper = findViewById(R.id.btnCollHelper)
        rvCollections = findViewById(R.id.rvCollections)
        collInputBar = findViewById(R.id.collInputBar)
        etCollInput = findViewById(R.id.etCollInput)
        btnCollAdd = findViewById(R.id.btnCollAdd)

        btnContactsBack = findViewById(R.id.btnContactsBack)
        tvContactsTitle = findViewById(R.id.tvContactsTitle)
        btnContactsAlphaJump = findViewById(R.id.btnContactsAlphaJump)
        rvContacts = findViewById(R.id.rvContacts)
        contactSearchBox = findViewById(R.id.contactSearchBox)
        etContactFilter = findViewById(R.id.etContactFilter)
        btnClearContactFilter = findViewById(R.id.btnClearContactFilter)

        bookLibraryContainer = findViewById(R.id.bookLibraryContainer)
        tvBooksHeader = findViewById(R.id.tvBooksHeader)
        readingStatsCard = findViewById(R.id.readingStatsCard)
        tvReadingStatsTitle = findViewById(R.id.tvReadingStatsTitle)
        tvReadingStatsBody = findViewById(R.id.tvReadingStatsBody)
        tvBooksEmpty = findViewById(R.id.tvBooksEmpty)
        rvBookLibrary = findViewById(R.id.rvBookLibrary)
        btnImportEpub = findViewById(R.id.btnImportEpub)
        subBooksFromBooks = findViewById(R.id.subBooksFromBooks)
        subGbFromBooks = findViewById(R.id.subGbFromBooks)
        gbLibraryContainer = findViewById(R.id.gbLibraryContainer)
        tvGbHeader = findViewById(R.id.tvGbHeader)
        btnConfigEmulators = findViewById(R.id.btnConfigEmulators)
        hsvGameConsoleFilters = findViewById(R.id.hsvGameConsoleFilters)
        llGameConsoleFilters = findViewById(R.id.llGameConsoleFilters)
        tvGbEmpty = findViewById(R.id.tvGbEmpty)
        rvGbLibrary = findViewById(R.id.rvGbLibrary)
        btnImportGbRom = findViewById(R.id.btnImportGbRom)
        subBooksFromGb = findViewById(R.id.subBooksFromGb)
        subGbFromGb = findViewById(R.id.subGbFromGb)
        gbPlayerContainer = findViewById(R.id.gbPlayerContainer)
        gbCutoutTopBar = findViewById(R.id.gbCutoutTopBar)
        gbCutoutSpacer = findViewById(R.id.gbCutoutSpacer)
        btnGbBack = findViewById(R.id.btnGbBack)
        tvGbTitle = findViewById(R.id.tvGbTitle)
        tvGbClock = findViewById(R.id.tvGbClock)
        gbScreenView = findViewById(R.id.gbScreenView)
        btnGbSaveState = findViewById(R.id.btnGbSaveState)
        btnGbLoadState = findViewById(R.id.btnGbLoadState)
        btnGbPalette = findViewById(R.id.btnGbPalette)
        btnGbMute = findViewById(R.id.btnGbMute)
        btnGbReset = findViewById(R.id.btnGbReset)
        gbDpadView = findViewById(R.id.gbDpadView)
        btnGbB = findViewById(R.id.btnGbB)
        btnGbA = findViewById(R.id.btnGbA)
        btnGbSelect = findViewById(R.id.btnGbSelect)
        btnGbStart = findViewById(R.id.btnGbStart)
        bookReaderContainer = findViewById(R.id.bookReaderContainer)
        btnBackToLibrary = findViewById(R.id.btnBackToLibrary)
        tvReaderTitle = findViewById(R.id.tvReaderTitle)
        tvReaderClock = findViewById(R.id.tvReaderClock)
        readerCutoutTopBar = findViewById(R.id.readerCutoutTopBar)
        readerCutoutSpacer = findViewById(R.id.readerCutoutSpacer)
        btnReaderModeToggle = findViewById(R.id.btnReaderModeToggle)
        btnReaderChapters = findViewById(R.id.btnReaderChapters)
        readerDivider = findViewById(R.id.readerDivider)
        rvReaderParagraphs = findViewById(R.id.rvReaderParagraphs)
        pagedReaderContainer = findViewById(R.id.pagedReaderContainer)
        tvPagedContent = findViewById(R.id.tvPagedContent)
        zonePagePrev = findViewById(R.id.zonePagePrev)
        zonePageMenu = findViewById(R.id.zonePageMenu)
        zonePageNext = findViewById(R.id.zonePageNext)
        readerToolbarPanel = findViewById(R.id.readerToolbarPanel)
        btnReaderTypography = findViewById(R.id.btnReaderTypography)
        readerThinFooter = findViewById(R.id.readerThinFooter)
        readerProgressTrack = findViewById(R.id.readerProgressTrack)
        readerProgressFill = findViewById(R.id.readerProgressFill)
        tvReaderMenuHint = findViewById(R.id.tvReaderMenuHint)
        btnChapterPrev = findViewById(R.id.btnChapterPrev)
        tvChapterProgress = findViewById(R.id.tvChapterProgress)
        btnChapterNext = findViewById(R.id.btnChapterNext)
        ttsControlBar = findViewById(R.id.ttsControlBar)
        btnTtsPrev = findViewById(R.id.btnTtsPrev)
        btnTtsPlayPause = findViewById(R.id.btnTtsPlayPause)
        btnTtsNext = findViewById(R.id.btnTtsNext)
        btnTtsSpeed = findViewById(R.id.btnTtsSpeed)
        btnTtsVoice = findViewById(R.id.btnTtsVoice)

        tvSetTitle = findViewById(R.id.tvSetTitle)
        btnSetTheme = findViewById(R.id.btnSetTheme)
        btnSetEInkMax = findViewById(R.id.btnSetEInkMax)
        btnSetFontStyle = findViewById(R.id.btnSetFontStyle)
        btnSetTextSize = findViewById(R.id.btnSetTextSize)
        btnSetFlatUi = findViewById(R.id.btnSetFlatUi)
        btnSetDockStyle = findViewById(R.id.btnSetDockStyle)
        btnSetDockOrder = findViewById(R.id.btnSetDockOrder)
        btnSetHoldPageNav = findViewById(R.id.btnSetHoldPageNav)
        btnSetImmersiveFullscreen = findViewById(R.id.btnSetImmersiveFullscreen)
        btnSetCameraPill = findViewById(R.id.btnSetCameraPill)
        btnSetCameraPill.setOnClickListener {
            val next = !PrefsManager.isCameraPillVisible(this)
            PrefsManager.setCameraPillVisible(this, next)
            vibrateSoft()
            applyThemeToUi()
            Toast.makeText(this, if (next) "Pastille caméra affichée" else "Pastille caméra masquée", Toast.LENGTH_SHORT).show()
        }
        findViewById<TextView>(R.id.btnSetCameraHalo).setOnClickListener {
            showCameraHaloSettings()
        }
        btnSetCustomAccent = findViewById(R.id.btnSetCustomAccent)
        btnSetCustomTextColor = findViewById(R.id.btnSetCustomTextColor)
        btnSetCustomBgColor = findViewById(R.id.btnSetCustomBgColor)
        btnSetWallpaperImage = findViewById(R.id.btnSetWallpaperImage)
        btnSetWallpaperBlur = findViewById(R.id.btnSetWallpaperBlur)
        btnSetThemeAnim = findViewById(R.id.btnSetThemeAnim)
        tvSetAppsHeader = findViewById(R.id.tvSetAppsHeader)
        btnSetAppLayout = findViewById(R.id.btnSetAppLayout)
        btnSetGridSize = findViewById(R.id.btnSetGridSize)
        btnSetShowIcons = findViewById(R.id.btnSetShowIcons)
        btnSetIconPack = findViewById(R.id.btnSetIconPack)
        btnSetHiddenApps = findViewById(R.id.btnSetHiddenApps)
        btnSetDotSide = findViewById(R.id.btnSetDotSide)
        btnSetSecondDot = findViewById(R.id.btnSetSecondDot)
        btnSetSecondDotApps = findViewById(R.id.btnSetSecondDotApps)
        btnSetMusicShortcut = findViewById(R.id.btnSetMusicShortcut)
        btnSetMusicApp = findViewById(R.id.btnSetMusicApp)
        btnSetRecentBubbles = findViewById(R.id.btnSetRecentBubbles)
        btnSetBubbleColor = findViewById(R.id.btnSetBubbleColor)
        btnSetHomeFavDock = findViewById(R.id.btnSetHomeFavDock)

        tvSportsHeader = findViewById(R.id.tvSportsHeader)
        tvSportsUpdated = findViewById(R.id.tvSportsUpdated)
        tvSportsEmpty = findViewById(R.id.tvSportsEmpty)
        rvSports = findViewById(R.id.rvSports)
        btnSportsDrawer = findViewById(R.id.btnSportsDrawer)
        llSportLeagues = findViewById(R.id.llSportLeagues)
        btnSportTopRefresh = findViewById(R.id.btnSportTopRefresh)
        sportsDrawerScrim = findViewById(R.id.sportsDrawerScrim)
        sportsDrawerPanel = findViewById(R.id.sportsDrawerPanel)
        tvSportsDrawerTitle = findViewById(R.id.tvSportsDrawerTitle)
        sportsDrawerList = findViewById(R.id.sportsDrawerList)
        tvSetReadingHeader = findViewById(R.id.tvSetReadingHeader)
        btnSetEpubMode = findViewById(R.id.btnSetEpubMode)
        btnSetEpubVolumeKeys = findViewById(R.id.btnSetEpubVolumeKeys)
        btnSetWeatherCity = findViewById(R.id.btnSetWeatherCity)
        btnSetZodiac = findViewById(R.id.btnSetZodiac)
        btnSetShowWisdom = findViewById(R.id.btnSetShowWisdom)
        btnSetShowFitness = findViewById(R.id.btnSetShowFitness)
        btnSetSearchEngine = findViewById(R.id.btnSetSearchEngine)
        btnSetRssFeeds = findViewById(R.id.btnSetRssFeeds)
        btnSetGeminiKey = findViewById(R.id.btnSetGeminiKey)
        tvSetSystemHeader = findViewById(R.id.tvSetSystemHeader)
        btnSetDefaultHome = findViewById(R.id.btnSetDefaultHome)
        btnOpenUsagePerm = findViewById(R.id.btnOpenUsagePerm)
        btnOpenNotifPerm = findViewById(R.id.btnOpenNotifPerm)
        btnOpenDisplaySettings = findViewById(R.id.btnOpenDisplaySettings)
        btnOpenTtsSettings = findViewById(R.id.btnOpenTtsSettings)
        btnCopyAdbEInk = findViewById(R.id.btnCopyAdbEInk)
        tvEInkSystemHint = findViewById(R.id.tvEInkSystemHint)

        bottomDivider = findViewById(R.id.bottomDivider)
        bottomDockBar = findViewById(R.id.bottomDockBar)
        pageActiveFrames = findViewById(R.id.pageActiveFrames)
        tvActiveFramesPageTitle = findViewById(R.id.tvActiveFramesPageTitle)
        btnAfModeToggle = findViewById(R.id.btnAfModeToggle)
        btnAfBubbleSize = findViewById(R.id.btnAfBubbleSize)
        afCardsHost = findViewById(R.id.afCardsHost)
        afBubblesView = findViewById(R.id.afBubblesView)
        dockCenterActions = findViewById(R.id.dockCenterActions)
        btnDockHome = findViewById(R.id.btnDockHome)
        ivDockHome = findViewById(R.id.ivDockHome)
        btnDockSearch = findViewById(R.id.btnDockSearch)
        tvDockSearch = findViewById(R.id.tvDockSearch)
        btnDockEInk = findViewById(R.id.btnDockEInk)
        tvDockEInk = findViewById(R.id.tvDockEInk)
        homeTarotWidget = findViewById(R.id.homeTarotWidget)
        universalSearchBox = findViewById(R.id.universalSearchBox)

        btnDockEInk.setOnClickListener {
            vibrateSoft()
            cycleEInkMode()
        }
        btnDockEInk.setOnLongClickListener {
            vibrateSoft()
            showEInkModePicker()
            true
        }

        btnDockHome.setOnClickListener {
            vibrateSoft()
            universalSearchOpen = false
            etUniversalSearch.setText("")
            if (::etAppFilter.isInitialized) etAppFilter.setText("")
            showTab(TAB_SPRINGBOARD)
            updateDockCenterMode()
        }
        btnDockSearch.setOnClickListener {
            vibrateSoft()
            universalSearchOpen = true
            updateDockCenterMode()
            openKeyboardFor(etUniversalSearch)
        }
        etUniversalSearch = findViewById(R.id.etUniversalSearch)
        btnClearUniversalSearch = findViewById(R.id.btnClearUniversalSearch)
        btnAddAppFolder = findViewById(R.id.btnAddAppFolder)
        btnSmartSortToggle = findViewById(R.id.btnSmartSortToggle)
        btnAppTextMode = findViewById(R.id.btnAppTextMode)
        btnAppTextMode.setOnClickListener {
            val next = !PrefsManager.isShowAppIcons(this)
            PrefsManager.setShowAppIcons(this, next)
            vibrateSoft()
            Toast.makeText(this, if (next) "Icônes affichées" else "Mode texte activé", Toast.LENGTH_SHORT).show()
            renderAppsList()
        }
        btnSmartSortToggle.setOnClickListener {
            val next = !PrefsManager.isSmartSort(this)
            PrefsManager.setSmartSort(this, next)
            vibrateSoft()
            Toast.makeText(this, if (next) "Tri intelligent activé" else "Tri alphabétique", Toast.LENGTH_SHORT).show()
            renderAppsList()
        }
        btnHomeRssPrev = findViewById(R.id.btnHomeRssPrev)
        btnHomeRssNext = findViewById(R.id.btnHomeRssNext)
        tvHomeRssHeader = findViewById(R.id.tvHomeRssHeader)
        tvHomeRssItem1 = findViewById(R.id.tvHomeRssItem1)
        tvHomeRssItem2 = findViewById(R.id.tvHomeRssItem2)
        btnHomeSportPrev = findViewById(R.id.btnHomeSportPrev)
        btnHomeSportNext = findViewById(R.id.btnHomeSportNext)
        tvHomeSportHeader = findViewById(R.id.tvHomeSportHeader)
        tvHomeSportItem1 = findViewById(R.id.tvHomeSportItem1)
        tvHomeSportItem2 = findViewById(R.id.tvHomeSportItem2)
        homeEpubCard = findViewById(R.id.homeEpubCard)
        tvHomeEpubTitle = findViewById(R.id.tvHomeEpubTitle)
        tvHomeEpubStats = findViewById(R.id.tvHomeEpubStats)
        btnHomeAddEpub = findViewById(R.id.btnHomeAddEpub)
        homeGamesCard = findViewById(R.id.homeGamesCard)
        tvHomeGamesTitle = findViewById(R.id.tvHomeGamesTitle)
        tvHomeGamesStats = findViewById(R.id.tvHomeGamesStats)
        btnHomeAddGame = findViewById(R.id.btnHomeAddGame)
        btnCollBackHome = findViewById(R.id.btnCollBackHome)
        btnBooksBackHome = findViewById(R.id.btnBooksBackHome)
        btnDockBackHome = findViewById(R.id.btnDockBackHome)
        afColsSelector = findViewById(R.id.afColsSelector)
        btnAfColS = findViewById(R.id.btnAfColS)
        btnAfColM = findViewById(R.id.btnAfColM)
        btnAfColL = findViewById(R.id.btnAfColL)
        btnAfColXL = findViewById(R.id.btnAfColXL)
        btnCameraFontSecret = findViewById(R.id.btnCameraFontSecret)
        fontSliderPanel = findViewById(R.id.fontSliderPanel)
        tvFontSliderLabel = findViewById(R.id.tvFontSliderLabel)
        seekGlobalFont = findViewById(R.id.seekGlobalFont)
        btnCloseFontSlider = findViewById(R.id.btnCloseFontSlider)
        hubSpacingSliderRow = findViewById(R.id.hubSpacingSliderRow)
        tvHubSpacingLabel = findViewById(R.id.tvHubSpacingLabel)
        seekHubSpacing = findViewById(R.id.seekHubSpacing)

        listOf(1 to btnAfColS, 2 to btnAfColM, 3 to btnAfColL, 4 to btnAfColXL).forEach { (cols, btn) ->
            btn.setOnClickListener {
                PrefsManager.setActiveFramesCols(this, cols)
                vibrateSoft()
                renderActiveFramesPage3()
            }
        }

        btnCameraFontSecret.setOnClickListener {
            vibrateSoft()
            val show = fontSliderPanel.visibility != View.VISIBLE
            if (show) {
                styleBox(fontSliderPanel, palette.surface, true, 16f)
                tvFontSliderLabel.setTextColor(palette.textPrimary)
                btnCloseFontSlider.setTextColor(palette.textPrimary)
                val curScale = PrefsManager.getTextScale(this)
                val prog = ((curScale - 0.75f) * 100f).toInt().coerceIn(0, 65)
                seekGlobalFont.progress = prog
                tvFontSliderLabel.text = "Police ${(curScale * 100).toInt()}%"
                updateHubSpacingSliderVisibility()
            }
            fontSliderPanel.visibility = if (show) View.VISIBLE else View.GONE
        }

        seekHubSpacing.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val idx = progress.coerceIn(0, PrefsManager.HUB_SPACING_LABELS.lastIndex)
                tvHubSpacingLabel.text = "Espace : ${PrefsManager.HUB_SPACING_LABELS[idx]}"
                if (fromUser && idx != PrefsManager.getHubSpacingMode(this@MainActivity)) {
                    PrefsManager.setHubSpacingMode(this@MainActivity, idx)
                    if (activeTab == TAB_HUB) renderHubPage(animateDir = 0)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        btnCloseFontSlider.setOnClickListener {
            fontSliderPanel.visibility = View.GONE
        }
        seekGlobalFont.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val scale = (0.75f + progress / 100f).coerceIn(0.75f, 1.40f)
                tvFontSliderLabel.text = "Police ${(scale * 100).toInt()}%"
                if (fromUser) {
                    PrefsManager.setCustomFontScale(this@MainActivity, scale)
                    palette = EInkController.buildPalette(this@MainActivity)
                    applyGlobalFontScaleRecursive(rootContainer, scale)
                    prepareTabViewContent(activeTab)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        btnDockBackHome.setOnClickListener {
            vibrateSoft()
            showTab(TAB_SPRINGBOARD)
        }

        btnHomeAddEpub.setOnClickListener {
            try {
                pickEpubLauncher.launch(arrayOf("application/epub+zip", "application/octet-stream", "*/*"))
            } catch (_: Exception) {
                Toast.makeText(this, "Sélecteur de fichiers indisponible", Toast.LENGTH_SHORT).show()
            }
        }
        btnHomeAddGame.setOnClickListener {
            try {
                pickGbRomLauncher.launch(arrayOf("application/octet-stream", "*/*"))
            } catch (_: Exception) {
                Toast.makeText(this, "Sélecteur de fichiers indisponible", Toast.LENGTH_SHORT).show()
            }
        }
        btnCollBackHome.setOnClickListener {
            vibrateSoft()
            showTab(TAB_SPRINGBOARD)
        }
        btnBooksBackHome.setOnClickListener {
            vibrateSoft()
            showTab(TAB_SPRINGBOARD)
        }

        btnAddAppFolder.visibility = View.GONE // dossiers retirés, tri intelligent uniquement
        btnHomeRssPrev.setOnClickListener {
            if (rssArticles.isNotEmpty()) {
                homeRssOffset = (homeRssOffset - 1 + rssArticles.size) % rssArticles.size
                renderHomeNewsAndSport()
            }
        }
        btnHomeRssNext.setOnClickListener {
            if (rssArticles.isNotEmpty()) {
                homeRssOffset = (homeRssOffset + 1) % rssArticles.size
                renderHomeNewsAndSport()
            }
        }
        btnHomeSportPrev.setOnClickListener {
            if (sportMatches.isNotEmpty()) {
                homeSportOffset = (homeSportOffset - 1 + sportMatches.size) % sportMatches.size
                renderHomeNewsAndSport()
            }
        }
        btnHomeSportNext.setOnClickListener {
            if (sportMatches.isNotEmpty()) {
                homeSportOffset = (homeSportOffset + 1) % sportMatches.size
                renderHomeNewsAndSport()
            }
        }

        afSizeSliderPanel = findViewById(R.id.afSizeSliderPanel)
        tvAfSizeSliderLabel = findViewById(R.id.tvAfSizeSliderLabel)
        seekAfSize = findViewById(R.id.seekAfSize)
        btnCloseAfSizeSlider = findViewById(R.id.btnCloseAfSizeSlider)

        btnAfModeToggle.setOnClickListener {
            afShowBubbles = !afShowBubbles
            afSizeSliderPanel.visibility = View.GONE
            vibrateSoft()
            renderActiveFramesPage3()
            updateTiltSensorState()
        }
        btnAfModeToggle.setOnLongClickListener {
            vibrateSoft()
            val show = afSizeSliderPanel.visibility != View.VISIBLE
            if (show) {
                styleBox(afSizeSliderPanel, palette.surface, true, 16f)
                tvAfSizeSliderLabel.setTextColor(palette.textPrimary)
                btnCloseAfSizeSlider.setTextColor(palette.textPrimary)
                if (afShowBubbles) {
                    val sz = PrefsManager.getBubbleSize(this).coerceIn(0, 3)
                    seekAfSize.progress = sz
                    tvAfSizeSliderLabel.text = "Bulles : ${listOf("S", "M", "L", "XL")[sz]}"
                } else {
                    val cols = PrefsManager.getActiveFramesCols(this).coerceIn(1, 4)
                    seekAfSize.progress = cols - 1
                    tvAfSizeSliderLabel.text = "Cartes : ${listOf("S (1)", "M (2)", "L (3)", "XL (4)")[cols - 1]}"
                }
            }
            afSizeSliderPanel.visibility = if (show) View.VISIBLE else View.GONE
            true
        }
        btnCloseAfSizeSlider.setOnClickListener {
            afSizeSliderPanel.visibility = View.GONE
        }
        seekAfSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val p = progress.coerceIn(0, 3)
                if (afShowBubbles) {
                    tvAfSizeSliderLabel.text = "Bulles : ${listOf("S", "M", "L", "XL")[p]}"
                    if (fromUser) {
                        PrefsManager.setBubbleSize(this@MainActivity, p)
                        renderActiveFramesPage3()
                    }
                } else {
                    val cols = p + 1
                    tvAfSizeSliderLabel.text = "Cartes : ${listOf("S (1)", "M (2)", "L (3)", "XL (4)")[p]}"
                    if (fromUser) {
                        PrefsManager.setActiveFramesCols(this@MainActivity, cols)
                        renderActiveFramesPage3()
                    }
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        btnAfBubbleSize.setOnClickListener {
            val next = (PrefsManager.getBubbleSize(this) + 1) % 4
            PrefsManager.setBubbleSize(this, next)
            vibrateSoft()
            renderActiveFramesPage3()
        }
        etUniversalSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s?.toString().orEmpty()
                btnClearUniversalSearch.visibility = View.VISIBLE
                if (q.isNotEmpty() && activeTab != TAB_APPS) {
                    showTab(TAB_APPS)
                }
                if (::etAppFilter.isInitialized && etAppFilter.text.toString() != q) {
                    etAppFilter.setText(q)
                    etAppFilter.setSelection(q.length)
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        btnClearUniversalSearch.setOnClickListener {
            etUniversalSearch.setText("")
            if (::etAppFilter.isInitialized) etAppFilter.setText("")
            universalSearchOpen = false
            etUniversalSearch.clearFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            imm?.hideSoftInputFromWindow(etUniversalSearch.windowToken, 0)
            updateDockCenterMode()
        }
        btnSecondDot = findViewById(R.id.btnSecondDot)
        tvSecondDotGlyph = findViewById(R.id.tvSecondDotGlyph)
        ivSecondDotPill = findViewById(R.id.ivSecondDotPill)
        tabSpringboard = findViewById(R.id.tabSpringboard)
        ivTabSpringboard = findViewById(R.id.ivTabSpringboard)
        tvTabSpringboard = findViewById(R.id.tvTabSpringboard)
        indTabSpringboard = findViewById(R.id.indTabSpringboard)
        tabApps = findViewById(R.id.tabApps)
        ivTabApps = findViewById(R.id.ivTabApps)
        tvTabApps = findViewById(R.id.tvTabApps)
        indTabApps = findViewById(R.id.indTabApps)
        tabCollections = findViewById(R.id.tabCollections)
        ivTabCollections = findViewById(R.id.ivTabCollections)
        tvTabCollections = findViewById(R.id.tvTabCollections)
        indTabCollections = findViewById(R.id.indTabCollections)
        tabBooks = findViewById(R.id.tabBooks)
        ivTabBooks = findViewById(R.id.ivTabBooks)
        tvTabBooks = findViewById(R.id.tvTabBooks)
        indTabBooks = findViewById(R.id.indTabBooks)
        btnEInkSwitch = findViewById(R.id.btnEInkSwitch)
        ivEInkSwitch = findViewById(R.id.ivEInkSwitch)
        tvEInkSwitch = findViewById(R.id.tvEInkSwitch)
        tabSettings = findViewById(R.id.tabSettings)
        ivTabSettings = findViewById(R.id.ivTabSettings)
        tvTabSettings = findViewById(R.id.tvTabSettings)
        indTabSettings = findViewById(R.id.indTabSettings)
        btnRedDot = findViewById(R.id.btnRedDot)
        tvRedDotGlyph = findViewById(R.id.tvRedDotGlyph)
        ivRedDotPill = findViewById(R.id.ivRedDotPill)

        redDotScrim = findViewById(R.id.redDotScrim)
        redDotCard = findViewById(R.id.redDotCard)
        redDotScrollView = findViewById(R.id.redDotScrollView)
        redDotCard.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(16).toFloat())
            }
        }
        redDotCard.clipToOutline = true
        llRedDotMenu = findViewById(R.id.llRedDotMenu)
        overlayAlphabetGrid = findViewById(R.id.overlayAlphabetGrid)
        tvAlphaTitle = findViewById(R.id.tvAlphaTitle)
        btnCloseAlpha = findViewById(R.id.btnCloseAlpha)
        gridAlphaTiles = findViewById(R.id.gridAlphaTiles)
        tvHoldNavToast = findViewById(R.id.tvHoldNavToast)
    }

    // ==================== DATA LOADING ====================

    private fun loadDeviceData() {
        notes = PrefsManager.loadNotes(this)
        books = PrefsManager.loadBooks(this)
        gbRoms = PrefsManager.loadGbRoms(this)
        retroGames = PrefsManager.loadRetroGames(this)
        weatherSnapshot = PrefsManager.loadCachedWeather(this)
        renderWeatherWidget()
        renderDailyWisdom()
        refreshNextCalendarEventAsync()

        ioExecutor.execute {
            val loadedApps = AppRepository.loadAllApps(this)
            val loadedContacts = if (ContactsRepository.hasPermission(this)) {
                ContactsRepository.loadContacts(this)
            } else emptyList()

            mainHandler.post {
                allApps = loadedApps
                contacts = loadedContacts
                renderSpringboard()
                renderAppsList()
                renderCollections()
                if (activeTab == TAB_CONTACTS) renderContactsList()
        if (activeTab == TAB_HUB) renderHubPage(animateDir = 0)
                renderBooksTab()
        if (activeTab == TAB_COLLECTIONS && activeCollSub == COLL_SPORTS) renderSportsTab()
                updateMusicShortcutLabel()
            }
        }
    }

    private fun visibleApps(): List<AppItem> {
        val hidden = PrefsManager.getHiddenApps(this)
        return allApps.filter { !hidden.contains(it.uniqueKey()) }
    }

    // ==================== BOTTOM BAR & NAVIGATION ====================

    @SuppressLint("ClickableViewAccessibility")
    private fun setupBottomBar() {
        tabSpringboard.setOnClickListener { showTab(TAB_SPRINGBOARD) }
        tabApps.setOnClickListener { showTab(TAB_APPS) }
        tabCollections.setOnClickListener { showTab(TAB_COLLECTIONS) }
        tabBooks.setOnClickListener { showTab(TAB_BOOKS) }
        tabSettings.setOnClickListener { showTab(TAB_SETTINGS) }

        btnEInkSwitch.setOnClickListener {
            vibrateSoft()
            cycleEInkMode()
        }
        btnEInkSwitch.setOnLongClickListener {
            vibrateSoft()
            showEInkModePicker()
            true
        }

        // v2 Hold-Drag-Release gesture for Red Dot & 2nd Dot
        attachHoldDragGesture(btnRedDot, isRedDot = true)
        attachHoldDragGesture(btnSecondDot, isRedDot = false)

        redDotScrim.setOnClickListener { closeRedDotMenu() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachHoldDragGesture(trigger: View, isRedDot: Boolean) {
        trigger.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dotDownX = event.rawX
                    dotDownY = event.rawY
                    dotDragged = false
                    hoveredMenuIdx = -1
                    vibrateSoft()
                    if (isRedDot) openRedDotMenu() else openSecondDotMenu()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dist = kotlin.math.hypot(
                        (event.rawX - dotDownX).toDouble(),
                        (event.rawY - dotDownY).toDouble()
                    )
                    if (dist > dp(16)) dotDragged = true
                    if (dotDragged) {
                        updateFloatingMenuHover(event.rawX, event.rawY)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dotDragged) {
                        val idx = hoveredMenuIdx
                        closeRedDotMenu()
                        if (idx in activeFloatingActions.indices) {
                            vibrateSoft()
                            activeFloatingActions[idx].execute()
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

    private fun reorderBottomDock() {
        val redOnLeft = PrefsManager.isDotOnLeft(this)
        val showSecond = PrefsManager.isSecondDotEnabled(this)
        btnSecondDot.visibility = if (showSecond) View.VISIBLE else View.GONE

        val viewByKey = mapOf<String, View>(
            "home" to tabSpringboard,
            "apps" to tabApps,
            "collections" to tabCollections,
            "books" to tabBooks,
            "eink" to btnEInkSwitch
        )
        val centerViews = PrefsManager.getDockOrder(this).mapNotNull { viewByKey[it] }

        bottomDockBar.removeAllViews()
        btnSecondDot.visibility = View.VISIBLE
        btnRedDot.visibility = View.VISIBLE
        universalSearchBox.visibility = View.VISIBLE
        styleBox(universalSearchBox, palette.surface, !palette.flatUi, 20f)
        etUniversalSearch.setTextColor(palette.textPrimary)
        etUniversalSearch.setHintTextColor(palette.textMuted)
        btnClearUniversalSearch.setTextColor(palette.textSecondary)
        bottomDockBar.addView(btnSecondDot)
        bottomDockBar.addView(dockCenterActions)
        bottomDockBar.addView(universalSearchBox)
        bottomDockBar.addView(btnDockBackHome)
        bottomDockBar.addView(btnRedDot)
        updateDockCenterMode()
        applyGlobalFontScaleRecursive(rootContainer, palette.fontScale)
    }

    private var tabAnimToken = 0

    private fun showTab(tabIn: Int, animate: Boolean = true) {
        // Les pages du centre de messages sont supprimées : tout est sur l'accueil.
        val tab = if (tabIn == TAB_HUB) TAB_SPRINGBOARD else tabIn
        val previousTab = activeTab
        closeRedDotMenu()
        overlayAlphabetGrid.visibility = View.GONE
        if (!holdNavActive && ::tvHoldNavToast.isInitialized) {
            mainHandler.removeCallbacks(hideHoldToastRunnable)
            tvHoldNavToast.visibility = View.GONE
        }
        if (tab != TAB_CONTACTS && tab != TAB_HUB) {
            previousTabBeforeContacts = tab
        }
        if (tab != TAB_HUB && tab != TAB_CONTACTS) {
            previousTabBeforeHub = tab
        }
        activeTab = tab

        for (pv in listOf(pageSpringboard, pageApps, pageCollections, pageBooks, pageSettings, pageContacts, pageHub, pageActiveFrames)) {
            pv.animate().cancel()
            pv.translationX = 0f
            pv.translationY = 0f
            pv.scaleX = 1f
            pv.scaleY = 1f
            pv.alpha = 1f
        }

        mainHandler.removeCallbacks(chromeShowRunnable)
        setChromeHidden(false)
        pageSpringboard.visibility = if (tab == TAB_SPRINGBOARD) View.VISIBLE else View.GONE
        chromeTopOverlay?.visibility =
            if (tab == TAB_SPRINGBOARD && chromeProgress < 0.99f) View.VISIBLE else View.GONE
        pageApps.visibility = if (tab == TAB_APPS) View.VISIBLE else View.GONE
        pageCollections.visibility = if (tab == TAB_COLLECTIONS) View.VISIBLE else View.GONE
        pageBooks.visibility = if (tab == TAB_BOOKS) View.VISIBLE else View.GONE
        pageSettings.visibility = if (tab == TAB_SETTINGS) View.VISIBLE else View.GONE
        pageContacts.visibility = if (tab == TAB_CONTACTS) View.VISIBLE else View.GONE
        pageHub.visibility = if (tab == TAB_HUB) View.VISIBLE else View.GONE
        if (tab != TAB_APPS && ::appSearchBox.isInitialized) appSearchBox.visibility = View.GONE
        if (::btnAfModeToggle.isInitialized) btnAfModeToggle.visibility = View.GONE
        pageActiveFrames.visibility = if (tab == TAB_ACTIVE_FRAMES) View.VISIBLE else View.GONE
        applyPulleyOnlyMode()
        renderHomeFavDock(true)

        // Transition fluide façon MeeGo / Sailfish : la nouvelle page monte
        // et se pose en douceur, l'ancienne s'efface en reculant légèrement.
        if (animate && !palette.isEInkMax && previousTab != tab) {
            val token = ++tabAnimToken
            val incoming = pageViewForTab(tab)
            val outgoing = pageViewForTab(previousTab)
            val w = rootContainer.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
            val h = rootContainer.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
            val seq = buildHorizontalPageSequence()
            val dir = seq.indexOf(tab) - seq.indexOf(previousTab)
            when {
                tab == TAB_ACTIVE_FRAMES -> {
                    incoming.translationY = h * 0.22f
                    incoming.scaleX = 0.97f
                    incoming.scaleY = 0.97f
                }
                previousTab == TAB_ACTIVE_FRAMES -> incoming.translationY = -h * 0.10f
                dir != 0 && seq.indexOf(tab) >= 0 && seq.indexOf(previousTab) >= 0 ->
                    incoming.translationX = (if (dir > 0) 1 else -1) * w * 0.16f
                else -> incoming.translationY = h * 0.05f
            }
            incoming.alpha = 0.35f
            outgoing.visibility = View.VISIBLE
            incoming.bringToFront()
            incoming.animate()
                .translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(340L)
                .setInterpolator(DecelerateInterpolator(1.6f))
                .start()
            outgoing.animate()
                .alpha(0.30f).scaleX(0.985f).scaleY(0.985f)
                .setDuration(260L)
                .setInterpolator(DecelerateInterpolator(1.4f))
                .withEndAction {
                    if (token == tabAnimToken && activeTab != previousTab) {
                        outgoing.visibility = View.GONE
                        outgoing.alpha = 1f
                        outgoing.scaleX = 1f
                        outgoing.scaleY = 1f
                        outgoing.translationX = 0f
                        outgoing.translationY = 0f
                    }
                }
                .start()
        }

        if (tab != TAB_BOOKS) {
            flushReadingSessionDelta()
            readingSessionStartMs = 0L
            stopGbLoop(saveRam = true)
        } else if (activeBooksSub == BOOKS_SUB_EPUB && openBookMeta != null && readingSessionStartMs == 0L) {
            readingSessionStartMs = System.currentTimeMillis()
        }

        when (tab) {
            TAB_SPRINGBOARD -> renderSpringboard()
            TAB_APPS -> renderAppsList()
            TAB_COLLECTIONS -> {
                renderCollections()
                if (activeCollSub == COLL_NEWS && rssArticles.isEmpty()) refreshRssFeeds()
                if (activeCollSub == COLL_SPORTS && (sportMatches.isEmpty() || System.currentTimeMillis() - lastSportsFetchMs > 90_000L)) {
                    refreshSportsAsync(notifyUser = false)
                }
            }
            TAB_BOOKS -> renderBooksTab()
            TAB_SETTINGS -> renderSettingsTexts()
            TAB_CONTACTS -> openContactsListInternal()
            TAB_HUB -> renderHubPage(animateDir = 0)
            TAB_ACTIVE_FRAMES -> renderActiveFramesPage3()
        }
        updateTabStyles()
        updateDockCenterMode()
        updateHubSpacingSliderVisibility()
        updateReaderChromeVisibility()
        applyCutoutAwareLayout()
        updateBikeSpeedKeepScreenOn()
        updateTiltSensorState()
    }

    private fun updateTabStyles() {
        val useIcons = PrefsManager.isDockUseIcons(this)
        val dockTabs = listOf(
            Triple(TAB_SPRINGBOARD, ivTabSpringboard, tvTabSpringboard to indTabSpringboard),
            Triple(TAB_APPS, ivTabApps, tvTabApps to indTabApps),
            Triple(TAB_COLLECTIONS, ivTabCollections, tvTabCollections to indTabCollections),
            Triple(TAB_BOOKS, ivTabBooks, tvTabBooks to indTabBooks),
            Triple(TAB_SETTINGS, ivTabSettings, tvTabSettings to indTabSettings)
        )
        for ((idx, iv, pair) in dockTabs) {
            val (tv, ind) = pair
            val active = activeTab == idx
            if (useIcons) {
                iv.visibility = View.VISIBLE
                tv.visibility = View.GONE
                val tintColor = if (active) palette.accent else palette.textSecondary
                ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(tintColor))
                iv.alpha = if (active) 1f else 0.60f
                ind.visibility = if (active) View.VISIBLE else View.GONE
                ind.background = GradientDrawable().apply {
                    cornerRadius = dp(2).toFloat()
                    setColor(palette.accent)
                }
            } else {
                iv.visibility = View.GONE
                tv.visibility = View.VISIBLE
                ind.visibility = View.GONE
                tv.typeface = if (active) palette.typefaceBold else palette.typeface
                tv.setTextColor(if (active) palette.accent else palette.textSecondary)
                val baseSp = if (idx == TAB_SETTINGS) 18f else 12f
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * palette.fontScale.coerceAtMost(1.15f))
            }
        }

        // E-Ink switch: minimalist monochrome icon OR text label
        val einkMode = PrefsManager.getEInkMode(this)
        val einkIconRes = when (einkMode) {
            PrefsManager.EINK_WHITE -> R.drawable.ic_dock_eink_white
            PrefsManager.EINK_BLACK -> R.drawable.ic_dock_eink_black
            else -> R.drawable.ic_dock_eink_std
        }
        val einkText = when (einkMode) {
            PrefsManager.EINK_WHITE -> "BLANC"
            PrefsManager.EINK_BLACK -> "NOIR"
            else -> "E-INK"
        }
        val einkColor = if (palette.isEInkMax) palette.accentText else palette.textPrimary
        if (useIcons) {
            ivEInkSwitch.visibility = View.VISIBLE
            tvEInkSwitch.visibility = View.GONE
            ivEInkSwitch.setImageResource(einkIconRes)
            ImageViewCompat.setImageTintList(ivEInkSwitch, ColorStateList.valueOf(einkColor))
        } else {
            ivEInkSwitch.visibility = View.GONE
            tvEInkSwitch.visibility = View.VISIBLE
            tvEInkSwitch.text = einkText
            tvEInkSwitch.setTextColor(einkColor)
            tvEInkSwitch.typeface = palette.typefaceBold
        }
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    redDotScrim.visibility == View.VISIBLE -> closeRedDotMenu()
                    overlayAlphabetGrid.visibility == View.VISIBLE -> overlayAlphabetGrid.visibility = View.GONE
                    activeTab == TAB_BOOKS && gbPlayerContainer.visibility == View.VISIBLE -> closeGbPlayer()
                    activeTab == TAB_BOOKS && bookReaderContainer.visibility == View.VISIBLE -> closeBookReader()
                    activeTab == TAB_COLLECTIONS && activeCollSub == COLL_SPORTS && sportsDrawerOpen -> closeSportsDrawer()
                    activeTab == TAB_HUB && HubOverlay.isDrawerOpen() -> HubOverlay.closeDrawer(palette)
                    activeTab == TAB_HUB -> showTab(previousTabBeforeHub)
                    activeTab == TAB_CONTACTS -> showTab(previousTabBeforeContacts)
                    activeTab == TAB_APPS && etAppFilter.text.isNotEmpty() -> etAppFilter.setText("")
                    activeTab != TAB_SPRINGBOARD -> showTab(TAB_SPRINGBOARD)
                }
            }
        })
    }

    // ==================== HOME HEADER, WEATHER, MUSIC & WISDOM ====================

    private fun setupHomeHeaderAndWisdom() {
        tvClock.setOnClickListener { openClockApp() }
        tvDate.setOnClickListener { openCalendarApp() }
        tvSaintOfDay.setOnClickListener { openCalendarApp() }
        tvNextCalendarEvent.setOnClickListener {
            vibrateSoft()
            if (!CalendarRepository.hasPermission(this)) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CALENDAR), REQ_CALENDAR)
            } else {
                val ev = nextCalendarEvent
                if (ev != null && ev.eventId > 0L) {
                    try {
                        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, ev.eventId)
                        startActivity(Intent(Intent.ACTION_VIEW).setData(uri))
                    } catch (_: Exception) {
                        openCalendarApp()
                    }
                } else {
                    openCalendarApp()
                }
            }
        }
        weatherBox.setOnClickListener { showWeatherDetailDialog() }
        weatherBox.setOnLongClickListener {
            showChangeCityDialog()
            true
        }

        // Music player shortcut controls (tap info/thumb = open player; long-press = pick any player)
        val openMusicClick = View.OnClickListener {
            vibrateSoft()
            openMusicPlayerApp()
        }
        val pickMusicLongClick = View.OnLongClickListener {
            vibrateSoft()
            showMusicAppPicker()
            true
        }
        musicInfoBox.setOnClickListener(openMusicClick)
        musicInfoBox.setOnLongClickListener(pickMusicLongClick)
        musicThumbFrame.setOnClickListener(openMusicClick)
        musicThumbFrame.setOnLongClickListener(pickMusicLongClick)
        btnMusicOpen.setOnClickListener(openMusicClick)
        btnMusicOpen.setOnLongClickListener(pickMusicLongClick)

        btnMusicPrev.setOnClickListener {
            vibrateSoft()
            triggerMediaAction("PREV")
        }
        btnMusicPlayPause.setOnClickListener {
            vibrateSoft()
            triggerMediaAction("PLAY_PAUSE")
        }
        btnMusicNext.setOnClickListener {
            vibrateSoft()
            triggerMediaAction("NEXT")
        }

        tvQuoteText.setOnClickListener {
            quoteDayOffset++
            renderDailyWisdom()
        }
        tvHoroscopeSign.setOnClickListener { showZodiacPicker() }
        tvHoroscopePreview.setOnClickListener { showFullHoroscopeDialog() }
        tvStepsCount.setOnClickListener {
            vibrateSoft()
            onStepsClicked()
        }
        btnBikeSpeed.setOnClickListener {
            vibrateSoft()
            toggleBikeSpeedGps()
        }
        btnBikeSpeed.setOnLongClickListener {
            vibrateSoft()
            showBikeSpeedInfoDialog()
            true
        }
    }

    private fun updateClock() {
        val now = Date()
        val timeStr = SimpleDateFormat("HH:mm", Locale.FRANCE).format(now)
        tvClock.text = timeStr
        val rawDate = SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(now)
        tvDate.text = rawDate.replaceFirstChar { it.uppercase(Locale.FRANCE) }
        tvSaintOfDay.text = "· ${FrenchSaintsCalendar.getTodaySaint()}"
        updateBatteryDisplay(timeStr)
    }

    private fun updateBatteryDisplay(timeOverride: String? = null) {
        val timeStr = timeOverride ?: SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date())
        if (batteryPct >= 0) {
            val bolt = if (batteryCharging) "⚡" else ""
            tvBatteryHome.text = "·$bolt$batteryPct%"
            tvBatteryHome.visibility = View.VISIBLE
            tvReaderClock.text = "$timeStr · $bolt$batteryPct%"
            tvGbClock.text = "$timeStr · $bolt$batteryPct%"
        } else {
            tvBatteryHome.visibility = View.GONE
            tvReaderClock.text = timeStr
            tvGbClock.text = timeStr
        }
    }

    private fun refreshNextCalendarEventAsync() {
        tvSaintOfDay.text = "· ${FrenchSaintsCalendar.getTodaySaint()}"
        if (!CalendarRepository.hasPermission(this)) {
            nextCalendarEvent = null
            renderNextCalendarEvent()
            return
        }
        ioExecutor.execute {
            val ev = CalendarRepository.loadNextEvent(this)
            mainHandler.post {
                nextCalendarEvent = ev
                renderNextCalendarEvent()
            }
        }
    }

    private fun renderNextCalendarEvent() {
        tvNextCalendarEvent.text = when {
            !CalendarRepository.hasPermission(this) -> "◷ Agenda : appuyer pour afficher le prochain événement"
            nextCalendarEvent != null -> "◷ ${CalendarRepository.formatUpcomingEvent(nextCalendarEvent!!)}"
            else -> "◷ Aucun événement à venir dans l'agenda"
        }
    }

    // ==================== LIVE MEDIA SESSION, ALBUM THUMBNAIL & RELIABLE PLAY/PAUSE ====================

    private var listenerRebound = false

    private fun rebindNotificationListener() {
        if (listenerRebound || MediaNotificationListener.connected || !hasMediaNotificationAccess()) return
        listenerRebound = true
        try {
            val name = ComponentName(this, MediaNotificationListener::class.java)
            val flag = android.content.pm.PackageManager.DONT_KILL_APP
            packageManager.setComponentEnabledSetting(name, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flag)
            packageManager.setComponentEnabledSetting(name, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flag)
            android.service.notification.NotificationListenerService.requestRebind(name)
        } catch (_: Exception) {}
    }

    private fun hasMediaNotificationAccess(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val cn = ComponentName(this, MediaNotificationListener::class.java)
        return enabled.contains(cn.flattenToString()) || enabled.contains(cn.flattenToShortString())
    }

    private fun openNotificationListenerSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) {}
        }
    }

    private fun startMediaSessionTracking() {
        if (!hasMediaNotificationAccess()) {
            detachMediaController()
            updateMusicShortcutLabel()
            return
        }
        try {
            val msm = mediaSessionManager ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
                .also { mediaSessionManager = it } ?: return
            val cn = ComponentName(this, MediaNotificationListener::class.java)
            if (!mediaSessionsListenerRegistered) {
                msm.addOnActiveSessionsChangedListener(activeSessionsListener, cn)
                mediaSessionsListenerRegistered = true
            }
            refreshActiveMediaSessions()
        } catch (_: SecurityException) {
            detachMediaController()
            updateMusicShortcutLabel()
        } catch (_: Exception) {
            updateMusicShortcutLabel()
        }
    }

    private fun stopMediaSessionTracking() {
        try {
            if (mediaSessionsListenerRegistered) {
                mediaSessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener)
                mediaSessionsListenerRegistered = false
            }
        } catch (_: Exception) {}
        detachMediaController()
    }

    private fun refreshActiveMediaSessions() {
        if (!hasMediaNotificationAccess()) {
            detachMediaController()
            updateMusicShortcutLabel()
            return
        }
        try {
            val msm = mediaSessionManager ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
                .also { mediaSessionManager = it } ?: return
            val cn = ComponentName(this, MediaNotificationListener::class.java)
            val controllers = msm.getActiveSessions(cn)
            attachBestMediaController(controllers)
        } catch (_: Exception) {
            updateMusicShortcutLabel()
        }
    }

    private fun attachBestMediaController(controllers: List<MediaController>) {
        val preferredPkg = PrefsManager.getMusicAppPackage(this)
        val best = controllers.firstOrNull { c ->
            val st = c.playbackState?.state
            st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
        } ?: controllers.firstOrNull { c ->
            preferredPkg.isNotBlank() && c.packageName == preferredPkg
        } ?: controllers.firstOrNull { c ->
            c.metadata != null || c.playbackState != null
        } ?: controllers.firstOrNull()

        if (activeMediaController?.sessionToken != best?.sessionToken) {
            detachMediaController()
            activeMediaController = best
            try {
                best?.registerCallback(mediaControllerCallback, mainHandler)
            } catch (_: Exception) {}
        }
        updateMusicShortcutLabel()
    }

    private fun detachMediaController() {
        try {
            activeMediaController?.unregisterCallback(mediaControllerCallback)
        } catch (_: Exception) {}
        activeMediaController = null
    }

    private fun isMediaCurrentlyPlaying(controller: MediaController?): Boolean {
        val st = controller?.playbackState?.state
        if (st != null) {
            return st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
        }
        return try {
            (getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive
        } catch (_: Exception) {
            false
        }
    }

    private fun updateMusicShortcutLabel() {
        musicShortcutBar.visibility = if (PrefsManager.isShowMusicShortcut(this)) View.VISIBLE else View.GONE
        if (musicShortcutBar.visibility != View.VISIBLE) return

        val ctrl = activeMediaController
        val meta = ctrl?.metadata
        val isPlaying = isMediaCurrentlyPlaying(ctrl)
        btnMusicPlayPause.text = if (isPlaying) "⏸" else "▶"

        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.takeIf { it.isNotBlank() }
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)?.takeIf { it.isNotBlank() }

        val activePkg = ctrl?.packageName?.takeIf { it.isNotBlank() }
        val configuredPkg = PrefsManager.getMusicAppPackage(this)
        val displayPkg = activePkg ?: configuredPkg
        val appItem = if (displayPkg.isNotBlank()) allApps.firstOrNull { it.packageName == displayPkg } else null
        val appName = appItem?.label ?: if (displayPkg.isNotBlank()) displayPkg else "Lecteur de musique"

        if (title != null) {
            btnMusicOpen.text = title
            tvMusicSub.text = listOfNotNull(artist, appItem?.label).joinToString(" · ").ifBlank { appName }
        } else {
            btnMusicOpen.text = appName
            tvMusicSub.text = when {
                !hasMediaNotificationAccess() -> "Appui long : lecteur · Autoriser notif. pour vignette"
                configuredPkg.isBlank() -> "Appuyer pour choisir un lecteur"
                else -> "Appui long pour changer de lecteur"
            }
        }

        // Update Album Art Thumbnail
        val bmp = try {
            meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        } catch (_: Exception) {
            null
        }

        if (bmp != null && !bmp.isRecycled) {
            lastLoadedArtUri = null
            ivMusicThumb.scaleType = ImageView.ScaleType.CENTER_CROP
            ivMusicThumb.setImageBitmap(bmp)
            ivMusicThumb.colorFilter = if (palette.isEInkMax) mediaGrayscaleFilter else null
            return
        }

        val artUriStr = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ART_URI)?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)?.takeIf { it.isNotBlank() }

        if (artUriStr != null) {
            val cached = remoteArtCache[artUriStr]
            if (cached != null && !cached.isRecycled) {
                ivMusicThumb.scaleType = ImageView.ScaleType.CENTER_CROP
                ivMusicThumb.setImageBitmap(cached)
                ivMusicThumb.colorFilter = if (palette.isEInkMax) mediaGrayscaleFilter else null
                return
            }
            if (lastLoadedArtUri != artUriStr) {
                lastLoadedArtUri = artUriStr
                loadAlbumArtFromUriAsync(artUriStr)
            }
        }

        // Fallback thumbnail: active/selected player's app icon, or crisp music note glyph
        if (appItem?.icon != null) {
            ivMusicThumb.scaleType = ImageView.ScaleType.FIT_CENTER
            ivMusicThumb.setImageDrawable(BubblesView.cloneDrawableSafely(appItem.icon, this))
            ivMusicThumb.colorFilter = if (palette.isEInkMax) mediaGrayscaleFilter else null
        } else {
            ivMusicThumb.scaleType = ImageView.ScaleType.CENTER_INSIDE
            ivMusicThumb.setImageResource(R.drawable.ic_music_note)
            ivMusicThumb.setColorFilter(palette.accent)
        }
    }

    private fun loadAlbumArtFromUriAsync(uriStr: String) {
        ioExecutor.execute {
            val bmp: Bitmap? = try {
                if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
                    val conn = (java.net.URL(uriStr).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 4000
                    }
                    try {
                        if (conn.responseCode in 200..299) {
                            conn.inputStream.use { BitmapFactory.decodeStream(it) }
                        } else null
                    } finally {
                        conn.disconnect()
                    }
                } else {
                    contentResolver.openInputStream(Uri.parse(uriStr))?.use { BitmapFactory.decodeStream(it) }
                }
            } catch (_: Exception) {
                null
            }

            if (bmp != null) {
                val scaled = try {
                    Bitmap.createScaledBitmap(bmp, dp(48).coerceAtLeast(64), dp(48).coerceAtLeast(64), true)
                } catch (_: Exception) {
                    bmp
                }
                if (scaled != bmp) bmp.recycle()
                synchronized(remoteArtCache) {
                    if (remoteArtCache.size > 16) remoteArtCache.clear()
                    remoteArtCache[uriStr] = scaled
                }
                mainHandler.post {
                    if (lastLoadedArtUri == uriStr && !scaled.isRecycled) {
                        ivMusicThumb.scaleType = ImageView.ScaleType.CENTER_CROP
                        ivMusicThumb.setImageBitmap(scaled)
                        ivMusicThumb.colorFilter = if (palette.isEInkMax) mediaGrayscaleFilter else null
                    }
                }
            }
        }
    }

    private fun openMusicPlayerApp() {
        // 1. If a media session is actively playing/paused, open that exact app
        val activePkg = activeMediaController?.packageName
        if (!activePkg.isNullOrBlank()) {
            val match = allApps.firstOrNull { it.packageName == activePkg }
            if (match != null && AppRepository.launchApp(this, match)) return
            val launch = packageManager.getLaunchIntentForPackage(activePkg)
            if (launch != null) {
                try { startActivity(launch); return } catch (_: Exception) {}
            }
        }

        // 2. Otherwise open user's selected preferred music app
        val customPkg = PrefsManager.getMusicAppPackage(this)
        if (customPkg.isNotBlank()) {
            val match = allApps.firstOrNull { it.packageName == customPkg }
            if (match != null && AppRepository.launchApp(this, match)) return
            val launch = packageManager.getLaunchIntentForPackage(customPkg)
            if (launch != null) {
                try { startActivity(launch); return } catch (_: Exception) {}
            }
        }

        // 3. No player configured yet -> open our FULL picker (all music apps + all installed apps, NOT limited to YouTube/AntennaPod!)
        showMusicAppPicker()
    }

    private fun triggerMediaAction(action: String) {
        // Refresh session list first in case a player started in background
        if (activeMediaController == null && hasMediaNotificationAccess()) {
            refreshActiveMediaSessions()
        }

        val ctrl = activeMediaController
        if (ctrl != null) {
            try {
                val tc = ctrl.transportControls
                when (action) {
                    "PLAY_PAUSE" -> {
                        val playing = isMediaCurrentlyPlaying(ctrl)
                        if (playing) tc.pause() else tc.play()
                        btnMusicPlayPause.text = if (playing) "▶" else "⏸"
                    }
                    "PREV" -> tc.skipToPrevious()
                    "NEXT" -> tc.skipToNext()
                }
                return
            } catch (_: Exception) {}
        }

        // Fallback when Notification Access isn't granted or no active session exists yet
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (action) {
            "PLAY_PAUSE" -> {
                val currentlyPlaying = am.isMusicActive
                // Send explicit PAUSE / PLAY first, then PLAY_PAUSE for maximum compatibility across players
                val specificKey = if (currentlyPlaying) KeyEvent.KEYCODE_MEDIA_PAUSE else KeyEvent.KEYCODE_MEDIA_PLAY
                sendMediaKey(specificKey)
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                btnMusicPlayPause.text = if (currentlyPlaying) "▶" else "⏸"
                if (!hasMediaNotificationAccess()) {
                    Toast.makeText(
                        this,
                        "Activez « Accès aux notifications » dans Paramètres pour la vignette et Play/Pause fiable",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            "PREV" -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "NEXT" -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }
    }

    private fun sendMediaKey(keyCode: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        } catch (_: Exception) {}
    }

    private fun renderWeatherWidget() {
        val snap = weatherSnapshot
        if (snap != null) {
            tvWeatherIcon.text = WeatherRepository.weatherGlyph(snap.weatherCode)
            tvWeatherTemp.text = "${snap.tempC}°C"
            tvWeatherCity.text = snap.city
        } else {
            tvWeatherIcon.text = "☁"
            tvWeatherTemp.text = "--°C"
            tvWeatherCity.text = PrefsManager.getWeatherCity(this)
        }
    }

    private fun refreshWeatherAsync(notifyUser: Boolean) {
        val city = PrefsManager.getWeatherCity(this)
        val lat = PrefsManager.getWeatherLat(this)
        val lon = PrefsManager.getWeatherLon(this)
        if (notifyUser) Toast.makeText(this, "Mise à jour météo…", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            val snap = WeatherRepository.fetchWeather(city, lat, lon)
            mainHandler.post {
                if (snap != null) {
                    weatherSnapshot = snap
                    PrefsManager.saveCachedWeather(this, snap)
                    renderWeatherWidget()
                }
            }
        }
    }

    private fun showWeatherDetailDialog() {
        val snap = weatherSnapshot
        val city = PrefsManager.getWeatherCity(this)
        val msg = if (snap != null) {
            "${WeatherRepository.weatherGlyph(snap.weatherCode)}  ${WeatherRepository.weatherLabelFr(snap.weatherCode)}\n\n" +
                "Température actuelle : ${snap.tempC}°C\n" +
                "Min / Max du jour : ${snap.minC}°C / ${snap.maxC}°C\n" +
                "Vent : ${snap.windKmh} km/h\n" +
                "Mis à jour à ${snap.updatedAt}"
        } else {
            "Aucune donnée météo en cache pour $city."
        }
        AlertDialog.Builder(this)
            .setTitle("Météo — $city")
            .setMessage(msg)
            .setPositiveButton("Actualiser") { _, _ -> refreshWeatherAsync(true) }
            .setNeutralButton("Ville") { _, _ -> showChangeCityDialog() }
            .setNegativeButton("Fermer", null)
            .showSafely()
    }

    private fun showChangeCityDialog() {
        val input = EditText(this).apply {
            hint = "Nom de la ville"
            setText(PrefsManager.getWeatherCity(this@MainActivity))
        }
        AlertDialog.Builder(this)
            .setTitle("Ville pour la Météo")
            .setView(input)
            .setPositiveButton("Valider") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                Toast.makeText(this, "Recherche de $name…", Toast.LENGTH_SHORT).show()
                ioExecutor.execute {
                    val geo = WeatherRepository.geocodeCity(name)
                    if (geo != null) {
                        PrefsManager.setWeatherLocation(this, geo.first, geo.second, geo.third)
                        val snap = WeatherRepository.fetchWeather(geo.first, geo.second, geo.third)
                        mainHandler.post {
                            if (snap != null) {
                                weatherSnapshot = snap
                                PrefsManager.saveCachedWeather(this, snap)
                            }
                            renderWeatherWidget()
                            renderSettingsTexts()
                            Toast.makeText(this, "Météo réglée sur ${geo.first}", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        mainHandler.post {
                            Toast.makeText(this, "Ville introuvable", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    private fun renderDailyWisdom() {
        val show = PrefsManager.isShowWisdom(this)
        dailyWisdomCard.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return
        val q = DailyContent.getTodayQuote(quoteDayOffset)
        tvQuoteText.text = "« ${q.text} »"
        tvQuoteAuthor.text = "— ${q.author}"
        val horo = DailyContent.getTodayHoroscope(PrefsManager.getZodiacIndex(this))
        tvHoroscopeSign.text = "${horo.signLabel} ▾"
        tvHoroscopePreview.text = horo.summary
    }

    private fun showZodiacPicker() {
        AlertDialog.Builder(this)
            .setTitle("Signe astrologique")
            .setSingleChoiceItems(DailyContent.ZODIAC_SIGNS, PrefsManager.getZodiacIndex(this)) { d, which ->
                PrefsManager.setZodiacIndex(this, which)
                renderDailyWisdom()
                renderSettingsTexts()
                d.dismiss()
            }
            .showSafely()
    }

    private fun showFullHoroscopeDialog() {
        val h = DailyContent.getTodayHoroscope(PrefsManager.getZodiacIndex(this))
        val msg = "${h.summary}\n\nActivité & Travail :\n${h.work}\n\nRelations :\n${h.love}\n\nConseil du jour :\n${h.advice}"
        AlertDialog.Builder(this)
            .setTitle("Horoscope — ${h.signLabel}")
            .setMessage(msg)
            .setPositiveButton("OK", null)
            .setNeutralButton("Signe") { _, _ -> showZodiacPicker() }
            .showSafely()
    }

    // ==================== SPRINGBOARD ====================

    private fun setupSpringboard() {
        springboardAdapter = SpringboardAdapter(palette)
    }

    private val hiddenRecents = mutableSetOf<String>()

    private fun renderRecentStrip(visible: Boolean) {
        val apps = AppRepository.getRecentlyOpenedApps(this, visibleApps(), 18)
            .filter { it.uniqueKey() !in hiddenRecents }
        findViewById<View>(R.id.hsRecents).visibility = if (visible && apps.isNotEmpty()) View.VISIBLE else View.GONE
        RecentStrip.fill(findViewById(R.id.llRecents), apps, PrefsManager.getRecentStyle(this), palette.surface, palette.textPrimary,
            open = { AppRepository.launchApp(this, it) },
            close = { hiddenRecents.add(it.uniqueKey()); renderRecentStrip(true) })
    }

    private fun renderSpringboard() {
        renderHomeNewsAndSport()
        dailyWisdomCard.visibility = if (PrefsManager.isShowWisdom(this)) View.VISIBLE else View.GONE
        homeFitnessBar.visibility = if (PrefsManager.isShowFitnessBar(this)) View.VISIBLE else View.GONE
        updateFitnessBarUi()

        val recentMode = PrefsManager.getHomeRecentMode(this)
        val showBubbles = recentMode == PrefsManager.HOME_RECENT_BUBBLES
        val showActiveFrames = recentMode == PrefsManager.HOME_RECENT_ACTIVE_FRAMES
        val showCards = recentMode == PrefsManager.HOME_RECENT_CARDS

        renderRecentStrip(showCards)

        when {
            false -> {
                homeActiveFramesContainer.visibility = View.GONE
                scrollWatchBubbles.visibility = View.GONE
                val recentApps = AppRepository.getRecentlyOpenedApps(this, visibleApps(), 10)
                watchBubblesView.render(
                    apps = recentApps,
                    palette = palette,
                    showIcons = PrefsManager.isShowAppIcons(this),
                    colorMode = PrefsManager.getBubbleColorMode(this),
                    customBubbleColor = PrefsManager.getBubbleCustomColor(this),
                    onClick = { app -> AppRepository.launchApp(this, app) },
                    onLongClick = { app -> showAppLongPressMenu(app) }
                )
            }
            false -> {
                scrollWatchBubbles.visibility = View.GONE
                homeActiveFramesContainer.visibility = View.GONE
            }
            else -> {
                scrollWatchBubbles.visibility = View.GONE
                homeActiveFramesContainer.visibility = View.GONE
            }
        }
        tvKpopPhotoCaption.visibility = if (isKpopPhotoSlideshowActive() && currentKpopPhoto != null) View.VISIBLE else View.GONE
        renderHomeFavDock(true)
        updateTiltSensorState()
    }

    private fun buildSpringboardActions(rawInput: String, includeApps: Boolean = false): List<SpringboardAction> {
        val raw = rawInput.trim()
        if (raw.isEmpty()) return emptyList()
        val visApps = visibleApps()
        val actions = mutableListOf<SpringboardAction>()
        val norm = AlphabetHelper.normalizeForSearch(raw)

        // Contact lookup via @name or phone digits
        if (raw.startsWith("@")) {
            val contactQ = AlphabetHelper.normalizeForSearch(raw.drop(1))
            if (!ContactsRepository.hasPermission(this)) {
                actions.add(SpringboardAction("Autoriser l'accès aux Contacts", "Requis pour appeler par @nom", glyph = "@") {
                    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
                })
            } else {
                val matched = contacts.filter {
                    contactQ.isEmpty() || AlphabetHelper.normalizeForSearch(it.name).contains(contactQ)
                }.take(5)
                for (c in matched) {
                    actions.add(SpringboardAction("Appeler ${c.name}", c.phone, glyph = "☎") {
                        dialNumber(c.phone)
                        etAppFilter.setText("")
                    })
                    actions.add(SpringboardAction("SMS à ${c.name}", c.phone, glyph = "✉") {
                        sendSms(c.phone, "")
                        etAppFilter.setText("")
                    })
                }
            }
        } else if (raw.matches(Regex("^[+0-9][0-9\\s.-]{3,}$"))) {
            actions.add(SpringboardAction("Appeler $raw", "Téléphone", glyph = "☎") {
                dialNumber(raw)
                etAppFilter.setText("")
            })
            actions.add(SpringboardAction("Envoyer un SMS à $raw", "Message texte", glyph = "✉") {
                sendSms(raw, "")
                etAppFilter.setText("")
            })
        }

        // Include matching apps when requested (e.g. active filter hid them or keyboard Enter)
        if (includeApps && !raw.startsWith("@")) {
            val matchedApps = visApps.filter {
                AlphabetHelper.normalizeForSearch(it.label).contains(norm)
            }.take(5)
            for (app in matchedApps) {
                actions.add(SpringboardAction(
                    title = app.label,
                    subtitle = if (app.isWorkProfile) "Ouvrir [PRO]" else "Ouvrir l'application",
                    icon = app.icon,
                    glyph = "▸",
                    onExecute = {
                        AppRepository.launchApp(this, app)
                        etAppFilter.setText("")
                    }
                ))
            }
        }

        // URL detection
        if (raw.contains(".") && !raw.contains(" ")) {
            val fullUrl = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
            actions.add(SpringboardAction("Ouvrir l'adresse", fullUrl, glyph = "↗") {
                openUrl(fullUrl)
                etAppFilter.setText("")
            })
        }

        // Calendar action

        actions.add(SpringboardAction("Créer un événement Agenda", raw, glyph = "📅") {
            try {
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, raw)
                }
                startActivity(intent)
                etAppFilter.setText("")
            } catch (_: Exception) {
                Toast.makeText(this, "Aucune appli Agenda trouvée", Toast.LENGTH_SHORT).show()
            }
        })

        // Private Web Search
        val engine = PrefsManager.SEARCH_ENGINES[PrefsManager.getSearchEngine(this)]
        actions.add(SpringboardAction("Rechercher sur $engine", raw, glyph = "⌕") {
            val encoded = URLEncoder.encode(raw, "UTF-8")
            openUrl(PrefsManager.getSearchUrl(this, encoded))
            etAppFilter.setText("")
        })

        return actions
    }

    // ==================== APPLICATIONS (LIST, GRID SCROLL, GRID PAGED, HIDE, ICON PACK) ====================

    // Masquage doux du haut (heure/date) et du bas (dock) pendant le défilement :
    // fondu + glissement vers le haut pour l'heure, vers le bas pour le dock.
    // Réapparition au retour en haut, au défilement inverse ou après une pause.
    private fun onChromeScroll(dy: Int, atTop: Boolean) {
        if (!PrefsManager.isChromeHideOnScroll(this)) {
            mainHandler.removeCallbacks(chromeShowRunnable)
            if (chromeHidden) setChromeHidden(false)
            return
        }
        mainHandler.removeCallbacks(chromeShowRunnable)
        when {
            atTop -> setChromeHidden(false)
            dy > 2 -> {
                setChromeHidden(true)
                mainHandler.postDelayed(chromeShowRunnable, 1400L)
            }
            dy < -2 -> setChromeHidden(false)
            chromeHidden -> mainHandler.postDelayed(chromeShowRunnable, 1400L)
        }
    }

    private fun setChromeHidden(hidden: Boolean) {
        if (chromeHidden == hidden) return
        chromeHidden = hidden
        if (!::bottomDockBar.isInitialized || !::homeCutoutTopBar.isInitialized) return
        val dur = if (palette.isEInkMax) 0L else 380L
        // Haut : fondu + glissement vers le haut, piloté par un
        // ValueAnimator indépendant pour que les calques CameraBand des
        // autres pages (Active Frames comprises) suivent même quand
        // l'accueil est masqué.
        chromeAnimator?.cancel()
        val target = if (hidden) 1f else 0f
        if (dur == 0L) {
            chromeProgress = target
            applyChromeProgress()
        } else {
            chromeAnimator = android.animation.ValueAnimator.ofFloat(chromeProgress, target).apply {
                duration = dur
                interpolator = android.view.animation.AccelerateDecelerateInterpolator()
                addUpdateListener {
                    chromeProgress = it.animatedValue as Float
                    applyChromeProgress()
                }
                start()
            }
        }
        // Lecteur plein écran : le dock y est GONE, ne pas le ressusciter.
        if (bottomDockBar.visibility == View.GONE) return
        bottomDockBar.animate().cancel()
        if (!hidden) bottomDockBar.visibility = View.VISIBLE
        val dockShift = (if (bottomDockBar.height > 0) bottomDockBar.height else dp(64)) + dp(20)
        bottomDockBar.animate().alpha(if (hidden) 0f else 1f)
            .translationY(if (hidden) dockShift.toFloat() else 0f)
            .scaleX(if (hidden) 0.96f else 1f).scaleY(if (hidden) 0.96f else 1f)
            .setDuration(dur)
            .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
            .withEndAction { if (hidden) bottomDockBar.visibility = View.INVISIBLE }
            .start()
        bottomDivider.animate().cancel()
        if (!hidden) bottomDivider.visibility = View.VISIBLE
        bottomDivider.animate().alpha(if (hidden) 0f else 1f).setDuration(dur)
            .withEndAction { if (hidden) bottomDivider.visibility = View.INVISIBLE }
            .start()
    }

    private fun applyChromeProgress() {
        val overlay = chromeTopOverlay
        val h = if (overlay != null && overlay.height > 0) overlay.height else dp(96)
        val shift = (h + dp(20)).toFloat()
        if (overlay != null) {
            overlay.alpha = 1f - chromeProgress
            overlay.translationY = -chromeProgress * shift
            val sc = 1f - 0.04f * chromeProgress
            overlay.scaleX = sc; overlay.scaleY = sc
            overlay.visibility = if (chromeProgress >= 0.99f) View.INVISIBLE
                else if (activeTab == TAB_SPRINGBOARD) View.VISIBLE else View.GONE
        }
        for (band in cameraBands) {
            band.chromeAlpha = 1f - chromeProgress
            band.chromeOffsetY = -chromeProgress * shift
        }
        // L'espace reserve en haut suit la meme progression : a 1, plus
        // aucune bande vide, le contenu occupe tout l'ecran jusqu'en haut.
        val topSpace = (chromeHeaderHeightPx * (1f - chromeProgress)).toInt()
        for (page in headerPages) {
            if (page !== pageHub && page !== pageActiveFrames &&
                !(page === pageBooks && activeTab == TAB_BOOKS && openBookMeta != null)) {
                page.setPadding(page.paddingLeft, topSpace, page.paddingRight, page.paddingBottom)
            }
            page.invalidate()
        }
        if (::btnAfModeToggle.isInitialized && chromeHeaderHeightPx > 0) {
            (btnAfModeToggle.parent as? android.view.View)?.let { row ->
                val lp = row.layoutParams
                if (lp.height != topSpace) {
                    lp.height = topSpace
                    row.layoutParams = lp
                }
                row.minimumHeight = 0
                row.alpha = 1f - chromeProgress
                row.setPadding(row.paddingLeft, 0, row.paddingRight, 0)
            }
            // Aucun espace reserve en haut du multitache, encoche comprise.
            if (::pageActiveFrames.isInitialized && pageActiveFrames.paddingTop != 0) {
                pageActiveFrames.setPadding(pageActiveFrames.paddingLeft, 0,
                    pageActiveFrames.paddingRight, pageActiveFrames.paddingBottom)
            }
        }
        // Accueil : le padding haut du contenu defilant suit aussi, pour
        // que les blocs remontent jusqu'en haut quand l'heure s'efface.
        if (overlay != null && overlay.height > 0) {
            val content = findViewById<View>(R.id.pageSpringboardContent)
            val homeTop = (overlay.height * (1f - chromeProgress)).toInt()
            if (content.paddingTop != homeTop) {
                content.setPadding(content.paddingLeft, homeTop,
                    content.paddingRight, content.paddingBottom)
            }
        }
    }

    private fun syncCameraBands() { applyChromeProgress() }

    private fun setupChromeAutoHide() {
        // Haut de l'accueil en surimpression au-dessus du contenu, comme
        // le dock en bas : dans le ScrollView, l'heure défilait avec le
        // contenu et l'effet d'apparition ne se voyait jamais.
        if (chromeTopOverlay == null && ::homeCutoutTopBar.isInitialized) {
            val subInfo = findViewById<View>(R.id.homeSubInfoBlock)
            val overlay = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(4), 0, dp(4), 0)
            }
            (homeCutoutTopBar.parent as? android.view.ViewGroup)?.removeView(homeCutoutTopBar)
            (subInfo.parent as? android.view.ViewGroup)?.removeView(subInfo)
            overlay.addView(homeCutoutTopBar)
            overlay.addView(subInfo)
            val at = rootContainer.indexOfChild(mainForegroundColumn) + 1
            rootContainer.addView(overlay, at, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP
            ))
            chromeTopOverlay = overlay
            overlay.post {
                val content = findViewById<View>(R.id.pageSpringboardContent)
                content.setPadding(content.paddingLeft, overlay.height,
                    content.paddingRight, content.paddingBottom)
                applyChromeProgress()
            }
        }
        // Dock en surimpression au bas de l'écran, fond semi-transparent :
        // le contenu défile derrière, et quand le dock s'efface en fondu
        // glissant il ne reste aucun bandeau noir opaque.
        if (::bottomDockBar.isInitialized && bottomDockBar.parent !== rootContainer) {
            (bottomDockBar.parent as? android.view.ViewGroup)?.removeView(bottomDockBar)
            (bottomDivider.parent as? android.view.ViewGroup)?.removeView(bottomDivider)
            val at = rootContainer.indexOfChild(mainForegroundColumn) + 1
            rootContainer.addView(bottomDivider, at, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(1),
                android.view.Gravity.BOTTOM
            ).apply { bottomMargin = dp(56) })
            rootContainer.addView(bottomDockBar, at + 1, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(56),
                android.view.Gravity.BOTTOM
            ))
        }
        fun attachScroll(v: View) {
            when (v) {
                is android.widget.ScrollView -> {
                    v.clipToPadding = false
                    v.setOnScrollChangeListener { _, _, scrollY, _, oldY ->
                        onChromeScroll(scrollY - oldY, scrollY <= dp(8))
                    }
                }
                is androidx.recyclerview.widget.RecyclerView -> {
                    v.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
                        override fun onScrolled(rv: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                            onChromeScroll(dy, !rv.canScrollVertically(-1))
                        }
                    })
                }
                is android.view.ViewGroup -> for (i in 0 until v.childCount) attachScroll(v.getChildAt(i))
            }
        }
        (pageSpringboard as? android.widget.ScrollView)?.let { home ->
            home.clipToPadding = false
            home.setOnScrollChangeListener { _, _, scrollY, _, oldY ->
                onChromeScroll(scrollY - oldY, scrollY <= dp(8))
            }
        }
        // Toutes les autres pages défilantes : applications gérées dans
        // setupApps, Active Frames par callback, le reste ici.
        for (page in listOf(pageCollections, pageBooks, pageSettings, pageContacts)) {
            attachScroll(page)
        }
    }

    private fun setupApps() {
        appsLinearLM = LinearLayoutManager(this)
        appListAdapter = AppListAdapter(
            palette = palette,
            onClick = { app -> AppRepository.launchApp(this, app) },
            onLongClick = { app -> showAppLongPressMenu(app) },
            onHeaderClick = { openAppsAlphabetJump() }
        )
        rvApps.layoutManager = appsLinearLM
        rvApps.adapter = appListAdapter
        // Effet slide : les icônes rétrécissent et s'estompent près des bords.
        rvApps.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                onChromeScroll(dy, !rv.canScrollVertically(-1))
                val h = rv.height.toFloat()
                if (h <= 0f) return
                // Mode E-Ink : aucun effet de défilement. Transformer les
                // cellules pendant le scroll laisse des rangées fantômes
                // superposées sur ce GPU, doigt en contact (vidéo Mathieu).
                if (palette.isEInkMax) {
                    // Redessin complet de la grille à chaque pas de scroll :
                    // pas d'invalidation partielle qui laisse des fantômes.
                    rv.invalidate()
                    for (i in 0 until rv.childCount) {
                        val child = rv.getChildAt(i)
                        if (child.scaleX != 1f || child.scaleY != 1f ||
                            child.alpha != 1f || child.rotationX != 0f) {
                            child.scaleX = 1f; child.scaleY = 1f
                            child.alpha = 1f; child.rotationX = 0f
                        }
                    }
                    return
                }
                for (i in 0 until rv.childCount) {
                    val child = rv.getChildAt(i)
                    val center = (child.top + child.height / 2f) / h
                    val edge = minOf(center, 1f - center).coerceIn(0f, 0.5f) / 0.5f
                    when (PrefsManager.getScrollEffect(this@MainActivity)) {
                        1 -> { // Vague : pleine taille au centre, jamais terne.
                            // Plafond 1.0 : dépasser la case laisse des
                            // traces fantômes hors de la zone repeinte.
                            val scale = 0.94f + 0.06f * edge
                            child.scaleX = scale; child.scaleY = scale
                            child.alpha = 1f; child.rotationX = 0f
                        }
                        2 -> { // Inclinaison 3D façon roue
                            child.scaleX = 1f; child.scaleY = 1f; child.alpha = 1f
                            child.cameraDistance = 1200f * resources.displayMetrics.density
                            child.rotationX = (0.5f - center) * 36f
                        }
                        3 -> { // Rétrécissement des bords
                            val scale = 0.82f + 0.18f * edge
                            child.scaleX = scale; child.scaleY = scale
                            child.alpha = 0.45f + 0.55f * edge; child.rotationX = 0f
                        }
                        else -> {
                            child.scaleX = 1f; child.scaleY = 1f
                            child.alpha = 1f; child.rotationX = 0f
                        }
                    }
                }
            }
        })
        rvApps.isVerticalScrollBarEnabled = false
        rvApps.itemAnimator = null
        // Dernière rangée entièrement visible au-dessus du dock (56dp) :
        // padding bas = hauteur du dock + marge, défilement jusqu'au bout.
        rvApps.clipToPadding = false
        rvApps.setPadding(rvApps.paddingLeft, rvApps.paddingTop, rvApps.paddingRight, dp(72))

        appGridPagerAdapter = AppGridPagerAdapter(
            palette = palette,
            onClick = { app -> AppRepository.launchApp(this, app) },
            onLongClick = { app -> showAppLongPressMenu(app) },
            onScroll = { dy, atTop -> onChromeScroll(dy, atTop) }
        )
        vpAppsPages.adapter = appGridPagerAdapter
        vpAppsPages.clipToPadding = false
        vpAppsPages.setPadding(0, 0, 0, 0)
        vpAppsPages.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateAppsPageIndicator(position, appGridPagerAdapter.pageCount())
            }
        })

        chipAppAll.setOnClickListener { activeAppFilterMode = APP_FILTER_ALL; renderAppsList() }
        chipAppAll.setOnLongClickListener {
            PrefsManager.setSmartSort(this, !PrefsManager.isSmartSort(this))
            activeAppFilterMode = APP_FILTER_ALL
            renderAppsList()
            true
        }
        chipAppFreq.setOnClickListener { activeAppFilterMode = APP_FILTER_FREQ; renderAppsList() }
        chipAppPersonal.setOnClickListener { activeAppFilterMode = APP_FILTER_PERSONAL; renderAppsList() }
        chipAppWork.setOnClickListener { activeAppFilterMode = APP_FILTER_WORK; renderAppsList() }

        btnAppLayoutToggle.setOnClickListener {
            val cur = PrefsManager.getAppLayoutMode(this)
            val next = (cur + 1) % 3
            PrefsManager.setAppLayoutMode(this, next)
            Toast.makeText(this, PrefsManager.APP_LAYOUT_LABELS[next], Toast.LENGTH_SHORT).show()
            renderAppsList()
        }

        btnAppAlphaJump.setOnClickListener { openAppsAlphabetJump() }

        fastScrollApps.onLetterSelected = { letter ->
            vibrateSoft()
            jumpAppsToLetter(letter)
        }
        fastScrollApps.onScrubStateChanged = { scrubbing, letter ->
            if (scrubbing && letter != null) {
                tvFastScrollPopup.text = letter
                tvFastScrollPopup.visibility = View.VISIBLE
            } else {
                tvFastScrollPopup.visibility = View.GONE
            }
        }

        rvAppSmartActions.layoutManager = LinearLayoutManager(this)
        rvAppSmartActions.adapter = springboardAdapter

        etAppFilter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                btnClearAppFilter.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                renderAppsList()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        etAppFilter.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                val raw = etAppFilter.text.toString().trim()
                if (raw.startsWith(">")) {
                    runTerminalCommand(raw.drop(1).trim().lowercase())
                    etAppFilter.setText("")
                } else if (raw.isNotEmpty()) {
                    val isDirectContactOrPhone = raw.startsWith("@") || raw.matches(Regex("^[+0-9][0-9\\s.-]{3,}$"))
                    val norm = AlphabetHelper.normalizeForSearch(raw)
                    val matchingApp = if (isDirectContactOrPhone) null else {
                        val visApps = visibleApps()
                        val scoped = when (activeAppFilterMode) {
                            APP_FILTER_FREQ -> AppRepository.getRecentlyOpenedApps(this, visApps, 20)
                            APP_FILTER_PERSONAL -> visApps.filter { !it.isWorkProfile }
                            APP_FILTER_WORK -> visApps.filter { it.isWorkProfile }
                            else -> visApps
                        }
                        scoped.firstOrNull { AlphabetHelper.normalizeForSearch(it.label).contains(norm) }
                            ?: visApps.firstOrNull { AlphabetHelper.normalizeForSearch(it.label).contains(norm) }
                    }
                    if (matchingApp != null) {
                        AppRepository.launchApp(this, matchingApp)
                        etAppFilter.setText("")
                    } else {
                        val actions = buildSpringboardActions(raw, includeApps = true)
                        if (actions.isNotEmpty()) actions.first().onExecute()
                    }
                }
                true
            } else false
        }
        btnClearAppFilter.setOnClickListener { etAppFilter.setText("") }
    }

    private fun renderAppsList() {
        updateAppFilterChips()
        if (::fastScrollApps.isInitialized) { fastScrollApps.visibility = View.GONE; fastScrollApps.alpha = 0f }
        if (::btnSmartSortToggle.isInitialized) {
            val smartOn = PrefsManager.isSmartSort(this)
            btnSmartSortToggle.text = if (smartOn) "✦ Tri" else "Tri"
            stylePillButton(btnSmartSortToggle, smartOn)
        }
        if (::btnAppTextMode.isInitialized) {
            val textOnly = !PrefsManager.isShowAppIcons(this)
            btnAppTextMode.text = if (textOnly) "Icônes" else "Texte"
            stylePillButton(btnAppTextMode, textOnly)
        }
        val visApps = visibleApps()
        val query = AlphabetHelper.normalizeForSearch(etAppFilter.text.toString())

        val filtered = when (activeAppFilterMode) {
            APP_FILTER_FREQ -> AppRepository.getRecentlyOpenedApps(this, visApps, 20)
            APP_FILTER_PERSONAL -> visApps.filter { !it.isWorkProfile }
            APP_FILTER_WORK -> visApps.filter { it.isWorkProfile }
            else -> visApps
        }.filter {
            query.isEmpty() || AlphabetHelper.normalizeForSearch(it.label).contains(query)
        }

        val smart = PrefsManager.isSmartSort(this) && query.isEmpty()
        val layoutMode = PrefsManager.getAppLayoutMode(this)
        val showIcons = PrefsManager.isShowAppIcons(this)
        val pinnedRed = PrefsManager.getPinnedApps(this)
        val pinnedSecond = PrefsManager.getSecondDotApps(this)

        btnAppLayoutToggle.text = when (layoutMode) {
            PrefsManager.APP_LAYOUT_GRID_SCROLL -> "⊞"
            PrefsManager.APP_LAYOUT_GRID_PAGED -> "◫"
            else -> "☰"
        }

        appHeaderPositions.clear()

        if (layoutMode == PrefsManager.APP_LAYOUT_GRID_PAGED && query.isEmpty()) {
            // Mode paginé : pas de scroll vertical, heure et dock restent affichés.
            setChromeHidden(false)
            rvApps.visibility = View.GONE
            appsPagedContainer.visibility = View.VISIBLE
            btnAppAlphaJump.visibility = View.GONE

            val cols = PrefsManager.getAppGridCols(this)
            // Rangées adaptées à la hauteur réelle entre l'heure et
            // l'indicateur/dock : cellule de 100dp, aucune rangée coupée.
            val availPx = if (vpAppsPages.height > 0) vpAppsPages.height
                else resources.displayMetrics.heightPixels - chromeHeaderHeightPx - dp(140)
            val fitRows = (availPx / dp(100)).coerceIn(4, 8)
            val rows = minOf(PrefsManager.getAppGridRows(this), fitRows)
            pagedRowsEffective = rows
            appGridPagerAdapter.update(filtered, cols, rows, palette, pinnedRed, pinnedSecond, showIcons)
            val cur = vpAppsPages.currentItem.coerceIn(0, (appGridPagerAdapter.pageCount() - 1).coerceAtLeast(0))
            updateAppsPageIndicator(cur, appGridPagerAdapter.pageCount())
        } else if (layoutMode == PrefsManager.APP_LAYOUT_GRID_SCROLL) {
            rvApps.visibility = View.VISIBLE
            appsPagedContainer.visibility = View.GONE
            btnAppAlphaJump.visibility = View.GONE
            if (::btnAddAppFolder.isInitialized) {
                styleBox(btnAddAppFolder, palette.surface, !palette.flatUi, 14f)
                btnAddAppFolder.setTextColor(palette.textPrimary)
            }

            val cols = PrefsManager.getAppGridCols(this)
            val gridRows = mutableListOf<AppListRow>()
            val remaining = filtered
            if (smart) {
                gridRows.addAll(SmartCategories.rows(this, remaining))
            } else {
                remaining.forEach { gridRows.add(AppListRow.AppEntry(it)) }
            }

            val glm = GridLayoutManager(this, cols).apply {
                spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                    override fun getSpanSize(position: Int): Int =
                        if (position in gridRows.indices && gridRows[position] is AppListRow.LetterHeader) cols else 1
                }
            }
            rvApps.layoutManager = glm
            appListAdapter.update(gridRows, palette, pinnedRed, pinnedSecond, showIcons, true)
        } else {
            rvApps.visibility = View.VISIBLE
            appsPagedContainer.visibility = View.GONE
            btnAppAlphaJump.visibility = View.GONE

            if (rvApps.layoutManager != appsLinearLM) {
                rvApps.layoutManager = appsLinearLM
            }
            val listRows = mutableListOf<AppListRow>()
            if (activeAppFilterMode == APP_FILTER_FREQ || query.isNotEmpty()) {
                filtered.forEach { listRows.add(AppListRow.AppEntry(it)) }
            } else {
                var lastLetter = ""
                for (app in filtered) {
                    val letter = AlphabetHelper.bucketLetter(app.label)
                    if (letter != lastLetter) {
                        lastLetter = letter
                        appHeaderPositions[letter] = listRows.size
                        listRows.add(AppListRow.LetterHeader(letter))
                    }
                    listRows.add(AppListRow.AppEntry(app))
                }
            }
            if (smart) {
                listRows.clear()
                appHeaderPositions.clear()
                listRows.addAll(SmartCategories.rows(this, filtered))
                btnAppAlphaJump.visibility = View.GONE
            }
            appListAdapter.update(listRows, palette, pinnedRed, pinnedSecond, showIcons, false)
        }
        val availableForRail = if (layoutMode == PrefsManager.APP_LAYOUT_GRID_PAGED) {
            filtered.map { AlphabetHelper.bucketLetter(it.label) }.toSet()
        } else {
            appHeaderPositions.keys
        }
        val rawQuery = etAppFilter.text.toString().trim()
        val hasQuery = rawQuery.isNotEmpty()
        val appsLp = appsContentArea.layoutParams as LinearLayout.LayoutParams
        val smartLp = appsSmartSection.layoutParams as LinearLayout.LayoutParams
        val rvSmartLp = rvAppSmartActions.layoutParams as LinearLayout.LayoutParams

        if (!hasQuery) {
            appsContentArea.visibility = View.VISIBLE
            appsLp.height = 0
            appsLp.weight = 1f
            appsContentArea.layoutParams = appsLp
            appsSmartSection.visibility = View.GONE
            fastScrollApps.visibility = View.GONE; fastScrollApps.alpha = 0f
        } else {
            val needFallbackApps = filtered.isEmpty() && activeAppFilterMode != APP_FILTER_ALL && !rawQuery.startsWith("@")
            val smartActions = buildSpringboardActions(rawQuery, includeApps = needFallbackApps)
            springboardAdapter.update(smartActions, palette, showIcons)
            tvAppsSmartHeader.text = when {
                rawQuery.startsWith("@") -> "CONTACTS & ACTIONS"
                rawQuery.matches(Regex("^[+0-9][0-9\\s.-]{3,}$")) -> "TÉLÉPHONE & SMS"
                else -> "ACTIONS INTELLIGENTES"
            }
            appsSmartSection.visibility = if (smartActions.isNotEmpty()) View.VISIBLE else View.GONE

            if (filtered.isEmpty()) {
                appsContentArea.visibility = View.GONE
                smartLp.height = 0
                smartLp.weight = 1f
                appsSmartSection.layoutParams = smartLp
                rvSmartLp.height = LinearLayout.LayoutParams.MATCH_PARENT
                rvAppSmartActions.layoutParams = rvSmartLp
            } else {
                appsContentArea.visibility = View.VISIBLE
                appsLp.height = 0
                appsLp.weight = 1f
                appsContentArea.layoutParams = appsLp
                smartLp.height = LinearLayout.LayoutParams.WRAP_CONTENT
                smartLp.weight = 0f
                appsSmartSection.layoutParams = smartLp
                rvSmartLp.height = minOf(smartActions.size * dp(58), dp(176))
                rvAppSmartActions.layoutParams = rvSmartLp
                fastScrollApps.visibility = View.GONE
                fastScrollApps.applyStyle(palette, availableForRail)
            }
        }
    }

    private fun updateAppsPageIndicator(currentPage: Int, totalPages: Int) {
        val count = totalPages.coerceAtLeast(1)
        val dots = (0 until count).joinToString("  ") { i -> if (i == currentPage) "●" else "○" }
        tvAppsPageIndicator.text = "$dots   (${currentPage + 1}/$count)"
        tvAppsPageIndicator.setTextColor(palette.accent)
        tvAppsPageIndicator.typeface = palette.typefaceBold
    }

    private fun updateAppFilterChips() {
        val chips = listOf(
            chipAppAll to APP_FILTER_ALL,
            chipAppFreq to APP_FILTER_FREQ,
            chipAppPersonal to APP_FILTER_PERSONAL,
            chipAppWork to APP_FILTER_WORK
        )
        for ((tv, mode) in chips) {
            val active = activeAppFilterMode == mode
            styleBox(tv, if (active) palette.accent else palette.surface, !active && !palette.flatUi, 14f)
            tv.setTextColor(if (active) palette.accentText else palette.textPrimary)
            tv.typeface = if (active) palette.typefaceBold else palette.typeface
            tv.textSize = 12.5f
            tv.setSingleLine(true)
            tv.setPadding(dp(9), dp(6), dp(9), dp(6))
        }
        styleBox(btnAppLayoutToggle, palette.surface, !palette.flatUi, 10f)
        btnAppLayoutToggle.setTextColor(palette.accent)
        styleBox(btnAppAlphaJump, palette.surface, !palette.flatUi, 10f)
        btnAppAlphaJump.setTextColor(palette.accent)
    }

    private fun showChangeCategoryDialog(app: AppItem) {
        val choices = listOf("Automatique") + SmartCategories.ORDER
        AlertDialog.Builder(this)
            .setTitle("Catégorie : ${app.label}")
            .setItems(choices.toTypedArray()) { _, idx ->
                val chosen = if (idx == 0) null else SmartCategories.ORDER[idx - 1]
                PrefsManager.setAppCategoryOverride(this, app.uniqueKey(), chosen)
                Toast.makeText(this, if (chosen == null) "Catégorie automatique" else "Déplacée dans $chosen", Toast.LENGTH_SHORT).show()
                renderAppsList()
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    private fun showAppLongPressMenu(app: AppItem) {
        val key = app.uniqueKey()
        val isRedPinned = PrefsManager.getPinnedApps(this).contains(key)
        val isSecondPinned = PrefsManager.getSecondDotApps(this).contains(key)

        val isFavDock = PrefsManager.getHomeFavDockApps(this).contains(key)
        val curCat = SmartCategories.of(this, app)
        val showIconsNow = PrefsManager.isShowAppIcons(this)
        val options = arrayOf(
            "Supprimer l'application",
            "Changer de catégorie ($curCat)",
            if (showIconsNow) "Mode texte (masquer icônes)" else "Afficher les icônes",
            if (isFavDock) "Retirer du Dock Accueil" else "Ajouter au Dock Accueil",
            if (isRedPinned) "Retirer de la Bulle Rouge (●)" else "Épingler à la Bulle Rouge (●)",
            if (isSecondPinned) "Retirer du 2e bouton (◆)" else "Épingler au 2e bouton (◆)",
            "Renommer l'application",
            "Masquer cette application",
            "Infos application (Android)"
        )

        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        try {
                            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")))
                        } catch (_: Exception) {}
                    }
                    1 -> showChangeCategoryDialog(app)
                    2 -> {
                        val next = !PrefsManager.isShowAppIcons(this)
                        PrefsManager.setShowAppIcons(this, next)
                        Toast.makeText(this, if (next) "Icônes affichées" else "Mode texte activé", Toast.LENGTH_SHORT).show()
                        renderAppsList()
                    }
                    3 -> {
                        val added = PrefsManager.toggleHomeFavDockApp(this, key)
                        Toast.makeText(this, if (added) "Ajoutée au Dock Accueil" else "Retirée du Dock Accueil", Toast.LENGTH_SHORT).show()
                        renderSpringboard()
                    }
                    4 -> {
                        val added = PrefsManager.togglePinnedApp(this, key)
                        Toast.makeText(this, if (added) "Épinglée au Point Rouge" else "Retirée du Point Rouge", Toast.LENGTH_SHORT).show()
                        renderAppsList()
                    }
                    5 -> {
                        val added = PrefsManager.toggleSecondDotApp(this, key)
                        Toast.makeText(this, if (added) "Ajoutée au 2e bouton (◆)" else "Retirée du 2e bouton (◆)", Toast.LENGTH_SHORT).show()
                        renderAppsList()
                    }
                    6 -> {
                        val input = EditText(this).apply {
                            setText(app.label)
                            setSelection(text.length)
                            hint = "Nouveau nom (vide = nom d'origine)"
                        }
                        AlertDialog.Builder(this)
                            .setTitle("Renommer")
                            .setView(input)
                            .setPositiveButton("Valider") { _, _ ->
                                PrefsManager.setAppCustomName(this, app.packageName, input.text.toString())
                                Toast.makeText(this, "Application renommée", Toast.LENGTH_SHORT).show()
                                recreate()
                            }
                            .setNegativeButton("Annuler", null)
                            .showSafely()
                    }
                    7 -> {
                        PrefsManager.hideApp(this, key)
                        Toast.makeText(this, "${app.label} masquée (réaffichable dans Paramètres)", Toast.LENGTH_SHORT).show()
                        renderAppsList()
                        renderSpringboard()
                    }
                    8 -> {
                        try {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${app.packageName}")
                            }
                            startActivity(intent)
                        } catch (_: Exception) {}
                    }
                }
            }
            .showSafely()
    }

    private fun openAppsAlphabetJump() { return }
    private fun openAppsAlphabetJumpLegacy() {
        showAlphabetJumpGrid("APPLICATIONS — ALLER À LA LETTRE", appHeaderPositions.keys) { letter ->
            jumpAppsToLetter(letter)
        }
    }

    private fun jumpAppsToLetter(letter: String) {
        val layoutMode = PrefsManager.getAppLayoutMode(this)
        if (layoutMode == PrefsManager.APP_LAYOUT_GRID_PAGED) {
            val query = AlphabetHelper.normalizeForSearch(etAppFilter.text.toString())
            val vis = visibleApps().let { list ->
                when (activeAppFilterMode) {
                    APP_FILTER_PERSONAL -> list.filter { !it.isWorkProfile }
                    APP_FILTER_WORK -> list.filter { it.isWorkProfile }
                    else -> list
                }
            }.let { list ->
                if (query.isEmpty()) list else list.filter { AlphabetHelper.normalizeForSearch(it.label).contains(query) }
            }
            val idx = vis.indexOfFirst { AlphabetHelper.bucketLetter(it.label) >= letter }
            if (idx >= 0) {
                val perPage = (PrefsManager.getAppGridCols(this) * pagedRowsEffective).coerceAtLeast(1)
                vpAppsPages.setCurrentItem(idx / perPage, false)
            }
            return
        }

        val targetPos = appHeaderPositions[letter]
            ?: appHeaderPositions.entries.firstOrNull { it.key >= letter }?.value
            ?: appHeaderPositions.values.lastOrNull()
        if (targetPos != null) {
            val lm = rvApps.layoutManager
            if (lm is LinearLayoutManager) {
                lm.scrollToPositionWithOffset(targetPos, 0)
            } else {
                rvApps.scrollToPosition(targetPos)
            }
        }
    }

    // ==================== COLLECTIONS (NOTES & ACTUALITÉS — NO CONTACTS HERE) ====================

    private fun setupCollections() {
        collectionAdapter = CollectionAdapter(palette) {}
        rvCollections.layoutManager = LinearLayoutManager(this)
        rvCollections.adapter = collectionAdapter
        rvCollections.isVerticalScrollBarEnabled = false

        subNotes.setOnClickListener {
            activeCollSub = COLL_NOTES
            applyCutoutAwareLayout()
            renderCollections()
        }
        subNews.setOnClickListener {
            activeCollSub = COLL_NEWS
            applyCutoutAwareLayout()
            renderCollections()
            if (rssArticles.isEmpty()) refreshRssFeeds()
        }
        subSport.setOnClickListener {
            vibrateSoft()
            activeCollSub = COLL_SPORTS
            applyCutoutAwareLayout()
            renderCollections()
            if (sportMatches.isEmpty() || System.currentTimeMillis() - lastSportsFetchMs > 90_000L) {
                refreshSportsAsync(notifyUser = false)
            }
        }
        btnCollHelper.setOnClickListener {
            if (activeCollSub == COLL_NEWS) {
                vibrateSoft()
                refreshRssFeeds()
            }
        }
        btnCollAdd.setOnClickListener {
            val txt = etCollInput.text.toString().trim()
            if (txt.isEmpty()) return@setOnClickListener
            if (activeCollSub == COLL_NOTES) {
                addQuickNote(txt)
                etCollInput.setText("")
            } else {
                addRssFeedUrl(txt)
                etCollInput.setText("")
            }
        }
    }

    private fun showEditNoteDialog(note: NoteItem, index: Int) {
        val input = EditText(this).apply {
            setText(note.text)
            setSelection(text.length)
            minLines = 3
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("Modifier la note")
            .setView(input)
            .setPositiveButton("Enregistrer") { _, _ ->
                val updated = input.text.toString().trim()
                if (updated.isNotEmpty() && index in notes.indices) {
                    notes[index] = note.copy(text = updated)
                    PrefsManager.saveNotes(this, notes)
                    renderCollections()
                }
            }
            .setNeutralButton("Supprimer") { _, _ ->
                if (index in notes.indices) {
                    notes.removeAt(index)
                    PrefsManager.saveNotes(this, notes)
                    renderCollections()
                }
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    private fun renderCollections() {
        updateCollectionSubTabs()
        if (activeCollSub == COLL_SPORTS) {
            rvCollections.visibility = View.GONE
            collInputBar.visibility = View.GONE
            findViewById<View>(R.id.collTopHeader)?.visibility = View.GONE
            sportsContentContainer.visibility = View.VISIBLE
            renderSportsTab()
            return
        }
        sportsContentContainer.visibility = View.GONE
        findViewById<View>(R.id.collTopHeader)?.visibility = View.VISIBLE
        rvCollections.visibility = View.VISIBLE
        if (activeCollSub == COLL_NOTES) {
            collInputBar.visibility = View.VISIBLE
            etCollInput.setHint(R.string.note_hint)
            btnCollAdd.text = "Noter"
            btnCollHelper.visibility = View.GONE
            val rows = notes.sortedByDescending { it.pinned }.map { note ->
                CollectionListRow.Item(
                    title = (if (note.pinned) "★ " else "") + note.text,
                    subtitle = note.createdAt,
                    action1Label = if (note.pinned) "Détacher" else "Épingler",
                    onAction1 = {
                        note.pinned = !note.pinned
                        PrefsManager.saveNotes(this, notes)
                        renderCollections()
                    },
                    action2Label = "Suppr.",
                    onAction2 = {
                        notes.removeAll { it.id == note.id }
                        PrefsManager.saveNotes(this, notes)
                        renderCollections()
                    }
                )
            }
            collectionAdapter.update(rows, palette)
        } else {
            collInputBar.visibility = View.GONE
            findViewById<View>(R.id.collTopHeader)?.visibility = View.VISIBLE
            btnCollHelper.visibility = View.VISIBLE
            btnCollHelper.text = "↻"
            stylePillButton(btnCollHelper, false)
            val rows = if (rssArticles.isEmpty()) {
                listOf(CollectionListRow.Item(
                    title = "Actualiser les actualités",
                    subtitle = "Appuyez pour charger vos flux RSS",
                    action1Label = "Charger",
                    onAction1 = { refreshRssFeeds() }
                ))
            } else {
                rssArticles.map { art ->
                    CollectionListRow.Item(
                        title = art.title,
                        subtitle = listOf(art.source, art.pubDate).filter { it.isNotBlank() }.joinToString(" · "),
                        action1Label = "Lire",
                        onAction1 = { openUrl(art.link) },
                        onRowClick = { openUrl(art.link) }
                    )
                }
            }
            collectionAdapter.update(rows, palette)
        }
    }

    private fun updateCollectionSubTabs() {
        val items = listOf(subNews to COLL_NEWS, subSport to COLL_SPORTS, subNotes to COLL_NOTES)
        for ((tv, idx) in items) {
            val active = activeCollSub == idx
            styleBox(tv, if (active) palette.accent else palette.surface, !active && !palette.flatUi, 14f)
            tv.setTextColor(if (active) palette.accentText else palette.textPrimary)
            tv.typeface = if (active) palette.typefaceBold else palette.typeface
        }
        stylePillButton(btnCollHelper, false)
    }

    private fun addQuickNote(text: String) {
        val now = SimpleDateFormat("dd/MM · HH:mm", Locale.FRANCE).format(Date())
        notes.add(0, NoteItem(UUID.randomUUID().toString(), text, now, false))
        PrefsManager.saveNotes(this, notes)
        Toast.makeText(this, "Note enregistrée", Toast.LENGTH_SHORT).show()
        renderCollections()
    }

    private fun addRssFeedUrl(urlRaw: String) {
        val clean = if (urlRaw.startsWith("http://") || urlRaw.startsWith("https://")) urlRaw else "https://$urlRaw"
        val feeds = PrefsManager.loadRssFeeds(this)
        if (!feeds.contains(clean)) {
            feeds.add(clean)
            PrefsManager.saveRssFeeds(this, feeds)
            Toast.makeText(this, "Flux ajouté", Toast.LENGTH_SHORT).show()
        }
        refreshRssFeeds()
    }

    private fun refreshRssFeeds() {
        lastRssFetchMs = System.currentTimeMillis()
        val feeds = PrefsManager.loadRssFeeds(this)
        Toast.makeText(this, "Chargement des actualités…", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            val list = RssRepository.fetchFeeds(feeds, 12)
            mainHandler.post {
                rssArticles = list
                    renderHomeNewsAndSport()
                renderCollections()
            }
        }
    }

    private fun showManageFeedsDialog() {
        val feeds = PrefsManager.loadRssFeeds(this)
        val entries = mutableListOf<String>()
        entries.add("+ Ajouter une URL de flux RSS")
        entries.add("↻ Actualiser les actualités maintenant")
        for (f in feeds) {
            val host = try { java.net.URL(f).host.removePrefix("www.") } catch (_: Exception) { f }
            entries.add("✕ $host  —  ${f.take(38)}")
        }

        AlertDialog.Builder(this)
            .setTitle("Flux RSS — Actualités (${feeds.size})")
            .setItems(entries.toTypedArray()) { _, which ->
                when (which) {
                    0 -> showAddRssUrlDialog()
                    1 -> {
                        refreshRssFeeds()
                        Toast.makeText(this, "Actualisation des flux RSS…", Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        val feedIdx = which - 2
                        if (feedIdx in feeds.indices) {
                            val removed = feeds.removeAt(feedIdx)
                            PrefsManager.saveRssFeeds(this, feeds)
                            renderSettingsTexts()
                            refreshRssFeeds()
                            Toast.makeText(this, "Flux supprimé : $removed", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNeutralButton("Défaut") { _, _ ->
                PrefsManager.saveRssFeeds(this, PrefsManager.DEFAULT_RSS_FEEDS)
                renderSettingsTexts()
                refreshRssFeeds()
                Toast.makeText(this, "Flux RSS par défaut restaurés", Toast.LENGTH_SHORT).show()
            }
            .setPositiveButton("OK", null)
            .showSafely()
    }

    private fun showAddRssUrlDialog() {
        val input = EditText(this).apply {
            hint = "https://exemple.fr/rss.xml"
            setSingleLine(true)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle("Ajouter un flux RSS")
            .setView(input)
            .setPositiveButton("OK") { _, _ ->
                val url = input.text.toString().trim()
                if (url.isNotEmpty()) {
                    addRssFeedUrl(url)
                    renderSettingsTexts()
                }
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    // ==================== DEDICATED CONTACTS PAGE (OPENED FROM RED DOT) ====================

    private fun setupContactsPage() {
        contactsLM = LinearLayoutManager(this)
        contactsAdapter = CollectionAdapter(palette) { openContactsAlphabetJump() }
        rvContacts.layoutManager = contactsLM
        rvContacts.adapter = contactsAdapter

        btnContactsBack.setOnClickListener { showTab(previousTabBeforeContacts) }
        btnContactsAlphaJump.setOnClickListener { openContactsAlphabetJump() }

        etContactFilter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                btnClearContactFilter.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                renderContactsList()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        btnClearContactFilter.setOnClickListener { etContactFilter.setText("") }
    }

    private fun openContactsListInternal() {
        if (!ContactsRepository.hasPermission(this)) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
        } else if (contacts.isEmpty()) {
            ioExecutor.execute {
                val loaded = ContactsRepository.loadContacts(this)
                mainHandler.post {
                    contacts = loaded
                    renderContactsList()
                }
            }
        }
        renderContactsList()
    }

    private fun renderContactsList() {
        contactHeaderPositions.clear()
        if (!ContactsRepository.hasPermission(this)) {
            contactsAdapter.update(listOf(
                CollectionListRow.Item(
                    title = "Autoriser l'accès aux Contacts",
                    subtitle = "Appuyez pour afficher votre répertoire",
                    action1Label = "Autoriser",
                    onAction1 = {
                        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
                    }
                )
            ), palette)
            return
        }

        val query = AlphabetHelper.normalizeForSearch(etContactFilter.text.toString())
        val filtered = contacts.filter {
            query.isEmpty() || AlphabetHelper.normalizeForSearch(it.name).contains(query) || it.phone.contains(query)
        }

        val rows = mutableListOf<CollectionListRow>()
        var lastLetter = ""
        for (c in filtered) {
            if (query.isEmpty()) {
                val l = AlphabetHelper.bucketLetter(c.name)
                if (l != lastLetter) {
                    lastLetter = l
                    contactHeaderPositions[l] = rows.size
                    rows.add(CollectionListRow.LetterHeader(l))
                }
            }
            rows.add(CollectionListRow.Item(
                title = (if (c.starred) "★ " else "") + c.name,
                subtitle = c.phone,
                action1Label = "Appeler",
                onAction1 = { dialNumber(c.phone) },
                action2Label = "SMS",
                onAction2 = { sendSms(c.phone, "") },
                onRowClick = { dialNumber(c.phone) }
            ))
        }
        contactsAdapter.update(rows, palette)
    }

    private fun openContactsAlphabetJump() {
        showAlphabetJumpGrid("CONTACTS — ALLER À LA LETTRE", contactHeaderPositions.keys) { letter ->
            val pos = contactHeaderPositions[letter] ?: return@showAlphabetJumpGrid
            contactsLM.scrollToPositionWithOffset(pos, 0)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CONTACTS && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadDeviceData()
        }
        if (requestCode == REQ_CALENDAR && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            refreshNextCalendarEventAsync()
        }
        if (requestCode == REQ_ACTIVITY_RECOGNITION && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            todayStepsCount = PrefsManager.getTodaySteps(this)
            updateStepSensorState()
            updateFitnessBarUi()
        }
        if (requestCode == REQ_LOCATION_SPEED && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            toggleBikeSpeedGps()
        }
        if (requestCode == REQ_SMS && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            unreadSmsDirty = true
            renderHomeFeed()
        }
    }

    // ==================== EPUB READER (PAGES + VOLUME KEYS + SCROLL + GOOGLE TTS) ====================

    private fun setupBooksAndTts() {
        bookLibraryAdapter = CollectionAdapter(palette) {}
        rvBookLibrary.layoutManager = LinearLayoutManager(this)
        rvBookLibrary.adapter = bookLibraryAdapter

        readerLM = LinearLayoutManager(this)
        epubParagraphAdapter = EpubParagraphAdapter(buildReaderLayoutConfig()) { paraIdx ->
            currentParagraphIdx = paraIdx
            saveOpenBookProgress()
            if (ttsPlaying) speakCurrentParagraph() else renderScrollChapter()
        }
        rvReaderParagraphs.layoutManager = readerLM
        rvReaderParagraphs.adapter = epubParagraphAdapter

        btnImportEpub.setOnClickListener {
            try {
                pickEpubLauncher.launch(arrayOf("application/epub+zip", "application/octet-stream", "*/*"))
            } catch (_: Exception) {
                Toast.makeText(this, "Sélecteur de fichiers indisponible", Toast.LENGTH_SHORT).show()
            }
        }

        btnBackToLibrary.setOnClickListener { closeBookReader() }

        btnReaderModeToggle.setOnClickListener {
            val nextPaged = !PrefsManager.isEpubPageMode(this)
            PrefsManager.setEpubPageMode(this, nextPaged)
            Toast.makeText(
                this,
                if (nextPaged) "Mode Pages activé (Boutons Volume +/-)" else "Mode Défilement (Scroll) activé",
                Toast.LENGTH_SHORT
            ).show()
            renderReaderChapter()
        }

        btnReaderChapters.setOnClickListener { showChaptersDialog() }
        btnChapterPrev.setOnClickListener { epubGoPrev() }
        btnChapterNext.setOnClickListener { epubGoNext() }
        zonePagePrev.setOnClickListener {
            if (readerChromeVisible) {
                toggleReaderChrome(false)
            } else {
                epubGoPrev()
            }
        }
        zonePageMenu.setOnClickListener {
            vibrateSoft()
            toggleReaderChrome(!readerChromeVisible)
        }
        zonePageNext.setOnClickListener {
            if (readerChromeVisible) {
                toggleReaderChrome(false)
            } else {
                epubGoNext()
            }
        }
        readerThinFooter.setOnClickListener {
            vibrateSoft()
            toggleReaderChrome(!readerChromeVisible)
        }
        btnReaderTypography.setOnClickListener {
            vibrateSoft()
            showReaderTypographyMenu()
        }

        btnTtsPlayPause.setOnClickListener {
            if (ttsPlaying) stopTtsPlayback() else startTtsPlayback()
        }
        btnTtsPrev.setOnClickListener {
            if (currentParagraphIdx > 0) {
                currentParagraphIdx--
                syncPageToCurrentParagraph()
                if (ttsPlaying) speakCurrentParagraph()
            }
        }
        btnTtsNext.setOnClickListener {
            val paras = currentChapterParagraphs()
            if (currentParagraphIdx < paras.lastIndex) {
                currentParagraphIdx++
                syncPageToCurrentParagraph()
                if (ttsPlaying) speakCurrentParagraph()
            }
        }
        btnTtsSpeed.setOnClickListener {
            val cur = PrefsManager.getTtsRate(this)
            val idx = TTS_SPEEDS.indexOfFirst { kotlin.math.abs(it - cur) < 0.05f }
            val next = TTS_SPEEDS[(idx + 1) % TTS_SPEEDS.size]
            PrefsManager.setTtsRate(this, next)
            tts?.setSpeechRate(next)
            updateTtsButtons()
        }
        btnTtsVoice.setOnClickListener {
            ensureTtsInitialized { showVoicePickerDialog() }
        }
        readingStatsCard.setOnLongClickListener {
            AlertDialog.Builder(this)
                .setTitle("Réinitialiser les statistiques de lecture ?")
                .setMessage("Le temps lu, les pages tournées et la série seront remis à zéro.")
                .setPositiveButton("Réinitialiser") { _, _ ->
                    PrefsManager.resetReadingStats(this)
                    renderReadingStatsCard()
                    Toast.makeText(this, "Statistiques réinitialisées", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Annuler", null)
                .showSafely()
            true
        }
    }

    private fun flushReadingSessionDelta() {
        if (readingSessionStartMs > 0L && openBookMeta != null && (activeTab == TAB_BOOKS || ttsPlaying)) {
            val now = System.currentTimeMillis()
            val elapsedSec = (now - readingSessionStartMs) / 1000L
            if (elapsedSec in 1L..3600L) {
                PrefsManager.addReadingSeconds(this, elapsedSec)
            }
            readingSessionStartMs = now
        }
    }

    private fun formatDurationFr(totalSec: Long): String {
        val mins = (totalSec / 60L).toInt()
        return when {
            mins < 60 -> "$mins min"
            else -> "${mins / 60}h ${String.format(Locale.FRANCE, "%02d", mins % 60)}"
        }
    }

    private fun renderReadingStatsCard() {
        val todayStr = formatDurationFr(PrefsManager.getReadingTodaySeconds(this))
        val totalStr = formatDurationFr(PrefsManager.getReadingTotalSeconds(this))
        val pages = PrefsManager.getReadingPagesTotal(this)
        val streak = PrefsManager.getReadingStreak(this)
        val bookCount = books.size
        tvReadingStatsBody.text = "Aujourd'hui : $todayStr · Total : $totalStr\n$pages pages lues · Série : $streak j · $bookCount livre(s)"
    }

    private fun epubStorageDir(): File {
        val dir = File(filesDir, "epubs")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun importEpubFromUri(uri: Uri) {
        Toast.makeText(this, "Importation du livre EPUB…", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            try {
                val id = UUID.randomUUID().toString()
                val fileName = "livre_${id.take(8)}.epub"
                val dest = File(epubStorageDir(), fileName)
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Flux illisible")

                val parsed = EpubParser.parse(dest)
                if (parsed.chapters.isEmpty()) {
                    dest.delete()
                    mainHandler.post {
                        Toast.makeText(this, "Impossible d'extraire le texte de ce fichier EPUB (vérifiez qu'il n'est pas protégé par DRM).", Toast.LENGTH_LONG).show()
                    }
                    return@execute
                }
                val fallbackName = queryDisplayName(uri)?.removeSuffix(".epub") ?: parsed.title
                val title = parsed.title.ifBlank { fallbackName }
                val meta = EpubBookMeta(id, title, parsed.author, fileName, parsed.chapters.size, 0, 0)
                mainHandler.post {
                    books.add(0, meta)
                    PrefsManager.saveBooks(this, books)
                    renderBooksTab()
        if (activeTab == TAB_COLLECTIONS && activeCollSub == COLL_SPORTS) renderSportsTab()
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
        } catch (_: Exception) { null }
    }

    private fun renderBooksTab() {
        updateBooksSubTabStyles()
        if (activeBooksSub == BOOKS_SUB_GB) {
            bookLibraryContainer.visibility = View.GONE
            bookReaderContainer.visibility = View.GONE
            val playing = openGbRomMeta != null && gbCore != null
            gbLibraryContainer.visibility = if (playing) View.GONE else View.VISIBLE
            gbPlayerContainer.visibility = if (playing) View.VISIBLE else View.GONE
            if (!playing) renderGbLibrary() else styleGbPlayerUi()
            return
        }

        gbLibraryContainer.visibility = View.GONE
        gbPlayerContainer.visibility = View.GONE
        val isOpen = openBookMeta != null && openBookParsed != null
        bookLibraryContainer.visibility = if (isOpen) View.GONE else View.VISIBLE
        bookReaderContainer.visibility = if (isOpen) View.VISIBLE else View.GONE

        if (!isOpen) {
            renderReadingStatsCard()
            tvBooksEmpty.visibility = if (books.isEmpty()) View.VISIBLE else View.GONE
            rvBookLibrary.visibility = if (books.isEmpty()) View.GONE else View.VISIBLE
            val rows = books.map { b ->
                val subParts = mutableListOf<String>()
                if (b.author.isNotBlank()) subParts.add(b.author)
                val pct = if (b.chapterCount > 0) (((b.lastChapter + 1) * 100) / b.chapterCount).coerceIn(0, 100) else 0
                subParts.add("Chap. ${b.lastChapter + 1}/${b.chapterCount} ($pct%)")
                CollectionListRow.Item(
                    title = b.title,
                    subtitle = subParts.joinToString(" · "),
                    action1Label = "Lire",
                    onAction1 = { loadAndOpenBook(b) },
                    action2Label = "Suppr.",
                    onAction2 = { deleteBook(b) },
                    onRowClick = { loadAndOpenBook(b) }
                )
            }
            bookLibraryAdapter.update(rows, palette)
        } else {
            renderReaderChapter()
        }
    }

    private fun loadAndOpenBook(meta: EpubBookMeta) {
        val file = File(epubStorageDir(), meta.fileName)
        if (!file.exists()) {
            Toast.makeText(this, "Fichier EPUB introuvable", Toast.LENGTH_SHORT).show()
            return
        }
        ioExecutor.execute {
            try {
                val parsed = EpubParser.parse(file)
                mainHandler.post { openBookInReader(meta, parsed) }
            } catch (e: Exception) {
                mainHandler.post { Toast.makeText(this, "Erreur : ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun openBookInReader(meta: EpubBookMeta, parsed: ParsedEpub) {
        openBookMeta = meta
        openBookParsed = parsed
        currentChapterIdx = meta.lastChapter.coerceIn(0, (parsed.chapters.size - 1).coerceAtLeast(0))
        currentParagraphIdx = meta.lastParagraph.coerceAtLeast(0)
        readingSessionStartMs = System.currentTimeMillis()
        readerChromeVisible = false
        bookLibraryContainer.visibility = View.GONE
        bookReaderContainer.visibility = View.VISIBLE
        updateBatteryDisplay()
        updateReaderChromeVisibility()
        applyCutoutAwareLayout()
        renderReaderChapter()
    }

    private fun closeBookReader() {
        flushReadingSessionDelta()
        readingSessionStartMs = 0L
        stopTtsPlayback()
        saveOpenBookProgress()
        openBookMeta = null
        openBookParsed = null
        currentPages = emptyList()
        readerChromeVisible = false
        updateReaderChromeVisibility()
        applyCutoutAwareLayout()
        renderBooksTab()
        homeTarotWidget?.applyTheme(palette)
        updateDockCenterMode()
        if (activeTab == TAB_COLLECTIONS && activeCollSub == COLL_SPORTS) renderSportsTab()
    }

    private fun deleteBook(meta: EpubBookMeta) {
        AlertDialog.Builder(this)
            .setTitle("Supprimer ce livre ?")
            .setMessage(meta.title)
            .setPositiveButton("Supprimer") { _, _ ->
                File(epubStorageDir(), meta.fileName).delete()
                books.removeAll { it.id == meta.id }
                PrefsManager.saveBooks(this, books)
                renderBooksTab()
        if (activeTab == TAB_COLLECTIONS && activeCollSub == COLL_SPORTS) renderSportsTab()
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    private fun currentChapterParagraphs(): List<String> {
        val parsed = openBookParsed ?: return emptyList()
        return parsed.chapters.getOrNull(currentChapterIdx)?.paragraphs ?: emptyList()
    }

    private fun buildReaderLayoutConfig(): ReaderLayoutConfig {
        val themeChoice = PrefsManager.getEpubTheme(this)
        val bgColor: Int
        val textColor: Int
        val mutedColor: Int
        val accentColor: Int
        val accentTextColor: Int
        val borderColor: Int
        val surfaceColor: Int

        when {
            palette.isEInkMax -> {
                bgColor = palette.bg
                textColor = palette.textPrimary
                mutedColor = palette.textSecondary
                accentColor = palette.accent
                accentTextColor = palette.accentText
                borderColor = palette.border
                surfaceColor = palette.surface
            }
            themeChoice == PrefsManager.EPUB_THEME_PAPER -> {
                bgColor = Color.WHITE
                textColor = Color.parseColor("#111111")
                mutedColor = Color.parseColor("#555555")
                accentColor = Color.parseColor("#111111")
                accentTextColor = Color.WHITE
                borderColor = Color.parseColor("#D8D8D8")
                surfaceColor = Color.parseColor("#F2F2F0")
            }
            themeChoice == PrefsManager.EPUB_THEME_SEPIA -> {
                bgColor = Color.parseColor("#F5EEDB")
                textColor = Color.parseColor("#2B2118")
                mutedColor = Color.parseColor("#6E5D4F")
                accentColor = Color.parseColor("#8B4A2B")
                accentTextColor = Color.WHITE
                borderColor = Color.parseColor("#DDD0B4")
                surfaceColor = Color.parseColor("#EBE1C8")
            }
            themeChoice == PrefsManager.EPUB_THEME_OLED -> {
                bgColor = Color.BLACK
                textColor = Color.parseColor("#DCDCD6")
                mutedColor = Color.parseColor("#888882")
                accentColor = palette.accent
                accentTextColor = palette.accentText
                borderColor = Color.parseColor("#242424")
                surfaceColor = Color.parseColor("#121212")
            }
            else -> { // EPUB_THEME_AUTO: opaque background matching launcher theme (blocks distracting grid/rain)
                bgColor = palette.bg
                textColor = palette.textPrimary
                mutedColor = palette.textSecondary
                accentColor = palette.accent
                accentTextColor = palette.accentText
                borderColor = palette.border
                surfaceColor = palette.surface
            }
        }

        val (tf, tfBold) = when (PrefsManager.getEpubFont(this)) {
            PrefsManager.EPUB_FONT_SANS -> android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.NORMAL) to
                android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            PrefsManager.EPUB_FONT_LIGHT -> android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL) to
                android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
            PrefsManager.EPUB_FONT_MONO -> android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.NORMAL) to
                android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
            PrefsManager.EPUB_FONT_LAUNCHER -> palette.typeface to palette.typefaceBold
            else -> android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.NORMAL) to
                android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
        }

        return ReaderLayoutConfig(
            typeface = tf,
            typefaceBold = tfBold,
            textSizeSp = PrefsManager.getEpubSizeSp(this),
            lineSpacingMult = PrefsManager.getEpubLineSpacingMult(this),
            justified = PrefsManager.isEpubJustified(this),
            hyphenation = PrefsManager.isEpubHyphenation(this),
            paraMode = PrefsManager.getEpubParaMode(this),
            marginDp = PrefsManager.getEpubMarginDp(this),
            bgColor = bgColor,
            textColor = textColor,
            mutedColor = mutedColor,
            accentColor = accentColor,
            accentTextColor = accentTextColor,
            borderColor = borderColor,
            surfaceColor = surfaceColor
        )
    }

    private fun toggleReaderChrome(visible: Boolean) {
        readerChromeVisible = visible
        updateReaderChromeVisibility()
        // Re-paginate cleanly when viewport height changes!
        if (activeTab == TAB_BOOKS && openBookParsed != null && PrefsManager.isEpubPageMode(this)) {
            tvPagedContent.post { renderReaderChapter() }
        }
    }

    private fun updateReaderChromeVisibility() {
        val inGb = activeTab == TAB_BOOKS && activeBooksSub == BOOKS_SUB_GB && gbCore != null
        if (inGb) {
            readerToolbarPanel.visibility = View.GONE
            bottomDockBar.visibility = View.GONE
            bottomDivider.visibility = View.GONE
            return
        }
        val inReader = activeTab == TAB_BOOKS && activeBooksSub == BOOKS_SUB_EPUB && openBookMeta != null && openBookParsed != null
        if (!inReader) {
            readerToolbarPanel.visibility = View.GONE
            bottomDockBar.visibility = View.VISIBLE
            bottomDivider.visibility = View.VISIBLE
            return
        }
        val showControls = readerChromeVisible || ttsPlaying
        readerToolbarPanel.visibility = if (showControls) View.VISIBLE else View.GONE
        bottomDockBar.visibility = if (readerChromeVisible) View.VISIBLE else View.GONE
        bottomDivider.visibility = if (readerChromeVisible) View.VISIBLE else View.GONE

        // Extra bottom & side safe padding when full-screen footer sits directly at the screen's rounded bottom corners
        if (readerChromeVisible) {
            readerThinFooter.setPadding(dp(14), dp(4), dp(14), dp(5))
        } else {
            val extraBottom = if (PrefsManager.isImmersiveFullscreen(this)) dp(16) else dp(8)
            readerThinFooter.setPadding(dp(18), dp(4), dp(18), extraBottom)
        }
    }

    private fun showReaderTypographyMenu() {
        val items = arrayOf(
            "Police de lecture : ${PrefsManager.EPUB_FONT_LABELS[PrefsManager.getEpubFont(this)]}",
            "Taille du texte : ${PrefsManager.getEpubSizeSp(this).toInt()} pt",
            "Interligne : ${PrefsManager.EPUB_LINE_SPACING_LABELS[PrefsManager.getEpubLineSpacingIdx(this)]}",
            "Alignement : ${if (PrefsManager.isEpubJustified(this)) "Justifié (Livre)" else "Aligné à gauche"}",
            "Césure des mots : ${if (PrefsManager.isEpubHyphenation(this)) "Activée" else "Désactivée"}",
            "Paragraphes : ${PrefsManager.EPUB_PARA_LABELS[PrefsManager.getEpubParaMode(this)]}",
            "Marges latérales : ${PrefsManager.EPUB_MARGIN_LABELS[PrefsManager.getEpubMarginIdx(this)]}",
            "Thème de lecture : ${PrefsManager.EPUB_THEME_LABELS[PrefsManager.getEpubTheme(this)]}"
        )
        AlertDialog.Builder(this)
            .setTitle("Mise en page EPUB")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> AlertDialog.Builder(this)
                        .setTitle("Police de lecture")
                        .setSingleChoiceItems(PrefsManager.EPUB_FONT_LABELS, PrefsManager.getEpubFont(this)) { d, w ->
                            PrefsManager.setEpubFont(this, w); d.dismiss(); renderReaderChapter()
                        }.showSafely()
                    1 -> {
                        val sizeLabels = PrefsManager.EPUB_SIZE_OPTIONS.map { "${it.toInt()} pt" }.toTypedArray()
                        val curIdx = PrefsManager.EPUB_SIZE_OPTIONS.indexOfFirst { kotlin.math.abs(it - PrefsManager.getEpubSizeSp(this)) < 0.5f }.coerceAtLeast(0)
                        AlertDialog.Builder(this)
                            .setTitle("Taille du texte")
                            .setSingleChoiceItems(sizeLabels, curIdx) { d, w ->
                                PrefsManager.setEpubSizeSp(this, PrefsManager.EPUB_SIZE_OPTIONS[w]); d.dismiss(); renderReaderChapter()
                            }.showSafely()
                    }
                    2 -> AlertDialog.Builder(this)
                        .setTitle("Interligne")
                        .setSingleChoiceItems(PrefsManager.EPUB_LINE_SPACING_LABELS, PrefsManager.getEpubLineSpacingIdx(this)) { d, w ->
                            PrefsManager.setEpubLineSpacingIdx(this, w); d.dismiss(); renderReaderChapter()
                        }.showSafely()
                    3 -> {
                        PrefsManager.setEpubJustified(this, !PrefsManager.isEpubJustified(this))
                        renderReaderChapter()
                    }
                    4 -> {
                        PrefsManager.setEpubHyphenation(this, !PrefsManager.isEpubHyphenation(this))
                        renderReaderChapter()
                    }
                    5 -> AlertDialog.Builder(this)
                        .setTitle("Style de paragraphes")
                        .setSingleChoiceItems(PrefsManager.EPUB_PARA_LABELS, PrefsManager.getEpubParaMode(this)) { d, w ->
                            PrefsManager.setEpubParaMode(this, w); d.dismiss(); renderReaderChapter()
                        }.showSafely()
                    6 -> AlertDialog.Builder(this)
                        .setTitle("Marges latérales")
                        .setSingleChoiceItems(PrefsManager.EPUB_MARGIN_LABELS, PrefsManager.getEpubMarginIdx(this)) { d, w ->
                            PrefsManager.setEpubMarginIdx(this, w); d.dismiss(); renderReaderChapter()
                        }.showSafely()
                    7 -> AlertDialog.Builder(this)
                        .setTitle("Thème de lecture")
                        .setSingleChoiceItems(PrefsManager.EPUB_THEME_LABELS, PrefsManager.getEpubTheme(this)) { d, w ->
                            PrefsManager.setEpubTheme(this, w); d.dismiss(); renderReaderChapter()
                        }.showSafely()
                }
            }
            .setPositiveButton("Fermer", null)
            .showSafely()
    }

    private fun applyReaderSurfaceStyle(cfg: ReaderLayoutConfig) {
        // Solid opaque reading background so animated Matrix/Cyberpunk backdrop never harms legibility
        bookReaderContainer.setBackgroundColor(cfg.bgColor)
        readerDivider.setBackgroundColor(ColorUtils.setAlphaComponent(cfg.borderColor, 140))

        btnBackToLibrary.setTextColor(cfg.textColor)
        btnBackToLibrary.background = null
        tvReaderTitle.setTextColor(cfg.textColor)
        tvReaderTitle.typeface = cfg.typefaceBold
        tvReaderClock.setTextColor(cfg.mutedColor)
        tvReaderClock.typeface = cfg.typeface

        tvChapterProgress.setTextColor(cfg.mutedColor)
        tvChapterProgress.typeface = cfg.typeface
        tvReaderMenuHint.setTextColor(cfg.accentColor)
        tvReaderMenuHint.typeface = cfg.typefaceBold

        readerProgressTrack.setBackgroundColor(ColorUtils.setAlphaComponent(cfg.borderColor, 110))
        readerProgressFill.setBackgroundColor(cfg.accentColor)

        readerToolbarPanel.setBackgroundColor(cfg.surfaceColor)
        for (btn in listOf(btnChapterPrev, btnChapterNext, btnReaderTypography, btnReaderChapters, btnReaderModeToggle)) {
            styleBox(btn, cfg.bgColor, true, 8f, borderOverride = cfg.borderColor)
            btn.setTextColor(cfg.textColor)
            btn.typeface = cfg.typefaceBold
        }
        styleBox(ttsControlBar, cfg.bgColor, true, 10f, borderOverride = cfg.borderColor)
        btnTtsPrev.setTextColor(cfg.textColor)
        btnTtsNext.setTextColor(cfg.textColor)
        btnTtsSpeed.setTextColor(cfg.accentColor)
        btnTtsVoice.setTextColor(cfg.accentColor)
        styleBox(btnTtsPlayPause, cfg.accentColor, false, 8f)
        btnTtsPlayPause.setTextColor(cfg.accentTextColor)
    }

    private fun renderReaderChapter() {
        val meta = openBookMeta ?: return
        val parsed = openBookParsed ?: return
        val chapter = parsed.chapters.getOrNull(currentChapterIdx) ?: return
        val paged = PrefsManager.isEpubPageMode(this)
        val cfg = buildReaderLayoutConfig()

        applyReaderSurfaceStyle(cfg)
        updateReaderChromeVisibility()

        tvReaderTitle.text = meta.title
        btnReaderModeToggle.text = if (paged) "Pages" else "Scroll"
        updateTtsButtons()

        if (paged) {
            rvReaderParagraphs.visibility = View.GONE
            pagedReaderContainer.visibility = View.VISIBLE

            val padH = dp(cfg.marginDp)
            tvPagedContent.setPadding(padH, dp(8), padH, dp(12))
            tvPagedContent.typeface = cfg.typeface
            tvPagedContent.setTextColor(cfg.textColor)
            tvPagedContent.setTextSize(TypedValue.COMPLEX_UNIT_SP, cfg.textSizeSp)
            tvPagedContent.letterSpacing = if (PrefsManager.getEpubFont(this) == PrefsManager.EPUB_FONT_LAUNCHER) palette.letterSpacingExtra else 0f
            tvPagedContent.setLineSpacing(0f, cfg.lineSpacingMult)
            tvPagedContent.breakStrategy = Layout.BREAK_STRATEGY_HIGH_QUALITY
            tvPagedContent.hyphenationFrequency = if (cfg.hyphenation) Layout.HYPHENATION_FREQUENCY_FULL else Layout.HYPHENATION_FREQUENCY_NONE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                tvPagedContent.justificationMode = if (cfg.justified) Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE
            }

            val paginateNow = {
                val w = (tvPagedContent.width - tvPagedContent.paddingLeft - tvPagedContent.paddingRight)
                    .takeIf { it > 100 } ?: (resources.displayMetrics.widthPixels - padH * 2)
                // Subtract a 12dp breathing buffer so descenders and the last line are NEVER clipped at the bottom
                val rawH = tvPagedContent.height - tvPagedContent.paddingTop - tvPagedContent.paddingBottom - dp(12)
                val h = rawH.takeIf { it > 140 } ?: (resources.displayMetrics.heightPixels - dp(150))

                currentPages = EpubPaginator.paginateChapter(
                    blocks = chapter.blocks,
                    paint = tvPagedContent.paint,
                    availWidth = w,
                    availHeight = h,
                    config = cfg,
                    density = resources.displayMetrics.density
                )
                currentPageIdx = currentPages.indexOfFirst {
                    currentParagraphIdx in it.firstParagraphIndex..it.lastParagraphIndex
                }.let { if (it >= 0) it else 0 }
                renderCurrentPageSlice()
            }

            // Always post pagination so tvPagedContent has its exact post-layout height after toolbar/footer changes
            tvPagedContent.post { paginateNow() }
        } else {
            pagedReaderContainer.visibility = View.GONE
            rvReaderParagraphs.visibility = View.VISIBLE
            renderScrollChapter()
        }
    }

    private fun updateThinProgressBar(bookPct: Int) {
        tvReaderMenuHint.text = "Aa · $bookPct%"
        readerProgressTrack.post {
            val totalW = readerProgressTrack.width
            if (totalW > 0) {
                val fillW = ((totalW * bookPct) / 100f).toInt().coerceIn(0, totalW)
                readerProgressFill.layoutParams = (readerProgressFill.layoutParams as FrameLayout.LayoutParams).apply {
                    width = fillW
                }
            }
        }
    }

    private fun renderCurrentPageSlice() {
        val parsed = openBookParsed ?: return
        val slice = currentPages.getOrNull(currentPageIdx) ?: return
        tvPagedContent.text = slice.text
        val chCount = parsed.chapters.size.coerceAtLeast(1)
        val pgCount = currentPages.size.coerceAtLeast(1)
        val fracInCh = (currentPageIdx + 1).toFloat() / pgCount.toFloat()
        val bookPct = (((currentChapterIdx + fracInCh) / chCount.toFloat()) * 100f).toInt().coerceIn(1, 100)
        tvChapterProgress.text = "Ch. ${currentChapterIdx + 1}/$chCount · Page ${currentPageIdx + 1}/$pgCount"
        updateThinProgressBar(bookPct)
        saveOpenBookProgress()
        stopGbLoop(saveRam = true)
    }

    private fun renderScrollChapter() {
        val parsed = openBookParsed ?: return
        val chapter = parsed.chapters.getOrNull(currentChapterIdx) ?: return
        val cfg = buildReaderLayoutConfig()
        epubParagraphAdapter.update(chapter.blocks, if (ttsPlaying) currentParagraphIdx else -1, cfg)
        if (currentParagraphIdx in chapter.blocks.indices) {
            readerLM.scrollToPositionWithOffset(currentParagraphIdx, dp(24))
        }
        val chCount = parsed.chapters.size.coerceAtLeast(1)
        val bookPct = (((currentChapterIdx + 1) * 100) / chCount).coerceIn(1, 100)
        tvChapterProgress.text = "Chapitre ${currentChapterIdx + 1}/$chCount · Mode Scroll"
        updateThinProgressBar(bookPct)
        saveOpenBookProgress()
        stopGbLoop(saveRam = true)
    }

    private fun epubGoNext() {
        val parsed = openBookParsed ?: return
        val paged = PrefsManager.isEpubPageMode(this)
        if (paged) {
            if (currentPageIdx < currentPages.lastIndex) {
                PrefsManager.incrementReadingPages(this)
                currentPageIdx++
                currentParagraphIdx = currentPages[currentPageIdx].firstParagraphIndex
                renderCurrentPageSlice()
            } else if (currentChapterIdx < parsed.chapters.lastIndex) {
                PrefsManager.incrementReadingPages(this)
                currentChapterIdx++
                currentParagraphIdx = 0
                renderReaderChapter()
            } else {
                Toast.makeText(this, "Fin du livre atteinte", Toast.LENGTH_SHORT).show()
            }
        } else {
            // In Scroll mode: volume keys scroll smoothly one screen down, buttons switch chapter
            if (rvReaderParagraphs.canScrollVertically(1)) {
                rvReaderParagraphs.scrollBy(0, (rvReaderParagraphs.height * 0.82f).toInt().coerceAtLeast(200))
            } else if (currentChapterIdx < parsed.chapters.lastIndex) {
                PrefsManager.incrementReadingPages(this)
                currentChapterIdx++
                currentParagraphIdx = 0
                renderReaderChapter()
            }
        }
    }

    private fun epubGoPrev() {
        val parsed = openBookParsed ?: return
        val paged = PrefsManager.isEpubPageMode(this)
        if (paged) {
            if (currentPageIdx > 0) {
                currentPageIdx--
                currentParagraphIdx = currentPages[currentPageIdx].firstParagraphIndex
                renderCurrentPageSlice()
            } else if (currentChapterIdx > 0) {
                currentChapterIdx--
                val prevParas = parsed.chapters[currentChapterIdx].paragraphs
                currentParagraphIdx = (prevParas.size - 1).coerceAtLeast(0)
                renderReaderChapter()
            }
        } else {
            if (rvReaderParagraphs.canScrollVertically(-1)) {
                rvReaderParagraphs.scrollBy(0, -(rvReaderParagraphs.height * 0.82f).toInt().coerceAtLeast(200))
            } else if (currentChapterIdx > 0) {
                currentChapterIdx--
                currentParagraphIdx = 0
                renderReaderChapter()
            }
        }
    }

    private fun syncPageToCurrentParagraph() {
        if (PrefsManager.isEpubPageMode(this)) {
            val idx = currentPages.indexOfFirst {
                currentParagraphIdx in it.firstParagraphIndex..it.lastParagraphIndex
            }
            if (idx >= 0 && idx != currentPageIdx) {
                currentPageIdx = idx
                renderCurrentPageSlice()
            }
        } else {
            renderScrollChapter()
        }
    }

    private fun saveOpenBookProgress() {
        val meta = openBookMeta ?: return
        meta.lastChapter = currentChapterIdx
        meta.lastParagraph = currentParagraphIdx
        PrefsManager.saveBooks(this, books)
    }

    private fun showChaptersDialog() {
        val parsed = openBookParsed ?: return
        val titles = parsed.chapters.mapIndexed { i, ch -> "${i + 1}. ${ch.title}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Chapitres")
            .setSingleChoiceItems(titles, currentChapterIdx) { d, which ->
                stopTtsPlayback()
                currentChapterIdx = which
                currentParagraphIdx = 0
                renderReaderChapter()
                d.dismiss()
            }
            .showSafely()
    }

    private fun ensureTtsInitialized(onReady: () -> Unit) {
        if (ttsReady && tts != null) {
            onReady()
            return
        }
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                configureTtsAndRun(onReady)
            } else {
                // Fallback to system default engine if Google TTS wasn't explicitly available
                tts = TextToSpeech(this) { fallbackStatus ->
                    if (fallbackStatus == TextToSpeech.SUCCESS) {
                        configureTtsAndRun(onReady)
                    } else {
                        mainHandler.post {
                            Toast.makeText(this, "Synthèse vocale indisponible sur cet appareil", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
        tts = TextToSpeech(this, listener, PrefsManager.getTtsEngine(this).ifBlank { GOOGLE_TTS_PKG })
    }

    private fun configureTtsAndRun(onReady: () -> Unit) {
        val engine = tts ?: return
        ttsReady = true
        engine.language = Locale.FRANCE
        engine.setSpeechRate(PrefsManager.getTtsRate(this))
        val savedVoice = PrefsManager.getTtsVoice(this)
        if (savedVoice.isNotBlank()) {
            try {
                engine.voices?.firstOrNull { it.name == savedVoice }?.let { engine.voice = it }
            } catch (_: Exception) {}
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                mainHandler.post { if (ttsPlaying) advanceTtsAfterParagraph() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { stopTtsPlayback() }
            }
        })
        mainHandler.post { onReady() }
    }

    private fun startTtsPlayback() {
        ensureTtsInitialized {
            ttsPlaying = true
            volumeControlStream = AudioManager.STREAM_MUSIC
            updateReaderChromeVisibility()
            updateTtsButtons()
            speakCurrentParagraph()
        }
    }

    private fun stopTtsPlayback() {
        ttsPlaying = false
        volumeControlStream = AudioManager.USE_DEFAULT_STREAM_TYPE
        try { tts?.stop() } catch (_: Exception) {}
        updateReaderChromeVisibility()
        updateTtsButtons()
        if (!PrefsManager.isEpubPageMode(this) && openBookParsed != null) {
            renderScrollChapter()
        }
    }

    private fun speakCurrentParagraph() {
        val paras = currentChapterParagraphs()
        if (paras.isEmpty()) {
            stopTtsPlayback()
            return
        }
        if (currentParagraphIdx !in paras.indices) currentParagraphIdx = 0
        syncPageToCurrentParagraph()
        val text = paras[currentParagraphIdx]
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "p_${currentChapterIdx}_${currentParagraphIdx}")
    }

    private fun advanceTtsAfterParagraph() {
        val parsed = openBookParsed ?: return
        val paras = currentChapterParagraphs()
        if (currentParagraphIdx < paras.lastIndex) {
            currentParagraphIdx++
            speakCurrentParagraph()
        } else if (currentChapterIdx < parsed.chapters.lastIndex) {
            currentChapterIdx++
            currentParagraphIdx = 0
            renderReaderChapter()
            speakCurrentParagraph()
        } else {
            stopTtsPlayback()
            Toast.makeText(this, "Fin du livre atteinte", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateTtsButtons() {
        btnTtsPlayPause.text = if (ttsPlaying) "⏸ Pause" else "▶ Lire"
        btnTtsSpeed.text = String.format(Locale.US, "%.2gx", PrefsManager.getTtsRate(this))
    }

    private fun showVoicePickerDialog() {
        val engine = tts ?: return
        val voices: List<Voice> = try {
            (engine.voices ?: emptySet())
                .filter { it.locale?.language == "fr" }
                .sortedBy { it.name }
        } catch (_: Exception) { emptyList() }

        if (voices.isEmpty()) {
            Toast.makeText(this, "Aucune voix française détectée dans le moteur vocal", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = voices.mapIndexed { idx, v ->
            val net = if (v.isNetworkConnectionRequired) "En ligne" else "Hors ligne"
            "Voix FR ${idx + 1} ($net) — ${v.name.takeLast(14)}"
        }.toTypedArray()
        val curName = PrefsManager.getTtsVoice(this)
        val curIdx = voices.indexOfFirst { it.name == curName }.coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("Voix françaises")
            .setSingleChoiceItems(labels, curIdx) { d, which ->
                val chosen = voices[which]
                engine.voice = chosen
                PrefsManager.setTtsVoice(this, chosen.name)
                d.dismiss()
                if (ttsPlaying) speakCurrentParagraph()
            }
            .showSafely()
    }

    // ==================== GAME BOY / GBC EMULATOR (NEXT TO LIVRES) ====================

    private fun gbRomsDir(): File = File(filesDir, "gb_roms").apply { if (!exists()) mkdirs() }
    private fun gbSavesDir(): File = File(filesDir, "gb_saves").apply { if (!exists()) mkdirs() }
    private fun gbStatesDir(): File = File(filesDir, "gb_states").apply { if (!exists()) mkdirs() }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupGameBoy() {
        gbLibraryAdapter = CollectionAdapter(palette) {}
        rvGbLibrary.layoutManager = LinearLayoutManager(this)
        rvGbLibrary.adapter = gbLibraryAdapter

        val switchToBooks = View.OnClickListener {
            vibrateSoft()
            activeBooksSub = BOOKS_SUB_EPUB
            renderBooksTab()
            updateReaderChromeVisibility()
            applyCutoutAwareLayout()
        }
        val switchToGb = View.OnClickListener {
            vibrateSoft()
            activeBooksSub = BOOKS_SUB_GB
            renderBooksTab()
            updateReaderChromeVisibility()
            applyCutoutAwareLayout()
        }
        subBooksFromBooks.setOnClickListener(switchToBooks)
        subBooksFromGb.setOnClickListener(switchToBooks)
        subGbFromBooks.setOnClickListener(switchToGb)
        subGbFromGb.setOnClickListener(switchToGb)

        btnConfigEmulators.setOnClickListener {
            vibrateSoft()
            showAllEmulatorsConfigDialog()
        }

        btnImportGbRom.setOnClickListener {
            try {
                pickGbRomLauncher.launch(arrayOf("application/octet-stream", "*/*"))
            } catch (_: Exception) {
                Toast.makeText(this, "Sélecteur de fichiers indisponible", Toast.LENGTH_SHORT).show()
            }
        }

        btnGbBack.setOnClickListener { closeGbPlayer() }

        btnGbSaveState.setOnClickListener {
            val core = gbCore ?: return@setOnClickListener
            val meta = openGbRomMeta ?: return@setOnClickListener
            vibrateSoft()
            try {
                val data = core.saveState()
                File(gbStatesDir(), "${meta.id}.state").writeBytes(data)
                Toast.makeText(this, "Partie sauvegardée (Save State)", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Erreur sauvegarde : ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        btnGbLoadState.setOnClickListener {
            val core = gbCore ?: return@setOnClickListener
            val meta = openGbRomMeta ?: return@setOnClickListener
            val stFile = File(gbStatesDir(), "${meta.id}.state")
            if (!stFile.exists()) {
                Toast.makeText(this, "Aucune sauvegarde rapide trouvée", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            vibrateSoft()
            val ok = core.loadState(stFile.readBytes())
            Toast.makeText(this, if (ok) "Partie restaurée !" else "Sauvegarde invalide", Toast.LENGTH_SHORT).show()
        }

        btnGbPalette.setOnClickListener {
            vibrateSoft()
            val next = (PrefsManager.getGbPaletteIdx(this) + 1) % GameBoyCore.PAL_LABELS.size
            PrefsManager.setGbPaletteIdx(this, next)
            applyGbPaletteToCore()
            btnGbPalette.text = GameBoyCore.PAL_LABELS[next]
        }

        btnGbMute.setOnClickListener {
            vibrateSoft()
            val nextMuted = !PrefsManager.isGbMuted(this)
            PrefsManager.setGbMuted(this, nextMuted)
            gbCore?.setMuted(nextMuted)
            btnGbMute.text = if (nextMuted) "Muet" else "Son"
        }

        btnGbReset.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Redémarrer le jeu ?")
                .setPositiveButton("OK") { _, _ ->
                    saveGbSram()
                    gbCore?.reset()
                }
                .setNegativeButton("Annuler", null)
                .showSafely()
        }

        gbDpadView.onDirectionChanged = { up, down, left, right ->
            if (up || down || left || right) vibrateSoft()
            gbCore?.setDpadState(up, down, left, right)
        }

        bindGbButtonTouch(btnGbA, GameBoyCore.BTN_A)
        bindGbButtonTouch(btnGbB, GameBoyCore.BTN_B)
        bindGbButtonTouch(btnGbSelect, GameBoyCore.BTN_SELECT)
        bindGbButtonTouch(btnGbStart, GameBoyCore.BTN_START)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindGbButtonTouch(view: View, mask: Int) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    vibrateSoft()
                    v.alpha = 0.65f
                    gbCore?.setButton(mask, true)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.alpha = 1f
                    gbCore?.setButton(mask, false)
                    true
                }
                else -> false
            }
        }
    }

    private fun handleGbHardwareKey(keyCode: Int, down: Boolean): Boolean {
        if (activeTab != TAB_BOOKS || activeBooksSub != BOOKS_SUB_GB || gbPlayerContainer.visibility != View.VISIBLE) return false
        val core = gbCore ?: return false
        val mask = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> GameBoyCore.BTN_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> GameBoyCore.BTN_DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> GameBoyCore.BTN_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> GameBoyCore.BTN_RIGHT
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_Y -> GameBoyCore.BTN_A
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X -> GameBoyCore.BTN_B
            KeyEvent.KEYCODE_BUTTON_START -> GameBoyCore.BTN_START
            KeyEvent.KEYCODE_BUTTON_SELECT -> GameBoyCore.BTN_SELECT
            else -> return false
        }
        core.setButton(mask, down)
        return true
    }

    private fun updateBooksSubTabStyles() {
        val pairs = listOf(
            subBooksFromBooks to BOOKS_SUB_EPUB,
            subGbFromBooks to BOOKS_SUB_GB,
            subBooksFromGb to BOOKS_SUB_EPUB,
            subGbFromGb to BOOKS_SUB_GB
        )
        for ((tv, idx) in pairs) {
            val active = activeBooksSub == idx
            styleBox(tv, if (active) palette.accent else palette.surface, !active && !palette.flatUi, 14f)
            tv.setTextColor(if (active) palette.accentText else palette.textPrimary)
            tv.typeface = if (active) palette.typefaceBold else palette.typeface
        }
    }

    private fun importGbRomFromUri(uri: Uri) {
        // Persist read access right away so large Neo Geo / Dreamcast / PS1 / PSP / GC images never need copying
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: Exception) {}

        val rawName = queryDisplayName(uri) ?: "Jeu rétro"
        val candidates = EmulatorCatalog.detectCandidates(rawName)
        if (candidates.size == 1) {
            finalizeRetroGameImport(uri, rawName, candidates.first())
        } else {
            val labels = candidates.map { sys ->
                if (sys.supportsBuiltIn) "${sys.fullName} (moteur intégré)" else sys.fullName
            }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Console pour : ${rawName.take(28)}")
                .setItems(labels) { _, which ->
                    finalizeRetroGameImport(uri, rawName, candidates[which])
                }
                .setNegativeButton("Annuler", null)
                .showSafely()
        }
    }

    private fun finalizeRetroGameImport(uri: Uri, rawName: String, system: ConsoleSystem) {
        val id = UUID.randomUUID().toString()
        val fallbackTitle = rawName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { rawName }

        // Small GB/GBC ROMs are copied internally so the built-in pure-Kotlin core runs instantly offline
        if (system.supportsBuiltIn) {
            Toast.makeText(this, "Importation ${system.shortLabel}…", Toast.LENGTH_SHORT).show()
            ioExecutor.execute {
                try {
                    val rawBytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Fichier illisible")
                    if (rawBytes.size in 0x8000..(16 * 1024 * 1024)) {
                        val isCgb = system.id == "gbc" || GameBoyCore.isCgbRom(rawBytes)
                        val realSys = if (isCgb) "gbc" else "gb"
                        val fileName = "rom_${id.take(8)}.${if (isCgb) "gbc" else "gb"}"
                        File(gbRomsDir(), fileName).writeBytes(rawBytes)
                        val headerTitle = GameBoyCore.parseHeaderTitle(rawBytes, fallbackTitle)
                        val meta = RetroGameMeta(
                            id = id,
                            title = headerTitle,
                            systemId = realSys,
                            isInternalFile = true,
                            fileName = fileName,
                            contentUri = uri.toString()
                        )
                        mainHandler.post {
                            retroGames.add(0, meta)
                            PrefsManager.saveRetroGames(this, retroGames)
                            activeGameConsoleFilter = "all"
                            activeBooksSub = BOOKS_SUB_GB
                            renderBooksTab()
                            launchRetroGame(meta)
                        }
                        return@execute
                    }
                } catch (_: Exception) {}
                mainHandler.post {
                    Toast.makeText(this, "Impossible de copier cette ROM ${system.shortLabel}, ajout par lien direct.", Toast.LENGTH_SHORT).show()
                    addExternalRetroGame(id, fallbackTitle, system, uri)
                }
            }
            return
        }

        addExternalRetroGame(id, fallbackTitle, system, uri)
    }

    private fun addExternalRetroGame(id: String, title: String, system: ConsoleSystem, uri: Uri) {
        val meta = RetroGameMeta(
            id = id,
            title = title,
            systemId = system.id,
            isInternalFile = false,
            contentUri = uri.toString()
        )
        retroGames.add(0, meta)
        PrefsManager.saveRetroGames(this, retroGames)
        activeGameConsoleFilter = "all"
        activeBooksSub = BOOKS_SUB_GB
        renderBooksTab()

        val configuredPkg = PrefsManager.getEmulatorPackage(this, system.id)
        if (configuredPkg.isBlank()) {
            val biosNote = if (system.biosHint != null) "\n${system.biosHint}" else ""
            Toast.makeText(this, "${system.fullName} ajouté ! Choisissez votre émulateur.$biosNote", Toast.LENGTH_LONG).show()
            showEmulatorPickerForConsole(system) { pkg ->
                launchExternalGame(meta, system, pkg)
            }
        } else {
            Toast.makeText(this, "$title (${system.shortLabel}) ajouté !", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderGameConsoleFilterChips() {
        llGameConsoleFilters.removeAllViews()
        val presentIds = retroGames.map { it.systemId }.distinct()
        if (activeGameConsoleFilter != "all" && activeGameConsoleFilter !in presentIds) {
            activeGameConsoleFilter = "all"
        }
        val chipList = mutableListOf("all" to "Toutes (${retroGames.size})")
        for (sid in presentIds) {
            val sys = EmulatorCatalog.getSystem(sid)
            val cnt = retroGames.count { it.systemId == sid }
            chipList.add(sid to "${sys.shortLabel} ($cnt)")
        }
        hsvGameConsoleFilters.visibility = if (presentIds.isEmpty()) View.GONE else View.VISIBLE

        for ((code, label) in chipList) {
            val active = activeGameConsoleFilter == code
            val chip = TextView(this).apply {
                text = label
                typeface = if (active) palette.typefaceBold else palette.typeface
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f * palette.fontScale.coerceAtMost(1.12f))
                setTextColor(if (active) palette.accentText else palette.textPrimary)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                styleBox(this, if (active) palette.accent else palette.surface, !active && !palette.flatUi, 14f)
                setOnClickListener {
                    vibrateSoft()
                    activeGameConsoleFilter = code
                    renderGbLibrary()
                }
            }
            llGameConsoleFilters.addView(chip)
        }
    }

    private fun resolveEmulatorLabel(system: ConsoleSystem): String {
        val pkg = PrefsManager.getEmulatorPackage(this, system.id)
        return when {
            pkg == EmulatorCatalog.PKG_BUILTIN || (pkg.isBlank() && system.supportsBuiltIn) -> "Intégré"
            pkg == EmulatorCatalog.PKG_AUTO -> "Auto (Android)"
            pkg.isBlank() -> "À configurer"
            else -> allApps.firstOrNull { it.packageName == pkg }?.label ?: pkg
        }
    }

    private fun renderGbLibrary() {
        renderGameConsoleFilterChips()
        val filtered = if (activeGameConsoleFilter == "all") {
            retroGames
        } else {
            retroGames.filter { it.systemId == activeGameConsoleFilter }
        }
        tvGbEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        rvGbLibrary.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE

        val rows = filtered.map { g ->
            val sys = EmulatorCatalog.getSystem(g.systemId)
            val tags = mutableListOf(sys.shortLabel, resolveEmulatorLabel(sys))
            if (g.isInternalFile && File(gbSavesDir(), "${g.id}.sav").exists()) tags.add("SAV")
            if (g.isInternalFile && File(gbStatesDir(), "${g.id}.state").exists()) tags.add("State")
            CollectionListRow.Item(
                title = g.title,
                subtitle = tags.joinToString(" · "),
                action1Label = "Jouer",
                onAction1 = { launchRetroGame(g) },
                action2Label = "•••",
                onAction2 = { showRetroGameOptionsDialog(g) },
                onRowClick = { launchRetroGame(g) }
            )
        }
        gbLibraryAdapter.update(rows, palette)
    }

    private fun showRetroGameOptionsDialog(game: RetroGameMeta) {
        val sys = EmulatorCatalog.getSystem(game.systemId)
        val options = arrayOf(
            "Jouer",
            "Émulateur pour ${sys.shortLabel} (${resolveEmulatorLabel(sys)})",
            "Changer la console (${sys.fullName})",
            "Supprimer ce jeu"
        )
        AlertDialog.Builder(this)
            .setTitle(game.title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> launchRetroGame(game)
                    1 -> showEmulatorPickerForConsole(sys) { renderGbLibrary() }
                    2 -> {
                        val names = EmulatorCatalog.SYSTEMS.map { it.fullName }.toTypedArray()
                        val curIdx = EmulatorCatalog.SYSTEMS.indexOfFirst { it.id == game.systemId }.coerceAtLeast(0)
                        AlertDialog.Builder(this)
                            .setTitle("Console de ${game.title.take(22)}")
                            .setSingleChoiceItems(names, curIdx) { d, w ->
                                val idx = retroGames.indexOfFirst { it.id == game.id }
                                if (idx >= 0) {
                                    val newSys = EmulatorCatalog.SYSTEMS[w]
                                    retroGames[idx] = game.copy(systemId = newSys.id)
                                    PrefsManager.saveRetroGames(this, retroGames)
                                }
                                d.dismiss()
                                renderGbLibrary()
                            }
                            .showSafely()
                    }
                    3 -> deleteRetroGame(game)
                }
            }
            .setNegativeButton("Fermer", null)
            .showSafely()
    }

    private fun showAllEmulatorsConfigDialog() {
        val rows = EmulatorCatalog.SYSTEMS.map { sys ->
            "${sys.fullName}  —  ${resolveEmulatorLabel(sys)}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Émulateurs par console")
            .setItems(rows) { _, which ->
                val sys = EmulatorCatalog.SYSTEMS[which]
                showEmulatorPickerForConsole(sys) { renderGbLibrary() }
            }
            .setPositiveButton("OK", null)
            .showSafely()
    }

    private fun showEmulatorPickerForConsole(system: ConsoleSystem, onPicked: (String) -> Unit) {
        val sortedApps = allApps.sortedBy { it.label.lowercase(Locale.FRANCE) }
        val exactEmus = sortedApps.filter { EmulatorCatalog.isMatchingEmulator(it, system) }
        val otherEmus = sortedApps.filter { !EmulatorCatalog.isMatchingEmulator(it, system) && EmulatorCatalog.isAnyEmulator(it) }
        val restApps = sortedApps.filter { !EmulatorCatalog.isMatchingEmulator(it, system) && !EmulatorCatalog.isAnyEmulator(it) }

        val labels = mutableListOf<String>()
        val pkgs = mutableListOf<String>()

        if (system.supportsBuiltIn) {
            labels.add("★ Moteur intégré (pur Kotlin, sans appli)")
            pkgs.add(EmulatorCatalog.PKG_BUILTIN)
        }
        labels.add("Sélecteur Android (demander à chaque fois)")
        pkgs.add(EmulatorCatalog.PKG_AUTO)

        for (a in exactEmus) {
            labels.add("★ ${a.label}${if (a.isWorkProfile) " [PRO]" else ""}")
            pkgs.add(a.packageName)
        }
        for (a in otherEmus) {
            labels.add("▸ ${a.label}${if (a.isWorkProfile) " [PRO]" else ""}")
            pkgs.add(a.packageName)
        }
        for (a in restApps) {
            labels.add("${a.label}${if (a.isWorkProfile) " [PRO]" else ""}")
            pkgs.add(a.packageName)
        }

        val curPkg = PrefsManager.getEmulatorPackage(this, system.id)
        val curIdx = pkgs.indexOf(curPkg).coerceAtLeast(0)
        val titleSuffix = if (exactEmus.isEmpty()) " (recommandé : ${system.recommendedApps.substringBefore(',')})" else ""

        AlertDialog.Builder(this)
            .setTitle("${system.shortLabel}$titleSuffix")
            .setSingleChoiceItems(labels.toTypedArray(), curIdx) { d, which ->
                val chosen = pkgs[which]
                PrefsManager.setEmulatorPackage(this, system.id, chosen)
                d.dismiss()
                if (system.biosHint != null && chosen != EmulatorCatalog.PKG_BUILTIN) {
                    Toast.makeText(this, system.biosHint, Toast.LENGTH_LONG).show()
                }
                onPicked(chosen)
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    private fun launchRetroGame(game: RetroGameMeta) {
        val sys = EmulatorCatalog.getSystem(game.systemId)
        val chosenPkg = PrefsManager.getEmulatorPackage(this, sys.id)
        val useBuiltIn = sys.supportsBuiltIn &&
            game.isInternalFile &&
            (chosenPkg.isBlank() || chosenPkg == EmulatorCatalog.PKG_BUILTIN)

        if (useBuiltIn) {
            launchGbRom(GbRomMeta(game.id, game.title, game.fileName, sys.id == "gbc"))
            return
        }

        if (chosenPkg.isBlank()) {
            showEmulatorPickerForConsole(sys) { pkg ->
                if (pkg == EmulatorCatalog.PKG_BUILTIN && game.isInternalFile && sys.supportsBuiltIn) {
                    launchGbRom(GbRomMeta(game.id, game.title, game.fileName, sys.id == "gbc"))
                } else {
                    launchExternalGame(game, sys, pkg)
                }
            }
            return
        }

        launchExternalGame(game, sys, chosenPkg)
    }

    private fun launchExternalGame(game: RetroGameMeta, system: ConsoleSystem, pkg: String) {
        val uriStr = game.contentUri
        val uri = if (uriStr.isNotBlank()) try { Uri.parse(uriStr) } catch (_: Exception) { null } else null

        if (pkg == EmulatorCatalog.PKG_AUTO) {
            if (uri == null) {
                Toast.makeText(this, "Lien du jeu manquant — réimportez le fichier", Toast.LENGTH_SHORT).show()
                return
            }
            val detectedMime = try { contentResolver.getType(uri) } catch (_: Exception) { null }
                ?.takeIf { it.isNotBlank() } ?: EmulatorCatalog.mimeForFile(game.title)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, detectedMime)
                clipData = ClipData.newRawUri(game.title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(Intent.createChooser(intent, "Lancer avec…"))
            } catch (_: Exception) {
                Toast.makeText(this, "Aucun émulateur compatible trouvé (${system.recommendedApps})", Toast.LENGTH_LONG).show()
            }
            return
        }

        // 1. Try launching the ROM directly into the chosen emulator with URI read grant
        if (uri != null) {
            val resolvedMime = try { contentResolver.getType(uri) } catch (_: Exception) { null }
            val mimeCandidates = listOfNotNull(resolvedMime?.takeIf { it.isNotBlank() }, EmulatorCatalog.mimeForFile(game.title), "application/octet-stream", "*/*").distinct()
            for (mime in mimeCandidates) {
                try {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, mime)
                        setPackage(pkg)
                        clipData = ClipData.newRawUri(game.title, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                    return
                } catch (_: Exception) {}
            }
        }

        // 2. Fallback: open the emulator app itself (many standalone emulators scan their own folder)
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            try {
                startActivity(launchIntent)
                val appLabel = allApps.firstOrNull { it.packageName == pkg }?.label ?: system.shortLabel
                Toast.makeText(this, "Ouverture de $appLabel — choisissez « ${game.title} » dans l'émulateur", Toast.LENGTH_LONG).show()
                return
            } catch (_: Exception) {}
        }

        Toast.makeText(this, "Émulateur introuvable. Installez : ${system.recommendedApps}", Toast.LENGTH_LONG).show()
    }

    private fun launchGbRom(meta: GbRomMeta) {
        val file = File(gbRomsDir(), meta.fileName)
        if (!file.exists()) {
            Toast.makeText(this, "Fichier ROM introuvable", Toast.LENGTH_SHORT).show()
            return
        }
        ioExecutor.execute {
            try {
                val bytes = file.readBytes()
                val core = GameBoyCore(bytes)
                val savFile = File(gbSavesDir(), "${meta.id}.sav")
                if (savFile.exists()) {
                    try { core.importSaveRam(savFile.readBytes()) } catch (_: Exception) {}
                }
                core.setMuted(PrefsManager.isGbMuted(this))
                mainHandler.post {
                    stopGbLoop(saveRam = true)
                    openGbRomMeta = meta
                    gbCore = core
                    applyGbPaletteToCore()
                    tvGbTitle.text = meta.title
                    updateBatteryDisplay()
                    activeBooksSub = BOOKS_SUB_GB
                    renderBooksTab()
                    updateReaderChromeVisibility()
                    applyCutoutAwareLayout()
                    startGbLoop()
                }
            } catch (e: Exception) {
                mainHandler.post {
                    Toast.makeText(this, "Erreur lancement ROM : ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun closeGbPlayer() {
        stopStepSensor()
        stopBikeSpeedGps(clearToggle = true)
        stopGbLoop(saveRam = true)
        gbCore?.releaseAudio()
        gbCore = null
        openGbRomMeta = null
        renderBooksTab()
        updateReaderChromeVisibility()
        applyCutoutAwareLayout()
    }

    private fun deleteRetroGame(game: RetroGameMeta) {
        AlertDialog.Builder(this)
            .setTitle("Supprimer ce jeu ?")
            .setMessage(game.title)
            .setPositiveButton("OK") { _, _ ->
                if (game.isInternalFile && game.fileName.isNotBlank()) {
                    File(gbRomsDir(), game.fileName).delete()
                }
                File(gbSavesDir(), "${game.id}.sav").delete()
                File(gbStatesDir(), "${game.id}.state").delete()
                retroGames.removeAll { it.id == game.id }
                PrefsManager.saveRetroGames(this, retroGames)
                renderGbLibrary()
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    private fun saveGbSram() {
        val meta = openGbRomMeta ?: return
        val core = gbCore ?: return
        if (!core.sramDirty) return
        val sav = core.exportSaveRam() ?: return
        try {
            File(gbSavesDir(), "${meta.id}.sav").writeBytes(sav)
        } catch (_: Exception) {}
    }

    private fun applyGbPaletteToCore() {
        val mode = PrefsManager.getGbPaletteIdx(this)
        gbCore?.setPaletteMode(mode, palette.bg, palette.textMuted, palette.textSecondary, palette.textPrimary)
    }

    private fun styleGbPlayerUi() {
        gbPlayerContainer.setBackgroundColor(palette.bg)
        styleText(btnGbBack, 16f, true, palette.textPrimary)
        styleText(tvGbTitle, 12.5f, true, palette.textPrimary)
        styleText(tvGbClock, 11.5f, true, palette.textSecondary)

        val palIdx = PrefsManager.getGbPaletteIdx(this)
        btnGbPalette.text = GameBoyCore.PAL_LABELS[palIdx]
        btnGbMute.text = if (PrefsManager.isGbMuted(this)) "Muet" else "Son"

        for (b in listOf(btnGbSaveState, btnGbLoadState, btnGbPalette, btnGbMute, btnGbReset)) {
            styleBox(b, palette.surface, true, 8f)
            styleText(b, 11.5f, true, palette.textPrimary)
        }

        gbDpadView.applyStyle(palette)
        for (ab in listOf(btnGbA, btnGbB)) {
            ab.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(palette.accent)
                setStroke(dp(1), palette.border)
            }
            ab.setTextColor(palette.accentText)
            ab.typeface = palette.typefaceBold
        }
        for (ss in listOf(btnGbSelect, btnGbStart)) {
            styleBox(ss, palette.surface, true, 16f)
            ss.setTextColor(palette.textPrimary)
            ss.typeface = palette.typefaceBold
        }
    }

    private fun startGbLoop() {
        if (gbRunning || gbCore == null) return
        gbRunning = true
        gbThread = Thread({
            val frameNs = 16_742_706L
            var lastSaveMs = System.currentTimeMillis()
            var lastShotMs = 0L
            var nextFrameNs = System.nanoTime()
            while (gbRunning) {
                val core = gbCore ?: break
                try {
                    core.runFrame()
                    gbScreenView.postFrame(core.framebuffer)
                } catch (_: Exception) {
                    break
                }
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastShotMs >= 3_000L) {
                    lastShotMs = nowMs
                    saveGameShot()
                }
                if (nowMs - lastSaveMs >= 10_000L) {
                    lastSaveMs = nowMs
                    saveGbSram()
                }
                nextFrameNs += frameNs
                val sleepNs = nextFrameNs - System.nanoTime()
                if (sleepNs > 0L) {
                    try { Thread.sleep(sleepNs / 1_000_000L, (sleepNs % 1_000_000L).toInt()) } catch (_: InterruptedException) { break }
                } else {
                    nextFrameNs = System.nanoTime()
                }
            }
        }, "GB-Emu").apply {
            isDaemon = true
            start()
        }
    }

    private fun saveGameShot() {
        try {
            val bmp = gbScreenView.snapshot()
            java.io.File(filesDir, "game_shot.png").outputStream().use {
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        } catch (_: Exception) {}
    }

    private fun stopGbLoop(saveRam: Boolean) {
        saveGameShot()
        gbRunning = false
        try { gbThread?.join(250L) } catch (_: Exception) {}
        gbThread = null
        if (saveRam) saveGbSram()
    }

    // ==================== SPORTS TAB (LIVE FOOTBALL SCORES) ====================

    private fun setupSports() {
        sportMatchAdapter = SportMatchAdapter(palette) { match ->
            if (match.link.isNotBlank()) {
                openUrl(match.link)
            }
        }
        rvSports.layoutManager = LinearLayoutManager(this)
        rvSports.adapter = sportMatchAdapter
        rvSports.isVerticalScrollBarEnabled = false

        btnSportTopRefresh.setOnClickListener {
            vibrateSoft()
            refreshSportsAsync(notifyUser = true)
        }
        btnSportsDrawer.setOnClickListener {
            vibrateSoft()
            toggleSportsDrawer()
        }
        tvSportsHeader.setOnClickListener {
            vibrateSoft()
            toggleSportsDrawer()
        }
        sportsDrawerScrim.setOnClickListener { closeSportsDrawer() }
        renderSportLeagueChips()
    }

    private fun toggleSportsDrawer() {
        if (sportsDrawerOpen) closeSportsDrawer() else openSportsDrawer()
    }

    private fun openSportsDrawer() {
        sportsDrawerOpen = true
        renderSportsDrawer()
        sportsDrawerScrim.visibility = View.VISIBLE
        sportsDrawerPanel.visibility = View.VISIBLE
    }

    private fun closeSportsDrawer() {
        sportsDrawerOpen = false
        if (::sportsDrawerScrim.isInitialized) sportsDrawerScrim.visibility = View.GONE
        if (::sportsDrawerPanel.isInitialized) sportsDrawerPanel.visibility = View.GONE
    }

    private fun renderSportsDrawer() {
        if (!::sportsDrawerList.isInitialized) return
        val selectedCat = PrefsManager.getSportCategory(this)
        styleBox(sportsDrawerPanel, if (palette.isEInkMax) palette.bg else palette.surface, true, 0f)
        tvSportsDrawerTitle.text = "Disciplines"
        styleText(tvSportsDrawerTitle, TypeScale.TITLE, true, palette.textPrimary)
        sportsDrawerList.removeAllViews()
        val dividerCol = ColorUtils.setAlphaComponent(palette.border, 95)

        for (cat in SportsRepository.CATEGORIES) {
            val active = cat.id == selectedCat
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(11), dp(14), dp(11))
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener {
                    vibrateSoft()
                    closeSportsDrawer()
                    if (cat.id != PrefsManager.getSportCategory(this@MainActivity)) {
                        PrefsManager.setSportCategory(this@MainActivity, cat.id)
                        PrefsManager.setSportLeague(this@MainActivity, SportsRepository.defaultLeagueFor(cat.id))
                        sportMatches = emptyList()
                        homeSportOffset = 0
                    }
                    renderSportsTab()
                    refreshSportsAsync(notifyUser = false)
                }
            }
            val tvGlyph = TextView(this).apply {
                text = cat.glyph
                textSize = TypeScale.GLYPH * palette.fontScale.coerceAtMost(1.15f)
                gravity = Gravity.CENTER
            }
            val tvLabel = TextView(this).apply {
                text = cat.label
                typeface = if (active) palette.typefaceBold else palette.typeface
                setTextColor(if (active) palette.accent else palette.textPrimary)
                letterSpacing = palette.letterSpacingExtra
                setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.TITLE * palette.fontScale)
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (active) palette.accent else Color.TRANSPARENT)
                }
            }
            row.addView(tvGlyph, LinearLayout.LayoutParams(dp(30), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10) })
            row.addView(tvLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginStart = dp(8) })
            sportsDrawerList.addView(row)
            sportsDrawerList.addView(View(this).apply { setBackgroundColor(dividerCol) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
        }
    }

    private fun renderSportLeagueChips() {
        llSportLeagues.removeAllViews()
        val cat = SportsRepository.categoryOf(PrefsManager.getSportCategory(this))
        val selectedCode = PrefsManager.getSportLeague(this).let { code ->
            if (cat.leagues.any { it.code == code }) code else cat.leagues.first().code
        }
        styleBox(btnSportsDrawer, palette.surface, !palette.flatUi, 10f)
        styleText(btnSportsDrawer, TypeScale.GLYPH, true, palette.textPrimary)
        for (lg in cat.leagues) {
            val active = lg.code == selectedCode
            val chip = TextView(this).apply {
                text = lg.label
                typeface = if (active) palette.typefaceBold else palette.typeface
                letterSpacing = palette.letterSpacingExtra
                setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.META * palette.fontScale)
                setTextColor(if (active) palette.accentText else palette.textPrimary)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                styleBox(this, if (active) palette.accent else palette.surface, !active && !palette.flatUi, 14f)
                setOnClickListener {
                    vibrateSoft()
                    PrefsManager.setSportLeague(this@MainActivity, lg.code)
                    sportMatches = emptyList()
                    homeSportOffset = 0
                    renderSportsTab()
                    refreshSportsAsync(notifyUser = false)
                }
            }
            llSportLeagues.addView(chip)
        }
    }

    private fun renderSportsTab() {
        val cat = SportsRepository.categoryOf(PrefsManager.getSportCategory(this))
        val code = PrefsManager.getSportLeague(this).let { c ->
            if (cat.leagues.any { it.code == c }) c else cat.leagues.first().code
        }
        val lgName = cat.leagues.firstOrNull { it.code == code }?.label ?: cat.label
        val header = if (lgName.equals(cat.label, true)) {
            cat.label.uppercase(Locale.FRANCE)
        } else {
            "${cat.label.uppercase(Locale.FRANCE)} — ${lgName.uppercase(Locale.FRANCE)}"
        }
        tvSportsHeader.text = "$header  ≡"
        renderSportLeagueChips()
        if (sportsDrawerOpen) renderSportsDrawer()

        if (sportsLoading && sportMatches.isEmpty()) {
            tvSportsEmpty.text = "Chargement ${cat.label}…"
            tvSportsEmpty.visibility = View.VISIBLE
            rvSports.visibility = View.GONE
        } else if (sportMatches.isEmpty()) {
            tvSportsEmpty.text = "Aucun résultat ou article disponible pour ${cat.label} ($lgName).\nTouchez ≡ pour changer de sport ou appuyez sur ↻."
            tvSportsEmpty.visibility = View.VISIBLE
            rvSports.visibility = View.GONE
        } else {
            tvSportsEmpty.visibility = View.GONE
            rvSports.visibility = View.VISIBLE
            sportMatchAdapter.update(sportMatches, palette)
        }
    }

    private fun refreshSportsAsync(notifyUser: Boolean) {
        if (sportsLoading) return
        sportsLoading = true
        if (activeTab == TAB_COLLECTIONS && activeCollSub == COLL_SPORTS) renderSportsTab()
        val catId = PrefsManager.getSportCategory(this)
        val cat = SportsRepository.categoryOf(catId)
        val league = PrefsManager.getSportLeague(this).let { c ->
            if (cat.leagues.any { it.code == c }) c else cat.leagues.first().code
        }
        ioExecutor.execute {
            val fetched = SportsRepository.fetchSport(catId, league)
            val timeStr = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date())
            mainHandler.post {
                sportsLoading = false
                lastSportsFetchMs = System.currentTimeMillis()
                sportMatches = fetched
                homeSportOffset = 0
                renderHomeNewsAndSport()
                tvSportsUpdated.text = "MàJ $timeStr"
                if (activeTab == TAB_COLLECTIONS && activeCollSub == COLL_SPORTS) renderSportsTab()
                if (notifyUser) {
                    Toast.makeText(this, "${fetched.size} élément(s) ${cat.label} chargé(s)", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // ==================== RED DOT MENU (WITH CONTACTS!) & 2ND BUTTON MENU ====================

    private fun openRedDotMenu() {
        // Pure text only — no icons or symbols, v2 hold-drag-release style
        val items = mutableListOf<QuickMenuAction>()
        items.add(QuickMenuAction("Messages") { showTab(TAB_HUB) })
        items.add(QuickMenuAction("Applications récentes") { showRecentCards() })
        items.add(QuickMenuAction("Contacts") { showTab(TAB_CONTACTS) })
        items.add(QuickMenuAction("Paramètres") { showTab(TAB_SETTINGS) })
        items.add(QuickMenuAction("Téléphone") {
            try { startActivity(Intent(Intent.ACTION_DIAL)) } catch (_: Exception) {}
        })
        items.add(QuickMenuAction("Messages (SMS)") {
            val smsApp = HubOverlay.resolveDefaultSmsApp(this, visibleApps())
            if (smsApp != null) AppRepository.launchApp(this, smsApp) else sendSms("", "")
        })
        items.add(QuickMenuAction("Appareil photo") {
            try { startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) } catch (_: Exception) {}
        })
        items.add(QuickMenuAction("Lecteur de musique") { openMusicPlayerApp() })
        items.add(QuickMenuAction("Nouvelle note") {
            activeCollSub = COLL_NOTES
            showTab(TAB_COLLECTIONS)
            etCollInput.requestFocus()
        })
        items.add(QuickMenuAction("Livres EPUB") { activeBooksSub = BOOKS_SUB_EPUB; showTab(TAB_BOOKS) })
        items.add(QuickMenuAction("Jeux & Émulateurs") { activeBooksSub = BOOKS_SUB_GB; showTab(TAB_BOOKS) })
        items.add(QuickMenuAction("Sport") { activeCollSub = COLL_SPORTS; showTab(TAB_COLLECTIONS) })
        items.add(QuickMenuAction("E-Ink Blanc") { setEInkMode(PrefsManager.EINK_WHITE) })
        items.add(QuickMenuAction("E-Ink Noir") { setEInkMode(PrefsManager.EINK_BLACK) })
        items.add(QuickMenuAction("Mode Standard") { setEInkMode(PrefsManager.EINK_OFF) })

        val pinnedKeys = PrefsManager.getPinnedApps(this)
        val pinnedApps = allApps.filter { pinnedKeys.contains(it.uniqueKey()) }
        for (app in pinnedApps) {
            items.add(QuickMenuAction(app.label) { AppRepository.launchApp(this, app) })
        }

        // Tri du menu : utilisation (plus utilisé en bas, près du pouce),
        // alphabétique, ou manuel (ordre d'origine).
        val sortPrefs = getSharedPreferences("eink_ui", MODE_PRIVATE)
        val sortMode = sortPrefs.getInt("red_dot_sort", 0)
        val usage = sortPrefs.getStringSet("red_dot_usage", emptySet()) ?: emptySet()
        fun countOf(label: String) = usage.firstOrNull { it.startsWith("$label=") }
            ?.substringAfter("=")?.toIntOrNull() ?: 0
        val sorted = when (sortMode) {
            1 -> items.sortedBy { it.label.lowercase() }
            2 -> {
                val order = sortPrefs.getString("red_dot_manual_order", "")?.split("|") ?: emptyList()
                items.sortedBy { val i = order.indexOf(it.label); if (i < 0) Int.MAX_VALUE else i }
            }
            else -> items.sortedBy { countOf(it.label) }
        }.map { item ->
            QuickMenuAction(item.label) {
                val set = (sortPrefs.getStringSet("red_dot_usage", emptySet()) ?: emptySet())
                    .filter { !it.startsWith("${item.label}=") }.toMutableSet()
                set.add("${item.label}=${countOf(item.label) + 1}")
                sortPrefs.edit().putStringSet("red_dot_usage", set).apply()
                item.execute()
            }
        }
        val sortLabel = listOf("Tri : Utilisation", "Tri : Alphabétique", "Tri : Manuel")[sortMode]
        val withHeader = listOf(QuickMenuAction(sortLabel) {
            sortPrefs.edit().putInt("red_dot_sort", (sortMode + 1) % 3).apply()
            openRedDotMenu()
        }) + sorted
        items.clear(); items.addAll(withHeader)

        val alignLeft = PrefsManager.isDotOnLeft(this)
        val redAccent = if (palette.themePreset == PrefsManager.THEME_MATRIX && !palette.isEInkMax) Color.parseColor("#E6192E") else palette.accent
        showFloatingActionMenu(items, redAccent, alignLeft)
    }

    private fun openSecondDotMenu() {
        val items = mutableListOf<QuickMenuAction>()
        val keys = PrefsManager.getSecondDotApps(this)
        val pinnedApps = allApps.filter { keys.contains(it.uniqueKey()) }
        for (app in pinnedApps) {
            items.add(QuickMenuAction(app.label) { AppRepository.launchApp(this, app) })
        }
        items.add(QuickMenuAction("Gérer les raccourcis") { showSecondDotAppsPicker() })
        val alignLeft = !PrefsManager.isDotOnLeft(this)
        val blueAccent = if (palette.themePreset == PrefsManager.THEME_MATRIX && !palette.isEInkMax) Color.parseColor("#1877F2") else palette.secondAccent
        showFloatingActionMenu(items, blueAccent, alignLeft)
    }

    private fun showFloatingActionMenu(items: List<QuickMenuAction>, accentColor: Int, alignLeft: Boolean) {
        activeFloatingActions = items
        activeFloatingAccent = accentColor
        floatingMenuItemViews.clear()
        hoveredMenuIdx = -1

        llRedDotMenu.removeAllViews()
        llRedDotMenu.background = null
        redDotScrim.setBackgroundColor(palette.scrim)
        styleBox(redDotCard, palette.bg, true, 16f, borderOverride = accentColor)

        val lpCard = redDotCard.layoutParams as FrameLayout.LayoutParams
        lpCard.gravity = Gravity.BOTTOM or (if (alignLeft) Gravity.START else Gravity.END)
        lpCard.bottomMargin = dp(68) + lastImeBottomPx
        lpCard.height = FrameLayout.LayoutParams.WRAP_CONTENT
        redDotCard.layoutParams = lpCard

        val compact = items.size >= 10
        val padV = if (compact) dp(7) else dp(9)
        val gapBottom = if (compact) dp(4) else dp(5)
        val textSp = (if (compact) 13.5f else 14.5f) * palette.fontScale.coerceAtMost(1.22f)

        items.forEachIndexed { idx, action ->
            val btn = TextView(this).apply {
                text = action.label
                typeface = palette.typefaceBold
                setTextColor(palette.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                letterSpacing = palette.letterSpacingExtra
                setPadding(dp(14), padV, dp(14), padV)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                if (idx < items.lastIndex) lp.bottomMargin = gapBottom
                layoutParams = lp
                styleBox(this, palette.surface, !palette.flatUi || palette.isEInkMax, 10f)
                setOnClickListener {
                    closeRedDotMenu()
                    action.execute()
                }
                setOnLongClickListener {
                    val sp = getSharedPreferences("eink_ui", MODE_PRIVATE)
                    if (sp.getInt("red_dot_sort", 0) == 2 && idx > 1) {
                        val labels = items.drop(1).map { it.label }.toMutableList()
                        val pos = idx - 1
                        val tmp = labels[pos - 1]; labels[pos - 1] = labels[pos]; labels[pos] = tmp
                        sp.edit().putString("red_dot_manual_order", labels.joinToString("|")).apply()
                        closeRedDotMenu()
                        openRedDotMenu()
                    }
                    true
                }
            }
            floatingMenuItemViews.add(btn)
            llRedDotMenu.addView(btn)
        }

        // Measure synchronously against real screen height so the card height & rounded bottom border render crisply on frame 1
        val screenH = rootContainer.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val maxCardH = (screenH - dp(78) - lastCutoutTopPx - dp(14) - lastImeBottomPx).coerceAtLeast(dp(220))
        val innerWidth = (dp(255) - dp(12)).coerceAtLeast(dp(160))
        llRedDotMenu.measure(
            View.MeasureSpec.makeMeasureSpec(innerWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val desiredCardH = llRedDotMenu.measuredHeight + dp(12)
        val finalCardH = if (desiredCardH > maxCardH) maxCardH else FrameLayout.LayoutParams.WRAP_CONTENT
        redDotCard.layoutParams = (redDotCard.layoutParams as FrameLayout.LayoutParams).apply {
            height = finalCardH
        }
        redDotScrollView.scrollTo(0, 0)
        redDotScrim.visibility = View.VISIBLE
        redDotScrim.post {
            val lp = redDotCard.layoutParams as FrameLayout.LayoutParams
            val room = redDotScrim.height - redDotScrim.paddingTop - redDotScrim.paddingBottom -
                lp.bottomMargin - lastCutoutTopPx - dp(14)
            lp.height = minOf(desiredCardH, room)
            redDotCard.layoutParams = lp
        }
    }

    private fun updateFloatingMenuHover(rawX: Float, rawY: Float) {
        val scrollLoc = IntArray(2)
        redDotScrollView.getLocationOnScreen(scrollLoc)
        val visTop = scrollLoc[1]
        val visBot = scrollLoc[1] + redDotScrollView.height

        // Gentle auto-scroll when dragging near the top/bottom edge of a scrollable menu
        if (redDotScrollView.canScrollVertically(1) && rawY >= visBot - dp(28) && rawY <= visBot + dp(18)) {
            redDotScrollView.scrollBy(0, dp(10))
        } else if (redDotScrollView.canScrollVertically(-1) && rawY <= visTop + dp(28) && rawY >= visTop - dp(18)) {
            redDotScrollView.scrollBy(0, -dp(10))
        }

        var found = -1
        val loc = IntArray(2)
        for (i in floatingMenuItemViews.indices) {
            val v = floatingMenuItemViews[i]
            v.getLocationOnScreen(loc)
            val itemCenterY = loc[1] + v.height / 2
            if (itemCenterY < visTop || itemCenterY > visBot) continue
            if (rawX >= loc[0] - dp(24) && rawX <= loc[0] + v.width + dp(24) &&
                rawY >= loc[1] && rawY <= loc[1] + v.height
            ) {
                found = i
                break
            }
        }
        if (found != hoveredMenuIdx) {
            hoveredMenuIdx = found
            if (found != -1) vibrateSoft()
            for (i in floatingMenuItemViews.indices) {
                val tv = floatingMenuItemViews[i]
                val sel = i == hoveredMenuIdx
                tv.setTextColor(if (sel) BubblesView.bestContrastTextColor(activeFloatingAccent, palette.bg) else palette.textPrimary)
                styleBox(
                    tv,
                    if (sel) activeFloatingAccent else palette.surface,
                    !palette.flatUi || palette.isEInkMax,
                    10f
                )
            }
        }
    }

    private fun closeRedDotMenu() {
        redDotScrim.visibility = View.GONE
        hoveredMenuIdx = -1
    }

    // ==================== SETTINGS (THEMES, MATRIX/CYBERPUNK, COLORS, WALLPAPER, ICONS, LAYOUT) ====================

    private fun setupSettings() {
        btnSetTheme.setOnClickListener { showThemePresetPicker() }
        findViewById<TextView>(R.id.btnSetTtsEngine).setOnClickListener { showTtsEnginePicker() }
        btnSetEInkMax.setOnClickListener { showEInkModePicker() }
        btnSetFontStyle.setOnClickListener { showFontPicker() }
        btnSetTextSize.setOnClickListener { showTextSizePicker() }
        btnSetFlatUi.setOnClickListener {
            PrefsManager.setFlatUi(this, !PrefsManager.isFlatUi(this))
            applyThemeToUi()
        }
        btnSetDockStyle.setOnClickListener {
            PrefsManager.setDockUseIcons(this, !PrefsManager.isDockUseIcons(this))
            applyThemeToUi()
        }
        btnSetDockOrder.setOnClickListener { showDockOrderDialog() }
        btnSetHoldPageNav.setOnClickListener {
            val next = !PrefsManager.isHoldPageNavEnabled(this)
            PrefsManager.setHoldPageNavEnabled(this, next)
            renderSettingsTexts()
            Toast.makeText(
                this,
                if (next) "Maintenez le doigt sur une page pour passer au menu suivant" else "Navigation au maintien désactivée",
                Toast.LENGTH_SHORT
            ).show()
        }
        findViewById<TextView>(R.id.btnSetScrollEffect).setOnClickListener {
            val next = (PrefsManager.getScrollEffect(this) + 1) % 4
            PrefsManager.setScrollEffect(this, next)
            renderSettingsTexts()
            Toast.makeText(this, "Effet de défilement : " +
                listOf("Aucun", "Vague", "Inclinaison 3D", "Rétrécissement des bords")[next],
                Toast.LENGTH_SHORT).show()
        }
        findViewById<TextView>(R.id.btnSetChromeHideScroll).setOnClickListener {
            val next = !PrefsManager.isChromeHideOnScroll(this)
            PrefsManager.setChromeHideOnScroll(this, next)
            if (!next) setChromeHidden(false)
            renderSettingsTexts()
        }
        findViewById<TextView>(R.id.btnSetCurrentAppPage).setOnClickListener {
            val next = !PrefsManager.isCurrentAppPageEnabled(this)
            PrefsManager.setCurrentAppPageEnabled(this, next)
            renderSettingsTexts()
            Toast.makeText(this, if (next) "Page Application en cours ajoutée au pulley" else "Page Application en cours retirée", Toast.LENGTH_SHORT).show()
        }
        btnSetImmersiveFullscreen.setOnClickListener {
            val next = !PrefsManager.isImmersiveFullscreen(this)
            PrefsManager.setImmersiveFullscreen(this, next)
            enableImmersiveFullscreen()
            renderSettingsTexts()
            Toast.makeText(
                this,
                if (next) "Plein écran immersif activé (glissez depuis un bord pour afficher les barres)" else "Barres système réaffichées",
                Toast.LENGTH_SHORT
            ).show()
        }
        btnSetCustomAccent.setOnClickListener {
            showColorPickerDialog("Couleur d'accentuation", PrefsManager.getCustomAccentColor(this)) { c ->
                PrefsManager.setCustomAccentColor(this, c)
                applyThemeToUi()
            }
        }
        btnSetCustomTextColor.setOnClickListener {
            showColorPickerDialog("Couleur du texte", PrefsManager.getCustomTextColor(this)) { c ->
                PrefsManager.setCustomTextColor(this, c)
                applyThemeToUi()
            }
        }
        btnSetCustomBgColor.setOnClickListener {
            showColorPickerDialog("Couleur de fond unie", PrefsManager.getCustomBgColor(this)) { c ->
                PrefsManager.setCustomBgColor(this, c)
                if (c != 0) PrefsManager.setWallpaperEnabled(this, false)
                applyThemeToUi()
            }
        }
        btnSetWallpaperImage.setOnClickListener { showWallpaperOptionsDialog() }
        btnSetWallpaperBlur.setOnClickListener {
            val next = (PrefsManager.getWallpaperBlurLevel(this) + 1) % PrefsManager.BLUR_LABELS.size
            PrefsManager.setWallpaperBlurLevel(this, next)
            applyBackgroundLayers()
            renderSettingsTexts()
        }
        btnSetThemeAnim.setOnClickListener {
            PrefsManager.setThemeAnimEnabled(this, !PrefsManager.isThemeAnimEnabled(this))
            applyBackgroundLayers()
            renderSettingsTexts()
        }

        // Apps & Shortcuts
        btnSetAppLayout.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Disposition des applications")
                .setSingleChoiceItems(PrefsManager.APP_LAYOUT_LABELS, PrefsManager.getAppLayoutMode(this)) { d, w ->
                    PrefsManager.setAppLayoutMode(this, w)
                    renderAppsList()
                    renderSettingsTexts()
                    d.dismiss()
                }
                .showSafely()
        }
        btnSetGridSize.setOnClickListener { showGridSizePicker() }
        btnSetShowIcons.setOnClickListener {
            PrefsManager.setShowAppIcons(this, !PrefsManager.isShowAppIcons(this))
            renderAppsList()
            renderSpringboard()
            renderSettingsTexts()
        }
        btnSetIconPack.setOnClickListener { showIconPackPicker() }
        btnSetHiddenApps.setOnClickListener { showHiddenAppsManager() }
        btnSetDotSide.setOnClickListener {
            PrefsManager.setDotOnLeft(this, !PrefsManager.isDotOnLeft(this))
            reorderBottomDock()
            renderSettingsTexts()
        }
        btnSetSecondDot.setOnClickListener {
            PrefsManager.setSecondDotEnabled(this, !PrefsManager.isSecondDotEnabled(this))
            reorderBottomDock()
            renderSettingsTexts()
        }
        btnSetSecondDotApps.setOnClickListener { showSecondDotAppsPicker() }
        btnSetMusicShortcut.setOnClickListener {
            PrefsManager.setShowMusicShortcut(this, !PrefsManager.isShowMusicShortcut(this))
            updateMusicShortcutLabel()
            renderSettingsTexts()
        }
        btnSetMusicApp.setOnClickListener { showMusicAppPicker() }
        btnSetRecentBubbles.setOnClickListener {
            val next = (PrefsManager.getHomeRecentMode(this) + 1) % PrefsManager.HOME_RECENT_MODE_LABELS.size
            PrefsManager.setHomeRecentMode(this, next)
            renderSpringboard()
            renderSettingsTexts()
        }
        btnSetBubbleColor.setOnClickListener { showBubbleColorPicker() }
        findViewById<TextView>(R.id.btnSetRecentStyle).setOnClickListener {
            PrefsManager.setRecentStyle(this, (PrefsManager.getRecentStyle(this) + 1) % RecentStrip.STYLES.size)
            renderSpringboard()
            renderSettingsTexts()
        }
        findViewById<TextView>(R.id.btnSetPulleyOnly).setOnClickListener {
            val next = !PrefsManager.isPulleyOnlyMode(this)
            PrefsManager.setPulleyOnlyMode(this, next)
            applyPulleyOnlyMode()
            renderSettingsTexts()
            Toast.makeText(
                this,
                if (next) "Gestes Sailfish activés : boutons masqués, glissez vers le bas pour le menu"
                else "Boutons réaffichés",
                Toast.LENGTH_LONG
            ).show()
        }
        findViewById<TextView>(R.id.btnSetDockBottom).setOnClickListener {
            val next = !PrefsManager.isDockReplacesBottomBar(this)
            PrefsManager.setDockReplacesBottomBar(this, next)
            if (next) PrefsManager.setShowHomeFavDock(this, true)
            universalSearchOpen = false
            updateDockCenterMode()
            renderHomeFavDock(true)
            renderSettingsTexts()
            Toast.makeText(
                this,
                if (next) "Dock en bas : Accueil, Recherche et E-Ink sont dans le menu pulley"
                else "Barre du bas réaffichée",
                Toast.LENGTH_LONG
            ).show()
        }
        findViewById<TextView>(R.id.btnSetSetupChecklist).setOnClickListener {
            showSetupChecklist()
        }
        findViewById<TextView>(R.id.btnSetHubSwipe).setOnClickListener {
            PrefsManager.setHubSwipeEnabled(this, true)
            showTab(TAB_HUB)
        }
        findViewById<TextView>(R.id.btnSetActiveFramesPerm).setOnClickListener {
            showActiveFramesPermissionHelp()
        }
        findViewById<TextView>(R.id.btnSetKeyboard).setOnClickListener { showKeyboardOptionsDialog() }
        findViewById<TextView>(R.id.btnSetBubbleSpeed).setOnClickListener {
            PrefsManager.setBubbleSpeed(this, (PrefsManager.getBubbleSpeed(this) + 1) % PrefsManager.BUBBLE_SPEEDS.size)
            renderSettingsTexts()
        }
        findViewById<TextView>(R.id.btnSetBubbleSize).setOnClickListener {
            PrefsManager.setBubbleSize(this, (PrefsManager.getBubbleSize(this) + 1) % PrefsManager.BUBBLE_SIZES.size)
            renderSpringboard()
            renderSettingsTexts()
        }
        btnSetHomeFavDock.setOnClickListener { showHomeFavDockPicker() }

        // Reading, Weather, Home
        btnSetEpubMode.setOnClickListener {
            PrefsManager.setEpubPageMode(this, !PrefsManager.isEpubPageMode(this))
            renderSettingsTexts()
        }
        btnSetEpubVolumeKeys.setOnClickListener {
            PrefsManager.setEpubVolumeTurn(this, !PrefsManager.isEpubVolumeTurn(this))
            renderSettingsTexts()
        }
        btnSetWeatherCity.setOnClickListener { showChangeCityDialog() }
        btnSetZodiac.setOnClickListener { showZodiacPicker() }
        findViewById<TextView>(R.id.btnSetHomeCustomize).setOnClickListener { showHomeCustomizeDialog() }
        findViewById<TextView>(R.id.btnSetHomeNewsLines).apply {
            text = "Actualités et sport : ${PrefsManager.getHomeNewsLines(this@MainActivity)} lignes"
            setOnClickListener {
                val next = if (PrefsManager.getHomeNewsLines(this@MainActivity) >= 6) 1
                    else PrefsManager.getHomeNewsLines(this@MainActivity) + 1
                PrefsManager.setHomeNewsLines(this@MainActivity, next)
                text = "Actualités et sport : $next lignes"
                renderHomeNewsAndSport()
            }
        }
        btnSetShowWisdom.setOnClickListener {
            PrefsManager.setShowWisdom(this, !PrefsManager.isShowWisdom(this))
            renderDailyWisdom()
            renderSettingsTexts()
        }
        btnSetShowFitness.setOnClickListener {
            val next = !PrefsManager.isShowFitnessBar(this)
            PrefsManager.setShowFitnessBar(this, next)
            if (!next) stopBikeSpeedGps(clearToggle = true)
            updateStepSensorState()
            renderSpringboard()
            renderSettingsTexts()
        }
        btnSetSearchEngine.setOnClickListener {
            val next = (PrefsManager.getSearchEngine(this) + 1) % PrefsManager.SEARCH_ENGINES.size
            PrefsManager.setSearchEngine(this, next)
            renderSettingsTexts()
        }
        btnSetRssFeeds.setOnClickListener { showManageFeedsDialog() }
        btnSetGeminiKey.setOnClickListener { showGeminiKeyDialog() }

        // System
        btnSetDefaultHome.setOnClickListener {
            try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } catch (_: Exception) {}
        }
        btnOpenNotifPerm.setOnClickListener {
            openNotificationListenerSettings()
        }
        btnOpenUsagePerm.setOnClickListener {
            try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) {}
        }
        btnOpenDisplaySettings.setOnClickListener { openDisplaySettings() }
        btnOpenTtsSettings.setOnClickListener { openTtsSystemSettings() }
        btnCopyAdbEInk.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("ADB E-Ink", EInkController.ADB_GRANT_CMD))
            Toast.makeText(this, "Commande ADB copiée dans le presse-papiers", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showDockOrderDialog() {
        val currentOrder = PrefsManager.getDockOrder(this).toMutableList()
        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }
        val scroll = ScrollView(this).apply { addView(listContainer) }

        lateinit var rebuildRows: () -> Unit
        rebuildRows = {
            listContainer.removeAllViews()
            currentOrder.forEachIndexed { idx, key ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(8), dp(6), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                    styleBox(this, palette.surface, true, 10f)
                }
                val label = TextView(this).apply {
                    text = "${idx + 1}.  ${PrefsManager.dockItemLabel(key)}"
                    typeface = palette.typefaceBold
                    setTextColor(palette.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val btnLeft = TextView(this).apply {
                    text = "◀"
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(if (idx > 0) palette.accent else palette.textMuted)
                    alpha = if (idx > 0) 1f else 0.35f
                    layoutParams = LinearLayout.LayoutParams(dp(38), dp(36)).apply { marginEnd = dp(4) }
                    styleBox(this, palette.bg, true, 8f)
                    isEnabled = idx > 0
                    setOnClickListener {
                        if (idx > 0) {
                            vibrateSoft()
                            val tmp = currentOrder[idx - 1]
                            currentOrder[idx - 1] = currentOrder[idx]
                            currentOrder[idx] = tmp
                            PrefsManager.setDockOrder(this@MainActivity, currentOrder)
                            reorderBottomDock()
                            renderSettingsTexts()
                            rebuildRows()
                        }
                    }
                }
                val btnRight = TextView(this).apply {
                    text = "▶"
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(if (idx < currentOrder.lastIndex) palette.accent else palette.textMuted)
                    alpha = if (idx < currentOrder.lastIndex) 1f else 0.35f
                    layoutParams = LinearLayout.LayoutParams(dp(38), dp(36))
                    styleBox(this, palette.bg, true, 8f)
                    isEnabled = idx < currentOrder.lastIndex
                    setOnClickListener {
                        if (idx < currentOrder.lastIndex) {
                            vibrateSoft()
                            val tmp = currentOrder[idx + 1]
                            currentOrder[idx + 1] = currentOrder[idx]
                            currentOrder[idx] = tmp
                            PrefsManager.setDockOrder(this@MainActivity, currentOrder)
                            reorderBottomDock()
                            renderSettingsTexts()
                            rebuildRows()
                        }
                    }
                }
                row.addView(label)
                row.addView(btnLeft)
                row.addView(btnRight)
                listContainer.addView(row)
            }
        }
        rebuildRows()

        AlertDialog.Builder(this)
            .setTitle("Ordre des icônes du menu (gauche → droite)")
            .setView(scroll)
            .setNeutralButton("Défaut") { _, _ ->
                PrefsManager.setDockOrder(this, PrefsManager.DEFAULT_DOCK_ORDER)
                reorderBottomDock()
                renderSettingsTexts()
            }
            .setPositiveButton("OK", null)
            .showSafely()
    }

    private fun showThemePresetPicker() {
        val presetIds = intArrayOf(
            PrefsManager.THEME_LIGHT,
            PrefsManager.THEME_DARK,
            PrefsManager.THEME_MATRIX,
            PrefsManager.THEME_CYBERPUNK,
            PrefsManager.THEME_RETHING,
            PrefsManager.THEME_MEEGO,
            PrefsManager.THEME_SAILFISH
        )
        val labels = presetIds.map { PrefsManager.THEME_LABELS[it] }.toTypedArray()
        val curIdx = presetIds.indexOf(PrefsManager.getThemePreset(this)).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Thème visuel")
            .setSingleChoiceItems(labels, curIdx) { d, idx ->
                val which = presetIds[idx]
                val previousTheme = PrefsManager.getThemePreset(this)
                val hadCustomWallpaperActive = PrefsManager.isWallpaperEnabled(this) && wallpaperFile().exists()
                var customToastShown = false

                PrefsManager.setThemePreset(this, which)
                PrefsManager.setEInkMode(this, PrefsManager.EINK_OFF)
                if (which != PrefsManager.THEME_CUSTOM) {
                    PrefsManager.setCustomAccentColor(this, 0)
                    PrefsManager.setCustomTextColor(this, 0)
                    PrefsManager.setCustomBgColor(this, 0)
                }

                // Switch wallpaper automatically so two universes are never mixed:
                // - Preset themes use their own background/decor (saved personal photo is kept on disk, just paused)
                // - Intelligent & Personalisé automatically restore the saved personal photo
                when (which) {
                    PrefsManager.THEME_ADAPTIVE -> {
                        if (wallpaperFile().exists()) {
                            PrefsManager.setWallpaperEnabled(this, true)
                        }
                    }
                    PrefsManager.THEME_CUSTOM -> {
                        if (previousTheme != PrefsManager.THEME_CUSTOM &&
                            wallpaperFile().exists() &&
                            PrefsManager.getCustomBgColor(this) == 0
                        ) {
                            PrefsManager.setWallpaperEnabled(this, true)
                        }
                    }
                    else -> {
                        PrefsManager.setWallpaperEnabled(this, false)
                    }
                }

                var recreateForMask = false
                when (which) {
                    PrefsManager.THEME_MEEGO -> {
                        PrefsManager.setFontStyle(this, PrefsManager.FONT_SANS)
                        PrefsManager.setFlatUi(this, true)
                        if (PrefsManager.getIconMaskMode(this) != IconMasks.MODE_MEEGO) {
                            PrefsManager.setIconMaskMode(this, IconMasks.MODE_MEEGO)
                            recreateForMask = true
                        }
                        customToastShown = true
                        Toast.makeText(this, "Thème MeeGo : squircle du Nokia N9, swipe et pulley actifs", Toast.LENGTH_LONG).show()
                    }
                    PrefsManager.THEME_SAILFISH -> {
                        PrefsManager.setFontStyle(this, PrefsManager.FONT_SANS)
                        PrefsManager.setFlatUi(this, true)
                        if (PrefsManager.getIconMaskMode(this) != IconMasks.MODE_SAILFISH) {
                            PrefsManager.setIconMaskMode(this, IconMasks.MODE_SAILFISH)
                            recreateForMask = true
                        }
                        customToastShown = true
                        Toast.makeText(this, "Thème Sailfish OS : glissez vers le bas pour le menu pulley", Toast.LENGTH_LONG).show()
                    }
                    PrefsManager.THEME_RETHING -> {
                        if (PrefsManager.getIconMaskMode(this) != IconMasks.MODE_NOTHING) {
                            PrefsManager.setIconMaskMode(this, IconMasks.MODE_NOTHING)
                            recreateForMask = true
                        }
                        PrefsManager.setFlatUi(this, true)
                    }
                    PrefsManager.THEME_MATRIX -> PrefsManager.setFontStyle(this, PrefsManager.FONT_MATRIX)
                    PrefsManager.THEME_CYBERPUNK -> PrefsManager.setFontStyle(this, PrefsManager.FONT_CYBERPUNK)
                    PrefsManager.THEME_JUNJI_ITO -> PrefsManager.setFontStyle(this, PrefsManager.FONT_SERIF)
                    PrefsManager.THEME_STRAY_KIDS -> {
                        PrefsManager.setFontStyle(this, PrefsManager.FONT_CYBERPUNK)
                        val added = PrefsManager.addKpopRssFeeds(this)
                        refreshRssFeeds()
                        if (PrefsManager.isKpopSlideshowEnabled(this)) {
                            loadNextKpopPhotoAsync(advance = false, notifyUser = false)
                        }
                        if (added > 0) {
                            customToastShown = true
                            Toast.makeText(this, "Thème Stray Kids activé · Actualités ajoutées !", Toast.LENGTH_LONG).show()
                        }
                    }
                    PrefsManager.THEME_ADAPTIVE -> {
                        val curFont = PrefsManager.getFontStyle(this)
                        if (curFont == PrefsManager.FONT_MATRIX || curFont == PrefsManager.FONT_CYBERPUNK) {
                            PrefsManager.setFontStyle(this, PrefsManager.FONT_SANS)
                        }
                        if (wallpaperFile().exists()) {
                            ioExecutor.execute {
                                val bmp = cachedWallpaperBitmap ?: try {
                                    BitmapFactory.decodeFile(wallpaperFile().absolutePath).also { cachedWallpaperBitmap = it }
                                } catch (_: Exception) { null }
                                if (bmp != null) {
                                    WallpaperPaletteExtractor.extractAndSave(this, bmp)
                                    mainHandler.post { applyThemeToUi() }
                                }
                            }
                        } else {
                            customToastShown = true
                            Toast.makeText(this, "Choisissez un fond d'écran pour générer les couleurs du thème intelligent", Toast.LENGTH_LONG).show()
                            try { pickWallpaperLauncher.launch("image/*") } catch (_: Exception) {}
                        }
                    }
                    PrefsManager.THEME_LIGHT, PrefsManager.THEME_DARK,
                    PrefsManager.THEME_SIMPSONS, PrefsManager.THEME_OM, PrefsManager.THEME_HELLO_KITTY -> {
                        val curFont = PrefsManager.getFontStyle(this)
                        if (curFont == PrefsManager.FONT_MATRIX || curFont == PrefsManager.FONT_CYBERPUNK) {
                            PrefsManager.setFontStyle(this, PrefsManager.FONT_SANS)
                        }
                    }
                }

                if (hadCustomWallpaperActive &&
                    which != PrefsManager.THEME_ADAPTIVE &&
                    which != PrefsManager.THEME_CUSTOM &&
                    !customToastShown
                ) {
                    Toast.makeText(
                        this,
                        "Fond du thème « ${PrefsManager.THEME_LABELS[which]} » appliqué (image perso en pause)",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                EInkController.applySystemMonochrome(this, false)
                applyThemeToUi()
                d.dismiss()
                // Recréer pour que toutes les vues reprennent la nouvelle
                // palette (sinon chips, titres et cartes gardent l'ancien thème).
                recreate()
            }
            .showSafely()
    }

    private fun showFontPicker() {
        AlertDialog.Builder(this)
            .setTitle("Police de caractères")
            .setSingleChoiceItems(PrefsManager.FONT_LABELS, PrefsManager.getFontStyle(this)) { d, which ->
                PrefsManager.setFontStyle(this, which)
                applyThemeToUi()
                d.dismiss()
            }
            .showSafely()
    }

    private fun showTextSizePicker() {
        AlertDialog.Builder(this)
            .setTitle("Taille du texte")
            .setSingleChoiceItems(PrefsManager.TEXT_SIZE_LABELS, PrefsManager.getTextSizeIndex(this)) { d, which ->
                PrefsManager.setTextSizeIndex(this, which)
                applyThemeToUi()
                d.dismiss()
            }
            .showSafely()
    }

    private fun showColorPickerDialog(title: String, currentColor: Int, onPick: (Int) -> Unit) {
        val presets = listOf(
            "Auto (selon le thème)" to 0,
            "Noir profond (#000000)" to Color.parseColor("#000000"),
            "Blanc papier (#F7F7F5)" to Color.parseColor("#F7F7F5"),
            "Anthracite (#161920)" to Color.parseColor("#161920"),
            "Rouge vif (#D93829)" to Color.parseColor("#D93829"),
            "Vert Matrix (#00FF41)" to Color.parseColor("#00FF41"),
            "Rose Cyberpunk (#FF007F)" to Color.parseColor("#FF007F"),
            "Cyan Néon (#00F0FF)" to Color.parseColor("#00F0FF"),
            "Jaune Cyber (#FCEE0A)" to Color.parseColor("#FCEE0A"),
            "Bleu Saphir (#1E6CE0)" to Color.parseColor("#1E6CE0"),
            "Ambre Chaud (#E89B25)" to Color.parseColor("#E89B25"),
            "Sépia Livre (#F2E8D5)" to Color.parseColor("#F2E8D5"),
            "Code Hex personnalisé (#RRGGBB)…" to -1
        )
        val labels = presets.map { it.first }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels) { _, which ->
                val value = presets[which].second
                if (value == -1) {
                    val et = EditText(this).apply {
                        hint = "#00FF41"
                        if (currentColor != 0) setText(String.format("#%06X", 0xFFFFFF and currentColor))
                    }
                    AlertDialog.Builder(this)
                        .setTitle("Code couleur hexadécimal")
                        .setView(et)
                        .setPositiveButton("Appliquer") { _, _ ->
                            val raw = et.text.toString().trim()
                            val hex = if (raw.startsWith("#")) raw else "#$raw"
                            try {
                                onPick(Color.parseColor(hex))
                            } catch (_: Exception) {
                                Toast.makeText(this, "Format invalide (ex : #00FF41)", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton("Annuler", null)
                        .showSafely()
                } else {
                    onPick(value)
                }
            }
            .showSafely()
    }

    private fun wallpaperFile(): File = File(filesDir, "launcher_wallpaper.jpg")

    private fun showWallpaperOptionsDialog() {
        val hasFile = wallpaperFile().exists()
        val enabled = PrefsManager.isWallpaperEnabled(this)
        val opts = mutableListOf("Choisir une image dans la galerie")
        if (hasFile) {
            opts.add("Activer le Thème Intelligent depuis ce fond")
            opts.add(if (enabled) "Désactiver l'image de fond (couleur unie)" else "Réactiver l'image enregistrée")
            opts.add("Supprimer l'image de fond")
        }
        AlertDialog.Builder(this)
            .setTitle("Fond d'écran")
            .setItems(opts.toTypedArray()) { _, which ->
                when (which) {
                    0 -> try { pickWallpaperLauncher.launch("image/*") } catch (_: Exception) {}
                    1 -> {
                        PrefsManager.setWallpaperEnabled(this, true)
                        PrefsManager.setEInkMode(this, PrefsManager.EINK_OFF)
                        PrefsManager.setThemePreset(this, PrefsManager.THEME_ADAPTIVE)
                        PrefsManager.setCustomAccentColor(this, 0)
                        PrefsManager.setCustomTextColor(this, 0)
                        PrefsManager.setCustomBgColor(this, 0)
                        ioExecutor.execute {
                            val bmp = cachedWallpaperBitmap ?: try {
                                BitmapFactory.decodeFile(wallpaperFile().absolutePath).also { cachedWallpaperBitmap = it }
                            } catch (_: Exception) { null }
                            if (bmp != null) WallpaperPaletteExtractor.extractAndSave(this, bmp)
                            mainHandler.post {
                                applyThemeToUi()
                                Toast.makeText(this, "Thème intelligent adapté aux couleurs du fond d'écran !", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    2 -> {
                        PrefsManager.setWallpaperEnabled(this, !enabled)
                        applyThemeToUi()
                    }
                    3 -> {
                        wallpaperFile().delete()
                        cachedWallpaperBitmap = null
                        PrefsManager.setWallpaperEnabled(this, false)
                        applyThemeToUi()
                    }
                }
            }
            .showSafely()
    }

    private fun importWallpaperFromUri(uri: Uri) {
        Toast.makeText(this, "Analyse des couleurs & chargement du fond d'écran…", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            try {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                var sample = 1
                while (opts.outWidth / sample > 1280 || opts.outHeight / sample > 1920) sample *= 2
                val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decOpts) }
                    ?: throw IllegalStateException("Image illisible")

                FileOutputStream(wallpaperFile()).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                cachedWallpaperBitmap = bmp
                WallpaperPaletteExtractor.extractAndSave(this, bmp)
                PrefsManager.setWallpaperEnabled(this, true)
                PrefsManager.setEInkMode(this, PrefsManager.EINK_OFF)
                if (PrefsManager.getThemePreset(this) == PrefsManager.THEME_ADAPTIVE ||
                    PrefsManager.getThemePreset(this) == PrefsManager.THEME_LIGHT ||
                    PrefsManager.getThemePreset(this) == PrefsManager.THEME_DARK
                ) {
                    PrefsManager.setThemePreset(this, PrefsManager.THEME_ADAPTIVE)
                    PrefsManager.setCustomAccentColor(this, 0)
                    PrefsManager.setCustomTextColor(this, 0)
                    PrefsManager.setCustomBgColor(this, 0)
                }
                mainHandler.post {
                    applyThemeToUi()
                    Toast.makeText(this, "Couleurs de l'interface adaptées au fond d'écran !", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                mainHandler.post {
                    Toast.makeText(this, "Erreur fond d'écran : ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // ==================== K-POP IDOL PHOTO SLIDESHOW ====================

    private fun isKpopPhotoSlideshowActive(): Boolean {
        return !palette.isEInkMax &&
            palette.themePreset == PrefsManager.THEME_STRAY_KIDS &&
            PrefsManager.isKpopSlideshowEnabled(this) &&
            !(PrefsManager.isWallpaperEnabled(this) && wallpaperFile().exists())
    }

    private fun maybeAutoRotateKpopPhoto(isResumeTrigger: Boolean) {
        if (!isKpopPhotoSlideshowActive()) return
        val intervalMs = PrefsManager.getKpopIntervalMs(this)
        val elapsed = System.currentTimeMillis() - PrefsManager.getKpopLastChangeMs(this)

        if (currentKpopPhoto == null) {
            loadNextKpopPhotoAsync(advance = false, notifyUser = false)
            return
        }
        if (intervalMs == Long.MAX_VALUE) return

        val shouldRotate = if (PrefsManager.getKpopIntervalIdx(this) == 0) {
            isResumeTrigger && elapsed >= 30_000L
        } else {
            elapsed >= intervalMs
        }
        if (shouldRotate) {
            loadNextKpopPhotoAsync(advance = true, notifyUser = false)
        }
    }

    private fun loadNextKpopPhotoAsync(advance: Boolean, notifyUser: Boolean) {
        if (kpopLoading) return
        kpopLoading = true
        ioExecutor.execute {
            val loaded = KpopWallpaperManager.loadPhoto(this, advance)
            mainHandler.post {
                kpopLoading = false
                if (loaded != null) {
                    currentKpopPhoto = loaded
                    applyBackgroundLayers()
                    if (notifyUser) {
                        Toast.makeText(this, "✦ ${loaded.label}", Toast.LENGTH_SHORT).show()
                    }
                } else if (notifyUser) {
                    Toast.makeText(this, "Impossible de charger la photo K-Pop (vérifiez la connexion ou ajoutez vos photos)", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun importKpopCustomPhotos(uris: List<Uri>) {
        Toast.makeText(this, "Importation de ${uris.size} photo(s) K-Pop…", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            var count = 0
            for (u in uris.take(30)) {
                if (KpopWallpaperManager.importCustomPhoto(this, u)) count++
            }
            mainHandler.post {
                Toast.makeText(this, "$count photo(s) ajoutée(s) au diaporama K-Pop !", Toast.LENGTH_SHORT).show()
                PrefsManager.setKpopSlideshowEnabled(this, true)
                PrefsManager.setKpopPhotoIndex(this, 0)
                renderSettingsTexts()
                if (palette.themePreset == PrefsManager.THEME_STRAY_KIDS) {
                    loadNextKpopPhotoAsync(advance = false, notifyUser = false)
                }
            }
        }
    }

    private fun showKpopPhotosSettingsDialog() {
        val enabled = PrefsManager.isKpopSlideshowEnabled(this)
        val srcLabel = PrefsManager.KPOP_SRC_LABELS[PrefsManager.getKpopSourceMode(this)]
        val intLabel = PrefsManager.KPOP_INTERVAL_LABELS[PrefsManager.getKpopIntervalIdx(this)]
        val customCount = KpopWallpaperManager.getCustomPhotoCount(this)

        val items = mutableListOf(
            if (enabled) "Diaporama photos K-Pop : Activé (désactiver)" else "Diaporama photos K-Pop : Désactivé (activer)",
            "Changer d'image maintenant  ↻",
            "Groupes / Artistes : $srcLabel",
            "Fréquence de changement : $intLabel",
            "+ Ajouter mes photos K-Pop (Galerie · $customCount)"
        )
        if (customCount > 0) {
            items.add("Supprimer mes photos K-Pop importées ($customCount)")
        }

        AlertDialog.Builder(this)
            .setTitle("Photos K-Pop (Thème Stray Kids)")
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    0 -> {
                        PrefsManager.setKpopSlideshowEnabled(this, !enabled)
                        applyThemeToUi()
                    }
                    1 -> {
                        PrefsManager.setKpopSlideshowEnabled(this, true)
                        if (palette.themePreset != PrefsManager.THEME_STRAY_KIDS) {
                            PrefsManager.setThemePreset(this, PrefsManager.THEME_STRAY_KIDS)
                            PrefsManager.setWallpaperEnabled(this, false)
                            applyThemeToUi()
                        }
                        loadNextKpopPhotoAsync(advance = true, notifyUser = true)
                    }
                    2 -> {
                        AlertDialog.Builder(this)
                            .setTitle("Artistes / Groupes K-Pop")
                            .setSingleChoiceItems(PrefsManager.KPOP_SRC_LABELS, PrefsManager.getKpopSourceMode(this)) { d, w ->
                                PrefsManager.setKpopSourceMode(this, w)
                                PrefsManager.setKpopPhotoIndex(this, 0)
                                d.dismiss()
                                renderSettingsTexts()
                                if (isKpopPhotoSlideshowActive()) {
                                    loadNextKpopPhotoAsync(advance = false, notifyUser = true)
                                }
                            }
                            .showSafely()
                    }
                    3 -> {
                        AlertDialog.Builder(this)
                            .setTitle("Fréquence de changement")
                            .setSingleChoiceItems(PrefsManager.KPOP_INTERVAL_LABELS, PrefsManager.getKpopIntervalIdx(this)) { d, w ->
                                PrefsManager.setKpopIntervalIdx(this, w)
                                d.dismiss()
                                renderSettingsTexts()
                            }
                            .showSafely()
                    }
                    4 -> {
                        try { pickKpopPhotosLauncher.launch("image/*") } catch (_: Exception) {}
                    }
                    5 -> {
                        KpopWallpaperManager.clearCustomPhotos(this)
                        currentKpopPhoto = null
                        Toast.makeText(this, "Photos K-Pop importées supprimées", Toast.LENGTH_SHORT).show()
                        renderSettingsTexts()
                        if (isKpopPhotoSlideshowActive()) loadNextKpopPhotoAsync(advance = false, notifyUser = false)
                    }
                }
            }
            .setPositiveButton("OK", null)
            .showSafely()
    }

    private fun showGridSizePicker() {
        val options = arrayOf(
            "3 colonnes × 4 lignes (12 / page)",
            "3 colonnes × 5 lignes (15 / page)",
            "4 colonnes × 4 lignes (16 / page)",
            "4 colonnes × 5 lignes (20 / page)",
            "4 colonnes × 6 lignes (24 / page)",
            "5 colonnes × 5 lignes (25 / page)",
            "5 colonnes × 6 lignes (30 / page)"
        )
        val pairs = listOf(3 to 4, 3 to 5, 4 to 4, 4 to 5, 4 to 6, 5 to 5, 5 to 6)
        val cur = PrefsManager.getAppGridCols(this) to PrefsManager.getAppGridRows(this)
        val curIdx = pairs.indexOf(cur).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("Taille de la grille d'applications")
            .setSingleChoiceItems(options, curIdx) { d, which ->
                PrefsManager.setAppGridCols(this, pairs[which].first)
                PrefsManager.setAppGridRows(this, pairs[which].second)
                renderAppsList()
                renderSettingsTexts()
                d.dismiss()
            }
            .showSafely()
    }

    private fun showIconPackPicker() {
        val packs = IconPackManager.getInstalledIconPacks(this)
        val labels = mutableListOf("Icônes système (par défaut)")
        val pkgs = mutableListOf("")
        for (p in packs) {
            labels.add(p.label)
            pkgs.add(p.packageName)
        }
        val curPkg = PrefsManager.getIconPackPackage(this)
        val curIdx = pkgs.indexOf(curPkg).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(if (packs.isEmpty()) "Packs d'icônes (aucun pack installé)" else "Choisir un pack d'icônes")
            .setSingleChoiceItems(labels.toTypedArray(), curIdx) { d, which ->
                PrefsManager.setIconPackPackage(this, pkgs[which])
                d.dismiss()
                Toast.makeText(this, "Application du pack d'icônes…", Toast.LENGTH_SHORT).show()
                loadDeviceData()
                renderSettingsTexts()
            }
            .setNegativeButton("Fermer", null)
            .showSafely()
    }

    private fun showHiddenAppsManager() {
        if (allApps.isEmpty()) return
        val hidden = PrefsManager.getHiddenApps(this).toMutableSet()
        val labels = allApps.map { it.label + if (it.isWorkProfile) " [PRO]" else "" }.toTypedArray()
        val checked = BooleanArray(allApps.size) { hidden.contains(allApps[it].uniqueKey()) }

        AlertDialog.Builder(this)
            .setTitle("Applications masquées (cocher pour cacher)")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val key = allApps[which].uniqueKey()
                if (isChecked) hidden.add(key) else hidden.remove(key)
            }
            .setPositiveButton("OK") { _, _ ->
                PrefsManager.setHiddenApps(this, hidden)
                renderAppsList()
                renderSpringboard()
                renderSettingsTexts()
            }
            .setNeutralButton("Tout voir") { _, _ ->
                PrefsManager.setHiddenApps(this, emptySet())
                renderAppsList()
                renderSpringboard()
                renderSettingsTexts()
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    private fun showSecondDotAppsPicker() {
        if (allApps.isEmpty()) return
        val selected = PrefsManager.getSecondDotApps(this).toMutableSet()
        val labels = allApps.map { it.label + if (it.isWorkProfile) " [PRO]" else "" }.toTypedArray()
        val checked = BooleanArray(allApps.size) { selected.contains(allApps[it].uniqueKey()) }

        AlertDialog.Builder(this)
            .setTitle("Raccourcis du 2e bouton (◆)")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val key = allApps[which].uniqueKey()
                if (isChecked) selected.add(key) else selected.remove(key)
            }
            .setPositiveButton("OK") { _, _ ->
                PrefsManager.setSecondDotApps(this, selected)
                renderAppsList()
                renderSettingsTexts()
            }
            .setNegativeButton("Annuler", null)
            .showSafely()
    }

    private fun showBubbleColorPicker() {
        val current = PrefsManager.getBubbleColorMode(this)
        AlertDialog.Builder(this)
            .setTitle("Couleur des bulles récentes (Accueil)")
            .setSingleChoiceItems(PrefsManager.BUBBLE_COLOR_LABELS, current) { d, which ->
                PrefsManager.setBubbleColorMode(this, which)
                d.dismiss()
                if (which == PrefsManager.BUBBLE_COLOR_CUSTOM) {
                    showColorPickerDialog("Couleur des bulles", PrefsManager.getBubbleCustomColor(this)) { c ->
                        PrefsManager.setBubbleCustomColor(this, c)
                        renderSpringboard()
                        renderSettingsTexts()
                    }
                } else {
                    renderSpringboard()
                    renderSettingsTexts()
                }
            }
            .showSafely()
    }

        private fun isLikelyAudioApp(app: AppItem): Boolean {
        val hay = "${app.packageName} ${app.label}".lowercase(Locale.FRANCE)
        val keywords = listOf(
            "music", "musiq", "spotify", "deezer", "tidal", "qobuz", "soundcloud",
            "audiomack", "bandcamp", "vlc", "musicolet", "poweramp", "aimp", "foobar",
            "neutron", "symfonium", "plexamp", "jellyfin", "finamp", "auxio", "metrolist",
            "outertune", "innertune", "rimusic", "kreate", "vimusic", "newpipe", "pipepipe",
            "grayjay", "antenna", "podcast", "pocketcasts", "audible", "radio", "tunein",
            "shazam", "youtube", "mp3", "audio", "sound", "player", "kodi", "plex", "retro", "son"
        )
        return keywords.any { hay.contains(it) }
    }

    private fun showMusicAppPicker() {
        val sortedApps = allApps.sortedBy { it.label.lowercase(Locale.FRANCE) }
        val audioApps = sortedApps.filter { isLikelyAudioApp(it) }
        val otherApps = sortedApps.filterNot { isLikelyAudioApp(it) }

        val labels = mutableListOf("Détection automatique (lecteur en cours)")
        val pkgs = mutableListOf("")

        for (a in audioApps) {
            val proTag = if (a.isWorkProfile) " [PRO]" else ""
            labels.add("♪  ${a.label}$proTag")
            pkgs.add(a.packageName)
        }
        for (a in otherApps) {
            val proTag = if (a.isWorkProfile) " [PRO]" else ""
            labels.add("${a.label}$proTag")
            pkgs.add(a.packageName)
        }

        val cur = PrefsManager.getMusicAppPackage(this)
        val curIdx = pkgs.indexOf(cur).coerceAtLeast(0)

        val builder = AlertDialog.Builder(this)
            .setTitle("Choisir le lecteur multimédia")
            .setSingleChoiceItems(labels.toTypedArray(), curIdx) { d, which ->
                PrefsManager.setMusicAppPackage(this, pkgs[which])
                updateMusicShortcutLabel()
                renderSettingsTexts()
                d.dismiss()
                if (pkgs[which].isNotBlank()) {
                    val chosen = allApps.firstOrNull { it.packageName == pkgs[which] }
                    if (chosen != null) AppRepository.launchApp(this, chosen)
                }
            }
            .setNegativeButton("Fermer", null)

        if (!hasMediaNotificationAccess()) {
            builder.setNeutralButton("Vignette/Play") { _, _ ->
                openNotificationListenerSettings()
            }
        }
        builder.showSafely()
    }

    private fun cycleEInkMode() {
        val next = (PrefsManager.getEInkMode(this) + 1) % 3
        setEInkMode(next)
    }

    private fun showEInkModePicker() {
        val modes = arrayOf("Standard / Thème actif", "E-Ink Blanc (tout en blanc)", "E-Ink Noir (tout en noir)")
        AlertDialog.Builder(this)
            .setTitle("Mode d'affichage E-Ink")
            .setSingleChoiceItems(modes, PrefsManager.getEInkMode(this)) { d, which ->
                setEInkMode(which)
                d.dismiss()
            }
            .showSafely()
    }

    private fun setEInkMode(mode: Int) {
        PrefsManager.setEInkMode(this, mode)
        val monoApplied = EInkController.applySystemMonochrome(this, mode != PrefsManager.EINK_OFF)
        // Recréation complète : les blocs construits dynamiquement (événements,
        // météo, actualités, pastilles) repartent avec la palette grise.
        recreate()
        val msg = when (mode) {
            PrefsManager.EINK_WHITE -> if (monoApplied) "E-Ink Blanc + monochrome système" else "E-Ink Blanc activé"
            PrefsManager.EINK_BLACK -> if (monoApplied) "E-Ink Noir + monochrome système" else "E-Ink Noir activé"
            else -> "Mode standard / thème activé"
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun showKeyboardOptionsDialog() {
        val items = arrayOf(
            "Activer le clavier dans Android (Paramètres)",
            "Choisir le clavier actif (Sélecteur)",
            "Disposition : ${PrefsManager.IME_LAYOUT_LABELS[PrefsManager.getImeLayout(this)]}",
            "Hauteur des touches : ${PrefsManager.IME_HEIGHT_LABELS[PrefsManager.getImeHeight(this)]}",
            "Ligne de chiffres : ${if (PrefsManager.isImeNumRow(this)) "Affichée" else "Masquée"}",
            "Vibrations des touches : ${if (PrefsManager.isImeVibrate(this)) "Activées" else "Désactivées"}",
            "Notifications — Espacement : ${PrefsManager.HUB_SPACING_LABELS[PrefsManager.getHubSpacingMode(this)]}"
        )
        AlertDialog.Builder(this)
            .setTitle("Clavier intégré (adapté au thème)")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> try { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) } catch (_: Exception) {}
                    1 -> try {
                        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                        imm?.showInputMethodPicker()
                    } catch (_: Exception) {}
                    2 -> {
                        PrefsManager.setImeLayout(this, (PrefsManager.getImeLayout(this) + 1) % PrefsManager.IME_LAYOUT_LABELS.size)
                        renderSettingsTexts()
                        showKeyboardOptionsDialog()
                    }
                    3 -> {
                        PrefsManager.setImeHeight(this, (PrefsManager.getImeHeight(this) + 1) % PrefsManager.IME_HEIGHT_LABELS.size)
                        renderSettingsTexts()
                        showKeyboardOptionsDialog()
                    }
                    4 -> {
                        PrefsManager.setImeNumRow(this, !PrefsManager.isImeNumRow(this))
                        renderSettingsTexts()
                        showKeyboardOptionsDialog()
                    }
                    5 -> {
                        PrefsManager.setImeVibrate(this, !PrefsManager.isImeVibrate(this))
                        renderSettingsTexts()
                        showKeyboardOptionsDialog()
                    }
                    6 -> {
                        PrefsManager.setHubSpacingMode(this, (PrefsManager.getHubSpacingMode(this) + 1) % PrefsManager.HUB_SPACING_LABELS.size)
                        renderSettingsTexts()
                        if (activeTab == TAB_HUB) renderHubPage(animateDir = 0)
                        showKeyboardOptionsDialog()
                    }
                }
            }
            .setNegativeButton("Fermer", null)
            .showSafely()
    }

    private fun styleSettings() {
        // les fenêtres reprennent le clair ou le sombre du thème choisi
        val dark = androidx.core.graphics.ColorUtils.calculateLuminance(palette.bg) < 0.4
        theme.applyStyle(if (dark) R.style.Dialogs_Dark else R.style.Dialogs_Light, true)
        SettingsUi.apply(findViewById(R.id.pageSettings), palette,
            saveTheme = {
                PrefsManager.saveTheme(this)
                Toast.makeText(this, "Thème sauvegardé", Toast.LENGTH_SHORT).show()
            },
            restoreTheme = {
                if (PrefsManager.restoreTheme(this)) recreate()
                else Toast.makeText(this, "Aucun thème sauvegardé", Toast.LENGTH_SHORT).show()
            },
            slideshow = { showSlideshowMenu() })
    }

    private fun renderSettingsTexts() {
        window.decorView.post { styleSettings() }
        val themeName = PrefsManager.THEME_LABELS[PrefsManager.getThemePreset(this).coerceIn(0, PrefsManager.THEME_LABELS.lastIndex)]
        val einkName = when (PrefsManager.getEInkMode(this)) {
            PrefsManager.EINK_WHITE -> "E-Ink Blanc"
            PrefsManager.EINK_BLACK -> "E-Ink Noir"
            else -> "Désactivé (Thème actif)"
        }
        val fontName = PrefsManager.FONT_LABELS[PrefsManager.getFontStyle(this).coerceIn(0, PrefsManager.FONT_LABELS.lastIndex)]
        val sizeName = PrefsManager.TEXT_SIZE_LABELS[PrefsManager.getTextSizeIndex(this)]
        val accentStr = formatColorLabel(PrefsManager.getCustomAccentColor(this))
        val textStr = formatColorLabel(PrefsManager.getCustomTextColor(this))
        val bgStr = formatColorLabel(PrefsManager.getCustomBgColor(this))
        val hasWallFile = wallpaperFile().exists()
        val wallStatus = when {
            PrefsManager.isWallpaperEnabled(this) && hasWallFile -> "Image active"
            hasWallFile -> "En pause (fond du thème actif)"
            else -> "Couleur unie"
        }
        val blurName = PrefsManager.BLUR_LABELS[PrefsManager.getWallpaperBlurLevel(this)]

        btnSetTheme.text = "Thème visuel : $themeName"
        btnSetEInkMax.text = "Mode E-Ink : $einkName"
        btnSetFontStyle.text = "Police : $fontName"
        btnSetTextSize.text = "Taille du texte : $sizeName"
        btnSetFlatUi.text = "Style d'interface : ${if (PrefsManager.isFlatUi(this)) "Uniforme (sans contours)" else "Cartes encadrées"}"
        btnSetDockStyle.text = "Menu du bas : ${if (PrefsManager.isDockUseIcons(this)) "Icônes minimalistes (monochrome)" else "Texte"}"
        val orderPreview = PrefsManager.getDockOrder(this).filter { it != "settings" }.joinToString(" · ") { if (it == "books") "Livres/Jeux" else PrefsManager.dockItemLabel(it).substringBefore(" ") }
        btnSetDockOrder.text = "Ordre des icônes : $orderPreview"
        btnSetHoldPageNav.text = "Navigation au maintien du doigt : ${if (PrefsManager.isHoldPageNavEnabled(this)) "Activée" else "Désactivée"}"
        findViewById<TextView>(R.id.btnSetScrollEffect).text =
            "Effet de défilement : " + listOf("Aucun", "Vague", "Inclinaison 3D",
                "Rétrécissement des bords")[PrefsManager.getScrollEffect(this).coerceIn(0, 3)]
        findViewById<TextView>(R.id.btnSetChromeHideScroll).text =
            "Masquer heure et dock au défilement : ${if (PrefsManager.isChromeHideOnScroll(this)) "Activé" else "Désactivé"}"
        findViewById<TextView>(R.id.btnSetCurrentAppPage).text =
            "Page Application en cours : ${if (PrefsManager.isCurrentAppPageEnabled(this)) "Ajoutée" else "Retirée"}"
        btnSetImmersiveFullscreen.text = "Plein écran immersif : ${if (PrefsManager.isImmersiveFullscreen(this)) "Activé (barres masquées)" else "Désactivé (barres affichées)"}"
        if (::btnSetCameraPill.isInitialized) btnSetCameraPill.text = "Pastille caméra (police) : ${if (PrefsManager.isCameraPillVisible(this)) "Affichée" else "Masquée"}"
        findViewById<TextView>(R.id.btnSetCameraHalo).text =
            "Halo caméra (notifications) : " +
            if (!PrefsManager.isCameraHaloEnabled(this)) "Désactivé"
            else if (!HaloOverlay.canShow(this)) "À autoriser"
            else PrefsManager.HALO_COLOR_LABELS[PrefsManager.getCameraHaloColorIdx(this)] +
                " · " + PrefsManager.HALO_DURATION_LABELS[PrefsManager.getCameraHaloDurationIdx(this)]
        btnSetCustomAccent.text = "Couleur d'accentuation : $accentStr"
        btnSetCustomTextColor.text = "Couleur du texte : $textStr"
        btnSetCustomBgColor.text = "Couleur de fond unie : $bgStr"
        btnSetWallpaperImage.text = "Fond d'écran : $wallStatus"
        btnSetWallpaperBlur.text = "Flou du fond d'écran : $blurName"
        btnSetThemeAnim.text = "Décors de fond des thèmes : ${if (PrefsManager.isThemeAnimEnabled(this)) "Activés" else "Désactivés (sobre)"}"

        val layoutName = PrefsManager.APP_LAYOUT_LABELS[PrefsManager.getAppLayoutMode(this)]
        val cols = PrefsManager.getAppGridCols(this)
        val rows = PrefsManager.getAppGridRows(this)
        val packPkg = PrefsManager.getIconPackPackage(this)
        val packLabel = if (packPkg.isBlank()) "Système" else {
            IconPackManager.getInstalledIconPacks(this).firstOrNull { it.packageName == packPkg }?.label ?: packPkg
        }
        val hiddenCount = PrefsManager.getHiddenApps(this).size
        val secondCount = PrefsManager.getSecondDotApps(this).size
        val musicPkg = PrefsManager.getMusicAppPackage(this)
        val musicLabel = if (musicPkg.isBlank()) "Auto" else {
            allApps.firstOrNull { it.packageName == musicPkg }?.label ?: musicPkg
        }

        btnSetAppLayout.text = "Affichage des applications : $layoutName"
        btnSetGridSize.text = "Grille d'applications : ${cols} col. × ${rows} lig."
        btnSetShowIcons.text = "Listes d'applications : ${if (PrefsManager.isShowAppIcons(this)) "Icônes et texte" else "Texte seul"}"
        btnSetIconPack.text = "Pack d'icônes : $packLabel"
        btnSetHiddenApps.text = "Applications masquées : $hiddenCount"
        btnSetDotSide.text = "Bulle Rouge (●) : ${if (PrefsManager.isDotOnLeft(this)) "À gauche" else "À droite"}"
        btnSetSecondDot.text = "2e bouton de raccourcis (◆) : ${if (PrefsManager.isSecondDotEnabled(this)) "Affiché" else "Masqué"}"
        btnSetSecondDotApps.text = "Raccourcis du 2e bouton (◆) : $secondCount appli(s)"
        btnSetMusicShortcut.text = "Raccourci Musique (Accueil) : ${if (PrefsManager.isShowMusicShortcut(this)) "Affiché" else "Masqué"}"
        btnSetMusicApp.text = "Lecteur de musique : $musicLabel"
        btnOpenNotifPerm.text = "Vignette & Play/Pause média : ${if (hasMediaNotificationAccess()) "Autorisé ✓" else "Autoriser (Accès notifications)"}"
        btnSetRecentBubbles.text = "Applications récentes (Accueil) : ${PrefsManager.HOME_RECENT_MODE_LABELS[PrefsManager.getHomeRecentMode(this)]}"
        findViewById<TextView>(R.id.btnSetRecentStyle).text =
            "Style des cartes récentes : ${RecentStrip.STYLES[PrefsManager.getRecentStyle(this).coerceIn(0, RecentStrip.STYLES.lastIndex)]}"
        findViewById<TextView>(R.id.btnSetPulleyOnly).text =
            "Gestes Sailfish (pulley) : ${if (PrefsManager.isPulleyOnlyMode(this)) "Activé · boutons masqués" else "Désactivé · boutons affichés"}"
        findViewById<TextView>(R.id.btnSetDockBottom).text =
            "Dock à la place de la barre du bas : ${if (PrefsManager.isDockReplacesBottomBar(this)) "Activé" else "Désactivé"}"
        findViewById<TextView>(R.id.btnSetSetupChecklist).text =
            "Configuration et autorisations : vérifier / activer"
        findViewById<TextView>(R.id.btnSetHubSwipe).text =
            "Centre de notifications (swipe bords gauche/droit) : Toujours actif (ouvrir →)"
        findViewById<TextView>(R.id.btnSetActiveFramesPerm).text =
            "Aperçus d'écran réels (Accessibilité) : ${if (ActiveFrameStore.isServiceEnabled(this)) "Autorisé ✓" else "Activer"}"
        findViewById<TextView>(R.id.btnSetKeyboard).text =
            "Clavier intégré (thème adaptatif) : ${PrefsManager.IME_LAYOUT_LABELS[PrefsManager.getImeLayout(this)]} · ${PrefsManager.IME_HEIGHT_LABELS[PrefsManager.getImeHeight(this)]}"
        findViewById<TextView>(R.id.btnSetBubbleSpeed).text =
            "Vitesse des bulles : ${PrefsManager.BUBBLE_SPEEDS[PrefsManager.getBubbleSpeed(this)].first}"
        findViewById<TextView>(R.id.btnSetBubbleSize).text =
            "Taille des bulles : ${PrefsManager.BUBBLE_SIZES[PrefsManager.getBubbleSize(this)].first}"
        val bubbleModeIdx = PrefsManager.getBubbleColorMode(this)
        val bubbleModeName = PrefsManager.BUBBLE_COLOR_LABELS[bubbleModeIdx]
        val bubbleColorExtra = if (bubbleModeIdx == PrefsManager.BUBBLE_COLOR_CUSTOM) " (${formatColorLabel(PrefsManager.getBubbleCustomColor(this))})" else ""
        btnSetBubbleColor.text = "Couleur des bulles : $bubbleModeName$bubbleColorExtra"
        val favDockCount = PrefsManager.getHomeFavDockApps(this).size
        val favDockState = if (PrefsManager.isShowHomeFavDock(this)) "$favDockCount appli(s)" else "Masqué"
        btnSetHomeFavDock.text = "Dock d'applications favorites (Accueil) : $favDockState"

        btnSetEpubMode.text = "Lecture EPUB : ${if (PrefsManager.isEpubPageMode(this)) "Par pages (sans scroll)" else "Défilement continu (Scroll)"}"
        btnSetEpubVolumeKeys.text = "EPUB — Tourner les pages (Volume +/-) : ${if (PrefsManager.isEpubVolumeTurn(this)) "Activé" else "Désactivé"}"
        btnSetWeatherCity.text = "Météo (ville) : ${PrefsManager.getWeatherCity(this)}"
        btnSetZodiac.text = "Horoscope (signe) : ${DailyContent.ZODIAC_SIGNS[PrefsManager.getZodiacIndex(this)]}"
        btnSetShowWisdom.text = "Horoscope & Citation : ${if (PrefsManager.isShowWisdom(this)) "Affichés" else "Masqués"}"
        btnSetShowFitness.text = "Pas & Vitesse vélo (Accueil) : ${if (PrefsManager.isShowFitnessBar(this)) "Affichés" else "Masqués"}"
        btnSetSearchEngine.text = "Recherche web privée : ${PrefsManager.SEARCH_ENGINES[PrefsManager.getSearchEngine(this)]}"
        btnSetRssFeeds.text = "Flux RSS (Actualités) : ${PrefsManager.loadRssFeeds(this).size} source(s)"
        btnSetGeminiKey.text = "Clé API Gemini (IA) : ${if (PrefsManager.getGeminiApiKey(this).isNotBlank()) "Configurée" else "Non configurée"}"

        tvEInkSystemHint.text = if (EInkController.hasSystemSecureWrite(this)) {
            "Permission monochrome système active : E-Ink Blanc ou Noir bascule aussi tout Android en niveaux de gris matériel."
        } else {
            "Astuce : exécutez la commande ADB/Shizuku ci-dessus une seule fois pour activer le monochrome matériel sur tout Android."
        }
    }

    private fun formatColorLabel(color: Int): String {
        return if (color == 0) "Auto (thème)" else String.format("#%06X", 0xFFFFFF and color)
    }

    // ==================== THEME & BACKGROUND RENDERING ====================

    private fun showRecentCards() =
        RecentCards.show(this, AppRepository.getRecentlyOpenedApps(this, visibleApps(), 10)) {
            AppRepository.launchApp(this, it)
        }

    private val pickSlides = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) Thread {
            val count = Slideshow.import(this, uris)
            runOnUiThread {
                Toast.makeText(this, "$count fonds d'écran ajoutés", Toast.LENGTH_SHORT).show()
                nextSlide(true)
            }
        }.start()
    }

    private fun nextSlide(force: Boolean) {
        if (Slideshow.next(this, wallpaperFile(), force)) {
            PrefsManager.setWallpaperEnabled(this, true)
            cachedWallpaperBitmap = null
            applyThemeToUi()
            // Nouvelle image du diaporama = nouvelles couleurs d'interface.
            refreshAdaptiveColorsFromWallpaper(force = true)
        }
    }

    /** Ré-extrait la palette depuis le fond actuel si elle est périmée. */
    private fun refreshAdaptiveColorsFromWallpaper(force: Boolean = false) {
        val file = wallpaperFile()
        if (!PrefsManager.isWallpaperEnabled(this) || !file.exists()) return
        if (!force && PrefsManager.getAdaptiveColorsAt(this) >= file.lastModified()) return
        ioExecutor.execute {
            val bmp = try {
                BitmapFactory.decodeFile(file.absolutePath)
            } catch (_: Exception) { null }
            if (bmp != null) {
                cachedWallpaperBitmap = bmp
                WallpaperPaletteExtractor.extractAndSave(this, bmp)
                mainHandler.post { applyThemeToUi() }
            }
        }
    }

    private fun showSlideshowMenu() {
        AlertDialog.Builder(this).setTitle("Diaporama (change toutes les 10 min)")
            .setItems(arrayOf("Choisir des images", "Image suivante", "Arrêter")) { _, i ->
                when (i) {
                    0 -> pickSlides.launch(arrayOf("image/*"))
                    1 -> nextSlide(true)
                    else -> {
                        Slideshow.clear(this)
                        PrefsManager.setWallpaperEnabled(this, false)
                        applyThemeToUi()
                    }
                }
            }.show()
    }

    private fun showThemeMenu() {
        AlertDialog.Builder(this).setTitle("Thème")
            .setItems(arrayOf("Choisir un thème", "Sauvegarder mon thème", "Restaurer mon thème", "Fonds d'écran en diaporama")) { _, i ->
                when (i) {
                    0 -> showThemePresetPicker()
                    3 -> showSlideshowMenu()
                    1 -> { PrefsManager.saveTheme(this); Toast.makeText(this, "Thème sauvegardé", Toast.LENGTH_SHORT).show() }
                    else -> if (PrefsManager.restoreTheme(this)) recreate()
                        else Toast.makeText(this, "Aucun thème sauvegardé", Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun showTtsEnginePicker() {
        val probe = TextToSpeech(this) {}
        val engines = probe.engines
        probe.shutdown()
        val names = arrayOf("Automatique") + engines.map { it.label }
        AlertDialog.Builder(this).setTitle("Moteur de lecture vocale")
            .setItems(names) { _, i ->
                PrefsManager.setTtsEngine(this, if (i == 0) "" else engines[i - 1].name)
                stopTtsPlayback()
                tts?.shutdown()
                tts = null
                ttsReady = false
            }.show()
    }

    private fun fitDockLabels() {
        fun walk(v: android.view.View) {
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            if (v is TextView && v.tag == "extra") { v.setTextColor(palette.textPrimary); styleBox(v, palette.surface, !palette.flatUi, 10f) }
            if (v is TextView && v.id != android.view.View.NO_ID &&
                resources.getResourceEntryName(v.id).startsWith("tvTab")) {
                v.maxLines = 1
                v.letterSpacing = 0f
                v.setPadding(0, 0, 0, 0)
                androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    v, 6, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            }
        }
        walk(window.decorView)
    }

    /** Mode E-Ink : plus aucun calque matériel plein écran. Le calque
     *  HARDWARE avec filtre gris sur le contenu (v10.45.7/8) tuilait le
     *  rendu sur certains GPU : dock dédoublé, puis rangées fantômes
     *  superposées pendant le scroll de la grille. Le gris vient de la
     *  palette E-Ink (déjà noir/blanc/gris) appliquée à la recréation de
     *  l'écran, et de filtres saturation 0 posés image par image
     *  (icônes, dock, vignettes, couvertures). */
    private fun applyEinkGrayscaleLayer(view: View) {
        view.setLayerType(View.LAYER_TYPE_NONE, null)
    }

    private fun applyThemeToUi() {
        window.decorView.post { fitDockLabels(); styleSettings() }
        palette = EInkController.buildPalette(this)
        // Aucun calque materiel : il tuilait le rendu (dock dedouble
        // v10.45.7, rangees fantomes au scroll). Gris par palette +
        // filtres par image. applyEinkGrayscaleLayer ne fait que retirer
        // tout calque herite d'une ancienne version.
        window.decorView.setLayerType(View.LAYER_TYPE_NONE, null)
        if (::mainForegroundColumn.isInitialized) applyEinkGrayscaleLayer(mainForegroundColumn)
        chromeTopOverlay?.let { applyEinkGrayscaleLayer(it) }
        // Fond opaque couleur du thème pour l'en-tête en surimpression :
        // quand l'heure et la date réapparaissent par-dessus un accueil déjà
        // défilé, le contenu derrière ne doit pas se superposer au texte.
        chromeTopOverlay?.setBackgroundColor(
            ColorUtils.setAlphaComponent(
                palette.bg,
                if (PrefsManager.isWallpaperEnabled(this)) 235 else 255
            )
        )
        if (::bottomDockBar.isInitialized) bottomDockBar.setLayerType(View.LAYER_TYPE_NONE, null)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        tiltSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        stepCounterSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        stepDetectorSensor = if (stepCounterSensor == null) sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) else null
        stepSensorAvailable = (stepCounterSensor != null || stepDetectorSensor != null)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        todayStepsCount = PrefsManager.getTodaySteps(this)
        enableImmersiveFullscreen()
        applyBackgroundLayers()
        reorderBottomDock()

        val flat = palette.flatUi

        // Cutout-Aware Header, Date/Saint, Next Event & Weather (NO borders!)
        styleText(tvClock, TypeScale.HERO, true, palette.textPrimary)
        styleText(tvBatteryHome, 11.5f, true, palette.accent)
        weatherBox.background = null
        styleText(tvWeatherIcon, 17f, false, palette.accent)
        styleText(tvWeatherTemp, TypeScale.TITLE, true, palette.textPrimary)
        styleText(tvWeatherCity, TypeScale.META, false, palette.textSecondary)
        styleText(tvDate, TypeScale.BODY, true, palette.textPrimary)
        styleText(tvSaintOfDay, TypeScale.BODY, false, palette.textSecondary)
        styleText(tvNextCalendarEvent, TypeScale.META, false, palette.accent)
        renderNextCalendarEvent()

        // Champ IA de l'accueil
        if (::homeAiContainer.isInitialized) {
            if (flat) {
                homeAiContainer.background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(ColorUtils.setAlphaComponent(palette.surface, if (PrefsManager.isWallpaperEnabled(this@MainActivity)) 115 else 190))
                }
            } else {
                styleBox(homeAiContainer, palette.surface, true, 10f)
            }
            etHomeAiQuestion.background = null
            styleEditText(etHomeAiQuestion)
            stylePillButton(btnHomeAiSend, true)
            stylePillButton(btnHomeAiPinned, false)
        }

        // Music bar (clean & uniform)
        if (flat) {
            musicShortcutBar.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(ColorUtils.setAlphaComponent(palette.surface, if (PrefsManager.isWallpaperEnabled(this@MainActivity)) 115 else 190))
            }
        } else {
            styleBox(musicShortcutBar, palette.surface, true, 10f)
        }
        styleText(btnMusicOpen, 13f, true, palette.textPrimary)
        styleText(tvMusicSub, 11f, false, palette.textSecondary)
        styleBox(musicThumbFrame, palette.bg, !flat || palette.isEInkMax, 8f)
        styleText(btnMusicPrev, 15f, false, palette.accent)
        styleText(btnMusicPlayPause, 16f, true, palette.accent)
        styleText(btnMusicNext, 15f, false, palette.accent)
        updateMusicShortcutLabel()

        // Wisdom Card
        if (flat) {
            dailyWisdomCard.background = null
        } else {
            styleBox(dailyWisdomCard, palette.surface, true, 12f)
        }
        styleText(tvQuoteText, TypeScale.BODY, false, palette.textPrimary)
        styleText(tvQuoteAuthor, TypeScale.META, true, palette.textSecondary)
        wisdomDivider.setBackgroundColor(ColorUtils.setAlphaComponent(palette.border, if (flat) 95 else 255))
        styleText(tvHoroscopeHeader, TypeScale.PAGE_TITLE, false, palette.textSecondary)
        styleText(tvHoroscopeSign, TypeScale.META, true, palette.textSecondary)
        styleText(tvHoroscopePreview, TypeScale.BODY, false, palette.textPrimary)

        // Daily Steps & Bike Speed Bar
        if (flat) {
            homeFitnessBar.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(ColorUtils.setAlphaComponent(palette.surface, if (PrefsManager.isWallpaperEnabled(this@MainActivity)) 130 else 190))
            }
        } else {
            styleBox(homeFitnessBar, palette.surface, true, 10f)
        }
        fitnessDivider.setBackgroundColor(ColorUtils.setAlphaComponent(palette.border, if (flat) 110 else 255))
        styleText(tvStepsCount, 12f, true, palette.textPrimary)
        styleText(btnBikeSpeed, 12f, true, if (bikeSpeedActive) palette.accent else palette.textPrimary)
        updateFitnessBarUi()

        styleBox(tvHoldNavToast, palette.accent, false, 18f)
        tvHoldNavToast.setTextColor(palette.accentText)
        tvHoldNavToast.typeface = palette.typefaceBold

        styleBox(tvFastScrollPopup, palette.accent, false, 16f)
        tvFastScrollPopup.setTextColor(palette.accentText)
        tvFastScrollPopup.typeface = palette.typefaceBold

        styleText(tvSportsHeader, TypeScale.SECTION, true, palette.accent)
        styleText(tvSportsUpdated, TypeScale.META, false, palette.textMuted)
        styleText(tvSportsEmpty, TypeScale.BODY, false, palette.textSecondary)
        stylePillButton(btnSportTopRefresh, false)

        // Apps merged search & smart actions
        styleText(tvAppsSmartHeader, 11f, true, palette.textMuted)
        styleBox(appSearchBox, palette.surface, !flat, 12f)
        styleEditText(etAppFilter)
        styleText(btnClearAppFilter, 15f, true, palette.textSecondary)

        // Collections
        styleBox(collInputBar, palette.surface, !flat, 12f)
        styleEditText(etCollInput)
        styleBox(btnCollAdd, palette.accent, false, 10f)
        styleText(btnCollAdd, 13f, true, palette.accentText)

        // Contacts page
        styleBox(btnContactsBack, palette.surface, !flat, 10f)
        styleText(btnContactsBack, 13f, true, palette.accent)
        styleText(tvContactsTitle, 12f, true, palette.textPrimary)
        styleBox(btnContactsAlphaJump, palette.surface, !flat, 10f)
        styleText(btnContactsAlphaJump, 12f, true, palette.accent)
        styleBox(contactSearchBox, palette.surface, !flat, 12f)
        styleEditText(etContactFilter)
        styleText(btnClearContactFilter, 15f, true, palette.textSecondary)

        // Books & Reader
        styleText(tvBooksHeader, 11f, true, palette.textMuted)
        styleText(tvGbHeader, 11f, true, palette.textMuted)
        styleBox(btnConfigEmulators, palette.surface, !flat, 10f)
        styleText(btnConfigEmulators, 11.5f, true, palette.accent)
        styleText(tvGbEmpty, 14f, false, palette.textSecondary)
        styleBox(btnImportGbRom, palette.accent, false, 12f)
        styleText(btnImportGbRom, 14f, true, palette.accentText)
        if (gbCore != null) { applyGbPaletteToCore(); styleGbPlayerUi() }
        styleBox(readingStatsCard, palette.surface, !flat || palette.isEInkMax, 10f)
        styleText(tvReadingStatsTitle, 10f, true, palette.accent)
        styleText(tvReadingStatsBody, 12.5f, false, palette.textPrimary)
        styleText(tvBooksEmpty, 14f, false, palette.textSecondary)
        styleBox(btnImportEpub, palette.accent, false, 12f)
        styleText(btnImportEpub, 14f, true, palette.accentText)

        styleBox(btnBackToLibrary, palette.surface, !flat, 10f)
        styleText(btnBackToLibrary, 13f, true, palette.textPrimary)
        styleText(tvReaderTitle, 12.5f, true, palette.textPrimary)
        styleText(tvReaderClock, 11f, false, palette.textSecondary)
        styleBox(btnReaderModeToggle, palette.surface, !flat, 10f)
        styleText(btnReaderModeToggle, 12f, true, palette.accent)
        styleBox(btnReaderChapters, palette.surface, !flat, 10f)
        styleText(btnReaderChapters, 12f, true, palette.accent)
        readerDivider.setBackgroundColor(palette.border)

        styleBox(btnChapterPrev, palette.surface, !flat, 10f)
        styleText(btnChapterPrev, 12f, true, palette.textPrimary)
        styleText(tvChapterProgress, 12f, false, palette.textSecondary)
        styleBox(btnChapterNext, palette.surface, !flat, 10f)
        styleText(btnChapterNext, 12f, true, palette.textPrimary)

        styleBox(ttsControlBar, palette.surface, !flat, 12f)
        styleText(btnTtsPrev, 16f, true, palette.textPrimary)
        styleBox(btnTtsPlayPause, palette.accent, false, 10f)
        styleText(btnTtsPlayPause, 13f, true, palette.accentText)
        styleText(btnTtsNext, 16f, true, palette.textPrimary)
        styleText(btnTtsSpeed, 12f, true, palette.accent)
        styleText(btnTtsVoice, 12f, true, palette.accent)

        // Settings buttons
        val settingHeaders = listOf(tvSetTitle, tvSetAppsHeader, tvSetReadingHeader, tvSetSystemHeader)
        settingHeaders.forEach { styleText(it, TypeScale.SECTION, true, palette.accent) }

        val settingBtns = listOf(
            btnSetTheme, btnSetEInkMax, btnSetFontStyle, btnSetTextSize, btnSetFlatUi, btnSetDockStyle, btnSetDockOrder, btnSetHoldPageNav, btnSetImmersiveFullscreen, btnSetCameraPill, findViewById(R.id.btnSetCameraHalo), findViewById(R.id.btnSetScrollEffect), findViewById(R.id.btnSetChromeHideScroll), findViewById(R.id.btnSetCurrentAppPage),
            btnSetCustomAccent, btnSetCustomTextColor, btnSetCustomBgColor,
            btnSetWallpaperImage, btnSetWallpaperBlur, btnSetThemeAnim,
            btnSetAppLayout, btnSetGridSize, btnSetShowIcons, btnSetIconPack,
            btnSetHiddenApps, btnSetDotSide, btnSetSecondDot, btnSetSecondDotApps,
            btnSetMusicShortcut, btnSetMusicApp, btnSetRecentBubbles, btnSetBubbleColor, findViewById(R.id.btnSetRecentStyle), findViewById(R.id.btnSetHubSwipe), findViewById(R.id.btnSetActiveFramesPerm), findViewById(R.id.btnSetKeyboard), findViewById(R.id.btnSetBubbleSpeed), findViewById(R.id.btnSetBubbleSize), btnSetHomeFavDock,
            btnSetEpubMode, btnSetEpubVolumeKeys, btnSetWeatherCity, btnSetZodiac, findViewById(R.id.btnSetTtsEngine),
            btnSetShowWisdom, btnSetShowFitness, btnSetSearchEngine, btnSetRssFeeds, btnSetGeminiKey,
            btnSetDefaultHome, btnOpenUsagePerm, btnOpenNotifPerm, btnOpenDisplaySettings,
            btnOpenTtsSettings, btnCopyAdbEInk
        )
        for (b in settingBtns) {
            styleBox(b, palette.surface, !flat, 10f)
            styleText(b, TypeScale.BODY, false, palette.textPrimary)
        }
        styleText(tvEInkSystemHint, 12f, false, palette.textSecondary)

        // Bottom Dock
        bottomDivider.setBackgroundColor(ColorUtils.setAlphaComponent(palette.border, if (flat) 110 else 255))
        bottomDockBar.setBackgroundColor(
            if (palette.isEInkMax) {
                palette.bg
            } else if (PrefsManager.isWallpaperEnabled(this)) {
                ColorUtils.setAlphaComponent(palette.bg, 190)
            } else {
                ColorUtils.setAlphaComponent(palette.bg, 165)
            }
        )
        styleBox(btnEInkSwitch, if (palette.isEInkMax) palette.accent else palette.surface, !flat, 8f)

        val matrixPills = palette.themePreset == PrefsManager.THEME_MATRIX && !palette.isEInkMax
        if (matrixPills) {
            tvRedDotGlyph.visibility = View.GONE
            ivRedDotPill.visibility = View.VISIBLE
            tvSecondDotGlyph.visibility = View.GONE
            ivSecondDotPill.visibility = View.VISIBLE
        } else {
            tvRedDotGlyph.visibility = View.VISIBLE
            ivRedDotPill.visibility = View.GONE
            tvRedDotGlyph.text = "●"
            tvRedDotGlyph.setTextColor(palette.accent)
            tvSecondDotGlyph.visibility = View.VISIBLE
            ivSecondDotPill.visibility = View.GONE
            tvSecondDotGlyph.text = "●"
            tvSecondDotGlyph.setTextColor(palette.accent)
        }

        if (::btnCameraFontSecret.isInitialized) {
            // Petit point discret, sans pastille qui déplace l'interface.
            btnCameraFontSecret.background = null
            (btnCameraFontSecret as? TextView)?.apply {
                text = if (PrefsManager.isCameraPillVisible(this@MainActivity)) "●" else ""
                textSize = 8f
                setTextColor(palette.accent)
            }
        }
        // Refresh visible lists
        applyDockGrayscale()
        renderSettingsTexts()
        updateTabStyles()
        renderSpringboard()
        renderAppsList()
        renderCollections()
        if (activeTab == TAB_CONTACTS) renderContactsList()
        renderBooksTab()
        if (activeTab == TAB_COLLECTIONS && activeCollSub == COLL_SPORTS) renderSportsTab()
    }

    private fun applyDockGrayscale() {
        if (!::bottomDockBar.isInitialized) return
        // Le gris des icônes est cuit dans leurs bitmaps (IconMasks) :
        // aucun filtre de vue sur le dock, ils tuilaient son rendu.
        fun walk(v: View) {
            if (v is android.widget.ImageView) v.colorFilter = null
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(bottomDockBar)
    }

    private fun applyBackgroundLayers() {
        rootContainer.setBackgroundColor(palette.bg)
        // Fond opaque de la grille : les cellules transparentes qui
        // défilent repeignent sur du plein, pas de fantômes.
        if (::rvApps.isInitialized) rvApps.setBackgroundColor(palette.bg)
        window.statusBarColor = palette.bg
        window.navigationBarColor = palette.bg

        val eink = palette.isEInkMax
        val useCustomWallpaper = !eink && PrefsManager.isWallpaperEnabled(this) && wallpaperFile().exists()
        val useKpopPhotos = !eink && !useCustomWallpaper &&
            palette.themePreset == PrefsManager.THEME_STRAY_KIDS &&
            PrefsManager.isKpopSlideshowEnabled(this)
        val animEnabled = !eink && !useCustomWallpaper && PrefsManager.isThemeAnimEnabled(this)

        // 1. Matrix / Cyberpunk / Art themed backgrounds
        if (animEnabled && palette.themePreset == PrefsManager.THEME_MATRIX) {
            matrixRainView.visibility = View.VISIBLE
            matrixRainView.setActive(true)
        } else {
            matrixRainView.setActive(false)
            matrixRainView.visibility = View.GONE
        }

        cyberpunkBgView.visibility = if (animEnabled && palette.themePreset == PrefsManager.THEME_CYBERPUNK) {
            View.VISIBLE
        } else {
            View.GONE
        }

        val kpopPhotoReady = useKpopPhotos && currentKpopPhoto != null && !currentKpopPhoto!!.bitmap.isRecycled
        val usesArtBg = animEnabled && !kpopPhotoReady && palette.themePreset in listOf(
            PrefsManager.THEME_SIMPSONS,
            PrefsManager.THEME_OM,
            PrefsManager.THEME_JUNJI_ITO,
            PrefsManager.THEME_HELLO_KITTY,
            PrefsManager.THEME_STRAY_KIDS
        )
        if (usesArtBg) {
            themeArtBgView.themePreset = palette.themePreset
            themeArtBgView.visibility = View.VISIBLE
        } else {
            themeArtBgView.visibility = View.GONE
        }

        // 2. Custom Wallpaper OR K-Pop Dynamic Idol Photo Slideshow
        if (useCustomWallpaper) {
            tvKpopPhotoCaption.visibility = View.GONE
            val bmp = cachedWallpaperBitmap ?: try {
                BitmapFactory.decodeFile(wallpaperFile().absolutePath).also { cachedWallpaperBitmap = it }
            } catch (_: Exception) { null }

            if (bmp != null) {
                ivWallpaper.visibility = View.VISIBLE
                vWallpaperScrim.visibility = View.VISIBLE
                // Voile teinté par la couleur dominante du fond, pour garder
                // le texte lisible tout en gardant l'ambiance de l'image.
                val scrimColor = ColorUtils.setAlphaComponent(palette.bg, if (palette.isDark) 150 else 135)
                vWallpaperScrim.setBackgroundColor(scrimColor)
                applyBitmapToWallpaperView(bmp, PrefsManager.getWallpaperBlurLevel(this), animateFade = false)
            } else {
                hideWallpaperLayers()
            }
        } else if (useKpopPhotos) {
            val loaded = currentKpopPhoto
            if (loaded != null && !loaded.bitmap.isRecycled) {
                ivWallpaper.visibility = View.VISIBLE
                vWallpaperScrim.visibility = View.VISIBLE
                vWallpaperScrim.background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.parseColor("#C408080B"),
                        Color.parseColor("#7808080B"),
                        Color.parseColor("#6E08080B"),
                        Color.parseColor("#D808080B")
                    )
                )
                applyBitmapToWallpaperView(loaded.bitmap, blurLevel = 0, animateFade = true)
                tvKpopPhotoCaption.visibility = View.VISIBLE
                tvKpopPhotoCaption.text = "✦ ${loaded.label}  ↻"
                styleBox(tvKpopPhotoCaption, ColorUtils.setAlphaComponent(palette.surface, 200), true, 14f, borderOverride = palette.accent)
                styleText(tvKpopPhotoCaption, 11f, true, palette.textPrimary)
            } else {
                hideWallpaperLayers()
                tvKpopPhotoCaption.visibility = View.GONE
                loadNextKpopPhotoAsync(advance = false, notifyUser = false)
            }
        } else {
            tvKpopPhotoCaption.visibility = View.GONE
            hideWallpaperLayers()
        }
    }

    private fun hideWallpaperLayers() {
        ivWallpaper.visibility = View.GONE
        vWallpaperScrim.visibility = View.GONE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ivWallpaper.setRenderEffect(null)
        }
    }

    private fun applyBitmapToWallpaperView(bmp: Bitmap, blurLevel: Int, animateFade: Boolean) {
        if (animateFade) {
            ivWallpaper.alpha = 0.25f
            ivWallpaper.animate().alpha(1f).setDuration(380L).start()
        } else {
            ivWallpaper.alpha = 1f
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ivWallpaper.setImageBitmap(bmp)
            val radius = when (blurLevel) {
                1 -> 12f
                2 -> 28f
                3 -> 55f
                else -> 0f
            }
            if (radius > 0f) {
                ivWallpaper.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
            } else {
                ivWallpaper.setRenderEffect(null)
            }
        } else {
            val radius = when (blurLevel) {
                1 -> 8
                2 -> 18
                3 -> 32
                else -> 0
            }
            if (radius > 0) {
                ioExecutor.execute {
                    val blurred = StackBlurHelper.fastBlur(bmp, radius)
                    mainHandler.post { ivWallpaper.setImageBitmap(blurred) }
                }
            } else {
                ivWallpaper.setImageBitmap(bmp)
            }
        }
    }

    // ==================== ALPHABET JUMP OVERLAY ====================

    private fun setupAlphabetOverlay() {
        btnCloseAlpha.setOnClickListener { overlayAlphabetGrid.visibility = View.GONE }
        overlayAlphabetGrid.setOnClickListener { overlayAlphabetGrid.visibility = View.GONE }
    }

    private fun showAlphabetJumpGrid(title: String, availableLetters: Set<String>, onSelect: (String) -> Unit) {
        overlayAlphabetGrid.setBackgroundColor(palette.scrim)
        styleText(tvAlphaTitle, 13f, true, palette.accent)
        tvAlphaTitle.text = title
        styleBox(btnCloseAlpha, palette.surface, !palette.flatUi, 10f)
        styleText(btnCloseAlpha, 13f, true, palette.textPrimary)

        gridAlphaTiles.removeAllViews()
        for (letter in AlphabetHelper.ALL_LETTERS) {
            val enabled = availableLetters.contains(letter)
            val tile = TextView(this).apply {
                text = letter
                gravity = Gravity.CENTER
                typeface = palette.typefaceBold
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * palette.fontScale)
                setTextColor(if (enabled) palette.accentText else palette.textMuted)
                val bgCol = if (enabled) palette.accent else palette.surface
                styleBox(this, bgCol, !enabled && !palette.flatUi, 10f)
                alpha = if (enabled) 1f else 0.35f
                val lp = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(48)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
                layoutParams = lp
                isEnabled = enabled
                setOnClickListener {
                    overlayAlphabetGrid.visibility = View.GONE
                    onSelect(letter)
                }
            }
            gridAlphaTiles.addView(tile)
        }
        overlayAlphabetGrid.visibility = View.VISIBLE
    }

    // ==================== HELPERS & SYSTEM INTENTS ====================

    private fun styleBox(view: View, fillColor: Int, bordered: Boolean, radiusDp: Float, borderOverride: Int? = null) {
        view.background = GradientDrawable().apply {
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            setColor(fillColor)
            if (bordered) {
                val stroke = palette.strokeWidthPx.coerceAtLeast(dp(1))
                setStroke(stroke, borderOverride ?: palette.border)
            }
        }
    }

    private fun stylePillButton(tv: TextView, active: Boolean) {
        styleBox(tv, if (active) palette.accent else palette.surface, !active && !palette.flatUi || palette.isEInkMax, 16f)
        tv.setTextColor(if (active) palette.accentText else palette.textPrimary)
        tv.typeface = palette.typefaceBold
        tv.letterSpacing = palette.letterSpacingExtra
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.CONTROL * palette.fontScale)
    }

    private fun styleText(tv: TextView, baseSp: Float, bold: Boolean, color: Int) {
        tv.setTag(R.id.seekGlobalFont, baseSp)
        tv.typeface = if (bold) palette.typefaceBold else palette.typeface
        tv.setTextColor(color)
        tv.letterSpacing = palette.letterSpacingExtra
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * palette.fontScale)
    }

    private fun styleEditText(et: EditText) {
        et.setTag(R.id.seekGlobalFont, TypeScale.BODY + 1f)
        et.typeface = palette.typeface
        et.setTextColor(palette.textPrimary)
        et.setHintTextColor(palette.textMuted)
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, (TypeScale.BODY + 1f) * palette.fontScale)
    }

    // Recherche terminal geek : >wifi, >torche, >batterie, >parametres...
    private fun runTerminalCommand(cmd: String) {
        fun open(action: String) {
            try { startActivity(Intent(action)) } catch (_: Exception) {}
        }
        when {
            cmd.startsWith("wifi") -> open(android.provider.Settings.ACTION_WIFI_SETTINGS)
            cmd.startsWith("bluetooth") || cmd.startsWith("bt") ->
                open(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
            cmd.startsWith("batterie") ->
                open(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS)
            cmd.startsWith("param") -> open(android.provider.Settings.ACTION_SETTINGS)
            cmd.startsWith("torche") || cmd.startsWith("lampe") -> {
                try {
                    val cm = getSystemService(android.hardware.camera2.CameraManager::class.java)
                    val id = cm.cameraIdList.firstOrNull()
                    if (id != null) cm.setTorchMode(id, true)
                } catch (_: Exception) {}
            }
            cmd.startsWith("eink") || cmd.startsWith("e-ink") -> cycleEInkMode()
            cmd.startsWith("aide") || cmd.startsWith("help") ->
                Toast.makeText(this,
                    ">wifi >bluetooth >batterie >parametres >torche >eink",
                    Toast.LENGTH_LONG).show()
            else -> Toast.makeText(this, "Commande inconnue : >$cmd (essaie >aide)",
                Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun vibrateSoft() {
        try {
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            vib.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }

    private fun dialNumber(phone: String) {
        try { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) } catch (_: Exception) {}
    }

    private fun sendSms(phone: String, body: String) {
        try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                if (body.isNotBlank()) putExtra("sms_body", body)
            }
            startActivity(intent)
        } catch (_: Exception) {}
    }

    private fun openUrl(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {
            Toast.makeText(this, "Impossible d'ouvrir le lien", Toast.LENGTH_SHORT).show()
        }
    }
    private fun openClockApp() {
        try {
            startActivity(Intent("android.intent.action.SHOW_ALARMS"))
        } catch (_: Exception) {
            val clock = allApps.firstOrNull { it.packageName.contains("deskclock") || it.label.contains("Horloge", true) }
            if (clock != null) AppRepository.launchApp(this, clock)
            else Toast.makeText(this, "Application Horloge introuvable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openCalendarApp() {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALENDAR) }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Application Agenda introuvable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openDisplaySettings() {
        try { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) } catch (_: Exception) {}
    }

    private fun openTtsSystemSettings() {
        try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) {}
        }
    }
}