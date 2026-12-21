package com.volla.einklauncher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object PrefsManager {
    private const val PREFS = "volla_eink_prefs"
    private const val KEY_EINK_MAX = "eink_max_mode"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_DOT_LEFT = "red_dot_left"
    private const val KEY_SEARCH_ENGINE = "search_engine"
    private const val KEY_NOTES = "notes_json"
    private const val KEY_RSS_FEEDS = "rss_feeds_json"
    private const val KEY_PINNED_APPS = "pinned_red_dot_apps"

    val SEARCH_ENGINES = arrayOf("DuckDuckGo", "Qwant", "Startpage")

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEInkMax(context: Context): Boolean = prefs(context).getBoolean(KEY_EINK_MAX, false)
    fun setEInkMax(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_EINK_MAX, enabled).apply()
    }

    fun isDarkTheme(context: Context): Boolean = prefs(context).getBoolean(KEY_DARK_THEME, true)
    fun setDarkTheme(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    fun isDotOnLeft(context: Context): Boolean = prefs(context).getBoolean(KEY_DOT_LEFT, false)
    fun setDotOnLeft(context: Context, left: Boolean) {
        prefs(context).edit().putBoolean(KEY_DOT_LEFT, left).apply()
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
