package com.buffer.timemanager.net

import android.content.Context
import android.util.Log
import com.buffer.timemanager.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest

/**
 * 升级清单与 APK 的取数层。刻意不用 OkHttp/Retrofit：
 * 这里是低频的两次 GET，多一个网络栈只会多一份要跟着 Compose/AGP 升级的依赖。
 *
 * 失败一律包装成 [UpdateFailureException]：上层只关心「哪一类错」，
 * 原始异常、HTTP 状态码、响应体片段都写进 `BufferUpdate` 日志。
 */
class UpdateRepository(private val context: Context) {

    /**
     * 拉清单并判断有没有更新。返回 null 表示「已是最新」，
     * 与本机版本相同也不提示 —— 同版本重发的补丁包不该反复弹窗。
     */
    suspend fun check(): Result<UpdateManifest?> = withContext(Dispatchers.IO) {
        val url = BuildConfig.UPDATE_MANIFEST_URL
        try {
            // 地址是 BuildConfig 里写死的，配错了不该表现成「网络错误」
            if (!url.startsWith("https://")) {
                throw UpdateFailureException(UpdateFailure.OTHER("更新地址不是 https"))
            }
            val json = readText(url)
            val manifest = UpdateManifest.parse(json).getOrElse { parseError ->
                throw UpdateFailureException(UpdateFailure.PARSE, parseError)
            }
            Result.success(manifest.takeIf { it.versionCode > BuildConfig.VERSION_CODE })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            Result.failure(reported("check", url, throwable))
        }
    }

    /**
     * 下载并校验 APK。进度回调在 IO 线程触发，调用方自己决定怎么切线程。
     */
    suspend fun download(manifest: UpdateManifest, onProgress: (Int) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(downloadBlocking(manifest, onProgress))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                Result.failure(reported("download", manifest.apkUrl, throwable))
            }
        }

    private fun downloadBlocking(manifest: UpdateManifest, onProgress: (Int) -> Unit): File {
        val dir = context.getExternalFilesDir("updates")
            ?: throw UpdateFailureException(
                UpdateFailure.DISK,
                IOException("getExternalFilesDir(\"updates\") 返回 null"),
            )
        if (!dir.exists() && !dir.mkdirs()) {
            throw UpdateFailureException(UpdateFailure.DISK, IOException("无法创建下载目录 $dir"))
        }

        val name = "Buffer-${manifest.versionName}-${manifest.versionCode}.apk"
        val target = File(dir, name)
        val part = File(dir, "$name.part")
        // 除安装包本身外再留 8MB：写盘期间系统与安装器自己也要空间
        val needed = manifest.sizeBytes + 8L * 1024L * 1024L
        val free = dir.usableSpace
        // usableSpace 为 0 表示取不到，这种情况不拦，交给写入失败去报错
        if (free in 1L until needed) {
            throw UpdateFailureException(
                UpdateFailure.DISK,
                IOException("空间不足 need=$needed free=$free dir=$dir"),
            )
        }

        try {
            downloadTo(manifest, part, onProgress)
        } catch (throwable: Throwable) {
            // 半截文件既占空间又可能被下次安装误用
            part.delete()
            throw throwable
        }

        if (target.exists() && !target.delete()) {
            part.delete()
            throw UpdateFailureException(UpdateFailure.DISK, IOException("无法覆盖旧包 $target"))
        }
        if (!part.renameTo(target)) {
            part.delete()
            throw UpdateFailureException(UpdateFailure.DISK, IOException("重命名失败 $part -> $target"))
        }
        return target
    }

    private fun readText(url: String): String {
        val connection = open(url)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw httpFailure(connection, "清单")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadTo(manifest: UpdateManifest, part: File, onProgress: (Int) -> Unit) {
        val connection = open(manifest.apkUrl)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw httpFailure(connection, "下载")

            // 服务端可能 chunked 传输（Content-Length 为 -1），也可能压根不给长度：
            // 这时退回清单里的 sizeBytes，进度条照样能走完。
            val total = connection.contentLengthLong.takeIf { it > 0L } ?: manifest.sizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var written = 0L
            var lastPercent = -1

            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        written += read
                        val percent = ((written * 100L) / total).toInt().coerceIn(0, 100)
                        // 只在小数点变化时回调，避免大文件刷出上万次重组
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent)
                        }
                    }
                    output.flush()
                }
            }

            if (written != manifest.sizeBytes) {
                // 半截包按「校验不通过」处理：用户看得懂，日志里留着精确字节数
                throw UpdateFailureException(
                    UpdateFailure.CHECKSUM,
                    IOException(
                        "下载不完整 written=$written expected=${manifest.sizeBytes} " +
                            "contentLength=${connection.contentLengthLong}",
                    ),
                )
            }

            val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
            if (!actual.equals(manifest.sha256, ignoreCase = true)) {
                throw UpdateFailureException(
                    UpdateFailure.CHECKSUM,
                    IOException("sha256 不一致 actual=$actual expected=${manifest.sha256}"),
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * 手动跟跳转，而不是交给 `instanceFollowRedirects`。
     *
     * GitHub 的 `releases/latest/download/xxx` 一定先回 302 到签名过的
     * objects.githubusercontent.com，原来的自动跟随在 https→https 上能用，
     * 但有三个问题：
     *  1. 跟丢（协议降级、超过 20 跳、Location 为空）时会把 302 的响应体
     *     当成清单去 JSONObject 解析，界面只说「检查失败」，没人知道是跳转坏了；
     *  2. 自动跟随不会逐跳校验 https，一次 302 就可能把安装包降到明文；
     *  3. 日志里看不到最终落在哪个地址，线上排查只能靠猜。
     * 所以这里自己跟，最多 [MAX_REDIRECTS] 跳，每跳都要求 https。
     */
    private fun open(url: String): HttpURLConnection {
        var current = URL(url)
        var hops = 0
        while (true) {
            if (current.protocol != "https") {
                throw UpdateFailureException(
                    UpdateFailure.OTHER("更新地址被重定向到非 https"),
                    IOException("insecure redirect: $current"),
                )
            }
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                requestMethod = "GET"
                // 下面的 while 自己处理 3xx
                instanceFollowRedirects = false
                useCaches = false
                // 有些 CDN 对默认的 Java UA 直接 403
                setRequestProperty("User-Agent", "Buffer/${BuildConfig.APP_VERSION_NAME}")
                setRequestProperty("Accept", "*/*")
                // 不声明 identity 时个别 CDN 仍会 gzip：Content-Length 变成压缩后长度，
                // 字节数与清单的 sizeBytes 对不上，会误报成「下载不完整」
                setRequestProperty("Accept-Encoding", "identity")
            }

            val code = connection.responseCode
            if (code !in REDIRECT_CODES) return connection

            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (location.isNullOrBlank()) {
                throw UpdateFailureException(
                    UpdateFailure.OTHER("服务器返回 $code 却没有 Location"),
                )
            }
            if (++hops > MAX_REDIRECTS) {
                throw UpdateFailureException(UpdateFailure.OTHER("重定向次数过多（>$MAX_REDIRECTS）"))
            }
            Log.d(TAG, "redirect $code ${connection.url} -> $location")
            // Location 可能是相对路径，用当前地址做 base 解析
            current = URL(current, location)
        }
    }

    /**
     * 非 2xx 统一包成 [UpdateFailure.HTTP]，并尽量把响应体前 180 字带上 ——
     * 302 跟丢、被公司代理劫持时，这里通常是一段 HTML，日志里一眼就能认出来。
     */
    private fun httpFailure(connection: HttpURLConnection, what: String): UpdateFailureException {
        val code = connection.responseCode
        val body = runCatching {
            connection.errorStream?.use { stream ->
                stream.bufferedReader().use { it.readText().take(180) }
            }
        }.getOrNull().orEmpty()
            .replace('\n', ' ')
            .replace('\r', ' ')
            .trim()
        return UpdateFailureException(
            UpdateFailure.HTTP(code),
            IOException("$what HTTP $code from ${connection.url} body=$body"),
        )
    }

    /**
     * 原始异常 → 用户能理解的原因。HTTP 状态码在 [httpFailure] 里已经包好，
     * 这里只处理网络栈抛上来的那几种。
     */
    private fun classify(throwable: Throwable): UpdateFailure = when (throwable) {
        is UpdateFailureException -> throwable.failure
        is UnknownHostException -> UpdateFailure.NO_NETWORK
        // 缺 INTERNET 权限时 Android 抛的是 SocketException("socket failed: EPERM")，
        // 文案上归到「连不上网」，日志里还留着 EPERM 字样
        is ConnectException -> UpdateFailure.NO_NETWORK
        is SocketException -> UpdateFailure.NO_NETWORK
        is SocketTimeoutException -> UpdateFailure.TIMEOUT
        is SecurityException -> UpdateFailure.OTHER(throwable.message ?: "权限不足")
        is IOException -> UpdateFailure.OTHER(throwable.message ?: "网络中断")
        else -> UpdateFailure.OTHER(throwable.message ?: throwable.javaClass.simpleName)
    }

    /**
     * 日志与异常一起给出：用户看到的是 `wrapped.failure.text`，
     * 排查的人看到的是 `BufferUpdate` 里这一行（含 HTTP code、URL、原始异常栈）。
     */
    private fun reported(step: String, url: String, throwable: Throwable): UpdateFailureException {
        val wrapped = throwable as? UpdateFailureException
            ?: UpdateFailureException(classify(throwable), throwable)
        val cause = wrapped.cause ?: throwable
        Log.w(
            TAG,
            "$step 失败 ${wrapped.failure.id} url=$url ${cause.javaClass.name}: ${cause.message}",
            cause,
        )
        return wrapped
    }

    private companion object {
        private const val TAG = "BufferUpdate"
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
