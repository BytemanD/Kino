package com.byteman.kino.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Typography

/** TV 字号：基于 1920x1080 遥控器远距离观看，字号比手机大 */
fun getSizedTypography(size: Float): Typography {
    return Typography(
        displayLarge = TextStyle(fontSize = 56.sp * size, fontWeight = FontWeight.Bold),
        displayMedium = TextStyle(fontSize = 44.sp * size, fontWeight = FontWeight.Bold),
        displaySmall = TextStyle(fontSize = 36.sp * size, fontWeight = FontWeight.Bold),
        headlineLarge = TextStyle(fontSize = 32.sp * size, fontWeight = FontWeight.Bold),
        headlineMedium = TextStyle(fontSize = 26.sp * size, fontWeight = FontWeight.SemiBold),
        headlineSmall = TextStyle(fontSize = 22.sp * size, fontWeight = FontWeight.SemiBold),
        titleLarge = TextStyle(fontSize = 20.sp * size, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 16.sp * size, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontSize = 14.sp * size, fontWeight = FontWeight.Medium),
        bodyLarge = TextStyle(fontSize = 18.sp * size),
        bodyMedium = TextStyle(fontSize = 16.sp * size),
        bodySmall = TextStyle(fontSize = 14.sp * size),
        labelLarge = TextStyle(fontSize = 15.sp * size, fontWeight = FontWeight.Medium),
        labelMedium = TextStyle(fontSize = 13.sp * size, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = 11.sp * size),
    )
}
