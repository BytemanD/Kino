package com.cinewall.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.cinewall.app.R

/**
 * Kino 三笔楔形 K 标（定稿 M3，金渐变，来自 drawable/kino_mark.xml）。
 *
 * - 不传 [color]：显示定稿的金渐变，与启动图标 / banner 一致
 * - 传 [color]：用 ColorFilter.tint 覆盖成单色，可跟随主题（深色金 / 浅色铜）
 */
@Composable
fun CineWallMark(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    color: Color? = null,
    bgColor: Color? = null,
) {
    Image(
        painter = painterResource(R.drawable.kino_mark),
        contentDescription = null,
        modifier =
            modifier.size(size).setBackGround(
                bgColor = bgColor ?: MaterialTheme.colorScheme.background,
            ),
        colorFilter = color?.let { ColorFilter.tint(it, BlendMode.SrcIn) },
    )
}

@Composable
fun CineWallLogo(
    modifier: Modifier = Modifier,
    fontSize: Int = 21,
    markSize: Dp = 38.dp,
    markColor: Color? = null,
    markBgColor: Color? = null,
    textColor: Color? = null,
    showWord: Boolean = true
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        CineWallMark(size = markSize, color = markColor, bgColor = markBgColor)
        if (showWord)
            Text(
                text = "Kino",
                style =
                    TextStyle(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 3.sp,
                        fontSize = fontSize.sp,
                    ),
                color = textColor ?: MaterialTheme.colorScheme.onSurface,
            )
    }
}
