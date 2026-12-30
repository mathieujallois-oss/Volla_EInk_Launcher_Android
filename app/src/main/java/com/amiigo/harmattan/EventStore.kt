package com.amiigo.harmattan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** One row in the events view: a notification banner or a feed item. */
class EventItem(
    val key: String,
    val pkg: String,
    val title: String,
    val body: String?,
    val subtitle: String?,
    val time: Long,
    val icon: Bitmap?,       // 64px N9 icon / masked avatar
    val image: Bitmap?,      // feed picture
    val intent: PendingIntent?,
    val link: String?,
    val source: String?,
    val clearable: Boolean,
    /** The feed address an RSS post was read from (so removing that source removes its posts). */
    val origin: String? = null,
    /** Page de l'article, gardée même quand [link] pointe vers l'audio d'un podcast. */
    val articleLink: String? = null,
    /** Fichier audio d'un épisode de podcast, quand le flux en fournit un. */
    val audioLink: String? = null,
    /** Texte long fourni par le flux (content:encoded), pour le mode lecture. */
    val fullBody: String? = null,
)

/**
 * Events model. Notifications come from [EventsListenerService]. The feed is persistent:
 * posts from social apps are kept after their notifications are gone (the N9 feed kept
 * Facebook/Twitter/RSS updates), plus RSS/Atom sources configured in Home settings.
 */
object EventStore {
    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val listeners = mutableListOf<() -> Unit>()

    var service: EventsListenerService? = null
    /** What Today shows: the made-up ones while [Demo] is on, else the real notifications. */
    val notifications: List<EventItem> get() = Demo.items ?: real
    private var real: List<EventItem> = emptyList()
    val feed: List<EventItem> get() = Demo.feed ?: realFeed
    private var realFeed: List<EventItem> = emptyList()
    var unseen = false
        private set

    private const val MAX_FEED = 100
    private const val SELF_TEST_EXTRA = "meego_feed_self_test"
    private const val SELF_TEST_ID = 0x4D47
    /** SwipeEventFeedAreaStyle auto-update-default-interval: 60 (minutes). */
    const val AUTO_UPDATE_MS = 60 * 60_000L
    private const val RETRY_MS = 2 * 60_000L

    /** Known social apps: their posts go to the feed rather than to notifications, unless changed in settings. */
    val SOCIAL = setOf(
        "com.facebook.katana", "com.facebook.lite", "com.instagram.android", "com.instagram.barcelona",
        "com.twitter.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.reddit.frontpage",
        "com.linkedin.android", "org.joinmastodon.android", "org.joinmastodon.android.moshidon", "com.keylesspalace.tusky",
        "xyz.blueskyweb.app", "com.pinterest", "com.tumblr", "com.google.android.youtube", "com.snapchat.android",
        "com.vkontakte.android", "com.flickr.android", "com.discord", "com.bereal.ft", "com.strava",
    )

    /** Show ongoing and system notifications (charging, USB options, private tabs…) too. */
    val showOngoing: Boolean get() = prefs.getBoolean("show_ongoing", true)
    fun setShowOngoing(on: Boolean) {
        prefs.edit().putBoolean("show_ongoing", on).apply()
        refresh()
    }

    /** Apps whose notifications become feed posts (Home settings → Feed → Apps in the feed). */
    val feedApps: Set<String> get() = prefs.getStringSet("feed_apps", null) ?: SOCIAL
    fun setFeedApps(s: Set<String>) {
        prefs.edit().putStringSet("feed_apps", HashSet(s)).apply()
        prune()
        // Les notifications déjà présentes des applications cochées entrent aussitôt.
        syncActiveNotifications()
        refresh()
    }

    /** L'accès aux notifications est-il accordé à notre écouteur ? */
    fun notificationAccessGranted(): Boolean {
        if (!::app.isInitialized) return false
        val enabled = Settings.Secure.getString(app.contentResolver, "enabled_notification_listeners")
            ?: return false
        val component = ComponentName(app, EventsListenerService::class.java)
        return enabled.split(':').any {
            it.equals(component.flattenToString(), true) ||
                it.equals(component.flattenToShortString(), true)
        }
    }

    private var listenerToggleTried = false

    /** L'écouteur est-il réellement relié par Android (pas seulement autorisé) ? */
    val listenerConnected: Boolean get() = service != null

    /** Dernier post d'application reçu dans le feed (heure et application), pour le diagnostic. */
    val lastFeedNotification: Pair<Long, String?>?
        get() {
            if (!::prefs.isInitialized) return null
            val t = prefs.getLong("last_feed_notif_time", 0L)
            return if (t > 0) t to prefs.getString("last_feed_notif_app", null) else null
        }

    /** Notifications actives : total, et celles des applications cochées pour le feed. */
    fun activeNotificationCounts(): Pair<Int, Int>? {
        val active = runCatching { service?.activeNotifications }.getOrNull() ?: return null
        val apps = feedApps
        return active.size to active.count { it.packageName in apps }
    }

    // ---- diagnostic par application (Reddit, Amazon…) et auto-test ----

    /** Packages suivis même non cochés, pour dire s'ils postent et ce qu'on en fait. */
    private fun isWatched(pkg: String): Boolean =
        pkg in feedApps || pkg.startsWith("com.reddit") || pkg.startsWith("com.amazon") ||
            pkg.startsWith("com.linkedin")

    private fun recordDecision(pkg: String, outcome: String) {
        if (!::prefs.isInitialized || !isWatched(pkg)) return
        prefs.edit()
            .putLong("diag_time_$pkg", System.currentTimeMillis())
            .putString("diag_outcome_$pkg", outcome)
            .apply()
    }

    /** Dernière notification reçue de ce package et ce qu'elle est devenue. */
    fun lastNotificationFor(pkg: String): Pair<Long, String>? {
        if (!::prefs.isInitialized) return null
        val t = prefs.getLong("diag_time_$pkg", 0L)
        return if (t > 0) t to (prefs.getString("diag_outcome_$pkg", null) ?: "reçue") else null
    }

    /** Notifications actives de ce package en ce moment, ou null si écouteur non relié. */
    fun activeCountFor(pkg: String): Int? {
        val active = runCatching { service?.activeNotifications }.getOrNull() ?: return null
        return active.count { it.packageName == pkg }
    }

    /** Heure du dernier auto-test reçu par l'écouteur, ou 0. */
    val lastSelfTestTime: Long
        get() = if (::prefs.isInitialized) prefs.getLong("self_test_time", 0L) else 0L

    /**
     * Auto-test : Meego Update s'envoie une notification à lui-même. Si
     * l'écouteur la reçoit (et l'efface aussitôt), toute la chaîne fonctionne ;
     * si rien ne revient, c'est l'accès ou la liaison Android qui bloque,
     * pas Reddit ou Amazon. Renvoie null si envoyée, sinon la raison.
     */
    fun sendSelfTestNotification(): String? {
        if (!::app.isInitialized) return "application non initialisée"
        val nm = app.getSystemService(NotificationManager::class.java)
            ?: return "service de notifications indisponible"
        if (!nm.areNotificationsEnabled()) return "notifications de Meego Update désactivées dans Android"
        runCatching {
            nm.createNotificationChannel(
                NotificationChannel("feed_self_test", "Test du feed", NotificationManager.IMPORTANCE_LOW))
        }
        val n = Notification.Builder(app, "feed_self_test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Test Meego Update")
            .setContentText("Auto-test du feed : cette notification doit disparaître toute seule.")
            .setAutoCancel(true)
            .addExtras(Bundle().apply { putBoolean(SELF_TEST_EXTRA, true) })
            .build()
        return runCatching { nm.notify(SELF_TEST_ID, n) }
            .fold({ null }, { "envoi refusé : " + (it.message ?: it.javaClass.simpleName) })
    }

    private fun isSelfTest(sbn: StatusBarNotification): Boolean =
        sbn.packageName == app.packageName &&
            sbn.notification.extras.getBoolean(SELF_TEST_EXTRA, false)

    /** Relit les notifications actives (retour sur Today, Refresh, choix des applications). */
    fun syncActiveNotifications() {
        if (service == null) ensureNotificationListener()
        service?.let { s -> runCatching { setActive(s.activeNotifications ?: emptyArray()) } }
    }

    internal fun onListenerConnectedReset() { listenerToggleTried = false }

    /**
     * Après une mise à jour, Android peut laisser l'accès accordé mais l'écouteur
     * non relié : les applications cochées ne postent alors plus rien dans le feed.
     * On force la reconnexion, puis, si elle ne vient pas, un cycle
     * désactiver/réactiver du composant, une seule fois par processus.
     */
    fun ensureNotificationListener() {
        if (!::app.isInitialized || service != null || !notificationAccessGranted()) return
        val component = ComponentName(app, EventsListenerService::class.java)
        runCatching { NotificationListenerService.requestRebind(component) }
        if (listenerToggleTried) return
        listenerToggleTried = true
        main.postDelayed({
            if (service != null || !notificationAccessGranted()) return@postDelayed
            runCatching {
                val pm = app.packageManager
                pm.setComponentEnabledSetting(component,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                pm.setComponentEnabledSetting(component,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            }
            main.postDelayed({
                if (service == null && notificationAccessGranted()) {
                    runCatching { NotificationListenerService.requestRebind(component) }
                }
            }, 600)
        }, 1_500)
    }

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        prefs = app.getSharedPreferences("events", Context.MODE_PRIVATE)
        MediaWatcher.addListener { service?.let { s -> runCatching { setActive(s.activeNotifications ?: emptyArray()) } } }
        realFeed = loadFeed()
        // Posts saved before they remembered their source are pruned below; fetch fresh ones soon.
        if (!prefs.getBoolean("origins_v2", false)) prefs.edit().putBoolean("origins_v2", true).putLong("last_update", 0L).apply()
        prune()
    }

    /**
     * Drop feed posts whose source is gone: RSS posts from a removed feed address (or saved before
     * posts remembered their source), and posts from apps no longer chosen for the feed.
     */
    private fun prune() {
        // Seules les sources activées gardent leurs articles dans le feed.
        val urls = enabledRssSources.toSet()
        val apps = feedApps
        val kept = realFeed.filter { i ->
            !isFeedItemRead(i) && if (i.key.startsWith("rss:")) i.origin != null && i.origin in urls
            else i.pkg.isEmpty() || i.pkg in apps || (!prefs.contains("feed_apps"))
        }
        if (kept.size != realFeed.size) {
            realFeed = kept
            changed()
            io.execute { saveFeed(kept) }
        }
    }

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun changed() = main.post { listeners.forEach { it() } }
    fun demoChanged() = changed()

    fun markSeen() { if (unseen) { unseen = false; changed() } }

    // ---- notifications ----

    // ---- app badges (Customize Applications → Notification badges) ----

    /** Notifications per app, for the dots / counts on Applications' icons. Ongoing ones don't count. */
    @Volatile var badgeCounts: Map<String, Int> = emptyMap()
        private set
    private val badgeListeners = mutableListOf<() -> Unit>()
    fun addBadgeListener(l: () -> Unit) { badgeListeners += l }

    private fun recountBadges() {
        val active = runCatching { service?.activeNotifications }.getOrNull() ?: return
        val m = HashMap<String, Int>()
        for (sbn in active) {
            val n = sbn.notification
            if (sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            if (sbn.packageName == app.packageName) continue
            m[sbn.packageName] = (m[sbn.packageName] ?: 0) + 1
        }
        if (m != badgeCounts) { badgeCounts = m; main.post { badgeListeners.forEach { it() } } }
    }

    /** feedItem sans qu'une erreur de lecture (icône, extras…) perde le post en silence. */
    private fun tryFeedItem(sbn: StatusBarNotification): EventItem? = try {
        feedItem(sbn)
    } catch (e: Exception) {
        recordDecision(sbn.packageName,
            "écartée : erreur de lecture (" + e.javaClass.simpleName + ")")
        null
    }

    /** Trace un post d'application nouveau (pas à chaque relecture des actives). */
    private fun recordNewFeedPost(post: EventItem, pkg: String, outcome: String) {
        if (realFeed.any { it.key == post.key }) return
        recordDecision(pkg, outcome)
        prefs.edit().putLong("last_feed_notif_time", System.currentTimeMillis())
            .putString("last_feed_notif_app", post.source ?: pkg).apply()
    }

    fun setActive(list: Array<StatusBarNotification>) {
        recountBadges()
        val items = ArrayList<EventItem>()
        val feedItems = ArrayList<EventItem>()
        val summaries = ArrayList<StatusBarNotification>()
        // Groupes dont au moins une fille est réellement devenue un post :
        // c'est seulement là que le résumé est un doublon. LinkedIn poste un
        // résumé (InboxStyle, les titres en lignes) plus des filles parfois
        // illisibles ou vides pour l'écouteur : écarter le résumé sur la seule
        // existence des filles perdait la notification entière.
        val postedChildGroups = HashSet<String>()
        val postedPkgs = HashSet<String>()
        for (sbn in list) {
            // Une notification illisible ne doit pas empêcher toutes les autres d'entrer.
            try {
                val summary = sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
                when {
                    isFeed(sbn) && summary -> summaries += sbn
                    isFeed(sbn) -> {
                        val post = tryFeedItem(sbn)
                        if (post == null) {
                            if (sbn.packageName !in postedPkgs) recordDecision(sbn.packageName,
                                "écartée : contenu vide ou illisible")
                        } else {
                            postedPkgs += sbn.packageName
                            feedItems += post
                            postedChildGroups += sbn.packageName + "|" + sbn.groupKey
                            recordNewFeedPost(post, sbn.packageName, "postée dans le feed")
                        }
                    }
                    else -> toItem(sbn)?.let { items += it }
                }
            } catch (e: Exception) {
                recordDecision(sbn.packageName,
                    "écartée : erreur de lecture (" + e.javaClass.simpleName + ")")
            }
        }
        val superseded = ArrayList<StatusBarNotification>()
        for (sbn in summaries) {
            if ((sbn.packageName + "|" + sbn.groupKey) in postedChildGroups) {
                // Le résumé a pu poster avant ses filles : il ne doit pas rester en double.
                superseded += sbn
            } else {
                // Aucune fille postée : le résumé porte les titres, il poste.
                val post = tryFeedItem(sbn)
                if (post == null) {
                    if (sbn.packageName !in postedPkgs) recordDecision(sbn.packageName,
                        "écartée : résumé de groupe au contenu vide ou illisible")
                } else {
                    postedPkgs += sbn.packageName
                    feedItems += post
                    recordNewFeedPost(post, sbn.packageName,
                        "postée dans le feed (résumé de groupe, aucune fille lisible)")
                }
            }
        }
        real = items.sortedByDescending { it.time }
        superseded.forEach { removeFeedPostFor(it) }
        if (feedItems.isNotEmpty()) mergeFeed(feedItems) else changed()
    }

    fun onPosted(sbn: StatusBarNotification) {
        recountBadges()
        runCatching {
            if (isSelfTest(sbn)) {
                prefs.edit().putLong("self_test_time", System.currentTimeMillis()).apply()
                runCatching { service?.cancelNotification(sbn.key) }
                changed()
                return@runCatching
            }
            if (isFeed(sbn)) {
                val summary = sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
                val active = runCatching { service?.activeNotifications }.getOrNull().orEmpty()
                if (summary) {
                    // Résumé accompagné de ses filles : elles postent, pas lui —
                    // mais seulement si une fille devient vraiment un post.
                    // LinkedIn : filles parfois vides/illisibles pour l'écouteur,
                    // le résumé (titres en lignes InboxStyle) doit alors poster,
                    // sinon la notification disparaît entièrement du feed.
                    val childPosts = active.filter {
                        it.packageName == sbn.packageName && it.groupKey == sbn.groupKey &&
                            it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
                    }.mapNotNull { tryFeedItem(it) }
                    if (childPosts.isNotEmpty()) {
                        recordDecision(sbn.packageName, "résumé de groupe écarté, ses notifications filles postent")
                        childPosts.forEach { recordNewFeedPost(it, sbn.packageName, "postée dans le feed") }
                        unseen = true
                        removeFeedPostFor(sbn)
                        mergeFeed(childPosts)
                        return@runCatching
                    }
                }
                val post = tryFeedItem(sbn)
                if (post == null) {
                    recordDecision(sbn.packageName, "écartée : contenu vide ou illisible")
                    // Fille illisible : le résumé du groupe, s'il est actif, poste à sa place.
                    if (!summary) {
                        active.firstOrNull {
                            it.packageName == sbn.packageName && it.groupKey == sbn.groupKey &&
                                it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
                        }?.let { sum ->
                            tryFeedItem(sum)?.let { sumPost ->
                                recordNewFeedPost(sumPost, sbn.packageName,
                                    "postée dans le feed (résumé de groupe, fille illisible)")
                                unseen = true
                                mergeFeed(listOf(sumPost))
                            }
                        }
                    }
                    return@runCatching
                }
                if (!summary) {
                    // Fille postée après le résumé : le résumé déjà dans le feed s'efface.
                    active.firstOrNull {
                        it.packageName == sbn.packageName && it.groupKey == sbn.groupKey &&
                            it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
                    }?.let { removeFeedPostFor(it) }
                }
                recordDecision(sbn.packageName,
                    if (summary) "postée dans le feed (résumé de groupe, aucune fille lisible)"
                    else "postée dans le feed")
                unseen = true
                prefs.edit().putLong("last_feed_notif_time", System.currentTimeMillis())
                    .putString("last_feed_notif_app", post.source ?: sbn.packageName).apply()
                mergeFeed(listOf(post))
                return@runCatching
            }
            if (isWatched(sbn.packageName)) {
                recordDecision(sbn.packageName,
                    "reçue, mais application non cochée pour le feed (visible dans Notifications)")
            }
            val item = toItem(sbn) ?: return@runCatching
            real = (listOf(item) + real.filter { it.key != item.key }).sortedByDescending { it.time }
            unseen = true
            changed()
        }
    }

    /** Retire du feed le post issu de cette notification précise (résumé remplacé par ses filles). */
    private fun removeFeedPostFor(sbn: StatusBarNotification) {
        val base = "n:" + sbn.key + ":"
        val kept = realFeed.filter { !it.key.startsWith(base) }
        if (kept.size != realFeed.size) {
            realFeed = kept
            changed()
            io.execute { saveFeed(kept) }
        }
    }

    fun onRemoved(sbn: StatusBarNotification) {
        recountBadges()
        val before = notifications.size
        real = real.filter { it.key != sbn.key }
        if (notifications.size != before) changed()
    }

    fun clearNotifications() {
        // Demo mode: only the made-up ones go; the real notifications are left alone.
        if (Demo.items != null) { Demo.items?.filter { it.clearable }?.forEach { Demo.dismiss(it.key) }; changed(); return }
        runCatching { service?.cancelAllNotifications() }
        real = real.filter { !it.clearable }
        changed()
    }

    /** Dismiss one notification (its ✕ while Today is held), here and in the system shade. */
    fun dismiss(item: EventItem) {
        if (!item.clearable) return
        if (item.key.startsWith("demo:")) { Demo.dismiss(item.key); changed(); return }
        runCatching { service?.cancelNotification(item.key) }
        real = real.filter { it.key != item.key }
        changed()
    }

    fun open(item: EventItem) {
        val pi = item.intent
        val link = item.link
        when {
            pi != null && sendPending(app, pi) -> {}
            !link.isNullOrEmpty() -> openLink(link, item.pkg)
            else -> app.packageManager.getLaunchIntentForPackage(item.pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?.let { runCatching { app.startActivity(it) } }
        }
        // Once opened, a notification goes away, here and in the system shade (ongoing ones stay).
        if (item.clearable && notifications.any { it.key == item.key }) {
            runCatching { service?.cancelNotification(item.key) }
            real = real.filter { it.key != item.key }
            changed()
        }
    }

    /**
     * Send another app's PendingIntent (a notification's tap action) as the visible home screen.
     * Since Android 14 the sender has to say it lends its right to open screens; without that, the
     * app the notification belongs to (in the background) isn't allowed to come forward.
     */
    fun sendPending(ctx: Context, pi: PendingIntent): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 34) {
            val o = android.app.ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            pi.send(ctx, 0, null, null, null, null, o.toBundle())
        } else pi.send()
    }.isSuccess

    /**
     * A post's link in its own app when that's installed (Reddit, YouTube, Bluesky…), else in any
     * other app that handles it, else on the website in the browser.
     */
    fun openLink(link: String, pkg: String = "") {
        val uri = Uri.parse(link)
        val pm = app.packageManager
        fun start(i: Intent) = runCatching { app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        // Apps on this phone that open this kind of link, without the browsers (which open any link):
        // that also finds unofficial clients of a service (a patched YouTube, a Reddit reader).
        val browsers = pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/")), PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }.toSet()
        val handlers = pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, uri), PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }.filter { it !in browsers && it != app.packageName }
        val known = (Rss.appsForLink(link) + pkg).filter { it.isNotEmpty() }
        val order = (known.filter { it in handlers } + handlers + known).distinct()
            .filter { p -> Apps.installed.any { it.pkg == p } }
        for (p in order) {
            val i = Intent(Intent.ACTION_VIEW, uri).setPackage(p)
            if (pm.resolveActivity(i, 0) != null && start(i)) return
        }
        if (Build.VERSION.SDK_INT >= 30 && start(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER))) return
        start(Intent(Intent.ACTION_VIEW, uri))
    }

    private fun isFeed(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        // Les résumés de groupe des applications cochées comptent aussi : certaines
        // applications sociales ne postent que le résumé. setActive/onPosted
        // écartent le résumé quand ses notifications filles sont là.
        return sbn.packageName in feedApps || (n.category == Notification.CATEGORY_SOCIAL && !prefs.contains("feed_apps"))
    }

    private fun skip(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (sbn.packageName == app.packageName) return true
        // Résumé de groupe : écarté des notifications, gardé comme post pour les
        // applications du feed (filtré plus haut quand ses filles existent).
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0 && !isFeed(sbn)) return true
        // Une application cochée pour le feed poste toujours : ses notifications
        // permanentes (live, lecture, téléchargement) ne sont pas filtrées par
        // le réglage des notifications système de Today.
        if (!isFeed(sbn)) {
            // Media players are shown by the Now Playing row when that's on; otherwise as notifications.
            if (SHOW_NOW_PLAYING && (n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) || n.category == Notification.CATEGORY_TRANSPORT)) return true
            // Ongoing ones (charging, USB, private tabs, downloads) only when chosen in settings.
            if (sbn.isOngoing && n.category != Notification.CATEGORY_CALL && !showOngoing) return true
        }
        val (title, text) = texts(n)
        if (title.isBlank() && text.isNullOrBlank()) return true
        // System placeholders that are only an internal name, like Samsung's "MediaOngoingActivity".
        if (text.isNullOrBlank() &&
            Regex("^[A-Z][a-z]+([A-Z][a-z]+){2,}$").matches(title)) return true
        return false
    }

    private fun texts(n: Notification): Pair<String, String?> {
        val e = n.extras
        fun extra(key: String) = runCatching {
            e.getCharSequence(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
        // Les applications sociales remplissent souvent les champs alternatifs
        // (titre déplié, conversation, lignes de boîte de réception) sans le
        // titre/texte de base : les lire tous, sinon le post est rejeté vide.
        val title = extra(Notification.EXTRA_TITLE)
            ?: extra(Notification.EXTRA_TITLE_BIG)
            ?: extra(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extra(Notification.EXTRA_SUB_TEXT)
            ?: ""
        var text = extra(Notification.EXTRA_BIG_TEXT)
            ?: extra(Notification.EXTRA_TEXT)
            ?: extra(Notification.EXTRA_SUMMARY_TEXT)
            ?: extra(Notification.EXTRA_INFO_TEXT)
            ?: runCatching {
                e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                    ?.map { it?.toString()?.trim().orEmpty() }
                    ?.filter { it.isNotEmpty() }
                    ?.takeIf { it.isNotEmpty() }
                    ?.joinToString("\n")
            }.getOrNull()
        // MessagingStyle: use the latest message.
        @Suppress("DEPRECATION")
        val msgs = runCatching { e.getParcelableArray(Notification.EXTRA_MESSAGES) }.getOrNull()
        if (msgs != null && msgs.isNotEmpty()) {
            (msgs.last() as? Bundle)?.getCharSequence("text")?.let { text = it.toString() }
        }
        if (text == title) text = null
        return title to text?.takeIf { it.isNotEmpty() }
    }

    private fun toItem(sbn: StatusBarNotification): EventItem? {
        if (skip(sbn)) return null
        val n = sbn.notification
        val (title, text) = texts(n)
        // N9 banner: the message is the title line, who/what it's from is the subtitle.
        val mainText = text ?: title
        val sub = if (text != null) title.takeIf { it.isNotEmpty() } else null
        return EventItem(
            key = sbn.key, pkg = sbn.packageName, title = mainText, body = null, subtitle = sub,
            time = if (n.`when` > 0) n.`when` else sbn.postTime,
            icon = notificationIcon(sbn), image = null, intent = n.contentIntent, link = null,
            source = appLabel(sbn.packageName), clearable = sbn.isClearable,
        )
    }

    private fun appLabel(pkg: String): String? = runCatching {
        val pm = app.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()

    // ---- icons ----

    private val iconBg: Int by lazy {
        // The dark tile colour of the N9 "-inverse" content icons, sampled from the firmware art.
        N9.bitmap(app, R.drawable.n9_content_chat).getPixel(32 * N9.HD, 6 * N9.HD).let { if (Color.alpha(it) > 200) it else 0xFF3A3A3A.toInt() }
    }

    private fun notificationIcon(sbn: StatusBarNotification): Bitmap {
        val n = sbn.notification
        val size = N9.ipx(64)
        if (n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) || n.category == Notification.CATEGORY_TRANSPORT) {
            // The player's own session has the real cover; the notification's large icon otherwise.
            val art = (if (MediaWatcher.pkg == sbn.packageName) MediaWatcher.art else null)
                ?: n.getLargeIcon()?.let { loadIcon(it, sbn.packageName) }?.let { drawableBitmap(it, size, size) }
            if (art != null) return withBadge(roundedSquare(art, size), appBadge(sbn.packageName))
        }
        // Messages: the sender's photo with the app as a badge, as feed posts show their source.
        senderPhoto(sbn, size)?.let { photo ->
            val appIcon = Apps.installed.firstOrNull { it.pkg == sbn.packageName }?.icon
            return withBadge(masked(photo), appBadge(sbn.packageName) ?: appIcon)
        }
        // The app's own icon, as the Applications view draws it (shape and icon style included).
        (Apps.installed.firstOrNull { it.pkg == sbn.packageName && it.user == sbn.user }
            ?: Apps.installed.firstOrNull { it.pkg == sbn.packageName })
            ?.let { return Bitmap.createScaledBitmap(it.icon, size, size, true) }
        // No launcher icon (system services): the app's icon from the system, if it has a real one.
        runCatching {
            val pm = app.packageManager
            val ai = pm.getApplicationInfo(sbn.packageName, 0)
            // "android" and System UI only have the stock robot; their own small icon says more.
            if (ai.icon != 0 && sbn.packageName != "android" && sbn.packageName != "com.android.systemui")
                return drawableBitmap(pm.getApplicationIcon(ai), size, size)
        }
        // Generic: the app's monochrome status icon, white on the N9 dark tile.
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = iconBg }
        c.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), N9.px(8f), N9.px(8f), p)
        val d = loadIcon(n.smallIcon, sbn.packageName)
        if (d != null) {
            val g = N9.ipx(32)
            d.setBounds((size - g) / 2, (size - g) / 2, (size + g) / 2, (size + g) / 2)
            d.colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            d.draw(c)
        }
        return out
    }

    /** A message's sender photo (MessagingStyle's last sender, else the large icon), or null for other notifications. */
    private fun senderPhoto(sbn: StatusBarNotification, size: Int): Bitmap? = runCatching {
        val n = sbn.notification
        val e = n.extras
        @Suppress("DEPRECATION")
        val msgs = e.getParcelableArray(Notification.EXTRA_MESSAGES)
        val isMessage = n.category == Notification.CATEGORY_MESSAGE || msgs != null ||
            e.getString(Notification.EXTRA_TEMPLATE)?.contains("MessagingStyle") == true
        if (!isMessage) return@runCatching null
        @Suppress("DEPRECATION")
        val sender = (msgs?.lastOrNull() as? android.os.Bundle)?.getParcelable<android.app.Person>("sender_person")?.icon
        val icon = sender ?: n.getLargeIcon() ?: return@runCatching null
        loadIcon(icon, sbn.packageName)?.let { drawableBitmap(it, size, size) }
    }.getOrNull()

    private fun loadIcon(icon: Icon?, pkg: String): Drawable? = runCatching {
        icon?.loadDrawable(app.createPackageContext(pkg, 0))
    }.getOrNull()

    /** [src] cropped square and rounded like the notification icon tiles (8 of 64 px). */
    fun roundedSquare(src: Bitmap, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val r = N9.px(8f) * size / N9.px(64f)
        c.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), r, r, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val s = minOf(src.width, src.height)
        c.drawBitmap(src, Rect((src.width - s) / 2, (src.height - s) / 2, (src.width + s) / 2, (src.height + s) / 2), Rect(0, 0, size, size), p)
        return out
    }

    /** Avatar masked by meegotouch-home-event-icon-mask (SwipeEventFeedItemStyle icon-mask-image). */
    fun masked(src: Bitmap): Bitmap {
        val size = N9.ipx(64)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val s = minOf(src.width, src.height)
        val r = Rect((src.width - s) / 2, (src.height - s) / 2, (src.width + s) / 2, (src.height + s) / 2)
        c.drawBitmap(src, r, Rect(0, 0, size, size), p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        c.drawBitmap(N9.bitmap(app, R.drawable.n9_event_icon_mask), null, Rect(0, 0, size, size), p)
        return out
    }

    /**
     * A feed avatar with where it came from as a small badge at its bottom right (Reddit, YouTube, the
     * app that posted it), set on a black ring so it reads against any picture.
     */
    /**
     * How much bigger than the 64 px icon box [b] is drawn: badged pictures carry their badge hanging
     * off the bottom-right corner, so their bitmap reaches past the picture by [BADGE_OUT].
     */
    fun iconSpan(b: Bitmap): Float = b.width / N9.ipx(64).toFloat()
    private const val BADGE_OUT = 7f

    fun withBadge(avatar: Bitmap, badge: Bitmap?): Bitmap {
        if (badge == null) return avatar
        val pic = N9.ipx(64)
        val size = N9.ipx(64f + BADGE_OUT)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        // The picture at its usual size; the badge sits on its corner, mostly outside it.
        c.drawBitmap(avatar, null, Rect(0, 0, pic, pic), p)
        // As Android's notification pop-up shows it, but in the N9's icon shape: the app's icon on
        // white, hanging off the picture's bottom-right corner.
        val logo = trimmed(badge)
        val d = N9.ipx(26f)
        val tile = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888)
        Canvas(tile).apply {
            drawColor(Color.WHITE)
            // Apps' badges are their full icon, edge to edge; anything else (a site's icon) sits inside.
            val full = logo === badge && badge.width == badge.height
            val box = if (full) d.toFloat() else d * 0.66f
            val k = box / maxOf(logo.width, logo.height)
            val w = logo.width * k; val h = logo.height * k
            drawBitmap(logo, null, android.graphics.RectF((d - w) / 2f, (d - h) / 2f, (d + w) / 2f, (d + h) / 2f), p)
        }
        val r = size.toFloat() - N9.px(1f); val l = r - d
        c.drawBitmap(Apps.n9Shaped(tile), null, android.graphics.RectF(l, l, r, r), p)
        return out
    }

    /** [b] cropped to the part that isn't transparent. */
    private fun trimmed(b: Bitmap): Bitmap {
        var l = b.width; var t = b.height; var r = -1; var btm = -1
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        for (y in 0 until b.height) for (x in 0 until b.width) if ((px[y * b.width + x] ushr 24) > 16) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > btm) btm = y
        }
        if (r < 0 || (l == 0 && t == 0 && r == b.width - 1 && btm == b.height - 1)) return b
        return Bitmap.createBitmap(b, l, t, r - l + 1, btm - t + 1)
    }

    private val badges = HashMap<String, Bitmap?>()

    /**
     * An app's logo for a badge, in its own shape rather than the launcher's icon shape: an adaptive
     * icon's foreground layer when that's a coloured logo (YouTube's play button), otherwise the icon
     * as the system draws it (white glyphs need their background to be seen).
     */
    fun appBadge(pkg: String): Bitmap? = synchronized(badges) {
        if (badges.containsKey(pkg)) return badges[pkg]
        val made = runCatching {
            val d = app.packageManager.getApplicationIcon(pkg)
            val size = N9.ipx(96)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            if (d is android.graphics.drawable.AdaptiveIconDrawable) {
                // As Android's own badges: the whole icon, background and logo, without the device's
                // mask (the disc is the mask). Layers are 108 units with the middle 72 shown.
                val bleed = size / 4
                for (layer in listOf(d.background, d.foreground)) layer?.let { it.setBounds(-bleed, -bleed, size + bleed, size + bleed); it.draw(c) }
            } else {
                // A plain icon: on white, a little inset.
                c.drawColor(Color.WHITE)
                val inset = size / 8
                d.setBounds(inset, inset, size - inset, size - inset); d.draw(c)
            }
            out
        }.getOrNull()
        badges[pkg] = made
        made
    }

    /** Whether the drawn part of [b] is nearly all white (a glyph meant for a coloured background). */
    private fun mostlyLight(b: Bitmap): Boolean {
        val s = Bitmap.createScaledBitmap(b, 24, 24, true)
        var n = 0; var light = 0
        for (y in 0 until 24) for (x in 0 until 24) {
            val p = s.getPixel(x, y)
            if (Color.alpha(p) < 128) continue
            n++
            if (Color.red(p) > 215 && Color.green(p) > 215 && Color.blue(p) > 215) light++
        }
        return n == 0 || light > n * 0.8f
    }

    private fun drawableBitmap(d: Drawable, w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, b.width, b.height); d.draw(Canvas(b)); return b
    }

    // ---- feed ----

    private fun feedItem(sbn: StatusBarNotification): EventItem? {
        if (skip(sbn)) return null
        val n = sbn.notification
        val (title, text) = texts(n)
        val e = n.extras
        val avatar = runCatching {
            n.getLargeIcon()?.let { loadIcon(it, sbn.packageName) }
                ?.let { drawableBitmap(it, N9.ipx(64), N9.ipx(64)) }
        }.getOrNull()
        @Suppress("DEPRECATION")
        var picture: Bitmap? = runCatching { e.get(Notification.EXTRA_PICTURE) as? Bitmap }.getOrNull()
        if (picture == null && Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            val ic = e.get(Notification.EXTRA_PICTURE_ICON) as? Icon
            picture = ic?.let { loadIcon(it, sbn.packageName) }?.let { d ->
                drawableBitmap(d, d.intrinsicWidth.coerceIn(1, 600), d.intrinsicHeight.coerceIn(1, 600))
            }
        }
        val appIcon = Apps.installed.firstOrNull { it.pkg == sbn.packageName }?.icon
        // L'heure d'arrivée, pas le « when » de l'application (souvent l'heure
        // de l'événement, parfois ancienne) : sinon le post naît enterré sous
        // les titres RSS et semble ne jamais être arrivé.
        val time = sbn.postTime
        return EventItem(
            key = "n:" + sbn.key + ":" + time,
            pkg = sbn.packageName, title = title.ifEmpty { appLabel(sbn.packageName).orEmpty() }, body = text, subtitle = null,
            // The sender's picture with the app's badge; just the app's icon when there's no picture.
            time = time, icon = runCatching {
                if (avatar != null) withBadge(masked(avatar), appBadge(sbn.packageName) ?: appIcon)
                else appIcon?.let { masked(it) }
            }.getOrNull() ?: runCatching { notificationIcon(sbn) }.getOrNull(),
            image = picture?.let { runCatching { scaleDown(it, N9.ipx(168)) }.getOrNull() },
            intent = n.contentIntent, link = null, source = appLabel(sbn.packageName), clearable = true,
        )
    }

    // ---- articles et épisodes déjà lus : jamais réaffichés ----

    private var readKeysCache: LinkedHashSet<String>? = null

    private fun readFeedKeys(): LinkedHashSet<String> {
        readKeysCache?.let { return it }
        val out = LinkedHashSet<String>()
        if (::prefs.isInitialized) runCatching {
            val arr = JSONArray(prefs.getString("feed_read_keys", "[]") ?: "[]")
            for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotEmpty() }?.let { out += it }
        }
        readKeysCache = out
        return out
    }

    /** Cet article ou épisode du feed a-t-il déjà été ouvert en mode lecture ? */
    fun isFeedItemRead(item: EventItem): Boolean =
        item.origin != null && item.key in readFeedKeys()

    /**
     * Marque un article ou un épisode comme lu (ou supprimé depuis le mode
     * lecture) : il quitte le feed aussitôt et les actualisations suivantes
     * ne le remettent pas. Les 1 000 derniers lus sont mémorisés.
     */
    fun markFeedItemRead(item: EventItem) {
        if (item.origin == null || !::prefs.isInitialized) return
        val keys = readFeedKeys()
        keys.remove(item.key)
        keys += item.key
        while (keys.size > 1000) keys.remove(keys.first())
        readKeysCache = keys
        prefs.edit().putString("feed_read_keys", JSONArray(keys.toList()).toString()).apply()
        val kept = realFeed.filter { it.key != item.key }
        if (kept.size != realFeed.size) {
            realFeed = kept
            io.execute { saveFeed(kept) }
        }
        changed()
    }

    fun mergeFeed(items: List<EventItem>) {
        val unread = items.filter { !isFeedItemRead(it) }
        val byKey = LinkedHashMap<String, EventItem>()
        // Older posts from the same source take its latest picture (a new icon, or the letter tile's new colour).
        val fresh = unread.filter { it.origin != null && it.icon != null }.associate { (it.origin + "|" + it.source) to it.icon }
        for (i in realFeed.filter { !isFeedItemRead(it) }) byKey[i.key] = fresh[i.origin + "|" + i.source]?.takeIf { i.origin != null && it !== i.icon }?.let { icon ->
            EventItem(i.key, i.pkg, i.title, i.body, i.subtitle, i.time, icon, i.image, i.intent, i.link, i.source, i.clearable, i.origin, i.articleLink, i.audioLink, i.fullBody)
        } ?: i
        // Une notification mise à jour remplace son post précédent au lieu de
        // s'empiler en double (même clé Android, heure nouvelle).
        val updatedBases = unread.filter { it.origin == null && it.key.startsWith("n:") }
            .map { it.key.substringBeforeLast(':') }.toSet()
        if (updatedBases.isNotEmpty()) {
            val stale = byKey.keys.filter { k ->
                k.startsWith("n:") && k.substringBeforeLast(':') in updatedBases &&
                    unread.none { it.key == k }
            }
            stale.forEach { byKey.remove(it) }
        }
        for (i in unread) byKey[i.key] = i
        val sorted = byKey.values.sortedByDescending { it.time }
        val kept = sorted.take(MAX_FEED).toMutableList()
        // Les titres RSS ne doivent pas évincer tous les posts des applications
        // cochées : leurs 30 plus récents restent, même plus anciens.
        val keptKeys = kept.map { it.key }.toHashSet()
        kept += sorted.filter { it.origin == null && it.key !in keptKeys }.take(30)
        realFeed = kept.sortedByDescending { it.time }
        changed()
        val snapshot = realFeed
        io.execute { saveFeed(snapshot) }
    }

    fun scaleDown(b: Bitmap, max: Int): Bitmap {
        val k = max.toFloat() / maxOf(b.width, b.height)
        if (k >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
    }

    private val feedDir get() = File(app.filesDir, "feed").apply { mkdirs() }

    private fun saveFeed(items: List<EventItem>) {
        val arr = JSONArray()
        val keepFiles = HashSet<String>()
        for (i in items) {
            val o = JSONObject()
            o.put("key", i.key); o.put("pkg", i.pkg); o.put("title", i.title); o.put("time", i.time)
            i.body?.let { o.put("body", it) }; i.link?.let { o.put("link", it) }; i.source?.let { o.put("source", it) }
            i.origin?.let { o.put("origin", it) }
            i.articleLink?.let { o.put("articleLink", it) }
            i.audioLink?.let { o.put("audioLink", it) }
            i.fullBody?.let { o.put("fullBody", it) }
            val h = Integer.toHexString(i.key.hashCode())
            i.icon?.let { val f = "a_$h.png"; writePng(f, it); o.put("icon", f); keepFiles += f }
            i.image?.let { val f = "i_$h.png"; writePng(f, it); o.put("image", f); keepFiles += f }
            arr.put(o)
        }
        // Écriture atomique : un arrêt en pleine sauvegarde ne vide pas le feed.
        val tmp = File(feedDir, "feed.json.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(File(feedDir, "feed.json"))) {
            File(feedDir, "feed.json").writeText(arr.toString()); tmp.delete()
        }
        // Post pictures no longer in the feed; source icons (src_*) are managed by Rss.
        feedDir.listFiles()?.forEach { if ((it.name.startsWith("a_") || it.name.startsWith("i_")) && it.name !in keepFiles) it.delete() }
    }

    private fun writePng(name: String, b: Bitmap) {
        val f = File(feedDir, name)
        if (f.exists()) return
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun loadFeed(): List<EventItem> = runCatching {
        val f = File(feedDir, "feed.json")
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        (0 until arr.length()).map { idx ->
            val o = arr.getJSONObject(idx)
            fun bmp(k: String) = o.optString(k).takeIf { it.isNotEmpty() }?.let { BitmapFactory.decodeFile(File(feedDir, it).path) }
            EventItem(
                key = o.getString("key"), pkg = o.optString("pkg"), title = o.optString("title"),
                body = o.optString("body").takeIf { it.isNotEmpty() }, subtitle = null, time = o.getLong("time"),
                icon = bmp("icon"), image = bmp("image"), intent = null,
                link = o.optString("link").takeIf { it.isNotEmpty() }, source = o.optString("source").takeIf { it.isNotEmpty() },
                clearable = true, origin = o.optString("origin").takeIf { it.isNotEmpty() },
                articleLink = o.optString("articleLink").takeIf { it.isNotEmpty() },
                audioLink = o.optString("audioLink").takeIf { it.isNotEmpty() },
                fullBody = o.optString("fullBody").takeIf { it.isNotEmpty() },
            )
        }.filter { !isFeedItemRead(it) }
    }.getOrDefault(emptyList())

    // ---- refresh ----

    /** The user's own Reddit app ID (Home settings), used only to read subreddit and user icons. */
    val redditClientId: String? get() = prefs.getString("reddit_client_id", null)?.trim()?.ifEmpty { null }
    fun setRedditClientId(id: String?) {
        prefs.edit().putString("reddit_client_id", id?.trim()?.ifEmpty { null }).apply()
        Rss.forgetRedditToken()
        // Fetch again so posts swap their letter tiles for the real icons.
        refresh(force = true)
    }

    val rssSources: List<String> get() = prefs.getString("rss", "")!!.lines().map { it.trim() }.filter { it.startsWith("http") }

    // ---- activer / désactiver une source sans la supprimer ----

    private val disabledSources: Set<String>
        get() = prefs.getString("rss_disabled", "")!!.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Cette source est-elle visible dans le feed ? Désactivée, elle reste dans les options. */
    fun isSourceEnabled(url: String): Boolean = url !in disabledSources

    /** Les sources activées : seules celles-ci sont lues et montrées. */
    val enabledRssSources: List<String> get() = rssSources.filter { isSourceEnabled(it) }

    /**
     * Active ou désactive une source sans la supprimer. Désactivée : ses articles
     * quittent le feed aussitôt et elle n'est plus lue. Réactivée : relue tout de suite.
     */
    fun setSourceEnabled(url: String, on: Boolean) {
        val disabled = disabledSources.toMutableSet()
        if (on) disabled -= url else disabled += url
        prefs.edit().putString("rss_disabled", disabled.joinToString(NL)).apply()
        prune()
        if (on) refresh(force = true) else changed()
    }

    /** The name a source goes by in settings: its feed's own title once read. */
    fun sourceName(url: String): String = runCatching { JSONObject(prefs.getString("rss_names", "{}")!!).optString(url) }.getOrNull()
        ?.takeIf { it.isNotEmpty() } ?: runCatching { java.net.URL(url).host.removePrefix("www.") }.getOrDefault(url)

    private fun setSourceName(url: String, name: String) {
        val o = runCatching { JSONObject(prefs.getString("rss_names", "{}")!!) }.getOrDefault(JSONObject())
        o.put(url, name)
        prefs.edit().putString("rss_names", o.toString()).apply()
    }

    private const val NL = "\n"

    /** Add a source; [items] are its posts as already read when it was checked. */
    fun addSource(url: String, name: String?, items: List<EventItem>) {
        if (url !in rssSources) prefs.edit().putString("rss", (listOf(url) + rssSources).joinToString(NL)).apply()
        // Une source (ré)ajoutée est activée.
        if (!isSourceEnabled(url)) prefs.edit()
            .putString("rss_disabled", disabledSources.filter { it != url }.joinToString(NL)).apply()
        name?.let { setSourceName(url, it) }
        if (items.isNotEmpty()) mergeFeed(items)
    }

    /**
     * Import OPML : ajoute les flux (adresse + nom) pas encore présents, activés,
     * et les lit aussitôt. Retourne le nombre de flux réellement ajoutés.
     */
    fun importSources(feeds: List<Pair<String, String>>): Int {
        val current = rssSources
        val fresh = feeds.filter { it.first.startsWith("http") && it.first !in current }
            .distinctBy { it.first }
        if (fresh.isEmpty()) return 0
        prefs.edit().putString("rss", (current + fresh.map { it.first }).joinToString(NL)).apply()
        fresh.forEach { (url, name) -> if (name.isNotEmpty()) setSourceName(url, name) }
        refresh(force = true)
        return fresh.size
    }

    /**
     * 1.0.17 : fusion des anciennes sections Actualité et Info sport dans la
     * liste unique des flux RSS. Les flux pas encore présents sont ajoutés à la
     * suite, avec leur nom et leur état activé/masqué ; un flux déjà présent
     * garde son état actuel. Rien n'est réajouté ensuite (drapeau côté appelant).
     */
    fun mergeMigratedSources(feeds: List<Triple<String, String?, Boolean>>) {
        val current = rssSources
        val fresh = feeds.filter { it.first.startsWith("http") && it.first !in current }
            .distinctBy { it.first }
        if (fresh.isEmpty()) return
        val disabled = disabledSources.toMutableSet()
        fresh.forEach { (url, name, enabled) ->
            if (!name.isNullOrBlank()) setSourceName(url, name)
            if (enabled) disabled -= url else disabled += url
        }
        prefs.edit().putString("rss", (current + fresh.map { it.first }).joinToString(NL))
            .putString("rss_disabled", disabled.joinToString(NL))
            .putLong("last_update", 0L).apply()
        refresh(force = true)
    }

    private var retryPosted = false

    fun removeSource(url: String) {
        prefs.edit().putString("rss", rssSources.filter { it != url }.joinToString(NL))
            .putString("rss_disabled", disabledSources.filter { it != url }.joinToString(NL)).apply()
        Rss.forgetIcon(app, url)
        prune()
    }

    /** Remplace l'adresse d'une source (RSS ou podcast) en gardant sa place dans la liste. */
    fun replaceSource(old: String, new: String, name: String?, items: List<EventItem>) {
        if (old == new) { name?.let { setSourceName(new, it) }; if (items.isNotEmpty()) mergeFeed(items); return }
        prefs.edit().putString("rss", rssSources.map { if (it == old) new else it }.distinct().joinToString(NL))
            .putString("rss_disabled", disabledSources.map { if (it == old) new else it }.distinct().joinToString(NL)).apply()
        val names = runCatching { JSONObject(prefs.getString("rss_names", "{}")!!) }.getOrDefault(JSONObject())
        names.remove(old)
        if (!name.isNullOrEmpty()) names.put(new, name)
        prefs.edit().putString("rss_names", names.toString()).apply()
        Rss.forgetIcon(app, old)
        prune()
        if (items.isNotEmpty()) mergeFeed(items) else refresh(force = true)
    }

    var refreshing = false
        private set

    /** "Refresh": re-read active notifications and fetch the feed sources. */
    fun refresh(force: Boolean = false) {
        syncActiveNotifications()
        prune()
        if (refreshing && !force) return
        val sources = enabledRssSources
        if (sources.isEmpty()) return
        refreshing = true; changed()
        io.execute {
            val fresh = ArrayList<EventItem>()
            var failed = 0
            for (url in sources) runCatching {
                val f = Rss.fetch(app, url)
                // Au plus 5 titres non lus par flux : la liste unique ne noie pas Today.
                fresh += f.items.filter { !isFeedItemRead(it) }.take(5)
                setSourceName(url, f.title)
            }.onFailure { failed++ }
            prefs.edit().putLong("last_update", System.currentTimeMillis()).apply()
            main.post {
                refreshing = false
                // Sources that couldn't be read (busy, offline) are tried again soon, not in an hour.
                if (failed > 0 && !retryPosted) {
                    retryPosted = true
                    main.postDelayed({ retryPosted = false; refresh() }, RETRY_MS)
                }
                // A source removed or disabled while this was fetching doesn't come back.
                val now = enabledRssSources.toSet()
                val keep = fresh.filter { it.origin in now }
                if (keep.isNotEmpty()) mergeFeed(keep) else changed()
            }
        }
    }

    fun maybeAutoUpdate() {
        if (System.currentTimeMillis() - prefs.getLong("last_update", 0L) >= AUTO_UPDATE_MS) refresh()
    }
}
