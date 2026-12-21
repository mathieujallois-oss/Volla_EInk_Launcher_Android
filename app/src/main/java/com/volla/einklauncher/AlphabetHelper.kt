package com.volla.einklauncher

import java.text.Normalizer
import java.util.Locale

object AlphabetHelper {
    val ALL_LETTERS: List<String> = listOf(
        "#", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L",
        "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z"
    )

    private val DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun bucketLetter(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "#"
        val normalized = Normalizer.normalize(trimmed, Normalizer.Form.NFD).replace(DIACRITICS, "")
        val first = normalized.firstOrNull()?.uppercaseChar() ?: return "#"
        return if (first in 'A'..'Z') first.toString() else "#"
    }

    fun normalizeForSearch(raw: String): String {
        return Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase(Locale.ROOT)
    }
}
