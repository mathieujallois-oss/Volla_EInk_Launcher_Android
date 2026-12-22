package com.volla.einklauncher

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils

class AppleWatchBubblesView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val grayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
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
        removeAllViews()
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
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (rowIdx > 0) topMargin = (-4 * density).toInt()
                }
            }

            rowApps.forEachIndexed { colIdx, app ->
                val isCenter = (rows.size == 3 && rowIdx == 1 && (colIdx == 1 || colIdx == 2)) ||
                    (rows.size == 2 && rowIdx == 0 && colIdx == 1)
                val sizeDp = when {
                    isCenter && isMiddleLarge -> 74
                    rowApps.size >= 4 -> 66
                    else -> 70
                }
                val bubbleView = createBubble(
                    app = app,
                    sizePx = (sizeDp * density).toInt(),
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

    private fun createBubble(
        app: AppItem,
        sizePx: Int,
        palette: Palette,
        showIcons: Boolean,
        colorMode: Int,
        customBubbleColor: Int,
        onClick: (AppItem) -> Unit,
        onLongClick: (AppItem) -> Unit
    ): FrameLayout {
        val density = resources.displayMetrics.density
        val marginPx = (5 * density).toInt()

        val fillColor: Int
        val strokeColor: Int
        val textColor: Int
        val useGrayscale: Boolean
        val tintIconColor: Int?

        when {
            palette.isEInkMax -> {
                fillColor = palette.surface
                strokeColor = palette.border
                textColor = palette.textPrimary
                useGrayscale = true
                tintIconColor = null
            }
            colorMode == PrefsManager.BUBBLE_COLOR_CUSTOM && customBubbleColor != 0 -> {
                fillColor = ColorUtils.setAlphaComponent(customBubbleColor, 215)
                strokeColor = customBubbleColor
                textColor = if (ColorUtils.calculateLuminance(customBubbleColor) > 0.5) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
                useGrayscale = true
                tintIconColor = null
            }
            colorMode == PrefsManager.BUBBLE_COLOR_ACCENT -> {
                fillColor = ColorUtils.setAlphaComponent(palette.accent, 34)
                strokeColor = ColorUtils.setAlphaComponent(palette.accent, 180)
                textColor = palette.textPrimary
                useGrayscale = true
                tintIconColor = palette.accent
            }
            colorMode == PrefsManager.BUBBLE_COLOR_MONO -> {
                fillColor = palette.surface
                strokeColor = palette.border
                textColor = palette.textPrimary
                useGrayscale = true
                tintIconColor = null
            }
            else -> {
                fillColor = palette.surface
                strokeColor = ColorUtils.setAlphaComponent(palette.border, 140)
                textColor = palette.textPrimary
                useGrayscale = false
                tintIconColor = null
            }
        }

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
            setOnClickListener { onClick(app) }
            setOnLongClickListener {
                onLongClick(app)
                true
            }
        }

        if (showIcons && app.icon != null) {
            val iconSize = (sizePx * 0.52f).toInt()
            val iv = ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(app.icon)
                when {
                    tintIconColor != null -> setColorFilter(tintIconColor, PorterDuff.Mode.SRC_ATOP)
                    useGrayscale -> colorFilter = grayscaleFilter
                    else -> clearColorFilter()
                }
            }
            container.addView(iv)
        } else {
            val shortLabel = app.label.trim().let { lbl ->
                if (lbl.length <= 7) lbl else lbl.take(6) + "…"
            }
            val tv = TextView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
                gravity = Gravity.CENTER
                setPadding((5 * density).toInt(), (4 * density).toInt(), (5 * density).toInt(), (4 * density).toInt())
                text = shortLabel
                maxLines = 2
                typeface = palette.typefaceBold
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * palette.fontScale.coerceAtMost(1.1f))
            }
            container.addView(tv)
        }

        return container
    }
}
