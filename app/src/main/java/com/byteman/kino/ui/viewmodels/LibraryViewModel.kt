package com.byteman.kino.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.utils.aggregateForDisplay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 媒体库页状态：分类 / 排序后的列表，以及扫描、刮削、清空的动作转发。
 * 长任务本身由 AppViewModel 执行，切换页面不会中断。
 */
class LibraryViewModel(
    private val app: AppViewModel,
    initialKind: String,
) : ViewModel() {
    private val rep = app.mediaRepository

    val kindLabels = listOf("全部", "电影", "剧集")
    val sortLabels = listOf("最近添加", "名称", "评分", "年份")

    private val _kind = MutableStateFlow(kindIndexFor(initialKind))
    val kind: StateFlow<Int> = _kind.asStateFlow()

    private val _sort = MutableStateFlow(0)
    val sort: StateFlow<Int> = _sort.asStateFlow()

    // 与首页一致：同一部剧只显示一个卡片
    private val all: StateFlow<List<MediaItem>> =
        rep.getAllMedia().map { it.aggregateForDisplay() }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val movies: StateFlow<List<MediaItem>> =
        rep.getMediaByType(MediaType.MOVIE).map { it.aggregateForDisplay() }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val shows: StateFlow<List<MediaItem>> =
        rep.getMediaByType(MediaType.TV_SHOW).map { it.aggregateForDisplay() }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 按当前分类和排序得到的列表 */
    val items: StateFlow<List<MediaItem>> =
        combine(all, movies, shows, _kind, _sort) { allItems, movieItems, showItems, kind, sort ->
            val source =
                when (kind) {
                    1 -> movieItems
                    2 -> showItems
                    else -> allItems
                }
            when (sort) {
                0 -> source.sortedByDescending { it.scannedAt }
                1 -> source.sortedBy { it.displayTitle }
                2 -> source.sortedByDescending { it.voteAverage }
                else -> source.sortedByDescending { it.year }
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
