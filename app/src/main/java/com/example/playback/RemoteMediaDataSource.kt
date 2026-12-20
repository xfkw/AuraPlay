package com.example.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.example.data.network.NetworkRepository
import com.example.data.network.RemoteStreamUri
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.EnumSet

/**
 * Custom Media3 DataSource.Factory that routes auradav:// (WebDAV with Basic Auth),
 * aurasmb:// (direct SMB2/SMB3 random-access streaming), and local content:// URIs seamlessly.
 */
@OptIn(UnstableApi::class)
class AuraMediaDataSourceFactory(
    private val context: Context,
    private val networkRepository: NetworkRepository
) : DataSource.Factory {

    override fun createDataSource(): DataSource {
        return RoutingMediaDataSource(context, networkRepository)
    }
}

@OptIn(UnstableApi::class)
private class RoutingMediaDataSource(
    context: Context,
    private val networkRepository: NetworkRepository
) : DataSource {

    private val defaultDataSource = DefaultDataSource.Factory(context).createDataSource()
    private val listeners = mutableListOf<TransferListener>()
    private var activeDelegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners.add(transferListener)
        defaultDataSource.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val scheme = dataSpec.uri.scheme?.lowercase()
        val delegate: DataSource
        val targetSpec: DataSpec

        when (scheme) {
            RemoteStreamUri.SCHEME_WEBDAV -> {
                val (serverId, relPath) = RemoteStreamUri.parse(dataSpec.uri)
                    ?: throw IOException("无效的 WebDAV 媒体地址")
                val server = runBlocking { networkRepository.getServerById(serverId) }
                    ?: throw IOException("未找到对应的 WebDAV 服务器配置")
                val password = networkRepository.decryptPassword(server)
                val fullUrl = networkRepository.webDavClient.buildTargetUrl(server, relPath)
                val authHeader = networkRepository.webDavClient.buildAuthHeader(server.username, password)

                val okFactory = OkHttpDataSource.Factory(networkRepository.okHttpClient).apply {
                    setUserAgent("AuraPlay/6.0 (Android; Media3)")
                    if (authHeader != null) {
                        setDefaultRequestProperties(mapOf("Authorization" to authHeader))
                    }
                }
                delegate = okFactory.createDataSource()
                listeners.forEach { delegate.addTransferListener(it) }
                targetSpec = dataSpec.buildUpon().setUri(Uri.parse(fullUrl)).build()
            }
            RemoteStreamUri.SCHEME_SUBSONIC -> {
                val (serverId, relPath) = RemoteStreamUri.parse(dataSpec.uri)
                    ?: throw IOException("无效的 Subsonic / Navidrome 媒体地址")
                val server = runBlocking { networkRepository.getServerById(serverId) }
                    ?: throw IOException("未找到对应的 Navidrome / Subsonic 服务器配置")
                val password = networkRepository.decryptPassword(server)
                val songId = relPath.removePrefix("song/")
                val streamUrl = networkRepository.subsonicClient.buildStreamUrl(server, password, songId)

                val okFactory = OkHttpDataSource.Factory(networkRepository.okHttpClient).apply {
                    setUserAgent("AuraPlay/6.0 (Android; OpenSubsonic)")
                }
                delegate = okFactory.createDataSource()
                listeners.forEach { delegate.addTransferListener(it) }
                targetSpec = dataSpec.buildUpon().setUri(Uri.parse(streamUrl)).build()
            }
            RemoteStreamUri.SCHEME_JELLYFIN -> {
                val (serverId, relPath) = RemoteStreamUri.parse(dataSpec.uri)
                    ?: throw IOException("无效的 Jellyfin 媒体地址")
                val server = runBlocking { networkRepository.getServerById(serverId) }
                    ?: throw IOException("未找到对应的 Jellyfin 服务器配置")
                val password = networkRepository.decryptPassword(server)
                val (streamUrl, headers) = networkRepository.jellyfinClient.buildStreamRequest(server, password, relPath)

                val okFactory = OkHttpDataSource.Factory(networkRepository.okHttpClient).apply {
                    setUserAgent("AuraPlay/6.0 (Android; Jellyfin)")
                    setDefaultRequestProperties(headers)
                }
                delegate = okFactory.createDataSource()
                listeners.forEach { delegate.addTransferListener(it) }
                targetSpec = dataSpec.buildUpon().setUri(Uri.parse(streamUrl)).build()
            }
            RemoteStreamUri.SCHEME_SMB -> {
                delegate = SmbStreamDataSource(networkRepository)
                listeners.forEach { delegate.addTransferListener(it) }
                targetSpec = dataSpec
            }
            "http", "https" -> {
                // Route all HTTP(S) radio & online audio streams via OkHttp so cross-protocol
                // redirects (https <-> http), TLS 1.3, and custom User-Agent work reliably.
                val okFactory = OkHttpDataSource.Factory(networkRepository.okHttpClient).apply {
                    setUserAgent("AuraPlay/6.0 (Android; Media3)")
                }
                delegate = okFactory.createDataSource()
                listeners.forEach { delegate.addTransferListener(it) }
                targetSpec = dataSpec
            }
            else -> {
                delegate = defaultDataSource
                targetSpec = dataSpec
            }
        }

        activeDelegate = delegate
        return delegate.open(targetSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return activeDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
    }

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeDelegate?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            activeDelegate?.close()
        } finally {
            activeDelegate = null
        }
    }
}

@OptIn(UnstableApi::class)
private class SmbStreamDataSource(
    private val networkRepository: NetworkRepository
) : BaseDataSource(/* isNetwork = */ true) {

    private var currentUri: Uri? = null
    private var smbClient: SMBClient? = null
    private var connection: Connection? = null
    private var session: Session? = null
    private var diskShare: DiskShare? = null
    private var remoteFile: File? = null
    private var filePosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        currentUri = dataSpec.uri
        transferInitializing(dataSpec)

        val (serverId, relPath) = RemoteStreamUri.parse(dataSpec.uri)
            ?: throw IOException("无效的 SMB 媒体地址")
        val server = runBlocking { networkRepository.getServerById(serverId) }
            ?: throw IOException("未找到对应的 SMB 服务器配置")
        val password = networkRepository.decryptPassword(server)

        try {
            val client = networkRepository.smbClient.createClient()
            smbClient = client
            val conn = client.connect(server.hostOrUrl.trim(), server.port.coerceIn(1, 65535))
            connection = conn
            val auth = networkRepository.smbClient.buildAuthContext(server, password)
            val sess = conn.authenticate(auth)
            session = sess
            val share = sess.connectShare(server.shareName.trim()) as? DiskShare
                ?: throw IOException("无法打开 SMB 共享：${server.shareName}")
            diskShare = share

            val smbPath = networkRepository.smbClient.resolveSmbPath(server, relPath)
            val file = share.openFile(
                smbPath,
                EnumSet.of(AccessMask.FILE_READ_DATA, AccessMask.FILE_READ_ATTRIBUTES),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
            remoteFile = file

            val fileSize = file.fileInformation.standardInformation.endOfFile
            filePosition = dataSpec.position
            if (filePosition > fileSize) {
                throw IOException("SMB 读取偏移越界")
            }
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                minOf(dataSpec.length, fileSize - filePosition)
            } else {
                fileSize - filePosition
            }
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: Exception) {
            close()
            throw if (e is IOException) e else IOException("SMB 打开文件失败: ${e.message}", e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val file = remoteFile ?: throw IOException("SMB 文件未打开")
        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }

        val read = try {
            file.read(buffer, filePosition, offset, toRead)
        } catch (e: Exception) {
            throw IOException("SMB 读取失败: ${e.message}", e)
        }
        if (read <= 0) return C.RESULT_END_OF_INPUT

        filePosition += read
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= read
        }
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        runCatching { remoteFile?.close() }
        runCatching { diskShare?.close() }
        runCatching { session?.close() }
        runCatching { connection?.close() }
        runCatching { smbClient?.close() }
        remoteFile = null
        diskShare = null
        session = null
        connection = null
        smbClient = null
        currentUri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}
