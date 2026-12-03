package com.buffer.timemanager.net

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * 拉起系统安装器所需的全部动作。放在这里而不是 ViewModel 里，
 * 是为了让「授权页」和「安装 Intent」共用同一个 package: URI 构造方式。
 */
object ApkInstaller {

    /**
     * Android 8 起每个应用都要单独授权「安装未知应用」，
     * 这跟存储权限不是一回事，装之前必须问这一次。
     */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * 跳到本应用的授权页。返回 false 表示这台机器上找不到该页面（部分定制 ROM
     * 把它藏在别的入口），调用方可以退回系统设置首页而不是让点击毫无反应。
     */
    fun openUnknownSourcesSettings(context: Context): Boolean =
        runCatching { context.startActivity(settingsIntent(context)) }.isSuccess

    /**
     * 授权页 Intent。用 package: 才会直接落到本应用那一行，
     * 否则用户要在几十个应用里自己找。
     */
    fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * 打开系统安装界面。返回 Result 而不是直接抛：文件被清理、安装器被禁用
     * 都只该让界面显示一句中文提示。
     */
    fun install(context: Context, file: File): Result<Unit> = runCatching {
        require(file.isFile) { "安装包已不存在，请重新下载" }
        // authority 必须与 Manifest 里的 ${applicationId}.fileprovider 一致；
        // applicationContext.packageName 就是合并后的 applicationId（debug 带 .debug），
        // 用运行时包名拼出来，比把 "com.buffer.timemanager" 写死更安全
        val uri = FileProvider.getUriForFile(
            context,
            "${context.applicationContext.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            // 系统安装器在另一个进程，读不到我们的私有文件，必须带上读权限
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
