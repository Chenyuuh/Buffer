import Foundation
import SwiftUI

struct TagMinutes: Identifiable {
    let id: UUID?
    let name: String
    let color: Color
    let minutes: Int
}

struct DayMinutes: Identifiable {
    let id: Date
    let date: Date
    let minutes: Int
    let logCount: Int

    var weekdayLabel: String {
        let names = ["日", "一", "二", "三", "四", "五", "六"]
        let idx = Clock.calendar.component(.weekday, from: date) - 1
        return names[max(0, min(6, idx))]
    }
}

struct WeekStats {
    var start: Date
    var end: Date
    var days: [DayMinutes]
    var byTag: [TagMinutes]
    var totalMinutes: Int
    var logCount: Int

    var hasData: Bool { logCount > 0 }
    var maxDayMinutes: Int { max(days.map(\.minutes).max() ?? 0, 1) }
    var averagePerDay: Int { days.isEmpty ? 0 : totalMinutes / max(days.count, 1) }
    var topTag: TagMinutes? { byTag.first }
}

enum Statistics {
    static func week(logs: [ActivityLog], tags: [Tag], endDay: Date = Clock.today(), days count: Int = 7) -> WeekStats {
        let end = Clock.startOfDay(endDay)
        let start = Clock.calendar.date(byAdding: .day, value: -(count - 1), to: end) ?? end

        var dayBuckets: [Date: (minutes: Int, logs: Int)] = [:]
        var tagBuckets: [UUID?: Int] = [:]
        var total = 0
        var logCount = 0

        for log in logs {
            let day = Clock.startOfDay(log.occurredAt)
            guard day >= start, day <= end else { continue }
            let minutes = max(log.durationMinutes, 0)
            var bucket = dayBuckets[day] ?? (0, 0)
            bucket.minutes += minutes
            bucket.logs += 1
            dayBuckets[day] = bucket
            tagBuckets[log.tagID, default: 0] += minutes
            total += minutes
            logCount += 1
        }

        var dayList: [DayMinutes] = []
        for i in 0..<count {
            guard let date = Clock.calendar.date(byAdding: .day, value: i, to: start) else { continue }
            let bucket = dayBuckets[Clock.startOfDay(date)] ?? (0, 0)
            dayList.append(DayMinutes(id: date, date: date, minutes: bucket.minutes, logCount: bucket.logs))
        }

        let byTag = tagBuckets
            .map { key, minutes -> TagMinutes in
                let tag = tags.first { $0.id == key }
                return TagMinutes(
                    id: key,
                    name: tag?.name ?? "未分类",
                    color: tag.map { Color(hex: UInt32(truncatingIfNeeded: $0.color)) } ?? Color(hex: 0x9AA09D),
                    minutes: minutes
                )
            }
            .sorted { $0.minutes > $1.minutes }

        return WeekStats(
            start: start,
            end: end,
            days: dayList,
            byTag: byTag,
            totalMinutes: total,
            logCount: logCount
        )
    }

    static func completionRate(_ fuzzies: [FuzzyEvent]) -> Double {
        let relevant = fuzzies.filter { $0.status != FuzzyStatus.archived }
        guard !relevant.isEmpty else { return 0 }
        let done = relevant.filter { $0.status == FuzzyStatus.done }.count
        return Double(done) / Double(relevant.count)
    }

    static func averageEarlyDays(_ fuzzies: [FuzzyEvent]) -> Double? {
        let done = fuzzies.filter { $0.status == FuzzyStatus.done && $0.completedAt != nil }
        guard !done.isEmpty else { return nil }
        let values = done.map { event -> Double in
            Double(Clock.daysBetween(event.completedAt ?? Date(), event.latestDate))
        }
        return values.reduce(0, +) / Double(values.count)
    }
}
