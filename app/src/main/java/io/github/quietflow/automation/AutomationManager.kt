package io.github.quietflow.automation

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.runtime.Immutable
import io.github.quietflow.protocol.EqPreset
import io.github.quietflow.protocol.NoiseControlMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

@Immutable
data class AutomationPreferences(
    val autoLatencyEnabled: Boolean = false,
    val autoLatencyPackages: Set<String> = emptySet(),
    val autoLatencyUseAggressiveBoost: Boolean = true,
    val autoNoiseOnConnectEnabled: Boolean = false,
    val autoNoiseOnConnectMode: NoiseControlMode = NoiseControlMode.WIND_REDUCTION,
    val autoEqOnConnectEnabled: Boolean = false,
    val autoEqOnConnectPreset: EqPreset = EqPreset.SYSTEM_DEFAULT,
    val autoNoiseAppEnabled: Boolean = false,
    val autoNoiseAppPackages: Set<String> = emptySet(),
    val autoNoiseAppMode: NoiseControlMode = NoiseControlMode.DEEP_ANC,
    val autoMediaNoiseEnabled: Boolean = false,
    val autoMediaPlayMode: NoiseControlMode = NoiseControlMode.DEEP_ANC,
    val autoMediaPauseMode: NoiseControlMode = NoiseControlMode.AMBIENT,
    val lowBatteryThreshold: Int = 0,
    val lowBatteryDisableAnc: Boolean = false,
    val autoResetBoostOnDisconnect: Boolean = true,
)

@Immutable
data class AppEntry(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
)

@Immutable
data class RhythmPresetApp(
    val packageNames: List<String>,
    val label: String,
    val packageLabels: Map<String, String> = emptyMap(),
)

object AutomationManager {
    private const val KEY_AUTO_LATENCY_ENABLED = "auto_latency_enabled"
    private const val KEY_AUTO_LATENCY_PKGS = "auto_latency_packages"
    private const val KEY_AUTO_LATENCY_AGGRESSIVE = "auto_latency_aggressive"
    private const val KEY_AUTO_NOISE_ENABLED = "auto_noise_connect_enabled"
    private const val KEY_AUTO_NOISE_MODE = "auto_noise_connect_mode"
    private const val KEY_AUTO_EQ_ENABLED = "auto_eq_connect_enabled"
    private const val KEY_AUTO_EQ_PRESET = "auto_eq_connect_preset"
    private const val KEY_AUTO_NOISE_APP_ENABLED = "auto_noise_app_enabled"
    private const val KEY_AUTO_NOISE_APP_PKGS = "auto_noise_app_packages"
    private const val KEY_AUTO_NOISE_APP_MODE = "auto_noise_app_mode"
    private const val KEY_AUTO_MEDIA_NOISE_ENABLED = "auto_media_noise_enabled"
    private const val KEY_AUTO_MEDIA_PLAY_MODE = "auto_media_play_mode"
    private const val KEY_AUTO_MEDIA_PAUSE_MODE = "auto_media_pause_mode"
    private const val KEY_LOW_BAT_THRESHOLD = "auto_low_bat_threshold"
    private const val KEY_LOW_BAT_DISABLE_ANC = "auto_low_bat_disable_anc"
    private const val KEY_RESET_BOOST_DISCONNECT = "auto_reset_boost_disconnect"

    val RHYTHM_PRESETS = listOf(
        RhythmPresetApp(
            packageNames = listOf(
                "com.sega.pjsekai",
                "com.hermes.mk",
                "com.hermes.mk.asia",
                "com.sega.ColorfulStage.en",
            ),
            label = "世界计划 (PJSK)",
            packageLabels = mapOf(
                "com.sega.pjsekai" to "世界计划 · 日服",
                "com.hermes.mk" to "世界计划 · 国服",
                "com.hermes.mk.asia" to "世界计划 · 台服",
                "com.sega.ColorfulStage.en" to "PJSK · 国际服",
            ),
        ),
        RhythmPresetApp(
            packageNames = listOf(
                "sh.ppy.osulazer",
                "ru.nsu.ccfit.zuev.osuplus",
                "ru.nsu.ccfit.zuev.osu",
            ),
            label = "osu!",
            packageLabels = mapOf(
                "sh.ppy.osulazer" to "osu!lazer",
                "ru.nsu.ccfit.zuev.osuplus" to "osu!droid",
                "ru.nsu.ccfit.zuev.osu" to "osu!droid (Legacy)",
            ),
        ),
        RhythmPresetApp(listOf("org.flos.phira"), "Phira"),
        RhythmPresetApp(listOf("com.PigeonGames.Phigros"), "Phigros"),
        RhythmPresetApp(listOf("com.FosFenes.Sonolus"), "Sonolus"),
        RhythmPresetApp(listOf("moe.low.arc"), "Arcaea"),
        RhythmPresetApp(listOf("com.prpr.musedash"), "Muse Dash"),
        RhythmPresetApp(listOf("me.mugzone.malody"), "Malody V"),
    )

    private val RESUMED_PKG_REGEX = Regex("""u\d+\s+([a-zA-Z0-9_.]+)/""")

    fun load(prefs: SharedPreferences): AutomationPreferences {
        val noiseCode = prefs.getInt(KEY_AUTO_NOISE_MODE, NoiseControlMode.WIND_REDUCTION.code)
        val eqCode = prefs.getInt(KEY_AUTO_EQ_PRESET, EqPreset.SYSTEM_DEFAULT.code)
        val appNoiseCode = prefs.getInt(KEY_AUTO_NOISE_APP_MODE, NoiseControlMode.DEEP_ANC.code)
        val mediaPlayCode = prefs.getInt(KEY_AUTO_MEDIA_PLAY_MODE, NoiseControlMode.DEEP_ANC.code)
        val mediaPauseCode = prefs.getInt(KEY_AUTO_MEDIA_PAUSE_MODE, NoiseControlMode.AMBIENT.code)
        return AutomationPreferences(
            autoLatencyEnabled = prefs.getBoolean(KEY_AUTO_LATENCY_ENABLED, false),
            autoLatencyPackages = prefs.getStringSet(KEY_AUTO_LATENCY_PKGS, emptySet())?.toSet() ?: emptySet(),
            autoLatencyUseAggressiveBoost = prefs.getBoolean(KEY_AUTO_LATENCY_AGGRESSIVE, true),
            autoNoiseOnConnectEnabled = prefs.getBoolean(KEY_AUTO_NOISE_ENABLED, false),
            autoNoiseOnConnectMode = NoiseControlMode.fromCode(noiseCode) ?: NoiseControlMode.WIND_REDUCTION,
            autoEqOnConnectEnabled = prefs.getBoolean(KEY_AUTO_EQ_ENABLED, false),
            autoEqOnConnectPreset = EqPreset.fromCode(eqCode) ?: EqPreset.SYSTEM_DEFAULT,
            autoNoiseAppEnabled = prefs.getBoolean(KEY_AUTO_NOISE_APP_ENABLED, false),
            autoNoiseAppPackages = prefs.getStringSet(KEY_AUTO_NOISE_APP_PKGS, emptySet())?.toSet() ?: emptySet(),
            autoNoiseAppMode = NoiseControlMode.fromCode(appNoiseCode) ?: NoiseControlMode.DEEP_ANC,
            autoMediaNoiseEnabled = prefs.getBoolean(KEY_AUTO_MEDIA_NOISE_ENABLED, false),
            autoMediaPlayMode = NoiseControlMode.fromCode(mediaPlayCode) ?: NoiseControlMode.DEEP_ANC,
            autoMediaPauseMode = NoiseControlMode.fromCode(mediaPauseCode) ?: NoiseControlMode.AMBIENT,
            lowBatteryThreshold = prefs.getInt(KEY_LOW_BAT_THRESHOLD, 0),
            lowBatteryDisableAnc = prefs.getBoolean(KEY_LOW_BAT_DISABLE_ANC, false),
            autoResetBoostOnDisconnect = prefs.getBoolean(KEY_RESET_BOOST_DISCONNECT, true),
        )
    }

    fun save(prefs: SharedPreferences, data: AutomationPreferences) {
        prefs.edit()
            .putBoolean(KEY_AUTO_LATENCY_ENABLED, data.autoLatencyEnabled)
            .putStringSet(KEY_AUTO_LATENCY_PKGS, data.autoLatencyPackages)
            .putBoolean(KEY_AUTO_LATENCY_AGGRESSIVE, data.autoLatencyUseAggressiveBoost)
            .putBoolean(KEY_AUTO_NOISE_ENABLED, data.autoNoiseOnConnectEnabled)
            .putInt(KEY_AUTO_NOISE_MODE, data.autoNoiseOnConnectMode.code)
            .putBoolean(KEY_AUTO_EQ_ENABLED, data.autoEqOnConnectEnabled)
            .putInt(KEY_AUTO_EQ_PRESET, data.autoEqOnConnectPreset.code)
            .putBoolean(KEY_AUTO_NOISE_APP_ENABLED, data.autoNoiseAppEnabled)
            .putStringSet(KEY_AUTO_NOISE_APP_PKGS, data.autoNoiseAppPackages)
            .putInt(KEY_AUTO_NOISE_APP_MODE, data.autoNoiseAppMode.code)
            .putBoolean(KEY_AUTO_MEDIA_NOISE_ENABLED, data.autoMediaNoiseEnabled)
            .putInt(KEY_AUTO_MEDIA_PLAY_MODE, data.autoMediaPlayMode.code)
            .putInt(KEY_AUTO_MEDIA_PAUSE_MODE, data.autoMediaPauseMode.code)
            .putInt(KEY_LOW_BAT_THRESHOLD, data.lowBatteryThreshold)
            .putBoolean(KEY_LOW_BAT_DISABLE_ANC, data.lowBatteryDisableAnc)
            .putBoolean(KEY_RESET_BOOST_DISCONNECT, data.autoResetBoostOnDisconnect)
            .apply()
    }

    fun hasUsageAccessPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun usageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    suspend fun detectForegroundPackage(
        context: Context,
        useRoot: Boolean,
    ): String? = withContext(Dispatchers.IO) {
        if (useRoot) {
            detectForegroundViaRoot()?.let { return@withContext it }
        }
        if (hasUsageAccessPermission(context)) {
            detectForegroundViaUsageStats(context)
        } else {
            null
        }
    }

    private fun detectForegroundViaRoot(): String? {
        return try {
            val process = ProcessBuilder(
                "su",
                "-c",
                "dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -n 3",
            )
                .redirectErrorStream(true)
                .start()
            val out = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            if (process.waitFor() != 0) return null
            RESUMED_PKG_REGEX.find(out)?.groupValues?.getOrNull(1)
        } catch (_: Exception) {
            null
        }
    }

    private fun detectForegroundViaUsageStats(context: Context): String? {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val end = System.currentTimeMillis()
        val begin = end - 12_000L
        val events = manager.queryEvents(begin, end) ?: return null
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                latestPkg = event.packageName
            }
        }
        return latestPkg
    }

    suspend fun loadLaunchableApps(context: Context): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val seen = HashSet<String>()
        resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName || !seen.add(pkg)) return@mapNotNull null
            val appInfo = info.activityInfo.applicationInfo
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
            AppEntry(packageName = pkg, label = label, isSystem = isSystem)
        }.sortedWith(compareBy<AppEntry> { it.isSystem }.thenBy { it.label.lowercase() })
    }
}
