import SwiftUI
import SwiftData

/// Deepen · 习惯。四种看法：清单 / 卡片 / 日历 / 热力。
struct HabitsView: View {
    @Environment(\.modelContext) private var context
    @Query(sort: \Habit.createdAt) private var habits: [Habit]
    @Query private var checkIns: [HabitCheckIn]

    @State private var mode: HabitMode = .list
    @State private var editingHabit: Habit?
    @State private var showEditor = false
    @State private var creating = false
    @State private var monthAnchor = Clock.today()
    @State private var selectedDay = Clock.epochDayToday()

    private var active: [Habit] { habits.filter { !$0.archived } }
    private var today: Int64 { Clock.epochDayToday() }

    var body: some View {
        VStack(spacing: 12) {
            header
            content
        }
        .padding(.horizontal, 14)
        .sheet(isPresented: $creating) {
            HabitEditorView(habit: nil) { name, emoji, color, goal in
                let habit = Habit(name: name, emoji: emoji, color: color, dailyGoal: goal)
                context.insert(habit)
                try? context.save()
            }
        }
        .sheet(isPresented: $showEditor) {
            if let habit = editingHabit {
                HabitEditorView(habit: habit) { name, emoji, color, goal in
                    habit.name = name
                    habit.emoji = emoji
                    habit.color = color
                    habit.dailyGoal = goal
                    try? context.save()
                } onDelete: {
                    delete(habit)
                    editingHabit = nil
                }
            }
        }
    }

    // MARK: - 头部

    private var header: some View {
        VStack(spacing: 10) {
            HStack(spacing: 8) {
                ForEach(HabitMode.allCases, id: \.self) { item in
                    PillButton(title: item.label, selected: mode == item) {
                        withAnimation(Motion.base) { mode = item }
                    }
                }
                Spacer(minLength: 0)
                Button {
                    Haptics.soft()
                    creating = true
                } label: {
                    Image(systemName: "plus")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(Brand.green)
                        .frame(width: 40, height: 40)
                        .background(Circle().fill(Brand.green.opacity(0.14)))
                        .overlay(Circle().strokeBorder(Brand.green.opacity(0.30), lineWidth: 0.8))
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private var content: some View {
        if active.isEmpty {
            emptyState
        } else {
            ScrollView {
                if mode == .list { listView }
                if mode == .cards { cardsView }
                if mode == .calendar { calendarView }
                if mode == .heat { heatView }
            }
            .scrollIndicators(.hidden)
            .scrollIndicators(.hidden)
        }
    }

    private var emptyState: some View {
        VStack(spacing: 14) {
            Text("还没有习惯")
                .font(.system(size: 22, weight: .semibold))
                .foregroundStyle(Brand.ink.opacity(0.72))
            Button(action: { creating = true }) {
                Text("添加第一个习惯")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 20)
                    .frame(height: 44)
                    .background(Capsule().fill(Brand.green))
            }
            .buttonStyle(.plain)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    // MARK: - 清单

    private var listView: some View {
        VStack(spacing: 8) {
            ForEach(active) { habit in
                HStack(spacing: 12) {
                    Button(action: { toggle(habit, day: today) }) {
                        checkOrb(habit, day: today, size: 30)
                    }
                    .buttonStyle(.plain)

                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 6) {
                            Text(habit.emoji)
                            Text(habit.name)
                                .font(.system(size: 16, weight: .medium))
                                .foregroundStyle(Brand.ink)
                            Spacer(minLength: 0)
                            Text("\(count(habit, day: today))/\(habit.dailyGoal)")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundStyle(Brand.ink.opacity(0.5))
                        }
                        progressBar(habit)
                    }
                    .contentShape(Rectangle())
                    .onTapGesture {
                        editingHabit = habit
                        showEditor = true
                    }
                }
                .padding(.horizontal, 14)
                .frame(height: 64)
                .glassPanel(corner: 20, tier: .thin)
                .contextMenu {
                    Button("删除习惯", role: .destructive) { delete(habit) }
                }
            }
        }
        .padding(.vertical, 4)
    }

    // MARK: - 卡片

    private var cardsView: some View {
        LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
            ForEach(active) { habit in
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text(habit.emoji)
                            .font(.system(size: 24))
                        Spacer()
                        Text("\(Int(progress(habit) * 100))%")
                            .font(.system(size: 11, weight: .medium))
                            .foregroundStyle(Brand.ink.opacity(0.45))
                    }
                    Text(habit.name)
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(Brand.ink)
                        .lineLimit(1)
                    HStack(spacing: 4) {
                        ForEach(0..<7, id: \.self) { offset in
                            let day = today - Int64(6 - offset)
                            Capsule()
                                .fill(count(habit, day: day) >= habit.dailyGoal ? Color(hex: UInt32(truncatingIfNeeded: habit.color)) : Color.white.opacity(0.30))
                                .frame(height: 6)
                        }
                    }
                    Button(action: { toggle(habit, day: today) }) {
                        Text(count(habit, day: today) >= habit.dailyGoal ? "今天已完成" : "点一下打卡")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundStyle(count(habit, day: today) >= habit.dailyGoal ? Brand.green : Brand.ink.opacity(0.55))
                    }
                    .buttonStyle(.plain)
                }
                .padding(12)
                .frame(maxWidth: .infinity, minHeight: 132, alignment: .topLeading)
                .glassPanel(corner: 22, tier: .thin)
            }
        }
        .padding(.vertical, 4)
    }

    // MARK: - 日历

    private var calendarView: some View {
        VStack(spacing: 10) {
            HStack {
                Button { shiftMonth(-1) } label: {
                    Image(systemName: "chevron.left").font(.system(size: 13, weight: .semibold))
                }
                Spacer()
                Text(monthTitle)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(Brand.ink)
                Spacer()
                Button { shiftMonth(1) } label: {
                    Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold))
                }
            }
            .foregroundStyle(Brand.green)
            .padding(.horizontal, 4)

            grid
                .padding(12)
                .glassPanel(corner: 22, tier: .regular)

            let dayHabits = active
            if !dayHabits.isEmpty {
                VStack(spacing: 6) {
                    ForEach(dayHabits) { habit in
                        HStack(spacing: 10) {
                            Text(habit.emoji)
                            Text(habit.name).font(.system(size: 14, weight: .medium))
                            Spacer()
                            Button(action: { toggle(habit, day: selectedDay) }) {
                                checkOrb(habit, day: selectedDay, size: 26)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal, 12)
                        .frame(height: 44)
                    }
                }
                .padding(.vertical, 4)
            }
        }
        .padding(.vertical, 4)
    }

    private var grid: some View {
        let cal = Clock.localCalendar
        let comps = cal.dateComponents([.year, .month], from: monthAnchor)
        let first = cal.date(from: comps) ?? monthAnchor
        let range = cal.range(of: .day, in: .month, for: first) ?? 1..<29
        let firstWeekday = cal.component(.weekday, from: first) // 1 = 周日
        let leading = (firstWeekday + 5) % 7 // 周一为首列
        let cells: [Int64?] = Array(repeating: nil, count: leading)
            + range.map { day -> Int64? in
                var c = comps; c.day = day
                if let date = cal.date(from: c) { return Clock.epochDay(date) }
                return nil
            }

        return LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 7), spacing: 6) {
            ForEach(["一", "二", "三", "四", "五", "六", "日"], id: \.self) { label in
                Text(label)
                    .font(.system(size: 10))
                    .foregroundStyle(Brand.ink.opacity(0.4))
            }
            ForEach(Array(cells.enumerated()), id: \.offset) { _, day in
                if let day {
                    let done = active.contains { count($0, day: day) >= $0.dailyGoal }
                    let partial = active.contains { count($0, day: day) > 0 }
                    Button {
                        selectedDay = day
                        Haptics.tick()
                    } label: {
                        Text("\(Clock.utcCalendar.component(.day, from: Clock.civilDate(day)))")
                            .font(.system(size: 12, weight: selectedDay == day ? .semibold : .regular))
                            .foregroundStyle(selectedDay == day ? .white : Brand.ink.opacity(0.8))
                            .frame(width: 30, height: 30)
                            .background {
                                Circle().fill(selectedDay == day ? Brand.ink : (done ? Brand.green.opacity(0.18) : (partial ? Brand.green.opacity(0.08) : Color.clear)))
                            }
                    }
                    .buttonStyle(.plain)
                } else {
                    Color.clear.frame(width: 30, height: 30)
                }
            }
        }
    }

    // MARK: - 热力

    private var heatView: some View {
        VStack(alignment: .leading, spacing: 14) {
            ForEach(active) { habit in
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 6) {
                        Text(habit.emoji)
                        Text(habit.name)
                            .font(.system(size: 14, weight: .medium))
                            .foregroundStyle(Brand.ink)
                        Spacer()
                        Text("连续 \(streak(habit)) 天")
                            .font(.system(size: 11))
                            .foregroundStyle(Brand.ink.opacity(0.5))
                    }
                    let weeks = 16
                    HStack(spacing: 3) {
                        ForEach(0..<weeks, id: \.self) { week in
                            VStack(spacing: 3) {
                                ForEach(0..<7, id: \.self) { wd in
                                    let day = today - Int64((weeks - 1 - week) * 7 + (6 - wd))
                                    RoundedRectangle(cornerRadius: 2)
                                        .fill(heatColor(habit, day: day))
                                        .frame(width: 9, height: 9)
                                }
                            }
                        }
                    }
                }
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .glassPanel(corner: 20, tier: .thin)
            }
        }
        .padding(.vertical, 4)
    }

    // MARK: - 数据

    private func checkIn(_ habit: Habit, day: Int64) -> HabitCheckIn? {
        checkIns.first { $0.habitID == habit.id && $0.epochDay == day }
    }

    private func count(_ habit: Habit, day: Int64) -> Int {
        checkIn(habit, day: day)?.count ?? 0
    }

    private func progress(_ habit: Habit) -> Double {
        min(Double(count(habit, day: today)) / Double(max(habit.dailyGoal, 1)), 1)
    }

    private func toggle(_ habit: Habit, day: Int64) {
        Haptics.tick()
        if let existing = checkIn(habit, day: day) {
            if existing.count >= habit.dailyGoal {
                context.delete(existing)
            } else {
                existing.count += 1
                existing.updatedAt = Date()
            }
        } else {
            context.insert(HabitCheckIn(habitID: habit.id, epochDay: day))
        }
        try? context.save()
    }

    private func delete(_ habit: Habit) {
        for item in checkIns where item.habitID == habit.id {
            context.delete(item)
        }
        context.delete(habit)
        try? context.save()
        Haptics.rigid()
    }

    private func streak(_ habit: Habit) -> Int {
        var day = today
        var countDays = 0
        while count(habit, day: day) >= habit.dailyGoal {
            countDays += 1
            day -= 1
            if countDays > 400 { break }
        }
        return countDays
    }

    private func heatColor(_ habit: Habit, day: Int64) -> Color {
        let base = Color(hex: UInt32(truncatingIfNeeded: habit.color))
        let value = count(habit, day: day)
        if value == 0 { return Color.white.opacity(0.16) }
        if value >= habit.dailyGoal { return base.opacity(0.9) }
        return base.opacity(0.45)
    }

    private var monthTitle: String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "zh_CN")
        f.dateFormat = "yyyy年M月"
        return f.string(from: monthAnchor)
    }

    private func shiftMonth(_ delta: Int) {
        monthAnchor = Clock.localCalendar.date(byAdding: .month, value: delta, to: monthAnchor) ?? monthAnchor
        Haptics.tick()
    }

    // MARK: - 小组件

    private func checkOrb(_ habit: Habit, day: Int64, size: CGFloat) -> some View {
        let done = count(habit, day: day) >= habit.dailyGoal
        let base = Color(hex: UInt32(truncatingIfNeeded: habit.color))
        return ZStack {
            Circle()
                .fill(done ? base : Color.white.opacity(0.20))
                .frame(width: size, height: size)
            if done {
                Image(systemName: "checkmark")
                    .font(.system(size: size * 0.42, weight: .bold))
                    .foregroundStyle(.white)
            } else if count(habit, day: day) > 0 {
                Text("\(count(habit, day: day))")
                    .font(.system(size: size * 0.38, weight: .semibold))
                    .foregroundStyle(base)
            }
        }
        .overlay(Circle().strokeBorder(Color.white.opacity(0.45), lineWidth: 0.8))
    }

    private func progressBar(_ habit: Habit) -> some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(Color.white.opacity(0.22))
                Capsule()
                    .fill(Color(hex: UInt32(truncatingIfNeeded: habit.color)).opacity(0.85))
                    .frame(width: max(geo.size.width * progress(habit), 0))
            }
        }
        .frame(height: 5)
    }
}

enum HabitMode: String, CaseIterable {
    case list, cards, calendar, heat
    var label: String {
        switch self {
        case .list: return "清单"
        case .cards: return "卡片"
        case .calendar: return "日历"
        case .heat: return "热力"
        }
    }
}

struct HabitEditorView: View {
    var habit: Habit?
    var onSave: (_ name: String, _ emoji: String, _ color: Int64, _ goal: Int) -> Void
    var onDelete: (() -> Void)?

    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var emoji = "🌱"
    @State private var color: Int64 = 0xFF4FAE7E
    @State private var goal = 1
    @State private var customGoal = ""
    @State private var useCustom = false

    private let emojis = ["🌱", "📖", "🏃", "💧", "🧘", "🎹", "🛏️", "🍎"]
    private let palette: [Int64] = [0xFF4A6FA5, 0xFF4FAE7E, 0xFFE08A47, 0xFF8E6BA8, 0xFFC4A24C]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    BufferTextField(placeholder: "习惯名称", text: $name)

                    Text("图标")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.6))
                    FlowLayout(spacing: 8, lineSpacing: 8) {
                        ForEach(emojis, id: \.self) { item in
                            Button {
                                emoji = item
                            } label: {
                                Text(item)
                                    .font(.system(size: 22))
                                    .frame(width: 44, height: 44)
                                    .background(Circle().fill(emoji == item ? Brand.green.opacity(0.14) : Color.white.opacity(0.18)))
                                    .overlay(Circle().strokeBorder(emoji == item ? Brand.green.opacity(0.35) : Color.clear, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    Text("每天目标")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.6))
                    FlowLayout(spacing: 8, lineSpacing: 8) {
                        ForEach(1..<6, id: \.self) { value in
                            PillButton(title: "\(value) 次", selected: !useCustom && goal == value) {
                                useCustom = false
                                goal = value
                            }
                        }
                        PillButton(title: "自定义", selected: useCustom) {
                            useCustom = true
                        }
                    }
                    if useCustom {
                        BufferTextField(placeholder: "每天几次（1–99）", text: $customGoal)
                            .keyboardType(.numberPad)
                            .onChange(of: customGoal) { _, value in
                                let digits = String(value.filter { $0.isNumber }.prefix(2))
                                if digits != value { customGoal = digits; return }
                                if let number = Int(digits) { goal = min(max(number, 1), 99) }
                            }
                    }

                    Text("颜色")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.6))
                    HStack(spacing: 12) {
                        ForEach(palette, id: \.self) { item in
                            Button { color = item } label: {
                                Circle()
                                    .fill(Color(hex: UInt32(truncatingIfNeeded: item)))
                                    .frame(width: 30, height: 30)
                                    .overlay(Circle().strokeBorder(color == item ? Brand.ink : Color.clear, lineWidth: 2))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .padding(20)
            }
            .scrollIndicators(.hidden)
            .navigationTitle(habit == nil ? "新建习惯" : "编辑习惯")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        onSave(name.trimmingCharacters(in: .whitespaces), emoji, color, max(goal, 1))
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
                ToolbarItemGroup(placement: .bottomBar) {
                    if let onDelete {
                        Button("删除", role: .destructive) {
                            onDelete()
                            dismiss()
                        }
                    }
                    Spacer()
                }
            }
            .presentationBackground(.thinMaterial)
            .onAppear {
                guard let habit else { return }
                name = habit.name
                emoji = habit.emoji
                color = habit.color
                goal = habit.dailyGoal
            }
        }
    }
}
