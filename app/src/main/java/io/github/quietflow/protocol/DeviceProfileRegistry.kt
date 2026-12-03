package io.github.quietflow.protocol

import java.util.UUID

/**
 * Verified profile for `漫步者•花再 Zero Pro` (XOR 0xA5 payload obfuscation, full 5-mode ANC).
 */
object ZeroProProfile : EdifierDeviceProfile {
    override val id: String = "edifier_huazai_zero_pro"
    override val displayName: String = "漫步者•花再 Zero Pro"
    override val matchKeywords: List<String> = listOf("Zero Pro", "花再 Zero Pro")
    override val transportType: TransportType = TransportType.RFCOMM_SPP
    override val serviceUuid: UUID = ZeroProCodec.RFCOMM_UUID
    override val payloadXorKey: Int = EdifierFrame.XOR_KEY

    override val supportedCapabilities: Set<DeviceCapability> = setOf(
        DeviceCapability.NOISE_CONTROL,
        DeviceCapability.AMBIENT_LEVEL,
        DeviceCapability.EQ_PRESET,
        DeviceCapability.GAME_MODE,
        DeviceCapability.PROMPT_VOLUME,
        DeviceCapability.SHUTDOWN_TIMER,
    )

    override val supportedNoiseModes: List<NoiseControlMode> = listOf(
        NoiseControlMode.DEEP_ANC,
        NoiseControlMode.COMFORT_ANC,
        NoiseControlMode.WIND_REDUCTION,
        NoiseControlMode.AMBIENT,
        NoiseControlMode.OFF,
    )

    override val supportedEqPresets: List<EqPreset> = EqPreset.entries

    override val ambientLevelRange: IntRange = 1..9
    override val promptVolumeRange: IntRange = 0..15

    override fun initialSyncCommands(): List<Pair<Int, ByteArray>> = listOf(
        ZeroProCodec.CMD_NAME_GET to ZeroProCodec.queryDeviceName(),
        ZeroProCodec.CMD_FW_VERSION_GET to ZeroProCodec.queryFirmwareVersion(),
        ZeroProCodec.CMD_MAC_GET to ZeroProCodec.queryMacAddress(),
        ZeroProCodec.CMD_BATTERY_GET to ZeroProCodec.queryBattery(),
        ZeroProCodec.CMD_NOISE_GET to ZeroProCodec.queryNoiseMode(),
        ZeroProCodec.CMD_EQ_GET to ZeroProCodec.queryEqPreset(),
        ZeroProCodec.CMD_GAME_MODE_GET to ZeroProCodec.queryGameMode(),
        ZeroProCodec.CMD_PROMPT_VOL_GET to ZeroProCodec.queryPromptVolume(),
        ZeroProCodec.CMD_TIMER_GET to ZeroProCodec.queryShutdownTimer(),
    )

    override fun queryBatteryCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_BATTERY_GET to ZeroProCodec.queryBattery()

    override fun queryEqCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_EQ_GET to ZeroProCodec.queryEqPreset()

    override fun queryNoiseCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_NOISE_GET to ZeroProCodec.queryNoiseMode()

    override fun encodeNoiseMode(mode: NoiseControlMode, ambientLevel: Int?): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_NOISE_SET to ZeroProCodec.setNoiseMode(mode, ambientLevel)

    override fun encodeEqPreset(preset: EqPreset): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_EQ_SET to ZeroProCodec.setEqPreset(preset)

    override fun encodeGameMode(enabled: Boolean): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_GAME_MODE_SET to ZeroProCodec.setGameMode(enabled)

    override fun encodePromptVolume(level: Int): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_PROMPT_VOL_SET to ZeroProCodec.setPromptVolume(level)

    override fun encodeShutdownTimer(minutes: Int): Pair<Int, ByteArray> {
        val cmd = if (minutes <= 0) ZeroProCodec.CMD_TIMER_CANCEL else ZeroProCodec.CMD_TIMER_SET
        return cmd to ZeroProCodec.setShutdownTimer(minutes)
    }

    override fun applyInboundFrame(
        state: HeadsetState,
        frame: EdifierFrame,
        nowMs: Long,
    ): HeadsetState = ZeroProCodec.applyInboundFrame(state, frame, nowMs)
}

/**
 * Verified profile for `EDIFIER Fit900NB` (over-ear single battery `0xD0`, plaintext RFCOMM, 5-mode ANC).
 */
object Fit900NbProfile : EdifierDeviceProfile {
    override val id: String = "edifier_fit900nb"
    override val displayName: String = "EDIFIER Fit900NB"
    override val matchKeywords: List<String> = listOf("Fit900NB", "EDIFIER Fit900NB")
    override val transportType: TransportType = TransportType.RFCOMM_SPP
    override val serviceUuid: UUID = ZeroProCodec.RFCOMM_UUID
    override val payloadXorKey: Int = EdifierFrame.XOR_NONE
    override val isSingleBattery: Boolean = true

    override val supportedCapabilities: Set<DeviceCapability> = setOf(
        DeviceCapability.NOISE_CONTROL,
        DeviceCapability.EQ_PRESET,
        DeviceCapability.GAME_MODE,
        DeviceCapability.PROMPT_VOLUME,
        DeviceCapability.SHUTDOWN_TIMER,
    )

    override val supportedNoiseModes: List<NoiseControlMode> = listOf(
        NoiseControlMode.DEEP_ANC,
        NoiseControlMode.COMFORT_ANC,
        NoiseControlMode.WIND_REDUCTION,
        NoiseControlMode.AMBIENT,
        NoiseControlMode.OFF,
    )

    override val supportedEqPresets: List<EqPreset> = EqPreset.entries
    override val ambientLevelRange: IntRange = 1..9
    override val promptVolumeRange: IntRange = 0..15

    override fun initialSyncCommands(): List<Pair<Int, ByteArray>> = listOf(
        ZeroProCodec.CMD_NAME_GET to ZeroProCodec.queryDeviceName(xorKey = payloadXorKey),
        ZeroProCodec.CMD_FW_VERSION_GET to ZeroProCodec.queryFirmwareVersion(xorKey = payloadXorKey),
        ZeroProCodec.CMD_MAC_GET to ZeroProCodec.queryMacAddress(xorKey = payloadXorKey),
        queryBatteryCommand(),
        queryNoiseCommand(),
        queryEqCommand(),
        ZeroProCodec.CMD_GAME_MODE_GET to ZeroProCodec.queryGameMode(xorKey = payloadXorKey),
        ZeroProCodec.CMD_PROMPT_VOL_GET to ZeroProCodec.queryPromptVolume(xorKey = payloadXorKey),
        ZeroProCodec.CMD_TIMER_GET to ZeroProCodec.queryShutdownTimer(xorKey = payloadXorKey),
    )

    override fun queryBatteryCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_SINGLE_BATTERY_GET to ZeroProCodec.querySingleBattery(xorKey = payloadXorKey)

    override fun queryEqCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_EQ_GET to ZeroProCodec.queryEqPreset(xorKey = payloadXorKey)

    override fun queryNoiseCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_NOISE_GET to ZeroProCodec.queryNoiseMode(xorKey = payloadXorKey)

    override fun encodeNoiseMode(mode: NoiseControlMode, ambientLevel: Int?): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_NOISE_SET to ZeroProCodec.setNoiseMode(mode, ambientLevel = null, xorKey = payloadXorKey)

    override fun encodeEqPreset(preset: EqPreset): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_EQ_SET to ZeroProCodec.setEqPreset(preset, xorKey = payloadXorKey)

    override fun encodeGameMode(enabled: Boolean): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_GAME_MODE_SET to ZeroProCodec.setGameMode(enabled, xorKey = payloadXorKey)

    override fun encodePromptVolume(level: Int): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_PROMPT_VOL_SET to ZeroProCodec.setPromptVolume(level, xorKey = payloadXorKey)

    override fun encodeShutdownTimer(minutes: Int): Pair<Int, ByteArray> {
        val cmd = if (minutes <= 0) ZeroProCodec.CMD_TIMER_CANCEL else ZeroProCodec.CMD_TIMER_SET
        return cmd to ZeroProCodec.setShutdownTimer(minutes, xorKey = payloadXorKey)
    }

    override fun applyInboundFrame(
        state: HeadsetState,
        frame: EdifierFrame,
        nowMs: Long,
    ): HeadsetState {
        if (frame.cmd == ZeroProCodec.CMD_SINGLE_BATTERY_GET && frame.payload.isNotEmpty()) {
            val pct = (frame.payload[0].toInt() and 0xFF).takeIf { it in 0..100 }
            return state.copy(singleBattery = pct, leftBattery = null, rightBattery = null)
        }
        return ZeroProCodec.applyInboundFrame(state, frame, nowMs)
    }
}

/**
 * Verified profile for `花再 Zero Air Pro` (plaintext RFCOMM payloads, no ANC, EQ + Game Mode + Volume + Timer).
 */
object ZeroAirProProfile : EdifierDeviceProfile {
    override val id: String = "edifier_huazai_zero_air_pro"
    override val displayName: String = "花再 Zero Air Pro"
    override val matchKeywords: List<String> = listOf("Zero Air Pro", "花再 Zero Air Pro")
    override val transportType: TransportType = TransportType.RFCOMM_SPP
    override val serviceUuid: UUID = ZeroProCodec.RFCOMM_UUID
    override val payloadXorKey: Int = EdifierFrame.XOR_NONE

    override val supportedCapabilities: Set<DeviceCapability> = setOf(
        DeviceCapability.EQ_PRESET,
        DeviceCapability.GAME_MODE,
        DeviceCapability.PROMPT_VOLUME,
        DeviceCapability.SHUTDOWN_TIMER,
    )

    override val supportedNoiseModes: List<NoiseControlMode> = emptyList()
    override val supportedEqPresets: List<EqPreset> = EqPreset.entries
    override val ambientLevelRange: IntRange = 1..9
    override val promptVolumeRange: IntRange = 0..15

    override fun initialSyncCommands(): List<Pair<Int, ByteArray>> = listOf(
        ZeroProCodec.CMD_NAME_GET to ZeroProCodec.queryDeviceName(xorKey = payloadXorKey),
        ZeroProCodec.CMD_FW_VERSION_GET to ZeroProCodec.queryFirmwareVersion(xorKey = payloadXorKey),
        ZeroProCodec.CMD_MAC_GET to ZeroProCodec.queryMacAddress(xorKey = payloadXorKey),
        queryBatteryCommand(),
        queryEqCommand(),
        ZeroProCodec.CMD_GAME_MODE_GET to ZeroProCodec.queryGameMode(xorKey = payloadXorKey),
        ZeroProCodec.CMD_PROMPT_VOL_GET to ZeroProCodec.queryPromptVolume(xorKey = payloadXorKey),
        ZeroProCodec.CMD_TIMER_GET to ZeroProCodec.queryShutdownTimer(xorKey = payloadXorKey),
    )

    override fun queryBatteryCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_BATTERY_GET to ZeroProCodec.queryBattery(xorKey = payloadXorKey)

    override fun queryEqCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_EQ_GET to ZeroProCodec.queryEqPreset(xorKey = payloadXorKey)

    override fun queryNoiseCommand(): Pair<Int, ByteArray>? = null

    override fun encodeNoiseMode(mode: NoiseControlMode, ambientLevel: Int?): Pair<Int, ByteArray>? = null

    override fun encodeEqPreset(preset: EqPreset): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_EQ_SET to ZeroProCodec.setEqPreset(preset, xorKey = payloadXorKey)

    override fun encodeGameMode(enabled: Boolean): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_GAME_MODE_SET to ZeroProCodec.setGameMode(enabled, xorKey = payloadXorKey)

    override fun encodePromptVolume(level: Int): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_PROMPT_VOL_SET to ZeroProCodec.setPromptVolume(level, xorKey = payloadXorKey)

    override fun encodeShutdownTimer(minutes: Int): Pair<Int, ByteArray> {
        val cmd = if (minutes <= 0) ZeroProCodec.CMD_TIMER_CANCEL else ZeroProCodec.CMD_TIMER_SET
        return cmd to ZeroProCodec.setShutdownTimer(minutes, xorKey = payloadXorKey)
    }

    override fun applyInboundFrame(
        state: HeadsetState,
        frame: EdifierFrame,
        nowMs: Long,
    ): HeadsetState = ZeroProCodec.applyInboundFrame(state, frame, nowMs)
}

/**
 * Generic fallback slot for other Edifier headsets exposing the standard RFCOMM UUID.
 * Allows borrowing & testing unadapted models out of the box with raw frame logging.
 */
object GenericEdifierRfcommProfile : EdifierDeviceProfile by ZeroProProfile {
    override val id: String = "edifier_generic_rfcomm"
    override val displayName: String = "通用兼容模式"
    override val matchKeywords: List<String> = listOf("EDIFIER", "漫步者", "花再")
    override val supportedCapabilities: Set<DeviceCapability> = setOf(
        DeviceCapability.NOISE_CONTROL,
        DeviceCapability.EQ_PRESET,
        DeviceCapability.GAME_MODE,
    )
}

/**
 * Wraps a fallback profile with an explicit XOR key and probes capability/battery CMDs for unadapted devices.
 */
class GenericProbeProfile(
    private val delegate: EdifierDeviceProfile,
    override val payloadXorKey: Int,
) : EdifierDeviceProfile by delegate {
    override fun initialSyncCommands(): List<Pair<Int, ByteArray>> = listOf(
        ZeroProCodec.CMD_NAME_GET to ZeroProCodec.queryDeviceName(xorKey = payloadXorKey),
        ZeroProCodec.CMD_FW_VERSION_GET to ZeroProCodec.queryFirmwareVersion(xorKey = payloadXorKey),
        ZeroProCodec.CMD_MAC_GET to ZeroProCodec.queryMacAddress(xorKey = payloadXorKey),
        ZeroProCodec.CMD_BATTERY_GET to ZeroProCodec.queryBattery(xorKey = payloadXorKey),
        ZeroProCodec.CMD_SINGLE_BATTERY_GET to ZeroProCodec.querySingleBattery(xorKey = payloadXorKey),
        ZeroProCodec.CMD_NOISE_GET to ZeroProCodec.queryNoiseMode(xorKey = payloadXorKey),
        ZeroProCodec.CMD_EQ_GET to ZeroProCodec.queryEqPreset(xorKey = payloadXorKey),
        ZeroProCodec.CMD_GAME_MODE_GET to ZeroProCodec.queryGameMode(xorKey = payloadXorKey),
        ZeroProCodec.CMD_PROMPT_VOL_GET to ZeroProCodec.queryPromptVolume(xorKey = payloadXorKey),
        ZeroProCodec.CMD_TIMER_GET to ZeroProCodec.queryShutdownTimer(xorKey = payloadXorKey),
        CMD_CAPABILITY_PROBE to EdifierFrame.encode(CMD_CAPABILITY_PROBE, xorKey = payloadXorKey),
    )

    override fun queryBatteryCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_BATTERY_GET to ZeroProCodec.queryBattery(xorKey = payloadXorKey)

    override fun queryEqCommand(): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_EQ_GET to ZeroProCodec.queryEqPreset(xorKey = payloadXorKey)

    override fun queryNoiseCommand(): Pair<Int, ByteArray>? =
        delegate.queryNoiseCommand()?.let {
            ZeroProCodec.CMD_NOISE_GET to ZeroProCodec.queryNoiseMode(xorKey = payloadXorKey)
        }

    override fun encodeNoiseMode(mode: NoiseControlMode, ambientLevel: Int?): Pair<Int, ByteArray>? =
        delegate.encodeNoiseMode(mode, ambientLevel)?.let {
            ZeroProCodec.CMD_NOISE_SET to ZeroProCodec.setNoiseMode(mode, ambientLevel, xorKey = payloadXorKey)
        }

    override fun encodeEqPreset(preset: EqPreset): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_EQ_SET to ZeroProCodec.setEqPreset(preset, xorKey = payloadXorKey)

    override fun encodeGameMode(enabled: Boolean): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_GAME_MODE_SET to ZeroProCodec.setGameMode(enabled, xorKey = payloadXorKey)

    override fun encodePromptVolume(level: Int): Pair<Int, ByteArray> =
        ZeroProCodec.CMD_PROMPT_VOL_SET to ZeroProCodec.setPromptVolume(level, xorKey = payloadXorKey)

    override fun encodeShutdownTimer(minutes: Int): Pair<Int, ByteArray> {
        val cmd = if (minutes <= 0) ZeroProCodec.CMD_TIMER_CANCEL else ZeroProCodec.CMD_TIMER_SET
        return cmd to ZeroProCodec.setShutdownTimer(minutes, xorKey = payloadXorKey)
    }

    override fun applyInboundFrame(
        state: HeadsetState,
        frame: EdifierFrame,
        nowMs: Long,
    ): HeadsetState {
        if (frame.cmd == ZeroProCodec.CMD_SINGLE_BATTERY_GET && frame.payload.isNotEmpty() &&
            state.leftBattery == null && state.rightBattery == null
        ) {
            val pct = (frame.payload[0].toInt() and 0xFF).takeIf { it in 0..100 }
            if (pct != null) {
                return state.copy(singleBattery = pct)
            }
        }
        return delegate.applyInboundFrame(state, frame, nowMs)
    }

    companion object {
        const val CMD_CAPABILITY_PROBE = 0xD8
    }
}

object DeviceProfileRegistry {
    /**
     * Ordered list of registered device profiles.
     * More specific model keywords must appear before broader ones and [GenericEdifierRfcommProfile].
     */
    val allProfiles: List<EdifierDeviceProfile> = listOf(
        Fit900NbProfile,
        ZeroAirProProfile,
        ZeroProProfile,
        GenericEdifierRfcommProfile,
    )

    fun resolve(deviceName: String?, uuids: List<UUID>): EdifierDeviceProfile {
        val normalized = deviceName.orEmpty()
        allProfiles
            .filter { it !== GenericEdifierRfcommProfile }
            .firstOrNull { profile ->
                profile.matchKeywords.any { kw -> normalized.contains(kw, ignoreCase = true) }
            }
            ?.let { return it }

        if (uuids.any { it == ZeroProCodec.RFCOMM_UUID }) {
            return GenericEdifierRfcommProfile
        }

        allProfiles.firstOrNull { profile ->
            profile.matchKeywords.any { kw -> normalized.contains(kw, ignoreCase = true) }
        }?.let { return it }

        return ZeroProProfile
    }

    fun byId(id: String): EdifierDeviceProfile =
        allProfiles.firstOrNull { it.id == id } ?: ZeroProProfile
}
