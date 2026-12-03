package com.buffer.timemanager.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.theme.GlassBackdrop
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.Motion

/**
 * 功能手册：教程是「第一次怎么上手」，这里是「忘了某一项在哪」。
 *
 * 按功能分组，一条一句话，不讲原理只讲在哪儿、点了会怎样。
 * 从设置页和教程最后一页都能打开。
 */
@Composable
fun FeatureGuideOverlay(visible: Boolean, onDismiss: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.985f, animationSpec = Motion.Soft),
        exit = fadeOut(tween(150)),
        modifier = Modifier.fillMaxSize().zIndex(11f),
    ) {
        GlassBackdrop {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "功能手册",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "忘了哪一项在哪，就来这里翻",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ClosePill(onDismiss)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    sections.forEach { section ->
                        item(key = section.title) {
                            SectionTitle(section)
                        }
                        items(section.items, key = { section.title + it.name }) { entry ->
                            GuideRow(entry)
                        }
                        item { Spacer(Modifier.height(4.dp)) }
                    }
                    item { Spacer(Modifier.height(40.dp)) }
                }
            }
        }
    }
}

private data class GuideEntry(val name: String, val detail: String)

private data class GuideSection(
    val title: String,
    val icon: ImageVector,
    val items: List<GuideEntry>,
)

private val sections = listOf(
    GuideSection(
        title = "首页",
        icon = Icons.Rounded.CheckCircle,
        items = listOf(
            GuideEntry("收起 / 展开", "两个计数圆是收起态；点左上角的日期，展开成左右两栏。"),
            GuideEntry("新建", "右下角「+」：精确日程、缓冲事项都在这里。"),
            GuideEntry("长按日程", "长按精确日程，问一句之后直接开始一次专注。"),
            GuideEntry("随手记", "左下角输入框，写一句不用选时间；超过一条时点开是浮层。"),
        ),
    ),
    GuideSection(
        title = "精确日程",
        icon = Icons.Rounded.CalendarMonth,
        items = listOf(
            GuideEntry("时间与提醒", "新建时设开始、结束；到点提醒一次，可提前 5 / 15 分钟。"),
            GuideEntry("重复", "支持每天、工作日、每周；完成后自动生成下一次。"),
            GuideEntry("完成", "点开卡片按「标记完成」，通知栏里也能直接完成。"),
            GuideEntry("记录时间", "写进记录的时间是日程原本的时间，不是点完成的那一刻。"),
            GuideEntry("编辑 / 删除", "点卡片进编辑器；删除是单项操作，不影响已产生的记录。"),
        ),
    ),
    GuideSection(
        title = "缓冲池",
        icon = Icons.Rounded.WaterDrop,
        items = listOf(
            GuideEntry("窗口", "最早日 → 最晚日，窗口里哪天做都算数，没有逾期。"),
            GuideEntry("水位", "越接近最晚日水越高，卡片颜色跟着水位走；水位最低保留 8%。"),
            GuideEntry("拖动", "在卡片上上下拖动只改水位，不改天数；天数由三个日期决定。"),
            GuideEntry("手动进度", "编辑里可以给一个固定进度，切回自动就按日期算。"),
            GuideEntry("过期", "窗口过了只变灰、提示「该做了」，不标红、不指责。"),
        ),
    ),
    GuideSection(
        title = "记录",
        icon = Icons.Rounded.Insights,
        items = listOf(
            GuideEntry("自动记录", "完成日程或缓冲事项时写一条，分类跟着原事项。"),
            GuideEntry("补备注", "记录页点一条，或周历当天详情里点一条，都可以写一句备注。"),
            GuideEntry("改分类 / 时长", "点开记录直接改；改完还是同一条，不会多出一条。"),
            GuideEntry("整理记录", "设置 → 数据 → 整理记录：合并历史重复、补齐缺失分类。"),
            GuideEntry("筛选", "记录页顶部可筛：全部 / 精确 / 缓冲 / 记录。"),
        ),
    ),
    GuideSection(
        title = "专注",
        icon = Icons.Rounded.Timer,
        items = listOf(
            GuideEntry("开始", "底栏计时图标进入；或长按首页的精确日程直接绑定。"),
            GuideEntry("全屏层", "只留环形计时和这一轮要做的事，退出有中断记录。"),
            GuideEntry("时长", "设置 → 专注：专注、短休息、长休息、结束提示音。"),
            GuideEntry("结果", "结束写一条记录，分类继承所绑定的日程。"),
        ),
    ),
    GuideSection(
        title = "统计",
        icon = Icons.Rounded.Insights,
        items = listOf(
            GuideEntry("三种视图", "右上角胶囊循环切换：统计 / 生活小票 / 周历。"),
            GuideEntry("生活小票", "要授权「使用情况访问」；读不到数据时按提示去系统设置开。"),
            GuideEntry("隐藏应用", "点任意应用：只藏今天、永久不显示；永久隐藏可在「已隐藏」里恢复。"),
            GuideEntry("周历", "一屏铺满：左右箭头切周，点日期区间跳周，点日期数字看当天。"),
            GuideEntry("当天详情", "左边时间轴、右边事件列表；点事件写备注，备注显示在时间下方。"),
        ),
    ),
    GuideSection(
        title = "通知",
        icon = Icons.Rounded.Notifications,
        items = listOf(
            GuideEntry("精确提醒", "日程到点提醒；系统通知权限没开时，设置页会提示去开。"),
            GuideEntry("缓冲节点", "窗口过半、快到最晚日时提醒，不催命。"),
            GuideEntry("每日摘要", "每天 8:30 一句话：今天有几件精确、几件缓冲。"),
            GuideEntry("专注结束", "计时结束通知，点开回到专注页。"),
        ),
    ),
    GuideSection(
        title = "数据与更新",
        icon = Icons.Rounded.FileDownload,
        items = listOf(
            GuideEntry("导出备份", "生成 JSON，含标签、日程、缓冲、记录、随手记、专注。"),
            GuideEntry("从备份恢复", "覆盖式导入，保留原 id；schemaVersion 更高会整包拒收。"),
            GuideEntry("覆盖安装", "升级不清数据；备份文件自己保管，别只留在旧手机里。"),
            GuideEntry("检查更新", "设置 → 更新：有新版本会下载并拉起安装器。"),
            GuideEntry("清空数据", "设置 → 数据 → 清空所有数据，不可撤销，先导出备份。"),
        ),
    ),
    GuideSection(
        title = "帮助与关于",
        icon = Icons.Rounded.CheckCircle,
        items = listOf(
            GuideEntry("新手教程", "设置 → 帮助 → 再看一遍，就是刚才那九页。"),
            GuideEntry("隐私", "没有账号、没有服务器；使用情况只在本机读、只在本机显示。"),
            GuideEntry("开源许可", "PolyForm Noncommercial 1.0.0；第三方库许可见设置里的说明。"),
            GuideEntry("反馈", "设置 → 帮助 → 意见反馈，会打开 GitHub Issues。"),
        ),
    ),
)

@Composable
private fun SectionTitle(section: GuideSection) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(26.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                section.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(9.dp))
        Text(
            text = section.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun GuideRow(entry: GuideEntry) {
    Box {
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth().height(66.dp),
            shape = RoundedCornerShape(18.dp),
            tintAlpha = 0.16f,
            elevation = 6.dp,
        ) {}
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
        Text(
            text = entry.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = entry.detail,
            style = MaterialTheme.typography.bodySmall,
            lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ClosePill(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .tapScale(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Close,
            contentDescription = "关闭",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
    }
}
