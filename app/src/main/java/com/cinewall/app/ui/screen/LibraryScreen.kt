package com.cinewall.app.ui.screen

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
// import androidx.compose.material3.SegmentedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import com.cinewall.app.model.MediaItem
import com.cinewall.app.model.MediaType
import com.cinewall.app.repository.ConfigRepository
import com.cinewall.app.repository.MediaRepository
import com.cinewall.app.ui.components.BodyText
import com.cinewall.app.ui.components.ConfirmDialog
import com.cinewall.app.ui.components.EmptyLibraryState
import com.cinewall.app.ui.components.ChipGroup
import com.cinewall.app.ui.components.DefaultBtn
import com.cinewall.app.ui.components.LabelText
import com.cinewall.app.ui.components.SpacedRow
import com.cinewall.app.ui.components.TvPosterCard
import com.cinewall.app.ui.viewmodels.LibraryViewModel
import com.cinewall.app.utils.aggregateForDisplay
import kotlinx.coroutines.launch

private val KINDS = listOf("all", "movies", "shows")
private val KIND_LABELS = listOf("全部", "电影", "剧集")
private val SORTS = listOf("最近添加", "名称", "评分", "年份")

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LibraryScreen(
    repository: MediaRepository,
    configRepository: ConfigRepository,
    modifier: Modifier = Modifier,
    initialKind: String = "all",
    onOpenDetail: (MediaItem) -> Unit,
    onNavigateToSetting: () -> Unit,
    viewModel: LibraryViewModel = LibraryViewModel(repository, configRepository),
) {
    val scope = rememberCoroutineScope()
    var kind by remember(initialKind) {
        mutableIntStateOf(KINDS.indexOf(initialKind).coerceAtLeast(0))
    }
    var sort by remember { mutableIntStateOf(0) }
    var pendingClearMedia by remember { mutableStateOf(false) }

    val allItems by repository.getAllMedia().collectAsState(initial = emptyList())
    val movieItems by repository.getMediaByType(MediaType.MOVIE).collectAsState(initial = emptyList())
    val showItems by repository.getMediaByType(MediaType.TV_SHOW).collectAsState(initial = emptyList())
    // 与首页一致：同一部剧只显示一个卡片
    val all = remember(allItems) { allItems.aggregateForDisplay() }
    val movies = remember(movieItems) { movieItems.aggregateForDisplay() }
    val shows = remember(showItems) { showItems.aggregateForDisplay() }
    val folders = repository.loadScanFolders()

    val source =
        when (kind) {
            1 -> movies
            2 -> shows
            else -> all
        }
    val items =
        when (sort) {
            0 -> source.sortedByDescending { it.scannedAt }
            1 -> source.sortedBy { it.displayTitle }
            2 -> source.sortedByDescending { it.voteAverage }
            else -> source.sortedByDescending { it.year }
        }
    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp),
    ) {
        Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Spacer(Modifier.height(8.dp))
            SpacedRow {
                ChipGroup(
                    KIND_LABELS,
                    onChanged = { v -> kind = v },
                    label = "类别:",
                    defaultSelected = kind,
                )
                Spacer(Modifier.weight(1f))
                DefaultBtn(
                    { scope.launch { viewModel.scanAll() } },
                    label = "扫描",
                    enabled = !viewModel.scanning.collectAsState().value,
                )
                DefaultBtn(
                    { scope.launch { viewModel.scrapeAllUnscraped() } },
                    label = "刮削",
                    enabled = !viewModel.scraping.collectAsState().value,
                )
                DefaultBtn(
                    { pendingClearMedia = true },
                    label = "清空媒体",
                    enabled = !viewModel.scanning.collectAsState().value && !viewModel.scraping.collectAsState().value,
                )
            }
            ChipGroup(SORTS, onChanged = { v -> sort = v }, label = "排序:")
            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyLibraryState(
                        hasFolders = folders.isNotEmpty(),
                        onAddFolder = { onNavigateToSetting() },
                        onScan = { scope.launch { repository.scanFolders() } },
                        title = "这里还没有内容",
                        description =
                            if (folders.isEmpty()) {
                                "添加一个媒体目录，CineWall 会自动扫描视频并整理海报墙。"
                            } else {
                                "没有符合当前筛选条件的条目，试试重新扫描。"
                            },
                    )
                }
            } else {
                LazyVerticalGrid(
                    modifier = Modifier.fillMaxSize(),
                    columns = GridCells.Adaptive(minSize = 148.dp),
                    contentPadding = PaddingValues(bottom = 56.dp, top = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        TvPosterCard(
                            item = item,
                            width = 148.dp,
                            showMeta = false,
                            onClick = { onOpenDetail(item) },
                        )
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            BottomBar(viewModel, items.size)
        }
    }

    if (pendingClearMedia) {
        ConfirmDialog(
            title = "清空媒体数据？",
            message = "将清空已扫描的媒体和季信息，不会删除硬盘上的文件，也不会移除已添加的媒体文件夹。",
            confirmLabel = "清空",
            onConfirm = {
                scope.launch { viewModel.clearMedia() }
                pendingClearMedia = false
            },
            onDismiss = { pendingClearMedia = false },
        )
    }
}

@Composable
private fun BottomBar(
    viewModel: LibraryViewModel,
    itemSize: Int,
) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .background(MaterialTheme.colorScheme.background),
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {}
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Row {
                BodyText("$itemSize 部")
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            LabelText(viewModel.status.collectAsState().value)
        }
    }
}
