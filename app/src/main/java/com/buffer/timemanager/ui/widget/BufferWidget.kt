package com.buffer.timemanager.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.buffer.timemanager.MainActivity
import com.buffer.timemanager.R
import com.buffer.timemanager.appContainer
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.hhmm
import com.buffer.timemanager.domain.effectiveUrgency
import com.buffer.timemanager.ui.theme.urgencyColor
import kotlinx.coroutines.flow.first

/**
 * 小组件点击时带给 MainActivity 的 extra：要打开的那条精确日程 id。
 *
 * ★ 唯一真相来源：Widget 侧写 `ActionParameters.Key`，Activity 侧读 `getStringExtra`，
 * 两边都引用这个常量。任何一边硬编码出偏差，点击都会静默失效（不报错、没反应）。
 */
const val EXTRA_OPEN_EXACT_ID = "open_exact_id"

/** 键名与 [EXTRA_OPEN_EXACT_ID] 必须逐字一致。 */
private val OpenExactIdKey = ActionParameters.Key<String>(EXTRA_OPEN_EXACT_ID)

// Glance 不支持 RenderEffect：用半透明白 + 22dp 圆角，在壁纸上天然有一点「毛玻璃」的观感。
private val CardBackground = Color(0xF2FFFFFF)
private val PrimaryText = Color(0xFF1B1B1F)
private val SecondaryText = Color(0xFF1B1B1F).copy(alpha = 0.6f)
private val TertiaryText = Color(0xFF1B1B1F).copy(alpha = 0.45f)

/**
 * Buffer 桌面小组件：2x1 回答「接下来是哪件事」，4x2 / 4x3 再多给两条模糊事项。
 *
 * 整块卡片只读；点某一行把它送回 App 对应的弹窗，点空白只把 App 拉到前台。
 * 所有数据查询与点击 action 都包在 runCatching 里——小组件可以「没内容」，但绝不能在桌面崩。
 */
class BufferWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(150.dp, 60.dp),   // 2x1 窄
            DpSize(250.dp, 60.dp),   // 2x1 宽
            DpSize(250.dp, 110.dp),  // 4x2
            DpSize(250.dp, 170.dp),  // 4x3
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // 查询全部兜在 runCatching 里：DB 空、查询抛异常（锁库/升级中）→ 一律走空态。
        val snapshot = runCatching { loadSnapshot(context) }
            .getOrElse { WidgetSnapshot() }
        provideContent { WidgetBody(snapshot) }
    }

    private suspend fun loadSnapshot(context: Context): WidgetSnapshot {
        val container = context.appContainer
        val now = System.currentTimeMillis()
        val today = Clock.today()

        val exacts = runCatching {
            container.repository.exactsOn(today)
                .first()
                .filter { !it.done && it.endAt >= now }
                .sortedBy { it.startAt }
        }.getOrElse { emptyList() }

        val fuzzies = runCatching {
            container.repository.activeFuzzies.first()
                .filter { it.latestEpochDay >= today.toEpochDay() }
                .sortedByDescending { effectiveUrgency(it, today).progress }
        }.getOrElse { emptyList() }

        return WidgetSnapshot(
            exacts = exacts,
            fuzzies = fuzzies,
            failed = fuzzies.isEmpty() && exacts.isEmpty(),
        )
    }
}

/** 一帧渲染需要的全部数据。列表可空，任何一环缺失都能画出降级文案。 */
private data class WidgetSnapshot(
    val exacts: List<ExactEvent> = emptyList(),
    val fuzzies: List<FuzzyEvent> = emptyList(),
    val failed: Boolean = false,
) {
    val next: ExactEvent? get() = exacts.firstOrNull()
}

/** 点击 action 一律包一层：构造失败就退化成「不可点」，不能让桌面崩。 */
private fun openApp() = runCatching { actionStartActivity<MainActivity>() }.getOrNull()

private fun openExact(id: Long) = runCatching {
    actionStartActivity<MainActivity>(actionParametersOf(OpenExactIdKey to id.toString()))
}.getOrNull()

private fun textStyle(color: Color, size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    color = ColorProvider(color),
    fontSize = size.sp,
    fontWeight = weight,
)

@Composable
private fun WidgetBody(snapshot: WidgetSnapshot) {
    val size = LocalSize.current
    when {
        // 4x3
        size.height >= 150.dp -> TallBody(snapshot)
        // 4x2
        size.height >= 95.dp -> MediumBody(snapshot)
        // 2x1（150x60 / 250x60）
        else -> CompactBody(snapshot)
    }
}

/** 2x1：只回答「接下来是哪件事，还有多久」。 */
@Composable
private fun CompactBody(snapshot: WidgetSnapshot) {
    val event = snapshot.next
    val card = GlanceModifier
        .fillMaxSize()
        .padding(14.dp)
        .background(ColorProvider(CardBackground))
        .cornerRadius(22.dp)

    val modifier = card.then(
        if (event != null) {
            openExact(event.id)?.let { GlanceModifier.clickable(it) } ?: GlanceModifier
        } else {
            openApp()?.let { GlanceModifier.clickable(it) } ?: GlanceModifier
        },
    )

    if (event != null) {
        Row(modifier = modifier, verticalAlignment = Alignment.Vertical.CenterVertically) {
            Text(
                text = event.startAt.hhmm(),
                style = textStyle(PrimaryText, 20, FontWeight.Medium),
                maxLines = 1,
            )
            Spacer(GlanceModifier.width(10.dp))
            Column {
                Text(
                    text = event.title,
                    style = textStyle(PrimaryText, 14, FontWeight.Medium),
                    maxLines = 1,
                )
                countdownText(event, System.currentTimeMillis())?.let { line ->
                    Text(text = line, style = textStyle(SecondaryText, 12), maxLines = 1)
                }
            }
        }
    } else {
        EmptyState(modifier)
    }
}

/** 4x2：标题 + 最多两条精确日程 + 一条最紧迫的模糊事项。 */
@Composable
private fun MediumBody(snapshot: WidgetSnapshot) {
    Column(
        modifier = cardModifier(),
        verticalAlignment = Alignment.Vertical.Top,
    ) {
        HeaderRow(snapshot)
        Spacer(GlanceModifier.height(6.dp))
        snapshot.exacts.take(2).forEach { event ->
            ExactRow(event)
            Spacer(GlanceModifier.height(4.dp))
        }
        snapshot.fuzzies.firstOrNull()?.let { fuzzy ->
            FuzzyRow(fuzzy, compact = false)
        }
        if (snapshot.exacts.isEmpty() && snapshot.fuzzies.isEmpty()) {
            EmptyRows(compact = true)
        }
    }
}

/** 4x3：4x2 + 缓冲池 top3 + 底部「打开 Buffer」。 */
@Composable
private fun TallBody(snapshot: WidgetSnapshot) {
    Column(
        modifier = cardModifier(),
        verticalAlignment = Alignment.Vertical.Top,
    ) {
        HeaderRow(snapshot)
        Spacer(GlanceModifier.height(6.dp))
        snapshot.exacts.take(2).forEach { event ->
            ExactRow(event)
            Spacer(GlanceModifier.height(4.dp))
        }
        if (snapshot.fuzzies.isNotEmpty()) {
            Spacer(GlanceModifier.height(2.dp))
            snapshot.fuzzies.take(3).forEach { fuzzy ->
                FuzzyRow(fuzzy, compact = true)
                Spacer(GlanceModifier.height(2.dp))
            }
        }
        if (snapshot.exacts.isEmpty() && snapshot.fuzzies.isEmpty()) {
            EmptyRows(compact = false)
        }
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = "打开 Buffer",
            style = textStyle(TertiaryText, 11),
            maxLines = 1,
        )
    }
}

private fun cardModifier(): GlanceModifier = GlanceModifier
    .fillMaxSize()
    .padding(14.dp)
    .background(ColorProvider(CardBackground))
    .cornerRadius(22.dp)
    .then(openApp()?.let { GlanceModifier.clickable(it) } ?: GlanceModifier)

/** 标题行：「今天 · N 件」。没有精确日程时退成「今天」。 */
@Composable
private fun HeaderRow(snapshot: WidgetSnapshot) {
    val title = if (snapshot.exacts.isEmpty()) {
        "今天"
    } else {
        "今天 · ${snapshot.exacts.size} 件"
    }
    Text(text = title, style = textStyle(PrimaryText, 13, FontWeight.Medium), maxLines = 1)
}

/** 单条精确日程：时间 12sp + 标题 13sp（单行省略由 maxLines 截断）。 */
@Composable
private fun ExactRow(event: ExactEvent) {
    val modifier = GlanceModifier
        .fillMaxWidth()
        .then(openExact(event.id)?.let { GlanceModifier.clickable(it) } ?: GlanceModifier)
    Row(modifier = modifier, verticalAlignment = Alignment.Vertical.CenterVertically) {
        Text(text = event.startAt.hhmm(), style = textStyle(SecondaryText, 12, FontWeight.Medium), maxLines = 1)
        Spacer(GlanceModifier.width(8.dp))
        Text(text = event.title, style = textStyle(PrimaryText, 13), maxLines = 1)
    }
}

/**
 * 单条模糊事项：左侧竖条（宽卡）/ 圆点（高卡）用 urgencyColor(progress)，
 * 右侧剩余天数。点一行只打开 App（不走详情 id，避免和精确日程契约混淆）。
 */
@Composable
private fun FuzzyRow(fuzzy: FuzzyEvent, compact: Boolean) {
    val today = Clock.today()
    val urgency = effectiveUrgency(fuzzy, today)
    val days = (fuzzy.latestEpochDay - today.toEpochDay()).coerceAtLeast(0).toString()

    val modifier = GlanceModifier
        .fillMaxWidth()
        .then(openApp()?.let { GlanceModifier.clickable(it) } ?: GlanceModifier)

    Row(modifier = modifier, verticalAlignment = Alignment.Vertical.CenterVertically) {
        if (compact) {
            Box(
                GlanceModifier
                    .size(6.dp)
                    .background(ColorProvider(urgencyColor(urgency.progress)))
                    .cornerRadius(3.dp),
            ) {}
        } else {
            Box(
                GlanceModifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(ColorProvider(urgencyColor(urgency.progress)))
                    .cornerRadius(2.dp),
            ) {}
        }
        Spacer(GlanceModifier.width(8.dp))
        Text(text = fuzzy.title, style = textStyle(PrimaryText, 12), maxLines = 1)
        Spacer(GlanceModifier.width(6.dp))
        Text(text = "$days 天", style = textStyle(TertiaryText, 11), maxLines = 1)
    }
}

/** 空态：半透明大号加号 + 一行「记一件」，点击只把 App 拉到前台。 */
@Composable
private fun EmptyRows(compact: Boolean) {
    Column(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = if (compact) 6.dp else 12.dp),
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_plus),
            contentDescription = null,
            modifier = GlanceModifier.size(22.dp),
        )
        Spacer(GlanceModifier.height(6.dp))
        Text(text = "记一件", style = textStyle(SecondaryText, 11), maxLines = 1)
    }
}

/** 2x1 的空态：沿用「今天没有排期 + 一句降级文案」。 */
@Composable
private fun EmptyState(modifier: GlanceModifier) {
    val clickModifier = modifier.then(openApp()?.let { GlanceModifier.clickable(it) } ?: GlanceModifier)
    Column(
        modifier = clickModifier,
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Text(
            text = "今天没有排期",
            style = textStyle(PrimaryText, 14, FontWeight.Medium),
            maxLines = 1,
        )
        Text(text = "记一件，到点它会来找你", style = textStyle(SecondaryText, 12), maxLines = 1)
    }
}

/** 空态副文案：查不到数就只说「做完了」，别把「查不到」说成「有 0 件」。 */
private fun countdownText(event: ExactEvent, now: Long): String? = when {
    event.startAt > now -> {
        val minutes = (event.startAt - now + 59_999L) / 60_000L
        if (minutes >= 60) {
            val hours = minutes / 60
            val rest = minutes % 60
            "还有 $hours 小时 $rest 分"
        } else {
            "还有 $minutes 分钟"
        }
    }

    event.endAt >= now -> {
        val minutes = (event.endAt - now + 59_999L) / 60_000L
        "进行中，还剩 $minutes 分钟"
    }

    else -> null
}
