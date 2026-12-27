package org.einklauncher.home

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.provider.Telephony
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * BlackBerry Hub / Centre Ripe inspired Hub:
 *  - Chronological date-grouped feed with unread blue/accent dots & "Développer"
 *  - Top bar with account selector chevron ⌄ + mark-all-read button
 *  - Bottom action bar: ≡ drawer, Rédiger (compose picker), Rechercher (inline), ⋮ menu
 *  - Sliding left side drawer with Centre / Notifications / Messages / all installed
 *    messaging & email apps (with unread counts) / Météo / Agenda / E-mail / Paramètres
 */
object HubOverlay {

    private const val ACCT_ALL = "acct:all"
    private var unreadOnly = false
    private const val ACCT_NOTIFS = "acct:notifs"
    private const val ACCT_MESSAGES = "acct:messages"
    private const val ACCT_EMAIL = "acct:email"
    private const val ACCT_WEATHER = "acct:weather"
    private const val ACCT_AGENDA = "acct:agenda"
    private const val ACCT_APP_PREFIX = "app:"

    private var activeAccount: String = ACCT_ALL
    private var drawerOpen: Boolean = false
    private var searchOpen: Boolean = false
    private var searchQuery: String = ""
    private val expandedKeys = HashSet<String>()

    private var drawerPanelRef: LinearLayout? = null
    private var drawerScrimRef: View? = null
    private var feedScrollRef: ScrollView? = null
    private var searchInputRef: EditText? = null
    private var lastRenderCtx: Context? = null
    private var lastRenderContainer: FrameLayout? = null

    private val KNOWN_EMAIL_PACKAGES = setOf(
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
        "com.tcl.email"
    )

    private val KNOWN_MESSAGING_PACKAGES = KNOWN_EMAIL_PACKAGES + setOf(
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
        // IM & Encrypted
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
        // Social DM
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

    private val EMAIL_KEYWORDS = listOf("gmail", "outlook", "thunderbird", "protonmail", "fairemail", "tutanota", "bluemail", "aquamail", "email", "mail.", ".mail", "k9", "fastmail", "infomaniak", "laposte", "zimbra")
    private val MESSAGING_KEYWORDS = EMAIL_KEYWORDS + listOf(
        "sms", "mms", "messaging", "messenger", "whatsapp", "telegram",
        "signal", "molly", "discord", "slack", "teams", "viber", "threema",
        "olvid", "simplex", "beeper", "deltachat", "wechat", "kakao", "zalo",
        "snapchat", "instagram", "twitter", "linkedin", "bluesky",
        "mastodon", "reddit", "voicemail", "vvm", "messagerie", "chat"
    )

    fun isDrawerOpen(): Boolean = drawerOpen

    fun closeDrawer(palette: Palette? = null) {
        drawerOpen = false
        val panel = drawerPanelRef
        val scrim = drawerScrimRef
        if (panel == null || scrim == null) return
        if (palette?.isEInkMax == true) {
            panel.visibility = View.GONE
            scrim.visibility = View.GONE
            panel.translationX = 0f
        } else {
            val w = (panel.width.takeIf { it > 0 } ?: 800).toFloat()
            panel.animate().translationX(-w).setDuration(170L).setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    panel.visibility = View.GONE
                    panel.translationX = 0f
                }.start()
            scrim.animate().alpha(0f).setDuration(150L).withEndAction {
                scrim.visibility = View.GONE
                scrim.alpha = 1f
            }.start()
        }
    }

    fun openDrawer(palette: Palette? = null) {
        drawerOpen = true
        val panel = drawerPanelRef ?: return
        val scrim = drawerScrimRef ?: return
        scrim.visibility = View.VISIBLE
        panel.visibility = View.VISIBLE
        if (palette?.isEInkMax == true) {
            scrim.alpha = 1f
            panel.translationX = 0f
        } else {
            scrim.alpha = 0f
            scrim.animate().alpha(1f).setDuration(150L).start()
            val w = (panel.width.takeIf { it > 0 } ?: 800).toFloat()
            panel.translationX = -w
            panel.animate().translationX(0f).setDuration(190L).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    fun toggleDrawer(palette: Palette? = null) {
        if (drawerOpen) closeDrawer(palette) else openDrawer(palette)
    }

    fun resetFilterToDefault() {
        activeAccount = ACCT_ALL
        drawerOpen = false
        searchOpen = false
        searchQuery = ""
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

    fun detectEmailPackages(ctx: Context): Set<String> {
        val pkgs = LinkedHashSet<String>(KNOWN_EMAIL_PACKAGES)
        val pm = ctx.packageManager
        val probes = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL),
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

    fun resolveDefaultSmsApp(ctx: Context, allApps: List<AppItem>): AppItem? {
        val defaultPkg = try { Telephony.Sms.getDefaultSmsPackage(ctx) } catch (_: Exception) { null }
        if (!defaultPkg.isNullOrBlank()) {
            allApps.firstOrNull { it.packageName == defaultPkg }?.let { return it }
        }
        val preferred = listOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.hihonor.mms",
            "com.huawei.mms",
            "com.tcl.mms",
            "com.tct.mms",
            "com.android.messaging",
            "com.android.mms"
        )
        for (p in preferred) {
            allApps.firstOrNull { it.packageName == p }?.let { return it }
        }
        return allApps.firstOrNull { it.label.equals("Messages", ignoreCase = true) }
    }

    private fun resolveDefaultEmailApp(ctx: Context, installedEmailApps: List<AppItem>): AppItem? {
        if (installedEmailApps.isEmpty()) return null
        val mailtoIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        val resolved = try {
            ctx.packageManager.resolveActivity(mailtoIntent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (_: Exception) { null }
        val defPkg = resolved?.activityInfo?.packageName
        if (!defPkg.isNullOrBlank() && defPkg != "android") {
            installedEmailApps.firstOrNull { it.packageName == defPkg }?.let { return it }
        }
        val preferred = listOf(
            "com.google.android.gm",
            "com.microsoft.office.outlook",
            "net.thunderbird.android",
            "ch.protonmail.android",
            "eu.faircode.email"
        )
        for (p in preferred) {
            installedEmailApps.firstOrNull { it.packageName == p }?.let { return it }
        }
        return installedEmailApps.first()
    }

    private fun isEmailApp(pkg: String, label: String, knownEmail: Set<String>): Boolean {
        if (pkg in knownEmail) return true
        val hp = pkg.lowercase(Locale.ROOT)
        val hl = label.lowercase(Locale.ROOT)
        return EMAIL_KEYWORDS.any { hp.contains(it) || hl.contains(it) }
    }

    private fun isMessagingApp(pkg: String, label: String, knownMsg: Set<String>): Boolean {
        if (pkg in knownMsg) return true
        val hp = pkg.lowercase(Locale.ROOT)
        val hl = label.lowercase(Locale.ROOT)
        return MESSAGING_KEYWORDS.any { hp.contains(it) || hl.contains(it) }
    }

    private fun isSmsOrImNotif(n: LiveNotifItem, emailSet: Set<String>, msgSet: Set<String>): Boolean {
        if (n.packageName in emailSet) return false
        return n.isMessaging || n.packageName in msgSet
    }

    var headerHeight = 0

    private fun dayHeaderLabel(postTime: Long): String {
        val nowCal = Calendar.getInstance()
        val msgCal = Calendar.getInstance().apply { timeInMillis = postTime }
        val fmt = SimpleDateFormat("EEEE d MMMM yyyy", Locale.getDefault())
        val raw = fmt.format(Date(postTime))
        return when {
            nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR) -> "Aujourd’hui"
            nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.DAY_OF_YEAR) - msgCal.get(Calendar.DAY_OF_YEAR) == 1 -> "hier · $raw"
            else -> raw
        }
    }

    private fun formatShortTime(postTime: Long): String {
        val nowCal = Calendar.getInstance()
        val msgCal = Calendar.getInstance().apply { timeInMillis = postTime }
        return if (nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR)
        ) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(postTime))
        } else {
            SimpleDateFormat("d/MM", Locale.getDefault()).format(Date(postTime))
        }
    }

    fun renderInto(
        ctx: Context,
        container: FrameLayout,
        basePalette: Palette,
        allApps: List<AppItem>,
        recentApps: List<AppItem>,
        hasNotifAccess: Boolean,
        onOpenApp: (AppItem) -> Unit,
        onOpenCalendar: () -> Unit,
        onOpenSettings: () -> Unit,
        onOpenWeather: () -> Unit,
        animateDirection: Int = 0,
        topInsetPx: Int = 0,
        textScale: Float = 1.0f,
        spacingFactor: Float = 1.0f
    ) {
        lastRenderCtx = ctx
        lastRenderContainer = container
        val palette = basePalette
        val grayFilter = if (palette.isEInkMax)
            android.graphics.ColorMatrixColorFilter(
                android.graphics.ColorMatrix().apply { setSaturation(0f) }) else null
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val strokeW = palette.strokeWidthPx.coerceAtLeast(1)
        val dividerCol = ColorUtils.setAlphaComponent(palette.border, if (palette.isEInkMax) 255 else 120)

        // Gather live data
        if (MediaNotificationListener.getSnapshot().isEmpty()) MediaNotificationListener.reload()
        val notifs = MediaNotificationListener.getSnapshot()
        val knownMsgPkgs = detectMessagingPackages(ctx)
        val knownEmailPkgs = detectEmailPackages(ctx)

        val installedMsgApps = allApps
            .filter { it.packageName != ctx.packageName && isMessagingApp(it.packageName, it.label, knownMsgPkgs) }
            .distinctBy { "${it.packageName}#${it.userSerial}" }
        val installedEmailApps = installedMsgApps.filter { isEmailApp(it.packageName, it.label, knownEmailPkgs) }
        val emailPkgSet = installedEmailApps.map { it.packageName }.toSet()
        val msgPkgSet = installedMsgApps.map { it.packageName }.toSet()

        val emailNotifs = notifs.filter { it.packageName in emailPkgSet || isEmailApp(it.packageName, it.appLabel, knownEmailPkgs) }
        val msgNotifs = notifs.filter { isSmsOrImNotif(it, emailPkgSet, msgPkgSet) || it.category == "msg" || it.category == "call" }
        val appAlertNotifs = notifs.filter { n ->
            n !in emailNotifs && n !in msgNotifs
        }

        // Dynamic account list for side drawer (matching 11846.png!)
        val defaultSmsApp = resolveDefaultSmsApp(ctx, allApps)
        val defaultEmailApp = resolveDefaultEmailApp(ctx, installedEmailApps)
        val defaultSmsPkg = defaultSmsApp?.packageName

        val activeNotifPkgs = notifs.map { it.packageName }.distinct()
        val drawerAppAccounts = activeNotifPkgs
            .filter { it != ctx.packageName && it !in emailPkgSet && it != defaultSmsPkg }
            .mapNotNull { pkg ->
                val app = allApps.firstOrNull { it.packageName == pkg }
                val unread = MediaNotificationListener.unreadCountForPackage(ctx, pkg)
                val total = notifs.count { it.packageName == pkg }
                if (app != null && total > 0) {
                    Triple(app, unread, total)
                } else null
            }
            .sortedWith(
                compareByDescending<Triple<AppItem, Int, Int>> { it.second }
                    .thenByDescending { it.third }
                    .thenBy { AlphabetHelper.normalizeForSearch(it.first.label) }
            )
            .take(40)

        val upcomingEvents = CalendarRepository.loadUpcomingEvents(ctx, 14)
        val cachedWeather = PrefsManager.loadCachedWeather(ctx)

        val currentTitle = when {
            activeAccount == ACCT_ALL -> ""
            activeAccount == ACCT_NOTIFS -> "Notifications"
            activeAccount == ACCT_MESSAGES -> "Messages"
            activeAccount == ACCT_EMAIL -> "E-mail"
            activeAccount == ACCT_WEATHER -> "Météo"
            activeAccount == ACCT_AGENDA -> "Agenda"
            activeAccount.startsWith(ACCT_APP_PREFIX) -> {
                val pkg = activeAccount.removePrefix(ACCT_APP_PREFIX)
                allApps.firstOrNull { it.packageName == pkg }?.label
                    ?: notifs.firstOrNull { it.packageName == pkg }?.appLabel
                    ?: pkg.substringAfterLast('.')
            }
            else -> ""
        }

        val currentFeedItems = when {
            activeAccount == ACCT_ALL -> notifs
            activeAccount == ACCT_NOTIFS -> appAlertNotifs
            activeAccount == ACCT_MESSAGES -> msgNotifs
            activeAccount == ACCT_EMAIL -> emailNotifs
            activeAccount.startsWith(ACCT_APP_PREFIX) -> {
                val pkg = activeAccount.removePrefix(ACCT_APP_PREFIX)
                notifs.filter { it.packageName == pkg }
            }
            else -> emptyList()
        }

        val filteredItems = if (searchQuery.isBlank()) currentFeedItems else {
            val q = searchQuery.lowercase(Locale.getDefault())
            currentFeedItems.filter {
                it.appLabel.lowercase(Locale.getDefault()).contains(q) ||
                    it.title.lowercase(Locale.getDefault()).contains(q) ||
                    it.text.lowercase(Locale.getDefault()).contains(q)
            }
        }

        fun iconForPkg(pkg: String): android.graphics.drawable.Drawable? {
            return allApps.firstOrNull { it.packageName == pkg }?.icon ?: try {
                ctx.packageManager.getApplicationIcon(pkg)
            } catch (_: Exception) {
                null
            }
        }

        fun openNotif(n: LiveNotifItem) {
            MediaNotificationListener.markRead(ctx, n)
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

        fun openDefaultMessagesApp() {
            if (defaultSmsApp != null) {
                onOpenApp(defaultSmsApp)
                return
            }
            try {
                ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")))
            } catch (_: Exception) {
                try { ctx.startActivity(Intent(Intent.ACTION_DIAL)) } catch (_: Exception) {}
            }
        }

        fun openDefaultEmailApp() {
            if (defaultEmailApp != null) {
                onOpenApp(defaultEmailApp)
                return
            }
            try {
                ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")))
            } catch (_: Exception) {}
        }

        fun showComposePicker() {
            val dialog = android.app.Dialog(ctx)
            val sheet = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(16), px(18), px(16), px(18))
                background = GradientDrawable().apply { cornerRadius = 26 * d; setColor(palette.surface) }
            }
            fun label(value: String, size: Float, color: Int) = TextView(ctx).apply {
                text = value
                textSize = size
                setTextColor(color)
                setPadding(px(4), px(8), px(4), px(8))
            }
            sheet.addView(label("Rédiger", 28f, palette.textPrimary))
            val to = EditText(ctx).apply {
                hint = "À (nom, numéro ou e-mail)"
                setSingleLine(true)
                setTextColor(palette.textPrimary)
                setHintTextColor(palette.textMuted)
                setPadding(px(18), px(14), px(18), px(14))
                background = GradientDrawable().apply { cornerRadius = 16 * d; setColor(palette.bg) }
            }
            sheet.addView(to)

            // Autocomplétion depuis le répertoire : dès les premières lettres
            // (ou chiffres), proposer les contacts correspondants, numéro et e-mail.
            val suggestionsBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }
            sheet.addView(suggestionsBox)
            var recipientSuggestions: List<RecipientSuggestion> = emptyList()
            var suppressSuggestions = false
            fun renderSuggestions() {
                val query = to.text.toString().trim()
                suggestionsBox.removeAllViews()
                if (suppressSuggestions || query.isBlank()) {
                    suggestionsBox.visibility = View.GONE
                    return
                }
                if (!ContactsRepository.hasPermission(ctx)) {
                    suggestionsBox.visibility = View.VISIBLE
                    suggestionsBox.addView(TextView(ctx).apply {
                        text = "Autoriser l'accès aux Contacts pour les suggestions ›"
                        textSize = 15f
                        setTextColor(palette.accent)
                        setPadding(px(8), px(12), px(8), px(12))
                        setOnClickListener {
                            (ctx as? android.app.Activity)?.requestPermissions(
                                arrayOf(android.Manifest.permission.READ_CONTACTS), 1001
                            )
                        }
                    })
                    return
                }
                val matches = ContactsRepository.searchRecipients(recipientSuggestions, query)
                if (matches.isEmpty()) {
                    suggestionsBox.visibility = View.GONE
                    return
                }
                suggestionsBox.visibility = View.VISIBLE
                suggestionsBox.addView(label("CONTACTS", 13f, palette.textMuted))
                for (s in matches) {
                    val line = LinearLayout(ctx).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(px(8), px(8), px(8), px(8))
                        minimumHeight = px(48)
                        setOnClickListener {
                            suppressSuggestions = true
                            to.setText(s.value)
                            to.setSelection(to.text.length)
                            suppressSuggestions = false
                            suggestionsBox.visibility = View.GONE
                        }
                    }
                    line.addView(TextView(ctx).apply {
                        text = if (s.isEmail) "✉" else "☎"
                        textSize = 17f
                        gravity = Gravity.CENTER
                        setTextColor(palette.accent)
                    }, LinearLayout.LayoutParams(px(34), px(34)).apply { marginEnd = px(10) })
                    val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                    texts.addView(TextView(ctx).apply {
                        text = s.name
                        textSize = 17f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(palette.textPrimary)
                    })
                    texts.addView(TextView(ctx).apply {
                        text = s.value
                        textSize = 13f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(palette.textSecondary)
                    })
                    line.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    suggestionsBox.addView(line)
                }
            }
            if (ContactsRepository.hasPermission(ctx)) {
                Thread {
                    val loaded = ContactsRepository.loadRecipientSuggestions(ctx)
                    sheet.post {
                        recipientSuggestions = loaded
                        renderSuggestions()
                    }
                }.start()
            }
            to.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { renderSuggestions() }
            })

            fun row(icon: android.graphics.drawable.Drawable?, glyph: String, title: String, sub: String?, action: () -> Unit) {
                val line = LinearLayout(ctx).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, px(3), 0, px(3))
                    minimumHeight = px(40)
                    setOnClickListener { dialog.dismiss(); action() }
                }
                val picture: View = if (icon != null) ImageView(ctx).apply {
                    colorFilter = grayFilter
                    setImageDrawable(icon.constantState?.newDrawable()?.mutate() ?: icon)
                } else TextView(ctx).apply {
                    text = glyph
                    textSize = 18f
                    gravity = Gravity.CENTER
                    setTextColor(palette.textPrimary)
                    background = GradientDrawable().apply { cornerRadius = 12 * d; setColor(palette.bg) }
                }
                if (PrefsManager.isShowAppIcons(ctx)) line.addView(picture, LinearLayout.LayoutParams(px(34), px(34)).apply { marginEnd = px(14) })
                val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                texts.addView(TextView(ctx).apply { text = title; textSize = 17f; maxLines = 1; setTextColor(palette.textPrimary) })
                if (sub != null) texts.addView(TextView(ctx).apply { text = sub; textSize = 13f; setTextColor(palette.textSecondary) })
                line.addView(texts)
                sheet.addView(line)
            }
            fun send(scheme: String) {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(scheme + Uri.encode(to.text.toString().trim(), "@,+"))))
                } catch (_: Exception) {}
            }
            val recent = notifs.filter { (it.isMessaging || it in emailNotifs) && it.title.isNotBlank() }
                .distinctBy { it.packageName + it.title }.take(5)
            if (recent.isNotEmpty()) {
                sheet.addView(label("REÇUS RÉCEMMENT", 13f, palette.textMuted))
                for (n in recent) row(iconForPkg(n.packageName), "", n.title, n.appLabel) { openNotif(n) }
            }
            sheet.addView(label("NOUVEAU", 13f, palette.textMuted))
            row(null, "💬", "SMS", null) { send("smsto:") }
            row(null, "✉", "E-mail", null) { send("mailto:") }
            for (app in installedMsgApps.sortedBy { AlphabetHelper.normalizeForSearch(it.label) }) {
                row(app.icon, "", app.label, null) { onOpenApp(app) }
            }
            dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            dialog.setContentView(ScrollView(ctx).apply { addView(sheet) })
            dialog.window?.apply {
                setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
                setGravity(Gravity.BOTTOM)
            }
            MenuDialogs.normalizeTree(sheet, palette)
            dialog.show()
            dialog.window?.setLayout(
                (ctx.resources.displayMetrics.widthPixels * 0.96f).toInt(),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        fun showEmailAppsPicker() {
            if (installedEmailApps.isEmpty()) {
                showComposePicker()
                return
            }
            val labels = installedEmailApps.map { it.label }.toTypedArray()
            MenuDialogs.show(ctx, palette, AlertDialog.Builder(ctx)
                .setTitle("Applications E-mail (${installedEmailApps.size})")
                .setItems(labels) { _, which ->
                    onOpenApp(installedEmailApps[which])
                }
                .setNegativeButton("Fermer", null))
        }

        fun refresh() {
            renderInto(
                ctx, container, basePalette, allApps, recentApps,
                hasNotifAccess, onOpenApp, onOpenCalendar, onOpenSettings, onOpenWeather,
                0, topInsetPx, 1.0f, PrefsManager.getHubSpacingFactor(ctx)
            )
        }

        val prevScrollY = feedScrollRef?.scrollY ?: 0
        container.removeAllViews()

        val rootFrame = FrameLayout(ctx).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }

        // ============================================================
        // LAYER 1: MAIN HUB FEED (matching 11845.png!)
        // ============================================================
        val mainCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Top Bar
        val topInset = topInsetPx.coerceAtLeast(0)
        val hubScale = palette.fontScale.coerceIn(0.75f, 1.45f)
        val sp = spacingFactor.coerceIn(0.55f, 1.5f)
        fun hpx(v: Int) = (px(v) * sp).toInt().coerceAtLeast(1)
        val topBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(14), (topInset + px(4)).coerceAtLeast(px(6)), px(14), hpx(6))
            setBackgroundColor(palette.bg)
        }
        val titleBtn = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { toggleDrawer(palette) }
        }
        titleBtn.addView(TextView(ctx).apply {
            text = currentTitle
            typeface = palette.typefaceBold
            setTextColor(palette.textPrimary)
            letterSpacing = palette.letterSpacingExtra
            textSize = TypeScale.PAGE_TITLE * palette.fontScale
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (headerHeight > 0) {
            titleBtn.visibility = View.INVISIBLE
            topBar.gravity = Gravity.TOP
            topBar.minimumHeight = headerHeight
            topBar.setPadding(px(14), px(6), px(14), 0)
            topBar.setBackgroundColor(Color.TRANSPARENT)
        }
        topBar.addView(titleBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val totalUnread = MediaNotificationListener.unreadCount(ctx, filteredItems)

        fun makeTopBtn(glyph: String, activeTint: Boolean = false, onClick: () -> Unit): TextView = TextView(ctx).apply {
            text = glyph
            typeface = palette.typefaceBold
            setTextColor(if (activeTint) palette.accentText else palette.textPrimary)
            textSize = TypeScale.CONTROL * palette.fontScale
            gravity = Gravity.CENTER
            minWidth = px(36)
            minHeight = px(34)
            setPadding(px(11), px(6), px(11), px(6))
            background = GradientDrawable().apply {
                cornerRadius = 16 * d
                setColor(if (activeTint) palette.accent else palette.surface)
                if ((!activeTint && !palette.flatUi) || palette.isEInkMax) setStroke(strokeW, palette.border)
            }
            setOnClickListener { onClick() }
        }

        // Top-right: Actualiser (↻) et Tout marquer comme lu (✓)
        topBar.addView(makeTopBtn("↻") { refresh() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = px(8)
        })
        topBar.addView(makeTopBtn("✓") {
            if (filteredItems.isNotEmpty()) {
                MediaNotificationListener.markAllRead(ctx, filteredItems)
            }
            refresh()
        })
        mainCol.addView(topBar)

        // Optional inline search bar
        if (searchOpen) {
            val searchRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(palette.surface)
                setPadding(px(12), px(4), px(8), px(4))
            }
            val et = EditText(ctx).apply {
                hint = "Rechercher dans le Wall…"
                setText(searchQuery)
                setSelection(text.length)
                setTextColor(palette.textPrimary)
                setHintTextColor(palette.textMuted)
                setSingleLine(true)
                background = null
                textSize = TypeScale.BODY * palette.fontScale
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        searchQuery = s?.toString().orEmpty()
                    }
                    override fun afterTextChanged(s: Editable?) {
                        // Debounce gently or direct re-render body would steal focus; keep manual clear/enter
                    }
                })
                setOnEditorActionListener { _, _, _ ->
                    refresh()
                    true
                }
            }
            searchInputRef = et
            searchRow.addView(et, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            searchRow.addView(TextView(ctx).apply {
                text = "OK"
                typeface = palette.typefaceBold
                setTextColor(palette.accent)
                setPadding(px(10), px(6), px(10), px(6))
                setOnClickListener { refresh() }
            })
            searchRow.addView(TextView(ctx).apply {
                text = "✕"
                setTextColor(palette.textSecondary)
                textSize = 15f
                setPadding(px(10), px(6), px(8), px(6))
                setOnClickListener {
                    searchQuery = ""
                    searchOpen = false
                    refresh()
                }
            })
            mainCol.addView(searchRow)
            mainCol.addView(View(ctx).apply { setBackgroundColor(dividerCol) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))
        }

        // Scrollable Feed Area
        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val feedCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, px(16))
        }

        // Notification permission banner if needed
        if (!hasNotifAccess && activeAccount != ACCT_WEATHER && activeAccount != ACCT_AGENDA) {
            val permRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(16), px(12), px(16), px(12))
                setBackgroundColor(palette.surface)
                setOnClickListener {
                    try { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) {}
                }
            }
            permRow.addView(TextView(ctx).apply {
                text = "Activer l’accès aux notifications pour recevoir SMS, e-mails et alertes ici."
                typeface = palette.typefaceBold
                setTextColor(palette.textPrimary)
                textSize = 13f
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            permRow.addView(TextView(ctx).apply {
                text = "Autoriser →"
                typeface = palette.typefaceBold
                setTextColor(palette.accent)
                textSize = 12.5f
                setPadding(px(8), 0, 0, 0)
            })
            feedCol.addView(permRow)
            feedCol.addView(View(ctx).apply { setBackgroundColor(palette.accent) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))
        }

        when (activeAccount) {
            ACCT_WEATHER -> {
                val w = cachedWeather
                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(px(16), px(18), px(16), px(18))
                    setOnClickListener { onOpenWeather() }
                }
                if (w != null) {
                    card.addView(TextView(ctx).apply {
                        text = "${w.city} · ${w.tempC}°C"
                        typeface = palette.typefaceBold
                        setTextColor(palette.textPrimary)
                        textSize = 22f
                    })
                    card.addView(TextView(ctx).apply {
                        text = "Min ${w.minC}°C / Max ${w.maxC}°C · Vent ${w.windKmh} km/h · MàJ ${w.updatedAt}"
                        typeface = palette.typeface
                        setTextColor(palette.textSecondary)
                        textSize = 13.5f
                        setPadding(0, px(8), 0, 0)
                    })
                } else {
                    card.addView(TextView(ctx).apply {
                        text = "Météo non chargée. Toucher pour actualiser."
                        setTextColor(palette.textSecondary)
                        textSize = 14f
                    })
                }
                feedCol.addView(card)
            }

            ACCT_AGENDA -> {
                if (!CalendarRepository.hasPermission(ctx)) {
                    feedCol.addView(TextView(ctx).apply {
                        text = "Autorisez l’accès à l’agenda pour afficher vos événements sur 14 jours.\nToucher pour ouvrir l’Agenda →"
                        setTextColor(palette.textSecondary)
                        textSize = 14f
                        setPadding(px(16), px(24), px(16), px(16))
                        setOnClickListener { onOpenCalendar() }
                    })
                } else if (upcomingEvents.isEmpty()) {
                    feedCol.addView(TextView(ctx).apply {
                        text = "Aucun événement prévu dans les 14 prochains jours."
                        setTextColor(palette.textSecondary)
                        textSize = 14f
                        setPadding(px(16), px(24), px(16), px(16))
                        setOnClickListener { onOpenCalendar() }
                    })
                } else {
                    for (ev in upcomingEvents) {
                        val row = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(px(16), px(13), px(16), px(13))
                            setOnClickListener { onOpenCalendar() }
                        }
                        row.addView(TextView(ctx).apply {
                            text = "📅"
                            textSize = 24f
                            gravity = Gravity.CENTER
                        }, LinearLayout.LayoutParams(px(44), px(44)).apply { marginEnd = px(12) })
                        val txtCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                        txtCol.addView(TextView(ctx).apply {
                            text = ev.title
                            typeface = palette.typefaceBold
                            setTextColor(palette.textPrimary)
                            textSize = 15.5f
                        })
                        txtCol.addView(TextView(ctx).apply {
                            text = CalendarRepository.formatUpcomingEvent(ev)
                            typeface = palette.typeface
                            setTextColor(palette.textSecondary)
                            textSize = 13f
                            setPadding(0, hpx(2), 0, 0)
                        })
                        row.addView(txtCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        feedCol.addView(row)
                        feedCol.addView(View(ctx).apply { setBackgroundColor(dividerCol) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))
                    }
                }
            }

            else -> {
                if (filteredItems.isEmpty()) {
                    val emptyText = when {
                        searchQuery.isNotBlank() -> "Aucun résultat pour « $searchQuery »."
                        activeAccount == ACCT_EMAIL -> "Aucun e-mail actif.\nApplis e-mail détectées : ${installedEmailApps.size}."
                        activeAccount == ACCT_MESSAGES -> "Aucun message actif.\nTouchez une application ci-dessous ou Rédiger pour ouvrir ${defaultSmsApp?.label ?: "Messages"}."
                        else -> "Boîte calme — aucune notification active.\n\nService de notifications : " +
                            if (MediaNotificationListener.connected) "connecté" else "non connecté. Touchez ici, puis désactivez et réactivez l’accès."
                    }
                    feedCol.addView(TextView(ctx).apply {
                        text = emptyText
                        if (!MediaNotificationListener.connected) setOnClickListener {
                            try { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) {}
                        }
                        typeface = palette.typeface
                        setTextColor(palette.textSecondary)
                        textSize = 14f
                        setPadding(px(18), px(28), px(18), px(16))
                    })
                    // If Email or Messages account is empty, offer instant shortcuts to installed apps
                    val quickApps = when (activeAccount) {
                        ACCT_EMAIL -> installedEmailApps
                        ACCT_MESSAGES -> installedMsgApps.filter { it.packageName !in emailPkgSet }
                        else -> emptyList()
                    }
                    if (quickApps.isNotEmpty()) {
                        for (app in quickApps.take(12)) {
                            val r = LinearLayout(ctx).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding(px(16), px(10), px(16), px(10))
                                setOnClickListener { onOpenApp(app) }
                            }
                            r.addView(ImageView(ctx).apply {
                                colorFilter = grayFilter
                                setImageDrawable(app.icon?.constantState?.newDrawable()?.mutate() ?: app.icon)
                                scaleType = ImageView.ScaleType.FIT_CENTER
                            }, LinearLayout.LayoutParams(px(36), px(36)).apply { marginEnd = px(12) })
                            r.addView(TextView(ctx).apply {
                                text = app.label
                                typeface = palette.typefaceBold
                                setTextColor(palette.textPrimary)
                                textSize = 15f
                            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                            r.addView(TextView(ctx).apply {
                                text = "Ouvrir →"
                                setTextColor(palette.accent)
                                textSize = 12f
                            })
                            feedCol.addView(r)
                            feedCol.addView(View(ctx).apply { setBackgroundColor(dividerCol) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))
                        }
                    }
                } else {
                    // Date-grouped chronological feed (exact visual grammar of 11845.png!)
                    var lastDay = ""
                    var dayCard = feedCol
                    val visible = if (unreadOnly) filteredItems.filter { !MediaNotificationListener.isRead(ctx, it) } else filteredItems
                    val grouping = activeAccount == ACCT_ALL || activeAccount == ACCT_NOTIFS
                    fun groupOf(n: LiveNotifItem) =
                        if (!grouping || n.isMessaging || n in emailNotifs) n.key else n.packageName
                    val groups = visible.sortedByDescending { it.postTime }.groupBy { groupOf(it) }
                    if (groups.isEmpty()) {
                        feedCol.addView(TextView(ctx).apply {
                            text = "Aucune notification non lue."
                            setTextColor(palette.textSecondary)
                            textSize = 14f
                            setPadding(px(18), px(28), px(18), px(16))
                        })
                    }
                    for (group in groups.values.take(80)) {
                        val n = group.first()
                        val dayLbl = dayHeaderLabel(n.postTime)
                        if (dayLbl != lastDay) {
                            lastDay = dayLbl
                            feedCol.addView(TextView(ctx).apply {
                                text = dayLbl
                                typeface = palette.typeface
                                setTextColor(palette.textSecondary)
                                textSize = TypeScale.PAGE_TITLE * palette.fontScale
                                setPadding(px(16), hpx(18), px(16), hpx(6))
                            })
                            // Flux plain façon MeeGo : pas de carte, fond uni.
                            dayCard = LinearLayout(ctx).apply {
                                orientation = LinearLayout.VERTICAL
                            }
                            feedCol.addView(dayCard)
                        } else {
                            dayCard.addView(View(ctx).apply { setBackgroundColor(dividerCol) },
                                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)).apply {
                                    marginStart = px(78)
                                    marginEnd = px(14)
                                })
                        }

                        val unread = !MediaNotificationListener.isRead(ctx, n)
                        val isExpanded = expandedKeys.contains(n.key)
                        val displayTitle = if (n.title.isNotBlank()) n.title else n.appLabel
                        val displayBody = n.text
                        val canExpand = displayBody.length > 78 || displayBody.contains("\n")

                        val row = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.TOP
                            setPadding(px(16), hpx(12), px(16), hpx(12))
                            setBackgroundColor(Color.TRANSPARENT)
                            setOnClickListener {
                                MediaNotificationListener.markAllRead(ctx, group)
                                openNotif(n)
                            }
                            setOnLongClickListener {
                                MediaNotificationListener.markAllRead(ctx, group)
                                refresh()
                                true
                            }
                        }

                        // Rounded App Icon
                        val iconImg = iconForPkg(n.packageName)
                        val iconFrame = FrameLayout(ctx).apply {
                            clipToOutline = true
                            background = GradientDrawable().apply {
                                cornerRadius = 15 * d
                                setColor(palette.surface)
                            }
                        }
                        if (iconImg != null) {
                            iconFrame.addView(ImageView(ctx).apply {
                                colorFilter = grayFilter
                                setImageDrawable(iconImg.constantState?.newDrawable()?.mutate() ?: iconImg)
                                scaleType = ImageView.ScaleType.FIT_CENTER
                            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT).apply {
                                setMargins(px(3), px(3), px(3), px(3))
                            })
                        } else {
                            iconFrame.addView(TextView(ctx).apply {
                                text = n.appLabel.take(2).uppercase(Locale.getDefault())
                                typeface = palette.typefaceBold
                                setTextColor(palette.textPrimary)
                                gravity = Gravity.CENTER
                                textSize = 14f
                            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                        }
                        if ((n.isMessaging || n in emailNotifs) && n.title.isNotBlank()) {
                            iconFrame.removeAllViews()
                            iconFrame.clipToOutline = false
                            iconFrame.background = null
                            val colors = intArrayOf(0xFFB765C8.toInt(), 0xFF7E8594.toInt(), 0xFF3C8D7A.toInt(), 0xFFC4703F.toInt(), 0xFF5467B8.toInt())
                            iconFrame.addView(TextView(ctx).apply {
                                text = n.title.trim().take(1).uppercase(Locale.getDefault())
                                textSize = 20f
                                gravity = Gravity.CENTER
                                setTextColor(if (palette.isEInkMax) palette.accentText else Color.WHITE)
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.OVAL
                                    setColor(if (palette.isEInkMax) palette.accent
                                        else colors[(n.title.hashCode() and 0x7FFFFFFF) % colors.size])
                                }
                            }, FrameLayout.LayoutParams(px(46), px(46)))
                            iconFrame.addView(ImageView(ctx).apply {
                                colorFilter = grayFilter
                                setImageDrawable(iconImg?.constantState?.newDrawable()?.mutate() ?: iconImg)
                            }, FrameLayout.LayoutParams(px(22), px(22), Gravity.BOTTOM or Gravity.END))
                        }
                        row.addView(iconFrame, LinearLayout.LayoutParams(px(54), px(54)).apply {
                            marginEnd = px(14)
                            topMargin = px(2)
                        })

                        // Center Text Column
                        val mid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                        mid.addView(TextView(ctx).apply {
                            text = displayTitle
                            typeface = palette.typefaceBold
                            setTextColor(palette.textPrimary)
                            textSize = TypeScale.TITLE * palette.fontScale
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        if (displayBody.isNotBlank()) {
                            mid.addView(TextView(ctx).apply {
                                text = if (unread) android.text.SpannableString("●  $displayBody").apply {
                                    setSpan(android.text.style.ForegroundColorSpan(palette.accent), 0, 1, 0)
                                } else displayBody
                                typeface = palette.typeface
                                setTextColor(if (unread) palette.textPrimary else palette.textSecondary)
                                textSize = TypeScale.BODY * palette.fontScale
                                maxLines = if (isExpanded) 16 else 4
                                ellipsize = TextUtils.TruncateAt.END
                                setPadding(0, hpx(2), 0, 0)
                            })
                        }
                        mid.addView(TextView(ctx).apply {
                            text = formatShortTime(n.postTime)
                            typeface = palette.typeface
                            setTextColor(palette.textMuted)
                            textSize = TypeScale.META * palette.fontScale
                            setPadding(0, hpx(3), 0, 0)
                        })
                        if (canExpand) {
                            mid.addView(TextView(ctx).apply {
                                text = if (isExpanded) "▴ Réduire" else "▾ Développer"
                                typeface = palette.typefaceBold
                                setTextColor(palette.textSecondary)
                                textSize = TypeScale.META * palette.fontScale
                                setPadding(0, px(6), px(12), px(2))
                                setOnClickListener {
                                    if (isExpanded) expandedKeys.remove(n.key) else expandedKeys.add(n.key)
                                    refresh()
                                }
                            })
                        }
                        row.addView(mid, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

                        // Right Column: timestamp + blue/accent unread dot
                        val rightCol = LinearLayout(ctx).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.END
                            setPadding(px(8), px(2), 0, 0)
                        }
                        if (group.size > 1) {
                            rightCol.addView(TextView(ctx).apply {
                                text = group.size.toString()
                                typeface = palette.typefaceBold
                                setTextColor(palette.accent)
                                textSize = TypeScale.META * palette.fontScale
                                setPadding(px(9), px(2), px(9), px(2))
                                background = GradientDrawable().apply { cornerRadius = 8 * d; setColor(palette.bg) }
                            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = px(8)
                                gravity = Gravity.END
                            })
                        }
                        row.addView(rightCol)

                        dayCard.addView(row)
                    }
                }
            }
        }

        scroll.addView(feedCol)
        feedScrollRef = scroll
        if (animateDirection == 0 && prevScrollY > 0) {
            scroll.post { scroll.scrollTo(0, prevScrollY) }
        }
        mainCol.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val actionBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.bg)
            setPadding(px(6), px(6), px(6), px(6))
        }

        fun makeActionItem(glyph: String, lbl: String?, isCircleAccent: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): LinearLayout {
            return LinearLayout(ctx).apply {
                gravity = Gravity.CENTER
                addView(TextView(ctx).apply {
                    text = if (isCircleAccent || lbl == null) glyph else "$glyph $lbl"
                    typeface = palette.typefaceBold
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setTextColor(if (isCircleAccent) palette.accentText else palette.textPrimary)
                    textSize = (if (isCircleAccent || lbl == null) TypeScale.GLYPH else TypeScale.CONTROL) * palette.fontScale
                    background = GradientDrawable().apply {
                        cornerRadius = if (isCircleAccent) 24 * d else 16 * d
                        setColor(if (isCircleAccent) palette.accent else palette.surface)
                        if ((!isCircleAccent && !palette.flatUi) || palette.isEInkMax) setStroke(strokeW, palette.border)
                    }
                }, LinearLayout.LayoutParams(if (isCircleAccent) px(52) else LinearLayout.LayoutParams.MATCH_PARENT, if (isCircleAccent) px(44) else px(44)).apply {
                    setMargins(px(3), 0, px(3), 0)
                })
                val button = getChildAt(0)
                button.setOnClickListener { onClick() }
                if (onLongClick != null) button.setOnLongClickListener { onLongClick(); true }
            }
        }

        val handleComposeTap: () -> Unit = {
            when {
                activeAccount == ACCT_MESSAGES -> openDefaultMessagesApp()
                activeAccount == ACCT_EMAIL -> openDefaultEmailApp()
                activeAccount == ACCT_AGENDA -> onOpenCalendar()
                activeAccount == ACCT_WEATHER -> onOpenWeather()
                activeAccount.startsWith(ACCT_APP_PREFIX) -> {
                    val pkg = activeAccount.removePrefix(ACCT_APP_PREFIX)
                    val target = allApps.firstOrNull { it.packageName == pkg }
                    if (target != null) {
                        onOpenApp(target)
                    } else {
                        try { ctx.packageManager.getLaunchIntentForPackage(pkg)?.let { ctx.startActivity(it) } } catch (_: Exception) {}
                    }
                }
                else -> showComposePicker()
            }
        }

        actionBar.addView(makeActionItem("≡", null) { toggleDrawer(palette) }, LinearLayout.LayoutParams(px(52), LinearLayout.LayoutParams.WRAP_CONTENT))
        actionBar.addView(makeActionItem(if (unreadOnly) "●" else "○", "Non lus") {
            unreadOnly = !unreadOnly
            refresh()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actionBar.addView(makeActionItem("✎", "Rédiger", isCircleAccent = true, onLongClick = { showComposePicker() }, onClick = handleComposeTap), LinearLayout.LayoutParams(px(68), LinearLayout.LayoutParams.WRAP_CONTENT))
        // Bottom-right (replacing ⌕ and ⋮): unread notifications count + mark-all-read checkmark (≡✓)
        val unreadLabel = if (totalUnread > 0) "$totalUnread" else "0"
        actionBar.addView(LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            addView(TextView(ctx).apply {
                text = unreadLabel
                typeface = palette.typefaceBold
                gravity = Gravity.CENTER
                maxLines = 1
                setTextColor(if (totalUnread > 0) palette.accent else palette.textSecondary)
                textSize = TypeScale.TITLE * palette.fontScale
                background = GradientDrawable().apply {
                    cornerRadius = 16 * d
                    setColor(palette.surface)
                    if (!palette.flatUi || palette.isEInkMax) setStroke(strokeW, palette.border)
                }
                setOnClickListener {
                    unreadOnly = !unreadOnly
                    refresh()
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(44)).apply {
                setMargins(px(3), 0, px(3), 0)
            })
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        actionBar.addView(makeActionItem("≡✓", null) {
            if (filteredItems.isNotEmpty()) {
                MediaNotificationListener.markAllRead(ctx, filteredItems)
            }
            refresh()
        }, LinearLayout.LayoutParams(px(52), LinearLayout.LayoutParams.WRAP_CONTENT))

        mainCol.addView(actionBar)
        rootFrame.addView(mainCol, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // ============================================================
        // LAYER 2: SLIDING LEFT SIDE DRAWER (matching 11846.png!)
        // ============================================================
        val scrim = View(ctx).apply {
            setBackgroundColor(Color.parseColor("#66000000"))
            visibility = if (drawerOpen) View.VISIBLE else View.GONE
            setOnClickListener { closeDrawer(palette) }
        }
        drawerScrimRef = scrim
        rootFrame.addView(scrim, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val drawerW = ((ctx.resources.displayMetrics.widthPixels) * 0.78f).toInt().coerceIn(px(230), px(340))
        val drawerBg = if (palette.isEInkMax) palette.bg else palette.surface
        val drawerPanel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(drawerBg)
            visibility = if (drawerOpen) View.VISIBLE else View.GONE
        }

        val drawerScroll = ScrollView(ctx).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val drawerList = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            // CameraBand redessine l'heure et la date en foreground de la page Hub :
            // sans cette marge, la première ligne du tiroir passe dessous et les
            // textes se chevauchent (Notifications / 22:01, Messages / date).
            val drawerTopPadding = if (headerHeight > 0) {
                headerHeight + px(6)
            } else {
                (topInset - px(2)).coerceAtLeast(0)
            }
            setPadding(0, drawerTopPadding, 0, px(12))
        }

        fun addDrawerRow(
            accountKey: String,
            glyph: String?,
            appIcon: android.graphics.drawable.Drawable?,
            title: String,
            subtitle: String?,
            unreadCount: Int,
            onTap: () -> Unit,
            onLongTap: (() -> Unit)? = null,
            neutralCount: Int = 0
        ) {
            val active = activeAccount == accountKey
            val rowBg = Color.TRANSPARENT
            val fg = palette.textPrimary
            val subFg = palette.textSecondary

            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(rowBg)
                setPadding(px(10), hpx(6), px(14), hpx(6))
                setOnClickListener { onTap() }
                if (onLongTap != null) {
                    setOnLongClickListener { onLongTap(); true }
                }
            }

            // Compact horizontal icon + unread count side-by-side (saves vertical space)
            if (PrefsManager.isShowAppIcons(ctx)) {
                val leftRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val iconHolder = FrameLayout(ctx)
                if (appIcon != null) {
                    iconHolder.addView(ImageView(ctx).apply {
                        colorFilter = grayFilter
                        setImageDrawable(appIcon.constantState?.newDrawable()?.mutate() ?: appIcon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }, FrameLayout.LayoutParams(px(24), px(24), Gravity.CENTER))
                } else {
                    iconHolder.addView(TextView(ctx).apply {
                        text = glyph ?: "•"
                        setTextColor(if (active) palette.accent else fg)
                        textSize = 18f * palette.fontScale
                        gravity = Gravity.CENTER
                        typeface = palette.typefaceBold
                    }, FrameLayout.LayoutParams(px(26), px(26), Gravity.CENTER))
                }
                leftRow.addView(iconHolder, LinearLayout.LayoutParams(px(28), px(26)))
                val badgeValue = if (unreadCount > 0) unreadCount else neutralCount
                if (badgeValue > 0) {
                    val isUnreadBadge = unreadCount > 0
                    leftRow.addView(TextView(ctx).apply {
                        text = "$badgeValue"
                        typeface = palette.typefaceBold
                        setTextColor(if (isUnreadBadge) palette.accentText else palette.textSecondary)
                        textSize = TypeScale.META * 0.9f * palette.fontScale
                        gravity = Gravity.CENTER
                        minWidth = px(20)
                        setPadding(px(5), px(1), px(5), px(1))
                        background = GradientDrawable().apply {
                            setColor(if (isUnreadBadge) palette.accent else palette.bg)
                            cornerRadius = px(10).toFloat()
                            if (!isUnreadBadge) setStroke(strokeW.coerceAtLeast(1), palette.border)
                        }
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = px(5)
                    })
                }
                row.addView(leftRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = px(10)
                })
            }

            val textCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            textCol.addView(TextView(ctx).apply {
                text = title
                typeface = palette.typefaceBold
                setTextColor(fg)
                textSize = TypeScale.TITLE * palette.fontScale
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            if (!subtitle.isNullOrBlank()) {
                textCol.addView(TextView(ctx).apply {
                    text = subtitle
                    typeface = palette.typeface
                    setTextColor(subFg)
                    textSize = TypeScale.META * palette.fontScale
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
            }
            row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            // Selection indicator dot on the far right of the text
            row.addView(View(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (active) palette.accent else Color.TRANSPARENT)
                }
            }, LinearLayout.LayoutParams(px(8), px(8)).apply { marginStart = px(8) })
            drawerList.addView(row)
            drawerList.addView(View(ctx).apply {
                setBackgroundColor(ColorUtils.setAlphaComponent(palette.border, 85))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)))
        }

        // Dynamic active categories & apps first so Centre naturally moves down as new apps arrive
        if (appAlertNotifs.isNotEmpty() || activeAccount == ACCT_NOTIFS) {
            val alertUnread = MediaNotificationListener.unreadCount(ctx, appAlertNotifs)
            addDrawerRow(ACCT_NOTIFS, "🔔", null, "Notifications", "Alertes des apps", alertUnread, {
                activeAccount = ACCT_NOTIFS; closeDrawer(palette); refresh()
            }, neutralCount = if (alertUnread == 0) appAlertNotifs.size else 0)
        }
        if (msgNotifs.isNotEmpty() || activeAccount == ACCT_MESSAGES) {
            val msgUnread = MediaNotificationListener.unreadCount(ctx, msgNotifs)
            addDrawerRow(ACCT_MESSAGES, "💬", defaultSmsApp?.icon, "Messages", "SMS et discussions", msgUnread, {
                closeDrawer(palette)
                activeAccount = ACCT_MESSAGES
                refresh()
            }, onLongTap = { closeDrawer(palette); openDefaultMessagesApp() },
                neutralCount = if (msgUnread == 0) msgNotifs.size else 0)
        }

        for ((app, unread, total) in drawerAppAccounts) {
            val key = "$ACCT_APP_PREFIX${app.packageName}"
            addDrawerRow(key, null, app.icon, app.label, null, unread, {
                closeDrawer(palette)
                activeAccount = key
                refresh()
            }, onLongTap = { closeDrawer(palette); onOpenApp(app) },
                neutralCount = if (unread == 0) total else 0)
        }

        if (upcomingEvents.isNotEmpty() || activeAccount == ACCT_AGENDA) {
            addDrawerRow(ACCT_AGENDA, "📅", null, "Agenda", if (upcomingEvents.isNotEmpty()) "${upcomingEvents.size} à venir" else "Aucun événement", upcomingEvents.size, {
                activeAccount = ACCT_AGENDA; closeDrawer(palette); refresh()
            }, onLongTap = { closeDrawer(palette); onOpenCalendar() })
        }

        if (emailNotifs.isNotEmpty() || activeAccount == ACCT_EMAIL) {
            val emailUnread = MediaNotificationListener.unreadCount(ctx, emailNotifs)
            val emailSub = if (installedEmailApps.isNotEmpty()) "${installedEmailApps.size} appli(s) · appui long" else null
            addDrawerRow(ACCT_EMAIL, "📧", defaultEmailApp?.icon, "E-mail", emailSub, emailUnread, {
                closeDrawer(palette)
                activeAccount = ACCT_EMAIL
                refresh()
            }, onLongTap = { showEmailAppsPicker() },
                neutralCount = if (emailUnread == 0) emailNotifs.size else 0)
        }

        // Centre ("Tous les comptes") placed after active apps so it slides down dynamically
        addDrawerRow(ACCT_ALL, "✉", null, "Centre", "Tous les comptes", MediaNotificationListener.unreadCount(ctx, notifs), {
            activeAccount = ACCT_ALL; closeDrawer(palette); refresh()
        })

        // Météo always accessible
        val weatherSub = cachedWeather?.let { "${it.city} · ${it.tempC}°C" }
        addDrawerRow(ACCT_WEATHER, "☁", null, "Météo", weatherSub, 0, {
            activeAccount = ACCT_WEATHER; closeDrawer(palette); refresh()
        }, onLongTap = { closeDrawer(palette); onOpenWeather() })

        drawerScroll.addView(drawerList)
        drawerPanel.addView(drawerScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        drawerPanelRef = drawerPanel

        // Right-edge border rendered cleanly inside drawerPanel on its end
        drawerPanel.background = GradientDrawable().apply {
            setColor(drawerBg)
            setStroke(strokeW, dividerCol)
        }

        rootFrame.addView(drawerPanel, FrameLayout.LayoutParams(drawerW, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START))

        container.addView(rootFrame, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }
}
