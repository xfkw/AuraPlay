package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MediaType {
    AUDIO,
    VIDEO
}

@Entity(
    tableName = "media_items",
    indices = [
        Index(value = ["mediaType"]),
        Index(value = ["folderTreeUri"]),
        Index(value = ["lastPlayedAt"])
    ]
)
data class MediaItemEntity(
    @PrimaryKey val uri: String,
    val mediaType: MediaType,
    val title: String,
    val artist: String,
    val album: String,
    val folderName: String,
    val folderTreeUri: String?,
    val durationMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val mimeType: String = "",
    val thumbnailPath: String? = null,
    val lyricsText: String? = null,
    val isFavorite: Boolean = false,
    val lastPositionMs: Long = 0L,
    val lastPlayedAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "folder_sources")
data class FolderSourceEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val itemCount: Int = 0,
    val lastScannedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_media_cross_ref",
    primaryKeys = ["playlistId", "mediaUri"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MediaItemEntity::class,
            parentColumns = ["uri"],
            childColumns = ["mediaUri"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["mediaUri"])]
)
data class PlaylistMediaCrossRef(
    val playlistId: Long,
    val mediaUri: String,
    val sortOrder: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

data class PlaylistWithSummary(
    @Embedded val playlist: PlaylistEntity,
    @ColumnInfo(name = "itemCount") val itemCount: Int,
    @ColumnInfo(name = "coverPath") val coverPath: String?
)

enum class NetworkProtocol {
    WEBDAV,
    SMB,
    SUBSONIC,
    JELLYFIN
}

@Entity(tableName = "network_servers")
data class NetworkServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val protocol: NetworkProtocol,
    val hostOrUrl: String,
    val port: Int = 445,
    val shareName: String = "",
    val basePath: String = "",
    val domain: String = "",
    val username: String = "",
    val encryptedPassword: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

enum class ThirdPartySourceType(val label: String) {
    JSON_API("JSON 音源接口"),
    LX_MANIFEST("LX 声明式协议"),
    MUSICFREE_PLUGIN("MusicFree 声明式协议"),
    MOEKOE_PLUGIN("MoeKoe 清单插件"),
    M3U_PLAYLIST("M3U / M3U8 歌单"),
    DIRECT_STREAM("在线电台 / 直链")
}

@Entity(tableName = "custom_audio_sources")
data class CustomAudioSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sourceType: ThirdPartySourceType,
    val endpointUrl: String,
    val playUrlTemplate: String = "",
    val lyricUrlTemplate: String = "",
    val sourceVersion: String = "",
    val headerName: String = "",
    val encryptedHeaderValue: String = "",
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "installed_plugins")
data class InstalledPluginEntity(
    @PrimaryKey val pluginId: String,
    val name: String,
    val version: String,
    val minVersion: String = "",
    val protocolType: String, // "LX_MANIFEST", "MUSICFREE_MANIFEST", or "MOEKOE_MANIFEST"
    val description: String = "",
    val manifestUrl: String = "",
    val registeredSourceCount: Int = 0,
    val isEnabled: Boolean = true,
    val installedAt: Long = System.currentTimeMillis()
)

