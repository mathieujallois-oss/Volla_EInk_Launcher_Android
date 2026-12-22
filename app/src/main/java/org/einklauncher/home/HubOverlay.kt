package org.einklauncher.home

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.provider.Telephony
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object HubOverlay {

    const val FILTER_ALL = 0
    const val FILTER_MESSAGES = 1
    const val FILTER_RECENTS = 2
    const val FILTER_AGENDA = 3

    private val FILTER_BASE_LABELS = listOf("Tout", "Messages", "Récents", "Agenda")

    private var activeFilter = FILTER_ALL
    private var selectedMsgPackage: String? = null

    private var headerViewRef: View? = null
    private var chipScrollRef: HorizontalScrollView? = null
    private var msgStripScrollRef: HorizontalScrollView? = null
    private var contentScrollRef: ScrollView? = null
    private var contentColRef: LinearLayout? = null
    private var chipViews: MutableList<TextView> = mutableListOf()
    private var countBadgeRef: TextView? = null

    // Comprehensive known messaging, SMS, email, IM, work-chat & social-DM packages
    private val KNOWN_MESSAGING_PACKAGES = setOf(
        // SMS / MMS
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.hihonor.mms",
        "com.huawei.mms",
        "com.android.mms",
        "com.android.messaging",
        "com.tcl.mms",
        "com.tct.mms",
        "com.textra",
        "com.moez.QKSMS",
        "dev.octoshrimpy.quik",
        "org.fossify.messages",
        "com.simplemobiletools.smsmessenger",
        "xyz.klinker.messenger",
        "com.p1.chompsms",
        "com.handcent.app.nextsms",
        "rpkandrodev.yaata",
        "com.calea.echo",
        "com.microsoft.android.smsorganizer",
        "com.beeper.android",
        "com.beeper.chat",
        // Email
        "com.google.android.gm",
        "com.google.android.gm.lite",
        "com.microsoft.office.outlook",
        "net.thunderbird.android",
        "net.thunderbird.android.beta",
        "com.fsck.k9",
        "eu.faircode.email",
        "ch.protonmail.android",
        "de.tutao.tutanota",
        "com.readdle.spark",
        "com.yahoo.mobile.client.android.mail",
        "me.bluemail.mail",
        "org.kman.AquaMail",
        "com.trtf.blue",
        "com.easilydo.mail",
        "com.ninefolders.hd3",
        "com.hop.mail",
        "io.canarymail.android",
        "com.fastmail.app",
        "com.infomaniak.mail",
        "net.laposte.laposte",
        "com.orange.mail.fr",
        "com.sfr.android.sfrmail",
        "fr.free.mail",
        "com.zimbra.mail",
        "com.yandex.mail",
        "de.gmx.mobile.android.mail",
        "de.web.mobile.android.mail",
        "com.hihonor.email",
        "com.huawei.email",
        "com.samsung.android.email.provider",
        "com.tcl.email",
        // Instant Messaging & Encrypted Messengers
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram",
        "org.telegram.plus",
        "tw.nekomimi.nekogram",
        "org.forkgram.messenger",
        "org.thoughtcrime.securesms",
        "im.molly.app",
        "com.facebook.orca",
        "com.facebook.mlite",
        "com.viber.voip",
        "ch.threema.app",
        "io.olvid.messenger",
        "com.wire",
        "im.vector.app",
        "io.element.android.x",
        "network.loki.messenger",
        "org.briarproject.briar.android",
        "chat.simplex.app",
        "com.discord",
        "com.Slack",
        "com.microsoft.teams",
        "com.google.android.apps.dynamite",
        "com.skype.raider",
        "us.zoom.videomeetings",
        "com.mattermost.rn",
        "chat.rocket.android",
        "com.zulipmobile",
        "jp.naver.line.android",
        "com.tencent.mm",
        "com.kakao.talk",
        "com.zing.zalo",
        "com.imo.android.imoim",
        "im.thebot.messenger",
        "eu.siacs.conversations",
        "chat.delta",
        "io.holepunch.keet",
        "com.twinlife.twinme",
        // Social DM apps
        "com.instagram.android",
        "com.instagram.lite",
        "com.instagram.barcelona",
        "com.snapchat.android",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.twitter.android",
        "com.linkedin.android",
        "xyz.blueskyweb.app",
        "org.joinmastodon.android",
        "com.keylesspalace.tusky",
        "com.reddit.frontpage",
        "com.facebook.katana",
        "com.facebook.lite",
        // Phone / Visual Voicemail
        "com.google.android.dialer",
        "com.android.dialer",
        "com.samsung.android.dialer",
        "com.hihonor.contacts",
        "com.huawei.contacts",
        "com.orange.vvm",
        "com.sfr.android.vvm",
        "fr.bouyguestelecom.vvm"
    )

    private val MESSAGING_KEYWORDS = listOf(
        "sms", "mms", "messaging", "messenger", "whatsapp", "telegram",
        "signal", "molly", "outlook", "gmail", "thunderbird", "protonmail",
        "fairemail", "tutanota", "bluemail", "aquamail", "email", "mail.",
        ".mail", "discord", "slack", "teams", "viber", "threema", "olvid",
        "simplex", "beeper", "deltachat", "wechat", "kakao", "zalo",
        "snapchat", "instagram", "twitter", "linkedin", "bluesky",
        "mastodon", "voicemail", "vvm", "messagerie", "chat"
    )

    fun currentFilter(): Int = activeFilter

    fun filterCount(): Int = FILTER_BASE_LABELS.size

    fun isTouchInHorizontalStrip(rawX: Float, rawY: Float): Boolean {
        val strips = listOfNotNull(chipScrollRef, msgStripScrollRef)
        val loc = IntArray(2)
        for (v in strips) {
            if (v.visibility != View.VISIBLE || !v.isShown) continue
            v.getLocationOnScreen(loc)
            if (rawX >= loc[0] && rawX <= loc[0] + v.width &&
                rawY >= loc[1] && rawY <= loc[1] + v.height
            ) {
                return true
            }
        }
        return false
    }

    fun isTouchInHeader(rawX: Float, rawY: Float): Boolean {
        val v = headerViewRef ?: return false
        if (v.visibility != View.VISIBLE || !v.isShown) return false
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        return rawX >= loc[0] && rawX <= loc[0] + v.width &&
            rawY >= loc[1] && rawY <= loc[1] + v.height
    }

    fun stepFilter(
        ctx: Context,
        container: FrameLayout,
        delta: Int,
        palette: Palette,
        allApps: List<AppItem>,
        recentApps: List<AppItem>,
        hasNotifAccess: Boolean,
        onOpenApp: (AppItem) -> Unit,
        onOpenCalendar: () -> Unit,
        onExitToHome: (direction: Int) -> Unit
    ) {
        val target = activeFilter + delta
        if (target < 0) {
            onExitToHome(-1)
            return
        }
        if (target >= FILTER_BASE_LABELS.size) {
            onExitToHome(1)
            return
        }
        activeFilter = target
        selectedMsgPackage = null
        renderInto(
            ctx = ctx,
            container = container,
            palette = palette,
            allApps = allApps,
            recentApps = recentApps,
            hasNotifAccess = hasNotifAccess,
            onOpenApp = onOpenApp,
            onOpenCalendar = onOpenCalendar,
            animateDirection = delta
        )
    }

    fun resetFilterToDefault() {
        activeFilter = FILTER_ALL
        selectedMsgPackage = null
    }

    fun detectMessagingPackages(ctx: Context): Set<String> {
        val pkgs = LinkedHashSet<String>(KNOWN_MESSAGING_PACKAGES)
        try {
            Telephony.Sms.getDefaultSmsPackage(ctx)?.takeIf { it.isNotBlank() }?.let { pkgs.add(it) }
        } catch (_: Exception) {}

        val pm = ctx.packageManager
        val probes = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_SENDTO, Uri.parse("sms:")),
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        )
        for (intent in probes) {
            try {
                pm.queryIntentActivities(intent, 0).forEach { ri ->
                    ri.activityInfo?.packageName?.let { pkgs.add(it) }
                }
            } catch (_: Exception) {}
        }
        return pkgs
    }

    private fun isMessagingApp(pkg: String, label: String, knownSet: Set<String>): Boolean {
        if (pkg in knownSet) return true
        val hayPkg = pkg.lowercase(Locale.ROOT)
        val hayLbl = label.lowercase(Locale.ROOT)
        return MESSAGING_KEYWORDS.any { kw -> hayPkg.contains(kw) || hayLbl.contains(kw) }
    }

    private fun getInstalledMessagingApps(
        ctx: Context,
        allApps: List<AppItem>,
        knownSet: Set<String>,
        notifs: List<LiveNotifItem>
    ): List<AppItem> {
        val activeMsgPkgs = notifs.filter { it.isMessaging }.map { it.packageName }.toSet()
        val seenKeys = HashSet<String>()
        val result = mutableListOf<AppItem>()
        for (app in allApps) {
            if (app.packageName == ctx.packageName) continue
            if (isMessagingApp(app.packageName, app.label, knownSet) || app.packageName in activeMsgPkgs) {
                val key = "${app.packageName}#${app.userSerial}"
                if (seenKeys.add(key)) {
                    result.add(app)
                }
            }
        }
        return result.sortedWith(
            compareByDescending<AppItem> { app -> notifs.count { it.packageName == app.packageName } }
                .thenBy { app -> AlphabetHelper.normalizeForSearch(app.label) }
        )
    }

    fun renderInto(
        ctx: Context,
        container: FrameLayout,
        palette: Palette,
        allApps: List<AppItem>,
        recentApps: List<AppItem>,
        hasNotifAccess: Boolean,
        onOpenApp: (AppItem) -> Unit,
        onOpenCalendar: () -> Unit,
        animateDirection: Int = 0
    ) {
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val bordered = !palette.flatUi || palette.isEInkMax
        val strokeW = palette.strokeWidthPx.coerceAtLeast(1)

        // Build base skeleton once if missing, otherwise reuse smoothly
        val existingRoot = container.getChildAt(0) as? LinearLayout
        val contentCol: LinearLayout
        if (existingRoot == null || existingRoot.tag != "hub_v63") {
            container.removeAllViews()
            chipViews.clear()
            msgStripScrollRef = null

            val root = LinearLayout(ctx).apply {
                tag = "hub_v63"
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(px(14), px(10), px(14), px(4))
            }

            // Clean Header (NO "Fermer" button — swipe or dock navigates dynamically!)
            val header = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(2), px(2), px(2), px(6))
            }
            val titleTv = TextView(ctx).apply {
                text = "HUB"
                typeface = palette.typefaceBold
                setTextColor(palette.textPrimary)
                textSize = 20f * palette.fontScale.coerceAtMost(1.2f)
                letterSpacing = 0.08f
                setOnClickListener {
                    renderInto(ctx, container, palette, allApps, recentApps, hasNotifAccess, onOpenApp, onOpenCalendar, 0)
                }
            }
            header.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val badge = TextView(ctx).apply {
                tag = "hub_badge"
                typeface = palette.typefaceBold
                textSize = 11.5f * palette.fontScale.coerceAtMost(1.1f)
                setSingleLine(true)
                maxLines = 1
                setPadding(px(10), px(5), px(10), px(5))
                setOnClickListener {
                    renderInto(ctx, container, palette, allApps, recentApps, hasNotifAccess, onOpenApp, onOpenCalendar, 0)
                }
            }
            countBadgeRef = badge
            header.addView(badge)
            headerViewRef = header
            root.addView(header)

            // Horizontally scrollable filter chips (prevents "Agend / a" line wrap!)
            val chipScroll = HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
                isFillViewport = false
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            }
            val chipRow = LinearLayout(ctx).apply {
                tag = "hub_chip_row"
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, px(4), 0, px(8))
            }
            FILTER_BASE_LABELS.forEachIndexed { idx, lbl ->
                val chip = TextView(ctx).apply {
                    text = lbl
                    typeface = palette.typefaceBold
                    textSize = 12f * palette.fontScale.coerceAtMost(1.12f)
                    setSingleLine(true)
                    maxLines = 1
                    ellipsize = null
                    setPadding(px(12), px(7), px(12), px(7))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = px(6) }
                    setOnClickListener {
                        if (activeFilter != idx) {
                            val dir = if (idx > activeFilter) 1 else -1
                            activeFilter = idx
                            selectedMsgPackage = null
                            renderInto(ctx, container, palette, allApps, recentApps, hasNotifAccess, onOpenApp, onOpenCalendar, dir)
                        }
                    }
                }
                chipViews.add(chip)
                chipRow.addView(chip)
            }
            chipScroll.addView(chipRow)
            chipScrollRef = chipScroll
            root.addView(chipScroll)

            contentCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, px(2), 0, px(12))
            }
            contentColRef = contentCol

            val scroll = ScrollView(ctx).apply {
                isFillViewport = true
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                addView(contentCol)
            }
            contentScrollRef = scroll
            root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

            container.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        } else {
            contentCol = contentColRef ?: return
            (existingRoot.getChildAt(0) as? LinearLayout)?.let { hdr ->
                (hdr.getChildAt(0) as? TextView)?.apply {
                    typeface = palette.typefaceBold
                    setTextColor(palette.textPrimary)
                    textSize = 20f * palette.fontScale.coerceAtMost(1.2f)
                }
            }
        }

        // Gather live data
        val notifs = MediaNotificationListener.getSnapshot()
        val knownMsgPkgs = detectMessagingPackages(ctx)
        val msgApps = getInstalledMessagingApps(ctx, allApps, knownMsgPkgs, notifs)
        val msgAppPkgSet = msgApps.map { it.packageName }.toSet()
        val msgNotifs = notifs.filter { n ->
            n.isMessaging || n.packageName in msgAppPkgSet || isMessagingApp(n.packageName, n.appLabel, knownMsgPkgs)
        }
        val upcomingEvents = CalendarRepository.loadUpcomingEvents(ctx, 12)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

        // Update header badge (tappable live refresh)
        countBadgeRef?.apply {
            val total = notifs.size
            text = if (total > 0) "$total alerte${if (total > 1) "s" else ""} · ↻" else "Calme · ↻"
            setTextColor(if (total > 0) palette.accent else palette.textSecondary)
            typeface = palette.typefaceBold
            background = GradientDrawable().apply {
                cornerRadius = 10 * d
                setColor(palette.surface)
                if (bordered) setStroke(strokeW, palette.border)
            }
        }

        // Update chip texts (single-line + live counts) & colors
        val chipLabels = listOf(
            if (notifs.isNotEmpty()) "Tout (${notifs.size})" else "Tout",
            if (msgNotifs.isNotEmpty()) "Messages (${msgNotifs.size})" else "Messages",
            if (recentApps.isNotEmpty()) "Récents (${recentApps.size})" else "Récents",
            if (upcomingEvents.isNotEmpty()) "Agenda (${upcomingEvents.size})" else "Agenda"
        )
        chipViews.forEachIndexed { idx, tv ->
            val active = idx == activeFilter
            tv.text = chipLabels.getOrElse(idx) { FILTER_BASE_LABELS[idx] }
            tv.typeface = palette.typefaceBold
            tv.textSize = 12f * palette.fontScale.coerceAtMost(1.12f)
            tv.setTextColor(if (active) palette.accentText else palette.textSecondary)
            tv.background = GradientDrawable().apply {
                cornerRadius = 14 * d
                setColor(if (active) palette.accent else palette.surface)
                if (!active && bordered) setStroke(strokeW, palette.border)
            }
        }

        // Keep active chip scrolled into view
        chipScrollRef?.post {
            val activeChip = chipViews.getOrNull(activeFilter) ?: return@post
            val sv = chipScrollRef ?: return@post
            val targetX = (activeChip.left - px(24)).coerceAtLeast(0)
            sv.smoothScrollTo(targetX, 0)
        }

        // Helper builders
        fun makeCard(
            title: String,
            subtitle: String,
            meta: String,
            appIcon: android.graphics.drawable.Drawable? = null,
            badgeCount: Int = 0,
            highlight: Boolean = false,
            onClick: () -> Unit
        ): LinearLayout {
            return LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(12), px(10), px(12), px(10))
                background = GradientDrawable().apply {
                    cornerRadius = 12 * d
                    setColor(palette.surface)
                    if (highlight) {
                        setStroke((strokeW + 1).coerceAtLeast(2), palette.accent)
                    } else if (bordered) {
                        setStroke(strokeW, palette.border)
                    }
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = px(8) }

                val topLine = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                if (appIcon != null) {
                    topLine.addView(ImageView(ctx).apply {
                        setImageDrawable(appIcon.constantState?.newDrawable()?.mutate() ?: appIcon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }, LinearLayout.LayoutParams(px(22), px(22)).apply { marginEnd = px(8) })
                }
                topLine.addView(TextView(ctx).apply {
                    text = title
                    typeface = palette.typefaceBold
                    setTextColor(palette.textPrimary)
                    textSize = 14f * palette.fontScale.coerceAtMost(1.15f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                if (badgeCount > 1) {
                    topLine.addView(TextView(ctx).apply {
                        text = "$badgeCount"
                        typeface = palette.typefaceBold
                        setTextColor(palette.accentText)
                        textSize = 10.5f
                        setPadding(px(6), px(2), px(6), px(2))
                        background = GradientDrawable().apply {
                            cornerRadius = 9 * d
                            setColor(palette.accent)
                        }
                    }, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = px(6) })
                }
                if (meta.isNotBlank()) {
                    topLine.addView(TextView(ctx).apply {
                        text = meta
                        typeface = palette.typeface
                        setTextColor(palette.accent)
                        textSize = 11f * palette.fontScale.coerceAtMost(1.1f)
                        setSingleLine(true)
                    })
                }
                addView(topLine)
                if (subtitle.isNotBlank()) {
                    addView(TextView(ctx).apply {
                        text = subtitle
                        typeface = palette.typeface
                        setTextColor(palette.textSecondary)
                        textSize = 12.5f * palette.fontScale.coerceAtMost(1.15f)
                        maxLines = 3
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, px(4), 0, 0)
                    })
                }
                setOnClickListener { onClick() }
            }
        }

        fun makeSectionLabel(txt: String): TextView = TextView(ctx).apply {
            text = txt
            typeface = palette.typefaceBold
            setTextColor(palette.accent)
            textSize = 11f * palette.fontScale.coerceAtMost(1.1f)
            letterSpacing = 0.06f
            setPadding(px(2), px(6), px(2), px(6))
        }

        fun openNotif(n: LiveNotifItem) {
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
        }

        fun iconForPkg(pkg: String): android.graphics.drawable.Drawable? {
            return allApps.firstOrNull { it.packageName == pkg }?.icon ?: try {
                ctx.packageManager.getApplicationIcon(pkg)
            } catch (_: Exception) {
                null
            }
        }

        // Populate body content
        msgStripScrollRef = null
        contentCol.removeAllViews()

        if (!hasNotifAccess && (activeFilter == FILTER_ALL || activeFilter == FILTER_MESSAGES)) {
            contentCol.addView(makeCard(
                title = "Activer l'accès aux notifications",
                subtitle = "Indispensable pour centraliser SMS, emails et messageries en direct dans le Hub et les Active Frames.",
                meta = "Autoriser →",
                highlight = true
            ) {
                try {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (_: Exception) {}
            })
        }

        // Messaging apps horizontal quick-launch strip on Messages view
        if (activeFilter == FILTER_MESSAGES && msgApps.isNotEmpty()) {
            contentCol.addView(makeSectionLabel("APPLICATIONS DE MESSAGERIE (${msgApps.size}) · appui long = filtrer"))
            val msgScroll = HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            }
            val msgRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, px(2), 0, px(10))
            }
            for (app in msgApps) {
                val unread = notifs.count { it.packageName == app.packageName }
                val isFiltered = selectedMsgPackage == app.packageName
                val tile = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(px(8), px(8), px(8), px(7))
                    background = GradientDrawable().apply {
                        cornerRadius = 12 * d
                        setColor(if (isFiltered) palette.accent else palette.surface)
                        if (isFiltered) {
                            setStroke(strokeW, palette.accent)
                        } else if (unread > 0) {
                            setStroke((strokeW + 1).coerceAtLeast(2), palette.accent)
                        } else if (bordered) {
                            setStroke(strokeW, palette.border)
                        }
                    }
                    layoutParams = LinearLayout.LayoutParams(px(74), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = px(8)
                    }

                    val iconFrame = FrameLayout(ctx)
                    iconFrame.addView(ImageView(ctx).apply {
                        setImageDrawable(app.icon?.constantState?.newDrawable()?.mutate() ?: app.icon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }, FrameLayout.LayoutParams(px(34), px(34), Gravity.CENTER))
                    if (unread > 0) {
                        iconFrame.addView(TextView(ctx).apply {
                            text = if (unread > 9) "9+" else "$unread"
                            typeface = palette.typefaceBold
                            textSize = 9.5f
                            gravity = Gravity.CENTER
                            setTextColor(if (isFiltered) palette.accent else palette.accentText)
                            background = GradientDrawable().apply {
                                cornerRadius = 10 * d
                                setColor(if (isFiltered) palette.accentText else palette.accent)
                            }
                            setPadding(px(4), px(1), px(4), px(1))
                        }, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP or Gravity.END
                        ))
                    }
                    addView(iconFrame, LinearLayout.LayoutParams(px(44), px(36)))
                    addView(TextView(ctx).apply {
                        text = app.label
                        typeface = if (unread > 0 || isFiltered) palette.typefaceBold else palette.typeface
                        setTextColor(if (isFiltered) palette.accentText else palette.textPrimary)
                        textSize = 10.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER
                        setPadding(0, px(4), 0, 0)
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

                    setOnClickListener { onOpenApp(app) }
                    setOnLongClickListener {
                        selectedMsgPackage = if (selectedMsgPackage == app.packageName) null else app.packageName
                        renderInto(ctx, container, palette, allApps, recentApps, hasNotifAccess, onOpenApp, onOpenCalendar, 0)
                        true
                    }
                }
                msgRow.addView(tile)
            }
            msgScroll.addView(msgRow)
            msgStripScrollRef = msgScroll
            contentCol.addView(msgScroll)

            selectedMsgPackage?.let { fPkg ->
                val fLabel = msgApps.firstOrNull { it.packageName == fPkg }?.label ?: fPkg
                contentCol.addView(TextView(ctx).apply {
                    text = "Filtre actif : $fLabel · toucher pour tout afficher"
                    typeface = palette.typefaceBold
                    setTextColor(palette.accent)
                    textSize = 11.5f
                    setPadding(px(4), 0, px(4), px(8))
                    setOnClickListener {
                        selectedMsgPackage = null
                        renderInto(ctx, container, palette, allApps, recentApps, hasNotifAccess, onOpenApp, onOpenCalendar, 0)
                    }
                })
            }
        }

        // View-specific body
        when (activeFilter) {
            FILTER_ALL -> {
                if (upcomingEvents.isNotEmpty()) {
                    val ev = upcomingEvents.first()
                    contentCol.addView(makeCard(
                        title = "📅 ${ev.title}",
                        subtitle = CalendarRepository.formatUpcomingEvent(ev),
                        meta = "Agenda"
                    ) { onOpenCalendar() })
                }
                if (notifs.isNotEmpty()) {
                    contentCol.addView(makeSectionLabel("NOTIFICATIONS EN DIRECT"))
                    for (n in notifs.take(25)) {
                        val sub = listOf(n.title, n.text).filter { it.isNotBlank() }.joinToString(" — ")
                        val cnt = notifs.count { it.packageName == n.packageName }
                        contentCol.addView(makeCard(
                            title = n.appLabel,
                            subtitle = sub,
                            meta = timeFmt.format(Date(n.postTime)),
                            appIcon = iconForPkg(n.packageName),
                            badgeCount = cnt
                        ) { openNotif(n) })
                    }
                } else if (hasNotifAccess) {
                    contentCol.addView(makeCard("Boîte calme", "Aucune notification active pour le moment.", "") {})
                }
                if (recentApps.isNotEmpty()) {
                    contentCol.addView(makeSectionLabel("APPLIS RÉCENTES"))
                    for (app in recentApps.take(5)) {
                        val live = MediaNotificationListener.latestForPackage(app.packageName)
                        val sub = live?.let { listOf(it.title, it.text).filter { s -> s.isNotBlank() }.joinToString(" — ") }
                            ?: "Ouvrir l'application"
                        contentCol.addView(makeCard(
                            title = app.label,
                            subtitle = sub,
                            meta = if (live != null) "Actif" else "Récent",
                            appIcon = app.icon
                        ) { onOpenApp(app) })
                    }
                }
            }

            FILTER_MESSAGES -> {
                val filtered = selectedMsgPackage?.let { fPkg ->
                    msgNotifs.filter { it.packageName == fPkg }
                } ?: msgNotifs

                contentCol.addView(makeSectionLabel("CONVERSATIONS & EMAILS"))
                if (filtered.isEmpty()) {
                    val emptyMsg = if (selectedMsgPackage != null) {
                        "Aucune notification active pour cette application."
                    } else if (hasNotifAccess) {
                        "Aucune notification de messagerie active. Toutes vos applis (${msgApps.size}) sont accessibles juste au-dessus."
                    } else {
                        "Activez l'accès aux notifications pour afficher vos messages ici."
                    }
                    contentCol.addView(makeCard("Boîte calme", emptyMsg, "") {})
                } else {
                    for (n in filtered.take(35)) {
                        val sub = listOf(n.title, n.text).filter { it.isNotBlank() }.joinToString(" — ")
                        val cnt = msgNotifs.count { it.packageName == n.packageName }
                        contentCol.addView(makeCard(
                            title = n.appLabel,
                            subtitle = sub,
                            meta = timeFmt.format(Date(n.postTime)),
                            appIcon = iconForPkg(n.packageName),
                            badgeCount = cnt
                        ) { openNotif(n) })
                    }
                }
            }

            FILTER_RECENTS -> {
                if (recentApps.isEmpty()) {
                    contentCol.addView(makeCard("Récents", "Aucune application récente enregistrée.", "") {})
                } else {
                    contentCol.addView(makeSectionLabel("ACTIVE FRAMES & RÉCENTS"))
                    for (app in recentApps.take(12)) {
                        val live = MediaNotificationListener.latestForPackage(app.packageName)
                        val cnt = MediaNotificationListener.countForPackage(app.packageName)
                        val sub = live?.let { listOf(it.title, it.text).filter { s -> s.isNotBlank() }.joinToString(" — ") }
                            ?: "Ouvrir l'application"
                        contentCol.addView(makeCard(
                            title = app.label,
                            subtitle = sub,
                            meta = if (live != null) "Actif" else "Récent",
                            appIcon = app.icon,
                            badgeCount = cnt
                        ) { onOpenApp(app) })
                    }
                }
            }

            FILTER_AGENDA -> {
                if (!CalendarRepository.hasPermission(ctx)) {
                    contentCol.addView(makeCard(
                        title = "📅 Autoriser l'accès à l'agenda",
                        subtitle = "Ouvrez l'agenda ou accordez la permission dans Android pour afficher vos prochains événements.",
                        meta = "Agenda →"
                    ) { onOpenCalendar() })
                } else if (upcomingEvents.isEmpty()) {
                    contentCol.addView(makeCard(
                        title = "Agenda libre",
                        subtitle = "Aucun événement à venir dans les 14 prochains jours.",
                        meta = "Ouvrir →"
                    ) { onOpenCalendar() })
                } else {
                    contentCol.addView(makeSectionLabel("PROCHAINS ÉVÉNEMENTS (14 JOURS)"))
                    for (ev in upcomingEvents) {
                        contentCol.addView(makeCard(
                            title = "📅 ${ev.title}",
                            subtitle = CalendarRepository.formatUpcomingEvent(ev),
                            meta = "Agenda"
                        ) { onOpenCalendar() })
                    }
                }
            }
        }

        // Scroll back to top on view switch + smooth directional slide (disabled on E-Ink Max)
        if (animateDirection != 0) {
            contentScrollRef?.scrollTo(0, 0)
            if (!palette.isEInkMax) {
                val shift = (if (animateDirection > 0) 1f else -1f) * px(56)
                contentCol.animate().cancel()
                contentCol.translationX = shift
                contentCol.alpha = 0.35f
                contentCol.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(190L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                contentCol.translationX = 0f
                contentCol.alpha = 1f
            }
        }
    }
}
