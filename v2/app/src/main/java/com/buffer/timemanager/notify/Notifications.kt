package com.buffer.timemanager.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.toArgb
import com.buffer.timemanager.MainActivity
import com.buffer.timemanager.R
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.ReminderOffset
import com.buffer.timemanager.domain.Urgency
import com.buffer.timemanager.domain.daysLeftText
import com.buffer.timemanager.domain.epochDayMd
import com.buffer.timemanager.domain.hhmm
import com.buffer.timemanager.ui.theme.urgencyColor
import android.Manifest

object Notifications {

    const val CHANNEL_REMINDERS = "channel_reminders"
    const val CHANNEL_FUZZY = "channel_fuzzy"
    const val CHANNEL_DIGEST = "channel_digest"

    private const val ID_REMINDER_BASE = 1000
    private const val ID_FUZZY_BASE = 2000
    private const val ID_DIGEST = 3001

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            "日程提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "精确日程开始前的提醒"
            enableVibration(true)
        }
        val fuzzy = NotificationChannel(
            CHANNEL_FUZZY,
            "窗口提醒",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "模糊日程水位变高时的温和提醒"
        }
        val digest = NotificationChannel(
            CHANNEL_DIGEST,
            "每日一瞥",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "每天早上看一眼今天和最近要处理的窗口"
        }
        manager.createNotificationChannels(listOf(reminders, fuzzy, digest))
    }

    fun canNotify(context: Context): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showReminder(
        context: Context,
        eventId: Long,
        title: String,
        note: String,
        startAt: Long,
        endAt: Long
    ) {
        if (!canNotify(context)) return
        val timeText = "${startAt.hhmm()} – ${endAt.hhmm()}"
        val body = if (note.isBlank()) timeText else "$timeText · $note"
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_buffer)
            .setColor(0xFF4C6B8A.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .addAction(
                0,
                "标记完成",
                completeAction(context, eventId)
            )
            .build()
        notify(context, ID_REMINDER_BASE + (eventId % 1000).toInt(), notification)
    }

    fun showFuzzy(context: Context, event: FuzzyEvent, urgency: Urgency) {
        if (!canNotify(context)) return
        val body = buildString {
            append(urgency.stage.hint)
            append(" · 窗口 ")
            append(event.earliestEpochDay.epochDayMd())
            append(" – ")
            append(event.latestEpochDay.epochDayMd())
            append(" · ")
            append(urgency.daysLeft.daysLeftText())
        }
        val color = urgencyColor(urgency.progress)
        val notification = NotificationCompat.Builder(context, CHANNEL_FUZZY)
            .setSmallIcon(R.drawable.ic_stat_buffer)
            .setColor(color.toArgb())
            .setContentTitle(event.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        notify(context, ID_FUZZY_BASE + (event.id % 1000).toInt(), notification)
    }

    fun showDigest(context: Context, title: String, body: String) {
        if (!canNotify(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_DIGEST)
            .setSmallIcon(R.drawable.ic_stat_buffer)
            .setColor(0xFF3E7C6B.toInt())
            .setContentTitle(title)
            .setContentText(body.lineSequence().firstOrNull() ?: "")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        notify(context, ID_DIGEST, notification)
    }

    fun cancelReminder(context: Context, eventId: Long) {
        NotificationManagerCompat.from(context)
            .cancel(ID_REMINDER_BASE + (eventId % 1000).toInt())
    }

    private fun notify(context: Context, id: Int, notification: android.app.Notification) {
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun completeAction(context: Context, eventId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            (eventId % 100_000).toInt(),
            Intent(context, QuickActionReceiver::class.java)
                .setAction(AndroidReminderScheduler.ACTION_COMPLETE)
                .putExtra(AndroidReminderScheduler.EXTRA_EVENT_ID, eventId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** 通知标题里放提醒提前量的说明，避免“为什么现在弹”。 */
    fun reminderSubText(offsetMinutes: Int): String = when {
        offsetMinutes <= 0 -> "日程马上开始"
        else -> "${ReminderOffset.label(offsetMinutes)}提醒"
    }
}
