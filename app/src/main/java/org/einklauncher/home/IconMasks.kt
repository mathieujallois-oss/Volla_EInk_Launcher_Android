package org.einklauncher.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

/**
 * Masques d'icônes façon MeeGo (Nokia N9, « squircle » brillant) et
 * Sailfish OS (carré arrondi sobre avec léger dégradé).
 */
object IconMasks {
    const val MODE_NONE = 0
    const val MODE_MEEGO = 1
    const val MODE_SAILFISH = 2
    const val MODE_NOTHING = 3
    const val MODE_MATRIX = 4

    val LABELS = listOf("Aucun", "MeeGo (Nokia N9)", "Sailfish OS", "Nothing (monochrome)", "Matrix (contour vert)")

    private val cache = HashMap<Int, BitmapDrawable>()

    fun apply(ctx: Context, icon: Drawable?): Drawable? {
        val mode = PrefsManager.getIconMaskMode(ctx)
        if (icon == null || mode == MODE_NONE) return icon
        val key = System.identityHashCode(icon) * 31 + mode
        cache[key]?.let { return it }
        if (cache.size > 300) cache.clear()
        val masked = try {
            render(ctx, icon, mode)
        } catch (_: Exception) {
            null
        } ?: return icon
        cache[key] = masked
        return masked
    }

    private fun render(ctx: Context, icon: Drawable, mode: Int): BitmapDrawable {
        val size = 192
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val path = when (mode) {
            MODE_MEEGO -> squirclePath(rect)
            MODE_NOTHING -> roundedPath(rect, size * 0.28f)
            MODE_MATRIX -> Path().apply {
                addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW)
            }
            MODE_SAILFISH -> sailfishPath(rect)
            else -> roundedPath(rect, size * 0.24f)
        }

        canvas.save()
        canvas.clipPath(path)
        // Fond neutre dégradé pour les icônes transparentes.
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, size.toFloat(),
                if (mode == MODE_NOTHING || mode == MODE_MATRIX) Color.parseColor("#101012")
                else Color.parseColor("#F2F2F0"),
                if (mode == MODE_NOTHING || mode == MODE_MATRIX) Color.parseColor("#101012")
                else Color.parseColor("#C9C9C4"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(rect, bgPaint)
        // Zoom central : les icônes adaptatives Android ont une marge
        // (souvent blanche) autour du motif ; on zoome pour ne garder que
        // la couleur de l'icône, bord à bord comme sur MeeGo.
        val zoom = if (mode == MODE_NOTHING || mode == MODE_MATRIX) 1.28f else 1.38f
        val inset = ((zoom - 1f) * size / 2f).toInt()
        val clone = icon.constantState?.newDrawable()?.mutate() ?: icon
        clone.setBounds(-inset, -inset, size + inset, size + inset)
        // Couleurs plus flashy, comme les icônes MeeGo qui sautaient à l'œil.
        val sat = android.graphics.ColorMatrix().apply {
            // Nothing : glyphe monochrome blanc sur cercle noir.
            if (mode == MODE_NOTHING || mode == MODE_MATRIX) setSaturation(0f) else setSaturation(1.45f)
        }
        val layer = Paint().apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(sat)
        }
        val saved = canvas.saveLayer(rect, layer)
        clone.draw(canvas)
        canvas.restoreToCount(saved)
        if (mode == MODE_MEEGO) {
            // Reflet brillant du haut, signature MeeGo Harmattan.
            val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, size * 0.55f,
                    Color.argb(105, 255, 255, 255), Color.argb(0, 255, 255, 255),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, size.toFloat(), size * 0.55f, gloss)
        } else {
            // Léger assombrissement du bas, signature Sailfish.
            val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, size * 0.55f, 0f, size.toFloat(),
                    Color.argb(0, 0, 0, 0), Color.argb(52, 0, 0, 0),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, size * 0.55f, size.toFloat(), size.toFloat(), shade)
        }
        canvas.restore()

        // Liseré fin pour détacher l'icône du fond.
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            // Nothing : contour rouge épais, signature du thème.
            strokeWidth = if (mode == MODE_NOTHING || mode == MODE_MATRIX) size * 0.045f else size * 0.012f
            color = if (mode == MODE_NOTHING) Color.parseColor("#D71921")
                else if (mode == MODE_MATRIX) Color.parseColor("#00FF41")
                else Color.argb(if (mode == MODE_MEEGO) 70 else 46, 0, 0, 0)
        }
        canvas.drawPath(path, stroke)
        return BitmapDrawable(ctx.resources, bmp)
    }

    /** Forme Sailfish OS : feuille marquée, coin bas-droit pointu. */
    private fun sailfishPath(rect: RectF): Path {
        val w = rect.width(); val h = rect.height(); val r = w * 0.42f
        return Path().apply {
            moveTo(rect.left + r, rect.top)
            lineTo(rect.right - r * 0.55f, rect.top)
            quadTo(rect.right, rect.top, rect.right, rect.top + r * 0.55f)
            lineTo(rect.right, rect.bottom - r * 0.15f)
            quadTo(rect.right, rect.bottom, rect.right - r * 0.15f, rect.bottom)
            lineTo(rect.left + r * 0.55f, rect.bottom)
            quadTo(rect.left, rect.bottom, rect.left, rect.bottom - r * 0.55f)
            lineTo(rect.left, rect.top + r)
            quadTo(rect.left, rect.top, rect.left + r, rect.top)
            close()
        }
    }

    private fun roundedPath(rect: RectF, radius: Float): Path =
        Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }

    /** Superellipse approchée par courbes de Bézier : le squircle MeeGo. */
    private fun squirclePath(rect: RectF): Path {
        val w = rect.width()
        val h = rect.height()
        val cx = rect.centerX()
        val cy = rect.centerY()
        val rx = w / 2f
        val ry = h / 2f
        // Facteur de contrôle élevé = côtés plats, coins très doux.
        val k = 0.78f
        return Path().apply {
            moveTo(cx, rect.top)
            cubicTo(cx + rx * k, rect.top, rect.right, cy - ry * k, rect.right, cy)
            cubicTo(rect.right, cy + ry * k, cx + rx * k, rect.bottom, cx, rect.bottom)
            cubicTo(cx - rx * k, rect.bottom, rect.left, cy + ry * k, rect.left, cy)
            cubicTo(rect.left, cy - ry * k, cx - rx * k, rect.top, cx, rect.top)
            close()
        }
    }
}
