package com.buffer.timemanager

import android.app.Application
import android.content.Context
import com.buffer.timemanager.data.BufferDatabase
import com.buffer.timemanager.data.BufferRepository
import com.buffer.timemanager.data.SettingsStore
import com.buffer.timemanager.io.CrashLog
import com.buffer.timemanager.notify.AndroidReminderScheduler
import com.buffer.timemanager.notify.Notifications
import com.buffer.timemanager.notify.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import android.content.Intent
import com.buffer.timemanager.ui.CrashActivity
import com.buffer.timemanager.ui.theme.Effects
import com.buffer.timemanager.ui.widget.refreshWidgets
import java.io.File

class BufferApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // 先装崩溃钩子，再起容器：容器初始化里任何异常也能被记下来
        CrashLog.install(this)
        // 安全模式：取证页里点过「安全模式启动」，这次启动就完全不装玻璃模糊
        Effects.glassBlurEnabled = !File(filesDir, "safe-mode.flag").exists()
        // 上次有崩溃栈：先弹纯 View 的取证页（不碰 Compose），用户看完再进主界面
        if (CrashLog.hasCrash(this)) {
            runCatching {
                startActivity(
                    Intent(this, CrashActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
        container = AppContainer(this)
        container.start()
    }
}

/**
 * 手写依赖容器。没有 Hilt 的那层魔法，但一眼能看完整个 App 的依赖关系。
 */
class AppContainer(private val context: Context) {

    val db: BufferDatabase = BufferDatabase.get(context)
    val settings: SettingsStore = SettingsStore(context)
    val scheduler: ReminderScheduler = AndroidReminderScheduler(context, db)

    /**
     * 写库后的旁路刷新：重建桌面小组件。
     *
     * 用 lambda 注入而不是让数据层直接 import ui.widget —— data 层不认识 UI，
     * 刷新逻辑失败也只在 WidgetRefresh 内部被吞掉，永远传不回业务写库路径。
     */
    val repository: BufferRepository = BufferRepository(db, settings, scheduler) {
        refreshWidgets(context)
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        Notifications.ensureChannels(context)
        appScope.launch {
            runCatching {
                repository.seedIfFirstRun()
                repository.rescheduleAllReminders()
                scheduler.ensurePeriodicWork()
            }
        }
    }
}

/** 在 Activity / Worker / Receiver 里拿容器。 */
val Context.appContainer: AppContainer
    get() = (applicationContext as BufferApp).container
