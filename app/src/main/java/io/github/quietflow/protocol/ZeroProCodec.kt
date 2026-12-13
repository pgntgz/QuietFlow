package io.github.quietflow.protocol

import java.util.UUID

/**
 * Verified RFCOMM command codec for `漫步者•花再 Zero Pro`.
 */
object ZeroProCodec {
    val RFCOMM_UUID: UUID = UUID.fromString("edf00000-edfe-dfed-fedf-edfedfedfedf")

    const val CMD_PROMPT_VOL_GET = 0x05
    const val CMD_PROMPT_VOL_SET = 0x06
    const val CMD_GAME_MODE_GET = 0x08
    const val CMD_GAME_MODE_SET = 0x09
    const val CMD_NOISE_SET = 0xC1
    const val CMD_EQ_SET = 0xC4
    const val CMD_FW_VERSION_GET = 0xC6
    const val CMD_MAC_GET = 0xC8
    const val CMD_NAME_GET = 0xC9
    const val CMD_NOISE_GET = 0xCC
    const val CMD_RE_PAIR = 0xCF
    const val CMD_TIMER_SET = 0xD1
    const val CMD_TIMER_CANCEL = 0xD2
    const val CMD_TIMER_GET = 0xD3
    const val CMD_EQ_GET = 0xD5
    const val CMD_TOUCH_GET = 0xF0
    const val CMD_SINGLE_BATTERY_GET = 0xD0
    const val CMD_BATTERY_GET = 0xF2

    private const val NOISE_SUB_COMMAND = 0x10

    fun queryDeviceName(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_NAME_GET, xorKey = xorKey)

    fun queryFirmwareVersion(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_FW_VERSION_GET, xorKey = xorKey)

    fun queryMacAddress(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_MAC_GET, xorKey = xorKey)

    fun queryBattery(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_BATTERY_GET, xorKey = xorKey)

    fun querySingleBattery(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_SINGLE_BATTERY_GET, xorKey = xorKey)

    fun queryNoiseMode(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_NOISE_GET, xorKey = xorKey)

    fun queryEqPreset(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_EQ_GET, xorKey = xorKey)

    fun queryGameMode(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_GAME_MODE_GET, xorKey = xorKey)

    fun queryPromptVolume(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_PROMPT_VOL_GET, xorKey = xorKey)

    fun queryShutdownTimer(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_TIMER_GET, xorKey = xorKey)

    fun setNoiseMode(
        mode: NoiseControlMode,
        ambientLevel: Int? = null,
        xorKey: Int = EdifierFrame.XOR_KEY,
    ): ByteArray {
        val payload = if (mode == NoiseControlMode.AMBIENT && ambientLevel != null) {
            byteArrayOf(
                NOISE_SUB_COMMAND.toByte(),
                mode.code.toByte(),
                ambientLevel.coerceIn(1, 9).toByte(),
            )
        } else {
            byteArrayOf(NOISE_SUB_COMMAND.toByte(), mode.code.toByte())
        }
        return EdifierFrame.encode(CMD_NOISE_SET, payload, xorKey = xorKey)
    }

    fun setEqPreset(preset: EqPreset, xorKey: Int = EdifierFrame.XOR_KEY): ByteArray {
        require(preset.isHardwarePreset) { "SYSTEM_DEFAULT does not map to hardware EQ command" }
        return EdifierFrame.encode(CMD_EQ_SET, byteArrayOf(preset.code.toByte()), xorKey = xorKey)
    }

    fun setGameMode(enabled: Boolean, xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_GAME_MODE_SET, byteArrayOf(if (enabled) 0x01 else 0x00), xorKey = xorKey)

    fun setPromptVolume(level: Int, xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_PROMPT_VOL_SET, byteArrayOf(level.coerceIn(0, 15).toByte()), xorKey = xorKey)

    fun setShutdownTimer(minutes: Int, xorKey: Int = EdifierFrame.XOR_KEY): ByteArray {
        if (minutes <= 0) return EdifierFrame.encode(CMD_TIMER_CANCEL, xorKey = xorKey)
        val hi = ((minutes ushr 8) and 0xFF).toByte()
        val lo = (minutes and 0xFF).toByte()
        return EdifierFrame.encode(CMD_TIMER_SET, byteArrayOf(hi, lo), xorKey = xorKey)
    }

    fun enterPairingMode(xorKey: Int = EdifierFrame.XOR_KEY): ByteArray =
        EdifierFrame.encode(CMD_RE_PAIR, xorKey = xorKey)

    /**
     * Applies an inbound RX [frame] onto the current [HeadsetState].
     */
    fun applyInboundFrame(
        state: HeadsetState,
        frame: EdifierFrame,
        nowMs: Long = System.currentTimeMillis(),
    ): HeadsetState {
        val p = frame.payload
        return when (frame.cmd) {
            CMD_NAME_GET -> {
                if (p.isNotEmpty()) {
                    state.copy(deviceName = p.toString(Charsets.UTF_8).trimEnd('\u0000'))
                } else {
                    state
                }
            }

            CMD_FW_VERSION_GET -> {
                if (p.size >= 3) {
                    val ver = "${p[0].toInt() and 0xFF}.${p[1].toInt() and 0xFF}.${p[2].toInt() and 0xFF}"
                    state.copy(firmwareVersion = ver)
                } else {
                    state
                }
            }

            CMD_MAC_GET -> {
                if (p.size >= 6) {
                    val mac = p.take(6).joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
                    state.copy(btAddress = mac)
                } else {
                    state
                }
            }

            CMD_BATTERY_GET -> {
                if (p.size >= 3) {
                    val left = (p[1].toInt() and 0xFF).takeIf { it in 0..100 }
                    val right = (p[2].toInt() and 0xFF).takeIf { it in 0..100 }
                    state.copy(leftBattery = left, rightBattery = right)
                } else {
                    state
                }
            }

            CMD_NOISE_GET, CMD_NOISE_SET -> {
                if (p.size >= 2 && (p[0].toInt() and 0xFF) == NOISE_SUB_COMMAND) {
                    val mode = NoiseControlMode.fromCode(p[1].toInt() and 0xFF)
                    val level = if (p.size >= 3) {
                        (p[2].toInt() and 0xFF).coerceIn(1, 9)
                    } else {
                        state.ambientLevel
                    }
                    if (mode != null) {
                        state.copy(noiseMode = mode, ambientLevel = level)
                    } else {
                        state
                    }
                } else {
                    state
                }
            }

            CMD_EQ_GET -> {
                if (state.eqPassthrough) {
                    state.copy(eqPreset = EqPreset.SYSTEM_DEFAULT)
                } else if (p.isNotEmpty()) {
                    val eq = EqPreset.fromCode(p[0].toInt() and 0xFF)
                    if (eq != null) state.copy(eqPreset = eq) else state
                } else {
                    state
                }
            }

            CMD_GAME_MODE_GET, CMD_GAME_MODE_SET -> {
                if (p.isNotEmpty()) {
                    state.copy(gameModeEnabled = (p[0].toInt() and 0xFF) != 0)
                } else {
                    state
                }
            }

            CMD_PROMPT_VOL_GET, CMD_PROMPT_VOL_SET -> {
                if (p.isNotEmpty()) {
                    state.copy(promptVolume = (p[0].toInt() and 0xFF).coerceIn(0, 15))
                } else {
                    state
                }
            }

            CMD_TIMER_GET -> {
                if (p.size >= 2) {
                    val minutes = ((p[0].toInt() and 0xFF) shl 8) or (p[1].toInt() and 0xFF)
                    val timer = ShutdownTimer.fromMinutes(minutes)
                    if (minutes <= 0) {
                        state.copy(
                            shutdownTimer = ShutdownTimer.OFF,
                            shutdownEndTimeMs = null,
                            shutdownRemainingSeconds = null,
                        )
                    } else if (state.shutdownEndTimeMs == null) {
                        state.copy(
                            shutdownTimer = timer,
                            shutdownEndTimeMs = nowMs + minutes * 60_000L,
                            shutdownRemainingSeconds = minutes * 60,
                        )
                    } else {
                        state.copy(shutdownTimer = timer)
                    }
                } else {
                    state
                }
            }

            else -> state
        }
    }
}
