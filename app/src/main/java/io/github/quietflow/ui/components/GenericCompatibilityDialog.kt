package io.github.quietflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun GenericCompatibilityDialog(
    deviceName: String,
    isFallback: Boolean,
    onDismiss: () -> Unit,
    onExportReport: () -> Unit,
    onOpenAdapters: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isFallback) "当前耳机尚未专门适配" else "新机型协助适配指南",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isFallback) {
                        "「$deviceName」当前通过通用兼容模式连接，部分指令可能未完全对应。"
                    } else {
                        "手头有未适配的新耳机？无需自己购买全套设备或折腾代码，按下面 3 步即可反馈："
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "1. 点击「导出适配报告」，报告会自动将真实蓝牙 MAC 替换为 XX:XX:XX:XX:XX:XX。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "2. 将报告内容与耳机完整型号，发送至 GitHub Issues、Matrix（@pgntgz:tchncs.de）或 Discord。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "3. 若基础控制无响应，可前往「机型适配与诊断」切换明文 0x00 / XOR 0xA5 尝试探测。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onExportReport()
                },
            ) {
                Text("导出适配报告")
            }
        },
        dismissButton = {
            if (onOpenAdapters != null) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenAdapters()
                    },
                ) {
                    Text("前往诊断页")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("知道了")
                }
            }
        },
    )
}
