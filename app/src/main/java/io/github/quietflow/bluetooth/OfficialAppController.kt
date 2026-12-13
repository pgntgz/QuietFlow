package io.github.quietflow.bluetooth

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Manages Bluetooth RFCOMM channel contention between QuietFlow and official
 * Edifier companion apps (such as Edifier Connect).
 */
object OfficialAppController {

    private val OFFICIAL_PACKAGES = listOf(
        "com.edifier.edifierconnect",
        "com.edifier.connect",
        "com.edifier.connex",
        "com.edifier.edifierconnex",
    )

    fun findInstalledOfficialPackages(context: Context): List<String> {
        val pm = context.packageManager
        return OFFICIAL_PACKAGES.filter { pkg ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            }.getOrDefault(false)
        }
    }

    fun resolveAppName(context: Context, packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrElse { "官方应用" }
    }

    suspend fun forceStopOfficialAppsWithRoot(packages: List<String>): Boolean = withContext(Dispatchers.IO) {
        val safePkgs = packages.filter { it in OFFICIAL_PACKAGES }
        if (safePkgs.isEmpty()) return@withContext false

        var allOk = true
        for (pkg in safePkgs) {
            val ok = runCatching {
                val proc = ProcessBuilder("su", "-c", "am force-stop $pkg")
                    .redirectErrorStream(true)
                    .start()
                proc.inputStream.bufferedReader().use { it.readText() }
                proc.waitFor() == 0
            }.getOrDefault(false)
            if (!ok) allOk = false
        }
        // Allow Android Bluetooth stack brief window to close the official app's RFCOMM socket
        delay(350L)
        allOk
    }

    fun openAppDetailsSettings(context: Context, packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun launchOfficialApp(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
