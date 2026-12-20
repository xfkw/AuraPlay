package com.example.data.network

import com.example.data.local.MediaDao
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.local.NetworkProtocol
import com.example.data.local.NetworkServerEntity
import kotlinx.coroutines.flow.Flow
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class NetworkRepository(
    private val mediaDao: MediaDao,
    private val credentialVault: CredentialVault
) {
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    val webDavClient = WebDavClient(okHttpClient)
    val smbClient = SmbClient()
    val subsonicClient = SubsonicClient(okHttpClient)
    val jellyfinClient = JellyfinClient(okHttpClient)
    val thirdPartyClient = ThirdPartyAudioSourceClient(okHttpClient)

    val servers: Flow<List<NetworkServerEntity>> = mediaDao.observeNetworkServers()
    val customAudioSources: Flow<List<com.example.data.local.CustomAudioSourceEntity>> =
        mediaDao.observeCustomAudioSources()
    val installedPlugins: Flow<List<com.example.data.local.InstalledPluginEntity>> =
        mediaDao.observeInstalledPlugins()

    suspend fun seedBuiltInAudioSourcesIfNeeded(preferences: com.example.data.preferences.PlayerPreferences) {
        if (preferences.hasSeededBuiltinSources()) return
        if (mediaDao.countCustomAudioSources() == 0) {
            val builtIns = listOf(
                com.example.data.local.CustomAudioSourceEntity(
                    name = "全球公开音乐电台（支持搜索）",
                    sourceType = com.example.data.local.ThirdPartySourceType.JSON_API,
                    endpointUrl = "https://all.api.radio-browser.info/json/stations/search?name={query}&limit=30&order=clickcount&reverse=true&hidebroken=true&lastcheckok=1",
                    sourceVersion = "内置公开源",
                    isBuiltIn = true
                ),
                com.example.data.local.CustomAudioSourceEntity(
                    name = "华语 / 亚洲精选电台",
                    sourceType = com.example.data.local.ThirdPartySourceType.JSON_API,
                    endpointUrl = "https://all.api.radio-browser.info/json/stations/search?tag=chinese&limit=30&order=clickcount&reverse=true&hidebroken=true&lastcheckok=1",
                    sourceVersion = "内置公开源",
                    isBuiltIn = true
                ),
                com.example.data.local.CustomAudioSourceEntity(
                    name = "深夜爵士与氛围轻音乐",
                    sourceType = com.example.data.local.ThirdPartySourceType.JSON_API,
                    endpointUrl = "https://all.api.radio-browser.info/json/stations/search?tag=jazz&limit=30&order=clickcount&reverse=true&hidebroken=true&lastcheckok=1",
                    sourceVersion = "内置公开源",
                    isBuiltIn = true
                ),
                com.example.data.local.CustomAudioSourceEntity(
                    name = "SomaFM Groove Salad（无损氛围）",
                    sourceType = com.example.data.local.ThirdPartySourceType.DIRECT_STREAM,
                    endpointUrl = "https://ice1.somafm.com/groovesalad-128-mp3",
                    sourceVersion = "内置公开源",
                    isBuiltIn = true
                )
            )
            builtIns.forEach { mediaDao.upsertCustomAudioSource(it) }
        }
        preferences.setBuiltinSourcesSeeded(true)
    }

    suspend fun saveCustomAudioSource(
        id: Long = 0L,
        name: String,
        sourceType: com.example.data.local.ThirdPartySourceType,
        endpointUrl: String,
        playUrlTemplate: String = "",
        lyricUrlTemplate: String = "",
        headerName: String,
        plainHeaderValue: String,
        keepExistingHeaderIfBlank: Boolean = false
    ): Long {
        val encrypted = if (keepExistingHeaderIfBlank && plainHeaderValue.isEmpty() && id > 0L) {
            mediaDao.getCustomAudioSourceById(id)?.encryptedHeaderValue.orEmpty()
        } else {
            credentialVault.encrypt(plainHeaderValue)
        }
        return mediaDao.upsertCustomAudioSource(
            com.example.data.local.CustomAudioSourceEntity(
                id = id,
                name = name.trim().ifEmpty { endpointUrl.trim() },
                sourceType = sourceType,
                endpointUrl = endpointUrl.trim(),
                playUrlTemplate = playUrlTemplate.trim(),
                lyricUrlTemplate = lyricUrlTemplate.trim(),
                headerName = headerName.trim(),
                encryptedHeaderValue = encrypted
            )
        )
    }

    suspend fun deleteCustomAudioSource(id: Long) {
        mediaDao.deleteCustomAudioSource(id)
    }

    suspend fun fetchThirdPartyTracks(
        source: com.example.data.local.CustomAudioSourceEntity,
        query: String = ""
    ): List<ThirdPartyTrack> {
        val secret = credentialVault.decrypt(source.encryptedHeaderValue)
        return thirdPartyClient.fetchTracks(source, secret, query)
    }

    suspend fun resolveThirdPartyTrack(
        source: com.example.data.local.CustomAudioSourceEntity,
        track: ThirdPartyTrack
    ): ThirdPartyTrack {
        val secret = credentialVault.decrypt(source.encryptedHeaderValue)
        return thirdPartyClient.resolveTrackForPlayback(source, secret, track)
    }

    suspend fun importPluginFromUrl(url: String): ParsedPluginImport {
        val parsed = thirdPartyClient.importPluginFromUrl(url)
        mediaDao.upsertInstalledPlugin(parsed.plugin)
        parsed.sources.forEach { mediaDao.upsertCustomAudioSource(it) }
        return parsed
    }

    suspend fun importPluginFromBytes(fileName: String, bytes: ByteArray): ParsedPluginImport {
        val parsed = thirdPartyClient.importPluginFromBytes(fileName, bytes)
        mediaDao.upsertInstalledPlugin(parsed.plugin)
        parsed.sources.forEach { mediaDao.upsertCustomAudioSource(it) }
        return parsed
    }

    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        mediaDao.setPluginEnabled(pluginId, enabled)
    }

    suspend fun deleteInstalledPlugin(pluginId: String) {
        mediaDao.deleteInstalledPlugin(pluginId)
    }

    fun toPlayableMediaEntity(sourceName: String, track: ThirdPartyTrack): MediaItemEntity =
        thirdPartyClient.toPlayableEntity(sourceName, track)

    suspend fun getServerById(id: Long): NetworkServerEntity? = mediaDao.getNetworkServerById(id)

    fun decryptPassword(server: NetworkServerEntity): String =
        credentialVault.decrypt(server.encryptedPassword)

    suspend fun saveServer(
        id: Long = 0L,
        name: String,
        protocol: NetworkProtocol,
        hostOrUrl: String,
        port: Int,
        shareName: String,
        basePath: String,
        domain: String,
        username: String,
        plainPassword: String,
        keepExistingPasswordIfBlank: Boolean = false
    ): Long {
        val encrypted = if (keepExistingPasswordIfBlank && plainPassword.isEmpty() && id > 0L) {
            mediaDao.getNetworkServerById(id)?.encryptedPassword.orEmpty()
        } else {
            credentialVault.encrypt(plainPassword)
        }
        val entity = NetworkServerEntity(
            id = id,
            name = name.trim().ifEmpty { hostOrUrl.trim() },
            protocol = protocol,
            hostOrUrl = hostOrUrl.trim(),
            port = port.coerceIn(1, 65535),
            shareName = shareName.trim(),
            basePath = RemoteMediaFilter.sanitizeRelativePath(basePath),
            domain = domain.trim(),
            username = username.trim(),
            encryptedPassword = encrypted
        )
        return mediaDao.upsertNetworkServer(entity)
    }

    suspend fun deleteServer(id: Long) {
        mediaDao.deleteNetworkServer(id)
    }

    suspend fun testConnection(
        protocol: NetworkProtocol,
        hostOrUrl: String,
        port: Int,
        shareName: String,
        basePath: String,
        domain: String,
        username: String,
        plainPassword: String
    ): Result<Int> = runCatching {
        val tempServer = NetworkServerEntity(
            id = -1L,
            name = "test",
            protocol = protocol,
            hostOrUrl = hostOrUrl.trim(),
            port = port.coerceIn(1, 65535),
            shareName = shareName.trim(),
            basePath = RemoteMediaFilter.sanitizeRelativePath(basePath),
            domain = domain.trim(),
            username = username.trim()
        )
        val count = when (protocol) {
            NetworkProtocol.WEBDAV -> webDavClient.listDirectory(tempServer, plainPassword, "").size
            NetworkProtocol.SMB -> smbClient.listDirectory(tempServer, plainPassword, "").size
            NetworkProtocol.SUBSONIC -> subsonicClient.testConnection(tempServer, plainPassword)
            NetworkProtocol.JELLYFIN -> jellyfinClient.testConnection(tempServer, plainPassword)
        }
        count
    }

    suspend fun browseDirectory(
        server: NetworkServerEntity,
        relativePath: String
    ): List<RemoteEntry> {
        val password = decryptPassword(server)
        return when (server.protocol) {
            NetworkProtocol.WEBDAV -> webDavClient.listDirectory(server, password, relativePath)
            NetworkProtocol.SMB -> smbClient.listDirectory(server, password, relativePath)
            NetworkProtocol.SUBSONIC -> subsonicClient.listDirectory(server, password, relativePath)
            NetworkProtocol.JELLYFIN -> jellyfinClient.listDirectory(server, password, relativePath)
        }
    }

    fun toPlayableMediaEntity(server: NetworkServerEntity, entry: RemoteEntry): MediaItemEntity {
        val type = entry.mediaType ?: MediaType.AUDIO
        val streamUri = RemoteStreamUri.build(server.id, server.protocol, entry.relativePath)
        val cleanTitle = if (server.protocol == NetworkProtocol.WEBDAV || server.protocol == NetworkProtocol.SMB) {
            entry.name.substringBeforeLast('.').ifBlank { entry.name }
        } else {
            entry.name
        }
        val protoLabel = when (server.protocol) {
            NetworkProtocol.WEBDAV -> "WebDAV"
            NetworkProtocol.SMB -> "SMB"
            NetworkProtocol.SUBSONIC -> "Navidrome / Subsonic"
            NetworkProtocol.JELLYFIN -> "Jellyfin"
        }
        return MediaItemEntity(
            uri = streamUri,
            mediaType = type,
            title = cleanTitle,
            artist = entry.artist?.takeIf { it.isNotBlank() } ?: "$protoLabel · ${server.name}",
            album = entry.album?.takeIf { it.isNotBlank() } ?: entry.relativePath.substringBeforeLast('/', server.name),
            folderName = server.name,
            folderTreeUri = null,
            durationMs = entry.durationMs,
            sizeBytes = entry.sizeBytes,
            thumbnailPath = entry.coverUrl
        )
    }
}
