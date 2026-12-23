package org.einklauncher.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import java.text.Normalizer
import kotlin.math.hypot

class BubblesView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val grayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    private val bubbleNodes = mutableListOf<BubbleNode>()
    private val handler = Handler(Looper.getMainLooper())

    private var tiltX = 0f
    private var tiltY = 0f
    private var activeTouchedNode: BubbleNode? = null

    private data class BubbleNode(
        val view: FrameLayout,
        val depthFactor: Float
    )

    companion object {
        private val dominantColorCache = HashMap<String, Int>()

        fun extractInitials(label: String): String {
            val cleaned = Normalizer.normalize(label.trim(), Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace(Regex("[^A-Za-z0-9\\s]"), " ")
                .trim()
            val words = cleaned.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return "AP"
            return if (words.size >= 2) {
                "${words[0][0]}${words[1][0]}".uppercase()
            } else {
                val w = words[0]
                if (w.length >= 2) w.substring(0, 2).uppercase() else "${w[0]}·".uppercase()
            }
        }

        fun bestContrastTextColor(fillColor: Int, bgColor: Int): Int {
            val opaqueBg = bgColor or (0xFF shl 24)
            val effectiveFill = if (Color.alpha(fillColor) < 255) {
                ColorUtils.compositeColors(fillColor, opaqueBg)
            } else {
                fillColor
            }
            val contrastWhite = ColorUtils.calculateContrast(Color.WHITE, effectiveFill)
            val contrastBlack = ColorUtils.calculateContrast(Color.BLACK, effectiveFill)
            return if (contrastWhite >= contrastBlack) Color.WHITE else Color.BLACK
        }

        fun buildLuminanceTintFilter(tintColor: Int): ColorMatrixColorFilter {
            val r = Color.red(tintColor) / 255f
            val g = Color.green(tintColor) / 255f
            val b = Color.blue(tintColor) / 255f
            val boost = 1.12f
            val m = floatArrayOf(
                0.299f * r * boost, 0.587f * r * boost, 0.114f * r * boost, 0f, 0f,
                0.299f * g * boost, 0.587f * g * boost, 0.114f * g * boost, 0f, 0f,
                0.299f * b * boost, 0.587f * b * boost, 0.114f * b * boost, 0f, 0f,
                0f,                 0f,                 0f,                 1f, 0f
            )
            return ColorMatrixColorFilter(ColorMatrix(m))
        }

        fun cloneDrawableSafely(drawable: Drawable?, context: Context): Drawable? {
            if (drawable == null) return null
            val copy = try {
                drawable.constantState?.newDrawable(context.resources)?.mutate() ?: drawable.mutate()
            } catch (_: Exception) {
                drawable
            }
            copy.clearColorFilter()
            return copy
        }

        fun extractDominantColor(drawable: Drawable?, cacheKey: String, fallbackAccent: Int): Int {
            dominantColorCache[cacheKey]?.let { return it }
            if (drawable == null) return fallbackAccent

            val size = 24
            val bmp = try {
                val fresh = drawable.constantState?.newDrawable()?.mutate() ?: drawable
                fresh.clearColorFilter()
                Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { b ->
                    val c = Canvas(b)
                    val oldBounds = fresh.copyBounds()
                    fresh.setBounds(0, 0, size, size)
                    fresh.draw(c)
                    fresh.bounds = oldBounds
                }
            } catch (_: Exception) {
                return fallbackAccent
            }

            val buckets = HashMap<Int, Float>()
            val bucketSums = HashMap<Int, LongArray>()
            val hsv = FloatArray(3)
            var fallbackR = 0L
            var fallbackG = 0L
            var fallbackB = 0L
            var fallbackCount = 0L

            for (y in 2 until size - 2) {
                for (x in 2 until size - 2) {
                    val px = bmp.getPixel(x, y)
                    val a = Color.alpha(px)
                    if (a < 140) continue
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val b = Color.blue(px)
                    fallbackR += r.toLong()
                    fallbackG += g.toLong()
                    fallbackB += b.toLong()
                    fallbackCount += 1L

                    Color.RGBToHSV(r, g, b, hsv)
                    val sat = hsv[1]
                    val value = hsv[2]
                    if (value < 0.14f || (value > 0.92f && sat < 0.14f)) continue

                    val key = ((r / 28) shl 10) or ((g / 28) shl 5) or (b / 28)
                    val weight = 0.4f + sat * 2.4f
                    buckets[key] = (buckets[key] ?: 0f) + weight
                    val sums = bucketSums.getOrPut(key) { LongArray(4) }
                    sums[0] += r.toLong()
                    sums[1] += g.toLong()
                    sums[2] += b.toLong()
                    sums[3] += 1L
                }
            }
            bmp.recycle()

            val bestKey = buckets.maxByOrNull { it.value }?.key
            val result = if (bestKey != null) {
                val s = bucketSums[bestKey]!!
                val cnt = s[3].coerceAtLeast(1L)
                Color.rgb((s[0] / cnt).toInt(), (s[1] / cnt).toInt(), (s[2] / cnt).toInt())
            } else if (fallbackCount > 0L) {
                Color.rgb(
                    (fallbackR / fallbackCount).toInt(),
                    (fallbackG / fallbackCount).toInt(),
                    (fallbackB / fallbackCount).toInt()
                )
            } else {
                fallbackAccent
            }

            dominantColorCache[cacheKey] = result
            return result
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        clipChildren = false
        clipToPadding = false
    }

    private val motion = java.util.WeakHashMap<View, FloatArray>()

    /** Bulles qui roulent avec l'inclinaison, rebondissent et se repoussent. */
    fun setTiltOffset(normX: Float, normY: Float) {
        if (activeTouchedNode != null) return
        val d = resources.displayMetrics.density
        val speed = PrefsManager.BUBBLE_SPEEDS[PrefsManager.getBubbleSpeed(context)].second
        for (node in bubbleNodes) {
            // vitesse x, vitesse y, poids et freinage propres à chaque bulle
            val m = motion.getOrPut(node.view) {
                floatArrayOf(0f, 0f, 0.4f + Math.random().toFloat() * 1.2f, 0.82f + Math.random().toFloat() * 0.08f)
            }
            // gravité : presque à plat, rien ne bouge
            val gx = if (kotlin.math.abs(normX) < 0.08f) 0f else normX
            val gy = if (kotlin.math.abs(normY) < 0.08f) 0f else normY
            m[0] = (m[0] + gx * (0.3f + m[2] * 0.3f) * d) * 0.9f
            m[1] = (m[1] + gy * (0.3f + m[2] * 0.3f) * d) * 0.9f
        }
        solve(null, speed)
    }

    /**
     * Déplace les bulles puis écarte celles qui se chevauchent, sans les faire sortir de la zone.
     * [held] est la bulle tenue au doigt : elle ne bouge pas, les autres lui cèdent la place.
     */
    private fun solve(held: View?, speed: Float) {
        val box = parent as? View ?: return
        val boxAt = IntArray(2)
        box.getLocationOnScreen(boxAt)
        val d = resources.displayMetrics.density
        val views = bubbleNodes.map { it.view }
        val n = views.size
        val at = IntArray(2)
        // centres au repos (sans translation), puis centres visés
        val restX = FloatArray(n)
        val restY = FloatArray(n)
        val x = FloatArray(n)
        val y = FloatArray(n)
        val r = FloatArray(n) { views[it].width / 2f }
        for (i in 0 until n) {
            val v = views[i]
            v.getLocationOnScreen(at)
            val cx = at[0] + v.width * v.scaleX / 2f
            val cy = at[1] + v.height * v.scaleY / 2f
            restX[i] = cx - v.translationX
            restY[i] = cy - v.translationY
            val m = if (v === held) null else motion[v]
            x[i] = cx + (m?.get(0) ?: 0f) * speed
            y[i] = cy + (m?.get(1) ?: 0f) * speed
        }
        repeat(12) {
            for (i in 0 until n) for (j in i + 1 until n) {
                var dx = x[j] - x[i]
                val dy = y[j] - y[i]
                if (dx == 0f && dy == 0f) dx = 1f
                val dist = kotlin.math.hypot(dx, dy)
                val overlap = r[i] + r[j] + d - dist
                if (overlap <= 0f) continue
                val ux = dx / dist
                val uy = dy / dist
                val shareI = if (views[i] === held) 0f else if (views[j] === held) 1f else 0.5f
                x[i] -= ux * overlap * shareI
                y[i] -= uy * overlap * shareI
                x[j] += ux * overlap * (1f - shareI)
                y[j] += uy * overlap * (1f - shareI)
                // au contact, on annule la vitesse qui les pousse l'une vers l'autre
                for ((k, sign) in listOf(i to 1f, j to -1f)) {
                    val m = motion[views[k]] ?: continue
                    val towards = (m[0] * ux + m[1] * uy) * sign
                    if (towards > 0f) {
                        m[0] -= towards * ux * sign
                        m[1] -= towards * uy * sign
                    }
                }
            }
            for (i in 0 until n) {
                if (views[i] === held) continue
                val minX = boxAt[0] + r[i]
                val minY = boxAt[1] + r[i]
                val maxX = maxOf(minX, boxAt[0] + box.width - r[i])
                val maxY = maxOf(minY, boxAt[1] + box.height - r[i])
                val m = motion[views[i]]
                if ((x[i] < minX || x[i] > maxX) && m != null) m[0] = 0f
                if ((y[i] < minY || y[i] > maxY) && m != null) m[1] = 0f
                x[i] = x[i].coerceIn(minX, maxX)
                y[i] = y[i].coerceIn(minY, maxY)
            }
        }
        for (i in 0 until n) {
            val v = views[i]
            if (v === held) continue
            val tx = x[i] - restX[i]
            val ty = y[i] - restY[i]
            // zone morte : les micro-mouvements sont ignorés, ce sont eux qui font trembler
            if (kotlin.math.hypot(tx - v.translationX, ty - v.translationY) > 0.2f * d) {
                v.translationX = tx
                v.translationY = ty
            }
        }
    }

    private var lastRenderArgs: (() -> Unit)? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && (w != oldw || h != oldh)) {
            post { lastRenderArgs?.invoke() }
        }
    }

    fun render(
        apps: List<AppItem>,
        palette: Palette,
        showIcons: Boolean,
        colorMode: Int,
        customBubbleColor: Int,
        onClick: (AppItem) -> Unit,
        onLongClick: (AppItem) -> Unit
    ) {
        lastRenderArgs = {
            render(apps, palette, showIcons, colorMode, customBubbleColor, onClick, onLongClick)
        }
        removeAllViews()
        bubbleNodes.clear()
        activeTouchedNode = null
        if (apps.isEmpty()) return

        val displayApps = apps.take(10)
        val rows = when {
            displayApps.size <= 4 -> listOf(displayApps)
            displayApps.size <= 7 -> listOf(displayApps.take(3), displayApps.drop(3))
            else -> listOf(
                displayApps.take(3),
                displayApps.drop(3).take(4),
                displayApps.drop(7).take(3)
            )
        }

        val density = resources.displayMetrics.density
        val isMiddleLarge = rows.size >= 2

        rows.forEachIndexed { rowIdx, rowApps ->
            val rowLayout = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                clipChildren = false
                clipToPadding = false
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (rowIdx > 0) topMargin = (-3 * density).toInt()
                }
            }

            rowApps.forEachIndexed { colIdx, app ->
                val isCenter = (rows.size == 3 && rowIdx == 1 && (colIdx == 1 || colIdx == 2)) ||
                    (rows.size == 2 && rowIdx == 0 && colIdx == 1)
                val sizeDp = when {
                    isCenter && isMiddleLarge -> 66
                    rowApps.size >= 4 -> 58
                    else -> 62
                }
                val depthFactor = if (isCenter) 1.15f else 0.72f
                val bubbleView = createBubble(
                    app = app,
                    sizePx = (sizeDp * density * PrefsManager.BUBBLE_SIZES[PrefsManager.getBubbleSize(context)].second).toInt(),
                    depthFactor = depthFactor,
                    palette = palette,
                    showIcons = showIcons,
                    colorMode = colorMode,
                    customBubbleColor = customBubbleColor,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                rowLayout.addView(bubbleView)
            }
            addView(rowLayout)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBubble(
        app: AppItem,
        sizePx: Int,
        depthFactor: Float,
        palette: Palette,
        showIcons: Boolean,
        colorMode: Int,
        customBubbleColor: Int,
        onClick: (AppItem) -> Unit,
        onLongClick: (AppItem) -> Unit
    ): FrameLayout {
        val density = resources.displayMetrics.density
        val marginPx = (4 * density).toInt()
        val dominant = extractDominantColor(app.icon, app.uniqueKey(), palette.accent)

        val fillColor: Int
        val strokeColor: Int
        val useGrayscale: Boolean
        val tintIconColor: Int?

        when {
            palette.isEInkMax -> {
                fillColor = palette.surface
                strokeColor = palette.border
                useGrayscale = true
                tintIconColor = null
            }
            colorMode == PrefsManager.BUBBLE_COLOR_CUSTOM && customBubbleColor != 0 -> {
                fillColor = if (showIcons) ColorUtils.setAlphaComponent(customBubbleColor, 48) else customBubbleColor
                strokeColor = customBubbleColor
                useGrayscale = true
                tintIconColor = if (ColorUtils.calculateLuminance(customBubbleColor) > 0.20) customBubbleColor else null
            }
            colorMode == PrefsManager.BUBBLE_COLOR_ACCENT -> {
                fillColor = if (showIcons) ColorUtils.setAlphaComponent(palette.accent, 34) else palette.accent
                strokeColor = ColorUtils.setAlphaComponent(palette.accent, 195)
                useGrayscale = true
                tintIconColor = palette.accent
            }
            colorMode == PrefsManager.BUBBLE_COLOR_MONO -> {
                fillColor = palette.surface
                strokeColor = palette.border
                useGrayscale = true
                tintIconColor = null
            }
            else -> {
                if (showIcons) {
                    fillColor = ColorUtils.setAlphaComponent(dominant, 38)
                    strokeColor = ColorUtils.setAlphaComponent(dominant, 155)
                    useGrayscale = false
                    tintIconColor = null
                } else {
                    fillColor = dominant
                    strokeColor = ColorUtils.blendARGB(dominant, if (palette.isDark) Color.WHITE else Color.BLACK, 0.22f)
                    useGrayscale = false
                    tintIconColor = null
                }
            }
        }

        val textColor = bestContrastTextColor(fillColor, palette.bg)

        val container = FrameLayout(context).apply {
            layoutParams = LayoutParams(sizePx, sizePx).apply {
                setMargins(marginPx, marginPx, marginPx, marginPx)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(fillColor)
                val sw = if (palette.isEInkMax) palette.strokeWidthPx else (1.3f * density).toInt().coerceAtLeast(1)
                setStroke(sw, strokeColor)
            }
        }

        if (showIcons && app.icon != null) {
            val iconSize = (sizePx * 0.56f).toInt()
            val iv = ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(cloneDrawableSafely(app.icon, context))
                when {
                    tintIconColor != null -> colorFilter = buildLuminanceTintFilter(tintIconColor)
                    useGrayscale -> colorFilter = grayscaleFilter
                    else -> clearColorFilter()
                }
            }
            container.addView(iv)
        } else {
            val initials = extractInitials(app.label)
            val tv = TextView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
                gravity = Gravity.CENTER
                text = initials
                maxLines = 1
                letterSpacing = 0.04f
                typeface = palette.typefaceBold
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * palette.fontScale.coerceAtMost(1.10f))
            }
            container.addView(tv)
        }

        val node = BubbleNode(container, depthFactor)
        bubbleNodes.add(node)

        var downRawX = 0f
        var downRawY = 0f
        var longPressed = false
        val longPressRunnable = Runnable {
            longPressed = true
            resetAllBubbles(animate = true)
            onLongClick(app)
        }

        container.setOnTouchListener { v, event ->
            val maxDrag = 14f * density
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    downRawX = event.rawX
                    downRawY = event.rawY
                    longPressed = false
                    activeTouchedNode = node
                    v.animate().cancel()
                    v.elevation = 8f * density
                    v.animate()
                        .scaleX(1.14f)
                        .scaleY(1.14f)
                        .setDuration(130)
                        .start()
                    v.tag = floatArrayOf(v.translationX, v.translationY, 0f)
                    handler.postDelayed(longPressRunnable, 620L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (hypot(dx.toDouble(), dy.toDouble()) > 10f * density) {
                        handler.removeCallbacks(longPressRunnable)
                    }
                    val start = v.tag as FloatArray
                    if (hypot(dx.toDouble(), dy.toDouble()) > 10f * density) start[2] = 1f
                    if (!longPressed && start[2] == 1f) {
                        v.translationX = start[0] + dx
                        v.translationY = start[1] + dy
                        solve(v, 0f)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    parent?.requestDisallowInterceptTouchEvent(false)
                    resetAllBubbles(animate = true)
                    if (!longPressed) {
                        onClick(app)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    parent?.requestDisallowInterceptTouchEvent(false)
                    resetAllBubbles(animate = true)
                    true
                }
                else -> false
            }
        }

        return container
    }

    private fun isFingerInsideBubble(v: View, rawX: Float, rawY: Float, slopPx: Float): Boolean {
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        val cx = loc[0] + v.width / 2f
        val cy = loc[1] + v.height / 2f
        val radius = (v.width / 2f) + slopPx
        return hypot((rawX - cx).toDouble(), (rawY - cy).toDouble()) <= radius
    }

    private fun nudgeNeighborsAway(pressed: View, pushPx: Float) {
        val pLoc = IntArray(2)
        pressed.getLocationOnScreen(pLoc)
        val px = pLoc[0] + pressed.width / 2f
        val py = pLoc[1] + pressed.height / 2f

        val nLoc = IntArray(2)
        for (other in bubbleNodes) {
            if (other.view == pressed) continue
            other.view.getLocationOnScreen(nLoc)
            val ox = nLoc[0] + other.view.width / 2f
            val oy = nLoc[1] + other.view.height / 2f
            val dx = ox - px
            val dy = oy - py
            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
            val falloff = (1f - (dist / (pressed.width * 2.6f))).coerceIn(0f, 1f)
            if (falloff > 0.05f) {
                other.view.animate()
                    .translationX((dx / dist) * pushPx * falloff)
                    .translationY((dy / dist) * pushPx * falloff)
                    .scaleX(0.95f)
                    .scaleY(0.95f)
                    .setDuration(140)
                    .start()
            }
        }
    }

    private fun resetAllBubbles(animate: Boolean) {
        activeTouchedNode = null
        val interp = OvershootInterpolator(1.3f)
        for (node in bubbleNodes) {
            node.view.elevation = 0f
            if (animate) {
                node.view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationX(tiltX * node.depthFactor)
                    .translationY(tiltY * node.depthFactor)
                    .setDuration(190)
                    .setInterpolator(interp)
                    .start()
            } else {
                node.view.scaleX = 1f
                node.view.scaleY = 1f
                node.view.translationX = 0f
                node.view.translationY = 0f
            }
        }
    }
}
