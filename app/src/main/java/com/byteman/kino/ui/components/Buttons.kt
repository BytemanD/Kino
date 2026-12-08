package com.byteman.kino.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.contentColorFor

enum class BtnSize {
    Large,
    Medium,
    Small,
}

@Composable
fun IconBtn(
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    color: Color? = null,
    bgColor: Color? = null,
    size: BtnSize = BtnSize.Medium,
    padding: Dp = 4.dp,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused = interactionSource.collectIsFocusedAsState()
    val btnSize =
        when (size) {
            BtnSize.Small -> 36.dp
            BtnSize.Medium -> 42.dp
            BtnSize.Large -> 48.dp
        }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier =
            modifier
                .padding(padding)
                .size(btnSize)
                .tvTouchClick(onClick),
        colors =
            if (bgColor == null) {
                IconButtonDefaults.colors()
            } else {
                IconButtonDefaults.colors(
                    contentColor = color ?: MaterialTheme.colorScheme.onSurface,
                    containerColor = bgColor,
                )
            },
        glow = ButtonDefaults.glow(focusedGlow = Glow(MaterialTheme.colorScheme.secondary, 16.dp)),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = icon.name,
            modifier = Modifier.size(btnSize - padding * 2),
            tint = if (focused.value) MaterialTheme.colorScheme.surface else LocalContentColor.current,
        )
    }
}

@Composable
fun DefaultBtn(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: ImageVector? = null,
    appendIcon: ImageVector? = null,
    enabled: Boolean = true,
    bgColor: Color? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    if (icon != null && label == null) {
        return IconBtn(icon, onClick, enabled = enabled)
    }
    Button(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier.tvTouchClick { if (enabled) onClick() },
        scale = ButtonDefaults.scale(focusedScale = 1.05f),
        glow = ButtonDefaults.glow(focusedGlow = Glow(MaterialTheme.colorScheme.secondary, 16.dp)),
        colors =
            if (bgColor != null) {
                ButtonDefaults.colors(
                    contentColor = MaterialTheme.colorScheme.contentColorFor(bgColor),
                    containerColor = bgColor,
                )
            } else {
                ButtonDefaults.colors()
            },
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = icon.name,
                tint = LocalContentColor.current,
            )
            Spacer(Modifier.width(4.dp))
        }
        if (label != null) {
            TitleText(label, color = LocalContentColor.current)
        }
        if (appendIcon != null) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = appendIcon,
                contentDescription = appendIcon.name,
                tint = LocalContentColor.current,
            )
        }
    }
}
