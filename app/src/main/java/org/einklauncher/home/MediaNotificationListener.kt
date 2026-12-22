package org.einklauncher.home

import android.app.Notification
import android.app.PendingIntent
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
    val contentIntent: PendingIntent?
)

/**
 * Allows MediaSessionManager.getActiveSessions() for the home media bar,
 * and caches live notifications for the swipe Hub and Active Frames recent previews.
 */
class MediaNotificationListener : NotificationListenerService() {

    companion object {
        private val liveNotifs = CopyOnWriteArrayList<LiveNotifItem>()

        fun getSnapshot(): List<LiveNotifItem> =
            liveNotifs.sortedByDescending { it.postTime }

        fun latestForPackage(pkg: String): LiveNotifItem? =
            liveNotifs.filter { it.packageName == pkg }.maxByOrNull { it.postTime }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshAll()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val item = toItem(sbn) ?: return
        liveNotifs.removeAll { it.key == item.key }
        liveNotifs.add(0, item)
        if (liveNotifs.size > 40) {
            while (liveNotifs.size > 40) liveNotifs.removeAt(liveNotifs.lastIndex)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        liveNotifs.removeAll { it.key == sbn.key }
    }

    private fun refreshAll() {
        try {
            val active = activeNotifications ?: return
            liveNotifs.clear()
            for (sbn in active) {
                toItem(sbn)?.let { liveNotifs.add(it) }
            }
        } catch (_: Exception) {}
    }

    private fun toItem(sbn: StatusBarNotification): LiveNotifItem? {
        val pkg = sbn.packageName ?: return null
        if (pkg == packageName) return null
        val n = sbn.notification ?: return null
        val extras = n.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return null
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
            contentIntent = n.contentIntent
        )
    }
}
