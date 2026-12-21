package com.volla.einklauncher

import android.content.ComponentName
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.UserHandle

data class AppItem(
    val label: String,
    val packageName: String,
    val componentName: ComponentName,
    val userHandle: UserHandle,
    val userSerial: Long,
    val isWorkProfile: Boolean,
    val icon: Drawable
) {
    fun uniqueKey(): String = "$packageName|${componentName.className}|$userSerial"
}

data class ContactItem(
    val name: String,
    val phone: String,
    val starred: Boolean
)

data class NoteItem(
    val id: String,
    var text: String,
    var pinned: Boolean,
    val createdAt: String
)

data class RssArticle(
    val title: String,
    val source: String,
    val link: String,
    val pubDate: String
)

data class WeatherSnapshot(
    val city: String,
    val tempC: Int,
    val minC: Int,
    val maxC: Int,
    val windKmh: Int,
    val weatherCode: Int,
    val updatedAt: String
)

data class EpubBookMeta(
    val id: String,
    val fileName: String,
    val title: String,
    val author: String,
    val chapterCount: Int,
    var lastChapter: Int = 0,
    var lastParagraph: Int = 0
)

data class EpubChapter(
    val title: String,
    val paragraphs: List<String>
)

data class ParsedEpub(
    val title: String,
    val author: String,
    val chapters: List<EpubChapter>
)

data class SpringboardAction(
    val glyph: String,
    val title: String,
    val subtitle: String,
    val icon: Drawable? = null,
    val onExecute: () -> Unit
)

data class Palette(
    val einkMode: Int, // 0=OFF, 1=WHITE, 2=BLACK
    val isEInkMax: Boolean,
    val isDark: Boolean,
    val bg: Int,
    val surface: Int,
    val border: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val accent: Int,
    val accentText: Int,
    val scrim: Int,
    val strokeWidthPx: Int,
    val typeface: Typeface,
    val typefaceBold: Typeface,
    val fontScale: Float
)
