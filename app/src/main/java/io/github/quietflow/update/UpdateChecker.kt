package io.github.quietflow.update

import androidx.compose.runtime.Immutable
import io.github.quietflow.AppMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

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

    private const val RELEASES_ATOM_URL = "https://github.com/pgntgz/QuietFlow/releases.atom"
    private const val RELEASES_LATEST_URL = "https://github.com/pgntgz/QuietFlow/releases/latest"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/pgntgz/QuietFlow/releases/latest"
    private const val RELEASE_TAG_BASE = "https://github.com/pgntgz/QuietFlow/releases/tag/"
    private const val RELEASE_DL_BASE = "https://github.com/pgntgz/QuietFlow/releases/download/"

    suspend fun checkLatestRelease(): ReleaseUpdateInfo = withContext(Dispatchers.IO) {
        val errors = mutableListOf<Throwable>()

        // Tier 1: GitHub Releases Atom feed (no anonymous API rate limit)
        runCatching { fetchFromAtomFeed() }
            .onSuccess { return@withContext it }
            .onFailure { errors.add(it) }

        // Tier 2: GitHub web /releases/latest 302 redirect (no API rate limit)
        runCatching { fetchFromRedirect() }
            .onSuccess { return@withContext it }
            .onFailure { errors.add(it) }

        // Tier 3: GitHub REST API fallback
        runCatching { fetchFromJsonApi() }
            .onSuccess { return@withContext it }
            .onFailure { errors.add(it) }

        throw errors.firstOrNull() ?: IllegalStateException("检查更新失败")
    }

    private fun fetchFromAtomFeed(): ReleaseUpdateInfo {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(RELEASES_ATOM_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/atom+xml, application/xml, text/xml")
                setRequestProperty("User-Agent", "QuietFlow/${AppMeta.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw HttpStatusException(code, "Releases Feed HTTP $code")
            }
            val xml = conn.inputStream.bufferedReader().use { it.readText() }
            return parseAtomFeed(xml, AppMeta.VERSION_NAME)
                ?: throw IllegalStateException("未在发布订阅中找到有效版本")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun fetchFromRedirect(): ReleaseUpdateInfo {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(RELEASES_LATEST_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "QuietFlow/${AppMeta.VERSION_NAME}")
            }
            val code = conn.responseCode
            val location = conn.getHeaderField("Location").orEmpty().trim()
            if (code !in 300..399 || location.isEmpty()) {
                throw HttpStatusException(code, "Releases 重定向 HTTP $code")
            }
            val tagName = extractTagFromRedirectUrl(location)
                ?: throw IllegalStateException("无法解析版本标签")
            val (_, remoteVerName) = parseTag(tagName)
            return ReleaseUpdateInfo(
                tagName = tagName,
                remoteVersionName = remoteVerName,
                hasUpdate = isRemoteNewer(tagName, AppMeta.VERSION_NAME),
                releaseNotes = "",
                htmlUrl = "$RELEASE_TAG_BASE$tagName",
                apkDownloadUrl = "${RELEASE_DL_BASE}$tagName/QuietFlow-$tagName.apk",
            )
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun fetchFromJsonApi(): ReleaseUpdateInfo {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "QuietFlow/${AppMeta.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw HttpStatusException(code, "GitHub API HTTP $code")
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
            return ReleaseUpdateInfo(
                tagName = tagName,
                remoteVersionName = remoteVerName,
                hasUpdate = isRemoteNewer(tagName, AppMeta.VERSION_NAME),
                releaseNotes = notes,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
            )
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    internal fun parseAtomFeed(
        xml: String,
        localVersionName: String = AppMeta.VERSION_NAME,
    ): ReleaseUpdateInfo? {
        val entryMatch = Regex("<entry>([\\s\\S]*?)</entry>").find(xml) ?: return null
        val entry = entryMatch.groupValues[1]

        val linkHref = Regex("<link[^>]*href=\"([^\"]*/releases/tag/[^\"]+)\"")
            .find(entry)?.groupValues?.getOrNull(1)
        val tagName = linkHref?.let { extractTagFromRedirectUrl(it) }
            ?: Regex("<id>([^<]+)</id>").find(entry)?.groupValues?.getOrNull(1)
                ?.substringAfterLast('/')?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null

        val rawContent = Regex("<content[^>]*>([\\s\\S]*?)</content>")
            .find(entry)?.groupValues?.getOrNull(1).orEmpty()
        val notes = cleanAtomContent(rawContent)

        val (_, remoteVerName) = parseTag(tagName)
        return ReleaseUpdateInfo(
            tagName = tagName,
            remoteVersionName = remoteVerName,
            hasUpdate = isRemoteNewer(tagName, localVersionName),
            releaseNotes = notes,
            htmlUrl = "$RELEASE_TAG_BASE$tagName",
            apkDownloadUrl = "${RELEASE_DL_BASE}$tagName/QuietFlow-$tagName.apk",
        )
    }

    internal fun extractTagFromRedirectUrl(location: String): String? {
        val marker = "/releases/tag/"
        val idx = location.indexOf(marker)
        if (idx < 0) return null
        return location.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private fun cleanAtomContent(raw: String): String {
        if (raw.isBlank()) return ""
        val unescaped = raw
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        return unescaped
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|li|h[1-6]|ul|div)>"), "\n")
            .replace(Regex("(?i)<li[^>]*>"), "• ")
            .replace(Regex("<[^>]+>"), "")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    fun friendlyErrorMessage(err: Throwable): String {
        return when (err) {
            is UnknownHostException -> "无法解析 GitHub 域名，请检查网络或代理"
            is SocketTimeoutException -> "连接 GitHub 超时"
            is SSLException -> "安全连接失败"
            is HttpStatusException -> when (err.code) {
                403, 429 -> "GitHub 请求频率受限"
                else -> "服务器返回 HTTP ${err.code}"
            }
            else -> err.message?.takeIf { it.isNotBlank() }?.take(48) ?: "网络不可用"
        }
    }

    private class HttpStatusException(val code: Int, message: String) : IllegalStateException(message)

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
