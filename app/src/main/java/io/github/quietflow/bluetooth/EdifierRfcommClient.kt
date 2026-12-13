package io.github.quietflow.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.quietflow.protocol.AckEvent
import io.github.quietflow.protocol.ConnectionStatus
import io.github.quietflow.protocol.DeviceCapability
import io.github.quietflow.protocol.DeviceProfileRegistry
import io.github.quietflow.protocol.EdifierDeviceProfile
import io.github.quietflow.protocol.EdifierFrame
import io.github.quietflow.protocol.EdifierFrameParser
import io.github.quietflow.protocol.EqPreset
import io.github.quietflow.protocol.GenericEdifierRfcommProfile
import io.github.quietflow.protocol.GenericProbeProfile
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.protocol.NoiseControlMode
import io.github.quietflow.protocol.ShutdownTimer
import io.github.quietflow.protocol.ZeroProCodec
import io.github.quietflow.protocol.ZeroProProfile
import io.github.quietflow.util.DiagLogger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class EdifierRfcommClient(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(HeadsetState())
    val state: StateFlow<HeadsetState> = _state.asStateFlow()

    private val _ackEvents = MutableSharedFlow<AckEvent>(extraBufferCapacity = 16)
    val ackEvents: SharedFlow<AckEvent> = _ackEvents.asSharedFlow()

    private val writeMutex = Mutex()
    private val connectMutex = Mutex()
    private val pendingTimestampsNs = ConcurrentHashMap<Int, Long>()
    private val pendingAckWaiters = ConcurrentHashMap<Int, CompletableDeferred<Unit>>()

    @Volatile
    private var activeProfile: EdifierDeviceProfile = ZeroProProfile

    @Volatile
    private var socket: BluetoothSocket? = null
    private var readJob: Job? = null
    private var batteryPollJob: Job? = null
    private var syncJob: Job? = null

    @Volatile
    private var hasSyncedStaticInfo = false

    @Volatile
    private var lastDynamicSyncAtMs = 0L

    @Volatile
    private var genericXorOverride: Int = EdifierFrame.XOR_KEY

    @Volatile
    private var lastControlLockRevertAtMs = 0L

    @Volatile
    private var lastOfflineScanFailedAtMs = 0L

    @Volatile
    private var lastUserNoiseSetAtMs = 0L

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun findCandidateDevices(): List<BluetoothDevice> {
        if (!hasConnectPermission()) return emptyList()
        val bonded = adapter?.bondedDevices ?: return emptyList()
        val matching = bonded.filter { device ->
            val hasUuid = device.uuids?.any { it.uuid == ZeroProCodec.RFCOMM_UUID } == true
            if (device.type == BluetoothDevice.DEVICE_TYPE_LE && !hasUuid) {
                return@filter false
            }
            val name = device.name.orEmpty()
            val hasKeyword = DeviceProfileRegistry.allProfiles.any { profile ->
                profile.matchKeywords.any { kw -> name.contains(kw, ignoreCase = true) }
            }
            hasUuid || hasKeyword
        }
        // Prefer currently connected Bluetooth devices first when multiple Edifier headsets are paired.
        val connected = matching.filter { isDeviceAclConnected(it) }
        return connected.ifEmpty { matching }
    }

    private fun isDeviceAclConnected(device: BluetoothDevice): Boolean {
        return try {
            val method = BluetoothDevice::class.java.getMethod("isConnected")
            (method.invoke(device) as? Boolean) == true
        } catch (_: Exception) {
            false
        }
    }

    fun isConnected(): Boolean =
        _state.value.connectionStatus == ConnectionStatus.CONNECTED && socket?.isConnected == true

    fun updateState(transform: (HeadsetState) -> HeadsetState) {
        _state.update(transform)
    }

    fun setEqPassthrough(enabled: Boolean) {
        _state.update {
            if (enabled) {
                it.copy(eqPassthrough = true, eqPreset = EqPreset.SYSTEM_DEFAULT)
            } else {
                it.copy(eqPassthrough = false)
            }
        }
    }

    fun setControlLock(enabled: Boolean) {
        _state.update { it.copy(controlLockEnabled = enabled) }
    }

    fun getGenericXorKey(): Int = genericXorOverride

    suspend fun reconnectWithGenericXor(xorKey: Int): Boolean {
        genericXorOverride = xorKey and 0xFF
        disconnect()
        return connectIfNeeded(force = true)
    }

    @SuppressLint("MissingPermission")
    suspend fun connectIfNeeded(force: Boolean = false): Boolean = connectMutex.withLock {
        if (isConnected()) return@withLock true
        if (!hasConnectPermission()) {
            _state.update {
                it.copy(
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    statusMessage = "缺少蓝牙连接权限",
                )
            }
            return@withLock false
        }
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _state.update {
                it.copy(
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    statusMessage = "系统蓝牙未开启",
                )
            }
            return@withLock false
        }
        val candidates = findCandidateDevices()
        if (candidates.isEmpty()) {
            _state.update {
                it.copy(
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    statusMessage = "未找到已配对的漫步者兼容耳机",
                )
            }
            return@withLock false
        }

        val anyAclConnected = candidates.any { isDeviceAclConnected(it) }
        val nowMs = System.currentTimeMillis()
        if (!anyAclConnected && !force && nowMs - lastOfflineScanFailedAtMs < OFFLINE_SCAN_COOLDOWN_MS) {
            _state.update {
                it.copy(
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    statusMessage = "未检测到已连接耳机，点重连可手动扫描",
                )
            }
            return@withLock false
        }

        for (device in candidates) {
            val baseProfile = DeviceProfileRegistry.resolve(
                deviceName = device.name,
                uuids = device.uuids?.map { it.uuid }.orEmpty(),
            )
            val isFallback = baseProfile === GenericEdifierRfcommProfile
            val resolvedProfile = if (isFallback) {
                GenericProbeProfile(baseProfile, genericXorOverride)
            } else {
                baseProfile
            }
            activeProfile = resolvedProfile

            _state.update {
                it.copy(
                    connectionStatus = ConnectionStatus.CONNECTING,
                    activeProfileId = resolvedProfile.id,
                    activeProfileName = resolvedProfile.displayName,
                    capabilities = resolvedProfile.supportedCapabilities,
                    deviceName = device.name?.takeIf { n -> n.isNotBlank() } ?: resolvedProfile.displayName,
                    btAddress = device.address,
                    singleBattery = null,
                    leftBattery = null,
                    rightBattery = null,
                    isGenericFallback = isFallback,
                    probeCapabilityHex = null,
                    rawProbeResponses = emptyMap(),
                    statusMessage = "正在连接控制通道...",
                )
            }

            try {
                closeSocketOnly()
                val rfcommSocket = device.createRfcommSocketToServiceRecord(resolvedProfile.serviceUuid)
                rfcommSocket.connect()
                socket = rfcommSocket
                hasSyncedStaticInfo = false
                lastDynamicSyncAtMs = 0L
                DiagLogger.log(
                    "BT",
                    "RFCOMM connected to ${device.name} (${device.address}), profile=${resolvedProfile.id}, xor=0x${resolvedProfile.payloadXorKey.toString(16)}",
                )
                _state.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.CONNECTED,
                        statusMessage = null,
                    )
                }
                startReadLoop(rfcommSocket, resolvedProfile)
                startBatteryPolling()
                launchInitialSync()
                return@withLock true
            } catch (e: IOException) {
                Log.w(TAG, "RFCOMM connect failed for ${device.name}: ${e.message}")
                DiagLogger.log("BT", "RFCOMM connect failed (${device.name}): ${e.message}")
                closeSocketOnly()
            } catch (e: SecurityException) {
                Log.w(TAG, "RFCOMM permission error: ${e.message}")
                DiagLogger.log("BT", "RFCOMM permission error: ${e.message}")
                _state.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.DISCONNECTED,
                        statusMessage = "蓝牙权限受限",
                    )
                }
                return@withLock false
            }
        }

        if (!anyAclConnected) {
            lastOfflineScanFailedAtMs = System.currentTimeMillis()
        }
        _state.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                statusMessage = if (anyAclConnected) {
                    "通道被占用，请关闭官方应用后重试"
                } else {
                    "耳机未连接"
                },
            )
        }
        return@withLock false
    }

    fun disconnect(reason: String? = null) {
        if (socket != null || reason != null) {
            DiagLogger.log("BT", "RFCOMM disconnected: ${reason ?: "normal"}")
        }
        syncJob?.cancel()
        syncJob = null
        readJob?.cancel()
        readJob = null
        batteryPollJob?.cancel()
        batteryPollJob = null
        hasSyncedStaticInfo = false
        closeSocketOnly()
        pendingTimestampsNs.clear()
        pendingAckWaiters.values.forEach { it.cancel() }
        pendingAckWaiters.clear()
        _state.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                statusMessage = reason,
            )
        }
    }

    private fun closeSocketOnly() {
        try {
            socket?.close()
        } catch (_: IOException) {
        } finally {
            socket = null
        }
    }

    private fun startReadLoop(activeSocket: BluetoothSocket, profile: EdifierDeviceProfile) {
        readJob?.cancel()
        readJob = scope.launch(Dispatchers.IO) {
            val parser = EdifierFrameParser(xorKey = profile.payloadXorKey)
            val buffer = ByteArray(1024)
            try {
                val input = activeSocket.inputStream
                while (isActive) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    val frames = parser.feed(buffer, read)
                    for (frame in frames) {
                        handleInboundFrame(frame, profile)
                    }
                }
            } catch (e: IOException) {
                Log.d(TAG, "RFCOMM read loop ended: ${e.message}")
            } finally {
                if (socket === activeSocket) {
                    disconnect("连接已断开")
                }
            }
        }
    }

    private fun startBatteryPolling() {
        batteryPollJob?.cancel()
        batteryPollJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(60_000L)
                if (isConnected()) {
                    val (cmd, bytes) = activeProfile.queryBatteryCommand()
                    sendAndWaitAck(cmd, bytes, timeoutMs = 200L)
                }
            }
        }
    }

    private fun launchInitialSync() {
        syncJob?.cancel()
        lastDynamicSyncAtMs = System.currentTimeMillis()
        syncJob = scope.launch(Dispatchers.IO) {
            val staticCmds = setOf(
                ZeroProCodec.CMD_NAME_GET,
                ZeroProCodec.CMD_FW_VERSION_GET,
                ZeroProCodec.CMD_MAC_GET,
            )
            val allQueries = activeProfile.initialSyncCommands()
            val toSend = if (hasSyncedStaticInfo) {
                allQueries.filterNot { it.first in staticCmds }
            } else {
                allQueries
            }
            for ((cmd, bytes) in toSend) {
                if (!isActive || !isConnected()) break
                sendAndWaitAck(cmd, bytes, timeoutMs = 140L)
            }
            if (isActive && isConnected()) {
                hasSyncedStaticInfo = true
                lastDynamicSyncAtMs = System.currentTimeMillis()
            }
        }
    }

    suspend fun refreshDynamicState() {
        if (!connectIfNeeded()) return
        if (syncJob?.isActive == true) return
        val now = System.currentTimeMillis()
        if (now - lastDynamicSyncAtMs < DYNAMIC_REFRESH_THROTTLE_MS) return
        lastDynamicSyncAtMs = now
        syncJob?.cancel()
        syncJob = scope.launch(Dispatchers.IO) {
            val queries = buildList {
                add(activeProfile.queryBatteryCommand())
                activeProfile.queryNoiseCommand()?.let { add(it) }
            }
            for ((cmd, bytes) in queries) {
                if (!isActive || !isConnected()) break
                sendAndWaitAck(cmd, bytes, timeoutMs = 140L)
            }
        }
    }

    private fun handleInboundFrame(frame: EdifierFrame, profile: EdifierDeviceProfile) {
        val sentAt = pendingTimestampsNs.remove(frame.cmd)
        val rawRttMs = sentAt?.let { ((System.nanoTime() - it) / 1_000_000L).coerceAtLeast(1L) }
        val rttMs = rawRttMs?.takeIf { it <= MAX_VALID_RTT_MS }

        pendingAckWaiters.remove(frame.cmd)?.complete(Unit)

        val payloadHex = frame.payload.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        if (frame.cmd != CMD_MEDIA_METADATA_PUSH) {
            DiagLogger.log(
                "RX",
                "cmd=0x%02X len=%d rtt=%s payload=%s".format(
                    frame.cmd,
                    frame.payload.size,
                    rttMs?.let { "${it}ms" } ?: "-",
                    if (frame.cmd == ZeroProCodec.CMD_MAC_GET) "masked" else payloadHex,
                ),
            )
        }

        val nowMs = System.currentTimeMillis()
        val noiseQueryCmd = profile.queryNoiseCommand()?.first
        val currentState = _state.value

        // Phone Control Lock: bounce back unsolicited physical/touch toggles on the headset
        if (currentState.controlLockEnabled && rttMs == null) {
            if (noiseQueryCmd != null &&
                (frame.cmd == noiseQueryCmd || frame.cmd == ZeroProCodec.CMD_NOISE_SET) &&
                DeviceCapability.NOISE_CONTROL in profile.supportedCapabilities &&
                frame.payload.size >= 2
            ) {
                val incomingMode = NoiseControlMode.fromCode(frame.payload[1].toInt() and 0xFF)
                if (incomingMode != null && incomingMode != currentState.noiseMode) {
                    if (nowMs - lastControlLockRevertAtMs >= CONTROL_LOCK_DEBOUNCE_MS) {
                        lastControlLockRevertAtMs = nowMs
                        DiagLogger.log(
                            "LOCK",
                            "Reverted unsolicited noise mode ${incomingMode.name} -> ${currentState.noiseMode.name}",
                        )
                        val levelArg = if (currentState.noiseMode == NoiseControlMode.AMBIENT &&
                            DeviceCapability.AMBIENT_LEVEL in profile.supportedCapabilities
                        ) {
                            currentState.ambientLevel
                        } else {
                            null
                        }
                        profile.encodeNoiseMode(currentState.noiseMode, levelArg)?.let { (c, bytes) ->
                            scope.launch(Dispatchers.IO) { sendAndWaitAck(c, bytes, timeoutMs = USER_CMD_ACK_TIMEOUT_MS) }
                        }
                    }
                    return
                }
            }
            if ((frame.cmd == ZeroProCodec.CMD_GAME_MODE_GET || frame.cmd == ZeroProCodec.CMD_GAME_MODE_SET) &&
                DeviceCapability.GAME_MODE in profile.supportedCapabilities &&
                frame.payload.isNotEmpty()
            ) {
                val incomingGame = (frame.payload[0].toInt() and 0xFF) != 0
                if (incomingGame != currentState.gameModeEnabled) {
                    if (nowMs - lastControlLockRevertAtMs >= CONTROL_LOCK_DEBOUNCE_MS) {
                        lastControlLockRevertAtMs = nowMs
                        DiagLogger.log(
                            "LOCK",
                            "Reverted unsolicited game mode $incomingGame -> ${currentState.gameModeEnabled}",
                        )
                        val (c, bytes) = profile.encodeGameMode(currentState.gameModeEnabled)
                        scope.launch(Dispatchers.IO) { sendAndWaitAck(c, bytes, timeoutMs = USER_CMD_ACK_TIMEOUT_MS) }
                    }
                    return
                }
            }
        }

        // Guard against delayed unsolicited 0xCC push flickering UI after a rapid user mode switch
        if (noiseQueryCmd != null && frame.cmd == noiseQueryCmd && rttMs == null && frame.payload.size >= 2) {
            val ageMs = nowMs - lastUserNoiseSetAtMs
            val incomingMode = NoiseControlMode.fromCode(frame.payload[1].toInt() and 0xFF)
            if (ageMs < UNSOLICITED_NOISE_GUARD_MS &&
                incomingMode != null &&
                incomingMode != currentState.noiseMode
            ) {
                DiagLogger.log(
                    "RX",
                    "Ignored stale unsolicited 0xCC (${incomingMode.name}) within ${ageMs}ms of user switch",
                )
                return
            }
        }

        val recordedHex = if (frame.cmd == ZeroProCodec.CMD_MAC_GET) "XX:XX:XX:XX:XX:XX" else payloadHex
        _state.update { current ->
            val updated = profile.applyInboundFrame(current, frame, nowMs)
            val withProbe = updated.copy(
                probeCapabilityHex = if (frame.cmd == GenericProbeProfile.CMD_CAPABILITY_PROBE) {
                    payloadHex
                } else {
                    updated.probeCapabilityHex
                },
                rawProbeResponses = updated.rawProbeResponses + (frame.cmd to recordedHex),
            )
            if (rttMs != null) withProbe.copy(lastRttMs = rttMs) else withProbe
        }

        if (rttMs != null) {
            _ackEvents.tryEmit(AckEvent(cmd = frame.cmd, rttMs = rttMs))
        }
    }

    suspend fun setNoiseMode(mode: NoiseControlMode, ambientLevel: Int? = null): Boolean {
        if (DeviceCapability.NOISE_CONTROL !in activeProfile.supportedCapabilities) return false
        syncJob?.cancel()
        lastUserNoiseSetAtMs = System.currentTimeMillis()
        val effectiveLevel = ambientLevel ?: _state.value.ambientLevel
        _state.update {
            it.copy(
                noiseMode = mode,
                ambientLevel = if (mode == NoiseControlMode.AMBIENT) {
                    effectiveLevel.coerceIn(activeProfile.ambientLevelRange)
                } else {
                    it.ambientLevel
                },
            )
        }
        val levelArg = if (mode == NoiseControlMode.AMBIENT && ambientLevel != null) ambientLevel else null
        val (cmd, bytes) = activeProfile.encodeNoiseMode(mode, levelArg) ?: return false
        return sendUserCommandWithRetry(cmd, bytes)
    }

    suspend fun setAmbientLevel(level: Int): Boolean {
        if (DeviceCapability.AMBIENT_LEVEL !in activeProfile.supportedCapabilities) return false
        syncJob?.cancel()
        lastUserNoiseSetAtMs = System.currentTimeMillis()
        val clamped = level.coerceIn(activeProfile.ambientLevelRange)
        _state.update {
            it.copy(noiseMode = NoiseControlMode.AMBIENT, ambientLevel = clamped)
        }
        val (cmd, bytes) = activeProfile.encodeNoiseMode(NoiseControlMode.AMBIENT, clamped) ?: return false
        return sendUserCommandWithRetry(cmd, bytes)
    }

    suspend fun setEqPreset(preset: EqPreset): Boolean {
        syncJob?.cancel()
        if (!preset.isHardwarePreset) {
            _state.update { it.copy(eqPassthrough = true, eqPreset = EqPreset.SYSTEM_DEFAULT) }
            return true
        }
        _state.update { it.copy(eqPassthrough = false, eqPreset = preset) }
        val (cmd, bytes) = activeProfile.encodeEqPreset(preset)
        val sent = sendUserCommandWithRetry(cmd, bytes)
        if (sent) {
            val (qCmd, qBytes) = activeProfile.queryEqCommand()
            sendAndWaitAck(qCmd, qBytes, timeoutMs = 150L)
        }
        return sent
    }

    suspend fun setGameMode(enabled: Boolean): Boolean {
        syncJob?.cancel()
        _state.update { it.copy(gameModeEnabled = enabled) }
        val (cmd, bytes) = activeProfile.encodeGameMode(enabled)
        return sendUserCommandWithRetry(cmd, bytes)
    }

    suspend fun setPromptVolume(level: Int): Boolean {
        syncJob?.cancel()
        val clamped = level.coerceIn(activeProfile.promptVolumeRange)
        _state.update { it.copy(promptVolume = clamped) }
        val (cmd, bytes) = activeProfile.encodePromptVolume(clamped)
        return sendUserCommandWithRetry(cmd, bytes)
    }

    suspend fun setShutdownTimer(timer: ShutdownTimer): Boolean {
        syncJob?.cancel()
        val now = System.currentTimeMillis()
        _state.update {
            if (timer.minutes <= 0) {
                it.copy(
                    shutdownTimer = ShutdownTimer.OFF,
                    shutdownEndTimeMs = null,
                    shutdownRemainingSeconds = null,
                )
            } else {
                it.copy(
                    shutdownTimer = timer,
                    shutdownEndTimeMs = now + timer.minutes * 60_000L,
                    shutdownRemainingSeconds = timer.minutes * 60,
                )
            }
        }
        val (cmd, bytes) = activeProfile.encodeShutdownTimer(timer.minutes)
        return sendUserCommandWithRetry(cmd, bytes)
    }

    suspend fun enterPairingMode(): Boolean {
        if (!isConnected()) return false
        syncJob?.cancel()
        val (cmd, bytes) = activeProfile.encodeEnterPairingMode()
        DiagLogger.log("BT", "Sending enterPairingMode cmd=0x%02X".format(cmd))
        val ok = sendRaw(cmd, bytes)
        if (ok) {
            delay(180L)
            disconnect("耳机已进入蓝牙配对模式")
        }
        return ok
    }

    private suspend fun sendUserCommandWithRetry(cmd: Int, frameBytes: ByteArray): Boolean {
        if (!isConnected() && !connectIfNeeded()) return false
        val acked = sendAndWaitAck(cmd, frameBytes, timeoutMs = USER_CMD_ACK_TIMEOUT_MS)
        if (acked) return true
        if (!isConnected()) return false
        DiagLogger.log("TX", "No ACK within ${USER_CMD_ACK_TIMEOUT_MS}ms for cmd=0x%02X, retrying once".format(cmd))
        return sendAndWaitAck(cmd, frameBytes, timeoutMs = USER_CMD_ACK_TIMEOUT_MS)
    }

    private suspend fun sendAndWaitAck(cmd: Int, frameBytes: ByteArray, timeoutMs: Long): Boolean {
        val waiter = CompletableDeferred<Unit>()
        pendingAckWaiters.put(cmd, waiter)?.cancel()
        val written = sendRaw(cmd, frameBytes)
        if (!written) {
            pendingAckWaiters.remove(cmd, waiter)
            waiter.cancel()
            return false
        }
        val ok = withTimeoutOrNull(timeoutMs) { waiter.await() } != null
        pendingAckWaiters.remove(cmd, waiter)
        return ok
    }

    private suspend fun sendRaw(cmd: Int, frameBytes: ByteArray): Boolean = writeMutex.withLock {
        val activeSocket = socket ?: return@withLock false
        return@withLock try {
            pendingTimestampsNs[cmd] = System.nanoTime()
            activeSocket.outputStream.write(frameBytes)
            activeSocket.outputStream.flush()
            DiagLogger.log("TX", "cmd=0x%02X bytes=%d".format(cmd, frameBytes.size))
            true
        } catch (e: IOException) {
            pendingTimestampsNs.remove(cmd)
            Log.w(TAG, "Write failed for cmd=0x${cmd.toString(16)}: ${e.message}")
            DiagLogger.log("TX", "Write failed cmd=0x%02X: %s".format(cmd, e.message))
            disconnect("写入失败，请重连耳机")
            false
        }
    }

    companion object {
        private const val TAG = "EdifierRfcommClient"
        private const val CMD_MEDIA_METADATA_PUSH = 0x50
        private const val MAX_VALID_RTT_MS = 5000L
        private const val DYNAMIC_REFRESH_THROTTLE_MS = 10_000L
        private const val USER_CMD_ACK_TIMEOUT_MS = 350L
        private const val UNSOLICITED_NOISE_GUARD_MS = 1200L
        private const val CONTROL_LOCK_DEBOUNCE_MS = 600L
        private const val OFFLINE_SCAN_COOLDOWN_MS = 8_000L
    }
}
