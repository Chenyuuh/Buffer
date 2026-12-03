import SwiftUI
import SwiftData

/// 月份网格 + 当天安排
struct CalendarSheet: View {
    var initialDay: Date = Date()
    var onPick: (Date) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var month: Date = Date()
    @State private var pickedDay: Date?

    private var calendar: Calendar { Calendar.current }

    var body: some View {
        VStack(spacing: 0) {
            header
            weekdayRow
            grid
            Spacer(minLength: 8)
            legend
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 14)
        .presentationDetents([.height(560), .large])
        .presentationBackground(.thinMaterial)
        .onAppear {
            month = calendar.dateInterval(of: .month, for: initialDay)?.start ?? initialDay
        }
    }

    private var header: some View {
        HStack {
            Button {
                month = calendar.date(byAdding: .month, value: -1, to: month) ?? month
            } label: {
                Image(systemName: "chevron.left").font(.system(size: 14, weight: .semibold))
            }
            Spacer()
            Text(monthTitle)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(Brand.ink)
            Spacer()
            Button {
                month = calendar.date(byAdding: .month, value: 1, to: month) ?? month
            } label: {
                Image(systemName: "chevron.right").font(.system(size: 14, weight: .semibold))
            }
        }
        .tint(Brand.ink)
        .padding(.bottom, 10)
    }

    private var monthTitle: String {
        let c = calendar.dateComponents([.year, .month], from: month)
        return "\(c.year ?? 2026) 年 \(c.month ?? 1) 月"
    }

    private var weekdayRow: some View {
        HStack(spacing: 0) {
            ForEach(["一", "二", "三", "四", "五", "六", "日"], id: \.self) { label in
                Text(label)
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(Brand.ink.opacity(0.45))
                    .frame(maxWidth: .infinity)
            }
        }
        .padding(.bottom, 4)
    }

    private var grid: some View {
        let days = monthDays
        return LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 7), spacing: 6) {
            ForEach(Array(days.enumerated()), id: \.offset) { _, day in
                if let day {
                    DayCell(day: day, isToday: calendar.isDateInToday(day), isSelected: pickedDay.map { calendar.isDate($0, inSameDayAs: day) } ?? false) {
                        onPick(day)
                        dismiss()
                    }
                } else {
                    Color.clear.frame(height: 42)
                }
            }
        }
    }

    /// 前面补 nil 对齐周一
    private var monthDays: [Date?] {
        guard let interval = calendar.dateInterval(of: .month, for: month) else { return [] }
        let first = interval.start
        let weekday = (calendar.component(.weekday, from: first) + 5) % 7
        let count = calendar.range(of: .day, in: .month, for: first)?.count ?? 30
        var result = Array<Date?>(repeating: nil, count: weekday)
        for offset in 0..<count {
            if let date = calendar.date(byAdding: .day, value: offset, to: first) {
                result.append(date)
            }
        }
        return result
    }

    private var legend: some View {
        HStack(spacing: 16) {
            Label {
                Text("有精确日程").font(.system(size: 11)).foregroundStyle(Brand.ink.opacity(0.5))
            } icon: {
                Circle().fill(Brand.blue).frame(width: 6, height: 6)
            }
            Label {
                Text("缓冲窗口内").font(.system(size: 11)).foregroundStyle(Brand.ink.opacity(0.5))
            } icon: {
                Circle().fill(Brand.green).frame(width: 6, height: 6)
            }
            Spacer()
        }
    }
}

private struct DayCell: View {
    var day: Date
    var isToday: Bool
    var isSelected: Bool
    var onTap: () -> Void

    private var calendar: Calendar { Calendar.current }

    var body: some View {
        Button(action: onTap) {
            VStack(spacing: 3) {
                Text("\(calendar.component(.day, from: day))")
                    .font(.system(size: 15, weight: isToday ? .bold : .regular))
                    .foregroundStyle(isToday ? Color.white : Brand.ink.opacity(0.85))
                Circle()
                    .fill(isToday ? Color.white.opacity(0.6) : Color.clear)
                    .frame(width: 3, height: 3)
            }
            .frame(maxWidth: .infinity, minHeight: 42)
            .background {
                if isToday {
                    RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Brand.green)
                } else if isSelected {
                    RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Brand.green.opacity(0.16))
                }
            }
        }
        .buttonStyle(.plain)
    }
}
