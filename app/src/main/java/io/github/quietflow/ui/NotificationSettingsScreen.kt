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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.quietflow.protocol.DeviceCapability
import io.github.quietflow.protocol.DeviceProfileRegistry
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.protocol.NoiseControlMode
import io.github.quietflow.protocol.formatCountdownSeconds
import io.github.quietflow.service.NotificationPreferences

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotificationSettingsScreen(
    state: HeadsetState,
    notifPrefs: NotificationPreferences,
    onBack: () -> Unit,
    onToggleNotificationEnabled: (Boolean) -> Unit,
    onChangeNotificationQuickModes: (List<NoiseControlMode>) -> Unit,
    onChangeSubtitleOptions: (showEq: Boolean, showCountdown: Boolean) -> Unit,
) {
    val view = LocalView.current
    val performTick = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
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
                        text = "常驻通知栏定制",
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
            // Live Notification Preview
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "通知样式实时预览",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    val activeProfile = remember(state.activeProfileId) {
                        DeviceProfileRegistry.byId(state.activeProfileId)
                    }
                    val hasNoise = DeviceCapability.NOISE_CONTROL in state.capabilities
                    val boostSuffix = if (state.latencyBoost.enabled) " · 极速" else ""
                    val previewTitle = if (hasNoise) {
                        "${state.deviceName} · ${state.noiseMode.label}$boostSuffix"
                    } else {
                        val primaryStatus = if (state.gameModeEnabled) "游戏模式开" else "已连接"
                        "${state.deviceName} · $primaryStatus$boostSuffix"
                    }
                    Text(
                        text = previewTitle,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    val previewSubtitle = buildList {
                        if (activeProfile.isSingleBattery) {
                            add("电量 ${state.singleBattery ?: 100}%")
                        } else {
                            val l = state.leftBattery?.let { "左 $it%" } ?: "左 100%"
                            val r = state.rightBattery?.let { "右 $it%" } ?: "右 100%"
                            add("$l · $r")
                        }
                        if (notifPrefs.showEqInSubtitle) add(state.eqPreset.label)
                        if (notifPrefs.showCountdownInSubtitle) {
                            val cd = state.shutdownRemainingSeconds?.let(::formatCountdownSeconds) ?: "09:45"
                            if (state.shutdownRemainingSeconds != null) {
                                add("$cd 关机")
                            }
                        }
                    }.joinToString(" · ")
                    Text(
                        text = previewSubtitle,
                        style = MaterialTheme.typography.bodySmall.merge(
                            TextStyle(fontFeatureSettings = "tnum"),
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (hasNoise) {
                            val previewModes = notifPrefs.quickModes
                                .filter { it in activeProfile.supportedNoiseModes }
                                .ifEmpty { activeProfile.supportedNoiseModes }
                                .take(3)
                            previewModes.forEach { mode ->
                                val label = if (state.noiseMode == mode) {
                                    "${mode.shortLabel} (关)"
                                } else {
                                    mode.shortLabel
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            Text(
                                text = if (state.gameModeEnabled) "游戏 (关)" else "游戏 (开)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "切换音效",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // Master switch + 3 quick action buttons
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "启用常驻快捷控制通知",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "原生低功耗静默常驻，下拉即可直接切换模式",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = notifPrefs.enabled,
                            onCheckedChange = {
                                performTick()
                                onToggleNotificationEnabled(it)
                            },
                        )
                    }

                    if (notifPrefs.enabled) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (DeviceCapability.NOISE_CONTROL in state.capabilities) {
                            val supportedModes = remember(state.activeProfileId) {
                                DeviceProfileRegistry.byId(state.activeProfileId).supportedNoiseModes
                            }
                            Text(
                                text = "通知栏快捷按钮，最多选 3 项，再次点击当前模式自动关闭降噪",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                supportedModes.forEach { mode ->
                                    val selected = mode in notifPrefs.quickModes
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            performTick()
                                            val next = if (selected) {
                                                if (notifPrefs.quickModes.size > 1) {
                                                    notifPrefs.quickModes - mode
                                                } else {
                                                    notifPrefs.quickModes
                                                }
                                            } else {
                                                (notifPrefs.quickModes + mode).takeLast(3)
                                            }
                                            onChangeNotificationQuickModes(next)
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
                                        label = { Text(mode.label) },
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "当前设备无主动降噪功能，常驻通知栏将自动提供「游戏模式」与「切换音效」快捷按钮。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Subtitle info toggles
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "副标题附加信息",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "显示当前音效状态",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Switch(
                            checked = notifPrefs.showEqInSubtitle,
                            onCheckedChange = {
                                performTick()
                                onChangeSubtitleOptions(it, notifPrefs.showCountdownInSubtitle)
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "显示定时关机倒计时",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Switch(
                            checked = notifPrefs.showCountdownInSubtitle,
                            onCheckedChange = {
                                performTick()
                                onChangeSubtitleOptions(notifPrefs.showEqInSubtitle, it)
                            },
                        )
                    }
                }
            }
        }
    }
}
