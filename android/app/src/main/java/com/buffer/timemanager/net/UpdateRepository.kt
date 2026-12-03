package com.buffer.timemanager.net

import android.content.Context
import android.util.Log
import com.buffer.timemanager.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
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
 * 直连 GitHub 在国内经常卡在 TLS 握手或 302 之后的对象存储上，表现就是「连接超时」。
 * 所以清单和安装包都按「直连 → 备用线路」的顺序试，安装包还额外支持断点续传：
 * 半截的 .part 留在盘上，下一次（或下一条线路）从断点继续，不用把 20MB 重下一遍。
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
        try {
            val manifest = fetchFirstManifest()
            Result.success(manifest.takeIf { it.versionCode > BuildConfig.VERSION_CODE })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            Result.failure(reported("check", BuildConfig.UPDATE_MANIFEST_URL, throwable))
        }
    }

    /**
     * 四条线路同时发，谁先回来用谁。
     *
     * 以前是一条一条试：直连被卡住时要等满 connect + read 才轮到镜像，
     * 四条约等于把「检查更新」拖成十几秒——用户看到的就是一直转圈。
     * 并发之后耗时就等于最快那条线路的耗时；失败的线路只写日志，不影响结果。
     * 子协程放在独立 scope 里，拿到结果立刻 cancel，不让慢线路拖住调用方。
     */
    private suspend fun fetchFirstManifest(): UpdateManifest {
        val sources = manifestSources()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val results = Channel<Pair<String, Result<UpdateManifest>>>(Channel.UNLIMITED)
        var last: Throwable? = null
        try {
            sources.forEachIndexed { index, url ->
                val label = if (index == 0) "直连" else "线路$index"
                scope.launch {
                    val outcome = try {
                        Result.success(fetchManifest(url))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (throwable: Throwable) {
                        Result.failure<UpdateManifest>(throwable)
                    }
                    results.trySend(label to outcome)
                }
            }

            val winner = withTimeoutOrNull(CHECK_DEADLINE_MS) {
                var remaining = sources.size
                var found: UpdateManifest? = null
                while (remaining > 0 && found == null) {
                    val (label, outcome) = results.receive()
                    remaining -= 1
                    outcome.fold(
                        onSuccess = {
                            Log.d(TAG, "清单 $label 成功")
                            found = it
                        },
                        onFailure = { throwable ->
                            last = throwable
                            val failure = (throwable as? UpdateFailureException)?.failure
                                ?: classify(throwable)
                            Log.w(
                                TAG,
                                "清单 $label 失败 ${failure.id} " +
                                    "${throwable.javaClass.simpleName}: ${throwable.message}",
                            )
                            // 整个设备没网：其余线路不用再等
                            if (failure == UpdateFailure.NO_NETWORK) remaining = 0
                        },
                    )
                }
                found
            }
            return winner ?: throw (last ?: UpdateFailureException(
                UpdateFailure.TIMEOUT,
                SocketTimeoutException("清单在 ${CHECK_DEADLINE_MS}ms 内没有线路可用"),
            ))
        } finally {
            scope.cancel()
            results.close()
        }
    }

    /**
     * 下载并校验 APK。进度回调在 IO 线程触发，调用方自己决定怎么切线程。
     *
     * [onStatus] 只在「换线路 / 重试」时触发，用来在进度条下面补一句
     * 「正在换一条线路」，否则用户只看到进度卡住，会以为又死了。
     */
    suspend fun download(
        manifest: UpdateManifest,
        onProgress: (Int) -> Unit,
        onStatus: (String) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            Result.success(downloadBlocking(manifest, onProgress, onStatus))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            Result.failure(reported("download", manifest.apkUrl, throwable))
        }
    }

    private fun fetchManifest(url: String): UpdateManifest {
        // 地址是 BuildConfig 里写死的，配错了不该表现成「网络错误」
        if (!url.startsWith("https://")) {
            throw UpdateFailureException(UpdateFailure.OTHER("更新地址不是 https"))
        }
        val json = readText(url)
        return UpdateManifest.parse(json).getOrElse { parseError ->
            throw UpdateFailureException(UpdateFailure.PARSE, parseError)
        }
    }

    private suspend fun downloadBlocking(
        manifest: UpdateManifest,
        onProgress: (Int) -> Unit,
        onStatus: (String) -> Unit,
    ): File {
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
        // 之前已经下完、字节数也对得上：直接复用，不再走网络
        if (target.isFile && target.length() == manifest.sizeBytes) return target

        val part = File(dir, "$name.part")
        if (part.isFile && part.length() > manifest.sizeBytes) part.delete()
        val have = if (part.isFile) part.length() else 0L
        // 除剩余字节外再留 8MB：写盘期间系统与安装器自己也要空间
        val needed = (manifest.sizeBytes - have).coerceAtLeast(0L) + RESERVE_BYTES
        val free = dir.usableSpace
        // usableSpace 为 0 表示取不到，这种情况不拦，交给写入失败去报错
        if (free in 1L until needed) {
            throw UpdateFailureException(
                UpdateFailure.DISK,
                IOException("空间不足 need=$needed free=$free dir=$dir"),
            )
        }

        var last: Throwable? = null
        for ((index, url) in apkSources(manifest).withIndex()) {
            val label = if (index == 0) "直连" else "线路$index"
            for (attempt in 0 until ATTEMPTS_PER_SOURCE) {
                val before = if (part.isFile) part.length() else 0L
                try {
                    if (attempt > 0 || index > 0) {
                        onStatus("$label 正在重试…")
                    }
                    downloadTo(url, manifest, part, onProgress)
                    verify(part, manifest)
                    if (target.exists() && !target.delete()) {
                        throw UpdateFailureException(
                            UpdateFailure.DISK,
                            IOException("无法覆盖旧包 $target"),
                        )
                    }
                    if (!part.renameTo(target)) {
                        throw UpdateFailureException(
                            UpdateFailure.DISK,
                            IOException("重命名失败 $part -> $target"),
                        )
                    }
                    return target
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    last = throwable
                    val failure = (throwable as? UpdateFailureException)?.failure
                        ?: classify(throwable)
                    Log.w(
                        TAG,
                        "下载 $label 第${attempt + 1}次失败 ${failure.id} " +
                            "part=${if (part.isFile) part.length() else 0} url=$url",
                    )
                    when (failure) {
                        // 磁盘问题换线路也救不了
                        is UpdateFailure.DISK -> throw throwable
                        // 字节对不上说明 .part 已经脏了，留着只会让下一次续传出错
                        UpdateFailure.CHECKSUM -> part.delete()
                        else -> Unit
                    }
                    // 这条线路明确拒绝：不值得在同一地址上再撞
                    if (failure is UpdateFailure.HTTP && failure.code in 400..499) break
                    // 一个字节都没下到（多半是被墙/黑洞），同地址再试一次也是白等，直接换线路
                    val gained = (if (part.isFile) part.length() else 0L) - before
                    if (gained <= 0L && (failure == UpdateFailure.TIMEOUT || failure == UpdateFailure.NO_NETWORK)) break
                    delay(RETRY_DELAY_MS * (attempt + 1))
                }
            }
        }
        throw last ?: IOException("没有可用的下载线路")
    }

    /**
     * 单条线路的一次下载，支持从 `.part` 续传。
     *
     * 服务器忽略 Range 返回 200 时就从头写；返回 206 才追加。
     * 中途断掉保留 `.part`，下一次调用会接着下，而不是把 20MB 重新拖一遍。
     */
    private fun downloadTo(
        url: String,
        manifest: UpdateManifest,
        part: File,
        onProgress: (Int) -> Unit,
    ) {
        val expected = manifest.sizeBytes
        var start = if (part.isFile) part.length() else 0L
        if (start > expected) {
            part.delete()
            start = 0L
        }
        if (start == expected && expected > 0L) return

        val connection = open(url, rangeFrom = start)
        try {
            val code = connection.responseCode
            if (code == 416) {
                // 服务端的对象比本地 .part 还短，续传起点失效，删掉重来
                part.delete()
                throw UpdateFailureException(
                    UpdateFailure.TIMEOUT,
                    IOException("续传起点无效（416），已清掉半截文件"),
                )
            }
            if (code !in 200..299) throw httpFailure(connection, "下载")

            val resumed = code == HttpURLConnection.HTTP_PARTIAL && start > 0L
            if (!resumed) start = 0L
            var written = start
            var lastPercent = -1

            connection.inputStream.use { input ->
                FileOutputStream(part, resumed).use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        val percent = ((written * 100L) / expected).toInt().coerceIn(0, 100)
                        // 只在小数点变化时回调，避免大文件刷出上万次重组
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent)
                        }
                    }
                    output.flush()
                }
            }

            if (written != expected) {
                // 保留 .part：下次从这里接着下，不把已下好的部分丢掉
                throw UpdateFailureException(
                    UpdateFailure.TIMEOUT,
                    IOException(
                        "下载不完整 written=$written expected=$expected " +
                            "contentLength=${connection.contentLengthLong}",
                    ),
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    /** 字节数与 SHA-256 双重校验；对不上时异常里的数字足够线上定位。 */
    private fun verify(part: File, manifest: UpdateManifest) {
        val length = part.length()
        if (length != manifest.sizeBytes) {
            throw UpdateFailureException(
                UpdateFailure.CHECKSUM,
                IOException("下载不完整 actual=$length expected=${manifest.sizeBytes}"),
            )
        }
        val digest = MessageDigest.getInstance("SHA-256")
        part.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        if (!actual.equals(manifest.sha256, ignoreCase = true)) {
            throw UpdateFailureException(
                UpdateFailure.CHECKSUM,
                IOException("sha256 不一致 actual=$actual expected=${manifest.sha256}"),
            )
        }
    }

    private fun readText(url: String): String {
        val connection = open(url, connectTimeoutMs = CHECK_CONNECT_TIMEOUT_MS, readTimeoutMs = CHECK_READ_TIMEOUT_MS)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw httpFailure(connection, "清单")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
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
    private fun open(
        url: String,
        rangeFrom: Long = 0L,
        connectTimeoutMs: Int = DOWNLOAD_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DOWNLOAD_READ_TIMEOUT_MS,
    ): HttpURLConnection {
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
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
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
                if (rangeFrom > 0L) setRequestProperty("Range", "bytes=$rangeFrom-")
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
            // 跟随重定向后 Range 头要重新带，否则续传会退化成整包下载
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

    /**
     * 直连在前，备用线路在后。这些前缀只是把原始 GitHub 地址包一层转发，
     * 清单里的 apkUrl 与 BuildConfig 的清单地址可以原样拼上去。
     */
    private fun manifestSources(): List<String> = buildList {
        add(BuildConfig.UPDATE_MANIFEST_URL)
        add(MANIFEST_CDN)
        MIRROR_PREFIXES.forEach { add(it + BuildConfig.UPDATE_MANIFEST_URL) }
    }

    private fun apkSources(manifest: UpdateManifest): List<String> = buildList {
        add(manifest.apkUrl)
        MIRROR_PREFIXES.forEach { add(it + manifest.apkUrl) }
    }

    private companion object {
        private const val TAG = "BufferUpdate"
        private const val MAX_REDIRECTS = 5
        private const val ATTEMPTS_PER_SOURCE = 2
        private const val RETRY_DELAY_MS = 700L
        private const val BUFFER_BYTES = 64 * 1024
        private const val RESERVE_BYTES = 8L * 1024L * 1024L

        /**
         * 清单是几条线路并发的，单条只要「比最快那条慢」就没价值，
         * 所以超时给得比下载短：卡住的线路 4s 内连不上、5s 内读不完就让它过去。
         * 总的 8s 上限兜底，慢网也不至于无限转圈。
         */
        private const val CHECK_CONNECT_TIMEOUT_MS = 4_000
        private const val CHECK_READ_TIMEOUT_MS = 5_000
        private const val CHECK_DEADLINE_MS = 8_000L
        private const val DOWNLOAD_CONNECT_TIMEOUT_MS = 8_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000

        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        /**
         * 国内可达性较好的 GitHub 转发。顺序试，失败自动换下一条。
         * 换线路只影响这一轮的下载，装上的包仍然经过 SHA-256 校验，
         * 所以这里的取舍是「可用」而不是「可信」——内容不对会当场被拦下。
         */
        private val MIRROR_PREFIXES = listOf(
            "https://ghfast.top/",
            "https://gh-proxy.com/",
            "https://ghproxy.net/",
        )

        /**
         * 仓库根目录也存了一份 version.json，由 jsDelivr 的国内节点分发。
         * GitHub 的 release 直链在部分网络下完全连不上，镜像也时好时坏；
         * jsDelivr 至少能稳定把「有没有新版本」这一步做完，真下载再交给镜像。
         */
        private const val MANIFEST_CDN =
            "https://cdn.jsdelivr.net/gh/Chenyuuh/Buffer@main/version.json"
    }
}
