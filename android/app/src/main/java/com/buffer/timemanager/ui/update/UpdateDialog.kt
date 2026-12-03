package com.buffer.timemanager.ui.update

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.BuildConfig
import com.buffer.timemanager.net.ApkInstaller
import com.buffer.timemanager.net.UpdateFailure
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.sheets.BufferDialog
import com.buffer.timemanager.ui.sheets.DialogPrimaryButton
import com.buffer.timemanager.ui.sheets.DialogSecondaryButton
import com.buffer.timemanager.ui.sheets.DialogTextButton
import com.buffer.timemanager.ui.theme.PillShape
import java.util.Locale

/**
 * 升级弹窗：唯一一个可以把整页「堵住」的浮层。
 *
 * 强制更新（本机 versionCode 低于清单的 minSupportedCode）时不提供关闭入口，
 * 但失败态例外 —— 让用户卡在一个只能一直重试的窗口里，比不弹窗还糟。
 */
@Composable
fun UpdateDialog(
    state: UpdateState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onRetry: () -> Unit,
    anchor: TapAnchor? = null,
) {
    val context = LocalContext.current

    // 进入下载/安装阶段后状态里不再带清单，弹窗自己记住最后一次看到的版本，
    // 否则进度条一出现，版本号就跟着消失了
    val available = state as? UpdateState.Available
    var remembered by remember { mutableStateOf(available?.manifest) }
    LaunchedEffect(available) {
        if (available != null) remembered = available.manifest
    }
    val manifest = available?.manifest ?: remembered

    // forced 由清单与本机版本推出来，不依赖当前是哪个状态 —— 下载中也要保持「不可关」
    val forced = manifest != null && BuildConfig.VERSION_CODE < manifest.minSupportedCode

    var needPermission by remember { mutableStateOf(false) }
    LaunchedEffect(state is UpdateState.Ready) {
        if (state !is UpdateState.Ready) needPermission = false
    }

    val title = when {
        state is UpdateState.Checking -> "检查更新"
        state is UpdateState.UpToDate -> "已是最新"
        // 失败标题按阶段分：检查阶段就失败还说「更新未完成」，听起来像已经下了一半
        state is UpdateState.Failed -> state.stage.failPrefix
        forced -> "必须更新"
        else -> "发现新版本"
    }
    val subtitle = manifest?.let { "${it.versionName} · ${sizeText(it.sizeBytes)}" }

    val dismissable = when {
        state is UpdateState.Downloading -> false
        forced && state !is UpdateState.Failed -> false
        else -> true
    }

    BufferDialog(
        // 关窗统一走 ViewModel：它要在关掉时顺手清掉一次性的失败/检查中状态
        onDismiss = { onDismiss() },
        anchor = anchor,
        dismissable = dismissable,
        title = title,
        subtitle = subtitle,
        actions = {
            when {
                needPermission -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.weight(1f)) {
                        DialogSecondaryButton(text = "取消") { needPermission = false }
                    }
                    Box(Modifier.weight(1f)) {
                        DialogPrimaryButton(text = "去设置") {
                            // 跳不过去就什么也不做：说明文字已经告诉用户入口在哪
                            ApkInstaller.openUnknownSourcesSettings(context)
                        }
                    }
                }

                state is UpdateState.Ready -> UpdateActions(
                    forced = forced,
                    primaryText = "立即安装",
                    onSecondary = onDismiss,
                    onPrimary = {
                        // 用户可能刚从设置页回来，这里必须重新判断一次权限，不能信旧值
                        if (ApkInstaller.canInstall(context)) {
                            onInstall()
                        } else {
                            needPermission = true
                        }
                    },
                )

                state is UpdateState.Available -> UpdateActions(
                    forced = forced,
                    primaryText = "下载更新",
                    onSecondary = onDismiss,
                    onPrimary = onDownload,
                )

                // 缺安装授权：直接给「去设置」，回来时状态已经回到「待安装」，
                // 不用为同一个包再下一次
                state is UpdateState.Failed && state.reason == UpdateFailure.INSTALL_BLOCKED ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.weight(1f)) {
                            DialogSecondaryButton(text = "关闭", onClick = onDismiss)
                        }
                        Box(Modifier.weight(1f)) {
                            DialogPrimaryButton(text = "去设置") {
                                ApkInstaller.openUnknownSourcesSettings(context)
                                onRetry()
                            }
                        }
                    }

                // 网络/空间这类「等会儿就好」的失败才给重试；
                // 404、校验不过、缺权限再点一次结果不会变，只留关闭
                state is UpdateState.Failed && state.reason.retryable -> Column(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.weight(1f)) {
                            DialogSecondaryButton(text = "关闭", onClick = onDismiss)
                        }
                        Box(Modifier.weight(1f)) {
                            DialogPrimaryButton(text = "重试", onClick = onRetry)
                        }
                    }
                    val url = manifest?.apkUrl
                    if (url != null) {
                        Spacer(Modifier.height(6.dp))
                        DialogTextButton(
                            text = "用浏览器下载",
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            openInBrowser(context, url)
                        }
                    }
                }

                state is UpdateState.Failed -> Box(Modifier.fillMaxWidth()) {
                    DialogPrimaryButton(text = "关闭", onClick = onDismiss)
                }

                state is UpdateState.UpToDate -> Box(Modifier.fillMaxWidth()) {
                    DialogPrimaryButton(text = "好", onClick = onDismiss)
                }

                // 检查中 / 下载中都没有按钮：状态本身就说明还得等
                else -> Unit
            }
        },
    ) {
        if (manifest != null) {
            NotesBlock(notes = manifest.notes)
        }

        when (state) {
            is UpdateState.Checking -> {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "正在同时连接几条更新线路，通常一两秒就有结果。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is UpdateState.UpToDate -> {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "当前版本 ${BuildConfig.APP_VERSION_NAME} 已是最新，不用更新。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is UpdateState.Downloading -> {
                Spacer(Modifier.height(14.dp))
                DownloadProgress(percent = state.percent, note = state.note)
                val url = remembered?.apkUrl
                if (url != null) {
                    Spacer(Modifier.height(2.dp))
                    DialogTextButton(text = "太慢？用浏览器下载") {
                        openInBrowser(context, url)
                    }
                }
            }

            is UpdateState.Failed -> {
                Spacer(Modifier.height(12.dp))
                // 只显示翻译过的人话；原始异常与 HTTP code 在 BufferUpdate 日志里
                Text(
                    text = state.reason.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                if (state.reason == UpdateFailure.INSTALL_BLOCKED) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "在系统设置里打开「允许来自此来源的应用」后重试即可，" +
                            "安装包已经下好了，不用重新下载。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> Unit
        }

        if (needPermission) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "系统还不允许 Buffer 安装应用。去设置里打开「允许来自此来源的应用」，" +
                    "回来后再点一次「立即安装」即可。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 可选更新给「稍后」，强制更新只留主按钮。 */
@Composable
private fun UpdateActions(
    forced: Boolean,
    primaryText: String,
    onSecondary: () -> Unit,
    onPrimary: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!forced) {
            Box(Modifier.weight(1f)) {
                DialogSecondaryButton(text = "稍后", onClick = onSecondary)
            }
        }
        Box(Modifier.weight(1f)) {
            DialogPrimaryButton(text = primaryText, onClick = onPrimary)
        }
    }
}

/** 更新日志最多列 5 条；再多用户也不会读，折成一句计数。 */
@Composable
private fun NotesBlock(notes: List<String>) {
    if (notes.isEmpty()) return
    val shown = notes.take(5)
    shown.forEach { note ->
        Row(
            modifier = Modifier.padding(bottom = 6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 7.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    val rest = notes.size - shown.size
    if (rest > 0) {
        Text(
            text = "等 $rest 项",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 自己画进度条而不是用 LinearProgressIndicator：项目里的控件都是玻璃胶囊，
 * 系统的细线进度条在这里显得突兀，也省得跟着 material3 版本改 API。
 */
@Composable
private fun DownloadProgress(percent: Int, note: String = "") {
    val fraction by animateFloatAsState(
        targetValue = percent.coerceIn(0, 100) / 100f,
        label = "updateProgress",
    )
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(PillShape)
            .background(track),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .clip(PillShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
    Spacer(Modifier.height(8.dp))
    Text(
        text = if (note.isBlank()) "正在下载 $percent%" else "正在下载 $percent% · $note",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * 浏览器兜底：应用内下载被网络卡住时，浏览器可能走了系统代理或已经登录的加速，
 * 让它去打开同一个直链，至少用户还有第二条路。
 */
private fun openInBrowser(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** 安装包大小。小数用 Locale.US：中文环境里 "19,3 MB" 看着像列表分隔符。 */
private fun sizeText(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        "${bytes / 1024} KB"
    }
}
