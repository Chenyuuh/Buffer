package com.buffer.timemanager.ui.screens

import android.content.Intent
import android.content.Context
import android.net.Uri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.buffer.timemanager.ui.components.LiquidTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import com.buffer.timemanager.AppContainer
import com.buffer.timemanager.BuildConfig
import com.buffer.timemanager.data.AppSettings
import com.buffer.timemanager.data.BufferRepository
import com.buffer.timemanager.data.ThemeMode
import com.buffer.timemanager.ui.theme.uiStyleOf
import com.buffer.timemanager.ui.theme.UIStyle
import com.buffer.timemanager.notify.Notifications
import com.buffer.timemanager.ui.components.ConfirmDialog
import com.buffer.timemanager.ui.components.GlassSwitch
import com.buffer.timemanager.ui.components.InsetDivider
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.PageHeader
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.captureTapAnchor
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Shield
import com.buffer.timemanager.ui.update.UpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import androidx.compose.runtime.SideEffect
import com.buffer.timemanager.io.CrashLog

/**
 * 设置页：外观、专注、提醒、更新、数据、帮助。
 *
 * 第三轮改版的重点是「字要看得清」：
 * - 每组是一块 tintAlpha 0.40 的 InsetGroup（比列表页更实），组标题 15sp 半粗主色。
 * - 行标题 17sp Medium，副标题 13sp 但透明度提到 0.92 —— 灰字不再消失。
 * - 开关换成自绘 GlassSwitch（滑块有回弹），不再用 Material 的灰轨道。
 * - 危险操作走 ConfirmDialog：遮罩 0.45、正文 15sp、取消是纯文字按钮。
 */
@Composable
fun SettingsScreen(
    container: AppContainer,
    settings: AppSettings,
    anchor: TapAnchor? = null,
    onStartTour: () -> Unit,
    /** 点「检查更新」。状态由上层持有，设置页只负责显示。 */
    onCheckUpdate: () -> Unit = {},
    /**
     * 传 Flow 而不是当前值：下载进度每 1% 变一次，
     * 在行内单独收集就只重组这一行，不会把整页设置连同五个分组重算。
     */
    updateStateFlow: StateFlow<UpdateState> = MutableStateFlow(UpdateState.Idle),
) {
    // 面包屑：崩溃在原生层/渲染线程时，也能知道最后停在哪一页
    val ctx = LocalContext.current
    SideEffect { CrashLog.breadcrumb(ctx, "compose=SettingsScreen") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = container.settings
    val repo = container.repository

    var message by remember { mutableStateOf<String?>(null) }
    var pendingStyle by remember { mutableStateOf<UIStyle?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }
    var cleanupPlan by remember { mutableStateOf<BufferRepository.LogCleanupPlan?>(null) }

    // 系统通知权限的真实状态。只在进入页面时求值一次是不够的：用户从系统设置页
    // 返回时，SettingsScreen 一直挂在 Tab 里、没有重建，remember 会一直拿着旧值，
    // 横幅就会「明明开了却还挂着」。所以每次 ON_RESUME 重新求值一次。
    var notifyAllowed by remember { mutableStateOf(Notifications.canNotify(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifyAllowed = Notifications.canNotify(context)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            message = runCatching {
                val json = repo.exportJson(BuildConfig.APP_VERSION_NAME)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入文件")
                }
                "备份已导出。换个手机、重装、换代升级，都靠这份文件兜底。"
            }.getOrElse { "导出失败：${it.message}" }
            if (message?.startsWith("备份已导出") == true) store.markBackupDone()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            message = runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                } ?: error("读不到文件内容")
                val payload = repo.importJson(text).getOrThrow()
                "已恢复 ${payload.totalCount} 条数据，日程提醒重新排定。"
            }.getOrElse { "导入失败：${it.message}" }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        PageHeader(title = "设置", horizontalPadding = 0.dp)
        Spacer(Modifier.height(12.dp))

        message?.let { text ->
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = text,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // ---------------- 外观 ----------------
        InsetGroup(
            modifier = Modifier.fillMaxWidth(),
            // 0.40：比列表页更实，白底上 17sp 的字才立得住
            tintAlpha = 0.40f,
            title = "外观",
        ) {
            Row(
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillButton(
                    text = "跟随系统",
                    selected = settings.themeMode == ThemeMode.SYSTEM,
                    onClick = { scope.launch { store.setThemeMode(ThemeMode.SYSTEM) } },
                )
                PillButton(
                    text = "浅色",
                    selected = settings.themeMode == ThemeMode.LIGHT,
                    onClick = { scope.launch { store.setThemeMode(ThemeMode.LIGHT) } },
                )
                PillButton(
                    text = "深色",
                    selected = settings.themeMode == ThemeMode.DARK,
                    onClick = { scope.launch { store.setThemeMode(ThemeMode.DARK) } },
                )
            }
            InsetDivider()
            SettingSwitchRow(
                title = "周一作为一周开始",
                subtitle = null,
                checked = settings.weekStartMonday,
                onChange = { scope.launch { store.setWeekStartMonday(it) } },
            )
            InsetDivider()
            SettingSwitchRow(
                title = "首页默认展开",
                subtitle = "关掉时启动是收起态，点日期再展开",
                checked = settings.homeExpandedByDefault,
                onChange = { scope.launch { store.setHomeExpandedByDefault(it) } },
            )
            InsetDivider()
            Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 14.dp)) {
                Text(
                    text = "UI 风格",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "玻璃保留背景，底栏选中项在支持的设备上显示边缘折射",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UIStyle.entries.forEach { style ->
                        PillButton(
                            text = style.label,
                            selected = uiStyleOf(settings.uiStyle) == style,
                            onClick = {
                                scope.launch { store.setUIStyle(style.key) }
                                pendingStyle = style
                            },
                        )
                    }
                }
                if (uiStyleOf(settings.uiStyle) == UIStyle.LIQUID) {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "玻璃浓淡",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "越淡越能看清背景，越厚字越清楚",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "${(settings.glassOpacity * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val accent = MaterialTheme.colorScheme.primary
                    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                    @OptIn(ExperimentalMaterial3Api::class)
                    androidx.compose.material3.Slider(
                        value = settings.glassOpacity,
                        onValueChange = { v -> scope.launch { store.setGlassOpacity(v) } },
                        valueRange = 0.2f..1f,
                        modifier = Modifier.fillMaxWidth(),
                        thumb = { Box(Modifier.size(20.dp).background(accent, CircleShape)) },
                        track = { state ->
                            val fraction = ((state.value - 0.2f) / 0.8f).coerceIn(0f, 1f)
                            Box(Modifier.fillMaxWidth().height(4.dp).background(trackColor, CircleShape)) {
                                Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(accent, CircleShape))
                            }
                        },
                    )
                }

            }
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 专注 ----------------
        InsetGroup(
            modifier = Modifier.fillMaxWidth(),
            tintAlpha = 0.40f,
            title = "专注",
        ) {
            SettingSwitchRow(
                title = "结束提示音",
                subtitle = "计时结束时响一声",
                checked = settings.pomodoroSoundEnabled,
                onChange = { scope.launch { store.setPomodoroSoundEnabled(it) } },
            )
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 提醒 ----------------
        InsetGroup(
            modifier = Modifier.fillMaxWidth(),
            tintAlpha = 0.40f,
            title = "提醒",
        ) {
            SettingSwitchRow(
                title = "精确日程提醒",
                subtitle = null,
                checked = settings.remindersEnabled,
                onChange = { scope.launch { store.setRemindersEnabled(it) } },
            )
            InsetDivider()
            SettingSwitchRow(
                title = "缓冲节点提醒",
                subtitle = null,
                checked = settings.fuzzyNotifyEnabled,
                onChange = { scope.launch { store.setFuzzyNotifyEnabled(it) } },
            )
            InsetDivider()
            SettingSwitchRow(
                title = "每天 8:30 一句话摘要",
                subtitle = null,
                checked = settings.dailyDigestEnabled,
                onChange = { scope.launch { store.setDailyDigestEnabled(it) } },
            )

            if (!notifyAllowed) {
                InsetDivider()
                InsetRow(minHeight = 54.dp) {
                    Text(
                        text = "系统通知权限没开，上面这些开关不会生效。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    LiquidTextButton(
                        text = "去开",
                        onClick = { openAppNotificationSettings(context) },
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 更新 ----------------
        // 放在「数据」之前：关于版本的事和数据操作分开，不混进已有的备份/清空分组
        InsetGroup(
            modifier = Modifier.fillMaxWidth(),
            tintAlpha = 0.40f,
            title = "更新",
        ) {
            InsetRow(minHeight = 54.dp) {
                Text(
                    text = "当前版本",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${BuildConfig.APP_VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            InsetDivider()
            UpdateCheckRow(stateFlow = updateStateFlow, onCheckUpdate = onCheckUpdate)
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 帮助 ----------------
        InsetGroup(
            modifier = Modifier.fillMaxWidth(),
            tintAlpha = 0.40f,
            title = "帮助",
        ) {
            SettingActionRow(
                icon = Icons.Rounded.AutoAwesome,
                tint = MaterialTheme.colorScheme.primary,
                title = "使用引导",
                subtitle = "压暗屏幕，一步一步指出每个按钮在哪",
                onClick = onStartTour,
            )
            InsetDivider()
            SettingActionRow(
                icon = Icons.Rounded.Chat,
                tint = MaterialTheme.colorScheme.primary,
                title = "意见反馈",
                subtitle = "打开 GitHub Issues",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/Chenyuuh/Buffer/issues"),
                            ),
                        )
                    }
                },
            )
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 数据 ----------------
        InsetGroup(
            modifier = Modifier.fillMaxWidth(),
            tintAlpha = 0.40f,
            title = "数据",
        ) {
            SettingActionRow(
                icon = Icons.Rounded.FileDownload,
                tint = MaterialTheme.colorScheme.primary,
                title = "导出备份",
                subtitle = backupHint(settings.lastBackupAt),
                onClick = { exportLauncher.launch("buffer-${LocalDate.now()}.json") },
            )
            InsetDivider()
            SettingActionRow(
                icon = Icons.Rounded.FileUpload,
                tint = MaterialTheme.colorScheme.secondary,
                title = "从备份恢复",
                subtitle = null,
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                modifier = Modifier.captureTapAnchor(anchor),
            )
            InsetDivider()
            SettingActionRow(
                icon = Icons.Rounded.Refresh,
                tint = MaterialTheme.colorScheme.tertiary,
                title = "整理记录",
                subtitle = "合并重复、补齐分类",
                onClick = {
                    scope.launch {
                        val plan = withContext(Dispatchers.IO) { repo.logCleanupPlan() }
                        if (plan.isEmpty) {
                            message = "记录很干净，没有要整理的。"
                        } else {
                            cleanupPlan = plan
                        }
                    }
                },
                modifier = Modifier.captureTapAnchor(anchor),
            )
            InsetDivider()
            SettingActionRow(
                icon = Icons.Rounded.Settings,
                tint = MaterialTheme.colorScheme.error,
                title = "清空所有数据",
                subtitle = null,
                destructive = true,
                onClick = { confirmClear = true },
                modifier = Modifier.captureTapAnchor(anchor),
            )
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 关于 Buffer ----------------
        InsetGroup(
            modifier = Modifier.fillMaxWidth(),
            tintAlpha = 0.40f,
            title = "关于 Buffer",
        ) {
            AboutIntro()
            InsetDivider()
            SettingActionRow(
                icon = Icons.Rounded.Shield,
                tint = MaterialTheme.colorScheme.tertiary,
                title = "隐私说明",
                subtitle = "数据只在这台手机上",
                onClick = { showPrivacy = true },
            )
            InsetDivider()
            SettingActionRow(
                icon = Icons.Rounded.Code,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                title = "开源许可",
                subtitle = "PolyForm Noncommercial 1.0.0",
                onClick = { showLicense = true },
            )
        }

        Spacer(Modifier.height(96.dp))
    }

    cleanupPlan?.let { plan ->
        ConfirmDialog(
            title = "整理记录？",
            text = buildString {
                append("同一条日程下重复生成的记录会合并成一条：时间留最早的那次，")
                append("分类和时长留你最后改的那次；")
                append("关联日程已经有分类、记录自己还没分类的，按日程补回来。\n\n")
                append("这次找到：")
                if (plan.mergeRows > 0) append("可合并 ${plan.mergeRows} 条")
                if (plan.mergeRows > 0 && plan.fillCount > 0) append("，")
                if (plan.fillCount > 0) append("缺分类 ${plan.fillCount} 条")
                append("。\n只改活动记录，不动日程、缓冲池和待办。")
            },
            confirmLabel = "开始整理",
            onConfirm = {
                scope.launch {
                    withContext(Dispatchers.IO) { repo.applyLogCleanup(plan) }
                    message = "整理完成：合并 ${plan.mergeRows} 条，补分类 ${plan.fillCount} 条。"
                }
                cleanupPlan = null
            },
            onDismiss = { cleanupPlan = null },
        )
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "清空所有数据？",
            text = "这会删掉全部日程、缓冲池、活动记录和待办，且无法撤销。建议先导出一份备份。",
            confirmLabel = "确认清空",
            destructive = true,
            onConfirm = {
                scope.launch {
                    repo.clearAllData()
                    message = "数据已清空。"
                }
            },
            onDismiss = { confirmClear = false },
        )
    }

    if (showPrivacy) {
        ConfirmDialog(
            title = "隐私说明",
            text = "Buffer 没有账号、没有服务器，日程、记录、标签和备份都只存在这台手机的本地数据库里。\n\n"
                + "「生活小票」的手机使用情况由系统提供，只在你说「显示」的时候读一次，用完就丢，不上传、不写进备份。"
                + "被隐藏的应用只是不再显示在这张小票上，系统里的使用记录我们既读不到也删不掉。\n\n"
                + "导出的备份 JSON 由你自己保管，发给谁、放在哪儿都由你决定。",
            confirmLabel = "知道了",
            onConfirm = { showPrivacy = false },
            onDismiss = { showPrivacy = false },
        )
    }

    pendingStyle?.let { style ->
        ConfirmDialog(
            title = "切换到${style.label}",
            text = "外观要重启应用才会完全生效。当前页面会先关掉，重新打开后就是新风格；数据不受影响。",
            confirmLabel = "立即重启",
            onConfirm = {
                pendingStyle = null
                restartToApplyStyle(context)
            },
            onDismiss = { pendingStyle = null },
        )
    }

    if (showLicense) {
        ConfirmDialog(
            title = "开源许可",
            text = "Buffer 以 PolyForm Noncommercial License 1.0.0 发布：可以自己用、改、分享，不能商用。\n\n"
                + "用到的开源项目：Jetpack Compose、Room、Glance（Apache License 2.0），"
                + "Kotlin 与 kotlinx.coroutines（Apache License 2.0）。\n\n"
                + "玻璃折射的规范参考了 glisse（MIT License）。完整许可见仓库根目录的 LICENSE 与 NOTICE。",
            confirmLabel = "知道了",
            onConfirm = { showLicense = false },
            onDismiss = { showLicense = false },
        )
    }
}

/**
 * 「关于 Buffer」的正文：说清楚它是什么，不按版本罗列改了什么。
 */
@Composable
private fun AboutIntro() {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Buffer 是一个把时间分成两条轨道的工具。",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = cs.onSurface,
        )
        Text(
            text = "该准时的事放进精确日程，到点提醒一次；不必卡死时间的事放进缓冲池，" +
                "只给一个最早到最晚的窗口，哪天做都行。缓冲事项用一条水位表达紧迫度，" +
                "颜色随水位从薄荷走到珊瑚，不标红、不算逾期。",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant.copy(alpha = 0.78f),
        )
        Text(
            text = "做完的事记进活动记录，可以补一句备注；统计页把一周的记录画成时间轴，" +
                "也能看看今天手机用在了哪里。Deepen 里一半是番茄钟，一半是每天一点的习惯。" +
                "所有数据只留在这台手机上，导出一份 JSON 就能带走。",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant.copy(alpha = 0.78f),
        )
        Text(
            text = "当前版本 ${BuildConfig.APP_VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant.copy(alpha = 0.55f),
        )
    }
}

/** 「上次备份：3 天前」/「还没有备份过」。 */
private fun backupHint(lastBackupAt: Long): String {
    if (lastBackupAt <= 0L) return "还没有导出过备份"
    val days = ((System.currentTimeMillis() - lastBackupAt) / 86_400_000L).coerceAtLeast(0L)
    return when (days) {
        0L -> "上次备份：今天"
        1L -> "上次备份：昨天"
        else -> "上次备份：$days 天前"
    }
}

/** 开关行：17sp Medium 标题 + 自绘开关，整行可点。 */
@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    InsetRow(onClick = { onChange(!checked) }) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        GlassSwitch(checked = checked, onCheckedChange = onChange)
    }
}

/** 动作行：34dp 图标底 + 17sp 标题 + 右箭头；有 [trailingText] 时用状态文字换掉箭头。 */
@Composable
private fun SettingActionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    trailingText: String? = null,
) {
    InsetRow(modifier = modifier, onClick = onClick) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.End,
                // 版本号可能很长，先给标题让路，再截断
                modifier = Modifier.widthIn(max = 140.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun UpdateCheckRow(
    stateFlow: StateFlow<UpdateState>,
    onCheckUpdate: () -> Unit,
) {
    val state by stateFlow.collectAsStateWithLifecycle()
    SettingActionRow(
        icon = Icons.Rounded.Refresh,
        tint = MaterialTheme.colorScheme.primary,
        title = "检查更新",
        subtitle = null,
        onClick = onCheckUpdate,
        trailingText = updateStatusText(state),
    )
}

/**
 * 「检查更新」行右侧的状态文案。全部保持在一行内（bodySmall + 140dp），
 * 免得这个组的高度跟着更新状态忽高忽低。
 *
 * 失败必须分阶段说：以前不管卡在哪一步都写「下载失败，重试」，
 * 用户按下检查几毫秒就看见这句，根本分不清是没网、版本一样还是更新源挂了。
 */
private fun updateStatusText(state: UpdateState): String? = when (state) {
    UpdateState.Idle -> null
    UpdateState.Checking -> "检查中…"
    UpdateState.UpToDate -> "已是最新版本"
    is UpdateState.Available -> "可更新到 ${state.manifest.versionName}"
    is UpdateState.Downloading -> "下载中 ${state.percent}%"
    is UpdateState.Ready -> "点击安装"
    is UpdateState.Failed -> state.statusText
}

/**
 * 打开本 App 的系统通知设置页。
 *
 * 优先 ACTION_APP_NOTIFICATION_SETTINGS（Android 8+ 直达「通知」子页）；
 * 少数 ROM 没有这个 Activity，startActivity 会抛，退回应用详情页。
 * 从非 Activity 的 Context 启动时必须带 FLAG_ACTIVITY_NEW_TASK。
 */
private fun openAppNotificationSettings(context: Context) {
    val direct = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val fallback = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(direct) }
        .onFailure { runCatching { context.startActivity(fallback) } }
}

/** 换肤后重启：清掉返回栈再拉起自己，数据都在 DataStore / Room 里，不会丢。 */
private fun restartToApplyStyle(context: android.content.Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    context.startActivity(intent)
    (context as? android.app.Activity)?.finish()
}
