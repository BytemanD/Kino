package com.cinewall.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cinewall.app.model.MediaItem
import com.cinewall.app.model.MediaType
import com.cinewall.app.model.PlaybackProgress
import com.cinewall.app.scanner.TvShowMatcher
import com.cinewall.app.utils.aggregateForDisplay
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

    private val allItems = rep.getAllMedia().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val movieItems =
        rep.getMediaByType(MediaType.MOVIE).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val showItems =
        rep.getMediaByType(MediaType.TV_SHOW).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 剧集按剧名聚合成单张卡片，每一集不再各占一个位置
    val all: StateFlow<List<MediaItem>> =
        allItems.map { it.aggregateForDisplay() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val movies: StateFlow<List<MediaItem>> =
        movieItems.map { it.aggregateForDisplay() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val shows: StateFlow<List<MediaItem>> =
        showItems.map { it.aggregateForDisplay() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 展示卡片 id -> 播放进度；剧集进度取该剧所有子集的平均值 */
    val recentPlayback: StateFlow<Map<String, PlaybackProgress>> =
        combine(allItems, all, rep.observePlaybackChanges()) { items, cards, _ ->
            computeRecent(items, cards)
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

    private fun computeRecent(
        items: List<MediaItem>,
        cards: List<MediaItem>,
    ): Map<String, PlaybackProgress> {
        val progressByCard = mutableMapOf<String, PlaybackProgress>()

        // 电影：卡片 id 就是媒体 id
        cards.filter { it.mediaType == MediaType.MOVIE }.forEach { movie ->
            val progress = rep.loadPlaybackProgress(movie.id)
            if (progress.hasPlayed) progressByCard[movie.id] = progress
        }

        // 剧集：数据库里一集一条，卡片 id 来自真实首集，用首集的剧名做 key；
        // 不能再用 showTitle(card.fileName)，它会对已去掉季集标记的剧名再截断一次。
        val episodeTitleById =
            items.filter { it.mediaType == MediaType.TV_SHOW }
                .associate { it.id to TvShowMatcher.showTitle(it.fileName) }
        val showCardByTitle =
            cards.filter { it.mediaType == MediaType.TV_SHOW }
                .mapNotNull { card ->
                    val title = episodeTitleById[card.id] ?: return@mapNotNull null
                    title to card
                }
                .toMap()
        // 整部剧的进度按所有子集平均计算，而不是只用最后播放的那一集。
        items.filter { it.mediaType == MediaType.TV_SHOW }
            .groupBy { TvShowMatcher.showTitle(it.fileName) }
            .forEach { (title, episodes) ->
                val card = showCardByTitle[title] ?: return@forEach
                val progresses = episodes.map { rep.loadPlaybackProgress(it.id) }
                if (progresses.none { it.hasPlayed }) return@forEach
                val totalFraction =
                    progresses.sumOf { progress ->
                        when {
                            progress.completed -> 1.0
                            progress.durationMs > 0L -> progress.fraction.toDouble()
                            else -> 0.0
                        }
                    }.toFloat()
                progressByCard[card.id] =
                    PlaybackProgress(
                        lastPlayedAt = progresses.maxOf { it.lastPlayedAt },
                        completed = progresses.all { it.completed },
                        aggregateFraction = (totalFraction / episodes.size).coerceIn(0f, 1f),
                    )
            }
        return progressByCard
    }

    companion object {
        fun factory(app: AppViewModel) =
            viewModelFactory {
                initializer { HomeViewModel(app) }
            }
    }
}
