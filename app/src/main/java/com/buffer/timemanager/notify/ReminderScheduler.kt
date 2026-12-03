package com.buffer.timemanager.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Constraints
import com.buffer.timemanager.data.BufferDatabase
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.domain.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * 提醒调度。UI 只看这个接口，换实现（比如以后上 WorkManager 精确闹钟或系统日历）
 * 不需要动业务代码。
 */
interface ReminderScheduler {
    fun schedule(event: ExactEvent)
    fun cancel(eventId: Long)
    fun cancelAll()
    fun rescheduleAll()
    fun ensurePeriodicWork()
}

class AndroidReminderScheduler(
    context: Context,
    private val db: BufferDatabase
) : ReminderScheduler {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun schedule(event: ExactEvent) {
        if (event.done || event.reminderOffsetMinutes < 0) {
            cancel(event.id)
            return
        }
        val triggerAt = event.startAt - event.reminderOffsetMinutes * 60_000L
        if (triggerAt <= System.currentTimeMillis()) {
            // 已经过点了就别补一条“迟到的提醒”，那只会让人焦虑。
            cancel(event.id)
            return
        }
        val pi = pendingIntent(event, PendingIntent.FLAG_UPDATE_CURRENT)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        runCatching {
            when {
                canExact -> alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAt, pi
                )
                else -> alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAt, pi
                )
            }
        }
    }

    override fun cancel(eventId: Long) {
        val intent = Intent(appContext, ReminderReceiver::class.java)
            .setAction(ACTION_REMIND)
        val pi = PendingIntent.getBroadcast(
            appContext,
            eventId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pi)
        pi.cancel()
    }

    override fun cancelAll() {
        scope.launch {
            db.exactEventDao().listAll().forEach { cancel(it.id) }
        }
    }

    override fun rescheduleAll() {
        scope.launch {
            val now = System.currentTimeMillis()
            db.exactEventDao()
                .upcoming(now - 24 * 60 * 60 * 1000L)
                .forEach { schedule(it) }
        }
    }

    override fun ensurePeriodicWork() {
        val wm = WorkManager.getInstance(appContext)

        // 1 小时扫一次：四段提醒（窗口开 / 过半 / 快到最后 / 最后一天）都靠它。
        // KEEP 不会更新已排的旧周期，所以必须用 UPDATE 才能把老用户的 6h 换成 1h。
        val fuzzy = PeriodicWorkRequestBuilder<FuzzyCheckWorker>(1, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    // 低电量时不扫：这类提醒不值得在电量告急时抢一次唤醒
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .build()
        wm.enqueueUniquePeriodicWork(
            FuzzyCheckWorker.NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            fuzzy
        )

        // 每天早上 8:30 左右的一次“今天长这样”。WorkManager 不承诺秒级准时，
        // 这个提醒本来也不需要——它不是闹钟。
        val now = java.time.LocalDateTime.now(Clock.zone)
        val next = now.toLocalDate().atTime(8, 30).let {
            if (it.isBefore(now)) it.plusDays(1) else it
        }
        val delay = java.time.Duration.between(now, next).toMillis().coerceAtLeast(0L)
        val digest = PeriodicWorkRequestBuilder<DailyDigestWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniquePeriodicWork(
            DailyDigestWorker.NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            digest
        )
    }

    private fun pendingIntent(event: ExactEvent, flags: Int): PendingIntent {
        val intent = Intent(appContext, ReminderReceiver::class.java)
            .setAction(ACTION_REMIND)
            .putExtra(EXTRA_EVENT_ID, event.id)
            .putExtra(EXTRA_TITLE, event.title)
            .putExtra(EXTRA_NOTE, event.note)
            .putExtra(EXTRA_START, event.startAt)
            .putExtra(EXTRA_END, event.endAt)
        return PendingIntent.getBroadcast(
            appContext,
            event.id.toInt(),
            intent,
            flags or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_REMIND = "com.buffer.timemanager.action.REMIND"
        const val ACTION_COMPLETE = "com.buffer.timemanager.action.COMPLETE"
        const val EXTRA_EVENT_ID = "extra_event_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_NOTE = "extra_note"
        const val EXTRA_START = "extra_start"
        const val EXTRA_END = "extra_end"
    }
}
