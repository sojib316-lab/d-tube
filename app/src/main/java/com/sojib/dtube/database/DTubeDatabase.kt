package com.sojib.dtube.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class DTubeConverters {
    @TypeConverter
    fun fromDownloadStatus(value: DownloadStatus): String = value.name

    @TypeConverter
    fun toDownloadStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.FAILED)

    @TypeConverter
    fun fromDownloadMediaType(value: DownloadMediaType): String = value.name

    @TypeConverter
    fun toDownloadMediaType(value: String): DownloadMediaType =
        runCatching { DownloadMediaType.valueOf(value) }.getOrDefault(DownloadMediaType.OTHER)
}

@Database(
    entities = [
        DownloadEntity::class,
        BrowserHistoryEntity::class,
        FavoriteMediaEntity::class,
        RecentPlayEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        BlockedDomainEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(DTubeConverters::class)
abstract class DTubeDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun browserHistoryDao(): BrowserHistoryDao
    abstract fun mediaLibraryDao(): MediaLibraryDao
    abstract fun shieldsDao(): ShieldsDao

    companion object {
        @Volatile
        private var instance: DTubeDatabase? = null

        fun getInstance(context: Context): DTubeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DTubeDatabase::class.java,
                    "dtube_database.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
