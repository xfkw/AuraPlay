package com.example.data.network

import android.net.Uri
import android.util.Xml
import com.example.data.local.MediaType
import com.example.data.local.NetworkProtocol
import com.example.data.local.NetworkServerEntity
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class RemoteEntry(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val mediaType: MediaType?,
    val sizeBytes: Long = 0L,
    val serverId: Long,
    val protocol: NetworkProtocol,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long = 0L,
    val coverUrl: String? = null
)

object RemoteMediaFilter {
    private val audioExtensions = setOf(
        "mp3", "flac", "aac", "m4a", "wav", "ogg", "opus", "wma", "amr", "aiff", "alac"
    )
    private val videoExtensions = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "ts", "flv", "wmv"
    )

    fun resolveMediaType(mime: String, name: String): MediaType? {
        val m = mime.lowercase()
        if (m.startsWith("audio/")) return MediaType.AUDIO
        if (m.startsWith("video/")) return MediaType.VIDEO
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            ext in audioExtensions -> MediaType.AUDIO
            ext in videoExtensions -> MediaType.VIDEO
            else -> null
        }
    }

    fun sanitizeRelativePath(raw: String): String {
        val segments = raw.replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
        return segments.joinToString("/")
    }
}

class WebDavClient(
    private val okHttpClient: OkHttpClient
) {
    private val propfindBody = """
        <?xml version="1.0" encoding="utf-8" ?>
        <D:propfind xmlns:D="DAV:">
          <D:prop>
            <D:displayname/>
            <D:resourcetype/>
            <D:getcontentlength/>
            <D:getcontenttype/>
          </D:prop>
        </D:propfind>
    """.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType())

    fun buildTargetUrl(server: NetworkServerEntity, relativePath: String): String {
        val base = server.hostOrUrl.trim().trimEnd('/')
        require(base.startsWith("http://", ignoreCase = true) || base.startsWith("https://", ignoreCase = true)) {
            "WebDAV 地址必须以 http:// 或 https:// 开头"
        }
        val cleanBasePath = RemoteMediaFilter.sanitizeRelativePath(server.basePath)
        val cleanRel = RemoteMediaFilter.sanitizeRelativePath(relativePath)
        val combined = listOf(cleanBasePath, cleanRel).filter { it.isNotEmpty() }.joinToString("/")
        if (combined.isEmpty()) return "$base/"
        val encoded = combined.split("/").joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
        return "$base/$encoded"
    }

    fun buildAuthHeader(username: String, password: String): String? {
        if (username.isBlank() && password.isBlank()) return null
        return Credentials.basic(username, password)
    }

    suspend fun listDirectory(
        server: NetworkServerEntity,
        password: String,
        relativePath: String
    ): List<RemoteEntry> = withContext(Dispatchers.IO) {
        val url = buildTargetUrl(server, relativePath).let { if (it.endsWith("/")) it else "$it/" }
        val reqBuilder = Request.Builder()
            .url(url)
            .method("PROPFIND", propfindBody)
            .header("Depth", "1")
            .header("Accept", "application/xml, text/xml")

        buildAuthHeader(server.username, password)?.let {
            reqBuilder.header("Authorization", it)
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (response.code !in 200..299 && response.code != 207) {
                throw IllegalStateException("WebDAV 请求失败 (HTTP ${response.code})")
            }
            val xmlText = response.body?.string().orEmpty()
            parseMultiStatus(xmlText, url, server, relativePath)
        }
    }

    private fun parseMultiStatus(
        xmlText: String,
        requestedUrl: String,
        server: NetworkServerEntity,
        currentRelPath: String
    ): List<RemoteEntry> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(StringReader(xmlText))

        val requestedPathNorm = runCatching {
            URLDecoder.decode(URI(requestedUrl).rawPath.orEmpty(), "UTF-8").trimEnd('/')
        }.getOrDefault("")

        val results = mutableListOf<RemoteEntry>()
        var inResponse = false
        var href = ""
        var displayName = ""
        var isCollection = false
        var contentLength = 0L
        var contentType = ""
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name?.lowercase().orEmpty()
                    currentTag = name
                    when (name) {
                        "response" -> {
                            inResponse = true
                            href = ""
                            displayName = ""
                            isCollection = false
                            contentLength = 0L
                            contentType = ""
                        }
                        "collection" -> if (inResponse) isCollection = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inResponse) {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "href" -> href += text
                                "displayname" -> displayName += text
                                "getcontentlength" -> contentLength = text.toLongOrNull() ?: 0L
                                "getcontenttype" -> contentType += text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name?.lowercase().orEmpty()
                    if (name == "response" && inResponse) {
                        inResponse = false
                        val decodedPath = runCatching {
                            val raw = if (href.startsWith("http://") || href.startsWith("https://")) {
                                URI(href).rawPath.orEmpty()
                            } else {
                                href
                            }
                            URLDecoder.decode(raw, "UTF-8")
                        }.getOrDefault(href)

                        val normPath = decodedPath.trimEnd('/')
                        if (normPath.isNotEmpty() && normPath != requestedPathNorm) {
                            val itemName = displayName.ifBlank {
                                normPath.substringAfterLast('/')
                            }.trim()
                            if (itemName.isNotEmpty()) {
                                val nextRel = listOf(
                                    RemoteMediaFilter.sanitizeRelativePath(currentRelPath),
                                    itemName
                                ).filter { it.isNotEmpty() }.joinToString("/")

                                if (isCollection || href.endsWith("/")) {
                                    results.add(
                                        RemoteEntry(
                                            name = itemName,
                                            relativePath = nextRel,
                                            isDirectory = true,
                                            mediaType = null,
                                            sizeBytes = 0L,
                                            serverId = server.id,
                                            protocol = NetworkProtocol.WEBDAV
                                        )
                                    )
                                } else {
                                    val mType = RemoteMediaFilter.resolveMediaType(contentType, itemName)
                                    if (mType != null) {
                                        results.add(
                                            RemoteEntry(
                                                name = itemName,
                                                relativePath = nextRel,
                                                isDirectory = false,
                                                mediaType = mType,
                                                sizeBytes = contentLength,
                                                serverId = server.id,
                                                protocol = NetworkProtocol.WEBDAV
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }

        return results.sortedWith(
            compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() }
        )
    }
}

class SmbClient {
    fun createClient(): SMBClient {
        val config = SmbConfig.builder()
            .withTimeout(12, TimeUnit.SECONDS)
            .withSoTimeout(15, TimeUnit.SECONDS)
            .build()
        return SMBClient(config)
    }

    fun buildAuthContext(server: NetworkServerEntity, password: String): AuthenticationContext {
        return if (server.username.isBlank()) {
            AuthenticationContext.anonymous()
        } else {
            AuthenticationContext(server.username, password.toCharArray(), server.domain.ifBlank { null })
        }
    }

    fun resolveSmbPath(server: NetworkServerEntity, relativePath: String): String {
        val combined = listOf(
            RemoteMediaFilter.sanitizeRelativePath(server.basePath),
            RemoteMediaFilter.sanitizeRelativePath(relativePath)
        ).filter { it.isNotEmpty() }.joinToString("\\")
        return combined
    }

    suspend fun listDirectory(
        server: NetworkServerEntity,
        password: String,
        relativePath: String
    ): List<RemoteEntry> = withContext(Dispatchers.IO) {
        val host = server.hostOrUrl.trim()
        require(host.isNotEmpty()) { "请输入 SMB 主机 IP 或域名" }
        val shareName = server.shareName.trim().trim('\\', '/')
        require(shareName.isNotEmpty()) { "请输入 SMB 共享目录名 (Share Name)" }

        val client = createClient()
        try {
            client.connect(host, server.port.coerceIn(1, 65535)).use { connection ->
                val session = connection.authenticate(buildAuthContext(server, password))
                session.use { s ->
                    val share = s.connectShare(shareName) as? DiskShare
                        ?: throw IllegalStateException("共享目录「$shareName」不是有效的磁盘共享")
                    share.use { diskShare ->
                        val dirPath = resolveSmbPath(server, relativePath)
                        val entries = mutableListOf<RemoteEntry>()
                        for (info in diskShare.list(dirPath)) {
                            val name = info.fileName ?: continue
                            if (name == "." || name == "..") continue
                            val isDir = EnumWithValue.EnumUtils.isSet(
                                info.fileAttributes,
                                FileAttributes.FILE_ATTRIBUTE_DIRECTORY
                            )
                            val nextRel = listOf(
                                RemoteMediaFilter.sanitizeRelativePath(relativePath),
                                name
                            ).filter { it.isNotEmpty() }.joinToString("/")

                            if (isDir) {
                                entries.add(
                                    RemoteEntry(
                                        name = name,
                                        relativePath = nextRel,
                                        isDirectory = true,
                                        mediaType = null,
                                        sizeBytes = 0L,
                                        serverId = server.id,
                                        protocol = NetworkProtocol.SMB
                                    )
                                )
                            } else {
                                val mType = RemoteMediaFilter.resolveMediaType("", name)
                                if (mType != null) {
                                    entries.add(
                                        RemoteEntry(
                                            name = name,
                                            relativePath = nextRel,
                                            isDirectory = false,
                                            mediaType = mType,
                                            sizeBytes = info.endOfFile,
                                            serverId = server.id,
                                            protocol = NetworkProtocol.SMB
                                        )
                                    )
                                }
                            }
                        }
                        entries.sortedWith(
                            compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() }
                        )
                    }
                }
            }
        } finally {
            runCatching { client.close() }
        }
    }
}

object RemoteStreamUri {
    const val SCHEME_WEBDAV = "auradav"
    const val SCHEME_SMB = "aurasmb"
    const val SCHEME_SUBSONIC = "aurasubsonic"
    const val SCHEME_JELLYFIN = "aurajellyfin"

    fun build(serverId: Long, protocol: NetworkProtocol, relativePath: String): String {
        val scheme = when (protocol) {
            NetworkProtocol.WEBDAV -> SCHEME_WEBDAV
            NetworkProtocol.SMB -> SCHEME_SMB
            NetworkProtocol.SUBSONIC -> SCHEME_SUBSONIC
            NetworkProtocol.JELLYFIN -> SCHEME_JELLYFIN
        }
        return Uri.Builder()
            .scheme(scheme)
            .authority(serverId.toString())
            .appendQueryParameter("path", RemoteMediaFilter.sanitizeRelativePath(relativePath))
            .build()
            .toString()
    }

    fun parse(uri: Uri): Pair<Long, String>? {
        val id = uri.authority?.toLongOrNull() ?: return null
        val path = RemoteMediaFilter.sanitizeRelativePath(uri.getQueryParameter("path").orEmpty())
        return id to path
    }
}
