package io.github.quietflow.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import io.github.quietflow.protocol.ConnectionStatus
import io.github.quietflow.protocol.HeadsetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class MediaPlaybackSnapshot(
    val hasNotificationAccess: Boolean = false,
    val hasActiveSession: Boolean = false,
    val packageName: String? = null,
    val appLabel: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val lastUpdateElapsedMs: Long = 0L,
    val canSeek: Boolean = false,
    val albumArt: ImageBitmap? = null,
    val appIcon: ImageBitmap? = null,
    val appIconIsMonochrome: Boolean = true,
) {
    fun interpolatedPositionMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        if (durationMs <= 0L) return 0L
        val base = positionMs.coerceAtLeast(0L)
        if (!isPlaying || lastUpdateElapsedMs <= 0L) return base.coerceIn(0L, durationMs)
        val delta = ((nowElapsedMs - lastUpdateElapsedMs).coerceAtLeast(0L) * playbackSpeed.coerceAtLeast(0.25f)).toLong()
        return (base + delta).coerceIn(0L, durationMs)
    }
}

fun hasNotificationListenerAccess(context: Context): Boolean {
    return runCatching {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }.getOrDefault(false)
}

fun openNotificationListenerSettings(context: Context) {
    val specificIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
            putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(context, QuietFlowMediaListenerService::class.java).flattenToString(),
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    } else {
        null
    }
    val fallbackIntent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        if (specificIntent != null) {
            context.startActivity(specificIntent)
        } else {
            context.startActivity(fallbackIntent)
        }
    }.onFailure {
        runCatching { context.startActivity(fallbackIntent) }
    }
}

fun resolveOutputLabel(context: Context, headsetState: HeadsetState): Pair<String, Boolean> {
    if (headsetState.connectionStatus == ConnectionStatus.CONNECTED) {
        return headsetState.deviceName to true
    }
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    if (audioManager != null) {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val headsetDevice = outputs.firstOrNull { dev ->
            when (dev.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                -> true
                else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
        }
        if (headsetDevice != null) {
            val name = headsetDevice.productName?.toString()?.trim().orEmpty()
            return (name.ifEmpty { "耳机" }) to true
        }
    }
    return "本机" to false
}

class MediaControlBridge(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val sessionManager = appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val listenerComponent = ComponentName(appContext, QuietFlowMediaListenerService::class.java)

    private val _snapshot = MutableStateFlow(
        MediaPlaybackSnapshot(hasNotificationAccess = hasNotificationListenerAccess(appContext)),
    )
    val snapshot: StateFlow<MediaPlaybackSnapshot> = _snapshot.asStateFlow()

    private var activeStarted = false
    private var currentController: MediaController? = null
    private var lastArtSignature: String? = null
    private var cachedAlbumArt: ImageBitmap? = null
    private var artDecodeJob: Job? = null

    private var lastAppIconSignature: String? = null
    private var cachedAppIcon: ImageBitmap? = null
    private var cachedAppIconMono: Boolean = true
    private var appIconDecodeJob: Job? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishCurrentControllerState()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishCurrentControllerState()
        }

        override fun onSessionDestroyed() {
            refreshSessions()
        }
    }

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers.orEmpty())
    }

    fun start() {
        val access = hasNotificationListenerAccess(appContext)
        if (!access) {
            detachController()
            _snapshot.value = MediaPlaybackSnapshot(hasNotificationAccess = false)
            return
        }
        if (!activeStarted) {
            try {
                sessionManager?.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent)
                activeStarted = true
            } catch (_: SecurityException) {
                activeStarted = false
                _snapshot.value = MediaPlaybackSnapshot(hasNotificationAccess = false)
                return
            }
        }
        refreshSessions()
    }

    fun stop() {
        if (activeStarted) {
            runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
            activeStarted = false
        }
        detachController()
    }

    fun refreshAccessAndSessions() {
        val access = hasNotificationListenerAccess(appContext)
        if (!access) {
            stop()
            _snapshot.value = MediaPlaybackSnapshot(hasNotificationAccess = false)
        } else if (activeStarted) {
            refreshSessions()
        } else {
            start()
        }
    }

    fun playPause() {
        val controller = currentController
        if (controller != null) {
            val state = controller.playbackState?.state
            val controls = controller.transportControls
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                controls.pause()
            } else {
                controls.play()
            }
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
    }

    fun skipToNext() {
        val controller = currentController
        if (controller != null) {
            controller.transportControls.skipToNext()
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }
    }

    fun skipToPrevious() {
        val controller = currentController
        if (controller != null) {
            controller.transportControls.skipToPrevious()
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
    }

    fun seekTo(positionMs: Long) {
        currentController?.transportControls?.seekTo(positionMs.coerceAtLeast(0L))
    }

    private fun refreshSessions() {
        if (!hasNotificationListenerAccess(appContext)) {
            detachController()
            _snapshot.value = MediaPlaybackSnapshot(hasNotificationAccess = false)
            return
        }
        val controllers = try {
            sessionManager?.getActiveSessions(listenerComponent).orEmpty()
        } catch (_: SecurityException) {
            detachController()
            _snapshot.value = MediaPlaybackSnapshot(hasNotificationAccess = false)
            return
        }
        bindBestController(controllers)
    }

    private fun bindBestController(controllers: List<MediaController>) {
        val chosen = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            !extractTitle(it.metadata).isNullOrBlank()
        } ?: controllers.firstOrNull()

        if (chosen?.sessionToken != currentController?.sessionToken) {
            detachController()
            currentController = chosen
            chosen?.let { runCatching { it.registerCallback(controllerCallback) } }
        }
        publishCurrentControllerState()
    }

    private fun detachController() {
        currentController?.let { runCatching { it.unregisterCallback(controllerCallback) } }
        currentController = null
    }

    private fun publishCurrentControllerState() {
        val access = hasNotificationListenerAccess(appContext)
        if (!access) {
            _snapshot.value = MediaPlaybackSnapshot(hasNotificationAccess = false)
            return
        }

        val controller = currentController
        if (controller == null) {
            lastArtSignature = null
            cachedAlbumArt = null
            lastAppIconSignature = null
            cachedAppIcon = null
            cachedAppIconMono = true
            _snapshot.value = MediaPlaybackSnapshot(hasNotificationAccess = true, hasActiveSession = false)
            return
        }

        val metadata = controller.metadata
        val playback = controller.playbackState
        val pkg = controller.packageName
        val appLabel = resolveAppLabel(pkg)
        val title = extractTitle(metadata) ?: appLabel ?: "未知曲目"
        val artist = extractArtist(metadata)
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val stateCode = playback?.state ?: PlaybackState.STATE_NONE
        val isPlaying = stateCode == PlaybackState.STATE_PLAYING || stateCode == PlaybackState.STATE_BUFFERING
        val position = playback?.position?.coerceAtLeast(0L) ?: 0L
        val speed = playback?.playbackSpeed?.takeIf { it > 0f } ?: 1f
        val updateElapsed = playback?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()
        val canSeek = duration > 0L && playback != null && (playback.actions and PlaybackState.ACTION_SEEK_TO) != 0L

        val inlineBitmap = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val localUriStr = extractLocalArtUri(metadata)
        val artSig = "$pkg|$title|$artist|${inlineBitmap?.generationId ?: 0}|$localUriStr"

        if (artSig != lastArtSignature) {
            lastArtSignature = artSig
            artDecodeJob?.cancel()
            if (inlineBitmap == null && localUriStr == null) {
                cachedAlbumArt = null
            } else {
                val bitmapCopy = inlineBitmap?.let { runCatching { it.copy(it.config ?: Bitmap.Config.ARGB_8888, false) }.getOrNull() }
                artDecodeJob = scope.launch {
                    val decoded = decodeArtworkBitmap(bitmapCopy, localUriStr)
                    if (lastArtSignature == artSig) {
                        cachedAlbumArt = decoded
                        _snapshot.value = _snapshot.value.copy(albumArt = decoded)
                    }
                }
            }
        }

        val appIconSig = "$pkg|${controller.sessionToken.hashCode()}"
        if (appIconSig != lastAppIconSignature) {
            lastAppIconSignature = appIconSig
            appIconDecodeJob?.cancel()
            val token = controller.sessionToken
            appIconDecodeJob = scope.launch {
                val (decodedIcon, isMono) = decodeAppBadgeIcon(token, pkg)
                if (lastAppIconSignature == appIconSig) {
                    cachedAppIcon = decodedIcon
                    cachedAppIconMono = isMono
                    _snapshot.value = _snapshot.value.copy(
                        appIcon = decodedIcon,
                        appIconIsMonochrome = isMono,
                    )
                }
            }
        }

        _snapshot.value = MediaPlaybackSnapshot(
            hasNotificationAccess = true,
            hasActiveSession = true,
            packageName = pkg,
            appLabel = appLabel,
            title = title,
            artist = artist,
            isPlaying = isPlaying,
            positionMs = position,
            durationMs = duration,
            playbackSpeed = speed,
            lastUpdateElapsedMs = updateElapsed,
            canSeek = canSeek,
            albumArt = cachedAlbumArt,
            appIcon = cachedAppIcon,
            appIconIsMonochrome = cachedAppIconMono,
        )
    }

    private suspend fun decodeAppBadgeIcon(
        sessionToken: android.media.session.MediaSession.Token?,
        packageName: String?,
    ): Pair<ImageBitmap?, Boolean> = withContext(Dispatchers.Default) {
        // Priority 1: Exact AOSP MediaStyle notification smallIcon (monochrome vector)
        val notifIcon = QuietFlowMediaListenerService.activeInstance
            ?.findMediaNotificationSmallIcon(sessionToken, packageName)
        if (notifIcon != null) {
            val drawable = runCatching { notifIcon.loadDrawable(appContext) }.getOrNull()
            val bmp = drawable?.let { drawableToBitmap(it, 64) }
            if (bmp != null) {
                return@withContext bmp.asImageBitmap() to true
            }
        }

        if (packageName.isNullOrBlank()) return@withContext null to true

        // Priority 2: Android 13+ AdaptiveIconDrawable monochrome layer
        val appDrawable = runCatching { appContext.packageManager.getApplicationIcon(packageName) }.getOrNull()
        if (appDrawable != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                appDrawable is AdaptiveIconDrawable
            ) {
                val mono = appDrawable.monochrome
                if (mono != null) {
                    val bmp = drawableToBitmap(mono, 64)
                    if (bmp != null) {
                        return@withContext bmp.asImageBitmap() to true
                    }
                }
            }
            // Priority 3: Fallback to full-color app icon
            val bmp = drawableToBitmap(appDrawable, 64)
            if (bmp != null) {
                return@withContext bmp.asImageBitmap() to false
            }
        }
        null to true
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap? {
        return runCatching {
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            bmp
        }.getOrNull()
    }

    private suspend fun decodeArtworkBitmap(
        inlineBitmap: Bitmap?,
        localUriStr: String?,
    ): ImageBitmap? = withContext(Dispatchers.Default) {
        val raw = inlineBitmap ?: localUriStr?.let { uriStr ->
            runCatching {
                val uri = Uri.parse(uriStr)
                val scheme = uri.scheme?.lowercase()
                if (scheme == "content" || scheme == "file") {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                } else {
                    null
                }
            }.getOrNull()
        } ?: return@withContext null

        val maxDim = 480
        val w = raw.width
        val h = raw.height
        val scaled = if (w > maxDim || h > maxDim) {
            val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
            Bitmap.createScaledBitmap(
                raw,
                (w * scale).toInt().coerceAtLeast(1),
                (h * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            raw
        }
        scaled.asImageBitmap()
    }

    private fun extractTitle(metadata: MediaMetadata?): String? {
        if (metadata == null) return null
        return listOf(
            MediaMetadata.METADATA_KEY_TITLE,
            MediaMetadata.METADATA_KEY_DISPLAY_TITLE,
        ).firstNotNullOfOrNull { key ->
            metadata.getString(key)?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    private fun extractArtist(metadata: MediaMetadata?): String? {
        if (metadata == null) return null
        return listOf(
            MediaMetadata.METADATA_KEY_ARTIST,
            MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
            MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
            MediaMetadata.METADATA_KEY_ALBUM,
        ).firstNotNullOfOrNull { key ->
            metadata.getString(key)?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    private fun extractLocalArtUri(metadata: MediaMetadata?): String? {
        if (metadata == null) return null
        val candidates = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
            MediaMetadata.METADATA_KEY_ART_URI,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
        )
        for (key in candidates) {
            val raw = metadata.getString(key)?.trim().orEmpty()
            if (raw.startsWith("content://", ignoreCase = true) || raw.startsWith("file://", ignoreCase = true)) {
                return raw
            }
        }
        return null
    }

    private fun resolveAppLabel(packageName: String?): String? {
        if (packageName.isNullOrBlank()) return null
        return runCatching {
            val pm = appContext.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(appInfo).toString()
        }.getOrNull()
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val am = audioManager ?: return
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }
}
