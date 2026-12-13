package io.github.quietflow.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.service.quicksettings.TileService
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.quietflow.AppMeta
import io.github.quietflow.MainActivity
import io.github.quietflow.R
import io.github.quietflow.automation.AutomationManager
import io.github.quietflow.automation.AutomationPreferences
import io.github.quietflow.bluetooth.EdifierRfcommClient
import io.github.quietflow.bluetooth.OfficialAppController
import io.github.quietflow.latency.UltraLowLatencyController
import io.github.quietflow.protocol.AckEvent
import io.github.quietflow.protocol.AggressiveLatencyOptions
import io.github.quietflow.protocol.ConnectionStatus
import io.github.quietflow.protocol.DeviceCapability
import io.github.quietflow.protocol.DeviceProfileRegistry
import io.github.quietflow.protocol.EqPreset
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.protocol.NoiseControlMode
import io.github.quietflow.protocol.ShutdownTimer
import io.github.quietflow.protocol.formatCountdownSeconds
import io.github.quietflow.ui.theme.AppearancePreferences
import io.github.quietflow.ui.theme.AppearanceStore
import io.github.quietflow.util.DiagLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class NotificationPreferences(
    val enabled: Boolean = true,
    val quickModes: List<NoiseControlMode> = listOf(
        NoiseControlMode.DEEP_ANC,
        NoiseControlMode.WIND_REDUCTION,
        NoiseControlMode.AMBIENT,
    ),
    val showEqInSubtitle: Boolean = true,
    val showCountdownInSubtitle: Boolean = true,
)

class HeadsetService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): HeadsetService = this@HeadsetService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var prefs: SharedPreferences
    private lateinit var rfcommClient: EdifierRfcommClient
    private val latencyController = UltraLowLatencyController()

    private val _notifPrefs = MutableStateFlow(NotificationPreferences())
    val notifPrefs: StateFlow<NotificationPreferences> = _notifPrefs.asStateFlow()

    private val _autoPrefs = MutableStateFlow(AutomationPreferences())
    val autoPrefs: StateFlow<AutomationPreferences> = _autoPrefs.asStateFlow()

    private val _aggressiveOptions = MutableStateFlow(AggressiveLatencyOptions())
    val aggressiveOptions: StateFlow<AggressiveLatencyOptions> = _aggressiveOptions.asStateFlow()

    private val _appearancePrefs = MutableStateFlow(AppearancePreferences())
    val appearancePrefs: StateFlow<AppearancePreferences> = _appearancePrefs.asStateFlow()

    private val _yieldedToOfficial = MutableStateFlow(false)
    val yieldedToOfficial: StateFlow<Boolean> = _yieldedToOfficial.asStateFlow()

    val headsetState: StateFlow<HeadsetState> get() = rfcommClient.state
    val ackEvents: SharedFlow<AckEvent> get() = rfcommClient.ackEvents

    private var isForegroundStarted = false
    private var previousConnectionStatus = ConnectionStatus.DISCONNECTED
    private var wasAutoTriggeredBoost = false
    private var wasAutoTriggeredHardwareGameOnly = false
    private var noiseModeBeforeAppTrigger: NoiseControlMode? = null
    private var lowBatteryTriggeredThisSession = false
    private var countdownJob: Job? = null
    private var watcherJob: Job? = null

    private val aclReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            val candidates = rfcommClient.findCandidateDevices()
            if (device == null || candidates.none { it.address == device.address }) return

            when (action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    if (!_yieldedToOfficial.value) {
                        serviceScope.launch { rfcommClient.connectIfNeeded(force = true) }
                    }
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (rfcommClient.state.value.btAddress == null ||
                        rfcommClient.state.value.btAddress == device.address
                    ) {
                        rfcommClient.disconnect("蓝牙已断开")
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        DiagLogger.init(applicationContext)
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        _notifPrefs.value = loadNotificationPrefs()
        _autoPrefs.value = AutomationManager.load(prefs)
        _aggressiveOptions.value = UltraLowLatencyController.loadOptions(prefs)
        _appearancePrefs.value = AppearanceStore.load(prefs)
        rfcommClient = EdifierRfcommClient(applicationContext, serviceScope)

        if (prefs.getBoolean(KEY_EQ_PASSTHROUGH, false)) {
            rfcommClient.setEqPassthrough(true)
        }
        if (prefs.getBoolean(KEY_CONTROL_LOCK, false)) {
            rfcommClient.setControlLock(true)
        }

        createNotificationChannel()
        registerAclReceiver()

        serviceScope.launch {
            val hasRoot = latencyController.probeRootAvailability()
            rfcommClient.updateState { state ->
                state.copy(
                    latencyBoost = state.latencyBoost.copy(
                        rootAvailable = hasRoot,
                        statusNote = if (hasRoot) "未开启（Root 调度已就绪）" else "未开启",
                    ),
                )
            }
        }

        serviceScope.launch {
            rfcommClient.state.collectLatest { state ->
                if (previousConnectionStatus != ConnectionStatus.CONNECTED &&
                    state.connectionStatus == ConnectionStatus.CONNECTED
                ) {
                    lowBatteryTriggeredThisSession = false
                    val auto = _autoPrefs.value
                    if (auto.autoNoiseOnConnectEnabled || auto.autoEqOnConnectEnabled) {
                        serviceScope.launch(Dispatchers.IO) {
                            delay(200L)
                            if (auto.autoNoiseOnConnectEnabled &&
                                DeviceCapability.NOISE_CONTROL in state.capabilities
                            ) {
                                DiagLogger.log(
                                    "AUTO",
                                    "On-connect switching noiseMode=${auto.autoNoiseOnConnectMode.name}",
                                )
                                rfcommClient.setNoiseMode(auto.autoNoiseOnConnectMode)
                            }
                            if (auto.autoEqOnConnectEnabled) {
                                delay(60L)
                                DiagLogger.log(
                                    "AUTO",
                                    "On-connect switching eqPreset=${auto.autoEqOnConnectPreset.name}",
                                )
                                setEqPreset(auto.autoEqOnConnectPreset)
                            }
                        }
                    }
                } else if (previousConnectionStatus == ConnectionStatus.CONNECTED &&
                    state.connectionStatus == ConnectionStatus.DISCONNECTED
                ) {
                    lowBatteryTriggeredThisSession = false
                    noiseModeBeforeAppTrigger = null
                    if (_autoPrefs.value.autoResetBoostOnDisconnect && state.latencyBoost.enabled) {
                        DiagLogger.log("AUTO", "Bluetooth disconnected, resetting latency boost")
                        wasAutoTriggeredBoost = false
                        applyUltraLowLatency(enabled = false, autoTriggeredPackage = null)
                    }
                }
                previousConnectionStatus = state.connectionStatus

                // Low battery protection rule
                val auto = _autoPrefs.value
                if (state.connectionStatus == ConnectionStatus.CONNECTED &&
                    DeviceCapability.NOISE_CONTROL in state.capabilities &&
                    auto.lowBatteryThreshold > 0 &&
                    auto.lowBatteryDisableAnc
                ) {
                    val minBat = listOfNotNull(
                        state.singleBattery,
                        state.leftBattery,
                        state.rightBattery,
                    ).minOrNull()
                    if (minBat != null && minBat <= auto.lowBatteryThreshold) {
                        if (!lowBatteryTriggeredThisSession && state.noiseMode != NoiseControlMode.OFF) {
                            lowBatteryTriggeredThisSession = true
                            DiagLogger.log(
                                "AUTO",
                                "Low battery ($minBat% <= ${auto.lowBatteryThreshold}%), turning ANC OFF",
                            )
                            setNoiseMode(NoiseControlMode.OFF)
                        }
                    } else if (minBat != null && minBat > auto.lowBatteryThreshold + 5) {
                        lowBatteryTriggeredThisSession = false
                    }
                }

                syncNotification(state, _notifPrefs.value)
                requestTileUpdate()
            }
        }

        // Countdown ticker loop triggered whenever shutdownEndTimeMs changes
        serviceScope.launch {
            rfcommClient.state
                .map { it.shutdownEndTimeMs }
                .distinctUntilChanged()
                .collectLatest { endTimeMs ->
                    countdownJob?.cancel()
                    if (endTimeMs != null) {
                        countdownJob = serviceScope.launch {
                            while (isActive) {
                                val remainingSec = ((endTimeMs - System.currentTimeMillis()) / 1000L).toInt()
                                if (remainingSec <= 0) {
                                    rfcommClient.updateState {
                                        it.copy(
                                            shutdownTimer = ShutdownTimer.OFF,
                                            shutdownEndTimeMs = null,
                                            shutdownRemainingSeconds = null,
                                        )
                                    }
                                    break
                                } else {
                                    rfcommClient.updateState {
                                        it.copy(shutdownRemainingSeconds = remainingSec)
                                    }
                                }
                                delay(1000L)
                            }
                        }
                    }
                }
        }

        // App-aware foreground watcher (runs only while connected and at least one app rule exists)
        serviceScope.launch {
            rfcommClient.state
                .map { it.connectionStatus }
                .distinctUntilChanged()
                .collectLatest { restartWatcherIfNeeded(it, _autoPrefs.value) }
        }
        serviceScope.launch {
            _autoPrefs.collectLatest { auto ->
                restartWatcherIfNeeded(rfcommClient.state.value.connectionStatus, auto)
            }
        }

        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.connectIfNeeded()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForegroundIfNeeded()
        when (intent?.action) {
            ACTION_SET_NOISE_MODE -> {
                val code = intent.getIntExtra(EXTRA_NOISE_CODE, -1)
                val tapped = NoiseControlMode.fromCode(code)
                if (tapped != null) {
                    val next = if (headsetState.value.noiseMode == tapped) {
                        NoiseControlMode.OFF
                    } else {
                        tapped
                    }
                    DiagLogger.log("NOTIF", "Action tap=${tapped.name} -> next=${next.name}")
                    setNoiseMode(next)
                }
            }

            ACTION_CYCLE_NOISE_MODE -> {
                val cycle = listOf(
                    NoiseControlMode.DEEP_ANC,
                    NoiseControlMode.WIND_REDUCTION,
                    NoiseControlMode.AMBIENT,
                    NoiseControlMode.OFF,
                )
                val current = headsetState.value.noiseMode
                val idx = cycle.indexOf(current)
                val next = cycle[(idx + 1) % cycle.size]
                setNoiseMode(next)
            }

            ACTION_TOGGLE_GAME_MODE -> {
                val next = !headsetState.value.gameModeEnabled
                DiagLogger.log("NOTIF", "Toggle gameMode -> $next")
                setGameMode(next)
            }

            ACTION_CYCLE_EQ -> {
                val presets = EqPreset.entries
                val current = headsetState.value.eqPreset
                val next = presets[(presets.indexOf(current) + 1) % presets.size]
                DiagLogger.log("NOTIF", "Cycle EQ -> ${next.name}")
                setEqPreset(next)
            }

            ACTION_RECONNECT -> reconnect()
        }
        return if (_yieldedToOfficial.value) START_NOT_STICKY else START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        countdownJob?.cancel()
        watcherJob?.cancel()
        try {
            unregisterReceiver(aclReceiver)
        } catch (_: IllegalArgumentException) {
        }
        rfcommClient.disconnect()
        serviceScope.cancel()
        super.onDestroy()
    }

    fun reconnect() {
        _yieldedToOfficial.value = false
        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.connectIfNeeded(force = true)
        }
    }

    fun reprobeRootIfNeeded() {
        if (headsetState.value.latencyBoost.rootAvailable != true) {
            reprobeRoot()
        }
    }

    fun takeOverFromOfficialApp(
        onFeedback: (String) -> Unit,
        onNeedManualStop: (String) -> Unit,
    ) {
        _yieldedToOfficial.value = false
        serviceScope.launch(Dispatchers.IO) {
            val installed = OfficialAppController.findInstalledOfficialPackages(applicationContext)
            if (installed.isEmpty()) {
                withContext(Dispatchers.Main.immediate) {
                    onFeedback("未检测到官方应用，正在重连耳机…")
                }
                rfcommClient.connectIfNeeded(force = true)
                return@launch
            }
            val hasRoot = latencyController.reprobeRootAvailability()
            rfcommClient.updateState { state ->
                val note = if (state.latencyBoost.enabled) {
                    state.latencyBoost.statusNote
                } else if (hasRoot) {
                    "未开启（Root 调度已就绪）"
                } else {
                    "未开启"
                }
                state.copy(
                    latencyBoost = state.latencyBoost.copy(
                        rootAvailable = hasRoot,
                        statusNote = note,
                    ),
                )
            }
            if (hasRoot) {
                val stopped = OfficialAppController.forceStopOfficialAppsWithRoot(installed)
                rfcommClient.disconnect()
                rfcommClient.connectIfNeeded(force = true)
                withContext(Dispatchers.Main.immediate) {
                    onFeedback(
                        if (stopped) "已强制结束官方应用后台，正在接管重连"
                        else "已尝试停止官方应用，正在重连…",
                    )
                }
            } else {
                withContext(Dispatchers.Main.immediate) {
                    onFeedback("未获取到 Root 权限，请在应用信息页手动强行停止")
                    onNeedManualStop(installed.first())
                }
            }
        }
    }

    fun yieldAndShutdown(launchOfficialPkg: String?, onComplete: () -> Unit) {
        _yieldedToOfficial.value = true
        rfcommClient.disconnect("已让出通道给官方应用")
        if (isForegroundStarted) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            isForegroundStarted = false
        }
        stopSelf()
        if (!launchOfficialPkg.isNullOrBlank()) {
            OfficialAppController.launchOfficialApp(applicationContext, launchOfficialPkg)
        }
        onComplete()
    }

    fun refreshDynamicState() {
        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.refreshDynamicState()
        }
    }

    fun setNoiseMode(mode: NoiseControlMode) {
        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.setNoiseMode(mode)
        }
    }

    fun setAmbientLevel(level: Int) {
        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.setAmbientLevel(level)
        }
    }

    fun setEqPreset(preset: EqPreset) {
        prefs.edit().putBoolean(KEY_EQ_PASSTHROUGH, !preset.isHardwarePreset).apply()
        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.setEqPreset(preset)
        }
    }

    fun setGameMode(enabled: Boolean) {
        wasAutoTriggeredHardwareGameOnly = false
        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.setGameMode(enabled)
        }
    }

    fun setPromptVolume(level: Int) {
        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.setPromptVolume(level)
        }
    }

    fun setShutdownTimer(timer: ShutdownTimer) {
        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.setShutdownTimer(timer)
        }
    }

    fun enterPairingMode(onResult: (Boolean) -> Unit) {
        serviceScope.launch(Dispatchers.IO) {
            val ok = rfcommClient.enterPairingMode()
            withContext(Dispatchers.Main.immediate) {
                onResult(ok)
            }
        }
    }

    fun setUltraLowLatencyEnabled(enabled: Boolean) {
        wasAutoTriggeredBoost = false
        applyUltraLowLatency(enabled = enabled, autoTriggeredPackage = null)
    }

    fun updateAggressiveOptions(transform: (AggressiveLatencyOptions) -> AggressiveLatencyOptions) {
        val next = transform(_aggressiveOptions.value)
        _aggressiveOptions.value = next
        UltraLowLatencyController.saveOptions(prefs, next)
    }

    fun reprobeRoot() {
        serviceScope.launch(Dispatchers.IO) {
            val hasRoot = latencyController.reprobeRootAvailability()
            rfcommClient.updateState { state ->
                val note = if (state.latencyBoost.enabled) {
                    state.latencyBoost.statusNote
                } else if (hasRoot) {
                    "未开启（Root 调度已就绪）"
                } else {
                    "未开启"
                }
                state.copy(
                    latencyBoost = state.latencyBoost.copy(
                        rootAvailable = hasRoot,
                        statusNote = note,
                    ),
                )
            }
        }
    }

    fun setNotificationEnabled(enabled: Boolean) {
        val updated = _notifPrefs.value.copy(enabled = enabled)
        updateNotifPrefs(updated)
    }

    fun setNotificationQuickModes(modes: List<NoiseControlMode>) {
        val normalized = modes.distinct().take(3)
        if (normalized.isEmpty()) return
        updateNotifPrefs(_notifPrefs.value.copy(quickModes = normalized))
    }

    fun setNotificationSubtitleOptions(showEq: Boolean, showCountdown: Boolean) {
        updateNotifPrefs(
            _notifPrefs.value.copy(
                showEqInSubtitle = showEq,
                showCountdownInSubtitle = showCountdown,
            ),
        )
    }

    fun updateAutomationPrefs(transform: (AutomationPreferences) -> AutomationPreferences) {
        val next = transform(_autoPrefs.value)
        _autoPrefs.value = next
        AutomationManager.save(prefs, next)
    }

    fun updateAppearancePrefs(transform: (AppearancePreferences) -> AppearancePreferences) {
        val next = transform(_appearancePrefs.value)
        _appearancePrefs.value = next
        AppearanceStore.save(prefs, next)
    }

    fun setControlLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTROL_LOCK, enabled).apply()
        rfcommClient.setControlLock(enabled)
        DiagLogger.log("LOCK", "Control lock=$enabled")
    }

    fun getGenericXorKey(): Int = rfcommClient.getGenericXorKey()

    fun reconnectWithGenericXor(xorKey: Int) {
        serviceScope.launch(Dispatchers.IO) {
            rfcommClient.reconnectWithGenericXor(xorKey)
        }
    }

    fun buildSanitizedProbeReport(): String {
        val s = headsetState.value
        val activeProfile = DeviceProfileRegistry.byId(s.activeProfileId)
        val xorKey = if (s.isGenericFallback) getGenericXorKey() else activeProfile.payloadXorKey
        val xorHex = "0x%02X".format(xorKey)
        val cmdLines = s.rawProbeResponses.entries
            .sortedBy { it.key }
            .joinToString("\n") { (cmd, hex) ->
                "- `0x%02X`: `%s`".format(cmd, hex.ifEmpty { "(empty)" })
            }
            .ifEmpty { "- *(无探测响应)*" }
        return """
            |### ${AppMeta.APP_NAME} (${AppMeta.APP_EN_NAME}) v${AppMeta.VERSION_NAME} 机型适配报告
            |- 设备名称: `${s.deviceName}`
            |- 固件版本: `${s.firmwareVersion ?: "--"}`
            |- 蓝牙地址: `XX:XX:XX:XX:XX:XX` (已脱敏)
            |- 匹配槽位: `${s.activeProfileId}` (fallback=${s.isGenericFallback})
            |- XOR 密钥: `$xorHex`
            |- 能力特征 (0xD8): `${s.probeCapabilityHex ?: "--"}`
            |- 电池状态: single=`${s.singleBattery}`, L=`${s.leftBattery}`, R=`${s.rightBattery}`
            |- 环境信息: Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})
            |
            |#### 探测到的蓝牙帧响应
            |$cmdLines
        """.trimMargin().let { DiagLogger.maskMacAddresses(it) }
    }

    fun buildShareReportIntent(): Intent {
        val report = buildSanitizedProbeReport()
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${AppMeta.APP_NAME} 机型适配探测报告 - ${headsetState.value.deviceName}")
            putExtra(Intent.EXTRA_TEXT, report)
        }
    }

    private fun updateNotifPrefs(updated: NotificationPreferences) {
        _notifPrefs.value = updated
        prefs.edit()
            .putBoolean(KEY_NOTIF_ENABLED, updated.enabled)
            .putString(KEY_NOTIF_MODES, updated.quickModes.joinToString(",") { it.code.toString() })
            .putBoolean(KEY_NOTIF_SHOW_EQ, updated.showEqInSubtitle)
            .putBoolean(KEY_NOTIF_SHOW_COUNTDOWN, updated.showCountdownInSubtitle)
            .apply()
        syncNotification(headsetState.value, updated)
    }

    private fun loadNotificationPrefs(): NotificationPreferences {
        val enabled = prefs.getBoolean(KEY_NOTIF_ENABLED, true)
        val raw = prefs.getString(KEY_NOTIF_MODES, null)
        val modes = raw?.split(",")
            ?.mapNotNull { it.toIntOrNull()?.let(NoiseControlMode::fromCode) }
            ?.distinct()
            ?.take(3)
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(
                NoiseControlMode.DEEP_ANC,
                NoiseControlMode.WIND_REDUCTION,
                NoiseControlMode.AMBIENT,
            )
        return NotificationPreferences(
            enabled = enabled,
            quickModes = modes,
            showEqInSubtitle = prefs.getBoolean(KEY_NOTIF_SHOW_EQ, true),
            showCountdownInSubtitle = prefs.getBoolean(KEY_NOTIF_SHOW_COUNTDOWN, true),
        )
    }

    private fun restartWatcherIfNeeded(
        connectionStatus: ConnectionStatus,
        auto: AutomationPreferences,
    ) {
        watcherJob?.cancel()
        val needLatencyWatch = auto.autoLatencyEnabled && auto.autoLatencyPackages.isNotEmpty()
        val needNoiseWatch = auto.autoNoiseAppEnabled && auto.autoNoiseAppPackages.isNotEmpty()
        val needMediaWatch = auto.autoMediaNoiseEnabled &&
            DeviceCapability.NOISE_CONTROL in rfcommClient.state.value.capabilities

        if (connectionStatus != ConnectionStatus.CONNECTED || (!needLatencyWatch && !needNoiseWatch && !needMediaWatch)) {
            if (wasAutoTriggeredBoost && rfcommClient.state.value.latencyBoost.enabled) {
                wasAutoTriggeredBoost = false
                applyUltraLowLatency(enabled = false, autoTriggeredPackage = null)
            }
            if (wasAutoTriggeredHardwareGameOnly && rfcommClient.state.value.gameModeEnabled) {
                wasAutoTriggeredHardwareGameOnly = false
                setGameMode(false)
            }
            return
        }

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        watcherJob = serviceScope.launch(Dispatchers.IO) {
            var latencyLeaveStreak = 0
            var noiseLeaveStreak = 0
            var wasMusicActive: Boolean? = null
            var musicIdleStreak = 0
            while (isActive) {
                val currentAuto = _autoPrefs.value
                // 0. Media-playback-linked ANC watch
                if (currentAuto.autoMediaNoiseEnabled &&
                    DeviceCapability.NOISE_CONTROL in rfcommClient.state.value.capabilities &&
                    audioManager != null
                ) {
                    val isPlaying = audioManager.isMusicActive
                    if (isPlaying) {
                        musicIdleStreak = 0
                        if (wasMusicActive != true) {
                            wasMusicActive = true
                            if (rfcommClient.state.value.noiseMode != currentAuto.autoMediaPlayMode) {
                                DiagLogger.log("AUTO", "Media playing -> ${currentAuto.autoMediaPlayMode.name}")
                                rfcommClient.setNoiseMode(currentAuto.autoMediaPlayMode)
                            }
                        }
                    } else if (wasMusicActive == true) {
                        musicIdleStreak++
                        if (musicIdleStreak >= 3) {
                            wasMusicActive = false
                            if (rfcommClient.state.value.noiseMode != currentAuto.autoMediaPauseMode) {
                                DiagLogger.log("AUTO", "Media paused -> ${currentAuto.autoMediaPauseMode.name}")
                                rfcommClient.setNoiseMode(currentAuto.autoMediaPauseMode)
                            }
                        }
                    } else {
                        wasMusicActive = false
                    }
                }

                if (currentAuto.autoLatencyEnabled || currentAuto.autoNoiseAppEnabled) {
                    val useRoot = rfcommClient.state.value.latencyBoost.rootAvailable == true
                    val fgPkg = AutomationManager.detectForegroundPackage(applicationContext, useRoot)
                    if (fgPkg != null) {
                    // 1. Rhythm game / latency watch
                    if (currentAuto.autoLatencyEnabled && currentAuto.autoLatencyPackages.isNotEmpty()) {
                        val matched = fgPkg in currentAuto.autoLatencyPackages
                        if (matched) {
                            latencyLeaveStreak = 0
                            if (currentAuto.autoLatencyUseAggressiveBoost) {
                                if (!rfcommClient.state.value.latencyBoost.enabled) {
                                    DiagLogger.log("AUTO", "Matched fg=$fgPkg -> aggressive rhythm boost")
                                    wasAutoTriggeredBoost = true
                                    applyUltraLowLatency(enabled = true, autoTriggeredPackage = fgPkg)
                                }
                            } else {
                                if (!rfcommClient.state.value.gameModeEnabled) {
                                    DiagLogger.log("AUTO", "Matched fg=$fgPkg -> hardware game mode")
                                    wasAutoTriggeredHardwareGameOnly = true
                                    rfcommClient.setGameMode(true)
                                }
                            }
                        } else {
                            if (wasAutoTriggeredBoost && rfcommClient.state.value.latencyBoost.enabled) {
                                latencyLeaveStreak++
                                if (latencyLeaveStreak >= 2) {
                                    DiagLogger.log("AUTO", "Left latency app (fg=$fgPkg), disabling boost")
                                    wasAutoTriggeredBoost = false
                                    applyUltraLowLatency(enabled = false, autoTriggeredPackage = null)
                                }
                            } else if (wasAutoTriggeredHardwareGameOnly && rfcommClient.state.value.gameModeEnabled) {
                                latencyLeaveStreak++
                                if (latencyLeaveStreak >= 2) {
                                    DiagLogger.log("AUTO", "Left game app (fg=$fgPkg), disabling game mode")
                                    wasAutoTriggeredHardwareGameOnly = false
                                    rfcommClient.setGameMode(false)
                                }
                            }
                        }
                    }

                    // 2. App-aware noise control watch
                    if (DeviceCapability.NOISE_CONTROL in rfcommClient.state.value.capabilities &&
                        currentAuto.autoNoiseAppEnabled &&
                        currentAuto.autoNoiseAppPackages.isNotEmpty()
                    ) {
                        val matchedNoise = fgPkg in currentAuto.autoNoiseAppPackages
                        if (matchedNoise) {
                            noiseLeaveStreak = 0
                            if (noiseModeBeforeAppTrigger == null) {
                                val prevMode = rfcommClient.state.value.noiseMode
                                noiseModeBeforeAppTrigger = prevMode
                                if (prevMode != currentAuto.autoNoiseAppMode) {
                                    DiagLogger.log(
                                        "AUTO",
                                        "Matched noise app=$fgPkg -> ${currentAuto.autoNoiseAppMode.name} (saved ${prevMode.name})",
                                    )
                                    rfcommClient.setNoiseMode(currentAuto.autoNoiseAppMode)
                                }
                            }
                        } else if (noiseModeBeforeAppTrigger != null) {
                            noiseLeaveStreak++
                            if (noiseLeaveStreak >= 2) {
                                val restore = noiseModeBeforeAppTrigger
                                noiseModeBeforeAppTrigger = null
                                if (restore != null && rfcommClient.state.value.noiseMode != restore) {
                                    DiagLogger.log("AUTO", "Left noise app (fg=$fgPkg) -> restore ${restore.name}")
                                    rfcommClient.setNoiseMode(restore)
                                }
                            }
                        }
                    }
                }
                }
                delay(1500L)
            }
        }
    }

    private fun applyUltraLowLatency(enabled: Boolean, autoTriggeredPackage: String?) {
        serviceScope.launch(Dispatchers.IO) {
            val current = rfcommClient.state.value
            val boostState = if (enabled) {
                latencyController.enableBoost(
                    currentGameMode = current.gameModeEnabled,
                    options = _aggressiveOptions.value,
                    autoTriggeredPackage = autoTriggeredPackage,
                    applyHardwareGameMode = { gm -> rfcommClient.setGameMode(gm) },
                )
            } else {
                latencyController.disableBoost(
                    wasRootApplied = current.latencyBoost.rootApplied,
                    applyHardwareGameMode = { gm -> rfcommClient.setGameMode(gm) },
                )
            }
            rfcommClient.updateState { it.copy(latencyBoost = boostState) }
        }
    }

    private fun registerAclReceiver() {
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(
            this,
            aclReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun ensureForegroundIfNeeded() {
        if (!_notifPrefs.value.enabled) return
        if (!hasNotificationPermission()) return
        if (!isForegroundStarted) {
            val notification = buildNotification(headsetState.value, _notifPrefs.value)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
        }
    }

    private fun syncNotification(state: HeadsetState, prefs: NotificationPreferences) {
        val manager = getSystemService(NotificationManager::class.java)
        if (!prefs.enabled || !hasNotificationPermission()) {
            if (isForegroundStarted) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                isForegroundStarted = false
            } else {
                manager.cancel(NOTIFICATION_ID)
            }
            return
        }

        val notification = buildNotification(state, prefs)
        if (!isForegroundStarted) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                isForegroundStarted = true
            } catch (_: Exception) {
                manager.notify(NOTIFICATION_ID, notification)
            }
        } else {
            manager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun buildNotification(
        state: HeadsetState,
        prefs: NotificationPreferences,
    ): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val activeProfile = DeviceProfileRegistry.byId(state.activeProfileId)
        val hasNoiseControl = DeviceCapability.NOISE_CONTROL in state.capabilities
        val title = when (state.connectionStatus) {
            ConnectionStatus.CONNECTED -> {
                val modeSuffix = when {
                    state.latencyBoost.enabled -> " · 极速"
                    state.gameModeEnabled -> " · 游戏"
                    else -> ""
                }
                if (hasNoiseControl) {
                    "${state.deviceName} · ${state.noiseMode.label}$modeSuffix"
                } else {
                    val primaryStatus = if (state.gameModeEnabled) "游戏模式开" else "已连接"
                    val boost = if (state.latencyBoost.enabled) " · 极速" else ""
                    "${state.deviceName} · $primaryStatus$boost"
                }
            }
            ConnectionStatus.CONNECTING -> "${state.deviceName} · 正在连接"
            ConnectionStatus.DISCONNECTED -> "${state.deviceName} · 未连接"
        }

        val subtitle = if (state.connectionStatus == ConnectionStatus.CONNECTED) {
            buildList {
                if (activeProfile.isSingleBattery) {
                    val bat = state.singleBattery?.let { "电量 $it%" } ?: "电量 --"
                    add(bat)
                } else {
                    val left = state.leftBattery?.let { "左 $it%" } ?: "左 --"
                    val right = state.rightBattery?.let { "右 $it%" } ?: "右 --"
                    add("$left · $right")
                }
                if (prefs.showEqInSubtitle) {
                    add(state.eqPreset.label)
                }
                if (prefs.showCountdownInSubtitle && state.shutdownRemainingSeconds != null) {
                    add("${formatCountdownSeconds(state.shutdownRemainingSeconds)} 关机")
                }
            }.joinToString(" · ")
        } else {
            state.statusMessage ?: "点击重连或进入控制台"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_earbuds)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (state.connectionStatus == ConnectionStatus.CONNECTED) {
            if (hasNoiseControl) {
                val quickModes = prefs.quickModes
                    .filter { it in activeProfile.supportedNoiseModes }
                    .ifEmpty { activeProfile.supportedNoiseModes }
                    .take(3)
                quickModes.forEachIndexed { idx, mode ->
                    val active = state.noiseMode == mode
                    val label = if (active) "${mode.shortLabel} (关)" else mode.shortLabel
                    val actionIntent = Intent(this, NotificationActionReceiver::class.java).apply {
                        action = ACTION_SET_NOISE_MODE
                        putExtra(EXTRA_NOISE_CODE, mode.code)
                    }
                    val pi = PendingIntent.getBroadcast(
                        this,
                        100 + idx,
                        actionIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    builder.addAction(0, label, pi)
                }
            } else {
                val gameLabel = if (state.gameModeEnabled) "游戏 (关)" else "游戏 (开)"
                val gameIntent = Intent(this, NotificationActionReceiver::class.java).apply {
                    action = ACTION_TOGGLE_GAME_MODE
                }
                builder.addAction(
                    0,
                    gameLabel,
                    PendingIntent.getBroadcast(
                        this,
                        150,
                        gameIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )

                val eqIntent = Intent(this, NotificationActionReceiver::class.java).apply {
                    action = ACTION_CYCLE_EQ
                }
                builder.addAction(
                    0,
                    "切换音效",
                    PendingIntent.getBroadcast(
                        this,
                        151,
                        eqIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }
        } else {
            val reconnectIntent = Intent(this, NotificationActionReceiver::class.java).apply {
                action = ACTION_RECONNECT
            }
            val pi = PendingIntent.getBroadcast(
                this,
                200,
                reconnectIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "立即重连", pi)
        }

        return builder.build()
    }

    private fun requestTileUpdate() {
        try {
            TileService.requestListeningState(
                this,
                ComponentName(this, NoiseModeTileService::class.java),
            )
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val PREFS_NAME = "quietflow_prefs"
        private const val KEY_NOTIF_ENABLED = "notif_enabled"
        private const val KEY_NOTIF_MODES = "notif_quick_modes"
        private const val KEY_NOTIF_SHOW_EQ = "notif_show_eq"
        private const val KEY_NOTIF_SHOW_COUNTDOWN = "notif_show_countdown"
        private const val KEY_EQ_PASSTHROUGH = "eq_passthrough"
        private const val KEY_CONTROL_LOCK = "control_lock_enabled"

        private const val CHANNEL_ID = "headset_status"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_SET_NOISE_MODE = "io.github.quietflow.action.SET_NOISE_MODE"
        const val ACTION_CYCLE_NOISE_MODE = "io.github.quietflow.action.CYCLE_NOISE_MODE"
        const val ACTION_TOGGLE_GAME_MODE = "io.github.quietflow.action.TOGGLE_GAME_MODE"
        const val ACTION_CYCLE_EQ = "io.github.quietflow.action.CYCLE_EQ"
        const val ACTION_RECONNECT = "io.github.quietflow.action.RECONNECT"
        const val EXTRA_NOISE_CODE = "extra_noise_code"

        fun start(context: Context) {
            val intent = Intent(context, HeadsetService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
