package com.volla.einklauncher

import android.service.notification.NotificationListenerService

/**
 * Allows MediaSessionManager.getActiveSessions() so the home media bar can display
 * live album artwork, track title/artist, and reliably control Play/Pause/Prev/Next
 * via MediaController.TransportControls.
 */
class MediaNotificationListener : NotificationListenerService()
