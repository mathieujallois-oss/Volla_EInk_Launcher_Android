package org.einklauncher.home

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet

data class LiveNotifItem(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val contentIntent: PendingIntent?,
    val category: String,
    val isMessaging: Boolean,
    val isOngoing: Boolean = false,
    val isGroupSummary: Boolean = false,
    val groupKey: String = "",
    // SMS non lu synthétisé pour l'accueil (pas une notification système).
    val smsAddress: String = "",
    val smsThreadId: Long = -1L
)

/**
 * Allows MediaSessionManager.getActiveSessions() for the home media bar,
 * and caches live notifications (with messaging detection, local read state,
 * and live UI callback) for the Centre Hub and Active Frames.
 */
class MediaNotificationListener : NotificationListenerService() {

    companion object {
        private val KNOWN_MESSAGING_PACKAGES = setOf(
            "com.whatsapp", "com.whatsapp.w4b",
            "org.telegram.messenger", "org.telegram.messenger.web",
            "org.thunderdog.challegram", "org.telegram.plus",
            "tw.nekomimi.nekogram", "org.forkgram.messenger",
            "org.thoughtcrime.securesms", "com.facebook.orca",
            "com.google.android.apps.messaging", "com.samsung.android.messaging",
            "com.android.mms", "com.android.messaging", "com.tcl.mms", "com.tct.mms"
        )
        private const val MAX_CACHED = 120
        private const val PREFS_NAME = "hub_read_state"
        private const val KEY_READ_IDS = "read_ids"

        private val liveNotifs = CopyOnWriteArrayList<LiveNotifItem>()
        private val readIds = CopyOnWriteArraySet<String>()
        private var readLoaded = false
        @Volatile var connected = false
            private set
        @Volatile private var instance: MediaNotificationListener? = null

        fun reload() {
            instance?.refreshAll()
        }
        private val mainHandler = Handler(Looper.getMainLooper())
        @Volatile private var changeListener: (() -> Unit)? = null

        private fun readIdFor(item: LiveNotifItem): String = "${item.key}@${item.postTime}"

        private fun ensureReadLoaded(ctx: Context) {
            if (readLoaded) return
            readLoaded = true
            try {
                val saved = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getStringSet(KEY_READ_IDS, emptySet()) ?: emptySet()
                readIds.addAll(saved)
            } catch (_: Exception) {}
        }

        private fun persistReadIds(ctx: Context) {
            try {
                val activeIds = liveNotifs.map { readIdFor(it) }.toSet()
                readIds.retainAll(activeIds)
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet(KEY_READ_IDS, HashSet(readIds))
                    .apply()
            } catch (_: Exception) {}
        }

        fun setChangeListener(listener: (() -> Unit)?) {
            changeListener = listener
        }

        private fun notifyChanged() {
            val cb = changeListener ?: return
            mainHandler.post { try { cb() } catch (_: Exception) {} }
        }

        fun getSnapshot(): List<LiveNotifItem> {
            val all = liveNotifs.toList()
            // Anti-doublon : le résumé de groupe (« 7 nouveaux messages » de
            // WhatsApp/Telegram…) disparaît dès que ses messages détaillés
            // sont là ; les copies exactes (même appli, titre, texte, minute)
            // ne sont gardées qu'une fois.
            val detailed = all.filter { !it.isGroupSummary }
            val visible = all.filter { item ->
                !item.isGroupSummary || detailed.none {
                    it.packageName == item.packageName &&
                        (item.groupKey.isEmpty() || it.groupKey == item.groupKey)
                }
            }
            return visible
                .distinctBy {
                    it.packageName + "|" + it.title.trim().lowercase() + "|" +
                        it.text.trim().lowercase() + "|" + (it.postTime / 60000L)
                }
                .sortedByDescending { it.postTime }
        }

        fun isRead(ctx: Context, item: LiveNotifItem): Boolean {
            ensureReadLoaded(ctx)
            return readIds.contains(readIdFor(item))
        }

        fun markRead(ctx: Context, item: LiveNotifItem) {
            ensureReadLoaded(ctx)
            if (readIds.add(readIdFor(item))) {
                persistReadIds(ctx)
                notifyChanged()
            }
        }

        fun markAllRead(ctx: Context, items: List<LiveNotifItem> = liveNotifs) {
            ensureReadLoaded(ctx)
            var changed = false
            for (item in items) {
                if (readIds.add(readIdFor(item))) changed = true
            }
            if (changed) {
                persistReadIds(ctx)
                notifyChanged()
            }
        }

        fun unreadCount(ctx: Context, items: List<LiveNotifItem>): Int {
            ensureReadLoaded(ctx)
            return items.count { !readIds.contains(readIdFor(it)) }
        }

        fun totalUnreadCount(ctx: Context): Int = unreadCount(ctx, liveNotifs)

        fun latestForPackage(pkg: String): LiveNotifItem? =
            liveNotifs.filter { it.packageName == pkg }.maxByOrNull { it.postTime }

        fun countForPackage(pkg: String): Int =
            liveNotifs.count { it.packageName == pkg }

        fun unreadCountForPackage(ctx: Context, pkg: String): Int {
            ensureReadLoaded(ctx)
            return liveNotifs.count { it.packageName == pkg && !readIds.contains(readIdFor(it)) }
        }

        fun totalCount(): Int = liveNotifs.size
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        instance = this
        ensureReadLoaded(applicationContext)
        refreshAll()
        notifyChanged()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        connected = false
        instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        ensureReadLoaded(applicationContext)
        val item = toItem(sbn) ?: return
        liveNotifs.removeAll { it.key == item.key }
        liveNotifs.add(0, item)
        while (liveNotifs.size > MAX_CACHED) {
            liveNotifs.removeAt(liveNotifs.lastIndex)
        }
        notifyChanged()
        // Halo autour de la caméra pour une vraie nouvelle notification,
        // pas pour les notifications permanentes ni les résumés de groupe.
        if (!item.isOngoing && !item.isGroupSummary &&
            System.currentTimeMillis() - item.postTime < 120_000L) {
            HaloOverlay.show(applicationContext)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val removed = liveNotifs.removeAll { it.key == sbn.key }
        if (removed) notifyChanged()
    }

    private fun refreshAll() {
        try {
            val active = activeNotifications ?: return
            liveNotifs.clear()
            for (sbn in active) {
                try { toItem(sbn)?.let { liveNotifs.add(it) } } catch (_: Exception) {}
            }
            while (liveNotifs.size > MAX_CACHED) {
                liveNotifs.removeAt(liveNotifs.lastIndex)
            }
        } catch (_: Exception) {}
    }

    private fun toItem(sbn: StatusBarNotification): LiveNotifItem? {
        val pkg = sbn.packageName ?: return null
        if (pkg == packageName) return null
        val n = sbn.notification ?: return null
        val extras = n.extras ?: return null

        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val title = when {
            convTitle.isNotEmpty() && rawTitle.isNotEmpty() && !rawTitle.contains(convTitle) -> "$convTitle · $rawTitle"
            convTitle.isNotEmpty() -> convTitle
            else -> rawTitle
        }

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val plainText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?.take(6)
            ?.joinToString("\n")
            .orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        val text = when {
            bigText.isNotEmpty() -> bigText
            plainText.isNotEmpty() -> plainText
            textLines.isNotEmpty() -> textLines
            subText.isNotEmpty() -> subText
            else -> ""
        }
        if (title.isEmpty() && text.isEmpty()) return null

        val cat = n.category.orEmpty()
        val template = extras.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        val hasDirectReply = try {
            n.actions?.any { action ->
                action.remoteInputs?.isNotEmpty() == true
            } == true
        } catch (_: Exception) {
            false
        }
        // Telegram et WhatsApp ne posent pas toujours la catégorie message :
        // leurs paquets (et variantes) sont forcés en « messages » pour
        // entrer dans Aujourd'hui et le filtre Messages de l'accueil.
        val knownMessagingPkg = pkg in KNOWN_MESSAGING_PACKAGES ||
            pkg.contains("telegram", ignoreCase = true) ||
            pkg.contains("whatsapp", ignoreCase = true)
        val isMessaging = knownMessagingPkg ||
            cat == Notification.CATEGORY_MESSAGE ||
            cat == Notification.CATEGORY_EMAIL ||
            cat == Notification.CATEGORY_SOCIAL ||
            cat == Notification.CATEGORY_CALL ||
            template.contains("MessagingStyle", ignoreCase = true) ||
            template.contains("InboxStyle", ignoreCase = true) ||
            hasDirectReply

        val label = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }
        return LiveNotifItem(
            key = sbn.key,
            packageName = pkg,
            appLabel = label,
            title = title,
            text = text,
            postTime = sbn.postTime,
            contentIntent = n.contentIntent,
            category = cat,
            isMessaging = isMessaging,
            isOngoing = sbn.isOngoing,
            isGroupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            groupKey = sbn.groupKey.orEmpty()
        )
    }
}
