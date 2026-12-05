import Foundation

/// 一句自然语言 → 若干条草稿（和安卓 `domain/QuickAddParser.kt` 同一套规则）。
/// 认出钟点的进精确日程，只认出日期的进缓冲池，什么都没认出的兜底为「今天的缓冲」。
struct QuickDraft: Identifiable, Equatable {
    let id = UUID()
    var title: String
    var date: Date
    var startMinute: Int?
    var endMinute: Int?

    var isExact: Bool { startMinute != nil }

    /// 精确草稿的开始时间；缓冲草稿返回当天 00:00。
    var startAt: Date {
        var comps = Clock.localCalendar.dateComponents([.year, .month, .day], from: date)
        comps.hour = (startMinute ?? 0) / 60
        comps.minute = (startMinute ?? 0) % 60
        return Clock.localCalendar.date(from: comps) ?? date
    }

    var endAt: Date {
        let minutes = max((endMinute ?? 0) - (startMinute ?? 0), 30)
        return startAt.addingTimeInterval(Double(minutes) * 60)
    }

    var timeText: String {
        guard let startMinute else { return Clock.monthDay(date) }
        if let endMinute {
            return "\(clock(startMinute)) – \(clock(endMinute))"
        }
        return clock(startMinute)
    }

    private func clock(_ minute: Int) -> String {
        String(format: "%02d:%02d", (minute / 60) % 24, minute % 60)
    }
}

enum QuickAddParser {

    static func parse(_ input: String, today: Date = Clock.today()) -> [QuickDraft] {
        let cleaned = input.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty else { return [] }

        var drafts: [QuickDraft] = []
        var carriedDate: Date? = nil
        let todayStart = Clock.startOfDay(today)

        for raw in split(cleaned) {
            let sentence = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !sentence.isEmpty else { continue }

            let date = extractDate(sentence, today: todayStart) ?? carriedDate ?? todayStart
            if extractDate(sentence, today: todayStart) != nil {
                carriedDate = date
            }

            let range = extractTimeRange(sentence)
            let title = cleanupTitle(sentence, range: range.texts)
            let name = title.isEmpty ? "新事项" : title

            if let start = range.start {
                drafts.append(QuickDraft(title: name, date: date, startMinute: start, endMinute: range.end))
            } else {
                drafts.append(QuickDraft(title: name, date: date))
            }
        }

        return drafts
    }

    // MARK: - 分句

    private static func split(_ input: String) -> [String] {
        var parts: [String] = []
        var current = ""
        let separators: Set<Character> = ["，", ",", "、", "；", ";", "。", "\n"]
        for ch in input {
            if separators.contains(ch) {
                if !current.trimmingCharacters(in: .whitespaces).isEmpty { parts.append(current) }
                current = ""
            } else {
                current.append(ch)
            }
        }
        if !current.trimmingCharacters(in: .whitespaces).isEmpty { parts.append(current) }
        return parts
    }

    // MARK: - 日期

    private static func extractDate(_ sentence: String, today: Date) -> Date? {
        let cal = Clock.localCalendar
        func offset(_ days: Int) -> Date {
            cal.date(byAdding: .day, value: days, to: today) ?? today
        }

        if sentence.contains("大后天") { return offset(3) }
        if sentence.contains("后天") { return offset(2) }
        if sentence.contains("明天") || sentence.contains("明日") { return offset(1) }
        if sentence.contains("今天") || sentence.contains("今日") { return today }

        // 下周X / 这周X / 周X
        let weekdayMap: [Character: Int] = ["一": 2, "二": 3, "三": 4, "四": 5, "五": 6, "六": 7, "日": 1, "天": 1]
        if let range = sentence.range(of: "(下|这|本)?(周|星期|礼拜)([一二三四五六日天])", options: .regularExpression) {
            let token = String(sentence[range])
            if let last = token.last, let target = weekdayMap[last] {
                let current = cal.component(.weekday, from: today)
                var delta = target - current
                if delta < 0 { delta += 7 }
                if token.hasPrefix("下") && delta == 0 { delta = 7 }
                return offset(delta)
            }
        }

        // 周末
        if let range = sentence.range(of: "周末", options: .regularExpression) {
            _ = range
            let current = cal.component(.weekday, from: today)
            var delta = 7 - current // 周日
            if delta < 0 { delta += 7 }
            if delta == 0 { delta = 7 }
            return offset(delta)
        }

        // X月X日 / X月X号
        if let range = sentence.range(of: "(\\d{1,2})月(\\d{1,2})[日号]", options: .regularExpression) {
            let token = String(sentence[range])
            let digits = token.components(separatedBy: CharacterSet.decimalDigits.inverted).filter { !$0.isEmpty }
            if digits.count >= 2, let month = Int(digits[0]), let day = Int(digits[1]) {
                var comps = cal.dateComponents([.year], from: today)
                comps.month = month
                comps.day = day
                if let date = cal.date(from: comps) {
                    return date < today ? (cal.date(byAdding: .year, value: 1, to: date) ?? date) : date
                }
            }
        }

        // 单独的 X号 / X日（不带月份，落在本月或下月）
        if let range = sentence.range(of: "(\\d{1,2})[日号]", options: .regularExpression) {
            let digits = String(sentence[range]).filter { $0.isNumber }
            if let day = Int(digits) {
                var comps = cal.dateComponents([.year, .month], from: today)
                comps.day = day
                if let date = cal.date(from: comps) {
                    return date < today ? (cal.date(byAdding: .month, value: 1, to: date) ?? date) : date
                }
            }
        }

        return nil
    }

    // MARK: - 时间

    private struct TimeRange {
        var start: Int?
        var end: Int?
        var texts: [String] = []
    }

    private static func extractTimeRange(_ sentence: String) -> TimeRange {
        var result = TimeRange()

        // 24 小时制：14:30 / 9:00
        if let range = sentence.range(of: "(\\d{1,2}):(\\d{2})", options: .regularExpression) {
            let token = String(sentence[range])
            let parts = token.split(separator: ":").compactMap { Int($0) }
            if parts.count == 2 {
                result.start = ((parts[0] % 24) * 60 + min(parts[1], 59))
                result.texts.append(token)
            }
        } else if let match = chineseClock(in: sentence) {
            result.start = match.minute
            result.texts.append(match.text)
        }

        // 结束时间：到 / 至 / ～ / -
        if let start = result.start {
            let tail = sentence
            let pattern = "(?:到|至|～|~|-|—)\\s*([^\\s，,。；;]{1,8})"
            if let range = tail.range(of: pattern, options: .regularExpression) {
                let token = String(tail[range])
                let timePart = token.drop { !$0.isNumber && !"零一二三四五六七八九十".contains($0) }
                if let match = chineseClock(in: String(timePart)) {
                    result.end = match.minute
                    result.texts.append(token)
                } else if let range24 = token.range(of: "(\\d{1,2}):(\\d{2})", options: .regularExpression) {
                    let parts = String(token[range24]).split(separator: ":").compactMap { Int($0) }
                    if parts.count == 2, let _ = start as Int? {
                        result.end = (parts[0] % 24) * 60 + min(parts[1], 59)
                        result.texts.append(String(token[range24]))
                    }
                }
            }
            if let end = result.end, end <= start {
                result.end = min(start + 60, 23 * 60 + 59)
            }
        }

        return result
    }

    /// 中文钟点：下午 3 点 / 晚上 7 点半 / 早上 9 点一刻 / 10 点 30 分
    private static func chineseClock(in sentence: String) -> (minute: Int, text: String)? {
        let pattern = "(凌晨|早上|上午|中午|下午|傍晚|晚上|夜里|晚)?\\s*(\\d{1,2})\\s*点\\s*(半|一刻|三刻|\\d{1,2}\\s*分)?"
        guard let range = sentence.range(of: pattern, options: .regularExpression) else { return nil }
        let text = String(sentence[range])

        let period = ["凌晨", "早上", "上午", "中午", "下午", "傍晚", "晚上", "夜里", "晚"].first { text.hasPrefix($0) } ?? ""
        let numbers = text.components(separatedBy: CharacterSet.decimalDigits.inverted).filter { !$0.isEmpty }
        guard let hourRaw = numbers.first.flatMap(Int.init) else { return nil }

        var hour = hourRaw % 24
        var minute = 0
        if text.contains("半") {
            minute = 30
        } else if text.contains("一刻") {
            minute = 15
        } else if text.contains("三刻") {
            minute = 45
        } else if numbers.count >= 2, text.contains("分"), let m = Int(numbers[1]) {
            minute = min(m, 59)
        }

        if ["下午", "傍晚", "晚上", "晚", "夜里"].contains(period), hour < 12 {
            hour += 12
        }
        if period == "中午", hour < 11 {
            hour += 12
        }
        if period == "凌晨", hour == 12 {
            hour = 0
        }

        return (hour * 60 + minute, text)
    }

    // MARK: - 标题

    private static func cleanupTitle(_ sentence: String, range: TimeRange) -> String {
        var text = sentence
        for token in range.texts {
            text = text.replacingOccurrences(of: token, with: "")
        }
        let words = [
            "今天", "明天", "明日", "后天", "大后天", "上午", "下午", "中午", "早上", "晚上", "傍晚", "夜里",
            "下周", "这周", "本周", "周末", "星期", "礼拜",
            "然后", "记得", "帮我", "提醒我", "我要", "要", "去", "在", "点", "分", "半"
        ]
        for word in words {
            text = text.replacingOccurrences(of: word, with: "")
        }
        text = text.replacingOccurrences(of: "\\d{1,2}月\\d{1,2}[日号]", with: "", options: .regularExpression)
        text = text.replacingOccurrences(of: "\\d{1,2}号", with: "", options: .regularExpression)
        text = text.replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
        text = text.trimmingCharacters(in: CharacterSet(charactersIn: " ，,、:：-—~～"))
        return text
    }
}
