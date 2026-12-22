package org.einklauncher.home

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Ripe / BlackBerry 10 style 2-column Active Frames grid showing real captured
 * app screenshots with a crisp bottom title bar (icon + name + close ×).
 * Rendered directly inside the Home screen recents area as an alternative to bubbles.
 */
object ActiveFramesPage {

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
        onRestoreAll: (() -> Unit)? = null
    ) {
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val bordered = !palette.flatUi || palette.isEInkMax
        val strokeW = palette.strokeWidthPx.coerceAtLeast(1)

        if (embeddedOnHome && container.height == 0) {
            container.post {
                if (container.height > 0) {
                    renderInto(ctx, container, palette, apps, onOpenApp, onCloseApp, onClearAll, onOpenAppInfo, embeddedOnHome, hasHiddenFrames, onRestoreAll)
                }
            }
            return
        }
        container.removeAllViews()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            if (embeddedOnHome) {
                setPadding(0, px(2), 0, 0)
            } else {
                setPadding(px(10), px(8), px(10), px(4))
            }
        }

        // Compact header
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (embeddedOnHome) {
                setPadding(px(2), 0, px(2), px(6))
            } else {
                setPadding(px(4), px(2), px(4), px(8))
            }
        }
        header.addView(TextView(ctx).apply {
            text = if (embeddedOnHome) "ACTIVE FRAMES" else "ACTIVE FRAMES"
            typeface = palette.typefaceBold
            setTextColor(if (embeddedOnHome) palette.textSecondary else palette.textPrimary)
            textSize = (if (embeddedOnHome) 11f else 16f) * palette.fontScale.coerceAtMost(1.12f)
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        if (apps.isNotEmpty()) {
            header.addView(TextView(ctx).apply {
                text = "Tout fermer (${apps.size})"
                typeface = palette.typefaceBold
                setTextColor(palette.accent)
                textSize = (if (embeddedOnHome) 11f else 11.5f) * palette.fontScale.coerceAtMost(1.08f)
                setPadding(px(9), px(4), px(9), px(4))
                background = GradientDrawable().apply {
                    cornerRadius = 10 * d
                    setColor(palette.surface)
                    if (bordered) setStroke(strokeW, palette.border)
                }
                setOnClickListener { onClearAll() }
            })
        } else if (hasHiddenFrames && onRestoreAll != null) {
            header.addView(TextView(ctx).apply {
                text = "Tout réafficher"
                typeface = palette.typefaceBold
                setTextColor(palette.accent)
                textSize = 11f * palette.fontScale.coerceAtMost(1.08f)
                setPadding(px(9), px(4), px(9), px(4))
                background = GradientDrawable().apply {
                    cornerRadius = 10 * d
                    setColor(palette.surface)
                    if (bordered) setStroke(strokeW, palette.border)
                }
                setOnClickListener { onRestoreAll() }
            })
        }
        root.addView(header)

        // Optional slim Accessibility activation banner (only on API 30+ when service not active yet)
        val serviceOn = ActiveFrameStore.isServiceEnabled(ctx)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !serviceOn) {
            root.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(10), px(7), px(10), px(7))
                background = GradientDrawable().apply {
                    cornerRadius = 10 * d
                    setColor(palette.surface)
                    setStroke(strokeW, palette.accent)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = px(6) }
                addView(TextView(ctx).apply {
                    text = "Activer l’aperçu réel d’écran (Accessibilité)"
                    typeface = palette.typefaceBold
                    setTextColor(palette.textPrimary)
                    textSize = 11.5f * palette.fontScale.coerceAtMost(1.08f)
                    maxLines = 2
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextView(ctx).apply {
                    text = "Activer →"
                    typeface = palette.typefaceBold
                    setTextColor(palette.accent)
                    textSize = 11.5f
                    setPadding(px(8), 0, 0, 0)
                })
                setOnClickListener { ActiveFrameStore.openAccessibilitySettings(ctx) }
            })
        }

        if (apps.isEmpty()) {
            val emptyMsg = if (hasHiddenFrames) {
                "Toutes les frames sont fermées.\nTouchez « Tout réafficher » ou ouvrez une application."
            } else {
                "Aucune application récente active.\nOuvrez une application pour voir son aperçu ici."
            }
            root.addView(TextView(ctx).apply {
                text = emptyMsg
                typeface = palette.typeface
                setTextColor(palette.textSecondary)
                textSize = 12.5f * palette.fontScale.coerceAtMost(1.08f)
                gravity = Gravity.CENTER
                setPadding(px(18), px(22), px(18), px(16))
                if (hasHiddenFrames && onRestoreAll != null) {
                    setOnClickListener { onRestoreAll() }
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            container.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            return
        }

        val dm = ctx.resources.displayMetrics
        val colWidth = (dm.widthPixels - px(if (embeddedOnHome) 36 else 28)) / 2
        val serviceBannerH = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !serviceOn) px(46) else 0
        val cardTotalH = if (embeddedOnHome) {
            val avail = (container.height - px(34) - serviceBannerH - px(12)).takeIf { container.height > 0 }
                ?: (dm.heightPixels * 0.42f).toInt()
            (avail / 2).coerceIn(px(150), px(228))
        } else {
            val availableH = (dm.heightPixels - px(175)).coerceAtLeast(px(360))
            (availableH / 3).coerceIn(px(190), px(255))
        }
        val footerH = if (embeddedOnHome) px(34) else px(38)
        val previewH = (cardTotalH - footerH).coerceAtLeast(px(116))

        val barBg = when {
            palette.isEInkMax -> palette.surface
            palette.isDark -> Color.parseColor("#F4F5F7")
            else -> palette.surface
        }
        val barFg = when {
            palette.isEInkMax -> palette.textPrimary
            palette.isDark -> Color.parseColor("#14171D")
            else -> palette.textPrimary
        }
        val frameBg = if (palette.isEInkMax) palette.bg else if (palette.isDark) Color.parseColor("#16181E") else Color.parseColor("#E6E7EB")

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = false
        }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, px(6))
        }

        val pairs = apps.chunked(2)
        for (pair in pairs) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = px(8) }
            }
            for (i in 0..1) {
                val app = pair.getOrNull(i)
                if (app == null) {
                    row.addView(View(ctx), LinearLayout.LayoutParams(0, cardTotalH, 1f).apply {
                        if (i == 0) marginEnd = px(4) else marginStart = px(4)
                    })
                    continue
                }
                val shot = ActiveFrameStore.getBitmap(ctx, app.packageName)
                val liveNotif = MediaNotificationListener.latestForPackage(app.packageName)

                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    clipToOutline = true
                    background = GradientDrawable().apply {
                        cornerRadius = 10 * d
                        setColor(frameBg)
                        if (bordered || !palette.isDark) {
                            setStroke(strokeW, palette.border)
                        }
                    }
                    setOnClickListener { onOpenApp(app) }
                    setOnLongClickListener {
                        AlertDialog.Builder(ctx)
                            .setTitle(app.label)
                            .setItems(arrayOf("Ouvrir", "Effacer la capture d'écran", "Retirer des Active Frames", "Infos de l'application")) { _, which ->
                                when (which) {
                                    0 -> onOpenApp(app)
                                    1 -> {
                                        ActiveFrameStore.remove(ctx, app.packageName)
                                        renderInto(ctx, container, palette, apps, onOpenApp, onCloseApp, onClearAll, onOpenAppInfo, embeddedOnHome, hasHiddenFrames, onRestoreAll)
                                    }
                                    2 -> onCloseApp(app)
                                    3 -> onOpenAppInfo(app)
                                }
                            }
                            .setNegativeButton("Annuler", null)
                            .show()
                        true
                    }
                }

                // Top preview area
                val previewBox = FrameLayout(ctx).apply {
                    setBackgroundColor(frameBg)
                }
                if (shot != null && !shot.isRecycled) {
                    previewBox.addView(ImageView(ctx).apply {
                        setImageBitmap(shot)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        if (palette.isEInkMax) colorFilter = grayscaleFilter
                    }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    val unread = MediaNotificationListener.unreadCountForPackage(ctx, app.packageName)
                    if (unread > 0) {
                        previewBox.addView(TextView(ctx).apply {
                            text = if (unread > 9) "9+" else "$unread"
                            typeface = palette.typefaceBold
                            setTextColor(palette.accentText)
                            textSize = 10f
                            setPadding(px(6), px(2), px(6), px(2))
                            background = GradientDrawable().apply {
                                cornerRadius = 10 * d
                                setColor(palette.accent)
                            }
                        }, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP or Gravity.END
                        ).apply {
                            topMargin = px(6)
                            marginEnd = px(6)
                        })
                    }
                } else {
                    val fb = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(px(10), px(8), px(10), px(6))
                    }
                    fb.addView(ImageView(ctx).apply {
                        setImageDrawable(app.icon?.constantState?.newDrawable()?.mutate() ?: app.icon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        if (palette.isEInkMax) colorFilter = grayscaleFilter
                    }, LinearLayout.LayoutParams(px(40), px(40)))
                    if (liveNotif != null) {
                        val txt = listOf(liveNotif.title, liveNotif.text).filter { it.isNotBlank() }.joinToString("\n")
                        fb.addView(TextView(ctx).apply {
                            text = txt
                            typeface = palette.typeface
                            setTextColor(palette.textSecondary)
                            textSize = 10f
                            maxLines = 3
                            ellipsize = TextUtils.TruncateAt.END
                            gravity = Gravity.CENTER_HORIZONTAL
                            setPadding(0, px(5), 0, 0)
                        })
                    } else if (colWidth > 0) {
                        fb.addView(TextView(ctx).apply {
                            text = if (serviceOn) "En attente d’aperçu" else "Actif"
                            typeface = palette.typeface
                            setTextColor(palette.textMuted)
                            textSize = 10f
                            gravity = Gravity.CENTER
                            setPadding(0, px(5), 0, 0)
                        })
                    }
                    previewBox.addView(fb, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                }
                card.addView(previewBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, previewH))

                card.addView(View(ctx).apply {
                    setBackgroundColor((barFg and 0x00FFFFFF) or 0x22000000)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))

                // Bottom title bar (icon + name + × close button)
                val footer = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundColor(barBg)
                    setPadding(px(7), 0, px(2), 0)
                }
                footer.addView(ImageView(ctx).apply {
                    setImageDrawable(app.icon?.constantState?.newDrawable()?.mutate() ?: app.icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }, LinearLayout.LayoutParams(px(20), px(20)).apply { marginEnd = px(6) })
                footer.addView(TextView(ctx).apply {
                    text = app.label
                    typeface = palette.typefaceBold
                    setTextColor(barFg)
                    textSize = 12f * palette.fontScale.coerceAtMost(1.06f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                footer.addView(TextView(ctx).apply {
                    text = "✕"
                    setTextColor((barFg and 0x00FFFFFF) or 0xAA000000.toInt())
                    textSize = 13.5f
                    gravity = Gravity.CENTER
                    setOnClickListener { onCloseApp(app) }
                }, LinearLayout.LayoutParams(px(30), footerH))
                card.addView(footer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, footerH))

                row.addView(card, LinearLayout.LayoutParams(0, cardTotalH, 1f).apply {
                    if (i == 0) marginEnd = px(4) else marginStart = px(4)
                })
            }
            col.addView(row)
        }

        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        container.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }
}
