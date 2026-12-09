package com.byteman.kino.ui.viewmodels

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.byteman.kino.config.ConfigLoader
import com.byteman.kino.model.MediaItem
import com.byteman.kino.echohub.data.EchoHubHistoryStore
import com.byteman.kino.echohub.data.EchoHubRepository
import com.byteman.kino.model.ScanResult
import com.byteman.kino.repository.ConfigRepository
import com.byteman.kino.repository.LocalMediaRepository
import com.byteman.kino.repository.MediaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 应用级 ViewModel：持有仓库与主题/引导状态，
 * 并作为媒体库长任务的唯一执行者（扫描 / 刮削 / 清空）。
 *
 * 长任务放在这里而不是页面里的 ViewModel：切换页面或 Activity 重建都不会中断，
 * 状态（进度、进行中标志）也能在返回页面时继续显示。
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {
    val appContext = application.applicationContext
    val mediaRepository: MediaRepository = LocalMediaRepository(application)
    val configRepository = ConfigRepository(application)
    val echoHubRepository = EchoHubRepository(application, configRepository)
    val echoHubHistory = EchoHubHistoryStore(application)

    // DataStore 首次读取前为 null，MainActivity 据此保持启动画面
    val themeMode: StateFlow<Int?> =
        configRepository.themeMode.get().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val themePalette: StateFlow<String?> =
        configRepository.themePalette.get().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val textSize: StateFlow<String?> =
        configRepository.textSize.get().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val completeOnboarding: StateFlow<Boolean?> =
        configRepository.completeOnboarding.get().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * 全部可用媒体条目（未聚合，一集一条）。首页和媒体库共用这一份数据库订阅：
     * 两个页面各自订阅会让每次入库都重复查询整张表。
     */
    val allMedia: StateFlow<List<MediaItem>> =
        mediaRepository.getAllMedia().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // —— 媒体库任务状态 ——

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _scraping = MutableStateFlow(false)
    val scraping: StateFlow<Boolean> = _scraping.asStateFlow()

    val busy: Boolean get() = _scanning.value || _scraping.value

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _hasFolders = MutableStateFlow(false)
    val hasFolders: StateFlow<Boolean> = _hasFolders.asStateFlow()

    private var statusJob: Job? = null
    private var autoStartHandled = false

    init {
        refreshFolders()
    }

    fun refreshFolders() {
        _hasFolders.value = mediaRepository.loadScanFolders().isNotEmpty()
    }

    /** 首次进入主页后按设置执行「启动后自动扫描」；每个进程只执行一次 */
    fun autoStartIfNeeded() {
        if (autoStartHandled) return
        autoStartHandled = true
        viewModelScope.launch {
            if (!configRepository.autoScanAfterStarted.get().first()) return@launch
            if (mediaRepository.loadScanFolders().isEmpty()) return@launch
            runScan(autoScrape = true)
        }
    }

    fun scan() {
        if (busy) return
        viewModelScope.launch { runScan(autoScrape = true) }
    }

    fun scrapeUnscraped() {
        if (busy) return
        viewModelScope.launch { runScrapeUnscraped() }
    }

    /** 覆盖式重新刮削；刮削失败的条目保留原有元数据 */
    fun rescrapeAll() {
        if (busy) return
        viewModelScope.launch { runRescrapeAll() }
    }

    fun clearMedia() {
        if (busy) return
        viewModelScope.launch {
            mediaRepository.clearMedia()
            _status.value = "已清空媒体"
            clearStatusLater()
        }
    }

    private suspend fun runScan(autoScrape: Boolean) {
        _scanning.value = true
        val scanned: ScanResult? =
            try {
                mediaRepository.scanFolders { progress ->
                    _status.value = "扫描中…已发现 ${progress.found} 个视频"
                }.also { result ->
                    refreshFolders()
                    _status.value =
                        buildString {
                            append("扫描完成：新增 ${result.totalFound} 部")
                            if (result.restoredCount > 0) append("，恢复 ${result.restoredCount} 部")
                            if (result.removedCount > 0) append("，${result.removedCount} 个文件已不可用")
                        }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "scan failed", e)
                _status.value = "扫描失败，请检查媒体目录的访问权限"
                null
            } finally {
                _scanning.value = false
            }
        val newCount = scanned?.totalFound ?: 0
        val shouldScrape =
            autoScrape &&
                newCount > 0 &&
                configRepository.autoScrapAfterScan.get().first()
        if (shouldScrape) {
            runScrapeUnscraped()
        } else {
            clearStatusLater()
        }
    }

    private suspend fun runScrapeUnscraped() {
        if (!scraperConfigured) {
            _status.value = "未配置 TMDb / 豆瓣 API Key，无法刮削"
            clearStatusLater(4_000)
            return
        }
        _scraping.value = true
        try {
            val count = mediaRepository.scrapeAllUnscraped { percent -> _status.value = "刮削中 $percent%" }
            _status.value = if (count > 0) "刮削完成：$count 部" else "没有需要刮削的条目"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "scrape failed", e)
            _status.value = "刮削失败：${e.message ?: "网络异常"}"
        } finally {
            _scraping.value = false
        }
        clearStatusLater()
    }

    private suspend fun runRescrapeAll() {
        if (!scraperConfigured) {
            _status.value = "未配置 TMDb / 豆瓣 API Key，无法刮削"
            clearStatusLater(4_000)
            return
        }
        _scraping.value = true
        try {
            val count = mediaRepository.scrapeAll(force = true) { percent -> _status.value = "重新刮削中 $percent%" }
            _status.value = "重新刮削完成：$count 部"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "rescrape failed", e)
            _status.value = "重新刮削失败：${e.message ?: "网络异常"}"
        } finally {
            _scraping.value = false
        }
        clearStatusLater()
    }

    private val scraperConfigured: Boolean
        get() {
            val conf = ConfigLoader.CONF
            return !conf.tmdb.apiKey.isNullOrBlank() || !conf.douban.apiKey.isNullOrBlank()
        }

    private fun clearStatusLater(delayMs: Long = 2_500) {
        statusJob?.cancel()
        statusJob =
            viewModelScope.launch {
                delay(delayMs)
                _status.value = ""
            }
    }

    private companion object {
        const val TAG = "AppViewModel"
    }
}
