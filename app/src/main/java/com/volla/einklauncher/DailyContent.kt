package com.volla.einklauncher

import java.util.Calendar
import java.util.Locale

data class QuoteItem(val text: String, val author: String)

data class HoroscopeResult(
    val signLabel: String,
    val summary: String,
    val love: String,
    val work: String,
    val advice: String
)

object DailyContent {

    val ZODIAC_SIGNS = arrayOf(
        "♈ Bélier",
        "♉ Taureau",
        "♊ Gémeaux",
        "♋ Cancer",
        "♌ Lion",
        "♍ Vierge",
        "♎ Balance",
        "♏ Scorpion",
        "♐ Sagittaire",
        "♑ Capricorne",
        "♒ Verseau",
        "♓ Poissons"
    )

    private val GENERAL_LINES = arrayOf(
        "Une clarté nouvelle vous aide à trancher sans hésitation sur un sujet laissé en suspens.",
        "Votre calme fait toute la différence aujourd'hui : avancez pas à pas sans vous laisser presser.",
        "Une conversation anodine pourrait vous souffler une piste très utile pour la suite de la semaine.",
        "L'énergie du jour favorise les gestes concrets et les décisions simples plutôt que les longs détours.",
        "Votre intuition capte juste : fiez-vous à votre premier ressenti avant d'accumuler trop d'avis.",
        "Journée idéale pour remettre de l'ordre dans vos priorités et alléger ce qui vous encombre.",
        "Un contretemps mineur se transforme vite en occasion d'améliorer votre organisation.",
        "Votre endurance paie : un effort régulier entamé récemment commence à porter ses fruits.",
        "Prenez quelques minutes de recul en milieu de journée pour garder l'esprit net et disponible.",
        "Une belle dynamique d'échange facilite les accords et dissipe les petits malentendus.",
        "Osez simplifier : en allant droit à l'essentiel, vous gagnez un temps précieux aujourd'hui.",
        "Votre sens pratique inspire confiance autour de vous ; restez fidèle à votre rythme."
    )

    private val LOVE_LINES = arrayOf(
        "La sincérité douce renforce vos liens ; un geste simple compte plus qu'un long discours.",
        "Écoutez entre les lignes : un proche apprécie particulièrement votre présence attentive.",
        "Belle complicité dans les échanges du jour, propice aux projets partagés et à la détente.",
        "Évitez de sur-interpréter un silence ; une question directe apaise immédiatement l'atmosphère.",
        "Chaleur et loyauté dominent vos relations, avec une belle place pour l'humour et la légèreté.",
        "Prenez le temps d'un vrai moment hors écran avec ceux qui comptent pour vous."
    )

    private val WORK_LINES = arrayOf(
        "Votre rigueur vous permet de boucler efficacement un dossier exigeant avant la fin de journée.",
        "Priorisez une seule tâche clé à la fois : votre concentration est votre meilleur atout.",
        "Une idée pratique mérite d'être partagée ; votre franc-parler constructif sera bien reçu.",
        "Bonne journée pour anticiper un imprévu technique ou ajuster une organisation d'équipe.",
        "Restez méthodique face aux demandes urgentes : tout ne mérite pas la même priorité.",
        "Un détail observé sur le terrain vous donne une longueur d'avance appréciable."
    )

    private val ADVICE_LINES = arrayOf(
        "Accordez-vous une vraie pause respiratoire loin du bruit.",
        "Faites simple, net et terminé plutôt que parfait et remis à demain.",
        "Gardez votre énergie pour ce qui dépend réellement de vous.",
        "Un pas concret vaut mieux que dix scénarios dans la tête.",
        "Protégez votre attention : dites non à une distraction inutile."
    )

    val FRENCH_QUOTES: List<QuoteItem> = listOf(
        QuoteItem("La simplicité est la sophistication suprême.", "Léonard de Vinci"),
        QuoteItem("Au milieu de l'hiver, j'apprenais enfin qu'il y avait en moi un été invincible.", "Albert Camus"),
        QuoteItem("On ne voit bien qu'avec le cœur. L'essentiel est invisible pour les yeux.", "Antoine de Saint-Exupéry"),
        QuoteItem("La liberté commence où l'ignorance finit.", "Victor Hugo"),
        QuoteItem("Il faut cultiver notre jardin.", "Voltaire"),
        QuoteItem("Impose ta chance, serre ton bonheur et va vers ton risque.", "René Char"),
        QuoteItem("Ce qui compte, ce n'est pas ce qu'on a fait de nous, mais ce que nous faisons de ce qu'on a fait de nous.", "Jean-Paul Sartre"),
        QuoteItem("Le courage, c'est de chercher la vérité et de la dire.", "Jean Jaurès"),
        QuoteItem("La mesure de l'amour, c'est d'aimer sans mesure.", "Saint Augustin"),
        QuoteItem("Vivre sans idéal, c'est naviguer sans boussole.", "Victor Hugo"),
        QuoteItem("Rien n'est plus proche du vrai que le faux.", "Albert Einstein"),
        QuoteItem("Il n'y a point de vent favorable pour celui qui ne sait où il va.", "Sénèque"),
        QuoteItem("Le silence éternel de ces espaces infinis m'effraie.", "Blaise Pascal"),
        QuoteItem("Le bonheur n'est pas chose aisée : il est très difficile de le trouver en nous, il est impossible de le trouver ailleurs.", "Nicolas Chamfort"),
        QuoteItem("La patience est amère, mais son fruit est doux.", "Jean-Jacques Rousseau"),
        QuoteItem("Il faut toujours viser la lune, car même en cas d'échec, on atterrit dans les étoiles.", "Oscar Wilde"),
        QuoteItem("Ce que l'on conçoit bien s'énonce clairement, et les mots pour le dire arrivent aisément.", "Nicolas Boileau"),
        QuoteItem("Fais de ta vie un rêve, et d'un rêve, une réalité.", "Antoine de Saint-Exupéry"),
        QuoteItem("Le véritable voyage de découverte ne consiste pas à chercher de nouveaux paysages, mais à avoir de nouveaux yeux.", "Marcel Proust"),
        QuoteItem("La vie fleurit par le travail.", "Arthur Rimbaud"),
        QuoteItem("Il y a plus de courage que de talent dans la plupart des réussites.", "Félix Leclerc"),
        QuoteItem("Le doute est le commencement de la sagesse.", "Aristote"),
        QuoteItem("L'expérience est le nom que chacun donne à ses erreurs.", "Oscar Wilde"),
        QuoteItem("Le hasard ne favorise que les esprits préparés.", "Louis Pasteur"),
        QuoteItem("Nul ne peut atteindre l'aube sans passer par le chemin de la nuit.", "Khalil Gibran"),
        QuoteItem("La perfection est atteinte, non pas lorsqu'il n'y a plus rien à ajouter, mais lorsqu'il n'y a plus rien à retirer.", "Antoine de Saint-Exupéry"),
        QuoteItem("Le savoir est la seule matière qui s'accroît quand on la partage.", "Socrate"),
        QuoteItem("Rien de grand ne s'est accompli dans le monde sans passion.", "Georg Wilhelm Friedrich Hegel"),
        QuoteItem("Aimer, ce n'est pas se regarder l'un l'autre, c'est regarder ensemble dans la même direction.", "Antoine de Saint-Exupéry"),
        QuoteItem("Il ne faut pas attendre d'être parfait pour commencer quelque chose de bien.", "Abbé Pierre"),
        QuoteItem("La force ne vient pas des capacités physiques, elle vient d'une volonté indomptable.", "Mahatma Gandhi"),
        QuoteItem("Chaque jour est une petite vie : chaque réveil une petite naissance.", "Arthur Schopenhauer"),
        QuoteItem("Ce n'est pas parce que les choses sont difficiles que nous n'osons pas, c'est parce que nous n'osons pas qu'elles sont difficiles.", "Sénèque"),
        QuoteItem("L'essentiel dans la vie n'est pas de posséder beaucoup, mais d'avoir besoin de peu.", "Épictète"),
        QuoteItem("Qui veut faire quelque chose trouve un moyen ; qui ne veut rien faire trouve une excuse.", "Proverbe"),
        QuoteItem("La persévérance vient à bout de tout.", "Jean de La Fontaine")
    )

    private fun daySeed(): Int {
        val cal = Calendar.getInstance(Locale.FRANCE)
        return cal.get(Calendar.YEAR) * 366 + cal.get(Calendar.DAY_OF_YEAR)
    }

    fun getTodayHoroscope(signIndex: Int): HoroscopeResult {
        val idx = signIndex.coerceIn(0, ZODIAC_SIGNS.lastIndex)
        val seed = daySeed() + idx * 17
        return HoroscopeResult(
            signLabel = ZODIAC_SIGNS[idx],
            summary = GENERAL_LINES[Math.floorMod(seed, GENERAL_LINES.size)],
            love = LOVE_LINES[Math.floorMod(seed * 3 + 5, LOVE_LINES.size)],
            work = WORK_LINES[Math.floorMod(seed * 5 + 11, WORK_LINES.size)],
            advice = ADVICE_LINES[Math.floorMod(seed * 7 + 3, ADVICE_LINES.size)]
        )
    }

    fun getTodayQuote(offset: Int = 0): QuoteItem {
        val idx = Math.floorMod(daySeed() + offset, FRENCH_QUOTES.size)
        return FRENCH_QUOTES[idx]
    }
}
