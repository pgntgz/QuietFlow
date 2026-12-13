package io.github.quietflow.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import io.github.quietflow.bluetooth.OfficialAppController
import io.github.quietflow.protocol.ConnectionStatus
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.ui.layout.CardSize

@Composable
fun ChannelContentionCard(
    state: HeadsetState,
    cardSize: CardSize = CardSize.LARGE,
    onTakeOverFromOfficial: () -> Unit,
    onYieldAndShutdown: (launchOfficialPkg: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var showYieldDialog by remember { mutableStateOf(false) }

    val installedPkgs = remember(context) {
        OfficialAppController.findInstalledOfficialPackages(context)
    }
    val primaryPkg = installedPkgs.firstOrNull()
    val officialAppName = remember(primaryPkg) {
        primaryPkg?.let { OfficialAppController.resolveAppName(context, it) } ?: "官方应用"
    }
    val hasRoot = state.latencyBoost.rootAvailable == true
    val connected = state.connectionStatus == ConnectionStatus.CONNECTED

    val performTick = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val statusDesc = when {
        primaryPkg == null -> "未检测到官方伴侣应用"
        connected -> "已检测到 $officialAppName · 当前由漫流连接"
        hasRoot -> "已检测到 $officialAppName · Root 可一键接管"
        else -> "已检测到 $officialAppName · 互抢时可切换释放"
    }

    if (cardSize == CardSize.SQUARE) {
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
                    Icon(
                        imageVector = Icons.Rounded.SwapCalls,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = if (connected) "漫流主控" else "可接管",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "官方应用协同",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (primaryPkg != null) officialAppName else "单通道切换",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            performTick()
                            onTakeOverFromOfficial()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                    ) {
                        Text("夺回", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            performTick()
                            showYieldDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                    ) {
                        Text("让出", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(24.dp),
            modifier = modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapCalls,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("官方应用协同", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = statusDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            performTick()
                            onTakeOverFromOfficial()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.BluetoothSearching,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp),
                        )
                        Text(
                            text = if (hasRoot) "停官方并夺回" else "夺回控制权",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            performTick()
                            showYieldDialog = true
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp),
                        )
                        Text("让出并退出", maxLines = 1)
                    }
                }
            }
        }
    }

    if (showYieldDialog) {
        AlertDialog(
            onDismissRequest = { showYieldDialog = false },
            title = { Text("让出蓝牙控制通道") },
            text = {
                Text(
                    text = if (primaryPkg != null) {
                        "将断开漫流并关闭后台保活，避免与 $officialAppName 抢占耳机连接。"
                    } else {
                        "将断开漫流并彻底退出后台服务，把耳机控制通道让给其他应用。"
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { showYieldDialog = false }) {
                    Text("取消")
                }
            },
            confirmButton = {
                if (primaryPkg != null) {
                    TextButton(
                        onClick = {
                            showYieldDialog = false
                            onYieldAndShutdown(primaryPkg)
                        },
                    ) {
                        Text("退出并打开官方应用")
                    }
                }
                TextButton(
                    onClick = {
                        showYieldDialog = false
                        onYieldAndShutdown(null)
                    },
                ) {
                    Text("仅释放并退出")
                }
            },
        )
    }
}
