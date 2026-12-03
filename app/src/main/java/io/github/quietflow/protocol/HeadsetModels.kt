package io.github.quietflow.protocol

import androidx.compose.runtime.Immutable

enum class NoiseControlMode(
    val code: Int,
    val label: String,
    val shortLabel: String,
) {
    DEEP_ANC(0x01, "深度降噪", "深降噪"),
    COMFORT_ANC(0x02, "舒适降噪", "舒降噪"),
    WIND_REDUCTION(0x03, "防风噪", "防风噪"),
    AMBIENT(0x04, "环境声", "环境声"),
    OFF(0x05, "降噪关", "降噪关");

    companion object {
        fun fromCode(code: Int): NoiseControlMode? = entries.firstOrNull { it.code == code }
    }
}

enum class EqPreset(
    val code: Int,
    val label: String,
) {
    SYSTEM_DEFAULT(-1, "不干预"),
    CLASSIC(0x00, "经典"),
    POP(0x01, "流行"),
    CLASSICAL(0x02, "古典"),
    ROCK(0x03, "摇滚");

    val isHardwarePreset: Boolean get() = code >= 0

    companion object {
        fun fromCode(code: Int): EqPreset? = entries.firstOrNull { it.code == code }
    }
}

enum class ShutdownTimer(
    val minutes: Int,
    val label: String,
) {
    OFF(0, "不开启"),
    MIN_10(10, "10分钟"),
    MIN_20(20, "20分钟"),
    MIN_30(30, "30分钟"),
    MIN_60(60, "1小时"),
    MIN_90(90, "1.5小时");

    companion object {
        fun fromMinutes(minutes: Int): ShutdownTimer =
            entries.firstOrNull { it.minutes == minutes } ?: OFF
    }
}

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

@Immutable
data class AggressiveLatencyOptions(
    val hardwareGameMode: Boolean = true,
    val fixedPerformanceMode: Boolean = true,
    val disableDeepAudioBuffer: Boolean = true,
    val forceMmapExclusiveAudio: Boolean = true,
    val boostAudioProcessPriority: Boolean = true,
    val suppressWifiCoex: Boolean = true,
    val pauseBleBackgroundScan: Boolean = false,
    val enableComboDnd: Boolean = false,
)

@Immutable
data class LatencyBoostState(
    val enabled: Boolean = false,
    val rootAvailable: Boolean? = null,
    val rootApplied: Boolean = false,
    val autoTriggeredPackage: String? = null,
    val appliedTweaks: List<String> = emptyList(),
    val statusNote: String = "未开启",
)

@Immutable
data class AckEvent(
    val cmd: Int,
    val rttMs: Long,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Immutable
data class HeadsetState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val activeProfileId: String = ZeroProProfile.id,
    val activeProfileName: String = ZeroProProfile.displayName,
    val capabilities: Set<DeviceCapability> = ZeroProProfile.supportedCapabilities,
    val deviceName: String = "漫步者•花再 Zero Pro",
    val btAddress: String? = null,
    val firmwareVersion: String? = null,
    val singleBattery: Int? = null,
    val leftBattery: Int? = null,
    val rightBattery: Int? = null,
    val noiseMode: NoiseControlMode = NoiseControlMode.OFF,
    val ambientLevel: Int = 9,
    val eqPreset: EqPreset = EqPreset.CLASSIC,
    val eqPassthrough: Boolean = false,
    val gameModeEnabled: Boolean = false,
    val controlLockEnabled: Boolean = false,
    val isGenericFallback: Boolean = false,
    val probeCapabilityHex: String? = null,
    val rawProbeResponses: Map<Int, String> = emptyMap(),
    val promptVolume: Int = 7,
    val shutdownTimer: ShutdownTimer = ShutdownTimer.OFF,
    val shutdownEndTimeMs: Long? = null,
    val shutdownRemainingSeconds: Int? = null,
    val lastRttMs: Long? = null,
    val statusMessage: String? = null,
    val latencyBoost: LatencyBoostState = LatencyBoostState(),
)

fun formatCountdownSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) {
        "%d:%02d:%02d".format(h, m, s)
    } else {
        "%02d:%02d".format(m, s)
    }
}
