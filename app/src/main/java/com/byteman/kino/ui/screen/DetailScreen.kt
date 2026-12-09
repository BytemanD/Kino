package com.byteman.kino.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.repository.MediaRepository
import com.byteman.kino.ui.components.DefaultBtn
import com.byteman.kino.ui.components.Description
import com.byteman.kino.ui.components.IconBtn
import com.byteman.kino.ui.components.StaticChip
import com.byteman.kino.ui.components.Tag
import com.byteman.kino.ui.components.TextSize
import com.byteman.kino.ui.components.TitleText
import com.byteman.kino.ui.components.TvCard
import com.byteman.kino.ui.components.tvTouchClick
import com.byteman.kino.ui.theme.PosterPlaceholder
import com.byteman.kino.ui.theme.RatingGold
import com.byteman.kino.ui.viewmodels.DetailViewModel

@Composable
fun DetailScreen(
    mediaId: String,
    repository: MediaRepository,
    onPlay: (MediaItem) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetailViewModel = viewModel(factory = DetailViewModel.factory(repository, mediaId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    when {
        state.loading -> {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("加载中…", style = MaterialTheme.typography.titleLarge)
            }
        }

        state.item == null -> {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("未找到该媒体", style = MaterialTheme.typography.titleLarge)
            }
        }

        else -> {
            val data = state.item!!
            Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    DetailHero(
                        item = data,
                        onPlay = { onPlay(data) },
                        onScrape = { viewModel.scrape() },
                        onToggleFavorite = { viewModel.toggleFavorite() },
                        onBack = onNavigateBack,
                    )

                    if (data.mediaType == MediaType.TV_SHOW && state.episodes.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Column(modifier = Modifier.padding(horizontal = 56.dp)) {
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                TitleText("共 ${state.episodes.size} 集", color = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.width(16.dp))
                                state.seasonNumbers.forEach { season ->
                                    val localCount = state.episodes.count { it.seasonNumber == season }
                                    val tmdbCount = state.seasonCounts[season] ?: 0
                                    val label =
                                        if (season > 0) {
                                            "第 $season 季"
                                        } else {
                                            "其他 $localCount"
                                        }
                                    val selectSeason = { viewModel.selectSeason(season) }
                                    if (season == state.activeSeason) {
                                        Button(
                                            onClick = selectSeason,
                                            modifier = Modifier.tvTouchClick(selectSeason),
                                        ) {
                                            Text(label)
                                            Spacer(Modifier.width(4.dp))
                                            if (tmdbCount > 0) {
                                                StaticChip("$localCount/$tmdbCount", rounded = true)
                                            }
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = selectSeason,
                                            modifier = Modifier.tvTouchClick(selectSeason),
                                        ) { Text(label) }
                                    }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            state.visibleEpisodes.forEach { ep ->
                                EpisodeRow(episode = ep, onClick = { onPlay(ep) })
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    } else {
                        Spacer(Modifier.height(10.dp))
                        FileInfoCard(item = data, modifier = Modifier.padding(horizontal = 56.dp))
                    }
                    Spacer(Modifier.height(56.dp))
                }
            }
        }
    }
}

@Composable
private fun DetailHero(
    item: MediaItem,
    onPlay: () -> Unit,
    onScrape: () -> Unit,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
) {
    val imageUrl = item.backdropPath.takeIf { it.isNotBlank() } ?: item.posterPath.takeIf { it.isNotBlank() }
    val playFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        // 延迟一帧再请求焦点，防止组件尚未完成组合导致焦点丢失
        withFrameNanos { playFocus.requestFocus() }
    }

    Box(modifier = Modifier.fillMaxWidth().height(460.dp)) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            placeholder = ColorPainter(PosterPlaceholder),
        )
        val surfaceColor = MaterialTheme.colorScheme.background
        val onSurface = MaterialTheme.colorScheme.onSurface
        val mutedText = onSurface.copy(alpha = 0.8f)
        Box(
            modifier =
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, surfaceColor.copy(alpha = 0.5f), surfaceColor),
                    ),
                ),
        )
        Box(
            modifier =
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        listOf(surfaceColor.copy(alpha = 0.9f), Color.Transparent),
                    ),
                ),
        )

        Row(
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 56.dp, end = 56.dp, bottom = 24.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(
                modifier = Modifier.size(width = 220.dp, height = 330.dp).clip(RoundedCornerShape(16.dp)),
            ) {
                AsyncImage(
                    model = item.posterPath.takeIf { it.isNotBlank() },
                    contentDescription = item.displayTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    placeholder = ColorPainter(PosterPlaceholder),
                )
            }
            Spacer(Modifier.width(20.dp))
            Column(modifier = Modifier.weight(1f).padding(bottom = 8.dp)) {
                StaticChip(if (item.mediaType == MediaType.TV_SHOW) "剧集" else "电影")
                Spacer(Modifier.height(12.dp))
                Text(
                    text = item.displayTitle,
                    color = onSurface,
                    style = MaterialTheme.typography.displaySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (item.voteAverage > 0) {
                        Text("★ ${"%.1f".format(item.voteAverage)}", color = RatingGold)
                    }
                    if (item.year > 0) Text(item.year.toString(), color = mutedText)
                    if (item.genres.isNotBlank()) {
                        Text(item.genres.take(30), color = mutedText, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = item.overview.ifBlank { "暂无简介。文件：${item.fileName}" },
                    color = mutedText,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(0.78f),
                )
                Spacer(Modifier.height(4.dp))
                Tag("来源", item.sourceName(), color = MaterialTheme.colorScheme.secondary)

                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DefaultBtn(
                        onPlay,
                        modifier = Modifier.focusRequester(playFocus),
                        label = "播放",
                        icon = Icons.Filled.PlayArrow,
                        bgColor = MaterialTheme.colorScheme.primary,
                    )
                    DefaultBtn(onScrape, label = "重新刮削")
                    IconBtn(
                        if (item.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        onToggleFavorite,
                    )
                }
            }
        }

        Box(Modifier.align(Alignment.TopStart).padding(34.dp)) {
            IconBtn(Icons.AutoMirrored.Filled.ArrowBack, onBack)
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: MediaItem,
    onClick: () -> Unit,
) {
    val code =
        if (episode.seasonNumber > 0 && episode.episodeNumber > 0) {
            "S${"%02d".format(episode.seasonNumber)}E${"%02d".format(episode.episodeNumber)}"
        } else {
            "第 ${episode.episodeNumber} 集"
        }

    TvCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TitleText(code)
            Spacer(Modifier.width(16.dp))
            TitleText(
                episode.episodeTitle.ifBlank { episode.displayTitle },
                size = TextSize.Small,
            )
        }
    }
}

@Composable
private fun FileInfoCard(
    item: MediaItem,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Description(
            modifier = Modifier.padding(22.dp),
            title = "媒体信息",
            items =
                mapOf(
                    "文件名" to item.fileName,
                    "路径" to item.filePath,
                    "大小" to formatSize(item.fileSize),
                    "时长" to formatDuration(item.durationMs),
                    "来源" to item.source,
                ),
        )
    }
}

private fun formatSize(bytes: Long): String =
    when {
        bytes <= 0 -> "未知"
        bytes >= 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / 1024.0 / 1024 / 1024)
        else -> "%.1f MB".format(bytes / 1024.0 / 1024)
    }

private fun formatDuration(ms: Long): String {
    if (ms <= 0) return "未知"
    val minutes = ms / 60000
    return "${minutes / 60} 小时 ${minutes % 60} 分"
}
