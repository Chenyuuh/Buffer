import SwiftUI
import SwiftData
import UIKit

struct TodayView: View {
    @ObservedObject var settings: AppSettings
    @Binding var expanded: Bool

    @Query(sort: \ExactEvent.startAt) private var exacts: [ExactEvent]
    @Query(sort: \FuzzyEvent.createdAt) private var fuzzies: [FuzzyEvent]
    @Query(sort: \TodoItem.createdAt) private var todos: [TodoItem]
    @Query(sort: \Tag.sortOrder) private var tags: [Tag]
    @Environment(\.modelContext) private var context

    @State private var newTodo = ""
    @FocusState private var todoFocused: Bool
    /// 键盘上沿在窗口坐标系里的 y；0 表示键盘没弹。页面不随键盘压缩，
    /// 只有随手记的浮动输入条贴到这条线上方。
    @State private var keyboardTop: CGFloat = 0

    var onOpenCalendar: () -> Void = {}
    var onAddExact: () -> Void = {}
    var onAddFuzzy: () -> Void = {}
    var onTapExact: (ExactEvent) -> Void = { _ in }
    var onFocusExact: (ExactEvent) -> Void = { _ in }
    var onLogExact: (ExactEvent) -> Void = { _ in }
    var onTapFuzzy: (FuzzyEvent) -> Void = { _ in }
    var onCompleteFuzzy: (FuzzyEvent) -> Void = { _ in }
    var onOpenQuickAdd: () -> Void = {}
    var onOpenAdd: () -> Void = {}

    private var today: Date { Clock.today() }
    private var todayExacts: [ExactEvent] { exacts.filter { $0.overlaps(today) } }
    private var doneExacts: [ExactEvent] { todayExacts.filter(\.done) }
    private var openExacts: [ExactEvent] { todayExacts.filter { !$0.done } }
    private var pool: [FuzzyEvent] { fuzzies.filter(\.isActive) }

    private var tagColors: [UUID: Int64] {
        Dictionary(uniqueKeysWithValues: tags.map { ($0.id, $0.color) })
    }

    var body: some View {
        GeometryReader { geo in
            let diameter = min(geo.size.width * 0.34, 148, max(68, geo.size.height * 0.24))
            let heroTop = expanded ? 0 : max((geo.size.height - 400) / 5, 0)
            // 浮栏底边（含模糊条）贴住键盘上沿，胶囊自己再留 10pt。
            let floatingBottom = max(geo.frame(in: .global).maxY - keyboardTop, 0)

            ZStack(alignment: .bottom) {
                VStack(spacing: 12) {
                    header
                        .padding(.top, heroTop)

                    if expanded {
                        expandedLayout
                            .transition(.opacity.combined(with: .scale(scale: 0.94, anchor: .top)))
                    } else {
                        collapsedLayout(diameter: diameter)
                            .transition(.opacity.combined(with: .scale(scale: 0.94, anchor: .top)))
                    }
                }
                .frame(width: geo.size.width, height: geo.size.height, alignment: .top)

                if todoFocused && keyboardTop > 0 {
                    FloatingInputBar(text: newTodo, onSubmit: commitTodo)
                        .padding(.bottom, floatingBottom)
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                }
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .top)
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillChangeFrameNotification)) { note in
                guard let frame = note.userInfo?[UIResponder.keyboardFrameEndUserInfoKey] as? CGRect else { return }
                applyKeyboardFrame(frame)
            }
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
                withAnimation(.easeOut(duration: 0.2)) { keyboardTop = 0 }
            }
        }
        // 键盘弹起时不压缩页面：主体原地不动，只有上面的浮栏贴着键盘走。
        .ignoresSafeArea(.keyboard, edges: .bottom)
    }

    // MARK: 顶部（两态共用：折叠态字号放大，展开态收回原尺寸）

    private var header: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .center, spacing: 8) {
                Text(Clock.greeting())
                    .font(.system(size: expanded ? 13 : 18))
                    .foregroundStyle(expanded ? Brand.ink.opacity(0.48) : Brand.inkSoft)
                Spacer()
                if expanded {
                    Button(action: toggleExpanded) {
                        pillShape(icon: "chevron.up")
                    }
                    .buttonStyle(PressableStyle(scale: 0.94))
                    .accessibilityLabel("收起今天")
                }
                Button(action: onOpenCalendar) {
                    Image(systemName: "calendar")
                        .font(.system(size: 17, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.72))
                        .frame(width: 44, height: 44)
                        .glassPanel(in: Circle(), interactive: true)
                }
                .buttonStyle(PressableStyle(scale: 0.94))
                .accessibilityLabel("日历")
            }

            Text("Buffer")
                .font(.system(size: expanded ? 40 : 50, weight: .heavy))
                .kerning(expanded ? 0 : -1)
                .foregroundStyle(Brand.ink)
                .padding(.top, expanded ? -6 : -8)

            HStack(spacing: 6) {
                Text(Clock.monthDayWithWeekday(today))
                    .font(.system(size: expanded ? 14 : 17, weight: .medium))
                    .monospacedDigit()
                    .foregroundStyle(expanded ? Brand.ink.opacity(0.72) : Brand.inkSoft)
            }
            .padding(.top, expanded ? 2 : 4)
        }
        .padding(.horizontal, 20)
        .padding(.top, 8)
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    // MARK: 折叠态

    private func collapsedLayout(diameter: CGFloat) -> some View {
        VStack(spacing: 0) {
            Spacer(minLength: 10)
            Button(action: toggleExpanded) {
                VStack(spacing: 14) {
                    HStack(alignment: .top, spacing: 16) {
                        counterCell(value: openExacts.count, accent: Brand.blue, label: "必须准点", diameter: diameter)
                        counterCell(value: pool.count, accent: Brand.green, label: "缓冲在池", diameter: diameter)
                    }
                    pillShape(icon: "chevron.down")
                }
                .frame(maxWidth: .infinity)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityHint("展开今天")
            Spacer(minLength: 14)
            GlassFusion(spacing: 8) {
                HStack(spacing: 10) {
                    quickAddPill
                    Button {
                        Haptics.soft()
                        onOpenAdd()
                    } label: {
                        Image(systemName: "plus")
                            .font(.system(size: 23, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(width: 56, height: 56)
                            .glassPanel(in: Circle(), tint: Brand.green, tier: .solid, interactive: true)
                    }
                    .buttonStyle(PressableStyle(scale: 0.94))
                    .accessibilityLabel("记一笔")
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 14)
        }
    }

    private var quickAddPill: some View {
        Button {
            Haptics.soft()
            onOpenQuickAdd()
        } label: {
            HStack(spacing: 8) {
                Text("说一句，拆成几件事")
                    .font(.system(size: 15))
                    .foregroundStyle(Brand.inkSoft)
                    .lineLimit(1)
                Spacer(minLength: 0)
                Image(systemName: "plus")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(Brand.greenDeep)
                    .frame(width: 34, height: 34)
                    .background(Circle().fill(Brand.green.opacity(0.18)))
            }
            .padding(.leading, 16)
            .padding(.trailing, 7)
            .frame(height: 48)
            .glassPanel(in: Capsule(), tier: .thin, interactive: true)
        }
        .buttonStyle(PressableStyle(scale: 0.96))
    }

    // MARK: 展开态：两栏 + 随手记

    /// 两栏撑满剩余高度，随手记卡片固定在底部；
    /// 不再整页滚动，键盘只影响浮在上面的输入条。
    private var expandedLayout: some View {
        VStack(spacing: 12) {
            HStack(alignment: .top, spacing: 10) {
                exactColumn
                poolColumn
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .padding(.horizontal, 16)

            todosCard
                .padding(.bottom, 10)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private func counterCell(value: Int, accent: Color, label: String, diameter: CGFloat) -> some View {
        VStack(spacing: 0) {
            ZStack {
                Circle()
                    .strokeBorder(Brand.ink.opacity(0.12), lineWidth: 1)
                Text("\(value)")
                    .font(.system(size: min(diameter * 0.45, 64), weight: .bold))
                    .monospacedDigit()
                    .foregroundStyle(Brand.ink)
                    .lineLimit(1)
                    .minimumScaleFactor(0.55)
                    .contentTransition(.numericText())
                    .animation(Motion.base, value: value)
            }
            .frame(width: diameter, height: diameter)
            Capsule()
                .fill(accent)
                .frame(width: 28, height: 3)
                .padding(.top, 8)

            Text(label)
                .font(.system(size: 13))
                .foregroundStyle(Brand.inkSoft)
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
                .padding(.top, 8)
        }
        .frame(width: diameter)
    }

    private func pillShape(icon: String) -> some View {
        Image(systemName: icon)
            .font(.system(size: 15, weight: .semibold))
            .foregroundStyle(Brand.inkSoft)
            .frame(width: 44, height: 28)
            .contentShape(Rectangle())
    }

    private func toggleExpanded() {
        Haptics.soft()
        // 收起 / 展开前先收掉键盘，避免卡片被移除后 @FocusState 还留着焦点、
        // 下次展开时键盘又自己弹回来。
        todoFocused = false
        withAnimation(.spring(response: 0.38, dampingFraction: 0.82)) {
            expanded.toggle()
        }
    }

    // MARK: 左栏：精确日程

    private var exactColumn: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader(title: "精确日程",
                          count: openExacts.count,
                          accent: Brand.blue,
                          trailing: AnyView(addGlyph(label: "新建精确日程", action: onAddExact)))

            if todayExacts.isEmpty {
                emptyCard(title: "今天没安排", height: 104)
            } else {
                ScrollView {
                    VStack(spacing: 8) {
                        ForEach(Array(openExacts.enumerated()), id: \.element.id) { index, event in
                            exactRow(event)
                                .staggerIn(index)
                        }
                        if !doneExacts.isEmpty {
                            SectionHeader(title: "已完成", count: doneExacts.count)
                            VStack(spacing: 0) {
                                ForEach(doneExacts) { event in
                                    Button { onLogExact(event) } label: {
                                        HStack(spacing: 8) {
                                            Image(systemName: "checkmark")
                                                .foregroundStyle(Brand.greenDeep)
                                            Text(event.title)
                                                .strikethrough()
                                                .foregroundStyle(Brand.inkSoft)
                                                .lineLimit(1)
                                            Spacer(minLength: 0)
                                        }
                                        .font(.system(size: 14, weight: .medium))
                                        .padding(.horizontal, 12)
                                        .frame(minHeight: 44)
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)
                                    .accessibilityHint("补记活动记录")
                                }
                            }
                            .glassPanel(corner: 20, tier: .thin)
                        }
                    }
                }
                .scrollIndicators(.hidden)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity)
    }

    private func addGlyph(label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: "plus")
                .font(.system(size: 13, weight: .bold))
                .foregroundStyle(Brand.ink.opacity(0.5))
                .frame(width: 26, height: 26)
                .contentShape(Circle())
        }
        .buttonStyle(PressableStyle(scale: 0.9))
        .accessibilityLabel(label)
    }

    private func exactRow(_ event: ExactEvent) -> some View {
        Button { onTapExact(event) } label: {
            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(Clock.hm(event.startAt))
                        .font(.system(size: 15, weight: .semibold))
                        .monospacedDigit()
                    Text(Clock.hm(event.endAt))
                        .font(.system(size: 13))
                        .monospacedDigit()
                        .foregroundStyle(Brand.ink.opacity(0.45))
                }
                .foregroundStyle(Brand.ink.opacity(event.done ? 0.45 : 0.9))
                .frame(width: 48, alignment: .leading)

                Text(event.title)
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(Brand.ink.opacity(event.done ? 0.45 : 0.92))
                    .strikethrough(event.done)
                    .lineLimit(2)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 12)
            .glassPanel(corner: 20, tier: .thin, interactive: true)
        }
        .buttonStyle(PressableStyle(scale: 0.98))
        .simultaneousGesture(LongPressGesture().onEnded { _ in
            Haptics.soft()
            onFocusExact(event)
        })
        .accessibilityAction(named: Text("开始专注")) { onFocusExact(event) }
    }

    // MARK: 右栏：缓冲池

    private var poolColumn: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader(title: "缓冲池",
                          count: pool.count,
                          accent: Brand.green,
                          trailing: AnyView(addGlyph(label: "新建缓冲事项", action: onAddFuzzy)))

            if pool.isEmpty {
                emptyCard(title: "池子是空的", height: 104)
            } else {
                ScrollView {
                    VStack(spacing: 10) {
                        ForEach(Array(sortedPool.enumerated()), id: \.element.id) { index, fuzzy in
                            WaterCard(
                                fuzzy: fuzzy,
                                tagColor: fuzzy.tagID.flatMap { tagColors[$0] }.map { Brand.tagColor(argb: $0) } ?? Brand.tagFallback,
                                compact: true,
                                onTap: { onTapFuzzy(fuzzy) },
                                onComplete: { onCompleteFuzzy(fuzzy) }
                            )
                            .staggerIn(index)
                        }
                    }
                }
                .scrollIndicators(.hidden)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity)
    }

    private var sortedPool: [FuzzyEvent] {
        pool.sorted { $0.effectiveUrgency().progress > $1.effectiveUrgency().progress }
    }

    private func emptyCard(title: String, height: CGFloat) -> some View {
        GlassCard(corner: 20) {
            VStack(alignment: .leading, spacing: 4) {
                Text(title)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(Brand.ink.opacity(0.85))

            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
        }
        .frame(height: height)
    }

    // MARK: 随手记

    private var todosCard: some View {
        GlassCard(corner: 26) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 8) {
                    Text("随手记")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(Brand.ink.opacity(0.88))
                    Text("\(todos.filter { !$0.done }.count)")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(Brand.amber)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(Capsule().fill(Brand.amber.opacity(0.14)))
                    Spacer()
                }

                HStack(spacing: 8) {
                    TextField("随手记一句", text: $newTodo)
                        .font(.system(size: 15))
                        .focused($todoFocused)
                        .submitLabel(.done)
                        .onSubmit(commitTodo)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 13)
                        .background(Capsule().fill(Color.white.opacity(0.26)))
                        .overlay(Capsule().strokeBorder(Color.white.opacity(0.34), lineWidth: 0.8))

                    Button(action: addTodo) {
                        Image(systemName: "plus")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(width: 46, height: 46)
                            .background(Circle().fill(Brand.green.opacity(newTodo.isEmpty ? 0.4 : 1)))
                    }
                    .buttonStyle(PressableStyle(scale: 0.94))
                    .disabled(newTodo.isEmpty)
                }

                if todos.isEmpty {
                    Text("还没有随手记")
                        .font(.system(size: 12))
                        .foregroundStyle(Brand.ink.opacity(0.4))
                } else {
                    VStack(spacing: 0) {
                        ForEach(todos) { todo in
                            Button {
                                toggle(todo)
                                Haptics.soft()
                            } label: {
                                HStack(spacing: 10) {
                                    Image(systemName: todo.done ? "checkmark.circle.fill" : "circle")
                                        .font(.system(size: 17))
                                        .foregroundStyle(todo.done ? Brand.green : Brand.ink.opacity(0.3))
                                    Text(todo.content)
                                        .font(.system(size: 14))
                                        .foregroundStyle(Brand.ink.opacity(todo.done ? 0.4 : 0.85))
                                        .strikethrough(todo.done)
                                        .lineLimit(1)
                                    Spacer(minLength: 0)
                                }
                                .padding(.vertical, 7)
                            }
                            .buttonStyle(PressableStyle(scale: 0.98))
                        }
                    }
                }
            }
            .padding(16)
        }
        .padding(.horizontal, 16)
    }

    // MARK: 动作

    /// 浮栏发送键 / 键盘回车：先落库，再收键盘；页面本身不回弹。
    private func commitTodo() {
        if !newTodo.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            addTodo()
        }
        withAnimation(Motion.base) { todoFocused = false }
    }

    /// 把键盘 frame（屏幕坐标）换算到窗口坐标，记下键盘上沿。
    /// 页面已经 ignoresSafeArea(.keyboard)，浮栏靠这个值贴到键盘上方。
    @MainActor
    private func applyKeyboardFrame(_ frame: CGRect) {
        let scene = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }
        guard let window = scene?.windows.first(where: \.isKeyWindow) ?? scene?.windows.first else { return }
        let screen = window.windowScene?.screen ?? UIScreen.main
        let inWindow = window.convert(frame, from: screen.coordinateSpace)
        let visible = window.bounds.maxY - inWindow.minY
        withAnimation(.easeOut(duration: 0.2)) {
            keyboardTop = visible > 1 ? inWindow.minY : 0
        }
    }

    private func addTodo() {
        let text = newTodo.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        context.insert(TodoItem(content: text, createdAt: Date()))
        try? context.save()
        Haptics.soft()
        newTodo = ""
    }

    private func toggle(_ todo: TodoItem) {
        todo.done.toggle()
        todo.doneAt = todo.done ? Date() : nil
        try? context.save()
    }
}
