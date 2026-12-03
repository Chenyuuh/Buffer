package com.buffer.timemanager.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.buffer.timemanager.domain.durationTextOf
import com.buffer.timemanager.ui.components.BufferCard
import com.buffer.timemanager.ui.components.EmptyMark
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.sheets.BufferDialog
import com.buffer.timemanager.ui.sheets.DialogPrimaryButton
import com.buffer.timemanager.ui.sheets.DialogSecondaryButton
import com.buffer.timemanager.ui.sheets.DialogTextButton
import com.buffer.timemanager.usage.AppUsage
import com.buffer.timemanager.usage.DayUsage
import com.buffer.timemanager.usage.UsageInsights
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * 生活小票：把今天手机上前台跑了多久、跑在哪些 App 上，打在一张收据上。
 *
 * 数据来自 UsageStatsManager，需要用户手动打开「使用情况访问」。
 * 读不到就老实说读不到，不猜。
 */
@Composable
fun LifeReceiptPage(
    today: LocalDate,
    hiddenUsageApps: List<String> = emptyList(),
    todayHiddenUsageApps: List<String> = emptyList(),
    todayHiddenUsageDay: Long = 0L,
    onHideUsageApp: (String, Boolean) -> Unit = { _, _ -> },
    onUnhideUsageApp: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(UsageInsights.hasAccess(context)) }
    var usage by remember { mutableStateOf<DayUsage?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var hiding by remember { mutableStateOf<AppUsage?>(null) }
    var managing by remember { mutableStateOf(false) }

    // 只对今天生效的那份隐藏列表，日期对不上就当空——过一晚自动复原
    val hiddenToday = remember(todayHiddenUsageDay, todayHiddenUsageApps, today) {
        if (todayHiddenUsageDay == today.toEpochDay()) todayHiddenUsageApps else emptyList()
    }
    val excluded = remember(hiddenUsageApps, hiddenToday) {
        (hiddenUsageApps + hiddenToday).toSet()
    }

    // 从系统设置授权回来时，这一页很可能没被重建，靠 ON_RESUME 重新对一次权限。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val access = UsageInsights.hasAccess(context)
        granted = access
        if (access) reload++
    }

    LaunchedEffect(granted, reload, excluded) {
        if (!granted) {
            usage = null
            return@LaunchedEffect
        }
        usage = UsageInsights.loadToday(context, excluded)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        Spacer(Modifier.height(2.dp))
        if (!granted) {
            PermissionCard(onOpen = { UsageInsights.openAccessSettings(context) })
        } else {
            val data = usage
            when {
                data == null -> LoadingCard()
                data.isEmpty -> EmptyReceiptCard(today, hiddenCount = excluded.size)
                else -> ReceiptCard(
                    today = today,
                    usage = data,
                    onRefresh = { reload++ },
                    onPickApp = { hiding = it },
                )
            }
            if (excluded.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                HiddenAppsHint(count = excluded.size, onManage = { managing = true })
            }
        }
        Spacer(Modifier.height(96.dp))
    }

    hiding?.let { app ->
        AppHideDialog(
            app = app,
            onHideToday = {
                onHideUsageApp(app.packageName, false)
                hiding = null
            },
            onHideForever = {
                onHideUsageApp(app.packageName, true)
                hiding = null
            },
            onDismiss = { hiding = null },
        )
    }

    if (managing) {
        HiddenAppsDialog(
            forever = hiddenUsageApps,
            todayOnly = hiddenToday,
            onRestore = onUnhideUsageApp,
            onDismiss = { managing = false },
        )
    }
}

@Composable
private fun PermissionCard(onOpen: () -> Unit) {
    BufferCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.tertiary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "生活小票需要读取使用情况",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "用来统计今天用了哪些 App、各自多久。数据只留在这台手机里，不联网、不上传。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        PillButton(
            text = "去开启使用情况访问",
            onClick = onOpen,
            accent = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "系统设置 → 特殊应用权限 → 使用情况访问 → 打开「Buffer（缓冲）」。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
        )
    }
}

@Composable
private fun LoadingCard() {
    BufferCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "正在读今天的使用记录…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyReceiptCard(today: LocalDate, hiddenCount: Int = 0) {
    BufferCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18) {
        ReceiptHead(today, onRefresh = null)
        Spacer(Modifier.height(12.dp))
        DashedDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
        EmptyMark(Icons.AutoMirrored.Rounded.ReceiptLong, widthFraction = 0.5f)
        Text(
            text = if (hiddenCount > 0) "今天的使用记录都被你藏起来了" else "今天还没读到手机使用记录",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "授权后如果这里还是空的，多半是系统把记录清掉了。",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ReceiptCard(
    today: LocalDate,
    usage: DayUsage,
    onRefresh: () -> Unit,
    onPickApp: (AppUsage) -> Unit,
) {
    val total = usage.totalMinutes.coerceAtLeast(1)
    BufferCard(modifier = Modifier.fillMaxWidth(), contentPadding = 20) {
        ReceiptHead(today, onRefresh = onRefresh)
        Spacer(Modifier.height(12.dp))
        DashedDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        Spacer(Modifier.height(14.dp))

        Text(
            text = "今天的屏幕时间",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            val hours = usage.totalMinutes / 60
            val minutes = usage.totalMinutes % 60
            if (hours > 0) {
                ReceiptNumber(hours.toString())
                Text(
                    text = " 小时 ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 7.dp),
                )
            }
            if (minutes > 0 || hours == 0) {
                ReceiptNumber(minutes.toString())
                Text(
                    text = " 分",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 7.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        // 「最前面的图」：一条按占用比例拼接的色带，比任何饼图都更快看懂
        UsageStrip(usage)
        Spacer(Modifier.height(12.dp))
        ReceiptRow("亮屏", "${usage.screenOnCount} 次")
        ReceiptRow("用过", "${usage.appCount} 个应用")
        ReceiptRow("最长一段", "${usage.longestSessionMinutes} 分钟")
        val span = usage.firstUseMinute?.let { first ->
            usage.lastUseMinute?.let { last -> "${clockText(first)} – ${clockText(last)}" }
        }
        if (span != null) ReceiptRow("使用时段", span)

        Spacer(Modifier.height(6.dp))
        DashedDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
        Spacer(Modifier.height(10.dp))

        Text(
            text = "使用最多",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        usage.apps.forEach { app ->
            AppRow(app = app, totalMinutes = total, onClick = { onPickApp(app) })
        }

        Spacer(Modifier.height(10.dp))
        DashedDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "合计",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = durationTextOf(usage.totalMinutes.toLong()),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "统计范围：今天 00:00 到现在，只算手机前台时间。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
    }
}

@Composable
private fun ReceiptHead(today: LocalDate, onRefresh: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "生活小票",
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 3.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${today.monthValue}月${today.dayOfMonth}日 ${weekdayName(today)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
        }
        if (onRefresh != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onRefresh)
                    .padding(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "重新读取",
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
        }
    }
}

/**
 * 使用占比条：前几个应用按分钟数拼成一条，颜色只用主题里的三档，不抢 App 图标。
 */
@Composable
private fun UsageStrip(usage: DayUsage) {
    val total = usage.totalMinutes.coerceAtLeast(1)
    val colors = listOf(
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.62f),
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp)),
    ) {
        usage.apps.take(5).forEachIndexed { index, app ->
            val share = app.minutes.toFloat() / total.toFloat()
            Box(
                modifier = Modifier
                    .weight(share.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .background(colors[index % colors.size]),
            )
        }
    }
}

@Composable
private fun ReceiptNumber(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun AppRow(app: AppUsage, totalMinutes: Int, onClick: () -> Unit) {
    val fraction = (app.minutes.toFloat() / totalMinutes.toFloat()).coerceIn(0f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = compactDuration(app.minutes),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun AppIcon(app: AppUsage) {
    val icon: ImageBitmap? = app.icon
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
        } else {
            Text(
                text = app.label.take(1),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DashedDivider(color: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {
        val dash = 5.dp.toPx()
        val gap = 4.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(
                color = color,
                start = Offset(x, size.height / 2f),
                end = Offset((x + dash).coerceAtMost(size.width), size.height / 2f),
                strokeWidth = 1.dp.toPx(),
            )
            x += dash + gap
        }
    }
}

private fun compactDuration(minutes: Int): String = when {
    minutes <= 0 -> "—"
    minutes < 60 -> "${minutes} 分"
    else -> {
        val h = minutes / 60
        val m = minutes % 60
        if (m == 0) "${h} 小时" else "${h} 小时 ${m} 分"
    }
}

private fun clockText(minuteOfDay: Int): String =
    "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)

private fun weekdayName(date: LocalDate): String = when (date.dayOfWeek.value) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    else -> "周日"
}

/**
 * 点了某个应用之后弹出的选择：今天藏、永久藏，还是算了。
 * 系统里的使用记录删不掉，这里只是不再把它写进小票——文案里要把这点说清楚。
 */
@Composable
private fun AppHideDialog(
    app: AppUsage,
    onHideToday: () -> Unit,
    onHideForever: () -> Unit,
    onDismiss: () -> Unit,
) {
    BufferDialog(
        onDismiss = onDismiss,
        title = app.label,
        subtitle = "这条使用记录要怎么处理？",
        actions = {
            LiquidActionButton(
                text = "永久不显示",
                filled = true,
                onClick = onHideForever,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            LiquidActionRow {
                LiquidActionButton(
                    text = "只藏今天",
                    onClick = onHideToday,
                    modifier = Modifier.weight(1f),
                )
                LiquidActionButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        Text(
            text = "系统里的使用数据删不掉，Buffer 只是不再把它算进这张小票：总时长、应用数和排行都会一起减掉。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "永久不显示的可以在小票下方的「已隐藏」里恢复。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
        )
    }
}

@Composable
private fun HiddenAppsHint(count: Int, onManage: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "已隐藏 $count 个应用",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        com.buffer.timemanager.ui.components.LiquidTextButton(
            text = "管理",
            onClick = onManage,
            accent = MaterialTheme.colorScheme.primary,
            height = 28.dp,
            fontSize = 11.5.sp,
            horizontalPadding = 10.dp,
        )
    }
}

@Composable
private fun HiddenAppsDialog(
    forever: List<String>,
    todayOnly: List<String>,
    onRestore: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    BufferDialog(
        onDismiss = onDismiss,
        title = "已隐藏的应用",
        subtitle = "恢复之后下一次刷新就会重新出现",
        actions = {
            LiquidActionButton(
                text = "关闭",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        if (forever.isEmpty() && todayOnly.isEmpty()) {
            Text(
                text = "还没有隐藏任何应用。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (todayOnly.isNotEmpty()) {
            HiddenSectionTitle("只藏了今天")
            todayOnly.forEach { pkg ->
                HiddenAppRow(
                    label = remember(pkg) { UsageInsights.labelOf(context, pkg) },
                    scope = "明天自动恢复",
                    onRestore = { onRestore(pkg) },
                )
            }
        }
        if (forever.isNotEmpty()) {
            HiddenSectionTitle("永久不显示")
            forever.forEach { pkg ->
                HiddenAppRow(
                    label = remember(pkg) { UsageInsights.labelOf(context, pkg) },
                    scope = "不会自动恢复",
                    onRestore = { onRestore(pkg) },
                )
            }
        }
    }
}

@Composable
private fun HiddenSectionTitle(text: String) {
    Spacer(Modifier.height(8.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
    )
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun HiddenAppRow(label: String, scope: String, onRestore: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = scope,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
        }
        DialogTextButton(
            text = "恢复",
            color = MaterialTheme.colorScheme.primary,
            onClick = onRestore,
        )
    }
}
