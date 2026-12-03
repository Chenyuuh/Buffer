package com.buffer.timemanager.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 番茄钟会话
 *
 * v2.1.0 新增功能（数据库 v1 → v2，见 data/Migrations.kt 的 MIGRATION_1_2）。
 *
 * 只追加字段、不改名：这个表会跟着 `buffer.db` 一起被覆盖安装保留下来。
 * - [startTime] 是会话开始的毫秒时间戳，「今日统计」都按它落区间。
 * - [plannedDuration] 是开始时的计划分钟数，[actualDuration] 只有结束时才写，
 *   没写就是「还没结束 / 被中断」，UI 用计划的分钟数兜底显示。
 * - [phase] 用字符串存（FOCUS / SHORT_BREAK / LONG_BREAK），和 RepeatRule / FuzzyStatus 一致，
 *   不用 TypeConverter，跨版本最稳。
 */
@Entity(
    tableName = "pomodoro_sessions",
    indices = [Index("schedule_id"), Index("start_time")],
)
data class PomodoroSession(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "schedule_id")
    val scheduleId: Long? = null,

    @ColumnInfo(name = "start_time")
    val startTime: Long,

    @ColumnInfo(name = "planned_duration")
    val plannedDuration: Int, // 分钟

    @ColumnInfo(name = "actual_duration")
    val actualDuration: Int? = null,

    @ColumnInfo(name = "completed")
    val completed: Boolean = false,

    @ColumnInfo(name = "interrupted_at")
    val interruptedAt: Long? = null,

    @ColumnInfo(name = "note")
    val note: String = "",

    /** FOCUS / SHORT_BREAK / LONG_BREAK，对应 domain.PomodoroPhase.name。 */
    @ColumnInfo(name = "phase")
    val phase: String = "FOCUS",

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
)
