package com.cinewall.app.ui.player

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.C
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.cinewall.app.model.MediaType
import com.cinewall.app.model.PlaybackSettings
import com.cinewall.app.repository.ConfigRepository
import com.cinewall.app.repository.MediaRepository
import com.cinewall.app.scanner.TvShowMatcher
import com.cinewall.app.ui.components.tvTouchClick
import com.cinewall.app.ui.viewmodels.PlayerViewModel
import com.cinewall.app.ui.viewmodels.PlayerViewModelFactory
import com.cinewall.app.utils.SubtitleFinder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import androidx.media3.common.MediaItem as ExoMediaItem

@Composable
fun PlayerScreen(
    mediaId: String,
    repository: MediaRepository,
    configRepository: ConfigRepository,
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    onBrightnessChanged: (Float) -> Unit = {},
) {
    val context = LocalContext.current
    val controller = remember { PlayerController(context) }

    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    var settings by remember { mutableStateOf(repository.loadPlaybackSettings()) }
    val all by repository.getAllMedia().collectAsState(initial = emptyList())

    val item = all.firstOrNull { it.id == mediaId }
    if (item == null) {
        return Text("media not found: $mediaId, all.size: $all")
    }
    // 同剧名剧集按季/集排序，供上一集/下一集和播完连播使用
    val episodes =
        remember(all, item) {
            if (item.mediaType != MediaType.TV_SHOW) {
                emptyList()
            } else {
                val showTitle = TvShowMatcher.showTitle(item.fileName)
                all.filter {
                    it.mediaType == MediaType.TV_SHOW &&
                        TvShowMatcher.showTitle(it.fileName) == showTitle
                }.sortedWith(
                    compareBy<com.cinewall.app.model.MediaItem> { it.seasonNumber }
                        .thenBy { it.episodeNumber },
                )
            }
        }
    val viewModel: PlayerViewModel =
        viewModel(
            factory = PlayerViewModelFactory(configRepository, controller, item, episodes),
        )
    // 当前播放的剧集由 ViewModel 持有，切换上一集/下一集/选集都会更新它。
    val currentMedia by viewModel.currentMedia.collectAsState()

    fun updateSettings(transform: (PlaybackSettings) -> PlaybackSettings) {
        val updated = transform(settings)
        settings = updated
        repository.savePlaybackSettings(updated)
    }

    // 播放器根布局写死纯黑，不跟随主题，避免视频周围出现白边/彩色边
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        val filePath = currentMedia.filePath.orEmpty()
        if (filePath.isNotEmpty()) {
            // filePath 变化（换集）时重建播放器；改速度/字幕不会打断播放
            key(filePath) {
                PlaybackContent(
                    fileName = currentMedia.fileName,
                    filePath = filePath,
                    settings = settings,
                    initialPositionMs =
                        remember(currentMedia.id) {
                            val progress = repository.loadPlaybackProgress(currentMedia.id)
                            if (progress.completed) 0L else progress.positionMs
                        },
                    viewModel = viewModel,
                    onNavigateBack = onNavigateBack,
                    onBrightnessChanged = onBrightnessChanged,
                    onSaveProgress = { positionMs, durationMs ->
                        repository.savePlaybackProgress(currentMedia.id, positionMs, durationMs)
                    },
                    onUpdateSettings = { transform -> updateSettings(transform) },
                )
            }
        } else {
            Column(
                modifier =
                    Modifier.fillMaxSize().padding(24.dp)
                        .focusRequester(focusRequester)
                        .focusable(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "无法播放该媒体文件",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onNavigateBack, modifier = Modifier.tvTouchClick(onNavigateBack)) {
                    Text("返回")
                }
            }
        }
    }
    // 播放器由整个 PlayerScreen 复用；只有离开播放器时才真正释放，
    // 切换剧集只替换 mediaItem，不销毁 ExoPlayer。
    DisposableEffect(Unit) {
        onDispose {
            controller.pause()
            Handler(Looper.getMainLooper()).postDelayed({
                controller.release()
            }, 300L)
        }
    }
    // 3. 在页面进入时自动请求焦点
    LaunchedEffect(Unit) {
        // 核心防坑：延迟一帧再请求焦点，防止组件尚未完成组合导致崩溃或焦点丢失
        scope.launch {
            withFrameNanos {
                focusRequester.requestFocus()
            }
        }
    }
}

@Composable
private fun PlaybackContent(
    fileName: String,
    filePath: String,
    settings: PlaybackSettings,
    initialPositionMs: Long,
    viewModel: PlayerViewModel,
    onNavigateBack: () -> Unit,
    onBrightnessChanged: (Float) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onUpdateSettings: ((PlaybackSettings) -> PlaybackSettings) -> Unit,
) {
//    val rootFocus = remember { FocusRequester() }
//
//    LaunchedEffect(Unit) {
//        rootFocus.requestFocus()
//        Log.i("KEY", "************ requestFocus 已调用")
//    }
    val controller = viewModel.controller
    val context = LocalContext.current

    val currentSettings by rememberUpdatedState(settings)
    val currentSaveProgress by rememberUpdatedState(onSaveProgress)

    var controlsVisible by remember { mutableStateOf(true) }
    var panelOpen by remember { mutableStateOf(false) }
    val episodePickerVisible by viewModel.episodePickerVisible.collectAsState()
    val episodeOptions by viewModel.episodeOptions.collectAsState()
    // 每次面板交互都 +1，用于重启“10 秒无操作自动关闭”计时。
    var panelInteractionTick by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf("") }
    // 亮度/音量调节时屏幕中央的图标提示。
    var adjustment by remember { mutableStateOf<AdjustmentInfo?>(null) }
    // 横向拖动预览：松手前不真正跳转，松手才 seek
    var seekBase by remember { mutableStateOf<Long?>(null) }
    var seekTarget by remember { mutableStateOf(0L) }
    var seekDelta by remember { mutableStateOf(0L) }
    var seekHud by remember { mutableStateOf("") }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentTimeText by remember { mutableStateOf("") }
    // 长按前的真实播放速度；非 null 表示当前正处于长按临时倍速状态。
    val longPressOriginalSpeed = remember { mutableStateOf<Float?>(null) }
    // 每 5 秒落盘一次即可，避免频繁写 SharedPreferences。
    var lastSavedPosition by remember { mutableStateOf(0L) }

    var brightness by remember { mutableStateOf(-1f) } // -1=跟随系统
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
    var volume by remember {
        val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        mutableStateOf(if (maxVolume > 0) current.toFloat() / maxVolume else 0.5f)
    }

    fun notePanelInteraction() {
        panelInteractionTick++
    }

    fun openPanel() {
        Log.i("APP", "openPanel: $panelOpen")

        panelOpen = true
        controlsVisible = false
    }

    fun togglePanel() {
        Log.i("APP", "togglePanel panelOpen: $panelOpen")
        if (panelOpen) panelOpen = false else openPanel()
    }

    LifecycleStartEffect(Unit) {
        controller.play()
        onStopOrDispose {
            controller.pause() // 只暂停，保留进度，回前台秒续播
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            // 切换剧集时只保存当前集进度，不在这里 release：
            // 播放器是复用的，release 会连带杀掉刚 prepare 好的下一集。
            val last = controller.position
            if (last > 0L) currentSaveProgress(last, controller.duration)
        }
    }

    LaunchedEffect(Unit) {
        controller.autoNext = currentSettings.autoNext
        controller.rememberSpeed = currentSettings.rememberSpeed
        controller.onEnded = {
            // 标记当前集已完成，下次从头播放；有下一集则自动续播。
            currentSaveProgress(controller.duration, controller.duration)
            viewModel.autoPlayNext()
        }

        val builder = ExoMediaItem.Builder().setUri(filePath)
        if (currentSettings.autoSubtitle) {
            SubtitleFinder.find(context, filePath, fileName)?.let { subtitle ->
                builder.setSubtitleConfigurations(
                    listOf(
                        ExoMediaItem.SubtitleConfiguration.Builder(subtitle.uri)
                            .setMimeType(subtitle.mimeType)
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build(),
                    ),
                )
            }
        }
        val speed = viewModel.loadPersistedSpeed()
        controller.prepare(
            builder.build(),
            speed,
            viewModel.playerScale.value,
            initialPositionMs,
        )
        // 先记一次“最近播放”，即使马上退出也能出现在首页。
        currentSaveProgress(initialPositionMs, controller.duration)
    }

    LaunchedEffect(settings.autoNext, settings.rememberSpeed) {
        controller.autoNext = settings.autoNext
        controller.rememberSpeed = settings.rememberSpeed
    }

    // 进度轮询（不通过 listener 触发重组，开销可控）
    LaunchedEffect(Unit) {
        while (true) {
            position = controller.position
            duration = controller.duration
            isPlaying = controller.isPlaying
            if (position > 0L && kotlin.math.abs(position - lastSavedPosition) >= 5_000L) {
                lastSavedPosition = position
                currentSaveProgress(position, duration)
            }
            delay(250)
        }
    }

    val controlInteractionTick by viewModel.controlInteractionTick.collectAsState()
    val showPanel = viewModel.showPanel.collectAsState().value
    val showControl = viewModel.showControl.collectAsState().value
    // 控制条（console）无操作自动关闭；有交互时 controlInteractionTick 变化会重置计时。
    LaunchedEffect(showControl, controlInteractionTick, episodePickerVisible, showPanel) {
        if (!showControl || episodePickerVisible || showPanel) return@LaunchedEffect
        delay(4_000.milliseconds)
//       自动封闭的,设置为false, 避免需要按在两次方向键才打开
        viewModel.closeControl(closeJustNow = false)
    }

    // 面板打开后，10 秒内没有任何操作则自动关闭；任何面板交互都会重置计时。
    LaunchedEffect(panelOpen, panelInteractionTick) {
        if (!panelOpen) return@LaunchedEffect
        delay(10_000.milliseconds)
        panelOpen = false
    }

    LaunchedEffect(toast) {
        if (toast.isNotBlank()) {
            delay(900)
            toast = ""
        }
    }

    LaunchedEffect(adjustment) {
        if (adjustment != null) {
            delay(900)
            adjustment = null
        }
    }

    fun changeBrightness(delta: Float) {
        val next = if (brightness < 0f) 0.5f + delta else (brightness + delta).coerceIn(0.05f, 1f)
        brightness = next
        onBrightnessChanged(next)
        adjustment = AdjustmentInfo(AdjustmentKind.BRIGHTNESS, next)
    }

    fun changeVolume(delta: Float) {
        if (maxVolume <= 0 || audioManager == null) return
        val next = (volume + delta).coerceIn(0f, 1f)
        volume = next
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            (next * maxVolume).roundToInt(),
            0,
        )
        adjustment = AdjustmentInfo(AdjustmentKind.VOLUME, next)
    }

    fun startSeek() {
        seekBase = controller.position
        seekTarget = controller.position
        seekDelta = 0L
        controlsVisible = true
    }

    fun previewSeek(deltaMs: Long) {
        val base = seekBase ?: controller.position.also { seekBase = it }
        val total = controller.duration
        val target = (base + deltaMs).coerceIn(0L, total.takeIf { it > 0 } ?: Long.MAX_VALUE)
        seekTarget = target
        seekDelta = deltaMs
        val action = if (deltaMs >= 0) "前进" else "后退"
        seekHud = "$action ${formatTime(abs(deltaMs))}  →  ${formatTime(target)} / ${formatTime(total)}"
        controlsVisible = true
    }

    fun endSeek() {
        if (seekBase != null) {
            controller.seekTo(seekTarget)
            toast =
                if (seekDelta >= 0) {
                    "前进 ${formatTime(abs(seekDelta))}"
                } else {
                    "后退 ${formatTime(abs(seekDelta))}"
                }
        }
        seekBase = null
        seekHud = ""
    }

    LaunchedEffect(Unit) {
        Log.i("APP", "controls visible")
        viewModel.rootFocus.value.requestFocus()
        Log.i("KEY", "controls requestFocus 已调用")
    }
    val seekStep = viewModel.seekStep.collectAsState().value
    var lastBackPressAt by remember { mutableStateOf(0L) }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .focusRequester(viewModel.rootFocus.collectAsState().value)
                .focusable()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyUp) return@onKeyEvent false
                    val keyCode = event.key.nativeKeyCode
                    Log.i(
                        "PlaybackContent",
                        "KeyUp: ${event.type} key=$keyCode KeyEvent.KEYCODE_BACK=${KeyEvent.KEYCODE_BACK}",
                    )
                    // 控制条显示时，任意按键都视为交互，重置自动关闭计时。
                    if (viewModel.showControl.value) {
                        viewModel.noteControlInteraction()
                    }
                    // 剧集选择弹层打开时，把方向键交给弹层自己做焦点移动。
                    if (episodePickerVisible) {
                        if (keyCode == KeyEvent.KEYCODE_BACK) {
                            viewModel.closeEpisodePicker()
                            viewModel.openControl()
                            return@onKeyEvent true
                        }
                        return@onKeyEvent false
                    }
                    if (keyCode == KeyEvent.KEYCODE_BACK) {
//                        control, panel 可能失去焦点, 在这里在此处理关闭
                        if (viewModel.showControl.value) {
                            viewModel.closeControl()
                            return@onKeyEvent true
                        }
                        if (viewModel.showPanel.value) {
                            viewModel.closePanel()
                            return@onKeyEvent true
                        }
                        if (!viewModel.exitPlayer.value) {
                            lastBackPressAt = 0L
                            viewModel.setExitPlayer(true)
                            return@onKeyEvent true
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressAt < 2000L) {
                            return@onKeyEvent false
                        }
                        lastBackPressAt = now
                        android.widget.Toast
                            .makeText(context, "再按一次退出播放", android.widget.Toast.LENGTH_SHORT)
                            .show()
                        return@onKeyEvent true
                    }
                    if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                        controller.playPause()
                        return@onKeyEvent true
                    }
                    if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
                        controller.playPause()
                        return@onKeyEvent true
                    }
                    // 菜单键始终开关配置面板，优先级最高
                    if (keyCode == KeyEvent.KEYCODE_MENU) {
                        viewModel.togglePanel()
                        return@onKeyEvent true
                    }
                    if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (viewModel.showPanel.value) {
                            return@onKeyEvent false
                        }
//    如果关闭control 刚刚已经关闭, 这里不需要执行, 避免又打开一次
                        if (!viewModel.closeControlJustNow.value) {
                            viewModel.toggleControl()
                        }
                        viewModel.setCloseControlJustNow(false)
                        return@onKeyEvent true
                    }
//                快进
                    if (keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        if (viewModel.showPanel.value || viewModel.showControl.value) {
                            return@onKeyEvent false
                        }
                        viewModel.seek(seekStep * 1000L)
                        return@onKeyEvent true
                    }
//                快退
                    if (keyCode == KeyEvent.KEYCODE_MEDIA_REWIND || keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                        if (viewModel.showPanel.value || viewModel.showControl.value) {
                            return@onKeyEvent false
                        }
                        controller.seekBy(-seekStep * 1000L)
                        return@onKeyEvent true
                    }
                    return@onKeyEvent false
                },
    ) {
        VideoPlayerNew(viewModel)
        CenterToast(viewModel)

        AnimatedVisibility(
            visible = viewModel.showPanel.collectAsState().value,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(initialOffsetX = { fullWidth -> fullWidth }),
            exit = slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }),
        ) {
            SettingsMenu(
                brightness = if (brightness < 0f) 0.5f else brightness,
                volume = volume,
                onClose = { viewModel.closePanel() },
                onInteract = { notePanelInteraction() },
                onSeekStep = { seconds ->
                    notePanelInteraction()
                    onUpdateSettings { it.copy(seekStepSeconds = seconds) }
                    toast = "快进步长 ${seconds}s"
                },
                onBrightnessDelta = {
                    notePanelInteraction()
                    changeBrightness(it)
                },
                onVolumeDelta = {
                    notePanelInteraction()
                    changeVolume(it)
                },
                viewModel = viewModel,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // 触摸手势放在最顶层：控制条显示或隐藏都能响应，只避开顶部/底部按钮区。
        PlayerGestures(
            viewModel = viewModel,
            seekRangeMs = duration,
            onTap = { viewModel.toggleControl() },
            onDoubleTap = {v -> viewModel.handleDoubleTap(v) },
            onLongPressStart = { viewModel.setTempSpeed() },
            onLongPressEnd = { viewModel.unsetTempSpeed() },
            onBrightnessDelta = { changeBrightness(it) },
            onVolumeDelta = { changeVolume(it) },
            onSeekStart = { startSeek() },
            onSeekPreview = { previewSeek(it) },
            onSeekEnd = { endSeek() },
            modifier = Modifier.matchParentSize(),
        )

        SeekHud(seekHud, modifier = Modifier.fillMaxSize())
        AdjustmentHud(adjustment, modifier = Modifier.fillMaxSize())

        if (episodePickerVisible) {
            EpisodePickerDialog(
                episodes = episodeOptions,
                onSelect = { id ->
                    viewModel.openControl()
                    viewModel.switchToEpisode(id)
                },
                onDismiss = { viewModel.closeEpisodePicker() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
