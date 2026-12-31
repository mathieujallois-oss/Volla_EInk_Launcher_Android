package com.amiigo.harmattan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.view.View
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A wallpaper behind home (Customize Today). The N9 home was black; this is an option on top of it:
 * sharp behind Today, with a black gradient at the top so the date and weather stay readable and a
 * darkness behind the notifications and feed, and blurred behind Applications and Recents.
 */
object Wallpaper {
    private fun file(ctx: Context) = File(ctx.filesDir, "wallpaper.jpg")
    fun exists(ctx: Context) = file(ctx).exists()
    fun stamp(ctx: Context) = file(ctx).lastModified()

    /** Darkness behind the notifications and feed, 0..1. */
    fun dim(ctx: Context) = prefs(ctx).getFloat("wallpaper_dim", 0.4f)
    fun setDim(ctx: Context, f: Float) = prefs(ctx).edit().putFloat("wallpaper_dim", f).apply()
    /** Blur behind Applications and Recents, 0..1 (of [MAX_BLUR]). */
    fun blur(ctx: Context) = prefs(ctx).getFloat("wallpaper_blur", 0.6f)
    fun setBlur(ctx: Context, f: Float) = prefs(ctx).edit().putFloat("wallpaper_blur", f).apply()
    /** The wallpaper scrolls along, endlessly, as you swipe between views. */
    fun parallax(ctx: Context) = prefs(ctx).getBoolean("wallpaper_parallax", true)
    fun setParallax(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("wallpaper_parallax", on).apply()
    /** How far it scrolls for each view swiped, as a share of the screen's width. */
    const val PARALLAX = 0.25f
    /** The dark shade at the top of Today, behind the date and weather. */
    fun topShade(ctx: Context) = prefs(ctx).getBoolean("wallpaper_top_shade", true)
    fun setTopShade(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("wallpaper_top_shade", on).apply()
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("home", Context.MODE_PRIVATE)
    const val MAX_BLUR = 90f // device px

    /**
     * Copy the chosen picture in, scaled to the screen. Blocking. The whole picture is read first and
     * checked, then written beside the old one and swapped in, so a short read or a view reloading
     * mid-write can never leave a half picture (it used to be cut off with a black bottom).
     */
    fun save(ctx: Context, uri: Uri): Boolean = runCatching {
        val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val dm = ctx.resources.displayMetrics
        val target = max(dm.widthPixels, dm.heightPixels)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return false
        var sample = 1
        while (max(o.outWidth, o.outHeight) / (sample * 2) >= target) sample *= 2
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return false
        val tmp = File(ctx.filesDir, "wallpaper.tmp")
        tmp.outputStream().use { if (!b.compress(Bitmap.CompressFormat.JPEG, 92, it)) return false }
        tmp.setLastModified(max(System.currentTimeMillis(), stamp(ctx) + 1000L))
        tmp.renameTo(file(ctx))
    }.getOrDefault(false)

    fun remove(ctx: Context) { file(ctx).delete() }

    /**
     * Save an already-decoded picture (a downloaded cover, say) as the wallpaper,
     * atomically like [save]. Blocking.
     */
    fun saveBitmap(ctx: Context, bmp: Bitmap): Boolean = runCatching {
        val dm = ctx.resources.displayMetrics
        val target = max(dm.widthPixels, dm.heightPixels) * 2
        val side = max(bmp.width, bmp.height)
        val scaled = if (side > target) {
            val k = target.toFloat() / side
            Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1),
                (bmp.height * k).toInt().coerceAtLeast(1), true)
        } else bmp
        val tmp = File(ctx.filesDir, "wallpaper.tmp")
        tmp.outputStream().use { if (!scaled.compress(Bitmap.CompressFormat.JPEG, 92, it)) return false }
        // The stamp is the file time: make sure a same-second replacement still reads as new.
        tmp.setLastModified(max(System.currentTimeMillis(), stamp(ctx) + 1000L))
        tmp.renameTo(file(ctx))
    }.getOrDefault(false)

    /** Also make it Android's home wallpaper, so Recents (and anything else showing it) matches. */
    fun shareWithSystem(ctx: Context) = prefs(ctx).getBoolean("wallpaper_share_system", false)
    fun setShareWithSystem(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("wallpaper_share_system", on).apply()

    /**
     * Hand the picture to Android as its home-screen wallpaper (the lock screen keeps its own).
     * Blocking; false if there's no picture or Android refused.
     */
    fun applyToSystem(ctx: Context): Boolean = runCatching {
        val b = load(ctx) ?: return false
        val fitted = fittedBitmap(ctx, b, MeegoTheme.surface(ctx))
        android.app.WallpaperManager.getInstance(ctx)
            .setBitmap(fitted, Rect(0, 0, fitted.width, fitted.height), true,
                android.app.WallpaperManager.FLAG_SYSTEM)
        true
    }.getOrDefault(false)

    fun load(ctx: Context): Bitmap? = file(ctx).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /**
     * Android's Recents (multitasking) screen is drawn by the phone's system, not by this
     * launcher: its light grey backdrop is the blurred system wallpaper under a light scrim.
     * A black system wallpaper makes that backdrop black. On by default since 1.0.21-beta;
     * the switch in Customize Today turns it off (the previous phone wallpaper is not kept).
     */
    fun recentsBlack(ctx: Context) = prefs(ctx).getBoolean("recents_black", true)
    fun setRecentsBlack(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("recents_black", on).apply()

    /**
     * Hand Android a black home wallpaper (the chosen picture heavily darkened when there is
     * one, so Recents still echoes it), so the system multitasking backdrop turns black.
     * Blocking. The lock screen keeps its own wallpaper.
     */
    fun applyRecentsBlack(ctx: Context): Boolean = MeegoTheme.ensureCurrentWallpaper(ctx, force = true)

    /**
     * On every Home activation, make sure Android's current wallpaper matches
     * the theme — pure OLED black by default — and put it back if something
     * else replaced it. (Was: apply once after the update that introduced it.)
     */
    fun applyRecentsBlackOnce(ctx: Context) = MeegoTheme.ensureOnActivation(ctx)

    /** [b] drawn to cover [dst], centred. */
    fun drawCover(c: Canvas, b: Bitmap, dst: Rect, p: Paint) {
        val k = max(dst.width() / b.width.toFloat(), dst.height() / b.height.toFloat())
        val w = (dst.width() / k).toInt(); val h = (dst.height() / k).toInt()
        val l = (b.width - w) / 2; val t = (b.height - h) / 2
        c.drawBitmap(b, Rect(l, t, l + w, t + h), dst, p)
    }

    /**
     * [b] adapted to [w] x [h] without cutting anything off: the whole
     * picture is scaled to fit inside, centred, and the space left around
     * it is filled with the plain [backdrop] colour. A cover found by name
     * (poster, album, game capsule) therefore stays entirely visible on
     * the tall screen instead of losing its sides or its top and bottom.
     * [shift] and [backdropBmp] are kept for call-site compatibility and
     * ignored: the picture never moves, so no edge of it can ever leave
     * the screen.
     */
    fun drawFitted(c: Canvas, b: Bitmap, w: Int, h: Int, shift: Float, p: Paint,
                   backdrop: Int = 0xFF000000.toInt(), backdropBmp: Bitmap? = null) {
        if (w <= 0 || h <= 0) return
        val alpha = p.alpha
        p.shader = null
        p.color = (alpha shl 24) or (backdrop and 0xFFFFFF)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        // No tiled/mirrored echo behind it: blown up cover-style it read as a
        // second, offset, cropped copy of the picture (Kill Bill captures,
        // 31 Dec). The space around the whole picture stays the plain theme
        // surface, so nothing on screen looks cut or shifted.
        val k = min(w / b.width.toFloat(), h / b.height.toFloat())
        val fw = b.width * k; val fh = b.height * k
        val l = (w - fw) / 2f; val t = (h - fh) / 2f
        p.alpha = alpha
        c.drawBitmap(b, null, RectF(l, t, l + fw, t + fh), p)
        p.alpha = alpha
    }

    /** A tiny copy of [b]: blown back up with filtering, it reads as a blur. */
    fun blurredCopy(b: Bitmap): Bitmap {
        val w = 28
        val h = (28f * b.height / b.width).toInt().coerceIn(1, 64)
        return Bitmap.createScaledBitmap(b, w, h, true)
    }

    /**
     * [src] composed at the screen's own size, whole picture fitted in
     * (see [drawFitted]), for handing to Android as its wallpaper: given
     * the raw picture, Android cover-crops it to the screen itself.
     */
    fun fittedBitmap(ctx: Context, src: Bitmap, backdrop: Int): Bitmap {
        val dm = ctx.resources.displayMetrics
        val wm = android.app.WallpaperManager.getInstance(ctx)
        // Compose at the size Android asks for (often wider than the screen
        // for parallax): handed a screen-sized bitmap it cover-crops and
        // shifts it itself, which is the offset crop in the captures.
        val w = max(dm.widthPixels, wm.desiredMinimumWidth).coerceAtLeast(1)
        val h = max(dm.heightPixels, wm.desiredMinimumHeight).coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        drawFitted(Canvas(out), src, w, h, 0f, Paint(Paint.FILTER_BITMAP_FLAG),
            backdrop, blurredCopy(src))
        return out
    }

    /**
     * The darkening over the picture: the chosen darkness everywhere, and over it, by [top] (0..1),
     * a black shade through the date row that fades out below it.
     */
    fun drawShade(c: Canvas, width: Int, height: Int, topH: Float, dim: Float, p: Paint, top: Float = 1f,
                  tint: Int = 0xFF000000.toInt()) {
        val d = (dim * 255).toInt().coerceIn(0, 255)
        p.shader = null
        p.color = (d shl 24) or (tint and 0xFFFFFF)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        if (top <= 0.004f || topH <= 1f) return
        p.color = tint or 0xFF000000.toInt() // full alpha, or it would fade the gradient too
        val end = topH * 1.8f
        fun a(x: Int) = ((x * top).toInt().coerceIn(0, 255)) shl 24
        p.shader = LinearGradient(0f, 0f, 0f, end, intArrayOf(a(0xF2), a(0xE0), 0), floatArrayOf(0f, topH / end, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, width.toFloat(), end, p)
        p.shader = null
    }

    /**
     * [b] covering [w] x [h], scrolled left by [shift] px and repeated endlessly, every other copy
     * mirrored so the joins are seamless. With [shift] 0 it's the same as [drawCover].
     */
    fun drawTiled(c: Canvas, b: Bitmap, w: Int, h: Int, shift: Float, p: Paint) {
        val k = max(w / b.width.toFloat(), h / b.height.toFloat())
        val tw = b.width * k
        val th = b.height * k
        val ty = (h - th) / 2f
        val start = -(tw - w) / 2f - shift
        var i = kotlin.math.floor(-start / tw).toInt()
        val dst = android.graphics.RectF()
        while (true) {
            val x = start + i * tw
            if (x >= w) break
            dst.set(x, ty, x + tw, ty + th)
            if (Math.floorMod(i, 2) == 1) {
                c.save(); c.scale(-1f, 1f, dst.centerX(), 0f); c.drawBitmap(b, null, dst, p); c.restore()
            } else c.drawBitmap(b, null, dst, p)
            i++
        }
    }
}

/** The wallpaper layer under home's panels. [blurAmount] 0 = Today (sharp), 1 = the other panels. */
class WallpaperView(ctx: Context) : View(ctx) {
    private var bmp: Bitmap? = null
    private var stamp = -1L
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shade = Paint()
    var blurAmount = 0f
        set(v) { if (abs(v - field) > 0.004f || v == 0f || v == 1f) { field = v; applyBlur() } }
    /** Off: hidden even with a picture set (the other layer is showing it). */
    var active = true
        set(v) { field = v; visibility = if ((shown() != null || matrix()) && v) VISIBLE else GONE; if (v) invalidate() }

    /** The picture drawn: none in OLED or Matrix theme, else Now Playing, else the chosen one. */
    private fun shown(): Bitmap? =
        if (MeegoTheme.isOled(context) || MeegoTheme.isMatrix(context)) null
        else NowPlayingWall.picture ?: bmp

    private fun matrix() = MeegoTheme.isMatrix(context)
    private var lastShown: Bitmap? = null
    private var previous: Bitmap? = null
    // Tiny blurred copies for the fitted backdrop, cached by picture.
    private val blurredCache = ArrayList<Pair<Bitmap, Bitmap>>()
    private fun blurred(b: Bitmap): Bitmap {
        blurredCache.firstOrNull { it.first === b }?.let { return it.second }
        val copy = Wallpaper.blurredCopy(b)
        blurredCache.add(0, b to copy)
        while (blurredCache.size > 2) blurredCache.removeAt(blurredCache.lastIndex)
        return copy
    }
    private var fade = 1f
    private var fadeAnim: android.animation.ValueAnimator? = null

    /** Called when the Now Playing picture changes: cross-fade to it (or back). */
    fun pictureChanged() {
        val now = shown()
        if (now === lastShown) return
        previous = lastShown; lastShown = now
        visibility = if ((now != null || matrix()) && active) VISIBLE else GONE
        fadeAnim?.cancel()
        if (previous == null || now == null) { fade = 1f; invalidate(); return }
        fade = 0f
        fadeAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 600; interpolator = Ease.outSine
            addUpdateListener { fade = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { previous = null } })
            start()
        }
    }

    /** Where Today's date row ends (the black gradient's length), device px. */
    var topH = 0f

    /**
     * For Today's own copy (inside the scaled panel, below the status bar): how far above this view
     * the screen starts, and the screen's height, in this view's px. Then it matches the full-screen one.
     */
    var screenTop = 0f
    var screenH = 0f

    /** How far the picture has scrolled, in screen widths (grows without end as you swipe round). */
    var phase = 0f
        set(v) { if (abs(v - field) > 0.0001f) { field = v; if (parallax) invalidate() } }
    private var parallax = true
    private var topShade = true

    /** How far Today is scrolled (device px): the dark top fades out as the date scrolls away. */
    var todayScroll = 0f
        set(v) { val c = v.coerceAtLeast(0f); if (abs(c - field) > 0.5f) { field = c; if (topShade) invalidate() } }
    private var lastRing = Float.NaN
    private var travelled = 0f

    /** Follow home's ring [offset] (of [n] views): its steps add up, even across its wrap-around. */
    fun ring(offset: Float, n: Int) {
        if (lastRing.isNaN()) lastRing = offset
        var d = offset - lastRing
        d = ((d + n / 2f) % n + n) % n - n / 2f
        lastRing = offset
        travelled += d
        phase = travelled * Wallpaper.PARALLAX
    }

    /** Pick up a new or removed picture and the latest settings. */
    fun refresh() {
        val s = if (Wallpaper.exists(context)) Wallpaper.stamp(context) else 0L
        if (s != stamp) { stamp = s; bmp = if (s == 0L) null else Wallpaper.load(context) }
        lastShown = shown()
        visibility = if ((lastShown != null || matrix()) && active) VISIBLE else GONE
        parallax = Wallpaper.parallax(context)
        topShade = Wallpaper.topShade(context)
        applyBlur(); invalidate()
    }

    private fun applyBlur() {
        if (Build.VERSION.SDK_INT < 31) return
        // The Matrix rain stays sharp (and cheap): no blur render effect on it.
        val r = if (matrix()) 0f else Wallpaper.blur(context) * Wallpaper.MAX_BLUR * blurAmount
        setRenderEffect(if (r < 0.5f) null else RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP))
        invalidate()
    }

    // ---- Matrix rain (theme Matrix): code columns falling over black ----
    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.MONOSPACE
    }
    private val rainChars = "アィウェオカキクケコサシスセソタチツテトナニヌネノ0123456789Z:・.=*+-<>¦｜╌"

    /**
     * Falling code, deterministic per column and time step so it needs no
     * stored state: each column has its own speed, length and phase, a
     * bright head and a fading green trail. Redrawn about 20 times a
     * second while visible; nothing runs when the theme is not Matrix.
     */
    private fun drawMatrix(c: Canvas, w: Int, h: Int) {
        c.drawColor(0xFF000000.toInt())
        val cell = N9.px(26f)
        if (cell <= 0f || w <= 0 || h <= 0) return
        rainPaint.textSize = cell * 0.82f
        val cols = (w / cell).toInt() + 1
        val rows = (h / cell).toInt() + 2
        val now = System.currentTimeMillis()
        for (col in 0 until cols) {
            // Per-column pseudo-random speed/length/phase from the index.
            var seed = (col + 1) * 2654435761L
            fun rnd(): Float { seed = seed * 6364136223846793005L + 1442695040888963407L; return ((seed ushr 33) % 1000) / 1000f }
            val speed = 0.55f + rnd() * 0.9f          // rows per 100 ms
            val trail = 6 + (rnd() * 14).toInt()      // trail length in rows
            val offset = rnd() * (rows + trail)
            val head = ((now / 100f) * speed + offset) % (rows + trail)
            val x = col * cell + cell * 0.12f
            for (i in 0 until trail) {
                val row = head - i
                if (row < -1f || row > rows) continue
                val y = row * cell
                val fade = 1f - i.toFloat() / trail
                rainPaint.color = when {
                    i == 0 -> 0xFFD6FFE0.toInt()                       // bright head
                    i < 3 -> MeegoTheme.withAlpha(0xFF00FF41.toInt(), (120 + 135 * fade).toInt())
                    else -> MeegoTheme.withAlpha(0xFF00B340.toInt(), (26 + 150 * fade * fade).toInt())
                }
                val step = (now / 140L).toInt()
                val idx = ((col * 31 + row.toInt() * 17 + step * 7) % rainChars.length + rainChars.length) % rainChars.length
                c.drawText(rainChars[idx].toString(), x, y, rainPaint)
            }
        }
        if (isShown) postInvalidateDelayed(50)
    }

    override fun onDraw(c: Canvas) {
        val h = if (screenH > 0f) screenH.toInt() else height
        if (matrix()) {
            c.save(); c.translate(0f, -screenTop)
            drawMatrix(c, width, h)
            val t = 1f - blurAmount
            val scrolled = 1f - (todayScroll / topH.coerceAtLeast(1f)).coerceIn(0f, 1f)
            Wallpaper.drawShade(c, width, h, topH, Wallpaper.dim(context), shade,
                if (topShade) t * t * scrolled else 0f, 0xFF000000.toInt())
            c.restore()
            return
        }
        val b = shown() ?: return
        c.save(); c.translate(0f, -screenTop)
        // With parallax the picture scrolls with the views, repeating (mirrored) without end.
        val shift = if (parallax) phase * width else 0f
        val old = previous
        if (old != null && fade < 1f) {
            p.alpha = 255
            Wallpaper.drawFitted(c, old, width, h, shift, p, MeegoTheme.surface(context), blurred(old))
            p.alpha = (fade * 255).toInt()
        }
        // Fitted, never cropped: the whole picture stays on screen; only
        // its blurred echo behind it follows the parallax.
        Wallpaper.drawFitted(c, b, width, h, shift, p, MeegoTheme.surface(context), blurred(b))
        p.alpha = 255
        // Today: the dark top for the date and weather fades in as Today arrives (it doesn't slide).
        val t = 1f - blurAmount
        val scrolled = 1f - (todayScroll / topH.coerceAtLeast(1f)).coerceIn(0f, 1f)
        Wallpaper.drawShade(c, width, h, topH, Wallpaper.dim(context), shade, if (topShade) t * t * scrolled else 0f,
            MeegoTheme.surface(context))
        c.restore()
    }

    companion object {
        /** How far the ring [offset] is from Today ([page] of [n]), 0..1. */
        fun distance(offset: Float, page: Int, n: Int): Float {
            var d = abs(offset - page) % n
            d = min(d, n - d)
            return d.coerceIn(0f, 1f)
        }
    }
}
