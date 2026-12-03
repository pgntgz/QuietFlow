package io.github.quietflow.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.NoiseControlOff
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.quietflow.protocol.AckEvent
import io.github.quietflow.protocol.ConnectionStatus
import io.github.quietflow.protocol.DeviceCapability
import io.github.quietflow.protocol.DeviceProfileRegistry
import io.github.quietflow.protocol.EqPreset
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.protocol.NoiseControlMode
import io.github.quietflow.ui.components.EarbudHeroGraphic
import kotlinx.coroutines.flow.SharedFlow
import kotlin.math.roundToInt

enum class SubRoute {
    LATENCY_LAB,
    AUTOMATION,
    NOTIFICATION,
    APPEARANCE,
    DEVICE_ADAPTERS,
    ABOUT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTab(
    state: HeadsetState,
    showAcousticField: Boolean,
    ackEvents: SharedFlow<AckEvent>?,
    hasBluetoothPermission: Boolean,
    hasNotificationPermission: Boolean,
    topMediaCard: (@Composable () -> Unit)? = null,
    bottomMediaCard: (@Composable () -> Unit)? = null,
    onRequestPermissions: () -> Unit,
    onReconnect: () -> Unit,
    onSelectNoiseMode: (NoiseControlMode) -> Unit,
    onChangeAmbientLevel: (Int) -> Unit,
    onSelectEqPreset: (EqPreset) -> Unit,
    onToggleGameMode: (Boolean) -> Unit,
    onOpenLatencyLab: () -> Unit,
) {
    val view = LocalView.current

    LaunchedEffect(ackEvents) {
        ackEvents?.collect {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            }
        }
    }

    val performTick = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column {
                        Text(
                            text = state.deviceName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ConnectionStatusSubtitle(state = state)
                    }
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!hasBluetoothPermission || !hasNotificationPermission) {
                PermissionBannerCard(
                    missingBluetooth = !hasBluetoothPermission,
                    missingNotification = !hasNotificationPermission,
                    onRequest = onRequestPermissions,
                )
            }

            topMediaCard?.invoke()

            val activeProfile = remember(state.activeProfileId) {
                DeviceProfileRegistry.byId(state.activeProfileId)
            }

            HeroDeviceCard(
                state = state,
                isSingleBattery = activeProfile.isSingleBattery,
                showAcousticField = showAcousticField,
                onReconnect = {
                    performTick()
                    onReconnect()
                },
            )

            if (DeviceCapability.NOISE_CONTROL in state.capabilities) {
                NoiseControlSection(
                    activeMode = state.noiseMode,
                    supportedModes = activeProfile.supportedNoiseModes,
                    supportsAmbientLevel = DeviceCapability.AMBIENT_LEVEL in state.capabilities,
                    ambientLevel = state.ambientLevel,
                    enabled = state.connectionStatus == ConnectionStatus.CONNECTED,
                    onSelectMode = { mode ->
                        performTick()
                        onSelectNoiseMode(mode)
                    },
                    onAmbientLevelCommitted = onChangeAmbientLevel,
                )
            }

            if (DeviceCapability.EQ_PRESET in state.capabilities) {
                EqPresetSection(
                    activePreset = state.eqPreset,
                    supportedPresets = activeProfile.supportedEqPresets,
                    enabled = state.connectionStatus == ConnectionStatus.CONNECTED,
                    onSelect = { preset ->
                        performTick()
                        onSelectEqPreset(preset)
                    },
                )
            }

            LatencyGroupCard(
                state = state,
                onToggleGameMode = { enabled ->
                    performTick()
                    onToggleGameMode(enabled)
                },
                onOpenLatencyLab = {
                    performTick()
                    onOpenLatencyLab()
                },
            )

            bottomMediaCard?.invoke()

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ConnectionStatusSubtitle(state: HeadsetState) {
    val (dotColor, label) = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> {
            val rtt = state.lastRttMs?.let { " · ${it}ms" } ?: ""
            MaterialTheme.colorScheme.primary to "已连接$rtt"
        }
        ConnectionStatus.CONNECTING -> MaterialTheme.colorScheme.tertiary to "正在连接"
        ConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.outline to (state.statusMessage ?: "未连接")
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = if (state.connectionStatus == ConnectionStatus.CONNECTED) {
                Icons.Rounded.BluetoothConnected
            } else {
                Icons.Rounded.Bluetooth
            },
            contentDescription = null,
            tint = dotColor,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.merge(
                TextStyle(fontFeatureSettings = "tnum"),
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PermissionBannerCard(
    missingBluetooth: Boolean,
    missingNotification: Boolean,
    onRequest: () -> Unit,
) {
    val detail = buildList {
        if (missingBluetooth) add("附近设备连接权限")
        if (missingNotification) add("通知权限")
    }.joinToString("、")

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "需要系统授权",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                )
            }
            FilledTonalButton(onClick = onRequest) {
                Text("授权")
            }
        }
    }
}

@Composable
private fun HeroDeviceCard(
    state: HeadsetState,
    isSingleBattery: Boolean,
    showAcousticField: Boolean,
    onReconnect: () -> Unit,
) {
    val isBluetoothOff = state.statusMessage == "系统蓝牙未开启"
    val isDisconnected = state.connectionStatus == ConnectionStatus.DISCONNECTED
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EarbudHeroGraphic(
                noiseMode = state.noiseMode,
                connectionStatus = state.connectionStatus,
                isOverEar = isSingleBattery,
                isBluetoothOff = isBluetoothOff,
                showAcousticField = showAcousticField,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isDisconnected) {
                    if (isSingleBattery) {
                        BatteryPill(label = "电量", percentage = state.singleBattery)
                    } else {
                        BatteryPill(label = "L", percentage = state.leftBattery)
                        BatteryPill(label = "R", percentage = state.rightBattery)
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = if (isBluetoothOff) "系统蓝牙已关闭" else (state.statusMessage ?: "未连接耳机"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }

                if (state.connectionStatus != ConnectionStatus.CONNECTED) {
                    FilledTonalButton(onClick = onReconnect) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("重连")
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryPill(label: String, percentage: Int?) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(50),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.BatteryChargingFull,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "$label ${percentage?.let { "$it%" } ?: "--"}",
                style = MaterialTheme.typography.labelLarge.merge(
                    TextStyle(fontFeatureSettings = "tnum"),
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoiseControlSection(
    activeMode: NoiseControlMode,
    supportedModes: List<NoiseControlMode>,
    supportsAmbientLevel: Boolean,
    ambientLevel: Int,
    enabled: Boolean,
    onSelectMode: (NoiseControlMode) -> Unit,
    onAmbientLevelCommitted: (Int) -> Unit,
) {
    val view = LocalView.current
    var sliderLevel by remember(ambientLevel) { mutableIntStateOf(ambientLevel) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "降噪控制",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = activeMode.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                supportedModes.forEach { mode ->
                    NoiseModeTonalChip(
                        mode = mode,
                        selected = activeMode == mode,
                        enabled = enabled,
                        onClick = { onSelectMode(mode) },
                    )
                }
            }

            AnimatedVisibility(
                visible = supportsAmbientLevel && activeMode == NoiseControlMode.AMBIENT,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(),
            ) {
                Column(modifier = Modifier.padding(top = 14.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "环境声通透强度",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "$sliderLevel / 9",
                            style = MaterialTheme.typography.labelLarge.merge(
                                TextStyle(fontFeatureSettings = "tnum"),
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = sliderLevel.toFloat(),
                        onValueChange = { raw ->
                            val rounded = raw.roundToInt().coerceIn(1, 9)
                            if (rounded != sliderLevel) {
                                sliderLevel = rounded
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        },
                        onValueChangeFinished = {
                            onAmbientLevelCommitted(sliderLevel)
                        },
                        valueRange = 1f..9f,
                        steps = 7,
                        enabled = enabled,
                    )
                }
            }
        }
    }
}

@Composable
private fun NoiseModeTonalChip(
    mode: NoiseControlMode,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeChipContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeChipContent",
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(16.dp),
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = modeIcon(mode, selected),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = mode.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
            )
        }
    }
}

private fun modeIcon(mode: NoiseControlMode, selected: Boolean): ImageVector {
    return when (mode) {
        NoiseControlMode.DEEP_ANC ->
            if (selected) Icons.Rounded.NoiseControlOff else Icons.Outlined.NoiseControlOff
        NoiseControlMode.COMFORT_ANC ->
            if (selected) Icons.Rounded.Headphones else Icons.Outlined.Headphones
        NoiseControlMode.WIND_REDUCTION ->
            if (selected) Icons.Rounded.Air else Icons.Outlined.Air
        NoiseControlMode.AMBIENT ->
            if (selected) Icons.Rounded.Hearing else Icons.Outlined.Hearing
        NoiseControlMode.OFF ->
            if (selected) Icons.Rounded.DoNotDisturbOn else Icons.Outlined.DoNotDisturbOn
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EqPresetSection(
    activePreset: EqPreset,
    supportedPresets: List<EqPreset>,
    enabled: Boolean,
    onSelect: (EqPreset) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "音效设定",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Text(
                    text = if (activePreset == EqPreset.SYSTEM_DEFAULT) {
                        "由系统决定"
                    } else {
                        activePreset.label
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                supportedPresets.forEach { preset ->
                    val selected = activePreset == preset
                    val chipEnabled = enabled || preset == EqPreset.SYSTEM_DEFAULT
                    val containerColor by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "eqChipContainer",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "eqChipContent",
                    )
                    Surface(
                        onClick = { onSelect(preset) },
                        enabled = chipEnabled,
                        color = containerColor,
                        contentColor = contentColor,
                        shape = RoundedCornerShape(14.dp),
                        border = if (selected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
                        } else {
                            null
                        },
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LatencyGroupCard(
    state: HeadsetState,
    onToggleGameMode: (Boolean) -> Unit,
    onOpenLatencyLab: () -> Unit,
) {
    val connected = state.connectionStatus == ConnectionStatus.CONNECTED
    val hasGameMode = DeviceCapability.GAME_MODE in state.capabilities
    val active = state.gameModeEnabled

    val latencySummary = when {
        state.latencyBoost.enabled -> state.latencyBoost.statusNote
        state.latencyBoost.rootAvailable == true -> "Root 调度已就绪"
        else -> "系统音频与进程优先级调优"
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            if (hasGameMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = connected) { onToggleGameMode(!active) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "游戏模式",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        val gameSubtitle = when {
                            state.latencyBoost.enabled -> "音游极速模式联动中"
                            active -> "已开启"
                            else -> "已关闭"
                        }
                        Text(
                            text = gameSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = active,
                        enabled = connected,
                        onCheckedChange = onToggleGameMode,
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenLatencyLab)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "音游极速模式",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = latencySummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
