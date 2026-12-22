package com.volla.einklauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import kotlin.math.abs

data class AdaptiveColors(
    val bg: Int,
    val surface: Int,
    val border: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val accent: Int,
    val secondAccent: Int,
    val isDark: Boolean
)

/**
 * Material-You style smart palette extractor for any user wallpaper.
 * Quantizes pixels into color clusters, picks harmonious vibrant primary & secondary accents,
 * tints background/surface/border subtly to match the image, and enforces strong WCAG contrast.
 */
object WallpaperPaletteExtractor {

    private data class ColorCluster(
        val color: Int,
        val count: Long,
        val hue: Float,
        val sat: Float,
        val value: Float,
        val vibrantScore: Float
    )

    fun extract(bitmap: Bitmap): AdaptiveColors {
        val sampleSize = 48
        val small = try {
            Bitmap.createScaledBitmap(bitmap, sampleSize, sampleSize, true)
        } catch (_: Exception) {
            bitmap
        }

        val w = small.width
        val h = small.height
        val buckets = HashMap<Int, LongArray>() // [sumR, sumG, sumB, count]
        var totalLum = 0.0
        var totalPixels = 0L

        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = small.getPixel(x, y)
                if (Color.alpha(px) < 160) continue
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                totalLum += ColorUtils.calculateLuminance(px)
                totalPixels += 1L

                val key = ((r / 24) shl 10) or ((g / 24) shl 5) or (b / 24)
                val acc = buckets.getOrPut(key) { LongArray(4) }
                acc[0] += r.toLong()
                acc[1] += g.toLong()
                acc[2] += b.toLong()
                acc[3] += 1L
            }
        }
        if (small != bitmap) small.recycle()

        val avgLum = if (totalPixels > 0L) (totalLum / totalPixels.toDouble()) else 0.25
        val isDark = avgLum < 0.48
        val denom = totalPixels.coerceAtLeast(1L).toFloat()

        val hsv = FloatArray(3)
        val clusters = buckets.values.map { acc ->
            val cnt = acc[3].coerceAtLeast(1L)
            val col = Color.rgb((acc[0] / cnt).toInt(), (acc[1] / cnt).toInt(), (acc[2] / cnt).toInt())
            Color.colorToHSV(col, hsv)
            val frac = cnt.toFloat() / denom
            val satWeight = hsv[1] * hsv[1]
            val valComfort = 1f - abs(hsv[2] - 0.62f)
            val vScore = (satWeight * 3.2f + 0.15f) * (0.25f + frac * 4.0f) * valComfort.coerceAtLeast(0.15f)
            ColorCluster(col, cnt, hsv[0], hsv[1], hsv[2], vScore)
        }

        val dominant = clusters.maxByOrNull { it.count }
        val primaryCluster = clusters
            .filter { it.sat >= 0.18f && it.value >= 0.16f }
            .maxByOrNull { it.vibrantScore }
            ?: dominant

        val primaryHue = primaryCluster?.hue ?: 210f
        val dominantHue = dominant?.hue ?: primaryHue

        val secondaryCluster = clusters
            .filter { c ->
                c.sat >= 0.16f && c.value >= 0.16f && hueDistance(c.hue, primaryHue) >= 36f
            }
            .maxByOrNull { it.vibrantScore }

        val secondaryHue = secondaryCluster?.hue ?: ((primaryHue + 150f) % 360f)

        val bg: Int
        val surface: Int
        val border: Int
        val textPrimary: Int
        val textSecondary: Int
        val textMuted: Int

        if (isDark) {
            bg = Color.HSVToColor(floatArrayOf(dominantHue, 0.22f, 0.085f))
            surface = Color.HSVToColor(floatArrayOf(dominantHue, 0.24f, 0.155f))
            border = Color.HSVToColor(floatArrayOf(primaryHue, 0.32f, 0.30f))
            textPrimary = Color.HSVToColor(floatArrayOf(primaryHue, 0.05f, 0.96f))
            textSecondary = Color.HSVToColor(floatArrayOf(primaryHue, 0.16f, 0.80f))
            textMuted = Color.HSVToColor(floatArrayOf(dominantHue, 0.14f, 0.60f))
        } else {
            bg = Color.HSVToColor(floatArrayOf(dominantHue, 0.07f, 0.965f))
            surface = Color.HSVToColor(floatArrayOf(dominantHue, 0.11f, 0.915f))
            border = Color.HSVToColor(floatArrayOf(primaryHue, 0.22f, 0.78f))
            textPrimary = Color.HSVToColor(floatArrayOf(dominantHue, 0.25f, 0.11f))
            textSecondary = Color.HSVToColor(floatArrayOf(dominantHue, 0.22f, 0.30f))
            textMuted = Color.HSVToColor(floatArrayOf(dominantHue, 0.18f, 0.46f))
        }

        val rawAccent = primaryCluster?.color ?: Color.parseColor("#4EA1FF")
        val rawSecond = secondaryCluster?.color ?: Color.HSVToColor(floatArrayOf(secondaryHue, 0.68f, if (isDark) 0.92f else 0.50f))

        val accent = tuneAccentForContrast(rawAccent, bg, isDark, minContrast = 4.6)
        val secondAccent = tuneAccentForContrast(rawSecond, bg, isDark, minContrast = 4.0)

        return AdaptiveColors(
            bg = bg,
            surface = surface,
            border = border,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textMuted = textMuted,
            accent = accent,
            secondAccent = secondAccent,
            isDark = isDark
        )
    }

    fun extractAndSave(context: Context, bitmap: Bitmap): AdaptiveColors {
        val colors = extract(bitmap)
        PrefsManager.saveAdaptiveColors(context, colors)
        return colors
    }

    private fun hueDistance(h1: Float, h2: Float): Float {
        val d = abs(h1 - h2) % 360f
        return if (d > 180f) 360f - d else d
    }

    private fun tuneAccentForContrast(color: Int, bg: Int, isDarkBg: Boolean, minContrast: Double): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        if (hsv[1] > 0.08f) {
            hsv[1] = hsv[1].coerceIn(0.45f, 0.88f)
        }
        hsv[2] = if (isDarkBg) hsv[2].coerceAtLeast(0.68f) else hsv[2].coerceAtMost(0.62f)

        var candidate = Color.HSVToColor(hsv)
        var tries = 0
        while (ColorUtils.calculateContrast(candidate, bg) < minContrast && tries < 18) {
            if (isDarkBg) {
                hsv[2] = (hsv[2] + 0.05f).coerceAtMost(1.0f)
                if (hsv[2] >= 0.98f) hsv[1] = (hsv[1] - 0.06f).coerceAtLeast(0.15f)
            } else {
                hsv[2] = (hsv[2] - 0.05f).coerceAtLeast(0.18f)
                if (hsv[2] <= 0.25f) hsv[1] = (hsv[1] + 0.04f).coerceAtMost(0.95f)
            }
            candidate = Color.HSVToColor(hsv)
            tries++
        }
        return candidate
    }
}
