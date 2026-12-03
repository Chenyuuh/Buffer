package com.buffer.timemanager.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 今天用过的某个 App。 */
data class AppUsage(
    val packageName: String,
    val label: String,
    val minutes: Int,
    val icon: ImageBitmap?,
)

/** 今天的手机使用概况。没授权或没数据时就是 [Empty]。 */
data class DayUsage(
    val totalMinutes: Int = 0,
    val apps: List<AppUsage> = emptyList(),
    val screenOnCount: Int = 0,
    /** 今天真正用过的 App 数（每个至少 1 分钟），不只是列表里的前 8 个。 */
    val appCount: Int = 0,
    val longestSessionMinutes: Int = 0,
    val firstUseMinute: Int? = null,
    val lastUseMinute: Int? = null,
) {
    val isEmpty: Boolean get() = totalMinutes <= 0 && apps.isEmpty()

    companion object {
        val Empty = DayUsage()
    }
}

/**
 * 「使用情况访问」是一条特殊权限，没有运行时弹窗，只能把用户送去系统设置里勾选。
 * 授权之后 Android 才允许 queryEvents；否则一律返回空表。
 */
object UsageInsights {

    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ops.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            }
        }.getOrDefault(AppOpsManager.MODE_DEFAULT)
        if (mode == AppOpsManager.MODE_ALLOWED) return true

        // 有些 ROM 明明授权了，AppOps 却回 MODE_DEFAULT，只能真查一次来确认。
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return false
        val now = System.currentTimeMillis()
        return runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - DAY_MILLIS, now)
                .orEmpty()
                .any { it.totalTimeInForeground > 0L }
        }.getOrDefault(false)
    }

    fun openAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                data = Uri.parse("package:${context.packageName}")
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(intent) }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    /** 只统计今天 00:00 到现在的前台时长，不做跨天结算。 */
    /** 应用名称：给小票里的隐藏管理用，包名是最后兜底。 */
    fun labelOf(context: Context, packageName: String): String {
        val pm = context.packageManager
        return runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }

    @Suppress("DEPRECATION")
    suspend fun loadToday(context: Context, excluded: Set<String> = emptySet()): DayUsage = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val dayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext DayUsage.Empty
        val events = runCatching { usm.queryEvents(dayStart, now) }.getOrNull()
            ?: return@withContext DayUsage.Empty
        val pm = context.packageManager
        val homePackage = homePackage(pm)

        val totals = HashMap<String, Long>()
        var currentPackage: String? = null
        var currentStart = 0L
        var screenOn = 0
        var sessions = 0
        var longest = 0L
        var firstMinute: Int? = null
        var lastMinute = 0

        fun close(at: Long) {
            val pkg = currentPackage ?: return
            val span = (at - currentStart).coerceAtLeast(0L)
            totals[pkg] = (totals[pkg] ?: 0L) + span
            if (span > longest) longest = span
            currentPackage = null
        }

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val stamp = event.timeStamp
            when (event.eventType) {
                // MOVE_TO_FOREGROUND / BACKGROUND 已弃用，但相比 API 29 才有的
                // ACTIVITY_RESUMED 名字更能覆盖 minSdk 26，语义完全一样。
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    val pkg = event.packageName ?: continue
                    if (pkg == currentPackage) continue
                    close(stamp)
                    if (isNoise(pkg, homePackage, context.packageName)) continue
                    currentPackage = pkg
                    currentStart = stamp
                    sessions++
                    val minute = minuteOfDay(stamp, zone)
                    if (firstMinute == null) firstMinute = minute
                    lastMinute = minute
                }

                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    if (event.packageName == currentPackage) close(stamp)
                }

                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> close(stamp)

                UsageEvents.Event.SCREEN_INTERACTIVE -> screenOn++
            }
        }
        close(now)

        // 被用户藏起来的应用整段剔除：总量、应用数、排行一起减，避免明细和合计对不上
        val visible = totals.filterKeys { it !in excluded }
        val ranked = visible.entries
            .filter { it.value >= MIN_APP_MILLIS }
            .sortedByDescending { it.value }
            .take(MAX_APPS)
            .map { (pkg, millis) ->
                val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                val label = info?.let {
                    runCatching { pm.getApplicationLabel(it).toString() }.getOrDefault(pkg)
                } ?: pkg
                val icon = runCatching {
                    val drawable = if (info != null) {
                        pm.getApplicationIcon(info)
                    } else {
                        // 包可见性被系统收紧时 info 为 null，仍按包名再要一次图标
                        pm.getApplicationIcon(pkg)
                    }
                    drawable.toBitmap(ICON_PX, ICON_PX).asImageBitmap()
                }.getOrNull()
                AppUsage(
                    packageName = pkg,
                    label = label,
                    minutes = (millis / 60_000L).toInt(),
                    icon = icon,
                )
            }

        DayUsage(
            totalMinutes = (visible.values.sum() / 60_000L).toInt(),
            apps = ranked,
            screenOnCount = screenOn,
            appCount = visible.values.count { it >= MIN_APP_MILLIS },
            longestSessionMinutes = (longest / 60_000L).toInt(),
            firstUseMinute = firstMinute,
            lastUseMinute = if (sessions > 0) lastMinute else null,
        )
    }

    private fun homePackage(pm: PackageManager): String? = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }.getOrNull()

    private fun isNoise(pkg: String, homePackage: String?, selfPackage: String): Boolean = when {
        pkg == selfPackage -> true
        pkg == homePackage -> true
        pkg == "android" || pkg == "com.android.systemui" -> true
        pkg.startsWith("com.android.launcher") -> true
        pkg.startsWith("com.google.android.apps.nexuslauncher") -> true
        else -> false
    }

    private fun minuteOfDay(millis: Long, zone: ZoneId): Int {
        val time = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
        return time.hour * 60 + time.minute
    }

    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    private const val MIN_APP_MILLIS = 60_000L
    private const val MAX_APPS = 8
    private const val ICON_PX = 96
}
