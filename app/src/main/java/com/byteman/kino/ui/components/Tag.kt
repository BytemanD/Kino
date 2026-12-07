package com.byteman.kino.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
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
fun Tag(
    key: String,
    value: String,
    modifier: Modifier = Modifier,
    size: TextSize = TextSize.Medium,
    borderRadius: Dp = 4.dp,
    color: Color? = null,
) {
    val color = color ?: MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier.border(1.dp, color, shape = RoundedCornerShape(borderRadius)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LabelText(
            key,
            modifier =
                Modifier.background(
                    color,
                    shape =
                        RoundedCornerShape(
                            topStart = borderRadius,
                            bottomStart = borderRadius,
                        ),
                ).padding(4.dp),
            color = Color.White,
            size = size,
        )
        LabelText(
            value,
            modifier =
                Modifier.background(
                    Color.White,
                    shape =
                        RoundedCornerShape(
                            topEnd = borderRadius,
                            bottomEnd = borderRadius,
                        ),
                ).padding(4.dp),
            color = Color.Black,
            size = size,
        )
    }
}
