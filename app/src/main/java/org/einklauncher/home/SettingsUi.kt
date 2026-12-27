package org.einklauncher.home

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Menu Paramètres : sections en cartes arrondies façon captures de
 * référence, libellé de section au-dessus de chaque carte, lignes avec
 * titre, description courte en dessous, valeur en pastille à droite ou
 * interrupteur MeeGo pour les options binaires, filets entre les lignes.
 * Toutes les options existantes sont conservées ; les sous-menus gardent
 * le modèle Profil (MenuDialogs).
 */
object SettingsUi {
    private class Category(val title: String, val ids: List<Int>)
    private class Action(val label: () -> String, val desc: String, val run: () -> Unit)
    private class Row(
        val source: TextView,
        val box: LinearLayout,
        val desc: TextView,
        val pill: TextView,
        val switch: ImageView,
        val divider: View
    ) {
        var name: String = ""
        var value: String? = null
        var extraDesc: String? = null
    }
    private class Section(val label: TextView, val card: LinearLayout, val info: Category) {
        val rows = mutableListOf<Row>()
    }

    private val categories = listOf(
        Category("Apparence", listOf(R.id.btnSetTheme, R.id.btnSetEInkMax,
            R.id.btnSetFontStyle, R.id.btnSetTextSize, R.id.btnSetFlatUi, R.id.btnSetCustomAccent,
            R.id.btnSetCustomTextColor, R.id.btnSetCustomBgColor, R.id.btnSetScrollEffect,
            R.id.btnSetChromeHideScroll, R.id.btnSetCameraPill, R.id.btnSetCameraHalo)),
        Category("Navigation", listOf(R.id.btnSetImmersiveFullscreen,
            R.id.btnSetPulleyOnly, R.id.btnSetDockBottom, R.id.btnSetHubSwipe,
            R.id.btnSetDotSide, R.id.btnSetSecondDot, R.id.btnSetSecondDotApps)),
        Category("Fonds d’écran", listOf(R.id.btnSetWallpaperImage,
            R.id.btnSetWallpaperBlur, R.id.btnSetThemeAnim)),
        Category("Accueil", listOf(R.id.btnSetHomeCustomize, R.id.btnSetHomeNewsLines,
            R.id.btnSetShowWisdom, R.id.btnSetShowFitness, R.id.btnSetHomeFavDock,
            R.id.btnSetRecentBubbles, R.id.btnSetRecentStyle, R.id.btnSetBubbleColor,
            R.id.btnSetBubbleSpeed, R.id.btnSetBubbleSize, R.id.btnSetWeatherCity,
            R.id.btnSetZodiac, R.id.btnSetSearchEngine)),
        Category("Applications", listOf(R.id.btnSetAppLayout, R.id.btnSetGridSize,
            R.id.btnSetShowIcons, R.id.btnSetIconPack, R.id.btnSetHiddenApps,
            R.id.btnSetMusicShortcut, R.id.btnSetMusicApp, R.id.btnSetActiveFramesPerm)),
        Category("Lecture et voix", listOf(R.id.btnSetEpubMode,
            R.id.btnSetEpubVolumeKeys, R.id.btnSetTtsEngine, R.id.btnOpenTtsSettings,
            R.id.btnSetRssFeeds)),
        Category("Intelligence artificielle", listOf(R.id.btnSetGeminiKey)),
        Category("Système et autorisations", listOf(R.id.btnSetSetupChecklist, R.id.btnSetDefaultHome,
            R.id.btnOpenUsagePerm, R.id.btnOpenNotifPerm, R.id.btnSetKeyboard,
            R.id.btnOpenDisplaySettings, R.id.btnCopyAdbEInk, R.id.tvEInkSystemHint)))

    /** Description courte sous chaque réglage, comme sur les captures. */
    private val descriptions = mapOf(
        R.id.btnSetTheme to "Le thème visuel de tout le lanceur",
        R.id.btnSetEInkMax to "Niveaux de gris, noir ou blanc",
        R.id.btnSetFontStyle to "La police de toute l’interface",
        R.id.btnSetTextSize to "La taille des textes partout",
        R.id.btnSetFlatUi to "Cartes encadrées ou surfaces uniformes",
        R.id.btnSetCustomAccent to "La couleur des accents et des pastilles",
        R.id.btnSetCustomTextColor to "La couleur principale des textes",
        R.id.btnSetCustomBgColor to "Un fond uni plutôt que celui du thème",
        R.id.btnSetScrollEffect to "L’effet pendant le défilement des listes",
        R.id.btnSetChromeHideScroll to "L’heure et le dock s’effacent en défilant",
        R.id.btnSetCameraPill to "Le petit point près de la caméra frontale",
        R.id.btnSetCameraHalo to "Un halo autour de la caméra à chaque notification",
        R.id.btnSetImmersiveFullscreen to "Masque les barres système",
        R.id.btnSetPulleyOnly to "Le menu pulley Sailfish, boutons masqués",
        R.id.btnSetDockBottom to "Le dock remplace la barre du bas",
        R.id.btnSetHubSwipe to "Glisser depuis un bord pour l’ouvrir",
        R.id.btnSetDotSide to "Le côté du bouton de raccourcis",
        R.id.btnSetSecondDot to "Un second bouton de raccourcis latéral",
        R.id.btnSetSecondDotApps to "Les applications du second bouton",
        R.id.btnSetWallpaperImage to "Image personnelle ou couleur du thème",
        R.id.btnSetWallpaperBlur to "Le flou appliqué au fond d’écran",
        R.id.btnSetThemeAnim to "Les décors animés propres à certains thèmes",
        R.id.btnSetHomeCustomize to "Blocs affichés et leur ordre",
        R.id.btnSetHomeNewsLines to "Le nombre de lignes des résumés",
        R.id.btnSetShowWisdom to "Les blocs horoscope et citation",
        R.id.btnSetShowFitness to "Le bloc pas et vitesse sur l’accueil",
        R.id.btnSetHomeFavDock to "Les applications favorites du dock",
        R.id.btnSetRecentBubbles to "Les récentes sur la page d’accueil",
        R.id.btnSetRecentStyle to "L’apparence des cartes récentes",
        R.id.btnSetBubbleColor to "La couleur des bulles du multitâche",
        R.id.btnSetBubbleSpeed to "La vitesse de dérive des bulles",
        R.id.btnSetBubbleSize to "La taille des bulles du multitâche",
        R.id.btnSetWeatherCity to "La ville des prévisions météo",
        R.id.btnSetZodiac to "Le signe de l’horoscope du jour",
        R.id.btnSetSearchEngine to "Le moteur de la recherche web",
        R.id.btnSetAppLayout to "Grille, liste ou pages horizontales",
        R.id.btnSetGridSize to "Colonnes et rangées de la grille",
        R.id.btnSetShowIcons to "Icônes et texte, ou texte seul",
        R.id.btnSetIconPack to "Le pack d’icônes appliqué partout",
        R.id.btnSetHiddenApps to "Les applications retirées de la grille",
        R.id.btnSetMusicShortcut to "Le raccourci musique sur l’accueil",
        R.id.btnSetMusicApp to "L’application du lecteur de musique",
        R.id.btnSetActiveFramesPerm to "Les aperçus réels dans les bulles",
        R.id.btnSetEpubMode to "Par pages ou en défilement continu",
        R.id.btnSetEpubVolumeKeys to "Tourner les pages au volume",
        R.id.btnSetTtsEngine to "La voix de la lecture à voix haute",
        R.id.btnOpenTtsSettings to "Les réglages système de la voix",
        R.id.btnSetRssFeeds to "Les sources des actualités",
        R.id.btnSetGeminiKey to "La clé reste sur le téléphone uniquement",
        R.id.btnSetSetupChecklist to "Vérifier et activer les autorisations",
        R.id.btnSetDefaultHome to "E-Ink Launcher comme lanceur par défaut",
        R.id.btnOpenUsagePerm to "Pour les applications récentes",
        R.id.btnOpenNotifPerm to "Vignette et lecture/pause média",
        R.id.btnSetKeyboard to "Disposition, hauteur et vibrations",
        R.id.btnOpenDisplaySettings to "Affichage, mode lecture, NXTPAPER",
        R.id.btnCopyAdbEInk to "Monochrome matériel sur tout Android")

    /** Valeur en pastille même si elle ressemble à un état binaire. */
    private val noSwitchIds = setOf(R.id.btnSetEInkMax, R.id.btnSetHomeFavDock,
        R.id.btnSetGeminiKey, R.id.btnSetActiveFramesPerm, R.id.btnOpenNotifPerm)

    /** Réglages de l’ancienne barre d’onglets, qui n’existe plus. */
    private val deadIds = setOf(R.id.btnSetDockStyle, R.id.btnSetDockOrder, R.id.btnSetHoldPageNav)

    private val sections = mutableListOf<Section>()
    private val extras = mutableListOf<Pair<TextView, Action>>()
    private var builtIn: View? = null
    private var query = ""

    fun apply(page: ScrollView, palette: Palette, saveTheme: () -> Unit, restoreTheme: () -> Unit, slideshow: () -> Unit) {
        val column = page.getChildAt(0) as LinearLayout
        val ctx = page.context
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius * d
            if (palette.isEInkMax) setStroke(px(1), palette.border)
        }

        if (builtIn !== column) {
            builtIn = column
            sections.clear()
            extras.clear()
            query = ""
            val views = categories.map { c -> c.ids.mapNotNull { column.findViewById<View>(it) } }
            val used = views.flatten()
            val others = (0 until column.childCount).map { column.getChildAt(it) }
                .filter { it.isClickable && it !in used && it.id !in deadIds }
            (used + others).forEach { (it.parent as ViewGroup).removeView(it) }
            column.removeAllViews()
            column.setPadding(px(14), 0, px(14), px(28))
            column.addView(TextView(ctx).apply {
                text = "Paramètres"
                tag = "title"
                setPadding(px(6), px(14), 0, px(14))
            })
            val search = EditText(ctx).apply {
                hint = "Rechercher un réglage…"
                tag = "search"
                setPadding(px(18), px(13), px(18), px(13))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, n: Int) {}
                    override fun onTextChanged(c: CharSequence?, a: Int, b: Int, n: Int) {}
                    override fun afterTextChanged(e: Editable?) {
                        query = e?.toString()?.trim()?.lowercase().orEmpty()
                        refreshVisibility()
                    }
                })
            }
            column.addView(search, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = px(4) })

            fun addRow(section: Section, source: TextView, extraDesc: String? = null) {
                val desc = TextView(ctx)
                val left = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(source, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    addView(desc, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = px(3) })
                }
                val pill = TextView(ctx).apply { gravity = Gravity.CENTER }
                val switch = ImageView(ctx)
                val divider = View(ctx)
                val box = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(px(20), px(15), px(16), px(15))
                    addView(left, LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(pill, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { leftMargin = px(12) })
                    addView(switch, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { leftMargin = px(12) })
                }
                if (source.isClickable) {
                    box.isClickable = true
                    box.setOnClickListener { source.performClick(); Unit }
                }
                section.card.addView(box, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                section.card.addView(divider, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, px(1)
                ).apply { leftMargin = px(20); rightMargin = px(20) })
                val row = Row(source, box, desc, pill, switch, divider)
                row.extraDesc = extraDesc
                section.rows.add(row)
            }
            fun addExtra(section: Section, action: Action) {
                val source = TextView(ctx).apply {
                    isClickable = true
                    setOnClickListener { action.run() }
                }
                addRow(section, source, action.desc)
                extras.add(source to action)
            }

            categories.forEachIndexed { index, info ->
                val label = TextView(ctx).apply { text = info.title }
                column.addView(label, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    leftMargin = px(6); topMargin = px(if (index == 0) 14 else 22); bottomMargin = px(8)
                })
                val card = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                column.addView(card, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                val section = Section(label, card, info)
                sections.add(section)
                views[index].forEach { addRow(section, it as TextView) }
                val act = ctx as? android.app.Activity
                if (index == 0) {
                    addExtra(section, Action(
                        { "Masque des icônes : " + IconMasks.LABELS[PrefsManager.getIconMaskMode(ctx)] },
                        "La forme des icônes dans tout le lanceur") {
                        MenuDialogs.show(ctx, palette, android.app.AlertDialog.Builder(ctx)
                            .setTitle("Masque des icônes")
                            .setSingleChoiceItems(IconMasks.LABELS.toTypedArray(),
                                PrefsManager.getIconMaskMode(ctx)) { dlg, which ->
                                PrefsManager.setIconMaskMode(ctx, which)
                                dlg.dismiss()
                                act?.recreate()
                            }
                            .setNegativeButton("Fermer", null))
                    })
                    addExtra(section, Action({ "Sauvegarder mon thème" },
                        "Garder les couleurs et réglages actuels", saveTheme))
                    addExtra(section, Action({ "Restaurer mon thème" },
                        "Revenir au thème sauvegardé", restoreTheme))
                }
                if (info.title == "Fonds d’écran") addExtra(section, Action(
                    { "Diaporama de fonds d’écran" },
                    "Faire défiler vos images personnelles", slideshow))
                if (info.title == "Accueil") {
                    addExtra(section, Action(
                        { "Dock d’applications : " + if (PrefsManager.isShowHomeFavDock(ctx)) "Affiché" else "Masqué" },
                        "Le dock des favorites sur l’accueil") {
                        PrefsManager.setShowHomeFavDock(ctx, !PrefsManager.isShowHomeFavDock(ctx)); act?.recreate() })
                    addExtra(section, Action(
                        { "Style du dock : " + listOf("Icônes", "Texte", "Icônes et texte")[PrefsManager.getDockAppStyle(ctx)] },
                        "Icônes, texte, ou les deux dans le dock") {
                        MenuDialogs.show(ctx, palette, android.app.AlertDialog.Builder(ctx)
                            .setTitle("Style du dock")
                            .setSingleChoiceItems(arrayOf("Icônes", "Texte", "Icônes et texte"),
                                PrefsManager.getDockAppStyle(ctx)) { dlg, which ->
                                PrefsManager.setDockAppStyle(ctx, which)
                                dlg.dismiss()
                                act?.recreate()
                            }
                            .setNegativeButton("Fermer", null))
                    })
                }
                if (info.title == "Navigation") {
                    addExtra(section, Action(
                        { "Swipe haut maintenu : " + if (PrefsManager.isRecentsRedirectEnabled(ctx)) "Fenêtres E-Ink" else "Multitâche système" },
                        "Le geste maintenu depuis une application") {
                        PrefsManager.setRecentsRedirectEnabled(ctx, !PrefsManager.isRecentsRedirectEnabled(ctx)); act?.recreate() })
                }
                if (info.title == "Applications") {
                    addExtra(section, Action(
                        { "Noms sous les icônes : " + if (PrefsManager.isHideAppNames(ctx)) "Masqués" else "Affichés" },
                        "Le nom de chaque application dans la grille") {
                        PrefsManager.setHideAppNames(ctx, !PrefsManager.isHideAppNames(ctx)); act?.recreate() })
                }
                if (index == categories.lastIndex) {
                    others.forEach { addRow(section, it as TextView) }
                }
            }
        }

        for ((view, action) in extras) view.text = action.label()
        (column.findViewWithTag<TextView>("title"))?.apply {
            setTextColor(palette.textPrimary)
            typeface = palette.typeface
            letterSpacing = palette.letterSpacingExtra
            textSize = 27f * palette.fontScale
            visibility = if (PrefsManager.isImmersiveFullscreen(ctx)) View.GONE else View.VISIBLE
        }
        (column.findViewWithTag<EditText>("search"))?.apply {
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textMuted)
            typeface = palette.typeface
            letterSpacing = palette.letterSpacingExtra
            textSize = (TypeScale.BODY + 1f) * palette.fontScale
            background = rounded(palette.surface, 16)
        }
        val pillBg = if (palette.isEInkMax) {
            if (palette.isDark) Color.parseColor("#2A2A2A") else Color.parseColor("#E8E8E8")
        } else {
            Color.argb(40, Color.red(palette.accent), Color.green(palette.accent), Color.blue(palette.accent))
        }
        val pillText = if (palette.isEInkMax) palette.textPrimary else palette.accent
        val dividerColor = Color.argb(110, Color.red(palette.border),
            Color.green(palette.border), Color.blue(palette.border))
        val onWords = listOf("Activé", "Activée", "Activés", "Ajoutée", "Affiché", "Affichée",
            "Affichés", "Fenêtres E-Ink", "Oui")
        val offWords = listOf("Désactivé", "Désactivée", "Désactivés", "Retirée", "Masqué",
            "Masquée", "Masqués", "Multitâche système", "Non")
        for (section in sections) {
            section.label.apply {
                setTextColor(palette.textSecondary)
                typeface = palette.typeface
                letterSpacing = palette.letterSpacingExtra
                textSize = 15f * palette.fontScale
            }
            section.card.background = rounded(palette.surface, 24)
            for (row in section.rows) {
                val raw = row.source.text.toString().trim()
                val isHint = row.source.id == R.id.tvEInkSystemHint
                when {
                    isHint -> { row.name = raw; row.value = null }
                    raw.contains(": ") -> {
                        row.name = raw.substringBefore(": ").trim().removeSuffix("›").trim()
                        row.value = raw.substringAfter(": ").trim().removeSuffix("›").trim()
                    }
                    raw == row.name -> Unit // déjà rendu, valeur gardée
                    else -> { row.name = raw.removeSuffix("›").trim(); row.value = null }
                }
                row.source.apply {
                    text = row.name
                    setTextColor(if (isHint) palette.textSecondary else palette.textPrimary)
                    typeface = palette.typeface
                    letterSpacing = palette.letterSpacingExtra
                    textSize = (if (isHint) TypeScale.BODY else 16f) * palette.fontScale
                    background = null
                    setCompoundDrawablesWithIntrinsicBounds(null, null, null, null)
                    setPadding(0, 0, 0, 0)
                }
                val descText = if (isHint) null else row.extraDesc ?: descriptions[row.source.id]
                row.desc.apply {
                    text = descText
                    visibility = if (descText.isNullOrEmpty()) View.GONE else View.VISIBLE
                    setTextColor(palette.textMuted)
                    typeface = palette.typeface
                    letterSpacing = palette.letterSpacingExtra
                    textSize = TypeScale.BODY * palette.fontScale
                }
                val value = row.value
                val isOn = value != null && onWords.any { value.startsWith(it) }
                val isOff = value != null && offWords.any { value.startsWith(it) }
                if (!isHint && (isOn || isOff) && row.source.id !in noSwitchIds) {
                    row.pill.visibility = View.GONE
                    row.switch.visibility = View.VISIBLE
                    row.switch.setImageDrawable(meegoSwitch(ctx, isOn, palette))
                } else if (!isHint && value != null) {
                    row.switch.visibility = View.GONE
                    row.pill.visibility = View.VISIBLE
                    row.pill.apply {
                        text = value.substringBefore(" (")
                        maxWidth = px(150)
                        maxLines = 2
                        setTextColor(pillText)
                        typeface = palette.typefaceBold
                        letterSpacing = palette.letterSpacingExtra
                        textSize = TypeScale.CONTROL * palette.fontScale
                        setPadding(px(13), px(7), px(13), px(7))
                        background = rounded(pillBg, 11)
                    }
                } else if (!isHint && row.source.isClickable) {
                    row.switch.visibility = View.GONE
                    row.pill.visibility = View.VISIBLE
                    row.pill.apply {
                        text = "›"
                        maxWidth = px(150)
                        maxLines = 1
                        setTextColor(palette.textMuted)
                        typeface = palette.typeface
                        letterSpacing = palette.letterSpacingExtra
                        textSize = TypeScale.GLYPH * palette.fontScale
                        setPadding(px(6), px(2), px(2), px(2))
                        background = null
                    }
                } else {
                    row.switch.visibility = View.GONE
                    row.pill.visibility = View.GONE
                }
                row.divider.setBackgroundColor(dividerColor)
            }
        }
        refreshVisibility()
    }

    private fun refreshVisibility() {
        for (section in sections) {
            val sectionMatches = query.isEmpty() ||
                section.info.title.lowercase().contains(query)
            var anyVisible = false
            for (row in section.rows) {
                val haystack = (row.name + " " + (row.value ?: "") + " " +
                    (row.desc.text?.toString() ?: "")).lowercase()
                val show = sectionMatches || haystack.contains(query)
                row.box.visibility = if (show) View.VISIBLE else View.GONE
                if (show) anyVisible = true
            }
            val visibleRows = section.rows.filter { it.box.visibility == View.VISIBLE }
            for (row in section.rows) {
                row.divider.visibility =
                    if (row in visibleRows && row !== visibleRows.lastOrNull()) View.VISIBLE else View.GONE
            }
            section.label.visibility = if (anyVisible) View.VISIBLE else View.GONE
            section.card.visibility = if (anyVisible) View.VISIBLE else View.GONE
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
        paint.color = when {
            palette.isEInkMax && on -> palette.textPrimary
            palette.isEInkMax -> palette.textMuted
            on -> Color.parseColor("#0A84FF")
            else -> Color.parseColor("#3A3F46")
        }
        canvas.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), h / 2f, h / 2f, paint)
        paint.color = if (palette.isEInkMax) palette.bg else Color.WHITE
        val r = h / 2f - 3f * d
        val cx = if (on) w - h / 2f else h / 2f
        canvas.drawCircle(cx, h / 2f, r, paint)
        return android.graphics.drawable.BitmapDrawable(ctx.resources, bmp)
    }
}
