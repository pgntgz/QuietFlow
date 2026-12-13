package io.github.quietflow.media

import android.app.Notification
import android.graphics.drawable.Icon
import android.media.session.MediaSession
import android.os.Build
import android.service.notification.NotificationListenerService

/**
 * Minimal notification listener bound solely so MediaSessionManager can read
 * active media session metadata, transport controls, and the matching MediaStyle
 * notification smallIcon when the user grants access.
 * Non-media notifications are never read, inspected, or persisted.
 */
class QuietFlowMediaListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
    }

    override fun onListenerDisconnected() {
        if (activeInstance === this) {
            activeInstance = null
        }
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        super.onDestroy()
    }

    /**
     * Strictly filters active notifications to those carrying EXTRA_MEDIA_SESSION,
     * returning the player's monochrome smallIcon (matching AOSP SystemUI media card).
     */
    fun findMediaNotificationSmallIcon(
        sessionToken: MediaSession.Token?,
        packageName: String?,
    ): Icon? {
        return runCatching {
            val notifications = activeNotifications ?: return null
            var pkgFallbackIcon: Icon? = null
            for (sbn in notifications) {
                val notification = sbn.notification ?: continue
                val extras = notification.extras ?: continue
                if (!extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) continue

                val token = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)
                }

                if (sessionToken != null && token == sessionToken) {
                    return notification.smallIcon
                }
                if (pkgFallbackIcon == null && !packageName.isNullOrBlank() && sbn.packageName == packageName) {
                    pkgFallbackIcon = notification.smallIcon
                }
            }
            pkgFallbackIcon
        }.getOrNull()
    }

    companion object {
        @Volatile
        var activeInstance: QuietFlowMediaListenerService? = null
            private set
    }
}
