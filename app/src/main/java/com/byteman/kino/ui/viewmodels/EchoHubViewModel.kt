package com.byteman.kino.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.byteman.kino.echohub.data.EchoHubHistoryStore
import com.byteman.kino.echohub.data.EchoHubRepository
import com.byteman.kino.echohub.model.EchoHubCategory
import com.byteman.kino.echohub.model.EchoHubFilterGroup
import com.byteman.kino.echohub.model.EchoHubHome
import com.byteman.kino.echohub.model.EchoHubMovie
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * “在线”页状态：推荐 / 片库 / 历史。
 *
 * 推荐来自 /home，片库来自 /categories + /films/filter（分页追加），
 * 历史直接读 [EchoHubHistoryStore] 的持久化快照。
 */
class EchoHubViewModel(
    private val repository: EchoHubRepository,
    historyStore: EchoHubHistoryStore,
) : ViewModel() {
    enum class Tab(
        val label: String,
    ) {
        RECOMMEND("推荐"),
        LIBRARY("片库"),
        HISTORY("播放历史"),
    }

    val history = historyStore.entries

    private val _tab = MutableStateFlow(Tab.RECOMMEND)
    val tab = _tab.asStateFlow()

    private val _enabled = MutableStateFlow(true)
    val enabled = _enabled.asStateFlow()

    private val _origin = MutableStateFlow("")
    val origin = _origin.asStateFlow()

    private val _home = MutableStateFlow<EchoHubHome?>(null)
    val home = _home.asStateFlow()

    private val _homeLoading = MutableStateFlow(true)
    val homeLoading = _homeLoading.asStateFlow()

    private val _homeError = MutableStateFlow<String?>(null)
    val homeError = _homeError.asStateFlow()

    /** 今日更新：各分类最近更新的混合列表（附加行，失败时静默为空） */
    private val _todayUpdates = MutableStateFlow<List<EchoHubMovie>>(emptyList())
    val todayUpdates = _todayUpdates.asStateFlow()

    private val _todayLoading = MutableStateFlow(false)
    val todayLoading = _todayLoading.asStateFlow()

    private val _categories = MutableStateFlow<List<EchoHubCategory>>(emptyList())
    val categories = _categories.asStateFlow()

    private val _selectedCategoryId = MutableStateFlow(0)
    val selectedCategoryId = _selectedCategoryId.asStateFlow()

    private val _library = MutableStateFlow<List<EchoHubMovie>>(emptyList())
    val library = _library.asStateFlow()

    /** 服务端返回的筛选组（年份 / 地区 / 类型 / 排序） */
    private val _filters = MutableStateFlow<List<EchoHubFilterGroup>>(emptyList())
    val filters = _filters.asStateFlow()

    /** 当前选中的筛选值，key 与服务端 sortList 一致（Year / Area / Plot / Sort） */
    private val selectedFilters = MutableStateFlow<Map<String, String>>(emptyMap())

    private val _libraryLoading = MutableStateFlow(true)
    val libraryLoading = _libraryLoading.asStateFlow()

    private val _libraryError = MutableStateFlow<String?>(null)
    val libraryError = _libraryError.asStateFlow()

    private val _page = MutableStateFlow(1)
    val page = _page.asStateFlow()

    private val _pageCount = MutableStateFlow(1)
    val pageCount = _pageCount.asStateFlow()

    private var started = false
    private var homeJob: Job? = null
    private var todayJob: Job? = null
    private var libraryJob: Job? = null

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            _enabled.value = repository.enabled()
            _origin.value = repository.origin()
        }
        loadHome()
    }

    fun selectTab(tab: Tab) {
        _tab.value = tab
        when (tab) {
            Tab.RECOMMEND -> if (_home.value == null) loadHome()
            Tab.LIBRARY -> ensureLibrary()
            Tab.HISTORY -> Unit
        }
    }

    fun refreshCurrent() {
        when (_tab.value) {
            Tab.RECOMMEND -> loadHome()
            Tab.LIBRARY -> {
                val category = _categories.value.firstOrNull { it.id == _selectedCategoryId.value }
                if (category != null) loadLibraryPage(category, 1) else ensureLibrary(force = true)
            }
            Tab.HISTORY -> Unit
        }
    }

    /** 从推荐楼层的“全部”进入片库，并直接定位到该分类。 */
    fun openCategory(navId: Int) {
        viewModelScope.launch {
            ensureCategories()
            val target = _categories.value.firstOrNull { it.id == navId } ?: return@launch
            _tab.value = Tab.LIBRARY
            resetCategoryFilters()
            loadLibraryPage(target, 1)
        }
    }

    fun selectCategory(category: EchoHubCategory) {
        if (_selectedCategoryId.value == category.id && _library.value.isNotEmpty()) return
        if (_selectedCategoryId.value != category.id) resetCategoryFilters()
        loadLibraryPage(category, 1)
    }

    /** 选中片库筛选条件；空值表示「全部」。 */
    fun selectFilter(key: String, value: String) {
        val category = _categories.value.firstOrNull { it.id == _selectedCategoryId.value } ?: return
        val next = selectedFilters.value.toMutableMap()
        if (value.isBlank()) next.remove(key) else next[key] = value
        selectedFilters.value = next
        // 先更新界面上的选中态，请求失败时筛选条也不会显示成旧值
        _filters.value =
            _filters.value.map { group ->
                if (group.key == key) group.copy(selectedValue = value) else group
            }
        loadLibraryPage(category, 1)
    }

    /** 切换分类时清空年份 / 地区 / 类型，只保留排序偏好。 */
    private fun resetCategoryFilters() {
        _filters.value = emptyList()
        selectedFilters.value =
            selectedFilters.value.filterKeys { it.equals("Sort", ignoreCase = true) }
    }

    fun loadMore() {
        if (_libraryLoading.value || _page.value >= _pageCount.value) return
        val category = _categories.value.firstOrNull { it.id == _selectedCategoryId.value } ?: return
        loadLibraryPage(category, _page.value + 1, append = true)
    }

    private suspend fun ensureCategories() {
        if (_categories.value.isNotEmpty()) return
        try {
            _categories.value = repository.libraryCategories()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _libraryError.value = e.message ?: "加载分类失败"
        }
    }

    private fun ensureLibrary(force: Boolean = false) {
        if (!force && _library.value.isNotEmpty()) return
        viewModelScope.launch {
            _libraryError.value = null
            ensureCategories()
            val target =
                _categories.value.firstOrNull { it.id == _selectedCategoryId.value }
                    ?: _categories.value.firstOrNull()
            if (target != null) loadLibraryPage(target, 1)
        }
    }

    private fun loadHome() {
        homeJob?.cancel()
        homeJob =
            viewModelScope.launch {
                _homeLoading.value = true
                _homeError.value = null
                try {
                    _home.value = repository.home()
                    if (_origin.value.isBlank()) _origin.value = repository.origin()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _homeError.value = e.message ?: "加载推荐失败"
                } finally {
                    _homeLoading.value = false
                }
            }
        loadTodayUpdates()
    }

    private fun loadTodayUpdates() {
        todayJob?.cancel()
        todayJob =
            viewModelScope.launch {
                _todayLoading.value = true
                try {
                    _todayUpdates.value = repository.latestUpdates().take(TODAY_UPDATE_LIMIT)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 今日更新是附加行，失败时保持为空，不影响主推荐
                    _todayUpdates.value = emptyList()
                } finally {
                    _todayLoading.value = false
                }
            }
    }

    private fun loadLibraryPage(
        category: EchoHubCategory,
        page: Int,
        append: Boolean = false,
    ) {
        libraryJob?.cancel()
        libraryJob =
            viewModelScope.launch {
                _selectedCategoryId.value = category.id
                _libraryLoading.value = true
                _libraryError.value = null
                // 切分类 / 刷新时先清空旧内容，避免上一分类的列表停留在原来的滚动位置
                if (!append) _library.value = emptyList()
                try {
                    val result =
                        repository.filter(
                            pid = category.id,
                            page = page,
                            filters = selectedFilters.value,
                        )
                    _library.value = if (append) _library.value + result.items else result.items
                    _page.value = result.page
                    _pageCount.value = result.pageCount
                    _filters.value = result.filters
                    // 以服务端回显为准，避免「全部」等空值一直留在请求里
                    selectedFilters.value =
                        result.filters
                            .mapNotNull { group ->
                                group.selectedValue.takeIf { it.isNotBlank() }?.let { group.key to it }
                            }
                            .toMap()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!append) _library.value = emptyList()
                    _libraryError.value = e.message ?: "加载片库失败"
                } finally {
                    _libraryLoading.value = false
                }
            }
    }

    companion object {
        /** 今日更新行最多展示的数量（MediaShelf 本身只显示前 14 个） */
        private const val TODAY_UPDATE_LIMIT = 14

        fun factory(app: AppViewModel) =
            viewModelFactory {
                initializer { EchoHubViewModel(app.echoHubRepository, app.echoHubHistory) }
            }
    }
}
