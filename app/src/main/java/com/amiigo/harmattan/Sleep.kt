package com.amiigo.harmattan

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.util.concurrent.Executor
import kotlin.math.abs

/**
 * Double tap to sleep: turns the screen off, so the phone locks as with the power key (fingerprint
 * and face unlock keep working). Through Shizuku when it's allowed, else through Meego Update's
 * accessibility service (Android 9+), which the user switches on once.
 */
object Sleep {
    fun enabled(ctx: Context) = ctx.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean("double_tap_sleep", false)
    fun setEnabled(ctx: Context, on: Boolean) = ctx.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putBoolean("double_tap_sleep", on).apply()

    /** Whether the screen can be turned off right now (Shizuku allowed, or the service on). */
    fun ready(ctx: Context) = SystemRecents.granted() || serviceOn(ctx)

    fun serviceOn(ctx: Context): Boolean {
        val me = ComponentName(ctx, SleepService::class.java).flattenToString()
        return Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.any { it.equals(me, ignoreCase = true) } == true
    }

    fun now(ctx: Context): Boolean {
        if (SystemRecents.granted() && viaShizuku()) return true
        return SleepService.instance?.lock() == true
    }

    /** IPowerManager.goToSleep as the shell user (it holds DEVICE_POWER). */
    private fun viaShizuku(): Boolean = runCatching {
        val binder: IBinder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("power"))
        val pm = Class.forName("android.os.IPowerManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        val m = pm.javaClass.methods.first { it.name == "goToSleep" }
        // goToSleep(long eventTime, int reason, int flags); reason 4 = power button.
        if (m.parameterTypes.size == 3) m.invoke(pm, SystemClock.uptimeMillis(), 4, 0)
        else m.invoke(pm, SystemClock.uptimeMillis(), 4, 0, 0)
        true
    }.getOrDefault(false)
}

/**
 * Meego Update's accessibility service (Settings → Accessibility → Meego Update). It reads no
 * window content. It does two things, each only when its option is on:
 *
 *  - turn the screen off for double tap to sleep ([lock]);
 *  - carry the "slide up from the bottom to Active Frames" gesture: a thin strip just above
 *    Android's own bottom gesture zone in other apps (see [ActiveFramesGesture]). While the
 *    finger is down, an ephemeral
 *    in-memory image of the current window (never saved or shared, discarded at the end of the
 *    gesture) shrinks gently under the finger; only releasing past the threshold opens Active
 *    Frames, and sliding back down before release stays in the current app. Window-state events
 *    tell it which app is in front, so the strip hides over Meego Update, Settings and permission
 *    dialogs, and so Android's own Recents window can be bounced to Active Frames when the system
 *    gesture wins.
 *
 * The component keeps its historical name so an already-enabled service stays enabled.
 */
class SleepService : AccessibilityService() {
    companion object { @Volatile var instance: SleepService? = null }

    private var strip: BottomStripView? = null
    private var edgeStrip: EdgeStripView? = null
    private var veil: PeekVeilView? = null
    private var recentsCover: View? = null
    private var recentsCoverShown = false
    private var recentsFront = false
    private var edgeCovered = false
    private var touchActive = false
    private var foregroundPackage: String? = null
    private var imeVisible = false
    private var lastBounceAt = 0L
    private var captureGeneration = 0
    private var captureInFlight = false
    private var captureTried = false

    // Release-only semantics, honestly bounded (audit, 31 Dec, after 1.0.50
    // still "ne marche pas"): Android owns the very bottom edge. A strip
    // sitting on that edge gets its touch stream cancelled by the system
    // home/Recents gesture (systemGestureExclusionRects does not stop that
    // gesture; it mainly protects the side back gestures), so the strip
    // never sees the release. The 1.0.49/1.0.50 fallback -- open after an
    // 800ms timer once Android took over -- therefore fired while the
    // finger was still down holding the window: exactly the reported
    // "bascule directement doigt posé". That timer is deleted. Instead the
    // strip now sits just ABOVE Android's bottom gesture inset, marked by
    // a discreet accent pill: a slide starting on the pill is never
    // pilfered, the window follows the finger, and only ACTION_UP past
    // the threshold opens Active Frames. Sliding back down cancels.
    // A system cancellation now always means "back to the app", never
    // "open". The very bottom edge stays Android's (quick swipe = Home,
    // swipe-and-hold = its Recents); a Recents arriving that way is only
    // bounced once the touch has ended, never under a held finger.
    private var stripFingerDown = false
    private var recentsBounceArmed = false
    private var lastStripTouchAt = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val recentsBounceFallback = Runnable { fireRecentsBounce() }
    private val recentsCoverTimeout = Runnable { hideRecentsCover() }
    private val recentsWatchdog: Runnable = object : Runnable {
        override fun run() {
            // Grey Recents must never persist: if it is still front, no
            // finger is holding our strip and no touch is active, bounce
            // even if every release signal was missed (TCL, 31 Dec video).
            if (recentsFront && !stripFingerDown && !touchActive &&
                ActiveFramesGesture.enabled(this@SleepService)) {
                armRecentsBounce()
                fireRecentsBounce()
            } else if (recentsFront) {
                mainHandler.postDelayed(this, 900L)
            }
        }
    }
    private val edgeCoverHide = Runnable {
        if (!recentsBounceArmed && !recentsFront) { edgeCovered = false; hideRecentsCover() }
    }

    override fun onServiceConnected() {
        instance = this
        // Apply the current event configuration in code as well as in XML, so an
        // app update takes effect on the already-enabled service instead of
        // waiting for the user to switch it off and on again in Accessibility.
        serviceInfo = serviceInfo?.apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOWS_CHANGED or
                AccessibilityEvent.TYPE_TOUCH_INTERACTION_START or
                AccessibilityEvent.TYPE_TOUCH_INTERACTION_END
            notificationTimeout = 0L
        }
        removeStrip()
        refreshBottomGesture()
    }

    override fun onDestroy() {
        clearRecentsBounce()
        removeRecentsCover()
        removeEdgeStrip()
        removeStrip()
        removeVeil()
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotation: rebuild the strip at the new width/height, drop any veil mid-gesture.
        stripFingerDown = false
        clearRecentsBounce()
        removeRecentsCover()
        removeVeil()
        removeEdgeStrip()
        removeStrip()
        refreshBottomGesture()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // A real finger release, when the phone reports touch interactions:
        // this is what a pending takeover has been waiting for.
        if (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START) {
            touchActive = true
            return
        }
        if (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_END) {
            touchActive = false
            // The finger really left the screen: a bounced Android Recents
            // may now land on Active Frames.
            if ((recentsBounceArmed || recentsFront) && !stripFingerDown) {
                armRecentsBounce()
                fireRecentsBounce()
            } else if (edgeCovered && !recentsFront) {
                mainHandler.removeCallbacks(edgeCoverHide)
                mainHandler.postDelayed(edgeCoverHide, 320L)
            }
            return
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString().orEmpty()
        // Never sit over the keyboard: the strip would cover the space bar.
        if (cls.contains("InputMethod", ignoreCase = true)) {
            imeVisible = true
            if (!stripFingerDown) { removeVeil(); removeStrip() }
            return
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            foregroundPackage = pkg
            imeVisible = false
            ActiveFramesGesture.recordWindow(this, pkg, cls)
        }
        if (!ActiveFramesGesture.enabled(this)) {
            clearRecentsBounce()
            removeRecentsCover()
            removeEdgeStrip()
            removeStrip()
            return
        }
        // Android's own Recents won a swipe from the very bottom edge (below
        // the pill), or the multitasking button was used. Never bounce
        // under a finger still holding that swipe: arm the bounce and let
        // the touch-interaction end fire it at real release. A long quiet
        // fallback covers phones that never report touch interactions; by
        // then the finger has been released into Recents. If the user
        // leaves Recents before that (back, Home), the bounce is dropped.
        // TYPE_WINDOWS_CHANGED is listened to as well as window-state changes because
        // it can fire while the Recents window is still being put up, before the
        // state change that used to arrive about a second late on the TCL.
        val stateChanged = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (ActiveFramesGesture.isSystemRecents(this, pkg, cls) &&
            (stateChanged || foregroundPackage != packageName)) {
            recentsFront = true
            // Mask Android's Recents the instant it is recognised, while
            // the bounce still waits for the real finger release: the
            // light-grey system screen must not flash through (31 Dec
            // video: "on voit furtivement l'ancien multitâche"). Cover
            // even while our pill finger is down: 1.0.52 returned early
            // there, so a pilfered pill slide flashed Recents uncovered
            // and no later event ever armed the bounce. The cover window
            // is pre-created (alpha toggled), so showing it costs no
            // window creation -- that creation was the flash in 1.0.52.
            showRecentsCover()
            ActiveFramesGesture.markActivity(this)
            if (!stripFingerDown) armRecentsBounce()
            mainHandler.removeCallbacks(recentsWatchdog)
            mainHandler.postDelayed(recentsWatchdog, 1600L)
            return
        }
        if (stateChanged && pkg != "com.android.systemui") {
            recentsFront = false
            mainHandler.removeCallbacks(recentsWatchdog)
        }
        if (recentsBounceArmed && stateChanged && !stripFingerDown &&
            !ActiveFramesGesture.isSystemRecents(this, pkg, cls)) {
            // Left Recents without releasing into it (or swipe finished on
            // Home): no bounce, the user already chose where to go.
            clearRecentsBounce()
            edgeCovered = false
            hideRecentsCover()
        }
        // Refresh on windows-changed too: a missed state change (shade, dialog,
        // OEM recents) must not leave the strip missing over the next app.
        refreshBottomGesture()
    }

    override fun onInterrupt() {}

    fun lock(): Boolean = Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)

    private fun clearRecentsBounce() {
        recentsBounceArmed = false
        mainHandler.removeCallbacks(recentsBounceFallback)
    }

    private fun armRecentsBounce() {
        if (recentsBounceArmed) return
        recentsBounceArmed = true
        mainHandler.removeCallbacks(recentsBounceFallback)
        mainHandler.postDelayed(recentsBounceFallback, 1800L)
    }

    /** Home has Active Frames on screen: the black cover can lift now. */
    fun framesShown() {
        if (!recentsCoverShown) return
        mainHandler.removeCallbacks(recentsCoverTimeout)
        mainHandler.postDelayed(recentsCoverTimeout, 140L)
    }

    private fun fireRecentsBounce() {
        if (!recentsBounceArmed) return
        if (stripFingerDown) {
            mainHandler.removeCallbacks(recentsBounceFallback)
            mainHandler.postDelayed(recentsBounceFallback, 700L)
            return
        }
        clearRecentsBounce()
        lastBounceAt = SystemClock.uptimeMillis()
        removeVeil()
        // Cover stays up while Active Frames replaces Recents underneath,
        // then lifts once the frames are in place: no grey flash between.
        showRecentsCover()
        ActiveFramesGesture.openFrames(this, "redirected")
        // Lifted by Home.framesShown() once the frames are actually
        // drawn; this is only the safety net (550ms was sometimes
        // before Home's first frame, re-exposing grey Recents).
        mainHandler.removeCallbacks(recentsCoverTimeout)
        mainHandler.postDelayed(recentsCoverTimeout, 1400L)
    }

    /**
     * Opaque OLED-black cover over Android's own Recents. The window is
     * PRE-CREATED, transparent, as soon as the gesture is on: 1.0.52 only
     * addView()ed it when the accessibility event recognised Recents,
     * by which time the grey screen was already composited and window
     * creation took a few more frames -- the reported flash. Toggling
     * alpha on an existing surface is same-frame. It is shown even
     * earlier still by the edge strip, the moment a slide starts on
     * Android's own bottom edge, before Recents exists at all. No label.
     * Safety timeouts guarantee it can never stick as a black screen.
     */
    private fun ensureRecentsCover() {
        if (recentsCover != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        val view = View(this).apply {
            setBackgroundColor(Color.BLACK)
            alpha = 0f
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            setTitle("Meego Update Active Frames")
        }
        runCatching { wm.addView(view, params) }.onSuccess { recentsCover = view }
    }

    private fun showRecentsCover() {
        ensureRecentsCover()
        mainHandler.removeCallbacks(recentsCoverTimeout)
        mainHandler.postDelayed(recentsCoverTimeout, 4000L)
        recentsCoverShown = true
        recentsCover?.alpha = 1f
    }

    private fun hideRecentsCover() {
        mainHandler.removeCallbacks(recentsCoverTimeout)
        recentsCoverShown = false
        recentsCover?.alpha = 0f
    }

    private fun removeRecentsCover() {
        hideRecentsCover()
        val view = recentsCover ?: return
        recentsCover = null
        runCatching { getSystemService(WindowManager::class.java)?.removeView(view) }
    }

    /**
     * How far above the very bottom edge the strip sits: Android's own
     * bottom system-gesture inset, so a slide starting on the pill is
     * outside the zone the system pilfers for Home/Recents. Clamped to a
     * sane band; with button navigation the strip sits above the buttons.
     */
    private fun stripBottomOffsetPx(): Int {
        if (navigationMode() != 2) return dp(52f)
        val inset = runCatching {
            if (Build.VERSION.SDK_INT >= 30) {
                val wm = getSystemService(WindowManager::class.java)
                val insets = wm?.currentWindowMetrics?.windowInsets
                val gestures = insets?.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemGestures()
                )?.bottom ?: 0
                val mandatory = insets?.getInsetsIgnoringVisibility(
                    WindowInsets.Type.mandatorySystemGestures()
                )?.bottom ?: 0
                maxOf(gestures, mandatory)
            } else 0
        }.getOrDefault(0)
        val density = resources.displayMetrics.density
        val insetDp = if (density > 0f) inset / density else 0f
        // A little above the reported zone: contact centres land a few dp
        // above where the finger visually starts.
        return dp((insetDp + 4f).coerceIn(22f, 40f))
    }

    /** Install or remove the bottom strip to match the option and the app in front. */
    fun refreshBottomGesture() {
        val pkg = foregroundPackage
        if (!ActiveFramesGesture.enabled(this)) {
            removeVeil()
            removeEdgeStrip()
            removeStrip()
            removeRecentsCover()
            return
        }
        // Cover window exists before it is ever needed (see above).
        ensureRecentsCover()
        val wanted = !imeVisible &&
            (pkg == null || !ActiveFramesGesture.stripHiddenFor(this, pkg))
        if (!wanted) {
            removeVeil()
            removeEdgeStrip()
            removeStrip()
            return
        }
        ensureEdgeStrip()
        if (strip != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        val view = BottomStripView(this)
        val screenW = resources.displayMetrics.widthPixels
        val params = WindowManager.LayoutParams(
            (screenW * 0.68f).toInt().coerceAtLeast(dp(200f)),
            dp(if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 32f else 40f),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            // Just above Android's bottom gesture zone (see the audit note
            // at the top of this class): the very edge stays the system's,
            // the pill marks where Meego's slide starts.
            y = stripBottomOffsetPx()
            setTitle("Meego Update Active Frames")
        }
        runCatching { wm.addView(view, params) }
            .onSuccess {
                strip = view
                ActiveFramesGesture.recordStripOffset(
                    this, (params.y / resources.displayMetrics.density).toInt()
                )
            }
            .onFailure { ActiveFramesGesture.record(this, "failed") }
    }

    /**
     * Thin watcher on Android's own bottom edge, below the pill. A slide
     * starting there belongs to the system (Home / its Recents), and the
     * accessibility event recognising Recents arrives after the grey
     * screen is already visible. This strip sees the first upward moves
     * before the system pilfers the stream and puts the pre-created
     * black cover up immediately, so Recents is born covered. It never
     * opens anything itself: release semantics stay with the pill
     * gesture and the Recents bounce. If no Recents follows (quick Home
     * swipe, slide back down), the cover lifts shortly after the touch
     * ends. The zone is Android's gesture bar, where apps put no
     * controls of their own.
     */
    private fun ensureEdgeStrip() {
        if (edgeStrip != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        val view = EdgeStripView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            dp(if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 20f else 24f),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 0
            setTitle("Meego Update Active Frames")
        }
        runCatching { wm.addView(view, params) }.onSuccess { edgeStrip = view }
    }

    private fun removeEdgeStrip() {
        val view = edgeStrip ?: return
        edgeStrip = null
        runCatching { getSystemService(WindowManager::class.java)?.removeView(view) }
    }

    private inner class EdgeStripView(ctx: Context) : View(ctx) {
        private var downX = 0f
        private var downY = 0f

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    mainHandler.removeCallbacks(edgeCoverHide)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = downY - event.rawY
                    val dx = event.rawX - downX
                    if (!edgeCovered && dy > dp(16f) && dy > abs(dx)) {
                        edgeCovered = true
                        ActiveFramesGesture.markActivity(this@SleepService)
                        showRecentsCover()
                    } else if (edgeCovered && dy < dp(6f) && !recentsFront && !recentsBounceArmed) {
                        // Slid back down: staying in the app, uncover.
                        edgeCovered = false
                        hideRecentsCover()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (edgeCovered && !recentsFront && !recentsBounceArmed) {
                        // Grace for the Recents event / Home transition to
                        // land under the cover; touch-interaction end and
                        // the 4s safety timeout bound it either way.
                        mainHandler.removeCallbacks(edgeCoverHide)
                        mainHandler.postDelayed(edgeCoverHide, 650L)
                    }
                }
            }
            return true
        }
    }

    private fun navigationMode(): Int =
        runCatching { Settings.Secure.getInt(contentResolver, "navigation_mode", 2) }.getOrDefault(2)

    private fun removeStrip() {
        val view = strip ?: return
        strip = null
        runCatching { getSystemService(WindowManager::class.java)?.removeView(view) }
    }

    private fun showVeil(): PeekVeilView? {
        veil?.let { return it }
        val wm = getSystemService(WindowManager::class.java) ?: return null
        val view = PeekVeilView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
            setTitle("Meego Update Active Frames")
        }
        return runCatching { wm.addView(view, params); view }
            .onSuccess { veil = it }
            .getOrNull()
    }

    private fun removeVeil() {
        captureGeneration++
        captureInFlight = false
        val view = veil ?: return
        veil = null
        view.dispose()
        runCatching { getSystemService(WindowManager::class.java)?.removeView(view) }
    }

    /**
     * Capture the current window for the finger-following minimise. The image
     * lives only in [PeekVeilView] for this one gesture: it is never written
     * to storage, never shared, and is recycled when the veil is removed.
     * Secure windows and older Android versions simply fall back to the plain
     * black veil (still with no label).
     */
    private fun captureWindowForVeil() {
        if (Build.VERSION.SDK_INT < 30 || captureInFlight) return
        captureInFlight = true
        captureTried = true
        val generation = ++captureGeneration
        val main = Handler(Looper.getMainLooper())
        val executor = Executor { command -> main.post(command) }
        runCatching {
            takeScreenshot(Display.DEFAULT_DISPLAY, executor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    captureInFlight = false
                    val bitmap = runCatching {
                        val buffer = result.hardwareBuffer
                        try {
                            val hardware = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                                ?: return@runCatching null
                            try {
                                val software = if (hardware.config == Bitmap.Config.HARDWARE) {
                                    hardware.copy(Bitmap.Config.ARGB_8888, false)
                                } else hardware
                                if (software == null) return@runCatching null
                                val maxWidth = 760
                                if (software.width <= maxWidth) {
                                    if (software === hardware) software.copy(Bitmap.Config.ARGB_8888, false) else software
                                } else {
                                    val scale = maxWidth.toFloat() / software.width
                                    val scaled = Bitmap.createScaledBitmap(
                                        software,
                                        maxWidth,
                                        (software.height * scale).toInt().coerceAtLeast(1),
                                        true
                                    )
                                    if (software !== hardware) software.recycle()
                                    scaled
                                }
                            } finally {
                                if (!hardware.isRecycled) hardware.recycle()
                            }
                        } finally {
                            buffer.close()
                        }
                    }.getOrNull()
                    val target = veil
                    if (bitmap == null || target == null || generation != captureGeneration) {
                        bitmap?.recycle()
                    } else {
                        target.setWindow(bitmap)
                    }
                }

                override fun onFailure(errorCode: Int) {
                    captureInFlight = false
                    // Light dim + accent line fallback; no label either way.
                }
            })
        }
    }

    internal fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    /**
     * The transparent bottom strip.
     *
     * Gesture semantics, kept deliberately distinct from the dock:
     *  - slide up from the accent pill just above Android's bottom gesture
     *    zone: the current window minimises gently
     *    under the finger, following it (see [PeekVeilView]);
     *  - release past the threshold: Active Frames opens — only then;
     *  - slide back down before releasing: the window grows back to full
     *    size and the user stays in the current app. This return never
     *    opens the dock (the dock is the down-then-back-up aller-retour
     *    on Home).
     *
     * If Android itself cancels the touch stream, that is always a return
     * to the current app, never an opening: the finger may still be down,
     * and opening under it was the reported bug. Starting on the pill,
     * above the system gesture zone, should make cancellation rare.
     */
    private inner class BottomStripView(ctx: Context) : View(ctx) {
        private var downX = 0f
        private var downY = 0f
        private var lastDx = 0f
        private var lastDy = 0f
        private var tracking = false
        private var cancelled = false
        private var finished = false
        private var wasPast = false
        private var tracker: VelocityTracker? = null
        private var downAt = 0L

        private val commitThreshold: Float get() = dp(84f).toFloat()
        private var pillPast = false
        private var pillHidden = false
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        /** The discreet accent pill marking where the slide starts. */
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (pillHidden || width == 0 || height == 0) return
            val acc = MeegoTheme.accent(context)
            pillPaint.color = Color.argb(
                if (pillPast) 235 else 150,
                Color.red(acc), Color.green(acc), Color.blue(acc)
            )
            val pillW = dp(56f).toFloat()
            val pillH = dp(4f).toFloat()
            val left = (width - pillW) / 2f
            val top = height - pillH - dp(3f)
            canvas.drawRoundRect(RectF(left, top, left + pillW, top + pillH),
                pillH / 2f, pillH / 2f, pillPaint)
        }

        private fun setPill(past: Boolean, hidden: Boolean) {
            if (pillPast == past && pillHidden == hidden) return
            pillPast = past
            pillHidden = hidden
            invalidate()
        }

        /** Upward finger speed in dp/s, with a mean-speed floor for slow slides. */
        private fun velocity(event: MotionEvent, dy: Float): Float {
            tracker?.addMovement(event)
            tracker?.computeCurrentVelocity(1000)
            val density = resources.displayMetrics.density
            val instant = (-(tracker?.yVelocity ?: 0f) / density).coerceAtLeast(0f)
            val elapsed = (event.eventTime - downAt).coerceAtLeast(1L)
            val mean = dy / density * 1000f / elapsed
            return maxOf(instant, mean * 0.6f)
        }

        /** Release past the threshold: only now do Active Frames open. */
        private fun commit(velocity: Float) {
            if (finished) return
            finished = true
            tracking = false
            tracker?.recycle(); tracker = null
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            // Deliberately slow (31 Dec video: "ça va beaucoup trop vite"):
            // even a fast flick takes over half a second to settle, a slow
            // slide nearly a second, so the minimise is actually seen.
            // One animation only: the veil finishes shrinking and fades,
            // revealing Active Frames already in place underneath (Home no
            // longer replays its own dimmed minimise on top of this).
            val finishMs = when {
                velocity >= 1400f -> 420L
                velocity >= 800f -> 480L
                velocity >= 350f -> 540L
                else -> 620L
            }
            veil?.finish(commit = true, durationMs = finishMs) { removeVeil() }
            ActiveFramesGesture.openFrames(this@SleepService, "opened", velocity)
        }

        /** Back down (or released too soon): window back to full size, stay in the app. */
        private fun cancelBack(record: Boolean) {
            if (finished) return
            finished = true
            tracking = false
            tracker?.recycle(); tracker = null
            veil?.finish(commit = false, durationMs = 460L) { removeVeil() }
            if (record) ActiveFramesGesture.record(this@SleepService, "cancelled")
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            // Exclusion rect kept for the side/back gestures; it does NOT
            // stop Android's bottom Home/Recents gesture, which is why the
            // strip sits above that gesture's inset instead of on the edge.
            if (Build.VERSION.SDK_INT >= 29 && w > 0 && h > 0) {
                systemGestureExclusionRects = listOf(Rect(0, 0, w, h))
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    stripFingerDown = true
                    lastStripTouchAt = SystemClock.uptimeMillis()
                    clearRecentsBounce()
                    captureTried = false
                    setPill(past = false, hidden = true)
                    downX = event.rawX
                    downY = event.rawY
                    lastDx = 0f
                    lastDy = 0f
                    tracking = true
                    cancelled = false
                    finished = false
                    wasPast = false
                    downAt = event.eventTime
                    ActiveFramesGesture.record(this@SleepService, "touched")
                    ActiveFramesGesture.markActivity(this@SleepService)
                    tracker?.recycle(); tracker = VelocityTracker.obtain().also { it.addMovement(event) }
                    // Capture once the slide is real (see ACTION_MOVE), so a
                    // plain tap on the strip costs no screenshot and the
                    // rate-limited capture is spent on actual gestures.
                    showVeil()?.setDrag(0f, false)
                    return true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    cancelled = true
                    setPill(past = false, hidden = false)
                    veil?.setDrag(0f, false)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!tracking || finished) return true
                    tracker?.addMovement(event)
                    val dx = event.rawX - downX
                    val dy = downY - event.rawY
                    lastDx = dx
                    lastDy = dy
                    if (!cancelled && abs(dx) > dp(72f) && abs(dx) > abs(dy) * 1.2f) cancelled = true
                    val drag = if (cancelled) 0f else dy.coerceAtLeast(0f)
                    val past = !cancelled && dy >= commitThreshold && dy > abs(dx)
                    if (past && !wasPast) {
                        // A discreet tick at the threshold: releasing now opens
                        // Active Frames, sliding back down still cancels.
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    wasPast = past
                    setPill(past = past, hidden = true)
                    if (!cancelled && dy > dp(6f) && !captureTried && veil?.hasWindow() != true) {
                        captureWindowForVeil()
                    }
                    // Follow the finger only. Nothing opens while it is down,
                    // however far or however long the slide is held.
                    veil?.setDrag(drag, past)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    stripFingerDown = false
                    lastStripTouchAt = SystemClock.uptimeMillis()
                    clearRecentsBounce()
                    setPill(past = false, hidden = false)
                    if (finished) return true
                    val dy = downY - event.rawY
                    val dx = event.rawX - downX
                    val open = tracking && !cancelled && dy >= commitThreshold && dy > abs(dx)
                    if (open) commit(velocity(event, dy))
                    else if (recentsFront) {
                        finished = true
                        tracking = false
                        tracker?.recycle(); tracker = null
                        veil?.finish(commit = false, durationMs = 200L) { removeVeil() }
                        showRecentsCover()
                        armRecentsBounce()
                        fireRecentsBounce()
                    } else cancelBack(record = lastDy > dp(24f))
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    stripFingerDown = false
                    lastStripTouchAt = SystemClock.uptimeMillis()
                    setPill(past = false, hidden = false)
                    if (finished) return true
                    // Android took the stream over, or the window went away.
                    // The finger may still be down, so this NEVER opens
                    // Active Frames directly: opening under a held finger
                    // was the 1.0.49/1.0.50 bug. But if its Recents is
                    // already up (covered black since recognition), arm
                    // the bounce so the real release lands on Active
                    // Frames instead of leaving grey Recents behind.
                    if (recentsFront) {
                        finished = true
                        tracking = false
                        tracker?.recycle(); tracker = null
                        veil?.finish(commit = false, durationMs = 200L) { removeVeil() }
                        showRecentsCover()
                        armRecentsBounce()
                    } else {
                        cancelBack(record = lastDy > dp(24f))
                    }
                    return true
                }
            }
            return true
        }
    }

    /**
     * The current window minimising gently under the finger over OLED black.
     *
     * With the ephemeral capture, the window itself is drawn shrinking from
     * full screen towards a frame as the finger rises, and growing back as
     * it comes down. Without a capture (secure window, older Android), a
     * plain black veil rises instead. Either way there is no "Aperçu" /
     * "Overview" label: only the window, a discreet theme-accent edge once
     * past the release threshold, and black.
     */
    private inner class PeekVeilView(ctx: Context) : View(ctx) {
        private var drag = 0f
        private var past = false
        private var window: Bitmap? = null
        private var finishing = false
        private var finishT = 0f
        private var commitFinish = false
        private var fade = 1f
        private var bgFade = 1f
        private var animator: android.animation.ValueAnimator? = null

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 0, 0, 0) }
        private val card = RectF()
        private val clip = Path()

        fun hasWindow(): Boolean = window != null && window?.isRecycled != true

        fun setWindow(bitmap: Bitmap) {
            window?.recycle()
            window = bitmap
            invalidate()
        }

        fun dispose() {
            animator?.cancel()
            animator = null
            window?.recycle()
            window = null
        }

        fun setDrag(px: Float, pastThreshold: Boolean) {
            if (finishing) return
            drag = px.coerceAtLeast(0f)
            past = pastThreshold
            invalidate()
        }

        /**
         * Commit: finish shrinking towards a frame while fading, revealing
         * Active Frames underneath. Cancel: grow back to full size (drag to
         * zero), revealing the current app exactly as it was.
         */
        fun finish(commit: Boolean, durationMs: Long, onDone: () -> Unit) {
            if (finishing) { onDone(); return }
            finishing = true
            commitFinish = commit
            val from = drag
            val to = if (commit) fullDrag() * 1.18f else 0f
            animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener {
                    val t = it.animatedFraction
                    finishT = t
                    drag = from + (to - from) * t
                    // Card stays solid while it shrinks into place, then
                    // melts into the Active Frames grid at the very end.
                    fade = if (!commit) 1f
                        else if (t < 0.68f) 1f
                        else 1f - (t - 0.68f) / 0.32f
                    // The black behind stays opaque until the very end of
                    // a commit, so Android's Recents cannot flash through
                    // the fading window; Active Frames is revealed only
                    // once it is already in place underneath.
                    bgFade = if (!commit || t < 0.82f) 1f else 1f - (t - 0.82f) / 0.18f
                    invalidate()
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) = onDone()
                    override fun onAnimationCancel(animation: android.animation.Animator) = onDone()
                })
                start()
            }
        }

        /** Finger travel (px) for the full minimise; the release threshold sits well inside it. */
        private fun fullDrag(): Float = dp(380f).toFloat()

        override fun onDraw(canvas: Canvas) {
            if (drag <= 0f || width == 0 || height == 0) return
            val progress = (drag / fullDrag()).coerceIn(0f, 1f)
            // Smoothstep, not ease-out: ease-out shrank fastest at the very
            // start, which read as instant. This starts and ends gently and
            // the window visibly follows the finger the whole way.
            val eased = progress * progress * (3f - 2f * progress)
            val bitmap = window
            if (bitmap == null || bitmap.isRecycled) {
                // No capture (secure window, rate limit, older Android):
                // only a light dim and the accent line following the
                // finger. Never a rising black block -- that read as the
                // black screens of the 31 December video.
                // Near-opaque black quickly: a translucent dim let the
                // grey system Recents flash through (1.0.52).
                val dim = (drag / dp(56f)).coerceIn(0f, 1f)
                fill.color = Color.argb((242f * dim * fade).toInt().coerceIn(0, 242), 0, 0, 0)
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
                val acc = MeegoTheme.accent(context)
                edge.style = Paint.Style.FILL
                edge.color = Color.argb(((if (past) 255 else 160) * fade).toInt(),
                    Color.red(acc), Color.green(acc), Color.blue(acc))
                val lineY = (height - drag).coerceIn(dp(24f).toFloat(), height.toFloat())
                canvas.drawRect(width * 0.16f, lineY, width * 0.84f, lineY + dp(3f), edge)
                edge.style = Paint.Style.STROKE
                return
            }
            // OLED black behind, fully opaque within the first 40dp of
            // travel: ramping it over the whole 380dp minimise left it
            // mostly transparent at the release threshold, so Android's
            // grey Recents flashed through it (1.0.52).
            val bg = (drag / dp(40f)).coerceIn(0f, 1f)
            fill.color = Color.argb((255f * bg * bgFade).toInt().coerceIn(0, 255), 0, 0, 0)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
            // The window itself, shrinking gently and rising a little with
            // the finger. At full drag it is about 62% of the screen: clearly
            // a frame in the making, still fully readable.
            // Under the finger: screenshot reduced as it rises, growing
            // back as it redescends (drag drives both ways). On release
            // upward, it keeps shrinking into a card joining Active
            // Frames, rising towards the grid.
            val cardShrink = if (commitFinish) 1f - 0.34f * finishT else 1f
            val scale = (1f - 0.38f * eased) * cardShrink
            val cardW = width * scale
            val cardH = height * scale
            val cx = width / 2f
            val cy = height / 2f - drag * 0.10f -
                if (commitFinish) height * 0.07f * finishT else 0f
            card.set(cx - cardW / 2f, cy - cardH / 2f, cx + cardW / 2f, cy + cardH / 2f)
            val radius = dp(20f) * eased + if (commitFinish) dp(10f) * finishT else 0f
            // Soft shadow under the shrinking window.
            shadowPaint.alpha = (150f * eased * fade).toInt().coerceIn(0, 150)
            canvas.drawRoundRect(
                RectF(card.left, card.top + dp(10f), card.right, card.bottom + dp(10f)),
                radius, radius, shadowPaint
            )
            clip.reset()
            clip.addRoundRect(card, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            bitmapPaint.alpha = (255f * fade).toInt().coerceIn(0, 255)
            canvas.drawBitmap(bitmap, null, card, bitmapPaint)
            canvas.restore()
            // Discreet accent edge, brighter once releasing would open frames.
            val acc = MeegoTheme.accent(context)
            edge.strokeWidth = dp(2f).toFloat()
            edge.color = Color.argb(((if (past) 235 else 110) * eased * fade).toInt().coerceIn(0, 255),
                Color.red(acc), Color.green(acc), Color.blue(acc))
            canvas.drawRoundRect(card, radius, radius, edge)
        }
    }
}
