package com.byteman.kino.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.byteman.kino.echohub.model.EchoHubEpisode
import com.byteman.kino.echohub.model.EchoHubSource
import com.byteman.kino.echohub.model.toMediaItem
import com.byteman.kino.ui.components.ChipGroup
import com.byteman.kino.ui.components.DefaultBtn
import com.byteman.kino.ui.components.IconBtn
import com.byteman.kino.ui.components.StaticChip
import com.byteman.kino.ui.components.Tag
import com.byteman.kino.ui.components.TextSize
import com.byteman.kino.ui.components.TitleText
import com.byteman.kino.ui.theme.PosterPlaceholder
import com.byteman.kino.ui.theme.RatingGold
import com.byteman.kino.ui.viewmodels.AppViewModel
import com.byteman.kino.ui.viewmodels.EchoHubDetailState
import com.byteman.kino.ui.viewmodels.EchoHubDetailViewModel
import kotlinx.coroutines.delay

/**
 * 在线影片详情：影片信息 + 播放源 / 剧集选择。
 *
 * 图片和剧集都来自一次 play-info 请求；有观看历史时默认选中上次的源和集。
 */
@Composable
fun EchoHubDetailScreen(
    movieId: String,
    appViewModel: AppViewModel,
    onPlay: (movieId: String, sourceIndex: Int, episodeIndex: Int) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EchoHubDetailViewModel =
        viewModel(factory = EchoHubDetailViewModel.factory(appViewModel, movieId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(movieId) { viewModel.load() }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when {
            state.loading -> CenteredMessage("正在加载影片信息…")

            state.error != null ->
                CenteredMessage(state.error.orEmpty(), onRetry = { viewModel.retry() })

            else ->
                DetailContent(
                    movieId = movieId,
                    state = state,
                    onPlay = onPlay,
                    onSelectSource = { viewModel.selectSource(it) },
                    onSelectEpisode = { viewModel.selectEpisode(it) },
                )
        }

        IconBtn(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            onClick = onNavigateBack,
            modifier = Modifier.align(Alignment.TopStart).padding(20.dp),
        )
    }
}

@Composable
private fun DetailContent(
    movieId: String,
    state: EchoHubDetailState,
    onPlay: (String, Int, Int) -> Unit,
    onSelectSource: (Int) -> Unit,
    onSelectEpisode: (Int) -> Unit,
) {
    val item = state.detail.toMediaItem(state.origin)
    val detail =
        if (item.displayTitle.isBlank()) {
            item.copy(title = "在线影片", fileName = "在线影片")
        } else {
            item
        }
    val sources = state.sources
    val episodes = state.episodes
    // 进入详情页后把焦点放在播放按钮上，遥控器直接确认即可播放
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // 等首帧布局完成后再请求焦点，避免 FocusRequester 尚未挂载
        delay(60)
        runCatching { playFocus.requestFocus() }
    }

    LazyVerticalGrid(
        modifier = Modifier.fillMaxSize(),
        columns = GridCells.Adaptive(minSize = 120.dp),
        contentPadding = PaddingValues(start = 56.dp, end = 56.dp, top = 76.dp, bottom = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(width = 200.dp, height = 290.dp)
                        .clip(RoundedCornerShape(14.dp)),
                ) {
                    AsyncImage(
                        model = detail.posterPath.takeIf { it.isNotBlank() },
                        contentDescription = detail.displayTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        placeholder = ColorPainter(PosterPlaceholder),
                        error = ColorPainter(PosterPlaceholder),
                    )
                }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(1f).padding(bottom = 8.dp)) {
                    StaticChip("在线影片")
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = detail.displayTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.displaySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (detail.voteAverage > 0) {
                            Text("★ ${"%.1f".format(detail.voteAverage)}", color = RatingGold)
                        }
                        if (detail.year > 0) {
                            Text(detail.year.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (detail.genres.isNotBlank()) {
                            Text(
                                detail.genres.take(40),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = detail.overview.ifBlank { "暂无简介。" },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(0.86f),
                    )
                    Spacer(Modifier.height(8.dp))
                    if (detail.director.isNotBlank() || detail.cast.isNotBlank()) {
                        Text(
                            text =
                                buildString {
                                    if (detail.director.isNotBlank()) append("导演：${detail.director}")
                                    if (detail.cast.isNotBlank()) {
                                        if (isNotEmpty()) append("    ")
                                        append("演员：${detail.cast}")
                                    }
                                },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (state.detail.remarks.isNotBlank()) {
                        Tag("状态", state.detail.remarks, color = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.height(10.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    DefaultBtn(
                        onClick = { onPlay(movieId, state.sourceIndex, state.episodeIndex) },
                        modifier = Modifier.focusRequester(playFocus),
                        label =
                            if (episodes.isEmpty()) {
                                "播放"
                            } else {
                                "播放 · ${episodes.getOrNull(state.episodeIndex)?.label.orEmpty()}"
                            },
                        icon = Icons.Filled.PlayArrow,
                        enabled = sources.isNotEmpty(),
                        bgColor = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Spacer(Modifier.height(12.dp))
                TitleText("播放源", size = TextSize.Large)
                Spacer(Modifier.height(8.dp))
                if (sources.isEmpty()) {
                    Text(
                        "该影片暂时没有可用播放源。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    ) {
                        ChipGroup(
                            items = sources.map { it.displayName() },
                            onChanged = onSelectSource,
                            defaultSelected = state.sourceIndex,
                        )
                    }
                }
            }
        }

        if (episodes.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TitleText("选集", size = TextSize.Large)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "共 ${episodes.size} 集 · ${state.currentSource?.displayName().orEmpty()}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            itemsIndexed(episodes) { index, episode ->
                EpisodeButton(
                    episode = episode,
                    current = index == state.episodeIndex,
                    onClick = {
                        onSelectEpisode(index)
                        // 点某一集直接起播，不需要再点一次“播放”
                        onPlay(movieId, state.sourceIndex, index)
                    },
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EpisodeButton(
    episode: EchoHubEpisode,
    current: Boolean,
    onClick: () -> Unit,
) {
    DefaultBtn(
        onClick = onClick,
        label = if (current) "▶ ${episode.label}" else episode.label,
        modifier = Modifier.fillMaxWidth(),
        bgColor = if (current) MaterialTheme.colorScheme.primary else null,
    )
}

private fun EchoHubSource.displayName(): String = name.ifBlank { "默认源" }

@Composable
private fun CenteredMessage(
    message: String,
    onRetry: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onRetry != null) {
                Spacer(Modifier.height(18.dp))
                DefaultBtn(onRetry, label = "重试")
            }
        }
    }
}
