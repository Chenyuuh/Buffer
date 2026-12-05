import SwiftUI
import SwiftData
import UIKit

enum AppTab: Int, CaseIterable {
    case today, focus, records, stats, settings

    var label: String {
        switch self {
        case .today: return "今天"
        case .focus: return "Deepen"
        case .records: return "记录"
        case .stats: return "统计"
        case .settings: return "设置"
        }
    }

    var icon: String {
        switch self {
        case .today: return "calendar"
        case .focus: return "timer"
        case .records: return "list.bullet"
        case .stats: return "chart.line.uptrend.xyaxis"
        case .settings: return "gearshape"
        }
    }
}

private enum DialogRoute {
    case add, quickAdd, calendar, day(Date)
    case exact(ExactEvent?, Date?), fuzzy(FuzzyEvent?), fuzzyDetail(FuzzyEvent)
    case log(LogDraft), habit(Habit?), focus(ExactEvent)
}

private struct LogDraft {
    var log: ActivityLog?
    var content: String
    var minutes: Int
    var tagID: UUID?
    var note: String = ""
    var exactID: UUID?
}

struct RootView: View {
    @EnvironmentObject private var settings: AppSettings
    @Environment(\.modelContext) private var context
    @Query(sort: \Tag.sortOrder) private var tags: [Tag]
    @Query private var exacts: [ExactEvent]
    @Query private var fuzzies: [FuzzyEvent]
    @Environment(\.scenePhase) private var scenePhase
    @Query private var checkIns: [HabitCheckIn]

    @State private var tab: AppTab = .today
    @State private var homeExpanded = false
    @State private var deepenHabits = false
    @State private var focusSchedule: ExactEvent?
    @State private var dialog: DialogRoute?
    @State private var didSeed = false
    @State private var keyboardVisible = false
    @State private var notificationRefresh = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Namespace private var tabNamespace

    private var hidesTabBar: Bool {
        dialog != nil || (keyboardVisible && tab == .today && homeExpanded)
    }

    private struct ReminderPlan: Equatable {
        var refresh: Int
        var entries: [ReminderService.Entry]
    }

    private var reminderPlan: ReminderPlan? {
        guard scenePhase == .active else { return nil }
        let entries = ReminderService.entries(exacts: exacts, fuzzies: fuzzies,
                                               includeExact: settings.remindersEnabled,
                                               includeFuzzy: settings.fuzzyNotifyEnabled,
                                               includeDigest: settings.dailyDigestEnabled)
        return ReminderPlan(refresh: notificationRefresh, entries: entries)
    }

    var body: some View {
        let plan = reminderPlan
        ZStack {
            PaintBackdrop()
                .environment(\.isBufferDark, settings.isDark)

            // 内容与底栏分两层：底栏只在最外层出现一次、高度刚性固定（64pt），
            // 内容用 layoutPriority 让出空间。这样任何一页内容变高都只压缩内容，
            // 不会把底栏挤扁 / 拽动（原来底栏是 minHeight 52，可压缩 → 切页时跳）。
            VStack(spacing: 0) {
                content
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .layoutPriority(1)
                bottomBar
                    .offset(y: hidesTabBar ? 120 : 0)
                    .opacity(hidesTabBar ? 0 : 1)
                    .allowsHitTesting(!hidesTabBar)
            }
            .allowsHitTesting(dialog == nil)
            .accessibilityHidden(dialog != nil)
            .overlay(alignment: .bottomTrailing) {
                if tab == .records && dialog == nil {
                    GlassFusion(spacing: 8) { recordButton }
                        .padding(.trailing, 20)
                        .padding(.bottom, 78)
                        .transition(.scale(scale: 0.74, anchor: .bottomTrailing).combined(with: .opacity))
                }
            }
            .ignoresSafeArea(.keyboard, edges: .bottom)

            if let dialog {
                GlassDialog(onClose: { present(nil) }) {
                    dialogContent(dialog)
                }
                .transition(reduceMotion ? .opacity : .scale(scale: 0.87).combined(with: .opacity))
                .zIndex(1)
            }
        }
        .animation(.spring(response: 0.38, dampingFraction: 0.82), value: homeExpanded)
        .task { seedIfNeeded() }
        .onChange(of: settings.homeExpandedByDefault, initial: true) { _, value in homeExpanded = value }
        .task(id: plan) {
            if let plan { await ReminderService.shared.schedule(plan.entries) }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in
            withAnimation(.spring(response: 0.32, dampingFraction: 0.9)) { keyboardVisible = true }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
            withAnimation(.spring(response: 0.32, dampingFraction: 0.9)) { keyboardVisible = false }
        }
    }

    private func present(_ next: DialogRoute?) {
        withAnimation(reduceMotion ? .easeOut(duration: 0.16) : Motion.base) { dialog = next }
    }

    @ViewBuilder
    private func dialogContent(_ route: DialogRoute) -> some View {
        switch route {
        case .add:
            addChooser
        case .quickAdd:
            QuickAddSheet(onCreate: create)
        case .calendar:
            CalendarSheet { present(.day($0)) }
        case .day(let day):
            DayScheduleView(day: day, onEdit: { present(.exact($0, nil)) },
                            onAdd: { present(.exact(nil, day)) })
        case .exact(let event, let day):
            ExactEditorView(event: event, initialDay: day) { title, note, start, end, tagID, reminder, repeatRule in
                saveExact(event: event, title: title, note: note, start: start, end: end,
                          tagID: tagID, reminder: reminder, repeatRule: repeatRule)
            } onDelete: {
                if let event { context.delete(event); Haptics.rigid() }
            } onComplete: { tagID in
                if let event { complete(exact: event, tagID: tagID) }
                present(nil)
            }
        case .fuzzy(let event):
            FuzzyEditorView(fuzzy: event) { title, note, earliest, latest, tagID in
                saveFuzzy(event: event, title: title, note: note, earliest: earliest, latest: latest, tagID: tagID)
            } onDelete: {
                if let event { context.delete(event); Haptics.rigid() }
            } onComplete: { tagID in
                if let event {
                    event.tagID = tagID
                    complete(fuzzy: event)
                }
            } onPostpone: { days in
                if let event { postpone(fuzzy: event, days: days) }
            }
        case .fuzzyDetail(let fuzzy):
            FuzzyDetailSheet(fuzzy: fuzzy, tag: tags.first { $0.id == fuzzy.tagID },
                             onEdit: { present(.fuzzy(fuzzy)) },
                             onComplete: { complete(fuzzy: fuzzy) },
                             onPostpone: { postpone(fuzzy: fuzzy, days: $0) },
                             onDelete: { context.delete(fuzzy); Haptics.rigid() })
        case .log(let draft):
            LogEditorView(log: draft.log, initialContent: draft.content, initialMinutes: draft.minutes,
                          initialTagID: draft.tagID, initialNote: draft.note) { content, minutes, tagID, occurredAt, note in
                saveLog(existing: draft.log, content: content, minutes: minutes,
                        tagID: tagID, occurredAt: occurredAt, note: note, exactID: draft.exactID)
            } onDelete: {
                if let log = draft.log { context.delete(log); Haptics.rigid() }
            }
        case .focus(let event):
            GlassDialogForm(title: event.title) {
                Text("\(Clock.timeText(event.startAt))–\(Clock.timeText(event.endAt))")
                    .foregroundStyle(Brand.inkSoft)
            } actions: {
                GlassDialogButton(title: "开始25分钟专注", primary: true) {
                    focusSchedule = event
                    deepenHabits = false
                    tab = .focus
                    present(nil)
                }
                GlassDialogButton(title: "取消") { present(nil) }
            }
        case .habit(let habit):
            HabitEditorView(habit: habit) { name, emoji, color, goal in
                if let habit {
                    habit.name = name
                    habit.emoji = emoji
                    habit.color = color
                    habit.dailyGoal = goal
                } else {
                    context.insert(Habit(name: name, emoji: emoji, color: color, dailyGoal: goal))
                }
                try? context.save()
            } onDelete: {
                if let habit {
                    for item in checkIns where item.habitID == habit.id { context.delete(item) }
                    context.delete(habit)
                    try? context.save()
                    Haptics.rigid()
                }
            }
        }
    }

    @ViewBuilder
    private var content: some View {
        switch tab {
        case .today:
            TodayView(settings: settings,
                      expanded: $homeExpanded,
                      onOpenCalendar: { present(.calendar) },
                      onAddExact: { present(.exact(nil, nil)) },
                      onAddFuzzy: { present(.fuzzy(nil)) },
                      onTapExact: { if dialog == nil { present(.exact($0, nil)) } },
                      onFocusExact: { present(.focus($0)) },
                      onLogExact: { event in
                          present(.log(LogDraft(log: nil, content: "完成了：\(event.title)", minutes: 30,
                                                tagID: event.tagID, exactID: event.id)))
                      },
                      onTapFuzzy: { present(.fuzzyDetail($0)) },
                      onCompleteFuzzy: { complete(fuzzy: $0) },
                      onOpenQuickAdd: { present(.quickAdd) },
                      onOpenAdd: { present(.add) })
        case .focus:
            DeepenView(habitsMode: $deepenHabits, focusSchedule: $focusSchedule, onEditHabit: { present(.habit($0)) })
        case .records:
            RecordsView(onTapExact: { present(.exact($0, nil)) },
                        onTapFuzzy: { present(.fuzzyDetail($0)) },
                        onEditLog: openLog)
        case .stats:
            StatsView(weekStartsMonday: settings.weekStartMonday, onEditLog: openLog)
        case .settings:
            SettingsView(settings: settings, onNotificationPermissionChange: { notificationRefresh += 1 })
        }
    }

    private var bottomBar: some View {
        GlassFusion(spacing: 8) {
            HStack(spacing: 0) {
                ForEach(AppTab.allCases, id: \.self) { item in
                    Button {
                        guard tab != item else { return }
                        Haptics.tick()
                        withAnimation(Motion.base) { tab = item }
                    } label: {
                        VStack(spacing: 3) {
                            Image(systemName: item.icon)
                                .font(.system(size: 17, weight: .medium))
                            Text(item.label)
                                .font(.system(size: 10, weight: .medium))
                        }
                        .foregroundStyle(tab == item ? Brand.greenDeep : Brand.ink.opacity(0.45))
                        .frame(maxWidth: .infinity)
                        .frame(height: 52)
                        .background {
                            ZStack {
                                if tab == item {
                                    Capsule()
                                        .fill(Brand.green.opacity(0.15))
                                        .matchedGeometryEffect(id: "tabPill", in: tabNamespace)
                                }
                            }
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(tab == item ? .isSelected : [])
                }
            }
            .padding(4)
            .frame(maxWidth: .infinity)
            .frame(height: 64)
            .fixedSize(horizontal: false, vertical: true)
            .glassPanel(in: Capsule(), tier: .thin)
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 6)
    }

    private var recordButton: some View {
        Button {
            Haptics.soft()
            present(.log(LogDraft(log: nil, content: "", minutes: 30, tagID: nil)))
        } label: {
            Image(systemName: "plus")
                .font(.system(size: 20, weight: .semibold))
                .foregroundStyle(.white)
                .frame(width: 54, height: 54)
                .glassPanel(in: Circle(), tint: Brand.green, tier: .solid, interactive: true)
        }
        .buttonStyle(PressableStyle(scale: 0.94))
        .accessibilityLabel("记一笔")
    }

    private var addChooser: some View {
        GlassDialogForm(title: "新建") {
            VStack(spacing: 10) {
                choiceRow("精确日程", icon: "calendar", tint: Brand.blue) { present(.exact(nil, nil)) }
                choiceRow("缓冲事项", icon: "bolt", tint: Brand.green) { present(.fuzzy(nil)) }
                choiceRow("活动记录", icon: "doc.text", tint: Brand.amber) {
                    present(.log(LogDraft(log: nil, content: "", minutes: 30, tagID: nil)))
                }
            }
        } actions: {
            GlassDialogButton(title: "取消") { present(nil) }
        }
    }

    private func choiceRow(_ title: String, icon: String, tint: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon)
                    .foregroundStyle(tint)
                    .frame(width: 28)
                Text(title)
                    .foregroundStyle(Brand.ink)
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(Brand.inkSoft)
            }
            .font(.system(size: 17, weight: .medium))
            .padding(.horizontal, 14)
            .frame(minHeight: 50)
            .glassPanel(corner: 18, tier: .thin, interactive: true)
        }
        .buttonStyle(PressableStyle(scale: 0.97))
    }

    // MARK: 数据操作

    private func saveExact(event: ExactEvent?, title: String, note: String, start: Date, end: Date,
                           tagID: UUID?, reminder: Int, repeatRule: String) {
        if let event {
            event.title = title
            event.note = note
            event.startAt = start
            event.endAt = end
            event.tagID = tagID
            event.reminderOffsetMinutes = reminder
            event.repeatRule = repeatRule
        } else {
            let created = ExactEvent(id: UUID(), title: title, note: note, startAt: start, endAt: end,
                                     tagID: tagID, reminderOffsetMinutes: reminder,
                                     repeatRule: repeatRule, done: false, createdAt: Date())
            context.insert(created)
        }
        try? context.save()
        Haptics.medium()
    }

    private func saveFuzzy(event: FuzzyEvent?, title: String, note: String,
                           earliest: Int64, latest: Int64, tagID: UUID?) {
        if let event {
            event.title = title
            event.note = note
            event.earliestEpochDay = earliest
            event.latestEpochDay = latest
            event.tagID = tagID
        } else {
            let created = FuzzyEvent(id: UUID(), title: title, note: note,
                                     earliestEpochDay: earliest, latestEpochDay: latest,
                                     tagID: tagID, status: FuzzyStatus.active, createdAt: Date())
            context.insert(created)
        }
        try? context.save()
        Haptics.medium()
    }

    private func openLog(_ log: ActivityLog) {
        present(.log(LogDraft(log: log, content: log.content, minutes: log.durationMinutes,
                              tagID: log.tagID, note: log.note)))
    }

    private func saveLog(existing: ActivityLog?, content: String, minutes: Int,
                         tagID: UUID?, occurredAt: Date, note: String, exactID: UUID?) {
        if let existing {
            existing.content = content
            existing.durationMinutes = minutes
            existing.tagID = tagID
            existing.occurredAt = occurredAt
            existing.note = note
        } else {
            let created = ActivityLog(id: UUID(), content: content, durationMinutes: minutes,
                                      tagID: tagID, occurredAt: occurredAt, exactEventID: exactID, note: note)
            context.insert(created)
        }
        try? context.save()
        Haptics.medium()
    }

    /// 一句话拆出来的草稿：有钟点落精确日程，只认出日期落缓冲池（窗口给三天）。
    private func create(drafts: [QuickDraft]) {
        for draft in drafts {
            if draft.startMinute != nil {
                context.insert(ExactEvent(title: draft.title,
                                          startAt: draft.startAt,
                                          endAt: draft.endAt))
            } else {
                let day = Clock.epochDay(draft.date)
                context.insert(FuzzyEvent(id: UUID(), title: draft.title, note: "",
                                          earliestEpochDay: day,
                                          latestEpochDay: day + 2,
                                          tagID: nil, status: FuzzyStatus.active,
                                          createdAt: Date()))
            }
        }
        try? context.save()
        Haptics.medium()
    }

    private func complete(exact: ExactEvent, tagID: UUID?) {
        guard !exact.done else { return }
        exact.tagID = tagID
        exact.done = true
        context.insert(ActivityLog(content: exact.title, durationMinutes: max(exact.durationMinutes, 1),
                                   tagID: tagID, occurredAt: exact.startAt, exactEventID: exact.id))
        if let step = ["DAILY": DateComponents(day: 1), "WEEKLY": DateComponents(day: 7),
                       "MONTHLY": DateComponents(month: 1)][exact.repeatRule],
           let next = Calendar.current.date(byAdding: step, to: exact.startAt) {
            context.insert(ExactEvent(title: exact.title, note: exact.note, startAt: next,
                                      endAt: next.addingTimeInterval(exact.endAt.timeIntervalSince(exact.startAt)),
                                      tagID: tagID, reminderOffsetMinutes: exact.reminderOffsetMinutes,
                                      repeatRule: exact.repeatRule))
        }
        try? context.save()
        Haptics.medium()
    }

    private func complete(fuzzy: FuzzyEvent) {
        guard fuzzy.isActive else { return }
        fuzzy.status = FuzzyStatus.done
        fuzzy.completedAt = Date()
        let log = ActivityLog(id: UUID(), content: "完成了：\(fuzzy.title)", durationMinutes: 30,
                              tagID: fuzzy.tagID, occurredAt: Date(), fuzzyEventID: fuzzy.id)
        context.insert(log)
        try? context.save()
        Haptics.medium()
        present(.log(LogDraft(log: log, content: log.content, minutes: 30, tagID: fuzzy.tagID)))
    }

    private func postpone(fuzzy: FuzzyEvent, days: Int) {
        fuzzy.earliestEpochDay += Int64(days)
        fuzzy.latestEpochDay += Int64(days)
        fuzzy.notifiedStage = ""
        try? context.save()
    }

    private func seedIfNeeded() {
        guard !didSeed else { return }
        didSeed = true
        guard tags.isEmpty else { return }

        let defaults: [(String, Int64)] = [
            ("工作", 0xFF4A6FA5), ("生活", 0xFF4FAE7E), ("健康", 0xFFE08A47),
            ("社交", 0xFF8E6BA8), ("家务", 0xFFC4A24C)
        ]
        var order = 0
        for (name, color) in defaults {
            context.insert(Tag(id: UUID(), name: name, color: color, sortOrder: order))
            order += 1
        }

        let today = Clock.epochDay(Date())
        let samples: [(String, Int64, Int64)] = [
            ("洗被子", today - 2, today + 12),
            ("换滤芯", today - 6, today + 24),
            ("预约体检", today + 3, today + 40)
        ]
        for (title, earliest, latest) in samples {
            context.insert(FuzzyEvent(id: UUID(), title: title, note: "", earliestEpochDay: earliest,
                                      latestEpochDay: latest, tagID: nil,
                                      status: FuzzyStatus.active, createdAt: Date()))
        }
        try? context.save()
        settings.hasSeenOnboarding = true
    }
}
