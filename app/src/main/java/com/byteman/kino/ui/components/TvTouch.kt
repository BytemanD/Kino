package com.byteman.kino.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 为 androidx.tv.material3 组件补充触摸点击支持。
 *
 * tv-material 的 tvClickable 只实现了 handleDPadEnter（遥控器确认键），
 * 不处理手指触摸，所以在平板/手机上点按钮没有反应。
 * 这里用 pointerInput 单独监听轻触，不影响原有的 D-Pad 焦点导航。
 */
fun Modifier.tvTouchClick(onClick: () -> Unit): Modifier =
    this.then(
        Modifier.pointerInput(onClick) {
            detectTapGestures(onTap = { onClick() })
        },
    )

/** 按键统一拦截：命中 [actions] 里的键码时在 KeyDown 触发并消费事件。 */
fun Modifier.bindKeyEvents(
    actions: Map<Int, () -> Unit>,
    returnDefault: Boolean = false,
): Modifier =
    onKeyEvent { event ->
        val keyCode = event.key.nativeKeyCode
        if (actions.containsKey(keyCode)) {
            if (event.type == KeyEventType.KeyDown) {
                actions[keyCode]?.let { it() }
            }
            return@onKeyEvent true
        }
        return@onKeyEvent returnDefault
    }

/** 圆角背景 / 边框 / 内边距的常用组合。 */
fun Modifier.setBackGround(
    bgColor: Color = Color.Unspecified,
    brush: Brush? = null,
    borderRadius: Dp = 8.dp,
    borderWidth: Dp = 0.dp,
    borderColor: Color? = null,
    padding: Dp = 4.dp,
): Modifier {
    val shape = RoundedCornerShape(borderRadius)
    var modifier =
        if (brush != null) {
            this.background(brush = brush, shape = shape)
        } else {
            this.background(color = bgColor, shape = shape)
        }
    if (borderWidth > 0.dp) {
        modifier = modifier.border(borderWidth, borderColor ?: Color.Gray, shape)
    }
    return modifier.padding(padding)
}
