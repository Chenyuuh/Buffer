package com.buffer.timemanager.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.Tag

/** 标签颜色从 Long 转 Color，统一加一层兜底。 */
@Composable
fun tagColorOf(tag: Tag?): Color =
    if (tag == null) MaterialTheme.colorScheme.outline else Color(tag.color)

@Composable
fun TagDot(tag: Tag?, size: Dp = 8.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(tagColorOf(tag))
    )
}

@Composable
fun TagChip(tag: Tag?, modifier: Modifier = Modifier) {
    if (tag == null) return
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(tagColorOf(tag).copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TagDot(tag, 6.dp)
        Spacer(Modifier.width(5.dp))
        Text(
            text = tag.name,
            style = MaterialTheme.typography.labelSmall,
            color = tagColorOf(tag)
        )
    }
}
