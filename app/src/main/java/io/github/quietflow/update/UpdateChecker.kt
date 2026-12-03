package io.github.quietflow.update

import androidx.compose.runtime.Immutable
import io.github.quietflow.AppMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

@Immutable
data class ReleaseUpdateInfo(
    val tagName: String,
    val remoteVersionName: String,
    val hasUpdate: Boolean,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
)

@Immutable
sealed interface UpdateCheckStatus {
    data object Idle : UpdateCheckStatus
    data object Checking : UpdateCheckStatus
    data class UpToDate(val latestTag: String) : UpdateCheckStatus
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckStatus
    data class Error(val message: String) : UpdateCheckStatus
}

object UpdateChecker {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/pgntgz/QuietFlow/releases/latest"

    suspend fun checkLatestRelease(): ReleaseUpdateInfo = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(LATEST_RELEASE_API)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "QuietFlow/${AppMeta.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("GitHub API 返回 HTTP $code")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            val tagName = root.optString("tag_name", "").trim()
            if (tagName.isEmpty()) {
                throw IllegalStateException("响应缺少版本标签")
            }

            val htmlUrl = root.optString("html_url", "").trim().ifEmpty { AppMeta.RELEASES_URL }
            val notes = root.optString("body", "").trim()

            var apkUrl: String? = null
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val dlUrl = asset.optString("browser_download_url", "").trim()
                    if (name.endsWith(".apk", ignoreCase = true) && dlUrl.isNotEmpty()) {
                        apkUrl = dlUrl
                        break
                    }
                }
            }

            val (_, remoteVerName) = parseTag(tagName)
            val newer = isRemoteNewer(tagName, AppMeta.VERSION_NAME)

            ReleaseUpdateInfo(
                tagName = tagName,
                remoteVersionName = remoteVerName,
                hasUpdate = newer,
                releaseNotes = notes,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
            )
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /**
     * Parses tags such as "v0.1.1" -> (null, "0.1.1") or "2-0.1.1" -> (2, "0.1.1").
     */
    internal fun parseTag(tag: String): Pair<Int?, String> {
        val trimmed = tag.trim().removePrefix("v").removePrefix("V")
        val dashIdx = trimmed.indexOf('-')
        if (dashIdx > 0) {
            val left = trimmed.substring(0, dashIdx)
            val right = trimmed.substring(dashIdx + 1).removePrefix("v").removePrefix("V").trim()
            val maybeCode = left.toIntOrNull()
            if (maybeCode != null && right.isNotEmpty()) {
                return maybeCode to right
            }
        }
        return null to trimmed
    }

    internal fun isRemoteNewer(remoteTag: String, localVersionName: String): Boolean {
        val (_, remoteVerRaw) = parseTag(remoteTag)
        val remoteCore = remoteVerRaw.substringBefore('-').substringBefore('+')
        val localCore = localVersionName.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')

        val rParts = parseVersionParts(remoteCore)
        val lParts = parseVersionParts(localCore)
        if (rParts.isEmpty() || lParts.isEmpty()) return false

        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val lv = lParts.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        if (version.isBlank()) return emptyList()
        val segments = version.split('.')
        val parsed = ArrayList<Int>(segments.size)
        for (seg in segments) {
            val digits = seg.takeWhile { it.isDigit() }
            if (digits.isEmpty()) return emptyList()
            parsed.add(digits.toIntOrNull() ?: return emptyList())
        }
        return parsed
    }
}
