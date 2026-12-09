package com.byteman.kino.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ChipGroup(
    items: List<String>,
    onChanged: (Int) -> Unit,
    defaultSelected: Int = 0,
    label: String? = null,
    labelStyle: TextStyle = MaterialTheme.typography.titleMedium,
) {
    // 外部 defaultSelected 变化时同步内部状态
    var selected by remember(defaultSelected) { mutableIntStateOf(defaultSelected) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
//        modifier = Modifier.padding(2.dp),
    ) {
        if (label != null) {
            Text(label, style = labelStyle.copy(color = MaterialTheme.colorScheme.onSurface))
            Spacer(Modifier.width(2.dp))
        }
        items.forEachIndexed { index, label ->
            // 2. 绑定选中状态
            FilterChip(
                selected = selected == index,
                onClick = {
                    // 3. 点击时切换状态
                    selected = index
                    onChanged(selected)
                },
                modifier =
                    Modifier.tvTouchClick({
                        selected = index // 3. 点击时切换状态
                        onChanged(selected)
                    }),
                content = { Text(label) },
                colors =
                    FilterChipDefaults.colors(
                        selectedContentColor = Color.White,
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        focusedSelectedContentColor = Color.White,
                        focusedSelectedContainerColor = MaterialTheme.colorScheme.secondary,
                    ),
            )
            Spacer(Modifier.width(1.dp))
        }
    }
}

/** 单行、可横向滚动的受控 chip 组：用于片库筛选条件。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvChipRow(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(items) { index, label ->
            FilterChip(
                selected = selectedIndex == index,
                onClick = { onSelect(index) },
                modifier = Modifier.tvTouchClick { onSelect(index) },
                content = { Text(label) },
                colors =
                    FilterChipDefaults.colors(
                        selectedContentColor = Color.White,
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        focusedSelectedContentColor = Color.White,
                        focusedSelectedContainerColor = MaterialTheme.colorScheme.secondary,
                    ),
            )
        }
    }
}

@Composable
fun StaticChip(
    text: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    rounded: Boolean = false,
    size: TextSize = TextSize.Medium,
) {
    Surface(
        modifier = modifier,
        shape =
            when (rounded) {
                true -> RoundedCornerShape(percent = 50)
                false -> RoundedCornerShape(4.dp)
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(imageVector = leadingIcon, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
            }
            LabelText(text, size = size)
        }
    }
}
