package com.cinewall.app.ui.player

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.cinewall.app.ui.components.TitleText
import com.cinewall.app.ui.components.tvTouchClick
import com.cinewall.app.ui.viewmodels.AppViewModel
import com.cinewall.app.ui.viewmodels.PlayerViewModel
import com.cinewall.app.ui.viewmodels.PlayerViewModelFactory
import com.cinewall.app.utils.findActivity
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * 播放页：窗口效果 + 播放器绘制。
 * 按键、亮度、音量、seek、进度保存等逻辑都在 [PlayerViewModel]，这里只做渲染与平台调用。
 */
@Composable
fun PlayerScreen(
    mediaId: String,
    appViewModel: AppViewModel,
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember { context.findActivity() }

    // 播放器由 ViewModel 持有：跨 Activity 重建存活，离开播放页时统一释放
    val viewModel: PlayerViewModel =
        viewModel(
            factory =
                PlayerViewModelFactory(
                    context.applicationContext,
                    appViewModel.configRepository,
                    appViewModel.mediaRepository,
                    mediaId,
                ),
        )

    // 返回键 / 返回手势：由 ViewModel 决定关闭弹层还是退出播放
    BackHandler { if (!viewModel.onBackPressed()) onNavigateBack() }

    // 播放页窗口效果：保持亮屏 + 隐藏系统栏；离开时恢复
    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insets =
            window?.let { win -> WindowCompat.getInsetsController(win, win.decorView) }
        insets?.apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insets?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // 屏幕亮度：只有用户手动调过才覆盖窗口亮度；离开播放页恢复系统亮度
    val brightness by viewModel.brightness.collectAsState()
    DisposableEffect(activity, brightness) {
        val window = activity?.window
        val level = brightness
        val previous = window?.attributes?.screenBrightness
        if (window != null && level != null) {
            window.attributes = window.attributes.apply { screenBrightness = level }
        }
        onDispose {
            if (window != null && level != null) {
                window.attributes =
                    window.attributes.apply {
                        screenBrightness = previous ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    }
            }
        }
    }

    // 前后台切换：保存进度并暂停，回到前台时如果之前在播就继续
    LifecycleStartEffect(Unit) {
        viewModel.onStart()
        onStopOrDispose { viewModel.onStopOrDispose() }
    }

    if (!viewModel.loaded.collectAsState().value) {
        Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
            TitleText("loading")
        }
        return
    }
    val current by viewModel.currentMedia.collectAsState()
    val media = current
    if (media == null) {
        Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
            TitleText(
                "media not found: $mediaId",
                color = Color.White,
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }

    // 播放器根布局写死纯黑，不跟随主题，避免视频周围出现白边/彩色边
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (media.filePath.isNotEmpty()) {
            // filePath 变化（换集）时重建播放器画面；改速度/字幕不会打断播放
            key(media.filePath) {
                PlaybackContent(viewModel = viewModel)
            }
        } else {
            CannotPlay(onNavigateBack = onNavigateBack)
        }
    }
}

@Composable
private fun CannotPlay(onNavigateBack: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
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
    LaunchedEffect(Unit) { withFrameNanos { focusRequester.requestFocus() } }
}

@Composable
private fun PlaybackContent(viewModel: PlayerViewModel) {
    val rootFocus by viewModel.rootFocus.collectAsState()
    val seekPreview by viewModel.seekPreview.collectAsState()
    val adjustment by viewModel.adjustment.collectAsState()
    val showPanel by viewModel.showPanel.collectAsState()
    val showControl by viewModel.showControl.collectAsState()
    val episodePickerVisible by viewModel.episodePickerVisible.collectAsState()
    val controlInteractionTick by viewModel.controlInteractionTick.collectAsState()
    val brightness by viewModel.brightness.collectAsState()
    val volume by viewModel.volume.collectAsState()

    // 控制条无操作自动关闭；有交互时 tick 变化会重置计时
    LaunchedEffect(showControl, controlInteractionTick, episodePickerVisible, showPanel) {
        if (!showControl || episodePickerVisible || showPanel) return@LaunchedEffect
        delay(4_000.milliseconds)
        // 自动关闭时 closeJustNow=false，避免需要按两次方向键才能再打开
        viewModel.closeControl(closeJustNow = false)
    }

    LaunchedEffect(Unit) {
        withFrameNanos { viewModel.rootFocus.value.requestFocus() }
    }

    // 换集时保存上一集进度；播放器本身由 ViewModel 持有，不在这里释放
    DisposableEffect(Unit) {
        onDispose { viewModel.persistProgressIfNeeded(force = true) }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .focusRequester(rootFocus)
                .focusable()
                .onKeyEvent { event ->
                    viewModel.onKeyEvent(event.key.nativeKeyCode, event.type == KeyEventType.KeyDown)
                },
    ) {
        VideoPlayer(viewModel)
        CenterToast(viewModel)

        AnimatedVisibility(
            visible = showPanel,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(initialOffsetX = { fullWidth -> fullWidth }),
            exit = slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }),
        ) {
            SettingsMenu(
                brightness = brightness ?: viewModel.systemBrightness(),
                volume = volume,
                onClose = { viewModel.closePanel() },
                onInteract = { viewModel.notePanelInteraction() },
                onBrightnessDelta = { viewModel.changeBrightness(it) },
                onVolumeDelta = { viewModel.changeVolume(it) },
                viewModel = viewModel,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 触摸手势放在最顶层：控制条显示或隐藏都能响应，只避开顶部/底部按钮区
        PlayerGestures(
            viewModel = viewModel,
            onTap = { viewModel.toggleControl() },
            onDoubleTap = { fraction -> viewModel.handleDoubleTap(fraction) },
            onLongPressStart = { viewModel.setTempSpeed() },
            onLongPressEnd = { viewModel.unsetTempSpeed() },
            onBrightnessDelta = { viewModel.changeBrightness(it) },
            onVolumeDelta = { viewModel.changeVolume(it) },
            onSeekStart = { viewModel.startSeekPreview() },
            onSeekPreview = { viewModel.previewSeek(it) },
            onSeekEnd = { viewModel.endSeekPreview() },
            modifier = Modifier.matchParentSize(),
        )

        SeekHud(seekPreview?.text.orEmpty(), modifier = Modifier.fillMaxSize())
        AdjustmentHud(adjustment, modifier = Modifier.fillMaxSize())

        if (episodePickerVisible) {
            EpisodePickerDialog(
                episodes = viewModel.episodeOptions.collectAsState().value,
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
