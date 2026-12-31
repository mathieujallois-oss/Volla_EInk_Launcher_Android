package com.amiigo.harmattan

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Rect

import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout

/**
 * Harmattan home. Views on the ring, in swipe order: Launcher → Switcher → Events.
 * The N9 status bar replaces Android's; the navigation bar is left to the system.
 */
class HomeActivity : Activity() {
    companion object {
        const val LAUNCHER = 0
        const val SWITCHER = 1
        const val EVENTS = 2

        /** Slide up from the bottom (ActiveFramesGesture): land on Overview, not Applications. */
        const val EXTRA_SHOW_FRAMES = "show_frames"
        /** Finger speed (dp/s) at release, so Active Frames settles at the gesture's pace. */
        const val EXTRA_FRAMES_VELOCITY = "frames_velocity"
        /** "opened" (our strip) or "redirected" (Android Recents bounced). */
        const val EXTRA_FRAMES_SOURCE = "frames_source"

        /** About → Take the tour: show the tour when home is shown again. */
        var pendingTour = false

        /** Go back into Home settings on this panel when home is shown again (after the sheet, or a rebuild). */
        var reopenCustomize: Int? = null
    }

    private lateinit var root: FrameLayout
    private lateinit var home: SwipeHome
    private lateinit var statusBar: StatusBarView
    private lateinit var gradient: GradientOverlay
    private lateinit var launcher: LauncherPanel
    private lateinit var switcher: SwitcherPanel
    private lateinit var events: EventsPanel
    private lateinit var animator: LaunchAnimator
    private var leftHome = false
    private var resumed = false
    private var pendingShowFrames = false
    private var pendingFramesVelocity = 0f
    private var pendingFramesSource: String? = null

    /**
     * How long Active Frames takes to settle, matched to how it was triggered: a fast flick
     * lands quickly, a slow deliberate slide settles gently, and a bounce from Android's own
     * Recents (already animated by the system, finger held) is shortest of all, so the two
     * animations read as one motion instead of a second, slower minimise.
     */
    private fun framesSettleMs(): Long = when {
        // The veil is the one animation of the bottom gesture; this only
        // paces a panel slide when frames are asked for while already home.
        pendingFramesSource == "redirected" -> 420L
        pendingFramesVelocity >= 1400f -> 440L
        pendingFramesVelocity >= 800f -> 520L
        pendingFramesVelocity >= 350f -> 600L
        pendingShowFrames || pendingFramesSource != null -> 680L
        else -> LaunchAnimator.CLOSE_MS
    }

    /** Wait for the system's home transition before settling: less when the gesture was fast. */
    private fun framesWaitMs(): Long = when {
        pendingFramesSource == "redirected" -> 60L
        pendingFramesVelocity >= 800f -> 120L
        pendingFramesVelocity >= 350f -> 180L
        else -> LaunchAnimator.MAX_WAIT_MS
    }

    // ---- Home settings: the panels zoomed out (see CustomizeOverlay) ----
    private lateinit var customize: CustomizeOverlay
    private lateinit var wallpaper: WallpaperView
    private lateinit var search: SearchOverlay
    private lateinit var dock: DockView
    private lateinit var dockBackdrop: DockBackdropView
    private var dockWave: android.animation.ValueAnimator? = null

    /** Off to one of home's own sheets (Feed): coming back is not a return from an app. */
    private var inOwnSheet = false

    /** Home's settings (the full list), coming back to Today. */
    fun openSettings() {
        inOwnSheet = true
        openHomeSettings(this)
    }

    /** The feed's settings, as their own sheet over Today. */
    fun openFeedSheet() {
        inOwnSheet = true
        startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PANEL, "feed"))
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.sheet_in, R.anim.hold)
    }

    fun openSearch() {
        if (customizing) return
        if (::dock.isInitialized) dock.show(false)
        search.top0 = home.top
        search.open()
    }

    /**
     * Transparency wave: everything behind the dock (wallpaper, panels,
     * gradient, status bar) is erased from the BOTTOM of the screen towards
     * the TOP — a soft front rises with the dock, never in from the sides —
     * until only the dock stays lit on pure OLED black. Dismissing the dock
     * runs the wave back down: the home reappears from the top, the bottom
     * (where the dock is leaving) last. The views behind keep their alpha;
     * the wave alone does the erasing, so nothing is left half-faded.
     */
    private fun fadeDockBackdrop(on: Boolean) {
        if (!::dockBackdrop.isInitialized) return
        dockWave?.cancel()
        // Whatever an older fade left behind, the home itself stays opaque.
        for (v in listOf(wallpaper, home, gradient, statusBar)) {
            v.animate().cancel()
            if (v !== statusBar && v !== gradient || !customizing) v.alpha = 1f
        }
        dockBackdrop.visibility = View.VISIBLE
        dockWave = android.animation.ValueAnimator
            .ofFloat(dockBackdrop.progress, if (on) 1f else 0f).apply {
                duration = if (on) 560 else 460
                interpolator = Ease.inOutExpo
                addUpdateListener { dockBackdrop.progress = it.animatedValue as Float }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: android.animation.Animator) {
                        if (dockBackdrop.progress <= 0f) dockBackdrop.visibility = View.INVISIBLE
                    }
                })
                start()
            }
    }

    // ---- the MeeGo dock: swipe down, then back (aller-retour) ----
    //
    // A deliberate vertical aller-retour on home brings the bottom dock up:
    // swipe down, then come back up to where the finger started. That is kept
    // deliberately distinct from Active Frames (slide up from the very bottom
    // and release): sliding up from the bottom then back down cancels and
    // never shows the dock. Letting go at the bottom of the pull still opens
    // search / quick settings (PannableView, on release); coming back cancels
    // that and shows the dock instead.
    private var dockDownX = 0f
    private var dockDownY = 0f
    private var dockDownAt = 0L
    private var dockPhase = 0 // 0 waiting, 1 went down, -1 given up
    private var dockExtremeY = 0f
    private var dockConsuming = false

    /** Track the dock gesture; true when this event is the gesture's and goes no further. */
    private fun trackDockGesture(ev: android.view.MotionEvent): Boolean {
        if (!::dock.isInitialized || customizing || search.isOpen || tour.showing ||
            launcher.inEditMode || switcher.inEditMode || launcher.folderOpen) {
            dockPhase = -1
            return false
        }
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                dockConsuming = false
                dockDownX = ev.rawX; dockDownY = ev.rawY; dockDownAt = ev.eventTime
                dockExtremeY = ev.rawY
                dockPhase = 0
                if (dock.shown) {
                    // A tap outside the dock puts it away and goes no further;
                    // a touch on the dock itself is the dock's own.
                    val dockTop = root.height - dock.height + dock.translationY
                    if (ev.rawY < dockTop) {
                        dock.show(false)
                        dockConsuming = true
                        dockPhase = -1
                        return true
                    }
                    dockPhase = -1
                } else if (ev.rawY < home.top) {
                    // On the status bar itself, pulling down is the shade's.
                    dockPhase = -1
                }
            }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> dockPhase = -1
            android.view.MotionEvent.ACTION_MOVE -> {
                if (dockConsuming) return true
                if (dockPhase < 0 || ev.pointerCount > 1) return false
                if (ev.eventTime - dockDownAt > 1500) { dockPhase = -1; return false }
                val dx = kotlin.math.abs(ev.rawX - dockDownX)
                val dy = ev.rawY - dockDownY
                if (dx > N9.px(64f) && dx > kotlin.math.abs(dy)) { dockPhase = -1; return false }
                when (dockPhase) {
                    0 -> if (dy >= N9.px(80f) && dy > dx * 1.2f) { dockPhase = 1; dockExtremeY = ev.rawY }
                    1 -> {
                        dockExtremeY = maxOf(dockExtremeY, ev.rawY)
                        if (dockExtremeY - dockDownY >= N9.px(80f) && ev.rawY <= dockDownY + N9.px(28f)) {
                            dockPhase = -1; dockConsuming = true
                            cancelTouch(ev)
                            dock.toggle()
                            return true
                        }
                    }
                }
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                val was = dockConsuming
                dockConsuming = false; dockPhase = -1
                if (was) return true
            }
        }
        return dockConsuming
    }

    /** Stop whatever the finger was doing under it (scroll, hold) without a tap. */
    private fun cancelTouch(ev: android.view.MotionEvent) {
        val c = android.view.MotionEvent.obtain(ev).apply { action = android.view.MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(c); c.recycle()
    }

    // Pinch in (two fingers together) anywhere on Applications or Today: the Home editor.
    // Recents has its own pinch (large / small tiles), which opens it past the smallest layout.
    private var pinching = false
    private var pinchTotal = 1f
    private var lastEvent: android.view.MotionEvent? = null
    private val pinch by lazy {
        android.view.ScaleGestureDetector(this, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(d: android.view.ScaleGestureDetector): Boolean {
                pinching = true; pinchTotal = 1f
                // The views under the fingers stop what they were doing (scroll, hold).
                lastEvent?.let { e ->
                    val c = android.view.MotionEvent.obtain(e).apply { action = android.view.MotionEvent.ACTION_CANCEL }
                    super@HomeActivity.dispatchTouchEvent(c); c.recycle()
                }
                return true
            }
            override fun onScale(d: android.view.ScaleGestureDetector): Boolean { pinchTotal *= d.scaleFactor; return true }
            override fun onScaleEnd(d: android.view.ScaleGestureDetector) { if (pinchTotal < 0.8f) enterCustomize(home.current) }
        })
    }

    // ---- double tap to sleep (an empty part of a view, or the status bar) ----

    private var tapDownAt = 0L
    private var tapDownX = 0f
    private var tapDownY = 0f
    private var lastTapAt = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var tapCancelled = false

    /** Whether nothing takes a tap at screen point ([x], [y]) on home as it is now. */
    private fun emptyAt(x: Float, y: Float): Boolean {
        if (customizing || search.isOpen || (::dock.isInitialized && dock.shown)) return false
        if (y < home.top) return true // the status bar
        fun local(v: View): Pair<Float, Float> {
            val loc = IntArray(2); v.getLocationOnScreen(loc)
            val k = screenScale(v)
            return (x - loc[0]) / k to (y - loc[1]) / k
        }
        return when (home.current) {
            LAUNCHER -> local(launcher.grid).let { (lx, ly) -> launcher.grid.isEmptyAt(lx, ly) }
            SWITCHER -> local(switcher.grid).let { (lx, ly) -> switcher.grid.isEmptyAt(lx, ly) }
            else -> events.isEmptyAt(x, y)
        }
    }

    private fun trackDoubleTap(ev: android.view.MotionEvent) {
        if (!Sleep.enabled(this)) return
        val slop = N9.px(LauncherGrid.MOVE_THRESHOLD)
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { tapDownAt = ev.eventTime; tapDownX = ev.rawX; tapDownY = ev.rawY; tapCancelled = !emptyAt(ev.rawX, ev.rawY) }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> tapCancelled = true
            android.view.MotionEvent.ACTION_MOVE -> if (kotlin.math.abs(ev.rawX - tapDownX) > slop || kotlin.math.abs(ev.rawY - tapDownY) > slop) tapCancelled = true
            android.view.MotionEvent.ACTION_CANCEL -> { tapCancelled = true; lastTapAt = 0L }
            android.view.MotionEvent.ACTION_UP -> {
                if (tapCancelled || ev.eventTime - tapDownAt > 250) { lastTapAt = 0L; return }
                val second = lastTapAt != 0L && tapDownAt - lastTapAt < 300 &&
                    kotlin.math.abs(ev.rawX - lastTapX) < slop * 2 && kotlin.math.abs(ev.rawY - lastTapY) < slop * 2
                if (second) {
                    lastTapAt = 0L
                    if (!Sleep.now(this)) android.widget.Toast.makeText(this, "Double tap to sleep needs Shizuku or its accessibility service (Home settings → Appearance)", android.widget.Toast.LENGTH_LONG).show()
                } else { lastTapAt = ev.eventTime; lastTapX = ev.rawX; lastTapY = ev.rawY }
            }
        }
    }

    // ---- the first-run tour ----

    private lateinit var tour: TourOverlay
    private var navInset = 0
    fun currentPage() = home.current
    fun goToPage(p: Int) { if (home.current != p) home.snapTo(p, true) }
    fun topInset() = home.top
    fun bottomInset() = navInset

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (::tour.isInitialized && tour.showing) return super.dispatchTouchEvent(ev)
        if (trackDockGesture(ev)) return true
        trackDoubleTap(ev)
        if (::search.isInitialized && !search.isOpen && !customizing && home.current != SWITCHER) {
            lastEvent = ev
            pinch.onTouchEvent(ev)
            if (pinching) {
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) pinching = false
                return true
            }
        } else pinching = false
        return super.dispatchTouchEvent(ev)
    }
    var customizing = false
        private set
    private var zoom: android.animation.ValueAnimator? = null
    private val panelNames get() = arrayOf(getString(R.string.panel_apps), getString(R.string.panel_open), getString(R.string.panel_today))
    private val panelKeys = arrayOf("launcher", "switcher", "events")
    /** Home-editor zoom: 0.6 in portrait; in landscape the centre panel keeps a portrait-like width. */
    private fun zoomFactor(): Float =
        if (N9.landscape) minOf(0.6f, 620f / N9.widthN9.coerceAtLeast(620f)) else 0.6f

    /** Zoom out to the three panels, [page] (default Today) in the middle. */
    fun enterCustomize(page: Int = EVENTS, animated: Boolean = true) {
        if (customizing) return
        if (search.isOpen) search.close(false)
        customizing = true
        if (::dock.isInitialized) dock.show(false)
        launcher.exitEditMode(); switcher.exitEditMode(); events.hideToolbar()
        home.snapTo(page, false)
        home.pagingEnabled = false
        home.gap = N9.px(28f) / zoomFactor()
        home.showNeighbours = true
        home.pivotX = home.width / 2f; home.pivotY = home.height / 2f
        customize.visibility = View.VISIBLE
        customize.title = panelNames[page]
        // The wallpaper goes with Today into its card; Applications and Recents stay on black.
        // Drawn to line up exactly with the full-screen wallpaper (no jump when they swap).
        events.wallpaperLayer.apply {
            val k = (events.parent as? ScaledFrame)?.k ?: 1f
            screenTop = home.top / k
            screenH = root.height / k
            topH = wallpaper.topH / k
            phase = wallpaper.phase
            refresh(); active = true
        }
        wallpaper.active = false
        placeCustomize()
        zoomTo(1f, animated)
    }

    fun exitCustomize(animated: Boolean = true) {
        if (!customizing) return
        customizing = false
        zoomTo(0f, animated) {
            home.showNeighbours = false; home.gap = 0f
            wallpaper.active = true; events.wallpaperLayer.active = false
            home.pagingEnabled = true
            customize.visibility = View.GONE
        }
    }

    /** Where the zoomed panels sit on screen, for the overlay's frames and taps. */
    private fun placeCustomize() {
        val z0 = zoomFactor()
        val l = home.left + home.pivotX * (1 - z0)
        val t = home.top + home.pivotY * (1 - z0)
        val z = zoomFactor()
        customize.centre.set(l, t, l + home.width * z, t + home.height * z)
        customize.step = (home.width + home.gap) * z
    }

    private fun zoomTo(target: Float, animated: Boolean, end: () -> Unit = {}) {
        zoom?.cancel()
        val from = customize.shown
        fun set(f: Float) {
            val k = 1f + (zoomFactor() - 1f) * f
            home.scaleX = k; home.scaleY = k
            statusBar.alpha = 1f - f; gradient.alpha = 1f - f
            customize.shown = f
        }
        if (!animated) { set(target); end(); return }
        zoom = android.animation.ValueAnimator.ofFloat(from, target).apply {
            duration = 300; interpolator = Ease.outExpo
            addUpdateListener { set(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { end() }
            })
            start()
        }
    }

    /** The overlay page of settings for the middle panel (SettingsActivity as a sheet). */
    private fun openCustomizeSheet() {
        val page = home.current
        reopenCustomize = page
        startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PANEL, panelKeys[page]))
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.sheet_in, R.anim.hold)
    }


    private val dateReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            Apps.reload() // calendar icon shows today's date
            events.rebuild()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        N9.init(this)
        Apps.init(this)
        // App previews (screenshots) were removed; drop any pictures left from them.
        runCatching { java.io.File(filesDir, "snaps").deleteRecursively() }
        EventStore.init(this)
        MediaWatcher.init(this)
        Weather.init(this)
        TodayExtras.init(this)
        // Current wallpaper = the theme's (pure OLED black by default), checked
        // again on every activation in onResume.
        Wallpaper.applyRecentsBlackOnce(this)

        root = FrameLayout(this).apply { setBackgroundColor(N9.COLOR_INVERTED_BACKGROUND) }
        home = SwipeHome(this)
        launcher = LauncherPanel(this)
        switcher = SwitcherPanel(this)
        events = EventsPanel(this)
        // Applications and Today are drawn at their own sizes (Home settings → Size).
        home.addPage(ScaledFrame(this, launcher, Apps.appsScale))
        home.addPage(switcher)
        home.addPage(ScaledFrame(this, events, Apps.todayScale))
        statusBar = StatusBarView(this)
        gradient = GradientOverlay(this)

        val sb = N9.ipx(N9.STATUSBAR)
        wallpaper = WallpaperView(this)
        root.addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
        root.addView(home, FrameLayout.LayoutParams(-1, -1).apply { topMargin = sb })
        // The Home editor's side panels sit outside home's bounds. Set once: switching this as the
        // editor opened flashed a black frame. (Off-screen panels are hidden, so nothing spills.)
        home.clipChildren = false; root.clipChildren = false
        root.addView(gradient, FrameLayout.LayoutParams(-1, N9.ipx(10f)).apply { topMargin = sb })
        root.addView(statusBar, FrameLayout.LayoutParams(-1, -2))
        customize = CustomizeOverlay(this,
            onSwipe = { dir -> home.snapTo(Math.floorMod(home.current + dir, 3), true) },
            onTapCentre = { exitCustomize() },
            onCustomize = { openCustomizeSheet() },
            onAllSettings = { reopenCustomize = home.current; openHomeSettings(this) },
        ).apply { visibility = View.GONE }
        root.addView(customize, FrameLayout.LayoutParams(-1, -1))
        // The MeeGo dock, over the views at the bottom (search and the tour cover it).
        // While it comes up, a transparency wave erases everything else from
        // the bottom of the screen towards the top, until only the dock
        // stays lit on the pure OLED-black root. A tap outside the dock
        // still dismisses it (trackDockGesture).
        dockBackdrop = DockBackdropView(this)
        root.addView(dockBackdrop, FrameLayout.LayoutParams(-1, -1))
        dock = DockView(this)
        dock.onShownChanged = { on -> fadeDockBackdrop(on) }
        root.addView(dock, FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM))
        // Search sits over the views, under the status bar.
        search = SearchOverlay(this)
        root.addView(search, root.indexOfChild(statusBar), FrameLayout.LayoutParams(-1, -1))
        tour = TourOverlay(this)
        root.addView(tour, root.indexOfChild(statusBar), FrameLayout.LayoutParams(-1, -1))
        if (Apps.systemStatusBar) statusBar.visibility = View.GONE
        setContentView(root)
        useFastestRefreshRate()
        animator = LaunchAnimator(this, root, home)
        // The Search icon (Android's search app has the N9 Search role) opens the N9 search here.
        launcher.onOpen = { e, v, r -> if (Apps.isSearch(e)) openSearch() else animator.open(e, v, r) }
        dock.onOpen = { e, v, r -> animator.open(e, v, r) }
        switcher.onOpen = { e, v -> animator.open(e, v, Rect(0, 0, v.width, v.height)) }

        SystemRecents.onPermissionResult { root.post { Apps.refreshSystemRecents() } }
        home.onPageSettled = { page -> onPage(page) }
        // Sharp behind Today, blurred towards the other panels as they slide in.
        home.onOffsetChanged = { o ->
            wallpaper.blurAmount = WallpaperView.distance(o, EVENTS, 3)
            wallpaper.ring(o, 3)
        }
        pendingShowFrames = intent?.getBooleanExtra(EXTRA_SHOW_FRAMES, false) == true
        pendingFramesVelocity = intent?.getFloatExtra(EXTRA_FRAMES_VELOCITY, 0f) ?: 0f
        pendingFramesSource = intent?.getStringExtra(EXTRA_FRAMES_SOURCE)
        home.snapTo(if (pendingShowFrames) SWITCHER else LAUNCHER, false)
        NowPlayingWall.init(this)
        NowPlayingWall.addListener { wallpaper.pictureChanged(); events.wallpaperLayer.pictureChanged() }
        events.onScroll = { pos -> wallpaper.todayScroll = pos * Apps.todayScale }
        EventStore.addListener { statusBar.notifier = EventStore.unseen }

        setupWindow()
        val f = IntentFilter().apply { addAction(Intent.ACTION_DATE_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(dateReceiver, f, Context.RECEIVER_EXPORTED) else registerReceiver(dateReceiver, f)
    }

    /** Rotation: same interface, wider — panels re-measure at the new width, nothing is recreated. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        N9.init(this)
        if (::dock.isInitialized) dock.show(false)
        if (::search.isInitialized) search.top0 = home.top
        wallpaper.topH = statusBar.barHeight + N9.px(110f) * Apps.todayScale
        wallpaper.refresh()
        statusBar.refresh()
        root.requestApplyInsets()
        root.requestLayout()
        if (customizing) {
            home.gap = N9.px(28f) / zoomFactor()
            home.pivotX = home.width / 2f; home.pivotY = home.height / 2f
            root.post { placeCustomize(); zoomTo(1f, false) }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(dateReceiver) }
    }

    @Suppress("DEPRECATION")
    private fun setupWindow() {
        val w = window
        // The gesture pill on a black bar (as Android draws it), or floating over home (Home settings).
        w.navigationBarColor = if (Apps.blackNavBar) android.graphics.Color.BLACK else android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false)
            w.insetsController?.let {
                if (Apps.systemStatusBar) {
                    // Android's own status bar, light icons over the black home.
                    it.show(WindowInsets.Type.statusBars())
                    it.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)
                } else {
                    it.hide(WindowInsets.Type.statusBars())
                    it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
                // The gesture pill (and its bar): shown, or hidden with the gestures still working.
                if (Apps.showGesturePill) it.show(WindowInsets.Type.navigationBars())
                else {
                    it.hide(WindowInsets.Type.navigationBars())
                    it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        } else {
            w.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        }
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bottom: Int
            val cutoutTop: Int
            val hole = if (Build.VERSION.SDK_INT >= 28) insets.displayCutout?.boundingRects
                ?.filter { it.top <= 0 && it.height() > 0 }?.minByOrNull { it.top } else null
            if (Build.VERSION.SDK_INT >= 30) {
                bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
                cutoutTop = insets.getInsets(WindowInsets.Type.displayCutout()).top
            } else {
                bottom = insets.systemWindowInsetBottom
                cutoutTop = if (Build.VERSION.SDK_INT >= 28) insets.displayCutout?.safeInsetTop ?: 0 else 0
            }
            // The status bar fills the camera cutout band, its icons in line with the hole.
            statusBar.bandHeight = cutoutTop
            statusBar.hole = hole
            if (Build.VERSION.SDK_INT >= 31) statusBar.cornerRadius = maxOf(
                insets.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0,
                insets.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0)
            val sb = if (Apps.systemStatusBar && Build.VERSION.SDK_INT >= 30)
                insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
            else statusBar.barHeight
            // Landscape: the camera and the gesture bar sit on the sides.
            val leftInset: Int
            val rightInset: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val nav = insets.getInsets(WindowInsets.Type.navigationBars())
                val cut = insets.getInsets(WindowInsets.Type.displayCutout())
                leftInset = maxOf(nav.left, cut.left)
                rightInset = maxOf(nav.right, cut.right)
            } else {
                @Suppress("DEPRECATION")
                leftInset = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                rightInset = insets.systemWindowInsetRight
            }
            (home.layoutParams as FrameLayout.LayoutParams).apply {
                topMargin = sb; leftMargin = leftInset; rightMargin = rightInset
            }
            (gradient.layoutParams as FrameLayout.LayoutParams).apply {
                topMargin = sb; leftMargin = leftInset; rightMargin = rightInset
            }
            (statusBar.layoutParams as FrameLayout.LayoutParams).apply {
                leftMargin = leftInset; rightMargin = rightInset
            }
            if (::dock.isInitialized) (dock.layoutParams as FrameLayout.LayoutParams).apply {
                leftMargin = leftInset; rightMargin = rightInset
            }
            if (::search.isInitialized) (search.layoutParams as FrameLayout.LayoutParams).apply {
                leftMargin = leftInset; rightMargin = rightInset
            }
            home.requestLayout(); gradient.requestLayout(); statusBar.requestLayout()
            if (::dock.isInitialized) dock.requestLayout()
            if (::search.isInitialized) search.requestLayout()
            // In the scaled panels' own (smaller) units.
            launcher.bottomInset = (bottom / Apps.appsScale).toInt()
            switcher.bottomInset = bottom
            events.bottomInset = (bottom / Apps.todayScale).toInt()
            if (::dock.isInitialized) dock.bottomInset = bottom
            navInset = bottom
            insets
        }
    }

    private fun onPage(page: Int) {
        if (::dock.isInitialized) dock.show(false)
        if (::tour.isInitialized) tour.onPage(page)
        if (customizing) customize.title = panelNames[page]
        if (page != LAUNCHER) launcher.exitEditMode()
        if (page != SWITCHER) switcher.exitEditMode()
        if (page != EVENTS) events.hideToolbar()
        switcher.visibleNow = page == SWITCHER && resumed
        if (page == EVENTS) events.onShown()
    }

    override fun onStop() {
        super.onStop()
        search.close(animated = false)
        // Off to the Customize sheet: home stays as it is (zoomed out), no return animation.
        if (customizing || reopenCustomize != null || inOwnSheet) { leftHome = false; return }
        animator.reset()
        // Screen-off also stops the activity; only count leaving for another app.
        leftHome = getSystemService(android.os.PowerManager::class.java).isInteractive
        launcher.exitEditMode()
        switcher.exitEditMode()
        // While home is hidden, set up the return: the switcher page, zoomed and dimmed around the app's
        // tile, so the system brings back a home that's already in place.
        if (leftHome) {
            // The app just opened moves to the front of the system Recents: take that order now, tiles
            // straight into place, so the card shrinks into the tile's final spot (not where it was).
            switcher.grid.placeInstantly = true
            Apps.refreshSystemRecentsNow()
            // Android pauses layout while home is hidden: lay the new order out now, so the tile is
            // measured where it will be.
            if (root.width > 0) {
                root.measure(View.MeasureSpec.makeMeasureSpec(root.width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(root.height, View.MeasureSpec.EXACTLY))
                root.layout(root.left, root.top, root.right, root.bottom)
            }
        }
        if (leftHome && Apps.recentApps().isNotEmpty()) {
            home.snapTo(SWITCHER, false)
            val e = animator.lastOpened ?: Apps.lastUsed()
            val tile = e?.let { switcher.tileFor(it) }
            if (e != null && tile != null) {
                switcher.grid.skipIncoming(e)
                root.post { if (!resumed) animator.prepare(e, tile) }
            }
        }
    }

    private var seenLayout = -1

    override fun onResume() {
        super.onResume()
        // Meego activated: the current wallpaper must be the theme's — pure
        // OLED black unless a picture/cover theme was chosen in Settings.
        MeegoTheme.ensureOnActivation(this)
        LiveIcons.start(this) // Clock hands + Maps north needle, only while home is on screen
        EventStore.ensureNotificationListener()
        // Interface scale changed in Home settings: rebuild everything at the new size.
        if (seenLayout == -1) seenLayout = Apps.layoutVersion
        else if (seenLayout != Apps.layoutVersion) {
            seenLayout = Apps.layoutVersion
            N9.init(this); Apps.reload(); recreate(); return
        }
        resumed = true
        inOwnSheet = false
        // Once, on the first start (and again from About → Take the tour).
        if (!customizing && Demo.items == null && (pendingTour || !TourOverlay.done(this)) && !tour.showing) {
            pendingTour = false
            root.post { tour.start() }
        } else tour.onResume()
        N9.init(this)
        root.setBackgroundColor(N9.COLOR_INVERTED_BACKGROUND)
        wallpaper.topH = statusBar.barHeight + N9.px(110f) * Apps.todayScale
        wallpaper.refresh()
        events.wallpaperLayer.refresh()
        wallpaper.blurAmount = WallpaperView.distance(home.offset, EVENTS, 3)
        wallpaper.ring(home.offset, 3)
        reopenCustomize?.let { p ->
            reopenCustomize = null
            if (customizing) { customize.title = panelNames[home.current]; zoomTo(1f, false) }
            else root.post { enterCustomize(p, animated = false) }
        }
        setupWindow()
        Apps.syncRecentsFromUsage()
        Apps.refreshSystemRecents()
        switcher.refreshPreviews() // the app just left has a new snapshot
        statusBar.refresh()
        val showFrames = pendingShowFrames
        pendingShowFrames = false
        if (showFrames) {
            // Slide up from the bottom: Active Frames, whatever home was doing before.
            @Suppress("DEPRECATION") overridePendingTransition(0, 0)
            if (search.isOpen) search.close(animated = false)
            if (::dock.isInitialized) dock.show(false)
            if (customizing) exitCustomize(animated = false)
            launcher.exitEditMode(); switcher.exitEditMode()
            // One animation only: the veil already minimised the window under
            // the finger and is fading over us. Replaying home's own dimmed
            // (alpha 0.25) minimise underneath it was the black screens and
            // the second jump in the 31 Dec video. Frames are simply here,
            // fully lit, when the veil lifts.
            animator.reset()
            home.snapTo(SWITCHER, false)
            leftHome = false
            root.post { SleepService.instance?.framesShown() }
        } else if (leftHome) {
            leftHome = false
            // On the N9, leaving an app put you in the open-applications view, with the
            // app's window settling into its place in the grid.
            val last = animator.lastOpened ?: Apps.lastUsed()
            if (Apps.recentApps().isNotEmpty()) home.snapTo(SWITCHER, false)
            minimise(last)
        }
        switcher.visibleNow = home.current == SWITCHER
        if (home.current == EVENTS) events.onShown()
        pendingFramesVelocity = 0f; pendingFramesSource = null
    }

    /** The app's window card shrinks into its switcher tile; with no tile, home zooms back out. */
    private fun minimise(e: AppEntry?) {
        val tile = e?.let { switcher.tileFor(it) }
        if (e == null || tile == null || home.current != SWITCHER) {
            animator.homeZoomOut(framesSettleMs()); return
        }
        switcher.grid.skipIncoming(e)
        animator.close(e, tile, framesSettleMs(), framesWaitMs())
    }

    /** Home's window has finished sliding/fading in: now the app can shrink into its tile, visibly. */
    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        animator.playClose()
    }

    override fun onPause() {
        super.onPause()
        if (::dock.isInitialized) dock.show(false)
        LiveIcons.stop()
        resumed = false
        switcher.visibleNow = false
    }

    /** Demo mode switched: Applications re-reads its (filtered) list. */
    fun demoChanged() = launcher.grid.sync()

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        Demo.handle(this, intent)
        if (intent?.getBooleanExtra(EXTRA_SHOW_FRAMES, false) == true) {
            setIntent(intent)
            pendingFramesVelocity = intent.getFloatExtra(EXTRA_FRAMES_VELOCITY, 0f)
            pendingFramesSource = intent.getStringExtra(EXTRA_FRAMES_SOURCE)
            if (resumed) {
                if (search.isOpen) search.close(animated = false)
                if (::dock.isInitialized) dock.show(false)
                if (customizing) exitCustomize()
                launcher.exitEditMode(); switcher.exitEditMode()
                animator.reset()
                // Already home: slide to Active Frames at the gesture's pace.
                // Already on Active Frames: stay exactly put — re-snapping the
                // panel you are looking at reads as a bascule.
                if (home.current != SWITCHER) {
                    home.snapTo(SWITCHER, true, framesSettleMs().coerceIn(420L, 680L))
                }
                root.post { SleepService.instance?.framesShown() }
                pendingFramesVelocity = 0f; pendingFramesSource = null
            } else {
                pendingShowFrames = true
            }
            return
        }
        if (intent?.hasCategory(Intent.CATEGORY_HOME) != true) return
        if (search.isOpen) { search.close(); return }
        if (::dock.isInitialized) dock.show(false)
        val wasVisible = resumed && hasWindowFocus()
        if (customizing) { reopenCustomize = null; exitCustomize(wasVisible); return }
        launcher.exitEditMode(); switcher.exitEditMode()
        if (wasVisible) {
            // A swipe-up release is also reported by Android as a Home intent.
            // Right after bottom-gesture activity it must stay on Active
            // Frames, not jump to Applications and back (31 Dec video).
            val justGestured = ActiveFramesGesture.enabled(this) &&
                System.currentTimeMillis() - ActiveFramesGesture.lastActivityAt(this) < 2500L
            if (justGestured) {
                if (home.current != SWITCHER) home.snapTo(SWITCHER, true, 420L)
            } else {
                // Home pressed while already home: go to the applications grid, then to its top.
                if (home.current != LAUNCHER) home.snapTo(LAUNCHER, true) else launcher.pannable.scrollToTop(true)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            tour.showing -> {} // the tour has its own Skip
            dock.shown -> dock.show(false)
            search.isOpen -> search.close()
            customizing -> exitCustomize()
            launcher.folderOpen -> launcher.closeFolder()
            launcher.inEditMode -> launcher.exitEditMode()
            switcher.inEditMode -> switcher.exitEditMode()
            home.current != LAUNCHER -> home.snapTo(LAUNCHER, true)
        }
    }

    /**
     * Run at the screen's fastest refresh rate (e.g. 120 Hz) at the current resolution. The N9 itself
     * was 60 Hz; animations here are time-based, so they keep their timing and only get smoother.
     */
    private fun useFastestRefreshRate() {
        val d = if (android.os.Build.VERSION.SDK_INT >= 30) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        d ?: return
        val cur = d.mode
        val best = d.supportedModes
            .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = best.modeId
            preferredRefreshRate = best.refreshRate
        }
    }
}

/**
 * MOverlayStyle#GradientOverlay + MWidgetStyle#Gradient: the "gradient" image (black 40% → 0%)
 * at 100% x 1mm, offset by the status bar height, so content fades as it scrolls under the bar.
 */
class GradientOverlay(ctx: Context) : View(ctx) {
    private val bmp = N9.bitmap(ctx, R.drawable.n9_gradient)
    private val paint = Apps.iconPaint()
    private val dst = Rect()
    override fun onDraw(canvas: Canvas) {
        dst.set(0, 0, width, height)
        canvas.drawBitmap(bmp, null, dst, paint)
    }
}
