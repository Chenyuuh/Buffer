package com.buffer.timemanager.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.buffer.timemanager.appContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 闹钟响了 → 发通知。不做任何数据库读写，保证能秒回。 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AndroidReminderScheduler.ACTION_REMIND) return
        val eventId = intent.getLongExtra(AndroidReminderScheduler.EXTRA_EVENT_ID, 0L)
        val title = intent.getStringExtra(AndroidReminderScheduler.EXTRA_TITLE) ?: return
        val note = intent.getStringExtra(AndroidReminderScheduler.EXTRA_NOTE).orEmpty()
        val startAt = intent.getLongExtra(AndroidReminderScheduler.EXTRA_START, 0L)
        val endAt = intent.getLongExtra(AndroidReminderScheduler.EXTRA_END, 0L)

        Notifications.showReminder(context, eventId, title, note, startAt, endAt)
    }
}

/** 通知上的「标记完成」：走 goAsync，别在主线程碰数据库。 */
class QuickActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AndroidReminderScheduler.ACTION_COMPLETE) return
        val eventId = intent.getLongExtra(AndroidReminderScheduler.EXTRA_EVENT_ID, 0L)
        if (eventId == 0L) return

        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = appContext.appContainer
                container.repository.exactById(eventId)?.let { event ->
                    container.repository.completeExact(event)
                    container.scheduler.cancel(eventId)
                }
                Notifications.cancelReminder(appContext, eventId)
            } catch (t: Throwable) {
                // 通知按钮失败不该让系统弹 ANR，静默失败即可，用户下次打开 App 还能手动完成
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * 开机 / 覆盖安装后重新注册闹钟。
 *
 * ★ 覆盖安装会触发 MY_PACKAGE_REPLACED，所有 AlarmManager 闹钟和 WorkManager 任务
 *   都可能被系统清掉。没有这个 Receiver，用户升级一次就再也收不到提醒了。
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val relevant = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        if (!relevant) return

        val container = context.applicationContext.appContainer
        container.scheduler.rescheduleAll()
        container.scheduler.ensurePeriodicWork()
    }
}
