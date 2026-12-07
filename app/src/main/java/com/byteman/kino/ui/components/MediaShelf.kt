package com.byteman.kino.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.PlaybackProgress

/** 横向海报货架：标题 + 数量 + 查看全部 + 遥控器可左右移动的海报行 */
@Composable
fun MediaShelf(
    modifier: Modifier = Modifier,
    title: String,
    items: List<MediaItem>,
    onOpen: (MediaItem) -> Unit,
    onSeeAll: (() -> Unit)? = null,
    progressFor: (MediaItem) -> PlaybackProgress? = { null },
) {
    if (items.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeadlineText(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                size = TextSize.Small
            )
            HeadlineText(
                title,
//                color = MaterialTheme.colorScheme.onSurface,
                size = TextSize.Small
            )
            Spacer(Modifier.weight(1f))
            if (onSeeAll != null) {
                Surface(
                    onClick = onSeeAll,
                    modifier = Modifier.padding(horizontal = 4.dp).tvTouchClick(onSeeAll),
                    colors =
                        ClickableSurfaceDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            focusedContentColor = Color.White,
                        ),
                    //                    tonalElevation = 40.dp
                    glow =
                        ClickableSurfaceDefaults.glow(
                            focusedGlow = Glow(Color.Gray, 14.dp),
                        ),
                ) {
                    LabelText(
                        "全部 · ${items.size} →",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        size = TextSize.Large,
                        color = Color.Unspecified,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        ) {
            items(items.take(14), key = { it.id }) { item ->
                val progress = progressFor(item)
                TvPosterCard(
                    item = item,
                    onClick = { onOpen(item) },
                    watchFraction = progress?.fraction ?: 0f,
                    completed = progress?.completed == true,
                )
            }
        }
    }
}
