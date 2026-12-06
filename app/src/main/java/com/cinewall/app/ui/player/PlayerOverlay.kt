package com.cinewall.app.ui.player

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Diversity1
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import com.cinewall.app.model.PlaybackSettings
import com.cinewall.app.ui.components.BodyText
import com.cinewall.app.ui.components.DefaultBtn
import com.cinewall.app.ui.components.IconBtn
import com.cinewall.app.ui.components.LabelText
import com.cinewall.app.ui.components.SelectableRow
import com.cinewall.app.ui.components.SettingSwitchRow
import com.cinewall.app.ui.components.TextSize
import com.cinewall.app.ui.components.bindKeyEvents
import com.cinewall.app.ui.components.tvTouchClick
import com.cinewall.app.ui.theme.onColor
import com.cinewall.app.ui.viewmodels.PlayerViewModel
import kotlinx.coroutines.delay
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.to

/** 播放器里统一使用的倍速档位和画面比例档位。 */
// val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

/** 剧集选择器中的一集。 */
data class EpisodeOption(val id: String, val label: String, val current: Boolean)

/**
 * 全屏手势层：
 * - 左右半屏上下拖动 → 亮度 / 音量
 * - 中间横向拖动 → 预览快进/快退，松手才真正跳转，拖动期间上方显示时间提示
 * - 单击显示/隐藏控制条，双击中间暂停、双击左右 ±步长
 * - 遥控器菜单键打开配置面板
 */

/**
 * 遥控器按键处理：仅用于面板打开期间的菜单键关闭面板。
 * 播放/暂停、快进/后退已在 PlayerScreen 根层 onPreviewKeyEvent 中统一拦截。
 *
 * - 控制条显示时：directional 按键交给控制条按钮内部 D-Pad 导航，不拦截。
 * - 面板打开时：directional 按键交给面板内部导航，不拦截。
 */
@Composable
fun PlayerKeyHandler(
    enabled: Boolean,
    controlsVisible: Boolean,
    onMenu: () -> Unit,
    menuEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val currentMenu by rememberUpdatedState(onMenu)

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .focusable()
                .onPreviewKeyEvent { event ->
                    Log.i("APP", "onKeyEvent: ${event.nativeKeyEvent}")
                    if (!enabled || event.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                    val keyCode = event.key.nativeKeyCode
                    // 菜单键无论面板是否打开都要响应：打开 / 关闭面板。
                    if (menuEnabled && (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_INFO)) {
                        currentMenu()
                        return@onPreviewKeyEvent true
                    }
                    // 控制条显示时，方向键交给控制条按钮内部导航，不拦截。
                    if (controlsVisible) {
                        return@onPreviewKeyEvent false
                    }
                    // 控制条不显示时，非菜单按键不再消费，交给根层 onPreviewKeyEvent 处理播放控制。
                    false
                },
    )
}

/**
 * 全屏触摸手势层：放在控制条之上，控制条显隐都不影响长按 / 亮度 / 音量 / 点按 / 拖动。
 * 只避开顶部标题区和底部控制区，避免挡住返回、设置、进度条等按钮。
 */
@Composable
fun PlayerGestures(
    viewModel: PlayerViewModel,
    seekRangeMs: Long,
    onTap: () -> Unit,
    onDoubleTap: (Float) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentTap by rememberUpdatedState(onTap)
    val currentDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentLongPressStart by rememberUpdatedState(onLongPressStart)
    val currentLongPressEnd by rememberUpdatedState(onLongPressEnd)
    val currentBrightness by rememberUpdatedState(onBrightnessDelta)
    val currentVolume by rememberUpdatedState(onVolumeDelta)
    val currentSeekStart by rememberUpdatedState(onSeekStart)
    val currentSeekPreview by rememberUpdatedState(onSeekPreview)
    val currentSeekEnd by rememberUpdatedState(onSeekEnd)
    val currentSeekRange by rememberUpdatedState(seekRangeMs)
    val longPressHandler = remember { Handler(Looper.getMainLooper()) }

    // 手势层只覆盖中间视频区域，顶部标题和底部控制条完全不被遮挡，
    // 这样按钮、进度条既能触摸也能用遥控器聚焦。
    val enabled = !viewModel.showPanel.collectAsState().value

    Log.i("PlayerGestures", "enabled: $enabled")
    if (!enabled) {
        return Box {}
    }

    Box(
        modifier
            .fillMaxSize()
            .padding(top = 120.dp, bottom = 240.dp)
            .pointerInput(enabled) {
                val slop = viewConfiguration.touchSlop
                var lastTapTime = 0L
                var lastTapPos = Offset.Zero

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val start = down.position
                    var last = start
                    // 0=未决定 1=忽略(长按) 2=横向拖动(seek) 3=左侧亮度 4=右侧音量
                    var mode = 0
                    var longPressTriggered = false
                    var seekAccum = 0f
                    val leftEdge = size.width * 0.32f
                    val rightEdge = size.width * 0.68f
                    val totalMs = currentSeekRange.takeIf { it > 0 } ?: 60_000L

                    // 按住不动 500ms 触发临时倍速；一旦拖动就取消。
                    // awaitEachGesture 是受限协程作用域，不能用 launch，因此用 Handler。
                    val longPressRunnable =
                        Runnable {
                            if (mode == 0) {
                                longPressTriggered = true
                                mode = 1
                                currentLongPressStart()
                            }
                        }
                    longPressHandler.postDelayed(longPressRunnable, 500L)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            val pos = change.position
                            val dxTotal = pos.x - start.x
                            val dyTotal = pos.y - start.y

                            if (mode == 0 && (abs(dxTotal) > slop || abs(dyTotal) > slop)) {
                                longPressHandler.removeCallbacks(longPressRunnable)
                                mode =
                                    when {
                                        abs(dxTotal) >= abs(dyTotal) -> 2
                                        start.x < leftEdge -> 3
                                        start.x > rightEdge -> 4
                                        else -> 1
                                    }
                                if (mode == 2) currentSeekStart()
                            }

                            when (mode) {
                                2 -> {
                                    seekAccum += pos.x - last.x
                                    currentSeekPreview((seekAccum / size.width * totalMs).toLong())
                                }

                                3 -> currentBrightness(-(pos.y - last.y) / size.height * 1.6f)
                                4 -> currentVolume(-(pos.y - last.y) / size.height * 1.6f)
                            }

                            last = pos
                            change.consume()

                            if (!change.pressed) {
                                longPressHandler.removeCallbacks(longPressRunnable)
                                if (mode == 2) currentSeekEnd()
                                if (longPressTriggered) {
                                    currentLongPressEnd()
                                    break
                                }
                                val moved = abs(dxTotal) > slop || abs(dyTotal) > slop
                                if (!moved) {
                                    val now = System.currentTimeMillis()
                                    if (now - lastTapTime < 260L && (pos - lastTapPos).getDistance() < 80f) {
                                        currentDoubleTap(pos.x / size.width)
                                        lastTapTime = 0L
                                    } else {
                                        lastTapTime = now
                                        lastTapPos = pos
                                        currentTap()
                                    }
                                }
                                break
                            }
                        }
                    } finally {
                        longPressHandler.removeCallbacks(longPressRunnable)
                    }
                }
            },
    )
}

/** 亮度 / 音量调节类型。 */
enum class AdjustmentKind { BRIGHTNESS, VOLUME }

/** 当前正在调节的项目与档位（0f ~ 1f）。 */
data class AdjustmentInfo(val kind: AdjustmentKind, val level: Float)

/** 屏幕中央的调节提示：只用图标 + 细小进度条，不显示文字。 */
@Composable
fun AdjustmentHud(
    info: AdjustmentInfo?,
    modifier: Modifier = Modifier,
) {
    if (info == null) return
    val icon =
        if (info.kind == AdjustmentKind.BRIGHTNESS) {
            Icons.Filled.WbSunny
        } else {
            Icons.AutoMirrored.Filled.VolumeUp
        }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = Color.White)
            Box(
                Modifier
                    .width(120.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.25f)),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(info.level.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White),
                )
            }
        }
    }
}

/** 进度条下方的透明快捷按钮，平时不抢画面，聚焦时才高亮。 */
@Composable
fun TransparentQuickButton(
    label: String,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Button(
        onClick = onClick,
        modifier = Modifier.tvTouchClick(onClick),
        shape = ButtonDefaults.shape(shape = RoundedCornerShape(14.dp)),
        colors =
            ButtonDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = Color.White.copy(alpha = 0.82f),
                focusedContainerColor = primary.copy(alpha = 0.28f),
                focusedContentColor = Color.White,
                pressedContainerColor = primary.copy(alpha = 0.38f),
                pressedContentColor = Color.White,
            ),
        glow = ButtonDefaults.glow(focusedGlow = Glow(primary.copy(alpha = 0.25f), 8.dp)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

/** 横向拖动时显示在视频上方的「前进 / 后退」提示。 */
@Composable
fun SeekHud(
    text: String,
    modifier: Modifier = Modifier,
) {
    if (text.isBlank()) return
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .padding(top = 100.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black.copy(alpha = 0.78f))
                .padding(horizontal = 28.dp, vertical = 14.dp),
        ) {
            Text(text, style = MaterialTheme.typography.titleLarge, color = Color.White)
        }
    }
}

/** 控制条 + 底部快捷操作栏。 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun BottomControls(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        withFrameNanos {
            Log.i("BottomControls", "controls visible")
            viewModel.controlFocus.value.requestFocus()
            Log.i("BottomControls", "controls requestFocus 已调用")
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .bindKeyEvents(
                mapOf(
                    KeyEvent.KEYCODE_BACK to { viewModel.closeControl() },
                    KeyEvent.KEYCODE_DPAD_DOWN to { viewModel.closeControl() },
                    KeyEvent.KEYCODE_DPAD_UP to { },
                ),
            ),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(80.dp)
                .align(Alignment.BottomCenter),
        ) {
            ProcessBar(viewModel)
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {}
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBtn(
                            Icons.Filled.SkipPrevious,
                            { viewModel.playPreviousEpisode() },
                        )
                        IconBtn(Icons.Filled.FastRewind, { viewModel.seekRewind() })
                        IconBtn(
                            if (viewModel.isPlaying.collectAsState().value) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            { viewModel.togglePause() },
                            modifier = Modifier.focusRequester(viewModel.controlFocus.collectAsState().value),
                        )
                        IconBtn(Icons.Filled.FastForward, { viewModel.seekForward() })
                        IconBtn(
                            Icons.Filled.SkipNext,
                            { viewModel.playNextEpisode() },
                        )
                    }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBtn(Icons.AutoMirrored.Filled.PlaylistPlay, { viewModel.openEpisodePicker() })
                        TransparentQuickButton("${viewModel.playerSpeed.collectAsState().value}x") { viewModel.cycleSpeed() }
                        TransparentQuickButton(viewModel.playerScale.collectAsState().value.label) { viewModel.cycleScale() }
                    }
                }
            }
        }
    }
}

/** 剧集列表弹层：点击某一集直接切换播放。 */
@Composable
fun EpisodePickerDialog(
    episodes: List<EpisodeOption>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 打开弹层后自动聚焦当前正在播放的那一集；没有 current 时回退到第一集。
    val episodeFocus = remember { FocusRequester() }
    val focusIndex = episodes.indexOfFirst { it.current }.takeIf { it >= 0 } ?: 0
    LaunchedEffect(Unit) {
        if (episodes.isNotEmpty()) {
            withFrameNanos {
                episodeFocus.requestFocus()
            }
        }
    }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .heightIn(max = 620.dp)
                    .width(720.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "选择剧集",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                DefaultBtn(onDismiss, label = "关闭")
            }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                episodes.forEachIndexed { index, episode ->
                    DefaultBtn(
                        { onSelect(episode.id) },
                        label = episode.label,
                        bgColor = if (episode.current) MaterialTheme.colorScheme.primary else null,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .then(
                                    if (index == focusIndex) {
                                        Modifier.focusRequester(episodeFocus)
                                    } else {
                                        Modifier
                                    },
                                ),
                    )
                }
            }
        }
    }
}

/** 可点击/拖动，也支持遥控器左右键快进退的进度条（高度减半）。 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun ProcessBar(viewModel: PlayerViewModel) {
    val progressState =
        rememberProgressStateWithTickInterval(
            player = viewModel.controller.player,
            tickIntervalMs = 500L, // 每 500ms 更新一次进度
        )
    val duration = progressState.durationMs
    val position = progressState.currentPositionMs

    val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(50.dp), contentAlignment = Alignment.CenterStart) {
            LabelText(
                formatTime(progressState.currentPositionMs),
                Modifier.width(50.dp),
                color = Color.White,
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            strokeCap = StrokeCap.Butt,
            drawStopIndicator = {},
            modifier =
                Modifier
                    .weight(1f)
                    .height(8.dp),
            color = MaterialTheme.colorScheme.primary,
        )
        Box(Modifier.width(50.dp), contentAlignment = Alignment.CenterEnd) {
            LabelText(
                formatTime(progressState.durationMs),
                color = Color.White,
            )
        }
    }
}

/** 右侧滑出的配置面板，按「播放 / 画面声音 / 字幕音轨」三个 Tab 分类。 */
@Composable
fun SettingsMenu(
    settings: PlaybackSettings,
    onUpdateSettings: ((PlaybackSettings) -> PlaybackSettings) -> Unit,
    brightness: Float,
    volume: Float,
    onClose: () -> Unit,
    onInteract: () -> Unit,
    onSeekStep: (Int) -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
) {
    val tabTitles = listOf("播放", "画面声音", "字幕", "音轨")
    var selectedTab by remember { mutableIntStateOf(0) }
    val textTracks by viewModel.textTracks.collectAsState()
    val audioTracks by viewModel.audioTracks.collectAsState()
    LaunchedEffect(Unit) {
        withFrameNanos {
            viewModel.menuFocus.value.requestFocus()
            Log.i("SettingsPanel", "rootFocus requestFocus")
        }
    }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .bindKeyEvents(
                    mapOf(KeyEvent.KEYCODE_BACK to { viewModel.togglePanel() }),
                    returnDefault = false,
                )
                .pointerInput(Unit) {
                    Log.i("PLAYER", "panel pointer")
                    detectTapGestures { offset ->
                        val panelEdgeX = size.width - 460.dp.toPx()
                        Log.i("PLAYER", "panel pointer ${offset.x}, $panelEdgeX")
                        if (offset.x < panelEdgeX) onClose()
                    }
                },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(Modifier.matchParentSize()) {}
        Column(
            Modifier
                .fillMaxHeight()
                .width(460.dp)
                .background(Color.Black.copy(alpha = 0.8f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .padding(top = 8.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                SelectableRow(
                    tabTitles,
                    { index -> selectedTab = index },
                    modifier = Modifier.focusRequester(viewModel.menuFocus.collectAsState().value),
                    selected = selectedTab,
                    circle = false,
                )
            }
            HorizontalDivider()
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (selectedTab) {
                    0 -> {
                        SectionTitle("播放速度")
                        ChoiceGrid(
                            viewModel.playerSpeeds.map { "${it}x" to { } },
                            selectedIndex =
                                viewModel.playerSpeeds.indexOf(
                                    viewModel.playerSpeed.collectAsState().value,
                                ),
                            column = 6,
                        ) { index -> viewModel.setSpeed(viewModel.playerSpeeds[index]) }

                        SectionTitle("长按临时倍速")
                        ChoiceGrid(
                            viewModel.playerLongPressSpeeds.map { speed ->
                                "${speed}x" to { }
                            },
                            selectedIndex =
                                viewModel.playerLongPressSpeeds.indexOf(
                                    viewModel.playerLongPressSpeed.collectAsState().value,
                                ),
                        ) { index -> viewModel.setLongPressSpeed(viewModel.playerLongPressSpeeds[index]) }

                        SectionTitle("双击快进 / 快退步长")
                        ChoiceGrid(
                            viewModel.seekSteps.map { "${it}s" to { onSeekStep(it) } },
                            selectedIndex =
                                viewModel.seekSteps.indexOf(
                                    viewModel.seekStep.collectAsState().value,
                                ),
                            column = 6,
                        ) { value -> viewModel.setSeekStep(viewModel.seekSteps[value]) }
                    }
                    1 -> {
                        SectionTitle("画面比例")
                        ChoiceGrid(
                            viewModel.scaleModes.map { it.label to { viewModel.setScale(it) } },
                            selectedIndex = viewModel.scaleModes.indexOf(viewModel.playerScale.collectAsState().value),
                        ) { index -> viewModel.setScale(viewModel.scaleModes[index]) }

                        SectionTitle("亮度")
                        StepperRow("亮度 ${(brightness * 100).roundToInt()}%", onBrightnessDelta)

                        SectionTitle("音量")
                        StepperRow("音量 ${(volume * 100).roundToInt()}%", onVolumeDelta)
                        SectionTitle("显示")
                        SettingSwitchRow(
                            "",
                            viewModel.showCurrentTime.collectAsState().value,
                            { viewModel.toggleShowCurrentTime() },
                            subtitle = "系统时间",
                            padding = 4.dp,
                        )
                        SettingSwitchRow(
                            "",
                            viewModel.showProgressInfo.collectAsState().value,
                            { viewModel.toggleShowProgressInfo() },
                            subtitle = "视频进度",
                            padding = 4.dp,
                        )
                    }
                    2 -> {
                        SectionTitle("字幕")
                        TrackOptionList(textTracks) { option ->
                            onInteract()
                            viewModel.selectTextTrack(option)
                        }

                        SectionTitle("默认字幕")
                        SwitchRow(
                            "自动加载同名字幕",
                            viewModel.autoSubtitle.collectAsState().value,
                            onCheckedChange = { v -> setOf(viewModel.setAutoSubtitle(v)) },
                        )
                    }
                    3 -> {
                        SectionTitle("音轨")
                        TrackOptionList(audioTracks) { option ->
                            onInteract()
                            viewModel.selectAudioTrack(option)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalTvMaterial3Api::class)
@Composable
private fun ChoiceGrid(
    items: List<Pair<String, () -> Unit>>,
    selectedIndex: Int,
    column: Int = 4,
    onChanged: (Int) -> Unit,
) {
    var selected by remember { mutableIntStateOf(selectedIndex) }
    items.chunked(column).forEach { row ->
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            row.forEach { item ->
                FilterChip(
                    items.indexOf(item) == selected,
                    onClick = {
                        selected = items.indexOf(item)
                        onChanged(selected)
                    },
                    colors =
                        FilterChipDefaults.colors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        ),
                    modifier =
                        Modifier.tvTouchClick {
                            selected = items.indexOf(item)
                            onChanged(selected)
                        },
                ) {
                    LabelText(item.first)
                }
            }
        }
    }
}

/** 字幕 / 音轨用纵向列表展示，选中项高亮并带勾。 */
@Composable
private fun TrackOptionList(
    options: List<TrackOption>,
    onSelect: (TrackOption) -> Unit,
) {
    if (options.isEmpty()) {
        Text(
            "无可选轨道",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
        )
        return
    }
    val primary = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val active = option.selected
            Button(
                onClick = { onSelect(option) },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .tvTouchClick { onSelect(option) },
                shape = ButtonDefaults.shape(shape = RoundedCornerShape(12.dp)),
                colors =
                    ButtonDefaults.colors(
                        containerColor = if (active) primary else Color.Black.copy(alpha = 0.45f),
                        contentColor = if (active) onColor(primary) else Color.White,
                        focusedContainerColor = primary.copy(alpha = 0.88f),
                        focusedContentColor = onColor(primary),
                        pressedContainerColor = primary.copy(alpha = 0.72f),
                        pressedContentColor = onColor(primary),
                    ),
                glow = ButtonDefaults.glow(focusedGlow = Glow(primary.copy(alpha = 0.45f), 12.dp)),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        option.label,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (active) {
                        Text("✓", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    onDelta: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBtn(Icons.Default.Remove, { onDelta(-0.05f) })
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        IconBtn(Icons.Filled.Add, { onDelta(0.05f) })
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BodyText(label, modifier = Modifier.weight(1f))
        Switch(checked, onCheckedChange)
    }
}

@SuppressLint("DefaultLocale")
fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun CenterToast(
    viewModel: PlayerViewModel,
    durationMs: Long = 2000L,
) {
    val context = LocalContext.current

    val clockFormat = remember { android.text.format.DateFormat.getTimeFormat(context) }
    var currentTimeText by remember { mutableStateOf("") }

    val progressState =
        rememberProgressStateWithTickInterval(
            player = viewModel.controller.player,
            tickIntervalMs = 500L, // 每 500ms 更新一次进度
        )
    val duration = progressState.durationMs
    val position = progressState.currentPositionMs

    LaunchedEffect(Unit) {
        while (true) {
            currentTimeText = clockFormat.format(Date())
            delay(30_000.milliseconds)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.Center) {
            Row(
                Modifier.padding(top = 28.dp, end = 92.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Spacer(Modifier.weight(1f))
                if (viewModel.showProgressInfo.collectAsState().value) {
                    BodyText(
                        "${formatTime(position)} / ${formatTime(duration)}",
                        color = Color.White.copy(alpha = 0.78f),
                        size = TextSize.Large,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (viewModel.showCurrentTime.collectAsState().value) {
                    BodyText(currentTimeText, color = Color.White, size = TextSize.Large)
                }
            }
            Box(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.Center) {
                if (!viewModel.isPlaying.collectAsState().value) {
                    Box(
                        Modifier
                            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Pause,
                            contentDescription = "",
                            modifier = Modifier.size(36.dp),
                            tint = Color.White,
                        )
                    }
                }
            }
            Box(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                if (viewModel.toastMessage.collectAsState().value.isNotEmpty()) {
                    Box(
                        Modifier
                            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(viewModel.toastMessage.collectAsState().value, color = Color.White)
                    }
                    LaunchedEffect(Unit) {
                        delay(durationMs.milliseconds)
                        viewModel.cleanToastMessage()
                    }
                }
            }
            Box(Modifier.weight(1f))
        }
    }
}
