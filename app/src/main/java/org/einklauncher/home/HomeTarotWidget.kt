package org.einklauncher.home

import android.content.Context
import android.util.TypedValue
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import org.einklauncher.home.tarot.ArcanaSuit
import org.einklauncher.home.tarot.TarotCard
import org.einklauncher.home.tarot.TarotCardView

/**
 * Compact home-screen tarot using the custom Arcana / Junji Itō vector card model
 * (TarotCardView) with strictly equal-size 1-card and 3-card drawing zones.
 */
class HomeTarotWidget @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private data class Arcana(val index: Int, val roman: String, val name: String, val meaning: String) {
        fun toTarotCard(): TarotCard = TarotCard(
            id = index,
            number = index,
            roman = roman,
            name = name,
            suit = ArcanaSuit.MAJOR,
            keywordsUpright = "",
            keywordsReversed = "",
            meaningUpright = meaning,
            meaningReversed = meaning,
            loveAdvice = "",
            workAdvice = "",
            spiritualAdvice = ""
        )
    }

    private val deck = listOf(
        Arcana(0, "0", "Le Mat", "Un nouveau départ se présente. Ose sortir du cadre, mais garde un minimum de cap."),
        Arcana(1, "I", "Le Bateleur", "Tu as déjà les ressources nécessaires. Passe de l’idée au premier geste concret."),
        Arcana(2, "II", "La Papesse", "Prends le temps de comprendre ce qui se joue en coulisses. Ton intuition mérite d’être écoutée."),
        Arcana(3, "III", "L’Impératrice", "Une idée peut prendre de l’ampleur. Exprime-la clairement et donne-lui un terrain pour grandir."),
        Arcana(4, "IV", "L’Empereur", "Reprends la structure en main. Des règles simples et des limites nettes vont te faire gagner du temps."),
        Arcana(5, "V", "Le Pape", "Un échange avec une personne fiable peut débloquer la situation. Demande conseil sans céder ton jugement."),
        Arcana(6, "VI", "L’Amoureux", "Un choix demande de l’alignement. Décide selon tes valeurs, pas uniquement pour faire plaisir."),
        Arcana(7, "VII", "Le Chariot", "La progression est possible si tu fixes une priorité et évites de partir dans toutes les directions."),
        Arcana(8, "VIII", "La Justice", "Regarde les faits avec lucidité. Une décision équilibrée vaut mieux qu’une réaction à chaud."),
        Arcana(9, "IX", "L’Hermite", "Le recul est productif. Réduis le bruit autour de toi pour retrouver la bonne question."),
        Arcana(10, "X", "La Roue", "La situation bouge. Reste souple et prépare-toi à saisir une occasion qui ne se présente pas deux fois."),
        Arcana(11, "XI", "La Force", "Ton calme est un levier. Tu peux tenir ta position sans hausser le ton ni chercher le rapport de force."),
        Arcana(12, "XII", "Le Pendu", "Ne force pas le passage. Change d’angle, accepte une pause et repère ce que tu n’avais pas vu."),
        Arcana(13, "XIII", "L’Arcane sans nom", "Une page doit se tourner. Fais de la place au changement au lieu d’entretenir ce qui est déjà terminé."),
        Arcana(14, "XIV", "Tempérance", "Cherche le bon dosage. La coopération et les ajustements progressifs seront plus efficaces que l’excès."),
        Arcana(15, "XV", "Le Diable", "Identifie ce qui te retient : pression, habitude ou tentation. Reprends la main sur tes choix."),
        Arcana(16, "XVI", "La Maison Dieu", "Un imprévu peut révéler une faiblesse dans tes plans. Corrige la base plutôt que de sauver les apparences."),
        Arcana(17, "XVII", "L’Étoile", "Un regain de confiance est possible. Avance avec sincérité, sans exiger un résultat immédiat."),
        Arcana(18, "XVIII", "La Lune", "Tout n’est pas encore clair. Vérifie les informations et évite de laisser les inquiétudes décider à ta place."),
        Arcana(19, "XIX", "Le Soleil", "La transparence favorise les choses. Mets en valeur ce qui fonctionne et partage les réussites."),
        Arcana(20, "XX", "Le Jugement", "Un déclic ou un retour d’information t’invite à revoir ta position. C’est le moment d’assumer la suite."),
        Arcana(21, "XXI", "Le Monde", "Un cycle arrive à maturité. Savoure le chemin parcouru, puis définis le prochain objectif.")
    )

    private val prefs by lazy { context.getSharedPreferences("home_tarot_readings", Context.MODE_PRIVATE) }
    private var activePalette: Palette = EInkController.buildPalette(context)
    private val panelViews = mutableListOf<LinearLayout>()
    private val titleViews = mutableListOf<TextView>()
    private val subtitleViews = mutableListOf<TextView>()
    private val meaningViews = mutableListOf<TextView>()
    private lateinit var oneCards: LinearLayout
    private lateinit var threeCards: LinearLayout
    private lateinit var oneMeaning: TextView
    private lateinit var threeMeaning: TextView

    private lateinit var fullMeaning: TextView

    init {
        orientation = VERTICAL
        setPadding(0, dp(2), 0, dp(2))
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            isBaselineAligned = false
        }
        buildPanel("1 CARTE", "Lecture du moment", 1).also { row.addView(it, panelParams(isLeft = true)) }
        buildPanel("3 CARTES", "Passé · Présent · Futur", 3).also { row.addView(it, panelParams(isLeft = false)) }
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        // Interprétation pleine largeur, remplacée à chaque nouveau tirage.
        fullMeaning = TextView(context).apply {
            text = ""
            gravity = Gravity.START
            setPadding(dp(4), dp(8), dp(4), dp(2))
        }
        meaningViews.add(fullMeaning)
        addView(fullMeaning, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        restoreReading(1)
        restoreReading(3)
        applyTheme(activePalette)
    }

    fun applyTheme(palette: Palette) {
        activePalette = palette
        val strokeW = if (palette.flatUi && !palette.isEInkMax) 0 else palette.strokeWidthPx.coerceAtLeast(dp(1))
        for (p in panelViews) {
            p.background = GradientDrawable().apply {
                setColor(palette.surface)
                cornerRadius = dp(10).toFloat()
                if (strokeW > 0) setStroke(strokeW, palette.border)
            }
        }
        for (tv in titleViews) {
            tv.typeface = palette.typefaceBold
            tv.setTextColor(palette.accent)
            tv.letterSpacing = palette.letterSpacingExtra.coerceAtLeast(0.05f)
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.SECTION * palette.fontScale)
        }
        for (tv in subtitleViews) {
            tv.typeface = palette.typeface
            tv.setTextColor(palette.textSecondary)
            tv.letterSpacing = palette.letterSpacingExtra
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.META * 0.85f * palette.fontScale)
        }
        for (tv in meaningViews) {
            tv.typeface = palette.typeface
            tv.setTextColor(palette.textPrimary)
            tv.letterSpacing = palette.letterSpacingExtra
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.BODY * 0.82f * palette.fontScale)
        }
    }

    private fun panelParams(isLeft: Boolean) = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
        marginStart = if (isLeft) 0 else dp(3)
        marginEnd = if (isLeft) dp(3) else 0
    }

    private fun buildPanel(title: String, subtitle: String, count: Int): View {
        val panel = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = rounded(activePalette.surface, dp(10), activePalette.border)
            isClickable = true
            isFocusable = true
        }
        val tvTitle = TextView(context).apply {
            text = title
            textSize = TypeScale.SECTION * activePalette.fontScale
            letterSpacing = 0.06f
            setTextColor(activePalette.accent)
            typeface = activePalette.typefaceBold
            gravity = Gravity.CENTER
            maxLines = 1
        }
        val tvSub = TextView(context).apply {
            text = subtitle
            textSize = TypeScale.META * 0.85f * activePalette.fontScale
            setTextColor(activePalette.textSecondary)
            typeface = activePalette.typeface
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, dp(6))
        }
        panelViews.add(panel)
        titleViews.add(tvTitle)
        subtitleViews.add(tvSub)
        panel.addView(tvTitle)
        panel.addView(tvSub)

        // Fixed identical card-row height in both panels so 1-card and 3-card zones always match
        val cards = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(96))
        }
        if (count == 1) {
            cards.addView(buildCardView(null, faceUp = false, compact = false), LayoutParams(dp(62), dp(94)))
        } else {
            repeat(3) {
                cards.addView(
                    buildCardView(null, faceUp = false, compact = true),
                    LayoutParams(0, dp(86), 1f).apply {
                        marginStart = dp(2)
                        marginEnd = dp(2)
                    }
                )
            }
        }
        panel.addView(cards)

        val meaning = TextView(context).apply {
            text = "Toucher pour tirer"
            textSize = TypeScale.BODY * 0.82f * activePalette.fontScale
            typeface = activePalette.typeface
            setTextColor(activePalette.textPrimary)
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(6), dp(2), 0)
            minLines = 3
            maxLines = 8
            ellipsize = TextUtils.TruncateAt.END
        }
        meaningViews.add(meaning)
        panel.addView(meaning, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        if (count == 1) {
            oneCards = cards
            oneMeaning = meaning
        } else {
            threeCards = cards
            threeMeaning = meaning
        }
        panel.setOnClickListener { draw(count) }
        // Appui long : cartes de dos, prêt pour un nouveau tirage.
        panel.setOnLongClickListener { resetReading(count); true }
        return panel
    }

    private fun buildCardView(arcana: Arcana?, faceUp: Boolean, compact: Boolean): TarotCardView =
        TarotCardView(context).apply {
            this.card = arcana?.toTarotCard()
            this.faceUp = faceUp
            this.reversed = false
            this.compactMode = compact
            contentDescription = arcana?.name ?: "Carte face cachée"
        }

    private fun draw(count: Int) {
        val chosen = deck.shuffled().take(count)
        val serialized = chosen.joinToString("|") { it.index.toString() }
        prefs.edit().putString("reading_$count", serialized).apply()
        showReading(count, chosen)
    }

    private fun resetReading(count: Int) {
        prefs.edit().remove("reading_$count").apply()
        val row = if (count == 1) oneCards else threeCards
        val meaning = if (count == 1) oneMeaning else threeMeaning
        row.removeAllViews()
        if (count == 1) {
            row.addView(buildCardView(null, faceUp = false, compact = false), LayoutParams(dp(62), dp(94)))
        } else {
            repeat(3) {
                row.addView(buildCardView(null, faceUp = false, compact = true),
                    LayoutParams(0, dp(86), 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
            }
        }
        meaning.text = "Toucher pour tirer"
        fullMeaning.text = ""
    }

    private fun restoreReading(count: Int) {
        val raw = prefs.getString("reading_$count", null) ?: return
        val cards = raw.split("|").mapNotNull { it.toIntOrNull()?.let(deck::getOrNull) }
        if (cards.size == count) showReading(count, cards)
    }

    private fun showReading(count: Int, cards: List<Arcana>) {
        val row = if (count == 1) oneCards else threeCards
        val meaning = if (count == 1) oneMeaning else threeMeaning
        row.removeAllViews()
        if (count == 1) {
            row.addView(buildCardView(cards.first(), faceUp = true, compact = false), LayoutParams(dp(62), dp(94)))
        } else {
            cards.forEach { card ->
                row.addView(
                    buildCardView(card, faceUp = true, compact = true),
                    LayoutParams(0, dp(86), 1f).apply {
                        marginStart = dp(2)
                        marginEnd = dp(2)
                    }
                )
            }
        }
        meaning.text = cards.joinToString(" · ") { it.name }
        fullMeaning.text = if (count == 1) {
            "${cards.first().roman} · ${cards.first().name} — ${cards.first().meaning}"
        } else {
            cards.mapIndexed { i, c ->
                val label = listOf("Passé", "Présent", "Futur")[i]
                "$label — ${c.roman} · ${c.name} : ${c.meaning}"
            }.joinToString("\n\n")
        }
    }

    private fun rounded(color: Int, radius: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), stroke)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}
