package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class MediaTypeConverters {
    @TypeConverter
    fun fromMediaType(type: MediaType): String = type.name

    @TypeConverter
    fun toMediaType(value: String): MediaType = runCatching { MediaType.valueOf(value) }.getOrDefault(MediaType.AUDIO)

    @TypeConverter
    fun fromNetworkProtocol(protocol: NetworkProtocol): String = protocol.name

    @TypeConverter
    fun toNetworkProtocol(value: String): NetworkProtocol =
        runCatching { NetworkProtocol.valueOf(value) }.getOrDefault(NetworkProtocol.WEBDAV)

    @TypeConverter
    fun fromThirdPartySourceType(type: ThirdPartySourceType): String = type.name

    @TypeConverter
    fun toThirdPartySourceType(value: String): ThirdPartySourceType =
        runCatching { ThirdPartySourceType.valueOf(value) }.getOrDefault(ThirdPartySourceType.JSON_API)
}

@Database(
    entities = [
        MediaItemEntity::class,
        FolderSourceEntity::class,
        PlaylistEntity::class,
        PlaylistMediaCrossRef::class,
        NetworkServerEntity::class,
        CustomAudioSourceEntity::class,
        InstalledPluginEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(MediaTypeConverters::class)
abstract class AuraDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao

    companion object {
        @Volatile
        private var INSTANCE: AuraDatabase? = null

        fun getInstance(context: Context): AuraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AuraDatabase::class.java,
                    "auraplay_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
