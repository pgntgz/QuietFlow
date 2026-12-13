package io.github.quietflow.protocol

import java.util.UUID

enum class TransportType(val label: String) {
    RFCOMM_SPP("经典蓝牙 RFCOMM"),
    BLE_GATT("低功耗蓝牙 BLE GATT"),
}

enum class DeviceCapability(val label: String) {
    NOISE_CONTROL("降噪模式"),
    AMBIENT_LEVEL("环境声强度"),
    EQ_PRESET("音效预设"),
    GAME_MODE("游戏模式"),
    PROMPT_VOLUME("提示音量"),
    SHUTDOWN_TIMER("定时关机"),
    TOUCH_CONTROLS("触控按键"),
    LDAC_SWITCH("LDAC 切换"),
    DUAL_DEVICE("双设备连接"),
    WEAR_DETECTION("佩戴检测"),
    FIND_EARBUDS("找回耳机"),
}

/**
 * Device-specific protocol slot abstraction.
 * Implement this interface and register it in [DeviceProfileRegistry] to adapt new Edifier models.
 */
interface EdifierDeviceProfile {
    val id: String
    val displayName: String
    val matchKeywords: List<String>
    val transportType: TransportType
    val serviceUuid: UUID
    val payloadXorKey: Int
    val isSingleBattery: Boolean get() = false
    val supportedCapabilities: Set<DeviceCapability>
    val supportedNoiseModes: List<NoiseControlMode>
    val supportedEqPresets: List<EqPreset>
    val ambientLevelRange: IntRange
    val promptVolumeRange: IntRange

    fun initialSyncCommands(): List<Pair<Int, ByteArray>>
    fun queryBatteryCommand(): Pair<Int, ByteArray>
    fun queryEqCommand(): Pair<Int, ByteArray>
    fun queryNoiseCommand(): Pair<Int, ByteArray>?
    fun encodeNoiseMode(mode: NoiseControlMode, ambientLevel: Int? = null): Pair<Int, ByteArray>?
    fun encodeEqPreset(preset: EqPreset): Pair<Int, ByteArray>
    fun encodeGameMode(enabled: Boolean): Pair<Int, ByteArray>
    fun encodePromptVolume(level: Int): Pair<Int, ByteArray>
    fun encodeShutdownTimer(minutes: Int): Pair<Int, ByteArray>
    fun encodeEnterPairingMode(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_RE_PAIR to ZeroProCodec.enterPairingMode(payloadXorKey)

    fun applyInboundFrame(
        state: HeadsetState,
        frame: EdifierFrame,
        nowMs: Long = System.currentTimeMillis(),
    ): HeadsetState
}
