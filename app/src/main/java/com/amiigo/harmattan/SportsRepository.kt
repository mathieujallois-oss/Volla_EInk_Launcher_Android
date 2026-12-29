package com.amiigo.harmattan

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class SportMatch(
    val id: String,
    val leagueName: String,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: String,
    val awayScore: String,
    val statusText: String,
    val state: String,
    val link: String
)

object SportsRepository {

    data class LeagueOption(
        val code: String,
        val label: String,
        val espnPath: String = ""
    )

    data class SportCategory(
        val id: String,
        val label: String,
        val glyph: String,
        val leagues: List<LeagueOption>,
        val rssUrls: List<String>
    )

    val CATEGORIES = listOf(
        SportCategory(
            id = "foot",
            label = "Football",
            glyph = "⚽",
            leagues = listOf(
                LeagueOption("fra.1", "Ligue 1", "soccer/fra.1"),
                LeagueOption("uefa.champions", "LdC", "soccer/uefa.champions"),
                LeagueOption("uefa.europa", "Europa", "soccer/uefa.europa"),
                LeagueOption("eng.1", "Premier L.", "soccer/eng.1"),
                LeagueOption("esp.1", "Liga", "soccer/esp.1"),
                LeagueOption("ita.1", "Serie A", "soccer/ita.1"),
                LeagueOption("ger.1", "Bundesliga", "soccer/ger.1"),
                LeagueOption("fra.2", "Ligue 2", "soccer/fra.2"),
                LeagueOption("all", "Tous", "soccer/all"),
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Football.xml",
                "https://rmcsport.bfmtv.com/rss/football/"
            )
        ),
        SportCategory(
            id = "rugby",
            label = "Rugby",
            glyph = "🏉",
            leagues = listOf(
                LeagueOption("rugby.all", "Scores", "rugby/all"),
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Rugby.xml",
                "https://www.rugbyrama.fr/rss.xml"
            )
        ),
        SportCategory(
            id = "f1",
            label = "Formule 1",
            glyph = "🏎",
            leagues = listOf(
                LeagueOption("racing.f1", "Grand Prix", "racing/f1"),
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Formule-1.xml",
                "https://fr.motorsport.com/rss/f1/news/"
            )
        ),
        SportCategory(
            id = "boxe",
            label = "Boxe",
            glyph = "🥊",
            leagues = listOf(
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Boxe.xml",
                "https://rmcsport.bfmtv.com/rss/boxe/"
            )
        ),
        SportCategory(
            id = "ufc",
            label = "UFC / MMA",
            glyph = "🥋",
            leagues = listOf(
                LeagueOption("mma.ufc", "UFC", "mma/ufc"),
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Mma.xml",
                "https://rmcsport.bfmtv.com/rss/sports-de-combat/mma/"
            )
        ),
        SportCategory(
            id = "cyclisme",
            label = "Cyclisme",
            glyph = "🚴",
            leagues = listOf(
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Cyclisme.xml",
                "https://rmcsport.bfmtv.com/rss/cyclisme/"
            )
        ),
        SportCategory(
            id = "basket",
            label = "Basket",
            glyph = "🏀",
            leagues = listOf(
                LeagueOption("basketball.nba", "NBA", "basketball/nba"),
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Basket.xml"
            )
        ),
        SportCategory(
            id = "tennis",
            label = "Tennis",
            glyph = "🎾",
            leagues = listOf(
                LeagueOption("tennis.atp", "ATP", "tennis/atp"),
                LeagueOption("tennis.wta", "WTA", "tennis/wta"),
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Tennis.xml"
            )
        ),
        SportCategory(
            id = "motogp",
            label = "MotoGP",
            glyph = "🏍",
            leagues = listOf(
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Moto.xml",
                "https://fr.motorsport.com/rss/motogp/news/"
            )
        ),
        SportCategory(
            id = "handball",
            label = "Handball",
            glyph = "🤾",
            leagues = listOf(
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Hand.xml",
                "https://rmcsport.bfmtv.com/rss/handball/"
            )
        ),
        SportCategory(
            id = "nfl",
            label = "Foot US",
            glyph = "🏈",
            leagues = listOf(
                LeagueOption("football.nfl", "NFL", "football/nfl"),
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Foot-us.xml"
            )
        ),
        SportCategory(
            id = "nhl",
            label = "Hockey",
            glyph = "🏒",
            leagues = listOf(
                LeagueOption("hockey.nhl", "NHL", "hockey/nhl"),
                LeagueOption("rss", "Actus", "")
            ),
            rssUrls = listOf(
                "https://www.lequipe.fr/rss/actu_rss_Hockey.xml"
            )
        )
    )

    val LEAGUES: List<LeagueOption> get() = CATEGORIES.first().leagues

    fun categoryOf(id: String): SportCategory =
        CATEGORIES.firstOrNull { it.id == id } ?: CATEGORIES.first()

    fun defaultLeagueFor(categoryId: String): String =
        categoryOf(categoryId).leagues.first().code

    fun fetchMatches(leagueCode: String): List<SportMatch> = fetchSport("foot", leagueCode)

    fun fetchSport(categoryId: String, leagueCode: String): List<SportMatch> {
        val cat = categoryOf(categoryId)
        val opt = cat.leagues.firstOrNull { it.code == leagueCode } ?: cat.leagues.first()
        if (opt.code == "rss" || opt.espnPath.isBlank()) {
            return fetchNewsFallback(cat)
        }
        val url = "https://site.api.espn.com/apis/site/v2/sports/${opt.espnPath}/scoreboard"
        val body = httpGet(url)
        val parsed = if (body != null) parseEspnScoreboard(body, cat.label) else emptyList()
        return if (parsed.isNotEmpty()) parsed else fetchNewsFallback(cat)
    }

    private fun fetchNewsFallback(cat: SportCategory): List<SportMatch> {
        if (cat.rssUrls.isEmpty()) return emptyList()
        val out = mutableListOf<SportMatch>()
        for (url in cat.rssUrls) {
            val xml = httpGet(url) ?: continue
            val itemRx = Regex("<(item|entry)(\\s[^>]*)?>(.*?)</\\1>",
                RegexOption.DOT_MATCHES_ALL)
            for (m in itemRx.findAll(xml)) {
                if (out.size >= 12) break
                val block = m.groupValues[3]
                val title = Regex(
                    "<title[^>]*>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</title>",
                    RegexOption.DOT_MATCHES_ALL).find(block)
                    ?.groupValues?.get(1)
                    ?.let { decodeXml(it.replace(Regex("<[^>]+>"), "")) }
                    .orEmpty()
                var link = Regex("<link[^>]*>(.*?)</link>",
                    RegexOption.DOT_MATCHES_ALL).find(block)
                    ?.groupValues?.get(1)?.let { decodeXml(it) }.orEmpty()
                if (!link.startsWith("http")) {
                    link = Regex("<link[^>]*href=\"([^\"]+)\"")
                        .find(block)?.groupValues?.get(1)
                        ?.let { decodeXml(it) }.orEmpty()
                }
                if (title.isNotBlank() && out.none { it.homeTeam == title }) {
                    out.add(SportMatch(
                        id = "news_${cat.id}_${out.size}",
                        leagueName = cat.label, homeTeam = title,
                        awayTeam = "", homeScore = "", awayScore = "",
                        statusText = "ACTU", state = "news", link = link))
                }
            }
            if (out.size >= 12) break
        }
        return out
    }

    private fun decodeXml(s: String): String {
        var out = s
        out = Regex("&#x([0-9A-Fa-f]+);").replace(out) {
            it.groupValues[1].toIntOrNull(16)?.toChar()?.toString()
                ?: it.value }
        out = Regex("&#(\\d+);").replace(out) {
            it.groupValues[1].toIntOrNull()?.toChar()?.toString()
                ?: it.value }
        return out.replace("&amp;", "&").replace("&quot;", "\"")
            .replace("&apos;", "'").replace("&lt;", "<")
            .replace("&gt;", ">").replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ").trim()
    }

    private fun parseEspnScoreboard(body: String, fallbackLabel: String): List<SportMatch> {
        val matches = mutableListOf<SportMatch>()
        try {
            val root = JSONObject(body)
            val leaguesArr = root.optJSONArray("leagues")
            val defaultLeagueName = if (leaguesArr != null && leaguesArr.length() > 0) {
                leaguesArr.getJSONObject(0).optString(
                    "shortName",
                    leaguesArr.getJSONObject(0).optString("name", fallbackLabel)
                )
            } else fallbackLabel

            val events = root.optJSONArray("events") ?: return emptyList()
            val isoParser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val isoParserSec = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val localFmt = SimpleDateFormat("dd/MM · HH:mm", Locale.FRANCE)

            for (i in 0 until events.length()) {
                val ev = events.optJSONObject(i) ?: continue
                val evId = ev.optString("id", "m_$i")
                val evName = ev.optString("shortName").takeIf { it.isNotBlank() }
                    ?: ev.optString("name", fallbackLabel)
                val evLeague = ev.optJSONObject("season")?.optString("slug", "")?.takeIf { it.isNotBlank() }
                val rawDate = ev.optString("date", "")
                val evLink = extractFirstLink(ev.optJSONArray("links"))

                val compsList = mutableListOf<JSONObject>()
                ev.optJSONArray("competitions")?.let { arr ->
                    for (k in 0 until arr.length()) arr.optJSONObject(k)?.let(compsList::add)
                }
                if (compsList.isEmpty()) {
                    ev.optJSONArray("groupings")?.let { groups ->
                        for (g in 0 until groups.length()) {
                            val grp = groups.optJSONObject(g) ?: continue
                            grp.optJSONArray("competitions")?.let { arr ->
                                for (k in 0 until arr.length()) arr.optJSONObject(k)?.let(compsList::add)
                            }
                        }
                    }
                }

                if (compsList.isEmpty()) {
                    matches.add(
                        SportMatch(
                            id = evId,
                            leagueName = defaultLeagueName.ifBlank { fallbackLabel },
                            homeTeam = evName,
                            awayTeam = "",
                            homeScore = "",
                            awayScore = "",
                            statusText = formatPreDate(rawDate, "", isoParser, isoParserSec, localFmt),
                            state = "news",
                            link = evLink
                        )
                    )
                    continue
                }

                for ((ci, comp) in compsList.withIndex()) {
                    val compId = comp.optString("id", "${evId}_$ci")
                    val statusObj = comp.optJSONObject("status") ?: ev.optJSONObject("status")
                    val typeObj = statusObj?.optJSONObject("type")
                    val state = typeObj?.optString("state", "pre") ?: "pre"
                    val shortDetail = typeObj?.optString("shortDetail", "") ?: ""
                    val displayClock = statusObj?.optString("displayClock", "") ?: ""
                    val statusFr = when (state) {
                        "in" -> when {
                            shortDetail.equals("HT", true) -> "● MI-TEMPS"
                            displayClock.isNotBlank() -> "● EN DIRECT $displayClock"
                            else -> "● EN DIRECT"
                        }
                        "post" -> when {
                            shortDetail.contains("PEN", true) -> "TERMINÉ (TAB)"
                            shortDetail.contains("AET", true) -> "TERMINÉ (AP)"
                            shortDetail.contains("OT", true) -> "TERMINÉ (PR)"
                            else -> "TERMINÉ"
                        }
                        else -> formatPreDate(
                            comp.optString("date").ifBlank { rawDate },
                            shortDetail,
                            isoParser,
                            isoParserSec,
                            localFmt
                        )
                    }

                    val leagueLabel = comp.optJSONObject("league")?.optString("shortName")
                        ?.takeIf { it.isNotBlank() }
                        ?: defaultLeagueName.ifBlank { evLeague ?: fallbackLabel }

                    val matchLink = extractFirstLink(comp.optJSONArray("links")).ifBlank { evLink }
                    val competitors = comp.optJSONArray("competitors")

                    if (competitors == null || competitors.length() < 2) {
                        val leader = competitors?.optJSONObject(0)?.let(::competitorName)
                        val title = if (!leader.isNullOrBlank()) "$evName · $leader" else evName
                        matches.add(
                            SportMatch(
                                id = compId,
                                leagueName = leagueLabel,
                                homeTeam = title,
                                awayTeam = "",
                                homeScore = "",
                                awayScore = "",
                                statusText = statusFr,
                                state = "news",
                                link = matchLink
                            )
                        )
                        continue
                    }

                    // Racing / multi-entrant leaderboards (e.g. Formula 1)
                    if (competitors.length() > 2) {
                        val topNames = mutableListOf<String>()
                        for (c in 0 until minOf(3, competitors.length())) {
                            competitors.optJSONObject(c)?.let { topNames.add("${c + 1}. ${competitorName(it)}") }
                        }
                        val title = if (topNames.isNotEmpty() && state != "pre") {
                            "$evName — ${topNames.joinToString(" · ")}"
                        } else evName
                        matches.add(
                            SportMatch(
                                id = compId,
                                leagueName = leagueLabel,
                                homeTeam = title,
                                awayTeam = "",
                                homeScore = "",
                                awayScore = "",
                                statusText = statusFr,
                                state = "news",
                                link = matchLink
                            )
                        )
                        continue
                    }

                    var homeName = ""
                    var awayName = ""
                    var homeScore = "-"
                    var awayScore = "-"
                    for (c in 0 until 2) {
                        val item = competitors.optJSONObject(c) ?: continue
                        val name = competitorName(item)
                        val score = item.optString("score", "").ifBlank { "-" }
                        val side = item.optString("homeAway", "")
                        if (side == "home" || (side.isBlank() && c == 0)) {
                            homeName = name
                            homeScore = score
                        } else {
                            awayName = name
                            awayScore = score
                        }
                    }
                    if (homeName.isBlank()) homeName = competitorName(competitors.getJSONObject(0))
                    if (awayName.isBlank()) awayName = competitorName(competitors.getJSONObject(1))

                    matches.add(
                        SportMatch(
                            id = compId,
                            leagueName = leagueLabel,
                            homeTeam = homeName,
                            awayTeam = awayName,
                            homeScore = if (state == "pre") "-" else homeScore,
                            awayScore = if (state == "pre") "-" else awayScore,
                            statusText = statusFr,
                            state = state,
                            link = matchLink
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        return matches.sortedBy {
            when (it.state) {
                "in" -> 0
                "pre" -> 1
                "post" -> 2
                else -> 3
            }
        }
    }

    private fun competitorName(item: JSONObject): String {
        item.optJSONObject("team")?.let { t ->
            t.optString("shortDisplayName").takeIf { it.isNotBlank() }?.let { return it }
            t.optString("displayName").takeIf { it.isNotBlank() }?.let { return it }
            t.optString("name").takeIf { it.isNotBlank() }?.let { return it }
        }
        item.optJSONObject("athlete")?.let { a ->
            a.optString("shortName").takeIf { it.isNotBlank() }?.let { return it }
            a.optString("displayName").takeIf { it.isNotBlank() }?.let { return it }
            a.optString("fullName").takeIf { it.isNotBlank() }?.let { return it }
        }
        return item.optString("displayName").takeIf { it.isNotBlank() } ?: "Concurrent"
    }

    private fun extractFirstLink(arr: JSONArray?): String {
        if (arr == null || arr.length() == 0) return ""
        return arr.optJSONObject(0)?.optString("href", "") ?: ""
    }

    private fun formatPreDate(
        rawDate: String,
        shortDetail: String,
        isoParser: SimpleDateFormat,
        isoParserSec: SimpleDateFormat,
        localFmt: SimpleDateFormat
    ): String {
        if (rawDate.isNotBlank()) {
            val parsedDate = try {
                isoParser.parse(rawDate)
            } catch (_: Exception) {
                try { isoParserSec.parse(rawDate) } catch (_: Exception) { null }
            }
            if (parsedDate != null) return localFmt.format(parsedDate)
        }
        return shortDetail.ifBlank { "À venir" }
    }

    private fun httpGet(urlStr: String): String? {
        val conn = try {
            (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) MeegoUpdate")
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
