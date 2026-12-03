package io.github.quietflow.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.quietflow.automation.AppEntry
import io.github.quietflow.automation.AutomationManager
import io.github.quietflow.automation.AutomationPreferences
import io.github.quietflow.protocol.EqPreset
import io.github.quietflow.protocol.NoiseControlMode

private enum class PickerTarget {
    LATENCY_APPS,
    NOISE_APPS,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AutomationScreen(
    autoPrefs: AutomationPreferences,
    rootAvailable: Boolean?,
    onBack: () -> Unit,
    onUpdateAutoPrefs: ((AutomationPreferences) -> AutomationPreferences) -> Unit,
    onReprobeRoot: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var pickerTarget by remember { mutableStateOf<PickerTarget?>(null) }
    var installedApps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var hasUsageAccess by remember { mutableStateOf(AutomationManager.hasUsageAccessPermission(context)) }

    LaunchedEffect(Unit) {
        installedApps = AutomationManager.loadLaunchableApps(context)
        hasUsageAccess = AutomationManager.hasUsageAccessPermission(context)
    }

    val performTick = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val appLabelMap = remember(installedApps) {
        val presetMap = buildMap {
            AutomationManager.RHYTHM_PRESETS.forEach { preset ->
                preset.packageNames.forEach { pkg ->
                    put(pkg, preset.packageLabels[pkg] ?: preset.label)
                }
            }
        }
        installedApps.associate { it.packageName to it.label } + presetMap
    }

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
                        text = "自动化与场景规则",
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. App-aware Rhythm / Game Mode
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                text = "应用感知低延迟",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "进入指定应用自动开启低延迟，离开约 3 秒后还原",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoPrefs.autoLatencyEnabled,
                            onCheckedChange = { enabled ->
                                performTick()
                                hasUsageAccess = AutomationManager.hasUsageAccessPermission(context)
                                onUpdateAutoPrefs { it.copy(autoLatencyEnabled = enabled) }
                            },
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Trigger target: pure Game Mode vs Aggressive Rhythm Mode
                    Text(
                        text = "触发动作",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = autoPrefs.autoLatencyUseAggressiveBoost,
                            onClick = {
                                performTick()
                                onUpdateAutoPrefs { it.copy(autoLatencyUseAggressiveBoost = true) }
                            },
                            label = { Text("音游极速模式") },
                        )
                        FilterChip(
                            selected = !autoPrefs.autoLatencyUseAggressiveBoost,
                            onClick = {
                                performTick()
                                onUpdateAutoPrefs { it.copy(autoLatencyUseAggressiveBoost = false) }
                            },
                            label = { Text("仅硬件游戏模式") },
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Detection channel status
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val statusText = when {
                                rootAvailable == true -> "检测通道：Root 实时活动检测"
                                hasUsageAccess -> "检测通道：使用情况访问权限"
                                else -> "需要「使用情况访问权限」或 Root 授权以识别前台应用"
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (rootAvailable != true) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!hasUsageAccess) {
                                        FilledTonalButton(
                                            onClick = {
                                                context.startActivity(AutomationManager.usageAccessSettingsIntent())
                                            },
                                        ) {
                                            Text("开启使用情况权限")
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            performTick()
                                            hasUsageAccess = AutomationManager.hasUsageAccessPermission(context)
                                            onReprobeRoot()
                                        },
                                    ) {
                                        Text("重新检测 Root")
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "音游快捷预设",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AutomationManager.RHYTHM_PRESETS.forEach { preset ->
                            val selected = preset.packageNames.any { it in autoPrefs.autoLatencyPackages }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    performTick()
                                    onUpdateAutoPrefs { current ->
                                        val next = if (selected) {
                                            current.autoLatencyPackages - preset.packageNames.toSet()
                                        } else {
                                            current.autoLatencyPackages + preset.packageNames
                                        }
                                        current.copy(autoLatencyPackages = next)
                                    }
                                },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                                label = { Text(preset.label) },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    AppPackageListSection(
                        title = "已选应用 · ${autoPrefs.autoLatencyPackages.size}",
                        packages = autoPrefs.autoLatencyPackages,
                        appLabelMap = appLabelMap,
                        onAddClick = {
                            performTick()
                            pickerTarget = PickerTarget.LATENCY_APPS
                        },
                        onRemove = { pkg ->
                            performTick()
                            onUpdateAutoPrefs {
                                it.copy(autoLatencyPackages = it.autoLatencyPackages - pkg)
                            }
                        },
                    )
                }
            }

            // 2. App-aware Noise Mode
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NoiseControlOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("特定应用自动切换降噪", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "打开视频、通话或阅读软件时自动切降噪，退出自动还原",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoPrefs.autoNoiseAppEnabled,
                            onCheckedChange = { enabled ->
                                performTick()
                                onUpdateAutoPrefs { it.copy(autoNoiseAppEnabled = enabled) }
                            },
                        )
                    }

                    if (autoPrefs.autoNoiseAppEnabled) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            NoiseControlMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = autoPrefs.autoNoiseAppMode == mode,
                                    onClick = {
                                        performTick()
                                        onUpdateAutoPrefs { it.copy(autoNoiseAppMode = mode) }
                                    },
                                    label = { Text(mode.label) },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        AppPackageListSection(
                            title = "已选应用 · ${autoPrefs.autoNoiseAppPackages.size}",
                            packages = autoPrefs.autoNoiseAppPackages,
                            appLabelMap = appLabelMap,
                            onAddClick = {
                                performTick()
                                pickerTarget = PickerTarget.NOISE_APPS
                            },
                            onRemove = { pkg ->
                                performTick()
                                onUpdateAutoPrefs {
                                    it.copy(autoNoiseAppPackages = it.autoNoiseAppPackages - pkg)
                                }
                            },
                        )
                    }
                }
            }

            // 2.5 Media Playback Linked ANC
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("媒体播放联动降噪", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "播放音视频时开启降噪，暂停数秒后切换环境声或关闭",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoPrefs.autoMediaNoiseEnabled,
                            onCheckedChange = { enabled ->
                                performTick()
                                onUpdateAutoPrefs { it.copy(autoMediaNoiseEnabled = enabled) }
                            },
                        )
                    }

                    if (autoPrefs.autoMediaNoiseEnabled) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "开始播放时切换",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            NoiseControlMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = autoPrefs.autoMediaPlayMode == mode,
                                    onClick = {
                                        performTick()
                                        onUpdateAutoPrefs { it.copy(autoMediaPlayMode = mode) }
                                    },
                                    label = { Text(mode.label) },
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "暂停播放后切换",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            NoiseControlMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = autoPrefs.autoMediaPauseMode == mode,
                                    onClick = {
                                        performTick()
                                        onUpdateAutoPrefs { it.copy(autoMediaPauseMode = mode) }
                                    },
                                    label = { Text(mode.label) },
                                )
                            }
                        }
                    }
                }
            }

            // 3. On-connect Automation (Noise Mode + EQ)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BluetoothAudio,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("连接耳机自动切换降噪模式", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "耳机连上蓝牙时自动下发默认降噪档位",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoPrefs.autoNoiseOnConnectEnabled,
                            onCheckedChange = { enabled ->
                                performTick()
                                onUpdateAutoPrefs { it.copy(autoNoiseOnConnectEnabled = enabled) }
                            },
                        )
                    }

                    if (autoPrefs.autoNoiseOnConnectEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            NoiseControlMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = autoPrefs.autoNoiseOnConnectMode == mode,
                                    onClick = {
                                        performTick()
                                        onUpdateAutoPrefs { it.copy(autoNoiseOnConnectMode = mode) }
                                    },
                                    label = { Text(mode.label) },
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("连接耳机自动应用音效设定", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "每次重连时自动应用选定音效或保持「不干预」",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoPrefs.autoEqOnConnectEnabled,
                            onCheckedChange = { enabled ->
                                performTick()
                                onUpdateAutoPrefs { it.copy(autoEqOnConnectEnabled = enabled) }
                            },
                        )
                    }

                    if (autoPrefs.autoEqOnConnectEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            EqPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = autoPrefs.autoEqOnConnectPreset == preset,
                                    onClick = {
                                        performTick()
                                        onUpdateAutoPrefs { it.copy(autoEqOnConnectPreset = preset) }
                                    },
                                    label = { Text(preset.label) },
                                )
                            }
                        }
                    }
                }
            }

            // 4. Battery Protection & Disconnect Safety
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatterySaver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("低电量自动关闭降噪", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "任一侧耳机电量低于阈值时自动切为降噪关以延长续航",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoPrefs.lowBatteryDisableAnc,
                            onCheckedChange = { enabled ->
                                performTick()
                                onUpdateAutoPrefs {
                                    it.copy(
                                        lowBatteryDisableAnc = enabled,
                                        lowBatteryThreshold = if (enabled && it.lowBatteryThreshold == 0) 20 else it.lowBatteryThreshold,
                                    )
                                }
                            },
                        )
                    }

                    if (autoPrefs.lowBatteryDisableAnc) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15, 20, 30).forEach { threshold ->
                                FilterChip(
                                    selected = autoPrefs.lowBatteryThreshold == threshold,
                                    onClick = {
                                        performTick()
                                        onUpdateAutoPrefs { it.copy(lowBatteryThreshold = threshold) }
                                    },
                                    label = { Text("≤ $threshold%") },
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("断开蓝牙自动退出极速模式", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "断连时自动还原 Root 性能调度与音频属性，避免一直满血耗电",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoPrefs.autoResetBoostOnDisconnect,
                            onCheckedChange = { enabled ->
                                performTick()
                                onUpdateAutoPrefs { it.copy(autoResetBoostOnDisconnect = enabled) }
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    pickerTarget?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var query by remember { mutableStateOf("") }
        var includeSystem by remember { mutableStateOf(false) }

        val activeSet = when (target) {
            PickerTarget.LATENCY_APPS -> autoPrefs.autoLatencyPackages
            PickerTarget.NOISE_APPS -> autoPrefs.autoNoiseAppPackages
        }

        val filtered = remember(installedApps, query, includeSystem) {
            installedApps.filter { app ->
                (includeSystem || !app.isSystem) &&
                    (query.isBlank() ||
                        app.label.contains(query, ignoreCase = true) ||
                        app.packageName.contains(query, ignoreCase = true))
            }
        }

        ModalBottomSheet(
            onDismissRequest = { pickerTarget = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (target == PickerTarget.LATENCY_APPS) {
                            "选择触发低延迟的应用"
                        } else {
                            "选择触发降噪切换的应用"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    FilterChip(
                        selected = includeSystem,
                        onClick = { includeSystem = !includeSystem },
                        label = { Text("含系统应用") },
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                    },
                    placeholder = { Text("搜索应用名称或包名") },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val selected = app.packageName in activeSet
                        Surface(
                            onClick = {
                                performTick()
                                onUpdateAutoPrefs { current ->
                                    when (target) {
                                        PickerTarget.LATENCY_APPS -> {
                                            val next = if (selected) {
                                                current.autoLatencyPackages - app.packageName
                                            } else {
                                                current.autoLatencyPackages + app.packageName
                                            }
                                            current.copy(autoLatencyPackages = next)
                                        }
                                        PickerTarget.NOISE_APPS -> {
                                            val next = if (selected) {
                                                current.autoNoiseAppPackages - app.packageName
                                            } else {
                                                current.autoNoiseAppPackages + app.packageName
                                            }
                                            current.copy(autoNoiseAppPackages = next)
                                        }
                                    }
                                }
                            },
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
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

@Composable
private fun AppPackageListSection(
    title: String,
    packages: Set<String>,
    appLabelMap: Map<String, String>,
    onAddClick: () -> Unit,
    onRemove: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(onClick = onAddClick) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Text(" 从本机应用添加", modifier = Modifier.padding(start = 4.dp))
        }
    }

    if (packages.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                val sortedPkgs = packages.sorted()
                sortedPkgs.forEachIndexed { idx, pkg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp),
                        ) {
                            Text(
                                text = appLabelMap[pkg] ?: pkg,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = pkg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onRemove(pkg) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "移除",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (idx < sortedPkgs.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        )
                    }
                }
            }
        }
    }
}
