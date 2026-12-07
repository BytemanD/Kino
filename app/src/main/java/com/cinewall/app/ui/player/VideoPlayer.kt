package com.cinewall.app.ui.player

import android.view.View
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.material3.Player
import com.cinewall.app.ui.components.IconBtn
import com.cinewall.app.ui.components.LabelText
import com.cinewall.app.ui.components.TextSize
import com.cinewall.app.ui.components.TitleText
import com.cinewall.app.ui.viewmodels.PlayerViewModel
import com.cinewall.app.ui.viewmodels.ScaleMode

/** 只负责把 ExoPlayer 的播放画面挂到 Compose 树上，控制逻辑全部在 PlayerViewModel / PlayerController。 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
) {
    Player(
        player = viewModel.controller.player,
        modifier = modifier.fillMaxSize(),
        showControls = viewModel.showControl.collectAsState().value,
        contentScale =
            when (viewModel.playerScale.collectAsState().value) {
                ScaleMode.FIT -> ContentScale.Fit
                ScaleMode.ZOOM -> ContentScale.Crop
                ScaleMode.FILL -> ContentScale.FillBounds
            },
        // 1.12 的 Player 默认用 PlayerDefaults.CenterControls；这里不需要默认中央按钮。
        centerControls = null,
        // 默认的 Subtitles 使用系统字幕样式，背景是黑色；这里换成透明背景的 SubtitleView。
        subtitles = { SubtitleOverlay(viewModel.controller) },
        topControls = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    TitleText(
                        viewModel.mediaTitle.collectAsState().value,
                        size = TextSize.Large,
                        color = Color.White,
                    )
                    if (viewModel.currentMedia.collectAsState().value?.fileName!!.isNotBlank()) {
                        LabelText(
                            viewModel.currentMedia.collectAsState().value?.fileName ?: "",
                            color = Color.White,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBtn(Icons.Default.MoreVert, { viewModel.togglePanel() })
                }
            }
        },
        bottomControls = {
            BottomControls(viewModel)
        },
    )
}

/** media3 的默认字幕样式带黑底；这里用 SubtitleView + 透明背景样式接管字幕渲染。 */
@OptIn(UnstableApi::class)
@Composable
private fun SubtitleOverlay(
    controller: PlayerController,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { context ->
            SubtitleView(context).apply {
                controller.bindSubtitleView(this)
                isClickable = false
                isFocusable = false
                isFocusableInTouchMode = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        },
        modifier = modifier.fillMaxSize(),
    )
}
