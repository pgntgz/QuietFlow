package io.github.quietflow

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.quietflow.automation.AutomationPreferences
import io.github.quietflow.bluetooth.OfficialAppController
import io.github.quietflow.media.MediaControlBridge
import io.github.quietflow.media.hasNotificationListenerAccess
import io.github.quietflow.media.openNotificationListenerSettings
import io.github.quietflow.media.resolveOutputLabel
import io.github.quietflow.protocol.AggressiveLatencyOptions
import io.github.quietflow.protocol.ConnectionStatus
import io.github.quietflow.protocol.HeadsetState
import io.github.quietflow.service.HeadsetService
import io.github.quietflow.service.NotificationPreferences
import io.github.quietflow.ui.AboutScreen
import io.github.quietflow.ui.AppearanceScreen
import io.github.quietflow.ui.AudioTab
import io.github.quietflow.ui.AutomationScreen
import io.github.quietflow.ui.DeviceAdaptersScreen
import io.github.quietflow.ui.DeviceTab
import io.github.quietflow.ui.LatencyLabScreen
import io.github.quietflow.ui.NotificationSettingsScreen
import io.github.quietflow.ui.SettingsTab
import io.github.quietflow.ui.SubRoute
import io.github.quietflow.ui.components.AospMediaControlCard
import io.github.quietflow.ui.components.GenericCompatibilityDialog
import io.github.quietflow.ui.layout.CardSize
import io.github.quietflow.ui.layout.DashboardLayoutConfig
import io.github.quietflow.ui.theme.AppearancePreferences
import io.github.quietflow.ui.theme.MediaWidgetPosition
import io.github.quietflow.ui.theme.QuietFlowTheme
import io.github.quietflow.ui.theme.TransitionStyle
import io.github.quietflow.ui.theme.isEffectiveDarkTheme
import io.github.quietflow.update.ReleaseUpdateInfo
import io.github.quietflow.update.UpdateCheckStatus
import io.github.quietflow.update.UpdateChecker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private enum class MainTab(val label: String) {
    AUDIO("音频"),
    DEVICE("设备"),
    SETTINGS("设置"),
}

class MainActivity : ComponentActivity() {

    private var serviceState by mutableStateOf<HeadsetService?>(null)
    private var isBound = false
    private var hasBtPermission by mutableStateOf(false)
    private var hasNotifPermission by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        refreshPermissions()
        if (hasBtPermission) {
            HeadsetService.start(this)
            serviceState?.reconnect()
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val service = (binder as? HeadsetService.LocalBinder)?.getService()
            serviceState = service
            if (hasBtPermission) {
                service?.refreshDynamicState()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            serviceState = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshPermissions()

        if (!hasBtPermission || !hasNotifPermission) {
            requestMissingPermissions()
        }
        if (hasBtPermission) {
            HeadsetService.start(this)
        }

        setContent {
            val activeService = serviceState
            val appearance by activeService?.appearancePrefs?.collectAsState()
                ?: remember { mutableStateOf(AppearancePreferences()) }

            val isDark = isEffectiveDarkTheme(appearance)
            val view = LocalView.current
            SideEffect {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDark
                    controller.isAppearanceLightNavigationBars = !isDark
                }
            }

            QuietFlowTheme(appearance = appearance) {
                var activeSubRoute by remember { mutableStateOf<SubRoute?>(null) }
                var editMode by remember { mutableStateOf(false) }
                val pagerState = rememberPagerState(initialPage = 0, pageCount = { MainTab.entries.size })
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current

                // Progressive-enhancement AOSP media session bridge (active only when visible & enabled)
                val mediaBridge = remember(this@MainActivity, scope) {
                    MediaControlBridge(this@MainActivity, scope)
                }
                var hasMediaListenerAccess by remember {
                    mutableStateOf(hasNotificationListenerAccess(this@MainActivity))
                }
                val mediaWidgetEnabled = appearance.dashboardLayout.deriveMediaWidgetPosition(
                    appearance.lastEnabledMediaWidgetPosition,
                ) != MediaWidgetPosition.OFF || appearance.mediaWidgetPosition != MediaWidgetPosition.OFF

                DisposableEffect(lifecycleOwner, mediaWidgetEnabled, mediaBridge) {
                    val isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                    if (mediaWidgetEnabled && isStarted) {
                        hasMediaListenerAccess = hasNotificationListenerAccess(this@MainActivity)
                        mediaBridge.start()
                    } else if (!mediaWidgetEnabled) {
                        mediaBridge.stop()
                    }
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                                hasMediaListenerAccess = hasNotificationListenerAccess(this@MainActivity)
                                activeService?.reprobeRootIfNeeded()
                                if (mediaWidgetEnabled) {
                                    mediaBridge.refreshAccessAndSessions()
                                }
                            }
                            Lifecycle.Event.ON_STOP -> {
                                mediaBridge.stop()
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }
                DisposableEffect(mediaBridge) {
                    onDispose { mediaBridge.stop() }
                }

                // Auto & manual GitHub Releases update check state
                var updateStatus by remember { mutableStateOf<UpdateCheckStatus>(UpdateCheckStatus.Idle) }
                var pendingUpdateDialog by remember { mutableStateOf<ReleaseUpdateInfo?>(null) }
                var autoCheckedThisLaunch by remember { mutableStateOf(false) }

                val runManualUpdateCheck: () -> Unit = {
                    if (updateStatus !is UpdateCheckStatus.Checking) {
                        updateStatus = UpdateCheckStatus.Checking
                        scope.launch {
                            runCatching { UpdateChecker.checkLatestRelease() }
                                .onSuccess { info ->
                                    if (info.hasUpdate) {
                                        updateStatus = UpdateCheckStatus.UpdateAvailable(info)
                                        pendingUpdateDialog = info
                                    } else {
                                        updateStatus = UpdateCheckStatus.UpToDate(info.tagName)
                                    }
                                }
                                .onFailure { err ->
                                    updateStatus = UpdateCheckStatus.Error(
                                        UpdateChecker.friendlyErrorMessage(err),
                                    )
                                }
                        }
                    }
                }

                LaunchedEffect(activeService, appearance.autoUpdateCheckEnabled) {
                    if (activeService == null || !appearance.autoUpdateCheckEnabled || autoCheckedThisLaunch) {
                        return@LaunchedEffect
                    }
                    autoCheckedThisLaunch = true
                    delay(1200L)
                    runCatching { UpdateChecker.checkLatestRelease() }
                        .onSuccess { info ->
                            if (info.hasUpdate) {
                                updateStatus = UpdateCheckStatus.UpdateAvailable(info)
                                pendingUpdateDialog = info
                            } else {
                                updateStatus = UpdateCheckStatus.UpToDate(info.tagName)
                            }
                        }
                }

                BackHandler(enabled = editMode || activeSubRoute != null || pagerState.currentPage != 0) {
                    if (editMode) {
                        editMode = false
                    } else if (activeSubRoute != null) {
                        activeSubRoute = null
                    } else if (pagerState.currentPage != 0) {
                        scope.launch {
                            if (appearance.transitionStyle == TransitionStyle.NONE) {
                                pagerState.scrollToPage(0)
                            } else {
                                pagerState.animateScrollToPage(
                                    page = 0,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = if (appearance.transitionStyle == TransitionStyle.SLIDE) 380f else 620f,
                                    ),
                                )
                            }
                        }
                    }
                }

                // Read parallaxProgressState ONLY inside graphicsLayer & drawBehind so frames skip recomposition
                val parallaxProgressState = animateFloatAsState(
                    targetValue = if (activeSubRoute != null) 1f else 0f,
                    animationSpec = if (appearance.transitionStyle == TransitionStyle.NONE) {
                        tween(0)
                    } else {
                        tween(260, easing = FastOutSlowInEasing)
                    },
                    label = "rootParallax",
                )

                val flingStiffness = if (appearance.transitionStyle == TransitionStyle.SLIDE) 380f else 620f

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (appearance.transitionStyle == TransitionStyle.SLIDE) {
                                    translationX = -size.width * 0.22f * parallaxProgressState.value
                                }
                            },
                        bottomBar = {
                            MainBottomBar(
                                pagerState = pagerState,
                                transitionStyle = appearance.transitionStyle,
                            )
                        },
                    ) { innerPadding ->
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = innerPadding.calculateBottomPadding()),
                            key = { it },
                            beyondViewportPageCount = 2,
                            userScrollEnabled = appearance.swipeNavigationEnabled && !editMode,
                            flingBehavior = PagerDefaults.flingBehavior(
                                state = pagerState,
                                pagerSnapDistance = PagerSnapDistance.atMost(1),
                                snapAnimationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = flingStiffness,
                                ),
                            ),
                        ) { page ->
                            when (MainTab.entries[page]) {
                                MainTab.AUDIO -> {
                                    val headsetState by activeService?.headsetState?.collectAsState()
                                        ?: remember { mutableStateOf(HeadsetState()) }
                                    val mediaCardComposable: @Composable (CardSize) -> Unit = { cardSize ->
                                        val mediaSnapshot by mediaBridge.snapshot.collectAsState()
                                        val (outputLabel, isHeadsetOut) = resolveOutputLabel(
                                            this@MainActivity,
                                            headsetState,
                                        )
                                        AospMediaControlCard(
                                            snapshot = mediaSnapshot,
                                            outputLabel = outputLabel,
                                            isHeadsetOutput = isHeadsetOut,
                                            cardSize = cardSize,
                                            onPlayPause = mediaBridge::playPause,
                                            onSkipNext = mediaBridge::skipToNext,
                                            onSkipPrevious = mediaBridge::skipToPrevious,
                                            onSeekTo = mediaBridge::seekTo,
                                            onGrantNotificationAccess = {
                                                openNotificationListenerSettings(this@MainActivity)
                                            },
                                        )
                                    }
                                    AudioTab(
                                        state = headsetState,
                                        showAcousticField = appearance.showAcousticField,
                                        controlOptionStyle = appearance.controlOptionStyle,
                                        ackEvents = activeService?.ackEvents,
                                        hasBluetoothPermission = hasBtPermission,
                                        hasNotificationPermission = hasNotifPermission,
                                        modules = appearance.dashboardLayout.audioModules,
                                        editMode = editMode,
                                        onToggleEditMode = { editMode = !editMode },
                                        onResetLayout = {
                                            activeService?.updateAppearancePrefs { cur ->
                                                val def = DashboardLayoutConfig.default()
                                                cur.copy(
                                                    dashboardLayout = def,
                                                    mediaWidgetPosition = MediaWidgetPosition.DEVICE_TOP,
                                                    lastEnabledMediaWidgetPosition = MediaWidgetPosition.DEVICE_TOP,
                                                )
                                            }
                                        },
                                        onMoveModule = { id, delta ->
                                            activeService?.updateAppearancePrefs { cur ->
                                                val nextLayout = cur.dashboardLayout.moveModule(0, id, delta)
                                                cur.copy(
                                                    dashboardLayout = nextLayout,
                                                    mediaWidgetPosition = nextLayout.deriveMediaWidgetPosition(
                                                        cur.lastEnabledMediaWidgetPosition,
                                                    ),
                                                )
                                            }
                                        },
                                        onCycleModuleSize = { id ->
                                            activeService?.updateAppearancePrefs { cur ->
                                                cur.copy(dashboardLayout = cur.dashboardLayout.cycleSize(0, id))
                                            }
                                        },
                                        onToggleModuleVisible = { id ->
                                            activeService?.updateAppearancePrefs { cur ->
                                                val nextLayout = cur.dashboardLayout.toggleVisible(0, id)
                                                cur.copy(
                                                    dashboardLayout = nextLayout,
                                                    mediaWidgetPosition = nextLayout.deriveMediaWidgetPosition(
                                                        cur.lastEnabledMediaWidgetPosition,
                                                    ),
                                                )
                                            }
                                        },
                                        onTransferMediaToDevice = {
                                            activeService?.updateAppearancePrefs { cur ->
                                                val nextLayout = cur.dashboardLayout.syncWithMediaWidgetPosition(
                                                    MediaWidgetPosition.DEVICE_TOP,
                                                )
                                                cur.copy(
                                                    dashboardLayout = nextLayout,
                                                    mediaWidgetPosition = MediaWidgetPosition.DEVICE_TOP,
                                                    lastEnabledMediaWidgetPosition = MediaWidgetPosition.DEVICE_TOP,
                                                )
                                            }
                                        },
                                        mediaCard = mediaCardComposable,
                                        onRequestPermissions = ::requestMissingPermissions,
                                        onReconnect = {
                                            HeadsetService.start(this@MainActivity)
                                            activeService?.reconnect()
                                        },
                                        onSelectNoiseMode = { activeService?.setNoiseMode(it) },
                                        onChangeAmbientLevel = { activeService?.setAmbientLevel(it) },
                                        onSelectEqPreset = { activeService?.setEqPreset(it) },
                                        onToggleGameMode = { activeService?.setGameMode(it) },
                                        onOpenLatencyLab = { activeSubRoute = SubRoute.LATENCY_LAB },
                                    )
                                }

                                MainTab.DEVICE -> {
                                    val headsetState by activeService?.headsetState?.collectAsState()
                                        ?: remember { mutableStateOf(HeadsetState()) }
                                    val autoPrefs by activeService?.autoPrefs?.collectAsState()
                                        ?: remember { mutableStateOf(AutomationPreferences()) }
                                    val deviceMediaCard: @Composable (CardSize) -> Unit = { cardSize ->
                                        val mediaSnapshot by mediaBridge.snapshot.collectAsState()
                                        val (outputLabel, isHeadsetOut) = resolveOutputLabel(
                                            this@MainActivity,
                                            headsetState,
                                        )
                                        AospMediaControlCard(
                                            snapshot = mediaSnapshot,
                                            outputLabel = outputLabel,
                                            isHeadsetOutput = isHeadsetOut,
                                            cardSize = cardSize,
                                            onPlayPause = mediaBridge::playPause,
                                            onSkipNext = mediaBridge::skipToNext,
                                            onSkipPrevious = mediaBridge::skipToPrevious,
                                            onSeekTo = mediaBridge::seekTo,
                                            onGrantNotificationAccess = {
                                                openNotificationListenerSettings(this@MainActivity)
                                            },
                                        )
                                    }
                                    DeviceTab(
                                        state = headsetState,
                                        autoPrefs = autoPrefs,
                                        controlOptionStyle = appearance.controlOptionStyle,
                                        modules = appearance.dashboardLayout.deviceModules,
                                        editMode = editMode,
                                        onToggleEditMode = { editMode = !editMode },
                                        onResetLayout = {
                                            activeService?.updateAppearancePrefs { cur ->
                                                val def = DashboardLayoutConfig.default()
                                                cur.copy(
                                                    dashboardLayout = def,
                                                    mediaWidgetPosition = MediaWidgetPosition.DEVICE_TOP,
                                                    lastEnabledMediaWidgetPosition = MediaWidgetPosition.DEVICE_TOP,
                                                )
                                            }
                                        },
                                        onMoveModule = { id, delta ->
                                            activeService?.updateAppearancePrefs { cur ->
                                                val nextLayout = cur.dashboardLayout.moveModule(1, id, delta)
                                                cur.copy(
                                                    dashboardLayout = nextLayout,
                                                    mediaWidgetPosition = nextLayout.deriveMediaWidgetPosition(
                                                        cur.lastEnabledMediaWidgetPosition,
                                                    ),
                                                )
                                            }
                                        },
                                        onCycleModuleSize = { id ->
                                            activeService?.updateAppearancePrefs { cur ->
                                                cur.copy(dashboardLayout = cur.dashboardLayout.cycleSize(1, id))
                                            }
                                        },
                                        onToggleModuleVisible = { id ->
                                            activeService?.updateAppearancePrefs { cur ->
                                                val nextLayout = cur.dashboardLayout.toggleVisible(1, id)
                                                cur.copy(
                                                    dashboardLayout = nextLayout,
                                                    mediaWidgetPosition = nextLayout.deriveMediaWidgetPosition(
                                                        cur.lastEnabledMediaWidgetPosition,
                                                    ),
                                                )
                                            }
                                        },
                                        onTransferMediaToAudio = {
                                            activeService?.updateAppearancePrefs { cur ->
                                                val nextLayout = cur.dashboardLayout.syncWithMediaWidgetPosition(
                                                    MediaWidgetPosition.AUDIO_TOP,
                                                )
                                                cur.copy(
                                                    dashboardLayout = nextLayout,
                                                    mediaWidgetPosition = MediaWidgetPosition.AUDIO_TOP,
                                                    lastEnabledMediaWidgetPosition = MediaWidgetPosition.AUDIO_TOP,
                                                )
                                            }
                                        },
                                        mediaCard = deviceMediaCard,
                                        onTakeOverFromOfficial = {
                                            activeService?.takeOverFromOfficialApp(
                                                onFeedback = { msg ->
                                                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                                                },
                                                onNeedManualStop = { pkg ->
                                                    OfficialAppController.openAppDetailsSettings(this@MainActivity, pkg)
                                                },
                                            )
                                        },
                                        onYieldAndShutdown = { launchPkg ->
                                            activeService?.yieldAndShutdown(launchPkg) {
                                                finishAndRemoveTask()
                                            }
                                        },
                                        onEnterPairingMode = {
                                            activeService?.enterPairingMode { ok ->
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    if (ok) "已发送蓝牙配对指令" else "发送失败，请确认耳机已连接",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        },
                                        onToggleControlLock = { activeService?.setControlLockEnabled(it) },
                                        onSelectShutdownTimer = { activeService?.setShutdownTimer(it) },
                                        onChangePromptVolume = { activeService?.setPromptVolume(it) },
                                        onOpenAutomation = { activeSubRoute = SubRoute.AUTOMATION },
                                        onOpenAdapters = { activeSubRoute = SubRoute.DEVICE_ADAPTERS },
                                    )
                                }

                                MainTab.SETTINGS -> {
                                    val headsetState by activeService?.headsetState?.collectAsState()
                                        ?: remember { mutableStateOf(HeadsetState()) }
                                    val notifPrefs by activeService?.notifPrefs?.collectAsState()
                                        ?: remember { mutableStateOf(NotificationPreferences()) }
                                    SettingsTab(
                                        state = headsetState,
                                        appearance = appearance,
                                        notifPrefs = notifPrefs,
                                        hasMediaListenerAccess = hasMediaListenerAccess,
                                        updateStatus = updateStatus,
                                        onUpdateAppearance = { transform ->
                                            activeService?.updateAppearancePrefs { cur ->
                                                val updated = transform(cur)
                                                if (updated.mediaWidgetPosition != cur.mediaWidgetPosition &&
                                                    updated.dashboardLayout == cur.dashboardLayout
                                                ) {
                                                    updated.copy(
                                                        dashboardLayout = updated.dashboardLayout.syncWithMediaWidgetPosition(
                                                            updated.mediaWidgetPosition,
                                                        ),
                                                    )
                                                } else {
                                                    updated
                                                }
                                            }
                                        },
                                        onToggleNotificationEnabled = { activeService?.setNotificationEnabled(it) },
                                        onToggleControlLock = { activeService?.setControlLockEnabled(it) },
                                        onOpenMediaListenerSettings = {
                                            openNotificationListenerSettings(this@MainActivity)
                                        },
                                        onCheckUpdate = runManualUpdateCheck,
                                        onOpenAppearance = { activeSubRoute = SubRoute.APPEARANCE },
                                        onOpenNotification = { activeSubRoute = SubRoute.NOTIFICATION },
                                        onOpenAutomation = { activeSubRoute = SubRoute.AUTOMATION },
                                        onOpenAdapters = { activeSubRoute = SubRoute.DEVICE_ADAPTERS },
                                        onOpenAbout = { activeSubRoute = SubRoute.ABOUT },
                                    )
                                }
                            }
                        }
                    }

                    // GPU-drawn scrim overlay (zero recomposition per animation frame)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val alpha = parallaxProgressState.value
                                if (alpha > 0.001f) {
                                    drawRect(Color.Black.copy(alpha = 0.24f * alpha))
                                }
                            },
                    )

                    AnimatedContent(
                        targetState = activeSubRoute,
                        transitionSpec = {
                            when (appearance.transitionStyle) {
                                TransitionStyle.NONE -> EnterTransition.None togetherWith ExitTransition.None
                                TransitionStyle.FADE -> {
                                    if (targetState != null) {
                                        fadeIn(tween(180)) togetherWith ExitTransition.None
                                    } else {
                                        EnterTransition.None togetherWith fadeOut(tween(160))
                                    }
                                }
                                TransitionStyle.SLIDE -> {
                                    if (targetState != null) {
                                        slideInHorizontally(
                                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                                        ) { it } togetherWith ExitTransition.None
                                    } else {
                                        EnterTransition.None togetherWith slideOutHorizontally(
                                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                                        ) { it }
                                    }
                                }
                            }
                        },
                        label = "subRouteTransition",
                    ) { sub ->
                        val headsetState by activeService?.headsetState?.collectAsState()
                            ?: remember { mutableStateOf(HeadsetState()) }
                        when (sub) {
                            null -> Unit
                            SubRoute.LATENCY_LAB -> {
                                val aggressiveOptions by activeService?.aggressiveOptions?.collectAsState()
                                    ?: remember { mutableStateOf(AggressiveLatencyOptions()) }
                                LatencyLabScreen(
                                    state = headsetState,
                                    options = aggressiveOptions,
                                    onBack = { activeSubRoute = null },
                                    onToggleBoost = { activeService?.setUltraLowLatencyEnabled(it) },
                                    onUpdateOptions = { activeService?.updateAggressiveOptions(it) },
                                    onReprobeRoot = { activeService?.reprobeRoot() },
                                )
                            }

                            SubRoute.AUTOMATION -> {
                                val autoPrefs by activeService?.autoPrefs?.collectAsState()
                                    ?: remember { mutableStateOf(AutomationPreferences()) }
                                AutomationScreen(
                                    autoPrefs = autoPrefs,
                                    rootAvailable = headsetState.latencyBoost.rootAvailable,
                                    onBack = { activeSubRoute = null },
                                    onUpdateAutoPrefs = { activeService?.updateAutomationPrefs(it) },
                                    onReprobeRoot = { activeService?.reprobeRoot() },
                                )
                            }

                            SubRoute.NOTIFICATION -> {
                                val notifPrefs by activeService?.notifPrefs?.collectAsState()
                                    ?: remember { mutableStateOf(NotificationPreferences()) }
                                NotificationSettingsScreen(
                                    state = headsetState,
                                    notifPrefs = notifPrefs,
                                    onBack = { activeSubRoute = null },
                                    onToggleNotificationEnabled = { activeService?.setNotificationEnabled(it) },
                                    onChangeNotificationQuickModes = { activeService?.setNotificationQuickModes(it) },
                                    onChangeSubtitleOptions = { showEq, showCd ->
                                        activeService?.setNotificationSubtitleOptions(showEq, showCd)
                                    },
                                )
                            }

                            SubRoute.APPEARANCE -> AppearanceScreen(
                                appearance = appearance,
                                onBack = { activeSubRoute = null },
                                onUpdateAppearance = { activeService?.updateAppearancePrefs(it) },
                            )

                            SubRoute.DEVICE_ADAPTERS -> DeviceAdaptersScreen(
                                state = headsetState,
                                genericXorKey = activeService?.getGenericXorKey() ?: 0xA5,
                                onBack = { activeSubRoute = null },
                                onReprobeRoot = { activeService?.reprobeRoot() },
                                onReconnectWithXor = { xor -> activeService?.reconnectWithGenericXor(xor) },
                                onShareProbeReport = {
                                    activeService?.let { svc ->
                                        startActivity(
                                            Intent.createChooser(svc.buildShareReportIntent(), "导出适配报告"),
                                        )
                                    }
                                },
                            )

                            SubRoute.ABOUT -> AboutScreen(
                                state = headsetState,
                                transitionStyle = appearance.transitionStyle,
                                updateStatus = updateStatus,
                                onCheckUpdate = runManualUpdateCheck,
                                onBack = { activeSubRoute = null },
                                onShareProbeReport = {
                                    activeService?.let { svc ->
                                        startActivity(
                                            Intent.createChooser(svc.buildShareReportIntent(), "导出适配报告"),
                                        )
                                    }
                                },
                                onOpenAdapters = { activeSubRoute = SubRoute.DEVICE_ADAPTERS },
                            )
                        }
                    }

                    GenericFallbackMonitor(
                        service = activeService,
                        onOpenAdapters = { activeSubRoute = SubRoute.DEVICE_ADAPTERS },
                        onShareProbeReport = {
                            activeService?.let { svc ->
                                startActivity(
                                    Intent.createChooser(svc.buildShareReportIntent(), "导出适配报告"),
                                )
                            }
                        },
                    )

                    pendingUpdateDialog?.let { info ->
                        UpdateAvailableDialog(
                            info = info,
                            onDismiss = { pendingUpdateDialog = null },
                            onOpenUrl = { url ->
                                runCatching {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        refreshPermissions()
        val intent = Intent(this, HeadsetService::class.java)
        isBound = bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    override fun onStop() {
        if (isBound) {
            try {
                unbindService(serviceConnection)
            } catch (_: IllegalArgumentException) {
            }
            isBound = false
        }
        super.onStop()
    }

    private fun refreshPermissions() {
        hasBtPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        hasNotifPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestMissingPermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBtPermission) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms.toTypedArray())
        }
    }
}

@Composable
private fun GenericFallbackMonitor(
    service: HeadsetService?,
    onOpenAdapters: () -> Unit,
    onShareProbeReport: () -> Unit,
) {
    val headsetState by service?.headsetState?.collectAsState()
        ?: remember { mutableStateOf(HeadsetState()) }
    var dismissedGenericKey by remember { mutableStateOf<String?>(null) }
    val genericDeviceKey = "${headsetState.deviceName}_${headsetState.btAddress}"
    val showGenericDialog = headsetState.connectionStatus == ConnectionStatus.CONNECTED &&
        headsetState.isGenericFallback &&
        dismissedGenericKey != genericDeviceKey

    if (showGenericDialog) {
        GenericCompatibilityDialog(
            deviceName = headsetState.deviceName,
            isFallback = true,
            onDismiss = { dismissedGenericKey = genericDeviceKey },
            onExportReport = onShareProbeReport,
            onOpenAdapters = onOpenAdapters,
        )
    }
}

@Composable
private fun MainBottomBar(
    pagerState: PagerState,
    transitionStyle: TransitionStyle,
) {
    val coroutineScope = rememberCoroutineScope()
    val view = LocalView.current
    val activeTab by remember(pagerState) {
        derivedStateOf { pagerState.targetPage }
    }
    val hapticState = remember { intArrayOf(0, 0) } // [lastHapticPage, isProgrammaticJump (0/1)]

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.targetPage }
            .distinctUntilChanged()
            .collect { target ->
                if (hapticState[1] == 0 && target != hapticState[0]) {
                    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        HapticFeedbackConstants.SEGMENT_TICK
                    } else {
                        HapticFeedbackConstants.CLOCK_TICK
                    }
                    view.performHapticFeedback(code)
                }
                hapticState[0] = target
            }
    }

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        MainTab.entries.forEachIndexed { index, tab ->
            val selected = activeTab == index
            val icon = when (tab) {
                MainTab.AUDIO -> if (selected) Icons.Rounded.GraphicEq else Icons.Outlined.GraphicEq
                MainTab.DEVICE -> if (selected) Icons.Rounded.Devices else Icons.Outlined.Devices
                MainTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
            }
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (activeTab != index) {
                        hapticState[0] = index
                        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            HapticFeedbackConstants.SEGMENT_TICK
                        } else {
                            HapticFeedbackConstants.CLOCK_TICK
                        }
                        view.performHapticFeedback(code)
                        coroutineScope.launch {
                            hapticState[1] = 1
                            try {
                                if (transitionStyle == TransitionStyle.NONE) {
                                    pagerState.scrollToPage(index)
                                } else {
                                    val stiffness = if (transitionStyle == TransitionStyle.SLIDE) 380f else 620f
                                    pagerState.animateScrollToPage(
                                        page = index,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = stiffness,
                                        ),
                                    )
                                }
                            } finally {
                                hapticState[1] = 0
                            }
                        }
                    }
                },
                icon = { Icon(imageVector = icon, contentDescription = tab.label) },
                label = { Text(tab.label) },
            )
        }
    }
}

@Composable
private fun UpdateAvailableDialog(
    info: ReleaseUpdateInfo,
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("发现新版本 ${info.tagName}") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "当前版本 v${AppMeta.VERSION_NAME} → 最新版本 ${info.tagName}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (info.releaseNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = info.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("稍后再说")
            }
        },
        confirmButton = {
            val apkUrl = info.apkDownloadUrl
            if (apkUrl != null) {
                TextButton(
                    onClick = {
                        onOpenUrl(apkUrl)
                        onDismiss()
                    },
                ) {
                    Text("下载 APK")
                }
            }
            TextButton(
                onClick = {
                    onOpenUrl(info.htmlUrl)
                    onDismiss()
                },
            ) {
                Text("查看发布页")
            }
        },
    )
}
