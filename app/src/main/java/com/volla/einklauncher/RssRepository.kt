package com.volla.einklauncher

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

object RssRepository {

    fun fetchFeeds(urls: List<String>, maxPerFeed: Int = 12): List<RssArticle> {
        val all = mutableListOf<RssArticle>()
        for (url in urls) {
            all.addAll(fetchSingleFeed(url, maxPerFeed))
        }
        return all
    }

    private fun fetchSingleFeed(feedUrl: String, maxItems: Int): List<RssArticle> {
        val out = mutableListOf<RssArticle>()
        var conn: HttpURLConnection? = null
        try {
            val u = URL(feedUrl)
            val fallbackSource = u.host.removePrefix("www.")
            conn = (u.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "VollaEInkLauncher/4.0")
            }
            if (conn.responseCode !in 200..299) return out
            conn.inputStream.use { stream ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(stream, null)

                var feedTitle = fallbackSource
                var inItem = false
                var title = ""
                var link = ""
                var pubDate = ""

                var ev = parser.eventType
                while (ev != XmlPullParser.END_DOCUMENT && out.size < maxItems) {
                    when (ev) {
                        XmlPullParser.START_TAG -> {
                            val tag = parser.name?.lowercase() ?: ""
                            if (tag == "item" || tag == "entry") {
                                inItem = true
                                title = ""; link = ""; pubDate = ""
                            } else if (inItem) {
                                when (tag) {
                                    "title" -> title = safeNextText(parser)
                                    "link" -> {
                                        val href = parser.getAttributeValue(null, "href")
                                        link = if (!href.isNullOrBlank()) href else safeNextText(parser)
                                    }
                                    "pubdate", "published", "updated" -> pubDate = safeNextText(parser)
                                }
                            } else if (tag == "title" && feedTitle == fallbackSource) {
                                val t = safeNextText(parser)
                                if (t.isNotBlank()) feedTitle = t
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            val tag = parser.name?.lowercase() ?: ""
                            if ((tag == "item" || tag == "entry") && inItem) {
                                if (title.isNotBlank() && link.isNotBlank()) {
                                    out.add(RssArticle(title.trim(), feedTitle.trim(), pubDate.take(22).trim(), link.trim()))
                                }
                                inItem = false
                            }
                        }
                    }
                    ev = parser.next()
                }
            }
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }
        return out
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return try {
            parser.nextText()?.trim() ?: ""
        } catch (_: Exception) {
            ""
        }
    }
}
