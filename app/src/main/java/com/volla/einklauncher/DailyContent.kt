package com.volla.einklauncher

import java.util.Calendar
import kotlin.math.abs

object DailyContent {

    val ZODIAC_SIGNS = arrayOf(
        "♈ Bélier", "♉ Taureau", "♊ Gémeaux", "♋ Cancer",
        "♌ Lion", "♍ Vierge", "♎ Balance", "♏ Scorpion",
        "♐ Sagittaire", "♑ Capricorne", "♒ Verseau", "♓ Poissons"
    )

    val FRENCH_QUOTES = listOf(
        QuoteItem("Au milieu de l'hiver, j'apprenais enfin qu'il y avait en moi un été invincible.", "Albert Camus"),
        QuoteItem("On ne voit bien qu'avec le cœur. L'essentiel est invisible pour les yeux.", "Antoine de Saint-Exupéry"),
        QuoteItem("Ce que l'on conçoit bien s'énonce clairement, et les mots pour le dire arrivent aisément.", "Nicolas Boileau"),
        QuoteItem("Nul ne peut atteindre l'aube sans passer par le chemin de la nuit.", "Khalil Gibran"),
        QuoteItem("Vivre sans idéal, c'est naviguer sans boussole.", "Abbé Pierre"),
        QuoteItem("Impose ta chance, serre ton bonheur et va vers ton risque.", "René Char"),
        QuoteItem("Soyez le changement que vous voulez voir dans le monde.", "Mahatma Gandhi"),
        QuoteItem("Le véritable voyage de découverte ne consiste pas à chercher de nouveaux paysages, mais à avoir de nouveaux yeux.", "Marcel Proust"),
        QuoteItem("Ce qui dépend de nous, c'est notre jugement, notre élan, notre désir et notre calme.", "Épictète"),
        QuoteItem("Il faut toujours viser la lune, car même en cas d'échec, on atterrit dans les étoiles.", "Oscar Wilde"),
        QuoteItem("La simplicité est la sophistication suprême.", "Léonard de Vinci"),
        QuoteItem("La santé dépasse tellement tous les biens extérieurs qu'un mendiant bien portant est plus heureux qu'un roi malade.", "Arthur Schopenhauer")
    )

    private val GENERAL_LINES = arrayOf(
        "Une clarté nouvelle vous aide à trancher sans hésitation sur un sujet laissé en suspens.",
        "Votre calme fait toute la différence aujourd'hui : avancez pas à pas sans vous laisser presser.",
        "Osez simplifier : en allant droit à l'essentiel, vous gagnez un temps précieux aujourd'hui.",
        "Un contretemps mineur se transforme vite en occasion d'améliorer votre organisation.",
        "Une belle énergie de fond vous permet d'avancer avec méthode et sérénité.",
        "Votre intuition est particulièrement juste pour repérer ce qui compte vraiment."
    )

    private val WORK_LINES = arrayOf(
        "Priorisez une seule tâche clé à la fois : votre concentration est votre meilleur atout.",
        "Un détail observé sur le terrain vous donne une longueur d'avance appréciable.",
        "Restez méthodique face aux demandes urgentes : tout ne mérite pas la même priorité.",
        "Une idée pratique mérite d'être partagée ; votre franc-parler constructif sera bien reçu.",
        "Un pas concret vaut mieux que dix scénarios dans la tête."
    )

    private val LOVE_LINES = arrayOf(
        "Une belle dynamique d'échange facilite les accords et dissipe les petits malentendus.",
        "Écoutez entre les lignes : un proche apprécie particulièrement votre présence attentive.",
        "Prenez le temps d'un vrai moment hors écran avec ceux qui comptent pour vous.",
        "Une conversation anodine pourrait vous souffler une piste très utile pour la suite de la semaine."
    )

    private val ADVICE_LINES = arrayOf(
        "Protégez votre attention : dites non à une distraction inutile.",
        "Gardez votre énergie pour ce qui dépend réellement de vous.",
        "Accordez-vous une vraie pause respiratoire loin du bruit.",
        "Prenez quelques minutes de recul en milieu de journée pour garder l'esprit net et disponible."
    )

    private fun daySeed(offsetDays: Int = 0): Int {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    fun getTodayQuote(offsetDays: Int = 0): QuoteItem {
        val idx = abs(daySeed(offsetDays)) % FRENCH_QUOTES.size
        return FRENCH_QUOTES[idx]
    }

    fun getTodayHoroscope(zodiacIdx: Int): HoroscopeResult {
        val safeIdx = zodiacIdx.coerceIn(0, ZODIAC_SIGNS.lastIndex)
        val seed = abs(daySeed() * 31 + safeIdx * 17)
        return HoroscopeResult(
            signLabel = ZODIAC_SIGNS[safeIdx],
            summary = GENERAL_LINES[seed % GENERAL_LINES.size],
            work = WORK_LINES[(seed / 3 + safeIdx) % WORK_LINES.size],
            love = LOVE_LINES[(seed / 5 + safeIdx) % LOVE_LINES.size],
            advice = ADVICE_LINES[(seed / 7 + safeIdx) % ADVICE_LINES.size]
        )
    }
}
