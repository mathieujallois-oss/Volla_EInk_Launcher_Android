package org.einklauncher.home

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View

/** Reproduit l'en-tête de l'accueil (heure, batterie, date) au même pixel sur les autres pages. */
class CameraBand(private val home: View, private val views: List<View>) : Drawable() {
    // Synchronisés avec l'animation du haut de l'accueil : même fondu,
    // même glissement, sur toutes les pages.
    var chromeAlpha = 1f
    var chromeOffsetY = 0f

    override fun draw(canvas: Canvas) {
        if (chromeAlpha <= 0.01f) return
        val layer = canvas.saveLayerAlpha(
            null, (chromeAlpha.coerceIn(0f, 1f) * 255).toInt()
        )
        canvas.translate(0f, chromeOffsetY)
        for (view in views) {
            if (view.visibility != View.VISIBLE || view.width == 0) continue
            var x = 0f
            var y = 0f
            var current: View = view
            while (current !== home) {
                x += current.left
                y += current.top
                current = current.parent as? View ?: break
            }
            canvas.save()
            canvas.translate(x, y)
            view.draw(canvas)
            canvas.restore()
        }
        canvas.restoreToCount(layer)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(filter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
