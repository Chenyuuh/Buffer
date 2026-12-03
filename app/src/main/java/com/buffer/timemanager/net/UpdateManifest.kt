package com.buffer.timemanager.net

import org.json.JSONArray
import org.json.JSONObject

/**
 * 应用内升级清单，字段与 tools/make-update-manifest.ps1 一一对应。
 *
 * [versionCode] 是唯一的「新旧」判据：versionName 只能看不能比 ——
 * 字符串比较下 "4.0.10" 会小于 "4.0.9"，反过来提示用户降级。
 */
data class UpdateManifest(
    val channel: String,
    val versionCode: Int,
    val versionName: String,
    val minSupportedCode: Int,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val notes: List<String>,
    /** 发布页，可能没有。 */
    val releaseUrl: String?,
) {
    companion object {
        private const val REQUIRED_SHA256_LENGTH = 64

        /**
         * 解析失败返回 [Result.failure] 而不是 null：调用方要把「为什么失败」写进日志，
         * 只给一个 null 的话线上永远只能看到「检查失败」四个字。
         * 这里不抛异常，一份坏 JSON 不该让「检查更新」整个崩掉。
         *
         * 先看第一个非空白字符是不是 `{`：302 跟丢、被代理劫持时这里会是一整页 HTML，
         * 直接丢给 JSONObject 只会得到一句 `Expected ':' at character 5`，没法定位。
         *
         * 另外这里就拦掉非 https 的 apkUrl —— 清单决定 App 从哪里下载并安装可执行包，
         * 明文 http 等于把升级通道交给同一网段里的任何人。
         */
        fun parse(json: String): Result<UpdateManifest> {
            // GitHub raw / 部分代理会在正文前塞 UTF-8 BOM
            val head = json.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            if (!head.startsWith("{")) {
                return Result.failure(
                    IllegalArgumentException("响应不是 JSON 对象，开头是：${head.take(40)}"),
                )
            }
            return runCatching {
                val root = JSONObject(head)
                val versionCode = root.optInt("versionCode", -1)
                val versionName = root.optString("versionName").trim()
                val apkUrl = root.optString("apkUrl").trim()
                val sha256 = root.optString("sha256").trim().lowercase()
                val sizeBytes = root.optLong("sizeBytes", 0L)

                // require 的 message 不会展示给用户，只在本地调试时有用
                require(versionCode > 0) { "versionCode 非法" }
                require(versionName.isNotEmpty()) { "versionName 缺失" }
                require(apkUrl.startsWith("https://")) { "apkUrl 必须是 https" }
                require(sha256.length == REQUIRED_SHA256_LENGTH && sha256.all { it.isHex() }) { "sha256 非法" }
                require(sizeBytes > 0L) { "sizeBytes 非法" }

                UpdateManifest(
                    channel = root.optString("channel").trim().ifEmpty { "unknown" },
                    versionCode = versionCode,
                    versionName = versionName,
                    // 缺省按「都支持」处理：清单漏字段时不至于把所有用户逼去强制更新
                    minSupportedCode = root.optInt("minSupportedCode", 1).coerceAtLeast(1),
                    apkUrl = apkUrl,
                    sha256 = sha256,
                    sizeBytes = sizeBytes,
                    notes = readNotes(root),
                    releaseUrl = root.optString("releaseUrl").trim().takeIf { it.startsWith("https://") },
                )
            }
        }

        private fun readNotes(root: JSONObject): List<String> {
            val array: JSONArray = root.optJSONArray("notes") ?: return emptyList()
            return (0 until array.length()).mapNotNull { index ->
                array.optString(index).trim().takeIf { it.isNotEmpty() }
            }
        }

        private fun Char.isHex(): Boolean = this in '0'..'9' || this in 'a'..'f'
    }
}
