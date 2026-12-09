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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 首页状态：聚合海报墙、最近播放进度，以及扫描任务的状态转发。
 * 数据加工都在这里完成，界面只做渲染。
 */
class HomeViewModel(private val app: AppViewModel) : ViewModel() {
    private val rep = app.mediaRepository

    val autoScrollDelay =
        app.configRepository.autoScrollDelay.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            app.configRepository.autoScrollDelay.default,
        )

    /** 原始条目（未聚合，一集一条）；与媒体库共用 AppViewModel 的同一份订阅 */
    private val allItems: StateFlow<List<MediaItem>> = app.allMedia

    // 剧集按剧名聚合成单张卡片，每一集不再各占一个位置
    val all: StateFlow<List<MediaItem>> =
        allItems.map { it.aggregateForDisplay() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 电影 / 剧集视图从聚合结果里过滤，不再各自订阅数据库
    val movies: StateFlow<List<MediaItem>> =
        all.map { list -> list.filter { it.mediaType == MediaType.MOVIE } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val shows: StateFlow<List<MediaItem>> =
        all.map { list -> list.filter { it.mediaType == MediaType.TV_SHOW } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 卡片 -> 所含条目的分组，只在媒体库变化时重建 */
    private val progressGroups: StateFlow<ProgressGroups> =
        combine(allItems, all) { items, cards -> ProgressGroups(items, cards) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, ProgressGroups(emptyList(), emptyList()))

    /** 展示卡片 id -> 播放进度；剧集进度取该剧所有子集的平均值 */
    val recentPlayback: StateFlow<Map<String, PlaybackProgress>> =
        combine(progressGroups, rep.observePlaybackChanges()) { groups, _ ->
            groups.compute(rep::loadPlaybackProgress)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val recentlyPlayed: StateFlow<List<MediaItem>> =
        combine(all, recentPlayback) { cards, recent ->
            val byId = cards.associateBy { it.id }
            recent.entries
                .sortedByDescending { it.value.lastPlayedAt }
                .mapNotNull { byId[it.key] }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 扫描任务由 AppViewModel 统一执行，这里只转发状态
    val status = app.status
    val scanning = app.scanning
    val hasFolders = app.hasFolders

    fun scan() = app.scan()

    fun refreshFolders() = app.refreshFolders()

    companion object {
        fun factory(app: AppViewModel) =
            viewModelFactory {
                initializer { HomeViewModel(app) }
            }
    }
}
