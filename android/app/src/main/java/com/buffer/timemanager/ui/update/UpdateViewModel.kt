package com.buffer.timemanager.ui.update

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.buffer.timemanager.BuildConfig
import com.buffer.timemanager.net.ApkInstaller
import com.buffer.timemanager.net.UpdateFailure
import com.buffer.timemanager.net.UpdateFailureException
import com.buffer.timemanager.net.UpdateManifest
import com.buffer.timemanager.net.UpdateRepository
import com.buffer.timemanager.net.UpdateStage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed interface UpdateState {

    /** 没查过，或用户关掉了已经处理完的提示。 */
    data object Idle : UpdateState

    data object Checking : UpdateState

    data object UpToDate : UpdateState

    /** [forced] 在解析清单时就算好，避免界面上多处各判一次。 */
    data class Available(val manifest: UpdateManifest, val forced: Boolean) : UpdateState

    /**
     * [note] 是「正在换线路 / 正在重试」这类过程提示。
     * 弱网时进度条可能十几秒不动，没有这句话会被当成卡死。
     */
    data class Downloading(val percent: Int, val note: String = "") : UpdateState

    data class Ready(val file: File) : UpdateState

    /**
     * [stage] 记下失败发生在哪一步，界面才能说「检查失败：…」而不是笼统的「下载失败」——
     * 用户按下「检查更新」几毫秒后就看到「下载失败」，只会以为是安装包的问题。
     * [reason] 是翻译成人话的结构化原因；原始异常与 HTTP code 只在日志里。
     */
    data class Failed(val stage: UpdateStage, val reason: UpdateFailure) : UpdateState {

        /** 设置页状态行的一句话，例：「检查失败：无网络」。 */
        val statusText: String get() = "${stage.failPrefix}：${reason.shortText}"
    }
}

/**
 * 升级流程的状态机。
 *
 * 弹窗是否显示单独放在 [dialogVisible] 里，而不是塞进 [UpdateState]：
 * 「已是最新」这种结果要显示在设置页的状态行上，但不该弹窗；
 * 两者混在一个枚举里会出现「状态是 Available 但用户已经点了稍后」这种没人管的组合。
 */
class UpdateViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = UpdateRepository(app)

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _dialogVisible = MutableStateFlow(false)
    val dialogVisible: StateFlow<Boolean> = _dialogVisible.asStateFlow()

    private var checking = false
    private var downloading = false

    /**
     * 检查中用户把弹窗关掉时置位：结果回来不再把弹窗顶到脸上。
     * 只作用于一次检查，下一次手动点「检查更新」照常打开。
     */
    private var dismissedWhileChecking = false

    /**
     * 下载失败后「重试」直接复用这份清单：清单刚拉过，没理由再打一次网络，
     * 而且弱网下重试时再拉一次清单等于把失败概率乘二。
     */
    private var lastManifest: UpdateManifest? = null

    /**
     * 已经下好、还没装上（或安装被系统拦下）的包。
     * 安装失败重试时直接回到 [UpdateState.Ready]，别让用户为同一个包再下一次。
     */
    private var downloaded: File? = null

    /**
     * @param manual 静默检查（启动 1.5s 后那次）失败不打扰用户，
     *               只有手动点「检查更新」才把失败写进状态行。
     */
    fun check(manual: Boolean) {
        if (checking || downloading) return

        val current = _state.value
        // 已经知道有新版或包已下好：这一次点击只是把弹窗重新叫出来，
        // 不必再打一次网络（弱网下等于把失败概率乘二）
        val known = current is UpdateState.Available || current is UpdateState.Ready
        if (known) {
            if (manual) _dialogVisible.value = true
            return
        }

        checking = true
        dismissedWhileChecking = false
        _state.value = UpdateState.Checking
        // 手动检查先把弹窗立起来：弱网下要等几秒，不能让用户点完像没发生
        if (manual) _dialogVisible.value = true
        viewModelScope.launch {
            val result = repository.check()
            checking = false
            result.fold(
                onSuccess = { manifest ->
                    if (manifest == null) {
                        lastManifest = null
                        // 手动检查时弹窗根本没开，「已是最新」留在设置页那一行就够
                        _state.value = UpdateState.UpToDate
                    } else {
                        lastManifest = manifest
                        _state.value = UpdateState.Available(
                            manifest = manifest,
                            forced = BuildConfig.VERSION_CODE < manifest.minSupportedCode,
                        )
                        // 静默检查只在真有更新时打扰用户；用户自己关掉了检查中弹窗就不再顶上来
                        if (!dismissedWhileChecking) _dialogVisible.value = true
                    }
                },
                onFailure = { throwable ->
                    val reason = throwable.asFailure()
                    Log.w(TAG, "检查失败 ${reason.id}: ${throwable.message}")
                    lastManifest = null
                    _state.value = if (manual) {
                        UpdateState.Failed(UpdateStage.CHECK, reason)
                    } else {
                        UpdateState.Idle
                    }
                },
            )
        }
    }

    fun download() {
        val available = _state.value as? UpdateState.Available ?: return
        startDownload(available.manifest)
    }

    /** 失败后重试：同一步之内能复用的东西都复用，不重复打网络也不重复下载。 */
    fun retry() {
        val failed = _state.value as? UpdateState.Failed ?: return
        // 安装那一步失败（多半是还没授权「安装未知应用」）：包已经下好就原地回到待安装
        if (failed.stage == UpdateStage.INSTALL) {
            val file = downloaded
            if (file != null && file.isFile) {
                _state.value = UpdateState.Ready(file)
                return
            }
        }
        val manifest = lastManifest
        if (manifest != null) startDownload(manifest) else check(manual = true)
    }

    fun install() {
        val ready = _state.value as? UpdateState.Ready ?: return
        val app = getApplication<Application>()
        if (!ApkInstaller.canInstall(app)) {
            // 弹窗自己会先判一次权限，这里是并发窗口里的兜底；文件留着，授权后能直接再装
            Log.w(TAG, "安装被拦：${UpdateFailure.INSTALL_BLOCKED.id}")
            _state.value = UpdateState.Failed(UpdateStage.INSTALL, UpdateFailure.INSTALL_BLOCKED)
            return
        }
        ApkInstaller.install(app, ready.file).onFailure { throwable ->
            val reason = throwable.asFailure()
            Log.w(
                TAG,
                "安装失败 ${reason.id}: ${throwable.javaClass.name}: ${throwable.message}",
                throwable,
            )
            _state.value = UpdateState.Failed(UpdateStage.INSTALL, reason)
        }
    }

    fun dismiss() {
        val current = _state.value
        // 检查还没回来：记下这次关闭，等结果时不要又把弹窗弹出来
        if (current is UpdateState.Checking) dismissedWhileChecking = true
        // 强制更新不给关；下载中也不关，否则任务在后台跑完却没人知道
        if (current is UpdateState.Available && current.forced) return
        if (current is UpdateState.Downloading) return
        _dialogVisible.value = false
        // 失败提示是一次性的：关掉后状态行回到「检查更新」，而不是永久挂着「失败」
        if (current is UpdateState.Failed) _state.value = UpdateState.Idle
    }

    private fun startDownload(manifest: UpdateManifest) {
        if (downloading || checking) return
        downloading = true
        _state.value = UpdateState.Downloading(0)
        viewModelScope.launch {
            val result = repository.download(
                manifest = manifest,
                onProgress = { percent ->
                    // 回调在线程池里；StateFlow 赋值本身原子，界面仍只在主线程收集
                    val current = _state.value as? UpdateState.Downloading
                    _state.value = UpdateState.Downloading(percent, current?.note.orEmpty())
                },
                onStatus = { note ->
                    val current = _state.value as? UpdateState.Downloading
                    _state.value = UpdateState.Downloading(current?.percent ?: 0, note)
                },
            )
            downloading = false
            lastManifest = manifest
            result.fold(
                onSuccess = { file ->
                    downloaded = file
                    _state.value = UpdateState.Ready(file)
                },
                onFailure = { throwable ->
                    val reason = throwable.asFailure()
                    Log.w(TAG, "下载失败 ${reason.id}: ${throwable.message}")
                    _state.value = UpdateState.Failed(UpdateStage.DOWNLOAD, reason)
                },
            )
        }
    }

    /**
     * 兜底：网络层已经把所有可预期的错误包成 [UpdateFailureException]，
     * 这里只处理安装器直接抛上来的异常（SecurityException / 文件被清掉）。
     */
    private fun Throwable.asFailure(): UpdateFailure = when (this) {
        is UpdateFailureException -> failure
        is FileNotFoundException -> UpdateFailure.OTHER("安装包已不存在，请重新下载")
        is SecurityException -> UpdateFailure.INSTALL_BLOCKED
        is UnknownHostException -> UpdateFailure.NO_NETWORK
        is ConnectException -> UpdateFailure.NO_NETWORK
        is SocketException -> UpdateFailure.NO_NETWORK
        is SocketTimeoutException -> UpdateFailure.TIMEOUT
        is IOException -> UpdateFailure.OTHER(message ?: "网络中断")
        else -> UpdateFailure.OTHER(message ?: javaClass.simpleName)
    }

    companion object {
        private const val TAG = "BufferUpdate"

        /**
         * application 由调用方传入，不从 CreationExtras 取：
         * 少一个「可能为空」的假设，工厂调用处就是唯一真相。
         */
        fun factory(app: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { UpdateViewModel(app) }
        }
    }
}
