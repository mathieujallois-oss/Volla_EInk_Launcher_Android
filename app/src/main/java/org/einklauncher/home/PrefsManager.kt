package org.einklauncher.home

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object PrefsManager {
    private const val PREFS = "app_eink_launcher_prefs"

    // E-Ink modes
    const val EINK_OFF = 0
    const val EINK_WHITE = 1
    const val EINK_BLACK = 2

    // Theme presets
    const val THEME_LIGHT = 0
    const val THEME_DARK = 1
    const val THEME_MATRIX = 2
    const val THEME_CYBERPUNK = 3
    const val THEME_CUSTOM = 4
    const val THEME_SIMPSONS = 5
    const val THEME_OM = 6
    const val THEME_JUNJI_ITO = 7
    const val THEME_HELLO_KITTY = 8
    const val THEME_STRAY_KIDS = 9
    const val THEME_ADAPTIVE = 10
    const val THEME_RETHING = 11
    const val THEME_MEEGO = 12
    const val THEME_SAILFISH = 13

    val THEME_LABELS = arrayOf(
        "Blanc",
        "Noir",
        "Matrix (Terminal Vert)",
        "Cyberpunk (Néon)",
        "Personnalisé",
        "Les Simpson (Springfield)",
        "Olympique de Marseille (OM)",
        "Encre & Spirale",
        "Hello Kitty (Kawaii)",
        "Stray Kids (K-Pop)",
        "Intelligent (Couleurs du fond d'écran)",
        "ReThing (Nothing Style)",
        "MeeGo (Nokia N9)",
        "Sailfish OS"
    )

    // K-Pop dynamic idol photo slideshow options
    const val KPOP_SRC_STRAY_KIDS = 0
    const val KPOP_SRC_MIXED = 1
    const val KPOP_SRC_CUSTOM_ONLY = 2
    val KPOP_SRC_LABELS = arrayOf(
        "Stray Kids (membres & groupe)",
        "K-Pop varié (Stray Kids, BTS, BLACKPINK, LE SSERAFIM…)",
        "Mes photos K-Pop uniquement (Galerie)"
    )

    val KPOP_INTERVAL_LABELS = arrayOf(
        "À chaque retour à l'accueil",
        "Toutes les 5 minutes",
        "Toutes les 15 minutes",
        "Toutes les heures",
        "Changement manuel uniquement"
    )
    val KPOP_INTERVAL_MS = longArrayOf(30_000L, 5 * 60_000L, 15 * 60_000L, 60 * 60_000L, Long.MAX_VALUE)

    val DEFAULT_RSS_FEEDS = listOf(
        "https://www.francetvinfo.fr/titres.rss",
        "https://www.lemonde.fr/rss/une.xml"
    )

    val KPOP_RSS_FEEDS = listOf(
        "https://k-gen.fr/feed/",
        "https://www.soompi.com/feed"
    )

    // Font styles
    const val FONT_SANS = 0
    const val FONT_SERIF = 1
    const val FONT_MONO = 2
    const val FONT_MATRIX = 3
    const val FONT_CYBERPUNK = 4
    const val FONT_PURE = 5

    val FONT_LABELS = arrayOf(
        "Moderne (Sans-serif)",
        "Classique (Serif / Livre)",
        "Technique (Monospace)",
        "Matrix (Terminal / Code)",
        "Cyberpunk (Futuriste)",
        "Pure"
    )

    // App layout modes
    const val APP_LAYOUT_LIST = 0
    const val APP_LAYOUT_GRID_SCROLL = 1
    const val APP_LAYOUT_GRID_PAGED = 2

    val APP_LAYOUT_LABELS = arrayOf(
        "Liste verticale (A–Z)",
        "Grille en colonnes (Scroll)",
        "Grille paginée (Pages)"
    )

    const val BUBBLE_COLOR_MONO = 0
    const val BUBBLE_COLOR_ACCENT = 1
    const val BUBBLE_COLOR_CUSTOM = 2
    const val BUBBLE_COLOR_APP = 3

    val BUBBLE_COLOR_LABELS = arrayOf(
        "Monochrome (sobre)",
        "Teinte accent du thème",
        "Couleur unie personnalisée",
        "Couleur (icône / couleur dominante)"
    )

    val TEXT_SIZE_LABELS = arrayOf(
        "Compacte (90%)",
        "Normale (100%)",
        "Grande (115%)",
        "Très grande (130%)"
    )
    val TEXT_SIZE_SCALES = floatArrayOf(0.90f, 1.0f, 1.15f, 1.30f)

    val BLUR_LABELS = arrayOf(
        "Aucun (0%)",
        "Léger (25%)",
        "Moyen (55%)",
        "Fort (85%)"
    )

    val SEARCH_ENGINES = arrayOf("DuckDuckGo", "Qwant", "Startpage")

    // EPUB Reader settings
    const val EPUB_THEME_AUTO = 0
    const val EPUB_THEME_PAPER = 1
    const val EPUB_THEME_SEPIA = 2
    const val EPUB_THEME_OLED = 3
    val EPUB_THEME_LABELS = arrayOf(
        "Auto (opaque selon thème)",
        "Papier E-Ink (Blanc / Noir)",
        "Sépia Livre (Doux)",
        "Nuit OLED (Noir pur)"
    )

    const val EPUB_FONT_SERIF = 0
    const val EPUB_FONT_SANS = 1
    const val EPUB_FONT_LIGHT = 2
    const val EPUB_FONT_MONO = 3
    const val EPUB_FONT_LAUNCHER = 4
    val EPUB_FONT_LABELS = arrayOf(
        "Livre (Serif — recommandé)",
        "Moderne (Sans-serif)",
        "Épuré (Fin)",
        "Machine à écrire (Monospace)",
        "Police du launcher"
    )

    val EPUB_SIZE_OPTIONS = floatArrayOf(14f, 16f, 18f, 20f, 22f, 24f, 26f)
    val EPUB_LINE_SPACING_LABELS = arrayOf("Serré (1.15x)", "Compact (1.28x)", "Livre (1.42x)", "Aéré (1.58x)", "Large (1.75x)")
    val EPUB_LINE_SPACING_MULTS = floatArrayOf(1.15f, 1.28f, 1.42f, 1.58f, 1.75f)

    const val EPUB_PARA_INDENT = 0
    const val EPUB_PARA_SPACED = 1
    const val EPUB_PARA_BOTH = 2
    val EPUB_PARA_LABELS = arrayOf(
        "Alinéa classique",
        "Paragraphes espacés",
        "Alinéa + espacés"
    )

    val EPUB_MARGIN_LABELS = arrayOf("Ultra-fines (4dp)", "Fines (10dp)", "Livre (16dp)", "Confort (24dp)")
    val EPUB_MARGIN_DPS = intArrayOf(4, 10, 16, 24)

    private const val KEY_EINK_MODE = "eink_mode"
    private const val KEY_THEME_PRESET = "theme_preset"
    private const val KEY_FONT_STYLE = "font_style"
    private const val KEY_TEXT_SIZE = "text_size_idx"
    private const val KEY_FLAT_UI = "flat_ui_borderless"
    private const val KEY_DOCK_USE_ICONS = "dock_use_icons"
    private const val KEY_DOCK_ORDER = "dock_items_order"
    private const val KEY_HOLD_PAGE_NAV = "hold_finger_page_nav"
    private const val KEY_IMMERSIVE_FULLSCREEN = "immersive_fullscreen"
    private const val KEY_RECENT_BUBBLES = "home_recent_bubbles"
    private const val KEY_HOME_FAV_DOCK = "home_fav_dock_apps"
    private const val KEY_SHOW_HOME_FAV_DOCK = "show_home_fav_dock"
    private const val KEY_BUBBLE_COLOR_MODE = "home_bubble_color_mode"
    private const val KEY_BUBBLE_CUSTOM_COLOR = "home_bubble_custom_color"
    private const val KEY_SPORT_LEAGUE = "sport_selected_league"
    private const val KEY_READ_SEC_TOTAL = "read_sec_total"
    private const val KEY_READ_SEC_TODAY = "read_sec_today"
    private const val KEY_READ_TODAY_DATE = "read_today_date"
    private const val KEY_READ_PAGES_TOTAL = "read_pages_total"
    private const val KEY_READ_STREAK = "read_streak_days"
    private const val KEY_READ_LAST_DAY = "read_last_day"
    private const val KEY_CUSTOM_ACCENT = "custom_accent_color"
    private const val KEY_CUSTOM_TEXT = "custom_text_color"
    private const val KEY_CUSTOM_BG = "custom_bg_color"
    private const val KEY_WALLPAPER_ENABLED = "wallpaper_enabled"
    private const val KEY_WALLPAPER_BLUR = "wallpaper_blur_level"
    private const val KEY_THEME_ANIM = "theme_bg_anim"
    private const val KEY_ADAPT_SAVED = "adaptive_palette_saved"
    private const val KEY_ADAPT_BG = "adaptive_bg"
    private const val KEY_ADAPT_SURFACE = "adaptive_surface"
    private const val KEY_ADAPT_BORDER = "adaptive_border"
    private const val KEY_ADAPT_TEXT_PRI = "adaptive_text_primary"
    private const val KEY_ADAPT_TEXT_SEC = "adaptive_text_secondary"
    private const val KEY_ADAPT_TEXT_MUT = "adaptive_text_muted"
    private const val KEY_ADAPT_ACCENT = "adaptive_accent"
    private const val KEY_ADAPT_SECOND = "adaptive_second_accent"
    private const val KEY_ADAPT_DARK = "adaptive_is_dark"
    private const val KEY_ADAPT_AT = "adaptive_palette_at_ms"

    private const val KEY_KPOP_SLIDESHOW = "kpop_slideshow_enabled"
    private const val KEY_KPOP_SOURCE = "kpop_slideshow_source"
    private const val KEY_KPOP_INTERVAL = "kpop_slideshow_interval_idx"
    private const val KEY_KPOP_PHOTO_IDX = "kpop_slideshow_photo_idx"
    private const val KEY_KPOP_LAST_MS = "kpop_slideshow_last_ms"

    private const val KEY_DOT_LEFT = "dot_on_left"
    private const val KEY_SECOND_DOT_ENABLED = "second_dot_enabled"
    private const val KEY_PINNED_APPS = "pinned_apps"
    private const val KEY_SECOND_DOT_APPS = "second_dot_apps"

    private const val KEY_APP_LAYOUT_MODE = "app_layout_mode"
    private const val KEY_APP_GRID_COLS = "app_grid_cols"
    private const val KEY_APP_GRID_ROWS = "app_grid_rows"
    private const val KEY_SHOW_APP_ICONS = "show_app_icons"
    private const val KEY_ICON_PACK = "icon_pack_pkg"
    private const val KEY_HIDDEN_APPS = "hidden_apps"
    private const val KEY_LOCAL_RECENTS = "local_recent_apps"

    private const val KEY_SHOW_MUSIC_SHORTCUT = "show_music_shortcut"
    private const val KEY_MUSIC_APP_PKG = "music_app_pkg"

    private const val KEY_EPUB_PAGE_MODE = "epub_page_mode"
    private const val KEY_EPUB_VOLUME_TURN = "epub_volume_turn"
    private const val KEY_EPUB_THEME = "epub_reader_theme"
    private const val KEY_EPUB_FONT = "epub_reader_font"
    private const val KEY_EPUB_SIZE = "epub_reader_size_sp"
    private const val KEY_EPUB_LINE_SPACING = "epub_reader_line_spacing"
    private const val KEY_EPUB_JUSTIFY = "epub_reader_justify"
    private const val KEY_EPUB_HYPHEN = "epub_reader_hyphen"
    private const val KEY_EPUB_PARA_MODE = "epub_reader_para_mode"
    private const val KEY_EPUB_MARGIN = "epub_reader_margin_idx"
    private const val KEY_BOOKS = "epub_library_v1"
    private const val KEY_GB_ROMS = "gb_roms_v1"
    private const val KEY_RETRO_GAMES = "retro_games_v1"
    private const val KEY_EMU_PREFIX = "emu_pkg_"
    private const val KEY_GB_PALETTE = "gb_palette_idx"
    private const val KEY_GB_MUTED = "gb_sound_muted"
    private const val KEY_TTS_RATE = "tts_rate"
    private const val KEY_TTS_VOICE = "tts_voice"

    private const val KEY_NOTES = "notes_json"
    private const val KEY_RSS_FEEDS = "rss_feeds_json"
    private const val KEY_SEARCH_ENGINE = "search_engine_idx"
    private const val KEY_SHOW_WISDOM = "show_wisdom"
    private const val KEY_SHOW_FITNESS_BAR = "show_fitness_bar"
    private const val KEY_STEPS_DATE = "steps_today_date"
    private const val KEY_STEPS_BASELINE = "steps_baseline_raw"
    private const val KEY_STEPS_LAST_RAW = "steps_last_raw"
    private const val KEY_STEPS_OFFSET = "steps_reboot_offset"
    private const val KEY_STEPS_DETECTOR = "steps_detector_count"
    private const val KEY_ZODIAC_IDX = "zodiac_idx"
    private const val KEY_WEATHER_CITY = "weather_city"
    private const val KEY_WEATHER_LAT = "weather_lat"
    private const val KEY_WEATHER_LON = "weather_lon"
    private const val KEY_WEATHER_CACHE = "weather_cache"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Clé API Gemini saisie par l'utilisateur, stockée en local uniquement.
    fun getGeminiApiKey(ctx: Context): String = prefs(ctx).getString("gemini_api_key", "") ?: ""
    fun setGeminiApiKey(ctx: Context, key: String) =
        prefs(ctx).edit().putString("gemini_api_key", key.trim()).apply()

    // Réponses IA épinglées, conservées sur le téléphone (question, réponse, date).
    fun getGeminiPinned(ctx: Context): List<Triple<String, String, Long>> {
        return try {
            val arr = JSONArray(prefs(ctx).getString("gemini_pinned", "[]") ?: "[]")
            val out = mutableListOf<Triple<String, String, Long>>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val a = o.optString("a")
                if (a.isBlank()) continue
                out.add(Triple(o.optString("q"), a, o.optLong("d")))
            }
            out
        } catch (_: Exception) { emptyList() }
    }

    private fun saveGeminiPinned(ctx: Context, items: List<Triple<String, String, Long>>) {
        val arr = JSONArray()
        for ((q, a, d) in items) {
            arr.put(JSONObject().put("q", q).put("a", a).put("d", d))
        }
        prefs(ctx).edit().putString("gemini_pinned", arr.toString()).apply()
    }

    fun addGeminiPinned(ctx: Context, question: String, answer: String) {
        val current = getGeminiPinned(ctx)
        if (current.any { it.first == question && it.second == answer }) return
        saveGeminiPinned(ctx,
            listOf(Triple(question, answer, System.currentTimeMillis())) + current)
    }

    fun removeGeminiPinned(ctx: Context, index: Int) {
        val current = getGeminiPinned(ctx).toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            saveGeminiPinned(ctx, current)
        }
    }

    // Halo caméra à l'arrivée d'une notification.
    val HALO_COLOR_LABELS = arrayOf("Cyan", "Vert terminal", "Orange", "Rouge", "Violet", "Blanc")
    val HALO_COLORS = intArrayOf(
        0xFF00D5FF.toInt(), 0xFF00FF41.toInt(), 0xFFFF7A00.toInt(),
        0xFFFF2D55.toInt(), 0xFFBF5AF2.toInt(), 0xFFFFFFFF.toInt())
    val HALO_DURATION_LABELS = arrayOf("3 secondes", "5 secondes", "10 secondes", "15 secondes")
    val HALO_DURATIONS = intArrayOf(3, 5, 10, 15)
    fun isCameraHaloEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("camera_halo_enabled", true)
    fun setCameraHaloEnabled(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("camera_halo_enabled", v).apply()
    fun getCameraHaloColorIdx(ctx: Context): Int = prefs(ctx).getInt("camera_halo_color", 0).coerceIn(0, HALO_COLORS.lastIndex)
    fun setCameraHaloColorIdx(ctx: Context, v: Int) = prefs(ctx).edit().putInt("camera_halo_color", v.coerceIn(0, HALO_COLORS.lastIndex)).apply()
    fun getCameraHaloColor(ctx: Context): Int = HALO_COLORS[getCameraHaloColorIdx(ctx)]
    fun getCameraHaloDurationIdx(ctx: Context): Int = prefs(ctx).getInt("camera_halo_duration", 1).coerceIn(0, HALO_DURATIONS.lastIndex)
    fun setCameraHaloDurationIdx(ctx: Context, v: Int) = prefs(ctx).edit().putInt("camera_halo_duration", v.coerceIn(0, HALO_DURATIONS.lastIndex)).apply()
    fun getCameraHaloDurationSec(ctx: Context): Int = HALO_DURATIONS[getCameraHaloDurationIdx(ctx)]
    fun isCameraHaloWake(ctx: Context): Boolean = prefs(ctx).getBoolean("camera_halo_wake", true)
    fun setCameraHaloWake(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("camera_halo_wake", v).apply()

    fun getTtsEngine(ctx: Context): String = prefs(ctx).getString("tts_engine", "") ?: ""
    fun setTtsEngine(ctx: Context, pkg: String) = prefs(ctx).edit().putString("tts_engine", pkg).apply()

    private val THEME_KEY = Regex("theme|font|text_|accent|color|flat|dock_|wallpaper|immersive|icon_pack|eink_mode|bubble")

    fun saveTheme(ctx: Context) {
        val saved = ctx.getSharedPreferences("saved_theme", Context.MODE_PRIVATE).edit().clear()
        copy(prefs(ctx).all.filterKeys { THEME_KEY.containsMatchIn(it) }, saved)
        saved.apply()
    }

    fun restoreTheme(ctx: Context): Boolean {
        val values = ctx.getSharedPreferences("saved_theme", Context.MODE_PRIVATE).all
        if (values.isEmpty()) return false
        val edit = prefs(ctx).edit()
        copy(values, edit)
        edit.apply()
        return true
    }

    private fun copy(values: Map<String, Any?>, to: SharedPreferences.Editor) {
        for ((k, v) in values) when (v) {
            is Boolean -> to.putBoolean(k, v)
            is Int -> to.putInt(k, v)
            is Long -> to.putLong(k, v)
            is Float -> to.putFloat(k, v)
            is String -> to.putString(k, v)
            is Set<*> -> to.putStringSet(k, v.map { it.toString() }.toSet())
        }
    }

    val BUBBLE_SPEEDS = listOf("Très lente" to 0.15f, "Lente" to 0.35f, "Normale" to 0.6f, "Rapide" to 1f)
    val BUBBLE_SIZES = listOf("Très petite" to 0.65f, "Petite" to 0.8f, "Normale" to 1f, "Grande" to 1.2f)
    fun getBubbleSpeed(ctx: Context): Int = prefs(ctx).getInt("bubble_speed", 1)
    fun setBubbleSpeed(ctx: Context, i: Int) = prefs(ctx).edit().putInt("bubble_speed", i).apply()
    fun getBubbleSize(ctx: Context): Int = prefs(ctx).getInt("bubble_size", 2)
    fun setBubbleSize(ctx: Context, i: Int) = prefs(ctx).edit().putInt("bubble_size", i).apply()

    fun getRecentStyle(ctx: Context): Int = prefs(ctx).getInt("recent_style", 0)
    fun setRecentStyle(ctx: Context, i: Int) = prefs(ctx).edit().putInt("recent_style", i).apply()

    fun isSmartSort(ctx: Context): Boolean = prefs(ctx).getBoolean("smart_sort", true)
    fun setSmartSort(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("smart_sort", on).apply()

    fun getEInkMode(ctx: Context): Int = prefs(ctx).getInt(KEY_EINK_MODE, EINK_OFF)
    fun setEInkMode(ctx: Context, mode: Int) = prefs(ctx).edit().putInt(KEY_EINK_MODE, mode).apply()

    fun getThemePreset(ctx: Context): Int =
        prefs(ctx).getInt(KEY_THEME_PRESET, THEME_MEEGO).let {
            if (it in 0..3 || it == THEME_RETHING || it == THEME_MEEGO || it == THEME_SAILFISH) it else 1
        }
    fun setThemePreset(ctx: Context, preset: Int) = prefs(ctx).edit().putInt(KEY_THEME_PRESET, preset).apply()

    fun getFontStyle(ctx: Context): Int = prefs(ctx).getInt(KEY_FONT_STYLE, FONT_PURE)
    fun setFontStyle(ctx: Context, style: Int) = prefs(ctx).edit().putInt(KEY_FONT_STYLE, style).apply()

    fun isCameraPillVisible(ctx: Context): Boolean =
        prefs(ctx).getBoolean("show_camera_font_pill_v1093", false)

    fun setCameraPillVisible(ctx: Context, visible: Boolean) =
        prefs(ctx).edit().putBoolean("show_camera_font_pill_v1093", visible).apply()

    fun getTextSizeIndex(ctx: Context): Int = prefs(ctx).getInt(KEY_TEXT_SIZE, 1).coerceIn(0, TEXT_SIZE_SCALES.lastIndex)
    fun setTextSizeIndex(ctx: Context, idx: Int) = prefs(ctx).edit().putInt(KEY_TEXT_SIZE, idx).apply()
    fun getCustomFontScale(ctx: Context): Float =
        prefs(ctx).getFloat("custom_font_scale_v98", -1f)

    fun setCustomFontScale(ctx: Context, scale: Float) =
        prefs(ctx).edit().putFloat("custom_font_scale_v98", scale.coerceIn(0.75f, 1.40f)).apply()

    fun getTextScale(ctx: Context): Float {
        val custom = getCustomFontScale(ctx)
        return if (custom > 0f) custom else TEXT_SIZE_SCALES[getTextSizeIndex(ctx)]
    }

    fun getActiveFramesCols(ctx: Context): Int =
        prefs(ctx).getInt("active_frames_cols_v98", 3).coerceIn(1, 4)

    fun setActiveFramesCols(ctx: Context, cols: Int) =
        prefs(ctx).edit().putInt("active_frames_cols_v98", cols.coerceIn(1, 4)).apply()

    fun isFlatUi(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_FLAT_UI, true)
    fun setFlatUi(ctx: Context, flat: Boolean) = prefs(ctx).edit().putBoolean(KEY_FLAT_UI, flat).apply()

    fun isDockUseIcons(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_DOCK_USE_ICONS, true)
    fun setDockUseIcons(ctx: Context, useIcons: Boolean) = prefs(ctx).edit().putBoolean(KEY_DOCK_USE_ICONS, useIcons).apply()

    val DEFAULT_DOCK_ORDER = listOf("home", "apps", "collections", "books", "eink", "settings")

    fun dockItemLabel(key: String): String = when (key) {
        "home" -> "Accueil"
        "apps" -> "Applications"
        "collections" -> "Actualités / Sport"
        "books" -> "Livres & Jeux"
        "eink" -> "Mode E-Ink"
        "settings" -> "Paramètres"
        else -> key
    }

    fun getDockOrder(ctx: Context): List<String> {
        val raw = prefs(ctx).getString(KEY_DOCK_ORDER, null) ?: return DEFAULT_DOCK_ORDER
        val parsed = raw.split(",").map { it.trim() }.filter { it in DEFAULT_DOCK_ORDER }.distinct()
        val result = parsed.toMutableList()
        for (def in DEFAULT_DOCK_ORDER) {
            if (def !in result) result.add(def)
        }
        return result
    }

    fun setDockOrder(ctx: Context, order: List<String>) {
        val valid = order.filter { it in DEFAULT_DOCK_ORDER }.distinct().toMutableList()
        for (def in DEFAULT_DOCK_ORDER) {
            if (def !in valid) valid.add(def)
        }
        prefs(ctx).edit().putString(KEY_DOCK_ORDER, valid.joinToString(",")).apply()
    }

    fun isHoldPageNavEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_HOLD_PAGE_NAV, true)
    fun setHoldPageNavEnabled(ctx: Context, enabled: Boolean) = prefs(ctx).edit().putBoolean(KEY_HOLD_PAGE_NAV, enabled).apply()

    fun isImmersiveFullscreen(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_IMMERSIVE_FULLSCREEN, true)
    fun setImmersiveFullscreen(ctx: Context, enabled: Boolean) = prefs(ctx).edit().putBoolean(KEY_IMMERSIVE_FULLSCREEN, enabled).apply()

    const val HOME_RECENT_BUBBLES = 0
    const val HOME_RECENT_ACTIVE_FRAMES = 1
    const val HOME_RECENT_CARDS = 2
    private const val KEY_HOME_RECENT_MODE = "home_recent_mode"
    val HOME_RECENT_MODE_LABELS = arrayOf(
        "Bulles",
        "Active Frames (aperçus réels)",
        "Cartes horizontales"
    )

    fun getHomeRecentMode(ctx: Context): Int {
        val p = prefs(ctx)
        return if (p.contains(KEY_HOME_RECENT_MODE)) {
            p.getInt(KEY_HOME_RECENT_MODE, HOME_RECENT_BUBBLES).coerceIn(0, 2)
        } else {
            if (p.getBoolean(KEY_RECENT_BUBBLES, true)) HOME_RECENT_BUBBLES else HOME_RECENT_CARDS
        }
    }

    fun setHomeRecentMode(ctx: Context, mode: Int) {
        val safe = mode.coerceIn(0, 2)
        prefs(ctx).edit()
            .putInt(KEY_HOME_RECENT_MODE, safe)
            .putBoolean(KEY_RECENT_BUBBLES, safe == HOME_RECENT_BUBBLES)
            .apply()
    }

    fun isHomeRecentBubbles(ctx: Context): Boolean = getHomeRecentMode(ctx) == HOME_RECENT_BUBBLES
    fun setHomeRecentBubbles(ctx: Context, enabled: Boolean) =
        setHomeRecentMode(ctx, if (enabled) HOME_RECENT_BUBBLES else HOME_RECENT_CARDS)

    fun isShowHomeFavDock(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SHOW_HOME_FAV_DOCK, true)
    fun setShowHomeFavDock(ctx: Context, enabled: Boolean) = prefs(ctx).edit().putBoolean(KEY_SHOW_HOME_FAV_DOCK, enabled).apply()

    fun getHomeFavDockApps(ctx: Context): List<String> {
        val raw = prefs(ctx).getString(KEY_HOME_FAV_DOCK, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) list.add(arr.getString(i))
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun setHomeFavDockApps(ctx: Context, keys: List<String>) {
        val arr = JSONArray()
        keys.distinct().take(8).forEach { arr.put(it) }
        prefs(ctx).edit().putString(KEY_HOME_FAV_DOCK, arr.toString()).apply()
    }

    fun toggleHomeFavDockApp(ctx: Context, uniqueKey: String): Boolean {
        val list = getHomeFavDockApps(ctx).toMutableList()
        val added = if (list.contains(uniqueKey)) {
            list.remove(uniqueKey); false
        } else {
            if (list.size >= 8) list.removeAt(0)
            list.add(uniqueKey); true
        }
        setHomeFavDockApps(ctx, list)
        return added
    }

    fun getBubbleColorMode(ctx: Context): Int = prefs(ctx).getInt(KEY_BUBBLE_COLOR_MODE, BUBBLE_COLOR_MONO).coerceIn(0, BUBBLE_COLOR_LABELS.lastIndex)
    fun setBubbleColorMode(ctx: Context, mode: Int) = prefs(ctx).edit().putInt(KEY_BUBBLE_COLOR_MODE, mode.coerceIn(0, BUBBLE_COLOR_LABELS.lastIndex)).apply()

    fun getBubbleCustomColor(ctx: Context): Int = prefs(ctx).getInt(KEY_BUBBLE_CUSTOM_COLOR, 0)
    fun setBubbleCustomColor(ctx: Context, color: Int) = prefs(ctx).edit().putInt(KEY_BUBBLE_CUSTOM_COLOR, color).apply()

    private const val KEY_SPORT_CATEGORY = "sport_selected_category"

    fun getSportCategory(ctx: Context): String = prefs(ctx).getString(KEY_SPORT_CATEGORY, "foot") ?: "foot"
    fun setSportCategory(ctx: Context, id: String) = prefs(ctx).edit().putString(KEY_SPORT_CATEGORY, id).apply()

    fun getSportLeague(ctx: Context): String = prefs(ctx).getString(KEY_SPORT_LEAGUE, "fra.1") ?: "fra.1"
    fun setSportLeague(ctx: Context, code: String) = prefs(ctx).edit().putString(KEY_SPORT_LEAGUE, code).apply()

    private fun todayKey(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    private fun yesterdayKey(): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)
    }

    fun addReadingSeconds(ctx: Context, deltaSec: Long) {
        if (deltaSec <= 0L) return
        val p = prefs(ctx)
        val today = todayKey()
        val storedDay = p.getString(KEY_READ_TODAY_DATE, "") ?: ""
        val prevToday = if (storedDay == today) p.getLong(KEY_READ_SEC_TODAY, 0L) else 0L
        val total = p.getLong(KEY_READ_SEC_TOTAL, 0L) + deltaSec

        val lastDay = p.getString(KEY_READ_LAST_DAY, "") ?: ""
        var streak = p.getInt(KEY_READ_STREAK, 0)
        if (lastDay != today) {
            streak = if (lastDay == yesterdayKey()) streak + 1 else 1
        }

        p.edit()
            .putLong(KEY_READ_SEC_TOTAL, total)
            .putLong(KEY_READ_SEC_TODAY, prevToday + deltaSec)
            .putString(KEY_READ_TODAY_DATE, today)
            .putString(KEY_READ_LAST_DAY, today)
            .putInt(KEY_READ_STREAK, streak)
            .apply()
    }

    fun incrementReadingPages(ctx: Context) {
        val p = prefs(ctx)
        val today = todayKey()
        val lastDay = p.getString(KEY_READ_LAST_DAY, "") ?: ""
        var streak = p.getInt(KEY_READ_STREAK, 0)
        if (lastDay != today) {
            streak = if (lastDay == yesterdayKey()) streak + 1 else 1
        }
        p.edit()
            .putInt(KEY_READ_PAGES_TOTAL, p.getInt(KEY_READ_PAGES_TOTAL, 0) + 1)
            .putString(KEY_READ_LAST_DAY, today)
            .putInt(KEY_READ_STREAK, streak)
            .apply()
    }

    fun getReadingTotalSeconds(ctx: Context): Long = prefs(ctx).getLong(KEY_READ_SEC_TOTAL, 0L)
    fun getReadingTodaySeconds(ctx: Context): Long {
        val p = prefs(ctx)
        return if (p.getString(KEY_READ_TODAY_DATE, "") == todayKey()) p.getLong(KEY_READ_SEC_TODAY, 0L) else 0L
    }
    fun getReadingPagesTotal(ctx: Context): Int = prefs(ctx).getInt(KEY_READ_PAGES_TOTAL, 0)
    fun getReadingStreak(ctx: Context): Int = prefs(ctx).getInt(KEY_READ_STREAK, 0)

    fun resetReadingStats(ctx: Context) {
        prefs(ctx).edit()
            .remove(KEY_READ_SEC_TOTAL)
            .remove(KEY_READ_SEC_TODAY)
            .remove(KEY_READ_TODAY_DATE)
            .remove(KEY_READ_PAGES_TOTAL)
            .remove(KEY_READ_STREAK)
            .remove(KEY_READ_LAST_DAY)
            .apply()
    }

    fun getCustomAccentColor(ctx: Context): Int = prefs(ctx).getInt(KEY_CUSTOM_ACCENT, 0)
    fun setCustomAccentColor(ctx: Context, color: Int) = prefs(ctx).edit().putInt(KEY_CUSTOM_ACCENT, color).apply()

    fun getCustomTextColor(ctx: Context): Int = prefs(ctx).getInt(KEY_CUSTOM_TEXT, 0)
    fun setCustomTextColor(ctx: Context, color: Int) = prefs(ctx).edit().putInt(KEY_CUSTOM_TEXT, color).apply()

    fun getCustomBgColor(ctx: Context): Int = prefs(ctx).getInt(KEY_CUSTOM_BG, 0)
    fun setCustomBgColor(ctx: Context, color: Int) = prefs(ctx).edit().putInt(KEY_CUSTOM_BG, color).apply()

    fun isWallpaperEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_WALLPAPER_ENABLED, false)
    fun setWallpaperEnabled(ctx: Context, enabled: Boolean) = prefs(ctx).edit().putBoolean(KEY_WALLPAPER_ENABLED, enabled).apply()

    fun getWallpaperBlurLevel(ctx: Context): Int = prefs(ctx).getInt(KEY_WALLPAPER_BLUR, 2).coerceIn(0, 4)
    fun setWallpaperBlurLevel(ctx: Context, level: Int) = prefs(ctx).edit().putInt(KEY_WALLPAPER_BLUR, level.coerceIn(0, 4)).apply()

    fun isThemeAnimEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_THEME_ANIM, true)
    fun setThemeAnimEnabled(ctx: Context, enabled: Boolean) = prefs(ctx).edit().putBoolean(KEY_THEME_ANIM, enabled).apply()

    fun saveAdaptiveColors(ctx: Context, c: AdaptiveColors) {
        prefs(ctx).edit()
            .putBoolean(KEY_ADAPT_SAVED, true)
            .putInt(KEY_ADAPT_BG, c.bg)
            .putInt(KEY_ADAPT_SURFACE, c.surface)
            .putInt(KEY_ADAPT_BORDER, c.border)
            .putInt(KEY_ADAPT_TEXT_PRI, c.textPrimary)
            .putInt(KEY_ADAPT_TEXT_SEC, c.textSecondary)
            .putInt(KEY_ADAPT_TEXT_MUT, c.textMuted)
            .putInt(KEY_ADAPT_ACCENT, c.accent)
            .putInt(KEY_ADAPT_SECOND, c.secondAccent)
            .putBoolean(KEY_ADAPT_DARK, c.isDark)
            .putLong(KEY_ADAPT_AT, System.currentTimeMillis())
            .apply()
    }

    fun loadAdaptiveColors(ctx: Context): AdaptiveColors? {
        val p = prefs(ctx)
        if (!p.getBoolean(KEY_ADAPT_SAVED, false)) return null
        return AdaptiveColors(
            bg = p.getInt(KEY_ADAPT_BG, 0xFF101318.toInt()),
            surface = p.getInt(KEY_ADAPT_SURFACE, 0xFF1B2028.toInt()),
            border = p.getInt(KEY_ADAPT_BORDER, 0xFF344152.toInt()),
            textPrimary = p.getInt(KEY_ADAPT_TEXT_PRI, 0xFFF2F5FA.toInt()),
            textSecondary = p.getInt(KEY_ADAPT_TEXT_SEC, 0xFFB8C4D4.toInt()),
            textMuted = p.getInt(KEY_ADAPT_TEXT_MUT, 0xFF8190A3.toInt()),
            accent = p.getInt(KEY_ADAPT_ACCENT, 0xFF56A8FF.toInt()),
            secondAccent = p.getInt(KEY_ADAPT_SECOND, 0xFFFF8A5B.toInt()),
            isDark = p.getBoolean(KEY_ADAPT_DARK, true)
        )
    }

    // Diaporama K-Pop retiré : toujours désactivé, seul le diaporama de
    // fonds d'écran personnel (Slideshow) reste actif.
    fun getAdaptiveColorsAt(ctx: Context): Long = prefs(ctx).getLong(KEY_ADAPT_AT, 0L)

    fun isKpopSlideshowEnabled(ctx: Context): Boolean = false
    fun setKpopSlideshowEnabled(ctx: Context, enabled: Boolean) = prefs(ctx).edit().putBoolean(KEY_KPOP_SLIDESHOW, enabled).apply()

    fun getKpopSourceMode(ctx: Context): Int = prefs(ctx).getInt(KEY_KPOP_SOURCE, KPOP_SRC_STRAY_KIDS).coerceIn(0, KPOP_SRC_LABELS.lastIndex)
    fun setKpopSourceMode(ctx: Context, mode: Int) = prefs(ctx).edit().putInt(KEY_KPOP_SOURCE, mode.coerceIn(0, KPOP_SRC_LABELS.lastIndex)).apply()

    fun getKpopIntervalIdx(ctx: Context): Int = prefs(ctx).getInt(KEY_KPOP_INTERVAL, 1).coerceIn(0, KPOP_INTERVAL_MS.lastIndex)
    fun setKpopIntervalIdx(ctx: Context, idx: Int) = prefs(ctx).edit().putInt(KEY_KPOP_INTERVAL, idx.coerceIn(0, KPOP_INTERVAL_MS.lastIndex)).apply()
    fun getKpopIntervalMs(ctx: Context): Long = KPOP_INTERVAL_MS[getKpopIntervalIdx(ctx)]

    fun getKpopPhotoIndex(ctx: Context): Int = prefs(ctx).getInt(KEY_KPOP_PHOTO_IDX, 0)
    fun setKpopPhotoIndex(ctx: Context, idx: Int) = prefs(ctx).edit().putInt(KEY_KPOP_PHOTO_IDX, idx.coerceAtLeast(0)).apply()

    fun getKpopLastChangeMs(ctx: Context): Long = prefs(ctx).getLong(KEY_KPOP_LAST_MS, 0L)
    fun setKpopLastChangeMs(ctx: Context, ms: Long) = prefs(ctx).edit().putLong(KEY_KPOP_LAST_MS, ms).apply()

    fun isDotOnLeft(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_DOT_LEFT, false)
    fun setDotOnLeft(ctx: Context, left: Boolean) = prefs(ctx).edit().putBoolean(KEY_DOT_LEFT, left).apply()

    fun isSecondDotEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SECOND_DOT_ENABLED, true)
    fun setSecondDotEnabled(ctx: Context, enabled: Boolean) = prefs(ctx).edit().putBoolean(KEY_SECOND_DOT_ENABLED, enabled).apply()

    fun getPinnedApps(ctx: Context): Set<String> =
        prefs(ctx).getStringSet(KEY_PINNED_APPS, emptySet())?.toSet() ?: emptySet()

    fun togglePinnedApp(ctx: Context, uniqueKey: String): Boolean {
        val current = getPinnedApps(ctx).toMutableSet()
        val added = if (current.contains(uniqueKey)) {
            current.remove(uniqueKey); false
        } else {
            current.add(uniqueKey); true
        }
        prefs(ctx).edit().putStringSet(KEY_PINNED_APPS, current).apply()
        return added
    }

    fun getSecondDotApps(ctx: Context): Set<String> =
        prefs(ctx).getStringSet(KEY_SECOND_DOT_APPS, emptySet())?.toSet() ?: emptySet()

    fun setSecondDotApps(ctx: Context, keys: Set<String>) {
        prefs(ctx).edit().putStringSet(KEY_SECOND_DOT_APPS, keys).apply()
    }

    fun toggleSecondDotApp(ctx: Context, uniqueKey: String): Boolean {
        val current = getSecondDotApps(ctx).toMutableSet()
        val added = if (current.contains(uniqueKey)) {
            current.remove(uniqueKey); false
        } else {
            current.add(uniqueKey); true
        }
        setSecondDotApps(ctx, current)
        return added
    }

    fun getAppLayoutMode(ctx: Context): Int = prefs(ctx).getInt(KEY_APP_LAYOUT_MODE, APP_LAYOUT_GRID_SCROLL).coerceIn(0, 2)
    fun setAppLayoutMode(ctx: Context, mode: Int) = prefs(ctx).edit().putInt(KEY_APP_LAYOUT_MODE, mode.coerceIn(0, 2)).apply()

    fun getAppGridCols(ctx: Context): Int = prefs(ctx).getInt(KEY_APP_GRID_COLS, 4).coerceIn(3, 6)
    fun setAppGridCols(ctx: Context, cols: Int) = prefs(ctx).edit().putInt(KEY_APP_GRID_COLS, cols.coerceIn(3, 6)).apply()

    fun getDockAppStyle(ctx: Context): Int = prefs(ctx).getInt("dock_app_style", 0)
    fun setDockAppStyle(ctx: Context, i: Int) = prefs(ctx).edit().putInt("dock_app_style", i).apply()
    fun isHideAppNames(ctx: Context): Boolean = prefs(ctx).getBoolean("hide_app_names", false)
    fun setHideAppNames(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("hide_app_names", on).apply()

    fun getAppGridRows(ctx: Context): Int = prefs(ctx).getInt(KEY_APP_GRID_ROWS, 5).coerceIn(4, 8)
    fun setAppGridRows(ctx: Context, rows: Int) = prefs(ctx).edit().putInt(KEY_APP_GRID_ROWS, rows.coerceIn(4, 8)).apply()

    fun isShowAppIcons(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SHOW_APP_ICONS, true)
    fun setShowAppIcons(ctx: Context, show: Boolean) = prefs(ctx).edit().putBoolean(KEY_SHOW_APP_ICONS, show).apply()

    fun getIconPackPackage(ctx: Context): String = prefs(ctx).getString(KEY_ICON_PACK, "") ?: ""

    fun getIconMaskMode(ctx: Context): Int =
        prefs(ctx).getInt("icon_mask_mode", IconMasks.MODE_MEEGO).coerceIn(0, 4)
    fun setIconMaskMode(ctx: Context, mode: Int) =
        prefs(ctx).edit().putInt("icon_mask_mode", mode.coerceIn(0, 4)).apply()
    fun setIconPackPackage(ctx: Context, pkg: String) = prefs(ctx).edit().putString(KEY_ICON_PACK, pkg).apply()

    fun getHiddenApps(ctx: Context): Set<String> =
        prefs(ctx).getStringSet(KEY_HIDDEN_APPS, emptySet())?.toSet() ?: emptySet()

    fun setHiddenApps(ctx: Context, keys: Set<String>) {
        prefs(ctx).edit().putStringSet(KEY_HIDDEN_APPS, keys).apply()
    }

    fun getAppCustomName(ctx: Context, pkg: String): String? =
        prefs(ctx).getString("app_name_$pkg", null)?.takeIf { it.isNotBlank() }
    fun setAppCustomName(ctx: Context, pkg: String, name: String?) {
        if (name.isNullOrBlank()) prefs(ctx).edit().remove("app_name_$pkg").apply()
        else prefs(ctx).edit().putString("app_name_$pkg", name.trim()).apply()
    }
    fun hideApp(ctx: Context, uniqueKey: String) {
        val cur = getHiddenApps(ctx).toMutableSet()
        cur.add(uniqueKey)
        setHiddenApps(ctx, cur)
    }

    fun unhideApp(ctx: Context, uniqueKey: String) {
        val cur = getHiddenApps(ctx).toMutableSet()
        cur.remove(uniqueKey)
        setHiddenApps(ctx, cur)
    }

    fun recordAppOpened(ctx: Context, uniqueKey: String) {
        val raw = prefs(ctx).getString(KEY_LOCAL_RECENTS, "") ?: ""
        val list = raw.split("|").filter { it.isNotBlank() && it != uniqueKey }.toMutableList()
        list.add(0, uniqueKey)
        prefs(ctx).edit().putString(KEY_LOCAL_RECENTS, list.take(25).joinToString("|")).apply()
    }

    fun getLocalRecentApps(ctx: Context): List<String> {
        val raw = prefs(ctx).getString(KEY_LOCAL_RECENTS, "") ?: ""
        return raw.split("|").filter { it.isNotBlank() }
    }

    fun isShowMusicShortcut(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SHOW_MUSIC_SHORTCUT, true)
    fun setShowMusicShortcut(ctx: Context, show: Boolean) = prefs(ctx).edit().putBoolean(KEY_SHOW_MUSIC_SHORTCUT, show).apply()

    fun getMusicAppPackage(ctx: Context): String = prefs(ctx).getString(KEY_MUSIC_APP_PKG, "") ?: ""
    fun setMusicAppPackage(ctx: Context, pkg: String) = prefs(ctx).edit().putString(KEY_MUSIC_APP_PKG, pkg).apply()

    fun isEpubPageMode(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_EPUB_PAGE_MODE, true)
    fun setEpubPageMode(ctx: Context, paged: Boolean) = prefs(ctx).edit().putBoolean(KEY_EPUB_PAGE_MODE, paged).apply()

    fun isEpubVolumeTurn(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_EPUB_VOLUME_TURN, true)
    fun setEpubVolumeTurn(ctx: Context, enabled: Boolean) = prefs(ctx).edit().putBoolean(KEY_EPUB_VOLUME_TURN, enabled).apply()

    fun getEpubTheme(ctx: Context): Int = prefs(ctx).getInt(KEY_EPUB_THEME, EPUB_THEME_AUTO).coerceIn(0, EPUB_THEME_LABELS.lastIndex)
    fun setEpubTheme(ctx: Context, mode: Int) = prefs(ctx).edit().putInt(KEY_EPUB_THEME, mode.coerceIn(0, EPUB_THEME_LABELS.lastIndex)).apply()

    fun getEpubFont(ctx: Context): Int = prefs(ctx).getInt(KEY_EPUB_FONT, EPUB_FONT_SERIF).coerceIn(0, EPUB_FONT_LABELS.lastIndex)
    fun setEpubFont(ctx: Context, idx: Int) = prefs(ctx).edit().putInt(KEY_EPUB_FONT, idx.coerceIn(0, EPUB_FONT_LABELS.lastIndex)).apply()

    fun getEpubSizeSp(ctx: Context): Float = prefs(ctx).getFloat(KEY_EPUB_SIZE, 18f).coerceIn(14f, 26f)
    fun setEpubSizeSp(ctx: Context, sp: Float) = prefs(ctx).edit().putFloat(KEY_EPUB_SIZE, sp.coerceIn(14f, 26f)).apply()

    fun getEpubLineSpacingIdx(ctx: Context): Int = prefs(ctx).getInt(KEY_EPUB_LINE_SPACING, 2).coerceIn(0, EPUB_LINE_SPACING_MULTS.lastIndex)
    fun setEpubLineSpacingIdx(ctx: Context, idx: Int) = prefs(ctx).edit().putInt(KEY_EPUB_LINE_SPACING, idx.coerceIn(0, EPUB_LINE_SPACING_MULTS.lastIndex)).apply()
    fun getEpubLineSpacingMult(ctx: Context): Float = EPUB_LINE_SPACING_MULTS[getEpubLineSpacingIdx(ctx)]

    fun isEpubJustified(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_EPUB_JUSTIFY, true)
    fun setEpubJustified(ctx: Context, justified: Boolean) = prefs(ctx).edit().putBoolean(KEY_EPUB_JUSTIFY, justified).apply()

    fun isEpubHyphenation(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_EPUB_HYPHEN, true)
    fun setEpubHyphenation(ctx: Context, enabled: Boolean) = prefs(ctx).edit().putBoolean(KEY_EPUB_HYPHEN, enabled).apply()

    fun getEpubParaMode(ctx: Context): Int = prefs(ctx).getInt(KEY_EPUB_PARA_MODE, EPUB_PARA_INDENT).coerceIn(0, EPUB_PARA_LABELS.lastIndex)
    fun setEpubParaMode(ctx: Context, mode: Int) = prefs(ctx).edit().putInt(KEY_EPUB_PARA_MODE, mode.coerceIn(0, EPUB_PARA_LABELS.lastIndex)).apply()

    fun getEpubMarginIdx(ctx: Context): Int = prefs(ctx).getInt(KEY_EPUB_MARGIN, 1).coerceIn(0, EPUB_MARGIN_DPS.lastIndex)
    fun setEpubMarginIdx(ctx: Context, idx: Int) = prefs(ctx).edit().putInt(KEY_EPUB_MARGIN, idx.coerceIn(0, EPUB_MARGIN_DPS.lastIndex)).apply()
    fun getEpubMarginDp(ctx: Context): Int = EPUB_MARGIN_DPS[getEpubMarginIdx(ctx)]

    fun getTtsRate(ctx: Context): Float = prefs(ctx).getFloat(KEY_TTS_RATE, 1.0f)
    fun setTtsRate(ctx: Context, rate: Float) = prefs(ctx).edit().putFloat(KEY_TTS_RATE, rate).apply()

    fun getTtsVoice(ctx: Context): String = prefs(ctx).getString(KEY_TTS_VOICE, "") ?: ""
    fun setTtsVoice(ctx: Context, voice: String) = prefs(ctx).edit().putString(KEY_TTS_VOICE, voice).apply()

    fun loadBooks(ctx: Context): MutableList<EpubBookMeta> {
        val raw = prefs(ctx).getString(KEY_BOOKS, null) ?: return mutableListOf()
        val list = mutableListOf<EpubBookMeta>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    EpubBookMeta(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        author = o.optString("author"),
                        fileName = o.optString("fileName"),
                        chapterCount = o.optInt("chapterCount", 1),
                        lastChapter = o.optInt("lastChapter", 0),
                        lastParagraph = o.optInt("lastParagraph", 0)
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveBooks(ctx: Context, books: List<EpubBookMeta>) {
        val arr = JSONArray()
        for (b in books) {
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("author", b.author)
                put("fileName", b.fileName)
                put("chapterCount", b.chapterCount)
                put("lastChapter", b.lastChapter)
                put("lastParagraph", b.lastParagraph)
            })
        }
        prefs(ctx).edit().putString(KEY_BOOKS, arr.toString()).apply()
    }

    fun getGbPaletteIdx(ctx: Context): Int = prefs(ctx).getInt(KEY_GB_PALETTE, GameBoyCore.PAL_DMG_GREEN).coerceIn(0, GameBoyCore.PAL_LABELS.lastIndex)
    fun setGbPaletteIdx(ctx: Context, idx: Int) = prefs(ctx).edit().putInt(KEY_GB_PALETTE, idx.coerceIn(0, GameBoyCore.PAL_LABELS.lastIndex)).apply()

    fun isGbMuted(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_GB_MUTED, false)
    fun setGbMuted(ctx: Context, muted: Boolean) = prefs(ctx).edit().putBoolean(KEY_GB_MUTED, muted).apply()

    fun loadGbRoms(ctx: Context): MutableList<GbRomMeta> {
        val raw = prefs(ctx).getString(KEY_GB_ROMS, null) ?: return mutableListOf()
        val list = mutableListOf<GbRomMeta>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    GbRomMeta(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        fileName = o.optString("fileName"),
                        isCgb = o.optBoolean("isCgb", false)
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveGbRoms(ctx: Context, roms: List<GbRomMeta>) {
        val arr = JSONArray()
        for (r in roms) {
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("title", r.title)
                put("fileName", r.fileName)
                put("isCgb", r.isCgb)
            })
        }
        prefs(ctx).edit().putString(KEY_GB_ROMS, arr.toString()).apply()
    }

    fun getEmulatorPackage(ctx: Context, systemId: String): String {
        val defaultVal = if (EmulatorCatalog.getSystem(systemId).supportsBuiltIn) EmulatorCatalog.PKG_BUILTIN else ""
        return prefs(ctx).getString("$KEY_EMU_PREFIX$systemId", defaultVal) ?: defaultVal
    }

    fun setEmulatorPackage(ctx: Context, systemId: String, pkg: String) {
        prefs(ctx).edit().putString("$KEY_EMU_PREFIX$systemId", pkg).apply()
    }

    fun loadRetroGames(ctx: Context): MutableList<RetroGameMeta> {
        val p = prefs(ctx)
        val raw = p.getString(KEY_RETRO_GAMES, null)
        if (raw != null) {
            val list = mutableListOf<RetroGameMeta>()
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        RetroGameMeta(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            systemId = o.optString("systemId", "gb"),
                            isInternalFile = o.optBoolean("isInternalFile", false),
                            fileName = o.optString("fileName", ""),
                            contentUri = o.optString("contentUri", "")
                        )
                    )
                }
            } catch (_: Exception) {}
            return list
        }
        // Automatic one-time migration from legacy v5.0 Game Boy library
        val legacy = loadGbRoms(ctx)
        val migrated = legacy.map { g ->
            RetroGameMeta(
                id = g.id,
                title = g.title,
                systemId = if (g.isCgb) "gbc" else "gb",
                isInternalFile = true,
                fileName = g.fileName,
                contentUri = ""
            )
        }.toMutableList()
        if (migrated.isNotEmpty()) saveRetroGames(ctx, migrated)
        return migrated
    }

    fun saveRetroGames(ctx: Context, games: List<RetroGameMeta>) {
        val arr = JSONArray()
        for (g in games) {
            arr.put(JSONObject().apply {
                put("id", g.id)
                put("title", g.title)
                put("systemId", g.systemId)
                put("isInternalFile", g.isInternalFile)
                put("fileName", g.fileName)
                put("contentUri", g.contentUri)
            })
        }
        prefs(ctx).edit().putString(KEY_RETRO_GAMES, arr.toString()).apply()
    }

    fun loadNotes(ctx: Context): MutableList<NoteItem> {
        val raw = prefs(ctx).getString(KEY_NOTES, null) ?: return mutableListOf()
        val list = mutableListOf<NoteItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    NoteItem(
                        id = o.optString("id"),
                        text = o.optString("text"),
                        createdAt = o.optString("createdAt"),
                        pinned = o.optBoolean("pinned", false)
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveNotes(ctx: Context, notes: List<NoteItem>) {
        val arr = JSONArray()
        for (n in notes) {
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("text", n.text)
                put("createdAt", n.createdAt)
                put("pinned", n.pinned)
            })
        }
        prefs(ctx).edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    fun loadRssFeeds(ctx: Context): MutableList<String> {
        val raw = prefs(ctx).getString(KEY_RSS_FEEDS, null)
        if (raw.isNullOrBlank()) {
            return mutableListOf(
                "https://www.francetvinfo.fr/titres.rss",
                "https://www.lemonde.fr/rss/une.xml"
            )
        }
        val list = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val url = arr.optString(i)
                if (url.isNotBlank()) list.add(url)
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveRssFeeds(ctx: Context, feeds: List<String>) {
        val arr = JSONArray()
        feeds.forEach { arr.put(it) }
        prefs(ctx).edit().putString(KEY_RSS_FEEDS, arr.toString()).apply()
    }

    fun addKpopRssFeeds(ctx: Context): Int {
        val current = loadRssFeeds(ctx)
        var added = 0
        for (feed in KPOP_RSS_FEEDS.reversed()) {
            if (!current.contains(feed)) {
                current.add(0, feed)
                added++
            }
        }
        if (added > 0) saveRssFeeds(ctx, current)
        return added
    }

    fun getSearchEngine(ctx: Context): Int = prefs(ctx).getInt(KEY_SEARCH_ENGINE, 0).coerceIn(0, SEARCH_ENGINES.lastIndex)
    fun setSearchEngine(ctx: Context, idx: Int) = prefs(ctx).edit().putInt(KEY_SEARCH_ENGINE, idx).apply()

    fun getSearchUrl(ctx: Context, encodedQuery: String): String = when (getSearchEngine(ctx)) {
        1 -> "https://www.qwant.com/?q=$encodedQuery"
        2 -> "https://www.startpage.com/do/search?q=$encodedQuery"
        else -> "https://duckduckgo.com/?q=$encodedQuery"
    }

    fun isShowWisdom(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SHOW_WISDOM, true)
    fun setShowWisdom(ctx: Context, show: Boolean) = prefs(ctx).edit().putBoolean(KEY_SHOW_WISDOM, show).apply()

    fun isShowFitnessBar(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SHOW_FITNESS_BAR, true)
    fun setShowFitnessBar(ctx: Context, show: Boolean) = prefs(ctx).edit().putBoolean(KEY_SHOW_FITNESS_BAR, show).apply()

    fun getTodaySteps(ctx: Context): Long {
        val p = prefs(ctx)
        val today = todayKey()
        if (p.getString(KEY_STEPS_DATE, "") != today) return 0L
        val baseline = p.getLong(KEY_STEPS_BASELINE, -1L)
        val lastRaw = p.getLong(KEY_STEPS_LAST_RAW, -1L)
        val offset = p.getLong(KEY_STEPS_OFFSET, 0L)
        val detector = p.getLong(KEY_STEPS_DETECTOR, 0L)
        val hwSteps = if (baseline >= 0L && lastRaw >= baseline) offset + (lastRaw - baseline) else offset
        return maxOf(hwSteps, detector).coerceAtLeast(0L)
    }

    fun recordHardwareStepCounter(ctx: Context, rawCount: Long): Long {
        if (rawCount < 0L) return getTodaySteps(ctx)
        val p = prefs(ctx)
        val today = todayKey()
        val storedDate = p.getString(KEY_STEPS_DATE, "") ?: ""
        var baseline = p.getLong(KEY_STEPS_BASELINE, -1L)
        var lastRaw = p.getLong(KEY_STEPS_LAST_RAW, -1L)
        var offset = p.getLong(KEY_STEPS_OFFSET, 0L)

        if (storedDate != today || baseline < 0L) {
            baseline = rawCount
            lastRaw = rawCount
            offset = 0L
            p.edit()
                .putString(KEY_STEPS_DATE, today)
                .putLong(KEY_STEPS_BASELINE, baseline)
                .putLong(KEY_STEPS_LAST_RAW, lastRaw)
                .putLong(KEY_STEPS_OFFSET, 0L)
                .putLong(KEY_STEPS_DETECTOR, 0L)
                .apply()
            return 0L
        }

        if (rawCount < lastRaw) {
            // Device rebooted mid-day: preserve accumulated steps before reboot
            offset += (lastRaw - baseline).coerceAtLeast(0L)
            baseline = 0L
        }
        lastRaw = rawCount
        p.edit()
            .putString(KEY_STEPS_DATE, today)
            .putLong(KEY_STEPS_BASELINE, baseline)
            .putLong(KEY_STEPS_LAST_RAW, lastRaw)
            .putLong(KEY_STEPS_OFFSET, offset)
            .apply()
        return (offset + (rawCount - baseline).coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun incrementDetectorSteps(ctx: Context): Long {
        val p = prefs(ctx)
        val today = todayKey()
        val prev = if (p.getString(KEY_STEPS_DATE, "") == today) p.getLong(KEY_STEPS_DETECTOR, 0L) else 0L
        val next = prev + 1L
        p.edit()
            .putString(KEY_STEPS_DATE, today)
            .putLong(KEY_STEPS_DETECTOR, next)
            .apply()
        return next
    }

    fun resetTodaySteps(ctx: Context) {
        val p = prefs(ctx)
        val lastRaw = p.getLong(KEY_STEPS_LAST_RAW, -1L)
        p.edit()
            .putString(KEY_STEPS_DATE, todayKey())
            .putLong(KEY_STEPS_BASELINE, if (lastRaw >= 0L) lastRaw else -1L)
            .putLong(KEY_STEPS_OFFSET, 0L)
            .putLong(KEY_STEPS_DETECTOR, 0L)
            .apply()
    }

    fun getZodiacIndex(ctx: Context): Int = prefs(ctx).getInt(KEY_ZODIAC_IDX, 8).coerceIn(0, 11)
    fun setZodiacIndex(ctx: Context, idx: Int) = prefs(ctx).edit().putInt(KEY_ZODIAC_IDX, idx).apply()

    fun getWeatherCity(ctx: Context): String = prefs(ctx).getString(KEY_WEATHER_CITY, "Beauvais") ?: "Beauvais"
    fun getWeatherLat(ctx: Context): Double = prefs(ctx).getFloat(KEY_WEATHER_LAT, 49.4295f).toDouble()
    fun getWeatherLon(ctx: Context): Double = prefs(ctx).getFloat(KEY_WEATHER_LON, 2.0807f).toDouble()

    fun setWeatherLocation(ctx: Context, city: String, lat: Double, lon: Double) {
        prefs(ctx).edit()
            .putString(KEY_WEATHER_CITY, city)
            .putFloat(KEY_WEATHER_LAT, lat.toFloat())
            .putFloat(KEY_WEATHER_LON, lon.toFloat())
            .apply()
    }

    fun saveCachedWeather(ctx: Context, snap: WeatherSnapshot) {
        val o = JSONObject().apply {
            put("city", snap.city)
            put("tempC", snap.tempC)
            put("minC", snap.minC)
            put("maxC", snap.maxC)
            put("windKmh", snap.windKmh)
            put("weatherCode", snap.weatherCode)
            put("updatedAt", snap.updatedAt)
        }
        prefs(ctx).edit().putString(KEY_WEATHER_CACHE, o.toString()).apply()
    }

    fun loadCachedWeather(ctx: Context): WeatherSnapshot? {
        val raw = prefs(ctx).getString(KEY_WEATHER_CACHE, null) ?: return null
        return try {
            val o = JSONObject(raw)
            WeatherSnapshot(
                city = o.optString("city", "Beauvais"),
                tempC = o.optInt("tempC", 0),
                minC = o.optInt("minC", 0),
                maxC = o.optInt("maxC", 0),
                windKmh = o.optInt("windKmh", 0),
                weatherCode = o.optInt("weatherCode", 0),
                updatedAt = o.optString("updatedAt", "--:--")
            )
        } catch (_: Exception) {
            null
        }
    }

    // Hub Swipe & Integrated Keyboard (v6.2)
    private const val KEY_HUB_SWIPE = "hub_swipe_enabled"
    private const val KEY_IME_LAYOUT = "ime_layout_mode"
    private const val KEY_IME_HEIGHT = "ime_height_mode"
    private const val KEY_IME_NUM_ROW = "ime_num_row"
    private const val KEY_IME_VIBRATE = "ime_vibrate"

    val IME_LAYOUT_LABELS = arrayOf("AZERTY (FR)", "QWERTY (EN)")
    val IME_HEIGHT_LABELS = arrayOf("Compact", "Normal", "Grand")

    fun isHubSwipeEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_HUB_SWIPE, true)

    // Swipe haut maintenu depuis une application : ouvrir les fenêtres
    // E-Ink Launcher au lieu du multitâche système horizontal.
    fun getHomeNewsLines(ctx: Context): Int =
        prefs(ctx).getInt("home_news_lines", 3).coerceIn(1, 6)
    fun setHomeNewsLines(ctx: Context, n: Int) =
        prefs(ctx).edit().putInt("home_news_lines", n.coerceIn(1, 6)).apply()
    fun isHomeElementOn(ctx: Context, key: String): Boolean =
        prefs(ctx).getBoolean("home_elem_" + key, true)
    fun setHomeElementOn(ctx: Context, key: String, on: Boolean) =
        prefs(ctx).edit().putBoolean("home_elem_" + key, on).apply()
    fun getHomeOrder(ctx: Context): List<String> {
        val stored = (prefs(ctx).getString("home_order", "ia,musique,citation,tarot,evenements") ?: "")
            .split(",").filter { it.isNotBlank() }
        // Installations existantes : le champ IA arrive en tête une fois,
        // ensuite l'ordre personnalisé (qui le contient) est respecté.
        return if ("ia" in stored) stored else listOf("ia") + stored
    }
    fun setHomeOrder(ctx: Context, order: List<String>) =
        prefs(ctx).edit().putString("home_order", order.joinToString(",")).apply()
    fun isPureDefaultApplied(ctx: Context): Boolean =
        prefs(ctx).getBoolean("pure_default_applied", false)
    fun setPureDefaultApplied(ctx: Context) =
        prefs(ctx).edit().putBoolean("pure_default_applied", true).apply()
    fun isMeegoDefaultApplied(ctx: Context): Boolean =
        prefs(ctx).getBoolean("meego_default_applied", false)
    fun setMeegoDefaultApplied(ctx: Context) =
        prefs(ctx).edit().putBoolean("meego_default_applied", true).apply()
    fun isMeegoGridApplied(ctx: Context): Boolean =
        prefs(ctx).getBoolean("meego_grid_applied", false)
    fun setMeegoGridApplied(ctx: Context) =
        prefs(ctx).edit().putBoolean("meego_grid_applied", true).apply()
    fun isSailfishDefaultApplied(ctx: Context): Boolean =
        prefs(ctx).getBoolean("sailfish_default_applied", false)
    fun setSailfishDefaultApplied(ctx: Context) =
        prefs(ctx).edit().putBoolean("sailfish_default_applied", true).apply()
    fun isDockReplacesBottomBar(ctx: Context): Boolean = true
    fun setDockReplacesBottomBar(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("dock_replaces_bottom_bar", v).apply()
    fun isPulleyOnlyMode(ctx: Context): Boolean = true
    // Effet de défilement : 0 aucun, 1 vague, 2 inclinaison 3D, 3 bords
    fun getScrollEffect(ctx: Context): Int = prefs(ctx).getInt("scroll_effect", 1)
    fun setScrollEffect(ctx: Context, v: Int) =
        prefs(ctx).edit().putInt("scroll_effect", v).apply()
    // Masquer heure (haut) et dock (bas) pendant le défilement, fondu + glissement
    fun isChromeHideOnScroll(ctx: Context): Boolean =
        prefs(ctx).getBoolean("chrome_hide_scroll", true)
    fun setChromeHideOnScroll(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("chrome_hide_scroll", v).apply()
    fun isCurrentAppPageEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean("current_app_page", false)
    fun setCurrentAppPageEnabled(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("current_app_page", v).apply()
    fun setPulleyOnlyMode(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("pulley_only_mode", v).apply()
    fun isSetupChecklistShown(ctx: Context): Boolean =
        prefs(ctx).getBoolean("setup_checklist_shown", false)
    fun setSetupChecklistShown(ctx: Context) =
        prefs(ctx).edit().putBoolean("setup_checklist_shown", true).apply()

    fun isRecentsRedirectEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean("recents_redirect_enabled", false)
    fun setRecentsRedirectEnabled(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("recents_redirect_enabled", v).apply()
    fun setHubSwipeEnabled(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean(KEY_HUB_SWIPE, v).apply()

    fun getImeLayout(ctx: Context): Int = prefs(ctx).getInt(KEY_IME_LAYOUT, 0).coerceIn(0, 1)
    fun setImeLayout(ctx: Context, v: Int) = prefs(ctx).edit().putInt(KEY_IME_LAYOUT, v).apply()

    fun getImeHeight(ctx: Context): Int = prefs(ctx).getInt(KEY_IME_HEIGHT, 1).coerceIn(0, 2)
    fun setImeHeight(ctx: Context, v: Int) = prefs(ctx).edit().putInt(KEY_IME_HEIGHT, v).apply()

    fun isImeNumRow(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_IME_NUM_ROW, true)
    fun setImeNumRow(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean(KEY_IME_NUM_ROW, v).apply()

    fun isImeVibrate(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_IME_VIBRATE, true)
    fun setImeVibrate(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean(KEY_IME_VIBRATE, v).apply()


    // Hub Typography & Spacing (v7.6 - includes Apps-like compact mode)
    private const val KEY_HUB_TEXT_SCALE = "hub_text_scale_mode"
    private const val KEY_HUB_SPACING = "hub_spacing_mode"

    val HUB_TEXT_SCALE_LABELS = arrayOf("Applis (compact)", "Compact", "Normal", "Grand")
    val HUB_SPACING_LABELS = arrayOf("Applis (serré)", "Serré", "Normal", "Aéré")
    private val HUB_TEXT_SCALES = floatArrayOf(0.78f, 0.88f, 1.0f, 1.16f)
    private val HUB_SPACING_FACTORS = floatArrayOf(0.45f, 0.72f, 1.0f, 1.32f)

    fun getHubTextScaleMode(ctx: Context): Int = prefs(ctx).getInt(KEY_HUB_TEXT_SCALE, 2).coerceIn(0, 4)
    fun setHubTextScaleMode(ctx: Context, mode: Int) = prefs(ctx).edit().putInt(KEY_HUB_TEXT_SCALE, mode.coerceIn(0, 4)).apply()
    fun getHubTextScaleFactor(ctx: Context): Float = HUB_TEXT_SCALES[getHubTextScaleMode(ctx)]

    fun getHubSpacingMode(ctx: Context): Int = prefs(ctx).getInt(KEY_HUB_SPACING, 2).coerceIn(0, 4)
    fun setHubSpacingMode(ctx: Context, mode: Int) = prefs(ctx).edit().putInt(KEY_HUB_SPACING, mode.coerceIn(0, 4)).apply()
    fun getHubSpacingFactor(ctx: Context): Float = HUB_SPACING_FACTORS[getHubSpacingMode(ctx)]

    // Custom App Folders (v9.2)
    private const val KEY_APP_FOLDERS_JSON = "app_folders_v92"

    fun loadAppFolders(ctx: Context): LinkedHashMap<String, MutableList<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        val raw = prefs(ctx).getString(KEY_APP_FOLDERS_JSON, null) ?: return out
        try {
            val obj = org.json.JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                val arr = obj.optJSONArray(name) ?: continue
                val list = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) list.add(v)
                }
                if (name.isNotBlank()) out[name] = list
            }
        } catch (_: Exception) {}
        return out
    }

    fun saveAppFolders(ctx: Context, folders: Map<String, List<String>>) {
        val obj = org.json.JSONObject()
        for ((name, list) in folders) {
            val arr = org.json.JSONArray()
            list.distinct().forEach { arr.put(it) }
            obj.put(name, arr)
        }
        prefs(ctx).edit().putString(KEY_APP_FOLDERS_JSON, obj.toString()).apply()
    }

    // Custom Smart Category override per app (v9.7)
    private const val KEY_APP_CAT_PREFIX = "app_cat_override_"

    fun getAppCategoryOverride(ctx: Context, appKey: String): String? =
        prefs(ctx).getString(KEY_APP_CAT_PREFIX + appKey, null)?.takeIf { it.isNotBlank() }

    fun setAppCategoryOverride(ctx: Context, appKey: String, category: String?) {
        val ed = prefs(ctx).edit()
        if (category.isNullOrBlank()) ed.remove(KEY_APP_CAT_PREFIX + appKey)
        else ed.putString(KEY_APP_CAT_PREFIX + appKey, category)
        ed.apply()
    }
}
