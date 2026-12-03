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
 * 每 6 小时挑一件「最该动手」的模糊日程推一次。
 *
 * 三条克制：一次只推一件、同一档水位只推一次、CALM 阶段完全不打扰。
 */
class FuzzyCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        if (!container.settings.get().fuzzyNotifyEnabled) return Result.success()
        if (!Notifications.canNotify(applicationContext)) return Result.success()

        val today = Clock.today()
        val active: List<FuzzyEvent> = container.repository.activeFuzzies.first()

        val candidate = active
            .map { it to urgencyOf(it, today) }
            .filter { (event, urgency) ->
                when {
                    urgency.stage == UrgencyStage.NOT_STARTED -> false
                    urgency.stage == UrgencyStage.CALM -> false
                    // 同一档水位只提醒一次，除非窗口被推迟过（那会清空 stage）
                    event.notifiedStage == urgency.stage.name -> false
                    else -> true
                }
            }
            .maxByOrNull { it.second.progress }

        if (candidate != null) {
            val (event, urgency) = candidate
            Notifications.showFuzzy(applicationContext, event, urgency)
            container.repository.markFuzzyNotified(event.id, urgency.stage.name)
        }
        return Result.success()
    }

    companion object {
        const val NAME = "buffer-fuzzy-check"
    }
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
