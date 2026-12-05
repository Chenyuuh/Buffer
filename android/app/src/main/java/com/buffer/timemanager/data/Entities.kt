package com.buffer.timemanager.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Duration

// 表结构设计原则：
// 1. 所有时间都用 Long 存：精确日程存毫秒时间戳，模糊日程存 epochDay（天数）。
//    不引入 TypeConverter，跨进程/跨版本/备份 JSON 都最稳。
// 2. 字段永远只加不减。新增字段必须带默认值，这样 Room 的自动迁移才能成立。
// 3. tagId 用 SET_NULL 外键：删标签不该把日程一起删掉。

@Entity(tableName = "tags")
data class Tag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val color: Long,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "exact_events",
    foreignKeys = [
        ForeignKey(
            entity = Tag::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("tagId"), Index("startAt")]
)
data class ExactEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val note: String = "",
    val startAt: Long,
    val endAt: Long,
    val tagId: Long? = null,
    /** -1 表示不提醒；0 表示准时提醒；其余为提前的分钟数。 */
    val reminderOffsetMinutes: Int = ReminderOffset.FIFTEEN,
    val repeatRule: String = RepeatRule.NONE,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val durationMinutes: Long
        get() = Duration.ofMillis((endAt - startAt).coerceAtLeast(0L)).toMinutes()

    val repeats: Boolean get() = repeatRule != RepeatRule.NONE
}

@Entity(
    tableName = "fuzzy_events",
    foreignKeys = [
        ForeignKey(
            entity = Tag::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("tagId"), Index("status"), Index("latestEpochDay")]
)
data class FuzzyEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val note: String = "",
    /** 区间起点（epochDay），在这之前算“还没到窗口”。 */
    val earliestEpochDay: Long,
    /** 区间终点（epochDay），过了这天算“窗口已过”，但不叫逾期。 */
    val latestEpochDay: Long,
    val tagId: Long? = null,
    val status: String = FuzzyStatus.ACTIVE,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    /** 已经推送过哪一档提醒，避免一天骚扰三次。 */
    val notifiedStage: String = "",
    /**
     * 手动紧迫度（0..1），null = 跟随时间计算。
     * v3 新增；拖动水位只改它，不动 earliest/latest。
     */
    val manualProgress: Float? = null
) {
    val spanDays: Long get() = (latestEpochDay - earliestEpochDay).coerceAtLeast(0L)
}

@Entity(
    tableName = "activity_logs",
    indices = [Index("occurredAt"), Index("tagId"), Index("fuzzyEventId")]
)
data class ActivityLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val content: String,
    /** 单位分钟；0 表示只是“做了这件事”，不记时长。 */
    val durationMinutes: Int = 0,
    val tagId: Long? = null,
    val occurredAt: Long = System.currentTimeMillis(),
    val exactEventId: Long? = null,
    val fuzzyEventId: Long? = null,
    /** 事后补的一句话备注，只在这条记录自己身上，不影响日程或缓冲事项。 */
    val note: String = ""
)

@Entity(tableName = "todos")
data class Todo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val content: String,
    val done: Boolean = false,
    /** 2 = 重要，1 = 普通，0 = 随手记。 */
    val priority: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val doneAt: Long? = null
)

// ---------------------------------------------------------------- 枚举（用字符串存）

object RepeatRule {
    const val NONE = "NONE"
    const val DAILY = "DAILY"
    const val WEEKDAYS = "WEEKDAYS"
    const val WEEKLY = "WEEKLY"
    const val MONTHLY = "MONTHLY"

    private const val WEEKLY_PREFIX = "WEEKLY:"

    val all = listOf(NONE, DAILY, WEEKDAYS, WEEKLY, MONTHLY)

    /** 「每周一、三、五」存成 `WEEKLY:1,3,5`（1 = 周一，7 = 周日）。 */
    fun weekly(days: Collection<Int>): String {
        val picked = days.filter { it in 1..7 }.distinct().sorted()
        return if (picked.isEmpty()) WEEKLY else WEEKLY_PREFIX + picked.joinToString(",")
    }

    fun isWeeklyDays(rule: String): Boolean = rule.startsWith(WEEKLY_PREFIX)

    fun daysOf(rule: String): List<Int> = if (!isWeeklyDays(rule)) {
        emptyList()
    } else {
        rule.removePrefix(WEEKLY_PREFIX)
            .split(',')
            .mapNotNull { it.toIntOrNull() }
            .filter { it in 1..7 }
    }

    fun label(rule: String): String = when {
        rule == DAILY -> "每天"
        rule == WEEKDAYS -> "工作日"
        rule == MONTHLY -> "每月"
        rule == WEEKLY -> "每周"
        isWeeklyDays(rule) -> daysOf(rule).joinToString("、") { "周" + "一二三四五六日"[it - 1] }
        else -> "不重复"
    }
}

object FuzzyStatus {
    const val ACTIVE = "ACTIVE"
    const val DONE = "DONE"
    const val ARCHIVED = "ARCHIVED"

    fun label(status: String): String = when (status) {
        DONE -> "已完成"
        ARCHIVED -> "已归档"
        else -> "进行中"
    }
}

object ReminderOffset {
    const val NONE = -1
    const val AT_TIME = 0
    const val FIVE = 5
    const val FIFTEEN = 15
    const val THIRTY = 30
    const val HOUR = 60
    const val DAY = 24 * 60

    val all = listOf(NONE, AT_TIME, FIVE, FIFTEEN, THIRTY, HOUR, DAY)

    fun label(minutes: Int): String = when (minutes) {
        NONE -> "不提醒"
        AT_TIME -> "准时"
        FIVE -> "提前 5 分钟"
        FIFTEEN -> "提前 15 分钟"
        THIRTY -> "提前 30 分钟"
        HOUR -> "提前 1 小时"
        DAY -> "提前 1 天"
        else -> "提前 $minutes 分钟"
    }
}

/**
 * 标签调色板：就是首启种子用的那 5 个颜色（见 [BufferRepository.seedIfFirstRun]），
 * 新建标签时按 `已有标签数 % 5` 轮流取，颜色自然铺开。
 *
 * 只此一份：别在 UI 或别的文件里再抄一遍色值，否则「新建」出来的颜色会和种子色对不上。
 */
object TagPalette {
    val colors = listOf(
        0xFF4A6FA5L, // 工作蓝
        0xFF4FAE7EL, // 生活绿
        0xFFE08A47L, // 健康橙
        0xFF8E6BA8L, // 社交紫
        0xFFC4A24CL, // 家务金
    )

    /** 按序号循环取色；负数也能取到合法下标。 */
    fun colorFor(index: Int): Long {
        val i = ((index % colors.size) + colors.size) % colors.size
        return colors[i]
    }
}

/**
 * 习惯（Deepen 里「习惯养成」那一半）。
 *
 * 不提醒、不占日程，只回答一件事：这个习惯今天做没做。
 * `dailyGoal` 是每天的目标次数：1 次就是打个勾，3 次就是一天要冲三格。
 */
@Entity(tableName = "habits")
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val emoji: String = "🌱",
    val color: Long = 0xFF4FAE7E,
    val dailyGoal: Int = 1,
    val unit: String = "次",
    val createdAt: Long = System.currentTimeMillis(),
    val archived: Boolean = false
)

/**
 * 打卡：一天一行，[count] 当天累加。
 *
 * 主键是 (habitId, epochDay)：同一天点第 3 次只是把 count 改成 3，不会多出一行。
 * epochDay 用民用日序（[com.buffer.timemanager.domain.Clock]），跟缓冲池同一套算法。
 */
@Entity(tableName = "habit_checkins", primaryKeys = ["habitId", "epochDay"])
data class HabitCheckIn(
    val habitId: Long,
    val epochDay: Long,
    val count: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)
