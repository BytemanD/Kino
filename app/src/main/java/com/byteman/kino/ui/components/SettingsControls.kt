package com.byteman.kino.ui.components

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.SwitchDefaults
import androidx.tv.material3.Text

/** 简单布尔配置统一用「文字说明 + 开关」，不再用开/关按钮模拟。 */
@Composable
fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    padding: Dp = 16.dp,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        onClick = { onCheckedChange(!checked) },
        scale = CardDefaults.scale(focusedScale = 1.02f),
        glow = CardDefaults.glow(focusedGlow = Glow(MaterialTheme.colorScheme.secondary, 16.dp)),
    ) {
        Row(
            modifier = Modifier.padding(padding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .tvTouchClick { onCheckedChange(!checked) },
            ) {
                if (label.isNotEmpty()) {
                    TitleText(label)
                }

                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                    ),
            )
        }
    }
}

/** 单选配置统一用「文字说明 + radio 列表」，与 [SettingSwitchRow] 保持一致的卡片外观。 */
@Composable
fun <T> SettingRadioGroupRow(
    title: String,
    items: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            TitleText(title)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        SelectableRow(
            items.map { it.first },
            { v ->
                onSelect(items[v].second)
                Log.i("APP", "change item: [$v, ${items[v]}]")
            },
            // 当前值不在选项里（例如配置里的旧档位）时回退到第一项，避免抛 NoSuchElementException
            selected = items.indexOfFirst { it.second == selected }.coerceAtLeast(0),
            leftEdge = FocusRequester.Cancel,
            rightEdge = FocusRequester.Cancel,
        )
    }
}

/**
 * 与 [SettingRadioGroupRow] 同款「文字说明 + 选项」行布局，
 * 但右侧选项由调用方渲染成卡片列表（例如主题配色），而不是 radioGroup。
 */
@Composable
fun <T> SettingCardListRow(
    label: String,
    items: List<T>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    itemContent: @Composable RowScope.(item: T, selected: Boolean, onClick: () -> Unit) -> Unit,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            TitleText(label)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEachIndexed { index, item ->
                    itemContent(item, index == selected) { onSelect(index) }
                }
            }
        }
    }
}

@Composable
fun SettingButtonRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    button: @Composable () -> Unit,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            TitleText(title)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                LabelText(subtitle)
            }
        }
        Spacer(Modifier.weight(1f))
        button()
    }
}
