package com.volla.einklauncher

import android.content.ComponentName
import android.graphics.drawable.Drawable
import android.os.UserHandle

data class AppItem(
    val label: String,
    val packageName: String,
    val componentName: ComponentName,
    val userHandle: UserHandle,
    val userSerial: Long,
    val isWorkProfile: Boolean,
    val icon: Drawable?
) {
    fun uniqueKey(): String = "$packageName/${componentName.className}#$userSerial"
}

sealed class AppListRow {
    data class LetterHeader(val letter: String) : AppListRow()
    data class AppEntry(val app: AppItem) : AppListRow()
}

sealed class CollectionListRow {
    data class LetterHeader(val letter: String) : CollectionListRow()
    data class Item(
        val title: String,
        val subtitle: String? = null,
        val action1Label: String? = null,
        val onAction1: (() -> Unit)? = null,
        val action2Label: String? = null,
        val onAction2: (() -> Unit)? = null,
        val onRowClick: (() -> Unit)? = null
    ) : CollectionListRow()
}

data class ContactItem(
    val name: String,
    val phone: String,
    val starred: Boolean = false
)

data class NoteItem(
    val id: String,
    var text: String,
    val createdAt: String,
    var pinned: Boolean = false
)

data class RssArticle(
    val title: String,
    val source: String,
    val pubDate: String,
    val link: String
)

data class SpringboardAction(
    val title: String,
    val subtitle: String? = null,
    val icon: Drawable? = null,
    val glyph: String? = null,
    val onExecute: () -> Unit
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

data class QuoteItem(
    val text: String,
    val author: String
)

data class HoroscopeResult(
    val signLabel: String,
    val summary: String,
    val work: String,
    val love: String,
    val advice: String
)

data class IconPackInfo(
    val packageName: String,
    val label: String
)
