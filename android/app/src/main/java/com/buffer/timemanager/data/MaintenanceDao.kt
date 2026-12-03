package com.buffer.timemanager.data

import androidx.room.Dao
import androidx.room.Query

/**
 * 维护类操作：清空数据、解除标签引用。
 * 单独放一个 DAO，避免主 DAO 混进一次性逻辑。
 */
@Dao
interface MaintenanceDao {
    @Query("DELETE FROM exact_events")
    suspend fun clearExacts()

    @Query("DELETE FROM fuzzy_events")
    suspend fun clearFuzzies()

    @Query("DELETE FROM activity_logs")
    suspend fun clearLogs()

    @Query("DELETE FROM todos")
    suspend fun clearTodos()

    @Query("DELETE FROM tags")
    suspend fun clearTags()

    @Query("DELETE FROM pomodoro_sessions")
    suspend fun clearPomodoros()

    @Query("DELETE FROM habits")
    suspend fun clearHabits()

    @Query("DELETE FROM habit_checkins")
    suspend fun clearHabitCheckIns()

    @Query("UPDATE exact_events SET tagId = NULL WHERE tagId = :tagId")
    suspend fun detachTagFromExacts(tagId: Long)

    @Query("UPDATE fuzzy_events SET tagId = NULL WHERE tagId = :tagId")
    suspend fun detachTagFromFuzzies(tagId: Long)

    @Query("UPDATE activity_logs SET tagId = NULL WHERE tagId = :tagId")
    suspend fun detachTagFromLogs(tagId: Long)
}
