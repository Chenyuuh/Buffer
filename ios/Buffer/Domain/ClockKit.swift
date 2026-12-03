import Foundation

// MARK: - 紧迫度

enum UrgencyStage: String, CaseIterable {
    case notStarted = "NOT_STARTED"
    case calm = "CALM"
    case consider = "CONSIDER"
    case soon = "SOON"
    case urgent = "URGENT"
    case overdue = "OVERDUE"

    var hint: String {
        switch self {
        case .notStarted: return "还没到窗口，先记着"
        case .calm: return "还早呢，不急"
        case .consider: return "可以找时间做了"
        case .soon: return "这几天安排一下吧"
        case .urgent: return "窗口快关了，今天就做？"
        case .overdue: return "窗口已经过了，还能补"
        }
    }

    var short: String {
        switch self {
        case .notStarted: return "未开始"
        case .calm: return "还早"
        case .consider: return "差不多了"
        case .soon: return "该做了"
        case .urgent: return "快到期"
        case .overdue: return "已超期"
        }
    }
}

struct Urgency {
    var progress: Double      // 0...1
    var stage: UrgencyStage
    var daysLeft: Int
    var daysToStart: Int
    var totalDays: Int

    var inWindow: Bool { daysToStart <= 0 && daysLeft >= 0 }
}

// MARK: - 日期工具
//
// 与安卓保持一致：模糊日程的窗口用「epochDay」整数存储（UTC 日序），
// 与设备时区无关；显示时把 epochDay 当作"民用日期"用 UTC 日历格式化。

enum Clock {

    static var utcCalendar: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "UTC") ?? .current
        c.locale = Locale(identifier: "zh_CN")
        c.firstWeekday = 2
        return c
    }

    static var localCalendar: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone.current
        c.locale = Locale(identifier: "zh_CN")
        c.firstWeekday = 2
        return c
    }

    static func startOfDay(_ date: Date) -> Date {
        localCalendar.startOfDay(for: date)
    }

    static func today() -> Date { startOfDay(Date()) }

    // MARK: epochDay（民用日序，和安卓一致）

    /// Date → epochDay。
    /// 必须先在「本地日历」里取年月日，再用 UTC 日历把这个民用日换成天数：
    /// 直接 `floor(unixTime / 86400)` 拿到的是 UTC 日序，本地 00:00（上海 = UTC 前一天 16:00）
    /// 会落成前一天 —— 于是 DatePicker 选了 12/1、存进去变成 11/30。
    /// 安卓这边是 `LocalDate.toEpochDay()`，天然没有时区问题。
    static func epochDay(_ date: Date) -> Int64 {
        let parts = localCalendar.dateComponents([.year, .month, .day], from: date)
        var comps = DateComponents()
        comps.year = parts.year
        comps.month = parts.month
        comps.day = parts.day
        guard let utcMidnight = utcCalendar.date(from: comps) else {
            return Int64((date.timeIntervalSince1970 / 86_400).rounded(.down))
        }
        return Int64((utcMidnight.timeIntervalSince1970 / 86_400).rounded(.down))
    }

    static func epochDayToday() -> Int64 { epochDay(Date()) }

    /// epochDay → 该日的 00:00（UTC，仅用于格式化取年月日）
    static func civilDate(_ day: Int64) -> Date {
        Date(timeIntervalSince1970: Double(day) * 86_400)
    }

    static func day(_ date: Date) -> Int64 { epochDay(date) }

    /// 两个日期相差的自然日
    static func daysBetween(_ from: Date, _ to: Date) -> Int {
        Int(epochDay(to) - epochDay(from))
    }

    static func daysBetween(epochDay a: Int64, _ b: Int64) -> Int { Int(b - a) }

    static func addDays(_ days: Int, to day: Int64) -> Int64 { day + Int64(days) }

    static func merge(day: Date, time: Date) -> Date {
        let dc = localCalendar.dateComponents([.year, .month, .day], from: day)
        let tc = localCalendar.dateComponents([.hour, .minute], from: time)
        var comps = DateComponents()
        comps.year = dc.year; comps.month = dc.month; comps.day = dc.day
        comps.hour = tc.hour; comps.minute = tc.minute
        return localCalendar.date(from: comps) ?? day
    }

    // MARK: 格式化

    private static func formatter(_ format: String, utc: Bool = false) -> DateFormatter {
        let f = DateFormatter()
        f.locale = Locale(identifier: "zh_CN")
        f.dateFormat = format
        if utc { f.timeZone = TimeZone(identifier: "UTC") }
        return f
    }

    static func hm(_ date: Date) -> String { formatter("HH:mm").string(from: date) }
    static func md(_ date: Date) -> String { formatter("M/d").string(from: date) }
    static func mdUTC(_ date: Date) -> String { formatter("M/d", utc: true).string(from: date) }
    static func monthDay(_ date: Date) -> String { formatter("M月d日").string(from: date) }
    static func monthDayUTC(_ date: Date) -> String { formatter("M月d日", utc: true).string(from: date) }

    static func dayText(_ day: Int64) -> String { monthDayUTC(civilDate(day)) }
    static func dayTextShort(_ day: Int64) -> String { mdUTC(civilDate(day)) }

    /// 便捷入口：传真实 Date（本地时区的一个瞬间），按本地日历格式化。
    /// 不能先转 epochDay 再走 UTC：本地 00:00 在上海是 UTC 前一天 16:00，会少一天。
    static func dayText(_ date: Date) -> String { monthDay(date) }

    /// 给人看的星期：一律用 localCalendar。
    /// 旧实现是 `weekdayOf(civilDay: epochDay(date))`，而 epochDay 是 UTC 日序，
    /// 于是本地 2026-12-01 00:00 被算成 11-30，星期整体错一天。
    static func weekday(_ date: Date) -> String {
        let names = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"]
        let idx = localCalendar.component(.weekday, from: date) - 1
        return names[max(0, min(6, idx))]
    }

    /// epochDay（UTC 日序）→ 星期：纯日期数学，必须用 UTC 日历，和 epochDay 的口径一致。
    static func weekdayOf(civilDay day: Int64) -> String {
        let names = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"]
        let idx = utcCalendar.component(.weekday, from: civilDate(day)) - 1
        return names[max(0, min(6, idx))]
    }

    static func dayTextWithWeekday(_ day: Int64) -> String {
        "\(dayText(day)) \(weekdayOf(civilDay: day))"
    }

    /// 首页那种「12月1日 周二」：日期和星期都按本地时区取。
    static func monthDayWithWeekday(_ date: Date) -> String {
        "\(monthDay(date)) \(weekday(date))"
    }

    static func greeting(hour: Int = localCalendar.component(.hour, from: Date())) -> String {
        switch hour {
        case 5..<9: return "早上好"
        case 9..<12: return "上午好"
        case 12..<14: return "中午好"
        case 14..<18: return "下午好"
        case 18..<23: return "晚上好"
        default: return "夜深了"
        }
    }

    static func durationText(_ minutes: Int) -> String {
        if minutes < 60 { return "\(minutes) 分钟" }
        let h = minutes / 60
        let m = minutes % 60
        return m == 0 ? "\(h) 小时" : "\(h) 小时 \(m) 分"
    }

    static func daysLeftText(_ days: Int) -> String {
        if days > 0 { return "还有 \(days) 天" }
        if days == 0 { return "今天到期" }
        return "窗口已过 \(-days) 天"
    }
}

// MARK: - 紧迫度计算

extension FuzzyEvent {
    var earliestDate: Date { Clock.civilDate(earliestEpochDay) }
    var latestDate: Date { Clock.civilDate(latestEpochDay) }
    var isActive: Bool { status == FuzzyStatus.active }

    /// 时间口径的紧迫度
    func urgency(today: Int64 = Clock.epochDayToday()) -> Urgency {
        let total = max(Int(latestEpochDay - earliestEpochDay), 1)
        let elapsed = Double(today - earliestEpochDay)
        let progress = min(max(elapsed / Double(total), 0), 1)
        let daysLeft = Int(latestEpochDay - today)
        let daysToStart = Int(earliestEpochDay - today)

        let stage: UrgencyStage
        if daysLeft < 0 {
            stage = .overdue
        } else if daysToStart > 0 {
            stage = .notStarted
        } else if progress < 0.30 {
            stage = .calm
        } else if progress < 0.60 {
            stage = .consider
        } else if progress < 0.85 {
            stage = .soon
        } else {
            stage = .urgent
        }

        return Urgency(progress: progress, stage: stage, daysLeft: daysLeft, daysToStart: daysToStart, totalDays: total)
    }

    /// 有效紧迫度：手动值优先，其余字段仍按时间算
    func effectiveUrgency(today: Int64 = Clock.epochDayToday()) -> Urgency {
        var u = urgency(today: today)
        guard let manual = manualProgress else { return u }
        let p = min(max(manual, 0), 1)
        u.progress = p
        if u.daysLeft < 0 {
            u.stage = .overdue
        } else if p < 0.30 {
            u.stage = .calm
        } else if p < 0.60 {
            u.stage = .consider
        } else if p < 0.85 {
            u.stage = .soon
        } else {
            u.stage = .urgent
        }
        return u
    }

    /// 便捷入口：直接传 Date 的 today
    func effectiveUrgency(today date: Date) -> Urgency {
        effectiveUrgency(today: Clock.epochDay(date))
    }
}

extension ExactEvent {
    func overlaps(_ day: Date) -> Bool {
        let start = Clock.startOfDay(day)
        guard let end = Clock.localCalendar.date(byAdding: .day, value: 1, to: start) else { return false }
        return startAt < end && endAt > start
    }

    var durationText: String { Clock.durationText(durationMinutes) }
}
