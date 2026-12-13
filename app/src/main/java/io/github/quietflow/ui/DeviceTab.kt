package io.github.quietflow.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.quietflow.automation.AutomationPreferences
import io.github.quietflow.protocol.ConnectionStatus
import io.github.quietflow.protocol.DeviceCapability
import io.github.quietflow.protocol.DeviceProfileRegistry
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.protocol.ShutdownTimer
import io.github.quietflow.protocol.formatCountdownSeconds
import io.github.quietflow.ui.components.ChannelContentionCard
import io.github.quietflow.ui.components.MediaVolumeCard
import io.github.quietflow.ui.layout.CardSize
import io.github.quietflow.ui.layout.DashboardModuleId
import io.github.quietflow.ui.layout.ModulePlacement
import io.github.quietflow.ui.layout.bentoDashboardItems
import io.github.quietflow.ui.theme.ControlOptionStyle
import io.github.quietflow.util.HapticHelper
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeviceTab(
    state: HeadsetState,
    autoPrefs: AutomationPreferences,
    controlOptionStyle: ControlOptionStyle,
    modules: List<ModulePlacement>,
    editMode: Boolean,
    onToggleEditMode: () -> Unit,
    onResetLayout: () -> Unit,
    onMoveModule: (DashboardModuleId, Int) -> Unit,
    onCycleModuleSize: (DashboardModuleId) -> Unit,
    onToggleModuleVisible: (DashboardModuleId) -> Unit,
    onTransferMediaToAudio: () -> Unit,
    mediaCard: @Composable (CardSize) -> Unit,
    onTakeOverFromOfficial: () -> Unit,
    onYieldAndShutdown: (launchOfficialPkg: String?) -> Unit,
    onEnterPairingMode: () -> Unit,
    onToggleControlLock: (Boolean) -> Unit,
    onSelectShutdownTimer: (ShutdownTimer) -> Unit,
    onChangePromptVolume: (Int) -> Unit,
    onOpenAutomation: () -> Unit,
    onOpenAdapters: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val connected = state.connectionStatus == ConnectionStatus.CONNECTED
    var promptSlider by remember(state.promptVolume) { mutableIntStateOf(state.promptVolume) }
    var showPairingConfirmDialog by remember { mutableStateOf(false) }

    val performTick = {
        HapticHelper.tick(context, view)
    }

    val autoSummary = buildList {
        if (autoPrefs.autoMediaNoiseEnabled) add("媒体联动")
        if (autoPrefs.autoLatencyEnabled && autoPrefs.autoLatencyPackages.isNotEmpty()) {
            add("${autoPrefs.autoLatencyPackages.size} 个极速规则")
        }
        if (autoPrefs.autoNoiseAppEnabled && autoPrefs.autoNoiseAppPackages.isNotEmpty()) {
            add("${autoPrefs.autoNoiseAppPackages.size} 个降噪规则")
        }
        if (autoPrefs.autoNoiseOnConnectEnabled) {
            add("连上切${autoPrefs.autoNoiseOnConnectMode.shortLabel}")
        }
        if (autoPrefs.lowBatteryThreshold > 0 && autoPrefs.lowBatteryDisableAnc) {
            add("${autoPrefs.lowBatteryThreshold}%低电关降噪")
        }
    }.joinToString(" · ").ifEmpty { "播放联动、应用感知与定时规则" }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Text(
                        text = "设备",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                },
                actions = {
                    if (editMode) {
                        TextButton(onClick = {
                            HapticHelper.heavyClick(context, view)
                            onResetLayout()
                        }) {
                            Text("恢复默认")
                        }
                    }
                    IconButton(onClick = {
                        HapticHelper.click(context, view)
                        onToggleEditMode()
                    }) {
                        Icon(
                            imageVector = if (editMode) Icons.Rounded.Check else Icons.Rounded.Edit,
                            contentDescription = if (editMode) "完成" else "编辑布局",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            bentoDashboardItems(
                tabIndex = 1,
                modules = modules,
                editMode = editMode,
                isModuleAvailable = { id ->
                    when (id) {
                        DashboardModuleId.SHUTDOWN_TIMER -> DeviceCapability.SHUTDOWN_TIMER in state.capabilities
                        DashboardModuleId.PROMPT_VOLUME -> DeviceCapability.PROMPT_VOLUME in state.capabilities
                        else -> true
                    }
                },
                onMoveModule = onMoveModule,
                onCycleSize = onCycleModuleSize,
                onToggleVisible = onToggleModuleVisible,
                onTransferMediaTab = onTransferMediaToAudio,
            ) { placement ->
                when (placement.id) {
                    DashboardModuleId.MEDIA_CONTROL -> mediaCard(placement.size)

                    DashboardModuleId.MEDIA_VOLUME -> MediaVolumeCard(cardSize = placement.size)

                    DashboardModuleId.CHANNEL_CONTENTION -> ChannelContentionCard(
                        state = state,
                        cardSize = placement.size,
                        onTakeOverFromOfficial = onTakeOverFromOfficial,
                        onYieldAndShutdown = onYieldAndShutdown,
                    )

                    DashboardModuleId.CONTROL_LOCK -> ControlLockCard(
                        checked = state.controlLockEnabled,
                        square = placement.size == CardSize.SQUARE,
                        onToggle = { next ->
                            performTick()
                            onToggleControlLock(next)
                        },
                    )

                    DashboardModuleId.SHUTDOWN_TIMER -> ShutdownTimerCard(
                        state = state,
                        connected = connected,
                        optionStyle = controlOptionStyle,
                        onSelectShutdownTimer = { timer ->
                            performTick()
                            onSelectShutdownTimer(timer)
                        },
                    )

                    DashboardModuleId.PROMPT_VOLUME -> {
                        val volRange = remember(state.activeProfileId) {
                            DeviceProfileRegistry.byId(state.activeProfileId).promptVolumeRange
                        }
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
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text("提示音量", style = MaterialTheme.typography.titleSmall)
                                    }
                                    Text(
                                        text = "${promptSlider.coerceIn(volRange)} / ${volRange.last}",
                                        style = MaterialTheme.typography.labelLarge.merge(
                                            TextStyle(fontFeatureSettings = "tnum"),
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = promptSlider.coerceIn(volRange).toFloat(),
                                    onValueChange = { raw ->
                                        val rounded = raw.roundToInt().coerceIn(volRange)
                                        if (rounded != promptSlider) {
                                            promptSlider = rounded
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                    },
                                    onValueChangeFinished = {
                                        onChangePromptVolume(promptSlider.coerceIn(volRange))
                                    },
                                    valueRange = volRange.first.toFloat()..volRange.last.toFloat(),
                                    steps = (volRange.last - volRange.first - 1).coerceAtLeast(0),
                                    enabled = connected,
                                )
                            }
                        }
                    }

                    DashboardModuleId.DEVICE_SHORTCUTS -> DeviceShortcutsCard(
                        connected = connected,
                        autoSummary = autoSummary,
                        activeProfileName = state.activeProfileName,
                        onRequestPairingMode = {
                            performTick()
                            showPairingConfirmDialog = true
                        },
                        onOpenAutomation = {
                            performTick()
                            onOpenAutomation()
                        },
                        onOpenAdapters = {
                            performTick()
                            onOpenAdapters()
                        },
                    )

                    else -> Unit
                }
            }

            item(key = "device_bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showPairingConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showPairingConfirmDialog = false },
            title = { Text("进入蓝牙配对模式") },
            text = {
                Text("耳机将断开与本机的连接，并进入可被其他设备搜索配对的状态。")
            },
            dismissButton = {
                TextButton(onClick = { showPairingConfirmDialog = false }) {
                    Text("取消")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPairingConfirmDialog = false
                        HapticHelper.heavyClick(context, view)
                        onEnterPairingMode()
                    },
                ) {
                    Text("进入配对")
                }
            },
        )
    }
}

@Composable
private fun ControlLockCard(
    checked: Boolean,
    square: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    if (square) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(184.dp)
                .clickable { onToggle(!checked) },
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
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Switch(checked = checked, onCheckedChange = onToggle)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "锁定控制权",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (checked) "已拦截耳机误触" else "允许耳机触控",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        return
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle(!checked) }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("锁定手机控制权", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "拦截耳机误触导致的模式变更，自动恢复当前设定",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = onToggle)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShutdownTimerCard(
    state: HeadsetState,
    connected: Boolean,
    optionStyle: ControlOptionStyle,
    onSelectShutdownTimer: (ShutdownTimer) -> Unit,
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
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text("定时关机", style = MaterialTheme.typography.titleSmall)
                }
                state.shutdownRemainingSeconds?.let { rem ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = "${formatCountdownSeconds(rem)} 后关机",
                            style = MaterialTheme.typography.labelMedium.merge(
                                TextStyle(fontFeatureSettings = "tnum"),
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                } ?: Text(
                    text = state.shutdownTimer.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (optionStyle == ControlOptionStyle.MULTI_ROW) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ShutdownTimer.entries.forEach { timer ->
                        FilterChip(
                            selected = state.shutdownTimer == timer,
                            enabled = connected,
                            onClick = { onSelectShutdownTimer(timer) },
                            label = { Text(timer.label) },
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ShutdownTimer.entries.forEach { timer ->
                        val selected = state.shutdownTimer == timer
                        val bg by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "timerBg",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "timerFg",
                        )
                        val shortCode = when (timer) {
                            ShutdownTimer.OFF -> "关"
                            ShutdownTimer.MIN_10 -> "10m"
                            ShutdownTimer.MIN_20 -> "20m"
                            ShutdownTimer.MIN_30 -> "30m"
                            ShutdownTimer.MIN_60 -> "1h"
                            ShutdownTimer.MIN_90 -> "1.5h"
                        }
                        Surface(
                            onClick = { onSelectShutdownTimer(timer) },
                            enabled = connected,
                            color = bg,
                            contentColor = fg,
                            shape = RoundedCornerShape(14.dp),
                            border = if (selected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            } else {
                                null
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            if (optionStyle == ControlOptionStyle.SINGLE_ROW_ICON_LABEL) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = if (timer == ShutdownTimer.OFF) {
                                            Icons.Rounded.TimerOff
                                        } else {
                                            Icons.Rounded.Timer
                                        },
                                        contentDescription = timer.label,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = shortCode,
                                        style = MaterialTheme.typography.labelSmall.merge(
                                            TextStyle(fontFeatureSettings = "tnum"),
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (timer == ShutdownTimer.OFF) {
                                        Icon(
                                            imageVector = Icons.Rounded.TimerOff,
                                            contentDescription = timer.label,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Text(
                                            text = shortCode,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            ).merge(TextStyle(fontFeatureSettings = "tnum")),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceShortcutsCard(
    connected: Boolean,
    autoSummary: String,
    activeProfileName: String,
    onRequestPairingMode: () -> Unit,
    onOpenAutomation: () -> Unit,
    onOpenAdapters: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = connected, onClick = onRequestPairingMode)
                    .alpha(if (connected) 1f else 0.5f)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.BluetoothSearching,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("蓝牙配对模式", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (connected) "断开当前连接并使耳机进入配对状态" else "连接耳机后可用",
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

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAutomation)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("场景自动化", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = autoSummary,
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

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAdapters)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DevicesOther,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("机型适配与诊断", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "当前：$activeProfileName",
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
