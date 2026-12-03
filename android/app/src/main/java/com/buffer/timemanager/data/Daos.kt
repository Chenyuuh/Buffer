package com.buffer.timemanager.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<Tag>>

    @Query("SELECT * FROM tags ORDER BY sortOrder ASC, id ASC")
    suspend fun listAll(): List<Tag>

    @Query("SELECT COUNT(*) FROM tags")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tag: Tag): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tags: List<Tag>)

    @Update
    suspend fun update(tag: Tag)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ExactEventDao {
    @Query("SELECT * FROM exact_events ORDER BY startAt ASC")
    fun observeAll(): Flow<List<ExactEvent>>

    @Query(
        "SELECT * FROM exact_events WHERE startAt <= :to AND endAt >= :from " +
            "ORDER BY startAt ASC"
    )
    fun observeBetween(from: Long, to: Long): Flow<List<ExactEvent>>

    @Query("SELECT * FROM exact_events WHERE id = :id")
    suspend fun findById(id: Long): ExactEvent?

    @Query("SELECT * FROM exact_events WHERE done = 0 AND startAt >= :from ORDER BY startAt ASC")
    suspend fun upcoming(from: Long): List<ExactEvent>

    @Query("SELECT * FROM exact_events ORDER BY startAt ASC")
    suspend fun listAll(): List<ExactEvent>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: ExactEvent): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<ExactEvent>)

    @Update
    suspend fun update(event: ExactEvent)

    @Delete
    suspend fun delete(event: ExactEvent)

    @Query("UPDATE exact_events SET done = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)
}

@Dao
interface FuzzyEventDao {
    @Query("SELECT * FROM fuzzy_events ORDER BY latestEpochDay ASC")
    fun observeAll(): Flow<List<FuzzyEvent>>

    @Query(
        "SELECT * FROM fuzzy_events WHERE status = 'ACTIVE' " +
            "ORDER BY earliestEpochDay ASC, latestEpochDay ASC"
    )
    fun observeActive(): Flow<List<FuzzyEvent>>

    @Query(
        "SELECT * FROM fuzzy_events WHERE status = 'ACTIVE' AND latestEpochDay >= :minEpochDay " +
            "ORDER BY latestEpochDay ASC"
    )
    suspend fun activeFrom(minEpochDay: Long): List<FuzzyEvent>

    @Query("SELECT * FROM fuzzy_events WHERE id = :id")
    suspend fun findById(id: Long): FuzzyEvent?

    @Query("SELECT * FROM fuzzy_events ORDER BY earliestEpochDay ASC")
    suspend fun listAll(): List<FuzzyEvent>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: FuzzyEvent): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<FuzzyEvent>)

    @Update
    suspend fun update(event: FuzzyEvent)

    @Delete
    suspend fun delete(event: FuzzyEvent)

    @Query("UPDATE fuzzy_events SET status = :status, completedAt = :completedAt WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, completedAt: Long?)

    @Query(
        "UPDATE fuzzy_events SET earliestEpochDay = :earliest, latestEpochDay = :latest, " +
            "manualProgress = NULL WHERE id = :id"
    )
    suspend fun setWindow(id: Long, earliest: Long, latest: Long)

    /** 手动紧迫度；传 null 回到「跟随时间」。改窗口时由 [setWindow] 自动清空。 */
    @Query("UPDATE fuzzy_events SET manualProgress = :value WHERE id = :id")
    suspend fun setManualProgress(id: Long, value: Float?)

    @Query("UPDATE fuzzy_events SET notifiedStage = :stage WHERE id = :id")
    suspend fun setNotifiedStage(id: Long, stage: String)
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM activity_logs ORDER BY occurredAt DESC")
    fun observeAll(): Flow<List<ActivityLog>>

    @Query(
        "SELECT * FROM activity_logs WHERE occurredAt BETWEEN :from AND :to " +
            "ORDER BY occurredAt DESC"
    )
    fun observeBetween(from: Long, to: Long): Flow<List<ActivityLog>>

    @Query("SELECT * FROM activity_logs ORDER BY occurredAt DESC")
    suspend fun listAll(): List<ActivityLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ActivityLog): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<ActivityLog>)

    @Update
    suspend fun update(log: ActivityLog)

    @Delete
    suspend fun delete(log: ActivityLog)
}

@Dao
interface TodoDao {
    @Query("SELECT * FROM todos ORDER BY done ASC, priority DESC, createdAt DESC")
    fun observeAll(): Flow<List<Todo>>

    @Query("SELECT * FROM todos ORDER BY createdAt DESC")
    suspend fun listAll(): List<Todo>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(todo: Todo): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(todos: List<Todo>)

    @Delete
    suspend fun delete(todo: Todo)

    @Query("UPDATE todos SET done = :done, doneAt = :doneAt WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean, doneAt: Long?)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<Habit>>

    @Query("SELECT * FROM habit_checkins ORDER BY epochDay ASC")
    fun observeCheckIns(): Flow<List<HabitCheckIn>>

    @Query("SELECT * FROM habits ORDER BY createdAt ASC, id ASC")
    suspend fun listAll(): List<Habit>

    @Query("SELECT * FROM habit_checkins ORDER BY epochDay ASC")
    suspend fun listCheckIns(): List<HabitCheckIn>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(habit: Habit): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(habits: List<Habit>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCheckIns(checkIns: List<HabitCheckIn>)

    @Update
    suspend fun update(habit: Habit)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCheckIn(checkIn: HabitCheckIn)

    @Query("DELETE FROM habit_checkins WHERE habitId = :habitId")
    suspend fun deleteCheckIns(habitId: Long)

    @Query("DELETE FROM habit_checkins WHERE habitId = :habitId AND epochDay = :epochDay")
    suspend fun deleteCheckIn(habitId: Long, epochDay: Long)

    @Query("DELETE FROM habits WHERE id = :habitId")
    suspend fun deleteById(habitId: Long)
}
