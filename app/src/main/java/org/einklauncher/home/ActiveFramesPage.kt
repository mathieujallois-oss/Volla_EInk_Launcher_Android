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
        onOpenAppInfo: (AppItem) -> Unit
    ) {
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val bordered = !palette.flatUi || palette.isEInkMax
        val strokeW = palette.strokeWidthPx.coerceAtLeast(1)

        container.removeAllViews()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(px(10), px(8), px(10), px(4))
        }

        // Compact header matching theme
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(4), px(2), px(4), px(8))
        }
        header.addView(TextView(ctx).apply {
            text = "ACTIVE FRAMES"
            typeface = palette.typefaceBold
            setTextColor(palette.textPrimary)
            textSize = 16f * palette.fontScale.coerceAtMost(1.15f)
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        if (apps.isNotEmpty()) {
            header.addView(TextView(ctx).apply {
                text = "Tout fermer (${apps.size})"
                typeface = palette.typefaceBold
                setTextColor(palette.accent)
                textSize = 11.5f * palette.fontScale.coerceAtMost(1.1f)
                setPadding(px(10), px(5), px(10), px(5))
                background = GradientDrawable().apply {
                    cornerRadius = 10 * d
                    setColor(palette.surface)
                    if (bordered) setStroke(strokeW, palette.border)
                }
                setOnClickListener { onClearAll() }
            })
        }
        root.addView(header)

        // Optional slim Accessibility activation banner (only on API 30+ when service not active yet)
        val serviceOn = ActiveFrameStore.isServiceEnabled(ctx)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !serviceOn) {
            root.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(12), px(9), px(12), px(9))
                background = GradientDrawable().apply {
                    cornerRadius = 10 * d
                    setColor(palette.surface)
                    setStroke(strokeW, palette.accent)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = px(8) }
                addView(TextView(ctx).apply {
                    text = "Activer l’aperçu réel d’écran (Accessibilité)"
                    typeface = palette.typefaceBold
                    setTextColor(palette.textPrimary)
                    textSize = 12f * palette.fontScale.coerceAtMost(1.1f)
                    maxLines = 2
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextView(ctx).apply {
                    text = "Activer →"
                    typeface = palette.typefaceBold
                    setTextColor(palette.accent)
                    textSize = 12f
                    setPadding(px(8), 0, 0, 0)
                })
                setOnClickListener { ActiveFrameStore.openAccessibilitySettings(ctx) }
            })
        }

        if (apps.isEmpty()) {
            root.addView(TextView(ctx).apply {
                text = "Aucune application récente active.\nOuvrez une application ou utilisez les bords gauche/droit pour naviguer."
                typeface = palette.typeface
                setTextColor(palette.textSecondary)
                textSize = 13.5f * palette.fontScale.coerceAtMost(1.1f)
                gravity = Gravity.CENTER
                setPadding(px(24), px(48), px(24), px(24))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            container.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            return
        }

        val dm = ctx.resources.displayMetrics
        val colWidth = (dm.widthPixels - px(10 * 2 + 8)) / 2
        // Frame preview height tuned so ~2.5–3 rows fit nicely like BB10 / Ripe
        val availableH = (dm.heightPixels - px(175)).coerceAtLeast(px(360))
        val cardTotalH = (availableH / 3).coerceIn(px(190), px(255))
        val footerH = px(38)
        val previewH = (cardTotalH - footerH).coerceAtLeast(px(130))

        // Crisp bottom bar color mimicking Ripe's high-contrast frame bar while respecting E-Ink & themes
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
        }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, px(12))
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
                                        renderInto(ctx, container, palette, apps, onOpenApp, onCloseApp, onClearAll, onOpenAppInfo)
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
                    // Subtle live-notif badge overlay in top-right if unread alert exists
                    val unread = MediaNotificationListener.countForPackage(app.packageName)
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
                    // Fallback card: app icon + notification snippet if present
                    val fb = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(px(10), px(10), px(10), px(8))
                    }
                    fb.addView(ImageView(ctx).apply {
                        setImageDrawable(app.icon?.constantState?.newDrawable()?.mutate() ?: app.icon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        if (palette.isEInkMax) colorFilter = grayscaleFilter
                    }, LinearLayout.LayoutParams(px(46), px(46)))
                    if (liveNotif != null) {
                        val txt = listOf(liveNotif.title, liveNotif.text).filter { it.isNotBlank() }.joinToString("\n")
                        fb.addView(TextView(ctx).apply {
                            text = txt
                            typeface = palette.typeface
                            setTextColor(palette.textSecondary)
                            textSize = 10.5f
                            maxLines = 3
                            ellipsize = TextUtils.TruncateAt.END
                            gravity = Gravity.CENTER_HORIZONTAL
                            setPadding(0, px(6), 0, 0)
                        })
                    } else if (colWidth > 0) {
                        fb.addView(TextView(ctx).apply {
                            text = if (serviceOn) "En attente d’aperçu" else "Actif"
                            typeface = palette.typeface
                            setTextColor(palette.textMuted)
                            textSize = 10f
                            gravity = Gravity.CENTER
                            setPadding(0, px(6), 0, 0)
                        })
                    }
                    previewBox.addView(fb, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                }
                card.addView(previewBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, previewH))

                // Hairline separator above bottom title bar
                card.addView(View(ctx).apply {
                    setBackgroundColor((barFg and 0x00FFFFFF) or 0x22000000)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))

                // Bottom title bar (icon + name + × close button) — exact match to 11844.png
                val footer = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundColor(barBg)
                    setPadding(px(8), 0, px(2), 0)
                }
                footer.addView(ImageView(ctx).apply {
                    setImageDrawable(app.icon?.constantState?.newDrawable()?.mutate() ?: app.icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }, LinearLayout.LayoutParams(px(22), px(22)).apply { marginEnd = px(7) })
                footer.addView(TextView(ctx).apply {
                    text = app.label
                    typeface = palette.typefaceBold
                    setTextColor(barFg)
                    textSize = 12.5f * palette.fontScale.coerceAtMost(1.08f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                footer.addView(TextView(ctx).apply {
                    text = "✕"
                    setTextColor((barFg and 0x00FFFFFF) or 0xAA000000.toInt())
                    textSize = 14f
                    gravity = Gravity.CENTER
                    setOnClickListener { onCloseApp(app) }
                }, LinearLayout.LayoutParams(px(32), footerH))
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
