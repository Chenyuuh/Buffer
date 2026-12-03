package com.buffer.timemanager.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.buffer.timemanager.data.entity.PomodoroSession
import kotlinx.coroutines.flow.Flow

/**
 * 番茄钟会话表。
 *
 * 写操作刻意只用「窄更新」（complete / interrupt）：会话一旦开始，
 * 只有完成或中断两个结局，不需要整行 update，也就不会把计划时长改坏。
 */
@Dao
interface PomodoroDao {

    @Query("SELECT * FROM pomodoro_sessions ORDER BY start_time DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<PomodoroSession>>

    @Query(
        "SELECT * FROM pomodoro_sessions WHERE start_time BETWEEN :from AND :to " +
            "ORDER BY start_time DESC"
    )
    fun observeBetween(from: Long, to: Long): Flow<List<PomodoroSession>>

    /** 唯一一条「还没结束」的会话：进程被杀后恢复计时用。 */
    @Query("SELECT * FROM pomodoro_sessions WHERE completed = 0 ORDER BY start_time DESC LIMIT 1")
    suspend fun active(): PomodoroSession?

    @Query("SELECT * FROM pomodoro_sessions ORDER BY start_time ASC")
    suspend fun listAll(): List<PomodoroSession>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: PomodoroSession): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<PomodoroSession>)

    @Query("UPDATE pomodoro_sessions SET completed = 1, actual_duration = :minutes WHERE id = :id")
    suspend fun complete(id: Long, minutes: Int)

    @Query("UPDATE pomodoro_sessions SET completed = 0, interrupted_at = :at WHERE id = :id")
    suspend fun interrupt(id: Long, at: Long)

    @Query(
        "SELECT COUNT(*) FROM pomodoro_sessions WHERE phase = 'FOCUS' AND completed = 1 " +
            "AND start_time BETWEEN :from AND :to"
    )
    suspend fun focusCount(from: Long, to: Long): Int

    @Query(
        "SELECT COALESCE(SUM(actual_duration), 0) FROM pomodoro_sessions " +
            "WHERE phase = 'FOCUS' AND completed = 1 AND start_time BETWEEN :from AND :to"
    )
    suspend fun focusMinutes(from: Long, to: Long): Int
}
