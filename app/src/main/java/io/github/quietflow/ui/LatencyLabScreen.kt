package io.github.quietflow.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.quietflow.protocol.AggressiveLatencyOptions
import io.github.quietflow.protocol.HeadsetState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LatencyLabScreen(
    state: HeadsetState,
    options: AggressiveLatencyOptions,
    onBack: () -> Unit,
    onToggleBoost: (Boolean) -> Unit,
    onUpdateOptions: ((AggressiveLatencyOptions) -> AggressiveLatencyOptions) -> Unit,
    onReprobeRoot: () -> Unit,
) {
    val view = LocalView.current
    val boost = state.latencyBoost

    val performTick = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val heroColor by animateColorAsState(
        targetValue = if (boost.enabled) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "latencyHeroColor",
    )
    val heroTextColor = if (boost.enabled) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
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
                        text = "音游极速模式",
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
            // Master Switch Hero Card
            Surface(
                onClick = {
                    performTick()
                    onToggleBoost(!boost.enabled)
                },
                color = heroColor,
                contentColor = heroTextColor,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        color = if (boost.enabled) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (boost.enabled) {
                            MaterialTheme.colorScheme.onTertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (boost.enabled) "音游极速模式运行中" else "开启音游极速模式",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = boost.statusNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = heroTextColor.copy(alpha = 0.8f),
                        )
                    }
                    Switch(
                        checked = boost.enabled,
                        onCheckedChange = {
                            performTick()
                            onToggleBoost(it)
                        },
                    )
                }
            }

            // Root Status
            if (boost.rootAvailable != true) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("未检测到 Root 授权", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "无 Root 时仍会联动耳机硬件游戏模式；若需底层音频调度，请在 APatch/Magisk 放行后点检测。",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                performTick()
                                onReprobeRoot()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(" 检测", modifier = Modifier.padding(start = 2.dp))
                        }
                    }
                }
            }

            // Basic Linkage
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("基础联动", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    LatencyOptionRow(
                        title = "联动耳机硬件游戏模式",
                        subtitle = "开启极速时同步下发低延迟指令，关闭时自动还原",
                        checked = options.hardwareGameMode,
                        onCheckedChange = { checked ->
                            performTick()
                            onUpdateOptions { it.copy(hardwareGameMode = checked) }
                        },
                    )
                }
            }

            // Root Tweaks Configuration
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text("Root 极限低延迟调优", style = MaterialTheme.typography.titleSmall)
                        }
                        TextButton(
                            onClick = {
                                performTick()
                                onUpdateOptions {
                                    AggressiveLatencyOptions(
                                        hardwareGameMode = true,
                                        fixedPerformanceMode = true,
                                        disableDeepAudioBuffer = true,
                                        forceMmapExclusiveAudio = true,
                                        boostAudioProcessPriority = true,
                                        suppressWifiCoex = true,
                                        pauseBleBackgroundScan = true,
                                        enableComboDnd = true,
                                    )
                                }
                            },
                        ) {
                            Text("全开极限策略")
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "需 Root 授权。关闭模式或断开蓝牙后全部系统参数自动还原。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    LatencyOptionRow(
                        title = "固定性能调度与省电旁路",
                        subtitle = "开启 fixed-performance-mode 并暂时关闭省电模式",
                        checked = options.fixedPerformanceMode,
                        onCheckedChange = { checked ->
                            performTick()
                            onUpdateOptions { it.copy(fixedPerformanceMode = checked) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    LatencyOptionRow(
                        title = "禁用音频深缓冲与启用 A2DP 低延迟",
                        subtitle = "关闭 media deep buffer 并设置蓝牙 A2DP 低延迟属性",
                        checked = options.disableDeepAudioBuffer,
                        onCheckedChange = { checked ->
                            performTick()
                            onUpdateOptions { it.copy(disableDeepAudioBuffer = checked) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    LatencyOptionRow(
                        title = "AAudio 独占通路与关闭 Offload",
                        subtitle = "强制开启 MMAP 独占低延迟并禁用硬件解码缓存延迟",
                        checked = options.forceMmapExclusiveAudio,
                        onCheckedChange = { checked ->
                            performTick()
                            onUpdateOptions { it.copy(forceMmapExclusiveAudio = checked) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    LatencyOptionRow(
                        title = "音频与蓝牙进程最高调度优先级",
                        subtitle = "将 audioserver、蓝牙协议栈与 HAL 设为最高 CPU/IO 权重",
                        checked = options.boostAudioProcessPriority,
                        onCheckedChange = { checked ->
                            performTick()
                            onUpdateOptions { it.copy(boostAudioProcessPriority = checked) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    LatencyOptionRow(
                        title = "Wi-Fi 2.4GHz 共存干扰抑制",
                        subtitle = "开启低延迟 Wi-Fi 并屏蔽后台扫描减少蓝牙天线争抢",
                        checked = options.suppressWifiCoex,
                        onCheckedChange = { checked ->
                            performTick()
                            onUpdateOptions { it.copy(suppressWifiCoex = checked) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    LatencyOptionRow(
                        title = "暂停后台 BLE 扫描",
                        subtitle = "抑制同频低功耗无线广播干扰",
                        checked = options.pauseBleBackgroundScan,
                        onCheckedChange = { checked ->
                            performTick()
                            onUpdateOptions { it.copy(pauseBleBackgroundScan = checked) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    LatencyOptionRow(
                        title = "打歌免打扰保护",
                        subtitle = "启用仅闹钟免打扰，防止通知提示音混流打断或压低音量",
                        checked = options.enableComboDnd,
                        onCheckedChange = { checked ->
                            performTick()
                            onUpdateOptions { it.copy(enableComboDnd = checked) }
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LatencyOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
