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
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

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
        return result.sortedBy { it.label.lowercase() }
    }

    fun launchApp(context: Context, app: AppItem): Boolean {
        return try {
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

    fun getFrequentApps(context: Context, allApps: List<AppItem>, limit: Int = 12): List<AppItem> {
        if (!hasUsageStatsPermission(context)) return allApps.take(limit)
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return allApps.take(limit)
        val end = System.currentTimeMillis()
        val start = end - 1000L * 60L * 60L * 24L * 7L
        val stats = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_WEEKLY, start, end)
        } catch (_: Exception) {
            emptyList()
        }
        if (stats.isNullOrEmpty()) return allApps.take(limit)

        val scores = mutableMapOf<String, Long>()
        for (st in stats) {
            if (st.packageName == context.packageName) continue
            scores[st.packageName] = (scores[st.packageName] ?: 0L) + st.totalTimeInForeground + (st.lastTimeUsed / 1_000_000L)
        }
        return allApps.sortedByDescending { scores[it.packageName] ?: 0L }.take(limit)
    }
}

object ContactsRepository {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun loadContacts(context: Context, limit: Int = 120): List<ContactItem> {
        if (!hasPermission(context)) return emptyList()
        val result = mutableListOf<ContactItem>()
        val seen = mutableSetOf<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )
        val sortOrder = "${ContactsContract.CommonDataKinds.Phone.STARRED} DESC, ${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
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
                    val key = "${name.lowercase()}_${num.replace(" ", "")}"
                    if (seen.add(key)) {
                        result.add(ContactItem(name, num, star))
                    }
                }
            }
        } catch (_: Exception) {}
        return result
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
            setRequestProperty("User-Agent", "SpringboardLauncher/1.0")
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
