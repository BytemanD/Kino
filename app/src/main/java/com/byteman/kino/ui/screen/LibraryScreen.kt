package com.byteman.kino.ui.screen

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import com.byteman.kino.model.MediaItem
import com.byteman.kino.ui.components.BodyText
import com.byteman.kino.ui.components.ChipGroup
import com.byteman.kino.ui.components.ConfirmDialog
import com.byteman.kino.ui.components.DefaultBtn
import com.byteman.kino.ui.components.EmptyLibraryState
import com.byteman.kino.ui.components.LabelText
import com.byteman.kino.ui.components.SpacedRow
import com.byteman.kino.ui.components.TvPosterCard
import com.byteman.kino.ui.viewmodels.AppViewModel
import com.byteman.kino.ui.viewmodels.LibraryViewModel
import com.byteman.kino.ui.viewmodels.activityViewModel

@Composable
fun LibraryScreen(
    appViewModel: AppViewModel,
    modifier: Modifier = Modifier,
    initialKind: String = "all",
    onOpenDetail: (MediaItem) -> Unit,
    onNavigateToSetting: () -> Unit,
    viewModel: LibraryViewModel = activityViewModel(factory = LibraryViewModel.factory(appViewModel, initialKind)),
) {
    var pendingClearMedia by remember { mutableStateOf(false) }

    val items by viewModel.items.collectAsStateWithLifecycle()
    val kind by viewModel.kind.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val progressByCard by viewModel.progressByCard.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val scraping by viewModel.scraping.collectAsStateWithLifecycle()
    val folders by viewModel.hasFolders.collectAsStateWithLifecycle()

    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp),
    ) {
        Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Spacer(Modifier.height(8.dp))
            SpacedRow {
                ChipGroup(
                    viewModel.kindLabels,
                    onChanged = { v -> viewModel.selectKind(v) },
                    label = "类别:",
                    defaultSelected = kind,
                )
                Spacer(Modifier.weight(1f))
                DefaultBtn(
                    { viewModel.scan() },
                    label = "扫描",
                    enabled = !scanning,
                )
                DefaultBtn(
                    { viewModel.scrape() },
                    label = "刮削",
                    enabled = !scraping,
                )
                DefaultBtn(
                    { pendingClearMedia = true },
                    label = "清空媒体",
                    enabled = !scanning && !scraping,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChipGroup(
                    viewModel.sortLabels,
                    onChanged = { v -> viewModel.selectSort(v) },
                    label = "排序:",
                    defaultSelected = sort,
                )
                Spacer(Modifier.weight(1f))
                SearchField(query, onQueryChange = { viewModel.updateQuery(it) })
            }
            ChipGroup(
                viewModel.filterLabels,
                onChanged = { v -> viewModel.selectFilter(v) },
                label = "筛选:",
                defaultSelected = filter,
            )
            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyLibraryState(
                        hasFolders = folders,
                        onAddFolder = { onNavigateToSetting() },
                        onScan = { viewModel.scan() },
                        title = "这里还没有内容",
                        description =
                            when {
                                !folders -> "添加一个媒体目录，Kino 会自动扫描视频并整理海报墙。"
                                query.isNotBlank() -> "没有匹配「${query.trim()}」的条目，试试其它关键字。"
                                else -> "没有符合当前筛选条件的条目，试试重新扫描。"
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
                        val progress = progressByCard[item.id]
                        TvPosterCard(
                            item = item,
                            width = 148.dp,
                            showMeta = false,
                            watchFraction = progress?.fraction ?: 0f,
                            completed = progress?.completed == true,
                            onClick = { onOpenDetail(item) },
                        )
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            BottomBar(status, items.size)
        }
    }

    if (pendingClearMedia) {
        ConfirmDialog(
            title = "清空媒体数据？",
            message = "将清空已扫描的媒体和季信息，不会删除硬盘上的文件，也不会移除已添加的媒体文件夹。",
            confirmLabel = "清空",
            onConfirm = {
                viewModel.clearMedia()
                pendingClearMedia = false
            },
            onDismiss = { pendingClearMedia = false },
        )
    }
}

@Composable
private fun BottomBar(
    status: String,
    itemSize: Int,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {}
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Row {
                BodyText("$itemSize 部", color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            LabelText(status)
        }
    }
}

/** 媒体库搜索框：匹配刮削标题 / 文件名；有关键字时显示一键清空。 */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { LabelText("搜索片名…") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "清空搜索")
                }
            }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.width(300.dp).heightIn(min = 52.dp),
    )
}
