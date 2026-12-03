package com.buffer.timemanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import com.buffer.timemanager.ui.BufferRoot
import com.buffer.timemanager.ui.theme.BufferTheme
import android.content.Intent
import com.buffer.timemanager.io.CrashLog
import com.buffer.timemanager.ui.CrashActivity

/**
 * 唯一的 Activity。
 *
 * 刻意保持单 Activity + Compose 单页状态机：
 * 返回栈浅、状态好恢复，Activity 重建（旋转、深色切换）时不会丢数据。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 边缘到边缘：内容自己处理 insets（状态栏 / 导航栏 / 键盘）。
        // enableEdgeToEdge 在 API 30+ 已隐式做这件事，这里显式声明，保证 26–29 也一致。
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Application 里起的取证页有可能被 launcher 拉起的本页盖住：
        // 这里在 setContent 之前再顶一次，保证取证页一定在最前面。
        if (CrashLog.hasCrash(this)) {
            startActivity(Intent(this, CrashActivity::class.java))
            finish()
            return
        }

        try {
            setContent {
                BufferTheme {
                    BufferRoot(container = applicationContext.appContainer)
                }
            }
        } catch (t: Throwable) {
            // 组合期就炸：交给纯 View 的取证页，绝不在 Compose 里再走一遍
            CrashLog.record(this, "MainActivity.setContent", t)
            startActivity(Intent(this, CrashActivity::class.java))
            finish()
        }
    }
}
