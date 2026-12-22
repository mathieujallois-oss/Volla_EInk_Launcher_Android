package com.volla.einklauncher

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

    data class LeagueOption(val code: String, val label: String)

    val LEAGUES = listOf(
        LeagueOption("fra.1", "Ligue 1"),
        LeagueOption("uefa.champions", "LdC"),
        LeagueOption("uefa.europa", "Europa"),
        LeagueOption("eng.1", "Premier L."),
        LeagueOption("esp.1", "Liga"),
        LeagueOption("ita.1", "Serie A"),
        LeagueOption("all", "Tous")
    )

    fun fetchMatches(leagueCode: String): List<SportMatch> {
        val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/$leagueCode/scoreboard"
        val body = httpGet(url) ?: return emptyList()
        val matches = mutableListOf<SportMatch>()
        try {
            val root = JSONObject(body)
            val leaguesArr = root.optJSONArray("leagues")
            val defaultLeagueName = if (leaguesArr != null && leaguesArr.length() > 0) {
                leaguesArr.getJSONObject(0).optString("shortName", leaguesArr.getJSONObject(0).optString("name", "Football"))
            } else "Football"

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
                val id = ev.optString("id", "m_$i")
                val comps = ev.optJSONArray("competitions") ?: continue
                if (comps.length() == 0) continue
                val comp = comps.getJSONObject(0)
                val competitors = comp.optJSONArray("competitors") ?: continue
                if (competitors.length() < 2) continue

                var homeName = ""
                var awayName = ""
                var homeScore = "-"
                var awayScore = "-"
                for (c in 0 until competitors.length()) {
                    val item = competitors.getJSONObject(c)
                    val teamObj = item.optJSONObject("team")
                    val tName = teamObj?.optString("shortDisplayName")
                        ?.takeIf { it.isNotBlank() }
                        ?: teamObj?.optString("displayName", "Équipe") ?: "Équipe"
                    val score = item.optString("score", "0")
                    if (item.optString("homeAway") == "home") {
                        homeName = tName
                        homeScore = score
                    } else {
                        awayName = tName
                        awayScore = score
                    }
                }

                val statusObj = comp.optJSONObject("status") ?: ev.optJSONObject("status")
                val typeObj = statusObj?.optJSONObject("type")
                val state = typeObj?.optString("state", "pre") ?: "pre"
                val shortDetail = typeObj?.optString("shortDetail", "") ?: ""
                val displayClock = statusObj?.optString("displayClock", "") ?: ""

                val statusFr = when (state) {
                    "in" -> {
                        when {
                            shortDetail.equals("HT", true) -> "● MI-TEMPS"
                            displayClock.isNotBlank() -> "● EN DIRECT $displayClock"
                            else -> "● EN DIRECT"
                        }
                    }
                    "post" -> {
                        if (shortDetail.contains("PEN", true)) "TERMINÉ (TAB)"
                        else if (shortDetail.contains("AET", true)) "TERMINÉ (AP)"
                        else "TERMINÉ"
                    }
                    else -> {
                        val rawDate = ev.optString("date", "")
                        val parsedDate = try {
                            isoParser.parse(rawDate)
                        } catch (_: Exception) {
                            try { isoParserSec.parse(rawDate) } catch (_: Exception) { null }
                        }
                        if (parsedDate != null) localFmt.format(parsedDate) else shortDetail.ifBlank { "À venir" }
                    }
                }

                val evLeague = ev.optJSONObject("season")?.optString("slug", "")?.takeIf { it.isNotBlank() }
                val leagueLabel = comp.optJSONObject("league")?.optString("shortName")
                    ?.takeIf { it.isNotBlank() }
                    ?: defaultLeagueName.ifBlank { evLeague ?: "Football" }

                val linksArr = ev.optJSONArray("links")
                val matchLink = if (linksArr != null && linksArr.length() > 0) {
                    linksArr.getJSONObject(0).optString("href", "")
                } else ""

                matches.add(
                    SportMatch(
                        id = id,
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
        } catch (_: Exception) {}

        return matches.sortedBy {
            when (it.state) {
                "in" -> 0
                "pre" -> 1
                else -> 2
            }
        }
    }

    private fun httpGet(urlStr: String): String? {
        val conn = try {
            (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "SpringboardLauncher/4.2")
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
