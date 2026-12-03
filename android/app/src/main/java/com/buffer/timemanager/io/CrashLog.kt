package com.buffer.timemanager.io

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime

/**
 * 没有电脑连 adb 的时候，把崩溃栈 / 面包屑留在应用私有目录里。
 *
 * 这里刻意只依赖 java.io：崩溃可能发生在渲染线程甚至原生层，
 * 取证代码本身不能再引入任何可能一起崩的东西（所以没有协程、没有 Compose）。
 */
object CrashLog {
    private const val CRASH_FILE = "last-crash.txt"
    private const val CRUMB_FILE = "breadcrumbs.txt"
    private const val MAX_CRUMBS = 40

    // 面包屑去抖：页面里的 SideEffect 每次重组都会调过来，不拦一下会变成磁盘风暴
    @Volatile
    private var lastTag: String? = null

    @Volatile
    private var lastAt: Long = 0L

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(app, "FATAL/thread=${thread.name}", error) }
            runCatching { breadcrumb(app, "FATAL") }
            previous?.uncaughtException(thread, error)
        }
    }

    /** 记一次异常（只写文件，不弹 UI）。补写面包屑用 FATAL 那条。 */
    fun record(context: Context, tag: String, error: Throwable) {
        val app = context.applicationContext
        runCatching {
            val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
            val text = buildString {
                appendLine(LocalDateTime.now().toString())
                appendLine("tag: $tag")
                appendLine("thread: ${Thread.currentThread().name}")
                append(trace)
            }
            File(app.filesDir, CRASH_FILE).writeText(text)
        }
    }

    /**
     * 面包屑：一行一条，只留最近 [MAX_CRUMBS] 条。
     * 同一标签 900ms 内的重复写入会被丢掉（重组期不会疯狂写盘）。
     */
    fun breadcrumb(context: Context, tag: String) {
        val now = System.currentTimeMillis()
        if (tag == lastTag && now - lastAt < 900L) return
        lastTag = tag
        lastAt = now
        val app = context.applicationContext
        runCatching {
            val file = File(app.filesDir, CRUMB_FILE)
            val old = if (file.exists()) file.readLines() else emptyList()
            val lines = (old + "${LocalDateTime.now()} | $tag").takeLast(MAX_CRUMBS)
            file.writeText(lines.joinToString("\n"))
        }
    }

    /** 取证页用：崩溃栈全文 + 面包屑全文。 */
    fun readAll(context: Context): String {
        val dir = context.applicationContext.filesDir
        val crash = File(dir, CRASH_FILE).let { if (it.exists()) it.readText().trim() else "" }
        val crumbs = File(dir, CRUMB_FILE).let { if (it.exists()) it.readText().trim() else "" }
        return buildString {
            appendLine("==== 崩溃栈（last-crash.txt）====")
            appendLine(crash.ifBlank { "（空）" })
            appendLine()
            appendLine("==== 面包屑（最近 $MAX_CRUMBS 条）====")
            append(crumbs.ifBlank { "（空）" })
        }
    }

    fun clearAll(context: Context) {
        val dir = context.applicationContext.filesDir
        runCatching { File(dir, CRASH_FILE).delete() }
        runCatching { File(dir, CRUMB_FILE).delete() }
        lastTag = null
        lastAt = 0L
    }

    /** 启动时判断有没有需要展出的崩溃记录。 */
    fun hasCrash(context: Context): Boolean {
        val file = File(context.applicationContext.filesDir, CRASH_FILE)
        return runCatching { file.exists() && file.length() > 0L }.getOrDefault(false)
    }

    /** 老 API：读一次就删，返回前 24 行。留给旧调用方 / 手动排查。 */
    fun take(context: Context): String? = runCatching {
        val file = File(context.applicationContext.filesDir, CRASH_FILE)
        if (!file.exists()) return@runCatching null
        val text = file.readText()
        file.delete()
        text.lines().take(24).joinToString("\n").ifBlank { null }
    }.getOrNull()
}
