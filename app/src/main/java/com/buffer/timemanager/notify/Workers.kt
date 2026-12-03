package com.buffer.timemanager.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.buffer.timemanager.appContainer
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.UrgencyStage
import com.buffer.timemanager.domain.urgencyOf
import kotlinx.coroutines.flow.first

/**
 * 每小时扫一遍缓冲池，按四个节点各推一次（同一条事项、同一节点只推一次）。
 *
 * 四段：进入窗口（today == earliest）→ 过半（progress ≥ 0.60）→ 快到最后（≥ 0.85）
 * → 最后一天（today == latest 且过了 08:30）。
 * 去重靠既有的 `notifiedStage` 字段（值就是四个节点名），不新增数据库列。
 */
class FuzzyCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        // 关掉开关时既不推、也不写 notifiedStage：重新打开后还能补推未看过的节点
        if (!container.settings.get().fuzzyNotifyEnabled) return Result.success()
        if (!Notifications.canNotify(applicationContext)) return Result.success()

        val now = java.time.LocalDateTime.now(Clock.zone)
        val today = now.toLocalDate()
        val todayEpoch = today.toEpochDay()
        // 「最后一天」要求过了 08:30：太早推送没人看，压到早高峰之后
        val afterMorning = !now.toLocalTime().isBefore(java.time.LocalTime.of(8, 30))

        container.repository.activeFuzzies.first().forEach { event ->
            val urgency = urgencyOf(event, today)
            val stage = stageFor(event, urgency, todayEpoch, afterMorning) ?: return@forEach
            // 同一节点只推一次；窗口被拖动过会清空 stage，于是可以重新走一遍
            if (event.notifiedStage == stage.key) return@forEach

            val days = (event.latestEpochDay - todayEpoch).coerceAtLeast(0)
            val headline = when (stage) {
                FuzzyStage.WINDOW_OPEN -> "窗口开了：${event.title}"
                FuzzyStage.SOON -> "过半了：${event.title} · 还有 $days 天"
                FuzzyStage.URGENT -> "快到最后：${event.title} · 还有 $days 天"
                FuzzyStage.LAST_DAY -> "今天是最后一天：${event.title}"
            }
            Notifications.showFuzzy(
                context = applicationContext,
                event = event,
                urgency = urgency,
                headline = headline,
                fuzzyId = event.id,
                // 只有「最后一天」响铃，其余静默，避免一天多条声音
                ring = stage == FuzzyStage.LAST_DAY,
            )
            container.repository.markFuzzyNotified(event.id, stage.key)
        }
        return Result.success()
    }

    companion object {
        const val NAME = "buffer-fuzzy-check"
    }
}

/** 四个提醒节点。字符串直接写进 `notifiedStage`，改名等于让所有人重推一遍，别动。 */
enum class FuzzyStage(val key: String) {
    WINDOW_OPEN("WINDOW_OPEN"),
    SOON("SOON"),
    URGENT("URGENT"),
    LAST_DAY("LAST_DAY"),
}

/**
 * 今天该推哪一段（null = 今天不推）。
 *
 * 最后一天单独一档：没到 08:30 就整天不推，等过了早高峰再报「今天是最后一天」，
 * 免得同一天先来一条「快到最后」再来一条「最后一天」。
 */
private fun stageFor(
    event: FuzzyEvent,
    urgency: com.buffer.timemanager.domain.Urgency,
    todayEpoch: Long,
    afterMorning: Boolean,
): FuzzyStage? = when {
    // 已经过窗口的不再打扰：四段只覆盖「窗口内」
    todayEpoch > event.latestEpochDay -> null
    todayEpoch == event.latestEpochDay -> if (afterMorning) FuzzyStage.LAST_DAY else null
    urgency.progress >= 0.85f -> FuzzyStage.URGENT
    urgency.progress >= 0.60f -> FuzzyStage.SOON
    todayEpoch == event.earliestEpochDay -> FuzzyStage.WINDOW_OPEN
    else -> null
}

/**
 * 每天早上的「今天长这样」。
 */
class DailyDigestWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        if (!container.settings.get().dailyDigestEnabled) return Result.success()
        if (!Notifications.canNotify(applicationContext)) return Result.success()

        val today = Clock.today()
        val exacts = container.repository.exactsOn(today).first()
        val fuzzy = container.repository.activeFuzzies.first()
        val inWindow = fuzzy.map { it to urgencyOf(it, today) }
            .filter { (_, urgency) ->
                urgency.stage != UrgencyStage.NOT_STARTED
            }

        val lines = buildList {
            if (exacts.isEmpty() && inWindow.isEmpty()) {
                add("今天没有非做不可的事，空着也挺好。")
            }
            if (exacts.isNotEmpty()) {
                add("今天 ${exacts.size} 件日程")
                exacts.take(3).forEach { add("· ${it.startAt.hhmmShort()} ${it.title}") }
            }
            if (inWindow.isNotEmpty()) {
                add("${inWindow.size} 件模糊事项在窗口里")
                inWindow.sortedByDescending { it.second.progress }.take(2).forEach { (event, urgency) ->
                    add("· ${event.title}（${urgency.stage.hint}）")
                }
            }
        }

        Notifications.showDigest(applicationContext, "今天", lines.joinToString("\n"))
        return Result.success()
    }

    companion object {
        const val NAME = "buffer-daily-digest"
    }
}

private fun Long.hhmmShort(): String =
    java.time.LocalDateTime.ofInstant(
        java.time.Instant.ofEpochMilli(this),
        Clock.zone
    ).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
