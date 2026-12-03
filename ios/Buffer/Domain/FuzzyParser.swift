import Foundation

// MARK: - 时间窗口解析（期限模型）

enum SpanUnit: String, CaseIterable {
    case day, week, month, quarter, halfYear, year

    var label: String {
        switch self {
        case .day: return "天"
        case .week: return "周"
        case .month: return "个月"
        case .quarter: return "个季度"
        case .halfYear: return "半年"
        case .year: return "年"
        }
    }

    var days: Double {
        switch self {
        case .day: return 1
        case .week: return 7
        case .month: return 30
        case .quarter: return 91
        case .halfYear: return 183
        case .year: return 365
        }
    }
}

struct Span: Equatable {
    var unit: SpanUnit
    var amount: Double
    var earliestDays: Int
    var latestDays: Int

    var label: String {
        if unit == .halfYear { return "半年" }
        if amount == 1 { return "1 \(unit.label)" }
        return "\(Int(amount)) \(unit.label)"
    }

    var totalDays: Int { latestDays - earliestDays }
}

enum FuzzyParser {
    /// 宽限期：周期越短越不允许拖
    static func slack(of spanDays: Double) -> Int {
        switch spanDays {
        case ..<3: return 0
        case ..<10: return 1
        case ..<45: return 3
        case ..<120: return 5
        default: return 7
        }
    }

    /// 期限模型：最早 = 今天，最晚 = 今天 + N + 宽限
    static func span(of unit: SpanUnit, amount: Double) -> Span {
        let days = unit.days * amount
        let latest = Int(days.rounded()) + slack(of: days)
        return Span(unit: unit, amount: amount, earliestDays: 0, latestDays: max(latest, 1))
    }

    static let defaultSpan = span(of: .week, amount: 2)

    /// 由窗口反推一个用于回显的 Span（不参与计算）
    static func spanOfWindow(earliest: Int64, latest: Int64) -> Span {
        let total = Int(max(latest - earliest, 1))
        if total <= 4 { return Span(unit: .day, amount: Double(total), earliestDays: 0, latestDays: total) }
        if total <= 10 { return Span(unit: .week, amount: max(1, (Double(total) / 7).rounded()), earliestDays: 0, latestDays: total) }
        return Span(unit: .month, amount: max(1, (Double(total) / 30).rounded()), earliestDays: 0, latestDays: total)
    }

    /// 返回 (最早 epochDay, 最晚 epochDay)
    static func apply(_ span: Span, today: Int64 = Clock.epochDayToday()) -> (Int64, Int64) {
        (today + Int64(span.earliestDays), today + Int64(span.latestDays))
    }

    static let presets: [String] = ["3 天", "1 周", "2 周", "1 个月", "3 个月", "半年", "1 年"]

    static func preset(_ label: String) -> Span? {
        switch label.replacingOccurrences(of: " ", with: "") {
        case "3天": return span(of: .day, amount: 3)
        case "1周": return span(of: .week, amount: 1)
        case "2周": return span(of: .week, amount: 2)
        case "1个月": return span(of: .month, amount: 1)
        case "3个月": return span(of: .month, amount: 3)
        case "半年": return span(of: .halfYear, amount: 1)
        case "1年": return span(of: .year, amount: 1)
        default: return nil
        }
    }

    private static let chineseDigits = "零一二三四五六七八九"

    static func chineseNumber(_ text: String) -> Double? {
        let trimmed = text.trimmingCharacters(in: .whitespaces)
        if let value = Double(trimmed) { return value }
        if trimmed == "半" { return 0.5 }
        if trimmed == "几" { return 3 }

        var section = 0.0
        var hasDigit = false

        for ch in trimmed {
            if let idx = chineseDigits.firstIndex(of: ch) {
                let value = Double(chineseDigits.distance(from: chineseDigits.startIndex, to: idx))
                section = section * 10 + value
                hasDigit = true
            } else if ch == "十" {
                section = (section == 0 ? 1 : section) * 10
                hasDigit = true
            } else if ch == "百" {
                section = (section == 0 ? 1 : section) * 100
                hasDigit = true
            } else if ch == "两" {
                section = section * 10 + 2
                hasDigit = true
            } else {
                return nil
            }
        }

        return hasDigit ? section : nil
    }

    /// 解析「1 个月」「两周」「三天」这类说法
    static func parse(_ input: String) -> Span? {
        let text = input.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return nil }

        let pattern = "(\\d+(?:\\.\\d+)?|[零一二三四五六七八九十百两半几]+)\\s*(?:个)?\\s*(个季度|季度|个月|星期|礼拜|月|周|天|日|年)"
        guard let regex = try? NSRegularExpression(pattern: pattern) else { return nil }
        let range = NSRange(text.startIndex..., in: text)
        guard let match = regex.firstMatch(in: text, range: range),
              match.numberOfRanges >= 3,
              let amountRange = Range(match.range(at: 1), in: text),
              let unitRange = Range(match.range(at: 2), in: text),
              let amount = chineseNumber(String(text[amountRange]))
        else { return nil }

        let unitText = String(text[unitRange])
        let unit: SpanUnit
        switch unitText {
        case "天", "日": unit = .day
        case "周", "星期", "礼拜": unit = .week
        case "月", "个月": unit = .month
        case "季度", "个季度": unit = .quarter
        case "年": unit = .year
        default: unit = .day
        }

        return span(of: unit, amount: amount)
    }

    static func windowText(earliest: Int64, latest: Int64) -> String {
        "\(Clock.dayTextShort(earliest)) – \(Clock.dayTextShort(latest)) · 共 \(max(latest - earliest + 1, 1)) 天"
    }
}
