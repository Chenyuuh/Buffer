package com.buffer.timemanager.domain

import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.FuzzyStatus
import com.buffer.timemanager.data.Tag
import java.time.LocalDate

data class TagMinutes(
    val tagId: Long?,
    val name: String,
    val color: Long,
    val minutes: Long
)

data class DayMinutes(
    val date: LocalDate,
    val minutes: Long,
    val logCount: Int
)

data class WeekStats(
    val start: LocalDate,
    val end: LocalDate,
    val days: List<DayMinutes>,
    val byTag: List<TagMinutes>,
    val totalMinutes: Long,
    val logCount: Int
) {
    val maxDayMinutes: Long get() = days.maxOfOrNull { it.minutes } ?: 0L
    val averagePerDay: Long get() = if (days.isEmpty()) 0L else totalMinutes / days.size
    val topTag: TagMinutes? get() = byTag.firstOrNull()
    val hasData: Boolean get() = logCount > 0
}

object Statistics {

    private const val UNTAGGED_NAME = "未分类"
    private const val UNTAGGED_COLOR = 0xFF9AA09DL

    /** 最近 [spanDays] 天（含 endDay）的时长聚合，全部在内存里算——数据量本来就小。 */
    fun week(
        logs: List<ActivityLog>,
        tags: List<Tag>,
        endDay: LocalDate = Clock.today(),
        spanDays: Int = 7
    ): WeekStats {
        val start = endDay.minusDays((spanDays - 1).toLong())
        val dayMap = LinkedHashMap<LocalDate, Pair<Long, Int>>()
        var cursor = start
        while (!cursor.isAfter(endDay)) {
            dayMap[cursor] = 0L to 0
            cursor = cursor.plusDays(1)
        }

        val tagMap = LinkedHashMap<Long?, Long>()
        var total = 0L

        logs.forEach { log ->
            val day = log.occurredAt.toLocalDate()
            if (day.isBefore(start) || day.isAfter(endDay)) return@forEach
            val prev = dayMap[day] ?: (0L to 0)
            val minutes = log.durationMinutes.toLong()
            dayMap[day] = (prev.first + minutes) to (prev.second + 1)
            total += minutes
            tagMap[log.tagId] = (tagMap[log.tagId] ?: 0L) + minutes
        }

        val byTag = tagMap.entries
            .map { (tagId, minutes) ->
                val tag = tags.firstOrNull { it.id == tagId }
                TagMinutes(
                    tagId = tagId,
                    name = tag?.name ?: UNTAGGED_NAME,
                    color = tag?.color ?: UNTAGGED_COLOR,
                    minutes = minutes
                )
            }
            .sortedByDescending { it.minutes }

        return WeekStats(
            start = start,
            end = endDay,
            days = dayMap.map { (date, value) -> DayMinutes(date, value.first, value.second) },
            byTag = byTag,
            totalMinutes = total,
            logCount = dayMap.values.sumOf { it.second }
        )
    }

    /** 模糊日程完成率：0..1。没有数据时返回 0。 */
    fun completionRate(fuzzies: List<FuzzyEvent>): Float {
        val done = fuzzies.count { it.status == FuzzyStatus.DONE }
        val archived = fuzzies.count { it.status == FuzzyStatus.ARCHIVED }
        val total = done + fuzzies.count { it.status == FuzzyStatus.ACTIVE } + archived
        return if (total == 0) 0f else done.toFloat() / total.toFloat()
    }

    /** 平均提前几天完成——这个指标才是模糊日程的意义所在。 */
    fun averageEarlyDays(fuzzies: List<FuzzyEvent>): Double? {
        val values = fuzzies
            .filter { it.status == FuzzyStatus.DONE && it.completedAt != null }
            .mapNotNull { earlyDaysOf(it) }
        if (values.isEmpty()) return null
        return values.average()
    }

    fun tagNameOf(tags: List<Tag>, tagId: Long?): String =
        tags.firstOrNull { it.id == tagId }?.name ?: UNTAGGED_NAME

    fun tagColorOf(tags: List<Tag>, tagId: Long?): Long =
        tags.firstOrNull { it.id == tagId }?.color ?: UNTAGGED_COLOR
}
