package com.buffer.timemanager.domain

/**
 * 番茄钟的阶段机（纯逻辑，无 Android 依赖）。
 *
 * 一个循环 = [roundsPerCycle] 个专注 + 中间若干短休息 + 收尾一次长休息。
 * 所有分钟数都可被设置页覆盖，所以这里只负责“顺序”，不负责“时长从哪来”。
 */
enum class PomodoroPhase(val label: String) {
    FOCUS("专注中"),
    SHORT_BREAK("短休息"),
    LONG_BREAK("长休息"),
}

data class PomodoroPlan(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val roundsPerCycle: Int = 4,
) {
    /** 该阶段应该持续多少分钟；未知阶段兜底成专注时长（不该发生）。 */
    fun minutesFor(phase: PomodoroPhase): Int = when (phase) {
        PomodoroPhase.FOCUS -> focusMinutes
        PomodoroPhase.SHORT_BREAK -> shortBreakMinutes
        PomodoroPhase.LONG_BREAK -> longBreakMinutes
    }.coerceIn(1, 180)

    /**
     * 当前阶段结束后该进哪个阶段。
     *
     * @param completedFocusCount 已经**完成**的专注场次（含刚结束的这一场）。
     *        FOCUS → 每满 [roundsPerCycle] 场进长休息，其余进短休息；
     *        任何休息 → 一律回到 FOCUS。
     */
    fun next(phase: PomodoroPhase, completedFocusCount: Int): PomodoroPhase = when (phase) {
        PomodoroPhase.FOCUS -> {
            val rounds = roundsPerCycle.coerceAtLeast(1)
            val count = completedFocusCount.coerceAtLeast(0)
            if (count > 0 && count % rounds == 0) PomodoroPhase.LONG_BREAK else PomodoroPhase.SHORT_BREAK
        }
        PomodoroPhase.SHORT_BREAK, PomodoroPhase.LONG_BREAK -> PomodoroPhase.FOCUS
    }

    /** 从设置里读出来的值可能越界（用户手改 DataStore），统一钳一次。 */
    fun sanitized(): PomodoroPlan = copy(
        focusMinutes = focusMinutes.coerceIn(1, 180),
        shortBreakMinutes = shortBreakMinutes.coerceIn(1, 60),
        longBreakMinutes = longBreakMinutes.coerceIn(1, 120),
        roundsPerCycle = roundsPerCycle.coerceIn(1, 12),
    )
}
