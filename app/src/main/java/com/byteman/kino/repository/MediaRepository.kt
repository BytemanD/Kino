package com.byteman.kino.repository

import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.model.PlaybackProgress
import com.byteman.kino.model.ScanProgress
import com.byteman.kino.model.ScanResult
import com.byteman.kino.model.TvSeason
import kotlinx.coroutines.flow.Flow

/** 媒体仓库接口 */
interface MediaRepository {
    /** 所有媒体项（按类型） */
    fun getMediaByType(type: MediaType): Flow<List<MediaItem>>

    /** 所有媒体 */
    fun getAllMedia(): Flow<List<MediaItem>>

    /** 所有媒体（一次性读取，供聚合/剧集列表等非响应式场景使用） */
    suspend fun getAllMediaOnce(): List<MediaItem>

    /** 按 ID 获取单个媒体项 */
    suspend fun getItemById(id: String): MediaItem?

    /** 清空媒体数据（不动已保存的扫描文件夹） */
    suspend fun clearMedia()

    /** 保存选中的媒体文件夹 Uri 列表（字符串） */
    fun saveScanFolders(uris: List<String>)

    /** 读取已保存的媒体文件夹 Uri */
    fun loadScanFolders(): List<String>

    /** 移除单个媒体文件夹（同时释放已持久化的 URI 权限） */
    fun removeScanFolder(uri: String)

    /** 批量设置收藏；剧集收藏按整部剧处理，传入该剧全部集的 id */
    suspend fun setFavorite(
        ids: List<String>,
        favorite: Boolean,
    )

    /** 读取播放进度、总时长、最后播放时间和是否看完 */
    fun loadPlaybackProgress(mediaId: String): PlaybackProgress

    /** 保存播放进度；会自动记录最后播放时间并按进度判断是否已完成 */
    fun savePlaybackProgress(
        mediaId: String,
        positionMs: Long,
        durationMs: Long,
    )

    /** 播放进度变化时发出通知，首页“最近播放”用它刷新 */
    fun observePlaybackChanges(): Flow<Long>

    /**
     * 扫描所有已选文件夹并入库。
     * [onProgress] 在扫描过程中反复回调（IO 线程），驱动界面上的进度提示。
     */
    suspend fun scanFolders(onProgress: (ScanProgress) -> Unit = {}): ScanResult

    /** 刮削指定项的元数据；没有匹配结果时保留原有元数据 */
    suspend fun scrapeItem(item: MediaItem): MediaItem

    /** 刮削所有未刮削项，返回刮削成功的数量 */
    suspend fun scrapeAllUnscraped(updateProgress: (Int) -> Unit = {}): Int

    /**
     * 刮削全部条目并覆盖已有结果；force=false 时只处理未刮削项。
     * 网络失败或没有匹配的条目保持原样，不会被清空。返回刮削成功的数量。
     */
    suspend fun scrapeAll(
        force: Boolean = false,
        updateProgress: (Int) -> Unit = {},
    ): Int

    /** 从本地数据库获取该媒体项的每季集数信息：seasonNumber -> episodeCount */
    fun getTvSeasons(mediaId: String): Flow<List<TvSeason>>

    /** 从 TMDb 获取该剧集每季总集数：seasonNumber -> episodeCount */
    suspend fun getTmdbSeasonCounts(tmdbId: Int): Map<Int, Int>
}
