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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interactive floating app bubbles inspired by Nokia Bubbles:
 * - Continuous 60fps local-coordinate physics loop (postOnAnimation)
 * - Immediate accelerometer gravity response with portrait/landscape remapping
 * - Gentle ambient buoyancy drift even when the device rests flat
 * - Elastic wall bounces and mass-weighted bubble-bubble collisions
 * - Finger drag that physically parts neighbors and launches on release
 */
class BubblesView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val grayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    private val bubbleNodes = mutableListOf<BubbleNode>()
    private val handler = Handler(Looper.getMainLooper())

    private var tiltX = 0f
    private var tiltY = 0f
    private var heldNode: BubbleNode? = null
    private var holeMode = false
    private var holeView: HoleView? = null
    private var holePalette: Palette? = null

    private var positionsInitialized = false
    private var lastW = 0
    private var lastH = 0
    private var loopRunning = false
    private var lastFrameNanos = 0L
    private var simTime = 0f

    private data class BubbleNode(
        val view: FrameLayout,
        val sizePx: Int,
        val radius: Float,
        val mass: Float,
        var x: Float = 0f,
        var y: Float = 0f,
        var vx: Float = 0f,
        var vy: Float = 0f,
        val phase: Float = Random.nextFloat() * (2f * PI.toFloat()),
        val driftFreq: Float = 0.65f + Random.nextFloat() * 0.55f,
        val weightFactor: Float = 0.85f + Random.nextFloat() * 0.35f
    )

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!shouldAnimate()) {
                loopRunning = false
                lastFrameNanos = 0L
                return
            }
            val now = System.nanoTime()
            val dt = if (lastFrameNanos == 0L) {
                0.016f
            } else {
                ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.008f, 0.035f)
            }
            lastFrameNanos = now
            stepPhysics(dt)
            postOnAnimation(this)
        }
    }

    /** Le trou du jeu : y déposer une bulle lance l'application. */
    private inner class HoleView(context: Context) : View(context) {
        var highlighted = false
            set(value) { field = value; invalidate() }
        var accentColor = Color.RED
        var ringColor = Color.GRAY
        var labelColor = Color.GRAY
        var fillColor = Color.DKGRAY
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = width / 2f
            val r = width / 2f - 6f * d
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            // intérieur rempli d'une couleur du thème
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = if (highlighted) accentColor else fillColor
            canvas.drawCircle(cx, cy, r, paint)
            // cercle fermé, trait plein
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = (if (highlighted) 4f else 3f) * d
            paint.color = if (highlighted) accentColor else ringColor
            canvas.drawCircle(cx, cy, r, paint)
            // libellé
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = if (highlighted) accentColor else labelColor
            paint.textAlign = android.graphics.Paint.Align.CENTER
            paint.textSize = 13f * d
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            canvas.drawText("Lancer", cx, cy + r + 20f * d, paint)
        }
    }

    private fun holeCenter(): Pair<Float, Float> {
        val d = resources.displayMetrics.density
        val holeR = 58f * d
        return (width / 2f) to (holeR + 16f * d)
    }

    private fun layoutHole() {
        val hv = holeView ?: return
        if (width == 0 || height == 0) return
        val d = resources.displayMetrics.density
        val size = (58f * d * 2).toInt()
        val (cx, cy) = holeCenter()
        hv.layoutParams = LayoutParams(size, size + (26f * d).toInt(), Gravity.TOP or Gravity.START)
        hv.translationX = cx - size / 2f
        hv.translationY = cy - size / 2f
    }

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
        clipChildren = false
        clipToPadding = false
    }

    private fun shouldAnimate(): Boolean =
        isAttachedToWindow &&
            visibility == View.VISIBLE &&
            width > 0 &&
            height > 0 &&
            bubbleNodes.isNotEmpty()

    private fun startLoop() {
        if (!loopRunning && shouldAnimate()) {
            loopRunning = true
            lastFrameNanos = 0L
            postOnAnimation(frameRunnable)
        }
    }

    private fun stopLoop() {
        loopRunning = false
        lastFrameNanos = 0L
        removeCallbacks(frameRunnable)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startLoop()
    }

    override fun onDetachedFromWindow() {
        stopLoop()
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == View.VISIBLE && isShown) {
            if (!positionsInitialized && width > 0 && height > 0) {
                layoutInitialPositions(width, height)
            }
            startLoop()
        } else {
            stopLoop()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        if (hMode == MeasureSpec.EXACTLY) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        val d = resources.displayMetrics.density
        val sizeScale = PrefsManager.BUBBLE_SIZES[PrefsManager.getBubbleSize(context)].second
        val desiredH = (240f * d * sizeScale.coerceIn(0.8f, 1.35f)).toInt()
        val finalH = if (hMode == MeasureSpec.AT_MOST) {
            min(desiredH, MeasureSpec.getSize(heightMeasureSpec))
        } else {
            desiredH
        }
        super.onMeasure(
            widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(finalH, MeasureSpec.EXACTLY)
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        if (bubbleNodes.isNotEmpty()) {
            if (!positionsInitialized || lastW <= 0 || lastH <= 0) {
                layoutInitialPositions(w, h)
            } else if (w != lastW || h != lastH) {
                remapPositionsOnResize(lastW, lastH, w, h)
            }
        }
        lastW = w
        lastH = h
        startLoop()
    }

    fun setTiltOffset(normX: Float, normY: Float) {
        tiltX = normX.coerceIn(-1f, 1f)
        tiltY = normY.coerceIn(-1f, 1f)
        startLoop()
    }

    fun render(
        apps: List<AppItem>,
        palette: Palette,
        showIcons: Boolean,
        colorMode: Int,
        customBubbleColor: Int,
        onClick: (AppItem) -> Unit,
        onLongClick: (AppItem) -> Unit,
        holeMode: Boolean = false,
        previews: Map<String, Bitmap> = emptyMap()
    ) {
        stopLoop()
        removeAllViews()
        bubbleNodes.clear()
        heldNode = null
        positionsInitialized = false
        this.holeMode = holeMode
        holePalette = palette
        if (apps.isEmpty()) return

        if (holeMode) {
            val hv = HoleView(context).apply {
                accentColor = palette.accent
                ringColor = palette.accent
                labelColor = palette.textSecondary
                fillColor = ColorUtils.setAlphaComponent(palette.accent, 70)
                alpha = 1f
            }
            holeView = hv
            addView(hv)
            post { layoutHole() }
        } else {
            holeView = null
        }

        val displayApps = apps.take(if (holeMode) 10 else 14)
        val density = resources.displayMetrics.density
        val sizeScale = PrefsManager.BUBBLE_SIZES[PrefsManager.getBubbleSize(context)].second *
            (if (holeMode) 1.45f else 1f)

        displayApps.forEachIndexed { idx, app ->
            val baseDp = when {
                idx == 0 -> 72f
                idx < 4 -> 66f
                idx < 9 -> 60f
                else -> 56f
            }
            val sizePx = (baseDp * density * sizeScale).toInt().coerceIn((38 * density).toInt(), (150 * density).toInt())
            val node = createBubbleNode(
                app = app,
                sizePx = sizePx,
                palette = palette,
                showIcons = showIcons,
                colorMode = colorMode,
                customBubbleColor = customBubbleColor,
                onClick = onClick,
                onLongClick = onLongClick,
                preview = previews[app.uniqueKey()] ?: previews[app.packageName]
            )
            bubbleNodes.add(node)
            addView(
                node.view,
                LayoutParams(sizePx, sizePx, Gravity.TOP or Gravity.START)
            )
        }

        if (width > 0 && height > 0) {
            lastW = width
            lastH = height
            layoutInitialPositions(width, height)
            startLoop()
        } else {
            post {
                if (width > 0 && height > 0 && !positionsInitialized && bubbleNodes.isNotEmpty()) {
                    lastW = width
                    lastH = height
                    layoutInitialPositions(width, height)
                    startLoop()
                }
            }
        }
    }

    private fun layoutInitialPositions(w: Int, h: Int) {
        val n = bubbleNodes.size
        if (n == 0 || w <= 0 || h <= 0) return
        val d = resources.displayMetrics.density
        val pad = 4f * d
        val isLandscape = w > h

        val cols = when {
            n <= 3 -> n
            isLandscape -> min(n, max(4, (n + 1) / 2))
            n <= 6 -> 3
            n <= 10 -> 3
            else -> 4
        }
        val rows = (n + cols - 1) / cols
        val avgSize = bubbleNodes.map { it.sizePx }.average().toFloat()
        val gap = 10f * d
        val stepX = min(avgSize + gap, (w - pad * 2f) / max(1, cols))
        val topOffset = if (holeMode) 170f * d else 0f
        val usableH = h - topOffset
        val stepY = min(avgSize + gap, (usableH - pad * 2f) / max(1, rows))
        val startY = topOffset + (usableH - (rows - 1) * stepY) / 2f

        for (i in 0 until n) {
            val row = i / cols
            val col = i % cols
            val itemsInRow = if (row == rows - 1) n - row * cols else cols
            val rowStartX = (w - (itemsInRow - 1) * stepX) / 2f
            val stagger = if (row % 2 == 1 && itemsInRow < cols) 0f else if (row % 2 == 1) stepX * 0.16f else 0f
            val node = bubbleNodes[i]
            val jitterX = (Random.nextFloat() - 0.5f) * 6f * d
            val jitterY = (Random.nextFloat() - 0.5f) * 6f * d
            node.x = (rowStartX + col * stepX + stagger + jitterX)
                .coerceIn(pad + node.radius, max(pad + node.radius, w - pad - node.radius))
            node.y = (startY + row * stepY + jitterY)
                .coerceIn(pad + node.radius, max(pad + node.radius, h - pad - node.radius))
            node.vx = (Random.nextFloat() - 0.5f) * 36f * d
            node.vy = (Random.nextFloat() - 0.5f) * 36f * d
        }

        resolveCollisionsAndWalls(w, h, pad, d, iterations = 4)
        applyNodeTranslations()
        positionsInitialized = true
    }

    private fun remapPositionsOnResize(oldW: Int, oldH: Int, newW: Int, newH: Int) {
        val d = resources.displayMetrics.density
        val pad = 4f * d
        val wasLandscape = oldW > oldH
        val isLandscape = newW > newH
        if (wasLandscape != isLandscape) {
            for (node in bubbleNodes) {
                val nx = (node.x / oldW.toFloat()).coerceIn(0.08f, 0.92f)
                val ny = (node.y / oldH.toFloat()).coerceIn(0.08f, 0.92f)
                node.x = (nx * newW).coerceIn(pad + node.radius, max(pad + node.radius, newW - pad - node.radius))
                node.y = (ny * newH).coerceIn(pad + node.radius, max(pad + node.radius, newH - pad - node.radius))
                node.vx += (Random.nextFloat() - 0.5f) * 45f * d
                node.vy += (Random.nextFloat() - 0.5f) * 45f * d
            }
        } else {
            for (node in bubbleNodes) {
                node.x = node.x.coerceIn(pad + node.radius, max(pad + node.radius, newW - pad - node.radius))
                node.y = node.y.coerceIn(pad + node.radius, max(pad + node.radius, newH - pad - node.radius))
            }
        }
        resolveCollisionsAndWalls(newW, newH, pad, d, iterations = 4)
        applyNodeTranslations()
    }

    private fun stepPhysics(dt: Float) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0 || bubbleNodes.isEmpty()) return
        if (!positionsInitialized) {
            layoutInitialPositions(w, h)
            return
        }

        simTime += dt
        val d = resources.displayMetrics.density
        val pad = 4f * d
        val speedPref = PrefsManager.BUBBLE_SPEEDS[PrefsManager.getBubbleSpeed(context)].second
        val speedFactor = 0.55f + speedPref * 1.15f

        val gx = if (abs(tiltX) < 0.03f) 0f else tiltX
        val gy = if (abs(tiltY) < 0.03f) 0f else tiltY
        val tiltMag = hypot(gx, gy)
        val damping = exp(-2.0f * dt)
        val maxSpeed = 950f * d
        val centerX = w / 2f
        val centerY = h / 2f

        for (node in bubbleNodes) {
            if (node === heldNode) continue

            // Accelerometer gravity force scaled by screen density & user speed preset
            var ax = gx * 820f * d * speedFactor * node.weightFactor
            var ay = gy * 820f * d * speedFactor * node.weightFactor

            // Gentle ambient buoyancy drift so bubbles breathe organically even when flat
            val driftAmp = if (tiltMag < 0.08f) 65f * d else 24f * d
            ax += cos(simTime * node.driftFreq + node.phase) * driftAmp
            ay += sin(simTime * node.driftFreq * 0.87f + node.phase * 1.3f) * driftAmp

            // Soft centering pull only when phone rests nearly flat
            if (tiltMag < 0.14f) {
                val flatFactor = (1f - tiltMag / 0.14f)
                ax += (centerX - node.x) * 0.55f * flatFactor
                ay += (centerY - node.y) * 0.55f * flatFactor
            }

            node.vx = (node.vx + ax * dt) * damping
            node.vy = (node.vy + ay * dt) * damping

            val spd = hypot(node.vx, node.vy)
            if (spd > maxSpeed) {
                val scale = maxSpeed / spd
                node.vx *= scale
                node.vy *= scale
            }

            node.x += node.vx * dt
            node.y += node.vy * dt
        }

        resolveCollisionsAndWalls(w, h, pad, d, iterations = 3)
        applyNodeTranslations()
    }

    private fun resolveCollisionsAndWalls(w: Int, h: Int, pad: Float, d: Float, iterations: Int) {
        val n = bubbleNodes.size
        val minGap = 2.5f * d
        val wallRestitution = 0.58f
        val pairRestitution = 0.62f

        repeat(iterations) {
            // Elastic mass-weighted bubble-bubble collisions
            for (i in 0 until n) {
                val a = bubbleNodes[i]
                for (j in i + 1 until n) {
                    val b = bubbleNodes[j]
                    var dx = b.x - a.x
                    var dy = b.y - a.y
                    var dist = hypot(dx, dy)
                    val targetDist = a.radius + b.radius + minGap
                    if (dist >= targetDist) continue
                    if (dist < 0.001f) {
                        dx = 1f
                        dy = 0f
                        dist = 1f
                    }
                    val nx = dx / dist
                    val ny = dy / dist
                    val overlap = targetDist - dist

                    val invMa = if (a === heldNode) 0f else 1f / a.mass
                    val invMb = if (b === heldNode) 0f else 1f / b.mass
                    val invSum = invMa + invMb
                    if (invSum <= 0f) continue

                    val moveA = overlap * (invMa / invSum)
                    val moveB = overlap * (invMb / invSum)
                    a.x -= nx * moveA
                    a.y -= ny * moveA
                    b.x += nx * moveB
                    b.y += ny * moveB

                    val rvx = b.vx - a.vx
                    val rvy = b.vy - a.vy
                    val relNormal = rvx * nx + rvy * ny
                    if (relNormal < 0f) {
                        val impulse = -(1f + pairRestitution) * relNormal / invSum
                        if (a !== heldNode) {
                            a.vx -= impulse * invMa * nx
                            a.vy -= impulse * invMa * ny
                        }
                        if (b !== heldNode) {
                            b.vx += impulse * invMb * nx
                            b.vy += impulse * invMb * ny
                        }
                    }
                }
            }

            // Elastic bounces off all 4 walls
            for (node in bubbleNodes) {
                val minX = pad + node.radius
                val maxX = max(minX, w - pad - node.radius)
                val minY = pad + node.radius
                val maxY = max(minY, h - pad - node.radius)

                if (node.x < minX) {
                    node.x = minX
                    if (node.vx < 0f) node.vx = -node.vx * wallRestitution
                } else if (node.x > maxX) {
                    node.x = maxX
                    if (node.vx > 0f) node.vx = -node.vx * wallRestitution
                }

                if (node.y < minY) {
                    node.y = minY
                    if (node.vy < 0f) node.vy = -node.vy * wallRestitution
                } else if (node.y > maxY) {
                    node.y = maxY
                    if (node.vy > 0f) node.vy = -node.vy * wallRestitution
                }
            }
        }
    }

    private fun applyNodeTranslations() {
        for (node in bubbleNodes) {
            node.view.translationX = node.x - node.radius
            node.view.translationY = node.y - node.radius
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBubbleNode(
        app: AppItem,
        sizePx: Int,
        palette: Palette,
        showIcons: Boolean,
        colorMode: Int,
        customBubbleColor: Int,
        onClick: (AppItem) -> Unit,
        onLongClick: (AppItem) -> Unit,
        preview: Bitmap? = null
    ): BubbleNode {
        val density = resources.displayMetrics.density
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
                    fillColor = ColorUtils.setAlphaComponent(dominant, 44)
                    strokeColor = ColorUtils.setAlphaComponent(dominant, 175)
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
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(fillColor)
                val sw = if (palette.isEInkMax) palette.strokeWidthPx.coerceAtLeast(1) else (1.5f * density).toInt().coerceAtLeast(1)
                setStroke(sw, strokeColor)
            }
        }

        if (preview != null && !preview.isRecycled) {
            container.clipToOutline = true
            container.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            container.addView(ImageView(context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(preview)
                if (palette.isEInkMax) colorFilter = grayscaleFilter
            })
            // voile léger pour détacher le logo
            container.addView(View(context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.TRANSPARENT, ColorUtils.setAlphaComponent(Color.BLACK, 110))
                )
            })
            if (app.icon != null) {
                val badge = (sizePx * 0.40f).toInt()
                container.addView(FrameLayout(context).apply {
                    layoutParams = LayoutParams(badge, badge, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                        bottomMargin = (sizePx * 0.07f).toInt()
                    }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(palette.surface)
                        setStroke((1.5f * density).toInt().coerceAtLeast(1), strokeColor)
                    }
                    addView(ImageView(context).apply {
                        val inner = (badge * 0.72f).toInt()
                        layoutParams = LayoutParams(inner, inner, Gravity.CENTER)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setImageDrawable(cloneDrawableSafely(app.icon, context))
                        if (palette.isEInkMax) colorFilter = grayscaleFilter
                    })
                })
            }
        } else if (showIcons && app.icon != null) {
            val iconSize = (sizePx * 0.56f).toInt()
            val iv = ImageView(context).apply {
                layoutParams = LayoutParams(iconSize, iconSize, Gravity.CENTER)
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
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER)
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

        val radius = sizePx / 2f
        val node = BubbleNode(
            view = container,
            sizePx = sizePx,
            radius = radius,
            mass = (radius * radius).coerceAtLeast(1f)
        )

        var downRawX = 0f
        var downRawY = 0f
        var startNodeX = 0f
        var startNodeY = 0f
        var prevMoveTime = 0L
        var longPressed = false
        val longPressRunnable = Runnable {
            longPressed = true
            heldNode = null
            container.elevation = 0f
            container.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            onLongClick(app)
        }

        container.setOnTouchListener { v, event ->
            val pad = 4f * density
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startNodeX = node.x
                    startNodeY = node.y
                    prevMoveTime = System.nanoTime()
                    longPressed = false
                    heldNode = node
                    node.vx = 0f
                    node.vy = 0f
                    v.bringToFront()
                    v.animate().cancel()
                    v.elevation = 10f * density
                    v.animate().scaleX(1.16f).scaleY(1.16f).setDuration(120).start()
                    handler.postDelayed(longPressRunnable, 620L)
                    startLoop()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (hypot(dx.toDouble(), dy.toDouble()) > 10f * density) {
                        handler.removeCallbacks(longPressRunnable)
                    }
                    if (!longPressed && heldNode === node) {
                        val now = System.nanoTime()
                        val mdt = ((now - prevMoveTime) / 1_000_000_000f).coerceIn(0.008f, 0.08f)
                        prevMoveTime = now
                        val prevX = node.x
                        val prevY = node.y
                        val maxX = max(pad + node.radius, width - pad - node.radius)
                        val maxY = max(pad + node.radius, height - pad - node.radius)
                        node.x = (startNodeX + dx).coerceIn(pad + node.radius, maxX)
                        node.y = (startNodeY + dy).coerceIn(pad + node.radius, maxY)
                        node.vx = ((node.x - prevX) / mdt).coerceIn(-900f * density, 900f * density)
                        node.vy = ((node.y - prevY) / mdt).coerceIn(-900f * density, 900f * density)
                        resolveCollisionsAndWalls(width, height, pad, density, iterations = 2)
                        applyNodeTranslations()
                        if (holeMode) {
                            layoutHole()
                            val (hx, hy) = holeCenter()
                            val dist = hypot((node.x - hx).toDouble(), (node.y - hy).toDouble()).toFloat()
                            holeView?.highlighted = dist < 58f * density
                            val target = if (holeView?.highlighted == true) 1.12f else 1f
                            holeView?.animate()?.scaleX(target)?.scaleY(target)?.setDuration(120)?.start()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    parent?.requestDisallowInterceptTouchEvent(false)
                    heldNode = null
                    v.elevation = 0f
                    if (!longPressed && holeMode) {
                        val (hx, hy) = holeCenter()
                        val dist = hypot((node.x - hx).toDouble(), (node.y - hy).toDouble()).toFloat()
                        holeView?.highlighted = false
                        holeView?.animate()?.scaleX(1f)?.scaleY(1f)?.setDuration(140)?.start()
                        if (dist < 58f * density) {
                            // Dans le trou : la bulle y tombe et l'application se lance.
                            node.vx = 0f
                            node.vy = 0f
                            v.animate()
                                .translationX(hx - node.radius)
                                .translationY(hy - node.radius)
                                .scaleX(0.25f).scaleY(0.25f).alpha(0.4f)
                                .setDuration(220)
                                .withEndAction { onClick(app) }
                                .start()
                        } else {
                            // À côté du trou : pas de lancement, la bulle repart en physique.
                            v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                        }
                    } else {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                        if (!longPressed) {
                            onClick(app)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    parent?.requestDisallowInterceptTouchEvent(false)
                    heldNode = null
                    v.elevation = 0f
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                    true
                }
                else -> false
            }
        }

        return node
    }
}
