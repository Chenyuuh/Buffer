import Foundation
import UserNotifications

/// 本地通知：精确日程「到点前一次」+ 缓冲事项「窗口过半 / 快结束」+ 每天 8:30 一句话摘要。
@MainActor
final class ReminderService {
    static let shared = ReminderService()
    private let center = UNUserNotificationCenter.current()

    private enum ID {
        static func exact(_ id: UUID) -> String { "exact-\(id.uuidString)" }
        static func fuzzy(_ id: UUID) -> String { "fuzzy-\(id.uuidString)" }
        static let digest = "daily-digest"
    }

    func requestAuthorization() async -> Bool {
        do {
            return try await center.requestAuthorization(options: [.alert, .sound, .badge])
        } catch {
            return false
        }
    }

    func authorizationStatus() async -> UNAuthorizationStatus {
        await center.notificationSettings().authorizationStatus
    }

    /// 重新排全部「精确日程」提醒（通常在一次保存之后调用）
    func reschedule(_ events: [ExactEvent], enabled: Bool) async {
        let pending = await center.pendingNotificationRequests()
        for request in pending where request.identifier.hasPrefix("exact-") {
            center.removePendingNotificationRequests(withIdentifiers: [request.identifier])
        }
        guard enabled else { return }

        for event in events where !event.done && !event.repeatRule.isEmpty {
            guard event.repeatRule == "NONE" else { continue }
            let fireDate = event.startAt.addingTimeInterval(TimeInterval(-event.reminderOffsetMinutes * 60))
            guard fireDate > Date() else { continue }

            let content = UNMutableNotificationContent()
            content.title = event.title
            content.body = Clock.timeText(event.startAt) + " – " + Clock.timeText(event.endAt)
            content.sound = .default
            content.userInfo = ["eventID": event.id.uuidString]

            let trigger = UNCalendarNotificationTrigger(
                dateMatching: Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: fireDate),
                repeats: false
            )
            let request = UNNotificationRequest(identifier: ID.exact(event.id), content: content, trigger: trigger)
            try? await center.add(request)
        }
    }

    func cancel(_ eventID: UUID) {
        center.removePendingNotificationRequests(withIdentifiers: [ID.exact(eventID)])
    }

    /// 每天 8:30 的摘要：先取消旧的再登记新的（重复触发）
    func scheduleDigest(enabled: Bool) {
        center.removePendingNotificationRequests(withIdentifiers: [ID.digest])
        guard enabled else { return }

        let content = UNMutableNotificationContent()
        content.title = "今天"
        content.body = "打开 Buffer 看看今天的安排"
        content.sound = .default

        var components = DateComponents()
        components.hour = 8
        components.minute = 30
        let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: true)
        Task {
            try? await center.add(UNNotificationRequest(identifier: ID.digest, content: content, trigger: trigger))
        }
    }
}
