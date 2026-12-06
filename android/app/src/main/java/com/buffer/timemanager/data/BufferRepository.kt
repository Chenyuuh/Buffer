package com.buffer.timemanager.data

import androidx.room.withTransaction
import com.buffer.timemanager.data.entity.PomodoroSession
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.atClock
import com.buffer.timemanager.domain.endMillis
import com.buffer.timemanager.domain.startMillis
import com.buffer.timemanager.domain.toLocalDateTime
import com.buffer.timemanager.notify.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.Duration
import java.time.LocalDate

/** 番茄钟今日战绩。只统计 FOCUS 阶段且已完成的会话。 */
data class PomodoroStats(val count: Int = 0, val minutes: Int = 0)

/** 专注结束后写的记录前缀；同一个日程确实可以专注很多次，整理时不合并这类记录。 */
private const val POMODORO_LOG_PREFIX = "专注 "

/**
 * 唯一的数据入口。UI 只跟它打交道，不直接碰 DAO 或数据库。
 */
class BufferRepository(
    private val db: BufferDatabase,
    val settings: SettingsStore,
    private val scheduler: ReminderScheduler,
    /**
     * 写库成功后的旁路通知（目前只用来刷新桌面小组件）。
     *
     * 默认空实现：单元测试和任何旧调用点都不用关心它；
     * 由 AppContainer 注入真正的刷新动作。
     */
    private val onDataChanged: suspend () -> Unit = {},
) {
    private val tagDao = db.tagDao()
    private val exactDao = db.exactEventDao()
    private val fuzzyDao = db.fuzzyEventDao()
    private val logDao = db.activityLogDao()
    private val todoDao = db.todoDao()
    private val maintenanceDao = db.maintenanceDao()
    private val pomodoroDao = db.pomodoroDao()
    private val habitDao = db.habitDao()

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

    // ---------------------------------------------------------------- 习惯

    val habits: Flow<List<Habit>> = habitDao.observeAll()
    val habitCheckIns: Flow<List<HabitCheckIn>> = habitDao.observeCheckIns()

    suspend fun saveHabit(habit: Habit): Long {
        val id = if (habit.id == 0L) {
            habitDao.insert(habit)
        } else {
            habitDao.update(habit)
            habit.id
        }
        notifyDataChanged()
        return id
    }

    /** 删习惯连打卡一起删：热力图和统计都不该再看见它。 */
    suspend fun deleteHabit(habit: Habit) {
        habitDao.deleteCheckIns(habit.id)
        habitDao.deleteById(habit.id)
        notifyDataChanged()
    }

    /**
     * 点一下打卡：没到目标就 +1，到了目标再点一次清零（撤销）。
     *
     * 返回新值，调用方可以直接用它播「满格」的那一下动效。
     */
    suspend fun toggleHabitCheck(habit: Habit, epochDay: Long, current: Int): Int {
        val next = if (current >= habit.dailyGoal) 0 else current + 1
        if (next == 0) {
            habitDao.deleteCheckIn(habit.id, epochDay)
        } else {
            habitDao.upsertCheckIn(HabitCheckIn(habitId = habit.id, epochDay = epochDay, count = next))
        }
        notifyDataChanged()
        return next
    }

    // ---------------------------------------------------------------- 精确日程

    /**
     * 通知外部「数据变了」（桌面小组件重建）。
     *
     * 刷新失败只吞掉：写库已经成功，不能因为桌面上那张卡片画不出来就让保存失败。
     */
    private suspend fun notifyDataChanged() {
        runCatching { onDataChanged() }
    }

    suspend fun saveExact(event: ExactEvent): Long {
        val id = if (event.id == 0L) {
            exactDao.insert(event)
        } else {
            exactDao.update(event)
            event.id
        }
        exactDao.findById(id)?.let { scheduler.schedule(it) }
        notifyDataChanged()
        return id
    }

    /** 一句话确认后整批写入，失败时可安全重试。提醒只在事务提交后安排。 */
    suspend fun addQuickEvents(exacts: List<ExactEvent>, fuzzies: List<FuzzyEvent>): Pair<List<Long>, List<Long>> {
        val (exactIds, fuzzyIds) = db.withTransaction {
            exacts.map { exactDao.insert(it) } to fuzzies.map { fuzzyDao.insert(it) }
        }
        exacts.zip(exactIds).forEach { (event, id) -> runCatching { scheduler.schedule(event.copy(id = id)) } }
        notifyDataChanged()
        return exactIds to fuzzyIds
    }

    suspend fun deleteExact(event: ExactEvent) {
        scheduler.cancel(event.id)
        exactDao.delete(event)
        notifyDataChanged()
    }

    /**
     * 标记完成：写一条活动记录；重复日程顺手排下一次。
     *
     * 以库里那一行为准：调用方可能拿着「打开弹窗那一刻」的快照，
     * 期间用户改过的分类只在[event]上，所以标签取调用方给的最新值并回写。
     */
    suspend fun completeExact(event: ExactEvent): Long? {
        var nextId: Long? = null
        db.withTransaction {
            val stored = exactDao.findById(event.id) ?: return@withTransaction
            // 只有标签允许被这次完成覆盖，其余字段一律用库里已保存的
            val current = if (stored.tagId != event.tagId) {
                stored.copy(tagId = event.tagId).also { exactDao.update(it) }
            } else {
                stored
            }
            if (stored.done) return@withTransaction
            exactDao.setDone(current.id, true)
            logDao.insert(
                ActivityLog(
                    content = current.title,
                    durationMinutes = current.durationMinutes.toInt(),
                    tagId = current.tagId,
                    // 记在日程原本的开始时间上：几点的事就落在几点。
                    // 4.0.7 及以前写的是「点完成的时间」，晚一点儿点完成周历就整个错位。
                    occurredAt = current.startAt,
                    exactEventId = current.id
                )
            )
            if (current.repeats) {
                val next = nextOccurrence(current)
                if (next != null) {
                    nextId = exactDao.insert(next)
                    exactDao.findById(nextId!!)?.let { scheduler.schedule(it) }
                }
            }
        }
        notifyDataChanged()
        return nextId
    }

    suspend fun reopenExact(event: ExactEvent) {
        exactDao.setDone(event.id, false)
        scheduler.schedule(event.copy(done = false))
    }

    private fun nextOccurrence(event: ExactEvent): ExactEvent? {
        val start = event.startAt.toLocalDateTime()
        val end = event.endAt.toLocalDateTime()
        val nextStart = when {
            event.repeatRule == RepeatRule.DAILY -> start.plusDays(1)
            event.repeatRule == RepeatRule.WEEKDAYS -> nextMatchingDate(
                start,
                (1..5).map { java.time.DayOfWeek.of(it) }.toSet(),
            )
            RepeatRule.isWeeklyDays(event.repeatRule) -> nextMatchingDate(
                start,
                RepeatRule.daysOf(event.repeatRule).map { java.time.DayOfWeek.of(it) }.toSet(),
            )
            event.repeatRule == RepeatRule.WEEKLY -> start.plusDays(7)
            event.repeatRule == RepeatRule.MONTHLY -> start.plusMonths(1)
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

    /** 下一次落在这些星期几上的同一时刻。 */
    private fun nextMatchingDate(
        from: java.time.LocalDateTime,
        days: Set<java.time.DayOfWeek>,
    ): java.time.LocalDateTime {
        if (days.isEmpty()) return from.plusWeeks(1)
        var date = from.toLocalDate().plusDays(1)
        while (date.dayOfWeek !in days) date = date.plusDays(1)
        return date.atTime(from.toLocalTime())
    }

    // ---------------------------------------------------------------- 模糊日程

    suspend fun saveFuzzy(event: FuzzyEvent): Long {
        val normalized = event.copy(
            earliestEpochDay = minOf(event.earliestEpochDay, event.latestEpochDay),
            latestEpochDay = maxOf(event.earliestEpochDay, event.latestEpochDay)
        )
        val id = if (normalized.id == 0L) {
            fuzzyDao.insert(normalized)
        } else {
            val existing = fuzzyDao.findById(normalized.id)
            val windowMoved = existing != null && (
                existing.earliestEpochDay != normalized.earliestEpochDay ||
                    existing.latestEpochDay != normalized.latestEpochDay
                )
            val toWrite = when {
                // 编辑器改了「最早/最晚」→ 手动紧迫度作废，否则水位与日期自相矛盾
                windowMoved -> normalized.copy(manualProgress = null)
                // 编辑器不带这个字段（null）且窗口没动 → 保留原来的手动紧迫度
                existing != null && normalized.manualProgress == null ->
                    normalized.copy(manualProgress = existing.manualProgress)
                else -> normalized
            }
            fuzzyDao.update(toWrite)
            normalized.id
        }
        notifyDataChanged()
        return id
    }

    suspend fun deleteFuzzy(event: FuzzyEvent) = fuzzyDao.delete(event)

    /**
     * 缓冲事项标记完成：置 DONE 并写一条记录，返回该记录的 id。
     *
     * 返回 id 是为了让紧接着弹出的「补时长」弹窗去改这一条，
     * 而不是再插一条 —— 以前一次完成会在记录页留下两条。
     */
    suspend fun completeFuzzy(event: FuzzyEvent): Long? {
        var logId: Long? = null
        db.withTransaction {
            val stored = fuzzyDao.findById(event.id) ?: return@withTransaction
            // 同 completeExact：标签以调用方最新选择的为准
            val current = if (stored.tagId != event.tagId) {
                stored.copy(tagId = event.tagId).also { fuzzyDao.update(it) }
            } else {
                stored
            }
            if (stored.status == FuzzyStatus.DONE) return@withTransaction
            val now = System.currentTimeMillis()
            fuzzyDao.setStatus(current.id, FuzzyStatus.DONE, now)
            logId = logDao.insert(
                ActivityLog(
                    content = "完成了：${current.title}",
                    tagId = current.tagId,
                    occurredAt = now,
                    fuzzyEventId = current.id
                )
            )
        }
        notifyDataChanged()
        return logId
    }

    /** 往后推窗口，而不是把水位清零——用户主动“缓缓”也是一种自由。 */
    suspend fun postponeFuzzy(event: FuzzyEvent, days: Long) {
        fuzzyDao.setWindow(event.id, event.earliestEpochDay + days, event.latestEpochDay + days)
        fuzzyDao.setNotifiedStage(event.id, "")
    }

    /** 改窗口（时间）。DAO 会同时把 manualProgress 置 NULL：时间一变，手动紧迫度就作废。 */
    suspend fun updateFuzzyWindow(event: FuzzyEvent, earliest: Long, latest: Long) {
        fuzzyDao.setWindow(event.id, minOf(earliest, latest), maxOf(earliest, latest))
        fuzzyDao.setNotifiedStage(event.id, "")
        notifyDataChanged()
    }

    /**
     * 只改「紧迫度」，不动最早/最晚日期。
     * value = null 表示回到跟随时间（撤下手动旋钮）。
     */
    suspend fun setFuzzyManualProgress(eventId: Long, value: Float?) {
        fuzzyDao.setManualProgress(eventId, value?.coerceIn(0f, 1f))
        notifyDataChanged()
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

    /** 新建标签，返回新行的 id —— 「记一笔」里要立刻把新标签选中。 */
    suspend fun addTag(name: String, color: Long): Long =
        tagDao.insert(Tag(name = name, color = color, sortOrder = tagDao.count()))

    /** 新建标签并自动取下一个调色板颜色（[TagPalette] 顺序循环）。 */
    suspend fun addTagWithNextColor(name: String): Long =
        addTag(name, TagPalette.colorFor(tagDao.count()))

    suspend fun updateTag(tag: Tag) = tagDao.update(tag)

    suspend fun deleteTag(tag: Tag) {
        db.withTransaction {
            maintenanceDao.detachTagFromExacts(tag.id)
            maintenanceDao.detachTagFromFuzzies(tag.id)
            maintenanceDao.detachTagFromLogs(tag.id)
            tagDao.deleteById(tag.id)
        }
    }

    // ---------------------------------------------------------------- 番茄钟（v2.1.0）

    /** 最近 50 条会话，倒序。 */
    fun observePomodoroSessions(): Flow<List<PomodoroSession>> = pomodoroDao.observeRecent()

    /** 还没结束的那一条：进程被杀后用来恢复计时。 */
    suspend fun activeSession(): PomodoroSession? = pomodoroDao.active()

    /**
     * 开始一段会话，返回行 id。
     *
     * 只 insert、不 update：计划时长在开始时定死，之后中断/完成都只改状态列。
     */
    suspend fun startPomodoro(
        scheduleId: Long? = null,
        minutes: Int = 25,
        phase: String = "FOCUS"
    ): Long = pomodoroDao.insert(
        PomodoroSession(
            scheduleId = scheduleId,
            startTime = Clock.nowMillis(),
            plannedDuration = minutes.coerceIn(1, 180),
            phase = phase
        )
    )

    suspend fun completePomodoro(id: Long, minutes: Int) =
        pomodoroDao.complete(id, minutes.coerceIn(0, 180))

    suspend fun interruptPomodoro(id: Long) =
        pomodoroDao.interrupt(id, Clock.nowMillis())

    /**
     * 今日番茄数 / 专注分钟。
     *
     * 走 [PomodoroDao.observeBetween] 而不是一次性的 aggregate 查询：
     * 每完成一场，Room 的 invalidation 会把新值推给界面，统计卡不用手动刷新。
     */
    fun todayPomodoroStats(): Flow<PomodoroStats> = flow {
        val day = Clock.today()
        emitAll(
            pomodoroDao.observeBetween(day.startMillis(), day.endMillis()).map { rows ->
                val focus = rows.filter { it.phase == "FOCUS" && it.completed }
                PomodoroStats(
                    count = focus.size,
                    minutes = focus.sumOf { it.actualDuration ?: it.plannedDuration }
                )
            }
        )
    }

    // ---------------------------------------------------------------- 记录整理

    /**
     * 一次「整理记录」的完整计划：先算清楚再执行。
     *
     * 这样弹窗里能先把数量摆给用户看，也不会出现「一边扫一边改、
     * 刚补好的行又被下一轮算进去」。
     */
    data class LogCleanupPlan(
        /** 合并之后保留的那一行（分类、时长已经并好） */
        val keep: List<ActivityLog> = emptyList(),
        /** 被合并掉的行 id */
        val dropIds: List<Long> = emptyList(),
        /** 记录 id → 从关联日程补回来的分类 */
        val fillTags: Map<Long, Long> = emptyMap(),
    ) {
        val mergeRows: Int get() = dropIds.size
        val fillCount: Int get() = fillTags.size
        val isEmpty: Boolean get() = mergeRows == 0 && fillCount == 0
    }

    /**
     * 扫描历史遗留问题，只算不改：
     * 1. 同一条日程下标题相同的重复记录 —— 旧版「编辑变成新增」和「完成写两条」留下的；
     * 2. 关联日程已经有分类、记录自己却没有分类的条目。
     *
     * 手记（没挂日程的）一律不碰；「专注 N 分钟」也不合并 ——
     * 同一个日程确实可以专注很多次。真正写入见 [applyLogCleanup]。
     */
    suspend fun logCleanupPlan(): LogCleanupPlan {
        val logs = logDao.listAll()
        val exactTags = exactDao.listAll().associate { it.id to it.tagId }
        val fuzzyTags = fuzzyDao.listAll().associate { it.id to it.tagId }

        fun tagOfLinkedEvent(log: ActivityLog): Long? =
            log.exactEventId?.let { exactTags[it] } ?: log.fuzzyEventId?.let { fuzzyTags[it] }

        val keep = mutableListOf<ActivityLog>()
        val dropIds = mutableListOf<Long>()

        logs.asSequence()
            .filter { it.exactEventId != null || it.fuzzyEventId != null }
            .filterNot { it.content.startsWith(POMODORO_LOG_PREFIX) }
            .groupBy { Triple(it.content, it.exactEventId, it.fuzzyEventId) }
            .values
            .filter { it.size > 1 }
            .forEach { group ->
                val ordered = group.sortedBy { it.occurredAt }
                keep += ordered.first().copy(
                    // 分类取最后一次修改的结果；一次都没设过才回落到关联日程
                    tagId = ordered.lastOrNull { it.tagId != null }?.tagId
                        ?: tagOfLinkedEvent(ordered.first()),
                    // 时长取最后一次填写的结果（先写 0 分钟、再补成 30 的那种）
                    durationMinutes = ordered.last().durationMinutes,
                )
                dropIds += ordered.drop(1).map { it.id }
            }

        // 合并之后还活着的行才需要补分类
        val mergedIds = keep.mapTo(HashSet()) { it.id }
        val fillTags = logs.asSequence()
            .filterNot { it.id in dropIds }
            .filterNot { it.id in mergedIds }
            .mapNotNull { log ->
                if (log.tagId != null) return@mapNotNull null
                val tagId = tagOfLinkedEvent(log) ?: return@mapNotNull null
                log.id to tagId
            }
            .toMap()

        return LogCleanupPlan(keep, dropIds, fillTags)
    }

    /** 执行 [logCleanupPlan] 算出来的结果；整批一个事务，失败不会只改一半。 */
    suspend fun applyLogCleanup(plan: LogCleanupPlan) {
        if (plan.isEmpty) return
        db.withTransaction {
            val byId = logDao.listAll().associateBy { it.id }
            plan.keep.forEach { merged -> byId[merged.id]?.let { logDao.update(merged) } }
            plan.dropIds.forEach { id -> byId[id]?.let { logDao.delete(it) } }
            plan.fillTags.forEach { (logId, tagId) ->
                byId[logId]?.let { logDao.update(it.copy(tagId = tagId)) }
            }
        }
        notifyDataChanged()
    }

    // ---------------------------------------------------------------- 备份 / 清空

    suspend fun exportJson(appVersion: String): String = BackupCodec.export(
        tags = tagDao.listAll(),
        exacts = exactDao.listAll(),
        fuzzies = fuzzyDao.listAll(),
        logs = logDao.listAll(),
        todos = todoDao.listAll(),
        pomodoros = pomodoroDao.listAll(),
        habits = habitDao.listAll(),
        checkIns = habitDao.listCheckIns(),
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
                maintenanceDao.clearPomodoros()
                maintenanceDao.clearHabitCheckIns()
                maintenanceDao.clearHabits()
                tagDao.insertAll(payload.tags)
                exactDao.insertAll(payload.exacts)
                fuzzyDao.insertAll(payload.fuzzies)
                logDao.insertAll(payload.logs)
                todoDao.insertAll(payload.todos)
                // 旧备份没有番茄钟数组时是空表；有就恢复
                pomodoroDao.insertAll(payload.pomodoros)
                // 旧备份没有习惯数组：空表就是没有习惯，不需要迁移
                habitDao.insertAll(payload.habits)
                habitDao.insertCheckIns(payload.checkIns)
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
            maintenanceDao.clearTags()
            // 番茄钟记录也是用户数据，清空必须一起清（之前漏了这张表）
            maintenanceDao.clearPomodoros()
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
            // 种子标签的颜色就是 [TagPalette] 本身：以后「新建标签」挑色从同一份表里循环
            listOf("工作", "生活", "健康", "社交", "家务").forEachIndexed { index, name ->
                tagDao.insert(Tag(name = name, color = TagPalette.colorFor(index), sortOrder = index))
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
