package com.byteman.kino.repository

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import androidx.room.withTransaction
import com.byteman.kino.config.ConfigLoader
import com.byteman.kino.db.AppDatabase
import com.byteman.kino.model.GlobalSnackBar
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.model.PlaybackProgress
import com.byteman.kino.model.ScanProgress
import com.byteman.kino.model.ScanResult
import com.byteman.kino.model.TvSeason
import com.byteman.kino.model.stringPrefsOption
import com.byteman.kino.scanner.MediaScanner
import com.byteman.kino.scraper.DoubanScraper
import com.byteman.kino.scraper.FallbackScraper
import com.byteman.kino.scraper.LocalScraper
import com.byteman.kino.scraper.MetadataScraper
import com.byteman.kino.scraper.TmdbScraper
import com.byteman.kino.utils.DocumentsPathUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

const val PREF_NAME = "cinewall_prefs"
const val KEY_SCAN_FOLDERS = "scan_folders"
const val KEY_PLAYBACK_POSITION = "playback_position"
const val KEY_PLAYBACK_DURATION = "playback_duration"
const val KEY_PLAYBACK_LAST_PLAYED = "playback_last_played"
const val KEY_PLAYBACK_COMPLETED = "playback_completed"

/** 本地实现：Room + SharedPreferences */
class LocalMediaRepository(private val context: Context) : MediaRepository {
    private val db = AppDatabase.getDatabase(context)
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }
    private val scanner = MediaScanner(context)
    private val mediaSeasonDao = db.mediaSeasonDao()

    // TMDb 元数据语言的唯一来源是 DataStore（设置页写入），与 ConfigRepository.tmdbLanguage 共用同一个 key
    private val tmdbLanguageOption = context.settingsDataStore.stringPrefsOption("tmdb_language", "zh-CN")

    // 同一语言的刮削器复用同一个实例：批量刮削同一部剧的多集时，
    // 搜索 / 详情 / 季集数的请求结果都留在实例内，请求数不再按集数成倍增长。
    private var scraperLanguage: String? = null
    private var tmdbScraper: TmdbScraper? = null
    private var doubanScraper: DoubanScraper? = null

    /** 播放进度变化通知；首页“最近播放”靠它刷新。 */
    private val playbackChangesFlow = MutableStateFlow(0L)

    private companion object {
        /** 距离结尾 5 秒内算作已看完 */
        const val COMPLETION_TOLERANCE_MS = 5_000L
    }

    override fun getMediaByType(type: MediaType): Flow<List<MediaItem>> = db.mediaDao().getByType(type.name)

    override fun getAllMedia(): Flow<List<MediaItem>> = db.mediaDao().getAll()

    override suspend fun getAllMediaOnce(): List<MediaItem> = db.mediaDao().getAll().first()

    override suspend fun getItemById(id: String): MediaItem? = db.mediaDao().getById(id)

    override suspend fun clearMedia(): Unit =
        withContext(Dispatchers.IO) {
            db.withTransaction {
                mediaSeasonDao.deleteAll()
                db.mediaDao().deleteAll()
            }
            Log.i("CineWallMedia", "clearMedia: media_items and media_seasons cleared (folders untouched)")
        }

    override fun saveScanFolders(uris: List<String>) {
        prefs.edit().putStringSet(KEY_SCAN_FOLDERS, uris.toMutableSet()).apply()
    }

    override fun loadScanFolders(): List<String> = (prefs.getStringSet(KEY_SCAN_FOLDERS, emptySet()) ?: emptySet()).toList()

    override suspend fun setFavorite(
        ids: List<String>,
        favorite: Boolean,
    ): Unit =
        withContext(Dispatchers.IO) {
            ids.chunked(500).forEach { chunk -> db.mediaDao().setFavorite(chunk, favorite) }
        }

    override fun removeScanFolder(uri: String) {
        prefs.edit().apply {
            val current = loadScanFolders().toMutableSet()
            current.remove(uri)
            putStringSet(KEY_SCAN_FOLDERS, current)
        }.apply()
        runCatching {
            val parsed = Uri.parse(uri)
            // 自绘目录浏览器保存的是 file:// 路径，没有可释放的 SAF 授权
            if (parsed.scheme != "content") return@runCatching
            val read = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            val write = android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                context.contentResolver.releasePersistableUriPermission(parsed, read or write)
            } catch (_: SecurityException) {
                context.contentResolver.releasePersistableUriPermission(parsed, read)
            }
        }
    }

    override fun loadPlaybackProgress(mediaId: String): PlaybackProgress =
        PlaybackProgress(
            positionMs = prefs.getLong("${KEY_PLAYBACK_POSITION}_$mediaId", 0L),
            durationMs = prefs.getLong("${KEY_PLAYBACK_DURATION}_$mediaId", 0L),
            lastPlayedAt = prefs.getLong("${KEY_PLAYBACK_LAST_PLAYED}_$mediaId", 0L),
            completed = prefs.getBoolean("${KEY_PLAYBACK_COMPLETED}_$mediaId", false),
        )

    override fun savePlaybackProgress(
        mediaId: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        val stored = loadPlaybackProgress(mediaId)
        val safePosition = positionMs.coerceAtLeast(0L)
        // 刚打开播放器时 duration 可能还是 0，不要用 0 覆盖掉已知时长。
        val safeDuration = durationMs.takeIf { it > 0L } ?: stored.durationMs
        val completed =
            safeDuration > 0L &&
                safePosition > 0L &&
                safePosition >= safeDuration - COMPLETION_TOLERANCE_MS
        prefs.edit()
            .putLong("${KEY_PLAYBACK_POSITION}_$mediaId", safePosition)
            .putLong("${KEY_PLAYBACK_DURATION}_$mediaId", safeDuration)
            .putLong("${KEY_PLAYBACK_LAST_PLAYED}_$mediaId", System.currentTimeMillis())
            .putBoolean("${KEY_PLAYBACK_COMPLETED}_$mediaId", completed)
            .apply()
        playbackChangesFlow.value = playbackChangesFlow.value + 1L
    }

    override fun observePlaybackChanges(): Flow<Long> = playbackChangesFlow.asStateFlow()

    /** TMDb 优先，找不到 / 失败时自动用豆瓣，两者都没配置则用本地信息 */
    private suspend fun currentScraper(): MetadataScraper {
        val language = tmdbLanguageOption.get().first()
        if (scraperLanguage != language) {
            scraperLanguage = language
            val tmdbKey = ConfigLoader.CONF.tmdb.apiKey
            tmdbScraper = tmdbKey?.takeIf { it.isNotBlank() }?.let { TmdbScraper(it, language) }
            doubanScraper = DoubanScraper(ConfigLoader.CONF.douban.apiKey.orEmpty())
        }
        val tmdb = tmdbScraper
        val douban = doubanScraper ?: return LocalScraper
        return when {
            tmdb != null -> FallbackScraper(tmdb, douban)
            douban.isAvailable -> douban
            else -> LocalScraper
        }
    }

    override suspend fun scanFolders(onProgress: (ScanProgress) -> Unit): ScanResult =
        withContext(Dispatchers.IO) {
            val uris = loadScanFolders()
            if (uris.isEmpty()) return@withContext ScanResult()

            // 目录遍历（SAF / 文件系统）与数据库写入全部在 IO 线程执行，大媒体库不会阻塞主线程。
            val allItems = mutableListOf<MediaItem>()
            uris.forEachIndexed { index, uriStr ->
                val uri = Uri.parse(uriStr)
                val report: (Int) -> Unit = { foundInFolder ->
                    onProgress(ScanProgress(index, uris.size, allItems.size + foundInFolder))
                }
                val scanned =
                    when (uri.scheme) {
                        // SAF 目录树：用 DocumentFile 遍历授权目录（Android 11+ 最可靠）
                        "content" -> scanner.scanTreeUri(uri, report).ifEmpty { scanner.scanViaMediaStore(uri, report) }
                        else -> realFileFromUri(uri)?.let { scanner.scanDirectory(it, report) } ?: emptyList()
                    }
                allItems.addAll(scanned)
            }

            // 去重（按文件路径）
            val distinct = allItems.distinctBy { it.filePath }

            var newCount = 0
            var restoredCount = 0
            var removedCount = 0

            // 三步更新放在同一个事务里：扫描被中断时数据库不会停在“只标记了不可用”的半截状态。
            db.withTransaction {
                // 读取存量数据（含不可用记录），按 filePath 建立索引
                val existing = db.mediaDao().getAllIncludeUnavailable().associateBy { it.filePath }
                val scannedPaths = distinct.map { it.filePath }.toSet()

                // 1. 数据库中存在但本次扫描未命中的文件，标记为不可用（不物理删除，保留刮削数据）。
                //    上次就已经不可用的不计入「本次移除」。
                val missingPaths = existing.filter { it.value.isAvailable && it.key !in scannedPaths }.keys.toList()
                removedCount = missingPaths.size
                if (missingPaths.isNotEmpty()) {
                    Log.d("CineWallScan", "mark unavailable: ${missingPaths.size} items")
                    // SQLite 的 IN 变量数有上限（Android ≤10 为 999），目录整体消失时可能超限，分批执行
                    missingPaths.chunked(500).forEach { chunk ->
                        db.mediaDao().updateAvailability(chunk, false)
                    }
                }

                // 2. 本次扫描到但数据库中已存在且标记为不可用：恢复为可用，保留原有刮削数据
                val toRestore = distinct.filter { it.filePath in existing && !existing[it.filePath]!!.isAvailable }
                restoredCount = toRestore.size
                if (toRestore.isNotEmpty()) {
                    Log.d("CineWallScan", "restore available: ${toRestore.size} items")
                    db.mediaDao().insert(toRestore.map { item -> item.keepScrapedDataOf(existing.getValue(item.filePath)) })
                }

                // 3. 本次扫描到且数据库中已存在且可用的条目：保持原记录不动，避免覆盖刮削结果

                // 4. 本次扫描到且数据库中完全不存在：插入新记录
                val toInsert = distinct.filter { it.filePath !in existing }
                newCount = toInsert.size
                if (toInsert.isNotEmpty()) {
                    Log.d("CineWallScan", "insert new: ${toInsert.size} items")
                    db.mediaDao().insert(toInsert)
                }
            }

            ScanResult(
                totalFound = newCount,
                restoredCount = restoredCount,
                removedCount = removedCount,
                movies = distinct.count { it.mediaType == MediaType.MOVIE },
                shows = distinct.count { it.mediaType == MediaType.TV_SHOW },
            )
        }

    /** 用本次扫描到的新文件信息更新条目，但沿用旧记录的主键、刮削结果和首次扫描时间 */
    private fun MediaItem.keepScrapedDataOf(old: MediaItem): MediaItem =
        copy(
            // 沿用旧记录的主键：REPLACE 才能覆盖旧行而不是插出一条重复的可用记录，
            // 且播放进度（按 mediaId 存在 SharedPreferences）继续有效
            id = old.id,
            isAvailable = true,
            favorite = old.favorite,
            scraped = old.scraped,
            title = old.title,
            overview = old.overview,
            posterPath = old.posterPath,
            backdropPath = old.backdropPath,
            voteAverage = old.voteAverage,
            year = old.year,
            genres = old.genres,
            director = old.director,
            cast = old.cast,
            externalId = old.externalId,
            source = old.source,
            scannedAt = old.scannedAt,
        )

    override suspend fun scrapeItem(item: MediaItem): MediaItem {
        val scraper = currentScraper()
        return withContext(Dispatchers.IO) {
            val scraped = scraper.scrape(item)
            if (scraped.scraped) {
                db.mediaDao().insert(scraped)
                if (scraped.mediaType == MediaType.TV_SHOW && scraped.externalId > 0) saveSeasonCounts(scraped)
                GlobalSnackBar.show("「${item.displayTitle}」 刮削完成")
                scraped
            } else {
                // 没有匹配结果时保留原有海报和简介，避免把已刮削好的条目清空
                GlobalSnackBar.show("未找到匹配数据")
                item
            }
        }
    }

    override suspend fun scrapeAllUnscraped(updateProgress: (Int) -> Unit): Int {
        val scraper = currentScraper()
        if (!scraper.isAvailable) return 0
        return withContext(Dispatchers.IO) {
            val unscraped = db.mediaDao().getUnscraped().first()
            saveScraped(scraper.scrapeAll(unscraped, updateProgress))
        }
    }

    override suspend fun scrapeAll(
        force: Boolean,
        updateProgress: (Int) -> Unit,
    ): Int {
        val scraper = currentScraper()
        if (!scraper.isAvailable) return 0
        return withContext(Dispatchers.IO) {
            val items = if (force) db.mediaDao().getAll().first() else db.mediaDao().getUnscraped().first()
            Log.d("CineWallScrape", "scrapeAll: processing ${items.size} items (force=$force)")
            saveScraped(scraper.scrapeAll(items, updateProgress))
        }
    }

    /**
     * 只把刮削成功的结果写库。
     * 断网、限流或没有匹配时刮削器会返回未命中的副本，直接写入会把已有海报和简介抹掉。
     */
    private suspend fun saveScraped(results: List<MediaItem>): Int {
        val successful = results.filter { it.scraped }
        if (successful.isNotEmpty()) db.mediaDao().insert(successful)
        successful.filter { it.mediaType == MediaType.TV_SHOW && it.externalId > 0 }.forEach { saveSeasonCounts(it) }
        return successful.size
    }

    /** 把每季集数写入 media_seasons 表（刮削器内已有缓存，不会重复请求 TMDb） */
    private suspend fun saveSeasonCounts(item: MediaItem) {
        val seasonCounts = getTmdbSeasonCounts(item.externalId)
        if (seasonCounts.isNotEmpty()) {
            mediaSeasonDao.deleteByMediaId(item.id)
            mediaSeasonDao.insert(
                seasonCounts.map { (seasonNum, epCount) ->
                    TvSeason(
                        id = java.util.UUID.randomUUID().toString(),
                        mediaId = item.id,
                        session = seasonNum,
                        episode = epCount,
                    )
                },
            )
        }
    }

    override fun getTvSeasons(mediaId: String): Flow<List<TvSeason>> = mediaSeasonDao.getByMediaId(mediaId)

    override suspend fun getTmdbSeasonCounts(tmdbId: Int): Map<Int, Int> {
        currentScraper()
        return tmdbScraper?.getSeasonEpisodeCounts(tmdbId) ?: emptyMap()
    }

    /** 尝试将 SAF Uri 转为实际文件（仅部分可访问路径） */
    private fun realFileFromUri(uri: Uri): java.io.File? {
        return try {
            val path = DocumentsPathUtils.getPath(context, uri)
            if (path.isNullOrBlank()) null else java.io.File(path)
        } catch (_: Exception) {
            null
        }
    }
}
