package com.byteman.kino.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.byteman.kino.model.MediaItem
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(items: List<MediaItem>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MediaItem)

    @Query("DELETE FROM media_items")
    suspend fun deleteAll()

    @Query("SELECT * FROM media_items WHERE isAvailable = 1 AND mediaType = :type ORDER BY title COLLATE NOCASE ASC")
    fun getByType(type: String): Flow<List<MediaItem>>

    @Query("SELECT * FROM media_items WHERE isAvailable = 1 ORDER BY title COLLATE NOCASE ASC")
    fun getAll(): Flow<List<MediaItem>>

    @Query("SELECT * FROM media_items WHERE id = :id")
    suspend fun getById(id: String): MediaItem?

    /** 查询全部记录（含不可用记录，用于扫描增量对比） */
    @Query("SELECT * FROM media_items ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllIncludeUnavailable(): List<MediaItem>

    @Query("SELECT * FROM media_items WHERE isAvailable = 1 AND scraped = 0 ORDER BY title COLLATE NOCASE ASC")
    fun getUnscraped(): Flow<List<MediaItem>>

    /** 批量标记文件可用性（扫描时未命中标记 false，再次命中恢复 true） */
    @Query("UPDATE media_items SET isAvailable = :available WHERE filePath IN (:paths)")
    suspend fun updateAvailability(
        paths: List<String>,
        available: Boolean,
    )

    /** 批量设置收藏；剧集收藏按整部剧处理，调用方传入该剧全部集的 id */
    @Query("UPDATE media_items SET favorite = :favorite WHERE id IN (:ids)")
    suspend fun setFavorite(
        ids: List<String>,
        favorite: Boolean,
    )
}
