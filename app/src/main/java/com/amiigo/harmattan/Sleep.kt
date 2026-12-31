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
 *  - carry the "slide up from the bottom to Active Frames" gesture: a thin transparent strip at
 *    the bottom of other apps (see [ActiveFramesGesture]). While the finger is down, an ephemeral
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
    private var veil: PeekVeilView? = null
    private var cover: View? = null
    private var foregroundPackage: String? = null
    private var lastBounceAt = 0L
    private var captureGeneration = 0

    // Release-only semantics (31 Dec report: swiping up switched straight
    // to Active Frames with the finger still on the screen). Two paths used
    // to open frames before release: Android cancelling the strip's touch
    // stream to take its own bottom gesture over (committed at once), and
    // the Recents bounce firing while the swipe-up-and-hold was still held.
    // Now neither opens anything while the finger may still be down: the
    // minimised window stays under the finger, and opening waits for the
    // strip's ACTION_UP — or, if Android stole the stream so no ACTION_UP
    // will ever arrive, for a touch-interaction end / Home coming to the
    // front / a quiet settle after the takeover, whichever comes first.
    private var stripFingerDown = false
    private var pendingRelease = false
    private var pendingVelocity = 0f
    private var lastStripTouchAt = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingFallback = Runnable { firePendingRelease() }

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
        clearPendingRelease()
        removeStrip()
        removeVeil()
        removeCover()
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotation: rebuild the strip at the new width/height, drop any veil mid-gesture.
        stripFingerDown = false
        clearPendingRelease()
        removeVeil()
        removeCover()
        removeStrip()
        refreshBottomGesture()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // A real finger release, when the phone reports touch interactions:
        // this is what a pending takeover has been waiting for.
        if (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_END) {
            if (pendingRelease && !stripFingerDown) firePendingRelease()
            return
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString().orEmpty()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) foregroundPackage = pkg
        if (!ActiveFramesGesture.enabled(this)) {
            clearPendingRelease()
            removeStrip()
            removeCover()
            return
        }
        // Android's own Recents won the swipe-up-and-hold. If that swipe is
        // ours (finger still on the strip, or a takeover already pending, or
        // the strip was touched moments ago) do NOT bounce yet: the finger
        // may still be down holding the window minimised, and switching to
        // Active Frames now is exactly the reported bug. Keep the veil (it
        // already covers the grey Recents screen with the shrinking window
        // on OLED black) and wait for release. Only a Recents that arrives
        // with no bottom gesture of ours in play (multitasking button, …)
        // bounces at once, under the plain black cover.
        // TYPE_WINDOWS_CHANGED is listened to as well as window-state changes because
        // it can fire while the Recents window is still being put up, before the
        // state change that used to arrive about a second late on the TCL.
        val stateChanged = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (ActiveFramesGesture.isSystemRecents(this, pkg, cls) &&
            (stateChanged || foregroundPackage != packageName)) {
            val now = SystemClock.uptimeMillis()
            val ourGesture = stripFingerDown || pendingRelease || now - lastStripTouchAt < 3000L
            if (ourGesture) {
                if (veil == null) showCover()
                armPendingRelease(0f)
            } else if (now - lastBounceAt > 400L) {
                lastBounceAt = now
                removeVeil()
                showCover()
                ActiveFramesGesture.openFrames(this, "redirected")
            }
            return
        }
        if (pendingRelease && stateChanged && pkg == packageName && !stripFingerDown) {
            // Android's swipe finished on Home: the finger has been released.
            firePendingRelease()
            return
        }
        if (stateChanged && pkg == packageName) {
            // Meego Update is in front: the cover has done its job, lift it shortly
            // after the frames are on screen rather than snapping it away. Only a
            // state change counts here — the cover's own window appearing also
            // fires a windows-changed event under our package.
            cover?.postDelayed({ removeCover() }, 140L)
        }
        // Refresh on windows-changed too: a missed state change (shade, dialog,
        // OEM recents) must not leave the strip missing over the next app.
        refreshBottomGesture()
    }

    override fun onInterrupt() {}

    fun lock(): Boolean = Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)

    /**
     * Android took the gesture over (touch stream cancelled, or its Recents
     * window appeared) while the finger may still be down. Hold the
     * minimised window where it is and wait for release instead of opening
     * Active Frames under the finger. The fallback only fires once the
     * strip stream is dead AND things have been quiet for a while, so a
     * held finger on a live strip never triggers it; a touch-interaction
     * end or Home coming to the front fires it sooner, at real release.
     */
    private fun armPendingRelease(velocity: Float) {
        if (velocity > 0f) pendingVelocity = velocity
        pendingRelease = true
        mainHandler.removeCallbacks(pendingFallback)
        mainHandler.postDelayed(pendingFallback, 1600L)
    }

    private fun clearPendingRelease() {
        pendingRelease = false
        pendingVelocity = 0f
        mainHandler.removeCallbacks(pendingFallback)
    }

    private fun firePendingRelease() {
        if (!pendingRelease) return
        if (stripFingerDown) {
            // Finger still on the strip: its ACTION_UP decides, never this.
            mainHandler.removeCallbacks(pendingFallback)
            mainHandler.postDelayed(pendingFallback, 700L)
            return
        }
        val velocity = pendingVelocity
        clearPendingRelease()
        lastBounceAt = SystemClock.uptimeMillis()
        veil?.finish(commit = true, durationMs = 760L) { removeVeil() }
        ActiveFramesGesture.openFrames(this, "redirected", velocity)
    }

    /** Install or remove the bottom strip to match the option and the app in front. */
    fun refreshBottomGesture() {
        val pkg = foregroundPackage
        val wanted = ActiveFramesGesture.enabled(this) &&
            (pkg == null || !ActiveFramesGesture.stripHiddenFor(this, pkg))
        if (!wanted) {
            removeVeil()
            removeStrip()
            return
        }
        if (strip != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        val view = BottomStripView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            dp(if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 32f else 44f),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
            // With button navigation the strip sits just above the buttons instead of over them;
            // with gesture navigation it owns the bottom edge the finger starts from.
            y = if (navigationMode() == 2) 0 else dp(52f)
            setTitle("Meego Update Active Frames")
        }
        runCatching { wm.addView(view, params) }
            .onSuccess { strip = view }
            .onFailure { ActiveFramesGesture.record(this, "failed") }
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
        if (Build.VERSION.SDK_INT < 30) return
        val generation = ++captureGeneration
        val main = Handler(Looper.getMainLooper())
        val executor = Executor { command -> main.post(command) }
        runCatching {
            takeScreenshot(Display.DEFAULT_DISPLAY, executor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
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
                    // Plain black veil fallback; no label either way.
                }
            })
        }
    }

    /**
     * Opaque OLED-black cover put up the instant Android's Recents is recognised,
     * so its grey multitasking screen is never what the user is left looking at
     * while Meego Update comes to the front. Plain black only: no "Aperçu" /
     * "Overview" label is shown during multitasking. Lifted when Meego Update
     * is in front, and always lifted by the safety delay even if that event
     * never arrives.
     */
    private fun showCover() {
        if (cover != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        val view = View(this).apply { setBackgroundColor(Color.BLACK) }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE
        ).apply { setTitle("Meego Update Active Frames") }
        runCatching { wm.addView(view, params) }
            .onSuccess {
                cover = view
                view.postDelayed({ removeCover() }, 900L)
            }
    }

    private fun removeCover() {
        val view = cover ?: return
        cover = null
        runCatching { getSystemService(WindowManager::class.java)?.removeView(view) }
    }

    internal fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    /**
     * The transparent bottom strip.
     *
     * Gesture semantics, kept deliberately distinct from the dock:
     *  - slide up from the very bottom: the current window minimises gently
     *    under the finger, following it (see [PeekVeilView]);
     *  - release past the threshold: Active Frames opens — only then;
     *  - slide back down before releasing: the window grows back to full
     *    size and the user stays in the current app. This return never
     *    opens the dock (the dock is the down-then-back-up aller-retour
     *    on Home).
     *
     * If Android itself cancels the touch stream to take its own bottom
     * gesture over, nothing opens there either: the finger is usually
     * still down, so the minimised window is held and opening waits for
     * release (see armPendingRelease). Below a clear upward travel, a
     * cancellation is treated as a return to the app.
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
        // Android may cancel the stream well before the release threshold when
        // its own bottom gesture takes over; a clear upward travel by then is
        // the gesture, not a cancel back into the app.
        private val cancelThreshold: Float get() = dp(52f).toFloat()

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
            val finishMs = when {
                velocity >= 1400f -> 560L
                velocity >= 800f -> 680L
                velocity >= 350f -> 800L
                else -> 940L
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
            // Keep Android's own bottom-edge gesture from stealing this strip:
            // without an exclusion rect the system cancels the touch stream
            // before the finger reaches the release threshold, so releasing
            // never opened Active Frames (the 1.0.46 report). The strip is
            // well inside Android's 200dp exclusion limit.
            if (Build.VERSION.SDK_INT >= 29 && w > 0 && h > 0) {
                systemGestureExclusionRects = listOf(Rect(0, 0, w, h))
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    stripFingerDown = true
                    lastStripTouchAt = SystemClock.uptimeMillis()
                    clearPendingRelease()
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
                    tracker?.recycle(); tracker = VelocityTracker.obtain().also { it.addMovement(event) }
                    // Capture before the veil exists, so the shrinking image
                    // can never contain the veil itself.
                    captureWindowForVeil()
                    showVeil()?.setDrag(0f, false)
                    return true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    cancelled = true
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
                    // Follow the finger only. Nothing opens while it is down,
                    // however far or however long the slide is held.
                    veil?.setDrag(drag, past)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    stripFingerDown = false
                    lastStripTouchAt = SystemClock.uptimeMillis()
                    clearPendingRelease()
                    if (finished) return true
                    val dy = downY - event.rawY
                    val dx = event.rawX - downX
                    val open = tracking && !cancelled && dy >= commitThreshold && dy > abs(dx)
                    if (open) commit(velocity(event, dy))
                    else cancelBack(record = lastDy > dp(24f))
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    stripFingerDown = false
                    lastStripTouchAt = SystemClock.uptimeMillis()
                    if (finished) return true
                    // Android's system gesture took the stream over — but the
                    // finger is usually still on the screen at this point, so
                    // committing here switched straight to Active Frames with
                    // the finger down (the 1.0.48 report). Instead: freeze the
                    // minimised window under the finger and wait for release
                    // (see armPendingRelease). Below a clear upward travel it
                    // is a return to the current app.
                    if (tracking && !cancelled &&
                        lastDy >= cancelThreshold && lastDy > abs(lastDx)) {
                        tracking = false
                        val v = velocity(event, lastDy)
                        tracker?.recycle(); tracker = null
                        veil?.setDrag(lastDy.coerceAtLeast(0f), lastDy >= commitThreshold)
                        armPendingRelease(v)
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
        private var fade = 1f
        private var animator: android.animation.ValueAnimator? = null

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 0, 0, 0) }
        private val card = RectF()
        private val clip = Path()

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
            val from = drag
            val to = if (commit) fullDrag() * 1.18f else 0f
            animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener {
                    val t = it.animatedFraction
                    drag = from + (to - from) * t
                    fade = if (commit) 1f - t * t else 1f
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
                // Fallback: plain black veil rising from the bottom, accent
                // edge on top, no label.
                val veilH = (drag * 0.85f).coerceAtMost(height * 0.42f)
                val top = height - veilH
                val alpha = (veilH / (height * 0.42f) * 235f * fade).toInt().coerceIn(0, 235)
                fill.color = Color.argb(alpha, 0, 0, 0)
                canvas.drawRect(0f, top, width.toFloat(), height.toFloat(), fill)
                val acc = MeegoTheme.accent(context)
                edge.style = Paint.Style.FILL
                edge.color = Color.argb(((if (past) 255 else 150) * fade).toInt(),
                    Color.red(acc), Color.green(acc), Color.blue(acc))
                canvas.drawRect(0f, top, width.toFloat(), top + dp(3f), edge)
                edge.style = Paint.Style.STROKE
                return
            }
            // OLED black behind, deepening as the window minimises.
            fill.color = Color.argb((242f * eased * fade).toInt().coerceIn(0, 242), 0, 0, 0)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
            // The window itself, shrinking gently and rising a little with
            // the finger. At full drag it is about 70% of the screen: clearly
            // a frame in the making, still fully readable.
            val scale = 1f - 0.26f * eased
            val cardW = width * scale
            val cardH = height * scale
            val cx = width / 2f
            val cy = height / 2f - drag * 0.10f
            card.set(cx - cardW / 2f, cy - cardH / 2f, cx + cardW / 2f, cy + cardH / 2f)
            val radius = dp(20f) * eased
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
