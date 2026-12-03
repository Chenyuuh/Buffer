package com.buffer.timemanager.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.RepeatRule
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.durationText
import com.buffer.timemanager.domain.hhmm
import com.buffer.timemanager.domain.mdText

/**
 * 精确日程卡片。左侧色条 = 标签；完成态整体变淡 + 删除线。
 */
@Composable
fun ExactEventCard(
    event: ExactEvent,
    tag: Tag?,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
    onClick: () -> Unit,
    onComplete: () -> Unit
) {
    val accent = if (tag != null) Color(tag.color) else MaterialTheme.colorScheme.secondary
    val dim = event.done
    val haptics = LocalHapticFeedback.current

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier
            .fillMaxWidth()
            // 按压高光：和今日页的可点卡片同一套反馈
            .pressGlow(RoundedCornerShape(16.dp))
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(
                        if (dim) MaterialTheme.colorScheme.outlineVariant else accent
                    )
            )
            Column(Modifier.weight(1f).padding(horizontal = 11.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.width(46.dp)) {
                        Text(
                            text = event.startAt.hhmm(),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else accent
                        )
                        Text(
                            text = event.endAt.hhmm(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = event.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textDecoration = if (dim) TextDecoration.LineThrough else null,
                                color = if (dim) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (event.repeatRule != RepeatRule.NONE) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Repeat,
                                    contentDescription = RepeatRule.label(event.repeatRule),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        if (event.note.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = event.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showDate) {
                                Text(
                                    text = event.startAt.mdText(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TagChip(tag)
                            Text(
                                text = event.durationText(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(50))
                            .tapScale {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onComplete()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        // 完成勾：圆环扫 360°（140ms）→ PathMeasure 画勾（160ms），不再是瞬间切换
                        AnimatedCheckMark(
                            checked = dim,
                            tint = if (dim) {
                                accent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            },
                            dimension = 20.dp,
                            animateOnFirstAppear = true,
                        )
                    }
                }
            }
        }
    }
}
