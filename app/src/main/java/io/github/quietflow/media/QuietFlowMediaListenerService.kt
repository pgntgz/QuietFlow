package io.github.quietflow.media

import android.service.notification.NotificationListenerService

/**
 * Minimal notification listener bound solely so MediaSessionManager can read
 * active media session metadata and transport controls when the user grants access.
 * Notifications themselves are never read, inspected, or persisted.
 */
class QuietFlowMediaListenerService : NotificationListenerService()
