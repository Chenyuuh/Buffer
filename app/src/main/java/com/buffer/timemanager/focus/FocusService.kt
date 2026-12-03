package com.buffer.timemanager.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.buffer.timemanager.MainActivity
import com.buffer.timemanager.R
import com.buffer.timemanager.notify.Notifications
import com.buffer.timemanager.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 专注倒计时前台服务：系统 chronometer 自己走字，我们只在锁屏/通知栏保留这一条。
 *
 * 为什么不铺全屏：第三方 App 无法在锁屏最上层放全屏 UI（full-screen intent 对计时器
 * 太重且会被系统限制），系统计时通知是 Android 允许的「最上层」。
 */
class FocusService : Service() {

    companion object {
        const val ACTION_START = "com.buffer.timemanager.focus.START"
        const val ACTION_PAUSE = "com.buffer.timemanager.focus.PAUSE"
        const val ACTION_END = "com.buffer.timemanager.focus.END"
        const val ACTION_STOP = "com.buffer.timemanager.focus.STOP"

        /** 通知栏「暂停 / 结束」按下的瞬间广播给界面，让覆盖层同步，不用等 DataStore 回流 */
        const val ACTION_FOCUS_EVENT = "com.buffer.timemanager.focus.EVENT"
        const val EXTRA_EVENT = "event"

        const val EXTRA_END_AT = "focus_end_at"
        const val EXTRA_TOTAL_SECONDS = "focus_total_seconds"
        const val EXTRA_PROMPT = "focus_prompt"

        const val CHANNEL_FOCUS = "focus_countdown"
        private const val NOTIFICATION_ID = 4100
        private const val DONE_NOTIFICATION_ID = 4101

        /** 启动/更新前台倒计时；endAt 是绝对毫秒时间戳。 */
        fun start(context: Context, endAt: Long, totalSeconds: Long, prompt: String) {
            if (endAt <= System.currentTimeMillis()) return
            val intent = Intent(context, FocusService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_END_AT, endAt)
                putExtra(EXTRA_TOTAL_SECONDS, totalSeconds)
                putExtra(EXTRA_PROMPT, prompt)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        /** 暂停/结束/归零：撤掉前台通知即可（服务自己 stopSelf）。 */
        fun stop(context: Context) {
            val intent = Intent(context, FocusService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loop: Job? = null
    private var endAt: Long = 0L
    private var prompt: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                endAt = intent.getLongExtra(EXTRA_END_AT, 0L)
                prompt = intent.getStringExtra(EXTRA_PROMPT).orEmpty()
                if (endAt <= System.currentTimeMillis()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureChannel()
                startForegroundCompat()
                watchUntilDone()
            }
            ACTION_PAUSE -> {
                notifyUi("pause")
                stopFromNotification()
            }

            ACTION_END -> {
                notifyUi("end")
                stopFromNotification()
            }

            ACTION_STOP -> {
                scope.launch { SettingsStore(applicationContext).clearFocusState() }
                stopForegroundCompat()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        val type = if (Build.VERSION.SDK_INT >= 34) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                putExtra(MainActivity.EXTRA_OPEN_FOCUS, true)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pause = PendingIntent.getService(
            this,
            1,
            Intent(this, FocusService::class.java).setAction(ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val end = PendingIntent.getService(
            this,
            2,
            Intent(this, FocusService::class.java).setAction(ACTION_END),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_FOCUS)
            .setSmallIcon(R.drawable.ic_stat_buffer)
            .setContentTitle("专注中")
            .setContentText(prompt.ifBlank { "这一轮只做一件事" })
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(endAt)
            .setShowWhen(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .addAction(0, "暂停", pause)
            .addAction(0, "结束", end)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_FOCUS,
            "专注倒计时",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "专注进行中的常驻倒计时"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    /** 每 15s 看一次，系统 chronometer 自己走字，不 1s 轮询。 */
    private fun watchUntilDone() {
        loop?.cancel()
        loop = scope.launch {
            while (isActive) {
                delay(15_000)
                if (System.currentTimeMillis() >= endAt) {
                    SettingsStore(applicationContext).clearFocusState()
                    notifyDone()
                    stopForegroundCompat()
                    stopSelf()
                    break
                }
            }
        }
    }

    private fun notifyDone() {
        runCatching {
            Notifications.ensureChannels(this)
            val open = PendingIntent.getActivity(
                this,
                3,
                Intent(this, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_OPEN_FOCUS, true)
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(this, Notifications.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_stat_buffer)
                .setContentTitle("专注完成")
                .setContentText(prompt.ifBlank { "这一轮结束了" })
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .build()
            NotificationManagerCompat.from(this).notify(DONE_NOTIFICATION_ID, notification)
        }
    }

    private fun notifyUi(event: String) {
        sendBroadcast(
            Intent(ACTION_FOCUS_EVENT)
                .setPackage(packageName)
                .putExtra(EXTRA_EVENT, event),
        )
    }

    private fun stopFromNotification() {
        scope.launch { SettingsStore(applicationContext).clearFocusState() }
        stopForegroundCompat()
        stopSelf()
    }

    private fun stopForegroundCompat() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    override fun onDestroy() {
        loop?.cancel()
        scope.cancel()
        stopForegroundCompat()
        super.onDestroy()
    }
}
