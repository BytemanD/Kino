package com.byteman.kino.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.byteman.kino.model.MediaItem
import com.byteman.kino.ui.components.EmptyLibraryState
import com.byteman.kino.ui.components.HeroCarousel
import com.byteman.kino.ui.components.MediaShelf
import com.byteman.kino.ui.viewmodels.AppViewModel
import com.byteman.kino.ui.viewmodels.HomeViewModel
import com.byteman.kino.ui.viewmodels.activityViewModel

@Composable
fun HomeScreen(
    appViewModel: AppViewModel,
    onOpenDetail: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    onNavigateToSetting: () -> Unit,
    onNavigateToLibrary: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = activityViewModel(factory = HomeViewModel.factory(appViewModel)),
) {
    val autoScrollDelay by viewModel.autoScrollDelay.collectAsStateWithLifecycle()
    val all by viewModel.all.collectAsStateWithLifecycle()
    val movies by viewModel.movies.collectAsStateWithLifecycle()
    val shows by viewModel.shows.collectAsStateWithLifecycle()
    val recentPlayback by viewModel.recentPlayback.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val hasFolders by viewModel.hasFolders.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()

    // 从设置页添加/移除文件夹后回到首页，刷新空库引导文案
    LaunchedEffect(Unit) { viewModel.refreshFolders() }

    Box(
        modifier =
            modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(
                horizontal = 24.dp,
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (all.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyLibraryState(
                        hasFolders = hasFolders,
                        onAddFolder = onNavigateToSetting,
                        onScan = { viewModel.scan() },
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                ) {
                    val hero =
                        (
                            all.filter { it.backdropPath.isNotBlank() || it.posterPath.isNotBlank() }
                                .ifEmpty { all }
                        ).take(8)
                    HeroCarousel(
                        items = hero,
                        onPlay = onPlay,
                        onDetails = onOpenDetail,
                        autoScrollDelay = autoScrollDelay,
                    )
                    Spacer(Modifier.height(28.dp))
                    MediaShelf(
                        title = "最近播放",
                        items = recentlyPlayed,
                        onOpen = onOpenDetail,
                        progressFor = { item -> recentPlayback[item.id] },
                    )
                    Spacer(Modifier.height(22.dp))
                    if (movies.isNotEmpty()) {
                        MediaShelf(
                            title = "电影",
                            items = movies.take(14),
                            onOpen = onOpenDetail,
                            onSeeAll = { onNavigateToLibrary("movies") },
                        )
                        Spacer(Modifier.height(22.dp))
                    }
                    if (shows.isNotEmpty()) {
                        MediaShelf(
                            title = "剧集",
                            items = shows.take(14),
                            onOpen = onOpenDetail,
                            onSeeAll = { onNavigateToLibrary("shows") },
                        )
                    }
                    Spacer(Modifier.height(48.dp))
                }
            }
        }

        if (status.isNotBlank()) {
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier =
                    Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 8.dp)
                        .fillMaxWidth(),
            )
        }
    }
}
