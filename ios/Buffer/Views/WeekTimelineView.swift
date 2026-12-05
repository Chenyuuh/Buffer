import SwiftUI
import SwiftData

/// 统计 → 周历：一周一条时间轴，点某天在下方列出当天记录。
struct WeekTimelineView: View {
    var weekStartsMonday: Bool
    var onEditLog: (ActivityLog) -> Void
    @Query(sort: \ActivityLog.occurredAt, order: .reverse) private var logs: [ActivityLog]
    @Query(sort: \Tag.sortOrder) private var tags: [Tag]

    @State private var weekOffset = 0
    @State private var selectedDay: Date?

    private let gutter: CGFloat = 34

    private var weekStart: Date {
        let cal = Clock.localCalendar
        let today = Clock.today()
        let weekday = cal.component(.weekday, from: today) // 1 = Sunday
        let back = weekStartsMonday ? (weekday + 5) % 7 : weekday - 1
        let start = cal.date(byAdding: .day, value: -back, to: cal.startOfDay(for: today)) ?? today
        return cal.date(byAdding: .day, value: weekOffset * 7, to: start) ?? start
    }

    private var days: [Date] {
        let cal = Clock.localCalendar
        return (0..<7).compactMap { cal.date(byAdding: .day, value: $0, to: weekStart) }
    }

    private var weekLogs: [ActivityLog] {
        let start = weekStart
        let end = Clock.localCalendar.date(byAdding: .day, value: 7, to: start) ?? start
        return logs.filter { $0.occurredAt >= start && $0.occurredAt < end }
    }

    private var hourWindow: (start: Int, end: Int) {
        var start = 8
        var end = 22
        for log in weekLogs {
            let comps = Clock.localCalendar.dateComponents([.hour], from: log.occurredAt)
            let hour = comps.hour ?? 12
            start = min(start, hour)
            end = max(end, hour + 1)
        }
        return (max(0, start), min(24, max(end, start + 6)))
    }

    var body: some View {
        VStack(spacing: 14) {
            nav
            strip
            timeline
            if let day = selectedDay {
                dayList(day)
            }
        }
    }

    private var nav: some View {
        HStack {
            Button {
                Haptics.tick()
                withAnimation(Motion.base) {
                    weekOffset -= 1
                    selectedDay = nil
                }
            } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(Brand.ink.opacity(0.6))
                    .frame(width: 34, height: 34)
                    .glassPanel(in: Circle(), tier: .thin)
            }
            .buttonStyle(.plain)

            Spacer()

            Text("\(Clock.monthDay(weekStart)) – \(Clock.monthDay(days.last ?? weekStart))")
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(Brand.ink)

            Spacer()

            Button {
                Haptics.tick()
                withAnimation(Motion.base) {
                    weekOffset += 1
                    selectedDay = nil
                }
            } label: {
                Image(systemName: "chevron.right")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(Brand.ink.opacity(0.6))
                    .frame(width: 34, height: 34)
                    .glassPanel(in: Circle(), tier: .thin)
            }
            .buttonStyle(.plain)
        }
    }

    private var strip: some View {
        HStack(spacing: 0) {
            Color.clear.frame(width: gutter, height: 1)
            ForEach(days, id: \.timeIntervalSince1970) { day in
                let isToday = Clock.epochDay(day) == Clock.epochDayToday()
                Button {
                    Haptics.soft()
                    withAnimation(Motion.base) {
                        selectedDay = (selectedDay.map(Clock.epochDay) == Clock.epochDay(day)) ? nil : day
                    }
                } label: {
                    VStack(spacing: 4) {
                        Text("\(Clock.localCalendar.component(.day, from: day))")
                            .font(.system(size: 16, weight: isToday ? .bold : .medium))
                            .foregroundStyle(isToday ? Color.white : Brand.ink.opacity(0.7))
                            .frame(width: 32, height: 32)
                            .background {
                                if isToday {
                                    Circle().fill(Brand.ink)
                                }
                            }
                        Circle()
                            .fill(dayHasLog(day) ? Brand.green : Color.clear)
                            .frame(width: 4, height: 4)
                    }
                    .frame(maxWidth: .infinity)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var timeline: some View {
        GeometryReader { geo in
            let width = geo.size.width
            let height = max(geo.size.height, 260)
            let colWidth = (width - gutter) / 7
            let (start, end) = hourWindow
            let span = CGFloat(max(end - start, 1))

            ZStack(alignment: .topLeading) {
                Canvas { ctx, size in
                    for hour in start...end {
                        let yy = CGFloat(Double(hour - start) / Double(span)) * size.height
                        var line = Path()
                        line.move(to: CGPoint(x: gutter, y: yy))
                        line.addLine(to: CGPoint(x: size.width, y: yy))
                        ctx.stroke(line, with: .color(Brand.ink.opacity(0.08)), lineWidth: 0.6)
                        let label = Text("\(hour):00")
                            .font(.system(size: 9))
                            .foregroundStyle(Brand.ink.opacity(0.38))
                        ctx.draw(label, at: CGPoint(x: gutter / 2, y: yy), anchor: .center)
                    }
                    for col in 0...7 {
                        let xx = gutter + CGFloat(col) * colWidth
                        var line = Path()
                        line.move(to: CGPoint(x: xx, y: 0))
                        line.addLine(to: CGPoint(x: xx, y: size.height))
                        ctx.stroke(line, with: .color(Brand.ink.opacity(0.05)), lineWidth: 0.5)
                    }
                }
                .frame(height: height)

                ForEach(weekLogs) { log in
                    let day = Clock.localCalendar.startOfDay(for: log.occurredAt)
                    let idx = days.firstIndex { Clock.epochDay($0) == Clock.epochDay(day) } ?? 0
                    let minute = Double(Clock.localCalendar.component(.hour, from: log.occurredAt) * 60
                                        + Clock.localCalendar.component(.minute, from: log.occurredAt))
                    Circle()
                        .fill(color(for: log.tagID))
                        .frame(width: 9, height: 9)
                        .overlay(Circle().strokeBorder(Color.white.opacity(0.9), lineWidth: 1.2))
                        .position(x: gutter + CGFloat(idx) * colWidth + colWidth / 2,
                                  y: CGFloat((minute / 60 - Double(start)) / Double(span)) * height)
                }
            }
            .frame(width: width, height: height)
        }
        .frame(height: 300)
        .padding(12)
        .glassPanel(corner: 22, tier: .thin)
    }

    private func dayList(_ day: Date) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("\(Clock.monthDay(day)) \(Clock.weekday(day))")
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(Brand.ink.opacity(0.7))
            let list = weekLogs.filter { Clock.epochDay($0.occurredAt) == Clock.epochDay(day) }
            if list.isEmpty {
                EmptyHint(text: "这天还没有记录")
            } else {
                ForEach(list) { log in
                    Button { onEditLog(log) } label: {
                        HStack(spacing: 8) {
                            Text(Clock.hm(log.occurredAt))
                                .font(.system(size: 12, weight: .medium))
                                .monospacedDigit()
                                .foregroundStyle(Brand.ink.opacity(0.55))
                            Text(log.content)
                                .font(.system(size: 13))
                                .foregroundStyle(Brand.ink.opacity(0.85))
                                .lineLimit(1)
                            Spacer(minLength: 0)
                            if log.durationMinutes > 0 {
                                Text(Clock.durationText(log.durationMinutes))
                                    .font(.system(size: 11))
                                    .foregroundStyle(Brand.ink.opacity(0.4))
                            }
                        }
                        .padding(.vertical, 2)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .glassPanel(corner: 20, tier: .thin)
    }

    private func dayHasLog(_ day: Date) -> Bool {
        weekLogs.contains { Clock.epochDay($0.occurredAt) == Clock.epochDay(day) }
    }

    private func color(for tagID: UUID?) -> Color {
        guard let tagID, let tag = tags.first(where: { $0.id == tagID }) else { return Brand.green }
        return Brand.tagColor(argb: tag.color)
    }
}
