package com.cinewall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme

@Composable
fun SpacedRow(
    modifier: Modifier = Modifier,
    space: Int = 8,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(space.dp),
        verticalAlignment = verticalAlignment,
        content = content,
    )
}

@Composable
fun OutlinedBox(
    borderRadius: Dp = 8.dp,
    padding: Dp = 4.dp,
    color: Color? = null,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(borderRadius)
    val color = color ?: MaterialTheme.colorScheme.surface
    Box(
        Modifier.background(color.copy(alpha = 0.5f), shape)
            .border(borderWidth, color, shape).padding(padding),
        content = content,
    )
}
