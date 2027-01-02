package com.amiigo.harmattan

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Home settings: permissions, appearance, apps, the switcher, feed sources. Harmattan-styled. */
class SettingsActivity : Activity() {
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private var settingsRoot: View? = null
    /** The sheet's fixed top: the header strip and the panel's preview. */
    private var pinned: LinearLayout? = null
    private var appsPreview: HomePreview? = null
    private var recentsPreview: RecentsPreview? = null
    private var todayPreview: TodayPreview? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        N9.init(this)
        Apps.init(this)
        EventStore.init(this)
        Weather.init(this)
        TodayExtras.init(this)
        scroll = ScrollView(this).apply { setBackgroundColor(MeegoTheme.surface(this@SettingsActivity)); isFillViewport = true }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(N9.ipx(16), N9.ipx(24), N9.ipx(16), N9.ipx(24)) }
        scroll.addView(list)
        if (panel == null) {
            settingsRoot = scroll
            setContentView(scroll)
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom); insets
            }
        } else {
            // The Customize sheet: Done floats at the bottom over a dark gradient, as Back to top does.
            val frame = android.widget.FrameLayout(this).apply { setBackgroundColor(MeegoTheme.surface(this@SettingsActivity)) }
            settingsRoot = frame
            val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            pinned = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(N9.ipx(16), 0, N9.ipx(16), 0)
                clipToPadding = false; clipChildren = false
            }
            column.addView(pinned, LinearLayout.LayoutParams(-1, -2))
            column.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            frame.addView(column, android.widget.FrameLayout.LayoutParams(-1, -1))
            val done = BackToTopButton(this, getString(R.string.done)) { closeSheet() }
            frame.addView(done, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            done.show(true)
            setContentView(frame)
            frame.setOnApplyWindowInsetsListener { _, insets ->
                @Suppress("DEPRECATION")
                column.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, 0)
                @Suppress("DEPRECATION")
                done.bottomInset = insets.systemWindowInsetBottom
                insets
            }
        }
        SystemRecents.onPermissionResult { runOnUiThread { build(); Apps.refreshSystemRecents() } }
    }

    // Source names and icons arrive when the feed has been read; show them when they do.
    private var resumed = false
    private val feedChanged: () -> Unit = { if (resumed && !EventStore.refreshing) build() }

    override fun onResume() {
        super.onResume()
        resumed = true
        EventStore.addListener(feedChanged)
        build()
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        EventStore.removeListener(feedChanged)
    }

    // ---- building blocks ----

    /** Interface in the phone's language: French labels when the phone is in French. */
    private val french: Boolean get() = java.util.Locale.getDefault().language == "fr"
    private fun t(en: String, fr: String): String = if (french) fr else en

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false, light: Boolean = false) = TextView(this).apply {
        text = s
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, N9.px(size))
        typeface = if (bold) N9.bold else if (light) N9.light else N9.regular
    }

    // N9 Settings (duicontrolpanel) look: CommonHeaderInverted page title, CommonGroupHeaderInverted
    // headers (grey bold 18, line to their left), list items of SIZE_LIST 8mm with CommonTitleInverted
    // (bold 26 white) and CommonSubTitleInverted (light 22 #C8C8C8), the 6.4mm settings icons, the
    // drill-down arrow, the meegotouch switch, and the 10% white pressed highlight.
    /** Landscape: settings are a readable centred column (720 N9 px), not full-width rows. */
    private val indent get() = N9.ipx(maxOf(16f, (N9.widthN9 - N9.contentWidthN9()) / 2f + 16f))

    private fun pressedBg() = android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), android.graphics.drawable.ColorDrawable(0x1AFFFFFF))
        addState(intArrayOf(), android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
    }

    /** Flux que le menu doit montrer après un ajout depuis la recherche. */
    private var highlightedFeedUrl: String? = null

    /**
     * Sous-menu ouvert dans le menu Feed : null = menu principal, sinon
     * "rss", "apps", "content", "sport" ou "order". Les flux RSS et les
     * notifications des applications ne sont jamais mélangés dans une même
     * liste : chacun a son sous-menu.
     */
    private var feedPage: String? = null

    /** Folder manager opened from Applications options, and the folder being edited. */
    private var foldersPage = false
    private var editingFolderId: String? = null

    /** Dedicated-icon manager opened from Applications options, and the icon being assigned. */
    private var dedicatedIconsPage = false
    private var editingDedicatedIcon: String? = null

    /** Dock app chooser opened from Applications options. */
    private var dockPage = false

    /** Theme chooser opened from Appearance, and its cover/image search. */
    private var themePage = false
    private var themeSearchPage = false
    private var themeKind = MeegoTheme.KIND_FILM
    private var themeQuery = ""
    private var themeResults: List<MeegoTheme.Result> = emptyList()
    private var themeSearching = false
    private var themeSearchError: String? = null
    private var pickingThemeImage = false
    private val themeThumbs = HashMap<String, android.graphics.Bitmap>()
    private var themePreviewStamp = -1L
    private var themePreviewBmp: android.graphics.Bitmap? = null

    private fun feedMenuTitle(): String = when (feedPage) {
        "rss" -> "Flux RSS et podcasts"
        "apps" -> "Notifications des applications"
        "content" -> "Contenu du feed"
        "sport" -> "Sport en direct (ESPN)"
        "order" -> "Ordre du feed"
        else -> getString(R.string.feeds)
    }

    private fun openFeedPage(to: String?) {
        feedPage = to
        build()
        scroll.post { scroll.scrollTo(0, 0) }
    }

    /**
     * Le logo MeeGo de la capture : « Mee » en noir, « Go » en magenta, sur
     * une plaque blanche (le noir resterait invisible sur le fond noir).
     */
    private fun meegoLogo(textSize: Float = 54f): View {
        val label = TextView(this).apply {
            val word = android.text.SpannableString("MeeGo")
            word.setSpan(android.text.style.ForegroundColorSpan(Color.BLACK), 0, 3,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            // Matrix theme: "Go" goes green instead of magenta (noir, blanc, vert).
            word.setSpan(android.text.style.ForegroundColorSpan(
                if (MeegoTheme.isMatrix(this@SettingsActivity)) MeegoTheme.MATRIX_ACCENT2 else 0xFFE6007E.toInt()), 3, 5,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text = word
            gravity = Gravity.CENTER
            typeface = N9.bold
            setTextSize(TypedValue.COMPLEX_UNIT_PX, N9.px(textSize))
            includeFontPadding = false
            contentDescription = "MeeGo"
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(N9.ipx(18), N9.ipx(10), N9.ipx(18), N9.ipx(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = N9.px(14f)
            }
            addView(label)
        }
    }

    private fun feedRowBackground(url: String): android.graphics.drawable.Drawable =
        if (url == highlightedFeedUrl)
            android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed),
                    android.graphics.drawable.ColorDrawable(0x552E7D32))
                addState(intArrayOf(), android.graphics.drawable.ColorDrawable(0x332E7D32))
            }
        else pressedBg()

    /** Fait défiler le menu jusqu'au flux ajouté, une fois la liste reconstruite. */
    private fun revealHighlightedFeedRow(url: String, row: View) {
        if (url != highlightedFeedUrl) return
        row.postDelayed({
            if (url != highlightedFeedUrl) return@postDelayed
            scroll.smoothScrollTo(0, maxOf(0, row.top - N9.ipx(90)))
            highlightedFeedUrl = null
        }, 120)
    }

    /** Ouvre le menu Feed et y montre le flux ajouté ou déjà présent. */
    private fun showFeedInMenu(url: String) {
        highlightedFeedUrl = url
        feedPage = "rss"
        if (panel != null) intent?.putExtra(EXTRA_PANEL, "feed")
        else page = "Feed"
        build()
    }

    /** Rows span the full width (the list itself is indented). */
    private fun fullWidth(h: Int = -2) = LinearLayout.LayoutParams(-1, h).apply { leftMargin = -indent; rightMargin = -indent }

    private fun header(s: String) {
        list.addView(text(s, 32f, Color.WHITE, light = true).apply { setPadding(0, N9.ipx(8), 0, N9.ipx(8)) })
        list.addView(divider(), fullWidth(N9.ipx(2)))
    }

    private fun divider() = View(this).apply {
        background = android.graphics.drawable.BitmapDrawable(resources, N9.bitmap(this@SettingsActivity, R.drawable.n9_groupheader)).apply {
            setTileModeX(android.graphics.Shader.TileMode.REPEAT)
        }
    }

    /** A separator; [labelled] shows its name (only "System" does). */
    private fun group(s: String, labelled: Boolean = false) {
        lastRow = null
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = N9.ipx(40)
            setPadding(0, N9.ipx(10), 0, 0)
        }
        row.addView(divider(), LinearLayout.LayoutParams(0, N9.ipx(2), 1f))
        if (labelled) row.addView(text(s, 18f, 0xFF707070.toInt(), bold = true), LinearLayout.LayoutParams(-2, -2).apply { marginStart = N9.ipx(12) })
        list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = N9.ipx(6) })
    }

    /** The last row's title and where an "i" goes in it, for [note]. */
    private var lastRow: LinearLayout? = null
    private var lastTitle = ""
    private var lastInfoAt = 0

    private fun remember(row: LinearLayout, title: String, infoAt: Int) { lastRow = row; lastTitle = title; lastInfoAt = infoAt }

    /** A description: an "i" on the row above (as N9 Settings did), opening the text. */
    private fun note(s: String) {
        val row = lastRow
        if (row == null) {
            list.addView(text(s, 20f, 0xFF8C8C8C.toInt(), light = true).apply { setPadding(0, N9.ipx(4), 0, N9.ipx(12)) })
            return
        }
        lastRow = null
        val title = lastTitle
        row.addView(infoButton(title, s), lastInfoAt.coerceAtMost(row.childCount), LinearLayout.LayoutParams(N9.ipx(44), N9.ipx(44)).apply { marginStart = N9.ipx(4) })
    }

    private fun infoButton(title: String, s: String) = android.widget.ImageView(this).apply {
        setImageBitmap(N9.bitmap(this@SettingsActivity, R.drawable.n9_info))
        scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
        setPadding(N9.ipx(6), N9.ipx(6), N9.ipx(6), N9.ipx(6))
        background = pressedBg()
        setOnClickListener { dialog().setTitle(title).setMessage(s).setPositiveButton(android.R.string.ok, null).show() }
    }

    /** A list item: optional settings icon, title and subtitle, and the drill-down arrow when it opens something. */
    private fun item(title: String, value: String?, icon: Int = 0, drill: Boolean = true, onClick: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = N9.ipx(80)
            setPadding(indent, N9.ipx(8), indent, N9.ipx(8))
            background = pressedBg()
            setOnClickListener { onClick() }
        }
        if (icon != 0) row.addView(android.widget.ImageView(this).apply { setImageBitmap(N9.bitmap(this@SettingsActivity, icon)) },
            LinearLayout.LayoutParams(N9.ipx(64), N9.ipx(64)).apply { marginEnd = N9.ipx(16) })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(title, 26f, Color.WHITE, bold = true))
        val long = value != null && value.length > 42
        if (value != null && !long) texts.addView(text(value, 22f, N9.COLOR_INVERTED_SECONDARY_FOREGROUND, light = true))
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        remember(row, title, row.childCount)
        if (long) note(value!!)
        if (drill) row.addView(android.widget.ImageView(this).apply { setImageBitmap(N9.bitmap(this@SettingsActivity, R.drawable.n9_drilldown)) },
            LinearLayout.LayoutParams(N9.ipx(32), N9.ipx(32)).apply { marginStart = N9.ipx(8) })
        list.addView(row, fullWidth())
    }

    /** A list item with the N9 switch on its right. */
    private fun switchItem(title: String, value: String?, on: Boolean, toggle: (Boolean) -> Unit) {
        val sw = N9Switch(this, on) { v -> toggle(v); build() }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = N9.ipx(80)
            setPadding(indent, N9.ipx(8), indent, N9.ipx(8))
            background = pressedBg()
            setOnClickListener { sw.flip() }
        }
        row.addView(text(title, 26f, Color.WHITE, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(sw, LinearLayout.LayoutParams(N9.ipx(66), N9.ipx(42)).apply { marginStart = N9.ipx(12) })
        list.addView(row, fullWidth())
        remember(row, title, 1)
        if (value != null) note(value)
    }

    private fun dialog() = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    private fun label(s: String) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, N9.ipx(16), 0, N9.ipx(6)) }
        row.addView(text(s, 26f, Color.WHITE, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        list.addView(row)
        remember(row, s, 1)
    }

    private fun sideways(v: View) = list.addView(android.widget.HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        addView(v)
    })

    // Previews of icon options, made off the main thread and kept while settings is open.
    private val previews = HashMap<String, android.graphics.Bitmap>()
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun fillChoices(strip: ChoiceStrip, samples: List<AppEntry>, styleOf: (Choice) -> String, shapeOf: (Choice) -> String) {
        val size = N9.ipx(56)
        for (ch in strip.choices) {
            val style = styleOf(ch); val shape = shapeOf(ch)
            val keys = samples.map { "$style|$shape|${it.key}" }
            if (keys.all { it in previews }) { ch.icons = keys.map { previews.getValue(it) }; continue }
            worker.execute {
                val icons = samples.mapIndexed { i, e -> synchronized(previews) { previews[keys[i]] } ?: Apps.previewIcon(e, style, shape, size).also { b -> synchronized(previews) { previews[keys[i]] = b } } }
                runOnUiThread { ch.icons = icons; strip.invalidate() }
            }
        }
    }

    private fun closeTo(list: List<Float>, v: Float) = list.indexOfFirst { kotlin.math.abs(it - v) < 0.01f }

    private val panelSizes = listOf(0.8f, 0.9f, 1f, 1.1f, 1.2f, 1.3f)

    /** A panel's size (1 = the N9's); applied when home is next shown. */
    private fun sizeSlider(key: String, current: Float, glyph: StepSlider.Glyph, onMove: (Float) -> Unit = {}) {
        list.addView(StepSlider(this, panelSizes.size, closeTo(panelSizes, current).let { if (it < 0) 2 else it }, glyph,
            onMove = { i -> onMove(panelSizes[i]) }, onPick = { i -> Apps.setPanelScale(key, panelSizes[i]) }))
    }

    /** Appearance: a picture of the Applications view, with each option shown as it will look. */
    private fun appearance() {
        val preview = appsPreview
        label(t("Scaling", "Échelle"))
        sizeSlider("scale_apps", Apps.appsScale, StepSlider.Glyph.ICON) { preview?.uiScale = it }

        label(t("Text size", "Taille du texte"))
        val texts = listOf(0.7f, 0.8f, 0.9f, 1f, 1.1f, 1.2f, 1.3f)
        list.addView(StepSlider(this, texts.size, closeTo(texts, Apps.textScale).let { if (it < 0) 3 else it }, StepSlider.Glyph.TEXT,
            onMove = { i -> preview?.textScale = texts[i] }, onPick = { i -> Apps.setTextScale(texts[i]) }))

        label(t("Icon size", "Taille des icônes"))
        val sizes = listOf(0.7f, 0.8f, 0.9f, 1f, 1.1f, 1.2f, 1.3f)
        list.addView(StepSlider(this, sizes.size, closeTo(sizes, Apps.iconScale).let { if (it < 0) 3 else it }, StepSlider.Glyph.ICON,
            onMove = { i -> preview?.iconScale = sizes[i] },
            onPick = { i ->
                // Rebuilding every icon takes a moment: only once the finger lets go.
                Apps.setIconScale(sizes[i])
                preview?.icons = Apps.visibleAll().take(28).map { it.icon to it.label }; preview?.badges = Apps.visibleAll().take(28).map { EventStore.badgeCounts[it.pkg] ?: 0 }
            }))

        // Icons, then their shape: camera-scene style grids, each tile showing the icon it gives.
        val sample = Apps.visibleAll().firstOrNull { Apps.roleOf(it.pkg) == "telephony" } ?: Apps.visibleAll().firstOrNull { !Apps.isSearch(it) }
        // Shapes shown on an ordinary app (N9 artwork keeps the N9 squircle in some shapes).
        val shapeSample = Apps.visibleAll().firstOrNull { Apps.roleOf(it.pkg) == null && !Apps.isSearch(it) } ?: sample
        val tileIcon = N9.ipx(46f)
        label(t("Icons", "Icônes"))
        val packs = IconPacks.installed(this)
        val styles = listOf(Apps.STYLE_N9 to "N9", Apps.STYLE_APP to t("App icons", "Icônes des applications")) + packs.map { it.pkg to it.label }
        val styleGrid = IconChoices(this, styles.map { it.second }, styles.indexOfFirst { it.first == Apps.iconStyle }.coerceAtLeast(0)) { i ->
            Apps.setIconStyle(styles[i].first)
            refreshAppsPreview()
        }
        list.addView(styleGrid, LinearLayout.LayoutParams(-1, -2).apply { topMargin = N9.ipx(6) })
        label(t("Icon shape", "Forme des icônes"))
        val shapes = Apps.SHAPES.entries.toList()
        val shapeName = { key: String, en: String -> if (!french) en else when (key) {
            Apps.SHAPE_CIRCLE -> "Cercle"; Apps.SHAPE_ROUNDED -> "Arrondie"; Apps.SHAPE_SQUARE -> "Carrée"
            Apps.SHAPE_TEARDROP -> "Goutte"; Apps.SHAPE_ORIGINAL -> "Celle de l’application"; else -> en } }
        lateinit var shapeGrid: IconChoices
        shapeGrid = IconChoices(this, shapes.map { shapeName(it.key, it.value) }, shapes.indexOfFirst { it.key == Apps.iconShape }.coerceAtLeast(0)) { i ->
            Apps.setIconShape(shapes[i].key)
            refreshAppsPreview()
            // The style tiles show icons in the new shape.
            sample?.let { e -> worker.execute {
                val bs = styles.map { Apps.previewIcon(e, it.first, shapes[i].key, tileIcon) }
                runOnUiThread { bs.forEachIndexed { j, b -> styleGrid.setIcon(j, b) } }
            } }
        }
        list.addView(shapeGrid, LinearLayout.LayoutParams(-1, -2).apply { topMargin = N9.ipx(6) })
        sample?.let { e -> worker.execute {
            val style = Apps.iconStyle; val shape = Apps.iconShape
            val bs = styles.map { Apps.previewIcon(e, it.first, shape, tileIcon) }
            val ss = shapes.map { Apps.previewIcon(shapeSample ?: e, style, it.key, tileIcon) }
            runOnUiThread { bs.forEachIndexed { j, b -> styleGrid.setIcon(j, b) }; ss.forEachIndexed { j, b -> shapeGrid.setIcon(j, b) } }
        } }
    }

    override fun onDestroy() {
        super.onDestroy()
        worker.shutdownNow()
    }

    private fun pct(f: Float) = "${(f * 100).toInt()}%"

    // ---- the page ----

    /** The page shown: null for the main list, else a section's name. */
    private var page: String? = null

    /** Opened from Home settings' Customize: the settings for one panel, as a sheet. */
    private val panel: String? get() = intent?.getStringExtra(EXTRA_PANEL)

    /** MSheet header: the view-header strip (72px), the title, and Done. */
    private fun sheetHeader(title: String) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(indent, 0, indent, 0)
            background = NineSlice(N9.bitmap(this@SettingsActivity, R.drawable.n9_view_header), 8, 8, 8, 8)
        }
        bar.addView(text(title, 32f, Color.WHITE, light = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END },
            LinearLayout.LayoutParams(0, -2, 1f))
        val into = pinned ?: list
        into.addView(bar, LinearLayout.LayoutParams(-1, N9.ipx(72)).apply { leftMargin = -indent; rightMargin = -indent })
    }

    private fun closeSheet() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.hold, R.anim.sheet_out)
    }

    /** What each panel's Customize sheet holds. */
    private fun panelContent(p: String) {
        when (p) {
            "launcher" -> {
                appearance()
                group("Applications")
                applications()
            }
            "switcher" -> openApps()
            "feed" -> feed()
            "events" -> {
                today()
                // Settings for all three views.
                group("System", labelled = true)
                switchItem("System notifications", null, EventStore.showOngoing) { EventStore.setShowOngoing(it) }
                note("Show undismissable system notifications in Today, like charging, USB options and downloads.")
            }
        }
    }

    /** What pulling down at the top of a view does (camera-settings style buttons). */
    private fun pullDown() {
        val values = listOf(Apps.PULL_SEARCH, Apps.PULL_QUICK_SETTINGS, Apps.PULL_OFF)
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, N9.ipx(12), 0, N9.ipx(12)) }
        row.addView(text("Pull down", 26f, Color.WHITE, bold = true))
        row.addView(Segments(this, listOf("Search", "Quick settings", "Off"), values.indexOf(Apps.pullDown).coerceAtLeast(0), fit = true) { i ->
            Apps.setPullDown(values[i])
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = N9.ipx(10) })
        list.addView(row)
        lastRow = null
    }

    private fun panelTitle(p: String) = getString(R.string.customize) + " " + when (p) {
        "launcher" -> getString(R.string.panel_apps); "switcher" -> getString(R.string.panel_open); else -> getString(R.string.panel_today)
    }

    private class Section(val name: String, val icon: Int, val summary: () -> String, val content: () -> Unit)

    private val sections: List<Section> by lazy { listOf(
        Section("Permissions", R.drawable.n9_settings_passcode, { permissionsSummary() }) { permissions() },
        Section("Appearance", R.drawable.n9_settings_personalize, {
            t("Theme: ", "Thème : ") + MeegoTheme.summary(this) }) { appearancePage() },
        Section("Status bar", R.drawable.n9_settings_battery, { if (Apps.systemStatusBar) "Android's status bar" else "N9 status bar" }) { statusBar() },
        Section("Applications", R.drawable.n9_settings_applications, {
            val n = Apps.hidden.count { k -> Apps.installed.any { it.key == k } }
            if (n == 0) t("No hidden apps", "Aucune application masquée") else t("$n hidden apps", "$n application(s) masquée(s)") }) { applications() },
        Section("Overview", R.drawable.n9_settings_overview, {
            if (SystemRecents.granted()) "Matches the system's recent apps" else "Follows the apps you open" }) { openApps() },
        Section("Today", R.drawable.n9_settings_time_date, {
            when (Weather.mode) { Weather.MODE_OFF -> "Notifications, weather off"; else -> "Notifications, weather" } }) { today() },
        Section("Feed", R.drawable.n9_settings_notification, {
            "${EventStore.enabledRssSources.size} flux RSS · ${EventStore.feedApps.size} applications" }) { feed() },
        Section("About", R.drawable.n9_settings_description, { "Version $version" }) { about() },
    ) }

    private fun sectionTitle(name: String): String = if (!french) name else when (name) {
        "Permissions" -> "Autorisations"; "Appearance" -> "Apparence"; "Status bar" -> "Barre de statut"
        "Applications" -> "Applications"; "Overview" -> "Aperçu"; "Today" -> "Aujourd’hui"
        "Feed" -> "Feed"; "About" -> "À propos"; else -> name
    }

    private fun permissionsSummary(): String {
        val isHome = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName == packageName
        return if (isHome && notificationsAllowed() && Apps.hasUsageAccess()) "All allowed" else "Some need your OK"
    }

    private fun notificationsAllowed(): Boolean = EventStore.notificationAccessGranted()

    /** Rotation keeps the open page/sub-menu; only the column width changes. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        N9.init(this)
        pinned?.setPadding(indent, 0, indent, 0)
        build()
    }

    private fun build() {
        val y = scroll.scrollY
        N9.init(this)
        settingsRoot?.setBackgroundColor(MeegoTheme.surface(this))
        scroll.setBackgroundColor(MeegoTheme.surface(this))
        list.removeAllViews()
        pinned?.setPadding(indent, 0, indent, 0)
        list.setPadding(indent, N9.ipx(24), indent, N9.ipx(24))
        val sheet = panel
        if (sheet != null) {
            list.setPadding(indent, N9.ipx(36), indent, N9.ipx(160))
            // Rows fade out as they scroll up under the preview, instead of being cut off.
            scroll.isVerticalFadingEdgeEnabled = true
            scroll.setFadingEdgeLength(N9.ipx(56))
            pinned?.removeAllViews()
            if (sheet == "feed") {
                // Feeds: its own page, a title and no preview.
                sheetHeader(feedMenuTitle())
                list.setPadding(indent, N9.ipx(12), indent, N9.ipx(160))
                panelContent(sheet)
                list.addView(View(this), LinearLayout.LayoutParams(1, N9.ipx(40)))
                scroll.post { scroll.scrollTo(0, y) }
                return
            }
            // The panel's preview, pinned under the header.
            val pv: View = when (sheet) {
                "launcher" -> HomePreview(this).apply {
                    uiScale = Apps.appsScale; iconScale = Apps.iconScale; textScale = Apps.textScale
                    icons = Apps.visibleAll().take(28).map { it.icon to it.label }; badges = Apps.visibleAll().take(28).map { EventStore.badgeCounts[it.pkg] ?: 0 }
                }.also { appsPreview = it }
                "switcher" -> RecentsPreview(this).also { recentsPreview = it }
                else -> TodayPreview(this).also { todayPreview = it }
            }
            pinned?.addView(pv, LinearLayout.LayoutParams(-1, -2).apply { leftMargin = -indent; rightMargin = -indent; bottomMargin = N9.ipx(12) })
            panelContent(sheet)
            list.addView(View(this), LinearLayout.LayoutParams(1, N9.ipx(40)))
            scroll.post { scroll.scrollTo(0, y) }
            return
        }
        val p = sections.firstOrNull { it.name == page }
        if (p == null) {
            header(getString(R.string.settings_name))
            list.addView(View(this), LinearLayout.LayoutParams(1, N9.ipx(8)))
            for (sec in sections) item(sectionTitle(sec.name), sec.summary(), sec.icon) { goTo(sec.name) }
        } else {
            header(when {
                p.name == "Feed" -> feedMenuTitle()
                p.name == "Appearance" && themeSearchPage -> t("Cover or theme by name", "Jaquette ou thème par nom")
                p.name == "Appearance" && themePage -> t("Theme", "Thème")
                else -> sectionTitle(p.name)
            })
            p.content()
        }
        list.addView(View(this), LinearLayout.LayoutParams(1, N9.ipx(40)))
        scroll.post { scroll.scrollTo(0, y) }
    }

    @Deprecated("Deprecated in Java")
    /**
     * Into a category ([to]) or back to the list (null): the page slides out and the next slides in
     * from the side it comes from (MApplicationPage navigation: 250ms outexpo).
     */
    private var paging = false
    private fun goTo(to: String?) {
        if (paging) return
        if (to == "Feed") feedPage = null
        if (to != "Appearance") { themePage = false; themeSearchPage = false }
        paging = true
        val forward = to != null
        val shift = scroll.width * 0.3f * (if (forward) 1f else -1f)
        scroll.animate().cancel()
        scroll.animate().translationX(-shift).alpha(0f).setDuration(120).setInterpolator(Ease.linear).withEndAction {
            page = to; build(); scroll.scrollTo(0, 0)
            scroll.translationX = shift
            scroll.animate().translationX(0f).alpha(1f).setDuration(250).setInterpolator(Ease.outExpo).withEndAction { paging = false }.start()
        }.start()
    }

    override fun onBackPressed() {
        if (themeSearchPage) { themeSearchPage = false; build(); scroll.post { scroll.scrollTo(0, 0) } }
        else if (themePage) { themePage = false; build(); scroll.post { scroll.scrollTo(0, 0) } }
        else if (editingDedicatedIcon != null) { editingDedicatedIcon = null; build() }
        else if (dedicatedIconsPage) { dedicatedIconsPage = false; build() }
        else if (dockPage) { dockPage = false; build() }
        else if (editingFolderId != null) { editingFolderId = null; build() }
        else if (foldersPage) { foldersPage = false; build() }
        else if (feedPage != null && (panel == "feed" || page == "Feed")) openFeedPage(null)
        else if (panel == "switcher" || page == "Overview") backFromOverview()
        else if (panel != null) closeSheet()
        else if (page != null) goTo(null)
        else @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun permissions() {
        val isHome = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName == packageName
        item("Default home app", if (isHome) "Meego Update" else "Not set — tap to choose") {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        item("Notifications, media and feed", if (notificationsAllowed()) "Allowed" else "Needed for the Today view — tap to allow") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        item("Usage access", if (Apps.hasUsageAccess()) "Allowed" else "Lets the switcher follow apps opened outside home") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    }

    private fun appearancePage() {
        if (themeSearchPage) { themeSearch(); return }
        if (themePage) { themeSettings(); return }
        item(t("Theme", "Thème"), MeegoTheme.summary(this), R.drawable.n9_settings_personalize) {
            themePage = true; build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        note(t("OLED black current wallpaper, Matrix code rain, a picture from the phone, or a film / series / music / game cover or phone wallpaper found by name. Colours follow the picture.",
            "Fond actuel noir OLED, pluie de code Matrix avec filtre noir blanc vert sur l’interface et les icônes, image du téléphone, ou jaquette de film, série, musique, jeu ou fond smartphone trouvé par nom. Les couleurs suivent l’image."))
        appearance()
        group("Gestures")
        switchItem("Double tap to sleep", "On an empty part of home or the status bar", Sleep.enabled(this)) { on ->
            Sleep.setEnabled(this, on)
            // Without Shizuku, the screen is turned off by Meego Update's accessibility service.
            if (on && !Sleep.ready(this)) {
                if (android.os.Build.VERSION.SDK_INT < 28) Toast.makeText(this, "Needs Shizuku on this Android version", Toast.LENGTH_LONG).show()
                else dialog().setTitle("Turn on the sleep service")
                    .setMessage("To turn the screen off, Meego Update needs its accessibility service (it doesn't read anything on screen). " +
                        "In the next screen, tap \"Meego Update: Active Frames and double tap\" and switch it on.")
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton("Open settings") { _, _ -> runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
                    .show()
            }
        }
        switchItem("Gesture pill", if (Apps.showGesturePill) "Shown at the bottom of home" else "Hidden; swiping up still works",
            Apps.showGesturePill) { Apps.setShowGesturePill(it) }
        if (Apps.showGesturePill) switchItem("Black bar behind the gesture pill", if (Apps.blackNavBar) "The pill sits on a black bar" else "The pill floats over home",
            Apps.blackNavBar) { Apps.setBlackNavBar(it) }
        pullDown()
        switchItem(t("Black search, results by the keyboard", "Recherche noire, résultats près du clavier"),
            t("Search opens black, best result just above the keyboard",
              "La recherche s’ouvre en noir, meilleur résultat juste au-dessus du clavier"),
            SearchOverlay.blackBottom(this)) { SearchOverlay.setBlackBottom(this, it) }
        switchItem("Scroll bars", "Shown while a view scrolls", Apps.showScrollbars) { Apps.setShowScrollbars(it) }
        group("IA locale")
        val aiModel = MeegoLlm.picked(this)
        item("Modèle IA", MeegoLlm.MODELS[aiModel][0] + " · " + MeegoLlm.size(aiModel) +
            if (MeegoLlm.ready(this)) " · téléchargé" else " · à télécharger depuis la recherche") {
            val advised = MeegoLlm.advised(this)
            val names = MeegoLlm.MODELS.indices.map { i ->
                val tags = buildList {
                    if (i == advised) add("conseillé pour ce téléphone")
                    if (i != advised && MeegoLlm.heavy(this@SettingsActivity, i)) add("lourd pour ce téléphone")
                    if (MeegoLlm.file(this@SettingsActivity, i).isFile) add("téléchargé")
                }
                MeegoLlm.MODELS[i][0] + " · " + MeegoLlm.size(i) +
                    if (tags.isEmpty()) "" else "\n" + tags.joinToString(" · ")
            }.toTypedArray()
            dialog().setTitle("Modèle IA locale")
                .setSingleChoiceItems(names, aiModel) { d, i ->
                    MeegoLlm.pick(this, i)
                    d.dismiss()
                    build()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        switchItem("Téléchargement du modèle en Wi-Fi seulement",
            "Le modèle se télécharge une fois depuis Hugging Face ; ensuite l'IA répond sur le téléphone, même en mode avion",
            MeegoLlm.wifiOnly(this)) { MeegoLlm.setWifiOnly(this, it) }
        item("Fenêtre de contexte", MeegoLlm.ctxSize(this).toString() + " tokens · plus grand = pièces jointes plus longues, plus de mémoire") {
            val sizes = arrayOf(2048, 4096, 8192)
            dialog().setTitle("Fenêtre de contexte IA")
                .setSingleChoiceItems(arrayOf("2048 tokens · léger", "4096 tokens · pièces jointes", "8192 tokens · gros ZIP, mémoire lourde"),
                    sizes.indexOf(MeegoLlm.ctxSize(this)).coerceAtLeast(0)) { d, i ->
                    MeegoLlm.setCtxSize(this, sizes[i])
                    d.dismiss()
                    build()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        switchItem("Pièces jointes dans la conversation IA",
            "Bouton Fichier : ZIP, code et texte lus sur le téléphone puis joints à la question",
            MeegoLlm.attachmentsEnabled(this)) { MeegoLlm.setAttachmentsEnabled(this, it) }
        switchItem("Lecture des captures d'écran (OCR)",
            "Le texte d'une capture jointe est lu hors ligne et envoyé au modèle",
            MeegoLlm.ocrEnabled(this)) { MeegoLlm.setOcrEnabled(this, it) }
        item("Effacer la conversation IA", "Historique gardé dans la recherche") {
            getSharedPreferences("home", MODE_PRIVATE).edit().remove("ai_history").apply()
            Toast.makeText(this, "Conversation IA effacée", Toast.LENGTH_SHORT).show()
        }
        if (MeegoLlm.ready(this)) item("Supprimer le modèle téléchargé",
            MeegoLlm.MODELS[aiModel][0] + " · " + MeegoLlm.size(aiModel) + " libérés") {
            dialog().setTitle("Supprimer le modèle ?")
                .setMessage("L'IA redemandera le téléchargement à la prochaine question.")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Supprimer") { _, _ ->
                    MeegoLlm.file(this, aiModel).delete()
                    build()
                }
                .show()
        }
        note("Dans la recherche, touche « Demander à l'IA » ou commence ta question par ? : la réponse arrive dans la feuille de recherche, conversation mémorisée, rien ne sort du téléphone. Bouton Fichier pour joindre un ZIP, du code ou une capture d'écran à ta question.")
    }


    // ---- Theme (Appearance → Theme) ----

    private fun themePreview(): android.graphics.Bitmap? {
        if (!Wallpaper.exists(this)) { themePreviewBmp = null; themePreviewStamp = -1L; return null }
        val stamp = Wallpaper.stamp(this)
        if (stamp != themePreviewStamp) {
            themePreviewStamp = stamp
            themePreviewBmp = Wallpaper.load(this)
        }
        return themePreviewBmp
    }

    private fun swatch(color: Int, labelText: String): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        }
        col.addView(View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(color)
                setStroke(N9.ipx(2), 0xFF555555.toInt())
            }
        }, LinearLayout.LayoutParams(N9.ipx(54), N9.ipx(54)))
        col.addView(text(labelText, 18f, N9.COLOR_INVERTED_SECONDARY_FOREGROUND, light = true).apply {
            gravity = Gravity.CENTER; setPadding(0, N9.ipx(4), 0, 0)
        })
        return col
    }

    private fun themeSettings() {
        item(t("‹ Appearance", "‹ Apparence"), null, drill = false) {
            themePage = false; build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        val mode = MeegoTheme.mode(this)
        if (mode == MeegoTheme.MODE_MATRIX) {
            label(MeegoTheme.name(this))
            val palette = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                setPadding(0, N9.ipx(6), 0, N9.ipx(10))
            }
            palette.addView(swatch(MeegoTheme.accent(this), "Accent"),
                LinearLayout.LayoutParams(0, -2, 1f))
            palette.addView(swatch(MeegoTheme.accent2(this), "Accent 2"),
                LinearLayout.LayoutParams(0, -2, 1f))
            palette.addView(swatch(MeegoTheme.surface(this), t("Background", "Fond")),
                LinearLayout.LayoutParams(0, -2, 1f))
            list.addView(palette)
            lastRow = null
            note(t("Code rain falling over pure black behind home; a black / white / green filter covers the interface and every icon — apps, folders, dock, feed, status bar. Darkness is in Today → Wallpaper.",
                "Pluie de code qui défile sur noir pur derrière l’accueil ; un filtre noir blanc vert couvre l’interface et toutes les icônes — applications, dossiers, dock, feed, barre de statut. L’obscurité est dans Aujourd’hui → Wallpaper."))
        }
        if (mode == MeegoTheme.MODE_IMAGE || mode == MeegoTheme.MODE_COVER) {
            themePreview()?.let { bmp ->
                list.addView(android.widget.ImageView(this).apply {
                    setImageBitmap(bmp)
                    // Whole picture, never cropped, as home shows it.
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    adjustViewBounds = true
                    setBackgroundColor(MeegoTheme.surface(this@SettingsActivity))
                    contentDescription = MeegoTheme.name(this@SettingsActivity)
                }, LinearLayout.LayoutParams(-1, N9.ipx(320)).apply {
                    topMargin = N9.ipx(8); bottomMargin = N9.ipx(8)
                })
            }
            label(MeegoTheme.name(this))
            val palette = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                setPadding(0, N9.ipx(6), 0, N9.ipx(10))
            }
            palette.addView(swatch(MeegoTheme.accent(this), "Accent"),
                LinearLayout.LayoutParams(0, -2, 1f))
            palette.addView(swatch(MeegoTheme.accent2(this), "Accent 2"),
                LinearLayout.LayoutParams(0, -2, 1f))
            palette.addView(swatch(MeegoTheme.surface(this), t("Background", "Fond")),
                LinearLayout.LayoutParams(0, -2, 1f))
            list.addView(palette)
            lastRow = null
            note(t("Buttons, switches, sliders and selections use these colours, taken from the picture.",
                "Boutons, interrupteurs, curseurs et sélections utilisent ces couleurs, prises dans l’image."))
        }
        group(t("Theme", "Thème"), labelled = true)
        item((if (mode == MeegoTheme.MODE_OLED) "✓ " else "") + "Noir OLED",
            t("Current wallpaper pure black", "Fond actuel noir pur")) {
            Thread {
                val ok = MeegoTheme.applyOled(this)
                runOnUiThread {
                    N9.init(this)
                    Toast.makeText(this,
                        if (ok) "Thème Noir OLED : fond actuel noir pur"
                        else "Thème Noir OLED appliqué dans Meego Update",
                        Toast.LENGTH_SHORT).show()
                    build()
                }
            }.start()
        }
        note(t("Checked on every Meego activation: if Android's wallpaper was changed elsewhere, pure black is put back (unless Multitâche noir is off).",
            "Vérifié à chaque activation de Meego : si le fond Android a été changé ailleurs, le noir pur est remis (sauf si Multitâche noir est coupé)."))
        item((if (mode == MeegoTheme.MODE_MATRIX) "✓ " else "") + "Matrix",
            t("Falling code rain over black, black / white / green filter on interface and icons",
                "Pluie de code défilante sur noir, filtre noir blanc vert sur l’interface et les icônes")) {
            Thread {
                val ok = MeegoTheme.applyMatrix(this)
                runOnUiThread {
                    N9.init(this)
                    Toast.makeText(this,
                        if (ok) "Thème Matrix : pluie de code défilante"
                        else "Thème Matrix appliqué dans Meego Update",
                        Toast.LENGTH_SHORT).show()
                    build()
                }
            }.start()
        }
        item((if (mode == MeegoTheme.MODE_IMAGE) "✓ " else "") +
            t("Picture from the phone", "Image du téléphone"),
            t("Choose a photo or picture", "Choisir une photo ou une image")) {
            pickWallpaper(fromTheme = true)
        }
        item((if (mode == MeegoTheme.MODE_COVER) "✓ " else "") +
            t("Cover or theme by name", "Jaquette ou thème par nom"),
            t("Film, series, music, game, image, phone wallpaper", "Film, série, musique, jeu, image, fond smartphone")) {
            themeSearchPage = true; build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        if (mode == MeegoTheme.MODE_IMAGE || mode == MeegoTheme.MODE_COVER) {
            item(t("Another picture", "Une autre image"), null) {
                if (mode == MeegoTheme.MODE_COVER) {
                    themeSearchPage = true; build(); scroll.post { scroll.scrollTo(0, 0) }
                } else pickWallpaper(fromTheme = true)
            }
            note(t("The picture is fitted to the screen without being cropped: it stays whole, centred over the theme background. Darkness, blur and parallax are in Today → Wallpaper. The phone's own wallpaper follows the theme (darkened), or the picture itself with Phone wallpaper too.",
                "L’image est adaptée à l’écran sans être coupée : elle reste entière, centrée sur le fond du thème. Obscurité, flou et parallaxe sont dans Aujourd’hui → Wallpaper. Le fond du téléphone suit le thème (assombri), ou l’image elle-même avec Phone wallpaper too."))
        }
    }

    private fun themeKindLabels() = listOf(
        MeegoTheme.KIND_FILM to "Film",
        MeegoTheme.KIND_SERIES to t("Series", "Série"),
        MeegoTheme.KIND_MUSIC to t("Music", "Musique"),
        MeegoTheme.KIND_GAME to t("Game", "Jeu"),
        MeegoTheme.KIND_IMAGE to "Image",
        MeegoTheme.KIND_WALLPAPER to t("Wallpaper", "Fond"),
    )

    private fun themeSearch() {
        item(t("‹ Theme", "‹ Thème"), null, drill = false) {
            themeSearchPage = false; build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        label(t("What are you looking for?", "Que cherches-tu ?"))
        val field = EditText(this).apply {
            setText(themeQuery)
            setSelection(text.length)
            hint = t("e.g. Breaking Bad, Daft Punk, Zelda, Marseille…",
                "Ex. Breaking Bad, Daft Punk, Zelda, Marseille…")
            setSingleLine(true)
            setTextColor(Color.BLACK)
            setHintTextColor(0xFF666666.toInt())
            typeface = N9.regular
            setTextSize(TypedValue.COMPLEX_UNIT_PX, N9.px(24f))
            setPadding(N9.ipx(16), N9.ipx(12), N9.ipx(16), N9.ipx(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE); cornerRadius = N9.px(10f)
            }
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, id, _ ->
                if (id == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                    themeQuery = text.toString(); runThemeSearch(); true
                } else false
            }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                    themeQuery = s?.toString().orEmpty()
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        list.addView(field, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = N9.ipx(6); bottomMargin = N9.ipx(12)
        })
        val kinds = themeKindLabels()
        list.addView(Segments(this, kinds.map { it.second },
            kinds.indexOfFirst { it.first == themeKind }.coerceAtLeast(0)) { i ->
            themeKind = kinds[i].first
            themeResults = emptyList(); themeSearchError = null
            build()
        }, LinearLayout.LayoutParams(-1, -2))
        aboutButton(t("Search", "Rechercher")) { runThemeSearch() }
        lastRow = null
        note(t("Every kind is searched, the chosen one first: film, series and music covers from iTunes, series posters from TVmaze, games from Steam, free images from Openverse / Wikimedia Commons. So Breaking Bad searched as Film still finds the series. Wallpaper searches only tall portrait pictures adapted to a phone screen, dimensions shown, so nothing is cropped. Tap a result to apply it; colours are taken from the picture.",
            "Tous les types sont cherchés, celui choisi en premier : jaquettes film, série et musique iTunes, affiches de séries TVmaze, jeux Steam, images libres Openverse / Wikimedia Commons. Breaking Bad cherché en Film trouve donc la série. Fond ne cherche que des images portrait hautes adaptées à un écran de smartphone, dimensions affichées, pour que rien ne soit coupé. Touche un résultat pour l’appliquer ; les couleurs sont prises dans l’image."))
        when {
            themeSearching -> label(t("Searching…", "Recherche…"))
            themeSearchError != null -> label(themeSearchError!!)
            themeResults.isNotEmpty() -> {
                group(t("Results", "Résultats"), labelled = true)
                for (r in themeResults) themeResultRow(r)
            }
        }
    }

    private fun themeResultRow(r: MeegoTheme.Result) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = N9.ipx(104)
            setPadding(indent, N9.ipx(8), indent, N9.ipx(8))
            background = pressedBg()
            setOnClickListener { applyThemeResult(r) }
        }
        val thumb = android.widget.ImageView(this).apply {
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(MeegoTheme.mix(MeegoTheme.surface(this@SettingsActivity), Color.WHITE, 0.10f))
            tag = r.thumbUrl
            contentDescription = r.title
        }
        themeThumbs[r.thumbUrl]?.let { thumb.setImageBitmap(it) } ?: worker.execute {
            val bmp = MeegoTheme.thumbnail(r.thumbUrl)
            if (bmp != null) {
                synchronized(themeThumbs) { themeThumbs[r.thumbUrl] = bmp }
                runOnUiThread { if (thumb.tag == r.thumbUrl) thumb.setImageBitmap(bmp) }
            }
        }
        row.addView(thumb, LinearLayout.LayoutParams(N9.ipx(64), N9.ipx(88)).apply {
            marginEnd = N9.ipx(16)
        })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(r.title, 25f, Color.WHITE, bold = true).apply {
            maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
        })
        val sub = listOf(r.subtitle, r.source).filter { it.isNotBlank() }.joinToString(" · ")
        if (sub.isNotBlank()) texts.addView(text(sub, 21f, N9.COLOR_INVERTED_SECONDARY_FOREGROUND, light = true).apply {
            maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        list.addView(row, fullWidth())
    }

    private fun runThemeSearch() {
        val q = themeQuery.trim()
        if (q.length < 2) {
            Toast.makeText(this, t("Type a name first", "Écris d’abord un nom"), Toast.LENGTH_SHORT).show()
            return
        }
        themeSearching = true
        themeResults = emptyList()
        themeSearchError = null
        build()
        val kind = themeKind
        Thread {
            val found = MeegoTheme.search(kind, q)
            runOnUiThread {
                themeSearching = false
                themeResults = found
                themeSearchError = if (found.isEmpty())
                    t("Nothing found for “$q” in any kind — check the spelling or try another name.",
                        "Rien trouvé pour « $q », tous types confondus — vérifie l’orthographe ou essaie un autre nom.")
                else null
                build()
            }
        }.start()
    }

    private fun applyThemeResult(r: MeegoTheme.Result) {
        Toast.makeText(this, t("Applying theme…", "Application du thème…"), Toast.LENGTH_SHORT).show()
        Thread {
            val ok = MeegoTheme.applyRemote(this, r)
            runOnUiThread {
                if (ok) {
                    N9.init(this)
                    themeSearchPage = false
                    themePage = true
                    Toast.makeText(this, "Thème « ${r.title} » appliqué, couleurs coordonnées",
                        Toast.LENGTH_SHORT).show()
                    scroll.post { scroll.scrollTo(0, 0) }
                } else {
                    Toast.makeText(this, t("Couldn't download that cover — try another result.",
                        "Jaquette impossible à télécharger — essaie un autre résultat."),
                        Toast.LENGTH_LONG).show()
                }
                build()
            }
        }.start()
    }

    private fun statusBar() {
        switchItem("N9 status bar", null, !Apps.systemStatusBar) { Apps.setSystemStatusBar(!it); todayPreview?.n9StatusBar = !Apps.systemStatusBar }
        if (!Apps.systemStatusBar) {
            label("Size")
            sizeSlider("scale_statusbar", Apps.statusBarScale, StepSlider.Glyph.TEXT) { todayPreview?.statusScale = it }
            switchItem("Network name", "Next to the signal bars", Apps.showOperator) { Apps.setShowOperator(it); todayPreview?.showOperator = it }
        }
    }

    /** The N9 text query for a new name; empty puts the app's own name back. */
    private fun renameApp(e: AppEntry) {
        val field = android.widget.EditText(this).apply {
            setText(e.label); setSelection(text.length); isSingleLine = true
            setTextColor(Color.WHITE); typeface = N9.regular
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, N9.px(24f))
        }
        val box = android.widget.FrameLayout(this).apply { setPadding(N9.ipx(20), N9.ipx(8), N9.ipx(20), 0); addView(field) }
        dialog().setTitle(t("Rename ${e.label}", "Renommer ${e.label}")).setView(box)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(t("Original name", "Nom d’origine")) { _, _ -> Apps.setLabel(e.key, null); build(); refreshAppsPreview() }
            .setPositiveButton(android.R.string.ok) { _, _ -> Apps.setLabel(e.key, field.text.toString()); build(); refreshAppsPreview() }
            .show().also { field.requestFocus(); it.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE) }
    }

    private fun startBackup() {
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json").putExtra(Intent.EXTRA_TITLE, Backup.suggestedName()), REQ_BACKUP) }
    }

    private fun startRestore() {
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*"), REQ_RESTORE) }
    }

    // ---- About (as the N9's software update page) ----

    private val version: String get() = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "?"

    private fun about() {
        // The app's icon and name, as the N9 showed the system's.
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, N9.ipx(16), 0, N9.ipx(12)) }
        head.addView(meegoLogo(46f), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = N9.ipx(16) })
        head.addView(text("Update", 32f, Color.WHITE))
        list.addView(head)
        list.addView(text("Version: $version", 26f, Color.WHITE).apply { setPadding(0, N9.ipx(4), 0, N9.ipx(20)) })
        // Buttons, as the N9's Create backup / Update device software.
        aboutButton("Create backup") { startBackup() }
        aboutButton("Restore backup") { startRestore() }
        aboutButton("Check for updates") { checkForUpdate() }
        aboutButton("Take the tour") { HomeActivity.pendingTour = true; startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)); finish() }
        // Release notes: the changelog that shipped with this version.
        list.addView(text("Version $version release notes:", 26f, Color.WHITE).apply { setPadding(0, N9.ipx(28), 0, N9.ipx(8)) })
        val notes = runCatching { assets.open("CHANGELOG.md").bufferedReader().readText() }.getOrDefault("")
        for (raw in notes.lines()) {
            val l = raw.trimEnd()
            if (l.isBlank() || l.startsWith("# ")) continue
            val plain = l.replace("**", "").replace("`", "")
            when {
                l.startsWith("## ") -> list.addView(text(plain.removePrefix("## "), 24f, Color.WHITE, bold = true).apply { setPadding(0, N9.ipx(16), 0, N9.ipx(4)) })
                l.startsWith("### ") -> list.addView(text(plain.removePrefix("### "), 22f, 0xFFA0A0A0.toInt(), bold = true).apply { setPadding(0, N9.ipx(14), 0, N9.ipx(4)) })
                l.startsWith("- ") -> list.addView(text("\u2022  " + plain.removePrefix("- "), 22f, 0xFFDDDDDD.toInt()).apply {
                    setPadding(N9.ipx(4), N9.ipx(3), 0, N9.ipx(3)) })
                else -> list.addView(text(plain, 22f, 0xFFDDDDDD.toInt()))
            }
        }
    }

    /** A wide N9 push button, centred (MButtonStyle on the inverted theme). */
    private fun aboutButton(label: String, onTap: () -> Unit) {
        val b = android.widget.TextView(this).apply {
            text = label; gravity = Gravity.CENTER; setTextColor(Color.WHITE); typeface = N9.bold
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, N9.px(22f))
            background = android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), Pill(Pill.Kind.PRESSED))
                addState(intArrayOf(), Pill(Pill.Kind.NORMAL))
            }
            isClickable = true
            setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); onTap() }
        }
        list.addView(b, LinearLayout.LayoutParams(N9.ipx(340), N9.ipx(52)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = N9.ipx(6); bottomMargin = N9.ipx(6) })
    }

    /** Check GitHub Releases and, if newer, download + install from here. See UpdateChecker. */
    private fun checkForUpdate() = UpdateChecker.check(this)

    private fun refreshAppsPreview() { appsPreview?.icons = Apps.visibleAll().take(28).map { it.icon to it.label }; appsPreview?.badges = Apps.visibleAll().take(28).map { EventStore.badgeCounts[it.pkg] ?: 0 } }

    private fun applications() {
        if (dockPage) { dockManager(); return }
        if (dedicatedIconsPage) { dedicatedIconManager(); return }
        if (foldersPage) { folderManager(); return }
        // Dedicated N9 icons (Video, Music, Mail, Gallery) given to chosen apps.
        item(t("Dedicated icons", "Icônes dédiées"),
            t("Video · Music · Mail · Gallery", "Vidéo · Musique · Mail · Galerie")) {
            dedicatedIconsPage = true; editingDedicatedIcon = null; build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        // The MeeGo dock (swipe down, then back): which apps it holds.
        item(t("Dock", "Dock"),
            if (Apps.dockIsCustom) t("${Apps.dockApps().size}/${Apps.DOCK_MAX} chosen apps", "${Apps.dockApps().size}/${Apps.DOCK_MAX} applications choisies")
            else t("Automatic — ${Apps.dockApps().size} apps", "Automatique — ${Apps.dockApps().size} applications")) {
            dockPage = true; build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        // Folders, and the one-shot smart sort into family folders.
        item(t("Folders", "Dossiers"),
            t("${Apps.folders().size} folder(s) — add apps with switches, or sort them smartly",
              "${Apps.folders().size} dossier(s) — ajoute les applications avec les interrupteurs, ou range-les en mode intelligent")) {
            foldersPage = true; editingFolderId = null; build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        // Professional (work profile) apps: on, or paused and out of the grid.
        if (Apps.hasWorkProfile()) {
            val proCount = Apps.installed.count { Apps.isWorkApp(it) }
            switchItem(t("Professional apps", "Applications professionnelles"),
                t("Off pauses the work profile (its apps stop running and notifying) and takes them out of Applications and search. On brings them back where they were.",
                  "Désactivées, le profil professionnel est mis en pause (ses applications ne tournent plus et ne notifient plus) et elles quittent Applications et la recherche. Réactivées, elles reviennent à leur place."),
                Apps.workAppsEnabled) { on ->
                val accepted = Apps.setWorkAppsEnabled(on)
                refreshAppsPreview()
                if (!accepted) Toast.makeText(this,
                    if (on) t("Android asks for your code to bring the work profile back", "Android demande ton code pour réactiver le profil professionnel")
                    else t("Android refused the pause: professional apps are only hidden here", "Android a refusé la pause : les applications professionnelles sont seulement masquées ici"),
                    Toast.LENGTH_LONG).show()
            }
            note(t("$proCount professional apps on this phone.", "$proCount applications professionnelles sur ce téléphone."))
        }
        val hiddenCount = Apps.hidden.count { k -> Apps.installed.any { it.key == k } }
        item(t("Hidden apps", "Applications masquées"),
            if (hiddenCount == 0) t("None — tap to choose apps to hide", "Aucune — touche pour choisir les applications à masquer")
            else t("$hiddenCount hidden — tap to change", "$hiddenCount masquée(s) — touche pour modifier")) {
            pickApps(this, t("Hidden apps", "Applications masquées"),
                t("tap apps to hide them from Applications", "touche les applications à masquer dans Applications"),
                Apps.installed.filter { it.pkg != packageName && (Apps.workAppsEnabled || !Apps.isWorkApp(it)) }
                    .sortedBy { it.label.lowercase() }, Apps.hidden,
                keyOf = { it.key }, dim = true) { Apps.setHidden(it); build() }
        }
        // Dots or counts for apps with notifications (the N9 had neither).
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, N9.ipx(12), 0, N9.ipx(12)) }
        row.addView(text(t("Notification badges", "Badges de notification"), 26f, Color.WHITE, bold = true))
        val modes = listOf(Apps.BADGES_OFF, Apps.BADGES_DOT, Apps.BADGES_COUNT)
        row.addView(Segments(this, listOf(t("Off", "Non"), t("Dot", "Point"), t("Count", "Nombre")), modes.indexOf(Apps.badges).coerceAtLeast(0), fit = true) { i ->
            Apps.setBadges(modes[i])
            appsPreview?.badgeMode = modes[i]
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = N9.ipx(10) })
        list.addView(row)
        lastRow = null
        if (!notificationsAllowed()) note(t("Badges need notification access (Permissions).", "Les badges demandent l’accès aux notifications (Autorisations)."))
        val renamed = Apps.installed.count { Apps.labelFor(it.key) != null }
        item(t("Rename apps", "Renommer les applications"),
            if (renamed == 0) t("Tap an app to give it your own name", "Touche une application pour lui donner ton nom")
            else t("$renamed renamed", "$renamed renommée(s)")) {
            pickApps(this, t("Rename apps", "Renommer les applications"),
                t("tap an app to rename it", "touche une application pour la renommer"),
                Apps.visibleAll().sortedBy { it.label.lowercase() }, emptySet(),
                keyOf = { it.key }, dim = false, one = { e -> renameApp(e) }) {}
        }
    }


    // ---- dedicated icons ----

    /** Who carries [role]'s dedicated icon now, for its row in the manager. */
    private fun dedicatedIconSummary(role: String): String {
        Apps.dedicatedIconApp(role)?.let { return it.label }
        if (Apps.dedicatedIconKey(role) != null)
            return t("Not found — automatic", "Introuvable — automatique")
        val holder = Apps.installed.firstOrNull { it.role == role }
        val holderName = holder?.label?.takeIf { it != Apps.roleName(role) }
        return if (holderName != null) t("Automatic — $holderName", "Automatique — $holderName")
            else t("Automatic", "Automatique")
    }

    /** Video, Music, Mail and Gallery: give each dedicated icon to the app you want. */
    private fun dedicatedIconManager() {
        val editing = editingDedicatedIcon
        if (editing != null) { dedicatedIconEditor(editing); return }
        item(t("‹ Applications", "‹ Applications"), null, drill = false) { dedicatedIconsPage = false; build() }
        label(t("Dedicated icons", "Icônes dédiées"))
        note(t("Give the Video, Music, Mail or Gallery icon to the app of your choice. " +
                "The app keeps its own name; only its icon changes.",
              "Donne l’icône Vidéo, Musique, Mail ou Galerie à l’application de ton choix. " +
                "L’application garde son nom ; seule son icône change."))
        for (role in Apps.DEDICATED_ICON_ROLES) {
            item(Apps.roleName(role) ?: role, dedicatedIconSummary(role), Apps.dedicatedIconResource(role)) {
                editingDedicatedIcon = role; build(); scroll.post { scroll.scrollTo(0, 0) }
            }
        }
        lastRow = null
        note(t("One app carries one dedicated icon at most. Choosing an app that already has one moves it. " +
                "Automatic gives the icon back to the usual app.",
              "Une application porte une seule icône dédiée à la fois. Choisir une application qui en a déjà une la déplace. " +
                "Automatique rend l’icône à l’application habituelle."))
    }

    /** One dedicated icon: Automatic, or any personal app from a searchable list. */
    private fun dedicatedIconEditor(role: String) {
        val iconName = Apps.roleName(role) ?: role
        item(t("‹ Dedicated icons", "‹ Icônes dédiées"), null, drill = false) { editingDedicatedIcon = null; build() }
        label(t("$iconName icon", "Icône $iconName"))
        note(t("Tap the app that should carry this icon — for example Melo for Music. It keeps its name. " +
                "The app that had the icon automatically gets its own icon back. Tap the chosen app again, " +
                "or Automatic, to undo.",
              "Touche l’application qui doit porter cette icône — par exemple Melo pour Musique. Elle garde son nom. " +
                "L’application qui avait l’icône automatiquement retrouve la sienne. Retouche l’application choisie, " +
                "ou Automatique, pour annuler."))
        fun choose(key: String?) {
            Apps.setDedicatedIcon(role, key)
            editingDedicatedIcon = null
            refreshAppsPreview(); build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        fun choiceRow(host: LinearLayout, icon: android.graphics.Bitmap, title: String, subtitle: String?, selected: Boolean, onTap: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                minimumHeight = N9.ipx(72); setPadding(indent, N9.ipx(6), indent, N9.ipx(6))
                background = pressedBg(); setOnClickListener { onTap() }
            }
            row.addView(android.widget.ImageView(this).apply { setImageBitmap(icon) },
                LinearLayout.LayoutParams(N9.ipx(52), N9.ipx(52)).apply { marginEnd = N9.ipx(14) })
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(text(title, 25f, Color.WHITE, bold = true).apply {
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            })
            if (subtitle != null) texts.addView(text(subtitle, 20f, N9.COLOR_INVERTED_SECONDARY_FOREGROUND, light = true).apply {
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            })
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            if (selected) row.addView(text("✓", 30f, MeegoTheme.accent(this), bold = true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(N9.ipx(66), -2).apply { marginStart = N9.ipx(12) })
            else row.addView(View(this), LinearLayout.LayoutParams(N9.ipx(66), 1).apply { marginStart = N9.ipx(12) })
            host.addView(row, LinearLayout.LayoutParams(-1, -2).apply { leftMargin = -indent; rightMargin = -indent })
        }
        choiceRow(list, N9.bitmap(this, Apps.dedicatedIconResource(role)), t("Automatic", "Automatique"),
            t("The usual app keeps this icon", "L’application habituelle garde cette icône"),
            Apps.dedicatedIconKey(role) == null) { choose(null) }
        val search = folderField("", t("Search an app", "Rechercher une application"))
        list.addView(search, LinearLayout.LayoutParams(-1, -2).apply { topMargin = N9.ipx(8); bottomMargin = N9.ipx(8) })
        lastRow = null
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list.addView(rows)
        fun render(query: String) {
            rows.removeAllViews()
            val q = query.trim().lowercase()
            val candidates = Apps.visibleAll()
                .filter { !Apps.isSearch(it) && !Apps.isWorkApp(it) && it.pkg != packageName }
                .filter { q.isEmpty() || q in it.label.lowercase() }
                .sortedBy { it.label.lowercase() }
            if (candidates.isEmpty()) rows.addView(text(t("No app found.", "Aucune application trouvée."), 22f, 0xFF8C8C8C.toInt(), light = true))
            for (e in candidates) {
                val selected = Apps.isDedicatedIconApp(role, e)
                val other = Apps.dedicatedIconRoleOf(e)?.takeIf { it != role }
                val subtitle = other?.let {
                    t("Carries the ${Apps.roleName(it)} icon — it will move here",
                      "Porte l’icône ${Apps.roleName(it)} — elle sera déplacée ici")
                }
                choiceRow(rows, e.icon, e.label, subtitle, selected) { choose(if (selected) null else e.key) }
            }
        }
        render("")
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { render(s?.toString().orEmpty()) }
        })
    }

    // ---- the MeeGo dock ----

    /** Choose the dock's apps with MeeGo switches (5 at most, in switch-on order). */
    private fun dockManager() {
        item(t("‹ Applications", "‹ Applications"), null, drill = false) { dockPage = false; build() }
        label(t("Dock", "Dock"))
        note(t("Swipe down, then back up (aller-retour) on home to bring the dock up at the bottom; " +
                "the same gesture, a swipe down on the dock, a tap outside it or Back sends it away. " +
                "Choose up to ${Apps.DOCK_MAX} apps; they appear in the order you switch them on " +
                "(switch one off and back on to move it to the end).",
              "Glisse vers le bas, puis reviens vers le haut (aller-retour) sur l’accueil pour faire monter le dock en bas ; " +
                "le même geste, un glisser vers le bas sur le dock, un toucher à côté ou Retour le renvoie. " +
                "Choisis jusqu’à ${Apps.DOCK_MAX} applications ; elles apparaissent dans l’ordre où tu les actives " +
                "(désactive puis réactive une application pour la mettre à la fin)."))
        item((if (Apps.dockIsCustom) "" else "✓ ") + t("Automatic dock", "Dock automatique"),
            t("Phone · Messages · Web · Mail · Camera", "Tél. · Messages · Web · Mail · Photo"),
            drill = false) {
            if (Apps.dockIsCustom) { Apps.resetDockApps(); build() }
        }
        val count = text("", 22f, N9.COLOR_INVERTED_SECONDARY_FOREGROUND, light = true)
        fun refreshCount() {
            val n = Apps.dockApps().size
            count.text = if (Apps.dockIsCustom)
                t("$n/${Apps.DOCK_MAX} apps in the dock.", "$n/${Apps.DOCK_MAX} applications dans le dock.")
            else t("Automatic dock: $n apps. Switching one on or off makes it yours.",
                "Dock automatique : $n applications. Activer ou désactiver une application le rend personnalisé.")
        }
        refreshCount()
        list.addView(count.apply { setPadding(0, N9.ipx(8), 0, N9.ipx(8)) })
        val search = folderField("", t("Search an app", "Rechercher une application"))
        list.addView(search, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = N9.ipx(8) })
        lastRow = null
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list.addView(rows)
        fun render(query: String) {
            rows.removeAllViews()
            val q = query.trim().lowercase()
            val candidates = Apps.installed
                .filter { !Apps.isSearch(it) && it.pkg != packageName }
                .filter { q.isEmpty() || q in it.label.lowercase() }
                .sortedBy { it.label.lowercase() }
            if (candidates.isEmpty()) rows.addView(text(t("No app found.", "Aucune application trouvée."), 22f, 0xFF8C8C8C.toInt(), light = true))
            for (e in candidates) {
                val on = Apps.isDockApp(e)
                val sw = N9Switch(this, on) { v ->
                    if (!Apps.setDockApp(e, v)) {
                        Toast.makeText(this,
                            t("${Apps.DOCK_MAX} apps at most in the dock", "${Apps.DOCK_MAX} applications au maximum dans le dock"),
                            Toast.LENGTH_SHORT).show()
                        render(search.text.toString())
                    } else refreshCount()
                }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = N9.ipx(72); setPadding(indent, N9.ipx(6), indent, N9.ipx(6))
                    background = pressedBg(); setOnClickListener { sw.flip() }
                }
                row.addView(android.widget.ImageView(this).apply { setImageBitmap(e.icon) },
                    LinearLayout.LayoutParams(N9.ipx(52), N9.ipx(52)).apply { marginEnd = N9.ipx(14) })
                val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                texts.addView(text(e.label, 25f, Color.WHITE, bold = true).apply {
                    maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                })
                val tags = listOfNotNull(
                    if (Apps.isWorkApp(e)) t("Professional", "Professionnelle") else null,
                    if (e.key in Apps.hidden) t("Hidden in Applications", "Masquée dans Applications") else null,
                )
                if (tags.isNotEmpty()) texts.addView(text(tags.joinToString(" · "), 20f,
                    N9.COLOR_INVERTED_SECONDARY_FOREGROUND, light = true).apply {
                    maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                })
                row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(sw, LinearLayout.LayoutParams(N9.ipx(66), N9.ipx(42)).apply { marginStart = N9.ipx(12) })
                rows.addView(row, LinearLayout.LayoutParams(-1, -2).apply { leftMargin = -indent; rightMargin = -indent })
            }
        }
        render("")
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { render(s?.toString().orEmpty()) }
        })
    }

    // ---- folders ----

    /** A readable text field: opaque white, bold black text (never grey on black). */
    private fun folderField(initial: String, hint: String) = EditText(this).apply {
        setText(initial); setSelection(text.length); isSingleLine = true
        setTextColor(Color.BLACK); setHintTextColor(0xFF666666.toInt())
        highlightColor = MeegoTheme.mix(MeegoTheme.accent(this@SettingsActivity), Color.WHITE, 0.55f); this.hint = hint
        typeface = N9.bold
        setTextSize(TypedValue.COMPLEX_UNIT_PX, N9.px(26f))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.WHITE); cornerRadius = N9.px(10f)
        }
        setPadding(N9.ipx(18), N9.ipx(14), N9.ipx(18), N9.ipx(14))
    }

    private fun folderManager() {
        val editing = editingFolderId?.let { id -> Apps.folders().firstOrNull { it.id == id } }
        if (editing != null) { folderEditor(editing); return }
        editingFolderId = null
        item(t("‹ Applications", "‹ Applications"), null, drill = false) { foldersPage = false; build() }
        label(t("Folders", "Dossiers"))
        item(t("Smart folder mode", "Mode intelligent des dossiers"),
            t("Creates Social, Media, Office, Tools, Store, GPS, Web, Games — and files the matching apps in them",
              "Crée Social, Média, Bureau, Outils, Store, GPS, Web, Jeux — et y range les applications associées")) {
            dialog().setTitle(t("Smart folder mode", "Mode intelligent des dossiers"))
                .setMessage(t("The family folders are created and the matching apps are moved into them, wherever they are now. " +
                    "Unrecognised apps stay where they are. Afterwards nothing re-sorts by itself: you can move an app to another folder and it stays there.",
                    "Les dossiers par famille sont créés et les applications associées y sont déplacées, où qu’elles soient maintenant. " +
                    "Les applications non reconnues restent à leur place. Ensuite rien ne se re-range tout seul : tu peux remettre une application dans un autre dossier, elle y restera."))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(t("Sort now", "Ranger maintenant")) { _, _ ->
                    val counts = Apps.smartSortFolders()
                    val total = counts.values.sum()
                    Toast.makeText(this, t("$total apps filed in ${counts.size} folders", "$total applications rangées dans ${counts.size} dossiers"), Toast.LENGTH_LONG).show()
                    refreshAppsPreview(); build()
                }.show()
        }
        item(t("New folder", "Nouveau dossier"), t("Name it, then switch its apps on", "Donne-lui un nom, puis active ses applications")) {
            val f = Apps.createFolder(getString(R.string.qtn_home_launcher_folder_default_name))
            editingFolderId = f.id; build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        val folders = Apps.folders()
        if (folders.isEmpty()) { lastRow = null; note(t("No folder yet.", "Aucun dossier pour le moment.")) }
        for (f in folders) {
            item(f.name, t("${f.apps.size} app(s) — tap to choose its apps", "${f.apps.size} application(s) — touche pour choisir ses applications")) {
                editingFolderId = f.id; build(); scroll.post { scroll.scrollTo(0, 0) }
            }
        }
        lastRow = null
        note(t("An app lives in one folder at most: once filed, it no longer appears in the other folders’ lists. " +
            "To move it, switch it off in its folder first, then switch it on in the new one.",
            "Une application vit dans un seul dossier à la fois : une fois rangée, elle ne figure plus dans la liste des autres dossiers. " +
            "Pour la déplacer, désactive-la d’abord dans son dossier, puis active-la dans le nouveau."))
    }

    /** One folder: its name (readable field), then every unfiled app with a MeeGo switch. */
    private fun folderEditor(f: Folder) {
        item(t("‹ Folders", "‹ Dossiers"), null, drill = false) { editingFolderId = null; build() }
        label(t("Folder name", "Nom du dossier"))
        val nameField = folderField(f.name, t("Folder name", "Nom du dossier"))
        nameField.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { Apps.renameFolder(f.id, s?.toString().orEmpty()) }
        })
        list.addView(nameField, LinearLayout.LayoutParams(-1, -2).apply { topMargin = N9.ipx(6); bottomMargin = N9.ipx(10) })
        lastRow = null
        val count = text("", 22f, N9.COLOR_INVERTED_SECONDARY_FOREGROUND, light = true)
        fun refreshCount() {
            val n = Apps.folders().firstOrNull { it.id == f.id }?.apps?.size ?: 0
            count.text = t("$n app(s) in this folder. Apps already in another folder are not shown.",
                "$n application(s) dans ce dossier. Les applications déjà dans un autre dossier ne sont pas affichées.")
        }
        refreshCount()
        list.addView(count.apply { setPadding(0, 0, 0, N9.ipx(8)) })
        val search = folderField("", t("Search an app", "Rechercher une application"))
        list.addView(search, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = N9.ipx(8) })
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list.addView(rows)
        fun render(query: String) {
            rows.removeAllViews()
            val q = query.trim().lowercase()
            val candidates = Apps.visibleAll()
                .filter { e -> val owner = Apps.folderOf(e.key); owner == null || owner.id == f.id }
                .filter { q.isEmpty() || q in it.label.lowercase() }
                .sortedBy { it.label.lowercase() }
            if (candidates.isEmpty()) rows.addView(text(t("No app to add.", "Aucune application à ajouter."), 22f, 0xFF8C8C8C.toInt(), light = true))
            for (e in candidates) {
                val on = Apps.folderOf(e.key)?.id == f.id
                val sw = N9Switch(this, on) { v -> Apps.setFolderApp(f.id, e, v); refreshCount(); refreshAppsPreview() }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = N9.ipx(72); setPadding(indent, N9.ipx(6), indent, N9.ipx(6))
                    background = pressedBg(); setOnClickListener { sw.flip() }
                }
                row.addView(android.widget.ImageView(this).apply { setImageBitmap(e.icon) },
                    LinearLayout.LayoutParams(N9.ipx(52), N9.ipx(52)).apply { marginEnd = N9.ipx(14) })
                row.addView(text(e.label, 25f, Color.WHITE, bold = true).apply {
                    maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(sw, LinearLayout.LayoutParams(N9.ipx(66), N9.ipx(42)).apply { marginStart = N9.ipx(12) })
                rows.addView(row, LinearLayout.LayoutParams(-1, -2).apply { leftMargin = -indent; rightMargin = -indent })
            }
        }
        render("")
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { render(s?.toString().orEmpty()) }
        })
        if (f.apps.isEmpty()) item(t("Delete this folder", "Supprimer ce dossier"), null, drill = false) {
            if (Apps.deleteFolder(f.id)) { editingFolderId = null; build() }
        } else { lastRow = null; note(t("To delete this folder, switch all its apps off first.",
            "Pour supprimer ce dossier, désactive d’abord toutes ses applications.")) }
    }

    /** Visible way back from the Overview / Active Frames settings, in both entry paths. */
    private fun backFromOverview() {
        // Never let a page-slide animation swallow the back action: cancel it
        // and restore the list before navigating, so back always works here.
        scroll.animate().cancel()
        scroll.translationX = 0f
        scroll.alpha = 1f
        paging = false
        if (panel != null) closeSheet() else goTo(null)
    }

    private fun openApps() {
        // 31 December report: no way back from the Active Frames settings
        // menu. Other sub-menus (Feed, Folders, Theme…) all carry a visible
        // "‹ …" row; Overview relied on the Android back gesture alone.
        // Same visible row here: back to the settings list, or closing the
        // Customize sheet when opened from the home panel.
        item(
            if (panel != null) t("‹ Back", "‹ Retour") else t("‹ Settings", "‹ Réglages"),
            null, drill = false
        ) { backFromOverview() }
        group(t("Active Frames", "Active Frames"))
        // Clean-room companion principle, no overlay: Android keeps its bottom
        // gesture, and when its Recents screen comes to the front the
        // accessibility service brings Active Frames forward instead. Off by
        // default, with a circuit breaker and this switch as emergency stop.
        switchItem(
            t("Active Frames instead of Android Recents", "Active Frames à la place du multitâche Android"),
            t(
                "Off by default. Android keeps its bottom gesture; when its Recents screen appears, " +
                    "Meego Update opens Active Frames instead. No overlay, no screenshot, no touch " +
                    "interception and no window content is read. The circuit breaker only trips on " +
                    "a real loop (six redirects in ten seconds with no app in between) or three " +
                    "failed openings in a row — normal repeated use never switches this off. " +
                    "This switch is the emergency stop.",
                "Coupé par défaut. Android garde son geste du bas ; quand son multitâche apparaît, " +
                    "Meego Update ouvre Active Frames à la place. Aucun overlay, aucune capture, " +
                    "aucun toucher intercepté, aucun contenu de fenêtre lu. Le coupe-circuit ne se " +
                    "déclenche que sur une vraie boucle (six redirections en dix secondes sans " +
                    "application entre les deux) ou trois ouvertures ratées de suite : l’usage " +
                    "normal, même répété, ne coupe jamais l’option. Cet interrupteur est " +
                    "l’arrêt d’urgence."
            ),
            ActiveFramesAccess.enabled(this)
        ) { on ->
            ActiveFramesAccess.setEnabled(this, on)
            if (on && !Sleep.serviceOn(this)) {
                dialog()
                    .setTitle(t("Accessibility service needed", "Service d’accessibilité requis"))
                    .setMessage(t(
                        "In the next screen, tap “Meego Update: Active Frames and double tap” and " +
                            "switch it on. It only notices which window comes to the front; it reads " +
                            "no content, takes no screenshot and draws nothing over other apps. " +
                            "If Android mentions restricted settings, allow them for Meego Update " +
                            "in App info first, then come back here.",
                        "Dans l’écran suivant, touche « Meego Update : Active Frames et double toucher » " +
                            "et active-le. Il remarque seulement quelle fenêtre passe au premier plan ; " +
                            "il ne lit aucun contenu, ne prend aucune capture et ne dessine rien " +
                            "par-dessus les autres applications. Si Android parle de paramètres " +
                            "restreints, autorise-les pour Meego Update dans les infos de l’application, " +
                            "puis reviens ici."
                    ))
                    .setPositiveButton(t("Open settings", "Ouvrir les réglages")) { _, _ ->
                        runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    }
                    .setNegativeButton(t("Later", "Plus tard"), null)
                    .show()
            }
        }
        list.addView(
            text(
                t("Diagnostic: ", "Diagnostic : ") + ActiveFramesAccess.diagnostic(this),
                20f, 0xFF8C8C8C.toInt(), light = true
            ).apply { setPadding(0, N9.ipx(4), 0, N9.ipx(12)) }
        )
        if (ActiveFramesAccess.enabled(this) || ActiveFramesAccess.tripped(this)) {
            item(
                t("Circuit breaker: stop now", "Coupe-circuit : arrêter maintenant"),
                t("Turns the access off at once", "Coupe l’accès immédiatement"),
                drill = false
            ) {
                ActiveFramesAccess.setEnabled(this, false)
                Toast.makeText(
                    this,
                    t("Active Frames access stopped", "Accès Active Frames arrêté"),
                    Toast.LENGTH_SHORT
                ).show()
                build()
            }
        }
        if (!Apps.hasUsageAccess() && !(Apps.matchRecents && SystemRecents.granted()))
            item("Allow usage access", "So Recents follows apps you open from elsewhere") {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        label("Large tiles up to")
        val counts = listOf(4, 6, 8, 10, 12)
        list.addView(Segments(this, counts.map { "$it" }, counts.indexOf(Apps.switcherLargeMax).let { if (it < 0) 3 else it }) { i ->
            Apps.setSwitcherLargeMax(counts[i]); recentsPreview?.largeMax = counts[i]
        })
        note("With more open apps than this, the switcher shows them smaller, three to a row.")
        group("System Recents")
        // On when Shizuku is allowed and the switch is on; turning it on walks through getting Shizuku.
        val matching = Apps.matchRecents && SystemRecents.granted()
        switchItem("Match system Recents", null, matching) { on ->
            if (!on) Apps.setMatchRecents(false)
            else {
                Apps.setMatchRecents(true)
                when {
                    SystemRecents.granted() -> {}
                    SystemRecents.running() -> SystemRecents.request()
                    SystemRecents.installed(this) -> {
                        Toast.makeText(this, "Start Shizuku, then turn this on again", Toast.LENGTH_LONG).show()
                        packageManager.getLaunchIntentForPackage(SystemRecents.SHIZUKU_PKG)?.let { startActivity(it) }
                    }
                    else -> {
                        Toast.makeText(this, "Matching the system Recents needs the Shizuku app", Toast.LENGTH_LONG).show()
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${SystemRecents.SHIZUKU_PKG}"))) }
                    }
                }
            }
        }
        if (matching) switchItem("Live previews", null, Apps.livePreviews) { Apps.setLivePreviews(it) }
    }

    private fun today() {
        // Without notification access Today can't show notifications or the feed: say so first.
        if (!notificationsAllowed()) item("Allow notification access", "Needed for notifications and the feed") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        label("Size")
        sizeSlider("scale_today", Apps.todayScale, StepSlider.Glyph.TEXT) { todayPreview?.scale = it }
        group("Weather")
        item("Weather", when (Weather.mode) {
            Weather.MODE_LOCATION -> "Where you are" + (Weather.city.takeIf { it.isNotEmpty() }?.let { " — $it" } ?: "")
            Weather.MODE_CITY -> Weather.city
            else -> "Off — tap to show the weather beside the date"
        }) { chooseWeather() }
        if (Weather.mode != Weather.MODE_OFF) {
            // Temperature, with °C / °F beside it (camera-settings style).
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, N9.ipx(12), 0, N9.ipx(12)) }
            row.addView(text("Temperature", 26f, Color.WHITE, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(Segments(this, listOf("°C", "°F"), if (Weather.fahrenheit) 1 else 0) { i -> Weather.setUnit(i == 1); todayPreview?.invalidate() },
                LinearLayout.LayoutParams(N9.ipx(200), -2))
            list.addView(row)
            lastRow = null
        }
        feedExtrasOptions()
        group("Wallpaper")
        if (panel == null) item(t("Theme", "Thème"), MeegoTheme.summary(this)) {
            page = "Appearance"; themePage = true; themeSearchPage = false
            build(); scroll.post { scroll.scrollTo(0, 0) }
        }
        switchItem("Multitâche noir", "Le fond du multitâche Android suit le fond d'écran du téléphone : noir, ou ton fond très assombri", Wallpaper.recentsBlack(this)) { on ->
            Wallpaper.setRecentsBlack(this, on)
            if (on) Thread {
                val ok = Wallpaper.applyRecentsBlack(this)
                runOnUiThread { Toast.makeText(this, if (ok) "Multitâche noir appliqué" else "Android n'a pas accepté le fond noir", Toast.LENGTH_SHORT).show() }
            }.start()
        }
        note("L'écran multitâche est dessiné par le système du téléphone, pas par Meego Update : son fond clair est le fond d'écran Android flouté. Ce réglage met un fond d'écran Android noir (ton fond très assombri si tu en as choisi un) pour qu'il devienne noir. L'écran de verrouillage garde le sien ; couper le réglage ne remet pas l'ancien fond du téléphone.")
        val hasWall = Wallpaper.exists(this)
        item(if (hasWall) "Change wallpaper" else "Wallpaper", null) { pickWallpaper() }
        switchItem("Now Playing", null, NowPlayingWall.enabled(this) && !MeegoTheme.isOled(this) && !MeegoTheme.isMatrix(this)) { on ->
            if (on && (MeegoTheme.isOled(this) || MeegoTheme.isMatrix(this))) {
                Toast.makeText(this, "Thème Noir OLED / Matrix : choisis une image ou une jaquette pour utiliser Now Playing", Toast.LENGTH_LONG).show()
            } else { NowPlayingWall.init(this); NowPlayingWall.setEnabled(this, on) }
        }
        note("While music plays, the wallpaper is the artist's photo (looked up on Deezer), or the album art when there isn't one. Needs notification access.")
        if (hasWall || NowPlayingWall.enabled(this)) {
            val steps = listOf(0f, 0.2f, 0.4f, 0.6f, 0.8f)
            label("Darkness")
            list.addView(StepSlider(this, steps.size, closeTo(steps, Wallpaper.dim(this)).let { if (it < 0) 2 else it }, StepSlider.Glyph.ICON,
                onMove = { i -> todayPreview?.dim = steps[i] }, onPick = { i -> Wallpaper.setDim(this, steps[i]) }))
            note("How dark the wallpaper is behind notifications and the feed. Dark top keeps the date and weather readable.")
            val blurs = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
            label("Blur")
            list.addView(StepSlider(this, blurs.size, closeTo(blurs, Wallpaper.blur(this)).let { if (it < 0) 2 else it }, StepSlider.Glyph.ICON,
                onMove = {}, onPick = { i -> Wallpaper.setBlur(this, blurs[i]) }))
            note("How blurred the wallpaper is behind Applications and Recents. Behind Today it's always sharp.")
            switchItem("Parallax", null, Wallpaper.parallax(this)) { Wallpaper.setParallax(this, it) }
            switchItem("Dark top", null, Wallpaper.topShade(this)) { Wallpaper.setTopShade(this, it); todayPreview?.invalidate() }
            if (hasWall) switchItem("Phone wallpaper too", null, Wallpaper.shareWithSystem(this)) { on ->
                Wallpaper.setShareWithSystem(this, on)
                // On: the picture itself. Off: back to the darkened theme wallpaper.
                Thread {
                    val ok = MeegoTheme.ensureCurrentWallpaper(this, force = true)
                    runOnUiThread { Toast.makeText(this, if (ok) "Set as the phone's wallpaper" else "Android didn't accept the wallpaper", Toast.LENGTH_SHORT).show() }
                }.start()
            }
            if (hasWall) {
                note("Also sets the picture as Android's home wallpaper, so Recents shows the same one. The lock screen keeps its own.")
                item("Remove wallpaper", null, drill = false) {
                    Thread {
                        MeegoTheme.applyOled(this)
                        runOnUiThread { build() }
                    }.start()
                }
            }
        }
    }


    /** Tous les blocs personnels du feed (vue Today) : contenu, sport, ordre. */
    private fun feedExtrasOptions() {
        feedContentOptions()
        feedEspnOptions()
        feedOrderOptions()
    }

    /** Citation, livre EPUB, horoscope et jeux : le contenu personnel du feed. */
    private fun feedContentOptions() {
        group("Contenu du feed", labelled = true)
        switchItem("Demander à Meego", "Accès direct à l'IA locale dans le feed, sans passer par la recherche", TodayExtras.showAi) { TodayExtras.showAi = it }
        switchItem("Citation", "La citation inspirante du jour dans le feed ; toucher la citation en montre une autre", TodayExtras.showQuote) { TodayExtras.showQuote = it }
        switchItem("Livre EPUB", "Ton livre en cours dans le feed, avec sa jaquette ; toucher l'ouvre dans le lecteur int\u00E9gr\u00E9 plein \u00E9cran, voix française de France", TodayExtras.showEpub) { TodayExtras.showEpub = it }
        if (TodayExtras.showEpub) item("Choisir le livre EPUB", TodayExtras.epubTitle ?: "Aucun livre choisi") { pickEpub() }
        switchItem("Horoscope", "L'horoscope du jour de ton signe dans le feed", TodayExtras.showHoroscope) { TodayExtras.showHoroscope = it }
        if (TodayExtras.showHoroscope) item("Signe", TodayExtras.SIGNS[TodayExtras.sign]) {
            dialog().setTitle("Signe").setItems(TodayExtras.SIGNS) { _, i -> TodayExtras.sign = i; build() }
                .setNegativeButton(android.R.string.cancel, null).show()
        }
        switchItem("Jeux", "Bibliothèque Game Boy, Game Boy Color, Java J2ME (JASM) et N-Gage dans le feed, image du jeu en cours, console noir OLED", TodayExtras.showGames) { TodayExtras.showGames = it }
        if (TodayExtras.showGames) item("Ouvrir les jeux", TodayExtras.lastGameTitle(this) ?: "Ajouter une ROM .gb ou .gbc") { TodayExtras.openGames(this) }
    }

    /** Sport en direct ESPN : l'interrupteur, puis les compétitions à suivre. */
    private fun feedEspnOptions() {
        group("Sport en direct (ESPN)", labelled = true)
        switchItem("Sport en direct (ESPN)", "Scores ESPN en direct dans le feed, pour les seules compétitions cochées ci-dessous", TodayExtras.showEspnLive) { TodayExtras.showEspnLive = it }
        espnFollowOptions()
    }

    /** L'ordre des blocs dans le feed, monter / descendre, effet immédiat. */
    private fun feedOrderOptions() {
        group("Ordre du feed", labelled = true)
        val order = TodayExtras.feedOrder
        for ((i, id) in order.withIndex()) feedOrderRow(id, i, order.size)
    }

    /**
     * Les compétitions ESPN à suivre : un interrupteur par compétition, effet
     * immédiat dans le feed. Seules les compétitions cochées sont lues.
     */
    private fun espnFollowOptions() {
        group("Compétitions ESPN à suivre", labelled = true)
        val follows = TodayExtras.espnFollows()
        note("Coche les compétitions dont tu veux les scores ESPN en direct dans le feed " +
            "(${follows.size} suivie(s) sur ${TodayExtras.espnOptions.size}). " +
            "Décochée, une compétition disparaît du feed aussitôt, sans toucher aux flux RSS.")
        for ((cat, league) in TodayExtras.espnOptions) {
            switchItem(cat.glyph + " " + cat.label + " — " + league.label, null,
                TodayExtras.isEspnFollowed(cat, league)) { TodayExtras.setEspnFollowed(cat, league, it) }
        }
    }

    /** Une ligne de l'ordre du feed : monter / descendre l'élément, effet immédiat. */
    private fun feedOrderRow(id: String, index: Int, count: Int) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = N9.ipx(64)
            setPadding(indent, N9.ipx(4), indent, N9.ipx(4))
        }
        row.addView(text("${index + 1}.", 22f, 0xFF8C8C8C.toInt(), bold = true),
            LinearLayout.LayoutParams(N9.ipx(44), -2))
        row.addView(text(TodayExtras.BLOCK_LABELS[id] ?: id, 24f, Color.WHITE),
            LinearLayout.LayoutParams(0, -2, 1f))
        fun arrow(label: String, enabled: Boolean, delta: Int) = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(if (enabled) Color.WHITE else 0xFF555555.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_PX, N9.px(30f))
            typeface = N9.bold
            background = pressedBg()
            isClickable = enabled
            contentDescription = if (delta < 0) "Monter" else "Descendre"
            setOnClickListener {
                performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                TodayExtras.moveBlock(id, delta)
                build()
            }
        }
        row.addView(arrow("↑", index > 0, -1), LinearLayout.LayoutParams(N9.ipx(64), N9.ipx(56)))
        row.addView(arrow("↓", index < count - 1, 1), LinearLayout.LayoutParams(N9.ipx(64), N9.ipx(56)))
        list.addView(row, fullWidth())
        lastRow = null
    }

    private fun pickEpub() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/epub+zip")
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(i, REQ_EPUB) }
    }

    /**
     * Le menu Feed, réorganisé en rubriques claires : un menu principal court,
     * puis un sous-menu par sujet. Les flux RSS/podcasts et les notifications
     * des applications sont séparés, jamais mélangés dans la même liste.
     */
    private fun feed() {
        when (feedPage) {
            "rss" -> { feedBackRow(); feedRssOptions() }
            "apps" -> { feedBackRow(); feedAppNotificationOptions() }
            "content" -> { feedBackRow(); feedContentOptions() }
            "sport" -> { feedBackRow(); feedEspnOptions() }
            "order" -> { feedBackRow(); feedOrderOptions() }
            else -> feedMainMenu()
        }
    }

    private fun feedBackRow() {
        item("‹  Retour au menu Feed", null, drill = false) { openFeedPage(null) }
        lastRow = null
    }

    private fun feedMainMenu() {
        val logoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, N9.ipx(10), 0, N9.ipx(4))
        }
        logoRow.addView(meegoLogo(), LinearLayout.LayoutParams(-2, -2))
        list.addView(logoRow)
        list.addView(text("Choisis une rubrique : chaque sujet a son sous-menu.",
            20f, 0xFF8C8C8C.toInt(), light = true).apply { setPadding(0, N9.ipx(4), 0, N9.ipx(10)) })
        lastRow = null

        val sources = EventStore.rssSources
        item("Flux RSS et podcasts",
            "${EventStore.enabledRssSources.size} activé(s) sur ${sources.size}",
            R.drawable.n9_app_rss) { openFeedPage("rss") }

        val feedApps = EventStore.feedApps
        item("Notifications des applications",
            when {
                !notificationsAllowed() -> "Accès aux notifications à autoriser"
                feedApps.isEmpty() -> "Aucune application choisie"
                else -> "${feedApps.size} application(s) choisie(s)"
            },
            R.drawable.n9_settings_notification) { openFeedPage("apps") }

        val content = listOfNotNull(
            "Citation".takeIf { TodayExtras.showQuote },
            "Livre EPUB".takeIf { TodayExtras.showEpub },
            "Horoscope".takeIf { TodayExtras.showHoroscope },
            "Jeux".takeIf { TodayExtras.showGames })
        item("Contenu du feed",
            if (content.isEmpty()) "Aucun bloc activé" else content.joinToString(", "),
            R.drawable.n9_settings_personalize) { openFeedPage("content") }

        item("Sport en direct (ESPN)",
            if (TodayExtras.showEspnLive) "${TodayExtras.espnFollows().size} compétition(s) suivie(s)" else "Désactivé",
            R.drawable.n9_settings_overview) { openFeedPage("sport") }

        val order = TodayExtras.feedOrder.mapNotNull { TodayExtras.BLOCK_LABELS[it] }
        item("Ordre du feed",
            order.take(3).joinToString(", ") + if (order.size > 3) "…" else "",
            R.drawable.n9_settings_time_date) { openFeedPage("order") }
    }

    /** Sous-menu flux RSS et podcasts : la liste, et le seul endroit pour en ajouter. */
    private fun feedRssOptions() {
        val sources = EventStore.rssSources
        group("Flux RSS et podcasts", labelled = true)
        note("Interrupteur : flux visible ou masqué dans le feed, sans le supprimer " +
            "(${EventStore.enabledRssSources.size} activé(s) sur ${sources.size}). " +
            "Toucher le nom pour modifier ou supprimer l'adresse.")
        for (url in sources) sourceRow(url)
        if (EventStore.rssSources.any { it.contains("reddit.com") }) {
            item("Reddit icons", if (EventStore.redditClientId != null) "On — subreddit and user icons come from Reddit"
                else "Letters for now — tap to add a Reddit app ID for the real icons") { redditIcons() }
        }
        group("Ajouter un flux", labelled = true)
        item("Rechercher un podcast ou un flux RSS", "Par nom, sans adresse à connaître") { searchFeed() }
        item("Ajouter un flux RSS ou podcast", "Par adresse, ou compte (Reddit, YouTube…)") { addAccount() }
        item("Importer un fichier OPML", "Ajoute tous les flux du fichier, activables un par un") { pickOpml() }
    }

    /**
     * Sous-menu notifications des applications : accès, applications choisies
     * et diagnostic, séparés des flux RSS.
     */
    private fun feedAppNotificationOptions() {
        group("Notifications des applications", labelled = true)
        // Sans accès aux notifications, les applications choisies ne peuvent
        // rien poster dans le feed : le dire ici, pas seulement dans Today.
        if (!notificationsAllowed()) {
            item("Autoriser l'accès aux notifications", "Nécessaire pour que les applications choisies postent dans le feed") {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        } else if (EventStore.service == null) {
            item("Reconnecter les notifications", "Accès autorisé, mais Android n'a pas encore relié l'écouteur") {
                EventStore.ensureNotificationListener(); EventStore.refresh()
            }
        }
        val feedApps = EventStore.feedApps
        val feedNames = Apps.installed.filter { it.pkg in feedApps }.map { it.label }.distinct()
        item("Applications choisies", when {
            feedNames.isEmpty() -> "Aucune"
            feedNames.joinToString(", ").length <= 42 -> feedNames.joinToString(", ")
            else -> "${feedNames.size} applications : ${feedNames.first()}…"
        }) { pickFeedApps() }
        note("Leurs notifications (nouveaux posts, commentaires, mentions) sont gardées dans le feed. " +
            "Facebook, Instagram, X et Threads ne publient pas de flux public : c'est ainsi que leurs " +
            "nouveautés y arrivent.")
        // Diagnostic visible : accès, écouteur relié, notifications actives et
        // dernier post reçu — pour vérifier d'un coup d'œil que ça fonctionne.
        val counts = EventStore.activeNotificationCounts()
        val last = EventStore.lastFeedNotification
        val lastText = if (last == null) "aucun post d'application reçu pour l'instant"
            else "dernier post reçu : " + (last.second ?: "application") + ", " +
                android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(last.first))
        note(when {
            !notificationsAllowed() -> "Notifications du feed : accès non accordé — les applications choisies ne peuvent rien poster."
            !EventStore.listenerConnected -> "Notifications du feed : accès accordé mais écouteur non relié par Android — touche Reconnecter les notifications ci-dessus."
            counts == null -> "Notifications du feed : écouteur relié, $lastText."
            else -> "Notifications du feed : écouteur relié, ${counts.first} notification(s) active(s) " +
                "dont ${counts.second} des applications choisies, $lastText."
        })
        // Auto-test : prouve la chaîne entière sans attendre Reddit ou Amazon.
        val testTime = EventStore.lastSelfTestTime
        item("Tester les notifications du feed",
            if (testTime > 0) "Dernier test reçu par l'écouteur à " +
                android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(testTime)) +
                " — la chaîne fonctionne"
            else "Meego Update s'envoie une notification : si elle disparaît toute seule, la chaîne fonctionne") {
            runNotificationSelfTest()
        }
        // Suivi par application, pour lever le doute sur LinkedIn, Reddit et Amazon :
        // cochée ou non, notifications actives, dernière reçue et son sort.
        for ((label, prefixes) in listOf(
            "LinkedIn" to listOf("com.linkedin"),
            "Reddit" to listOf("com.reddit"),
            "Amazon" to listOf("com.amazon"))) {
            val pkgs = Apps.installed.map { it.pkg }.distinct()
                .filter { pkg -> prefixes.any { pkg.startsWith(it) } }
            if (pkgs.isEmpty()) {
                note("$label : application non installée (ou non visible) sur ce téléphone.")
            }
            for (pkg in pkgs) {
                val lastForApp = EventStore.lastNotificationFor(pkg)
                val activeForApp = EventStore.activeCountFor(pkg)
                note("$label : " +
                    (if (pkg in feedApps) "cochée pour le feed" else "NON cochée pour le feed") +
                    (if (activeForApp != null) ", $activeForApp notification(s) active(s) en ce moment" else "") +
                    (if (lastForApp == null) ", aucune notification reçue depuis la mise à jour."
                     else ", dernière reçue à " +
                         android.text.format.DateFormat.getTimeFormat(this)
                             .format(java.util.Date(lastForApp.first)) +
                         " : " + lastForApp.second + "."))
            }
        }
    }

    /** Envoie la notification d'auto-test, permission Android 13+ demandée au passage. */
    private fun runNotificationSelfTest() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF_TEST)
            return
        }
        val error = EventStore.sendSelfTestNotification()
        Toast.makeText(this,
            error ?: "Test envoyé : il doit disparaître tout seul, puis la ligne ci-dessus dira « reçu »",
            Toast.LENGTH_LONG).show()
        // Laisser l'écouteur recevoir et effacer, puis réafficher le diagnostic.
        list.postDelayed({ build() }, 1_200)
    }

    // ---- dialogs ----

    private fun pickFeedApps() {
        // Known social apps first, then everything else that's installed; one cell per app.
        val byPkg = Apps.installed.filter { it.pkg != packageName }.associateBy { it.pkg }.values
        val social = byPkg.filter { it.pkg in EventStore.SOCIAL }.sortedBy { it.label.lowercase() }
        val others = byPkg.filter { it.pkg !in EventStore.SOCIAL }.sortedBy { it.label.lowercase() }
        pickApps(this, "Notifications des applications", "leurs notifications deviennent des posts du feed", social + others,
            EventStore.feedApps, keyOf = { it.pkg }, dim = false) { EventStore.setFeedApps(it); build() }
    }

    /**
     * A feed source: its icon, name and address, and a switch to show or hide it
     * without removing it; tap the name to edit its address or remove it.
     * Hidden, the row is dimmed.
     */
    private fun sourceRow(url: String) {
        val name = EventStore.sourceName(url)
        val on = EventStore.isSourceEnabled(url)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = N9.ipx(72)
            setPadding(indent, N9.ipx(6), indent, N9.ipx(6))
            background = feedRowBackground(url)
            setOnClickListener {
                dialog().setTitle(name)
                    .setItems(arrayOf(
                        if (on) "Masquer dans le feed (sans supprimer)" else "Afficher dans le feed",
                        "Modifier l'adresse RSS ou podcast", "Supprimer")) { _, i ->
                        when (i) {
                            0 -> { EventStore.setSourceEnabled(url, !on); build() }
                            1 -> editSource(url)
                            else -> dialog().setTitle("Supprimer $name ?")
                                .setMessage("Ses articles ou épisodes sont aussi retirés du feed.")
                                .setPositiveButton("Supprimer") { _, _ -> EventStore.removeSource(url); build() }
                                .setNegativeButton(android.R.string.cancel, null).show()
                        }
                    }
                    .setNegativeButton(android.R.string.cancel, null).show()
            }
        }
        val icon = android.widget.ImageView(this).apply {
            setImageBitmap(Rss.savedIcon(this@SettingsActivity, url) ?: EventStore.masked(N9.bitmap(this@SettingsActivity, R.drawable.n9_app_rss)))
            alpha = if (on) 1f else 0.4f
        }
        row.addView(icon, LinearLayout.LayoutParams(N9.ipx(48), N9.ipx(48)).apply { marginEnd = N9.ipx(16) })
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            alpha = if (on) 1f else 0.45f
        }
        texts.addView(text(name, N9.FONT_DEFAULT, Color.WHITE).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        texts.addView(text(url.removePrefix("https://").removePrefix("www."), N9.FONT_XSMALL, N9.COLOR_INVERTED_SECONDARY_FOREGROUND).apply {
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(N9Switch(this, on) { v -> EventStore.setSourceEnabled(url, v); build() },
            LinearLayout.LayoutParams(N9.ipx(66), N9.ipx(42)).apply { marginStart = N9.ipx(12) })
        list.addView(row, fullWidth())
        revealHighlightedFeedRow(url, row)
        lastRow = null
    }

    /** Choisit un fichier OPML à importer dans les sources du feed. */
    private fun pickOpml() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(i, REQ_OPML) }
    }

    /**
     * Importe les flux d'un fichier OPML dans la liste unique des flux RSS,
     * activés et activables un par un ensuite, sans doublon.
     */
    private fun importOpml(uri: Uri) {
        Thread {
            val text = runCatching {
                contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            }.getOrNull().orEmpty()
            fun attr(tag: String, name: String): String =
                Regex("\\b$name\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
                    .find(tag)?.groupValues?.get(1)
                    ?.let { android.text.Html.fromHtml(it, android.text.Html.FROM_HTML_MODE_COMPACT).toString() }
                    .orEmpty()
            val known = EventStore.rssSources.toSet()
            val feeds = Regex("<outline\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(text)
                .map { m -> attr(m.value, "xmlUrl") to attr(m.value, "text").ifEmpty { attr(m.value, "title") } }
                .filter { it.first.startsWith("http") && it.first !in known }
                .distinctBy { it.first }.toList()
            val added = EventStore.importSources(feeds)
            runOnUiThread {
                Toast.makeText(this, when {
                    feeds.isEmpty() && text.isEmpty() -> "Fichier OPML illisible"
                    added == 0 -> "Aucun nouveau flux : ils sont déjà dans le feed"
                    else -> "$added flux OPML ajouté(s) aux flux RSS"
                }, Toast.LENGTH_LONG).show()
                build()
            }
        }.start()
    }

    /** Modifie l'adresse d'une source RSS/podcast du feed, vérifiée avant d'être gardée. */
    private fun editSource(old: String) {
        val input = EditText(this).apply {
            hint = "Adresse du flux RSS ou podcast"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(old)
            setSelection(text.length)
        }
        val box = LinearLayout(this).apply { setPadding(N9.ipx(24), N9.ipx(8), N9.ipx(24), 0); addView(input) }
        dialog().setTitle("Modifier l'adresse").setView(box)
            .setPositiveButton("Enregistrer") { _, _ ->
                val v = input.text.toString().trim()
                if (v.isEmpty() || v == old) return@setPositiveButton
                Toast.makeText(this, "Vérification de l'adresse…", Toast.LENGTH_SHORT).show()
                Rss.resolve(this, Rss.Kind.WEBSITE, v) { found ->
                    runOnUiThread {
                        val url = found.url
                        when {
                            url == null -> Toast.makeText(this, found.error, Toast.LENGTH_LONG).show()
                            url != old && url in EventStore.rssSources ->
                                Toast.makeText(this, "Cette adresse est déjà dans le feed", Toast.LENGTH_LONG).show()
                            else -> {
                                EventStore.replaceSource(old, url, found.title, found.feed?.items.orEmpty())
                                Toast.makeText(this, "Adresse modifiée", Toast.LENGTH_SHORT).show(); build()
                            }
                        }
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /** Reddit only hands out community icons to its API: ask for the user's own (free) app ID. */
    private fun redditIcons() {
        val input = EditText(this).apply {
            hint = "App ID (the code under the app's name)"
            setSingleLine()
            setText(EventStore.redditClientId.orEmpty())
        }
        val msg = "Reddit only gives subreddit and user icons to apps using its API. To use your own free app ID:\n\n" +
            "1. Signed in to Reddit, open reddit.com/prefs/apps\n" +
            "2. Tap \"create another app\", choose \"installed app\", give it any name, and use http://localhost as the redirect URI\n" +
            "3. Copy the ID shown under the app's name and paste it here\n\n" +
            "It's only used to read icons; nothing is posted and you aren't signed in here."
        val box = LinearLayout(this).apply { setPadding(N9.ipx(24), N9.ipx(8), N9.ipx(24), 0); addView(input) }
        dialog().setTitle("Reddit icons").setMessage(msg).setView(box)
            .setPositiveButton("Save") { _, _ ->
                val id = input.text.toString().trim()
                if (id.isEmpty()) { EventStore.setRedditClientId(null); build(); return@setPositiveButton }
                Toast.makeText(this, "Checking the app ID…", Toast.LENGTH_SHORT).show()
                Thread {
                    val ok = runCatching { Rss.redditToken(id) != null }.getOrDefault(false)
                    runOnUiThread {
                        if (ok) { EventStore.setRedditClientId(id); Toast.makeText(this, "Reddit icons on — refreshing the feed", Toast.LENGTH_SHORT).show() }
                        else Toast.makeText(this, "Reddit didn't accept that app ID", Toast.LENGTH_LONG).show()
                        build()
                    }
                }.start()
            }
            .setNeutralButton("Turn off") { _, _ -> EventStore.setRedditClientId(null); build() }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /** Weather beside the date: the phone's location, a city, or off. */
    /** Android's photo picker (no storage permission needed). */
    private fun pickWallpaper(fromTheme: Boolean = false) {
        pickingThemeImage = fromTheme
        // Android's file chooser rather than the photo picker: the picker serves a filtered copy
        // (location removed) that came out damaged for some Samsung photos, cutting the wallpaper off.
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(i, REQ_WALLPAPER) }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode == RESULT_OK && uri != null && requestCode == REQ_BACKUP) {
            Thread {
                val ok = Backup.save(this, uri)
                runOnUiThread { Toast.makeText(this, if (ok) "Home backed up" else "Couldn't save the backup", Toast.LENGTH_SHORT).show() }
            }.start()
            return
        }
        if (resultCode == RESULT_OK && uri != null && requestCode == REQ_RESTORE) {
            Thread {
                val b = Backup.read(this, uri)
                runOnUiThread {
                    if (b == null) { Toast.makeText(this, "That isn't a Meego Update backup", Toast.LENGTH_SHORT).show(); return@runOnUiThread }
                    val date = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(b.optLong("saved")))
                    dialog().setTitle("Restore this backup?")
                        .setMessage("From $date. Your current layout, folders, wallpaper, feed and weather settings will be replaced.")
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Restore") { _, _ ->
                            Thread {
                                Backup.restore(this, b)
                                // Home keeps its settings in memory: start it afresh with the restored ones.
                                runOnUiThread {
                                    startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                                    android.os.Handler(mainLooper).postDelayed({ Runtime.getRuntime().exit(0) }, 300)
                                }
                            }.start()
                        }.show()
                }
            }.start()
            return
        }
        if (resultCode == RESULT_OK && uri != null && requestCode == REQ_OPML) {
            importOpml(uri)
            return
        }
        if (resultCode == RESULT_OK && uri != null && requestCode == REQ_EPUB) {
            TodayExtras.setEpub(this, uri) { ok ->
                Toast.makeText(this, if (ok) "Livre ajouté au feed : " + (TodayExtras.epubTitle ?: "") else "Ce fichier n'est pas un EPUB lisible", Toast.LENGTH_SHORT).show()
                build()
            }
            return
        }
        if (requestCode != REQ_WALLPAPER || resultCode != RESULT_OK || uri == null) return
        val fromTheme = pickingThemeImage
        pickingThemeImage = false
        Thread {
            // A chosen picture becomes the image theme: palette extracted from
            // it, current Android wallpaper updated to match.
            val ok = Wallpaper.save(this, uri) &&
                MeegoTheme.applyFromSavedWallpaper(this, MeegoTheme.MODE_IMAGE, "Image du téléphone")
            runOnUiThread {
                if (!ok) Toast.makeText(this, "Couldn't use that picture", Toast.LENGTH_SHORT).show()
                else if (fromTheme) Toast.makeText(this, "Thème image appliqué, couleurs coordonnées", Toast.LENGTH_SHORT).show()
                N9.init(this)
                build()
            }
        }.start()
    }

    private fun chooseWeather() {
        dialog().setTitle("Weather")
            .setItems(arrayOf("Where I am", "Choose a city", "Off")) { _, i ->
                when (i) {
                    0 -> if (Weather.hasLocationPermission()) { Weather.useLocation(); build() }
                        else requestPermissions(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOCATION)
                    1 -> askCity()
                    else -> { Weather.setOff(); build() }
                }
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun askCity() {
        val input = EditText(this).apply { hint = "City, e.g. Auckland"; setSingleLine() }
        val box = LinearLayout(this).apply { setPadding(N9.ipx(24), N9.ipx(8), N9.ipx(24), 0); addView(input) }
        dialog().setTitle("Choose a city").setView(box)
            .setPositiveButton("Use") { _, _ ->
                val q = input.text.toString().trim()
                if (q.isEmpty()) return@setPositiveButton
                Weather.useCity(q) { found ->
                    Toast.makeText(this, found?.let { "Weather for $it" } ?: "Couldn't find $q", Toast.LENGTH_SHORT).show()
                    build()
                }
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIF_TEST) {
            if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                runNotificationSelfTest()
            } else {
                Toast.makeText(this,
                    "Sans permission de notification, l'auto-test ne peut pas partir",
                    Toast.LENGTH_LONG).show()
                build()
            }
            return
        }
        if (requestCode != REQ_LOCATION) return
        if (Weather.hasLocationPermission()) Weather.useLocation()
        else Toast.makeText(this, "Without location access, choose a city instead", Toast.LENGTH_LONG).show()
        build()
    }

    companion object {
        private const val REQ_LOCATION = 0x7E
        private const val REQ_WALLPAPER = 0x7F
        private const val REQ_BACKUP = 0x80
        private const val REQ_RESTORE = 0x81
        private const val REQ_EPUB = 0x82
        private const val REQ_OPML = 0x83
        private const val REQ_NOTIF_TEST = 0x84
        const val EXTRA_PANEL = "panel"
    }

    /**
     * Moteur de recherche podcast / RSS : taper un nom suffit, toucher un
     * résultat l'ajoute. Apple Podcasts donne l'adresse RSS des podcasts,
     * Feedly celle des flux ; aucun compte ni clé. L'After Foot est proposé
     * directement, sans recherche.
     */
    private fun searchFeed() {
        val destination = "Flux RSS"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(N9.ipx(20), N9.ipx(18), N9.ipx(20), N9.ipx(12))
        }
        root.addView(text("Rechercher un podcast ou un flux RSS", 28f, Color.WHITE, bold = true))
        root.addView(text("Tape un nom, puis touche un résultat pour l'ajouter à $destination. " +
            "Aucune adresse à connaître.", 20f, N9.COLOR_INVERTED_SECONDARY_FOREGROUND, light = true).apply {
            setPadding(0, N9.ipx(6), 0, N9.ipx(14))
        })

        val input = EditText(this).apply {
            hint = "Ex. After Foot, France Inter, Le Monde, Arte…"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF8C8C8C.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_PX, N9.px(24f))
            typeface = N9.regular
            setPadding(N9.ipx(18), N9.ipx(14), N9.ipx(18), N9.ipx(14))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF1C1C1C.toInt())
                cornerRadius = N9.px(18f)
                setStroke(N9.ipx(1), 0xFF3A3A3A.toInt())
            }
        }
        val searchButton = android.widget.Button(this).apply {
            text = "Rechercher"
            isAllCaps = false
            setTextColor(if (MeegoTheme.isMatrix(this@SettingsActivity)) Color.BLACK else Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, N9.px(22f))
            typeface = N9.bold
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(MeegoTheme.accent(this@SettingsActivity))
                cornerRadius = N9.px(18f)
            }
        }
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        searchRow.addView(input, LinearLayout.LayoutParams(0, N9.ipx(72), 1f).apply { marginEnd = N9.ipx(10) })
        searchRow.addView(searchButton, LinearLayout.LayoutParams(N9.ipx(170), N9.ipx(72)))
        root.addView(searchRow)

        val status = text("", 20f, 0xFFBDBDBD.toInt(), light = true).apply {
            setPadding(0, N9.ipx(12), 0, N9.ipx(8))
        }
        root.addView(status)

        val resultsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            addView(resultsBox)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val afterFoot = Rss.SearchResult(
            title = Rss.AFTER_FOOT_NAME,
            subtitle = "RMC · Sport · Football",
            description = "Le podcast de L'After Foot, ajouté directement sans adresse à coller.",
            url = Rss.AFTER_FOOT_URL,
            imageUrl = null,
            podcast = true,
        )
        var lastResults: List<Rss.SearchResult> = listOf(afterFoot)
        var generation = 0
        val adding = HashSet<String>()
        var searchAlert: android.app.AlertDialog? = null

        fun normalizedFeedUrl(url: String): String = url.trim().lowercase()
            .removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')

        /** Ce flux est-il déjà dans la liste, même sous une variante de l'adresse ? */
        fun existingFeed(url: String): String? {
            val wanted = normalizedFeedUrl(url)
            return EventStore.rssSources.firstOrNull { normalizedFeedUrl(it) == wanted }
        }

        fun loadArtwork(image: android.widget.ImageView, result: Rss.SearchResult) {
            val imageUrl = result.imageUrl ?: return
            val key = "search:$imageUrl"
            synchronized(previews) { previews[key] }?.let {
                image.setImageBitmap(it)
                return
            }
            image.tag = imageUrl
            worker.execute {
                val bmp = runCatching {
                    val bytes = java.net.URL(imageUrl).openStream().use { it.readBytes() }
                    if (bytes.size > 4 * 1024 * 1024) null
                    else android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?.let { EventStore.scaleDown(it, N9.ipx(96)) }
                }.getOrNull()
                if (bmp != null) {
                    synchronized(previews) { previews[key] = bmp }
                    runOnUiThread { if (image.tag == imageUrl) image.setImageBitmap(bmp) }
                }
            }
        }

        fun render(results: List<Rss.SearchResult>) {
            lastResults = results
            resultsBox.removeAllViews()
            for (result in results) {
                val already = existingFeed(result.url)
                val busy = result.url in adding
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = N9.ipx(96)
                    setPadding(N9.ipx(8), N9.ipx(10), N9.ipx(8), N9.ipx(10))
                    background = pressedBg()
                    alpha = if (busy) 0.55f else 1f
                }
                val image = android.widget.ImageView(this).apply {
                    setImageBitmap(EventStore.masked(N9.bitmap(this@SettingsActivity, R.drawable.n9_app_rss)))
                    scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                }
                row.addView(image, LinearLayout.LayoutParams(N9.ipx(72), N9.ipx(72)).apply { marginEnd = N9.ipx(16) })
                loadArtwork(image, result)

                val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                texts.addView(text(result.title, 24f, Color.WHITE, bold = true).apply {
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                val type = if (result.podcast) "🎧 Podcast" else "📰 Flux RSS"
                val subtitle = listOf(type, result.subtitle).filter { it.isNotEmpty() }.joinToString(" · ")
                texts.addView(text(subtitle, 19f, 0xFF9E9E9E.toInt(), light = true).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                if (result.description.isNotEmpty()) texts.addView(
                    text(result.description, 19f, N9.COLOR_INVERTED_SECONDARY_FOREGROUND, light = true).apply {
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    })
                row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(text(when {
                    busy -> "…"
                    already != null -> "✓"
                    else -> "+"
                }, 34f, if (already != null) 0xFF7ED957.toInt() else N9.COLOR_ACCENT1, bold = true).apply {
                    gravity = Gravity.CENTER
                    contentDescription = when {
                        busy -> "Ajout en cours"
                        already != null -> "Déjà ajouté aux flux RSS — toucher pour le voir dans le menu"
                        else -> "Ajouter ${result.title}"
                    }
                }, LinearLayout.LayoutParams(N9.ipx(56), N9.ipx(64)))

                row.setOnClickListener {
                    when {
                        busy -> Unit
                        already != null -> {
                            Toast.makeText(this,
                                "${result.title} est déjà dans les flux RSS : le voici dans le menu",
                                Toast.LENGTH_LONG).show()
                            searchAlert?.dismiss()
                            showFeedInMenu(already)
                        }
                        else -> {
                            adding += result.url
                            status.text = "Vérification et ajout de ${result.title}…"
                            render(lastResults)
                            Rss.resolve(this, Rss.Kind.WEBSITE, result.url) { found ->
                                runOnUiThread {
                                    adding -= result.url
                                    val url = found.url
                                    when {
                                        url == null -> {
                                            status.text = "Ce flux n'a pas répondu. Essaie un autre résultat."
                                            Toast.makeText(this, found.error, Toast.LENGTH_LONG).show()
                                            render(lastResults)
                                        }
                                        existingFeed(url) != null -> {
                                            Toast.makeText(this,
                                                "${result.title} est déjà dans les flux RSS : le voici dans le menu",
                                                Toast.LENGTH_LONG).show()
                                            searchAlert?.dismiss()
                                            showFeedInMenu(existingFeed(url)!!)
                                        }
                                        else -> {
                                            EventStore.addSource(url, result.title, found.feed?.items.orEmpty())
                                            Toast.makeText(this,
                                                "✓ ${result.title} ajouté aux flux RSS : le voici dans le menu",
                                                Toast.LENGTH_LONG).show()
                                            searchAlert?.dismiss()
                                            showFeedInMenu(url)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                resultsBox.addView(row, LinearLayout.LayoutParams(-1, -2))
                resultsBox.addView(View(this).apply { setBackgroundColor(0xFF262626.toInt()) },
                    LinearLayout.LayoutParams(-1, N9.ipx(1)))
            }
            scroll.scrollTo(0, 0)
        }

        fun runSearch() {
            val query = input.text.toString().trim()
            if (query.isEmpty()) {
                status.text = "Suggestion directe, ou tape un nom ci-dessus."
                render(listOf(afterFoot))
                return
            }
            val mine = ++generation
            searchButton.isEnabled = false
            status.text = "Recherche de « $query »…"
            Rss.search(query) { results, error ->
                runOnUiThread {
                    if (mine != generation) return@runOnUiThread
                    searchButton.isEnabled = true
                    val lower = query.lowercase()
                    val pinned = if ("after" in lower || "foot" in lower || "rmc" in lower)
                        listOf(afterFoot) else emptyList()
                    val merged = (pinned + results).distinctBy { it.url }
                    status.text = when {
                        error != null -> error
                        merged.isEmpty() -> "Aucun podcast ni flux trouvé pour « $query ». " +
                            "Essaie le nom du site ou de l'émission, sans l'adresse."
                        else -> "${merged.size} résultat(s) : touche + pour ajouter à $destination."
                    }
                    render(merged)
                }
            }
        }

        searchButton.setOnClickListener { runSearch() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                runSearch()
                true
            } else false
        }
        status.text = "Suggestion directe, ou tape un nom ci-dessus."
        render(listOf(afterFoot))

        val alert = dialog()
            .setView(root)
            .setNegativeButton("Fermer", null)
            .create()
        searchAlert = alert
        alert.setOnShowListener {
            alert.window?.setLayout(
                minOf((resources.displayMetrics.widthPixels * 0.96f).toInt(), N9.ipx(760f)),
                (resources.displayMetrics.heightPixels * 0.88f).toInt(),
            )
            input.requestFocus()
        }
        alert.show()
    }

    private fun addAccount() {
        val kinds = Rss.Kind.values()
        dialog().setTitle("Ajouter un flux RSS ou podcast")
            .setItems(kinds.map { it.label }.toTypedArray()) { _, i -> askAccount(kinds[i]) }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun askAccount(kind: Rss.Kind) {
        val input = EditText(this).apply {
            hint = kind.hint
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        val box = LinearLayout(this).apply { setPadding(N9.ipx(24), N9.ipx(8), N9.ipx(24), 0); addView(input) }
        dialog().setTitle(kind.label).setView(box)
            .setPositiveButton("Add") { _, _ ->
                val v = input.text.toString().trim()
                if (v.isEmpty()) return@setPositiveButton
                Toast.makeText(this, "Looking up $v…", Toast.LENGTH_SHORT).show()
                Rss.resolve(this, kind, v) { found ->
                    runOnUiThread {
                        val url = found.url
                        if (url == null) Toast.makeText(this, found.error, Toast.LENGTH_LONG).show()
                        else {
                            EventStore.addSource(url, found.title, found.feed?.items.orEmpty())
                            Toast.makeText(this, "Added ${found.title ?: v}", Toast.LENGTH_SHORT).show()
                            build()
                        }
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
}
