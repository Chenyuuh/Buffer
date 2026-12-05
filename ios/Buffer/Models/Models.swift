import Foundation
import SwiftData

// MARK: - 标签

@Model
final class Tag {
    @Attribute(.unique) var id: UUID
    var name: String
    var color: Int64        // ARGB
    var sortOrder: Int

    init(id: UUID = UUID(), name: String, color: Int64, sortOrder: Int = 0) {
        self.id = id
        self.name = name
        self.color = color
        self.sortOrder = sortOrder
    }
}

// MARK: - 精确日程

@Model
final class ExactEvent {
    @Attribute(.unique) var id: UUID
    var title: String
    var note: String
    var startAt: Date
    var endAt: Date
    var tagID: UUID?
    var reminderOffsetMinutes: Int
    var repeatRule: String      // NONE / DAILY / WEEKLY / MONTHLY
    var done: Bool
    var createdAt: Date

    init(
        id: UUID = UUID(),
        title: String,
        note: String = "",
        startAt: Date,
        endAt: Date,
        tagID: UUID? = nil,
        reminderOffsetMinutes: Int = 15,
        repeatRule: String = "NONE",
        done: Bool = false,
        createdAt: Date = Date()
    ) {
        self.id = id
        self.title = title
        self.note = note
        self.startAt = startAt
        self.endAt = endAt
        self.tagID = tagID
        self.reminderOffsetMinutes = reminderOffsetMinutes
        self.repeatRule = repeatRule
        self.done = done
        self.createdAt = createdAt
    }

    var durationMinutes: Int { Int(endAt.timeIntervalSince(startAt) / 60) }
    var repeats: Bool { repeatRule != "NONE" }
}

// MARK: - 模糊日程（缓冲池）

@Model
final class FuzzyEvent {
    @Attribute(.unique) var id: UUID
    var title: String
    var note: String
    var earliestEpochDay: Int64
    var latestEpochDay: Int64
    var tagID: UUID?
    var status: String          // ACTIVE / DONE / ARCHIVED
    var createdAt: Date
    var completedAt: Date?
    var notifiedStage: String
    var manualProgress: Double? // 0...1，非空表示用户手动调过紧迫度

    init(
        id: UUID = UUID(),
        title: String,
        note: String = "",
        earliestEpochDay: Int64,
        latestEpochDay: Int64,
        tagID: UUID? = nil,
        status: String = "ACTIVE",
        createdAt: Date = Date(),
        completedAt: Date? = nil,
        notifiedStage: String = "",
        manualProgress: Double? = nil
    ) {
        self.id = id
        self.title = title
        self.note = note
        self.earliestEpochDay = earliestEpochDay
        self.latestEpochDay = latestEpochDay
        self.tagID = tagID
        self.status = status
        self.createdAt = createdAt
        self.completedAt = completedAt
        self.notifiedStage = notifiedStage
        self.manualProgress = manualProgress
    }

    var spanDays: Int64 { max(latestEpochDay - earliestEpochDay, 1) }
}

// MARK: - 活动记录

@Model
final class ActivityLog {
    @Attribute(.unique) var id: UUID
    var content: String
    var durationMinutes: Int
    var tagID: UUID?
    var occurredAt: Date
    var exactEventID: UUID?
    var fuzzyEventID: UUID?
    /// 事后补的一句话备注，只属于这条记录，不影响日程。
    var note: String = ""

    init(
        id: UUID = UUID(),
        content: String,
        durationMinutes: Int = 0,
        tagID: UUID? = nil,
        occurredAt: Date = Date(),
        exactEventID: UUID? = nil,
        fuzzyEventID: UUID? = nil,
        note: String = ""
    ) {
        self.id = id
        self.content = content
        self.durationMinutes = durationMinutes
        self.tagID = tagID
        self.occurredAt = occurredAt
        self.exactEventID = exactEventID
        self.fuzzyEventID = fuzzyEventID
        self.note = note
    }
}

// MARK: - 随手记

@Model
final class TodoItem {
    @Attribute(.unique) var id: UUID
    var content: String
    var done: Bool
    var priority: Int
    var createdAt: Date
    var doneAt: Date?

    init(
        id: UUID = UUID(),
        content: String,
        done: Bool = false,
        priority: Int = 1,
        createdAt: Date = Date(),
        doneAt: Date? = nil
    ) {
        self.id = id
        self.content = content
        self.done = done
        self.priority = priority
        self.createdAt = createdAt
        self.doneAt = doneAt
    }
}

// MARK: - 习惯（Deepen · 和安卓 habits / habit_checkins 对齐）

@Model
final class Habit {
    @Attribute(.unique) var id: UUID
    var name: String
    var emoji: String
    var color: Int64        // ARGB
    var dailyGoal: Int      // 每天目标次数
    var unit: String
    var createdAt: Date
    var archived: Bool

    init(
        id: UUID = UUID(),
        name: String,
        emoji: String = "🌱",
        color: Int64 = 0xFF4FAE7E,
        dailyGoal: Int = 1,
        unit: String = "次",
        createdAt: Date = Date(),
        archived: Bool = false
    ) {
        self.id = id
        self.name = name
        self.emoji = emoji
        self.color = color
        self.dailyGoal = max(dailyGoal, 1)
        self.unit = unit
        self.createdAt = createdAt
        self.archived = archived
    }
}

@Model
final class HabitCheckIn {
    /// `habitID-epochDay`，用字符串唯一键代替复合主键（SwiftData 不支持复合唯一）。
    @Attribute(.unique) var key: String
    var habitID: UUID
    var epochDay: Int64
    var count: Int
    var updatedAt: Date

    init(habitID: UUID, epochDay: Int64, count: Int = 1, updatedAt: Date = Date()) {
        self.key = "\(habitID.uuidString)-\(epochDay)"
        self.habitID = habitID
        self.epochDay = epochDay
        self.count = max(count, 1)
        self.updatedAt = updatedAt
    }
}

// MARK: - 番茄钟（字段与安卓保持一致，便于备份互通）

@Model
final class PomodoroSession {
    @Attribute(.unique) var id: UUID
    var scheduleID: UUID?       // 关联的精确日程
    var startTime: Date
    var plannedDuration: Int    // 分钟
    var actualDuration: Int?    // 实际分钟，nil 表示中断
    var completed: Bool
    var interruptedAt: Date?
    var note: String
    var phase: String           // FOCUS / SHORT_BREAK / LONG_BREAK
    var createdAt: Date

    init(
        id: UUID = UUID(),
        scheduleID: UUID? = nil,
        startTime: Date = Date(),
        plannedDuration: Int = 25,
        actualDuration: Int? = nil,
        completed: Bool = false,
        interruptedAt: Date? = nil,
        note: String = "",
        phase: String = "FOCUS",
        createdAt: Date = Date()
    ) {
        self.id = id
        self.scheduleID = scheduleID
        self.startTime = startTime
        self.plannedDuration = plannedDuration
        self.actualDuration = actualDuration
        self.completed = completed
        self.interruptedAt = interruptedAt
        self.note = note
        self.phase = phase
        self.createdAt = createdAt
    }
}

// MARK: - 常量

enum RepeatRule {
    static let none = "NONE"
    static let daily = "DAILY"
    static let weekly = "WEEKLY"
    static let monthly = "MONTHLY"
    static let all = [none, daily, weekly, monthly]

    static func label(_ rule: String) -> String {
        switch rule {
        case daily: return "每天"
        case weekly: return "每周"
        case monthly: return "每月"
        default: return "不重复"
        }
    }
}

enum FuzzyStatus {
    static let active = "ACTIVE"
    static let done = "DONE"
    static let archived = "ARCHIVED"

    static func label(_ status: String) -> String {
        switch status {
        case done: return "已完成"
        case archived: return "已归档"
        default: return "进行中"
        }
    }
}

enum ReminderOffset {
    static let none = -1
    static let atTime = 0
    static let five = 5
    static let fifteen = 15
    static let thirty = 30
    static let hour = 60
    static let day = 1440

    static let all = [none, atTime, five, fifteen, thirty, hour, day]

    static func label(_ minutes: Int) -> String {
        switch minutes {
        case none: return "不提醒"
        case atTime: return "准时"
        case hour: return "提前 1 小时"
        case day: return "提前 1 天"
        default: return "提前 \(minutes) 分钟"
        }
    }
}

enum PomodoroPhase {
    static let focus = "FOCUS"
    static let shortBreak = "SHORT_BREAK"
    static let longBreak = "LONG_BREAK"
}
