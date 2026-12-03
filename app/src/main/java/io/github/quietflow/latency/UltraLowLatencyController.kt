package io.github.quietflow.latency

import android.content.SharedPreferences
import io.github.quietflow.protocol.AggressiveLatencyOptions
import io.github.quietflow.protocol.LatencyBoostState
import io.github.quietflow.util.DiagLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Aggressive rhythm-game (e.g. Project Sekai) ultra-low latency controller.
 *
 * - Non-root: toggles headset hardware Game Mode (`0x09 01`).
 * - Root (`su`): selectively applies AOSP fixed performance mode, disables deep audio buffer,
 *   raises priority of `audioserver` / `com.android.bluetooth` / audio HAL processes, and optionally
 *   pauses background BLE scanning — restoring every modified setting cleanly on disable.
 */
class UltraLowLatencyController {
    private var cachedRootAvailable: Boolean? = null
    private var savedLowPowerValue: String? = null
    private var savedBleScanValue: String? = null
    private var savedWifiScanValue: String? = null
    private var savedZenModeValue: String? = null
    private var savedGameModeBeforeBoost: Boolean = false
    private var lastAppliedOptions: AggressiveLatencyOptions = AggressiveLatencyOptions()

    suspend fun probeRootAvailability(): Boolean = withContext(Dispatchers.IO) {
        cachedRootAvailable?.let { return@withContext it }
        val result = runSu("id")
        val ok = result.exitCode == 0 && result.stdout.contains("uid=0")
        cachedRootAvailable = ok
        DiagLogger.log("ROOT", "probeRoot exit=${result.exitCode} ok=$ok")
        ok
    }

    suspend fun reprobeRootAvailability(): Boolean {
        cachedRootAvailable = null
        return probeRootAvailability()
    }

    suspend fun enableBoost(
        currentGameMode: Boolean,
        options: AggressiveLatencyOptions = AggressiveLatencyOptions(),
        autoTriggeredPackage: String? = null,
        applyHardwareGameMode: suspend (Boolean) -> Boolean,
    ): LatencyBoostState {
        savedGameModeBeforeBoost = currentGameMode
        lastAppliedOptions = options
        val applied = mutableListOf<String>()

        if (options.hardwareGameMode) {
            applyHardwareGameMode(true)
            applied.add("硬件游戏模式")
        }

        val hasRoot = probeRootAvailability()
        val triggerPrefix = autoTriggeredPackage?.let { "自动触发 · " } ?: ""
        if (!hasRoot) {
            return LatencyBoostState(
                enabled = true,
                rootAvailable = false,
                rootApplied = false,
                autoTriggeredPackage = autoTriggeredPackage,
                appliedTweaks = applied,
                statusNote = "${triggerPrefix}已开启硬件游戏模式（无 Root，未应用系统底层调度）",
            )
        }

        return withContext(Dispatchers.IO) {
            val commands = mutableListOf<String>()
            val rootTweaks = mutableListOf<String>()

            if (options.fixedPerformanceMode) {
                if (savedLowPowerValue == null) {
                    val prev = runSu("settings get global low_power").stdout.trim()
                    savedLowPowerValue = if (prev == "1" || prev == "0") prev else "0"
                }
                commands.add("cmd power set-fixed-performance-mode-enabled true")
                commands.add("settings put global low_power 0")
                rootTweaks.add("固定性能模式")
            }

            if (options.disableDeepAudioBuffer) {
                commands.add("setprop audio.deep_buffer.media false")
                commands.add("setprop persist.bluetooth.a2dp.low_latency true")
                commands.add("setprop vendor.audio.feature.a2dp_offload.low_latency true")
                rootTweaks.add("禁用音频深缓冲")
            }

            if (options.forceMmapExclusiveAudio) {
                commands.add("setprop audio.offload.disable 1")
                commands.add("setprop aaudio.mmap_policy 2")
                commands.add("setprop aaudio.mmap_exclusive_policy 2")
                rootTweaks.add("AAudio 独占低延迟")
            }

            if (options.boostAudioProcessPriority) {
                commands.add(
                    "for p in \$(pidof audioserver com.android.bluetooth 2>/dev/null); do renice -n -20 -p \"\$p\" 2>/dev/null; ionice -c 1 -n 0 -p \"\$p\" 2>/dev/null; done",
                )
                commands.add(
                    "for p in \$(pgrep -f \"hardware.audio\" 2>/dev/null); do renice -n -20 -p \"\$p\" 2>/dev/null; ionice -c 1 -n 0 -p \"\$p\" 2>/dev/null; done",
                )
                rootTweaks.add("音频与蓝牙极限调度")
            }

            if (options.suppressWifiCoex) {
                if (savedWifiScanValue == null) {
                    val prevWifi = runSu("settings get global wifi_scan_always_enabled").stdout.trim()
                    savedWifiScanValue = if (prevWifi == "1" || prevWifi == "0") prevWifi else "0"
                }
                commands.add("settings put global wifi_scan_always_enabled 0")
                commands.add("cmd wifi force-low-latency-mode enabled 2>/dev/null || true")
                rootTweaks.add("Wi-Fi 共存抑制")
            }

            if (options.pauseBleBackgroundScan) {
                if (savedBleScanValue == null) {
                    val prevBle = runSu("settings get global ble_scan_always_enabled").stdout.trim()
                    savedBleScanValue = if (prevBle == "1" || prevBle == "0") prevBle else "0"
                }
                commands.add("settings put global ble_scan_always_enabled 0")
                rootTweaks.add("暂停 BLE 扫描")
            }

            if (options.enableComboDnd) {
                if (savedZenModeValue == null) {
                    val prevZen = runSu("settings get global zen_mode").stdout.trim()
                    savedZenModeValue = if (prevZen.toIntOrNull() != null) prevZen else "0"
                }
                commands.add("cmd notification set_dnd alarms 2>/dev/null || true")
                rootTweaks.add("免打扰防断连")
            }

            if (commands.isEmpty()) {
                return@withContext LatencyBoostState(
                    enabled = true,
                    rootAvailable = true,
                    rootApplied = false,
                    autoTriggeredPackage = autoTriggeredPackage,
                    appliedTweaks = applied,
                    statusNote = "${triggerPrefix}${applied.joinToString(" + ").ifEmpty { "已开启" }}",
                )
            }

            val cmdResult = runSu(commands.joinToString("; "))
            DiagLogger.log(
                "BOOST",
                "enableBoost autoPkg=${autoTriggeredPackage ?: "-"} tweaks=${rootTweaks.joinToString(",")} suExit=${cmdResult.exitCode}",
            )

            if (cmdResult.exitCode == 0) {
                applied.addAll(rootTweaks)
                LatencyBoostState(
                    enabled = true,
                    rootAvailable = true,
                    rootApplied = true,
                    autoTriggeredPackage = autoTriggeredPackage,
                    appliedTweaks = applied,
                    statusNote = "${triggerPrefix}已启用 ${applied.size} 项低延迟调度（${rootTweaks.joinToString(" · ")}）",
                )
            } else {
                LatencyBoostState(
                    enabled = true,
                    rootAvailable = true,
                    rootApplied = false,
                    autoTriggeredPackage = autoTriggeredPackage,
                    appliedTweaks = applied,
                    statusNote = "${triggerPrefix}硬件游戏模式已开启（Root 命令部分受限）",
                )
            }
        }
    }

    suspend fun disableBoost(
        wasRootApplied: Boolean,
        applyHardwareGameMode: suspend (Boolean) -> Boolean,
    ): LatencyBoostState {
        if (lastAppliedOptions.hardwareGameMode) {
            applyHardwareGameMode(savedGameModeBeforeBoost)
        }
        val hasRoot = cachedRootAvailable ?: probeRootAvailability()

        if (wasRootApplied && hasRoot) {
            withContext(Dispatchers.IO) {
                val restoreCommands = mutableListOf<String>()

                if (lastAppliedOptions.fixedPerformanceMode) {
                    val restoreLowPower = savedLowPowerValue ?: "0"
                    restoreCommands.add("cmd power set-fixed-performance-mode-enabled false")
                    restoreCommands.add("settings put global low_power $restoreLowPower")
                    savedLowPowerValue = null
                }

                if (lastAppliedOptions.disableDeepAudioBuffer) {
                    restoreCommands.add("setprop audio.deep_buffer.media true")
                    restoreCommands.add("setprop persist.bluetooth.a2dp.low_latency false")
                    restoreCommands.add("setprop vendor.audio.feature.a2dp_offload.low_latency false")
                }

                if (lastAppliedOptions.forceMmapExclusiveAudio) {
                    restoreCommands.add("setprop audio.offload.disable 0")
                    restoreCommands.add("setprop aaudio.mmap_policy 1")
                    restoreCommands.add("setprop aaudio.mmap_exclusive_policy 1")
                }

                if (lastAppliedOptions.boostAudioProcessPriority) {
                    restoreCommands.add(
                        "for p in \$(pidof audioserver com.android.bluetooth 2>/dev/null); do renice -n 0 -p \"\$p\" 2>/dev/null; ionice -c 2 -n 4 -p \"\$p\" 2>/dev/null; done",
                    )
                    restoreCommands.add(
                        "for p in \$(pgrep -f \"hardware.audio\" 2>/dev/null); do renice -n 0 -p \"\$p\" 2>/dev/null; ionice -c 2 -n 4 -p \"\$p\" 2>/dev/null; done",
                    )
                }

                if (lastAppliedOptions.suppressWifiCoex) {
                    savedWifiScanValue?.let { prev ->
                        restoreCommands.add("settings put global wifi_scan_always_enabled $prev")
                        savedWifiScanValue = null
                    }
                    restoreCommands.add("cmd wifi force-low-latency-mode disabled 2>/dev/null || true")
                }

                if (lastAppliedOptions.pauseBleBackgroundScan && savedBleScanValue != null) {
                    restoreCommands.add("settings put global ble_scan_always_enabled $savedBleScanValue")
                    savedBleScanValue = null
                }

                if (lastAppliedOptions.enableComboDnd && savedZenModeValue != null) {
                    if (savedZenModeValue == "0") {
                        restoreCommands.add("cmd notification set_dnd off 2>/dev/null || true")
                    } else {
                        restoreCommands.add("settings put global zen_mode $savedZenModeValue")
                    }
                    savedZenModeValue = null
                }

                if (restoreCommands.isNotEmpty()) {
                    val cmdResult = runSu(restoreCommands.joinToString("; "))
                    DiagLogger.log("BOOST", "disableBoost suExit=${cmdResult.exitCode}")
                }
            }
        }

        return LatencyBoostState(
            enabled = false,
            rootAvailable = hasRoot,
            rootApplied = false,
            autoTriggeredPackage = null,
            appliedTweaks = emptyList(),
            statusNote = if (hasRoot) "未开启（Root 调度已就绪）" else "未开启",
        )
    }

    private data class SuResult(val exitCode: Int, val stdout: String)

    private fun runSu(command: String): SuResult {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val code = process.waitFor()
            SuResult(code, output)
        } catch (_: Exception) {
            SuResult(-1, "")
        }
    }

    companion object {
        private const val KEY_HW_GAME = "boost_hw_game"
        private const val KEY_FIXED_PERF = "boost_fixed_perf"
        private const val KEY_DEEP_BUF = "boost_disable_deep_buffer"
        private const val KEY_MMAP_EXCL = "boost_mmap_exclusive"
        private const val KEY_RENICE_AUDIO = "boost_renice_audio"
        private const val KEY_WIFI_COEX = "boost_wifi_coex"
        private const val KEY_PAUSE_BLE = "boost_pause_ble"
        private const val KEY_COMBO_DND = "boost_combo_dnd"

        fun loadOptions(prefs: SharedPreferences): AggressiveLatencyOptions = AggressiveLatencyOptions(
            hardwareGameMode = prefs.getBoolean(KEY_HW_GAME, true),
            fixedPerformanceMode = prefs.getBoolean(KEY_FIXED_PERF, true),
            disableDeepAudioBuffer = prefs.getBoolean(KEY_DEEP_BUF, true),
            forceMmapExclusiveAudio = prefs.getBoolean(KEY_MMAP_EXCL, true),
            boostAudioProcessPriority = prefs.getBoolean(KEY_RENICE_AUDIO, true),
            suppressWifiCoex = prefs.getBoolean(KEY_WIFI_COEX, true),
            pauseBleBackgroundScan = prefs.getBoolean(KEY_PAUSE_BLE, false),
            enableComboDnd = prefs.getBoolean(KEY_COMBO_DND, false),
        )

        fun saveOptions(prefs: SharedPreferences, options: AggressiveLatencyOptions) {
            prefs.edit()
                .putBoolean(KEY_HW_GAME, options.hardwareGameMode)
                .putBoolean(KEY_FIXED_PERF, options.fixedPerformanceMode)
                .putBoolean(KEY_DEEP_BUF, options.disableDeepAudioBuffer)
                .putBoolean(KEY_MMAP_EXCL, options.forceMmapExclusiveAudio)
                .putBoolean(KEY_RENICE_AUDIO, options.boostAudioProcessPriority)
                .putBoolean(KEY_WIFI_COEX, options.suppressWifiCoex)
                .putBoolean(KEY_PAUSE_BLE, options.pauseBleBackgroundScan)
                .putBoolean(KEY_COMBO_DND, options.enableComboDnd)
                .apply()
        }
    }
}
