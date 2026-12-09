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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.byteman.kino.echohub.model.EchoHubCategory
import com.byteman.kino.echohub.model.EchoHubFilterGroup
import com.byteman.kino.echohub.model.EchoHubHistoryEntry
import com.byteman.kino.echohub.model.EchoHubHome
import com.byteman.kino.echohub.model.EchoHubMovie
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.PlaybackProgress
import com.byteman.kino.ui.components.ChipGroup
import com.byteman.kino.ui.components.DefaultBtn
import com.byteman.kino.ui.components.HeadlineText
import com.byteman.kino.ui.components.HeroCarousel
import com.byteman.kino.ui.components.MediaShelf
import com.byteman.kino.ui.components.TextSize
import com.byteman.kino.ui.components.TitleText
import com.byteman.kino.ui.components.TvChipRow
import com.byteman.kino.ui.components.TvPosterCard
import com.byteman.kino.ui.viewmodels.AppViewModel
import com.byteman.kino.ui.viewmodels.EchoHubViewModel

/**
 * 在线子功能首页：推荐 / 片库 / 历史。
 *
 * 内容与本地媒体库完全分离，卡片只借用 Kino 现有的 Compose for TV 组件。
 */
@Composable
fun EchoHubScreen(
    appViewModel: AppViewModel,
    onOpenDetail: (String) -> Unit,
    onPlay: (movieId: String, sourceIndex: Int, episodeIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EchoHubViewModel = viewModel(factory = EchoHubViewModel.factory(appViewModel)),
) {
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val origin by viewModel.origin.collectAsStateWithLifecycle()
    val home by viewModel.home.collectAsStateWithLifecycle()
    val homeLoading by viewModel.homeLoading.collectAsStateWithLifecycle()
    val homeError by viewModel.homeError.collectAsStateWithLifecycle()
    val todayUpdates by viewModel.todayUpdates.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val selectedCategoryId by viewModel.selectedCategoryId.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val libraryLoading by viewModel.libraryLoading.collectAsStateWithLifecycle()
    val libraryError by viewModel.libraryError.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val page by viewModel.page.collectAsStateWithLifecycle()
    val pageCount by viewModel.pageCount.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.start() }

    val progressByMovie =
        history.associate { entry ->
            entry.movieId to
                PlaybackProgress(
                    lastPlayedAt = entry.updatedAt,
                    completed = entry.fraction >= 0.98f,
                    aggregateFraction = entry.fraction,
                )
        }

    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
//                HeadlineText("在线影院", color = MaterialTheme.colorScheme.onSurface)
//                Spacer(Modifier.weight(1f))
                ChipGroup(
                    items = EchoHubViewModel.Tab.entries.map { it.label },
                    onChanged = { index -> viewModel.selectTab(EchoHubViewModel.Tab.entries[index]) },
                    defaultSelected = tab.ordinal,
                )
            }
            Spacer(Modifier.height(12.dp))

            if (!enabled) {
                EchoHubMessage(
                    message = "在线功能未启用。\n请在「设置 → 在线」中开启后使用。",
                )
                return@Column
            }

            when (tab) {
                EchoHubViewModel.Tab.RECOMMEND ->
                    RecommendPane(
                        home = home,
                        origin = origin,
                        loading = homeLoading,
                        error = homeError,
                        todayUpdates = todayUpdates,
                        progressByMovie = progressByMovie,
                        onRetry = { viewModel.refreshCurrent() },
                        onOpenDetail = onOpenDetail,
                        onPlay = onPlay,
                        onSeeAll = { navId -> viewModel.openCategory(navId) },
                    )

                EchoHubViewModel.Tab.LIBRARY ->
                    LibraryPane(
                        origin = origin,
                        categories = categories,
                        selectedCategoryId = selectedCategoryId,
                        items = library,
                        loading = libraryLoading,
                        error = libraryError,
                        filters = filters,
                        page = page,
                        pageCount = pageCount,
                        progressByMovie = progressByMovie,
                        onSelectCategory = { viewModel.selectCategory(it) },
                        onSelectFilter = { key, value -> viewModel.selectFilter(key, value) },
                        onOpenDetail = { movie -> onOpenDetail(movie.id) },
                        onRetry = { viewModel.refreshCurrent() },
                        onLoadMore = { viewModel.loadMore() },
                    )

                EchoHubViewModel.Tab.HISTORY ->
                    HistoryPane(
                        history = history,
                        onOpenDetail = onOpenDetail,
                    )
            }
        }
    }
}

@Composable
private fun RecommendPane(
    home: EchoHubHome?,
    origin: String,
    loading: Boolean,
    error: String?,
    todayUpdates: List<EchoHubMovie>,
    progressByMovie: Map<String, PlaybackProgress>,
    onRetry: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onPlay: (String, Int, Int) -> Unit,
    onSeeAll: (Int) -> Unit,
) {
    val data = home
    when {
        data == null && loading -> EchoHubMessage("正在加载推荐…")
        data == null && error != null -> EchoHubMessage(error, onRetry = onRetry)
        data == null -> EchoHubMessage("在线源暂时没有推荐内容。", onRetry = onRetry)
        else -> {
            // 轮播优先用 /home 的 banners（和源站一致，解析时用可播放的 mid）；
            // banners 为空时退回分类楼层里的影片。
            val heroSource = data.banners.ifEmpty { data.sections.flatMap { it.movies } }
            val heroItems =
                heroSource
                    .distinctBy { it.id }
                    .filter { it.id.isNotBlank() }
                    .take(10)
                    .map { it.toMediaItem(origin) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                if (heroItems.isNotEmpty()) {
                    HeroCarousel(
                        items = heroItems,
                        onPlay = { item -> onPlay(item.id, 0, 0) },
                        onDetails = { item -> onOpenDetail(item.id) },
                    )
                    Spacer(Modifier.height(20.dp))
                }
                if (todayUpdates.isNotEmpty()) {
                    MediaShelf(
                        title = "今日更新",
                        // 更新行更有用的是「第 x 集 / 第 x 期」而不是年份
                        items = todayUpdates.map { it.toTodayUpdateItem(origin) },
                        onOpen = { item -> onOpenDetail(item.id) },
                        progressFor = { item -> progressByMovie[item.id] },
                    )
                    Spacer(Modifier.height(22.dp))
                }
                data.sections.forEach { section ->
                    if (section.movies.isNotEmpty()) {
                        MediaShelf(
                            title = section.title,
                            items = section.movies.map { it.toMediaItem(origin) },
                            onOpen = { item -> onOpenDetail(item.id) },
                            onSeeAll =
                                if (section.navId > 0) {
                                    { onSeeAll(section.navId) }
                                } else {
                                    null
                                },
                            progressFor = { item -> progressByMovie[item.id] },
                        )
                        Spacer(Modifier.height(22.dp))
                    }
                }
                Spacer(Modifier.height(48.dp))
            }
        }
    }
}

@Composable
private fun LibraryPane(
    origin: String,
    categories: List<EchoHubCategory>,
    selectedCategoryId: Int,
    items: List<EchoHubMovie>,
    loading: Boolean,
    error: String?,
    filters: List<EchoHubFilterGroup>,
    page: Int,
    pageCount: Int,
    progressByMovie: Map<String, PlaybackProgress>,
    onSelectCategory: (EchoHubCategory) -> Unit,
    onSelectFilter: (String, String) -> Unit,
    onOpenDetail: (EchoHubMovie) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        if (categories.isNotEmpty()) {
            val selectedIndex = categories.indexOfFirst { it.id == selectedCategoryId }.coerceAtLeast(0)
            ChipGroup(
                items = categories.map { it.name },
                onChanged = { index -> onSelectCategory(categories[index]) },
                defaultSelected = selectedIndex,
                label = "分类:",
            )
        }
        if (filters.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            LibraryFilterBar(filters = filters, onSelect = onSelectFilter)
        }
        Spacer(Modifier.height(8.dp))

        when {
            items.isEmpty() && loading -> EchoHubMessage("正在加载片库…")
            items.isEmpty() && error != null -> EchoHubMessage(error, onRetry = onRetry)
            items.isEmpty() -> EchoHubMessage("这个分类下暂时没有内容。", onRetry = onRetry)
            else -> {
                LazyVerticalGrid(
                    modifier = Modifier.fillMaxSize(),
                    columns = GridCells.Adaptive(minSize = 148.dp),
                    contentPadding = PaddingValues(top = 20.dp, bottom = 56.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    items(items, key = { it.id }) { movie ->
                        TvPosterCard(
                            item = movie.toMediaItem(origin),
                            width = 148.dp,
                            showMeta = false,
                            onClick = { onOpenDetail(movie) },
                            watchFraction = progressByMovie[movie.id]?.fraction ?: 0f,
                            completed = progressByMovie[movie.id]?.completed == true,
                        )
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            when {
                                loading -> TitleText("加载中…")
                                page < pageCount -> DefaultBtn(onLoadMore, label = "加载更多")
                                else -> TitleText("已经到底了", size = TextSize.Small)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 片库筛选条：默认只占一行，点开某个筛选组后在其下方展开可横滚的选项。
 * 这样年份这种长列表不会一直占用海报区高度。
 */
@Composable
private fun LibraryFilterBar(
    filters: List<EchoHubFilterGroup>,
    onSelect: (String, String) -> Unit,
) {
    val groups =
        LIBRARY_FILTER_KEYS.mapNotNull { key ->
            filters.firstOrNull { it.key.equals(key, ignoreCase = true) }
        }
    if (groups.isEmpty()) return

    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val expanded = groups.firstOrNull { it.key == expandedKey }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "筛选:",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(4.dp))
            TvChipRow(
                items = groups.map { group -> "${group.displayTitle()}: ${group.selectedName()}" },
                selectedIndex = groups.indexOfFirst { it.key == expandedKey },
                onSelect = { index ->
                    val key = groups[index].key
                    expandedKey = if (expandedKey == key) null else key
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (expanded != null) {
            Spacer(Modifier.height(4.dp))
            TvChipRow(
                items = expanded.options.map { it.name },
                selectedIndex = expanded.options.indexOfFirst { it.value == expanded.selectedValue },
                onSelect = { index ->
                    onSelect(expanded.key, expanded.options[index].value)
                    // 选完收起，把空间还给海报墙
                    expandedKey = null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun EchoHubFilterGroup.displayTitle(): String =
    when (key.lowercase()) {
        "year" -> "年份"
        "area" -> "地区"
        "plot" -> "类型"
        "sort" -> "排序"
        else -> title.ifBlank { key }
    }

private fun EchoHubFilterGroup.selectedName(): String =
    options.firstOrNull { it.value == selectedValue }?.name
        ?: options.firstOrNull()?.name
        .orEmpty()

/** 片库筛选的展示顺序；服务端还会返回语言 / 子分类，这里按需求只展示四项。 */
private val LIBRARY_FILTER_KEYS = listOf("Year", "Area", "Plot", "Sort")

@Composable
private fun HistoryPane(
    history: List<EchoHubHistoryEntry>,
    onOpenDetail: (String) -> Unit,
) {
    if (history.isEmpty()) {
        EchoHubMessage("还没有在线观看记录。\n从推荐或片库打开一部影片开始观看。")
        return
    }
    LazyVerticalGrid(
        modifier = Modifier.fillMaxSize(),
        columns = GridCells.Adaptive(minSize = 148.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(history, key = { it.movieId }) { entry ->
            val item: MediaItem =
                entry.toMediaItem().copy(subtitle = entry.historyMetaText())
            TvPosterCard(
                item = item,
                width = 148.dp,
                showMeta = true,
                onClick = { onOpenDetail(entry.movieId) },
                watchFraction = entry.fraction,
                completed = entry.fraction >= 0.98f,
            )
        }
    }
}

/** 今日更新：卡片副标题用源站的更新备注（第 x 集 / 第 x 期），比年份更有信息量。 */
private fun EchoHubMovie.toTodayUpdateItem(origin: String): MediaItem {
    val item = toMediaItem(origin)
    return item.copy(subtitle = remarks.ifBlank { item.subtitle })
}

/** 历史卡片副标题：「第 x 集 · 继续观看 / 已看完」。 */
private fun EchoHubHistoryEntry.historyMetaText(): String {
    val episode =
        episodeLabel.ifBlank { remarks }
            .takeIf { it.isNotBlank() && it != "正片" }
    val state =
        when {
            fraction >= 0.98f -> "已看完"
            positionMs > 0L -> "继续观看"
            else -> "未开始"
        }
    return listOfNotNull(episode, state).joinToString(" · ")
}

@Composable
private fun EchoHubMessage(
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
