import SwiftUI

// MARK: - Brand 的水位色调与标签色

extension Brand {
    /// 三档水色：还早＝薄荷、差不多了＝琥珀、该做了（含超期）＝珊瑚
    static func waterTone(_ stage: UrgencyStage) -> (water: Color, deep: Color, pale: Color) {
        switch stage {
        case .notStarted, .calm:
            return (Color(hex: 0x6FD3AE), Color(hex: 0x4AC097), Color(hex: 0x9BE7C9))
        case .consider, .soon:
            return (Color(hex: 0xF8C33A), Color(hex: 0xE0A824), Color(hex: 0xFFD978))
        case .urgent, .overdue:
            return (Color(hex: 0xF67C6E), Color(hex: 0xE56456), Color(hex: 0xFFA79B))
        }
    }

    /// 标签色：ARGB 整数（安卓备份里的 color 字段）→ Color
    static func tagColor(argb: Int64) -> Color {
        let value = UInt32(truncatingIfNeeded: argb)
        let alpha = Double((value >> 24) & 0xFF) / 255
        let red = Double((value >> 16) & 0xFF) / 255
        let green = Double((value >> 8) & 0xFF) / 255
        let blue = Double(value & 0xFF) / 255
        return Color(.sRGB, red: red, green: green, blue: blue, opacity: alpha == 0 ? 1 : alpha)
    }

    static let tagFallback = Color(hex: 0x9AA09D)
}

// MARK: - Clock 的补充入口

extension Clock {
    /// 周/日统计用的日历（默认跟随系统区域）
    static var calendar: Calendar { localCalendar }

    /// "09:30" 形式的时刻文本
    static func timeText(_ date: Date) -> String { hm(date) }

    /// 一条缓冲事项的窗口文本，如 "11/30 – 12/17 · 共 18 天"
    static func windowText(earliest: Int64, latest: Int64) -> String {
        FuzzyParser.windowText(earliest: earliest, latest: latest)
    }
}
