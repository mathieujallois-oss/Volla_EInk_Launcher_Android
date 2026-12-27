package org.einklauncher.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import kotlin.math.sin

/**
 * Halo lumineux autour de la caméra frontale à l'arrivée d'une notification.
 * Fenêtre de superposition système (autorisation « Afficher par-dessus les
 * autres applications ») : visible dans toutes les applications, écran allumé.
 * En veille, si l'option est active, l'écran est réveillé brièvement ; le halo
 * peut alors rester derrière l'écran de verrouillage selon l'appareil, Android
 * ne laissant pas une superposition passer devant le verrouillage sécurisé.
 */
object HaloOverlay {
    private val handler = Handler(Looper.getMainLooper())
    private var current: View? = null
    private var animator: ValueAnimator? = null
    private var wakeLock: PowerManager.WakeLock? = null

    fun canShow(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    fun show(ctx: Context) {
        if (!PrefsManager.isCameraHaloEnabled(ctx)) return
        if (!canShow(ctx)) return
        val app = ctx.applicationContext
        handler.post { showOnMain(app) }
    }

    private fun showOnMain(ctx: Context) {
        try {
            val durationMs = PrefsManager.getCameraHaloDurationSec(ctx) * 1000L
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isInteractive && PrefsManager.isCameraHaloWake(ctx)) {
                try {
                    wakeLock?.let { if (it.isHeld) it.release() }
                    @Suppress("DEPRECATION")
                    wakeLock = pm.newWakeLock(
                        PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                            PowerManager.ACQUIRE_CAUSES_WAKEUP,
                        "EInkLauncher:halo"
                    ).apply { acquire(durationMs + 1500L) }
                } catch (_: Exception) {}
            }
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            removeCurrent(wm)
            val density = ctx.resources.displayMetrics.density
            val size = (150 * density).toInt()
            val view = HaloView(ctx, PrefsManager.getCameraHaloColor(ctx))
            val params = WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = 0
                y = 0
            }
            wm.addView(view, params)
            current = view
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1100L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { view.phase = it.animatedValue as Float; view.invalidate() }
                start()
            }
            handler.postDelayed({ removeCurrent(wm) }, durationMs)
        } catch (_: Exception) {}
    }

    private fun removeCurrent(wm: WindowManager) {
        try { animator?.cancel() } catch (_: Exception) {}
        animator = null
        current?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        current = null
    }

    private class HaloView(ctx: Context, private val color: Int) : View(ctx) {
        var phase = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            // Centre du halo au niveau de l'encoche/caméra, en haut de l'écran.
            val cy = height * 0.30f
            val pulse = (sin(phase * Math.PI * 2).toFloat() + 1f) / 2f
            val base = width * 0.21f
            // Lueur externe diffuse, puis anneau principal bien net.
            for (i in 3 downTo 0) {
                paint.color = color
                paint.alpha = (40 + 120 * pulse).toInt() / (i + 1)
                paint.strokeWidth = width * (0.035f + i * 0.045f)
                canvas.drawCircle(cx, cy, base + i * width * 0.035f + pulse * width * 0.02f, paint)
            }
            paint.color = color
            paint.alpha = (170 + 85 * pulse).toInt()
            paint.strokeWidth = width * 0.045f
            canvas.drawCircle(cx, cy, base + pulse * width * 0.02f, paint)
        }
    }
}
