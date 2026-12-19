package com.example.data.scanner

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class ScanResult(
    val items: List<MediaItemEntity>,
    val folderName: String
)

class LocalMediaScanner(private val context: Context) {

    private val audioExtensions = setOf(
        "mp3", "flac", "aac", "m4a", "wav", "ogg", "opus", "wma", "amr", "aiff", "alac"
    )
    private val videoExtensions = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "ts", "flv", "wmv"
    )

    private val thumbnailDir: File by lazy {
        File(context.filesDir, "media_thumbnails").apply { mkdirs() }
    }

    fun takePersistableReadPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    suspend fun scanFolderTree(
        treeUri: Uri,
        onProgress: (scannedCount: Int) -> Unit = {}
    ): ScanResult = withContext(Dispatchers.IO) {
        takePersistableReadPermission(treeUri)
        val root = DocumentFile.fromTreeUri(context, treeUri)
        val rootName = root?.name?.takeIf { it.isNotBlank() } ?: "本地文件夹"
        if (root == null || !root.exists()) {
            return@withContext ScanResult(emptyList(), rootName)
        }

        val collected = mutableListOf<MediaItemEntity>()
        traverseDirectory(
            directory = root,
            folderName = rootName,
            treeUriString = treeUri.toString(),
            depth = 0,
            collected = collected,
            onProgress = onProgress
        )
        ScanResult(collected, rootName)
    }

    private fun traverseDirectory(
        directory: DocumentFile,
        folderName: String,
        treeUriString: String,
        depth: Int,
        collected: MutableList<MediaItemEntity>,
        onProgress: (Int) -> Unit
    ) {
        if (depth > 8) return
        val children = runCatching { directory.listFiles() }.getOrDefault(emptyArray())
        val lrcMap = children
            .filter { it.isFile && it.name?.lowercase()?.endsWith(".lrc") == true }
            .associateBy { it.name!!.substringBeforeLast('.').lowercase() }

        for (child in children) {
            if (child.isDirectory) {
                val subName = child.name?.takeIf { it.isNotBlank() } ?: folderName
                traverseDirectory(child, subName, treeUriString, depth + 1, collected, onProgress)
            } else if (child.isFile) {
                val fileName = child.name ?: continue
                val mime = child.type ?: ""
                val mediaType = resolveMediaType(mime, fileName) ?: continue
                val baseKey = fileName.substringBeforeLast('.').lowercase()
                val sidecarLyrics = lrcMap[baseKey]?.let { readTextUri(it.uri) }
                val entity = extractMetadata(
                    uri = child.uri,
                    mediaType = mediaType,
                    fallbackName = fileName,
                    folderName = folderName,
                    folderTreeUri = treeUriString,
                    sizeBytes = child.length().coerceAtLeast(0L),
                    mimeType = mime,
                    lyricsText = sidecarLyrics
                )
                collected.add(entity)
                onProgress(collected.size)
            }
        }
    }

    fun readTextUri(uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText().take(65_536)
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    /**
     * Automatically discovers zero-permission accessible MediaStore audio & video items
     * (e.g. app-created MP3s/ringtones and any readable MediaStore entries) on startup.
     */
    suspend fun scanAccessibleMediaStore(): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val discovered = mutableListOf<MediaItemEntity>()
        val audioUri = android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val audioProj = arrayOf(
            android.provider.MediaStore.Audio.Media._ID,
            android.provider.MediaStore.Audio.Media.DISPLAY_NAME,
            android.provider.MediaStore.Audio.Media.TITLE,
            android.provider.MediaStore.Audio.Media.ARTIST,
            android.provider.MediaStore.Audio.Media.ALBUM,
            android.provider.MediaStore.Audio.Media.DURATION,
            android.provider.MediaStore.Audio.Media.SIZE,
            android.provider.MediaStore.Audio.Media.MIME_TYPE
        )
        runCatching {
            context.contentResolver.query(audioUri, audioProj, null, null, null)?.use { c ->
                val idCol = c.getColumnIndex(android.provider.MediaStore.Audio.Media._ID)
                val nameCol = c.getColumnIndex(android.provider.MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = c.getColumnIndex(android.provider.MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndex(android.provider.MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndex(android.provider.MediaStore.Audio.Media.ALBUM)
                val durCol = c.getColumnIndex(android.provider.MediaStore.Audio.Media.DURATION)
                val sizeCol = c.getColumnIndex(android.provider.MediaStore.Audio.Media.SIZE)
                val mimeCol = c.getColumnIndex(android.provider.MediaStore.Audio.Media.MIME_TYPE)
                while (c.moveToNext()) {
                    val id = if (idCol >= 0) c.getLong(idCol) else continue
                    val itemUri = android.content.ContentUris.withAppendedId(audioUri, id)
                    val displayName = if (nameCol >= 0) c.getString(nameCol).orEmpty() else "音频"
                    val title = (if (titleCol >= 0) c.getString(titleCol) else null)
                        ?.takeIf { it.isNotBlank() } ?: displayName.substringBeforeLast('.')
                    val artist = (if (artistCol >= 0) c.getString(artistCol) else null)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "本地音频"
                    val album = (if (albumCol >= 0) c.getString(albumCol) else null)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "本地音乐"
                    val dur = if (durCol >= 0) c.getLong(durCol).coerceAtLeast(0L) else 0L
                    val size = if (sizeCol >= 0) c.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val mime = if (mimeCol >= 0) c.getString(mimeCol).orEmpty() else ""
                    discovered.add(
                        MediaItemEntity(
                            uri = itemUri.toString(),
                            mediaType = MediaType.AUDIO,
                            title = title,
                            artist = artist,
                            album = album,
                            folderName = "本机音乐库",
                            folderTreeUri = null,
                            durationMs = dur,
                            sizeBytes = size,
                            mimeType = mime
                        )
                    )
                }
            }
        }

        val videoUri = android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val videoProj = arrayOf(
            android.provider.MediaStore.Video.Media._ID,
            android.provider.MediaStore.Video.Media.DISPLAY_NAME,
            android.provider.MediaStore.Video.Media.TITLE,
            android.provider.MediaStore.Video.Media.DURATION,
            android.provider.MediaStore.Video.Media.WIDTH,
            android.provider.MediaStore.Video.Media.HEIGHT,
            android.provider.MediaStore.Video.Media.SIZE,
            android.provider.MediaStore.Video.Media.MIME_TYPE
        )
        runCatching {
            context.contentResolver.query(videoUri, videoProj, null, null, null)?.use { c ->
                val idCol = c.getColumnIndex(android.provider.MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.TITLE)
                val durCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.DURATION)
                val wCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.WIDTH)
                val hCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.HEIGHT)
                val sizeCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.SIZE)
                val mimeCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.MIME_TYPE)
                while (c.moveToNext()) {
                    val id = if (idCol >= 0) c.getLong(idCol) else continue
                    val itemUri = android.content.ContentUris.withAppendedId(videoUri, id)
                    val displayName = if (nameCol >= 0) c.getString(nameCol).orEmpty() else "视频"
                    val title = (if (titleCol >= 0) c.getString(titleCol) else null)
                        ?.takeIf { it.isNotBlank() } ?: displayName.substringBeforeLast('.')
                    discovered.add(
                        MediaItemEntity(
                            uri = itemUri.toString(),
                            mediaType = MediaType.VIDEO,
                            title = title,
                            artist = "本机视频库",
                            album = "本地视频",
                            folderName = "本机视频库",
                            folderTreeUri = null,
                            durationMs = if (durCol >= 0) c.getLong(durCol).coerceAtLeast(0L) else 0L,
                            width = if (wCol >= 0) c.getInt(wCol).coerceAtLeast(0) else 0,
                            height = if (hCol >= 0) c.getInt(hCol).coerceAtLeast(0) else 0,
                            sizeBytes = if (sizeCol >= 0) c.getLong(sizeCol).coerceAtLeast(0L) else 0L,
                            mimeType = if (mimeCol >= 0) c.getString(mimeCol).orEmpty() else ""
                        )
                    )
                }
            }
        }
        discovered
    }

    suspend fun scanSingleUris(
        uris: List<Uri>,
        forcedType: MediaType? = null,
        onProgress: (Int) -> Unit = {}
    ): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val result = mutableListOf<MediaItemEntity>()
        uris.forEachIndexed { idx, uri ->
            takePersistableReadPermission(uri)
            val (displayName, sizeBytes) = queryFileNameAndSize(uri)
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            val mediaType = forcedType ?: resolveMediaType(mime, displayName) ?: return@forEachIndexed
            val entity = extractMetadata(
                uri = uri,
                mediaType = mediaType,
                fallbackName = displayName,
                folderName = if (mediaType == MediaType.VIDEO) "导入视频" else "导入音乐",
                folderTreeUri = null,
                sizeBytes = sizeBytes,
                mimeType = mime,
                lyricsText = null
            )
            result.add(entity)
            onProgress(idx + 1)
        }
        result
    }

    fun isUriAccessible(uriString: String): Boolean {
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun resolveMediaType(mime: String, fileName: String): MediaType? {
        val lowerMime = mime.lowercase()
        if (lowerMime.startsWith("audio/")) return MediaType.AUDIO
        if (lowerMime.startsWith("video/")) return MediaType.VIDEO
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            ext in audioExtensions -> MediaType.AUDIO
            ext in videoExtensions -> MediaType.VIDEO
            else -> null
        }
    }

    private fun queryFileNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "未命名媒体"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        return name to size
    }

    private fun extractMetadata(
        uri: Uri,
        mediaType: MediaType,
        fallbackName: String,
        folderName: String,
        folderTreeUri: String?,
        sizeBytes: Long,
        mimeType: String,
        lyricsText: String? = null
    ): MediaItemEntity {
        val cleanFileTitle = fallbackName.substringBeforeLast('.').ifBlank { fallbackName }
        var title = cleanFileTitle
        var artist = if (mediaType == MediaType.AUDIO) "本地音频" else folderName
        var album = if (mediaType == MediaType.AUDIO) folderName else "本地视频"
        var durationMs = 0L
        var width = 0
        var height = 0
        var thumbPath: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            if (!metaTitle.isNullOrBlank()) title = metaTitle.trim()

            val metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            if (!metaArtist.isNullOrBlank()) artist = metaArtist.trim()

            val metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            if (!metaAlbum.isNullOrBlank()) album = metaAlbum.trim()

            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L

            if (mediaType == MediaType.VIDEO) {
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
                val frameTimeUs = if (durationMs > 3_000L) 2_000_000L else (durationMs * 500L)
                val frame = runCatching {
                    retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
                if (frame != null) {
                    thumbPath = saveScaledThumbnail(uri.toString(), frame)
                    frame.recycle()
                }
            } else {
                val picBytes = runCatching { retriever.embeddedPicture }.getOrNull()
                if (picBytes != null && picBytes.isNotEmpty()) {
                    val bmp = BitmapFactory.decodeByteArray(picBytes, 0, picBytes.size)
                    if (bmp != null) {
                        thumbPath = saveScaledThumbnail(uri.toString(), bmp)
                        bmp.recycle()
                    }
                }
            }
        } catch (_: Throwable) {
            // Gracefully fall back to filename metadata
        } finally {
            runCatching { retriever.release() }
        }

        return MediaItemEntity(
            uri = uri.toString(),
            mediaType = mediaType,
            title = title,
            artist = artist,
            album = album,
            folderName = folderName,
            folderTreeUri = folderTreeUri,
            durationMs = durationMs,
            width = width,
            height = height,
            sizeBytes = sizeBytes,
            mimeType = mimeType,
            thumbnailPath = thumbPath,
            lyricsText = lyricsText
        )
    }

    private fun saveScaledThumbnail(key: String, source: Bitmap): String? {
        return runCatching {
            val hash = sha256Short(key)
            val outFile = File(thumbnailDir, "$hash.jpg")
            val maxDim = 480
            val scale = minOf(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height, 1f)
            val targetW = (source.width * scale).toInt().coerceAtLeast(1)
            val targetH = (source.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            } else {
                source
            }
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 84, fos)
            }
            if (scaled !== source) scaled.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    private fun sha256Short(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }
}
