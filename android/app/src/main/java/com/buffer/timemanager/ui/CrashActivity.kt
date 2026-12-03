package com.buffer.timemanager.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.buffer.timemanager.BuildConfig
import com.buffer.timemanager.MainActivity
import com.buffer.timemanager.io.CrashLog
import java.io.File

/**
 * 崩溃取证页：**纯 Android View，一个 Compose 类都不碰。**
 *
 * 崩溃可能就发生在 Compose / 玻璃渲染层里，取证 UI 再走 Compose 等于让病人自己开刀。
 * 这里只用 LinearLayout + TextView + Button，主题是系统 Material Light 无 ActionBar。
 */
class CrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Application 和 MainActivity 都会拉起这一页，可能连着来两次：
        // 第二个实例直接收掉，避免用户看到两层一模一样的取证页。
        if (visible) {
            finish()
            return
        }
        visible = true

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val ink = Color.parseColor("#16302B")
        val muted = Color.parseColor("#5A6B66")
        val paper = Color.parseColor("#F4F5F2")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(paper)
        }

        val hasCrash = CrashLog.hasCrash(this)

        root.addView(
            TextView(this).apply {
                text = if (hasCrash) "上次崩溃了" else "诊断信息（没有崩溃记录）"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ink)
            }
        )

        root.addView(
            TextView(this).apply {
                text = if (hasCrash) {
                    "版本 ${BuildConfig.VERSION_NAME} · 下面是给开发者的现场信息（可长按选择）"
                } else {
                    "版本 ${BuildConfig.VERSION_NAME} · 没有崩溃栈，下面是最后的操作面包屑"
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(muted)
                setPadding(0, dp(4), 0, dp(12))
            }
        )

        val body = TextView(this).apply {
            text = CrashLog.readAll(this@CrashActivity)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTextIsSelectable(true)
            setTextColor(Color.parseColor("#26332F"))
            setBackgroundColor(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        // 最多占 60% 屏高，剩下的地方留给按钮，保证按钮永远点得到
        val maxBodyHeight = (resources.displayMetrics.heightPixels * 0.60f).toInt()
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(
                body,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        root.addView(
            scroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxBodyHeight),
        )

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }

        val copy = Button(this).apply {
            text = "复制崩溃信息"
            setOnClickListener {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(
                    ClipData.newPlainText("Buffer crash", CrashLog.readAll(this@CrashActivity))
                )
                Toast.makeText(this@CrashActivity, "已复制", Toast.LENGTH_SHORT).show()
            }
        }
        actions.addView(
            copy,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            },
        )

        val safeMode = Button(this).apply {
            text = "安全模式启动"
            setOnClickListener {
                // 标记文件：下次启动 BufferApp 读到它就不装玻璃模糊
                runCatching { File(filesDir, "safe-mode.flag").writeText("1") }
                // 有崩溃栈时先清掉，否则下次启动又会弹回这一页，形成死循环；
                // 纯诊断模式没有崩溃栈，保留面包屑
                if (hasCrash) CrashLog.clearAll(this@CrashActivity)
                startActivity(Intent(this@CrashActivity, MainActivity::class.java))
                finish()
            }
        }
        actions.addView(
            safeMode,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )

        root.addView(actions)

        val clear = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "清除并关闭"
            setOnClickListener {
                CrashLog.clearAll(this@CrashActivity)
                finish()
            }
        }
        root.addView(
            clear,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(4) },
        )

        setContentView(root)
    }

    override fun onDestroy() {
        visible = false
        super.onDestroy()
    }

    private companion object {
        @Volatile
        var visible = false
    }
}
