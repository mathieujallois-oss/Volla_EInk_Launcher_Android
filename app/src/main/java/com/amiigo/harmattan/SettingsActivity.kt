package com.amiigo.harmattan

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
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
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); isFillViewport = true }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(N9.ipx(16), N9.ipx(24), N9.ipx(16), N9.ipx(24)) }
        scroll.addView(list)
        if (panel == null) {
            setContentView(scroll)
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                @Suppress("DEPRECATION")
                v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom); insets
            }
        } else {
            // The Customize sheet: Done floats at the bottom over a dark gradient, as Back to top does.
            val frame = android.widget.FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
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
                column.setPadding(0, insets.systemWindowInsetTop, 0, 0)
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
    private val indent get() = N9.ipx(16)

    private fun pressedBg() = android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), android.graphics.drawable.ColorDrawable(0x1AFFFFFF))
        addState(intArrayOf(), android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
    }

    /** Flux que le menu doit montrer après un ajout depuis la recherche. */
    private var highlightedFeedKind: String? = null
    private var highlightedFeedUrl: String? = null

    private fun feedRowBackground(kind: String?, url: String): android.graphics.drawable.Drawable =
        if (kind == highlightedFeedKind && url == highlightedFeedUrl)
            android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed),
                    android.graphics.drawable.ColorDrawable(0x552E7D32))
                addState(intArrayOf(), android.graphics.drawable.ColorDrawable(0x332E7D32))
            }
        else pressedBg()

    /** Fait défiler le menu jusqu'au flux ajouté, une fois la liste reconstruite. */
    private fun revealHighlightedFeedRow(kind: String?, url: String, row: View) {
        if (kind != highlightedFeedKind || url != highlightedFeedUrl) return
        row.postDelayed({
            if (kind != highlightedFeedKind || url != highlightedFeedUrl) return@postDelayed
            scroll.smoothScrollTo(0, maxOf(0, row.top - N9.ipx(90)))
            highlightedFeedKind = null
            highlightedFeedUrl = null
        }, 120)
    }

    /** Reconstruit le bon menu et y montre le flux ajouté ou déjà présent. */
    private fun showFeedInMenu(kind: String?, url: String) {
        highlightedFeedKind = kind
        highlightedFeedUrl = url
        // Les sources générales ne sont listées que dans le menu Feed :
        // si le flux y est déjà, on ouvre ce menu au lieu de le laisser invisible.
        if (kind == null) {
            if (panel != null) intent?.putExtra(EXTRA_PANEL, "feed")
            else page = "Feed"
        }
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
        label("Scaling")
        sizeSlider("scale_apps", Apps.appsScale, StepSlider.Glyph.ICON) { preview?.uiScale = it }

        label("Text size")
        val texts = listOf(0.7f, 0.8f, 0.9f, 1f, 1.1f, 1.2f, 1.3f)
        list.addView(StepSlider(this, texts.size, closeTo(texts, Apps.textScale).let { if (it < 0) 3 else it }, StepSlider.Glyph.TEXT,
            onMove = { i -> preview?.textScale = texts[i] }, onPick = { i -> Apps.setTextScale(texts[i]) }))

        label("Icon size")
        val sizes = listOf(0.7f, 0.8f, 0.9f, 1f, 1.1f, 1.2f, 1.3f)
        list.addView(StepSlider(this, sizes.size, closeTo(sizes, Apps.iconScale).let { if (it < 0) 3 else it }, StepSlider.Glyph.ICON,
            onMove = { i -> preview?.iconScale = sizes[i] },
            onPick = { i ->
                // Rebuilding every icon takes a moment: only once the finger lets go.
                Apps.setIconScale(sizes[i])
                preview?.icons = Apps.all.take(28).map { it.icon to it.label }; preview?.badges = Apps.all.take(28).map { EventStore.badgeCounts[it.pkg] ?: 0 }
            }))

        // Icons, then their shape: camera-scene style grids, each tile showing the icon it gives.
        val sample = Apps.all.firstOrNull { Apps.roleOf(it.pkg) == "telephony" } ?: Apps.all.firstOrNull { !Apps.isSearch(it) }
        // Shapes shown on an ordinary app (N9 artwork keeps the N9 squircle in some shapes).
        val shapeSample = Apps.all.firstOrNull { Apps.roleOf(it.pkg) == null && !Apps.isSearch(it) } ?: sample
        val tileIcon = N9.ipx(46f)
        label("Icons")
        val packs = IconPacks.installed(this)
        val styles = listOf(Apps.STYLE_N9 to "N9", Apps.STYLE_APP to "App icons") + packs.map { it.pkg to it.label }
        val styleGrid = IconChoices(this, styles.map { it.second }, styles.indexOfFirst { it.first == Apps.iconStyle }.coerceAtLeast(0)) { i ->
            Apps.setIconStyle(styles[i].first)
            refreshAppsPreview()
        }
        list.addView(styleGrid, LinearLayout.LayoutParams(-1, -2).apply { topMargin = N9.ipx(6) })
        label("Icon shape")
        val shapes = Apps.SHAPES.entries.toList()
        lateinit var shapeGrid: IconChoices
        shapeGrid = IconChoices(this, shapes.map { it.value }, shapes.indexOfFirst { it.key == Apps.iconShape }.coerceAtLeast(0)) { i ->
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
        Section("Appearance", R.drawable.n9_settings_personalize, { "Sizes, icons, gesture bar" }) { appearancePage() },
        Section("Status bar", R.drawable.n9_settings_battery, { if (Apps.systemStatusBar) "Android's status bar" else "N9 status bar" }) { statusBar() },
        Section("Applications", R.drawable.n9_settings_applications, {
            val n = Apps.hidden.count { k -> Apps.installed.any { it.key == k } }
            if (n == 0) "No hidden apps" else "$n hidden apps" }) { applications() },
        Section("Overview", R.drawable.n9_settings_overview, {
            if (SystemRecents.granted()) "Matches the system's recent apps" else "Follows the apps you open" }) { openApps() },
        Section("Today", R.drawable.n9_settings_time_date, {
            when (Weather.mode) { Weather.MODE_OFF -> "Notifications, weather off"; else -> "Notifications, weather" } }) { today() },
        Section("Feed", R.drawable.n9_settings_notification, {
            val n = EventStore.rssSources.size; if (n == 0) "Social apps" else "Social apps, $n sources" }) { feed() },
        Section("About", R.drawable.n9_settings_description, { "Version $version" }) { about() },
    ) }

    private fun permissionsSummary(): String {
        val isHome = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName == packageName
        return if (isHome && notificationsAllowed() && Apps.hasUsageAccess()) "All allowed" else "Some need your OK"
    }

    private fun notificationsAllowed(): Boolean {
        val listener = ComponentName(this, EventsListenerService::class.java).flattenToString()
        return Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(listener) == true
    }

    private fun build() {
        val y = scroll.scrollY
        list.removeAllViews()
        val sheet = panel
        if (sheet != null) {
            list.setPadding(indent, N9.ipx(36), indent, N9.ipx(160))
            // Rows fade out as they scroll up under the preview, instead of being cut off.
            scroll.isVerticalFadingEdgeEnabled = true
            scroll.setFadingEdgeLength(N9.ipx(56))
            pinned?.removeAllViews()
            if (sheet == "feed") {
                // Feeds: its own page, a title and no preview.
                sheetHeader(getString(R.string.feeds))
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
                    icons = Apps.all.take(28).map { it.icon to it.label }; badges = Apps.all.take(28).map { EventStore.badgeCounts[it.pkg] ?: 0 }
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
            for (sec in sections) item(sec.name, sec.summary(), sec.icon) { goTo(sec.name) }
        } else {
            header(p.name)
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
        if (panel != null) closeSheet()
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
        appearance()
        group("Gestures")
        switchItem("Double tap to sleep", "On an empty part of home or the status bar", Sleep.enabled(this)) { on ->
            Sleep.setEnabled(this, on)
            // Without Shizuku, the screen is turned off by Meego Update's accessibility service.
            if (on && !Sleep.ready(this)) {
                if (android.os.Build.VERSION.SDK_INT < 28) Toast.makeText(this, "Needs Shizuku on this Android version", Toast.LENGTH_LONG).show()
                else dialog().setTitle("Turn on the sleep service")
                    .setMessage("To turn the screen off, Meego Update needs its accessibility service (it doesn't read anything on screen). " +
                        "In the next screen, tap \"Meego Update: double tap to sleep\" and switch it on.")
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
        switchItem("Scroll bars", "Shown while a view scrolls", Apps.showScrollbars) { Apps.setShowScrollbars(it) }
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
        dialog().setTitle("Rename ${e.label}").setView(box)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton("Original name") { _, _ -> Apps.setLabel(e.key, null); build(); refreshAppsPreview() }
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
        head.addView(android.widget.ImageView(this).apply { setImageBitmap(N9.bitmap(this@SettingsActivity, R.drawable.n9_app_theme)) },
            LinearLayout.LayoutParams(N9.ipx(80), N9.ipx(80)).apply { marginEnd = N9.ipx(20) })
        head.addView(text(getString(R.string.app_name), 32f, Color.WHITE))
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

    /** The newest release on GitHub; offers it when it's newer than this one. */
    private fun checkForUpdate() {
        Toast.makeText(this, "Checking for updates…", Toast.LENGTH_SHORT).show()
        Thread {
            val repo = "mathieujallois-oss/Meego_Update"
            val found = runCatching {
                fun get(u: String) = (java.net.URL(u).openConnection() as java.net.HttpURLConnection).run {
                    setRequestProperty("Accept", "application/vnd.github+json"); connectTimeout = 8000; readTimeout = 8000
                    if (responseCode != 200) null else inputStream.use { it.readBytes().decodeToString() }
                }
                get("https://api.github.com/repos/$repo/releases/latest")?.let { org.json.JSONObject(it).let { o -> o.getString("tag_name") to o.optString("html_url") } }
                    ?: get("https://api.github.com/repos/$repo/tags")?.let { org.json.JSONArray(it).getJSONObject(0).getString("name") to "https://github.com/$repo/releases" }
            }.getOrNull()
            runOnUiThread {
                if (found == null) { Toast.makeText(this, "Couldn't reach GitHub", Toast.LENGTH_SHORT).show(); return@runOnUiThread }
                val (tag, url) = found
                if (newer(tag, version)) dialog().setTitle("Update available")
                    .setMessage("Version ${tag.removePrefix("v")} is available. You have $version.")
                    .setNegativeButton("Later", null)
                    .setPositiveButton("Download") { _, _ -> runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.ifEmpty { "https://github.com/$repo/releases" }))) } }
                    .show()
                else Toast.makeText(this, "Meego Update is up to date", Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    /** Whether version [a] (e.g. "v1.0.2-beta") is newer than [b] ("1.0.1"), by its numbers. */
    private fun newer(a: String, b: String): Boolean {
        fun nums(s: String) = Regex("\\d+").findAll(s.substringBefore('-')).map { it.value.toInt() }.toList()
        val x = nums(a); val y = nums(b)
        for (i in 0 until maxOf(x.size, y.size)) { val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }; if (p != q) return p > q }
        return false
    }

    private fun refreshAppsPreview() { appsPreview?.icons = Apps.all.take(28).map { it.icon to it.label }; appsPreview?.badges = Apps.all.take(28).map { EventStore.badgeCounts[it.pkg] ?: 0 } }

    private fun applications() {
        val hiddenCount = Apps.hidden.count { k -> Apps.installed.any { it.key == k } }
        item("Hidden apps", if (hiddenCount == 0) "None — tap to choose apps to hide" else "$hiddenCount hidden — tap to change") {
            pickApps(this, "Hidden apps", "tap apps to hide them from Applications",
                Apps.installed.filter { it.pkg != packageName }.sortedBy { it.label.lowercase() }, Apps.hidden,
                keyOf = { it.key }, dim = true) { Apps.setHidden(it); build() }
        }
        // Dots or counts for apps with notifications (the N9 had neither).
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, N9.ipx(12), 0, N9.ipx(12)) }
        row.addView(text("Notification badges", 26f, Color.WHITE, bold = true))
        val modes = listOf(Apps.BADGES_OFF, Apps.BADGES_DOT, Apps.BADGES_COUNT)
        row.addView(Segments(this, listOf("Off", "Dot", "Count"), modes.indexOf(Apps.badges).coerceAtLeast(0), fit = true) { i ->
            Apps.setBadges(modes[i])
            appsPreview?.badgeMode = modes[i]
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = N9.ipx(10) })
        list.addView(row)
        lastRow = null
        if (!notificationsAllowed()) note("Badges need notification access (Permissions).")
        val renamed = Apps.installed.count { Apps.labelFor(it.key) != null }
        item("Rename apps", if (renamed == 0) "Tap an app to give it your own name" else "$renamed renamed") {
            pickApps(this, "Rename apps", "tap an app to rename it", Apps.all.sortedBy { it.label.lowercase() }, emptySet(),
                keyOf = { it.key }, dim = false, one = { e -> renameApp(e) }) {}
        }
    }

    private fun openApps() {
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
        val hasWall = Wallpaper.exists(this)
        item(if (hasWall) "Change wallpaper" else "Wallpaper", null) { pickWallpaper() }
        switchItem("Now Playing", null, NowPlayingWall.enabled(this)) { NowPlayingWall.init(this); NowPlayingWall.setEnabled(this, it) }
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
                // Turning it on applies the current picture straight away.
                if (on) Thread {
                    val ok = Wallpaper.applyToSystem(this)
                    runOnUiThread { Toast.makeText(this, if (ok) "Set as the phone's wallpaper" else "Android didn't accept the wallpaper", Toast.LENGTH_SHORT).show() }
                }.start()
            }
            if (hasWall) {
                note("Also sets the picture as Android's home wallpaper, so Recents shows the same one. The lock screen keeps its own.")
                item("Remove wallpaper", null, drill = false) { Wallpaper.remove(this); build() }
            }
        }
    }


    /** Les blocs personnels du feed, en option et dans l'ordre choisi dans cette vue. */
    private fun feedExtrasOptions() {
        group("Feed", labelled = true)
        switchItem("Citation", "La citation inspirante du jour dans le feed ; toucher la citation en montre une autre", TodayExtras.showQuote) { TodayExtras.showQuote = it }
        switchItem("Livre EPUB", "Ton livre en cours dans le feed, avec sa jaquette ; toucher l'ouvre dans le lecteur int\u00E9gr\u00E9 plein \u00E9cran, voix française de France", TodayExtras.showEpub) { TodayExtras.showEpub = it }
        if (TodayExtras.showEpub) item("Choisir le livre EPUB", TodayExtras.epubTitle ?: "Aucun livre choisi") { pickEpub() }
        switchItem("Horoscope", "L'horoscope du jour de ton signe dans le feed", TodayExtras.showHoroscope) { TodayExtras.showHoroscope = it }
        if (TodayExtras.showHoroscope) item("Signe", TodayExtras.SIGNS[TodayExtras.sign]) {
            dialog().setTitle("Signe").setItems(TodayExtras.SIGNS) { _, i -> TodayExtras.sign = i; build() }
                .setNegativeButton(android.R.string.cancel, null).show()
        }
        switchItem("Actualité", "Les titres des adresses ci-dessous dans le feed, ouverts au toucher", TodayExtras.showNews) { TodayExtras.showNews = it }
        feedUrlsOptions("news", "Adresses Actualité")
        switchItem("Info sport (RSS)", "Les titres des flux d'info sport ci-dessous dans le feed, ouverts en mode lecture au toucher", TodayExtras.showSport) { TodayExtras.showSport = it }
        feedUrlsOptions("sport", "Adresses info sport")
        switchItem("Sport en direct (ESPN)", "Scores ESPN en direct dans le feed, pour les seules compétitions cochées ci-dessous", TodayExtras.showEspnLive) { TodayExtras.showEspnLive = it }
        espnFollowOptions()
        switchItem("Jeux", "Bibliothèque Game Boy et Game Boy Color dans le feed, image du jeu en cours, console noir OLED", TodayExtras.showGames) { TodayExtras.showGames = it }
        if (TodayExtras.showGames) item("Ouvrir les jeux", TodayExtras.lastGameTitle(this) ?: "Ajouter une ROM .gb ou .gbc") { TodayExtras.openGames(this) }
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
            "Décochée, une compétition disparaît du feed aussitôt, sans toucher aux flux RSS d'info sport.")
        for ((cat, league) in TodayExtras.espnOptions) {
            switchItem(cat.glyph + " " + cat.label + " — " + league.label, null,
                TodayExtras.isEspnFollowed(cat, league)) { TodayExtras.setEspnFollowed(cat, league, it) }
        }
    }

    /**
     * Les adresses RSS/podcast d'un bloc du feed (Actualité ou Sport), toutes listées :
     * toucher une adresse pour la modifier ou la supprimer, bouton pour en ajouter une.
     */
    private fun feedUrlsOptions(kind: String, title: String) {
        group(title, labelled = true)
        val urls = TodayExtras.urlsFor(kind)
        if (urls.isEmpty()) note("Aucune adresse : ce bloc ne montrera aucun titre.")
        else note("Interrupteur : flux visible ou masqué dans le feed, sans le supprimer " +
            "(${TodayExtras.enabledUrlsFor(kind).size} activé(s) sur ${urls.size}). " +
            "Toucher le nom pour modifier ou supprimer l'adresse.")
        for (url in urls) feedUrlRow(kind, url)
        item("Rechercher un podcast ou un flux RSS", "Par nom, sans adresse à connaître") { searchFeed(kind) }
        item("Ajouter une adresse RSS ou podcast", null) { editFeedUrl(kind, null) }
        val defaults = if (kind == "sport") TodayExtras.DEFAULT_SPORT_URLS else TodayExtras.DEFAULT_NEWS_URLS
        if (urls != defaults) item("Rétablir les adresses d'origine", defaults.joinToString("\n")) {
            TodayExtras.resetUrls(kind); build()
        }
    }

    /**
     * Une adresse du feed : nom lisible et adresse entière, interrupteur pour
     * l'activer ou la masquer sans la supprimer ; toucher le nom pour la
     * modifier ou la supprimer. Masquée, la ligne est estompée.
     */
    private fun feedUrlRow(kind: String, url: String) {
        val name = TodayExtras.urlName(url)
            ?: runCatching { java.net.URL(url).host.removePrefix("www.") }.getOrDefault(url)
        val on = TodayExtras.isUrlEnabled(kind, url)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = N9.ipx(72)
            setPadding(indent, N9.ipx(6), indent, N9.ipx(6))
            background = feedRowBackground(kind, url)
            setOnClickListener { editFeedUrl(kind, url) }
        }
        row.addView(android.widget.ImageView(this).apply {
            setImageBitmap(EventStore.masked(N9.bitmap(this@SettingsActivity, R.drawable.n9_app_rss)))
            alpha = if (on) 1f else 0.4f
        }, LinearLayout.LayoutParams(N9.ipx(48), N9.ipx(48)).apply { marginEnd = N9.ipx(16) })
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            alpha = if (on) 1f else 0.45f
        }
        texts.addView(text(name, N9.FONT_DEFAULT, Color.WHITE).apply {
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        })
        texts.addView(text(url, N9.FONT_XSMALL, N9.COLOR_INVERTED_SECONDARY_FOREGROUND).apply {
            maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(N9Switch(this, on) { v -> TodayExtras.setUrlEnabled(kind, url, v); build() },
            LinearLayout.LayoutParams(N9.ipx(66), N9.ipx(42)).apply { marginStart = N9.ipx(12) })
        list.addView(row, fullWidth())
        revealHighlightedFeedRow(kind, url, row)
        lastRow = null
    }

    /** Ajoute ([old] nul) ou modifie une adresse RSS/podcast, vérifiée avant d'être gardée. */
    private fun editFeedUrl(kind: String, old: String?) {
        val bloc = if (kind == "sport") "info sport" else "Actualité"
        val input = EditText(this).apply {
            hint = "Adresse du flux RSS ou podcast"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(old.orEmpty())
            setSelection(text.length)
        }
        val box = LinearLayout(this).apply { setPadding(N9.ipx(24), N9.ipx(8), N9.ipx(24), 0); addView(input) }
        val builder = dialog()
            .setTitle(if (old == null) "Ajouter une adresse $bloc" else "Modifier l'adresse $bloc")
            .setView(box)
            .setPositiveButton(if (old == null) "Ajouter" else "Enregistrer") { _, _ ->
                val v = input.text.toString().trim()
                if (v.isEmpty() || v == old) return@setPositiveButton
                Toast.makeText(this, "Vérification de l'adresse…", Toast.LENGTH_SHORT).show()
                Rss.resolve(this, Rss.Kind.WEBSITE, v) { found ->
                    runOnUiThread {
                        val url = found.url
                        when {
                            url == null -> Toast.makeText(this, found.error, Toast.LENGTH_LONG).show()
                            url != old && url in TodayExtras.urlsFor(kind) ->
                                Toast.makeText(this, "Cette adresse est déjà dans $bloc", Toast.LENGTH_LONG).show()
                            old == null -> {
                                TodayExtras.setUrlName(url, found.title)
                                TodayExtras.addUrl(kind, url)
                                Toast.makeText(this, "Adresse ajoutée à $bloc", Toast.LENGTH_SHORT).show(); build()
                            }
                            else -> {
                                TodayExtras.setUrlName(url, found.title)
                                TodayExtras.replaceUrl(kind, old, url)
                                Toast.makeText(this, "Adresse $bloc modifiée", Toast.LENGTH_SHORT).show(); build()
                            }
                        }
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
        if (old != null) builder.setNeutralButton("Supprimer") { _, _ ->
            dialog().setTitle("Supprimer cette adresse $bloc ?")
                .setMessage(old)
                .setPositiveButton("Supprimer") { _, _ -> TodayExtras.removeUrl(kind, old); build() }
                .setNegativeButton(android.R.string.cancel, null).show()
        }
        builder.show()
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

    private fun feed() {
        feedExtrasOptions()
        val feedApps = EventStore.feedApps
        val feedNames = Apps.installed.filter { it.pkg in feedApps }.map { it.label }.distinct()
        item("Apps in the feed", if (feedNames.isEmpty()) "None" else feedNames.joinToString(", ")) { pickFeedApps() }
        note("Their notifications (new posts, comments, mentions) are kept in the feed. Facebook, Instagram, X " +
            "and Threads don't publish public feeds, so this is how their updates reach it.")
        val sources = EventStore.rssSources
        if (sources.isNotEmpty()) group("Sources")
        if (sources.isNotEmpty()) note("Interrupteur : source visible ou masquée dans le feed, sans la supprimer " +
            "(${EventStore.enabledRssSources.size} activée(s) sur ${sources.size}). " +
            "Toucher le nom pour modifier ou supprimer l'adresse.")
        for (url in sources) sourceRow(url)
        if (EventStore.rssSources.any { it.contains("reddit.com") }) {
            item("Reddit icons", if (EventStore.redditClientId != null) "On — subreddit and user icons come from Reddit"
                else "Letters for now — tap to add a Reddit app ID for the real icons") { redditIcons() }
        }
        item("Rechercher un podcast ou un flux RSS", "Par nom, sans adresse à connaître") { searchFeed(null) }
        item("Add a source", "Flux RSS, podcast ou compte") { addAccount() }
        item("Importer un fichier OPML", "Ajoute tous les flux du fichier aux sources, activables un par un") { pickOpml() }
    }

    // ---- dialogs ----

    private fun pickFeedApps() {
        // Known social apps first, then everything else that's installed; one cell per app.
        val byPkg = Apps.installed.filter { it.pkg != packageName }.associateBy { it.pkg }.values
        val social = byPkg.filter { it.pkg in EventStore.SOCIAL }.sortedBy { it.label.lowercase() }
        val others = byPkg.filter { it.pkg !in EventStore.SOCIAL }.sortedBy { it.label.lowercase() }
        pickApps(this, "Apps in the feed", "their notifications become feed posts", social + others,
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
            background = feedRowBackground(null, url)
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
        revealHighlightedFeedRow(null, url, row)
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
     * Importe les flux d'un fichier OPML dans les sources générales, activés et
     * activables un par un ensuite. Les flux déjà présents — y compris dans
     * Actualité et Sport — ne sont pas ajoutés en double.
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
            val known = (EventStore.rssSources + TodayExtras.urlsFor("news") + TodayExtras.urlsFor("sport")).toSet()
            val feeds = Regex("<outline\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(text)
                .map { m -> attr(m.value, "xmlUrl") to attr(m.value, "text").ifEmpty { attr(m.value, "title") } }
                .filter { it.first.startsWith("http") && it.first !in known }
                .distinctBy { it.first }.toList()
            val added = EventStore.importSources(feeds)
            runOnUiThread {
                Toast.makeText(this, when {
                    feeds.isEmpty() && text.isEmpty() -> "Fichier OPML illisible"
                    added == 0 -> "Aucun nouveau flux : ils sont déjà dans le feed"
                    else -> "$added flux OPML ajouté(s) aux sources"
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
    private fun pickWallpaper() {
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
        Thread {
            val ok = Wallpaper.save(this, uri)
            if (ok && Wallpaper.shareWithSystem(this)) Wallpaper.applyToSystem(this)
            runOnUiThread { if (!ok) Toast.makeText(this, "Couldn't use that picture", Toast.LENGTH_SHORT).show(); build() }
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
        const val EXTRA_PANEL = "panel"
    }

    /**
     * Moteur de recherche podcast / RSS : taper un nom suffit, toucher un
     * résultat l'ajoute. Apple Podcasts donne l'adresse RSS des podcasts,
     * Feedly celle des flux ; aucun compte ni clé. L'After Foot est proposé
     * directement, sans recherche.
     */
    private fun searchFeed(kind: String?) {
        val destination = when (kind) {
            "sport" -> "Info sport"
            "news" -> "Actualité"
            else -> "Sources du feed"
        }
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
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, N9.px(22f))
            typeface = N9.bold
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF1565C0.toInt())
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

        /** Où ce flux est déjà rangé, même si l'annuaire donne une variante de l'adresse. */
        fun existingFeed(url: String): Triple<String?, String, String>? {
            val wanted = normalizedFeedUrl(url)
            TodayExtras.urlsFor("sport").firstOrNull { normalizedFeedUrl(it) == wanted }
                ?.let { return Triple("sport", it, "Info sport") }
            TodayExtras.urlsFor("news").firstOrNull { normalizedFeedUrl(it) == wanted }
                ?.let { return Triple("news", it, "Actualité") }
            EventStore.rssSources.firstOrNull { normalizedFeedUrl(it) == wanted }
                ?.let { return Triple(null, it, "Sources du feed") }
            return null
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
                        already != null -> "Déjà ajouté dans ${already.third} — toucher pour le voir dans le menu"
                        else -> "Ajouter ${result.title}"
                    }
                }, LinearLayout.LayoutParams(N9.ipx(56), N9.ipx(64)))

                row.setOnClickListener {
                    when {
                        busy -> Unit
                        already != null -> {
                            Toast.makeText(this,
                                "${result.title} est déjà dans ${already.third} : le voici dans le menu",
                                Toast.LENGTH_LONG).show()
                            searchAlert?.dismiss()
                            showFeedInMenu(already.first, already.second)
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
                                            val existing = existingFeed(url)!!
                                            Toast.makeText(this,
                                                "${result.title} est déjà dans ${existing.third} : le voici dans le menu",
                                                Toast.LENGTH_LONG).show()
                                            searchAlert?.dismiss()
                                            showFeedInMenu(existing.first, existing.second)
                                        }
                                        kind != null -> {
                                            TodayExtras.setUrlName(url, result.title)
                                            TodayExtras.addUrl(kind, url)
                                            Toast.makeText(this,
                                                "✓ ${result.title} ajouté à $destination : le voici dans le menu",
                                                Toast.LENGTH_LONG).show()
                                            searchAlert?.dismiss()
                                            showFeedInMenu(kind, url)
                                        }
                                        else -> {
                                            EventStore.addSource(url, result.title, found.feed?.items.orEmpty())
                                            Toast.makeText(this,
                                                "✓ ${result.title} ajouté aux sources : le voici dans le menu",
                                                Toast.LENGTH_LONG).show()
                                            searchAlert?.dismiss()
                                            showFeedInMenu(null, url)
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
                (resources.displayMetrics.widthPixels * 0.96f).toInt(),
                (resources.displayMetrics.heightPixels * 0.88f).toInt(),
            )
            input.requestFocus()
        }
        alert.show()
    }

    private fun addAccount() {
        val kinds = Rss.Kind.values()
        val labels = listOf("🔎 Rechercher un podcast ou un flux RSS") + kinds.map { it.label }
        dialog().setTitle("Add posts from")
            .setItems(labels.toTypedArray()) { _, i ->
                if (i == 0) searchFeed(null) else askAccount(kinds[i - 1])
            }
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
