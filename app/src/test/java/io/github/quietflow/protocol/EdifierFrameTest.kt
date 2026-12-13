package io.github.quietflow.protocol

import io.github.quietflow.AppMeta
import io.github.quietflow.automation.AutomationManager
import io.github.quietflow.ui.theme.AppearancePreferences
import io.github.quietflow.ui.theme.ColorSeed
import io.github.quietflow.ui.theme.ThemeMode
import io.github.quietflow.ui.theme.TransitionStyle
import io.github.quietflow.util.DiagLogger
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EdifierFrameTest {

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    @Test
    fun `encode noise mode ambient matches captured HCI frame`() {
        val actual = ZeroProCodec.setNoiseMode(NoiseControlMode.AMBIENT)
        val expected = hexToBytes("aaecc10002b5a1af")
        assertArrayEquals(expected, actual)
    }

    @Test
    fun `encode wind reduction matches captured HCI frame`() {
        val actual = ZeroProCodec.setNoiseMode(NoiseControlMode.WIND_REDUCTION)
        val expected = hexToBytes("aaecc10002b5a6b4")
        assertArrayEquals(expected, actual)
    }

    @Test
    fun `parser decodes fragmented stream and rejects bad checksum`() {
        val parser = EdifierFrameParser()
        val valid = EdifierFrame.encode(
            cmd = ZeroProCodec.CMD_NOISE_GET,
            payload = byteArrayOf(0x10, 0x04, 0x09),
            header = EdifierFrame.HEADER_RX,
        )
        val corrupted = valid.copyOf().also { it[it.lastIndex] = (it.last() + 1).toByte() }
        val stream = byteArrayOf(0x00, 0x11) + corrupted + valid
        val part1 = stream.copyOfRange(0, stream.size - 3)
        val part2 = stream.copyOfRange(stream.size - 3, stream.size)

        assertTrue(parser.feed(part1).isEmpty())
        val parsed = parser.feed(part2)
        assertEquals(1, parsed.size)
        assertEquals(ZeroProCodec.CMD_NOISE_GET, parsed[0].cmd)
        assertArrayEquals(byteArrayOf(0x10, 0x04, 0x09), parsed[0].payload)
    }

    @Test
    fun `applyInboundFrame parses captured battery firmware name and mode`() {
        var state = HeadsetState()
        state = ZeroProCodec.applyInboundFrame(
            state,
            EdifierFrame(EdifierFrame.HEADER_RX, ZeroProCodec.CMD_BATTERY_GET, hexToBytes("036464000311")),
        )
        assertEquals(100, state.leftBattery)
        assertEquals(100, state.rightBattery)

        state = ZeroProCodec.applyInboundFrame(
            state,
            EdifierFrame(EdifierFrame.HEADER_RX, ZeroProCodec.CMD_FW_VERSION_GET, hexToBytes("010000")),
        )
        assertEquals("1.0.0", state.firmwareVersion)

        state = ZeroProCodec.applyInboundFrame(
            state,
            EdifierFrame(
                EdifierFrame.HEADER_RX,
                ZeroProCodec.CMD_NAME_GET,
                "漫步者•花再 Zero Pro".toByteArray(Charsets.UTF_8),
            ),
        )
        assertEquals("漫步者•花再 Zero Pro", state.deviceName)

        state = ZeroProCodec.applyInboundFrame(
            state,
            EdifierFrame(EdifierFrame.HEADER_RX, ZeroProCodec.CMD_NOISE_GET, hexToBytes("100409")),
        )
        assertEquals(NoiseControlMode.AMBIENT, state.noiseMode)
        assertEquals(9, state.ambientLevel)
    }

    @Test
    fun `eq passthrough ignores inbound hardware preset overwrite`() {
        val state = HeadsetState(eqPassthrough = true, eqPreset = EqPreset.SYSTEM_DEFAULT)
        val updated = ZeroProCodec.applyInboundFrame(
            state,
            EdifierFrame(EdifierFrame.HEADER_RX, ZeroProCodec.CMD_EQ_GET, byteArrayOf(0x02)),
        )
        assertEquals(EqPreset.SYSTEM_DEFAULT, updated.eqPreset)
        assertTrue(updated.eqPassthrough)
    }

    @Test
    fun `timer query sets and clears countdown fields and formats text`() {
        val fixedNow = 1_000_000L
        val active = ZeroProCodec.applyInboundFrame(
            HeadsetState(),
            EdifierFrame(EdifierFrame.HEADER_RX, ZeroProCodec.CMD_TIMER_GET, byteArrayOf(0x00, 0x0A)),
            nowMs = fixedNow,
        )
        assertEquals(ShutdownTimer.MIN_10, active.shutdownTimer)
        assertEquals(fixedNow + 600_000L, active.shutdownEndTimeMs)
        assertEquals(600, active.shutdownRemainingSeconds)

        val cleared = ZeroProCodec.applyInboundFrame(
            active,
            EdifierFrame(EdifierFrame.HEADER_RX, ZeroProCodec.CMD_TIMER_GET, byteArrayOf(0x00, 0x00)),
            nowMs = fixedNow,
        )
        assertEquals(ShutdownTimer.OFF, cleared.shutdownTimer)
        assertNull(cleared.shutdownEndTimeMs)
        assertNull(cleared.shutdownRemainingSeconds)

        assertEquals("09:42", formatCountdownSeconds(582))
        assertEquals("1:01:05", formatCountdownSeconds(3665))
    }

    @Test
    fun `device profile registry resolves zero pro and generic edifier fallback`() {
        val zeroPro = DeviceProfileRegistry.resolve("漫步者•花再 Zero Pro", emptyList())
        assertEquals(ZeroProProfile.id, zeroPro.id)

        val genericByUuid = DeviceProfileRegistry.resolve("EDIFIER W820NB Plus", listOf(ZeroProCodec.RFCOMM_UUID))
        assertEquals(GenericEdifierRfcommProfile.id, genericByUuid.id)

        val (cmd, bytes) = zeroPro.encodeGameMode(true)
        assertEquals(ZeroProCodec.CMD_GAME_MODE_SET, cmd)
        assertArrayEquals(EdifierFrame.encode(ZeroProCodec.CMD_GAME_MODE_SET, byteArrayOf(0x01)), bytes)
    }

    @Test
    fun `zero air pro profile resolves plaintext frames without anc`() {
        val profile = DeviceProfileRegistry.resolve("花再 Zero Air Pro", listOf(ZeroProCodec.RFCOMM_UUID))
        assertEquals(ZeroAirProProfile.id, profile.id)
        assertEquals(EdifierFrame.XOR_NONE, profile.payloadXorKey)
        assertFalse(DeviceCapability.NOISE_CONTROL in profile.supportedCapabilities)
        assertTrue(DeviceCapability.GAME_MODE in profile.supportedCapabilities)

        // Plaintext game mode ON frame: aa ec 09 00 01 01 checksum(aa+ec+09+00+01+01 = 0x1a1 -> a1)
        val (gmCmd, gmBytes) = profile.encodeGameMode(true)
        assertEquals(ZeroProCodec.CMD_GAME_MODE_SET, gmCmd)
        assertArrayEquals(hexToBytes("aaec09000101a1"), gmBytes)

        // Plaintext parser parses captured Zero Air Pro battery & 2-byte game mode RX
        val parser = EdifierFrameParser(xorKey = profile.payloadXorKey)
        val rxFrames = parser.feed(
            EdifierFrame.encode(
                cmd = ZeroProCodec.CMD_GAME_MODE_GET,
                payload = byteArrayOf(0x01, 0x00),
                header = EdifierFrame.HEADER_RX,
                xorKey = EdifierFrame.XOR_NONE,
            ) + EdifierFrame.encode(
                cmd = ZeroProCodec.CMD_BATTERY_GET,
                payload = hexToBytes("036464000300"),
                header = EdifierFrame.HEADER_RX,
                xorKey = EdifierFrame.XOR_NONE,
            ),
        )
        assertEquals(2, rxFrames.size)
        var state = HeadsetState(
            activeProfileId = profile.id,
            capabilities = profile.supportedCapabilities,
        )
        rxFrames.forEach { state = profile.applyInboundFrame(state, it) }
        assertTrue(state.gameModeEnabled)
        assertEquals(100, state.leftBattery)
        assertEquals(100, state.rightBattery)
    }

    @Test
    fun `fit900nb profile resolves plaintext single battery and anc without ambient level`() {
        val profile = DeviceProfileRegistry.resolve("EDIFIER Fit900NB", listOf(ZeroProCodec.RFCOMM_UUID))
        assertEquals(Fit900NbProfile.id, profile.id)
        assertTrue(profile.isSingleBattery)
        assertEquals(EdifierFrame.XOR_NONE, profile.payloadXorKey)
        assertTrue(DeviceCapability.NOISE_CONTROL in profile.supportedCapabilities)
        assertFalse(DeviceCapability.AMBIENT_LEVEL in profile.supportedCapabilities)

        // Plaintext single battery query: aa ec d0 00 00 66
        val (batCmd, batBytes) = profile.queryBatteryCommand()
        assertEquals(ZeroProCodec.CMD_SINGLE_BATTERY_GET, batCmd)
        assertArrayEquals(hexToBytes("aaecd0000066"), batBytes)

        // Plaintext COMFORT_ANC TX: aa ec c1 00 02 10 02 checksum(aa+ec+c1+00+02+10+02 = 0x26b -> 6b)
        val (ancCmd, ancBytes) = profile.encodeNoiseMode(NoiseControlMode.COMFORT_ANC)!!
        assertEquals(ZeroProCodec.CMD_NOISE_SET, ancCmd)
        assertArrayEquals(hexToBytes("aaecc1000210026b"), ancBytes)

        // Plaintext Game Mode ON TX: aa ec 09 00 01 01 a1
        val (gmCmd, gmBytes) = profile.encodeGameMode(true)
        assertEquals(ZeroProCodec.CMD_GAME_MODE_SET, gmCmd)
        assertArrayEquals(hexToBytes("aaec09000101a1"), gmBytes)

        // Decode captured Fit900NB RX frames: single battery 0x64 (100%), ANC 10 01 09, Game Mode 00 06, EQ ff -> preserve rock
        val parser = EdifierFrameParser(xorKey = profile.payloadXorKey)
        val rxFrames = parser.feed(
            EdifierFrame.encode(
                cmd = ZeroProCodec.CMD_SINGLE_BATTERY_GET,
                payload = hexToBytes("64"),
                header = EdifierFrame.HEADER_RX,
                xorKey = EdifierFrame.XOR_NONE,
            ) + EdifierFrame.encode(
                cmd = ZeroProCodec.CMD_NOISE_GET,
                payload = hexToBytes("100109"),
                header = EdifierFrame.HEADER_RX,
                xorKey = EdifierFrame.XOR_NONE,
            ) + EdifierFrame.encode(
                cmd = ZeroProCodec.CMD_GAME_MODE_GET,
                payload = hexToBytes("0006"),
                header = EdifierFrame.HEADER_RX,
                xorKey = EdifierFrame.XOR_NONE,
            ) + EdifierFrame.encode(
                cmd = ZeroProCodec.CMD_EQ_GET,
                payload = hexToBytes("03"),
                header = EdifierFrame.HEADER_RX,
                xorKey = EdifierFrame.XOR_NONE,
            ) + EdifierFrame.encode(
                cmd = ZeroProCodec.CMD_EQ_GET,
                payload = hexToBytes("ff"),
                header = EdifierFrame.HEADER_RX,
                xorKey = EdifierFrame.XOR_NONE,
            ),
        )
        assertEquals(5, rxFrames.size)
        var state = HeadsetState(
            activeProfileId = profile.id,
            capabilities = profile.supportedCapabilities,
            leftBattery = 80,
            rightBattery = 80,
        )
        rxFrames.forEach { state = profile.applyInboundFrame(state, it) }
        assertEquals(100, state.singleBattery)
        assertNull(state.leftBattery)
        assertNull(state.rightBattery)
        assertEquals(NoiseControlMode.DEEP_ANC, state.noiseMode)
        assertFalse(state.gameModeEnabled)
        assertEquals(EqPreset.ROCK, state.eqPreset)
    }

    @Test
    fun `diag logger masks mac addresses and appearance defaults are valid`() {
        val raw = "Connected to B4:E7:B3:2F:09:24 and CC:14:BC:E6:4E:BE cleanly"
        val masked = DiagLogger.maskMacAddresses(raw)
        assertEquals("Connected to XX:XX:XX:XX:XX:XX and XX:XX:XX:XX:XX:XX cleanly", masked)

        val defaults = AppearancePreferences()
        assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
        assertEquals(ColorSeed.OCEAN, defaults.colorSeed)
        assertEquals(TransitionStyle.SLIDE, defaults.transitionStyle)
        assertEquals(5, ColorSeed.entries.size)
        assertEquals(3, ThemeMode.entries.size)
        assertEquals(3, TransitionStyle.entries.size)
        assertEquals("通用兼容模式", GenericEdifierRfcommProfile.displayName)
    }

    @Test
    fun `rhythm presets merge pjsk servers and include osu and phira`() {
        val pjsk = AutomationManager.RHYTHM_PRESETS.first { it.label == "世界计划 (PJSK)" }
        assertEquals(
            listOf(
                "com.sega.pjsekai",
                "com.hermes.mk",
                "com.hermes.mk.asia",
                "com.sega.ColorfulStage.en",
            ),
            pjsk.packageNames,
        )
        val osu = AutomationManager.RHYTHM_PRESETS.first { it.label == "osu!" }
        assertTrue("sh.ppy.osulazer" in osu.packageNames)
        val phira = AutomationManager.RHYTHM_PRESETS.first { it.label == "Phira" }
        assertEquals(listOf("org.flos.phira"), phira.packageNames)

        assertEquals("2f4fsi1g6@mozmail.com", AppMeta.EMAIL)
        val opts = AggressiveLatencyOptions()
        assertTrue(opts.forceMmapExclusiveAudio)
        assertTrue(opts.suppressWifiCoex)
        assertFalse(opts.enableComboDnd)
    }

    @Test
    fun `enterPairingMode encodes 0xCF command frame accurately`() {
        val frame = ZeroProCodec.enterPairingMode()
        assertArrayEquals(hexToBytes("aaeccf000065"), frame)
    }
}
