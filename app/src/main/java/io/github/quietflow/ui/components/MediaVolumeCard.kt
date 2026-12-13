package io.github.quietflow.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.quietflow.ui.layout.CardSize
import kotlin.math.roundToInt

private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

@Composable
fun MediaVolumeCard(
    cardSize: CardSize = CardSize.LARGE,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val minVolume = remember(audioManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        } else {
            0
        }
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    var currentVolume by remember {
        mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
    }
    var lastNonZeroVolume by remember {
        mutableIntStateOf(currentVolume.takeIf { it > minVolume } ?: (maxVolume / 2).coerceAtLeast(1))
    }
    var isDragging by remember { mutableStateOf(false) }

    DisposableEffect(context, audioManager, lifecycleOwner) {
        val syncVolume = {
            if (!isDragging) {
                val vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                currentVolume = vol
                if (vol > minVolume) {
                    lastNonZeroVolume = vol
                }
            }
        }
        syncVolume()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                syncVolume()
            }
        }
        val filter = IntentFilter(ACTION_VOLUME_CHANGED)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                syncVolume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    val span = (maxVolume - minVolume).coerceAtLeast(1)
    val percent = (((currentVolume - minVolume).toFloat() / span.toFloat()) * 100f)
        .roundToInt()
        .coerceIn(0, 100)

    val volumeIcon = when {
        currentVolume <= minVolume -> Icons.AutoMirrored.Rounded.VolumeOff
        percent < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
        else -> Icons.AutoMirrored.Rounded.VolumeUp
    }

    val toggleMute = {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        val next = if (currentVolume > minVolume) {
            lastNonZeroVolume = currentVolume
            minVolume
        } else {
            lastNonZeroVolume.coerceIn(minVolume + 1, maxVolume)
        }
        currentVolume = next
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
    }

    val onSliderChange: (Float) -> Unit = { raw ->
        isDragging = true
        val rounded = raw.roundToInt().coerceIn(minVolume, maxVolume)
        if (rounded != currentVolume) {
            currentVolume = rounded
            if (rounded > minVolume) {
                lastNonZeroVolume = rounded
            }
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, rounded, 0)
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    when (cardSize) {
        CardSize.SQUARE -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(26.dp),
                modifier = modifier
                    .fillMaxWidth()
                    .height(184.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("媒体音量", style = MaterialTheme.typography.titleSmall)
                        IconButton(
                            onClick = toggleMute,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = volumeIcon,
                                contentDescription = if (currentVolume <= minVolume) "取消静音" else "静音",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold).merge(
                            TextStyle(fontFeatureSettings = "tnum"),
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Slider(
                        value = currentVolume.coerceIn(minVolume, maxVolume).toFloat(),
                        onValueChange = onSliderChange,
                        onValueChangeFinished = { isDragging = false },
                        valueRange = minVolume.toFloat()..maxVolume.toFloat(),
                        steps = (maxVolume - minVolume - 1).coerceAtLeast(0),
                    )
                }
            }
        }

        CardSize.COMPACT -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(22.dp),
                modifier = modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = toggleMute,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = volumeIcon,
                            contentDescription = if (currentVolume <= minVolume) "取消静音" else "静音",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Slider(
                        value = currentVolume.coerceIn(minVolume, maxVolume).toFloat(),
                        onValueChange = onSliderChange,
                        onValueChangeFinished = { isDragging = false },
                        valueRange = minVolume.toFloat()..maxVolume.toFloat(),
                        steps = (maxVolume - minVolume - 1).coerceAtLeast(0),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelLarge.merge(
                            TextStyle(fontFeatureSettings = "tnum"),
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        CardSize.LARGE -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = toggleMute,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = volumeIcon,
                                    contentDescription = if (currentVolume <= minVolume) "取消静音" else "静音",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text("媒体音量", style = MaterialTheme.typography.titleSmall)
                        }

                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.labelLarge.merge(
                                TextStyle(fontFeatureSettings = "tnum"),
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Slider(
                        value = currentVolume.coerceIn(minVolume, maxVolume).toFloat(),
                        onValueChange = onSliderChange,
                        onValueChangeFinished = { isDragging = false },
                        valueRange = minVolume.toFloat()..maxVolume.toFloat(),
                        steps = (maxVolume - minVolume - 1).coerceAtLeast(0),
                    )
                }
            }
        }
    }
}
