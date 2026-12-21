package com.volla.einklauncher

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object WeatherRepository {

    private fun httpGet(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "VollaEInkLauncher/4.0")
            }
            if (conn.responseCode in 200..299) {
                BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun geocodeCity(cityName: String): Triple<String, Double, Double>? {
        val encoded = URLEncoder.encode(cityName.trim(), "UTF-8")
        val body = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=fr&format=json")
            ?: return null
        return try {
            val root = JSONObject(body)
            val arr = root.optJSONArray("results") ?: return null
            if (arr.length() == 0) return null
            val first = arr.getJSONObject(0)
            val name = first.optString("name", cityName.trim())
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            Triple(name, lat, lon)
        } catch (_: Exception) {
            null
        }
    }

    fun fetchWeather(city: String, lat: Double, lon: Double): WeatherSnapshot? {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,wind_speed_10m" +
            "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
        val body = httpGet(url) ?: return null
        return try {
            val root = JSONObject(body)
            val cur = root.getJSONObject("current")
            val daily = root.getJSONObject("daily")
            val temp = cur.optDouble("temperature_2m", 0.0).roundToInt()
            val code = cur.optInt("weather_code", 0)
            val wind = cur.optDouble("wind_speed_10m", 0.0).roundToInt()
            val maxArr = daily.optJSONArray("temperature_2m_max")
            val minArr = daily.optJSONArray("temperature_2m_min")
            val maxC = if (maxArr != null && maxArr.length() > 0) maxArr.optDouble(0, temp.toDouble()).roundToInt() else temp
            val minC = if (minArr != null && minArr.length() > 0) minArr.optDouble(0, temp.toDouble()).roundToInt() else temp
            val updatedAt = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date())
            WeatherSnapshot(city, temp, minC, maxC, wind, code, updatedAt)
        } catch (_: Exception) {
            null
        }
    }

    fun weatherGlyph(code: Int): String = when (code) {
        0 -> "☀"
        1, 2 -> "⛅"
        3 -> "☁"
        45, 48 -> "🌫"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "🌧"
        71, 73, 75, 77, 85, 86 -> "❄"
        95, 96, 99 -> "⛈"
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
        else -> "Temps variable"
    }
}
