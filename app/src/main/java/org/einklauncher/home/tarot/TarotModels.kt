package org.einklauncher.home.tarot

import org.einklauncher.home.R

enum class ArcanaSuit(val labelFr: String) {
    MAJOR("Arcanes Majeurs"),
    BATONS("Bâtons"),
    COUPES("Coupes"),
    EPEES("Épées"),
    DENIERS("Deniers")
}

data class TarotCard(
    val id: Int,
    val number: Int,
    val roman: String,
    val name: String,
    val suit: ArcanaSuit,
    val keywordsUpright: String,
    val keywordsReversed: String,
    val meaningUpright: String,
    val meaningReversed: String,
    val loveAdvice: String,
    val workAdvice: String,
    val spiritualAdvice: String
) {
    val isMajor: Boolean get() = suit == ArcanaSuit.MAJOR
}

data class SpreadPosition(
    val index: Int,
    val title: String,
    val prompt: String
)

enum class SpreadLayoutType {
    SINGLE,
    LINE_THREE,
    MARSEILLE_CROSS,
    TWO_PATHS,
    RELATIONAL,
    HORSESHOE_SEVEN,
    YEAR_TWELVE
}

data class TarotSpread(
    val id: String,
    val name: String,
    val subtitle: String,
    val layoutType: SpreadLayoutType,
    val positions: List<SpreadPosition>
)

data class DrawnCard(
    val card: TarotCard,
    val reversed: Boolean,
    var revealed: Boolean = false
)

data class SavedReading(
    val id: String,
    val dateStr: String,
    val spreadName: String,
    val question: String,
    val cardsSummary: String,
    val fullText: String
)
