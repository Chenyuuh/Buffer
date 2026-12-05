import Foundation
import UserNotifications

@MainActor
final class ReminderService {
    static let shared = ReminderService()
    private let center = UNUserNotificationCenter.current()

    struct Entry: Equatable {
        var id: String
        var date: Date
        var title: String
        var body: String = ""
        var sound = true
    }

    func requestAuthorization() async -> Bool {
        (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    func authorizationStatus() async -> UNAuthorizationStatus {
        await center.notificationSettings().authorizationStatus
    }

    func schedule(_ entries: [Entry]) async {
        let status = await authorizationStatus()
        guard !Task.isCancelled else { return }
        let pending = await center.pendingNotificationRequests()
        guard !Task.isCancelled else { return }
        let managed = pending.filter {
            $0.identifier.hasPrefix("exact-") || $0.identifier.hasPrefix("fuzzy-") || $0.identifier.hasPrefix("daily-digest")
        }
        let future = entries.filter { $0.date > Date() }.sorted { ($0.date, $0.id) < ($1.date, $1.id) }
        let selected = future.prefix(max(0, 60 - (pending.count - managed.count)))
        let ids = Set(selected.map(\.id))
        center.removePendingNotificationRequests(withIdentifiers: managed.filter { !ids.contains($0.identifier) }.map(\.identifier))
        guard status == .authorized || status == .provisional || status == .ephemeral else { return }

        for entry in selected {
            guard !Task.isCancelled else { return }
            let content = UNMutableNotificationContent()
            content.title = entry.title
            content.body = entry.body
            if entry.sound { content.sound = .default }
            var parts = Clock.localCalendar.dateComponents([.year, .month, .day, .hour, .minute], from: entry.date)
            parts.second = 0
            let trigger = UNCalendarNotificationTrigger(dateMatching: parts, repeats: false)
            let request = UNNotificationRequest(identifier: entry.id, content: content, trigger: trigger)
            try? await center.add(request)
        }
    }

    static func entries(exacts: [ExactEvent], fuzzies: [FuzzyEvent], includeExact: Bool,
                        includeFuzzy: Bool, includeDigest: Bool) -> [Entry] {
        let calendar = Clock.localCalendar
        let active = fuzzies.filter(\.isActive)
        let today = Clock.today()
        let todayEpoch = Clock.epochDay(today)
        func morning(_ epoch: Int64) -> Date? {
            guard let day = calendar.date(byAdding: .day, value: Int(epoch - todayEpoch), to: today) else { return nil }
            return calendar.date(bySettingHour: 8, minute: 30, second: 0, of: day)
        }

        var result: [Entry] = []
        if includeExact {
            for event in exacts where !event.done && event.reminderOffsetMinutes >= 0 {
                let fire = event.startAt.addingTimeInterval(-TimeInterval(event.reminderOffsetMinutes) * 60)
                result.append(Entry(id: "exact-\(event.id)", date: fire, title: event.title,
                                    body: "\(Clock.timeText(event.startAt))–\(Clock.timeText(event.endAt))"))
            }
        }
        if includeFuzzy {
            for event in active {
                let earliest = event.earliestEpochDay
                let latest = event.latestEpochDay
                guard latest >= earliest, latest >= todayEpoch else { continue }
                let span = Double(latest - earliest)
                let stages: [(Int64, String)] = [
                    (earliest, "窗口开了"), (earliest + Int64(ceil(span * 0.60)), "过半了"),
                    (earliest + Int64(ceil(span * 0.85)), "快到最后"), (latest, "今天是最后一天")
                ]
                var used = Set<Int64>()
                for (day, title) in stages.reversed() where day >= todayEpoch {
                    guard used.insert(day).inserted, let fire = morning(day) else { continue }
                    result.append(Entry(id: "fuzzy-\(event.id)-\(day)", date: fire,
                                        title: "\(title)：\(event.title)", sound: day == latest))
                }
            }
        }
        if includeDigest {
            for offset in 0..<7 {
                let epoch = todayEpoch + Int64(offset)
                guard let fire = morning(epoch) else { continue }
                let scheduled = exacts.filter { $0.overlaps(fire) }.sorted { $0.startAt < $1.startAt }
                let available = active.filter { $0.earliestEpochDay <= epoch && epoch <= $0.latestEpochDay }
                    .sorted { $0.latestEpochDay < $1.latestEpochDay }
                let headlines = scheduled.prefix(3).map { "\(Clock.timeText($0.startAt)) \($0.title)" }
                    + available.prefix(2).map { $0.title }
                result.append(Entry(id: "daily-digest-\(epoch)", date: fire, title: "今天",
                                    body: headlines.isEmpty ? "今天没有安排" : headlines.joined(separator: "\n")))
            }
        }
        return result.sorted { $0.id < $1.id }
    }
}
