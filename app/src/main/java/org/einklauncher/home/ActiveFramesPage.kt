package org.einklauncher.home

import android.app.usage.UsageStatsManager
import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils

/**
 * MeeGo-style 3-column Active Frames grid:
 * - Dominant-color vertical rounded cards
 * - Top "•••" menu button (Lock / Hide overlay)
 * - Long-press edit mode with top-right "✕" close buttons
 * - Centered app icon, bold title and relative last-used time
 */
object ActiveFramesPage {

    private var editCloseMode = false
    private var openMenuKey: String? = null
    private val lockedKeys = mutableSetOf<String>()

    private val grayscaleFilter by lazy {
        val cm = ColorMatrix().apply { setSaturation(0f) }
        ColorMatrixColorFilter(cm)
    }

    fun renderInto(
        ctx: Context,
        container: FrameLayout,
        palette: Palette,
        apps: List<AppItem>,
        onOpenApp: (AppItem) -> Unit,
        onCloseApp: (AppItem) -> Unit,
        onClearAll: () -> Unit,
        onOpenAppInfo: (AppItem) -> Unit,
        embeddedOnHome: Boolean = true,
        hasHiddenFrames: Boolean = false,
        onRestoreAll: (() -> Unit)? = null,
        columns: Int = 3,
        onScroll: ((Int, Boolean) -> Unit)? = null
    ) {
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val cols = columns.coerceIn(1, 4)

        container.removeAllViews()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Optional compact action bar only when in close mode or when all frames are hidden
        if (editCloseMode || (apps.isEmpty() && hasHiddenFrames)) {
            val topBar = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or Gravity.END
                setPadding(0, 0, 0, px(8))
            }
            if (editCloseMode && apps.isNotEmpty()) {
                topBar.addView(TextView(ctx).apply {
                    text = "Tout fermer"
                    textSize = TypeScale.CONTROL * palette.fontScale
                    typeface = palette.typefaceBold
                    setTextColor(palette.textPrimary)
                    setPadding(px(12), px(6), px(12), px(6))
                    background = GradientDrawable().apply {
                        setColor(palette.surface)
                        cornerRadius = px(14).toFloat()
                    }
                    setOnClickListener {
                        editCloseMode = false
                        openMenuKey = null
                        onClearAll()
                    }
                })
                topBar.addView(View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(px(8), 1)
                })
                topBar.addView(TextView(ctx).apply {
                    text = "Terminer"
                    textSize = TypeScale.CONTROL * palette.fontScale
                    typeface = palette.typefaceBold
                    setTextColor(palette.accentText)
                    setPadding(px(12), px(6), px(12), px(6))
                    background = GradientDrawable().apply {
                        setColor(palette.accent)
                        cornerRadius = px(14).toFloat()
                    }
                    setOnClickListener {
                        editCloseMode = false
                        openMenuKey = null
                        renderInto(ctx, container, palette, apps, onOpenApp, onCloseApp, onClearAll, onOpenAppInfo, embeddedOnHome, hasHiddenFrames, onRestoreAll, cols, onScroll)
                    }
                })
            } else if (hasHiddenFrames && onRestoreAll != null) {
                topBar.addView(TextView(ctx).apply {
                    text = "Tout restaurer"
                    textSize = TypeScale.CONTROL * palette.fontScale
                    typeface = palette.typefaceBold
                    setTextColor(palette.accentText)
                    setPadding(px(12), px(6), px(12), px(6))
                    background = GradientDrawable().apply {
                        setColor(palette.accent)
                        cornerRadius = px(14).toFloat()
                    }
                    setOnClickListener { onRestoreAll() }
                })
            }
            root.addView(topBar)
        }

        if (apps.isEmpty()) {
            val empty = TextView(ctx).apply {
                text = if (hasHiddenFrames) "Toutes les cartes sont fermées." else "Aucune application récente."
                textSize = TypeScale.BODY * palette.fontScale
                typeface = palette.typeface
                setTextColor(palette.textSecondary)
                gravity = Gravity.CENTER
                setPadding(px(16), px(48), px(16), px(16))
            }
            root.addView(empty)
            container.addView(root)
            return
        }

        val lastUsedMap = queryLastUsedTimes(ctx)

        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val grid = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, px(2), 0, px(84))
        }
        // Même effet que la grille d'applications sur l'accueil intégré :
        // les cartes rétrécissent près des bords. Sur la page multitâche
        // dédiée, aucun effet d'inclinaison : taille et angle fixes (Mathieu).
        scroll.setOnScrollChangeListener { _, _, scrollY, _, oldY ->
            onScroll?.invoke(scrollY - oldY, scrollY <= px(8))
            val h = scroll.height.toFloat()
            if (!embeddedOnHome) {
                for (i in 0 until grid.childCount) {
                    val rowView = grid.getChildAt(i)
                    rowView.scaleX = 1f; rowView.scaleY = 1f
                    rowView.alpha = 1f; rowView.rotationX = 0f
                }
            } else if (h > 0f && palette.isEInkMax) {
                // Mode E-Ink : aucun effet, cartes fixes, pas de fantômes.
                for (i in 0 until grid.childCount) {
                    val rowView = grid.getChildAt(i)
                    rowView.scaleX = 1f; rowView.scaleY = 1f
                    rowView.alpha = 1f; rowView.rotationX = 0f
                }
            } else if (h > 0f) {
                for (i in 0 until grid.childCount) {
                    val rowView = grid.getChildAt(i)
                    val center = (rowView.top - scrollY + rowView.height / 2f) / h
                    val edge = minOf(center, 1f - center).coerceIn(0f, 0.5f) / 0.5f
                    when (PrefsManager.getScrollEffect(ctx)) {
                        1 -> {
                            val scale = 0.94f + 0.06f * edge
                            rowView.scaleX = scale; rowView.scaleY = scale
                            rowView.alpha = 1f; rowView.rotationX = 0f
                        }
                        2 -> {
                            rowView.scaleX = 1f; rowView.scaleY = 1f; rowView.alpha = 1f
                            rowView.cameraDistance = 1200f * ctx.resources.displayMetrics.density
                            rowView.rotationX = (0.5f - center) * 30f
                        }
                        3 -> {
                            val scale = 0.86f + 0.14f * edge
                            rowView.scaleX = scale; rowView.scaleY = scale
                            rowView.alpha = 0.5f + 0.5f * edge; rowView.rotationX = 0f
                        }
                        else -> {
                            rowView.scaleX = 1f; rowView.scaleY = 1f
                            rowView.alpha = 1f; rowView.rotationX = 0f
                        }
                    }
                }
            }
        }

        val gap = px(if (cols >= 4) 7 else 10)
        val cardHeight = px(when (cols) { 1 -> 210; 2 -> 196; 4 -> 146; else -> 176 })

        val rows = apps.chunked(cols)
        for (rowApps in rows) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = gap }
            }

            for (c in 0 until cols) {
                val app = rowApps.getOrNull(c)
                if (app == null) {
                    row.addView(View(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(0, cardHeight, 1f).apply {
                            if (c < cols - 1) marginEnd = gap
                        }
                    })
                } else {
                    val card = buildMeegoCard(
                        ctx = ctx,
                        app = app,
                        palette = palette,
                        cardHeight = cardHeight,
                        lastUsedMs = lastUsedMap[app.packageName] ?: 0L,
                        onOpen = {
                            if (openMenuKey != null) {
                                openMenuKey = null
                                renderInto(ctx, container, palette, apps, onOpenApp, onCloseApp, onClearAll, onOpenAppInfo, embeddedOnHome, hasHiddenFrames, onRestoreAll, cols, onScroll)
                            } else {
                                onOpenApp(app)
                            }
                        },
                        onClose = {
                            if (app.uniqueKey() !in lockedKeys) {
                                openMenuKey = null
                                onCloseApp(app)
                            }
                        },
                        onToggleMenu = {
                            openMenuKey = if (openMenuKey == app.uniqueKey()) null else app.uniqueKey()
                            renderInto(ctx, container, palette, apps, onOpenApp, onCloseApp, onClearAll, onOpenAppInfo, embeddedOnHome, hasHiddenFrames, onRestoreAll, cols, onScroll)
                        },
                        onToggleLock = {
                            val k = app.uniqueKey()
                            if (k in lockedKeys) lockedKeys.remove(k) else lockedKeys.add(k)
                            openMenuKey = null
                            renderInto(ctx, container, palette, apps, onOpenApp, onCloseApp, onClearAll, onOpenAppInfo, embeddedOnHome, hasHiddenFrames, onRestoreAll, cols, onScroll)
                        },
                        onToggleEditMode = {
                            editCloseMode = !editCloseMode
                            openMenuKey = null
                            renderInto(ctx, container, palette, apps, onOpenApp, onCloseApp, onClearAll, onOpenAppInfo, embeddedOnHome, hasHiddenFrames, onRestoreAll, cols, onScroll)
                        }
                    )
                    card.layoutParams = LinearLayout.LayoutParams(0, cardHeight, 1f).apply {
                        if (c < cols - 1) marginEnd = gap
                    }
                    row.addView(card)
                }
            }
            grid.addView(row)
        }

        scroll.addView(grid)
        root.addView(scroll)
        container.addView(root)
    }

    private fun buildMeegoCard(
        ctx: Context,
        app: AppItem,
        palette: Palette,
        cardHeight: Int,
        lastUsedMs: Long,
        onOpen: () -> Unit,
        onClose: () -> Unit,
        onToggleMenu: () -> Unit,
        onToggleLock: () -> Unit,
        onToggleEditMode: () -> Unit
    ): FrameLayout {
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val key = app.uniqueKey()
        val isLocked = key in lockedKeys
        val isMenuOpen = openMenuKey == key

        val dom = BubblesView.extractDominantColor(app.icon, key, palette.accent)
        val cardBg = if (palette.isEInkMax) {
            palette.surface
        } else {
            // Rich MeeGo muted tone so white text always pops cleanly
            ColorUtils.blendARGB(dom, Color.parseColor("#181A1F"), 0.40f)
        }
        val fgPrimary = if (palette.isEInkMax) palette.textPrimary else Color.WHITE
        val fgSecondary = if (palette.isEInkMax) palette.textSecondary else ColorUtils.setAlphaComponent(Color.WHITE, 185)

        val card = FrameLayout(ctx).apply {
            background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = px(18).toFloat()
                if (palette.isEInkMax) {
                    setStroke(palette.strokeWidthPx.coerceAtLeast(1), palette.border)
                }
            }
            clipToOutline = true
            isClickable = true
            isFocusable = true
            setOnClickListener { onOpen() }
            setOnLongClickListener {
                onToggleEditMode()
                true
            }
        }

        // Main centered content: top "•••", icon, title, relative time
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(px(8), px(8), px(8), px(12))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val dots = TextView(ctx).apply {
            text = if (isLocked) "🔒" else "•••"
            textSize = if (isLocked) 11f else 13f
            setTextColor(fgSecondary)
            gravity = Gravity.CENTER
            setPadding(px(12), px(2), px(12), px(6))
            setOnClickListener { onToggleMenu() }
        }
        content.addView(dots)

        val iconBox = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(px(50), px(50)).apply {
                topMargin = px(4)
                bottomMargin = px(10)
            }
        }
        val iv = ImageView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            val dr = BubblesView.cloneDrawableSafely(app.icon, ctx)
            setImageDrawable(dr)
            // Gris cuit dans le bitmap (IconMasks), aucun filtre de vue.
        }
        iconBox.addView(iv)
        content.addView(iconBox)

        val tvName = TextView(ctx).apply {
            text = app.label
            textSize = TypeScale.BODY * palette.fontScale
            typeface = palette.typefaceBold
            setTextColor(fgPrimary)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        content.addView(tvName)

        val tvTime = TextView(ctx).apply {
            text = formatRelativeTimeFr(lastUsedMs)
            textSize = TypeScale.META * palette.fontScale
            typeface = palette.typeface
            setTextColor(fgSecondary)
            gravity = Gravity.CENTER
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = px(4) }
        }
        content.addView(tvTime)

        // dernier aperçu connu de l'application, sous un voile pour garder le nom lisible
        val preview = ActiveFrameStore.getBitmap(ctx, app.packageName)
        if (preview != null) {
            card.addView(ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.MATRIX
                setImageBitmap(preview)
                if (palette.isEInkMax) colorFilter = grayscaleFilter
                addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    // remplit la carte en partant du haut de la capture
                    val scale = maxOf(v.width / preview.width.toFloat(), v.height / preview.height.toFloat())
                    imageMatrix = android.graphics.Matrix().apply { setScale(scale, scale) }
                }
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            card.addView(View(ctx).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, 0xE6000000.toInt()))
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            content.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            iconBox.layoutParams = LinearLayout.LayoutParams(px(28), px(28)).apply { bottomMargin = px(4) }
            tvName.setTextColor(Color.WHITE)
            tvName.maxLines = 1
            tvTime.setTextColor(Color.WHITE)
        }

        card.addView(content)

        // Edit/close mode: top-right "✕" button (identical to 12046.png)
        if (editCloseMode && !isLocked) {
            val btnX = TextView(ctx).apply {
                text = "✕"
                textSize = TypeScale.CONTROL * palette.fontScale
                typeface = palette.typefaceBold
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ColorUtils.setAlphaComponent(Color.BLACK, 110))
                }
                layoutParams = FrameLayout.LayoutParams(px(28), px(28), Gravity.TOP or Gravity.END).apply {
                    topMargin = px(6)
                    marginEnd = px(6)
                }
                setOnClickListener { onClose() }
            }
            card.addView(btnX)
        }

        // "•••" quick actions overlay: Lock + Hide/Close circles (identical to 12045.png)
        if (isMenuOpen) {
            val overlay = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            }
            fun circleBtn(glyph: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
                text = glyph
                textSize = 15f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ColorUtils.setAlphaComponent(Color.BLACK, 175))
                }
                layoutParams = LinearLayout.LayoutParams(px(38), px(38)).apply {
                    marginStart = px(4)
                    marginEnd = px(4)
                }
                setOnClickListener { onClick() }
            }
            overlay.addView(circleBtn(if (isLocked) "🔓" else "🔒", onToggleLock))
            if (!isLocked) {
                overlay.addView(circleBtn("✕", onClose))
            }
            card.addView(overlay)
        }

        return card
    }

    private fun queryLastUsedTimes(ctx: Context): Map<String, Long> {
        return try {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyMap()
            val now = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 24 * 3600_000L, now)
            stats.associate { it.packageName to it.lastTimeUsed }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun formatRelativeTimeFr(lastUsedMs: Long): String {
        if (lastUsedMs <= 0L) return "Actif"
        val diffMin = ((System.currentTimeMillis() - lastUsedMs) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> "À l'instant"
            diffMin < 60L -> "${diffMin} min"
            else -> "${diffMin / 60L} h"
        }
    }
}
