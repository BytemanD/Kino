package com.byteman.kino.ui.player

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.byteman.kino.ui.components.BodyText
import com.byteman.kino.ui.components.BtnSize
import com.byteman.kino.ui.components.DefaultBtn
import com.byteman.kino.ui.components.IconBtn
import com.byteman.kino.ui.components.LabelText
import com.byteman.kino.ui.components.SelectableRow
import com.byteman.kino.ui.components.SettingSwitchRow
import com.byteman.kino.ui.components.TextSize
import com.byteman.kino.ui.components.bindKeyEvents
import com.byteman.kino.ui.components.setBackGround
import com.byteman.kino.ui.components.tvTouchClick
import com.byteman.kino.ui.theme.onColor
import com.byteman.kino.ui.viewmodels.NextEpisodePrompt
import com.byteman.kino.ui.viewmodels.PlayerViewModel
import com.byteman.kino.ui.viewmodels.SeekIndicator
import kotlinx.coroutines.delay
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds
import kotlin.to

/** 剧集选择器中的一集。 */
data class EpisodeOption(val id: String, val label: String, val current: Boolean)

/**
 * 全屏触摸手势层：放在控制条之上，控制条显隐都不影响长按 / 亮度 / 音量 / 点按 / 拖动。
 * 只避开顶部标题区和底部控制区，避免挡住返回、设置、进度条等按钮。
 * 手势包括：左右半屏上下拖动 → 亮度 / 音量；中间横向拖动 → 预览快进/快退；
 * 单击显示/隐藏控制条，双击中间暂停、双击左右 ±步长；长按 → 临时倍速。
 * 遥控器按键由 PlayerScreen 根层统一处理（菜单键开面板、方向键 seek、返回键退出）。
 */
@Composable
fun PlayerGestures(
    viewModel: PlayerViewModel,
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
    val longPressHandler = remember { Handler(Looper.getMainLooper()) }

    // 手势层只覆盖中间视频区域，顶部标题和底部控制条完全不被遮挡，
    // 这样按钮、进度条既能触摸也能用遥控器聚焦。
    val blockedByOverlay =
        viewModel.showPanel.collectAsState().value ||
            viewModel.playbackError.collectAsState().value != null ||
            viewModel.nextEpisodePrompt.collectAsState().value != null

    if (blockedByOverlay) {
        return Box {}
    }

    Box(
        modifier
            .fillMaxSize()
            .padding(top = 120.dp, bottom = 240.dp)
            .pointerInput(Unit) {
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
                    // 拖动幅度换算成时长时取当前视频总长（未知时按 1 分钟估算）
                    val totalMs = viewModel.controller.duration.takeIf { it > 0 } ?: 60_000L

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
            viewModel.controlFocus.value.requestFocus()
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .bindKeyEvents(
                mapOf(
                    KeyEvent.KEYCODE_BACK to { viewModel.closeControl() },
                    KeyEvent.KEYCODE_DPAD_DOWN to {
                        viewModel.closeControl()
                    },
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
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.weight(1f)) {
                    IconBtn(Icons.AutoMirrored.Filled.PlaylistPlay, { viewModel.openEpisodePicker() })
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBtn(Icons.Filled.SkipPrevious, { viewModel.playPreviousEpisode() })
                        IconBtn(Icons.Filled.FastRewind, { viewModel.seekRewind() }, size = BtnSize.Large)
                        IconBtn(
                            if (viewModel.playWhenReady.collectAsState().value) Icons.Filled.Pause else Icons.Filled.PlayArrow,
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
//                        IconBtn(Icons.AutoMirrored.Filled.PlaylistPlay, { viewModel.openEpisodePicker() })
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

/** 播放失败弹层：重试 / 下一集 / 返回。 */
@Composable
fun PlaybackErrorOverlay(
    message: String,
    canRetry: Boolean,
    canPlayNext: Boolean,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { focus.requestFocus() }
    }
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .width(560.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xF21A1A1A))
                    .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "无法播放",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
            )
            BodyText(
                message,
                color = Color.White.copy(alpha = 0.8f),
                size = TextSize.Large,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (canRetry) {
                    DefaultBtn(
                        onRetry,
                        label = "重试",
                        modifier = Modifier.focusRequester(focus),
                    )
                }
                if (canPlayNext) DefaultBtn(onNext, label = "播放下一集")
                DefaultBtn(onBack, label = "返回")
            }
        }
    }
}

/** 一集播放结束后的下一集倒计时，可立即播放或取消。 */
@Composable
fun NextEpisodeOverlay(
    prompt: NextEpisodePrompt,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { focus.requestFocus() }
    }
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .width(600.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xF21A1A1A))
                    .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "${prompt.secondsLeft} 秒后播放下一集",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
            )
            BodyText(
                prompt.label,
                color = Color.White.copy(alpha = 0.82f),
                size = TextSize.Large,
                maxLines = 2,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DefaultBtn(
                    onPlayNow,
                    label = "立即播放",
                    modifier = Modifier.focusRequester(focus),
                )
                DefaultBtn(onCancel, label = "取消")
            }
        }
    }
}

/**
 * 带圆形滑块的进度条：支持手指点击跳转、按住拖动预览进度。
 * 不获取焦点，遥控器左右键仍由播放页根节点统一处理（短按移焦点 / 长按连续 seek）。
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun ProcessBar(viewModel: PlayerViewModel) {
    val progressState =
        rememberProgressStateWithTickInterval(
            player = viewModel.controller.player,
            // 每 500ms 更新一次进度
            tickIntervalMs = 500L,
        )
    val duration = progressState.durationMs
    val position = progressState.currentPositionMs
    val primary = MaterialTheme.colorScheme.primary

    // 拖动中的比例；非空时进度和左侧时间都跟随手指，而不是播放器当前位置
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction =
        dragFraction ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val displayPosition = dragFraction?.let { (it * duration).toLong() } ?: position

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(50.dp), contentAlignment = Alignment.CenterStart) {
            LabelText(
                formatTime(displayPosition),
                Modifier.width(50.dp),
                color = Color.White,
            )
        }
        Box(
            Modifier
                .weight(1f)
                .height(28.dp)
                .pointerInput(duration) {
                    if (duration <= 0) return@pointerInput
                    val inset = 7.dp.toPx()
                    val usable = (size.width - inset * 2).coerceAtLeast(1f)
                    detectTapGestures { offset ->
                        val target = (((offset.x - inset) / usable).coerceIn(0f, 1f) * duration).toLong()
                        viewModel.startSeekPreview()
                        viewModel.previewSeekTo(target)
                        viewModel.endSeekPreview()
                        viewModel.noteControlInteraction()
                    }
                }
                .pointerInput(duration) {
                    if (duration <= 0) return@pointerInput
                    val inset = 7.dp.toPx()
                    val usable = (size.width - inset * 2).coerceAtLeast(1f)

                    fun fractionAt(x: Float) = ((x - inset) / usable).coerceIn(0f, 1f)
                    detectDragGestures(
                        onDragStart = { offset ->
                            val f = fractionAt(offset.x)
                            dragFraction = f
                            viewModel.startSeekPreview()
                            viewModel.previewSeekTo((f * duration).toLong())
                            viewModel.noteControlInteraction()
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val f = fractionAt(change.position.x)
                            dragFraction = f
                            viewModel.previewSeekTo((f * duration).toLong())
                            viewModel.noteControlInteraction()
                        },
                        onDragEnd = {
                            viewModel.endSeekPreview()
                            dragFraction = null
                        },
                        onDragCancel = {
                            viewModel.cancelSeekPreview()
                            dragFraction = null
                        },
                    )
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val centerY = size.height / 2f
                val trackHeight = 6.dp.toPx()
                val thumbRadius = if (dragFraction != null) 8.dp.toPx() else 7.dp.toPx()
                val inset = 7.dp.toPx()
                val usable = (size.width - inset * 2).coerceAtLeast(1f)
                val centerX = inset + fraction * usable
                val trackTop = centerY - trackHeight / 2f
                val radius = CornerRadius(trackHeight / 2f)

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(inset, trackTop),
                    size = Size(usable, trackHeight),
                    cornerRadius = radius,
                )
                if (centerX > inset) {
                    drawRoundRect(
                        color = primary,
                        topLeft = Offset(inset, trackTop),
                        size = Size(centerX - inset, trackHeight),
                        cornerRadius = radius,
                    )
                }
                if (dragFraction != null) {
                    drawCircle(
                        color = primary.copy(alpha = 0.35f),
                        radius = thumbRadius * 1.7f,
                        center = Offset(centerX, centerY),
                    )
                }
                drawCircle(
                    color = Color.White,
                    radius = thumbRadius,
                    center = Offset(centerX, centerY),
                )
                drawCircle(
                    color = primary,
                    radius = thumbRadius * 0.5f,
                    center = Offset(centerX, centerY),
                )
            }
        }
        Box(Modifier.width(50.dp), contentAlignment = Alignment.CenterEnd) {
            LabelText(
                formatTime(duration),
                color = Color.White,
            )
        }
    }
}

/**
 * 长按遥控器快进 / 快退时显示的轻量进度条。
 * 只有时间和进度，不包含按钮、不获取焦点，避免和控制条抢方向键。
 */
@Composable
fun SeekIndicatorBar(
    indicator: SeekIndicator?,
    modifier: Modifier = Modifier,
) {
    if (indicator == null) return
    val duration = indicator.durationMs.takeIf { it > 0 }
    val fraction =
        if (duration != null) {
            (indicator.positionMs.toFloat() / duration).coerceIn(0f, 1f)
        } else {
            0f
        }
    val primary = MaterialTheme.colorScheme.primary

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp)
                .padding(bottom = 28.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LabelText(
                formatTime(indicator.positionMs),
                Modifier.width(50.dp),
                color = Color.White,
            )
            Canvas(Modifier.weight(1f).height(18.dp)) {
                val centerY = size.height / 2f
                val trackHeight = 5.dp.toPx()
                val thumbRadius = 7.dp.toPx()
                val usable = (size.width - thumbRadius * 2).coerceAtLeast(1f)
                val centerX = thumbRadius + fraction * usable
                val trackTop = centerY - trackHeight / 2f
                val radius = CornerRadius(trackHeight / 2f)

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(thumbRadius, trackTop),
                    size = Size(usable, trackHeight),
                    cornerRadius = radius,
                )
                if (centerX > thumbRadius) {
                    drawRoundRect(
                        color = primary,
                        topLeft = Offset(thumbRadius, trackTop),
                        size = Size(centerX - thumbRadius, trackHeight),
                        cornerRadius = radius,
                    )
                }
                drawCircle(
                    color = Color.White,
                    radius = thumbRadius,
                    center = Offset(centerX, centerY),
                )
                drawCircle(
                    color = primary,
                    radius = thumbRadius * 0.5f,
                    center = Offset(centerX, centerY),
                )
            }
            LabelText(
                if (duration != null) formatTime(duration) else "--:--",
                Modifier.width(50.dp),
                color = Color.White,
            )
        }
    }
}

/** 右侧滑出的配置面板，按「播放 / 画面声音 / 字幕音轨」三个 Tab 分类。 */
@Composable
fun SettingsMenu(
    brightness: Float,
    volume: Float,
    onClose: () -> Unit,
    onInteract: () -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onPickSubtitle: () -> Unit,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
) {
    val tabTitles = listOf("播放", "画面声音", "字幕", "音轨")
    var selectedTab by remember { mutableIntStateOf(0) }
    val textTracks by viewModel.textTracks.collectAsState()
    val audioTracks by viewModel.audioTracks.collectAsState()
    val subtitleScale by viewModel.subtitleTextScale.collectAsState()
    val subtitleBottom by viewModel.subtitleBottomFraction.collectAsState()
    val subtitleBackground by viewModel.subtitleBackground.collectAsState()
    val manualSubtitleName by viewModel.manualSubtitleName.collectAsState()
    LaunchedEffect(Unit) {
        withFrameNanos {
            viewModel.menuFocus.value.requestFocus()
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
                    detectTapGestures { offset ->
                        val panelEdgeX = size.width - 460.dp.toPx()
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
                .background(Color(0xF21A1A1A)),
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
            HorizontalDivider(color = Color.White.copy(alpha = 0.28f))
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.2f))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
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
                            viewModel.seekSteps.map { "${it}s" to { } },
                            selectedIndex =
                                viewModel.seekSteps.indexOf(
                                    viewModel.seekStep.collectAsState().value,
                                ),
                            column = 6,
                        ) { value -> viewModel.setSeekStep(viewModel.seekSteps[value]) }

                        SectionTitle("控制条自动隐藏")
                        ChoiceGrid(
                            viewModel.controlHideSecondsOptions.map { "${it}s" to { } },
                            selectedIndex =
                                viewModel.controlHideSecondsOptions.indexOf(
                                    viewModel.controlHideSeconds.collectAsState().value,
                                ),
                            column = 3,
                        ) { index ->
                            viewModel.setControlHideSeconds(viewModel.controlHideSecondsOptions[index])
                        }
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
                            "系统时间",
                            viewModel.showCurrentTime.collectAsState().value,
                            { viewModel.toggleShowCurrentTime() },
                            padding = 8.dp,
                        )
                        SettingSwitchRow(
                            "视频进度",
                            viewModel.showProgressInfo.collectAsState().value,
                            { viewModel.toggleShowProgressInfo() },
                            padding = 8.dp,
                        )

                        SectionTitle("媒体信息")
                        val info = viewModel.mediaInfo.collectAsState().value
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (info == null || (info.video == null && info.audio == null)) {
                                Text(
                                    "等待媒体信息…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.6f),
                                )
                            } else {
                                info.video?.let {
                                    BodyText("视频  $it", color = Color.White.copy(alpha = 0.85f), size = TextSize.Small)
                                }
                                info.audio?.let {
                                    BodyText("音频  $it", color = Color.White.copy(alpha = 0.85f), size = TextSize.Small)
                                }
                            }
                        }
                    }
                    2 -> {
                        SectionTitle("字幕轨道")
                        TrackOptionList(textTracks) { option ->
                            onInteract()
                            viewModel.selectTextTrack(option)
                        }

                        SectionTitle("字幕大小")
                        ChoiceGrid(
                            viewModel.subtitleTextScales.map { it.second to { } },
                            selectedIndex =
                                viewModel.subtitleTextScales.indexOfFirst {
                                    it.first == subtitleScale
                                }.coerceAtLeast(0),
                            column = 4,
                        ) { index -> viewModel.setSubtitleTextScale(viewModel.subtitleTextScales[index].first) }

                        SectionTitle("字幕位置")
                        ChoiceGrid(
                            viewModel.subtitleBottomFractions.map { it.second to { } },
                            selectedIndex =
                                viewModel.subtitleBottomFractions.indexOfFirst {
                                    it.first == subtitleBottom
                                }.coerceAtLeast(0),
                            column = 3,
                        ) { index -> viewModel.setSubtitleBottomFraction(viewModel.subtitleBottomFractions[index].first) }

                        SettingSwitchRow(
                            "字幕半透明背景",
                            subtitleBackground,
                            { viewModel.toggleSubtitleBackground() },
                            padding = 8.dp,
                        )

                        SectionTitle("字幕时间轴")
                        val offsetMs = viewModel.subtitleOffsetMs.collectAsState().value
                        StepperRow(
                            when {
                                offsetMs == 0L -> "无偏移"
                                offsetMs > 0 -> "延后 ${abs(offsetMs) / 1000.0} 秒"
                                else -> "提前 ${abs(offsetMs) / 1000.0} 秒"
                            },
                            { delta -> viewModel.adjustSubtitleOffset((delta * 500).roundToLong()) },
                            step = 1f,
                        )

                        SectionTitle("外挂字幕")
                        DefaultBtn(
                            onPickSubtitle,
                            label =
                                if (manualSubtitleName.isBlank()) {
                                    "选择字幕文件"
                                } else {
                                    "重新选择（$manualSubtitleName）"
                                },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        SectionTitle("默认字幕")
                        SettingSwitchRow(
                            "自动加载同名字幕",
                            viewModel.autoSubtitle.collectAsState().value,
                            onCheckedChange = { v -> viewModel.setAutoSubtitle(v) },
                            padding = 8.dp,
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
        color = Color.White,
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
    // 外部 selectedIndex 变化时同步内部状态
    var selected by remember(selectedIndex) { mutableIntStateOf(selectedIndex) }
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
                            selectedContentColor = Color.White,
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            focusedSelectedContentColor = Color.White,
                            focusedSelectedContainerColor = MaterialTheme.colorScheme.secondary,
                        ),
                    modifier =
                        Modifier.tvTouchClick {
                            selected = items.indexOf(item)
                            onChanged(selected)
                        },
                ) {
                    LabelText(item.first, color = LocalContentColor.current)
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
    step: Float = 0.05f,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBtn(Icons.Default.Remove, { onDelta(-step) })
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        IconBtn(Icons.Filled.Add, { onDelta(step) })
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
    val toast by viewModel.toastMessage.collectAsState()
    val playWhenReady by viewModel.playWhenReady.collectAsState()
    val isBuffering by viewModel.isBuffering.collectAsState()

    val progressState =
        rememberProgressStateWithTickInterval(
            player = viewModel.controller.player,
            // 每 500ms 更新一次进度
            tickIntervalMs = 500L,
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
                if (!playWhenReady && !isBuffering) {
                    Box(
                        Modifier.setBackGround(bgColor = Color.Black.copy(alpha = 0.8f), padding = 8.dp),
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
                if (toast.isNotEmpty()) {
                    Box(
                        Modifier.setBackGround(bgColor = Color.Black.copy(alpha = 0.8f), padding = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(toast, color = Color.White)
                    }
                    // 以提示文本为 key：新提示会重置倒计时，不会被旧计时提前清掉
                    LaunchedEffect(toast) {
                        delay(durationMs.milliseconds)
                        viewModel.cleanToastMessage()
                    }
                }
            }
            Box(Modifier.weight(1f))
        }
    }
}
