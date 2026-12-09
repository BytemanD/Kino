package com.byteman.kino.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.model.TvSeason
import com.byteman.kino.repository.MediaRepository
import com.byteman.kino.scanner.TvShowMatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 详情页状态与动作：条目、分季集数、重新刮削。 */
class DetailViewModel(
    private val rep: MediaRepository,
    private val mediaId: String,
) : ViewModel() {
    /** 详情页整体状态；loading=true 表示首帧数据还没到。 */
    data class State(
        val loading: Boolean = true,
        val item: MediaItem? = null,
        val episodes: List<MediaItem> = emptyList(),
        val seasonNumbers: List<Int> = emptyList(),
        /** 本地记录的每季总集数（来自 media_seasons 表）：seasonNumber -> episodeCount */
        val seasonCounts: Map<Int, Int> = emptyMap(),
        val activeSeason: Int? = null,
        val visibleEpisodes: List<MediaItem> = emptyList(),
    )

    private val selectedSeason = MutableStateFlow<Int?>(null)

    val state: StateFlow<State> =
        combine(rep.getAllMedia(), rep.getTvSeasons(mediaId), selectedSeason) { all, seasons, selected ->
            val item = all.firstOrNull { it.id == mediaId }
            if (item == null) {
                State(loading = false)
            } else {
                val episodes =
                    if (item.mediaType == MediaType.TV_SHOW) {
                        val showTitle = TvShowMatcher.showTitle(item.fileName)
                        all.filter {
                            it.mediaType == MediaType.TV_SHOW &&
                                (TvShowMatcher.showTitle(it.fileName) == showTitle || it.displayTitle == showTitle)
                        }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                    } else {
                        emptyList()
                    }
                val seasonNumbers = episodes.map { it.seasonNumber }.distinct().sorted()
                val active = selected ?: seasonNumbers.firstOrNull()
                State(
                    loading = false,
                    item = item,
                    episodes = episodes,
                    seasonNumbers = seasonNumbers,
                    seasonCounts = seasons.associate { s: TvSeason -> s.session to s.episode },
                    activeSeason = active,
                    visibleEpisodes = if (active == null) episodes else episodes.filter { it.seasonNumber == active },
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())

    fun selectSeason(season: Int) {
        selectedSeason.value = season
    }

    /** 重新刮削当前条目；数据库 Flow 会自动带回新数据。 */
    fun scrape() {
        val item = state.value.item ?: return
        viewModelScope.launch { rep.scrapeItem(item) }
    }

    /** 收藏 / 取消收藏；剧集以整部剧为单位（对该剧全部集生效）。 */
    fun toggleFavorite() {
        val item = state.value.item ?: return
        val favorite = !item.favorite
        val ids =
            if (item.mediaType == MediaType.TV_SHOW) {
                state.value.episodes.map { it.id }
            } else {
                listOf(item.id)
            }
        viewModelScope.launch { rep.setFavorite(ids, favorite) }
    }

    companion object {
        fun factory(
            rep: MediaRepository,
            mediaId: String,
        ) = viewModelFactory {
            initializer { DetailViewModel(rep, mediaId) }
        }
    }
}
