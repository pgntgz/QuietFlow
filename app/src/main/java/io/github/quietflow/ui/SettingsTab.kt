package io.github.quietflow.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.quietflow.AppMeta
import io.github.quietflow.protocol.DeviceCapability
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.service.NotificationPreferences
import io.github.quietflow.ui.theme.AppearancePreferences
import io.github.quietflow.ui.theme.ControlOptionStyle
import io.github.quietflow.ui.theme.MediaWidgetPosition
import io.github.quietflow.ui.theme.ThemeMode
import io.github.quietflow.update.UpdateCheckStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTab(
    state: HeadsetState,
    appearance: AppearancePreferences,
    notifPrefs: NotificationPreferences,
    hasMediaListenerAccess: Boolean,
    updateStatus: UpdateCheckStatus,
    onUpdateAppearance: ((AppearancePreferences) -> AppearancePreferences) -> Unit,
    onToggleNotificationEnabled: (Boolean) -> Unit,
    onToggleControlLock: (Boolean) -> Unit,
    onOpenMediaListenerSettings: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenNotification: () -> Unit,
    onOpenAutomation: () -> Unit,
    onOpenAdapters: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val view = LocalView.current

    val performTick = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val appearanceSummary = buildList {
        add(if (appearance.dynamicColor) "壁纸取色" else appearance.colorSeed.label)
        add(appearance.transitionStyle.label)
    }.joinToString(" · ")

    val notifSummary = if (!notifPrefs.enabled) {
        "已关闭"
    } else if (DeviceCapability.NOISE_CONTROL in state.capabilities) {
        notifPrefs.quickModes.joinToString(" / ") { it.shortLabel }
    } else {
        "游戏模式 · 切换音效"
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
                    Text(
                        text = "设置",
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
            // Section 1: Everyday Settings (Directly Adjustable)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "常用设置",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "主题明暗",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val modes = ThemeMode.entries
                                modes.forEachIndexed { idx, mode ->
                                    SegmentedButton(
                                        selected = appearance.themeMode == mode,
                                        onClick = {
                                            performTick()
                                            onUpdateAppearance { it.copy(themeMode = mode) }
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = idx,
                                            count = modes.size,
                                        ),
                                        label = { Text(mode.label, maxLines = 1) },
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )

                        SettingsSwitchRow(
                            icon = Icons.Rounded.Contrast,
                            title = "纯黑深色背景",
                            subtitle = "深色模式下使用 OLED 纯黑底色",
                            checked = appearance.pureBlackDark,
                            onCheckedChange = { checked ->
                                performTick()
                                onUpdateAppearance { it.copy(pureBlackDark = checked) }
                            },
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )

                        SettingsSwitchRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "常驻快捷控制通知",
                            subtitle = "在通知栏保持静默快捷操作",
                            checked = notifPrefs.enabled,
                            onCheckedChange = { checked ->
                                performTick()
                                onToggleNotificationEnabled(checked)
                            },
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )

                        SettingsSwitchRow(
                            icon = Icons.Rounded.Lock,
                            title = "锁定手机控制权",
                            subtitle = "拦截耳机误触导致的模式变更",
                            checked = state.controlLockEnabled,
                            onCheckedChange = { checked ->
                                performTick()
                                onToggleControlLock(checked)
                            },
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )

                        SettingsSwitchRow(
                            icon = Icons.Rounded.Swipe,
                            title = "手势滑动切换页签",
                            subtitle = "左右滑动切换音频、设备与设置页面",
                            checked = appearance.swipeNavigationEnabled,
                            onCheckedChange = { checked ->
                                performTick()
                                onUpdateAppearance { it.copy(swipeNavigationEnabled = checked) }
                            },
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "控制选项排布",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val styles = ControlOptionStyle.entries
                                styles.forEachIndexed { idx, style ->
                                    SegmentedButton(
                                        selected = appearance.controlOptionStyle == style,
                                        onClick = {
                                            performTick()
                                            onUpdateAppearance { it.copy(controlOptionStyle = style) }
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = idx,
                                            count = styles.size,
                                        ),
                                        label = { Text(style.label, maxLines = 1) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Media Control Widget Placement
            val mediaWidgetEnabled = appearance.mediaWidgetPosition != MediaWidgetPosition.OFF
            val placementOptions = listOf(
                MediaWidgetPosition.AUDIO_TOP,
                MediaWidgetPosition.AUDIO_BOTTOM,
                MediaWidgetPosition.DEVICE_TOP,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "媒体播控",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        SettingsSwitchRow(
                            icon = Icons.Rounded.MusicNote,
                            title = "主页媒体控制卡片",
                            subtitle = if (mediaWidgetEnabled) {
                                "当前显示在${appearance.mediaWidgetPosition.label}"
                            } else {
                                "已关闭"
                            },
                            checked = mediaWidgetEnabled,
                            onCheckedChange = { enabled ->
                                performTick()
                                onUpdateAppearance { cur ->
                                    if (enabled) {
                                        val target = cur.lastEnabledMediaWidgetPosition
                                            .takeIf { it != MediaWidgetPosition.OFF }
                                            ?: MediaWidgetPosition.DEVICE_TOP
                                        cur.copy(mediaWidgetPosition = target)
                                    } else {
                                        val remembered = cur.mediaWidgetPosition
                                            .takeIf { it != MediaWidgetPosition.OFF }
                                            ?: cur.lastEnabledMediaWidgetPosition
                                        cur.copy(
                                            mediaWidgetPosition = MediaWidgetPosition.OFF,
                                            lastEnabledMediaWidgetPosition = remembered,
                                        )
                                    }
                                }
                            },
                        )

                        if (mediaWidgetEnabled) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "显示位置",
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    placementOptions.forEachIndexed { idx, pos ->
                                        SegmentedButton(
                                            selected = appearance.mediaWidgetPosition == pos,
                                            onClick = {
                                                performTick()
                                                onUpdateAppearance {
                                                    it.copy(
                                                        mediaWidgetPosition = pos,
                                                        lastEnabledMediaWidgetPosition = pos,
                                                    )
                                                }
                                            },
                                            shape = SegmentedButtonDefaults.itemShape(
                                                index = idx,
                                                count = placementOptions.size,
                                            ),
                                            label = { Text(pos.label, maxLines = 1) },
                                        )
                                    }
                                }
                            }

                            if (!hasMediaListenerAccess) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                )
                                SettingsListRow(
                                    icon = Icons.Rounded.NotificationsNone,
                                    title = "授权通知使用权",
                                    subtitle = "开启后可在卡片上显示专辑封面、歌名与进度条",
                                    onClick = {
                                        performTick()
                                        onOpenMediaListenerSettings()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Section 3: Detailed Configuration
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "详细配置",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        SettingsListRow(
                            icon = Icons.Rounded.Palette,
                            title = "外观与动效",
                            subtitle = appearanceSummary,
                            onClick = {
                                performTick()
                                onOpenAppearance()
                            },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                        SettingsListRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "常驻通知栏定制",
                            subtitle = notifSummary,
                            onClick = {
                                performTick()
                                onOpenNotification()
                            },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                        SettingsListRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "场景自动化",
                            subtitle = "媒体联动、音游感知与电量规则",
                            onClick = {
                                performTick()
                                onOpenAutomation()
                            },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                        SettingsListRow(
                            icon = Icons.Rounded.DevicesOther,
                            title = "机型适配与诊断",
                            subtitle = state.activeProfileName,
                            onClick = {
                                performTick()
                                onOpenAdapters()
                            },
                        )
                    }
                }
            }

            // Section 4: App Updates & About
            val updateSubtitle = when (updateStatus) {
                UpdateCheckStatus.Idle -> "当前版本 v${AppMeta.VERSION_NAME}"
                UpdateCheckStatus.Checking -> "正在从 GitHub 检查更新…"
                is UpdateCheckStatus.UpToDate -> "已是最新版本 (${updateStatus.latestTag})"
                is UpdateCheckStatus.UpdateAvailable -> "发现新版本 ${updateStatus.info.tagName}"
                is UpdateCheckStatus.Error -> "检查失败：${updateStatus.message}"
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "更新与关于",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Update,
                            title = "启动时自动检查更新",
                            subtitle = "关闭后仅在手动点击检查更新时联网查询",
                            checked = appearance.autoUpdateCheckEnabled,
                            onCheckedChange = { checked ->
                                performTick()
                                onUpdateAppearance { it.copy(autoUpdateCheckEnabled = checked) }
                            },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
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
                            headlineContent = { Text(text = "检查更新", style = MaterialTheme.typography.bodyLarge) },
                            supportingContent = {
                                Text(
                                    text = updateSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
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
                        SettingsListRow(
                            icon = Icons.Rounded.Info,
                            title = "关于${AppMeta.APP_NAME}",
                            subtitle = "v${AppMeta.VERSION_NAME} · ${AppMeta.LICENSE_NAME}",
                            onClick = {
                                performTick()
                                onOpenAbout()
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable { onCheckedChange(!checked) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        headlineContent = { Text(text = title, style = MaterialTheme.typography.bodyLarge) },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        },
    )
}

@Composable
private fun SettingsListRow(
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
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        headlineContent = {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
        },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}
