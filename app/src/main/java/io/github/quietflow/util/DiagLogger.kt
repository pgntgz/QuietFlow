package io.github.quietflow.util

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DiagLogger {
    private const val PREFS_NAME = "quietflow_prefs"
    private const val KEY_ENABLED = "diag_log_enabled"
    private const val LOG_DIR = "logs"
    private const val LOG_FILE = "quietflow-diag.log"
    private const val MAX_BYTES = 512 * 1024L

    private val lock = Any()
    private val dateFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val macRegex = Regex("""\b([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\b""")

    fun maskMacAddresses(text: String): String = macRegex.replace(text, "XX:XX:XX:XX:XX:XX")

    @Volatile
    private var logFile: File? = null

    @Volatile
    private var enabled: Boolean = true

    fun init(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        enabled = prefs.getBoolean(KEY_ENABLED, true)
        val dir = File(appCtx.filesDir, LOG_DIR).apply { mkdirs() }
        logFile = File(dir, LOG_FILE)
        log(
            "SYS",
            "DiagLogger initialized (enabled=$enabled, model=${Build.MANUFACTURER} ${Build.MODEL}, sdk=${Build.VERSION.SDK_INT})",
        )
    }

    fun isEnabled(): Boolean = enabled

    fun setEnabled(context: Context, value: Boolean) {
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, value)
            .apply()
        enabled = value
        if (value) {
            log("SYS", "Diagnostic logging enabled by user")
        }
    }

    fun log(tag: String, message: String) {
        Log.d("QF/$tag", message)
        if (!enabled) return
        val file = logFile ?: return
        synchronized(lock) {
            try {
                if (file.exists() && file.length() > MAX_BYTES) {
                    val tail = file.readText(Charsets.UTF_8).takeLast((MAX_BYTES / 2).toInt())
                    file.writeText("--- truncated ---\n$tail", Charsets.UTF_8)
                }
                val ts = dateFormat.format(Date())
                file.appendText("$ts [$tag] $message\n", Charsets.UTF_8)
            } catch (_: Exception) {
            }
        }
    }

    fun fileSizeBytes(): Long {
        val file = logFile ?: return 0L
        return synchronized(lock) { if (file.exists()) file.length() else 0L }
    }

    fun clear() {
        val file = logFile ?: return
        synchronized(lock) {
            try {
                if (file.exists()) file.writeText("", Charsets.UTF_8)
            } catch (_: Exception) {
            }
        }
        log("SYS", "Log cleared")
    }

    fun buildShareIntent(context: Context): Intent? {
        val file = logFile ?: return null
        if (!file.exists() || file.length() == 0L) return null
        val sanitizedFile = File(file.parentFile, "quietflow-diag-sanitized.log")
        synchronized(lock) {
            try {
                val raw = file.readText(Charsets.UTF_8)
                sanitizedFile.writeText(maskMacAddresses(raw), Charsets.UTF_8)
            } catch (_: Exception) {
                return null
            }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            sanitizedFile,
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "漫流 (QuietFlow) 脱敏诊断日志")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
