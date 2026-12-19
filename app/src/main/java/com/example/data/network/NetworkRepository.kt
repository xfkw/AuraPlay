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
        .build()

    val webDavClient = WebDavClient(okHttpClient)
    val smbClient = SmbClient()
    val thirdPartyClient = ThirdPartyAudioSourceClient(okHttpClient)

    val servers: Flow<List<NetworkServerEntity>> = mediaDao.observeNetworkServers()
    val customAudioSources: Flow<List<com.example.data.local.CustomAudioSourceEntity>> =
        mediaDao.observeCustomAudioSources()

    suspend fun saveCustomAudioSource(
        id: Long = 0L,
        name: String,
        sourceType: com.example.data.local.ThirdPartySourceType,
        endpointUrl: String,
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
        val entries = when (protocol) {
            NetworkProtocol.WEBDAV -> webDavClient.listDirectory(tempServer, plainPassword, "")
            NetworkProtocol.SMB -> smbClient.listDirectory(tempServer, plainPassword, "")
        }
        entries.size
    }

    suspend fun browseDirectory(
        server: NetworkServerEntity,
        relativePath: String
    ): List<RemoteEntry> {
        val password = decryptPassword(server)
        return when (server.protocol) {
            NetworkProtocol.WEBDAV -> webDavClient.listDirectory(server, password, relativePath)
            NetworkProtocol.SMB -> smbClient.listDirectory(server, password, relativePath)
        }
    }

    fun toPlayableMediaEntity(server: NetworkServerEntity, entry: RemoteEntry): MediaItemEntity {
        val type = entry.mediaType ?: MediaType.AUDIO
        val streamUri = RemoteStreamUri.build(server.id, server.protocol, entry.relativePath)
        val cleanTitle = entry.name.substringBeforeLast('.').ifBlank { entry.name }
        val protoLabel = if (server.protocol == NetworkProtocol.WEBDAV) "WebDAV" else "SMB"
        return MediaItemEntity(
            uri = streamUri,
            mediaType = type,
            title = cleanTitle,
            artist = "$protoLabel · ${server.name}",
            album = entry.relativePath.substringBeforeLast('/', server.name),
            folderName = server.name,
            folderTreeUri = null,
            durationMs = 0L,
            sizeBytes = entry.sizeBytes
        )
    }
}
