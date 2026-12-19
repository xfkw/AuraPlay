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
    val isRollingLatestTag: Boolean
)

sealed interface AppUpdateCheckState {
    data object Idle : AppUpdateCheckState
    data object Checking : AppUpdateCheckState
    data class Available(val release: GitHubReleaseInfo) : AppUpdateCheckState
    data class UpToDate(val release: GitHubReleaseInfo?) : AppUpdateCheckState
    data class Error(val message: String) : AppUpdateCheckState
}

/**
 * Policy-compliant online update checker backed by GitHub Releases API.
 * Compares semantic version tags (e.g. v5.0) and optional Build codes accurately,
 * and opens the release/APK URL in the system browser via standard Intent.
 */
class AppUpdateChecker {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkLatestRelease(
        repoUrlOrSlug: String,
        currentVersionName: String,
        currentVersionCode: Int = 0
    ): Result<GitHubReleaseInfo?> = withContext(Dispatchers.IO) {
        val repoRef = parseGitHubRepo(repoUrlOrSlug)
            ?: return@withContext Result.failure(
                IllegalArgumentException("仓库地址格式不正确，请填写如 https://github.com/用户名/仓库名 或 用户名/仓库名")
            )

        runCatching {
            val request = Request.Builder()
                .url(repoRef.apiReleasesUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AuraPlay-Android/$currentVersionName")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                when (response.code) {
                    404 -> throw IllegalStateException("未找到该 GitHub 仓库或仓库为私有，请确认地址是否正确且为公开仓库")
                    403 -> throw IllegalStateException("GitHub API 访问频率暂时受限，请稍后再试或直接打开 Releases 页面查看")
                }
                if (!response.isSuccessful) {
                    throw IllegalStateException("检查更新失败（HTTP ${response.code}），请稍后重试")
                }

                val body = response.body?.string().orEmpty()
                val releases = JSONArray(body)
                if (releases.length() == 0) {
                    return@use null
                }

                val candidates = buildList {
                    for (i in 0 until releases.length()) {
                        val obj = releases.optJSONObject(i) ?: continue
                        if (!obj.optBoolean("draft", false)) {
                            add(parseReleaseObject(obj, repoRef, currentVersionName, currentVersionCode))
                        }
                    }
                }
                if (candidates.isEmpty()) return@use null

                // Prefer versioned releases (e.g., v5.0, v6.0) over legacy rolling tags (latest-apk).
                val versioned = candidates.filterNot { it.isRollingLatestTag }
                if (versioned.isNotEmpty()) {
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

        val isNewer = if (isRollingLatest) {
            true
        } else {
            val semverDiff = compareSemanticVersions(tagName, currentVersionName)
            when {
                semverDiff > 0 -> true
                semverDiff < 0 -> false
                remoteVersionCode != null && currentVersionCode > 0 -> remoteVersionCode > currentVersionCode
                else -> false
            }
        }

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
            isRollingLatestTag = isRollingLatest
        )
    }

    companion object {
        private val GITHUB_URL_REGEX = Regex(
            pattern = "(?:https?://)?(?:www\\.)?github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\\.git)?(?:/.*)?$",
            option = RegexOption.IGNORE_CASE
        )
        private val SLUG_REGEX = Regex("^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)$")
        private val BUILD_CODE_REGEX = Regex("""(?i)\bbuild\s*[:#-]?\s*(\d+)\b""")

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
