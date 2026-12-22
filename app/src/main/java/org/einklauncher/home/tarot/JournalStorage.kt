package org.einklauncher.home.tarot

import org.einklauncher.home.R

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object JournalStorage {
    private const val PREFS_NAME = "arcana_marseille_prefs"
    private const val KEY_JOURNAL = "saved_readings_v1"
    private const val KEY_FULL_DECK = "opt_full_deck"
    private const val KEY_REVERSED = "opt_reversed"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isFullDeck(context: Context): Boolean = prefs(context).getBoolean(KEY_FULL_DECK, false)
    fun setFullDeck(context: Context, full: Boolean) {
        prefs(context).edit().putBoolean(KEY_FULL_DECK, full).apply()
    }

    fun allowReversed(context: Context): Boolean = prefs(context).getBoolean(KEY_REVERSED, true)
    fun setAllowReversed(context: Context, allow: Boolean) {
        prefs(context).edit().putBoolean(KEY_REVERSED, allow).apply()
    }

    fun loadReadings(context: Context): MutableList<SavedReading> {
        val raw = prefs(context).getString(KEY_JOURNAL, null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<SavedReading>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    SavedReading(
                        id = o.optString("id", "r_$i"),
                        dateStr = o.optString("date", ""),
                        spreadName = o.optString("spread", ""),
                        question = o.optString("question", ""),
                        cardsSummary = o.optString("cards", ""),
                        fullText = o.optString("fullText", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveReadings(context: Context, readings: List<SavedReading>) {
        val arr = JSONArray()
        for (r in readings) {
            val o = JSONObject()
            o.put("id", r.id)
            o.put("date", r.dateStr)
            o.put("spread", r.spreadName)
            o.put("question", r.question)
            o.put("cards", r.cardsSummary)
            o.put("fullText", r.fullText)
            arr.put(o)
        }
        prefs(context).edit().putString(KEY_JOURNAL, arr.toString()).apply()
    }
}
