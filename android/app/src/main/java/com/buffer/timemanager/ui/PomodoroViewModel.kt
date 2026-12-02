package com.buffer.timemanager.ui

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.buffer.timemanager.AppContainer
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.AppSettings
import com.buffer.timemanager.data.BufferRepository
import com.buffer.timemanager.data.PomodoroStats
import com.buffer.timemanager.data.entity.PomodoroSession
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.PomodoroPhase
import com.buffer.timemanager.domain.PomodoroPlan
import com.buffer.timemanager.notify.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 计时器快照。界面上的一切都从这里派生，ViewModel 之外不存第二份。
 *
 * [remainingSeconds] / [totalSeconds] 在空闲态也保持“满格”，
 * 这样圆环在没开始时就画成完整的一圈，不需要界面自己编一个初值。
 */
data class PomodoroTimerState(
    val phase: PomodoroPhase = PomodoroPhase.FOCUS,
    val remainingSeconds: Int = 25 * 60,
    val totalSeconds: Int = 25 * 60,
    val running: Boolean = false,
    val paused: Boolean = false,
    val completedFocusCount: Int = 0,
    val sessionId: Long? = null,
    /** 绑定的日程 id（长按今日日程进入专注时写入）。 */
    val scheduleId: Long? = null,
    /** 绑定日程的标题；查不到时是「未命名日程」。 */
    val focusLabel: String? = null,
) {
    val started: Boolean get() = running || paused || sessionId != null
    val progress: Float
        get() = if (totalSeconds <= 0) 0f else {
            ((totalSeconds - remainingSeconds).toFloat() / totalSeconds).coerceIn(0f, 1f)
        }
}

/**
 * 番茄钟状态机 + 计时器。跨 tab 共享（在 [BufferRoot] 里用 `viewModel()` 创建），
 * 所以从「今天」长按日程跳过来时，计时状态是同一份。
 *
 * 计时不靠累加 `delay(1000)`：每次 tick 都用
 * `SystemClock.elapsedRealtime()` 和锚点 [endElapsed] 反算剩余秒数。
 * 界面被冻结 / 后台被节流 / 掉帧，都不会累积误差。
 */
class PomodoroViewModel(
    private val appContext: Context,
    private val repo: BufferRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {

    private val _timer = MutableStateFlow(
        PomodoroTimerState(remainingSeconds = 25 * 60, totalSeconds = 25 * 60)
    )
    val timer: StateFlow<PomodoroTimerState> = _timer.asStateFlow()

    /** 下一次专注用多少分钟（只影响「开始」时传给数据库的计划时长）。 */
    private val _minutes = MutableStateFlow(25)
    val minutes: StateFlow<Int> = _minutes.asStateFlow()

    val sessions: StateFlow<List<PomodoroSession>> = repo.observePomodoroSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val stats: StateFlow<PomodoroStats> = repo.todayPomodoroStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PomodoroStats())

    private val settings: StateFlow<AppSettings> = repo.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    /** 阶段时长跟着设置走；改了设置，下一次阶段切换立刻生效。 */
    val plan: StateFlow<PomodoroPlan> = settings
        .map {
            PomodoroPlan(
                focusMinutes = it.pomodoroFocusMinutes,
                shortBreakMinutes = it.pomodoroShortBreak,
                longBreakMinutes = it.pomodoroLongBreak,
            ).sanitized()
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PomodoroPlan())

    /** 剩余时间的绝对锚点（elapsedRealtime 域）。null = 没在跑。 */
    private var endElapsed: Long? = null
    private var tickerJob: Job? = null
    private var startJob: Job? = null
    private var pendingScheduleId: Long? = null
    /** 用户在本进程里手动开过一次，就别再用「孤儿会话」覆盖他。 */
    private var userStarted = false

    /**
     * 进程真的被杀时，viewModelScope 已经没了 —— 用独立的 IO scope 补一笔中断，
     * 否则数据库里会留下一条 completed=0、interrupted_at=null 的幽灵会话。
     */
    private val exitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        restoreFromSavedState()
        recoverOrphanSession()
    }

    // ---------------------------------------------------------------- 外部动作

    /** 开始专注。重复点 / 已在跑时忽略。 */
    fun start(minutes: Int = _minutes.value) {
        val current = _timer.value
        if (current.started || startJob?.isActive == true) return
        val mins = minutes.coerceIn(1, 180)
        userStarted = true
        if (current.phase == PomodoroPhase.FOCUS) _minutes.value = mins
        startJob = viewModelScope.launch {
            val scheduleId = pendingScheduleId
            val label = resolveLabel(scheduleId)
            val id = runCatching {
                repo.startPomodoro(scheduleId = scheduleId, minutes = mins, phase = current.phase.name)
            }.getOrNull() ?: return@launch
            endElapsed = SystemClock.elapsedRealtime() + mins * 60_000L
            _timer.value = current.copy(
                remainingSeconds = mins * 60,
                totalSeconds = mins * 60,
                running = true,
                paused = false,
                sessionId = id,
                scheduleId = scheduleId,
                focusLabel = label,
            )
            persist()
            startTicker()
        }
    }

    /**
     * 从「今天」长按日程进入：先把日程绑定记下来，再走正常的开始流程。
     * 标题当场从数据库取；取不到就用「未命名日程」，不让界面因为脏 id 崩掉。
     */
    fun startForSchedule(scheduleId: Long, minutes: Int = _minutes.value) {
        if (_timer.value.started) return
        pendingScheduleId = scheduleId
        start(minutes)
    }

    fun pause() {
        val current = _timer.value
        if (!current.running) return
        val end = endElapsed
        val remainMs = if (end != null) end - SystemClock.elapsedRealtime() else 0L
        endElapsed = null
        tickerJob?.cancel()
        tickerJob = null
        _timer.value = current.copy(
            running = false,
            paused = true,
            remainingSeconds = ceilSeconds(remainMs).coerceIn(0, current.totalSeconds),
        )
        persist()
    }

    fun resume() {
        val current = _timer.value
        if (!current.paused || current.sessionId == null) return
        endElapsed = SystemClock.elapsedRealtime() + current.remainingSeconds * 1000L
        _timer.value = current.copy(running = true, paused = false)
        persist()
        startTicker()
    }

    /** 结束当前这一段：写中断、回空闲态，保留已完成的连击数与日程绑定。 */
    fun stop() {
        val current = _timer.value
        haltTicker()
        current.sessionId?.let { id ->
            viewModelScope.launch { runCatching { repo.interruptPomodoro(id) } }
        }
        _timer.value = idleState(PomodoroPhase.FOCUS, current.completedFocusCount, keepBinding = true)
        persist()
    }

    /** 全部重置：中断（如有）、清空连击数、丢掉日程绑定。 */
    fun reset() {
        haltTicker()
        _timer.value.sessionId?.let { id ->
            viewModelScope.launch { runCatching { repo.interruptPomodoro(id) } }
        }
        pendingScheduleId = null
        _timer.value = idleState(PomodoroPhase.FOCUS, 0, keepBinding = false)
        persist()
    }

    /** 预设 chip：只在空闲可选。 */
    fun onMinutesChange(minutes: Int) {
        if (_timer.value.started) return
        val mins = minutes.coerceIn(1, 180)
        _minutes.value = mins
        val current = _timer.value
        _timer.value = current.copy(
            remainingSeconds = mins * 60,
            totalSeconds = mins * 60,
            phase = PomodoroPhase.FOCUS,
        )
        persist()
    }

    // ---------------------------------------------------------------- 计时

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val end = endElapsed ?: return@launch
                val remainMs = end - SystemClock.elapsedRealtime()
                val seconds = ceilSeconds(remainMs)
                val current = _timer.value
                if (seconds != current.remainingSeconds) {
                    _timer.value = current.copy(remainingSeconds = seconds.coerceIn(0, current.totalSeconds))
                    persist()
                }
                if (seconds <= 0) {
                    tickerJob = null
                    // 结算放到新协程里：它可能会开下一段的 ticker，
                    // 直接在 tick 协程里做就等于 cancel 自己（写库会抛 CancellationException）。
                    viewModelScope.launch { settle() }
                    return@launch
                }
                delay(200)
            }
        }
    }

    private fun haltTicker() {
        endElapsed = null
        tickerJob?.cancel()
        tickerJob = null
    }

    /**
     * 一段计时自然走完：落库 → 写记录 → 切阶段。
     * 专注结束自动开休息；休息结束只回到专注、不自动开始（给用户一个呼吸的接口）。
     */
    private suspend fun settle() {
        val current = _timer.value
        val finished = current.phase
        val minutes = (current.totalSeconds / 60).coerceAtLeast(1)
        endElapsed = null
        current.sessionId?.let { id -> runCatching { repo.completePomodoro(id, minutes) } }

        val count = if (finished == PomodoroPhase.FOCUS) {
            current.completedFocusCount + 1
        } else {
            current.completedFocusCount
        }
        if (finished == PomodoroPhase.FOCUS) {
            // 记录页能看见「这条专注属于哪个日程」：把 exactEventId 一起写进去；
            // 分类也从那个日程继承 —— 否则长按日程开的专注做完，记录里还是「未分类」。
            val boundId = current.scheduleId
            val inheritTag = boundId?.let { id ->
                runCatching { repo.exactById(id)?.tagId }.getOrNull()
            }
            runCatching {
                repo.addLog(
                    ActivityLog(
                        content = "专注 $minutes 分钟",
                        durationMinutes = minutes,
                        tagId = inheritTag,
                        exactEventId = boundId,
                        occurredAt = Clock.nowMillis(),
                    )
                )
            }
        }

        val next = plan.value.next(finished, count)
        _timer.value = current.copy(
            running = false,
            paused = false,
            sessionId = null,
            remainingSeconds = 0,
            completedFocusCount = count,
        )
        notifyPhaseEnd(finished, next, minutes)

        if (next == PomodoroPhase.FOCUS) {
            pendingScheduleId = null
            _timer.value = idleState(PomodoroPhase.FOCUS, count, keepBinding = false)
            persist()
        } else {
            autoStart(next, count)
        }
    }

    /** 休息阶段自动开始。休息不绑日程，但保留已完成连击数。 */
    private suspend fun autoStart(phase: PomodoroPhase, count: Int) {
        val mins = plan.value.minutesFor(phase)
        val id = runCatching {
            repo.startPomodoro(scheduleId = null, minutes = mins, phase = phase.name)
        }.getOrNull() ?: run {
            _timer.value = idleState(PomodoroPhase.FOCUS, count, keepBinding = false)
            persist()
            return
        }
        endElapsed = SystemClock.elapsedRealtime() + mins * 60_000L
        _timer.value = PomodoroTimerState(
            phase = phase,
            remainingSeconds = mins * 60,
            totalSeconds = mins * 60,
            running = true,
            paused = false,
            completedFocusCount = count,
            sessionId = id,
        )
        persist()
        startTicker()
    }

    private fun notifyPhaseEnd(finished: PomodoroPhase, next: PomodoroPhase, minutes: Int) {
        val p = plan.value
        val title: String
        val body: String
        if (finished == PomodoroPhase.FOCUS) {
            title = "专注完成"
            body = "刚刚专注了 $minutes 分钟，去休息 ${p.minutesFor(next)} 分钟吧"
        } else {
            title = "休息结束"
            body = "回来做一件事：${p.minutesFor(PomodoroPhase.FOCUS)} 分钟"
        }
        runCatching {
            Notifications.showPomodoro(
                appContext,
                title,
                body,
                silent = !settings.value.pomodoroSoundEnabled,
            )
        }
    }

    // ---------------------------------------------------------------- 状态与持久化

    private fun idleState(phase: PomodoroPhase, count: Int, keepBinding: Boolean): PomodoroTimerState {
        val minutes = if (phase == PomodoroPhase.FOCUS) _minutes.value else plan.value.minutesFor(phase)
        val seconds = minutes * 60
        return PomodoroTimerState(
            phase = phase,
            remainingSeconds = seconds,
            totalSeconds = seconds,
            completedFocusCount = count,
            scheduleId = if (keepBinding) pendingScheduleId else null,
            focusLabel = if (keepBinding) _timer.value.focusLabel else null,
        )
    }

    private suspend fun resolveLabel(scheduleId: Long?): String? {
        if (scheduleId == null) return null
        val title = runCatching { repo.exactById(scheduleId)?.title }.getOrNull()
        return title?.takeIf { it.isNotBlank() } ?: "未命名日程"
    }

    private fun persist() {
        val t = _timer.value
        saved["sessionId"] = t.sessionId
        saved["phase"] = t.phase.name
        saved["remainingSeconds"] = t.remainingSeconds
        saved["totalSeconds"] = t.totalSeconds
        saved["running"] = t.running
        saved["paused"] = t.paused
        saved["completedFocusCount"] = t.completedFocusCount
        saved["scheduleId"] = t.scheduleId
        saved["focusLabel"] = t.focusLabel
        saved["minutes"] = _minutes.value
        saved["endElapsed"] = endElapsed
    }

    /**
     * 进程被杀后重建：优先用 SavedStateHandle 里的锚点把剩余时间算回来；
     * 已经走完的，直接结算并进入下一阶段（不然会卡在 00:00）。
     */
    private fun restoreFromSavedState() {
        _minutes.value = (saved.get<Int>("minutes") ?: 25).coerceIn(1, 180)
        val count = saved.get<Int>("completedFocusCount") ?: 0
        val sessionId = saved.get<Long>("sessionId")
        val total = saved.get<Int>("totalSeconds") ?: 0
        if (sessionId == null || total <= 0) {
            _timer.value = idleState(PomodoroPhase.FOCUS, count, keepBinding = false)
            return
        }
        val phase = runCatching {
            PomodoroPhase.valueOf(saved.get<String>("phase") ?: PomodoroPhase.FOCUS.name)
        }.getOrDefault(PomodoroPhase.FOCUS)
        val end = saved.get<Long>("endElapsed")
        val wasRunning = saved.get<Boolean>("running") ?: false
        val wasPaused = saved.get<Boolean>("paused") ?: false
        val remaining = if (end != null && end > 0L) {
            ceilSeconds(end - SystemClock.elapsedRealtime()).coerceIn(0, total)
        } else {
            (saved.get<Int>("remainingSeconds") ?: total).coerceIn(0, total)
        }
        val scheduleId = saved.get<Long>("scheduleId")
        pendingScheduleId = scheduleId
        _timer.value = PomodoroTimerState(
            phase = phase,
            remainingSeconds = remaining,
            totalSeconds = total,
            running = false,
            paused = true,
            completedFocusCount = count,
            sessionId = sessionId,
            scheduleId = scheduleId,
            focusLabel = saved.get<String>("focusLabel"),
        )
        when {
            remaining <= 0 -> viewModelScope.launch { settle() }
            wasRunning || wasPaused -> {
                // 会话还活着：让它继续跑（剩余秒数已经按锚点校正过）
                endElapsed = SystemClock.elapsedRealtime() + remaining * 1000L
                _timer.value = _timer.value.copy(running = true, paused = false)
                startTicker()
            }
        }
    }

    /**
     * SavedState 丢了（比如系统清掉），但库里还有一条没结束的会话：
     * 按开始时间把剩余时间算出来，恢复成「已暂停」，等用户决定继续还是结束。
     */
    private fun recoverOrphanSession() {
        if (_timer.value.sessionId != null) return
        viewModelScope.launch {
            val active = runCatching { repo.activeSession() }.getOrNull() ?: return@launch
            if (userStarted || _timer.value.sessionId != null) return@launch
            // 被「结束 / 重置」中断过的会话 completed 也是 0，会一直留在 active() 里；
            // 只有 interrupted_at 为空的才是真正被系统杀掉的孤儿，别把用户主动停掉的那次复活。
            if (active.interruptedAt != null) return@launch
            val total = (active.plannedDuration.coerceAtLeast(1)) * 60
            val elapsed = ((Clock.nowMillis() - active.startTime) / 1000L).toInt()
            val remaining = (total - elapsed).coerceIn(0, total)
            if (elapsed > total + 60) {
                // 早就该结束了（可能是几天前的残留），别假装还在计时
                runCatching { repo.interruptPomodoro(active.id) }
                return@launch
            }
            val phase = runCatching { PomodoroPhase.valueOf(active.phase) }
                .getOrDefault(PomodoroPhase.FOCUS)
            pendingScheduleId = active.scheduleId
            _timer.value = PomodoroTimerState(
                phase = phase,
                remainingSeconds = remaining,
                totalSeconds = total,
                running = false,
                paused = true,
                completedFocusCount = 0,
                sessionId = active.id,
                scheduleId = active.scheduleId,
                focusLabel = resolveLabel(active.scheduleId),
            )
            persist()
        }
    }

    override fun onCleared() {
        haltTicker()
        val current = _timer.value
        val id = current.sessionId
        if (id != null && current.started) {
            exitScope.launch { runCatching { repo.interruptPomodoro(id) } }
        }
        super.onCleared()
    }

    private fun ceilSeconds(ms: Long): Int {
        if (ms <= 0L) return 0
        return ((ms + 999L) / 1000L).toInt()
    }

    companion object {
        /**
         * 用工厂拿 application 与 SavedStateHandle，这样不必把 AppContainer 提到全局，
         * 也不必为了一个 ViewModel 去改 AppContainer 的可见性。
         *
         * context 由调用方（BufferRoot 的 LocalContext.applicationContext）传进来，
         * 不依赖 CreationExtras 里有没有 APPLICATION_KEY —— 少一个可能为空的假设。
         */
        fun factory(container: AppContainer, appContext: Context): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    PomodoroViewModel(
                        appContext = appContext,
                        repo = container.repository,
                        saved = runCatching { createSavedStateHandle() }.getOrElse { SavedStateHandle() },
                    )
                }
            }
    }
}
