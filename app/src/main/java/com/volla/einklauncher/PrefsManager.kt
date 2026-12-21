package com.volla.einklauncher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object PrefsManager {
    private const val PREFS = "volla_eink_prefs"
    private const val KEY_EINK_MODE = "eink_mode_v2" // 0=OFF, 1=WHITE, 2=BLACK
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_DOT_LEFT = "red_dot_left"
    private const val KEY_SEARCH_ENGINE = "search_engine"
    private const val KEY_ZODIAC_IDX = "zodiac_sign_idx"
    private const val KEY_SHOW_WISDOM = "show_daily_wisdom"
    private const val KEY_WEATHER_CITY = "weather_city"
    private const val KEY_WEATHER_LAT = "weather_lat"
    private const val KEY_WEATHER_LON = "weather_lon"
    private const val KEY_WEATHER_CACHE = "weather_cache_json"
    private const val KEY_NOTES = "notes_json"
    private const val KEY_RSS_FEEDS = "rss_feeds_json"
    private const val KEY_PINNED_APPS = "pinned_red_dot_apps"

    const val EINK_OFF = 0
    const val EINK_WHITE = 1
    const val EINK_BLACK = 2

    val SEARCH_ENGINES = arrayOf("DuckDuckGo", "Qwant", "Startpage")

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getEInkMode(context: Context): Int = prefs(context).getInt(KEY_EINK_MODE, EINK_OFF).coerceIn(0, 2)
    fun setEInkMode(context: Context, mode: Int) {
        prefs(context).edit().putInt(KEY_EINK_MODE, mode.coerceIn(0, 2)).apply()
    }

    fun isDarkTheme(context: Context): Boolean = prefs(context).getBoolean(KEY_DARK_THEME, true)
    fun setDarkTheme(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    fun isDotOnLeft(context: Context): Boolean = prefs(context).getBoolean(KEY_DOT_LEFT, false)
    fun setDotOnLeft(context: Context, left: Boolean) {
        prefs(context).edit().putBoolean(KEY_DOT_LEFT, left).apply()
    }

    fun getZodiacIndex(context: Context): Int = prefs(context).getInt(KEY_ZODIAC_IDX, 8).coerceIn(0, 11)
    fun setZodiacIndex(context: Context, idx: Int) {
        prefs(context).edit().putInt(KEY_ZODIAC_IDX, idx.coerceIn(0, 11)).apply()
    }

    fun isShowWisdom(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_WISDOM, true)
    fun setShowWisdom(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_WISDOM, show).apply()
    }

    fun getWeatherCity(context: Context): String =
        prefs(context).getString(KEY_WEATHER_CITY, "Beauvais") ?: "Beauvais"

    fun getWeatherLat(context: Context): Double =
        java.lang.Double.longBitsToDouble(
            prefs(context).getLong(KEY_WEATHER_LAT, java.lang.Double.doubleToRawLongBits(49.4295))
        )

    fun getWeatherLon(context: Context): Double =
        java.lang.Double.longBitsToDouble(
            prefs(context).getLong(KEY_WEATHER_LON, java.lang.Double.doubleToRawLongBits(2.0807))
        )

    fun setWeatherLocation(context: Context, city: String, lat: Double, lon: Double) {
        prefs(context).edit()
            .putString(KEY_WEATHER_CITY, city)
            .putLong(KEY_WEATHER_LAT, java.lang.Double.doubleToRawLongBits(lat))
            .putLong(KEY_WEATHER_LON, java.lang.Double.doubleToRawLongBits(lon))
            .apply()
    }

    fun loadCachedWeather(context: Context): WeatherSnapshot? {
        val raw = prefs(context).getString(KEY_WEATHER_CACHE, null) ?: return null
        return try {
            val o = JSONObject(raw)
            WeatherSnapshot(
                city = o.optString("city", getWeatherCity(context)),
                tempC = o.optInt("temp", 0),
                minC = o.optInt("min", 0),
                maxC = o.optInt("max", 0),
                windKmh = o.optInt("wind", 0),
                weatherCode = o.optInt("code", 0),
                updatedAt = o.optString("updated", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveCachedWeather(context: Context, w: WeatherSnapshot) {
        val o = JSONObject()
        o.put("city", w.city)
        o.put("temp", w.tempC)
        o.put("min", w.minC)
        o.put("max", w.maxC)
        o.put("wind", w.windKmh)
        o.put("code", w.weatherCode)
        o.put("updated", w.updatedAt)
        prefs(context).edit().putString(KEY_WEATHER_CACHE, o.toString()).apply()
    }

    fun getSearchEngine(context: Context): String =
        prefs(context).getString(KEY_SEARCH_ENGINE, SEARCH_ENGINES[0]) ?: SEARCH_ENGINES[0]

    fun setSearchEngine(context: Context, engine: String) {
        prefs(context).edit().putString(KEY_SEARCH_ENGINE, engine).apply()
    }

    fun getSearchUrl(context: Context, queryEncoded: String): String = when (getSearchEngine(context)) {
        "Qwant" -> "https://www.qwant.com/?q=$queryEncoded"
        "Startpage" -> "https://www.startpage.com/do/search?q=$queryEncoded"
        else -> "https://duckduckgo.com/?q=$queryEncoded"
    }

    fun getPinnedApps(context: Context): MutableList<String> {
        val raw = prefs(context).getString(KEY_PINNED_APPS, null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) list.add(arr.getString(i))
            list
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun togglePinnedApp(context: Context, uniqueKey: String): Boolean {
        val list = getPinnedApps(context)
        val added = if (list.contains(uniqueKey)) {
            list.remove(uniqueKey)
            false
        } else {
            if (list.size >= 6) list.removeAt(0)
            list.add(uniqueKey)
            true
        }
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_PINNED_APPS, arr.toString()).apply()
        return added
    }

    fun loadNotes(context: Context): MutableList<NoteItem> {
        val raw = prefs(context).getString(KEY_NOTES, null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<NoteItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    NoteItem(
                        id = o.optString("id", "n_$i"),
                        text = o.optString("text", ""),
                        pinned = o.optBoolean("pinned", false),
                        createdAt = o.optString("date", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveNotes(context: Context, notes: List<NoteItem>) {
        val arr = JSONArray()
        for (n in notes) {
            val o = JSONObject()
            o.put("id", n.id)
            o.put("text", n.text)
            o.put("pinned", n.pinned)
            o.put("date", n.createdAt)
            arr.put(o)
        }
        prefs(context).edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    fun loadRssFeeds(context: Context): MutableList<String> {
        val raw = prefs(context).getString(KEY_RSS_FEEDS, null)
        if (raw == null) {
            return mutableListOf(
                "https://www.francetvinfo.fr/titres.rss",
                "https://www.lemonde.fr/rss/une.xml"
            )
        }
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) list.add(arr.getString(i))
            list
        } catch (_: Exception) {
            mutableListOf("https://www.francetvinfo.fr/titres.rss")
        }
    }

    fun saveRssFeeds(context: Context, feeds: List<String>) {
        val arr = JSONArray()
        feeds.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_RSS_FEEDS, arr.toString()).apply()
    }
}
