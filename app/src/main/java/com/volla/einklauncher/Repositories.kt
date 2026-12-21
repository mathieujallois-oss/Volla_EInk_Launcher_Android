package com.volla.einklauncher

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Process
import android.os.UserManager
import android.provider.ContactsContract
import android.util.Xml
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object AlphabetHelper {
    val ALL_LETTERS: List<String> = listOf("#") + ('A'..'Z').map { it.toString() }

    fun bucketLetter(label: String): String {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return "#"
        val normalized = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val first = normalized.firstOrNull()?.uppercaseChar() ?: return "#"
        return if (first in 'A'..'Z') first.toString() else "#"
    }
}

object AppRepository {

    fun loadAllApps(context: Context): List<AppItem> {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        val pm = context.packageManager
        val myUser = Process.myUserHandle()
        val result = mutableListOf<AppItem>()

        for (profile in userManager.userProfiles) {
            val isWork = profile != myUser
            val serial = userManager.getSerialNumberForUser(profile)
            val activities = try {
                launcherApps.getActivityList(null, profile)
            } catch (_: Exception) {
                emptyList()
            }
            for (info in activities) {
                if (info.applicationInfo.packageName == context.packageName) continue
                val badgedIcon = try {
                    info.getBadgedIcon(0)
                } catch (_: Exception) {
                    pm.getUserBadgedIcon(info.getIcon(0), profile)
                }
                result.add(
                    AppItem(
                        label = info.label?.toString() ?: info.applicationInfo.packageName,
                        packageName = info.applicationInfo.packageName,
                        componentName = info.componentName,
                        userHandle = profile,
                        userSerial = serial,
                        isWorkProfile = isWork,
                        icon = badgedIcon
                    )
                )
            }
        }
        return result.sortedBy { it.label.lowercase(Locale.FRANCE) }
    }

    fun launchApp(context: Context, app: AppItem): Boolean {
        return try {
            PrefsManager.recordAppOpened(context, app.uniqueKey())
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            launcherApps.startMainActivity(app.componentName, app.userHandle, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        @Suppress("DEPRECATION")
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Returns most recently opened apps (sorted strictly by lastTimeUsed descending),
     * combining Android UsageStatsManager and local MRU history.
     */
    fun getRecentlyOpenedApps(context: Context, allApps: List<AppItem>, limit: Int = 12): List<AppItem> {
        val result = mutableListOf<AppItem>()
        val addedKeys = mutableSetOf<String>()

        // 1. System UsageStats sorted strictly by lastTimeUsed descending
        if (hasUsageStatsPermission(context)) {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            if (usm != null) {
                val end = System.currentTimeMillis()
                val stats = try {
                    val recent24 = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 1000L * 60L * 60L * 48L, end)
                    if (!recent24.isNullOrEmpty()) recent24
                    else usm.queryUsageStats(UsageStatsManager.INTERVAL_WEEKLY, end - 1000L * 60L * 60L * 24L * 7L, end)
                } catch (_: Exception) {
                    emptyList()
                }
                if (!stats.isNullOrEmpty()) {
                    val lastUsedByPkg = mutableMapOf<String, Long>()
                    for (st in stats) {
                        if (st.lastTimeUsed <= 0L || st.packageName == context.packageName) continue
                        val prev = lastUsedByPkg[st.packageName] ?: 0L
                        if (st.lastTimeUsed > prev) lastUsedByPkg[st.packageName] = st.lastTimeUsed
                    }
                    val byPkg = allApps.groupBy { it.packageName }
                    val orderedPkgs = lastUsedByPkg.entries.sortedByDescending { it.value }.map { it.key }
                    for (pkg in orderedPkgs) {
                        val matches = byPkg[pkg] ?: continue
                        for (app in matches) {
                            if (addedKeys.add(app.uniqueKey())) {
                                result.add(app)
                                if (result.size >= limit) return result
                            }
                        }
                    }
                }
            }
        }

        // 2. Supplement with local MRU launches
        val byKey = allApps.associateBy { it.uniqueKey() }
        for (k in PrefsManager.getLocalRecentApps(context)) {
            val app = byKey[k] ?: continue
            if (addedKeys.add(app.uniqueKey())) {
                result.add(app)
                if (result.size >= limit) return result
            }
        }

        // 3. Fill remainder with alphabetical apps if fresh install
        for (app in allApps) {
            if (result.size >= limit) break
            if (addedKeys.add(app.uniqueKey())) result.add(app)
        }
        return result
    }
}

object WeatherRepository {

    fun weatherGlyph(code: Int): String = when (code) {
        0 -> "☀"
        1, 2 -> "⛅"
        3 -> "☁"
        45, 48 -> "〰"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "☂"
        71, 73, 75, 77, 85, 86 -> "❄"
        95, 96, 99 -> "⚡"
        else -> "☁"
    }

    fun weatherLabelFr(code: Int): String = when (code) {
        0 -> "Ciel dégagé"
        1 -> "Peu nuageux"
        2 -> "Partiellement nuageux"
        3 -> "Couvert"
        45, 48 -> "Brouillard"
        51, 53, 55 -> "Bruine"
        61, 63, 65 -> "Pluie"
        71, 73, 75, 77 -> "Neige"
        80, 81, 82 -> "Averses"
        85, 86 -> "Averses de neige"
        95, 96, 99 -> "Orage"
        else -> "Variable"
    }

    fun geocodeCity(cityQuery: String): Triple<String, Double, Double>? {
        val enc = URLEncoder.encode(cityQuery.trim(), "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1&language=fr&format=json"
        val body = httpGet(url) ?: return null
        return try {
            val root = JSONObject(body)
            val arr = root.optJSONArray("results") ?: return null
            if (arr.length() == 0) return null
            val first = arr.getJSONObject(0)
            val name = first.optString("name", cityQuery.trim())
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            Triple(name, lat, lon)
        } catch (_: Exception) {
            null
        }
    }

    fun fetchWeather(city: String, lat: Double, lon: Double): WeatherSnapshot? {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current_weather=true&daily=temperature_2m_max,temperature_2m_min&timezone=auto"
        val body = httpGet(url) ?: return null
        return try {
            val root = JSONObject(body)
            val cur = root.getJSONObject("current_weather")
            val temp = cur.getDouble("temperature").roundToInt()
            val wind = cur.optDouble("windspeed", 0.0).roundToInt()
            val code = cur.optInt("weathercode", 0)
            val daily = root.optJSONObject("daily")
            val minT = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, temp.toDouble())?.roundToInt() ?: temp
            val maxT = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, temp.toDouble())?.roundToInt() ?: temp
            val updated = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date())
            WeatherSnapshot(city, temp, minT, maxT, wind, code, updated)
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGet(urlStr: String): String? {
        val conn = try {
            (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "SpringboardLauncher/3.0")
            }
        } catch (_: Exception) {
            return null
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }
}

object ContactsRepository {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun loadContacts(context: Context, limit: Int = 300): List<ContactItem> {
        if (!hasPermission(context)) return emptyList()
        val result = mutableListOf<ContactItem>()
        val seen = mutableSetOf<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )
        val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC"
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idxName = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val idxNum = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val idxStar = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                while (cursor.moveToNext() && result.size < limit) {
                    val name = if (idxName >= 0) cursor.getString(idxName) ?: "" else ""
                    val num = if (idxNum >= 0) cursor.getString(idxNum) ?: "" else ""
                    val star = if (idxStar >= 0) cursor.getInt(idxStar) == 1 else false
                    if (name.isBlank() || num.isBlank()) continue
                    val key = "${name.lowercase(Locale.FRANCE)}_${num.replace(" ", "")}"
                    if (seen.add(key)) {
                        result.add(ContactItem(name, num, star))
                    }
                }
            }
        } catch (_: Exception) {}
        return result.sortedBy { it.name.lowercase(Locale.FRANCE) }
    }
}

object RssRepository {

    fun fetchFeeds(urls: List<String>, maxPerFeed: Int = 8): List<RssArticle> {
        val articles = mutableListOf<RssArticle>()
        for (feedUrl in urls) {
            try {
                articles.addAll(fetchSingleFeed(feedUrl, maxPerFeed))
            } catch (_: Exception) {}
        }
        return articles
    }

    private fun fetchSingleFeed(feedUrl: String, maxItems: Int): List<RssArticle> {
        val conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 6000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "SpringboardLauncher/3.0")
        }
        val list = mutableListOf<RssArticle>()
        val sourceHost = try {
            URL(feedUrl).host.removePrefix("www.")
        } catch (_: Exception) {
            "RSS"
        }

        try {
            conn.inputStream.use { stream ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(stream, null)

                var event = parser.eventType
                var insideItem = false
                var title = ""
                var link = ""
                var pubDate = ""

                while (event != XmlPullParser.END_DOCUMENT && list.size < maxItems) {
                    val tag = parser.name?.lowercase() ?: ""
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            if (tag == "item" || tag == "entry") {
                                insideItem = true
                                title = ""
                                link = ""
                                pubDate = ""
                            } else if (insideItem) {
                                when (tag) {
                                    "title" -> title = safeNextText(parser)
                                    "link" -> {
                                        val href = parser.getAttributeValue(null, "href")
                                        link = if (!href.isNullOrBlank()) href else safeNextText(parser)
                                    }
                                    "pubdate", "updated", "published" -> pubDate = safeNextText(parser)
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if ((tag == "item" || tag == "entry") && insideItem) {
                                if (title.isNotBlank() && link.isNotBlank()) {
                                    list.add(RssArticle(title.trim(), sourceHost, link.trim(), pubDate.take(16).trim()))
                                }
                                insideItem = false
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        } finally {
            conn.disconnect()
        }
        return list
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return try {
            if (parser.next() == XmlPullParser.TEXT) parser.text ?: "" else ""
        } catch (_: Exception) {
            ""
        }
    }
}
