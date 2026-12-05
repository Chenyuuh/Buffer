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

private struct ExactDraft: Identifiable {
    let id = UUID()
    var event: ExactEvent?
    var day: Date?
}

private struct FuzzyDraft: Identifiable {
    let id = UUID()
    var event: FuzzyEvent?
}

private struct LogDraft: Identifiable {
    let id = UUID()
    var log: ActivityLog?
    var content: String
    var minutes: Int
    var tagID: UUID?
    var note: String = ""
}

struct RootView: View {
    @EnvironmentObject private var settings: AppSettings
    @Environment(\.modelContext) private var context
    @Query(sort: \Tag.sortOrder) private var tags: [Tag]
    @Query(sort: \TodoItem.createdAt) private var todos: [TodoItem]

    @State private var tab: AppTab = .today
    /// 首页 Hero 两态：冷启动恒为折叠，FAB 只在展开态出现。
    @State private var homeExpanded = false
    @State private var showAddChooser = false
    @State private var showCalendar = false
    @State private var showQuickAdd = false
    @State private var deepenHabits = false
    @State private var showFocus = false
    @State private var exactDraft: ExactDraft?
    @State private var fuzzyDraft: FuzzyDraft?
    @State private var logDraft: LogDraft?
    @State private var detail: FuzzyEvent?
    @State private var didSeed = false
    /// 键盘弹起时底栏整体滑走（和安卓一致），页面不再被底栏顶着走。
    @State private var keyboardVisible = false

    /// 必须挂在 RootView 上（存储属性），放在内容层里会随 tab 重建 → 胶囊每次从 0 尺寸飞入
    @Namespace private var tabNamespace

    private var hasOverlay: Bool {
        showAddChooser || showCalendar || showFocus || exactDraft != nil
            || fuzzyDraft != nil || logDraft != nil || detail != nil
    }

    /// FAB 直径；底栏 overlay 用它算浮起高度。
    private static let fabSize: CGFloat = 54

    /// 首页折叠态不显示 FAB：Hero 态只留计数，展开后才出现添加入口。
    private var showsFloatingButton: Bool {
        tab == .records || (tab == .today && homeExpanded)
    }

    /// 首页展开态正在输入随手记时，底栏滑到屏幕外但保留占位，
    /// 内容区高度不跟着变，键盘收起时卡片不会跳。
    private var hidesTabBar: Bool {
        keyboardVisible && tab == .today && homeExpanded
    }

    var body: some View {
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
            .opacity(hasOverlay ? 0.85 : 1)
        }
        .animation(.spring(response: 0.38, dampingFraction: 0.82), value: homeExpanded)
        .task { seedIfNeeded() }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in
            withAnimation(.spring(response: 0.32, dampingFraction: 0.9)) { keyboardVisible = true }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
            withAnimation(.spring(response: 0.32, dampingFraction: 0.9)) { keyboardVisible = false }
        }
        .sheet(isPresented: $showAddChooser) { addChooser }
        .sheet(isPresented: $showQuickAdd) {
            QuickAddSheet { drafts in
                create(drafts: drafts)
            }
        }
        .sheet(isPresented: $showCalendar) {
            CalendarSheet { day in
                exactDraft = ExactDraft(event: nil, day: day)
            }
        }
        .sheet(isPresented: $showFocus) {
            PomodoroView()
                .environmentObject(settings)
        }
        .sheet(item: $exactDraft) { draft in
            ExactEditorView(event: draft.event, initialDay: draft.day) { title, note, start, end, tagID, reminder, repeatRule in
                saveExact(event: draft.event, title: title, note: note, start: start, end: end,
                          tagID: tagID, reminder: reminder, repeatRule: repeatRule)
            } onDelete: {
                if let event = draft.event { context.delete(event); Haptics.rigid() }
            } onComplete: {
                if let event = draft.event { event.done = true }
            }
        }
        .sheet(item: $fuzzyDraft) { draft in
            FuzzyEditorView(fuzzy: draft.event) { title, note, earliest, latest, tagID in
                saveFuzzy(event: draft.event, title: title, note: note,
                          earliest: earliest, latest: latest, tagID: tagID)
            } onDelete: {
                if let event = draft.event { context.delete(event); Haptics.rigid() }
            } onComplete: {
                if let event = draft.event { complete(fuzzy: event) }
            } onPostpone: { days in
                if let event = draft.event { postpone(fuzzy: event, days: days) }
            }
        }
        .sheet(item: $logDraft) { draft in
            LogEditorView(log: draft.log,
                          initialContent: draft.content,
                          initialMinutes: draft.minutes,
                          initialTagID: draft.tagID,
                          initialNote: draft.note) { content, minutes, tagID, occurredAt, note in
                saveLog(existing: draft.log, content: content, minutes: minutes,
                        tagID: tagID, occurredAt: occurredAt, note: note)
            } onDelete: {
                if let log = draft.log { context.delete(log); Haptics.rigid() }
            }
        }
        .sheet(item: $detail) { fuzzy in
            FuzzyDetailSheet(fuzzy: fuzzy, tag: tags.first { $0.id == fuzzy.tagID },
                             onEdit: { fuzzyDraft = FuzzyDraft(event: fuzzy) },
                             onComplete: { complete(fuzzy: fuzzy) },
                             onPostpone: { days in postpone(fuzzy: fuzzy, days: days) },
                             onDelete: { context.delete(fuzzy); Haptics.rigid() })
        }
    }

    @ViewBuilder
    private var content: some View {
        switch tab {
        case .today:
            TodayView(settings: settings,
                      expanded: $homeExpanded,
                      onOpenCalendar: { showCalendar = true },
                      onAddExact: { exactDraft = ExactDraft(event: nil, day: nil) },
                      onAddFuzzy: { fuzzyDraft = FuzzyDraft(event: nil) },
                      onTapExact: { exactDraft = ExactDraft(event: $0, day: nil) },
                      onTapFuzzy: { detail = $0 },
                      onCompleteFuzzy: { complete(fuzzy: $0) },
                      onOpenQuickAdd: { showQuickAdd = true })
        case .focus:
            DeepenView(habitsMode: $deepenHabits).environmentObject(settings)
        case .records:
            RecordsView(onTapExact: { exactDraft = ExactDraft(event: $0, day: nil) },
                        onTapFuzzy: { detail = $0 },
                        onEditLog: { logDraft = LogDraft(log: $0, content: $0.content,
                                                         minutes: $0.durationMinutes, tagID: $0.tagID,
                                                         note: $0.note) })
        case .stats:
            StatsView()
        case .settings:
            SettingsView(settings: settings)
        }
    }

    private var bottomBar: some View {
        // 底栏和 FAB 放进同一个 GlassEffectContainer：iOS 26 上两者靠近时会先「融合」
        // 成一块再分开（Liquid Glass 的标志性行为）；老系统上 GlassFusion 直接返回内容。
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
                                        .fill(Color.white.opacity(0.55))
                                        .matchedGeometryEffect(id: "tabPill", in: tabNamespace)
                                }
                            }
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(4)
            .frame(maxWidth: .infinity)
            .frame(height: 64)
            .fixedSize(horizontal: false, vertical: true)
            .glassPanel(in: Capsule(), tier: .thin)
            .overlay(alignment: .topTrailing) {
                // FAB 挂在胶囊的 overlay 上、而不是 ZStack 里：只有同一个容器内的玻璃
                // 才会互相融合。用 offset 让它浮在胶囊上沿 8pt 处，不参与布局。
                Group {
                    if showsFloatingButton {
                        floatingButton
                            .offset(x: -4, y: -(Self.fabSize + 8))
                            .transition(.scale(scale: 0.6).combined(with: .opacity))
                    }
                }
                .animation(.spring(response: 0.35, dampingFraction: 0.8), value: showsFloatingButton)
            }
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 6)
    }

    /// 悬浮按钮：iOS 26 上是能与底栏融合的 tinted glass；17/18 上 `.solid` 档退回实心
    /// 主色圆，保证白 `+` 的对比度。尺寸固定 `fabSize`，位置由底栏 overlay 的 offset 决定。
    private var floatingButton: some View {
        Button {
            Haptics.soft()
            withAnimation(.spring(response: 0.35, dampingFraction: 0.75)) {
                showAddChooser = true
            }
        } label: {
            Image(systemName: "plus")
                .font(.system(size: 20, weight: .semibold))
                .foregroundStyle(.white)
                .frame(width: Self.fabSize, height: Self.fabSize)
                .glassPanel(in: Circle(), tint: Brand.green, tier: .solid, interactive: true)
        }
        .buttonStyle(PressableStyle(scale: 0.94))
    }

    private var addChooser: some View {
        VStack(spacing: 0) {
            Text("记点什么？")
                .font(.system(size: 20, weight: .semibold))
                .foregroundStyle(Brand.ink)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.bottom, 12)

            choiceRow(title: "精确日程", subtitle: "有明确起止时间，到点提醒", icon: "calendar", tint: Brand.blue) {
                showAddChooser = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                    exactDraft = ExactDraft(event: nil, day: nil)
                }
            }
            choiceRow(title: "模糊日程", subtitle: "只有一个时间窗口，什么时候做都行", icon: "bolt", tint: Brand.green) {
                showAddChooser = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                    fuzzyDraft = FuzzyDraft(event: nil)
                }
            }
            choiceRow(title: "活动记录", subtitle: "把刚做完的事记一笔", icon: "doc.text", tint: Brand.amber) {
                showAddChooser = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                    logDraft = LogDraft(log: nil, content: "", minutes: 30, tagID: nil)
                }
            }

            Button("取消") { showAddChooser = false }
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(Brand.ink.opacity(0.5))
                .padding(.top, 14)
        }
        .padding(20)
        .presentationDetents([.height(360)])
        .presentationBackground(.thinMaterial)
    }

    private func choiceRow(title: String, subtitle: String, icon: String,
                           tint: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon)
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(tint)
                    .frame(width: 40, height: 40)
                    .background(Circle().fill(tint.opacity(0.16)))
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 16, weight: .medium))
                        .foregroundStyle(Brand.ink)
                    Text(subtitle)
                        .font(.system(size: 12))
                        .foregroundStyle(Brand.ink.opacity(0.5))
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(Brand.ink.opacity(0.3))
            }
            .padding(.vertical, 10)
        }
        .buttonStyle(.plain)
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

    private func saveLog(existing: ActivityLog?, content: String, minutes: Int,
                         tagID: UUID?, occurredAt: Date, note: String = "") {
        if let existing {
            existing.content = content
            existing.durationMinutes = minutes
            existing.tagID = tagID
            existing.occurredAt = occurredAt
            existing.note = note
        } else {
            let created = ActivityLog(id: UUID(), content: content, durationMinutes: minutes,
                                      tagID: tagID, occurredAt: occurredAt, note: note)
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

    private func complete(fuzzy: FuzzyEvent) {
        fuzzy.status = FuzzyStatus.done
        fuzzy.completedAt = Date()
        let log = ActivityLog(id: UUID(), content: "完成了：\(fuzzy.title)", durationMinutes: 30,
                              tagID: fuzzy.tagID, occurredAt: Date(), fuzzyEventID: fuzzy.id)
        context.insert(log)
        try? context.save()
        Haptics.medium()
        logDraft = LogDraft(log: log, content: log.content, minutes: 30, tagID: fuzzy.tagID, note: "")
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
