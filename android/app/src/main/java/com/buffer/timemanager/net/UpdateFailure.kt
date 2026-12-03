package com.buffer.timemanager.net

/**
 * 升级失败发生在哪一步。
 *
 * 没有这个维度时，「检查」和「下载」的失败在界面上是同一句话，
 * 用户看到「下载失败」会以为包已经在下了、只是断线了 —— 其实可能压根没连上服务器。
 * 状态行与弹窗标题都靠 [failPrefix] 加前缀。
 */
enum class UpdateStage {
    CHECK,
    DOWNLOAD,
    INSTALL,
    ;

    /** 「检查失败」「下载失败」「安装失败」。 */
    val failPrefix: String
        get() = when (this) {
            CHECK -> "检查失败"
            DOWNLOAD -> "下载失败"
            INSTALL -> "安装失败"
        }
}

/**
 * 结构化的失败原因。
 *
 * 分两层：这一层只描述「发生了哪一类错误」，人话文案由 [text] / [shortText] 提供，
 * 原始异常与 HTTP 响应体只进日志。以前把 `throwable.message` 直接拼给用户看，
 * 于是界面上出现的是 `java.net.SocketException: socket failed: EPERM` 这种东西。
 *
 * 条目名与产品需求的错误码一一对应（NO_NETWORK / TIMEOUT / HTTP_xxx / PARSE /
 * CHECKSUM / DISK / INSTALL_BLOCKED / OTHER），日志里直接用 [id]，方便 grep。
 */
sealed interface UpdateFailure {

    /** 断网、DNS 解析失败、连接被拒。 */
    data object NO_NETWORK : UpdateFailure

    /** 连接/读取超时。 */
    data object TIMEOUT : UpdateFailure

    /** 服务器返回非 2xx；带状态码，404 与 403 的话术不一样。 */
    data class HTTP(val code: Int) : UpdateFailure

    /** 清单不是合法 JSON，或必填字段缺失（含 302 跟丢后拿到的 HTML 错误页）。 */
    data object PARSE : UpdateFailure

    /** 下载完的字节数或 SHA-256 与清单对不上。 */
    data object CHECKSUM : UpdateFailure

    /** 下载目录不可写 / 空间不足。 */
    data object DISK : UpdateFailure

    /** 系统没授权「安装未知应用」。 */
    data object INSTALL_BLOCKED : UpdateFailure

    /** 其余情况，带一句短说明（会截断到 60 字再展示）。 */
    data class OTHER(val message: String) : UpdateFailure

    /** 日志里用的稳定短标识，用户看不到。 */
    val id: String
        get() = when (this) {
            NO_NETWORK -> "NO_NETWORK"
            TIMEOUT -> "TIMEOUT"
            is HTTP -> "HTTP_$code"
            PARSE -> "PARSE"
            CHECKSUM -> "CHECKSUM"
            DISK -> "DISK"
            INSTALL_BLOCKED -> "INSTALL_BLOCKED"
            is OTHER -> "OTHER"
        }

    /** 弹窗里显示的完整句子。 */
    val text: String
        get() = when (this) {
            NO_NETWORK -> "无法连接到网络"
            TIMEOUT -> "连接超时"
            is HTTP -> when (code) {
                404 -> "更新源不存在（404）"
                403 -> "更新源拒绝访问（403）"
                in 500..599 -> "更新服务器出错（$code）"
                else -> "更新源返回错误（$code）"
            }
            PARSE -> "更新信息格式不对"
            CHECKSUM -> "安装包校验不通过"
            DISK -> "存储空间不足"
            INSTALL_BLOCKED -> "没有安装应用的权限"
            is OTHER -> "未知错误：${message.take(60)}"
        }

    /**
     * 设置页状态行用的短句。
     *
     * 那一行是 bodySmall + 140dp 上限，完整句子加前缀会被截成「检查失败：无法连接…」，
     * 关键信息正好被吃掉，所以这里单独给一份 6 字以内的说法。
     */
    val shortText: String
        get() = when (this) {
            NO_NETWORK -> "无网络"
            TIMEOUT -> "连接超时"
            is HTTP -> when (code) {
                404 -> "更新源 404"
                403 -> "更新源 403"
                else -> "服务器 $code"
            }
            PARSE -> "格式不对"
            CHECKSUM -> "校验不通过"
            DISK -> "空间不足"
            INSTALL_BLOCKED -> "缺少安装权限"
            is OTHER -> "未知错误"
        }

    /**
     * 值不值得让用户原地再点一次。
     *
     * 断网、超时、空间不足、服务端 5xx 都是「过一会儿/清点空间就好」；
     * 404、格式不对、校验不通过、缺安装权限，再点一次结果不会变，
     * 给「重试」只会让用户反复撞墙。
     */
    val retryable: Boolean
        get() = when (this) {
            NO_NETWORK, TIMEOUT, DISK -> true
            is HTTP -> code in 500..599
            else -> false
        }
}

/**
 * 把结构化原因当异常抛出去。
 *
 * 网络层的细节（HTTP code、响应体片段、原始异常）挂在 [cause] 上，
 * 界面只读 [failure]，两份信息不再混成一句给人看的话。
 */
class UpdateFailureException(
    val failure: UpdateFailure,
    cause: Throwable? = null,
) : Exception("${failure.id}: ${failure.text}", cause)
