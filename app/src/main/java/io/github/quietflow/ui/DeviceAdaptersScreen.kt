package io.github.quietflow.ui

import android.content.Intent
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
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.quietflow.protocol.DeviceProfileRegistry
import io.github.quietflow.protocol.EdifierFrame
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.ui.components.GenericCompatibilityDialog
import io.github.quietflow.util.DiagLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeviceAdaptersScreen(
    state: HeadsetState,
    genericXorKey: Int,
    onBack: () -> Unit,
    onReprobeRoot: () -> Unit,
    onReconnectWithXor: (Int) -> Unit,
    onShareProbeReport: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var diagEnabled by remember { mutableStateOf(DiagLogger.isEnabled()) }
    var diagBytes by remember { mutableLongStateOf(0L) }
    var selectedXor by remember(genericXorKey) { mutableStateOf(genericXorKey) }
    var showGuideDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.connectionStatus) {
        diagBytes = withContext(Dispatchers.IO) { DiagLogger.fileSizeBytes() }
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
                        text = "机型适配与诊断",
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
            // Device Information
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text("硬件信息", style = MaterialTheme.typography.titleSmall)
                    }
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("设备名称") },
                        trailingContent = { Text(state.deviceName) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("固件版本") },
                        trailingContent = {
                            Text(
                                text = state.firmwareVersion ?: "--",
                                style = MaterialTheme.typography.bodyMedium.merge(
                                    TextStyle(fontFeatureSettings = "tnum"),
                                ),
                            )
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("激活槽位") },
                        supportingContent = { Text(state.activeProfileId) },
                        trailingContent = { Text(state.activeProfileName) },
                    )
                }
            }

            // Generic Fallback & Probe Actions
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DevicesOther,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text("适配槽位与新机探测", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "已适配列表：" + DeviceProfileRegistry.allProfiles
                            .joinToString(" · ") { it.displayName },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (state.isGenericFallback) {
                        Text(
                            text = "通用探测加密方式",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                EdifierFrame.XOR_KEY to "XOR 0xA5",
                                EdifierFrame.XOR_NONE to "明文 0x00",
                            ).forEach { (key, label) ->
                                val selected = selectedXor == key
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        performTick()
                                        selectedXor = key
                                        onReconnectWithXor(key)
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
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.capabilities.forEach { cap ->
                            AssistChip(
                                onClick = {},
                                label = {
                                    Text(
                                        text = cap.label,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                performTick()
                                onShareProbeReport()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(" 导出脱敏适配报告", modifier = Modifier.padding(start = 4.dp))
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
                            Text(" 适配指南", modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }

            // Root Status
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Root 底层调度权限", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = when (state.latencyBoost.rootAvailable) {
                                true -> "已授权 Root"
                                false -> "未授权 Root，可在管理器放行后重新检测"
                                null -> "正在检测"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

            // Local Diagnostic Logger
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
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("本地诊断日志", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "记录蓝牙指令帧与响应耗时，当前 ${"%.1f".format(diagBytes / 1024f)} KB",
                                style = MaterialTheme.typography.bodySmall.merge(
                                    TextStyle(fontFeatureSettings = "tnum"),
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = diagEnabled,
                            onCheckedChange = { next ->
                                performTick()
                                diagEnabled = next
                                DiagLogger.setEnabled(context, next)
                                scope.launch(Dispatchers.IO) {
                                    val size = DiagLogger.fileSizeBytes()
                                    withContext(Dispatchers.Main) { diagBytes = size }
                                }
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            enabled = diagBytes > 0L,
                            onClick = {
                                performTick()
                                DiagLogger.buildShareIntent(context)?.let { intent ->
                                    context.startActivity(Intent.createChooser(intent, "导出脱敏诊断日志"))
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(" 导出脱敏日志", modifier = Modifier.padding(start = 4.dp))
                        }
                        TextButton(
                            enabled = diagBytes > 0L,
                            onClick = {
                                performTick()
                                scope.launch(Dispatchers.IO) {
                                    DiagLogger.clear()
                                    val size = DiagLogger.fileSizeBytes()
                                    withContext(Dispatchers.Main) { diagBytes = size }
                                }
                            },
                        ) {
                            Text("清空")
                        }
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
        )
    }
}
