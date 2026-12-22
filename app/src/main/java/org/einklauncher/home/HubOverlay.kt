package org.einklauncher.home

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object HubOverlay {

    private var activeDialog: Dialog? = null

    fun isShowing(): Boolean = activeDialog?.isShowing == true

    fun show(
        ctx: Context,
        palette: Palette,
        recentApps: List<AppItem>,
        hasNotifAccess: Boolean,
        onOpenApp: (AppItem) -> Unit
    ) {
        if (isShowing()) return
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()

        val dialog = Dialog(ctx, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
        activeDialog = dialog

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.bg)
            setPadding(px(16), px(36), px(16), px(20))
        }

        // Top Header
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(ctx).apply {
            text = "HUB"
            typeface = palette.typefaceBold
            setTextColor(palette.textPrimary)
            textSize = 20f * palette.fontScale
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        header.addView(TextView(ctx).apply {
            text = "✕ Fermer"
            typeface = palette.typefaceBold
            setTextColor(palette.accent)
            textSize = 13f * palette.fontScale
            setPadding(px(12), px(6), px(12), px(6))
            background = GradientDrawable().apply {
                cornerRadius = 10 * d
                setColor(palette.surface)
                if (!palette.flatUi || palette.isEInkMax) setStroke(palette.strokeWidthPx.coerceAtLeast(1), palette.border)
            }
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(header)

        // Filter Chips
        var filterIdx = 0
        val filterLabels = listOf("Tout", "Messages", "Récents", "Agenda")
        val chipRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, px(12), 0, px(10))
        }
        val contentCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        val chips = mutableListOf<TextView>()

        fun makeCard(title: String, subtitle: String, meta: String, onClick: () -> Unit): LinearLayout {
            return LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(12), px(10), px(12), px(10))
                background = GradientDrawable().apply {
                    cornerRadius = 12 * d
                    setColor(palette.surface)
                    if (!palette.flatUi || palette.isEInkMax) setStroke(palette.strokeWidthPx.coerceAtLeast(1), palette.border)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = px(8) }

                val topLine = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topLine.addView(TextView(ctx).apply {
                    text = title
                    typeface = palette.typefaceBold
                    setTextColor(palette.textPrimary)
                    textSize = 14f * palette.fontScale
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                if (meta.isNotBlank()) {
                    topLine.addView(TextView(ctx).apply {
                        text = meta
                        typeface = palette.typeface
                        setTextColor(palette.accent)
                        textSize = 11f * palette.fontScale
                    })
                }
                addView(topLine)
                if (subtitle.isNotBlank()) {
                    addView(TextView(ctx).apply {
                        text = subtitle
                        typeface = palette.typeface
                        setTextColor(palette.textSecondary)
                        textSize = 12.5f * palette.fontScale
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, px(3), 0, 0)
                    })
                }
                setOnClickListener { onClick() }
            }
        }

        fun renderHubContent() {
            contentCol.removeAllViews()
            chips.forEachIndexed { idx, tv ->
                val active = idx == filterIdx
                tv.setTextColor(if (active) palette.accentText else palette.textSecondary)
                tv.background = GradientDrawable().apply {
                    cornerRadius = 14 * d
                    setColor(if (active) palette.accent else palette.surface)
                    if (!active && (!palette.flatUi || palette.isEInkMax)) {
                        setStroke(palette.strokeWidthPx.coerceAtLeast(1), palette.border)
                    }
                }
            }

            val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            val notifs = MediaNotificationListener.getSnapshot()

            if (!hasNotifAccess && (filterIdx == 0 || filterIdx == 1)) {
                contentCol.addView(makeCard(
                    title = "Activer l'accès aux notifications",
                    subtitle = "Requis pour afficher vos messages et alertes en direct dans le Hub et les Active Frames.",
                    meta = "Réglages →"
                ) {
                    dialog.dismiss()
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    } catch (_: Exception) {}
                })
            }

            // Upcoming Calendar Event
            if (filterIdx == 0 || filterIdx == 3) {
                val ev = CalendarRepository.loadNextEvent(ctx)
                if (ev != null) {
                    contentCol.addView(makeCard(
                        title = "📅 ${ev.title}",
                        subtitle = CalendarRepository.formatUpcomingEvent(ev),
                        meta = "Agenda"
                    ) {
                        dialog.dismiss()
                    })
                } else if (filterIdx == 3) {
                    contentCol.addView(makeCard("Agenda", "Aucun événement à venir dans les 14 prochains jours.", "") {})
                }
            }

            // Live Notifications
            if (filterIdx == 0 || filterIdx == 1) {
                val filteredNotifs = if (filterIdx == 1) {
                    notifs.filter { n ->
                        val p = n.packageName.lowercase(Locale.ROOT)
                        p.contains("msg") || p.contains("sms") || p.contains("mail") ||
                            p.contains("whatsapp") || p.contains("telegram") || p.contains("signal") ||
                            p.contains("chat") || p.contains("discord") || p.contains("messenger")
                    }.ifEmpty { notifs }
                } else notifs

                if (filteredNotifs.isEmpty() && hasNotifAccess) {
                    contentCol.addView(makeCard("Boîte calme", "Aucune notification active pour le moment.", "") {})
                } else {
                    for (n in filteredNotifs.take(15)) {
                        val sub = listOf(n.title, n.text).filter { it.isNotBlank() }.joinToString(" — ")
                        contentCol.addView(makeCard(
                            title = n.appLabel,
                            subtitle = sub,
                            meta = timeFmt.format(Date(n.postTime))
                        ) {
                            dialog.dismiss()
                            try {
                                if (n.contentIntent != null) {
                                    n.contentIntent.send()
                                } else {
                                    ctx.packageManager.getLaunchIntentForPackage(n.packageName)?.let { ctx.startActivity(it) }
                                }
                            } catch (_: Exception) {
                                try {
                                    ctx.packageManager.getLaunchIntentForPackage(n.packageName)?.let { ctx.startActivity(it) }
                                } catch (_: Exception) {}
                            }
                        })
                    }
                }
            }

            // Recent Apps
            if (filterIdx == 0 || filterIdx == 2) {
                for (app in recentApps.take(8)) {
                    val live = MediaNotificationListener.latestForPackage(app.packageName)
                    val sub = live?.let { "${it.title}: ${it.text}".trim(':', ' ') } ?: "Ouvrir l'application"
                    contentCol.addView(makeCard(
                        title = "▸ ${app.label}",
                        subtitle = sub,
                        meta = if (live != null) "Actif" else "Récent"
                    ) {
                        dialog.dismiss()
                        onOpenApp(app)
                    })
                }
            }
        }

        filterLabels.forEachIndexed { idx, lbl ->
            val chip = TextView(ctx).apply {
                text = lbl
                typeface = palette.typefaceBold
                textSize = 12f * palette.fontScale
                setPadding(px(12), px(6), px(12), px(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = px(8) }
                setOnClickListener {
                    filterIdx = idx
                    renderHubContent()
                }
            }
            chips.add(chip)
            chipRow.addView(chip)
        }
        root.addView(chipRow)

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            addView(contentCol)
        }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        renderHubContent()
        dialog.setOnDismissListener { activeDialog = null }
        dialog.setContentView(root)
        dialog.show()
    }
}
