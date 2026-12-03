package com.buffer.timemanager.data

import androidx.room.withTransaction
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.atClock
import com.buffer.timemanager.domain.endMillis
import com.buffer.timemanager.domain.startMillis
import com.buffer.timemanager.domain.toLocalDateTime
import com.buffer.timemanager.notify.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import java.time.Duration
import java.time.LocalDate

/**
 * 唯一的数据入口。UI 只跟它打交道，不直接碰 DAO 或数据库。
 */
class BufferRepository(
    private val db: BufferDatabase,
    val settings: SettingsStore,
    private val scheduler: ReminderScheduler
) {
    private val tagDao = db.tagDao()
    private val exactDao = db.exactEventDao()
    private val fuzzyDao = db.fuzzyEventDao()
    private val logDao = db.activityLogDao()
    private val todoDao = db.todoDao()
    private val maintenanceDao = db.maintenanceDao()

    // ---------------------------------------------------------------- 查询

    val tags: Flow<List<Tag>> = tagDao.observeAll()
    val allExacts: Flow<List<ExactEvent>> = exactDao.observeAll()
    val activeFuzzies: Flow<List<FuzzyEvent>> = fuzzyDao.observeActive()
    val allFuzzies: Flow<List<FuzzyEvent>> = fuzzyDao.observeAll()
    val allLogs: Flow<List<ActivityLog>> = logDao.observeAll()
    val todos: Flow<List<Todo>> = todoDao.observeAll()

    fun exactsOn(day: LocalDate): Flow<List<ExactEvent>> =
        exactDao.observeBetween(day.startMillis(), day.endMillis())

    fun logsOn(day: LocalDate): Flow<List<ActivityLog>> =
        logDao.observeBetween(day.startMillis(), day.endMillis())

    fun logsBetween(from: LocalDate, to: LocalDate): Flow<List<ActivityLog>> =
        logDao.observeBetween(from.startMillis(), to.endMillis())

    suspend fun exactById(id: Long): ExactEvent? = exactDao.findById(id)

    suspend fun fuzzyById(id: Long): FuzzyEvent? = fuzzyDao.findById(id)

    suspend fun loadTags(): List<Tag> = tagDao.listAll()

    // ---------------------------------------------------------------- 精确日程

    suspend fun saveExact(event: ExactEvent): Long {
        val id = if (event.id == 0L) {
            exactDao.insert(event)
        } else {
            exactDao.update(event)
            event.id
        }
        exactDao.findById(id)?.let { scheduler.schedule(it) }
        return id
    }

    suspend fun deleteExact(event: ExactEvent) {
        scheduler.cancel(event.id)
        exactDao.delete(event)
    }

    /** 标记完成：写一条活动记录；重复日程顺手排下一次。 */
    suspend fun completeExact(event: ExactEvent): Long? {
        var nextId: Long? = null
        db.withTransaction {
            exactDao.setDone(event.id, true)
            logDao.insert(
                ActivityLog(
                    content = event.title,
                    durationMinutes = event.durationMinutes.toInt(),
                    tagId = event.tagId,
                    occurredAt = System.currentTimeMillis(),
                    exactEventId = event.id
                )
            )
            if (event.repeats) {
                val next = nextOccurrence(event)
                if (next != null) {
                    nextId = exactDao.insert(next)
                    exactDao.findById(nextId!!)?.let { scheduler.schedule(it) }
                }
            }
        }
        return nextId
    }

    suspend fun reopenExact(event: ExactEvent) {
        exactDao.setDone(event.id, false)
        scheduler.schedule(event.copy(done = false))
    }

    private fun nextOccurrence(event: ExactEvent): ExactEvent? {
        val start = event.startAt.toLocalDateTime()
        val end = event.endAt.toLocalDateTime()
        val nextStart = when (event.repeatRule) {
            RepeatRule.DAILY -> start.plusDays(1)
            RepeatRule.WEEKLY -> start.plusDays(7)
            RepeatRule.MONTHLY -> start.plusMonths(1)
            else -> return null
        }
        val shift = Duration.between(start, nextStart)
        return event.copy(
            id = 0L,
            startAt = nextStart.atZone(Clock.zone).toInstant().toEpochMilli(),
            endAt = end.plus(shift).atZone(Clock.zone).toInstant().toEpochMilli(),
            done = false,
            createdAt = System.currentTimeMillis()
        )
    }

    // ---------------------------------------------------------------- 模糊日程

    suspend fun saveFuzzy(event: FuzzyEvent): Long {
        val normalized = event.copy(
            earliestEpochDay = minOf(event.earliestEpochDay, event.latestEpochDay),
            latestEpochDay = maxOf(event.earliestEpochDay, event.latestEpochDay)
        )
        return if (normalized.id == 0L) {
            fuzzyDao.insert(normalized)
        } else {
            fuzzyDao.update(normalized)
            normalized.id
        }
    }

    suspend fun deleteFuzzy(event: FuzzyEvent) = fuzzyDao.delete(event)

    suspend fun completeFuzzy(event: FuzzyEvent) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            fuzzyDao.setStatus(event.id, FuzzyStatus.DONE, now)
            logDao.insert(
                ActivityLog(
                    content = "完成了：${event.title}",
                    tagId = event.tagId,
                    occurredAt = now,
                    fuzzyEventId = event.id
                )
            )
        }
    }

    /** 往后推窗口，而不是把水位清零——用户主动“缓缓”也是一种自由。 */
    suspend fun postponeFuzzy(event: FuzzyEvent, days: Long) {
        fuzzyDao.setWindow(event.id, event.earliestEpochDay + days, event.latestEpochDay + days)
        fuzzyDao.setNotifiedStage(event.id, "")
    }

    suspend fun updateFuzzyWindow(event: FuzzyEvent, earliest: Long, latest: Long) {
        fuzzyDao.setWindow(event.id, minOf(earliest, latest), maxOf(earliest, latest))
        fuzzyDao.setNotifiedStage(event.id, "")
    }

    suspend fun markFuzzyNotified(eventId: Long, stage: String) =
        fuzzyDao.setNotifiedStage(eventId, stage)

    // ---------------------------------------------------------------- 活动记录

    suspend fun addLog(log: ActivityLog): Long = logDao.insert(log)

    suspend fun updateLog(log: ActivityLog) = logDao.update(log)

    suspend fun deleteLog(log: ActivityLog) = logDao.delete(log)

    // ---------------------------------------------------------------- 待办

    suspend fun addTodo(content: String, priority: Int = 1): Long =
        todoDao.insert(Todo(content = content, priority = priority))

    suspend fun toggleTodo(todo: Todo) {
        val next = !todo.done
        todoDao.setDone(todo.id, next, if (next) System.currentTimeMillis() else null)
    }

    suspend fun deleteTodo(todo: Todo) = todoDao.delete(todo)

    // ---------------------------------------------------------------- 标签

    suspend fun addTag(name: String, color: Long) {
        tagDao.insert(Tag(name = name, color = color, sortOrder = tagDao.count()))
    }

    suspend fun updateTag(tag: Tag) = tagDao.update(tag)

    suspend fun deleteTag(tag: Tag) {
        db.withTransaction {
            maintenanceDao.detachTagFromExacts(tag.id)
            maintenanceDao.detachTagFromFuzzies(tag.id)
            maintenanceDao.detachTagFromLogs(tag.id)
            tagDao.deleteById(tag.id)
        }
    }

    // ---------------------------------------------------------------- 备份 / 清空

    suspend fun exportJson(appVersion: String): String = BackupCodec.export(
        tags = tagDao.listAll(),
        exacts = exactDao.listAll(),
        fuzzies = fuzzyDao.listAll(),
        logs = logDao.listAll(),
        todos = todoDao.listAll(),
        appVersion = appVersion
    )

    /** 覆盖式恢复：先清空再写入，整个过程在一个事务里，失败不会留下半份数据。 */
    suspend fun importJson(json: String): Result<BackupCodec.Payload> {
        val parsed = BackupCodec.parse(json)
        parsed.getOrNull()?.let { payload ->
            db.withTransaction {
                maintenanceDao.clearExacts()
                maintenanceDao.clearFuzzies()
                maintenanceDao.clearLogs()
                maintenanceDao.clearTodos()
                maintenanceDao.clearTags()
                tagDao.insertAll(payload.tags)
                exactDao.insertAll(payload.exacts)
                fuzzyDao.insertAll(payload.fuzzies)
                logDao.insertAll(payload.logs)
                todoDao.insertAll(payload.todos)
            }
            scheduler.rescheduleAll()
        }
        return parsed
    }

    suspend fun clearAllData() {
        db.withTransaction {
            maintenanceDao.clearExacts()
            maintenanceDao.clearFuzzies()
            maintenanceDao.clearLogs()
            maintenanceDao.clearTodos()
        }
        scheduler.cancelAll()
    }

    // ---------------------------------------------------------------- 首启种子

    /**
     * 只在第一次打开时塞几条示例，让用户立刻看懂「水位」是什么。
     * 之后清空数据也不会再自动灌回来（hasSeenOnboarding 已经写死为 true）。
     */
    suspend fun seedIfFirstRun() {
        if (settings.get().hasSeenOnboarding) return
        if (tagDao.count() == 0) {
            listOf(
                "工作" to 0xFF4A6FA5L,
                "生活" to 0xFF4FAE7EL,
                "健康" to 0xFFE08A47L,
                "社交" to 0xFF8E6BA8L,
                "家务" to 0xFFC4A24CL
            ).forEachIndexed { index, (name, color) ->
                tagDao.insert(Tag(name = name, color = color, sortOrder = index))
            }
        }
        val today = Clock.today().toEpochDay()
        val tagsNow = tagDao.listAll()
        fun tagId(name: String) = tagsNow.firstOrNull { it.name == name }?.id

        if (fuzzyDao.listAll().isEmpty()) {
            fuzzyDao.insertAll(
                listOf(
                    FuzzyEvent(
                        title = "洗被子",
                        note = "挑个出太阳的周末",
                        earliestEpochDay = today - 9,
                        latestEpochDay = today + 16,
                        tagId = tagId("家务")
                    ),
                    FuzzyEvent(
                        title = "换净水器滤芯",
                        note = "说明书说三到六个月",
                        earliestEpochDay = today - 2,
                        latestEpochDay = today + 40,
                        tagId = tagId("家务")
                    ),
                    FuzzyEvent(
                        title = "预约一次体检",
                        earliestEpochDay = today + 12,
                        latestEpochDay = today + 72,
                        tagId = tagId("健康")
                    )
                )
            )
        }
        if (exactDao.listAll().isEmpty()) {
            val morning = Clock.today().atClock(9, 30)
            exactDao.insertAll(
                listOf(
                    ExactEvent(
                        title = "项目周会",
                        note = "同步进度，10 分钟够了",
                        startAt = morning,
                        endAt = morning + 30 * 60_000L,
                        tagId = tagId("工作"),
                        reminderOffsetMinutes = ReminderOffset.FIFTEEN,
                        repeatRule = RepeatRule.WEEKLY
                    ),
                    ExactEvent(
                        title = "牙医复诊",
                        note = "带上次的片子",
                        startAt = Clock.today().atClock(15, 0),
                        endAt = Clock.today().atClock(15, 45),
                        tagId = tagId("健康"),
                        reminderOffsetMinutes = ReminderOffset.HOUR
                    )
                )
            )
        }
        settings.markOnboardingSeen()
    }

    suspend fun rescheduleAllReminders() = scheduler.rescheduleAll()
}
