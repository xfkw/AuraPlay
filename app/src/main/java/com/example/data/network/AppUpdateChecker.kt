package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GitHubRepoRef(
    val owner: String,
    val repo: String
) {
    val htmlUrl: String get() = "https://github.com/$owner/$repo"
    val releasesPageUrl: String get() = "https://github.com/$owner/$repo/releases"
    val latestReleaseUrl: String get() = "https://github.com/$owner/$repo/releases/latest"
    val issuesPageUrl: String get() = "https://github.com/$owner/$repo/issues"
    val apiReleasesUrl: String get() = "https://api.github.com/repos/$owner/$repo/releases?per_page=10"
}

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val publishedAt: String,
    val changelog: String,
    val releaseHtmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val remoteVersionCode: Int?,
    val isNewerVersion: Boolean,
    val isRollingLatestTag: Boolean,
    val resolvedViaFallback: Boolean = false
)

sealed interface AppUpdateCheckState {
    data object Idle : AppUpdateCheckState
    data object Checking : AppUpdateCheckState
    data class Available(val release: GitHubReleaseInfo) : AppUpdateCheckState
    data class UpToDate(val release: GitHubReleaseInfo?) : AppUpdateCheckState
    data class Error(val message: String) : AppUpdateCheckState
}

/**
 * Policy-compliant, resilient online update checker backed by GitHub Releases.
 *
 * Resolution chain:
 * 1. GitHub Releases REST API (supports optional read-only Token for private repos).
 * 2. Zero-rate-limit Web Redirect fallback (github.com/{owner}/{repo}/releases/latest + expanded_assets).
 * 3. Mirror proxy fallback (for regions where direct GitHub access times out).
 *
 * Downloads open in the user's browser via standard Intent (no REQUEST_INSTALL_PACKAGES).
 */
class AppUpdateChecker {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(22, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun checkLatestRelease(
        repoUrlOrSlug: String,
        currentVersionName: String,
        currentVersionCode: Int = 0,
        githubToken: String? = null,
        allowMirrorFallback: Boolean = true
    ): Result<GitHubReleaseInfo?> = withContext(Dispatchers.IO) {
        val repoRef = parseGitHubRepo(repoUrlOrSlug)
            ?: return@withContext Result.failure(
                IllegalArgumentException("仓库地址格式不正确，请填写如 https://github.com/用户名/仓库名 或 用户名/仓库名")
            )

        val cleanToken = githubToken?.trim()?.takeIf { it.isNotBlank() }

        // Tier 1: GitHub Releases REST API
        val apiOutcome = runCatching {
            fetchViaRestApi(repoRef, currentVersionName, currentVersionCode, cleanToken)
        }
        if (apiOutcome.isSuccess) {
            return@withContext apiOutcome
        }

        val apiException = apiOutcome.exceptionOrNull()
        val isExplicitPrivateOrNotFound = apiException is RepoNotFoundOrPrivateException

        // Tier 2: Direct GitHub Web Redirect fallback (bypasses api.github.com 403 rate limits)
        if (!isExplicitPrivateOrNotFound) {
            val webOutcome = runCatching {
                fetchViaWebLatest(
                    repoRef = repoRef,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    mirrorPrefix = null
                )
            }
            if (webOutcome.isSuccess && webOutcome.getOrNull() != null) {
                return@withContext webOutcome
            }

            // Tier 3: China-friendly mirror proxy fallback when direct GitHub is unreachable
            if (allowMirrorFallback) {
                for (mirror in WEB_FALLBACK_MIRRORS) {
                    val mirrorOutcome = runCatching {
                        fetchViaWebLatest(
                            repoRef = repoRef,
                            currentVersionName = currentVersionName,
                            currentVersionCode = currentVersionCode,
                            mirrorPrefix = mirror
                        )
                    }
                    if (mirrorOutcome.isSuccess && mirrorOutcome.getOrNull() != null) {
                        return@withContext mirrorOutcome
                    }
                }
            }
        }

        val friendlyMessage = when {
            isExplicitPrivateOrNotFound ->
                "无法读取该仓库 Release（HTTP 404）：请确认仓库地址正确且为「公开仓库」；若是私有仓库，请在下方填入 GitHub 只读 Token。"
            apiException?.message?.contains("403") == true ->
                "GitHub API 访问受限且备用通道超时，请稍后重试，或点击下方「Releases 安装包」在浏览器直接查看。"
            else ->
                "连接 GitHub 检查更新超时或失败（${apiException?.javaClass?.simpleName ?: "网络错误"}）。请检查网络或开启「国内加速线路」后重试。"
        }
        Result.failure(IllegalStateException(friendlyMessage, apiException))
    }

    private fun fetchViaRestApi(
        repoRef: GitHubRepoRef,
        currentVersionName: String,
        currentVersionCode: Int,
        token: String?
    ): GitHubReleaseInfo? {
        val builder = Request.Builder()
            .url(repoRef.apiReleasesUrl)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "AuraPlay-Android/$currentVersionName")
            .get()

        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }

        client.newCall(builder.build()).execute().use { response ->
            when (response.code) {
                404 -> throw RepoNotFoundOrPrivateException("HTTP 404")
                401 -> throw IllegalStateException("GitHub Token 无效或已过期（HTTP 401），请重新检查或清空 Token")
                403 -> throw IllegalStateException("GitHub API 限流（HTTP 403）")
            }
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }

            val body = response.body?.string().orEmpty()
            val releases = JSONArray(body)
            if (releases.length() == 0) return null

            val candidates = buildList {
                for (i in 0 until releases.length()) {
                    val obj = releases.optJSONObject(i) ?: continue
                    if (!obj.optBoolean("draft", false)) {
                        add(parseReleaseObject(obj, repoRef, currentVersionName, currentVersionCode))
                    }
                }
            }
            if (candidates.isEmpty()) return null

            val versioned = candidates.filterNot { it.isRollingLatestTag }
            return if (versioned.isNotEmpty()) {
                versioned.maxWithOrNull(
                    compareBy<GitHubReleaseInfo> { it.apkDownloadUrl != null }
                        .thenComparator { a, b ->
                            val semverCmp = compareSemanticVersions(a.tagName, b.tagName)
                            if (semverCmp != 0) semverCmp
                            else (a.remoteVersionCode ?: 0).compareTo(b.remoteVersionCode ?: 0)
                        }
                )
            } else {
                candidates.first()
            }
        }
    }

    /**
     * Fetches https://github.com/{owner}/{repo}/releases/latest (directly or via mirror)
     * to resolve the latest tag without touching api.github.com rate limits.
     */
    private fun fetchViaWebLatest(
        repoRef: GitHubRepoRef,
        currentVersionName: String,
        currentVersionCode: Int,
        mirrorPrefix: String?
    ): GitHubReleaseInfo? {
        val latestUrl = wrapWithMirror(repoRef.latestReleaseUrl, mirrorPrefix)
        val request = Request.Builder()
            .url(latestUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AuraPlay/$currentVersionName")
            .header("Accept", "text/html,application/xhtml+xml")
            .get()
            .build()

        var resolvedTag: String? = null
        var titleText = ""
        var htmlBody = ""

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val finalUrl = response.request.url.toString()
            resolvedTag = TAG_FROM_URL_REGEX.find(finalUrl)?.groupValues?.getOrNull(1)
            htmlBody = response.body?.string().orEmpty()
            if (resolvedTag.isNullOrBlank()) {
                resolvedTag = TAG_FROM_HTML_REGEX.find(htmlBody)?.groupValues?.getOrNull(1)
            }
            titleText = HTML_TITLE_REGEX.find(htmlBody)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }

        val tagName = resolvedTag?.trim()?.takeIf { it.isNotBlank() } ?: return null

        // Try fetching expanded_assets fragment to discover the exact .apk file name
        var apkDownloadUrl: String? = null
        var apkFileName: String? = null

        val expandedUrl = wrapWithMirror(
            "https://github.com/${repoRef.owner}/${repoRef.repo}/releases/expanded_assets/$tagName",
            mirrorPrefix
        )
        runCatching {
            val assetsReq = Request.Builder()
                .url(expandedUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AuraPlay/$currentVersionName")
                .get()
                .build()
            client.newCall(assetsReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val assetsHtml = resp.body?.string().orEmpty()
                    val apkMatches = APK_HREF_REGEX.findAll(assetsHtml).toList()
                    val preferred = apkMatches.firstOrNull { !it.value.contains("debug", ignoreCase = true) }
                        ?: apkMatches.firstOrNull()
                    if (preferred != null) {
                        val relPath = preferred.groupValues[1]
                        apkDownloadUrl = if (relPath.startsWith("http")) relPath else "https://github.com$relPath"
                        apkFileName = relPath.substringAfterLast('/')
                    }
                }
            }
        }

        // Fallback: guess conventional AuraPlay-vX.Y.apk download link if expanded_assets didn't return HTML
        if (apkDownloadUrl == null) {
            val normalizedVersion = tagName.removePrefix("v").removePrefix("V")
            val guessedFile = if (tagName.equals("latest-apk", ignoreCase = true)) {
                "AuraPlay-debug.apk"
            } else {
                "AuraPlay-v$normalizedVersion.apk"
            }
            apkFileName = guessedFile
            apkDownloadUrl = "https://github.com/${repoRef.owner}/${repoRef.repo}/releases/download/$tagName/$guessedFile"
        }

        val isRollingLatest = tagName.equals("latest-apk", ignoreCase = true) ||
            tagName.equals("latest", ignoreCase = true)
        val remoteVersionCode = extractBuildCode(titleText) ?: extractBuildCode(htmlBody)
        val isNewer = computeIsNewer(
            tagName = tagName,
            currentVersionName = currentVersionName,
            remoteVersionCode = remoteVersionCode,
            currentVersionCode = currentVersionCode,
            isRollingLatest = isRollingLatest
        )

        return GitHubReleaseInfo(
            tagName = tagName,
            releaseName = titleText.substringBefore("·").trim().ifBlank { "AuraPlay $tagName" },
            publishedAt = "",
            changelog = "已通过 GitHub Releases 备用通道检测到版本 $tagName，点击下方按钮即可跳转浏览器下载安装包。",
            releaseHtmlUrl = "https://github.com/${repoRef.owner}/${repoRef.repo}/releases/tag/$tagName",
            apkDownloadUrl = apkDownloadUrl,
            apkFileName = apkFileName,
            apkSizeBytes = 0L,
            remoteVersionCode = remoteVersionCode,
            isNewerVersion = isNewer,
            isRollingLatestTag = isRollingLatest,
            resolvedViaFallback = true
        )
    }

    private fun parseReleaseObject(
        releaseObj: JSONObject,
        repoRef: GitHubRepoRef,
        currentVersionName: String,
        currentVersionCode: Int
    ): GitHubReleaseInfo {
        val tagName = releaseObj.optString("tag_name").trim()
        val name = releaseObj.optString("name").trim().ifBlank { tagName }
        val publishedAt = releaseObj.optString("published_at").trim()
            .replace("T", " ")
            .replace("Z", " UTC")
        val changelog = releaseObj.optString("body").trim()
            .ifBlank { "本次发布包含最新编译安装包与功能优化。" }
        val htmlUrl = releaseObj.optString("html_url").trim().ifBlank { repoRef.releasesPageUrl }

        var apkUrl: String? = null
        var apkName: String? = null
        var apkSize = 0L
        val assets = releaseObj.optJSONArray("assets")
        if (assets != null) {
            var fallbackApk: Triple<String?, String?, Long>? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name")
                if (assetName.endsWith(".apk", ignoreCase = true)) {
                    val url = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                    val size = asset.optLong("size", 0L)
                    if (!assetName.contains("debug", ignoreCase = true)) {
                        apkUrl = url
                        apkName = assetName
                        apkSize = size
                        break
                    } else if (fallbackApk == null) {
                        fallbackApk = Triple(url, assetName, size)
                    }
                }
            }
            if (apkUrl == null && fallbackApk != null) {
                apkUrl = fallbackApk.first
                apkName = fallbackApk.second
                apkSize = fallbackApk.third
            }
        }

        val isRollingLatest = tagName.equals("latest-apk", ignoreCase = true) ||
            tagName.equals("latest", ignoreCase = true)
        val remoteVersionCode = extractBuildCode(name) ?: extractBuildCode(changelog)
        val isNewer = computeIsNewer(
            tagName = tagName,
            currentVersionName = currentVersionName,
            remoteVersionCode = remoteVersionCode,
            currentVersionCode = currentVersionCode,
            isRollingLatest = isRollingLatest
        )

        return GitHubReleaseInfo(
            tagName = tagName,
            releaseName = name,
            publishedAt = publishedAt,
            changelog = changelog,
            releaseHtmlUrl = htmlUrl,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            remoteVersionCode = remoteVersionCode,
            isNewerVersion = isNewer,
            isRollingLatestTag = isRollingLatest,
            resolvedViaFallback = false
        )
    }

    private fun computeIsNewer(
        tagName: String,
        currentVersionName: String,
        remoteVersionCode: Int?,
        currentVersionCode: Int,
        isRollingLatest: Boolean
    ): Boolean {
        if (isRollingLatest) return true
        val semverDiff = compareSemanticVersions(tagName, currentVersionName)
        return when {
            semverDiff > 0 -> true
            semverDiff < 0 -> false
            remoteVersionCode != null && currentVersionCode > 0 -> remoteVersionCode > currentVersionCode
            else -> false
        }
    }

    private fun wrapWithMirror(url: String, mirrorPrefix: String?): String {
        if (mirrorPrefix.isNullOrBlank()) return url
        return "$mirrorPrefix$url"
    }

    private class RepoNotFoundOrPrivateException(message: String) : IllegalStateException(message)

    companion object {
        const val DEFAULT_DOWNLOAD_MIRROR = "https://gh-proxy.com/"
        private val WEB_FALLBACK_MIRRORS = listOf(
            "https://gh-proxy.com/",
            "https://ghfast.top/"
        )

        private val GITHUB_URL_REGEX = Regex(
            pattern = "(?:https?://)?(?:www\\.)?github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\\.git)?(?:/.*)?$",
            option = RegexOption.IGNORE_CASE
        )
        private val SLUG_REGEX = Regex("^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)$")
        private val BUILD_CODE_REGEX = Regex("""(?i)\bbuild\s*[:#-]?\s*(\d+)\b""")
        private val TAG_FROM_URL_REGEX = Regex("""/releases/tag/([^/?#]+)""")
        private val TAG_FROM_HTML_REGEX = Regex("""/releases/tag/([A-Za-z0-9._-]+)""")
        private val HTML_TITLE_REGEX = Regex("""<title>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val APK_HREF_REGEX = Regex("""href="([^"]+/releases/download/[^"]+\.apk)"""", RegexOption.IGNORE_CASE)

        fun buildMirrorDownloadUrl(directGithubUrl: String): String {
            return if (directGithubUrl.startsWith("https://github.com/", ignoreCase = true)) {
                "$DEFAULT_DOWNLOAD_MIRROR$directGithubUrl"
            } else {
                directGithubUrl
            }
        }

        fun parseGitHubRepo(input: String): GitHubRepoRef? {
            val trimmed = input.trim().removeSuffix("/")
            if (trimmed.isBlank()) return null

            GITHUB_URL_REGEX.find(trimmed)?.let { m ->
                val owner = m.groupValues[1]
                val repo = m.groupValues[2]
                if (owner.isNotBlank() && repo.isNotBlank()) {
                    return GitHubRepoRef(owner, repo)
                }
            }

            SLUG_REGEX.find(trimmed)?.let { m ->
                val owner = m.groupValues[1]
                val repo = m.groupValues[2]
                if (owner.isNotBlank() && repo.isNotBlank()) {
                    return GitHubRepoRef(owner, repo)
                }
            }
            return null
        }

        fun normalizeRepoUrl(input: String): String {
            return parseGitHubRepo(input)?.htmlUrl ?: input.trim()
        }

        fun extractBuildCode(text: String): Int? {
            return BUILD_CODE_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        /**
         * Returns > 0 if [remote] is newer than [current], 0 if equal, < 0 if older.
         */
        fun compareSemanticVersions(remote: String, current: String): Int {
            val rParts = extractVersionNumbers(remote)
            val cParts = extractVersionNumbers(current)
            if (rParts.isEmpty() || cParts.isEmpty()) {
                return if (remote.equals(current, ignoreCase = true)) 0 else 1
            }
            val maxLen = maxOf(rParts.size, cParts.size)
            for (i in 0 until maxLen) {
                val rv = rParts.getOrElse(i) { 0 }
                val cv = cParts.getOrElse(i) { 0 }
                if (rv != cv) return rv.compareTo(cv)
            }
            return 0
        }

        private fun extractVersionNumbers(version: String): List<Int> {
            return Regex("\\d+").findAll(version).mapNotNull { it.value.toIntOrNull() }.toList()
        }
    }
}
