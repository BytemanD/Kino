package com.byteman.kino.ui.viewmodels

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.byteman.kino.config.ConfigLoader
import com.byteman.kino.model.MediaItem
import com.byteman.kino.playback.PlaybackSource
import com.byteman.kino.repository.ConfigRepository
import com.byteman.kino.ui.player.AdjustmentInfo
import com.byteman.kino.ui.player.AdjustmentKind
import com.byteman.kino.ui.player.EpisodeOption
import com.byteman.kino.ui.player.PlayerController
import com.byteman.kino.ui.player.TrackOption
import com.byteman.kino.ui.player.formatTime
import com.byteman.kino.utils.SubtitleFinder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import androidx.media3.common.MediaItem as ExoMediaItem

@OptIn(UnstableApi::class)
enum class ScaleMode(
    val label: String,
    val value: Int,
) {
    FIT("适应画面", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("铺满屏幕", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM("裁剪填充", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    ;

    companion object {
        fun from(value: String?): ScaleMode = ScaleMode.entries.find { it.name == value } ?: FIT
    }
}

/** 横向拖动时的 seek 预览（松手才真正跳转） */
data class SeekPreview(
    val targetMs: Long,
    val deltaMs: Long,
    val text: String,
)

/** 长按遥控器左右键时的轻量进度指示（不显示底部控制条）。 */
data class SeekIndicator(
    val positionMs: Long,
    val durationMs: Long,
    val forward: Boolean,
    val stepMs: Long,
)

/** 播放失败时展示给用户的信息。 */
data class PlaybackErrorInfo(
    val message: String,
    val canRetry: Boolean = true,
)

/** 播放中的媒体信息（视频/音频的编码与规格），设置面板「媒体信息」展示。 */
data class MediaInfo(
    val video: String?,
    val audio: String?,
)

/** 一集播放结束后的下一集倒计时。 */
data class NextEpisodePrompt(
    val label: String,
    val secondsLeft: Int,
)

/**
 * 播放器 ViewModel：持有 PlayerController 与全部播放状态。
 *
 * - 播放器由 ViewModel 持有而不是 remember：跨 Activity 重建存活，
 *   离开播放页（返回栈条目销毁）时 onCleared 统一释放。
 * - 「开始播放」只由 mediaId 变化触发；刮削 / 扫描等数据刷新不会让正在播放的内容重播。
 * - 遥控器按键、返回键、亮度音量、seek 计时等非绘制逻辑都在这里，界面只负责渲染。
 */
class PlayerViewModel(
    appContext: Context,
    private val rep: ConfigRepository,
    private val playbackSource: PlaybackSource,
    initialMediaId: String,
) : ViewModel() {
    private val appContext = appContext.applicationContext

    // 字幕时间轴偏移（毫秒）：正值延后、负值提前；声明在 controller 之前，字幕解析工厂每次解析时读取
    private val _subtitleOffsetMs = MutableStateFlow(0L)
    val subtitleOffsetMs = _subtitleOffsetMs.asStateFlow()

    val controller = PlayerController(appContext, subtitleOffsetUs = { _subtitleOffsetMs.value * 1000 })

    val episodes = MutableStateFlow<List<MediaItem>>(emptyList())

    private val _toastMessage = MutableStateFlow("")
    val toastMessage = _toastMessage.asStateFlow()

    private val _rootFocus = MutableStateFlow(androidx.compose.ui.focus.FocusRequester())
    val rootFocus = _rootFocus.asStateFlow()

    private val _controlFocus = MutableStateFlow(androidx.compose.ui.focus.FocusRequester())
    val controlFocus = _controlFocus.asStateFlow()
    private val _menuFocus = MutableStateFlow(androidx.compose.ui.focus.FocusRequester())
    val menuFocus = _menuFocus.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)

    /** 播放意图：缓冲、seek 期间仍为 true，只有用户暂停/失去音频焦点才为 false。 */
    private val _playWhenReady = MutableStateFlow(false)
    val playWhenReady = _playWhenReady.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering = _isBuffering.asStateFlow()

    private val _playbackError = MutableStateFlow<PlaybackErrorInfo?>(null)
    val playbackError = _playbackError.asStateFlow()

    private val _nextEpisodePrompt = MutableStateFlow<NextEpisodePrompt?>(null)
    val nextEpisodePrompt = _nextEpisodePrompt.asStateFlow()
    private var nextEpisodeJob: Job? = null

    private val _showPanel = MutableStateFlow(false)
    private val _showControl = MutableStateFlow(true)

    val showPanel = _showPanel.asStateFlow()
    val showControl = _showControl.asStateFlow()

    private val _controlInteractionTick = MutableStateFlow(0)
    val controlInteractionTick = _controlInteractionTick.asStateFlow()

    fun noteControlInteraction() {
        _controlInteractionTick.value++
    }

    private val _panelInteractionTick = MutableStateFlow(0)
//    val panelInteractionTick = _panelInteractionTick.asStateFlow()

    fun notePanelInteraction() {
        _panelInteractionTick.value++
    }

    fun openPanel() {
        refreshTracks()
        _showPanel.value = true
        notePanelInteraction()
    }

    fun closePanel() {
        _showPanel.value = false
        rootFocus.value.requestFocus()
        setCloseControlJustNow(false)
    }

    fun openControl() {
        _showControl.value = true
        noteControlInteraction()
    }

    private val _closeControlJustNow = MutableStateFlow(false)
//    val closeControlJustNow = _closeControlJustNow.asStateFlow()

    fun setCloseControlJustNow(v: Boolean) {
        _closeControlJustNow.value = v
    }

    fun closeControl(closeJustNow: Boolean = true) {
        _showControl.value = false
        controlFocus.value.freeFocus()
        rootFocus.value.requestFocus()
        setCloseControlJustNow(closeJustNow)
    }

    fun togglePanel() {
        if (showPanel.value) {
            closePanel()
        } else {
            openPanel()
            closeControl()
        }
    }

    fun toggleControl() {
        if (showControl.value) {
            closeControl()
        } else {
            openControl()
            closePanel()
        }
    }

    private val _currentMedia = MutableStateFlow<MediaItem?>(null)
    val currentMedia = _currentMedia.asStateFlow()

    /** 在线源加载播放信息失败时展示在这里；本地条目不存在同样走这个状态。 */
    private val _loadError = MutableStateFlow<String?>(null)
    val loadError = _loadError.asStateFlow()

    private val _episodeOptions = MutableStateFlow<List<EpisodeOption>>(emptyList())
    val episodeOptions = _episodeOptions.asStateFlow()

    private val _episodePickerVisible = MutableStateFlow(false)
    val episodePickerVisible = _episodePickerVisible.asStateFlow()

    /** 当前要播放的媒体 id；换集 = 改这个值，由 init 里的收集器驱动加载与播放 */
    private val mediaIdFlow = MutableStateFlow(initialMediaId)

    private val currentEpisodeIndex: Int
        get() = episodes.value.indexOfFirst { it.id == mediaIdFlow.value }

    val previousEpisodeId: String?
        get() = currentEpisodeIndex.takeIf { it > 0 }?.let { episodes.value[it - 1].id }

    val nextEpisodeId: String?
        get() = currentEpisodeIndex.takeIf { it >= 0 }?.let { episodes.value.getOrNull(it + 1)?.id }

    fun switchToEpisode(id: String) {
        cancelNextEpisodeCountdown()
        if (id == mediaIdFlow.value) {
            _episodePickerVisible.value = false
            return
        }
        if (episodes.value.none { it.id == id }) return
        mediaIdFlow.value = id
        _episodePickerVisible.value = false
    }

    fun playPreviousEpisode() {
        noteControlInteraction()
        val id = previousEpisodeId
        if (id == null) {
            showToast("没有上一集了")
            return
        }
        switchToEpisode(id)
    }

    fun playNextEpisode() {
        noteControlInteraction()
        val id = nextEpisodeId
        if (id == null) {
            showToast("没有下一集了")
            return
        }
        switchToEpisode(id)
    }

    private fun startNextEpisodeCountdown(
        id: String,
        label: String,
    ) {
        nextEpisodeJob?.cancel()
        nextEpisodeJob =
            viewModelScope.launch {
                for (seconds in NEXT_EPISODE_COUNTDOWN_SECONDS downTo 1) {
                    _nextEpisodePrompt.value = NextEpisodePrompt(label, seconds)
                    delay(1_000.milliseconds)
                }
                nextEpisodeJob = null
                _nextEpisodePrompt.value = null
                switchToEpisode(id)
            }
    }

    fun cancelNextEpisodeCountdown() {
        nextEpisodeJob?.cancel()
        nextEpisodeJob = null
        _nextEpisodePrompt.value = null
    }

    private fun onPlaybackEnded() {
        saveCurrentProgress(controller.duration, controller.duration)
        _isBuffering.value = false
        if (!playbackAutoNext.value) return
        val id = nextEpisodeId ?: return
        val next = episodes.value.firstOrNull { it.id == id } ?: return
        startNextEpisodeCountdown(id, episodeLabel(next))
    }

    // —— 播放错误 ——

    fun retryPlayback() {
        cancelAutoRetry()
        autoRetryCount = 0
        _playbackError.value = null
        if (playbackSource.isOnline) {
            // 在线直链可能过期，重试时重新请求 play-info
            playbackSource.invalidate()
            retryLoad()
        } else {
            controller.retry()
        }
    }

    private fun onPlayerError(error: PlaybackException) {
        _isBuffering.value = false
        val reason =
            when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "文件不存在或已被移动"
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "没有读取该文件的权限"
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                -> "无法解码该视频/音频格式"
                PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED -> "音频输出初始化失败"
                else -> "播放失败（${error.errorCodeName}）"
            }
        // 记录出错时的位置，自动 / 手动重试都从这里续播（快进时断流尤为常见）
        controller.position.takeIf { it > 0L }?.let { pendingResumePositionMs = it }
        if (playbackSource.isOnline && autoRetryCount < MAX_AUTO_RETRIES) {
            autoRetryCount += 1
            _playbackError.value =
                PlaybackErrorInfo(
                    message = "在线播放中断，正在自动重试（$autoRetryCount/$MAX_AUTO_RETRIES）…",
                    canRetry = false,
                )
            cancelAutoRetry()
            autoRetryJob =
                viewModelScope.launch {
                    delay(AUTO_RETRY_DELAY_MS)
                    _playbackError.value = null
                    // 直链 / AES 分片偶发连接重置，重新请求 play-info 再续播
                    playbackSource.invalidate()
                    loadMedia(mediaIdFlow.value)
                }
            return
        }
        _playbackError.value =
            PlaybackErrorInfo(
                message = if (playbackSource.isOnline) "在线播放失败：$reason" else reason,
            )
    }

    fun openEpisodePicker() {
        if (episodes.value.isEmpty()) {
            showToast("当前没有可切换的剧集")
            return
        }
        _showPanel.value = false
        _showControl.value = true
        _episodePickerVisible.value = true
    }

    fun closeEpisodePicker() {
        _episodePickerVisible.value = false
        controlFocus.value.requestFocus()
    }

    private fun buildEpisodeOptions(currentId: String): List<EpisodeOption> =
        episodes.value.map { episode ->
            EpisodeOption(
                id = episode.id,
                label = episodeLabel(episode),
                current = episode.id == currentId,
            )
        }

    private fun episodeLabel(episode: MediaItem): String {
        val number =
            if (episode.seasonNumber > 0 || episode.episodeNumber > 0) {
                "S%02dE%02d ".format(episode.seasonNumber, episode.episodeNumber)
            } else {
                ""
            }
        return number + episode.episodeTitle.ifBlank { episode.displayTitle }
    }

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

    private var autoRetryJob: Job? = null
    private var autoRetryCount = 0
    private var pendingResumePositionMs: Long? = null

    private fun cancelAutoRetry() {
        autoRetryJob?.cancel()
        autoRetryJob = null
    }

    private var lastSavedPosition = 0L

    fun saveCurrentProgress(
        positionMs: Long = controller.position,
        durationMs: Long = controller.duration,
    ) {
        val id = currentMedia.value?.id ?: return
        if (positionMs <= 0L && durationMs <= 0L) return
        // 直接同步调用（内部是 SharedPreferences.apply，主线程安全）：
        // onCleared 时 viewModelScope 已取消，launch 的协程根本不会执行。
        playbackSource.saveProgress(id, positionMs, durationMs)
    }

    fun persistProgressIfNeeded(force: Boolean = false) {
        val pos = controller.position
        val dur = controller.duration
        if (pos <= 0L) return
        if (force || abs(pos - lastSavedPosition) >= 5_000L) {
            lastSavedPosition = pos
            saveCurrentProgress(pos, dur)
        }
    }

    // —— 前后台切换：保存进度并暂停，回到前台时如果之前在播就继续 ——

    private var resumeOnStart = false

    fun onStopOrDispose() {
        persistProgressIfNeeded(force = true)
        // 只记住「正在播放」这一事实；用户手动暂停的，回到前台保持暂停
        resumeOnStart = resumeOnStart || controller.player.playWhenReady
        controller.pause()
    }

    fun onStart() {
        if (!resumeOnStart) return
        resumeOnStart = false
        controller.player.play()
    }

    val playerSpeeds = ConfigLoader.CONF.player.speeds
    val playerLongPressSpeeds = ConfigLoader.CONF.player.longPressSpeeds
    private val _playerSpeed = MutableStateFlow(ConfigLoader.CONF.player.playSpeed)
    private val _playerLongPressSpeed = MutableStateFlow(rep.playbackLongPressSpeed.default)
    val playerSpeed = _playerSpeed.asStateFlow()
    val playerLongPressSpeed = _playerLongPressSpeed.asStateFlow()
    private val _playerScale = MutableStateFlow(ScaleMode.FIT)
    val playerScale = _playerScale.asStateFlow()

    val subtitleTextScales = listOf(0.8f to "小", 1.0f to "标准", 1.25f to "大", 1.5f to "特大")
    val subtitleBottomFractions = listOf(0.05f to "低", 0.08f to "中", 0.14f to "高")
    private val _subtitleTextScale = MutableStateFlow(rep.subtitleTextScale.default)
    val subtitleTextScale = _subtitleTextScale.asStateFlow()
    private val _subtitleBottomFraction = MutableStateFlow(rep.subtitleBottomFraction.default)
    val subtitleBottomFraction = _subtitleBottomFraction.asStateFlow()
    private val _subtitleBackground = MutableStateFlow(rep.subtitleBackground.default)
    val subtitleBackground = _subtitleBackground.asStateFlow()

    private var manualSubtitle: SubtitleFinder.Found? = null
    private val _manualSubtitleName = MutableStateFlow("")
    val manualSubtitleName = _manualSubtitleName.asStateFlow()

    private var playbackPrefsLoaded = false

    /**
     * 一次性读取 DataStore 里持久化的播放偏好（速度 / 长按倍速 / 画面比例）。
     *
     * DataStore 是异步 Flow，不能直接用默认值初始化播放器；否则首次进入时
     * 数据还没发出，播放器会先按 1.0x prepare。只在 ViewModel 生命周期内读取一次。
     */
    private suspend fun loadPlaybackPrefs() {
        if (playbackPrefsLoaded) return
        playbackPrefsLoaded = true
        _playerSpeed.value = rep.playbackSpeed.get().first()
        _playerLongPressSpeed.value = rep.playbackLongPressSpeed.get().first()
        _playerScale.value = ScaleMode.from(rep.playbackScaleMode.get().first())
        _subtitleTextScale.value = rep.subtitleTextScale.get().first()
        _subtitleBottomFraction.value = rep.subtitleBottomFraction.get().first()
        _subtitleBackground.value = rep.subtitleBackground.get().first()
        Log.i(
            "PlayerViewModel",
            "load playback prefs: speed=${_playerSpeed.value}, longPress=${_playerLongPressSpeed.value}, scale=${_playerScale.value}",
        )
    }

    fun setSpeed(speed: Float) {
        _playerSpeed.value = speed
        controller.setSpeed(speed)
        showToast("播放速度: ${speed}x")
        if (playbackRememberSpeed.value) {
            viewModelScope.launch { rep.playbackSpeed.set(speed) }
        }
    }

    fun setTempSpeed() {
        controller.setSpeed(playerLongPressSpeed.value)
        showToast("播放速度: ${playerLongPressSpeed.value}x")
    }

    fun unsetTempSpeed() {
        controller.setSpeed(playerSpeed.value)
        showToast("播放速度: ${playerSpeed.value}x")
    }

    fun cycleSpeed() {
        val currentIndex =
            playerSpeeds.indexOf(playerSpeed.value).let {
                if (it >= 0) it else playerSpeeds.indexOf(1.0f)
            }
        val next = playerSpeeds[(currentIndex + 1) % playerSpeeds.size]
        setSpeed(next)
    }

    val scaleModes = ScaleMode.entries

    fun setScale(mode: ScaleMode) {
        _playerScale.value = mode
        showToast("画面: ${mode.label}")
        viewModelScope.launch { rep.playbackScaleMode.set(mode.name) }
    }

    fun cycleScale() {
        val currentIndex = scaleModes.indexOf(playerScale.value)
        val next = scaleModes[(currentIndex + 1) % scaleModes.size]
        setScale(next)
    }

    fun togglePause() {
        noteControlInteraction()
        controller.playPause()
    }

    fun handleDoubleTap(fraction: Float) {
        when {
            fraction < 0.35f -> seek(-seekStep.value * 1000L)
            fraction > 0.65f -> seek(seekStep.value * 1000L)
            else -> controller.playPause()
        }
    }

    // —— 字幕显示偏好 / 手动外挂字幕 ——

    fun setSubtitleTextScale(scale: Float) {
        _subtitleTextScale.value = scale
        applySubtitleStyle()
        viewModelScope.launch { rep.subtitleTextScale.set(scale) }
    }

    fun setSubtitleBottomFraction(fraction: Float) {
        _subtitleBottomFraction.value = fraction
        applySubtitleStyle()
        viewModelScope.launch { rep.subtitleBottomFraction.set(fraction) }
    }

    fun toggleSubtitleBackground() {
        val value = !_subtitleBackground.value
        _subtitleBackground.value = value
        applySubtitleStyle()
        viewModelScope.launch { rep.subtitleBackground.set(value) }
    }

    private fun applySubtitleStyle() {
        controller.setSubtitleStyle(
            textScale = _subtitleTextScale.value,
            bottomFraction = _subtitleBottomFraction.value,
            background = _subtitleBackground.value,
        )
    }

    // —— 字幕时间轴微调 ——

    /** 偏移改动需要字幕重新解析才生效；连续点按只保留最后一次重新挂载 */
    private var offsetRemountJob: Job? = null

    /**
     * 平移字幕时间轴（外挂 + 内嵌字幕共用这条解码路径）。
     * 改完短暂防抖后，保持当前进度重新挂载当前媒体，让新偏移生效。
     */
    fun adjustSubtitleOffset(deltaMs: Long) {
        val next = (_subtitleOffsetMs.value + deltaMs).coerceIn(-30_000L, 30_000L)
        if (next == _subtitleOffsetMs.value) return
        _subtitleOffsetMs.value = next
        showToast(
            when {
                next == 0L -> "字幕偏移已复位"
                deltaMs > 0 -> "字幕延后 ${abs(deltaMs) / 1000.0} 秒"
                else -> "字幕提前 ${abs(deltaMs) / 1000.0} 秒"
            },
        )
        // 没有字幕轨时改偏移没有意义，不需要重挂
        if (controller.player.currentTracks.groups.none { it.type == C.TRACK_TYPE_TEXT }) return
        offsetRemountJob?.cancel()
        offsetRemountJob =
            viewModelScope.launch {
                delay(600.milliseconds)
                val media = _currentMedia.value ?: return@launch
                startPlay(media, startPositionMs = controller.position)
            }
    }

    /** 用户从系统文件选择器里挑了一个字幕：保持当前进度重新挂载媒体。 */
    fun setManualSubtitle(uri: Uri) {
        val media = _currentMedia.value ?: return
        val name = SubtitleFinder.displayName(appContext, uri)
        val mimeType = SubtitleFinder.mimeTypeForUri(appContext, uri)
        manualSubtitle = SubtitleFinder.Found(uri, mimeType)
        _manualSubtitleName.value = name.ifBlank { "手动字幕" }
        val position = controller.position
        viewModelScope.launch { startPlay(media, startPositionMs = position) }
        showToast("已加载字幕：${_manualSubtitleName.value}")
    }

    fun clearManualSubtitle() {
        manualSubtitle = null
        _manualSubtitleName.value = ""
    }

    // —— 字幕 / 音轨 ——

    private val _textTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val textTracks = _textTracks.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val audioTracks = _audioTracks.asStateFlow()

    /** 从 ExoPlayer 当前轨道重新读取字幕 / 音轨列表和选中状态。 */
    fun refreshTracks() {
        _textTracks.value = controller.trackOptions(C.TRACK_TYPE_TEXT)
        _audioTracks.value = controller.trackOptions(C.TRACK_TYPE_AUDIO)
    }

    // —— 播放中的媒体信息 ——

    private val _mediaInfo = MutableStateFlow<MediaInfo?>(null)
    val mediaInfo = _mediaInfo.asStateFlow()

    @OptIn(UnstableApi::class)
    private fun refreshMediaInfo() {
        val player = controller.player
        _mediaInfo.value =
            MediaInfo(
                video =
                    describeFormat(player.videoFormat) { format ->
                        buildList {
                            if (format.width > 0 && format.height > 0) add("${format.width}×${format.height}")
                            codecName(format.sampleMimeType)?.let { add(it) }
                            if (format.frameRate > 0f) add("${format.frameRate.roundToInt()}fps")
                            format.colorInfo?.let { color ->
                                when (color.colorTransfer) {
                                    C.COLOR_TRANSFER_ST2084 -> add("HDR10")
                                    C.COLOR_TRANSFER_HLG -> add("HLG")
                                    else -> add("HLG")
                                }
                            }
                        }
                    },
                audio =
                    describeFormat(player.audioFormat) { format ->
                        buildList {
                            codecName(format.sampleMimeType)?.let { add(it) }
                            format.channelCount.takeIf { it > 0 }?.let { add(channelText(it)) }
                            format.sampleRate.takeIf { it > 0 }?.let { add("${it / 1000}kHz") }
                            format.bitrate.takeIf { it > 0 }?.let { add(bitrateText(it)) }
                        }
                    },
            )
    }

    private fun describeFormat(
        format: Format?,
        describe: (Format) -> List<String>,
    ): String? = format?.let { f -> describe(f).takeIf { it.isNotEmpty() }?.joinToString(" · ") }

    private fun bitrateText(bps: Int): String =
        if (bps >= 1_000_000) "%.1f Mbps".format(bps / 1_000_000f) else "${bps / 1000} kbps"

    private fun channelText(count: Int): String =
        when (count) {
            1 -> "单声道"
            2 -> "立体声"
            6 -> "5.1"
            8 -> "7.1"
            else -> "${count}ch"
        }

    private fun codecName(mime: String?): String? =
        when (mime) {
            "video/hevc" -> "HEVC"
            "video/avc" -> "H.264"
            "video/av01" -> "AV1"
            "video/mp4v-es" -> "MPEG-4"
            "video/x-vnd.on2.vp9" -> "VP9"
            "video/x-vnd.on2.vp8" -> "VP8"
            "video/dolby-vision" -> "杜比视界"
            "audio/aac" -> "AAC"
            "audio/ac3" -> "AC-3"
            "audio/eac3" -> "E-AC-3"
            "audio/ac4" -> "AC-4"
            "audio/opus" -> "Opus"
            "audio/flac" -> "FLAC"
            "audio/vnd.dts" -> "DTS"
            "audio/vnd.dts.hd" -> "DTS-HD"
            "audio/vnd.dolby.mlp" -> "TrueHD"
            "audio/mpeg" -> "MP3"
            "audio/raw" -> "PCM"
            null -> null
            else -> mime.substringAfter('/').uppercase()
        }

    fun selectTextTrack(option: TrackOption) {
        controller.selectTrack(C.TRACK_TYPE_TEXT, option)
        refreshTracks()
        showToast("字幕：${option.label}")
    }

    fun selectAudioTrack(option: TrackOption) {
        controller.selectTrack(C.TRACK_TYPE_AUDIO, option)
        refreshTracks()
        showToast("音轨：${option.label}")
    }

    private val playerListener =
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
                // 真正播起来后重置自动重试次数，连续失败的上限只针对同一次中断
                if (isPlaying) autoRetryCount = 0
            }

            override fun onPlayWhenReadyChanged(
                playWhenReady: Boolean,
                reason: Int,
            ) {
                _playWhenReady.value = playWhenReady
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTracks()
            }

            override fun onTrackSelectionParametersChanged(parameters: androidx.media3.common.TrackSelectionParameters) {
                refreshTracks()
            }
        }

    private val _mediaTitle = MutableStateFlow("")
    val mediaTitle = _mediaTitle.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded = _loaded.asStateFlow()

    override fun onCleared() {
        stopSeek()
        persistProgressIfNeeded(force = true)
        controller.release()
        super.onCleared()
    }

    fun setLongPressSpeed(speed: Float) {
        _playerLongPressSpeed.value = speed
        showToast("长按播放速度: ${speed}x")
        viewModelScope.launch { rep.playbackLongPressSpeed.set(speed) }
    }

    val showCurrentTime =
        rep.playbackShowCurrentTime.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackShowCurrentTime.default,
        )
    val showProgressInfo =
        rep.playbackShowProgressInfo.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackShowProgressInfo.default,
        )

    fun toggleShowCurrentTime() {
        viewModelScope.launch { rep.playbackShowCurrentTime.set(!showCurrentTime.value) }
    }

    fun toggleShowProgressInfo() {
        viewModelScope.launch { rep.playbackShowProgressInfo.set(!showProgressInfo.value) }
    }

    val controlHideSecondsOptions = listOf(10, 15, 20)
    val controlHideSeconds =
        rep.playbackControlHideSeconds.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.playbackControlHideSeconds.default,
        )

    fun setControlHideSeconds(seconds: Int) {
        viewModelScope.launch { rep.playbackControlHideSeconds.set(seconds) }
    }

    val seekSteps = ConfigLoader.CONF.player.seekSteps
    val seekStep =
        rep.seekStep.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            ConfigLoader.CONF.player.defaultSeekStep,
        )

    fun seek(deltaMs: Long) {
        if (deltaMs == 0L) return
        noteControlInteraction()
        val total = controller.duration
        val target =
            (controller.player.currentPosition + deltaMs)
                .coerceIn(0L, total.takeIf { it > 0 } ?: Long.MAX_VALUE)
        controller.player.seekTo(target)
        // 长按 seek 时同步刷新轻量进度条；普通按钮 seek 不显示它
        if (seekIndicatorVisible) {
            _seekIndicator.value = SeekIndicator(target, total, deltaMs >= 0, abs(deltaMs))
        }
        showToast(if (deltaMs < 0) "« ${seekStep.value}s" else "${seekStep.value}s »")
    }

    fun setSeekStep(step: Int) {
        viewModelScope.launch { rep.seekStep.set(step) }
    }

    fun seekRewind(deltaMs: Long? = null) {
        seek(deltaMs ?: (seekStep.value * (-1_000L)))
    }

    fun seekForward(deltaMs: Long? = null) {
        seek(deltaMs ?: (seekStep.value * 1_000L))
    }

    val autoSubtitle =
        rep.autoSubtitle.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            rep.autoSubtitle.default,
        )

    fun setAutoSubtitle(value: Boolean) {
        viewModelScope.launch { rep.autoSubtitle.set(value) }
    }

    // —— 亮度 / 音量 ——
    // 手势与面板共用；数值由 ViewModel 持有，换集重建界面时不会丢失。

    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0

    /** 0f..1f 的屏幕亮度；null 表示跟随系统 */
    private val _brightness = MutableStateFlow<Float?>(null)
    val brightness: StateFlow<Float?> = _brightness.asStateFlow()

    private val _volume = MutableStateFlow(currentVolume())
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _adjustment = MutableStateFlow<AdjustmentInfo?>(null)
    val adjustment: StateFlow<AdjustmentInfo?> = _adjustment.asStateFlow()

    private var adjustmentJob: Job? = null

    fun changeBrightness(delta: Float) {
        val next = ((_brightness.value ?: systemBrightness()) + delta).coerceIn(0.05f, 1f)
        _brightness.value = next
        showAdjustment(AdjustmentKind.BRIGHTNESS, next)
    }

    fun changeVolume(delta: Float) {
        val manager = audioManager ?: return
        if (maxVolume <= 0) return
        val next = (_volume.value + delta).coerceIn(0f, 1f)
        _volume.value = next
        runCatching {
            manager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                (next * maxVolume).roundToInt(),
                0,
            )
        }
        showAdjustment(AdjustmentKind.VOLUME, next)
    }

    private fun showAdjustment(
        kind: AdjustmentKind,
        level: Float,
    ) {
        _adjustment.value = AdjustmentInfo(kind, level)
        adjustmentJob?.cancel()
        adjustmentJob =
            viewModelScope.launch {
                delay(900.milliseconds)
                _adjustment.value = null
            }
    }

    private fun currentVolume(): Float {
        if (maxVolume <= 0 || audioManager == null) return 0.5f
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (current.toFloat() / maxVolume).coerceIn(0f, 1f)
    }

    /** 系统亮度（0f..1f）；读不到时按 50% 处理 */
    fun systemBrightness(): Float {
        val value =
            runCatching {
                Settings.System.getInt(appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            }.getOrNull() ?: 128
        return (value / 255f).coerceIn(0.05f, 1f)
    }

    // —— Seek 预览（横向拖动） ——

    private val _seekPreview = MutableStateFlow<SeekPreview?>(null)
    val seekPreview: StateFlow<SeekPreview?> = _seekPreview.asStateFlow()

    private var seekBase: Long? = null

    fun startSeekPreview() {
        seekBase = controller.position
        _seekPreview.value = null
        openControl()
    }

    fun previewSeek(deltaMs: Long) {
        val base = seekBase ?: controller.position.also { seekBase = it }
        val total = controller.duration
        val target = (base + deltaMs).coerceIn(0L, total.takeIf { it > 0 } ?: Long.MAX_VALUE)
        _seekPreview.value =
            SeekPreview(
                targetMs = target,
                deltaMs = deltaMs,
                text =
                    "${if (deltaMs >= 0) "前进" else "后退"} ${formatTime(abs(deltaMs))}" +
                        "  →  ${formatTime(target)} / ${formatTime(total)}",
            )
        openControl()
    }

    /** 进度条拖动：直接预览某个绝对位置，而不是相对偏移。 */
    fun previewSeekTo(targetMs: Long) {
        val total = controller.duration
        val max = total.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = targetMs.coerceIn(0L, max)
        val base = seekBase ?: controller.position.also { seekBase = it }
        _seekPreview.value =
            SeekPreview(
                targetMs = target,
                deltaMs = target - base,
                text = "${formatTime(target)} / ${formatTime(total)}",
            )
    }

    /** 取消拖动（例如手势被系统打断），不执行 seek。 */
    fun cancelSeekPreview() {
        _seekPreview.value = null
        seekBase = null
    }

    fun endSeekPreview() {
        _seekPreview.value?.let { controller.seekTo(it.targetMs) }
        _seekPreview.value = null
        seekBase = null
    }

    // —— 遥控器按键 ——

    private var seekRepeatJob: Job? = null

    /** 控制条可见时，长按方向键的判定计时 */
    private var seekHoldJob: Job? = null

    /** 是否已经进入「长按 seek」状态 */
    private var seekHoldActive = false

    // 长按 seek 时单独显示的进度条：不包含按钮、不获取焦点
    private val _seekIndicator = MutableStateFlow<SeekIndicator?>(null)
    val seekIndicator = _seekIndicator.asStateFlow()

    private var seekIndicatorVisible = false
    private var seekIndicatorHideJob: Job? = null

    /**
     * 开始长按 seek：收起底部控制条（避免抢焦点、露出按钮），
     * 改为显示一条轻量进度条。
     */
    private fun showSeekIndicator(
        forward: Boolean,
        stepMs: Long,
    ) {
        seekIndicatorHideJob?.cancel()
        seekIndicatorVisible = true
        if (_showControl.value) closeControl(closeJustNow = false)
        _seekIndicator.value =
            SeekIndicator(
                positionMs = controller.position,
                durationMs = controller.duration,
                forward = forward,
                stepMs = stepMs,
            )
    }

    /** 松开按键后让进度条停留一会儿再消失，方便看清最终落点。 */
    private fun hideSeekIndicatorSoon() {
        if (!seekIndicatorVisible) return
        seekIndicatorHideJob?.cancel()
        seekIndicatorHideJob =
            viewModelScope.launch {
                delay(700.milliseconds)
                seekIndicatorVisible = false
                _seekIndicator.value = null
            }
    }

    /**
     * 播放页唯一的按键入口，返回 true 表示事件已消费。
     * 左右键按下后连续 seek（长按），其余按键只在抬起时处理，避免长按重复触发。
     * 返回键不在这里处理，统一交给界面层的返回回调 [onBackPressed]。
     */
    fun onKeyEvent(
        keyCode: Int,
        isDown: Boolean,
    ): Boolean {
        // 错误弹层 / 下一集倒计时自己处理焦点与按键
        if (_playbackError.value != null || _nextEpisodePrompt.value != null) return false
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> return onSeekKey(forward = true, isDown)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> return onSeekKey(forward = false, isDown)
        }
        // 其他按键只在抬起时处理
        if (isDown) return false
        if (_showControl.value) noteControlInteraction()
        // 剧集选择弹层打开时，方向键交给弹层自己做焦点移动
        if (_episodePickerVisible.value) return false
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_DPAD_CENTER -> {
                controller.playPause()
                true
            }

            KeyEvent.KEYCODE_MENU -> {
                togglePanel()
                true
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (_showPanel.value) return false
                // 控制条刚刚自动关闭时不要又打开一次
                if (!_closeControlJustNow.value) toggleControl()
                setCloseControlJustNow(false)
                true
            }

            else -> false
        }
    }

    private fun onSeekKey(
        forward: Boolean,
        isDown: Boolean,
    ): Boolean {
        // 配置面板 / 选集弹层打开时，方向键要留给它们做焦点移动
        if (_showPanel.value || _episodePickerVisible.value) {
            if (!isDown) stopSeek()
            return false
        }

        // 长按成立后控制条可能已经被收起，此时必须继续由 seek 逻辑接管，
        // 否则会掉进「控制条隐藏」分支再启动一份重复任务，导致倍速叠加。
        if (seekHoldActive) {
            if (!isDown) stopSeek()
            return true
        }

        val delta = (if (forward) 1 else -1) * seekStep.value * 1000L

        if (_showControl.value) {
            // 控制条可见：短按方向键仍然用于在按钮之间移动焦点，长按才进入 seek。
            if (isDown) {
                noteControlInteraction()
                startSeekHold(delta)
                return false
            }
            stopSeek()
            return false
        }

        // 控制条隐藏：方向键一按下就开始快进 / 快退，并持续到松开
        if (isDown) {
            startSeekRepeat(delta)
        } else {
            stopSeek()
        }
        return true
    }

    /** 控制条可见时的长按判定：按住超过阈值才开始 seek，避免影响短按选按钮。 */
    private fun startSeekHold(deltaMs: Long) {
        if (seekHoldJob != null || seekHoldActive) return
        seekHoldJob =
            viewModelScope.launch {
                delay(400.milliseconds)
                seekHoldActive = true
                // 收起控制条，改用不抢焦点的轻量进度条
                showSeekIndicator(deltaMs >= 0, abs(deltaMs))
                seek(deltaMs) // 长按成立先走一步
                while (isActive) {
                    delay(220.milliseconds)
                    seek(deltaMs)
                }
            }
    }

    private fun startSeekRepeat(deltaMs: Long) {
        if (seekRepeatJob != null) return
        showSeekIndicator(deltaMs >= 0, abs(deltaMs))
        seek(deltaMs)
        seekRepeatJob =
            viewModelScope.launch {
                delay(450.milliseconds) // 先判定为长按
                while (isActive) {
                    seek(deltaMs)
                    delay(220.milliseconds)
                }
            }
    }

    private fun stopSeek() {
        seekHoldJob?.cancel()
        seekHoldJob = null
        seekRepeatJob?.cancel()
        seekRepeatJob = null
        seekHoldActive = false
        hideSeekIndicatorSoon()
    }

    private var lastBackPressAt = 0L

    /**
     * 返回键 / 返回手势：先关弹层，再关控制条，之后连按两次退出播放。
     * 返回 true 表示已消费（继续留在播放页），false 表示应退出播放。
     */
    fun onBackPressed(): Boolean {
        if (_nextEpisodePrompt.value != null) {
            cancelNextEpisodeCountdown()
            return true
        }
        if (_playbackError.value != null) return false
        if (_episodePickerVisible.value) {
            closeEpisodePicker()
            openControl()
            return true
        }
        if (_showPanel.value) {
            closePanel()
            return true
        }
        if (_showControl.value) {
            closeControl()
            return true
        }
        val now = System.currentTimeMillis()
        if (now - lastBackPressAt < EXIT_CONFIRM_WINDOW_MS) {
            lastBackPressAt = 0L
            return false
        }
        lastBackPressAt = now
        showToast("再按一次退出播放")
        return true
    }

    // —— 播放准备 ——

    private var loadJob: Job? = null

    /** 在线地址失效 / 加载失败后重新初始化当前条目。 */
    fun retryLoad() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch { loadMedia(mediaIdFlow.value) }
    }

    private suspend fun loadMedia(id: String) {
        cancelNextEpisodeCountdown()
        clearManualSubtitle()
        _loadError.value = null
        try {
            val session = playbackSource.load(id)
            _loaded.value = true
            if (session == null) {
                _currentMedia.value = null
                episodes.value = emptyList()
                _episodeOptions.value = emptyList()
                _loadError.value = "未找到该媒体"
                return
            }
            val media = session.media
            _currentMedia.value = media
            _mediaTitle.value = media.displayTitle
            episodes.value = session.episodes
            _episodeOptions.value = buildEpisodeOptions(id)
            val resumePositionMs = pendingResumePositionMs
            pendingResumePositionMs = null
            startPlay(media, resumePositionMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _loaded.value = true
            _currentMedia.value = null
            episodes.value = emptyList()
            _episodeOptions.value = emptyList()
            _loadError.value = e.message?.takeIf { it.isNotBlank() } ?: "加载播放信息失败"
        }
    }

    private suspend fun startPlay(
        media: MediaItem,
        startPositionMs: Long? = null,
    ) {
        _playbackError.value = null
        _mediaInfo.value = null
        val builder = ExoMediaItem.Builder().setUri(media.filePath)
        // 自动挂载与视频同名的同目录外挂字幕（设置可关）
        val subtitles = mutableListOf<ExoMediaItem.SubtitleConfiguration>()
        if (autoSubtitle.value && !playbackSource.isOnline) {
            // 列目录（SAF 下每个文件都是跨进程调用）可能很慢，不能挡住主线程
            val subtitle =
                withContext(Dispatchers.IO) {
                    SubtitleFinder.find(appContext, media.filePath, media.fileName)
                }
            subtitle?.let {
                subtitles +=
                    ExoMediaItem.SubtitleConfiguration.Builder(it.uri)
                        .setMimeType(it.mimeType)
                        .setLabel(PlayerController.EXTERNAL_SUBTITLE_LABEL)
                        .build()
                Log.i("PlayerViewModel", "attach subtitle: ${it.uri}")
            }
        }
        manualSubtitle?.let { subtitle ->
            if (subtitles.none { it.uri == subtitle.uri }) {
                subtitles +=
                    ExoMediaItem.SubtitleConfiguration.Builder(subtitle.uri)
                        .setMimeType(subtitle.mimeType)
                        .setLabel(PlayerController.MANUAL_SUBTITLE_LABEL)
                        .build()
                Log.i("PlayerViewModel", "attach manual subtitle: ${subtitle.uri}")
            }
        }
        if (subtitles.isNotEmpty()) builder.setSubtitleConfigurations(subtitles)

        val progress = playbackSource.loadProgress(media.id)
        val initialPositionMs =
            startPositionMs ?: if (progress.completed) 0L else progress.positionMs
        loadPlaybackPrefs()
        applySubtitleStyle()
        lastSavedPosition = initialPositionMs
        Log.i("PlayerViewModel", "controller prepare: ${media.fileName} at $initialPositionMs")
        controller.prepare(builder.build(), playerSpeed.value, initialPositionMs)
        // 先记一次“最近播放”，即使马上退出也能出现在首页。
        saveCurrentProgress(initialPositionMs, progress.durationMs)
    }

    private fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun cleanToastMessage() {
        _toastMessage.value = ""
    }

    init {
        controller.player.addListener(playerListener)
        controller.onEnded = { onPlaybackEnded() }
        controller.onError = { error -> onPlayerError(error) }
        controller.onBufferingChanged = { buffering -> _isBuffering.value = buffering }
        controller.onFormatsChanged = { refreshMediaInfo() }
        viewModelScope.launch {
            playbackAutoNext.collect { controller.autoNext = it }
        }
        viewModelScope.launch {
            playbackRememberSpeed.collect { controller.rememberSpeed = it }
        }
        // 当前集变化（首次进入 / 手动换集 / 自动连播）→ 经由 PlaybackSource 加载。
        // 只依赖 mediaId：刮削或扫描带来的数据刷新不会触发重播。
        viewModelScope.launch {
            mediaIdFlow.collect { id ->
                cancelAutoRetry()
                autoRetryCount = 0
                pendingResumePositionMs = null
                // 换集后字幕偏移重新开始，重挂任务也作废
                offsetRemountJob?.cancel()
                _subtitleOffsetMs.value = 0L
                loadMedia(id)
            }
        }
        // 播放进度定时落盘（每 5 秒或换集/退出时）
        viewModelScope.launch {
            while (isActive) {
                if (_currentMedia.value != null) persistProgressIfNeeded()
                delay(250.milliseconds)
            }
        }
    }

    companion object {
        /** 连按两次返回退出播放的时间窗口 */
        private const val EXIT_CONFIRM_WINDOW_MS = 2_000L

        /** 播放结束后等待自动续播的秒数 */
        private const val NEXT_EPISODE_COUNTDOWN_SECONDS = 5

        /** 在线播放失败后自动重试的上限，超过后交给用户手动重试 */
        private const val MAX_AUTO_RETRIES = 3

        /** 每次自动重试前的等待时间 */
        private const val AUTO_RETRY_DELAY_MS = 1_500L
    }
}

class PlayerViewModelFactory(
    private val appContext: Context,
    private val configRepository: ConfigRepository,
    private val playbackSource: PlaybackSource,
    private val mediaId: String,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PlayerViewModel::class.java)) {
            return PlayerViewModel(
                appContext,
                configRepository,
                playbackSource,
                mediaId,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
