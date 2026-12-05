import SwiftUI
import SwiftData

struct CalendarSheet: View {
    var onPick: (Date) -> Void

    @Environment(\.closeGlassDialog) private var dismiss
    @Query private var exacts: [ExactEvent]
    @Query private var fuzzies: [FuzzyEvent]
    @State private var month = Clock.localCalendar.dateInterval(of: .month, for: Date())?.start ?? Clock.today()

    private var calendar: Calendar { Clock.localCalendar }

    var body: some View {
        let components = calendar.dateComponents([.year, .month], from: month)
        let active = fuzzies.filter(\.isActive)
        GlassDialogForm(title: "\(components.year ?? 0)年\(components.month ?? 1)月") {
            VStack(spacing: 8) {
                HStack {
                    monthButton(-1, icon: "chevron.left", label: "上个月")
                    Spacer()
                    monthButton(1, icon: "chevron.right", label: "下个月")
                }
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 2), count: 7), spacing: 4) {
                    ForEach(["一", "二", "三", "四", "五", "六", "日"], id: \.self) { label in
                        Text(label)
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(Brand.inkSoft)
                    }
                    ForEach(0..<leadingSpaces, id: \.self) { _ in
                        Color.clear.frame(height: 38)
                    }
                    ForEach(days, id: \.self) { day in
                        let epoch = Clock.epochDay(day)
                        let hasExact = exacts.contains { $0.overlaps(day) }
                        let hasFuzzy = active.contains { $0.earliestEpochDay <= epoch && epoch <= $0.latestEpochDay }
                        dayCell(day, exact: hasExact, fuzzy: hasFuzzy)
                    }
                }
                HStack(spacing: 16) {
                    legend("精确日程", color: Brand.blue)
                    legend("缓冲窗口", color: Brand.green)
                    Spacer()
                }
            }
        } actions: {
            HStack(spacing: 10) {
                GlassDialogButton(title: "回到今天", primary: true) {
                    month = calendar.dateInterval(of: .month, for: Date())?.start ?? Clock.today()
                }
                GlassDialogButton(title: "关闭", action: dismiss)
            }
        }
    }

    private var leadingSpaces: Int { (calendar.component(.weekday, from: month) + 5) % 7 }

    private var days: [Date] {
        let count = calendar.range(of: .day, in: .month, for: month)?.count ?? 0
        return (0..<count).compactMap { calendar.date(byAdding: .day, value: $0, to: month) }
    }

    private func monthButton(_ direction: Int, icon: String, label: String) -> some View {
        Button {
            month = calendar.date(byAdding: .month, value: direction, to: month) ?? month
        } label: {
            Image(systemName: icon)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(Brand.ink)
                .frame(width: 44, height: 44)
                .glassPanel(in: Circle(), interactive: true)
        }
        .buttonStyle(PressableStyle(scale: 0.94))
        .accessibilityLabel(label)
    }

    private func dayCell(_ day: Date, exact: Bool, fuzzy: Bool) -> some View {
        let isToday = calendar.isDateInToday(day)
        return Button {
            Haptics.tick()
            onPick(day)
        } label: {
            VStack(spacing: 4) {
                Text("\(calendar.component(.day, from: day))")
                    .font(.system(size: 16, weight: isToday ? .bold : .regular))
                    .foregroundStyle(Brand.ink)
                HStack(spacing: 3) {
                    if exact { indicator(Brand.blue) }
                    if fuzzy { indicator(Brand.green) }
                }
                .frame(height: 5)
            }
            .frame(maxWidth: .infinity, minHeight: 38)
            .background(isToday ? Brand.green.opacity(0.18) : .clear,
                        in: RoundedRectangle(cornerRadius: 12))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Clock.monthDayWithWeekday(day))
        .accessibilityValue([exact ? "有精确日程" : nil, fuzzy ? "在缓冲窗口内" : nil]
            .compactMap { $0 }.joined(separator: "，"))
    }

    private func indicator(_ color: Color) -> some View {
        Circle().fill(color).frame(width: 5, height: 5)
    }

    private func legend(_ label: String, color: Color) -> some View {
        HStack(spacing: 5) {
            indicator(color)
            Text(label).font(.system(size: 12)).foregroundStyle(Brand.inkSoft)
        }
    }
}

struct DayScheduleView: View {
    var day: Date
    var onEdit: (ExactEvent) -> Void
    var onAdd: () -> Void

    @Environment(\.closeGlassDialog) private var dismiss
    @Query(sort: \ExactEvent.startAt) private var exacts: [ExactEvent]
    @Query(sort: \FuzzyEvent.latestEpochDay) private var fuzzies: [FuzzyEvent]

    var body: some View {
        let scheduled = exacts.filter { $0.overlaps(day) }
        let epoch = Clock.epochDay(day)
        let available = fuzzies.filter { $0.isActive && $0.earliestEpochDay <= epoch && epoch <= $0.latestEpochDay }
        GlassDialogForm(title: Clock.monthDayWithWeekday(day)) {
            VStack(alignment: .leading, spacing: 12) {
                SectionHeader(title: "精确日程", count: scheduled.count, accent: Brand.blue)
                if scheduled.isEmpty { EmptyHint(text: "这天没有精确日程") }
                ForEach(scheduled) { event in
                    Button { onEdit(event) } label: {
                        HStack(alignment: .firstTextBaseline, spacing: 10) {
                            Text("\(Clock.timeText(event.startAt))–\(Clock.timeText(event.endAt))")
                                .font(.system(size: 13, weight: .medium).monospacedDigit())
                                .foregroundStyle(Brand.blue)
                                .fixedSize()
                            Text(event.title)
                                .foregroundStyle(Brand.ink)
                                .strikethrough(event.done)
                            Spacer(minLength: 0)
                            Image(systemName: "chevron.right").font(.system(size: 12, weight: .medium))
                                .foregroundStyle(Brand.inkSoft)
                        }
                        .padding(.vertical, 6)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
                SectionHeader(title: "可以做的缓冲事", count: available.count, accent: Brand.green)
                if available.isEmpty { EmptyHint(text: "这天没有处于窗口内的缓冲事项") }
                ForEach(available) { event in
                    Text(event.title)
                        .foregroundStyle(Brand.ink)
                        .padding(.vertical, 4)
                }
            }
        } actions: {
            HStack(spacing: 10) {
                GlassDialogButton(title: "关闭", action: dismiss)
                GlassDialogButton(title: "加一个日程", primary: true, action: onAdd)
            }
        }
    }
}
