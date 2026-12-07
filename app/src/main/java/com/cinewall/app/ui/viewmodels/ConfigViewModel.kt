package com.cinewall.app.ui.viewmodels

import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import com.cinewall.app.config.ConfigLoader
import com.cinewall.app.model.GlobalSnackBar
import com.cinewall.app.repository.ConfigRepository
import com.cinewall.app.repository.MediaRepository
import com.cinewall.app.ui.theme.ThemeMode
import com.cinewall.app.utils.FriendlyPath
import com.cinewall.app.utils.StoragePermissions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ConfigViewModel(
    private val app: AppViewModel,
) : ViewModel() {
    val rep: ConfigRepository = app.configRepository
    val mediaRepository: MediaRepository = app.mediaRepository

    companion object {
        fun factory(app: AppViewModel) =
            androidx.lifecycle.viewmodel.viewModelFactory {
                initializer { ConfigViewModel(app) }
            }
    }

    val themeModes =
        listOf(
            "跟随系统" to ThemeMode.SYSTEM.value,
            "明亮" to ThemeMode.LIGHT.value,
            "夜间" to ThemeMode.DARK.value,
        )
    val speeds = ConfigLoader.CONF.player.speeds.map { speed -> "${speed}x" to speed }

    // —— 主题配置 ——
    val themeMode =
        rep.themeMode.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.themeMode.default,
        )
    val themePalette =
        rep.themePalette.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.themePalette.default,
        )

    // —— 应用配置 ——
    val autoScanAfterStarted =
        rep.autoScanAfterStarted.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.autoScanAfterStarted.default,
        )
    val autoScrapAfterScan =
        rep.autoScrapAfterScan.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.autoScrapAfterScan.default,
        )
    val autoScrollDelay =
        rep.autoScrollDelay.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.autoScrollDelay.default,
        )

    // —— 刮削配置 ——
    val tmdbLanguage =
        rep.tmdbLanguage.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.tmdbLanguage.default,
        )

    // —— 播放器设置 ——
    val autoSubtitle: StateFlow<Boolean> =
        rep.autoSubtitle.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.autoSubtitle.default,
        )
    val playbackAutoNext =
        rep.playbackAutoNext.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackAutoNext.default,
        )
    val playbackRememberSpeed =
        rep.playbackRememberSpeed.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackRememberSpeed.default,
        )
    val playbackSpeed =
        rep.playbackSpeed.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackSpeed.default,
        )
    val playbackLongPressSpeed =
        rep.playbackLongPressSpeed.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackLongPressSpeed.default,
        )
    val playbackSeekStepSeconds =
        rep.playbackSeekStepSeconds.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackSeekStepSeconds.default,
        )
    val playbackScaleMode =
        rep.playbackScaleMode.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackScaleMode.default,
        )
    val playbackShowCurrentTime =
        rep.playbackShowCurrentTime.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackShowCurrentTime.default,
        )
    val playbackShowProgressInfo =
        rep.playbackShowProgressInfo.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackShowProgressInfo.default,
        )

    // —— 更新方法 ——

    fun updateAutoSubtitle(value: Boolean) {
        viewModelScope.launch { rep.autoSubtitle.set(value) }
    }

    fun updateAutoScanAfterStarted(value: Boolean) {
        viewModelScope.launch { rep.autoScanAfterStarted.set(value) }
    }

    fun updateAutoScrapAfterScan(value: Boolean) {
        viewModelScope.launch { rep.autoScrapAfterScan.set(value) }
    }

    fun updateAutoScrollDelay(value: Int) {
        viewModelScope.launch { rep.autoScrollDelay.set(value) }
    }

    fun updateThemeMode(value: Int) {
        viewModelScope.launch { rep.themeMode.set(value) }
    }

    fun updateThemePalette(value: String) {
        viewModelScope.launch { rep.themePalette.set(value) }
    }

    fun updateTmdbLanguage(value: String) {
        viewModelScope.launch { rep.tmdbLanguage.set(value) }
    }

    fun updatePlaybackAutoNext(value: Boolean) {
        viewModelScope.launch {
            rep.playbackAutoNext.set(value)
        }
    }

    fun updatePlaybackRememberSpeed(value: Boolean) {
        viewModelScope.launch {
            rep.playbackRememberSpeed.set(value)
        }
    }

    fun updatePlaybackSpeed(value: Float) {
        viewModelScope.launch {
            rep.playbackSpeed.set(value)
        }
    }

    fun updatePlaybackLongPressSpeed(value: Float) {
        viewModelScope.launch {
            rep.playbackLongPressSpeed.set(value)
        }
    }

    fun updatePlaybackSeekStepSeconds(value: Int) {
        viewModelScope.launch {
            rep.playbackSeekStepSeconds.set(value)
        }
    }

    fun updatePlaybackScaleMode(value: String) {
        viewModelScope.launch {
            rep.playbackScaleMode.set(value)
        }
    }

    fun updatePlaybackShowCurrentTime(value: Boolean) {
        viewModelScope.launch {
            rep.playbackShowCurrentTime.set(value)
        }
    }

    fun updatePlaybackShowProgressInfo(value: Boolean) {
        viewModelScope.launch {
            rep.playbackShowProgressInfo.set(value)
        }
    }

    val textSizes = ConfigLoader.CONF.ui.textSizes
    val textSize =
        rep.textSize.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.textSize.default,
        )

    fun updateTextSize(alias: String) {
        val size = textSizes[alias]
        if (size == null) {
            GlobalSnackBar.show("invalid text size alias: $alias")
            return
        }
        viewModelScope.launch { rep.textSize.set(alias) }
    }

    fun scrapeAll() {
        // 刮削是应用级长任务，交给 AppViewModel 执行：离开设置页或转屏都不会中断
        app.rescrapeAll()
    }

    val completeOnboarding =
        rep.completeOnboarding.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            false,
        )

    fun resetCompleteOnboarding() {
        viewModelScope.launch {
            rep.completeOnboarding.set(false)
        }
    }

    // —— 媒体文件夹 ——

    private val _folders = MutableStateFlow<List<String>>(emptyList())
    val folders: StateFlow<List<String>> = _folders.asStateFlow()

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()

    fun refreshFolders() {
        _folders.value = mediaRepository.loadScanFolders()
        app.refreshFolders()
    }

    /** 添加一个文件夹；已存在时返回 false */
    fun addFolder(path: String): Boolean {
        val current = mediaRepository.loadScanFolders().toMutableSet()
        if (!current.add(path)) return false
        mediaRepository.saveScanFolders(current.toList())
        refreshFolders()
        _status.value = "已添加：${FriendlyPath.folderLabel(path)}"
        return true
    }

    fun removeFolder(uri: String) {
        mediaRepository.removeScanFolder(uri)
        refreshFolders()
        _status.value = "已移除：${FriendlyPath.folderLabel(uri)}"
    }

    fun clearFolders() {
        mediaRepository.saveScanFolders(emptyList())
        refreshFolders()
        _status.value = "已清空文件夹列表"
    }

    // —— 存储权限 ——

    private val _mediaGranted = MutableStateFlow(false)
    val mediaGranted: StateFlow<Boolean> = _mediaGranted.asStateFlow()

    private val _allFilesGranted = MutableStateFlow(false)
    val allFilesGranted: StateFlow<Boolean> = _allFilesGranted.asStateFlow()

    fun refreshPermissions() {
        _mediaGranted.value = StoragePermissions.hasMediaPermissions(app.appContext)
        _allFilesGranted.value = StoragePermissions.hasAllFilesAccess(app.appContext)
    }

    /** 系统权限弹窗返回后调用 */
    fun onMediaPermissionResult(granted: Boolean) {
        refreshPermissions()
        _status.value = if (granted) "媒体文件读取权限已授予" else "未授予媒体文件读取权限"
    }

    /** 前往系统「所有文件访问」页面；返回给用户看的说明 */
    fun requestAllFilesAccess() {
        _status.value =
            StoragePermissions.allFilesAccessMessage(
                StoragePermissions.openAllFilesAccessSettings(app.appContext),
            )
    }

    /** 从系统设置页返回后刷新状态，避免用户再手动进出设置页 */
    fun onResume() {
        val media = StoragePermissions.hasMediaPermissions(app.appContext)
        val allFiles = StoragePermissions.hasAllFilesAccess(app.appContext)
        if (media != _mediaGranted.value || allFiles != _allFilesGranted.value) {
            _mediaGranted.value = media
            _allFilesGranted.value = allFiles
            if (allFiles) _status.value = "所有文件访问已授予"
        }
    }

    init {
        refreshFolders()
        refreshPermissions()
    }
}
