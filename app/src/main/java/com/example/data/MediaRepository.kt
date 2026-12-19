package com.example.data

import android.net.Uri
import com.example.data.local.FolderSourceEntity
import com.example.data.local.MediaDao
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistMediaCrossRef
import com.example.data.local.PlaylistWithSummary
import com.example.data.scanner.LocalMediaScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class MediaRepository(
    private val mediaDao: MediaDao,
    private val scanner: LocalMediaScanner
) {
    val allMedia: Flow<List<MediaItemEntity>> = mediaDao.observeAllMedia()
    val allMusic: Flow<List<MediaItemEntity>> = mediaDao.observeMediaByType(MediaType.AUDIO)
    val allVideos: Flow<List<MediaItemEntity>> = mediaDao.observeMediaByType(MediaType.VIDEO)
    val favorites: Flow<List<MediaItemEntity>> = mediaDao.observeFavorites()
    val recentlyPlayed: Flow<List<MediaItemEntity>> = mediaDao.observeRecentlyPlayed()
    val folders: Flow<List<FolderSourceEntity>> = mediaDao.observeFolders()
    val playlists: Flow<List<PlaylistWithSummary>> = mediaDao.observePlaylistsWithSummary()

    fun observePlaylistItems(playlistId: Long): Flow<List<MediaItemEntity>> =
        mediaDao.observePlaylistItems(playlistId)

    suspend fun getMediaByUri(uri: String): MediaItemEntity? = mediaDao.getMediaByUri(uri)

    suspend fun importFolder(
        treeUri: Uri,
        onProgress: (Int) -> Unit = {}
    ): Pair<String, Int> {
        val result = scanner.scanFolderTree(treeUri, onProgress)
        if (result.items.isNotEmpty()) {
            mediaDao.upsertPreservingUserState(result.items)
        }
        mediaDao.upsertFolder(
            FolderSourceEntity(
                treeUri = treeUri.toString(),
                displayName = result.folderName,
                itemCount = result.items.size,
                lastScannedAt = System.currentTimeMillis()
            )
        )
        return result.folderName to result.items.size
    }

    suspend fun rescanAllFolders(onProgress: (Int) -> Unit = {}): Int {
        val sources = mediaDao.getAllFoldersSnapshot()
        var total = 0
        for (source in sources) {
            val (_, count) = importFolder(Uri.parse(source.treeUri)) { current ->
                onProgress(total + current)
            }
            total += count
        }
        return total
    }

    suspend fun importFiles(
        uris: List<Uri>,
        forcedType: MediaType? = null,
        onProgress: (Int) -> Unit = {}
    ): Int {
        val items = scanner.scanSingleUris(uris, forcedType, onProgress)
        if (items.isNotEmpty()) {
            mediaDao.upsertPreservingUserState(items)
        }
        return items.size
    }

    suspend fun removeFolder(treeUri: String) {
        mediaDao.deleteMediaByFolder(treeUri)
        mediaDao.deleteFolder(treeUri)
    }

    suspend fun removeMediaItem(uri: String) {
        mediaDao.deleteMediaByUri(uri)
    }

    suspend fun pruneInaccessibleMedia(): Int = withContext(Dispatchers.IO) {
        val all = mediaDao.getAllMediaSnapshot()
        val broken = all.filterNot { scanner.isUriAccessible(it.uri) }.map { it.uri }
        if (broken.isNotEmpty()) {
            mediaDao.deleteMediaByUris(broken)
        }
        broken.size
    }

    fun isUriAccessible(uri: String): Boolean = scanner.isUriAccessible(uri)

    suspend fun toggleFavorite(item: MediaItemEntity) {
        mediaDao.setFavorite(item.uri, !item.isFavorite)
    }

    suspend fun setFavorite(uri: String, isFavorite: Boolean) {
        mediaDao.setFavorite(uri, isFavorite)
    }

    suspend fun updatePlaybackProgress(uri: String, positionMs: Long) {
        mediaDao.updatePlaybackProgress(
            uri = uri,
            positionMs = positionMs.coerceAtLeast(0L),
            playedAt = System.currentTimeMillis()
        )
    }

    suspend fun createPlaylist(name: String): Long {
        return mediaDao.insertPlaylist(PlaylistEntity(name = name.trim()))
    }

    suspend fun renamePlaylist(playlistId: Long, name: String) {
        mediaDao.renamePlaylist(playlistId, name.trim())
    }

    suspend fun deletePlaylist(playlistId: Long) {
        mediaDao.deletePlaylist(playlistId)
    }

    suspend fun addMediaToPlaylist(playlistId: Long, mediaUri: String) {
        val order = mediaDao.getNextPlaylistSortOrder(playlistId)
        mediaDao.addMediaToPlaylist(
            PlaylistMediaCrossRef(
                playlistId = playlistId,
                mediaUri = mediaUri,
                sortOrder = order
            )
        )
    }

    suspend fun removeMediaFromPlaylist(playlistId: Long, mediaUri: String) {
        mediaDao.removeMediaFromPlaylist(playlistId, mediaUri)
    }

    suspend fun autoScanOnStartup(): Int {
        var total = 0
        val mediaStoreItems = scanner.scanAccessibleMediaStore()
        if (mediaStoreItems.isNotEmpty()) {
            mediaDao.upsertPreservingUserState(mediaStoreItems)
            total += mediaStoreItems.size
        }
        total += rescanAllFolders()
        return total
    }

    suspend fun updateLyrics(mediaUri: String, lyricsText: String?) {
        mediaDao.updateLyrics(mediaUri, lyricsText)
    }

    suspend fun updateThumbnailPath(mediaUri: String, thumbnailPath: String?) {
        mediaDao.updateThumbnailPath(mediaUri, thumbnailPath)
    }

    suspend fun importLyricsFile(mediaUri: String, lrcUri: Uri): Boolean {
        val text = scanner.readTextUri(lrcUri) ?: return false
        mediaDao.updateLyrics(mediaUri, text)
        return true
    }
}
