package io.github.quietflow.ui

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.quietflow.AppMeta
import io.github.quietflow.R
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.ui.components.GenericCompatibilityDialog
import io.github.quietflow.ui.theme.TransitionStyle
import io.github.quietflow.update.UpdateCheckStatus
import kotlin.math.PI
import kotlin.math.sin

private val RAINBOW_STRIPES = listOf(
    Color(0xFFE40303),
    Color(0xFFFF8C00),
    Color(0xFFFFED00),
    Color(0xFF008026),
    Color(0xFF24408E),
    Color(0xFF732982),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AboutScreen(
    state: HeadsetState,
    transitionStyle: TransitionStyle,
    updateStatus: UpdateCheckStatus,
    onCheckUpdate: () -> Unit,
    onBack: () -> Unit,
    onShareProbeReport: () -> Unit,
    onOpenAdapters: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var showGuideDialog by remember { mutableStateOf(false) }

    val motionEnabled = transitionStyle != TransitionStyle.NONE
    val tiltState = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(context, motionEnabled) {
        if (!motionEnabled) {
            tiltState.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose {}
        }

        val listener = object : SensorEventListener {
            private var smoothX = 0f
            private var smoothY = 0f

            override fun onSensorChanged(event: SensorEvent) {
                val nx = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                val ny = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
                smoothX += 0.14f * (nx - smoothX)
                smoothY += 0.14f * (ny - smoothY)
                tiltState.value = Offset(smoothX, smoothY)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    val shimmerPhaseState: State<Float> = if (motionEnabled) {
        val infiniteTransition = rememberInfiniteTransition(label = "rainbowWave")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wavePhase",
        )
    } else {
        remember { mutableStateOf(0f) }
    }

    val performTick = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val openUrl: (String) -> Unit = { url ->
        performTick()
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    val heroCardBg = MaterialTheme.colorScheme.surfaceContainerLow

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                        )
                    }
                },
                title = {
                    Text(
                        text = "关于漫流",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Hero Brand Presentation with tilted gyro-responsive rainbow backdrop
            Surface(
                color = heroCardBg,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.clip(RoundedCornerShape(28.dp))) {
                    GyroRainbowBackdrop(
                        tiltState = tiltState,
                        phaseState = shimmerPhaseState,
                        surfaceOverlayColor = heroCardBg,
                        modifier = Modifier.matchParentSize(),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        QuietFlowLogoBadge(modifier = Modifier.size(76.dp))

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = AppMeta.APP_NAME,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(
                                text = "${AppMeta.APP_EN_NAME} · v${AppMeta.VERSION_NAME}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "开源、零追踪、无妥协的 Material Design 3 独立漫步者蓝牙耳机控制客户端。" +
                                "仅通过基础蓝牙协议直连实现，零追踪与广告，仅在需要时可选连接 GitHub 检查更新，提供与原生 Android 一致的设计语言和触感反馈。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Free Software & Official GNU Head Vector Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.size(58.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_gnu_head),
                                    contentDescription = "GNU",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GNU GPL v3.0+",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "help your neighbors！",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { openUrl("https://www.gnu.org/licenses/gpl-3.0.html") },
                        ) {
                            Text("查看 GPL-3.0 协议全文")
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .size(16.dp),
                            )
                        }
                        TextButton(
                            onClick = {
                                performTick()
                                showGuideDialog = true
                            },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(" 新机适配指南", modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }

            // Updates, Community & Adaptation
            val updateSubtitle = when (updateStatus) {
                UpdateCheckStatus.Idle -> "当前版本 v${AppMeta.VERSION_NAME}，点击检查 GitHub 新版本"
                UpdateCheckStatus.Checking -> "正在从 GitHub 检查更新…"
                is UpdateCheckStatus.UpToDate -> "已是最新版本 (${updateStatus.latestTag})"
                is UpdateCheckStatus.UpdateAvailable -> "发现新版本 ${updateStatus.info.tagName}"
                is UpdateCheckStatus.Error -> "检查失败：${updateStatus.message}"
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    ListItem(
                        modifier = Modifier.clickable(
                            enabled = updateStatus !is UpdateCheckStatus.Checking,
                        ) {
                            performTick()
                            onCheckUpdate()
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        headlineContent = { Text("检查更新") },
                        supportingContent = {
                            Text(
                                text = updateSubtitle,
                                color = if (updateStatus is UpdateCheckStatus.UpdateAvailable) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                        trailingContent = {
                            if (updateStatus is UpdateCheckStatus.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    ListItem(
                        modifier = Modifier.clickable {
                            performTick()
                            onShareProbeReport()
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        headlineContent = { Text("导出脱敏适配报告") },
                        supportingContent = { Text("附带机型特征与响应帧，帮助兼容更多耳机") },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }

            // Contact links in user's exact priority: Project Repo -> Issues -> Matrix -> Discord -> Email -> Blog
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "维护与联系",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        CompactLinkRow(
                            icon = Icons.Rounded.Code,
                            title = "源码仓库",
                            subtitle = "pgntgz/QuietFlow",
                            onClick = { openUrl(AppMeta.GITHUB_URL) },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        )
                        CompactLinkRow(
                            icon = Icons.Rounded.BugReport,
                            title = "问题反馈",
                            subtitle = "GitHub Issues",
                            onClick = { openUrl(AppMeta.REPO_ISSUES_URL) },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        )
                        CompactLinkRow(
                            icon = Icons.Rounded.Hub,
                            title = "Matrix",
                            subtitle = "@pgntgz:tchncs.de",
                            onClick = { openUrl(AppMeta.MATRIX_URL) },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        )
                        CompactLinkRow(
                            icon = Icons.Rounded.Forum,
                            title = "Discord",
                            subtitle = AppMeta.AUTHOR_NAME,
                            onClick = { openUrl(AppMeta.DISCORD_URL) },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        )
                        CompactLinkRow(
                            icon = Icons.Rounded.Email,
                            title = "邮箱",
                            subtitle = AppMeta.EMAIL,
                            onClick = { openUrl("mailto:${AppMeta.EMAIL}") },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        )
                        CompactLinkRow(
                            icon = Icons.Rounded.Public,
                            title = "博客",
                            subtitle = "pgntgz.org",
                            onClick = { openUrl(AppMeta.WEBSITE_URL) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showGuideDialog) {
        GenericCompatibilityDialog(
            deviceName = state.deviceName,
            isFallback = state.isGenericFallback,
            onDismiss = { showGuideDialog = false },
            onExportReport = onShareProbeReport,
            onOpenAdapters = onOpenAdapters,
        )
    }
}

@Composable
private fun GyroRainbowBackdrop(
    tiltState: State<Offset>,
    phaseState: State<Float>,
    surfaceOverlayColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val tilt = tiltState.value
        val phase = phaseState.value
        val w = size.width
        val h = size.height
        val shiftX = tilt.x * 26f
        val shiftY = tilt.y * 18f
        val angle = -20f + tilt.x * 6f

        rotate(degrees = angle, pivot = Offset(w * 0.5f, h * 0.4f)) {
            val bandHeight = (h * 0.145f)
            val totalHeight = bandHeight * RAINBOW_STRIPES.size
            val topStart = -totalHeight * 0.18f + shiftY
            val stripeLeft = -w * 0.45f + shiftX
            val stripeRight = w * 1.45f + shiftX

            RAINBOW_STRIPES.forEachIndexed { idx, stripeColor ->
                val y0 = topStart + idx * bandHeight
                val wave1 = sin(phase + idx * 0.65f) * 6f
                val wave2 = sin(phase + idx * 0.65f + 2.0f) * 6f
                val path = Path().apply {
                    moveTo(stripeLeft, y0 + wave1)
                    cubicTo(
                        w * 0.15f + shiftX,
                        y0 + wave2,
                        w * 0.65f + shiftX,
                        y0 - wave1,
                        stripeRight,
                        y0 + wave2,
                    )
                    lineTo(stripeRight, y0 + bandHeight + 1.5f + wave2)
                    cubicTo(
                        w * 0.65f + shiftX,
                        y0 + bandHeight + 1.5f - wave1,
                        w * 0.15f + shiftX,
                        y0 + bandHeight + 1.5f + wave2,
                        stripeLeft,
                        y0 + bandHeight + 1.5f + wave1,
                    )
                    close()
                }
                drawPath(
                    path = path,
                    color = stripeColor.copy(alpha = 0.24f),
                )
            }
        }

        // Gentle radial readability veil so text and badge always stay sharp
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    surfaceOverlayColor.copy(alpha = 0.46f),
                    surfaceOverlayColor.copy(alpha = 0.68f),
                    surfaceOverlayColor.copy(alpha = 0.92f),
                ),
            ),
            size = size,
        )
    }
}

@Composable
private fun QuietFlowLogoBadge(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier.clip(RoundedCornerShape(22.dp)),
    ) {
        val w = size.width
        val h = size.height
        val sx = w / 108f
        val sy = h / 108f

        drawRoundRect(
            color = Color(0xFF0E2429),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(24f * sx, 24f * sy),
        )

        // Outer Q-flow ring matching launcher vector asset
        drawArc(
            color = Color(0xFF80DCE8),
            startAngle = -35f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(32.5f * sx, 33.0f * sy),
            size = Size(42f * sx, 42f * sy),
            style = Stroke(width = 4.6f * sx, cap = StrokeCap.Round),
        )
        // Q-tail pulse
        drawLine(
            color = Color(0xFF4FD8EB),
            start = Offset(62.5f * sx, 62.5f * sy),
            end = Offset(74.5f * sx, 74.5f * sy),
            strokeWidth = 4.6f * sx,
            cap = StrokeCap.Round,
        )
        // Balanced spectrum bars
        drawLine(
            color = Color(0xFFE0F7FA),
            start = Offset(45.5f * sx, 48.5f * sy),
            end = Offset(45.5f * sx, 59.5f * sy),
            strokeWidth = 4.0f * sx,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color(0xFFE0F7FA),
            start = Offset(53.5f * sx, 43.0f * sy),
            end = Offset(53.5f * sx, 65.0f * sy),
            strokeWidth = 4.0f * sx,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color(0xFFB2EBF2),
            start = Offset(61.5f * sx, 47.5f * sy),
            end = Offset(61.5f * sx, 56.5f * sy),
            strokeWidth = 4.0f * sx,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun CompactLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        },
        headlineContent = { Text(text = title, style = MaterialTheme.typography.bodyMedium) },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
            }
        },
    )
}
