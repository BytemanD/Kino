package com.cinewall.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import com.cinewall.app.repository.ConfigRepository
import com.cinewall.app.ui.components.BodyText
import com.cinewall.app.ui.components.DefaultBtn
import com.cinewall.app.ui.components.HeadlineText
import com.cinewall.app.ui.components.SpacedRow
import com.cinewall.app.ui.components.TextSize
import com.cinewall.app.ui.components.TitleText
import com.cinewall.app.ui.components.setBackGround
import com.cinewall.app.ui.viewmodels.WelcomeViewModel

@Composable
fun WelcomeScreen(
    configRepository: ConfigRepository,
    modifier: Modifier = Modifier,
    viewModel: WelcomeViewModel =
        androidx.lifecycle.viewmodel.compose.viewModel(
            factory = WelcomeViewModel.factory(configRepository),
        ),
) {
    Row(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(
                colors =
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.tertiary,
                    ),
            ),
        ),
    ) {
        Column(
            Modifier.padding(68.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            HeadlineText(
                "把影院，\n留在家里。",
                maxLines = 2,
                color = MaterialTheme.colorScheme.secondary,
                size = TextSize.Large,
            )
            BodyText(
                "选择本地文件夹或外接 USB 磁盘，Kino 会递归扫描视频、识别电影与剧集，" +
                    "再从 TMDB 取回海报、评分与简介，整理成一面安静的海报墙。",
                modifier = Modifier.width(500.dp).padding(vertical = 16.dp),
                maxLines = 4,
                color = Color.White,
                size = TextSize.Large,
            )
            Spacer(Modifier.weight(1f))
            Step("01", "授予文件访问权限", "Android TV 需要“所有文件访问权限”才能读取外接磁盘")
            Step("02", "添加媒体目录", "文件夹或整块磁盘都可以，支持多层子目录")
            Step("03", "自动刮削与播放", "同名外挂字幕会自动加载，播放进度自动保存")
            Spacer(Modifier.weight(1f))

            DefaultBtn(
                { viewModel.setComplete() },
                label = "进入 Kino",
                appendIcon = Icons.AutoMirrored.Filled.ArrowForward,
            )
        }

        val colors =
            listOf(
                MaterialTheme.colorScheme.secondary,
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.tertiary,
            )
        FanPosterStack(Modifier.fillMaxSize(), posterCount = colors.size) { index ->
            MockPoster(color = colors[index], label = if (index == 1) "Kino" else null)
        }
    }
}

@Composable
fun FanPosterStack(
    modifier: Modifier = Modifier,
    posterCount: Int = 3,
    content: @Composable (index: Int) -> Unit,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val angleStep = 10f
        val centerIndex = posterCount / 2
        val translation = 200.dp

        repeat(posterCount) { index ->
            val offset = index - centerIndex
            val angle = offset * angleStep

            Box(
                modifier =
                    Modifier
                        .graphicsLayer {
                            // 所有卡片以同一个底部中心为旋转轴
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            rotationZ = angle
                            // 只做水平方向的扇形展开，垂直方向不动
                            translationX = offset * translation.toPx() * 0.55f
                            translationY = offset * translation.toPx() * (if (index / 2 == 0) 0.25f else -0.25f)
                        }
                        .zIndex((posterCount - kotlin.math.abs(offset)).toFloat()),
            ) {
                content(index)
            }
        }
    }
}

@Composable
private fun Step(
    index: String,
    title: String,
    detail: String,
) {
    SpacedRow(space = 16) {
        Box(
            Modifier.setBackGround(
                bgColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                borderRadius = 4.dp,
                borderColor = Color.White,
                padding = 8.dp,
            ),
        ) {
            TitleText(index, color = Color.White)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TitleText(title, color = MaterialTheme.colorScheme.secondary)
            TitleText(detail, color = Color.White, size = TextSize.Small)
        }
    }
}

@Composable
private fun MockPoster(
    color: Color? = null,
    label: String? = null,
) {
    Box(
        Modifier.setBackGround(
            brush =
                Brush.linearGradient(
                    colors =
                        listOf(
                            color ?: MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.surface,
                            color ?: MaterialTheme.colorScheme.primary,
                        ),
                ),
        )
            .size(200.dp, 300.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) {
            TitleText(
                label,
                color = MaterialTheme.colorScheme.onSurface,
                size = TextSize.Large,
            )
        } else {
            Icon(
                Icons.Outlined.PlayCircle,
                contentDescription = "",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
