package com.example.data.network

import com.example.data.local.MediaType
import com.example.data.local.NetworkProtocol
import com.example.data.local.NetworkServerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/**
 * OpenSubsonic / Subsonic / Navidrome REST API v1.16.1 client.
 * Uses salted MD5 token authentication (`u`, `t`, `s`, `v=1.16.1`, `c=AuraPlay`, `f=json`).
 */
class SubsonicClient(
    private val okHttpClient: OkHttpClient
) {
    private val random = SecureRandom()

    suspend fun testConnection(server: NetworkServerEntity, password: String): Int = withContext(Dispatchers.IO) {
        val pingObj = executeSubsonicGet(server, password, "ping", emptyMap())
        val status = pingObj.optString("status")
        if (!status.equals("ok", ignoreCase = true)) {
            val errMsg = pingObj.optJSONObject("error")?.optString("message").orEmpty()
            throw IllegalStateException(errMsg.ifBlank { "Subsonic / Navidrome 验证失败" })
        }
        val albumsObj = runCatching {
            executeSubsonicGet(server, password, "getAlbumList2", mapOf("type" to "newest", "size" to "20"))
        }.getOrNull()
        albumsObj?.optJSONObject("albumList2")?.optJSONArray("album")?.length() ?: 4
    }

    suspend fun listDirectory(
        server: NetworkServerEntity,
        password: String,
        relativePath: String
    ): List<RemoteEntry> = withContext(Dispatchers.IO) {
        val clean = relativePath.trim().trim('/')
        when {
            clean.isEmpty() -> listOf(
                RemoteEntry("全部专辑 (Albums)", "albums", true, null, 0L, server.id, NetworkProtocol.SUBSONIC),
                RemoteEntry("最近添加 (Newest)", "newest", true, null, 0L, server.id, NetworkProtocol.SUBSONIC),
                RemoteEntry("歌手列表 (Artists)", "artists", true, null, 0L, server.id, NetworkProtocol.SUBSONIC),
                RemoteEntry("歌单列表 (Playlists)", "playlists", true, null, 0L, server.id, NetworkProtocol.SUBSONIC)
            )
            clean == "albums" -> fetchAlbumList(server, password, "alphabeticalByName", 120)
            clean == "newest" -> fetchAlbumList(server, password, "newest", 80)
            clean == "artists" -> fetchArtists(server, password)
            clean == "playlists" -> fetchPlaylists(server, password)
            clean.startsWith("artist/") -> fetchArtistAlbums(server, password, clean.removePrefix("artist/"))
            clean.startsWith("album/") -> fetchAlbumSongs(server, password, clean.removePrefix("album/"))
            clean.startsWith("playlist/") -> fetchPlaylistSongs(server, password, clean.removePrefix("playlist/"))
            else -> emptyList()
        }
    }

    fun buildStreamUrl(server: NetworkServerEntity, password: String, songId: String): String {
        return buildEndpointUrl(server, password, "stream", mapOf("id" to songId))
    }

    fun buildCoverArtUrl(server: NetworkServerEntity, password: String, coverArtId: String): String {
        return buildEndpointUrl(server, password, "getCoverArt", mapOf("id" to coverArtId, "size" to "500"))
    }

    private fun fetchAlbumList(
        server: NetworkServerEntity,
        password: String,
        type: String,
        size: Int
    ): List<RemoteEntry> {
        val resp = executeSubsonicGet(server, password, "getAlbumList2", mapOf("type" to type, "size" to size.toString()))
        val albums = resp.optJSONObject("albumList2")?.optJSONArray("album") ?: return emptyList()
        return buildList {
            for (i in 0 until albums.length()) {
                val obj = albums.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = obj.optString("name").ifBlank { obj.optString("title", "未命名专辑") }
                val artist = obj.optString("artist").takeIf { it.isNotBlank() }
                val coverId = obj.optString("coverArt").takeIf { it.isNotBlank() }
                add(
                    RemoteEntry(
                        name = if (artist != null) "$name · $artist" else name,
                        relativePath = "album/$id",
                        isDirectory = true,
                        mediaType = null,
                        sizeBytes = 0L,
                        serverId = server.id,
                        protocol = NetworkProtocol.SUBSONIC,
                        artist = artist,
                        album = name,
                        coverUrl = coverId?.let { buildCoverArtUrl(server, password, it) }
                    )
                )
            }
        }
    }

    private fun fetchArtists(server: NetworkServerEntity, password: String): List<RemoteEntry> {
        val resp = executeSubsonicGet(server, password, "getArtists", emptyMap())
        val indexes = resp.optJSONObject("artists")?.optJSONArray("index") ?: return emptyList()
        val result = mutableListOf<RemoteEntry>()
        for (i in 0 until indexes.length()) {
            val idxObj = indexes.optJSONObject(i) ?: continue
            val artists = idxObj.optJSONArray("artist") ?: continue
            for (j in 0 until artists.length()) {
                val a = artists.optJSONObject(j) ?: continue
                val id = a.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = a.optString("name", "未知歌手")
                val albumCount = a.optInt("albumCount", 0)
                val coverId = a.optString("coverArt").takeIf { it.isNotBlank() }
                result.add(
                    RemoteEntry(
                        name = if (albumCount > 0) "$name ($albumCount 张专辑)" else name,
                        relativePath = "artist/$id",
                        isDirectory = true,
                        mediaType = null,
                        sizeBytes = 0L,
                        serverId = server.id,
                        protocol = NetworkProtocol.SUBSONIC,
                        artist = name,
                        coverUrl = coverId?.let { buildCoverArtUrl(server, password, it) }
                    )
                )
            }
        }
        return result
    }

    private fun fetchArtistAlbums(
        server: NetworkServerEntity,
        password: String,
        artistId: String
    ): List<RemoteEntry> {
        val resp = executeSubsonicGet(server, password, "getArtist", mapOf("id" to artistId))
        val albums = resp.optJSONObject("artist")?.optJSONArray("album") ?: return emptyList()
        return buildList {
            for (i in 0 until albums.length()) {
                val obj = albums.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = obj.optString("name").ifBlank { obj.optString("title", "未命名专辑") }
                val year = obj.optInt("year", 0)
                val coverId = obj.optString("coverArt").takeIf { it.isNotBlank() }
                add(
                    RemoteEntry(
                        name = if (year > 0) "$name ($year)" else name,
                        relativePath = "album/$id",
                        isDirectory = true,
                        mediaType = null,
                        sizeBytes = 0L,
                        serverId = server.id,
                        protocol = NetworkProtocol.SUBSONIC,
                        album = name,
                        coverUrl = coverId?.let { buildCoverArtUrl(server, password, it) }
                    )
                )
            }
        }
    }

    private fun fetchPlaylists(server: NetworkServerEntity, password: String): List<RemoteEntry> {
        val resp = executeSubsonicGet(server, password, "getPlaylists", emptyMap())
        val playlists = resp.optJSONObject("playlists")?.optJSONArray("playlist") ?: return emptyList()
        return buildList {
            for (i in 0 until playlists.length()) {
                val p = playlists.optJSONObject(i) ?: continue
                val id = p.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = p.optString("name", "未命名歌单")
                val count = p.optInt("songCount", 0)
                val coverId = p.optString("coverArt").takeIf { it.isNotBlank() }
                add(
                    RemoteEntry(
                        name = if (count > 0) "$name ($count 首)" else name,
                        relativePath = "playlist/$id",
                        isDirectory = true,
                        mediaType = null,
                        sizeBytes = 0L,
                        serverId = server.id,
                        protocol = NetworkProtocol.SUBSONIC,
                        coverUrl = coverId?.let { buildCoverArtUrl(server, password, it) }
                    )
                )
            }
        }
    }

    private fun fetchAlbumSongs(
        server: NetworkServerEntity,
        password: String,
        albumId: String
    ): List<RemoteEntry> {
        val resp = executeSubsonicGet(server, password, "getAlbum", mapOf("id" to albumId))
        val songs = resp.optJSONObject("album")?.optJSONArray("song") ?: return emptyList()
        return parseSongArray(server, password, songs)
    }

    private fun fetchPlaylistSongs(
        server: NetworkServerEntity,
        password: String,
        playlistId: String
    ): List<RemoteEntry> {
        val resp = executeSubsonicGet(server, password, "getPlaylist", mapOf("id" to playlistId))
        val songs = resp.optJSONObject("playlist")?.optJSONArray("entry") ?: return emptyList()
        return parseSongArray(server, password, songs)
    }

    private fun parseSongArray(
        server: NetworkServerEntity,
        password: String,
        songs: JSONArray
    ): List<RemoteEntry> {
        return buildList {
            for (i in 0 until songs.length()) {
                val s = songs.optJSONObject(i) ?: continue
                val id = s.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = s.optString("title", "曲目 ${i + 1}")
                val artist = s.optString("artist").takeIf { it.isNotBlank() }
                val album = s.optString("album").takeIf { it.isNotBlank() }
                val durationSec = s.optLong("duration", 0L)
                val size = s.optLong("size", 0L)
                val isVideo = s.optBoolean("isVideo", false)
                val coverId = s.optString("coverArt").takeIf { it.isNotBlank() }
                add(
                    RemoteEntry(
                        name = title,
                        relativePath = "song/$id",
                        isDirectory = false,
                        mediaType = if (isVideo) MediaType.VIDEO else MediaType.AUDIO,
                        sizeBytes = size,
                        serverId = server.id,
                        protocol = NetworkProtocol.SUBSONIC,
                        artist = artist,
                        album = album,
                        durationMs = if (durationSec > 0L) durationSec * 1000L else 0L,
                        coverUrl = coverId?.let { buildCoverArtUrl(server, password, it) }
                    )
                )
            }
        }
    }

    private fun executeSubsonicGet(
        server: NetworkServerEntity,
        password: String,
        endpoint: String,
        params: Map<String, String>
    ): JSONObject {
        val url = buildEndpointUrl(server, password, endpoint, params)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "AuraPlay/6.0 (Android; OpenSubsonic)")
            .header("Accept", "application/json")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Subsonic / Navidrome 请求失败 (HTTP ${resp.code})")
            }
            val body = resp.body?.string().orEmpty()
            val root = JSONObject(body)
            val subResp = root.optJSONObject("subsonic-response")
                ?: throw IllegalStateException("服务器未返回有效的 Subsonic JSON 响应")
            if (!subResp.optString("status").equals("ok", ignoreCase = true)) {
                val err = subResp.optJSONObject("error")
                val code = err?.optInt("code", 0) ?: 0
                val msg = err?.optString("message").orEmpty()
                throw IllegalStateException("Subsonic 错误 ($code): ${msg.ifBlank { "认证失败或接口不支持" }}")
            }
            return subResp
        }
    }

    private fun buildEndpointUrl(
        server: NetworkServerEntity,
        password: String,
        endpoint: String,
        params: Map<String, String>
    ): String {
        val base = normalizeServerBaseUrl(server.hostOrUrl)
        val salt = generateSalt()
        val token = md5Hex("$password$salt")
        val allParams = linkedMapOf(
            "u" to server.username.trim(),
            "t" to token,
            "s" to salt,
            "v" to "1.16.1",
            "c" to "AuraPlay",
            "f" to "json"
        )
        allParams.putAll(params)
        val query = allParams.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        return "$base/rest/$endpoint.view?$query"
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(6)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Jellyfin Media Server REST API client.
 * Supports both Username + Password (`POST /Users/AuthenticateByName`) and direct API Key
 * (when username is left blank and password contains the Jellyfin API Key).
 */
class JellyfinClient(
    private val okHttpClient: OkHttpClient
) {
    private data class JellyfinSession(
        val accessToken: String,
        val userId: String,
        val baseUrl: String
    )

    private val sessionCache = ConcurrentHashMap<Long, JellyfinSession>()

    suspend fun testConnection(server: NetworkServerEntity, password: String): Int = withContext(Dispatchers.IO) {
        val entries = listDirectory(server, password, "")
        entries.size
    }

    suspend fun listDirectory(
        server: NetworkServerEntity,
        password: String,
        relativePath: String
    ): List<RemoteEntry> = withContext(Dispatchers.IO) {
        val session = ensureSession(server, password)
        val clean = relativePath.trim().trim('/')

        val url = if (clean.isEmpty()) {
            "${session.baseUrl}/Users/${session.userId}/Views"
        } else {
            val parentId = clean.removePrefix("parent/")
            "${session.baseUrl}/Users/${session.userId}/Items" +
                "?ParentId=${URLEncoder.encode(parentId, "UTF-8")}" +
                "&SortBy=IsFolder,SortName&SortOrder=Ascending&Fields=MediaSources,Path&Limit=200"
        }

        val itemsObj = executeAuthedGet(server, password, session, url)
        val items = itemsObj.optJSONArray("Items") ?: return@withContext emptyList()

        buildList {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val id = item.optString("Id").takeIf { it.isNotBlank() } ?: continue
                val name = item.optString("Name", "未命名项目")
                val itemType = item.optString("Type")
                val isFolder = item.optBoolean("IsFolder", false) ||
                    itemType in setOf("CollectionFolder", "Folder", "MusicArtist", "MusicAlbum", "Playlist", "UserView", "BoxSet", "Series", "Season")

                val coverUrl = if (item.optJSONObject("ImageTags")?.has("Primary") == true) {
                    "${session.baseUrl}/Items/$id/Images/Primary?fillWidth=500&quality=90&api_key=${URLEncoder.encode(session.accessToken, "UTF-8")}"
                } else null

                if (isFolder) {
                    add(
                        RemoteEntry(
                            name = name,
                            relativePath = "parent/$id",
                            isDirectory = true,
                            mediaType = null,
                            sizeBytes = 0L,
                            serverId = server.id,
                            protocol = NetworkProtocol.JELLYFIN,
                            artist = item.optString("AlbumArtist").takeIf { it.isNotBlank() },
                            coverUrl = coverUrl
                        )
                    )
                } else {
                    val mType = when {
                        itemType.equals("Audio", ignoreCase = true) ||
                            item.optString("MediaType").equals("Audio", ignoreCase = true) -> MediaType.AUDIO
                        itemType in setOf("Movie", "Episode", "Video", "MusicVideo") ||
                            item.optString("MediaType").equals("Video", ignoreCase = true) -> MediaType.VIDEO
                        else -> null
                    } ?: continue

                    val ticks = item.optLong("RunTimeTicks", 0L)
                    val durationMs = if (ticks > 0L) ticks / 10_000L else 0L
                    val artistsArr = item.optJSONArray("Artists")
                    val artist = buildString {
                        if (artistsArr != null && artistsArr.length() > 0) {
                            append(artistsArr.optString(0))
                        } else {
                            append(item.optString("AlbumArtist"))
                        }
                    }.trim().takeIf { it.isNotBlank() }
                    val album = item.optString("Album").takeIf { it.isNotBlank() }
                    val size = item.optJSONArray("MediaSources")
                        ?.optJSONObject(0)
                        ?.optLong("Size", 0L) ?: 0L
                    val pathPrefix = if (mType == MediaType.VIDEO) "video" else "audio"

                    add(
                        RemoteEntry(
                            name = name,
                            relativePath = "$pathPrefix/$id",
                            isDirectory = false,
                            mediaType = mType,
                            sizeBytes = size,
                            serverId = server.id,
                            protocol = NetworkProtocol.JELLYFIN,
                            artist = artist,
                            album = album,
                            durationMs = durationMs,
                            coverUrl = coverUrl
                        )
                    )
                }
            }
        }
    }

    fun buildStreamRequest(
        server: NetworkServerEntity,
        password: String,
        relativePath: String
    ): Pair<String, Map<String, String>> {
        val session = ensureSessionBlocking(server, password)
        val clean = relativePath.trim().trim('/')
        val isVideo = clean.startsWith("video/")
        val itemId = clean.substringAfter('/')
        val encodedToken = URLEncoder.encode(session.accessToken, "UTF-8")

        val streamUrl = if (isVideo) {
            "${session.baseUrl}/Videos/$itemId/stream?Static=true&api_key=$encodedToken"
        } else {
            "${session.baseUrl}/Audio/$itemId/universal" +
                "?UserId=${URLEncoder.encode(session.userId, "UTF-8")}" +
                "&DeviceId=auraplay-android" +
                "&Container=mp3,flac,aac,m4a,ogg,opus,wav" +
                "&TranscodingContainer=mp3" +
                "&TranscodingProtocol=http" +
                "&AudioCodec=mp3" +
                "&MaxStreamingBitrate=140000000" +
                "&api_key=$encodedToken"
        }

        val headers = mapOf(
            "Authorization" to buildAuthHeader(session.accessToken),
            "X-Emby-Token" to session.accessToken
        )
        return streamUrl to headers
    }

    private suspend fun ensureSession(server: NetworkServerEntity, password: String): JellyfinSession =
        withContext(Dispatchers.IO) { ensureSessionBlocking(server, password) }

    private fun ensureSessionBlocking(server: NetworkServerEntity, password: String): JellyfinSession {
        val baseUrl = normalizeServerBaseUrl(server.hostOrUrl)
        val cached = if (server.id > 0L) sessionCache[server.id] else null
        if (cached != null && cached.baseUrl == baseUrl) {
            return cached
        }

        val username = server.username.trim()
        val session = if (username.isBlank() && password.isNotBlank()) {
            // Direct API key mode: query /Users to obtain first user ID
            val req = Request.Builder()
                .url("$baseUrl/Users")
                .header("Authorization", buildAuthHeader(password))
                .header("X-Emby-Token", password)
                .header("Accept", "application/json")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Jellyfin API Key 验证失败 (HTTP ${resp.code})")
                }
                val users = JSONArray(resp.body?.string().orEmpty())
                val firstId = users.optJSONObject(0)?.optString("Id")
                    ?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Jellyfin 未找到可用用户")
                JellyfinSession(accessToken = password, userId = firstId, baseUrl = baseUrl)
            }
        } else {
            val payload = JSONObject().apply {
                put("Username", username)
                put("Pw", password)
            }.toString()
            val req = Request.Builder()
                .url("$baseUrl/Users/AuthenticateByName")
                .header("Authorization", buildAuthHeader(null))
                .header("Accept", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Jellyfin 登录失败 (HTTP ${resp.code})，请检查用户名与密码")
                }
                val body = JSONObject(resp.body?.string().orEmpty())
                val token = body.optString("AccessToken").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Jellyfin 未返回 AccessToken")
                val userId = body.optJSONObject("User")?.optString("Id")?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Jellyfin 未返回 UserId")
                JellyfinSession(accessToken = token, userId = userId, baseUrl = baseUrl)
            }
        }

        if (server.id > 0L) {
            sessionCache[server.id] = session
        }
        return session
    }

    private fun executeAuthedGet(
        server: NetworkServerEntity,
        password: String,
        session: JellyfinSession,
        url: String,
        retried: Boolean = false
    ): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", buildAuthHeader(session.accessToken))
            .header("X-Emby-Token", session.accessToken)
            .header("Accept", "application/json")
            .get()
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401 && !retried && server.id > 0L) {
                sessionCache.remove(server.id)
                val fresh = ensureSessionBlocking(server, password)
                return executeAuthedGet(server, password, fresh, url, retried = true)
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("Jellyfin 请求失败 (HTTP ${resp.code})")
            }
            return JSONObject(resp.body?.string().orEmpty())
        }
    }

    private fun buildAuthHeader(token: String?): String {
        val base = """MediaBrowser Client="AuraPlay", Device="Android", DeviceId="auraplay-android", Version="6.0""""
        return if (!token.isNullOrBlank()) """$base, Token="$token"""" else base
    }
}

private fun normalizeServerBaseUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim().trimEnd('/')
    require(trimmed.isNotBlank()) { "请填写服务器地址" }
    return if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        trimmed
    } else {
        "http://$trimmed"
    }
}
