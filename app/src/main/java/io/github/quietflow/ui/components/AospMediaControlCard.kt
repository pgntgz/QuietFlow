package io.github.quietflow.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.quietflow.media.MediaPlaybackSnapshot
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AospMediaControlCard(
    snapshot: MediaPlaybackSnapshot,
    outputLabel: String,
    isHeadsetOutput: Boolean,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onGrantNotificationAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val hasArtwork = snapshot.albumArt != null

    val performTick = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val containerBg = if (hasArtwork) {
        Color(0xFF14181E)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val primaryTextColor = if (hasArtwork) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryTextColor = if (hasArtwork) {
        Color.White.copy(alpha = 0.80f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val pillBg = MaterialTheme.colorScheme.primaryContainer.copy(
        alpha = if (hasArtwork) 0.92f else 0.88f,
    )
    val pillFg = MaterialTheme.colorScheme.onPrimaryContainer

    val playCornerRadius by animateDpAsState(
        targetValue = if (snapshot.isPlaying) 22.dp else 14.dp,
        animationSpec = spring(),
        label = "aospPlayCorner",
    )

    val titleText = when {
        !snapshot.hasNotificationAccess -> "媒体播控"
        !snapshot.hasActiveSession -> "暂无正在播放的媒体"
        else -> snapshot.title ?: "未知曲目"
    }
    val subtitleText = when {
        !snapshot.hasNotificationAccess -> "快捷按键模式 · 授权后显示封面与进度"
        !snapshot.hasActiveSession -> "点击右侧播放或启动音乐应用"
        else -> snapshot.artist?.takeIf { it.isNotBlank() } ?: snapshot.appLabel ?: "正在播放"
    }

    Surface(
        color = containerBg,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 166.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp)),
        ) {
            // Artwork background + readability scrim matching AOSP QS media card
            if (snapshot.albumArt != null) {
                Image(
                    bitmap = snapshot.albumArt,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.42f),
                                    Color.Black.copy(alpha = 0.56f),
                                    Color.Black.copy(alpha = 0.78f),
                                ),
                            ),
                        ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                                ),
                            ),
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Top Bar: App/media badge pill on left + Output switcher pill on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = pillBg,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (snapshot.hasActiveSession) {
                                    Icons.Rounded.PlayArrow
                                } else {
                                    Icons.Rounded.MusicNote
                                },
                                contentDescription = null,
                                tint = pillFg,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    Surface(
                        color = pillBg,
                        shape = RoundedCornerShape(50),
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .widthIn(max = 170.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = if (isHeadsetOutput) {
                                    Icons.Rounded.Headphones
                                } else {
                                    Icons.Rounded.Smartphone
                                },
                                contentDescription = null,
                                tint = pillFg,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = outputLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = pillFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Middle Row: Title + Artist + AOSP Squircle Play/Pause
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Surface(
                        onClick = {
                            performTick()
                            onPlayPause()
                        },
                        color = pillBg,
                        shape = RoundedCornerShape(playCornerRadius),
                        modifier = Modifier.size(width = 56.dp, height = 46.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (snapshot.isPlaying) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = if (snapshot.isPlaying) "暂停" else "播放",
                                tint = pillFg,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                // Bottom Row: Prev + AOSP Seekbar + Next OR Progressive Notification Access Pill
                if (snapshot.hasNotificationAccess) {
                    MediaTransportRow(
                        snapshot = snapshot,
                        tint = primaryTextColor,
                        inactiveTrackColor = secondaryTextColor.copy(alpha = 0.35f),
                        onSkipPrevious = {
                            performTick()
                            onSkipPrevious()
                        },
                        onSkipNext = {
                            performTick()
                            onSkipNext()
                        },
                        onSeekTo = onSeekTo,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    performTick()
                                    onGrantNotificationAccess()
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsNone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "授权显示封面与进度",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    performTick()
                                    onSkipPrevious()
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "上一首",
                                    tint = primaryTextColor,
                                )
                            }
                            IconButton(
                                onClick = {
                                    performTick()
                                    onSkipNext()
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "下一首",
                                    tint = primaryTextColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaTransportRow(
    snapshot: MediaPlaybackSnapshot,
    tint: Color,
    inactiveTrackColor: Color,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var currentPosMs by remember(snapshot.title, snapshot.positionMs, snapshot.lastUpdateElapsedMs) {
        mutableStateOf(snapshot.interpolatedPositionMs())
    }

    LaunchedEffect(
        snapshot.isPlaying,
        snapshot.positionMs,
        snapshot.durationMs,
        snapshot.lastUpdateElapsedMs,
        isDragging,
    ) {
        currentPosMs = snapshot.interpolatedPositionMs()
        while (snapshot.isPlaying && snapshot.durationMs > 0L && !isDragging) {
            delay(500L)
            currentPosMs = snapshot.interpolatedPositionMs()
        }
    }

    val fraction = if (isDragging) {
        dragFraction
    } else if (snapshot.durationMs > 0L) {
        (currentPosMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val animateWave = snapshot.isPlaying && snapshot.hasActiveSession && !isDragging
    val waveAmpFactorState = animateFloatAsState(
        targetValue = if (animateWave) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "aospWaveAmp",
    )
    val wavePhaseState: State<Float> = if (animateWave) {
        val infiniteTransition = rememberInfiniteTransition(label = "aospWavePhase")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wavePhase",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(
            onClick = onSkipPrevious,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "上一首",
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }

        Slider(
            value = fraction,
            onValueChange = { next ->
                isDragging = true
                dragFraction = next.coerceIn(0f, 1f)
            },
            onValueChangeFinished = {
                val targetMs = (dragFraction * snapshot.durationMs).toLong()
                currentPosMs = targetMs
                isDragging = false
                if (snapshot.canSeek) {
                    onSeekTo(targetMs)
                }
            },
            enabled = snapshot.hasActiveSession && snapshot.canSeek,
            modifier = Modifier
                .weight(1f)
                .height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = tint,
                activeTrackColor = tint,
                inactiveTrackColor = inactiveTrackColor,
                disabledThumbColor = tint.copy(alpha = 0.4f),
                disabledActiveTrackColor = tint.copy(alpha = 0.4f),
                disabledInactiveTrackColor = inactiveTrackColor.copy(alpha = 0.4f),
            ),
            track = { sliderState ->
                val trackFraction = if (sliderState.valueRange.endInclusive > sliderState.valueRange.start) {
                    ((sliderState.value - sliderState.valueRange.start) /
                        (sliderState.valueRange.endInclusive - sliderState.valueRange.start))
                        .coerceIn(0f, 1f)
                } else {
                    0f
                }
                val wavePath = remember { Path() }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp),
                ) {
                    val w = size.width
                    val centerY = size.height / 2f
                    val activeX = (w * trackFraction).coerceIn(0f, w)
                    val strokePx = 2.8.dp.toPx()

                    // Inactive remaining track
                    if (activeX < w) {
                        drawLine(
                            color = inactiveTrackColor,
                            start = Offset(activeX, centerY),
                            end = Offset(w, centerY),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round,
                        )
                    }

                    // Active squiggly / wavy AOSP track
                    if (activeX > 0.5f) {
                        val ampPx = 2.6.dp.toPx() * waveAmpFactorState.value
                        if (ampPx < 0.15f) {
                            drawLine(
                                color = tint,
                                start = Offset(0f, centerY),
                                end = Offset(activeX, centerY),
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round,
                            )
                        } else {
                            val wavelengthPx = 22.dp.toPx()
                            val taperPx = 6.dp.toPx()
                            val phase = wavePhaseState.value
                            val k = (2.0 * PI / wavelengthPx).toFloat()
                            val stepPx = 3f

                            wavePath.rewind()
                            var x = 0f
                            var first = true
                            while (x < activeX) {
                                val distToEnd = (activeX - x).coerceAtLeast(0f)
                                val taper = (distToEnd / taperPx).coerceIn(0f, 1f)
                                val y = centerY + ampPx * taper * sin(x * k - phase)
                                if (first) {
                                    wavePath.moveTo(x, y)
                                    first = false
                                } else {
                                    wavePath.lineTo(x, y)
                                }
                                x += stepPx
                            }
                            wavePath.lineTo(activeX, centerY)

                            drawPath(
                                path = wavePath,
                                color = tint,
                                style = Stroke(
                                    width = strokePx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                    }
                }
            },
            thumb = {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(tint),
                )
            },
        )

        IconButton(
            onClick = onSkipNext,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "下一首",
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
