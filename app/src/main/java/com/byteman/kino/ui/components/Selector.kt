package com.byteman.kino.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SelectableRow(
    items: List<String>,
    onClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    selected: Int = 0,
    circle: Boolean = true,
    border: Boolean = true,
    color: Color? = null,
    leftEdge: FocusRequester = FocusRequester.Default,
    rightEdge: FocusRequester = FocusRequester.Default,
    startEdge: FocusRequester = FocusRequester.Default,
    endEdge: FocusRequester = FocusRequester.Default,
) {
    // 外部 selected 变化时同步内部状态（同时防住 -1 之类的越界值）
    var selectedIndex by remember(selected) { mutableIntStateOf(selected.coerceAtLeast(0)) }
    val shape = if (circle) CircleShape else RoundedCornerShape(8.dp)
    val color = color ?: MaterialTheme.colorScheme.primary
    Row(
        modifier
            .padding(2.dp)
            .border(1.dp, if (border) MaterialTheme.colorScheme.border else Color.Transparent, shape)
            .background(MaterialTheme.colorScheme.surfaceVariant, shape) // 1. 背景圆角
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { index, string ->
            FilterChip(
                selected = selectedIndex == index,
                onClick = {
                    selectedIndex = index
                    onClick(selectedIndex)
                },
                colors =
                    FilterChipDefaults.colors(
//                        containerColor = Color.Transparent,
                        selectedContentColor = Color.White,
                        selectedContainerColor = color,
//                        focusedSelectedContentColor = Color.White,
                        focusedSelectedContentColor = Color.White,
                        focusedSelectedContainerColor = color,
                    ),
                glow =
                    FilterChipDefaults.glow(
                        focusedGlow =
                            Glow(
                                elevationColor = MaterialTheme.colorScheme.secondary,
                                elevation = 16.dp,
                            ),
                    ),
                border =
                    FilterChipDefaults.border(
                        border = Border.None,
                        selectedBorder = Border.None,
                        focusedSelectedBorder = Border.None,
                        focusedBorder = Border.None,
                    ),
                shape =
                    FilterChipDefaults.shape(
                        shape = shape,
                        selectedShape = shape,
                        focusedShape = shape,
                    ),
                modifier =
                    Modifier
                        .border(0.dp, Color.Transparent, shape)
                        .focusProperties {
                            left = if (index == 0) leftEdge else FocusRequester.Default
                            right = if (index == items.size - 1) rightEdge else FocusRequester.Default
                            start = startEdge
                            end = endEdge
                        }
                        .tvTouchClick {
                            selectedIndex = index
                            onClick(selectedIndex)
                        },
            ) {
                BodyText(string, color = LocalContentColor.current)
            }
        }
    }
}
