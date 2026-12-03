package com.buffer.timemanager.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import com.buffer.timemanager.AppContainer
import com.buffer.timemanager.BuildConfig
import com.buffer.timemanager.data.AppSettings
import com.buffer.timemanager.data.ThemeMode
import com.buffer.timemanager.notify.Notifications
import com.buffer.timemanager.ui.components.ConfirmDialog
import com.buffer.timemanager.ui.components.GlassSwitch
import com.buffer.timemanager.ui.components.InsetDivider
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.captureTapAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import androidx.compose.runtime.SideEffect
import com.buffer.timemanager.io.CrashLog

/**
 * 设置页：外观、提醒、数据。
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
) {
    // 面包屑：崩溃在原生层/渲染线程时，也能知道最后停在哪一页
    val ctx = LocalContext.current
    SideEffect { CrashLog.breadcrumb(ctx, "compose=SettingsScreen") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = container.settings
    val repo = container.repository

    var message by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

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
        Spacer(Modifier.height(12.dp))
        Text(
            text = "设置",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "调成顺手的样子",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f),
        )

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
                subtitle = "影响统计里的周划分",
                checked = settings.weekStartMonday,
                onChange = { scope.launch { store.setWeekStartMonday(it) } },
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
                subtitle = "到点前按你设置的时间提醒，一次就够",
                checked = settings.remindersEnabled,
                onChange = { scope.launch { store.setRemindersEnabled(it) } },
            )
            InsetDivider()
            SettingSwitchRow(
                title = "缓冲节点提醒",
                subtitle = "窗口过半、快结束时各提醒一次，不催命",
                checked = settings.fuzzyNotifyEnabled,
                onChange = { scope.launch { store.setFuzzyNotifyEnabled(it) } },
            )
            InsetDivider()
            SettingSwitchRow(
                title = "每天 8:30 一句话摘要",
                subtitle = "今天有什么、缓冲池里哪件快到期，两行看完",
                checked = settings.dailyDigestEnabled,
                onChange = { scope.launch { store.setDailyDigestEnabled(it) } },
            )

            if (!Notifications.canNotify(context)) {
                InsetDivider()
                InsetRow(minHeight = 54.dp) {
                    Text(
                        text = "系统通知权限没开，上面这些开关不会生效。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            val intent = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            runCatching { context.startActivity(intent) }
                        },
                    ) {
                        Text(
                            text = "去开",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 数据 ----------------
        InsetGroup(
            modifier = Modifier.fillMaxWidth(),
            tintAlpha = 0.40f,
            title = "数据",
        ) {
            Text(
                text = "数据只存在这台手机上，没有账号、没有服务器。想搬走就导出成一份 JSON。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f),
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 12.dp),
            )
            SettingActionRow(
                icon = Icons.Rounded.FileDownload,
                tint = MaterialTheme.colorScheme.primary,
                title = "导出备份",
                subtitle = "生成 buffer-backup 格式的 JSON 文件",
                onClick = { exportLauncher.launch("buffer-${LocalDate.now()}.json") },
            )
            InsetDivider()
            SettingActionRow(
                icon = Icons.Rounded.FileUpload,
                tint = MaterialTheme.colorScheme.secondary,
                title = "从备份恢复",
                subtitle = "会用备份内容替换当前所有数据",
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                modifier = Modifier.captureTapAnchor(anchor),
            )
            InsetDivider()
            SettingActionRow(
                icon = Icons.Rounded.Settings,
                tint = MaterialTheme.colorScheme.error,
                title = "清空所有数据",
                subtitle = "日程、缓冲池、记录、待办全部删除，不可恢复",
                destructive = true,
                onClick = { confirmClear = true },
                modifier = Modifier.captureTapAnchor(anchor),
            )
        }

        Spacer(Modifier.height(96.dp))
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
}

/** 开关行：17sp Medium 标题 + 13sp 92% 副标题 + 自绘开关，整行可点。 */
@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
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
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f),
            )
        }
        Spacer(Modifier.width(12.dp))
        GlassSwitch(checked = checked, onCheckedChange = onChange)
    }
}

/** 动作行：34dp 图标底 + 17sp 标题 + 13sp 副标题 + 右箭头。 */
@Composable
private fun SettingActionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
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
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp),
        )
    }
}
