package com.byteman.kino.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.model.PlaybackProgress
import com.byteman.kino.utils.ProgressGroups
import com.byteman.kino.utils.aggregateForDisplay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 媒体库页状态：分类 / 排序 / 搜索 / 观看状态筛选后的列表，以及扫描、刮削、清空的动作转发。
 * 长任务本身由 AppViewModel 执行，切换页面不会中断。
 *
 * 本类挂在 Activity 上，下面的数据流按依赖顺序从上到下声明：后面的流引用前面的流，
 * 调整顺序前先确认被引用的属性已经在前面初始化。
 */
class LibraryViewModel(
    app: AppViewModel,
    initialKind: String,
) : ViewModel() {
    private val app = app

    private val rep = app.mediaRepository

    val kindLabels = listOf("全部", "电影", "剧集")
    val sortLabels = listOf("最近添加", "名称", "评分", "年份")
    val filterLabels = listOf("全部", "未看完", "已看完", "收藏")

    private val _kind = MutableStateFlow(kindIndexFor(initialKind))
    val kind: StateFlow<Int> = _kind.asStateFlow()

    private val _sort = MutableStateFlow(0)
    val sort: StateFlow<Int> = _sort.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** 0 全部 / 1 未看完 / 2 已看完 / 3 收藏 */
    private val _filter = MutableStateFlow(0)
    val filter: StateFlow<Int> = _filter.asStateFlow()

    /** 原始条目（未聚合，一集一条）；与首页共用 AppViewModel 的同一份订阅 */
    private val allItems: StateFlow<List<MediaItem>> = app.allMedia

    // 与首页一致：同一部剧只显示一个卡片；电影 / 剧集视图从聚合结果里过滤，
    // 不再各自订阅数据库。
    private val all: StateFlow<List<MediaItem>> =
        allItems.map { it.aggregateForDisplay() }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val movies: StateFlow<List<MediaItem>> =
        all.map { list -> list.filter { it.mediaType == MediaType.MOVIE } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val shows: StateFlow<List<MediaItem>> =
        all.map { list -> list.filter { it.mediaType == MediaType.TV_SHOW } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 卡片 -> 所含条目的分组，只在媒体库变化时重建 */
    private val progressGroups: StateFlow<ProgressGroups> =
        combine(allItems, all) { items, cards -> ProgressGroups(items, cards) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, ProgressGroups(emptyList(), emptyList()))

    /** 卡片 id -> 播放进度（剧集取全剧平均）；播放进度变化、回到本页时都会刷新 */
    val progressByCard: StateFlow<Map<String, PlaybackProgress>> =
        combine(progressGroups, rep.observePlaybackChanges()) { groups, _ ->
            groups.compute(rep::loadPlaybackProgress)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** 分类 + 排序后的列表 */
    private val sorted: StateFlow<List<MediaItem>> =
        combine(all, movies, shows, _kind, _sort) { allCards, movieCards, showCards, kind, sort ->
            val source =
                when (kind) {
                    1 -> movieCards
                    2 -> showCards
                    else -> allCards
                }
            when (sort) {
                0 -> source.sortedByDescending { it.scannedAt }
                1 -> source.sortedBy { it.displayTitle }
                2 -> source.sortedByDescending { it.voteAverage }
                else -> source.sortedByDescending { it.year }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 分类 + 排序 + 关键字 + 观看状态 / 收藏筛选后的列表 */
    val items: StateFlow<List<MediaItem>> =
        combine(sorted, _query, _filter, progressByCard) { source, query, filter, progress ->
            val keywordMatched =
                if (query.isBlank()) {
                    source
                } else {
                    source.filter {
                        it.displayTitle.contains(query, ignoreCase = true) ||
                            it.fileName.contains(query, ignoreCase = true)
                    }
                }
            keywordMatched.filter { item ->
                when (filter) {
                    // 看过但没看完（追剧 / 继续观看）
                    1 -> progress[item.id]?.let { it.hasPlayed && !it.completed } == true
                    2 -> progress[item.id]?.completed == true
                    3 -> item.favorite
                    else -> true
                }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val hasFolders = app.hasFolders
    val status = app.status
    val scanning = app.scanning
    val scraping = app.scraping

    fun selectKind(index: Int) {
        _kind.value = index
    }

    fun selectSort(index: Int) {
        _sort.value = index
    }

    fun selectFilter(index: Int) {
        _filter.value = index
    }

    /** 搜索关键字：匹配刮削标题和文件名，不区分大小写 */
    fun updateQuery(value: String) {
        _query.value = value
    }

    fun scan() = app.scan()

    fun scrape() = app.scrapeUnscraped()

    fun clearMedia() = app.clearMedia()

    private fun kindIndexFor(routeKind: String): Int =
        when (routeKind) {
            "movies" -> 1
            "shows" -> 2
            else -> 0
        }

    companion object {
        fun factory(
            app: AppViewModel,
            initialKind: String,
        ) = viewModelFactory {
            initializer { LibraryViewModel(app, initialKind) }
        }
    }
}
