package com.buffer.timemanager.data

import com.buffer.timemanager.data.entity.PomodoroSession
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * 备份格式。
 *
 * ★ 版本演进规则：
 * - [SCHEMA_VERSION] 只在“结构不兼容”时 +1；新增可选字段不需要加版本号。
 * - 导入时按 version 分支处理，并允许“旧格式缺字段”，缺字段走默认值。
 * - 永远不要删除已有的字段名，只追加。
 */
object BackupCodec {

    const val FORMAT = "buffer-backup"
    const val SCHEMA_VERSION = 1

    data class Payload(
        val schemaVersion: Int,
        val exportedAt: Long,
        val tags: List<Tag>,
        val exacts: List<ExactEvent>,
        val fuzzies: List<FuzzyEvent>,
        val logs: List<ActivityLog>,
        val todos: List<Todo>,
        /** v3.8.0 起导出番茄钟会话；旧备份没有该数组时为空。 */
        val pomodoros: List<PomodoroSession> = emptyList(),
        /** 5.0.0 起导出习惯与打卡；旧备份没有这两个数组时为空。 */
        val habits: List<Habit> = emptyList(),
        val checkIns: List<HabitCheckIn> = emptyList()
    ) {
        val totalCount: Int
            get() = tags.size + exacts.size + fuzzies.size + logs.size + todos.size +
                pomodoros.size + habits.size + checkIns.size
    }

    fun export(
        tags: List<Tag>,
        exacts: List<ExactEvent>,
        fuzzies: List<FuzzyEvent>,
        logs: List<ActivityLog>,
        todos: List<Todo>,
        pomodoros: List<PomodoroSession> = emptyList(),
        habits: List<Habit> = emptyList(),
        checkIns: List<HabitCheckIn> = emptyList(),
        appVersion: String
    ): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("appVersion", appVersion)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("exportedAtText", Instant.now().toString())

        root.put("tags", JSONArray(tags.map { it.toJson() }))
        root.put("exactEvents", JSONArray(exacts.map { it.toJson() }))
        root.put("fuzzyEvents", JSONArray(fuzzies.map { it.toJson() }))
        root.put("activityLogs", JSONArray(logs.map { it.toJson() }))
        root.put("todos", JSONArray(todos.map { it.toJson() }))
        root.put("pomodoroSessions", JSONArray(pomodoros.map { it.toJson() }))
        root.put("habits", JSONArray(habits.map { it.toJson() }))
        root.put("habitCheckIns", JSONArray(checkIns.map { it.toJson() }))
        return root.toString(2)
    }

    /** 解析失败返回 failure，调用方据此提示，绝不因一份坏文件崩掉。 */
    fun parse(json: String): Result<Payload> = runCatching {
        val root = JSONObject(json)
        val format = root.optString("format", FORMAT)
        require(format == FORMAT) { "不是缓冲的备份文件" }
        val schemaVersion = root.optInt("schemaVersion", 1)
        require(schemaVersion <= SCHEMA_VERSION) {
            "备份来自更新的版本（schema $schemaVersion），请先升级 App"
        }

        Payload(
            schemaVersion = schemaVersion,
            exportedAt = root.optLong("exportedAt", 0L),
            tags = root.array("tags").mapObjects(::tagFrom),
            exacts = root.array("exactEvents").mapObjects(::exactFrom),
            fuzzies = root.array("fuzzyEvents").mapObjects(::fuzzyFrom),
            logs = root.array("activityLogs").mapObjects(::logFrom),
            todos = root.array("todos").mapObjects(::todoFrom),
            pomodoros = root.array("pomodoroSessions").mapObjects(::pomodoroFrom),
            habits = root.array("habits").mapObjects(::habitFrom),
            checkIns = root.array("habitCheckIns").mapObjects(::habitCheckInFrom)
        )
    }

    // ------------------------------------------------------------------ 序列化

    private fun Tag.toJson() = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("color", color)
        put("sortOrder", sortOrder)
    }

    private fun ExactEvent.toJson() = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("note", note)
        put("startAt", startAt)
        put("endAt", endAt)
        put("tagId", tagId ?: JSONObject.NULL)
        put("reminderOffsetMinutes", reminderOffsetMinutes)
        put("repeatRule", repeatRule)
        put("done", done)
        put("createdAt", createdAt)
    }

    private fun FuzzyEvent.toJson() = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("note", note)
        put("earliestEpochDay", earliestEpochDay)
        put("latestEpochDay", latestEpochDay)
        put("tagId", tagId ?: JSONObject.NULL)
        put("status", status)
        put("createdAt", createdAt)
        put("completedAt", completedAt ?: JSONObject.NULL)
        put("notifiedStage", notifiedStage)
        // null 表示跟随时间，旧版本没有这个字段；导出时省略，保持旧格式可读
        if (manualProgress != null) put("manualProgress", manualProgress)
    }

    private fun Habit.toJson() = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("emoji", emoji)
        put("color", color)
        put("dailyGoal", dailyGoal)
        put("unit", unit)
        put("createdAt", createdAt)
        put("archived", archived)
    }

    private fun HabitCheckIn.toJson() = JSONObject().apply {
        put("habitId", habitId)
        put("epochDay", epochDay)
        put("count", count)
        put("updatedAt", updatedAt)
    }

    private fun ActivityLog.toJson() = JSONObject().apply {
        put("id", id)
        put("content", content)
        put("durationMinutes", durationMinutes)
        put("tagId", tagId ?: JSONObject.NULL)
        put("occurredAt", occurredAt)
        put("exactEventId", exactEventId ?: JSONObject.NULL)
        put("fuzzyEventId", fuzzyEventId ?: JSONObject.NULL)
        // 4.0.8 起有备注；空串时也照写，老版本读到未知键会忽略
        put("note", note)
    }

    private fun PomodoroSession.toJson() = JSONObject().apply {
        put("id", id)
        put("scheduleId", scheduleId ?: JSONObject.NULL)
        put("startTime", startTime)
        put("plannedDuration", plannedDuration)
        put("actualDuration", actualDuration ?: JSONObject.NULL)
        put("completed", completed)
        put("interruptedAt", interruptedAt ?: JSONObject.NULL)
        put("note", note)
        put("phase", phase)
        put("createdAt", createdAt)
    }

    private fun Todo.toJson() = JSONObject().apply {
        put("id", id)
        put("content", content)
        put("done", done)
        put("priority", priority)
        put("createdAt", createdAt)
        put("doneAt", doneAt ?: JSONObject.NULL)
    }

    // ------------------------------------------------------------------ 反序列化

    private fun tagFrom(o: JSONObject) = Tag(
        id = o.optLong("id", 0L),
        name = o.optString("name", "未命名"),
        color = o.optLong("color", 0xFF9AA09DL),
        sortOrder = o.optInt("sortOrder", 0)
    )

    private fun exactFrom(o: JSONObject) = ExactEvent(
        id = o.optLong("id", 0L),
        title = o.optString("title", "未命名日程"),
        note = o.optString("note", ""),
        startAt = o.optLong("startAt", 0L),
        endAt = o.optLong("endAt", 0L),
        tagId = o.optNullableLong("tagId"),
        reminderOffsetMinutes = o.optInt("reminderOffsetMinutes", 10),
        repeatRule = o.optString("repeatRule", RepeatRule.NONE),
        done = o.optBoolean("done", false),
        createdAt = o.optLong("createdAt", System.currentTimeMillis())
    )

    private fun habitFrom(o: JSONObject) = Habit(
        id = o.optLong("id", 0L),
        name = o.optString("name", "未命名习惯"),
        emoji = o.optString("emoji", "🌱"),
        color = o.optLong("color", 0xFF4FAE7EL),
        dailyGoal = o.optInt("dailyGoal", 1).coerceAtLeast(1),
        unit = o.optString("unit", "次"),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        archived = o.optBoolean("archived", false)
    )

    private fun habitCheckInFrom(o: JSONObject) = HabitCheckIn(
        habitId = o.optLong("habitId", 0L),
        epochDay = o.optLong("epochDay", 0L),
        count = o.optInt("count", 1).coerceAtLeast(1),
        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
    )

    private fun fuzzyFrom(o: JSONObject) = FuzzyEvent(
        id = o.optLong("id", 0L),
        title = o.optString("title", "未命名事项"),
        note = o.optString("note", ""),
        earliestEpochDay = o.optLong("earliestEpochDay", 0L),
        latestEpochDay = o.optLong("latestEpochDay", 0L),
        tagId = o.optNullableLong("tagId"),
        status = o.optString("status", FuzzyStatus.ACTIVE),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        completedAt = o.optNullableLong("completedAt"),
        notifiedStage = o.optString("notifiedStage", ""),
        manualProgress = o.optNullableFloat("manualProgress")?.coerceIn(0f, 1f)
    )

    private fun logFrom(o: JSONObject) = ActivityLog(
        id = o.optLong("id", 0L),
        content = o.optString("content", ""),
        durationMinutes = o.optInt("durationMinutes", 0),
        tagId = o.optNullableLong("tagId"),
        occurredAt = o.optLong("occurredAt", System.currentTimeMillis()),
        exactEventId = o.optNullableLong("exactEventId"),
        fuzzyEventId = o.optNullableLong("fuzzyEventId"),
        note = o.optString("note", "")
    )

    private fun pomodoroFrom(o: JSONObject) = PomodoroSession(
        id = o.optLong("id", 0L),
        scheduleId = o.optNullableLong("scheduleId"),
        startTime = o.optLong("startTime", 0L),
        plannedDuration = o.optInt("plannedDuration", 25),
        actualDuration = o.optNullableInt("actualDuration"),
        completed = o.optBoolean("completed", false),
        interruptedAt = o.optNullableLong("interruptedAt"),
        note = o.optString("note", ""),
        phase = o.optString("phase", "FOCUS"),
        createdAt = o.optLong("createdAt", 0L)
    )

    private fun todoFrom(o: JSONObject) = Todo(
        id = o.optLong("id", 0L),
        content = o.optString("content", ""),
        done = o.optBoolean("done", false),
        priority = o.optInt("priority", 1),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        doneAt = o.optNullableLong("doneAt")
    )

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)

    private fun JSONObject.optNullableFloat(key: String): Float? =
        if (!has(key) || isNull(key)) null else optDouble(key).toFloat()

    private fun JSONObject.array(key: String): JSONArray =
        if (has(key) && !isNull(key)) optJSONArray(key) ?: JSONArray() else JSONArray()

    private fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> {
        val out = ArrayList<T>(length())
        for (i in 0 until length()) {
            val item = optJSONObject(i) ?: continue
            out.add(transform(item))
        }
        return out
    }
}
