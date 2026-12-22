package org.einklauncher.home

import android.app.Notification
import android.app.PendingIntent
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

data class LiveNotifItem(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val contentIntent: PendingIntent?,
    val category: String,
    val isMessaging: Boolean
)

/**
 * Allows MediaSessionManager.getActiveSessions() for the home media bar,
 * and caches live notifications (with messaging detection + live change callback)
 * for the dynamic inline Hub and Active Frames recent previews.
 */
class MediaNotificationListener : NotificationListenerService() {

    companion object {
        private const val MAX_CACHED = 100
        private val liveNotifs = CopyOnWriteArrayList<LiveNotifItem>()
        private val mainHandler = Handler(Looper.getMainLooper())
        @Volatile private var changeListener: (() -> Unit)? = null

        fun setChangeListener(listener: (() -> Unit)?) {
            changeListener = listener
        }

        private fun notifyChanged() {
            val cb = changeListener ?: return
            mainHandler.post { try { cb() } catch (_: Exception) {} }
        }

        fun getSnapshot(): List<LiveNotifItem> =
            liveNotifs.sortedByDescending { it.postTime }

        fun latestForPackage(pkg: String): LiveNotifItem? =
            liveNotifs.filter { it.packageName == pkg }.maxByOrNull { it.postTime }

        fun countForPackage(pkg: String): Int =
            liveNotifs.count { it.packageName == pkg }

        fun totalCount(): Int = liveNotifs.size
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshAll()
        notifyChanged()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val item = toItem(sbn) ?: return
        liveNotifs.removeAll { it.key == item.key }
        liveNotifs.add(0, item)
        while (liveNotifs.size > MAX_CACHED) {
            liveNotifs.removeAt(liveNotifs.lastIndex)
        }
        notifyChanged()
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
                toItem(sbn)?.let { liveNotifs.add(it) }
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
            ?.take(4)
            ?.joinToString(" · ")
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
        val isMessaging = cat == Notification.CATEGORY_MESSAGE ||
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
            isMessaging = isMessaging
        )
    }
}
