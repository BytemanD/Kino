package com.cinewall.app.ui.viewmodels

import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.cinewall.app.config.ConfigLoader
import com.cinewall.app.model.MediaItem
import com.cinewall.app.model.MediaType
import com.cinewall.app.repository.ConfigRepository
import com.cinewall.app.repository.MediaRepository
import com.cinewall.app.scanner.TvShowMatcher
import com.cinewall.app.ui.player.EpisodeOption
import com.cinewall.app.ui.player.PlayerController
import com.cinewall.app.ui.player.TrackOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.collections.orEmpty
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import androidx.media3.common.MediaItem as ExoMediaItem

@OptIn(UnstableApi::class)
enum class ScaleMode(val label: String, val value: Int) {
    FIT("适应画面", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("铺满屏幕", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM("裁剪填充", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    ;

    companion object {
        fun from(value: String?): ScaleMode = ScaleMode.entries.find { it.name == value } ?: FIT
    }
}

class PlayerViewModel(
    val rep: ConfigRepository,
    val mediaRepository: MediaRepository,
    val controller: PlayerController,
    var mediaId: String,
) : ViewModel() {
    val episodes = MutableStateFlow<List<MediaItem>>(emptyList())

    private val _toastMessage = MutableStateFlow("")
    val toastMessage = _toastMessage.asStateFlow()

    fun cleanToastMessage() {
        _toastMessage.value = ""
    }

    private val _rootFocus = MutableStateFlow(FocusRequester())
    val rootFocus = _rootFocus.asStateFlow()

    private val _controlFocus = MutableStateFlow(FocusRequester())
    val controlFocus = _controlFocus.asStateFlow()
    private val _menuFocus = MutableStateFlow(FocusRequester())
    val menuFocus = _menuFocus.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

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
    val panelInteractionTick = _panelInteractionTick.asStateFlow()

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
        setExitPlayer(false)
        setCloseControlJustNow(false)
    }

    fun openControl() {
        _showControl.value = true
        noteControlInteraction()
    }

    private val _exitPlayer = MutableStateFlow(false)
    val exitPlayer = _exitPlayer.asStateFlow()
    private val _closeControlJustNow = MutableStateFlow(false)
    val closeControlJustNow = _closeControlJustNow.asStateFlow()
    fun setExitPlayer(v: Boolean) {
        _exitPlayer.value = v
    }

    fun setCloseControlJustNow(v: Boolean) {
        _closeControlJustNow.value = v
    }

    fun closeControl(closeJustNow: Boolean = true) {
        _showControl.value = false
        controlFocus.value.freeFocus()
        rootFocus.value.requestFocus()
        setExitPlayer(false)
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


    private val _currentMedia: MutableStateFlow<MediaItem?> = MutableStateFlow(null)
    val currentMedia = _currentMedia.asStateFlow()

    private val _episodeOptions: MutableStateFlow<List<EpisodeOption>> =
        MutableStateFlow(emptyList())
    val episodeOptions = _episodeOptions.asStateFlow()

    private val _episodePickerVisible = MutableStateFlow(false)
    val episodePickerVisible = _episodePickerVisible.asStateFlow()

    private val currentEpisodeIndex: Int
        get() = episodes.value.indexOfFirst { it.id == mediaId }

    val previousEpisodeId: String?
        get() = currentEpisodeIndex.takeIf { it > 0 }?.let { episodes.value[it - 1].id }

    val nextEpisodeId: String?
        get() = currentEpisodeIndex.takeIf { it >= 0 }?.let { episodes.value.getOrNull(it + 1)?.id }

    fun switchToEpisode(id: String) {
        if (id == mediaId) {
            _episodePickerVisible.value = false
            return
        }
        val target = episodes.value.firstOrNull { it.id == id } ?: return
        mediaId = target.id
        _currentMedia.value = target
        _episodeOptions.value = buildEpisodeOptions(target.id)
        _episodePickerVisible.value = false
    }

    fun playPreviousEpisode() {
        noteControlInteraction()
        val id = previousEpisodeId
        if (id == null) {
            _toastMessage.value = "没有上一集了"
            return
        }
        switchToEpisode(id)
    }

    fun playNextEpisode() {
        noteControlInteraction()
        val id = nextEpisodeId
        if (id == null) {
            _toastMessage.value = "没有下一集了"
            return
        }
        switchToEpisode(id)
    }

    /** 播放结束自动续播下一集；没有下一集时什么都不做。 */
    fun autoPlayNext() {
        nextEpisodeId?.let { switchToEpisode(it) }
    }

    fun openEpisodePicker() {
        if (episodes.value.isEmpty()) {
            _toastMessage.value = "当前没有可切换的剧集"
            return
        }
        _showPanel.value = false
        _showControl.value = true
        _episodePickerVisible.value = true
    }

    fun closeEpisodePicker() {
        _episodePickerVisible.value = false
        controlFocus.value.requestFocus()
        setExitPlayer(false)
    }

    private fun buildEpisodeOptions(currentId: String): List<EpisodeOption> =
        episodes.value.map { episode ->
            val number =
                if (episode.seasonNumber > 0 || episode.episodeNumber > 0) {
                    "S%02dE%02d ".format(episode.seasonNumber, episode.episodeNumber)
                } else {
                    ""
                }
            EpisodeOption(
                id = episode.id,
                label = number + episode.episodeTitle.ifBlank { episode.displayTitle },
                current = episode.id == currentId,
            )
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

    private var lastSavedPosition = 0L

    fun saveCurrentProgress(positionMs: Long = controller.position, durationMs: Long = controller.duration) {
        val id = currentMedia.value?.id ?: return
        if (positionMs <= 0L && durationMs <= 0L) return
        viewModelScope.launch {
            mediaRepository.savePlaybackProgress(id, positionMs, durationMs)
        }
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
    val playerSpeeds = ConfigLoader.CONF.player.speeds
    val playerLongPressSpeeds = ConfigLoader.CONF.player.longPressSpeeds
    private val _playerSpeed = MutableStateFlow(rep.playbackSpeed.default)
    private val _longPressSpeed = MutableStateFlow(rep.playbackLongPressSpeed.default)
    val playerSpeed = _playerSpeed.asStateFlow()
    val playerLongPressSpeed = _longPressSpeed.asStateFlow()
    private var speedLoaded = false

    /**
     * 读取 DataStore 里实际保存的速度。
     *
     * [rep.playbackSpeed] 是异步 Flow，不能直接用默认值初始化播放器；
     * 否则首次进入时 DataStore 还没发出数据，播放器会先按 1.0x prepare。
     * 只在 ViewModel 生命周期内读取一次，切集时继续沿用当前速度。
     */
    suspend fun loadPersistedSpeed(): Float {
        if (speedLoaded) return _playerSpeed.value
        val speed = rep.playbackSpeed.get().first()
        _playerSpeed.value = speed
        _longPressSpeed.value = rep.playbackLongPressSpeed.get().first()

//        seekStep.value =
        speedLoaded = true
        Log.i("PlayerViewModel", "load persisted speed: $speed")
        return speed
    }

    fun setSpeed(speed: Float) {
        Log.i("PlayerViewModel", "set speed: $speed")
        _playerSpeed.value = speed
        controller.setSpeed(speed)
        _toastMessage.value = "播放速度: ${speed}x"
        Log.i("PlayerViewModel", "playbackRememberSpeed.value: ${playbackRememberSpeed.value}")
        if (playbackRememberSpeed.value) {
            viewModelScope.launch {
                Log.i("PlayerViewModel", "rep.playbackSpeed.set: $speed")
                rep.playbackSpeed.set(speed)
            }
        }
    }

    fun setTempSpeed() {
        Log.i("PlayerViewModel", "setTempSpeed: ${playerLongPressSpeed.value}")
        controller.setSpeed(playerLongPressSpeed.value)
        _toastMessage.value = "播放速度: ${playerLongPressSpeed.value}x"
    }

    fun unsetTempSpeed() {
        Log.i("PlayerViewModel", "unsetTempSpeed: ${playerSpeed.value}")
        controller.setSpeed(playerSpeed.value)
        _toastMessage.value = "播放速度: ${playerSpeed.value}x"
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
    private val _playerScale = MutableStateFlow(ScaleMode.FIT)
    val playerScale = _playerScale.asStateFlow()

    fun setScale(mode: ScaleMode) {
        Log.i("PlayerViewModel", "set scale: $mode")
        _playerScale.value = mode
//        controller.setScaleMode(mode)
        _toastMessage.value = "画面: ${mode.label}"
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
            fraction < 0.35f -> {
                seek(-seekStep.value * 1000L)
            }

            fraction > 0.65f -> {
                seek(seekStep.value * 1000L)
            }

            else -> {
                controller.playPause()
            }
        }
    }

    private val _textTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val textTracks = _textTracks.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val audioTracks = _audioTracks.asStateFlow()

    /** 从 ExoPlayer 当前轨道重新读取字幕 / 音轨列表和选中状态。 */
    fun refreshTracks() {
        val text = controller.trackOptions(C.TRACK_TYPE_TEXT)
        val audio = controller.trackOptions(C.TRACK_TYPE_AUDIO)
        _textTracks.value = text
        _audioTracks.value = audio
        Log.i("PlayerViewModel", "refreshTracks: text=${text.size}, audio=${audio.size}")
    }

    fun selectTextTrack(option: TrackOption) {
        controller.selectTrack(C.TRACK_TYPE_TEXT, option)
        refreshTracks()
        _toastMessage.value = "字幕：${option.label}"
    }

    fun selectAudioTrack(option: TrackOption) {
        controller.selectTrack(C.TRACK_TYPE_AUDIO, option)
        refreshTracks()
        _toastMessage.value = "音轨：${option.label}"
    }

    private val playerListener =
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTracks()
            }

            override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) {
                refreshTracks()
            }
        }
    private val _mediaTitle = MutableStateFlow("")
    val mediaTitle = _mediaTitle.asStateFlow();
    private val _loaded = MutableStateFlow(false)
    val loaded = _loaded.asStateFlow()

    private val _allMedia = mediaRepository.getAllMedia().stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )

    override fun onCleared() {
        super.onCleared()
        controller.player.removeListener(playerListener)
    }

    fun setLongPressSpeed(speed: Float) {
        Log.i("PlayerViewModel", "setLongPressSpeed: $speed")
        _longPressSpeed.value = speed
        _toastMessage.value = "长按播放速度: ${speed}x"
        viewModelScope.launch {
            rep.playbackLongPressSpeed.set(speed)
        }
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

    val seekSteps = ConfigLoader.CONF.player.seekSteps
    val seekStep =
        rep.seekStep.get().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            ConfigLoader.CONF.player.defaultSeekStep,
        )

    fun seek(deltaMs: Long) {
        if (deltaMs == 0L) {
            return
        }
        noteControlInteraction()
        val currentPosition = controller.player.currentPosition
        controller.player.seekTo(currentPosition + deltaMs)

        if (deltaMs < 0) {
            _toastMessage.value = "« ${seekStep.value}s"
        } else {
            _toastMessage.value = "${seekStep.value}s »"
        }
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
            ConfigLoader.CONF.player.autoSubtitle,
        )

    fun setAutoSubtitle(value: Boolean) {
        viewModelScope.launch { rep.autoSubtitle.set(value) }
    }

    fun refreshEpisodesOptions() {
        Log.i("PlayerViewModel", "refresh episodes")
        if (currentMedia.value == null || currentMedia.value!!.mediaType != MediaType.TV_SHOW) {
            return
        }
        _episodeOptions.value = emptyList()
        _episodeOptions.value = buildEpisodeOptions(mediaId)
    }

    suspend fun startPlay() {
        val media = currentMedia.value ?: return
        val builder = ExoMediaItem.Builder().setUri(media.filePath)
        val progress = mediaRepository.loadPlaybackProgress(media.id)
        val initialPositionMs = if (progress.completed) 0L else progress.positionMs
        val speed = loadPersistedSpeed()
        lastSavedPosition = initialPositionMs
        Log.i("PlayerViewModel", "controller prepare")
        controller.prepare(
            builder.build(),
            speed,
            playerScale.value,
            initialPositionMs,
        )
        // 先记一次“最近播放”，即使马上退出也能出现在首页。
        saveCurrentProgress(initialPositionMs, progress.durationMs)
    }

    fun getMediaTitle(): String {
        return _currentMedia.value?.displayTitle ?: ""
    }

    fun refreshEpisodes() {
        Log.i("XXXX", "refreshEpisodes  11111")

        if (_currentMedia.value?.mediaType != MediaType.TV_SHOW) {
            episodes.value = emptyList()
            return
        }
        Log.i("XXXX", "refreshEpisodes 22222222")

        val showTitle = TvShowMatcher.showTitle(_currentMedia.value!!.fileName)
        episodes.value = _allMedia.value.filter {
            it.mediaType == MediaType.TV_SHOW && TvShowMatcher.showTitle(it.fileName) == showTitle
        }.sortedWith(compareBy<MediaItem> { it.seasonNumber }
            .thenBy { it.episodeNumber }
        )
        Log.i("XXXX", "refreshEpisodes 333333333 : ${episodes.value.size}")
    }

    init {
        controller.player.addListener(playerListener)
        controller.onEnded = {
            // 标记当前集已完成，下次从头播放；有下一集则自动续播。
            saveCurrentProgress(controller.duration, controller.duration)
            autoPlayNext()
        }
        viewModelScope.launch {
            playbackAutoNext.collect { controller.autoNext = it }
        }
        viewModelScope.launch {
            playbackRememberSpeed.collect { controller.rememberSpeed = it }
        }
        viewModelScope.launch {
            _allMedia.collect {
                Log.i("PlayerViewModel", "_allMedia: ${_allMedia.value.size}")
                _currentMedia.value = _allMedia.value.firstOrNull { it.id == mediaId }
                Log.i("PlayerViewModel", "_currentMedia: ${_currentMedia.value}, ${mediaId}")
                refreshEpisodes()
            }
        }
        viewModelScope.launch {
            episodes.collect {
                refreshEpisodesOptions()
            }
        }
        viewModelScope.launch {
            _currentMedia.collect {
                Log.i("PlayerViewModel", "xxxxxxxx: ${_currentMedia.value}, ${mediaId}")
                if (_currentMedia.value != null) {
                    _mediaTitle.value = _currentMedia.value?.displayTitle ?: "unknown"
                    startPlay()
                    buildEpisodeOptions(mediaId)
                }
            }
        }

        _loaded.value = true
    }
}

class PlayerViewModelFactory(
    private val configRepository: ConfigRepository,
    private val mediaRepository: MediaRepository,
    private val controller: PlayerController,
    private val mediaId: String,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PlayerViewModel::class.java)) {
            return PlayerViewModel(
                configRepository,
                mediaRepository,
                controller,
                mediaId,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
