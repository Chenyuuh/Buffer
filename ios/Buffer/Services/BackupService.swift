import Foundation
import SwiftData

// MARK: - 备份文件结构（与安卓 buffer-backup 完全一致）

struct BackupFile: Codable {
    var format: String
    var schemaVersion: Int
    var exportedAt: Int64
    var exportedAtText: String?
    var appVersion: String
    var tags: [TagDTO]
    var exactEvents: [ExactDTO]
    var fuzzyEvents: [FuzzyDTO]
    var activityLogs: [LogDTO]
    var todos: [TodoDTO]
    var pomodoroSessions: [PomodoroDTO]
    var habits: [HabitDTO]?
    var habitCheckIns: [CheckInDTO]?

    static let formatName = "buffer-backup"
    static let currentSchema = 1

    enum CodingKeys: String, CodingKey {
        case format, schemaVersion, exportedAt, exportedAtText, appVersion
        case tags, exactEvents, fuzzyEvents, activityLogs, todos, pomodoroSessions, habits, habitCheckIns
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        format = try c.decodeIfPresent(String.self, forKey: .format) ?? BackupFile.formatName
        schemaVersion = try c.decodeIfPresent(Int.self, forKey: .schemaVersion) ?? 1
        exportedAt = try c.decodeIfPresent(Int64.self, forKey: .exportedAt) ?? 0
        exportedAtText = try c.decodeIfPresent(String.self, forKey: .exportedAtText)
        appVersion = try c.decodeIfPresent(String.self, forKey: .appVersion) ?? ""
        tags = try c.decodeIfPresent([TagDTO].self, forKey: .tags) ?? []
        exactEvents = try c.decodeIfPresent([ExactDTO].self, forKey: .exactEvents) ?? []
        fuzzyEvents = try c.decodeIfPresent([FuzzyDTO].self, forKey: .fuzzyEvents) ?? []
        activityLogs = try c.decodeIfPresent([LogDTO].self, forKey: .activityLogs) ?? []
        todos = try c.decodeIfPresent([TodoDTO].self, forKey: .todos) ?? []
        pomodoroSessions = try c.decodeIfPresent([PomodoroDTO].self, forKey: .pomodoroSessions) ?? []
        habits = try c.decodeIfPresent([HabitDTO].self, forKey: .habits)
        habitCheckIns = try c.decodeIfPresent([CheckInDTO].self, forKey: .habitCheckIns)
    }

    init(tags: [TagDTO], exacts: [ExactDTO], fuzzies: [FuzzyDTO], logs: [LogDTO], todos: [TodoDTO],
         pomodoros: [PomodoroDTO], habits: [HabitDTO], checkIns: [CheckInDTO], appVersion: String) {
        self.format = BackupFile.formatName
        self.schemaVersion = BackupFile.currentSchema
        self.exportedAt = Int64(Date().timeIntervalSince1970 * 1000)
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        self.exportedAtText = f.string(from: Date())
        self.appVersion = appVersion
        self.tags = tags
        self.exactEvents = exacts
        self.fuzzyEvents = fuzzies
        self.activityLogs = logs
        self.todos = todos
        self.pomodoroSessions = pomodoros
        self.habits = habits
        self.habitCheckIns = checkIns
    }
}

struct TagDTO: Codable {
    var id: Int64 = 0
    var name: String = "未命名"
    var color: Int64 = 0xFF9AA09D
    var sortOrder: Int = 0

    enum CodingKeys: String, CodingKey { case id, name, color, sortOrder }

    init(id: Int64, name: String, color: Int64, sortOrder: Int) {
        self.id = id; self.name = name; self.color = color; self.sortOrder = sortOrder
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? "未命名"
        color = try c.decodeIfPresent(Int64.self, forKey: .color) ?? 0xFF9AA09D
        sortOrder = try c.decodeIfPresent(Int.self, forKey: .sortOrder) ?? 0
    }
}

struct ExactDTO: Codable {
    var id: Int64 = 0
    var title: String = "未命名日程"
    var note: String = ""
    var startAt: Int64 = 0
    var endAt: Int64 = 0
    var tagId: Int64?
    var reminderOffsetMinutes: Int = 10
    var repeatRule: String = "NONE"
    var done: Bool = false
    var createdAt: Int64 = 0

    enum CodingKeys: String, CodingKey {
        case id, title, note, startAt, endAt, tagId, reminderOffsetMinutes, repeatRule, done, createdAt
    }

    init(id: Int64, title: String, note: String, startAt: Int64, endAt: Int64, tagId: Int64?, reminderOffsetMinutes: Int, repeatRule: String, done: Bool, createdAt: Int64) {
        self.id = id; self.title = title; self.note = note
        self.startAt = startAt; self.endAt = endAt; self.tagId = tagId
        self.reminderOffsetMinutes = reminderOffsetMinutes
        self.repeatRule = repeatRule; self.done = done; self.createdAt = createdAt
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? "未命名日程"
        note = try c.decodeIfPresent(String.self, forKey: .note) ?? ""
        startAt = try c.decodeIfPresent(Int64.self, forKey: .startAt) ?? 0
        endAt = try c.decodeIfPresent(Int64.self, forKey: .endAt) ?? 0
        tagId = try c.decodeIfPresent(Int64.self, forKey: .tagId)
        reminderOffsetMinutes = try c.decodeIfPresent(Int.self, forKey: .reminderOffsetMinutes) ?? 10
        repeatRule = try c.decodeIfPresent(String.self, forKey: .repeatRule) ?? "NONE"
        done = try c.decodeIfPresent(Bool.self, forKey: .done) ?? false
        createdAt = try c.decodeIfPresent(Int64.self, forKey: .createdAt) ?? 0
    }
}

struct FuzzyDTO: Codable {
    var id: Int64 = 0
    var title: String = "未命名事项"
    var note: String = ""
    var earliestEpochDay: Int64 = 0
    var latestEpochDay: Int64 = 0
    var tagId: Int64?
    var status: String = "ACTIVE"
    var createdAt: Int64 = 0
    var completedAt: Int64?
    var notifiedStage: String = ""
    var manualProgress: Double?

    enum CodingKeys: String, CodingKey {
        case id, title, note, earliestEpochDay, latestEpochDay, tagId, status, createdAt, completedAt, notifiedStage, manualProgress
    }

    init(id: Int64, title: String, note: String, earliestEpochDay: Int64, latestEpochDay: Int64, tagId: Int64?, status: String, createdAt: Int64, completedAt: Int64?, notifiedStage: String, manualProgress: Double?) {
        self.id = id; self.title = title; self.note = note
        self.earliestEpochDay = earliestEpochDay; self.latestEpochDay = latestEpochDay
        self.tagId = tagId; self.status = status; self.createdAt = createdAt
        self.completedAt = completedAt; self.notifiedStage = notifiedStage
        self.manualProgress = manualProgress
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? "未命名事项"
        note = try c.decodeIfPresent(String.self, forKey: .note) ?? ""
        earliestEpochDay = try c.decodeIfPresent(Int64.self, forKey: .earliestEpochDay) ?? 0
        latestEpochDay = try c.decodeIfPresent(Int64.self, forKey: .latestEpochDay) ?? 0
        tagId = try c.decodeIfPresent(Int64.self, forKey: .tagId)
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? "ACTIVE"
        createdAt = try c.decodeIfPresent(Int64.self, forKey: .createdAt) ?? 0
        completedAt = try c.decodeIfPresent(Int64.self, forKey: .completedAt)
        notifiedStage = try c.decodeIfPresent(String.self, forKey: .notifiedStage) ?? ""
        manualProgress = try c.decodeIfPresent(Double.self, forKey: .manualProgress)
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(id, forKey: .id)
        try c.encode(title, forKey: .title)
        try c.encode(note, forKey: .note)
        try c.encode(earliestEpochDay, forKey: .earliestEpochDay)
        try c.encode(latestEpochDay, forKey: .latestEpochDay)
        try c.encodeIfPresent(tagId, forKey: .tagId)
        try c.encode(status, forKey: .status)
        try c.encode(createdAt, forKey: .createdAt)
        try c.encodeIfPresent(completedAt, forKey: .completedAt)
        try c.encode(notifiedStage, forKey: .notifiedStage)
        // manualProgress 为 nil 时不写（与安卓一致）
        if let manualProgress { try c.encode(manualProgress, forKey: .manualProgress) }
    }
}

struct LogDTO: Codable {
    var id: Int64 = 0
    var content: String = ""
    var durationMinutes: Int = 0
    var tagId: Int64?
    var occurredAt: Int64 = 0
    var exactEventId: Int64?
    var fuzzyEventId: Int64?
    var note: String = ""

    enum CodingKeys: String, CodingKey {
        case id, content, durationMinutes, tagId, occurredAt, exactEventId, fuzzyEventId, note
    }

    init(id: Int64, content: String, durationMinutes: Int, tagId: Int64?, occurredAt: Int64, exactEventId: Int64?, fuzzyEventId: Int64?, note: String = "") {
        self.id = id; self.content = content; self.durationMinutes = durationMinutes
        self.tagId = tagId; self.occurredAt = occurredAt
        self.exactEventId = exactEventId; self.fuzzyEventId = fuzzyEventId
        self.note = note
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        content = try c.decodeIfPresent(String.self, forKey: .content) ?? ""
        durationMinutes = try c.decodeIfPresent(Int.self, forKey: .durationMinutes) ?? 0
        tagId = try c.decodeIfPresent(Int64.self, forKey: .tagId)
        occurredAt = try c.decodeIfPresent(Int64.self, forKey: .occurredAt) ?? 0
        exactEventId = try c.decodeIfPresent(Int64.self, forKey: .exactEventId)
        fuzzyEventId = try c.decodeIfPresent(Int64.self, forKey: .fuzzyEventId)
        note = try c.decodeIfPresent(String.self, forKey: .note) ?? ""
    }
}

struct TodoDTO: Codable {
    var id: Int64 = 0
    var content: String = ""
    var done: Bool = false
    var priority: Int = 1
    var createdAt: Int64 = 0
    var doneAt: Int64?

    enum CodingKeys: String, CodingKey { case id, content, done, priority, createdAt, doneAt }

    init(id: Int64, content: String, done: Bool, priority: Int, createdAt: Int64, doneAt: Int64?) {
        self.id = id; self.content = content; self.done = done
        self.priority = priority; self.createdAt = createdAt; self.doneAt = doneAt
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        content = try c.decodeIfPresent(String.self, forKey: .content) ?? ""
        done = try c.decodeIfPresent(Bool.self, forKey: .done) ?? false
        priority = try c.decodeIfPresent(Int.self, forKey: .priority) ?? 1
        createdAt = try c.decodeIfPresent(Int64.self, forKey: .createdAt) ?? 0
        doneAt = try c.decodeIfPresent(Int64.self, forKey: .doneAt)
    }
}

struct PomodoroDTO: Codable {
    var id: Int64 = 0
    var scheduleId: Int64?
    var startTime: Int64 = 0
    var plannedDuration: Int = 25
    var actualDuration: Int?
    var completed: Bool = false
    var interruptedAt: Int64?
    var note: String = ""
    var phase: String = "FOCUS"
    var createdAt: Int64 = 0

    enum CodingKeys: String, CodingKey {
        case id, scheduleId, startTime, plannedDuration, actualDuration, completed, interruptedAt, note, phase, createdAt
    }

    init(id: Int64, scheduleId: Int64?, startTime: Int64, plannedDuration: Int, actualDuration: Int?, completed: Bool, interruptedAt: Int64?, note: String, phase: String, createdAt: Int64) {
        self.id = id; self.scheduleId = scheduleId; self.startTime = startTime
        self.plannedDuration = plannedDuration; self.actualDuration = actualDuration
        self.completed = completed; self.interruptedAt = interruptedAt
        self.note = note; self.phase = phase; self.createdAt = createdAt
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        scheduleId = try c.decodeIfPresent(Int64.self, forKey: .scheduleId)
        startTime = try c.decodeIfPresent(Int64.self, forKey: .startTime) ?? 0
        plannedDuration = try c.decodeIfPresent(Int.self, forKey: .plannedDuration) ?? 25
        actualDuration = try c.decodeIfPresent(Int.self, forKey: .actualDuration)
        completed = try c.decodeIfPresent(Bool.self, forKey: .completed) ?? false
        interruptedAt = try c.decodeIfPresent(Int64.self, forKey: .interruptedAt)
        note = try c.decodeIfPresent(String.self, forKey: .note) ?? ""
        phase = try c.decodeIfPresent(String.self, forKey: .phase) ?? "FOCUS"
        createdAt = try c.decodeIfPresent(Int64.self, forKey: .createdAt) ?? 0
    }
}

// MARK: - 导出 / 导入

enum BackupError: LocalizedError {
    case wrongFormat
    case newerVersion(Int)
    case decodeFailed(String)

    var errorDescription: String? {
        switch self {
        case .wrongFormat: return "这不是缓冲的备份文件"
        case .newerVersion(let v): return "备份来自更新的版本（schema \(v)），请先升级 App"
        case .decodeFailed(let message): return "备份文件无法解析：\(message)"
        }
    }
}

struct HabitDTO: Codable {
    var id: Int64
    var name: String
    var emoji: String
    var color: Int64
    var dailyGoal: Int
    var unit: String
    var createdAt: Int64
    var archived: Bool
}

struct CheckInDTO: Codable {
    var habitId: Int64
    var epochDay: Int64
    var count: Int
    var updatedAt: Int64
}

struct ImportSummary {
    var tags = 0
    var exacts = 0
    var fuzzies = 0
    var logs = 0
    var todos = 0
    var pomodoros = 0
    var habits = 0
    var checkIns = 0

    var total: Int { tags + exacts + fuzzies + logs + todos + pomodoros + habits + checkIns }
    var text: String { "标签 \(tags) · 日程 \(exacts) · 缓冲 \(fuzzies) · 记录 \(logs) · 随手记 \(todos) · 番茄 \(pomodoros) · 习惯 \(habits) · 打卡 \(checkIns)" }
}

@MainActor
enum BackupService {

    static func export(context: ModelContext, appVersion: String) throws -> Data {
        let tags = try context.fetch(FetchDescriptor<Tag>(sortBy: [SortDescriptor(\.sortOrder)]))
        let exacts = try context.fetch(FetchDescriptor<ExactEvent>(sortBy: [SortDescriptor(\.startAt)]))
        let fuzzies = try context.fetch(FetchDescriptor<FuzzyEvent>(sortBy: [SortDescriptor(\.createdAt)]))
        let logs = try context.fetch(FetchDescriptor<ActivityLog>(sortBy: [SortDescriptor(\.occurredAt)]))
        let todos = try context.fetch(FetchDescriptor<TodoItem>(sortBy: [SortDescriptor(\.createdAt)]))
        let pomodoros = try context.fetch(FetchDescriptor<PomodoroSession>(sortBy: [SortDescriptor(\.startTime)]))

        let habits = try context.fetch(FetchDescriptor<Habit>(sortBy: [SortDescriptor(\.createdAt)]))
        let checkIns = try context.fetch(FetchDescriptor<HabitCheckIn>(sortBy: [SortDescriptor(\.epochDay)]))
        var habitIDs: [UUID: Int64] = [:]
        let dtoHabits = habits.enumerated().map { index, habit in
            let id = Int64(index + 1)
            habitIDs[habit.id] = id
            return HabitDTO(id: id, name: habit.name, emoji: habit.emoji, color: habit.color,
                            dailyGoal: habit.dailyGoal, unit: habit.unit,
                            createdAt: Int64(habit.createdAt.timeIntervalSince1970 * 1000), archived: habit.archived)
        }
        let dtoCheckIns = checkIns.compactMap { item -> CheckInDTO? in
            guard let habitID = habitIDs[item.habitID] else { return nil }
            return CheckInDTO(habitId: habitID, epochDay: item.epochDay, count: item.count,
                              updatedAt: Int64(item.updatedAt.timeIntervalSince1970 * 1000))
        }

        var tagIDs: [UUID: Int64] = [:]
        for (i, t) in tags.enumerated() { tagIDs[t.id] = Int64(i + 1) }
        var exactIDs: [UUID: Int64] = [:]
        for (i, e) in exacts.enumerated() { exactIDs[e.id] = Int64(i + 1) }
        var fuzzyIDs: [UUID: Int64] = [:]
        for (i, f) in fuzzies.enumerated() { fuzzyIDs[f.id] = Int64(i + 1) }

        let dtoTags = tags.enumerated().map { i, t in
            TagDTO(id: Int64(i + 1), name: t.name, color: t.color, sortOrder: t.sortOrder)
        }
        let dtoExacts = exacts.enumerated().map { i, e in
            ExactDTO(
                id: Int64(i + 1), title: e.title, note: e.note,
                startAt: Int64(e.startAt.timeIntervalSince1970 * 1000),
                endAt: Int64(e.endAt.timeIntervalSince1970 * 1000),
                tagId: e.tagID.flatMap { tagIDs[$0] },
                reminderOffsetMinutes: e.reminderOffsetMinutes,
                repeatRule: e.repeatRule, done: e.done,
                createdAt: Int64(e.createdAt.timeIntervalSince1970 * 1000)
            )
        }
        let dtoFuzzies = fuzzies.enumerated().map { i, f in
            FuzzyDTO(
                id: Int64(i + 1), title: f.title, note: f.note,
                earliestEpochDay: f.earliestEpochDay, latestEpochDay: f.latestEpochDay,
                tagId: f.tagID.flatMap { tagIDs[$0] },
                status: f.status,
                createdAt: Int64(f.createdAt.timeIntervalSince1970 * 1000),
                completedAt: f.completedAt.map { Int64($0.timeIntervalSince1970 * 1000) },
                notifiedStage: f.notifiedStage,
                manualProgress: f.manualProgress
            )
        }
        let dtoLogs = logs.enumerated().map { i, l in
            LogDTO(
                id: Int64(i + 1), content: l.content, durationMinutes: l.durationMinutes,
                tagId: l.tagID.flatMap { tagIDs[$0] },
                occurredAt: Int64(l.occurredAt.timeIntervalSince1970 * 1000),
                exactEventId: l.exactEventID.flatMap { exactIDs[$0] },
                fuzzyEventId: l.fuzzyEventID.flatMap { fuzzyIDs[$0] },
                note: l.note
            )
        }
        let dtoTodos = todos.enumerated().map { i, t in
            TodoDTO(
                id: Int64(i + 1), content: t.content, done: t.done, priority: t.priority,
                createdAt: Int64(t.createdAt.timeIntervalSince1970 * 1000),
                doneAt: t.doneAt.map { Int64($0.timeIntervalSince1970 * 1000) }
            )
        }
        let dtoPomodoros = pomodoros.enumerated().map { i, p in
            PomodoroDTO(
                id: Int64(i + 1),
                scheduleId: p.scheduleID.flatMap { exactIDs[$0] },
                startTime: Int64(p.startTime.timeIntervalSince1970 * 1000),
                plannedDuration: p.plannedDuration,
                actualDuration: p.actualDuration,
                completed: p.completed,
                interruptedAt: p.interruptedAt.map { Int64($0.timeIntervalSince1970 * 1000) },
                note: p.note, phase: p.phase,
                createdAt: Int64(p.createdAt.timeIntervalSince1970 * 1000)
            )
        }

        let file = BackupFile(
            tags: dtoTags, exacts: dtoExacts, fuzzies: dtoFuzzies,
            logs: dtoLogs, todos: dtoTodos, pomodoros: dtoPomodoros,
            habits: dtoHabits, checkIns: dtoCheckIns, appVersion: appVersion
        )
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .withoutEscapingSlashes]
        encoder.dateEncodingStrategy = .millisecondsSince1970
        return try encoder.encode(file)
    }

    static func parse(_ data: Data) throws -> BackupFile {
        let decoder = JSONDecoder()
        let file: BackupFile
        do {
            file = try decoder.decode(BackupFile.self, from: data)
        } catch {
            throw BackupError.decodeFailed(error.localizedDescription)
        }
        guard file.format == BackupFile.formatName else { throw BackupError.wrongFormat }
        guard file.schemaVersion <= BackupFile.currentSchema else { throw BackupError.newerVersion(file.schemaVersion) }
        return file
    }

    static func importFile(_ data: Data, context: ModelContext) throws -> ImportSummary {
        let file = try parse(data)
        var summary = ImportSummary()

        // 旧版备份没有习惯字段，恢复时保留本机习惯。
        for item in try context.fetch(FetchDescriptor<Tag>()) { context.delete(item) }
        for item in try context.fetch(FetchDescriptor<ExactEvent>()) { context.delete(item) }
        for item in try context.fetch(FetchDescriptor<FuzzyEvent>()) { context.delete(item) }
        for item in try context.fetch(FetchDescriptor<ActivityLog>()) { context.delete(item) }
        for item in try context.fetch(FetchDescriptor<TodoItem>()) { context.delete(item) }
        for item in try context.fetch(FetchDescriptor<PomodoroSession>()) { context.delete(item) }

        var tagMap: [Int64: UUID] = [:]
        var exactMap: [Int64: UUID] = [:]
        var fuzzyMap: [Int64: UUID] = [:]

        for dto in file.tags {
            let newID = UUID()
            tagMap[dto.id] = newID
            context.insert(Tag(id: newID, name: dto.name, color: dto.color, sortOrder: dto.sortOrder))
            summary.tags += 1
        }

        for dto in file.exactEvents {
            let newID = UUID()
            exactMap[dto.id] = newID
            let event = ExactEvent(
                id: newID,
                title: dto.title,
                note: dto.note,
                startAt: Date(timeIntervalSince1970: Double(dto.startAt) / 1000),
                endAt: Date(timeIntervalSince1970: Double(dto.endAt) / 1000),
                tagID: dto.tagId.flatMap { tagMap[$0] },
                reminderOffsetMinutes: ReminderOffset.all.contains(dto.reminderOffsetMinutes) ? dto.reminderOffsetMinutes : ReminderOffset.fifteen,
                repeatRule: RepeatRule.all.contains(dto.repeatRule) ? dto.repeatRule : RepeatRule.none,
                done: dto.done,
                createdAt: dto.createdAt > 0 ? Date(timeIntervalSince1970: Double(dto.createdAt) / 1000) : Date()
            )
            context.insert(event)
            summary.exacts += 1
        }

        for dto in file.fuzzyEvents {
            let newID = UUID()
            fuzzyMap[dto.id] = newID
            let event = FuzzyEvent(
                id: newID,
                title: dto.title,
                note: dto.note,
                earliestEpochDay: dto.earliestEpochDay,
                latestEpochDay: dto.latestEpochDay,
                tagID: dto.tagId.flatMap { tagMap[$0] },
                status: dto.status,
                createdAt: dto.createdAt > 0 ? Date(timeIntervalSince1970: Double(dto.createdAt) / 1000) : Date(),
                completedAt: dto.completedAt.map { Date(timeIntervalSince1970: Double($0) / 1000) },
                notifiedStage: dto.notifiedStage,
                manualProgress: dto.manualProgress.map { min(max($0, 0), 1) }
            )
            context.insert(event)
            summary.fuzzies += 1
        }

        for dto in file.activityLogs {
            let log = ActivityLog(
                content: dto.content,
                durationMinutes: max(dto.durationMinutes, 0),
                tagID: dto.tagId.flatMap { tagMap[$0] },
                occurredAt: dto.occurredAt > 0 ? Date(timeIntervalSince1970: Double(dto.occurredAt) / 1000) : Date(),
                exactEventID: dto.exactEventId.flatMap { exactMap[$0] },
                fuzzyEventID: dto.fuzzyEventId.flatMap { fuzzyMap[$0] },
                note: dto.note
            )
            context.insert(log)
            summary.logs += 1
        }

        for dto in file.todos {
            let todo = TodoItem(
                content: dto.content,
                done: dto.done,
                priority: dto.priority,
                createdAt: dto.createdAt > 0 ? Date(timeIntervalSince1970: Double(dto.createdAt) / 1000) : Date(),
                doneAt: dto.doneAt.map { Date(timeIntervalSince1970: Double($0) / 1000) }
            )
            context.insert(todo)
            summary.todos += 1
        }

        for dto in file.pomodoroSessions {
            let session = PomodoroSession(
                scheduleID: dto.scheduleId.flatMap { exactMap[$0] },
                startTime: dto.startTime > 0 ? Date(timeIntervalSince1970: Double(dto.startTime) / 1000) : Date(),
                plannedDuration: dto.plannedDuration,
                actualDuration: dto.actualDuration,
                completed: dto.completed,
                interruptedAt: dto.interruptedAt.map { Date(timeIntervalSince1970: Double($0) / 1000) },
                note: dto.note,
                phase: dto.phase,
                createdAt: dto.createdAt > 0 ? Date(timeIntervalSince1970: Double(dto.createdAt) / 1000) : Date()
            )
            context.insert(session)
            summary.pomodoros += 1
        }

        if let habits = file.habits {
            for item in try context.fetch(FetchDescriptor<HabitCheckIn>()) { context.delete(item) }
            for item in try context.fetch(FetchDescriptor<Habit>()) { context.delete(item) }
            var habitMap: [Int64: UUID] = [:]
            for dto in habits where habitMap[dto.id] == nil {
                let habit = Habit(name: dto.name, emoji: dto.emoji, color: dto.color, dailyGoal: dto.dailyGoal,
                                  unit: dto.unit, createdAt: Date(timeIntervalSince1970: Double(dto.createdAt) / 1000),
                                  archived: dto.archived)
                context.insert(habit)
                habitMap[dto.id] = habit.id
                summary.habits += 1
            }
            var keys = Set<String>()
            for dto in (file.habitCheckIns ?? []).sorted(by: { $0.updatedAt > $1.updatedAt }) {
                guard let habitID = habitMap[dto.habitId] else { continue }
                let checkIn = HabitCheckIn(habitID: habitID, epochDay: dto.epochDay, count: dto.count,
                                           updatedAt: Date(timeIntervalSince1970: Double(dto.updatedAt) / 1000))
                guard keys.insert(checkIn.key).inserted else { continue }
                context.insert(checkIn)
                summary.checkIns += 1
            }
        }

        try context.save()
        return summary
    }
}
