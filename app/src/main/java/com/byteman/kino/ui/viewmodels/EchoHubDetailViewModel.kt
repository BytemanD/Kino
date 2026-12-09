package com.byteman.kino.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.byteman.kino.echohub.data.EchoHubHistoryStore
import com.byteman.kino.echohub.data.EchoHubRepository
import com.byteman.kino.echohub.model.EchoHubDetail
import com.byteman.kino.echohub.model.EchoHubEpisode
import com.byteman.kino.echohub.model.EchoHubPlayInfo
import com.byteman.kino.echohub.model.EchoHubSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 在线详情页状态：影片信息 + 源 / 集选择。 */
data class EchoHubDetailState(
    val loading: Boolean = true,
    val error: String? = null,
    val origin: String = "",
    val info: EchoHubPlayInfo? = null,
    val sourceIndex: Int = 0,
    val episodeIndex: Int = 0,
) {
    val detail: EchoHubDetail get() = info?.detail ?: EchoHubDetail()

    val sources: List<EchoHubSource> get() = info?.sources.orEmpty()

    val currentSource: EchoHubSource? get() = sources.getOrNull(sourceIndex)

    val episodes: List<EchoHubEpisode> get() = currentSource?.episodes.orEmpty()

    val currentEpisode: EchoHubEpisode? get() = episodes.getOrNull(episodeIndex)
}

/**
 * 在线详情：请求 play-info 拿到全部源与剧集，
 * 如果该影片有观看历史，默认选中上次播放的源 / 集。
 */
class EchoHubDetailViewModel(
    private val repository: EchoHubRepository,
    private val historyStore: EchoHubHistoryStore,
    private val movieId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(EchoHubDetailState())
    val state = _state.asStateFlow()

    private var job: Job? = null

    fun load(force: Boolean = false) {
        if (!force && _state.value.info != null) return
        if (job?.isActive == true) return
        job =
            viewModelScope.launch {
                _state.value = _state.value.copy(loading = true, error = null)
                try {
                    val origin = repository.origin()
                    val info = repository.playInfo(movieId)
                    val history = historyStore.latestForMovie(movieId)
                    val sourceIndex =
                        history?.sourceIndex
                            ?.takeIf { index -> index in info.sources.indices }
                            ?: 0
                    val episodeIndex =
                        history?.episodeIndex
                            ?.takeIf { index ->
                                info.sources.getOrNull(sourceIndex)?.episodes?.indices?.contains(index) == true
                            }
                            ?: 0
                    _state.value =
                        EchoHubDetailState(
                            loading = false,
                            error = null,
                            origin = origin,
                            info = info,
                            sourceIndex = sourceIndex,
                            episodeIndex = episodeIndex,
                        )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.value =
                        _state.value.copy(
                            loading = false,
                            error = e.message?.takeIf { it.isNotBlank() } ?: "加载影片信息失败",
                        )
                }
            }
    }

    fun retry() {
        job?.cancel()
        job = null
        load(force = true)
    }

    fun selectSource(index: Int) {
        val state = _state.value
        if (index !in state.sources.indices) return
        if (index == state.sourceIndex) return
        _state.value = state.copy(sourceIndex = index, episodeIndex = 0)
    }

    fun selectEpisode(index: Int) {
        val state = _state.value
        if (index !in state.episodes.indices) return
        _state.value = state.copy(episodeIndex = index)
    }

    companion object {
        fun factory(
            app: AppViewModel,
            movieId: String,
        ) = viewModelFactory {
            initializer { EchoHubDetailViewModel(app.echoHubRepository, app.echoHubHistory, movieId) }
        }
    }
}
