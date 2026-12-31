package com.amiigo.harmattan

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.util.Locale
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
 *    the bottom of other apps (see [ActiveFramesGesture]). Window-state events tell it which app
 *    is in front, so the strip hides over Meego Update, Settings and permission dialogs, and so
 *    Android's own Recents window can be bounced to Active Frames when the system gesture wins.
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

    override fun onServiceConnected() {
        instance = this
        // Apply the current event configuration in code as well as in XML, so an
        // app update takes effect on the already-enabled service instead of
        // waiting for the user to switch it off and on again in Accessibility.
        serviceInfo = serviceInfo?.apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOWS_CHANGED
            notificationTimeout = 0L
        }
        removeStrip()
        refreshBottomGesture()
    }

    override fun onDestroy() {
        removeStrip()
        removeVeil()
        removeCover()
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotation: rebuild the strip at the new width/height, drop any veil mid-gesture.
        removeVeil()
        removeCover()
        removeStrip()
        refreshBottomGesture()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString().orEmpty()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) foregroundPackage = pkg
        if (!ActiveFramesGesture.enabled(this)) {
            removeStrip()
            removeCover()
            return
        }
        // Android's own Recents won the swipe-up-and-hold: cover its grey screen with
        // pure black at once, then land on Active Frames instead of leaving it visible.
        // TYPE_WINDOWS_CHANGED is listened to as well as window-state changes because
        // it can fire while the Recents window is still being put up, before the
        // state change that used to arrive about a second late on the TCL.
        val stateChanged = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (ActiveFramesGesture.isSystemRecents(this, pkg, cls) &&
            (stateChanged || foregroundPackage != packageName)) {
            val now = SystemClock.uptimeMillis()
            if (now - lastBounceAt > 400L) {
                lastBounceAt = now
                removeVeil()
                showCover()
                ActiveFramesGesture.openFrames(this, "redirected")
            }
            return
        }
        if (stateChanged && pkg == packageName) {
            // Meego Update is in front: the cover has done its job, lift it shortly
            // after the frames are on screen rather than snapping it away. Only a
            // state change counts here — the cover's own window appearing also
            // fires a windows-changed event under our package.
            cover?.postDelayed({ removeCover() }, 140L)
        }
        if (stateChanged) refreshBottomGesture()
    }

    override fun onInterrupt() {}

    fun lock(): Boolean = Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)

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
            dp(if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 26f else 36f),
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
        val view = veil ?: return
        veil = null
        runCatching { getSystemService(WindowManager::class.java)?.removeView(view) }
    }

    /**
     * Opaque OLED-black cover put up the instant Android's Recents is recognised,
     * so its grey multitasking screen is never what the user is left looking at
     * while Meego Update comes to the front. Lifted when Meego Update is in front,
     * and always lifted by the safety delay even if that event never arrives.
     */
    private fun showCover() {
        if (cover != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        val view = TextView(this).apply {
            setBackgroundColor(Color.BLACK)
            gravity = Gravity.CENTER
            text = if (Locale.getDefault().language == "fr") "Aperçu" else "Overview"
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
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
     * The transparent bottom strip. A slide up from it raises the veil under the finger
     * and opens Active Frames as soon as the slide is unmistakable, while the finger is
     * still down: waiting for release is what let Android's own swipe-up-and-hold win,
     * because the system cancels this strip's touch stream (ACTION_CANCEL) and the old
     * code then did nothing at all. That cancellation is now treated as the gesture it
     * is — if the finger had already travelled up, Active Frames opens from there too.
     * Sliding back down before the threshold, or sideways, still cancels; a plain tap
     * does nothing.
     */
    private inner class BottomStripView(ctx: Context) : View(ctx) {
        private var downX = 0f
        private var downY = 0f
        private var lastDx = 0f
        private var lastDy = 0f
        private var tracking = false
        private var cancelled = false
        private var triggered = false
        private var tracker: VelocityTracker? = null
        private var downAt = 0L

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

        private fun trigger(velocity: Float) {
            if (triggered) return
            triggered = true
            tracking = false
            tracker?.recycle(); tracker = null
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            val finishMs = when {
                velocity >= 1400f -> 150L
                velocity >= 800f -> 200L
                velocity >= 350f -> 260L
                else -> 340L
            }
            veil?.finish(finishMs) { removeVeil() }
            ActiveFramesGesture.openFrames(this@SleepService, "opened", velocity)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val threshold = dp(56f).toFloat()
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    lastDx = 0f
                    lastDy = 0f
                    tracking = true
                    cancelled = false
                    triggered = false
                    downAt = event.eventTime
                    tracker?.recycle(); tracker = VelocityTracker.obtain().also { it.addMovement(event) }
                    showVeil()?.setDrag(0f, false)
                    return true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    cancelled = true
                    veil?.setDrag(0f, false)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!tracking) return true
                    tracker?.addMovement(event)
                    val dx = event.rawX - downX
                    val dy = downY - event.rawY
                    lastDx = dx
                    lastDy = dy
                    if (!cancelled && abs(dx) > dp(64f) && abs(dx) > abs(dy)) cancelled = true
                    val drag = if (cancelled) 0f else dy.coerceAtLeast(0f)
                    val past = !cancelled && dy >= threshold && dy > abs(dx)
                    veil?.setDrag(drag, past)
                    // Open now, finger still down, before Android's hold can take over.
                    if (past) trigger(velocity(event, dy))
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (triggered) return true
                    val dy = downY - event.rawY
                    val dx = event.rawX - downX
                    val open = tracking && !cancelled && dy >= threshold && dy > abs(dx)
                    if (open) {
                        trigger(velocity(event, dy))
                    } else {
                        tracking = false
                        tracker?.recycle(); tracker = null
                        veil?.finish(170L) { removeVeil() }
                        if (dy > dp(24f)) ActiveFramesGesture.record(this@SleepService, "cancelled")
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    // Android's system gesture has taken the touch stream over. If the
                    // finger had already slid up, that is the gesture: open Active
                    // Frames from here instead of dropping it and leaving the grey
                    // Android multitasking on screen.
                    if (!triggered && tracking && !cancelled &&
                        lastDy >= dp(28f) && lastDy > abs(lastDx)) {
                        trigger(velocity(event, lastDy))
                    } else {
                        tracking = false
                        tracker?.recycle(); tracker = null
                        veil?.finish(170L) { removeVeil() }
                    }
                    return true
                }
            }
            return true
        }
    }

    /** The black veil that rises from the bottom under the finger, theme-accent edge on top. */
    private inner class PeekVeilView(ctx: Context) : View(ctx) {
        private var drag = 0f
        private var past = false
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG)
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

        fun setDrag(px: Float, pastThreshold: Boolean) {
            drag = px
            past = pastThreshold
            invalidate()
        }

        private var finishing = false
        private var fade = 1f

        /** Rise to full cover while fading out, revealing Active Frames underneath. */
        fun finish(durationMs: Long, onDone: () -> Unit) {
            if (finishing) { onDone(); return }
            finishing = true
            val from = drag
            val to = if (height > 0) height / 0.85f else from
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener {
                    val t = it.animatedFraction
                    drag = from + (to - from) * t
                    fade = 1f - t
                    invalidate()
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) = onDone()
                    override fun onAnimationCancel(animation: android.animation.Animator) = onDone()
                })
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (drag <= 0f || width == 0 || height == 0) return
            val veilH = (drag * 0.85f).coerceAtMost(height * 0.42f)
            val top = height - veilH
            val alpha = (veilH / (height * 0.42f) * 235f * fade).toInt().coerceIn(0, 235)
            fill.color = Color.argb(alpha, 0, 0, 0)
            canvas.drawRect(0f, top, width.toFloat(), height.toFloat(), fill)
            val acc = MeegoTheme.accent(context)
            edge.color = Color.argb(((if (past) 255 else 160) * fade).toInt(),
                Color.red(acc), Color.green(acc), Color.blue(acc))
            canvas.drawRect(0f, top, width.toFloat(), top + dp(3f), edge)
            if (veilH > dp(56f)) {
                label.color = Color.argb(((if (past) 255 else 170) * fade).toInt(), 255, 255, 255)
                label.textSize = dp(22f).toFloat()
                val text = if (Locale.getDefault().language == "fr") "Aperçu" else "Overview"
                canvas.drawText(text, width / 2f, top + dp(44f), label)
            }
        }
    }
}
