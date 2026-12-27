package org.einklauncher.home

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Menu Paramètres unique, rangé en cartes repliables. */
object SettingsUi {
    private class Category(val icon: String, val title: String, val hint: String, val ids: List<Int>)
    private class Card(val box: LinearLayout, val head: TextView, val body: LinearLayout, val info: Category)
    private class Action(val label: () -> String, val run: () -> Unit)

    private val categories = listOf(
        Category("🎨", "Apparence", "Thème, police, couleurs", listOf(R.id.btnSetTheme, R.id.btnSetEInkMax,
            R.id.btnSetFontStyle, R.id.btnSetTextSize, R.id.btnSetFlatUi, R.id.btnSetCustomAccent,
            R.id.btnSetCustomTextColor, R.id.btnSetCustomBgColor, R.id.btnSetScrollEffect,
            R.id.btnSetChromeHideScroll)),
        Category("🧭", "Navigation", "Plein écran et pastilles latérales", listOf(R.id.btnSetImmersiveFullscreen,
            R.id.btnSetDotSide, R.id.btnSetSecondDot, R.id.btnSetSecondDotApps)),
        Category("🖼", "Fonds d’écran", "Image, flou, animation, diaporama", listOf(R.id.btnSetWallpaperImage,
            R.id.btnSetWallpaperBlur, R.id.btnSetThemeAnim)),
        Category("🏠", "Accueil", "Bulles, météo, horoscope", listOf(R.id.btnSetRecentBubbles,
            R.id.btnSetRecentStyle, R.id.btnSetBubbleColor, R.id.btnSetBubbleSpeed, R.id.btnSetBubbleSize,
            R.id.btnSetHomeCustomize, R.id.btnSetWeatherCity, R.id.btnSetZodiac, R.id.btnSetSearchEngine)),
        Category("📱", "Applications", "Grille, icônes, musique", listOf(R.id.btnSetAppLayout, R.id.btnSetGridSize,
            R.id.btnSetIconPack, R.id.btnSetHiddenApps, R.id.btnSetMusicShortcut,
            R.id.btnSetMusicApp, R.id.btnSetActiveFramesPerm)),
        Category("📖", "Lecture et voix", "Livres, voix, actualités", listOf(R.id.btnSetEpubMode,
            R.id.btnSetEpubVolumeKeys, R.id.btnSetTtsEngine, R.id.btnOpenTtsSettings, R.id.btnSetRssFeeds)),
        Category("⚙", "Système et autorisations", "Guide de configuration, clavier, notifications", listOf(R.id.btnSetSetupChecklist, R.id.btnSetDefaultHome,
            R.id.btnOpenUsagePerm, R.id.btnOpenNotifPerm, R.id.btnSetKeyboard, R.id.btnOpenDisplaySettings,
            R.id.btnCopyAdbEInk, R.id.tvEInkSystemHint)))

    private val cards = mutableListOf<Card>()
    private val extras = mutableListOf<Pair<TextView, Action>>()
    private var builtIn: View? = null
    private var open: String? = null

    fun apply(page: ScrollView, palette: Palette, saveTheme: () -> Unit, restoreTheme: () -> Unit, slideshow: () -> Unit) {
        val column = page.getChildAt(0) as LinearLayout
        val ctx = page.context
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        fun box(color: Int, radius: Int) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius * d
            if (palette.isEInkMax) setStroke(px(1), palette.border)
        }
        fun text(title: String, value: String?) = SpannableStringBuilder(title).apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, length, 0)
            if (value != null) {
                val from = length
                append("\n").append(value)
                setSpan(RelativeSizeSpan(0.85f), from, length, 0)
                setSpan(ForegroundColorSpan(palette.accent), from, length, 0)
            }
        }

        if (builtIn !== column) {
            builtIn = column
            cards.clear()
            extras.clear()
            val views = categories.map { c -> c.ids.mapNotNull { column.findViewById<View>(it) } }
            val used = views.flatten()
            val others = (0 until column.childCount).map { column.getChildAt(it) }
                .filter { it.isClickable && it !in used }
            (used + others).forEach { (it.parent as ViewGroup).removeView(it) }
            column.removeAllViews()
            column.addView(TextView(ctx).apply {
                text = "Paramètres"
                textSize = TypeScale.PAGE_TITLE * palette.fontScale
                tag = "title"
                setPadding(px(4), px(8), 0, px(12))
            })
            val search = EditText(ctx).apply {
                hint = "Rechercher un réglage…"
                tag = "search"
                textSize = TypeScale.BODY * palette.fontScale
                setPadding(px(16), px(12), px(16), px(12))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, n: Int) {}
                    override fun onTextChanged(c: CharSequence?, a: Int, b: Int, n: Int) {}
                    override fun afterTextChanged(e: Editable?) {
                        val q = e?.toString()?.trim()?.lowercase().orEmpty()
                        for (card in cards) {
                            var anyVisible = false
                            for (i in 0 until card.body.childCount) {
                                val row = card.body.getChildAt(i)
                                val show = q.isEmpty() ||
                                    (row as? TextView)?.text?.toString()?.lowercase()?.contains(q) == true
                                row.visibility = if (show) View.VISIBLE else View.GONE
                                if (show) anyVisible = true
                            }
                            card.box.visibility = if (q.isEmpty() || anyVisible) View.VISIBLE else View.GONE
                            card.body.visibility = when {
                                q.isNotEmpty() -> if (anyVisible) View.VISIBLE else View.GONE
                                card.info.title == open -> View.VISIBLE
                                else -> View.GONE
                            }
                        }
                    }
                })
            }
            column.addView(search, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = px(8) })
            categories.forEachIndexed { index, info ->
                val card = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                val head = TextView(ctx).apply { setPadding(px(16), px(16), px(16), px(16)) }
                val body = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(px(8), 0, px(8), px(2))
                }
                views[index].forEach { body.addView(it) }
                if (index == 0) add(body, Action({ "Masque des icônes : " + IconMasks.LABELS[PrefsManager.getIconMaskMode(ctx)] }) {
                    val act2 = ctx as? android.app.Activity
                    MenuDialogs.show(ctx, palette, android.app.AlertDialog.Builder(ctx)
                        .setTitle("Masque des icônes")
                        .setSingleChoiceItems(IconMasks.LABELS.toTypedArray(),
                            PrefsManager.getIconMaskMode(ctx)) { d, which ->
                            PrefsManager.setIconMaskMode(ctx, which)
                            d.dismiss()
                            act2?.recreate()
                        }
                        .setNegativeButton("Annuler", null))
                })
                if (index == 0) listOf(
                    Action({ "Sauvegarder mon thème" }, saveTheme),
                    Action({ "Restaurer mon thème" }, restoreTheme)).forEach { add(body, it) }
                if (info.title == "Fonds d’écran") add(body, Action({ "Diaporama de fonds d’écran" }, slideshow))
                val act = ctx as? android.app.Activity
                if (info.title == "Accueil") {
                    add(body, Action({ "Dock d’applications : " + if (PrefsManager.isShowHomeFavDock(ctx)) "Affiché" else "Masqué" }) {
                        PrefsManager.setShowHomeFavDock(ctx, !PrefsManager.isShowHomeFavDock(ctx)); act?.recreate() })
                    add(body, Action({ "Style du dock : " + listOf("Icônes", "Texte", "Icônes et texte")[PrefsManager.getDockAppStyle(ctx)] }) {
                        PrefsManager.setDockAppStyle(ctx, (PrefsManager.getDockAppStyle(ctx) + 1) % 3); act?.recreate() })
                }
                if (info.title == "Navigation") {
                    add(body, Action({ "Swipe haut maintenu : " + if (PrefsManager.isRecentsRedirectEnabled(ctx)) "Fenêtres E-Ink" else "Multitâche système" }) {
                        PrefsManager.setRecentsRedirectEnabled(ctx, !PrefsManager.isRecentsRedirectEnabled(ctx)); act?.recreate() })
                }
                if (info.title == "Applications") {
                    add(body, Action({ "Noms sous les icônes : " + if (PrefsManager.isHideAppNames(ctx)) "Masqués" else "Affichés" }) {
                        PrefsManager.setHideAppNames(ctx, !PrefsManager.isHideAppNames(ctx)); act?.recreate() })

                }
                if (index == categories.lastIndex) {
                    others.forEach { body.addView(it) }
                }
                head.setOnClickListener {
                    open = if (open == info.title) null else info.title
                    cards.forEach { it.body.visibility = if (it.info.title == open) View.VISIBLE else View.GONE }
                }
                card.addView(head)
                card.addView(body)
                column.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(10) })
                cards.add(Card(card, head, body, info))
            }
        }

        (column.getChildAt(0) as TextView).apply {
            setTextColor(palette.textPrimary)
            typeface = palette.typefaceBold
            letterSpacing = palette.letterSpacingExtra
        }
        column.getChildAt(0).visibility =
            if (PrefsManager.isImmersiveFullscreen(ctx)) View.GONE else View.VISIBLE
        // réglages de l'ancienne barre d'onglets, qui n'existe plus
        for (id in listOf(R.id.btnSetDockStyle, R.id.btnSetDockOrder, R.id.btnSetHoldPageNav))
            column.findViewById<View>(id)?.visibility = View.GONE
        for ((view, action) in extras) view.text = action.label()
        (column.findViewWithTag<EditText>("search"))?.apply {
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textMuted)
            typeface = palette.typeface
            letterSpacing = palette.letterSpacingExtra
            background = box(palette.surface, 24)
        }
        for (card in cards) {
            card.box.background = null
            val chevron = if (card.info.title == open) "▾" else "▸"
            card.head.text = text("$chevron  ${card.info.title}", card.info.hint)
            card.head.textSize = TypeScale.PAGE_TITLE * 0.8f * palette.fontScale
            card.head.typeface = palette.typefaceBold
            card.head.letterSpacing = palette.letterSpacingExtra
            card.head.setTextColor(palette.textPrimary)
            card.body.visibility = if (card.info.title == open) View.VISIBLE else View.GONE
            for (i in 0 until card.body.childCount) {
                val row = card.body.getChildAt(i) as? TextView ?: continue
                val raw = row.text.toString().substringBefore("\n")
                val value = if (row.text.contains("\n")) row.text.toString().substringAfter("\n") else null
                val cut = raw.indexOf(": ")
                var name = (if (cut > 0) raw.substring(0, cut) else raw).trim()
                while (name.endsWith("›")) name = name.dropLast(1).trim()
                val valText = if (cut > 0) raw.substring(cut + 2) else value
                // Petit interrupteur façon MeeGo pour les options binaires.
                val onWords = listOf("Activé", "Ajoutée", "Affiché", "Affichés", "Fenêtres E-Ink", "Oui")
                val offWords = listOf("Désactivé", "Retirée", "Masqué", "Masqués", "Multitâche système", "Non")
                val isOn = valText != null && onWords.any { valText.startsWith(it) }
                val isOff = valText != null && offWords.any { valText.startsWith(it) }
                row.text = when {
                    isOn || isOff -> text(name, valText)
                    cut > 0 -> text("$name  ›", valText)
                    else -> text("$name  ›", value)
                }
                // Vrai interrupteur MeeGo : pilule bleue, bouton blanc, à droite.
                if (isOn || isOff) {
                    row.setCompoundDrawablesWithIntrinsicBounds(null, null, meegoSwitch(ctx, isOn, palette), null)
                    row.compoundDrawablePadding = px(12)
                } else {
                    row.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null)
                }
                row.textSize = TypeScale.BODY * palette.fontScale
                row.typeface = palette.typeface
                row.letterSpacing = palette.letterSpacingExtra
                row.setTextColor(palette.textPrimary)
                row.background = null
                row.setPadding(px(16), px(10), px(16), px(10))
                (row.layoutParams as LinearLayout.LayoutParams).setMargins(0, 0, 0, px(2))
            }
        }
    }

    /** Interrupteur façon Nokia N9 : pilule bleue allumée, grise éteinte, bouton blanc. */
    private fun meegoSwitch(ctx: android.content.Context, on: Boolean, palette: Palette): android.graphics.drawable.BitmapDrawable {
        val d = ctx.resources.displayMetrics.density
        val w = (52 * d).toInt()
        val h = (30 * d).toInt()
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = if (on) android.graphics.Color.parseColor("#0A84FF") else android.graphics.Color.parseColor("#3A3F46")
        canvas.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), h / 2f, h / 2f, paint)
        paint.color = android.graphics.Color.WHITE
        val r = h / 2f - 3f * d
        val cx = if (on) w - h / 2f else h / 2f
        canvas.drawCircle(cx, h / 2f, r, paint)
        return android.graphics.drawable.BitmapDrawable(ctx.resources, bmp)
    }

    private fun add(body: LinearLayout, action: Action) {
        val row = TextView(body.context).apply {
            isClickable = true
            setOnClickListener { action.run() }
        }
        body.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        extras.add(row to action)
    }
}
