package com.byteman.kino.ui.components

import android.util.Log
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.ui.theme.RatingGold
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** 首页 Hero 轮播：使用 Compose for TV 官方 Carousel */
@Composable
fun HeroCarousel(
    items: List<MediaItem>,
    onPlay: (MediaItem) -> Unit,
    onDetails: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    autoScrollDelay: Int = 5000,
) {
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })

    LaunchedEffect(pagerState) {
        while (true) {
            Log.d("APP", "autoScrollDelay $autoScrollDelay")
            delay(autoScrollDelay.milliseconds)
            val nextPage =
                if (pagerState.currentPage >= items.size - 1) {
                    0
                } else {
                    pagerState.currentPage + 1
                }
            pagerState.animateScrollToPage(nextPage)
        }
    }

    Box(
        modifier = modifier.fillMaxWidth().height(400.dp),
    ) {
        HorizontalPager(
            state = pagerState,
//            modifier = modifier.focusProperties {
//                left = FocusRequester.Cancel
//                right = FocusRequester.Cancel
//            },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            pageSpacing = 12.dp,
        ) { page ->
            val isCurrentPage = pagerState.currentPage == page
            HeroPage(
                item = items[page],
                isFirst = page == 0,
                isLast = page == items.size - 1,
                onPlay = onPlay,
                onDetails = onDetails,
            )
        }
//        Box(
//            modifier = Modifier.fillMaxHeight().background(Color.Red).padding(bottom = 4.dp, start = 300.dp, end = 4.dp),
// //            horizontalAlignment =  Alignment.End,
//        ) {
// //            Spacer(Modifier.weight(1f))
//        }
        CapsuleIndicator(pagerState, modifier = Modifier.padding(top = 380.dp, end = 20.dp))
    }
}

@Composable
fun CapsuleIndicator(
    pagerState: PagerState,
    modifier: Modifier = Modifier,
    capsuleWidth: Dp = 8.dp,
    capsuleHeight: Dp = 4.dp,
    spacing: Dp = 8.dp,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.weight(1f))
        repeat(pagerState.pageCount) { index ->
            val isActive = pagerState.currentPage == index
            val width by animateDpAsState(
                targetValue = if (isActive) capsuleWidth * 3 else capsuleWidth,
                animationSpec = tween(300),
                label = "capsuleWidth",
            )
            Box(
                modifier =
                    Modifier
                        .padding(horizontal = spacing / 2)
                        .width(width)
                        .height(capsuleHeight)
                        .clip(RoundedCornerShape(capsuleHeight / 2))
                        .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun HeroPage(
    item: MediaItem,
    isFirst: Boolean,
    isLast: Boolean,
    onPlay: (MediaItem) -> Unit,
    onDetails: (MediaItem) -> Unit,
) {
    // 渐变终点跟随主题背景色：深色主题仍是暗色电影感，明亮主题过渡到暖白
    val surfaceColor = MaterialTheme.colorScheme.background
    val onSurface = MaterialTheme.colorScheme.onSurface
    val mutedText = Color.White
    val faintText = onSurface.copy(alpha = 0.55f)

    val imageUrl =
        item.backdropPath.takeIf { it.isNotBlank() }
            ?: item.posterPath.takeIf { it.isNotBlank() }

    Card(
        { onPlay(item) },
        scale = CardDefaults.scale(focusedScale = 1.02f),
        // 长按（遥控器按住确认键 / 手指长按）进入详情页；短按仍然直接播放
        onLongClick = { onDetails(item) },
        modifier =
            Modifier.fillMaxSize()
                .focusProperties {
                    if (isFirst) {
                        left = FocusRequester.Cancel
                    }
                    if (isLast) {
                        right = FocusRequester.Cancel
                    }
                }.pointerInput(item.id) {
                    detectTapGestures(
                        onTap = { onPlay(item) },
                        onLongPress = { onDetails(item) },
                    )
                },
        glow =
            CardDefaults.glow(
                focusedGlow = Glow(elevationColor = Color.Gray, elevation = 8.dp),
            ),
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        Box {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color.DarkGray,
                                    surfaceColor.copy(alpha = 0.3f),
                                    Color.Transparent,
                                ),
                                start = Offset(0f, Float.POSITIVE_INFINITY),
                                end = Offset(Float.POSITIVE_INFINITY, 0f),
                            ),
                        ),
            )

            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(
                    text = item.displayTitle,
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                SpacedRow {
                    if (item.voteAverage > 0) {
                        Text("★ ${"%.1f".format(item.voteAverage)}", color = RatingGold)
                    }
                    if (item.year > 0) {
                        Text("·", color = faintText)
                        Text(item.year.toString(), color = mutedText)
                    }
                    if (item.genres.isNotBlank()) {
                        Text("·", color = faintText)
                        Text(item.genres.take(28), color = mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    StaticChip(if (item.mediaType == MediaType.TV_SHOW) "剧集" else "电影")
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = item.overview.ifBlank { "暂无简介，文件：${item.fileName}" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = mutedText,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(0.62f),
                )
                Spacer(Modifier.height(24.dp))
                SpacedRow(space = 12) {
                    IconBtn(
                        Icons.Filled.PlayArrow,
                        { onPlay(item) },
                        color = Color.White,
                        bgColor = MaterialTheme.colorScheme.primary,
                    )
                    DefaultBtn({ onDetails(item) }, icon = Icons.Filled.Info, label = " 详情")
                }
            }
        }
    }
}
