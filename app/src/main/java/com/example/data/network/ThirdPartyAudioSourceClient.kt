package com.example.data.network

import com.example.data.local.CustomAudioSourceEntity
import com.example.data.local.InstalledPluginEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.local.ThirdPartySourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.zip.ZipInputStream

data class ThirdPartyTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val streamUrl: String,
    val coverUrl: String? = null,
    val lyricsText: String? = null,
    val durationMs: Long = 0L,
    val quality: String = "320k",
    val mediaType: MediaType = MediaType.AUDIO
)

data class ParsedPluginImport(
    val plugin: InstalledPluginEntity,
    val sources: List<CustomAudioSourceEntity>,
    val notice: String? = null
)

/**
 * Policy-compliant audio source & declarative plugin client.
 *
 * Supports:
 * - Standard JSON audio catalog APIs (`{query}` search placeholder)
 * - LX declarative JSON manifests (`searchUrl`, `playUrl` / `urlTemplate`, `lyricUrl`, `sources[]`)
 * - MusicFree declarative JSON manifests & `plugins.json` subscription lists
 *   (`platform`, `searchUrl`, `mediaSourceUrl` / `playUrl`, `lyricUrl`, `plugins[]`)
 * - MoeKoe `manifest.json` / `.zip` declarative audio_sources
 * - M3U / M3U8 playlists & direct audio/radio streams
 *
 * Security & Compliance: Never downloads or executes remote JavaScript (`.js`) scripts
 * or native binaries.
 */
class ThirdPartyAudioSourceClient(
    private val okHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    companion object {
        private const val USER_AGENT = "AuraPlay/1.0 (Android; OpenAudioClient)"
    }

    suspend fun fetchTracks(
        source: CustomAudioSourceEntity,
        decryptedHeaderValue: String,
        query: String = ""
    ): List<ThirdPartyTrack> = withContext(Dispatchers.IO) {
        val rawEndpoint = source.endpointUrl.trim()
        require(isHttpUrl(rawEndpoint)) {
            "第三方音源地址必须以 http:// 或 https:// 开头"
        }

        if (source.sourceType == ThirdPartySourceType.DIRECT_STREAM) {
            return@withContext listOf(
                ThirdPartyTrack(
                    id = "direct_${source.id}",
                    title = source.name,
                    artist = "在线电台 / 直链",
                    album = source.name,
                    streamUrl = rawEndpoint
                )
            )
        }

        val resolvedUrl = resolveTemplateUrl(
            rawEndpoint,
            mapOf(
                "query" to query.trim(),
                "keyword" to query.trim(),
                "q" to query.trim(),
                "page" to "1",
                "limit" to "30"
            )
        )
        val body = executeGet(resolvedUrl, source.headerName, decryptedHeaderValue)

        val list = when (source.sourceType) {
            ThirdPartySourceType.M3U_PLAYLIST -> parseM3u(body, source.name)
            ThirdPartySourceType.JSON_API,
            ThirdPartySourceType.LX_MANIFEST,
            ThirdPartySourceType.MUSICFREE_PLUGIN,
            ThirdPartySourceType.MOEKOE_PLUGIN -> parseJsonCatalog(
                body = body,
                sourceName = source.name,
                allowEmptyUrl = source.playUrlTemplate.isNotBlank()
            )
            ThirdPartySourceType.DIRECT_STREAM -> emptyList()
        }

        val usesQueryPlaceholder = rawEndpoint.contains("{query}") ||
            rawEndpoint.contains("{keyword}") ||
            rawEndpoint.contains("{q}")
        if (query.isBlank() || usesQueryPlaceholder) {
            list
        } else {
            val q = query.trim().lowercase()
            list.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
    }

    /**
     * Resolves two-step LX / MusicFree declarative playback URL and synced LRC lyrics
     * when a source configures playUrlTemplate / lyricUrlTemplate.
     */
    suspend fun resolveTrackForPlayback(
        source: CustomAudioSourceEntity,
        decryptedHeaderValue: String,
        track: ThirdPartyTrack
    ): ThirdPartyTrack = withContext(Dispatchers.IO) {
        var resolvedStream = track.streamUrl
        var resolvedLyrics = track.lyricsText

        val vars = mapOf(
            "id" to track.id,
            "songmid" to track.id,
            "songId" to track.id,
            "mid" to track.id,
            "quality" to track.quality,
            "title" to track.title,
            "artist" to track.artist
        )

        if (resolvedStream.isBlank() && source.playUrlTemplate.isNotBlank()) {
            val playEndpoint = resolveTemplateUrl(source.playUrlTemplate.trim(), vars)
            if (isHttpUrl(playEndpoint)) {
                val body = executeGet(playEndpoint, source.headerName, decryptedHeaderValue)
                resolvedStream = extractResolvedUrl(body) ?: ""
            }
        }

        // Unwrap .pls / .m3u radio playlist wrapper URLs to the direct playable audio stream
        val lowerStream = resolvedStream.substringBefore('?').lowercase()
        if (lowerStream.endsWith(".pls") || lowerStream.endsWith(".m3u")) {
            runCatching {
                val playlistText = executeGet(resolvedStream, source.headerName, decryptedHeaderValue)
                val unwrapped = unwrapPlaylistStreamUrl(playlistText)
                if (!unwrapped.isNullOrBlank()) {
                    resolvedStream = unwrapped
                }
            }
        }

        if (resolvedLyrics.isNullOrBlank() && source.lyricUrlTemplate.isNotBlank()) {
            val lyricEndpoint = resolveTemplateUrl(source.lyricUrlTemplate.trim(), vars)
            if (isHttpUrl(lyricEndpoint)) {
                runCatching {
                    val body = executeGet(lyricEndpoint, source.headerName, decryptedHeaderValue)
                    resolvedLyrics = extractResolvedLyrics(body)
                }
            }
        }

        track.copy(streamUrl = resolvedStream, lyricsText = resolvedLyrics)
    }

    /**
     * Imports a declarative plugin manifest or MusicFree `plugins.json` subscription from an HTTPS/HTTP URL.
     * Never executes remote JavaScript or native desktop binaries.
     */
    suspend fun importPluginFromUrl(manifestUrl: String): ParsedPluginImport = withContext(Dispatchers.IO) {
        val cleanUrl = manifestUrl.trim()
        require(isHttpUrl(cleanUrl)) { "插件清单地址必须以 http:// 或 https:// 开头" }
        val body = executeGet(cleanUrl, "", "")
        parseDeclarativeManifest(body, cleanUrl, allowFetchSubManifests = true)
    }

    /**
     * Imports a declarative plugin manifest from local `.json` or `.zip` file bytes.
     * Extracts `manifest.json` safely without executing scripts or native binaries.
     */
    suspend fun importPluginFromBytes(fileName: String, bytes: ByteArray): ParsedPluginImport = withContext(Dispatchers.IO) {
        val lower = fileName.lowercase()
        val manifestText = if (lower.endsWith(".zip")) {
            extractManifestJsonFromZip(bytes)
                ?: throw IllegalArgumentException("压缩包中未找到 manifest.json 清单文件")
        } else {
            bytes.toString(Charsets.UTF_8)
        }
        parseDeclarativeManifest(manifestText, fileName, allowFetchSubManifests = false)
    }

    private fun extractManifestJsonFromZip(bytes: ByteArray): String? {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            var checked = 0
            while (entry != null && checked < 120) {
                checked++
                val name = entry.name.replace('\\', '/')
                if (!entry.isDirectory && !name.contains("..") &&
                    (name.equals("manifest.json", ignoreCase = true) || name.endsWith("/manifest.json", ignoreCase = true))
                ) {
                    val content = zis.readBytes()
                    if (content.size <= 512 * 1024) {
                        return content.toString(Charsets.UTF_8)
                    }
                }
                entry = zis.nextEntry
            }
        }
        return null
    }

    private fun parseDeclarativeManifest(
        rawText: String,
        sourceRef: String,
        allowFetchSubManifests: Boolean
    ): ParsedPluginImport {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("清单内容为空")
        }

        // Reject raw executable JS scripts cleanly with clear explanation
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            val metaName = Regex("""@name\s+(.+)""").find(trimmed)?.groupValues?.getOrNull(1)?.trim()
                ?: Regex("""platform\s*:\s*['"]([^'"]+)['"]""").find(trimmed)?.groupValues?.getOrNull(1)?.trim()
            val metaVer = Regex("""@version\s+(.+)""").find(trimmed)?.groupValues?.getOrNull(1)?.trim()
                ?: Regex("""version\s*:\s*['"]([^'"]+)['"]""").find(trimmed)?.groupValues?.getOrNull(1)?.trim()
                ?: "1.0.0"
            if (metaName != null) {
                throw IllegalArgumentException(
                    "检测到脚本型音源「$metaName」(v$metaVer)。出于 Android 安全与应用合规策略，本应用不执行远端 JavaScript 代码；请使用声明式 LX / MusicFree JSON 清单或自建合法曲库 REST API 接入。"
                )
            }
            throw IllegalArgumentException("仅支持标准 JSON 格式的声明式 LX / MusicFree / MoeKoe 清单文件")
        }

        val root = json.parseToJsonElement(trimmed)
        val obj = root as? JsonObject ?: throw IllegalArgumentException("清单顶层必须为 JSON 对象")

        // Check for MusicFree subscription format: { "plugins": [ { "name": "...", "url": "...", "version": "..." } ] }
        val musicFreePluginsArr = obj["plugins"] as? JsonArray
        if (musicFreePluginsArr != null && musicFreePluginsArr.isNotEmpty()) {
            return parseMusicFreeSubscription(obj, musicFreePluginsArr, sourceRef, allowFetchSubManifests)
        }

        val isMoeKoe = obj["plugin_id"] != null || obj["moekoe"] != null
        val isMusicFree = !isMoeKoe && (
            obj["platform"] != null ||
                obj["supportedSearchType"] != null ||
                obj["mediaSourceUrl"] != null ||
                obj["getMediaSourceUrl"] != null ||
                firstString(obj, "protocol", "type")?.equals("musicfree", ignoreCase = true) == true
            )

        val pluginId = firstString(obj, "plugin_id", "id")
            ?: "plugin_${sourceRef.hashCode().toUInt()}"
        val name = firstString(obj, "platform", "name", "title") ?: "未命名插件"
        val version = firstString(obj, "version") ?: "1.0.0"
        val minVersion = firstString(obj, "minversion", "minVersion", "appVersion").orEmpty()
        val description = firstString(obj, "description", "desc").orEmpty()

        val defaultSourceType = when {
            isMoeKoe -> ThirdPartySourceType.MOEKOE_PLUGIN
            isMusicFree -> ThirdPartySourceType.MUSICFREE_PLUGIN
            else -> ThirdPartySourceType.LX_MANIFEST
        }

        val extractedSources = mutableListOf<CustomAudioSourceEntity>()

        // 1) Direct single-source declarative fields (LX / MusicFree declarative JSON)
        val searchUrl = firstString(obj, "searchUrl", "search_url", "endpoint", "endpointUrl", "apiUrl")
        val playUrl = firstString(
            obj,
            "playUrl", "playUrlTemplate", "play_url", "urlTemplate",
            "musicUrl", "mediaSourceUrl", "getMediaSourceUrl", "streamUrlTemplate"
        ).orEmpty()
        val lyricUrl = firstString(
            obj,
            "lyricUrl", "lyricUrlTemplate", "lyric_url", "getLyricUrl"
        ).orEmpty()

        if (!searchUrl.isNullOrBlank() && isHttpUrl(searchUrl)) {
            extractedSources.add(
                CustomAudioSourceEntity(
                    name = name,
                    sourceType = defaultSourceType,
                    endpointUrl = searchUrl,
                    playUrlTemplate = playUrl,
                    lyricUrlTemplate = lyricUrl,
                    sourceVersion = version
                )
            )
        }

        // 2) Multi-source array inside manifest (`audio_sources`, `sources`, `endpoints`)
        val arrayCandidates = listOf("audio_sources", "sources", "endpoints")
        for (key in arrayCandidates) {
            val arr = obj[key] as? JsonArray ?: continue
            arr.forEachIndexed { idx, elem ->
                val srcObj = elem as? JsonObject ?: return@forEachIndexed
                val ep = firstString(srcObj, "searchUrl", "search_url", "endpointUrl", "url", "apiUrl")
                    ?: return@forEachIndexed
                if (!isHttpUrl(ep)) return@forEachIndexed
                val srcName = firstString(srcObj, "platform", "name", "title") ?: "$name #${idx + 1}"
                val srcPlay = firstString(
                    srcObj,
                    "playUrl", "playUrlTemplate", "play_url", "urlTemplate",
                    "musicUrl", "mediaSourceUrl", "getMediaSourceUrl"
                ).orEmpty()
                val srcLyric = firstString(
                    srcObj,
                    "lyricUrl", "lyricUrlTemplate", "lyric_url", "getLyricUrl"
                ).orEmpty()
                val srcTypeStr = firstString(srcObj, "type", "protocol")?.lowercase()
                val type = when (srcTypeStr) {
                    "m3u", "m3u8" -> ThirdPartySourceType.M3U_PLAYLIST
                    "direct", "stream", "radio" -> ThirdPartySourceType.DIRECT_STREAM
                    "lx", "lx_manifest" -> ThirdPartySourceType.LX_MANIFEST
                    "musicfree", "musicfree_plugin" -> ThirdPartySourceType.MUSICFREE_PLUGIN
                    "moekoe", "moekoe_plugin" -> ThirdPartySourceType.MOEKOE_PLUGIN
                    else -> defaultSourceType
                }
                extractedSources.add(
                    CustomAudioSourceEntity(
                        name = srcName,
                        sourceType = type,
                        endpointUrl = ep,
                        playUrlTemplate = srcPlay,
                        lyricUrlTemplate = srcLyric,
                        sourceVersion = firstString(srcObj, "version") ?: version
                    )
                )
            }
        }

        val moekoeVal = (obj["moekoe"] as? JsonPrimitive)?.contentOrNull
        val isNativeHost = moekoeVal.equals("nativeHost", ignoreCase = true)
        val hasDesktopScripts = obj["background"] != null || obj["content_scripts"] != null
        val protocolType = when {
            isMoeKoe -> "MOEKOE_MANIFEST"
            isMusicFree -> "MUSICFREE_MANIFEST"
            else -> "LX_MANIFEST"
        }
        val protocolLabel = when (protocolType) {
            "MOEKOE_MANIFEST" -> "MoeKoe"
            "MUSICFREE_MANIFEST" -> "MusicFree"
            else -> "LX"
        }

        val notice = when {
            isNativeHost -> "已登记插件清单（原生桌面 nativeHost 模块在 Android 端自动禁用以保障安全）"
            hasDesktopScripts && extractedSources.isEmpty() ->
                "已登记 MoeKoe 插件清单（浏览器 DOM 注入脚本仅适用于桌面端；若插件包含声明式 audio_sources 将自动注册为音源）"
            extractedSources.isNotEmpty() ->
                "已导入 $protocolLabel 声明式插件「$name」并注册 ${extractedSources.size} 个音源"
            else -> "已导入 $protocolLabel 插件清单「$name」"
        }

        val pluginEntity = InstalledPluginEntity(
            pluginId = pluginId,
            name = name,
            version = version,
            minVersion = minVersion,
            protocolType = protocolType,
            description = description,
            manifestUrl = sourceRef,
            registeredSourceCount = extractedSources.size,
            isEnabled = (obj["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
        )

        return ParsedPluginImport(
            plugin = pluginEntity,
            sources = extractedSources,
            notice = notice
        )
    }

    /**
     * Parses a MusicFree-compatible `plugins.json` subscription manifest.
     * Declarative JSON plugin entries are imported directly; remote `.js` script entries are
     * safely skipped with a clear summary count.
     */
    private fun parseMusicFreeSubscription(
        rootObj: JsonObject,
        pluginsArr: JsonArray,
        sourceRef: String,
        allowFetchSubManifests: Boolean
    ): ParsedPluginImport {
        val subName = firstString(rootObj, "name", "title") ?: "MusicFree 订阅清单"
        val subVersion = firstString(rootObj, "version") ?: "1.0.0"
        val extractedSources = mutableListOf<CustomAudioSourceEntity>()
        var skippedJsCount = 0

        pluginsArr.take(25).forEachIndexed { idx, elem ->
            val item = elem as? JsonObject ?: return@forEachIndexed
            val itemName = firstString(item, "platform", "name", "title") ?: "MusicFree 音源 #${idx + 1}"
            val itemVer = firstString(item, "version") ?: subVersion

            // Inline declarative MusicFree entry
            val inlineSearch = firstString(item, "searchUrl", "search_url", "endpointUrl", "apiUrl")
            if (!inlineSearch.isNullOrBlank() && isHttpUrl(inlineSearch)) {
                extractedSources.add(
                    CustomAudioSourceEntity(
                        name = itemName,
                        sourceType = ThirdPartySourceType.MUSICFREE_PLUGIN,
                        endpointUrl = inlineSearch,
                        playUrlTemplate = firstString(item, "playUrl", "playUrlTemplate", "mediaSourceUrl", "getMediaSourceUrl").orEmpty(),
                        lyricUrlTemplate = firstString(item, "lyricUrl", "lyricUrlTemplate", "getLyricUrl").orEmpty(),
                        sourceVersion = itemVer
                    )
                )
                return@forEachIndexed
            }

            // Linked sub-manifest URL
            val pluginUrl = firstString(item, "url", "srcUrl") ?: return@forEachIndexed
            if (pluginUrl.substringBefore('?').endsWith(".js", ignoreCase = true)) {
                skippedJsCount++
                return@forEachIndexed
            }
            if (allowFetchSubManifests && isHttpUrl(pluginUrl)) {
                runCatching {
                    val subBody = executeGet(pluginUrl, "", "")
                    val subTrimmed = subBody.trim()
                    if (subTrimmed.startsWith("{")) {
                        val parsedSub = parseDeclarativeManifest(subTrimmed, pluginUrl, allowFetchSubManifests = false)
                        extractedSources.addAll(parsedSub.sources)
                    } else {
                        skippedJsCount++
                    }
                }
            }
        }

        if (extractedSources.isEmpty() && skippedJsCount > 0) {
            throw IllegalArgumentException(
                "该 MusicFree 订阅仅包含 $skippedJsCount 个远端 .js 脚本插件。出于安全与合规限制，本应用不执行外部 JS 脚本；请使用声明式 JSON 音源清单或自建曲库 REST API。"
            )
        }

        val notice = buildString {
            append("已导入 MusicFree 订阅「$subName」，注册 ${extractedSources.size} 个声明式音源")
            if (skippedJsCount > 0) {
                append("（已安全跳过 $skippedJsCount 个不可执行的 .js 脚本项）")
            }
        }

        val pluginEntity = InstalledPluginEntity(
            pluginId = "mf_sub_${sourceRef.hashCode().toUInt()}",
            name = subName,
            version = subVersion,
            protocolType = "MUSICFREE_MANIFEST",
            description = firstString(rootObj, "description", "desc")
                ?: "MusicFree 声明式订阅清单（共 ${extractedSources.size} 个音源）",
            manifestUrl = sourceRef,
            registeredSourceCount = extractedSources.size,
            isEnabled = true
        )

        return ParsedPluginImport(
            plugin = pluginEntity,
            sources = extractedSources,
            notice = notice
        )
    }

    private fun executeGet(url: String, headerName: String, headerValue: String): String {
        val candidateUrls = buildFailoverUrls(url)
        var lastError: Throwable? = null

        for (candidate in candidateUrls) {
            val reqBuilder = Request.Builder()
                .url(candidate)
                .get()
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, audio/x-mpegurl, text/plain, */*")

            if (headerName.isNotBlank() && headerValue.isNotBlank()) {
                reqBuilder.header(headerName.trim(), headerValue)
            }

            try {
                okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (response.isSuccessful) {
                        return response.body?.string().orEmpty()
                    }
                    lastError = IllegalStateException("请求失败 (HTTP ${response.code})")
                }
            } catch (e: Throwable) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("网络连接失败，请稍后重试")
    }

    private fun buildFailoverUrls(url: String): List<String> {
        val rbRegex = Regex("""^(https?://)([a-z0-9-]+\.api\.radio-browser\.info)(/.*)$""", RegexOption.IGNORE_CASE)
        val match = rbRegex.find(url) ?: return listOf(url)
        val scheme = match.groupValues[1]
        val origHost = match.groupValues[2].lowercase()
        val path = match.groupValues[3]
        val mirrors = listOf(
            origHost,
            "all.api.radio-browser.info",
            "fi1.api.radio-browser.info",
            "de2.api.radio-browser.info",
            "at1.api.radio-browser.info",
            "de1.api.radio-browser.info"
        ).distinct()
        return mirrors.map { "$scheme$it$path" }
    }

    private fun unwrapPlaylistStreamUrl(text: String): String? {
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.startsWith("File", ignoreCase = true) && line.contains('=')) {
                val candidate = line.substringAfter('=').trim()
                if (isHttpUrl(candidate)) return candidate
            }
            if (!line.startsWith("#") && isHttpUrl(line)) {
                return line
            }
        }
        return null
    }

    private fun resolveTemplateUrl(template: String, params: Map<String, String>): String {
        var result = template
        for ((k, v) in params) {
            if (result.contains("{$k}")) {
                val encoded = URLEncoder.encode(v, "UTF-8")
                result = result.replace("{$k}", encoded)
            }
        }
        return result
    }

    private fun extractResolvedUrl(body: String): String? {
        val trimmed = body.trim()
        if (isHttpUrl(trimmed)) return trimmed
        return runCatching {
            val root = json.parseToJsonElement(trimmed)
            if (root is JsonObject) {
                firstString(root, "url", "url_resolved", "playUrl", "streamUrl", "src", "rawUrl", "data")
                    ?.takeIf { isHttpUrl(it) }
                    ?: (root["data"] as? JsonObject)?.let { dataObj ->
                        firstString(dataObj, "url", "url_resolved", "playUrl", "streamUrl", "src", "rawUrl")
                            ?.takeIf { isHttpUrl(it) }
                            ?: extractFromQualities(dataObj["qualities"] as? JsonObject)
                    }
                    ?: extractFromQualities(root["qualities"] as? JsonObject)
            } else null
        }.getOrNull()
    }

    private fun extractFromQualities(qualities: JsonObject?): String? {
        if (qualities == null) return null
        val priority = listOf("super", "high", "standard", "low", "flac", "320k", "128k")
        for (q in priority) {
            val qObj = qualities[q] as? JsonObject ?: continue
            val url = firstString(qObj, "url", "src")?.takeIf { isHttpUrl(it) }
            if (url != null) return url
        }
        for ((_, value) in qualities) {
            val qObj = value as? JsonObject ?: continue
            val url = firstString(qObj, "url", "src")?.takeIf { isHttpUrl(it) }
            if (url != null) return url
        }
        return null
    }

    private fun extractResolvedLyrics(body: String): String? {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("{")) return trimmed
        return runCatching {
            val root = json.parseToJsonElement(trimmed)
            if (root is JsonObject) {
                firstString(root, "rawLrc", "lyric", "lrc", "lyrics")
                    ?: (root["data"] as? JsonObject)?.let { firstString(it, "rawLrc", "lyric", "lrc", "lyrics") }
            } else null
        }.getOrNull()
    }

    private fun parseM3u(text: String, sourceName: String): List<ThirdPartyTrack> {
        val tracks = mutableListOf<ThirdPartyTrack>()
        var pendingTitle: String? = null
        var pendingArtist = sourceName
        var pendingCover: String? = null
        var pendingDurationMs = 0L

        val logoRegex = Regex("""tvg-logo="([^"]+)"""")
        text.lineSequence().forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEachIndexed
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val afterColon = line.substringAfter(":")
                val secStr = afterColon.substringBefore(",").substringBefore(" ").trim()
                val sec = secStr.toLongOrNull() ?: 0L
                pendingDurationMs = if (sec > 0L) sec * 1000L else 0L
                pendingCover = logoRegex.find(afterColon)?.groupValues?.getOrNull(1)
                val label = afterColon.substringAfter(",", "").trim()
                if (label.contains(" - ")) {
                    pendingArtist = label.substringBefore(" - ").trim().ifBlank { sourceName }
                    pendingTitle = label.substringAfter(" - ").trim()
                } else {
                    pendingTitle = label.ifBlank { null }
                    pendingArtist = sourceName
                }
            } else if (!line.startsWith("#") && isHttpUrl(line)) {
                val fallbackName = line.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
                val title = pendingTitle?.takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "在线曲目 ${tracks.size + 1}" }
                val mType = RemoteMediaFilter.resolveMediaType("", line) ?: MediaType.AUDIO
                tracks.add(
                    ThirdPartyTrack(
                        id = "m3u_${idx}_${line.hashCode()}",
                        title = title,
                        artist = pendingArtist,
                        album = sourceName,
                        streamUrl = line,
                        coverUrl = pendingCover,
                        durationMs = pendingDurationMs,
                        mediaType = mType
                    )
                )
                pendingTitle = null
                pendingCover = null
                pendingDurationMs = 0L
            }
        }
        return tracks
    }

    private fun parseJsonCatalog(
        body: String,
        sourceName: String,
        allowEmptyUrl: Boolean
    ): List<ThirdPartyTrack> {
        val root = json.parseToJsonElement(body)
        val array = extractJsonArray(root) ?: return emptyList()
        val result = mutableListOf<ThirdPartyTrack>()
        array.forEachIndexed { idx, elem ->
            val obj = elem as? JsonObject ?: return@forEachIndexed
            // Skip known-offline Radio-Browser stations
            val lastCheckOk = firstLong(obj, "lastcheckok")
            if (lastCheckOk == 0L) return@forEachIndexed
            val url = firstString(obj, "url_resolved", "url", "src", "playUrl", "streamUrl", "audioUrl", "mediaUrl", "rawUrl")
                ?: extractFromQualities(obj["qualities"] as? JsonObject)
                ?: ""
            if (!allowEmptyUrl && !isHttpUrl(url)) {
                return@forEachIndexed
            }
            val title = firstString(obj, "title", "name", "song", "songName") ?: "曲目 ${idx + 1}"
            val artist = firstString(obj, "artist", "singer", "author", "artistName", "country", "tags")
                ?.substringBefore(",")
                ?.trim()
                ?.ifBlank { sourceName }
                ?: sourceName
            val album = firstString(obj, "album", "albumName", "albumTitle", "tags") ?: sourceName
            val cover = firstString(obj, "artwork", "cover", "pic", "picUrl", "albumPic", "thumbnail", "image", "favicon")
                ?.takeIf { isHttpUrl(it) }
            val lyrics = firstString(obj, "rawLrc", "lyrics", "lrc", "lyric")
            val durMs = parseDurationMs(obj)
            val typeStr = firstString(obj, "type", "mediaType")?.lowercase()
            val mediaType = if (typeStr == "video" || (url.isNotEmpty() && RemoteMediaFilter.resolveMediaType("", url) == MediaType.VIDEO)) {
                MediaType.VIDEO
            } else {
                MediaType.AUDIO
            }
            result.add(
                ThirdPartyTrack(
                    id = firstString(obj, "stationuuid", "songmid", "songId", "mid", "id", "hash", "bvid")
                        ?: "json_${idx}_${title.hashCode()}",
                    title = title,
                    artist = artist,
                    album = album,
                    streamUrl = url,
                    coverUrl = cover,
                    lyricsText = lyrics,
                    durationMs = durMs,
                    mediaType = mediaType
                )
            )
        }
        return result
    }

    private fun parseDurationMs(obj: JsonObject): Long {
        val num = firstLong(obj, "durationMs", "duration", "dt")
        if (num != null && num > 0L) {
            return if (num in 1L..36_000L) num * 1000L else num
        }
        val interval = firstString(obj, "interval") ?: return 0L
        val parts = interval.split(":").mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    private fun extractJsonArray(element: JsonElement): JsonArray? {
        if (element is JsonArray) return element
        if (element is JsonObject) {
            val candidateKeys = listOf("list", "tracks", "songs", "items", "data", "results")
            for (k in candidateKeys) {
                val child = element[k]
                if (child is JsonArray) return child
                if (child is JsonObject) {
                    extractJsonArray(child)?.let { return it }
                }
            }
        }
        return null
    }

    private fun firstString(obj: JsonObject, vararg keys: String): String? {
        for (k in keys) {
            val v = (obj[k] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!v.isNullOrEmpty()) return v
        }
        return null
    }

    private fun firstLong(obj: JsonObject, vararg keys: String): Long? {
        for (k in keys) {
            val v = (obj[k] as? JsonPrimitive)?.longOrNull
            if (v != null) return v
        }
        return null
    }

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    fun toPlayableEntity(sourceName: String, track: ThirdPartyTrack): MediaItemEntity {
        return MediaItemEntity(
            uri = track.streamUrl,
            mediaType = track.mediaType,
            title = track.title,
            artist = track.artist,
            album = track.album,
            folderName = sourceName,
            folderTreeUri = null,
            durationMs = track.durationMs,
            thumbnailPath = track.coverUrl,
            lyricsText = track.lyricsText
        )
    }
}
