package org.einklauncher.home

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.random.Random

/** Compact home-screen tarot: persistent one-card and three-card readings. */
class HomeTarotWidget @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private data class Arcana(val roman: String, val name: String, val symbol: String, val meaning: String)
    private val deck = listOf(
        Arcana("0", "Le Mat", "✧", "Un nouveau départ se présente. Ose sortir du cadre, mais garde un minimum de cap."),
        Arcana("I", "Le Bateleur", "∞", "Tu as déjà les ressources nécessaires. Passe de l’idée au premier geste concret."),
        Arcana("II", "La Papesse", "◉", "Prends le temps de comprendre ce qui se joue en coulisses. Ton intuition mérite d’être écoutée."),
        Arcana("III", "L’Impératrice", "☼", "Une idée peut prendre de l’ampleur. Exprime-la clairement et donne-lui un terrain pour grandir."),
        Arcana("IV", "L’Empereur", "▤", "Reprends la structure en main. Des règles simples et des limites nettes vont te faire gagner du temps."),
        Arcana("V", "Le Pape", "⌁", "Un échange avec une personne fiable peut débloquer la situation. Demande conseil sans céder ton jugement."),
        Arcana("VI", "L’Amoureux", "♡", "Un choix demande de l’alignement. Décide selon tes valeurs, pas uniquement pour faire plaisir."),
        Arcana("VII", "Le Chariot", "➤", "La progression est possible si tu fixes une priorité et évites de partir dans toutes les directions."),
        Arcana("VIII", "La Justice", "⚖", "Regarde les faits avec lucidité. Une décision équilibrée vaut mieux qu’une réaction à chaud."),
        Arcana("IX", "L’Hermite", "☾", "Le recul est productif. Réduis le bruit autour de toi pour retrouver la bonne question."),
        Arcana("X", "La Roue", "⟳", "La situation bouge. Reste souple et prépare-toi à saisir une occasion qui ne se présente pas deux fois."),
        Arcana("XI", "La Force", "✦", "Ton calme est un levier. Tu peux tenir ta position sans hausser le ton ni chercher le rapport de force."),
        Arcana("XII", "Le Pendu", "⌛", "Ne force pas le passage. Change d’angle, accepte une pause et repère ce que tu n’avais pas vu."),
        Arcana("XIII", "L’Arcane sans nom", "✕", "Une page doit se tourner. Fais de la place au changement au lieu d’entretenir ce qui est déjà terminé."),
        Arcana("XIV", "Tempérance", "≈", "Cherche le bon dosage. La coopération et les ajustements progressifs seront plus efficaces que l’excès."),
        Arcana("XV", "Le Diable", "⛓", "Identifie ce qui te retient : pression, habitude ou tentation. Reprends la main sur tes choix."),
        Arcana("XVI", "La Maison Dieu", "⚡", "Un imprévu peut révéler une faiblesse dans tes plans. Corrige la base plutôt que de sauver les apparences."),
        Arcana("XVII", "L’Étoile", "✧", "Un regain de confiance est possible. Avance avec sincérité, sans exiger un résultat immédiat."),
        Arcana("XVIII", "La Lune", "☽", "Tout n’est pas encore clair. Vérifie les informations et évite de laisser les inquiétudes décider à ta place."),
        Arcana("XIX", "Le Soleil", "☀", "La transparence favorise les choses. Mets en valeur ce qui fonctionne et partage les réussites."),
        Arcana("XX", "Le Jugement", "♢", "Un déclic ou un retour d’information t’invite à revoir ta position. C’est le moment d’assumer la suite."),
        Arcana("XXI", "Le Monde", "◎", "Un cycle arrive à maturité. Savoure le chemin parcouru, puis définis le prochain objectif."),
    )
    private val prefs by lazy { context.getSharedPreferences("home_tarot_readings", Context.MODE_PRIVATE) }
    private val parchment = Color.rgb(239, 235, 218)
    private val ink = Color.rgb(25, 25, 25)
    private val muted = Color.rgb(115, 110, 98)
    private lateinit var oneCards: LinearLayout
    private lateinit var threeCards: LinearLayout
    private lateinit var oneMeaning: TextView
    private lateinit var threeMeaning: TextView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.TOP
        setPadding(0, dp(2), 0, dp(2))
        buildPanel("1 CARTE", "Lecture du moment", 1).also { addView(it, panelParams()) }
        buildPanel("3 CARTES", "Passé · Présent · Futur", 3).also { addView(it, panelParams()) }
        restoreReading(1)
        restoreReading(3)
    }

    private fun panelParams() = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
        marginEnd = dp(4)
        marginStart = dp(4)
    }

    private fun buildPanel(title: String, subtitle: String, count: Int): View {
        val panel = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(7), dp(6), dp(7))
            background = rounded(Color.rgb(226, 222, 207), dp(9), Color.rgb(125, 120, 108))
            isClickable = true
            isFocusable = true
        }
        panel.addView(TextView(context).apply {
            text = title
            textSize = 11f
            letterSpacing = .06f
            setTextColor(ink)
            typeface = Typeface.create("serif", Typeface.BOLD)
            gravity = Gravity.CENTER
        })
        panel.addView(TextView(context).apply {
            text = subtitle
            textSize = 9f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(5))
        })
        val cards = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        if (count == 1) cards.addView(cardBack(0), LayoutParams(dp(54), dp(82)))
        else repeat(3) { i ->
            cards.addView(cardBack(i), LayoutParams(0, dp(76), 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
        }
        panel.addView(cards)
        val meaning = TextView(context).apply {
            text = "Toucher pour tirer"
            textSize = 10f
            setTextColor(ink)
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(5), dp(2), 0)
            maxLines = 4
        }
        panel.addView(meaning)
        if (count == 1) { oneCards = cards; oneMeaning = meaning } else { threeCards = cards; threeMeaning = meaning }
        panel.setOnClickListener { draw(count) }
        return panel
    }

    private fun cardBack(index: Int): TextView = TextView(context).apply {
        text = "✦\n\n✧\n\n✦"
        textSize = 12f
        gravity = Gravity.CENTER
        setTextColor(parchment)
        typeface = Typeface.SERIF
        background = rounded(Color.rgb(35, 35, 35), dp(5), parchment)
        contentDescription = "Carte face cachée ${index + 1}"
    }

    private fun cardFace(card: Arcana, width: Int, height: Int): TextView = TextView(context).apply {
        text = "${card.roman}\n\n${card.symbol}\n\n${card.name.uppercase() }"
        textSize = if (width < dp(50)) 7.5f else 9f
        gravity = Gravity.CENTER
        setTextColor(ink)
        typeface = Typeface.SERIF
        setPadding(dp(2), dp(3), dp(2), dp(3))
        background = rounded(parchment, dp(4), ink)
        contentDescription = card.name
    }

    private fun draw(count: Int) {
        val chosen = deck.shuffled().take(count)
        val serialized = chosen.joinToString("|") { deck.indexOf(it).toString() }
        prefs.edit().putString("reading_$count", serialized).apply()
        showReading(count, chosen)
        val positions = if (count == 1) listOf("Message") else listOf("Passé", "Présent", "Futur")
        val details = chosen.mapIndexed { i, c -> "${positions[i]} — ${c.name}\n${c.meaning}" }
        AlertDialog.Builder(context)
            .setTitle(if (count == 1) "Votre carte" else "Votre tirage en trois temps")
            .setMessage(details.joinToString("\n\n"))
            .setPositiveButton("Fermer", null)
            .show()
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
        cards.forEachIndexed { i, card ->
            val width = if (count == 1) dp(54) else dp(48)
            row.addView(cardFace(card, width, dp(if (count == 1) 82 else 76)), LayoutParams(if (count == 1) width else 0, dp(if (count == 1) 82 else 76), if (count == 1) 0f else 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
        }
        meaning.text = if (count == 1) cards.first().meaning else cards.mapIndexed { i, c ->
            val label = listOf("Passé", "Présent", "Futur")[i]
            "$label : ${c.name} — ${c.meaning}"
        }.joinToString("\n")
    }

    private fun rounded(color: Int, radius: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius.toFloat(); setStroke(dp(1), stroke)
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
}
