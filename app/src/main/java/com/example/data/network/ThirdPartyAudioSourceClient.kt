package com.example.data.network

import com.example.data.local.CustomAudioSourceEntity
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
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

data class ThirdPartyTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val streamUrl: String,
    val coverUrl: String? = null,
    val lyricsText: String? = null,
    val durationMs: Long = 0L,
    val mediaType: MediaType = MediaType.AUDIO
)

class ThirdPartyAudioSourceClient(
    private val okHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchTracks(
        source: CustomAudioSourceEntity,
        decryptedHeaderValue: String,
        query: String = ""
    ): List<ThirdPartyTrack> = withContext(Dispatchers.IO) {
        val rawEndpoint = source.endpointUrl.trim()
        require(rawEndpoint.startsWith("http://", ignoreCase = true) || rawEndpoint.startsWith("https://", ignoreCase = true)) {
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

        val resolvedUrl = if (rawEndpoint.contains("{query}")) {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            rawEndpoint.replace("{query}", encoded)
        } else {
            rawEndpoint
        }

        val reqBuilder = Request.Builder()
            .url(resolvedUrl)
            .get()
            .header("Accept", "application/json, audio/x-mpegurl, text/plain, */*")

        if (source.headerName.isNotBlank() && decryptedHeaderValue.isNotBlank()) {
            reqBuilder.header(source.headerName.trim(), decryptedHeaderValue)
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("音源请求失败 (HTTP ${response.code})")
            }
            val body = response.body?.string().orEmpty()
            val list = when (source.sourceType) {
                ThirdPartySourceType.M3U_PLAYLIST -> parseM3u(body, source.name)
                ThirdPartySourceType.JSON_API -> parseJsonCatalog(body, source.name)
                ThirdPartySourceType.DIRECT_STREAM -> emptyList()
            }
            if (query.isBlank() || rawEndpoint.contains("{query}")) {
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
            } else if (!line.startsWith("#") &&
                (line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true))
            ) {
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

    private fun parseJsonCatalog(body: String, sourceName: String): List<ThirdPartyTrack> {
        val root = json.parseToJsonElement(body)
        val array = extractJsonArray(root) ?: return emptyList()
        val result = mutableListOf<ThirdPartyTrack>()
        array.forEachIndexed { idx, elem ->
            val obj = elem as? JsonObject ?: return@forEachIndexed
            val url = firstString(obj, "url", "src", "playUrl", "streamUrl", "audioUrl", "mediaUrl")
                ?: return@forEachIndexed
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                return@forEachIndexed
            }
            val title = firstString(obj, "title", "name", "song", "songName") ?: "曲目 ${idx + 1}"
            val artist = firstString(obj, "artist", "singer", "author", "artistName") ?: sourceName
            val album = firstString(obj, "album", "albumName") ?: sourceName
            val cover = firstString(obj, "cover", "artwork", "pic", "picUrl", "thumbnail", "image")
            val lyrics = firstString(obj, "lyrics", "lrc", "lyric")
            val durRaw = firstLong(obj, "durationMs", "duration", "dt") ?: 0L
            val durMs = if (durRaw in 1L..36000L) durRaw * 1000L else durRaw
            val typeStr = firstString(obj, "type", "mediaType")?.lowercase()
            val mediaType = if (typeStr == "video" || RemoteMediaFilter.resolveMediaType("", url) == MediaType.VIDEO) {
                MediaType.VIDEO
            } else {
                MediaType.AUDIO
            }
            result.add(
                ThirdPartyTrack(
                    id = firstString(obj, "id") ?: "json_${idx}_${url.hashCode()}",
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

    private fun extractJsonArray(element: JsonElement): JsonArray? {
        if (element is JsonArray) return element
        if (element is JsonObject) {
            val candidateKeys = listOf("tracks", "songs", "items", "list", "data", "results")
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
