package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items ORDER BY addedAt DESC")
    fun observeAllMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = :type ORDER BY addedAt DESC")
    fun observeMediaByType(type: MediaType): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE isFavorite = 1 ORDER BY lastPlayedAt DESC, addedAt DESC")
    fun observeFavorites(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 12")
    fun observeRecentlyPlayed(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE uri = :uri LIMIT 1")
    suspend fun getMediaByUri(uri: String): MediaItemEntity?

    @Query("SELECT * FROM media_items")
    suspend fun getAllMediaSnapshot(): List<MediaItemEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMediaIgnore(items: List<MediaItemEntity>): List<Long>

    @Query(
        """
        UPDATE media_items SET
            title = :title,
            artist = :artist,
            album = :album,
            folderName = :folderName,
            folderTreeUri = COALESCE(:folderTreeUri, folderTreeUri),
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            width = CASE WHEN :width > 0 THEN :width ELSE width END,
            height = CASE WHEN :height > 0 THEN :height ELSE height END,
            sizeBytes = CASE WHEN :sizeBytes > 0 THEN :sizeBytes ELSE sizeBytes END,
            mimeType = CASE WHEN :mimeType != '' THEN :mimeType ELSE mimeType END,
            thumbnailPath = COALESCE(:thumbnailPath, thumbnailPath)
        WHERE uri = :uri
        """
    )
    suspend fun refreshMetadata(
        uri: String,
        title: String,
        artist: String,
        album: String,
        folderName: String,
        folderTreeUri: String?,
        durationMs: Long,
        width: Int,
        height: Int,
        sizeBytes: Long,
        mimeType: String,
        thumbnailPath: String?
    )

    @Transaction
    suspend fun upsertPreservingUserState(items: List<MediaItemEntity>) {
        if (items.isEmpty()) return
        val results = insertMediaIgnore(items)
        items.forEachIndexed { index, item ->
            if (results[index] == -1L) {
                refreshMetadata(
                    uri = item.uri,
                    title = item.title,
                    artist = item.artist,
                    album = item.album,
                    folderName = item.folderName,
                    folderTreeUri = item.folderTreeUri,
                    durationMs = item.durationMs,
                    width = item.width,
                    height = item.height,
                    sizeBytes = item.sizeBytes,
                    mimeType = item.mimeType,
                    thumbnailPath = item.thumbnailPath
                )
            }
        }
    }

    @Query("UPDATE media_items SET isFavorite = :isFavorite WHERE uri = :uri")
    suspend fun setFavorite(uri: String, isFavorite: Boolean)

    @Query("UPDATE media_items SET lyricsText = :lyrics WHERE uri = :uri")
    suspend fun updateLyrics(uri: String, lyrics: String?)

    @Query("UPDATE media_items SET thumbnailPath = :thumbnailPath WHERE uri = :uri")
    suspend fun updateThumbnailPath(uri: String, thumbnailPath: String?)

    @Query("UPDATE media_items SET lastPositionMs = :positionMs, lastPlayedAt = :playedAt WHERE uri = :uri")
    suspend fun updatePlaybackProgress(uri: String, positionMs: Long, playedAt: Long)

    @Query("DELETE FROM media_items WHERE uri = :uri")
    suspend fun deleteMediaByUri(uri: String)

    @Query("DELETE FROM media_items WHERE uri IN (:uris)")
    suspend fun deleteMediaByUris(uris: List<String>)

    @Query("DELETE FROM media_items WHERE folderTreeUri = :treeUri")
    suspend fun deleteMediaByFolder(treeUri: String)

    // Folder sources
    @Query("SELECT * FROM folder_sources ORDER BY lastScannedAt DESC")
    fun observeFolders(): Flow<List<FolderSourceEntity>>

    @Query("SELECT * FROM folder_sources")
    suspend fun getAllFoldersSnapshot(): List<FolderSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: FolderSourceEntity)

    @Query("DELETE FROM folder_sources WHERE treeUri = :treeUri")
    suspend fun deleteFolder(treeUri: String)

    // Playlists
    @Query(
        """
        SELECT p.*,
               COUNT(c.mediaUri) AS itemCount,
               (SELECT m.thumbnailPath FROM playlist_media_cross_ref c2
                INNER JOIN media_items m ON m.uri = c2.mediaUri
                WHERE c2.playlistId = p.id AND m.thumbnailPath IS NOT NULL
                ORDER BY c2.sortOrder ASC, c2.addedAt DESC LIMIT 1) AS coverPath
        FROM playlists p
        LEFT JOIN playlist_media_cross_ref c ON p.id = c.playlistId
        GROUP BY p.id
        ORDER BY p.createdAt DESC
        """
    )
    fun observePlaylistsWithSummary(): Flow<List<PlaylistWithSummary>>

    @Query(
        """
        SELECT m.* FROM media_items m
        INNER JOIN playlist_media_cross_ref c ON m.uri = c.mediaUri
        WHERE c.playlistId = :playlistId
        ORDER BY c.sortOrder ASC, c.addedAt DESC
        """
    )
    fun observePlaylistItems(playlistId: Long): Flow<List<MediaItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMediaToPlaylist(crossRef: PlaylistMediaCrossRef)

    @Query("DELETE FROM playlist_media_cross_ref WHERE playlistId = :playlistId AND mediaUri = :mediaUri")
    suspend fun removeMediaFromPlaylist(playlistId: Long, mediaUri: String)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM playlist_media_cross_ref WHERE playlistId = :playlistId")
    suspend fun getNextPlaylistSortOrder(playlistId: Long): Int

    // Network servers (WebDAV & SMB)
    @Query("SELECT * FROM network_servers ORDER BY createdAt DESC")
    fun observeNetworkServers(): Flow<List<NetworkServerEntity>>

    @Query("SELECT * FROM network_servers WHERE id = :id LIMIT 1")
    suspend fun getNetworkServerById(id: Long): NetworkServerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNetworkServer(server: NetworkServerEntity): Long

    @Query("DELETE FROM network_servers WHERE id = :id")
    suspend fun deleteNetworkServer(id: Long)

    // Third-party custom audio sources
    @Query("SELECT * FROM custom_audio_sources ORDER BY isBuiltIn DESC, createdAt DESC")
    fun observeCustomAudioSources(): Flow<List<CustomAudioSourceEntity>>

    @Query("SELECT COUNT(*) FROM custom_audio_sources")
    suspend fun countCustomAudioSources(): Int

    @Query("SELECT * FROM custom_audio_sources WHERE id = :id LIMIT 1")
    suspend fun getCustomAudioSourceById(id: Long): CustomAudioSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomAudioSource(source: CustomAudioSourceEntity): Long

    @Query("DELETE FROM custom_audio_sources WHERE id = :id")
    suspend fun deleteCustomAudioSource(id: Long)

    // Installed declarative plugins (LX-style & MoeKoe manifest.json)
    @Query("SELECT * FROM installed_plugins ORDER BY installedAt DESC")
    fun observeInstalledPlugins(): Flow<List<InstalledPluginEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstalledPlugin(plugin: InstalledPluginEntity)

    @Query("UPDATE installed_plugins SET isEnabled = :enabled WHERE pluginId = :pluginId")
    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean)

    @Query("DELETE FROM installed_plugins WHERE pluginId = :pluginId")
    suspend fun deleteInstalledPlugin(pluginId: String)
}
