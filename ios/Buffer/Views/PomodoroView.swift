import SwiftUI
import SwiftData

struct PomodoroView: View {
    @EnvironmentObject private var settings: AppSettings
    @Environment(\.modelContext) private var context
    @Query(sort: \PomodoroSession.createdAt, order: .reverse) private var sessions: [PomodoroSession]

    @Binding var scheduleToStart: ExactEvent?
    @State private var minutes = 25
    @State private var note = ""
    /// 计时状态提到 ObservableObject，和全屏专注层共用同一份剩余秒数。
    @StateObject private var timer = FocusTimerModel()
    /// 全屏专注层是否展开
    @State private var showFocusOverlay = false

    private let options = [15, 20, 25, 30, 45]

    private var isRunning: Bool { timer.isRunning(settings: settings) }
    private var isActive: Bool { timer.isActive(settings: settings) }
    private var remaining: Int { timer.remaining(settings: settings) }

    private var todaySessions: [PomodoroSession] {
        sessions.filter { Calendar.current.isDateInToday($0.startTime) }
    }
    private var completedToday: Int { todaySessions.filter { $0.completed }.count }
    private var focusMinutesToday: Int {
        todaySessions.reduce(0) { $0 + ($1.actualDuration ?? $1.plannedDuration) }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 18) {
                ring
                controls
                picker
                summary
                history
            }
            .padding(20)
            .padding(.bottom, Metric.fabClearance)
        }
        .scrollIndicators(.hidden)
        .background(.clear)
        .navigationTitle("专注")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: timer.now) { _, _ in
            autoCompleteIfNeeded()
        }
        .onAppear {
            timer.refresh()
            if let schedule = scheduleToStart {
                scheduleToStart = nil
                if isActive {
                    presentFocusOverlayIfNeeded()
                } else {
                    autoCompleteIfNeeded()
                    minutes = 25
                    note = schedule.title
                    start(scheduleID: schedule.id)
                }
            } else {
                presentFocusOverlayIfNeeded()
            }
        }
        .fullScreenCover(isPresented: $showFocusOverlay) {
            FocusOverlayView(
                settings: settings,
                timer: timer,
                onFinish: { completed in
                    // 落库只留 finish 这一份实现，专注层不复制一份。
                    finish(completed: completed)
                    showFocusOverlay = false
                },
                onInterrupt: {
                    // 退出聚焦 = 中断：记一条中断记录并清掉计时（内部自己关层）。
                    interruptFocus()
                }
            )
            .presentationBackground(.clear)
        }
    }

    /// 从别处回到专注页时，如果这一颗番茄还在跑，就把专注层补上。
    private func presentFocusOverlayIfNeeded() {
        guard timer.isActive(settings: settings) else { return }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) {
            guard timer.isActive(settings: settings) else { return }
            showFocusOverlay = true
        }
    }

    /// 倒计时归零时自动记一次「完成」。
    /// 专注层展开时由层内自己淡出并回传 completed，这里跳过避免记两次。
    private func autoCompleteIfNeeded() {
        guard !showFocusOverlay else { return }
        guard timer.pausedRemaining == nil, settings.focusEndAt > 0 else { return }
        guard settings.remainingSeconds(now: timer.now) <= 0 else { return }
        finish(completed: true)
    }

    private var ring: some View {
        ZStack {
            Circle()
                .stroke(Color.black.opacity(0.06), lineWidth: 12)
            if progress > 0.0001 {
                Circle()
                    .trim(from: 0, to: progress)
                    .stroke(Brand.green, style: StrokeStyle(lineWidth: 12, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .animation(.linear(duration: 0.9), value: progress)
            }
            VStack(spacing: 6) {
                Text(isActive ? timeText : "\(minutes):00")
                    .font(.system(size: 52, weight: .heavy, design: .rounded).monospacedDigit())
                    .foregroundStyle(Brand.ink)
                    .contentTransition(.numericText())
                Text(statusText)
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.ink.opacity(0.45))
            }
        }
        .frame(width: 250, height: 250)
        .padding(.top, 4)
    }

    private var statusText: String {
        if timer.pausedRemaining != nil { return "已暂停" }
        return isRunning ? "专注中" : "准备"
    }

    @ViewBuilder
    private var controls: some View {
        if isActive {
            HStack(spacing: 10) {
                SecondaryPillButton(title: timer.pausedRemaining == nil ? "暂停" : "继续") {
                    timer.togglePause(settings: settings)
                }
                SecondaryPillButton(title: "结束") {
                    // 提前结束 = 手动收尾，不算中断（interruptedAt 留空）。
                    finish(completed: remaining <= 0)
                }
                SecondaryPillButton(title: "退出聚焦") {
                    // 和全屏层同一个语义：退出即中断。
                    Haptics.rigid()
                    interruptFocus()
                    dismiss()
                }
            }
        } else {
            VStack(spacing: 10) {
                BufferTextField(placeholder: "这一颗番茄要做什么？", text: $note)
                PrimaryPillButton(title: "开始专注") { start() }
            }
        }
    }

    private var picker: some View {
        FlowLayout(spacing: 8, lineSpacing: 8) {
            ForEach(options, id: \.self) { value in
                Button {
                    guard !isActive else { return }
                    minutes = value
                    Haptics.tick()
                } label: {
                    Text("\(value) 分")
                        .font(.system(size: 13, weight: .medium))
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                        .padding(.horizontal, 14)
                        .frame(height: 34)
                        .foregroundStyle(minutes == value ? Brand.green : Brand.ink.opacity(0.72))
                        .background {
                            Capsule().fill(minutes == value ? Brand.green.opacity(0.16) : Color.white.opacity(0.22))
                        }
                        .overlay {
                            Capsule().strokeBorder(Color.white.opacity(minutes == value ? 0.5 : 0.28), lineWidth: 0.8)
                        }
                }
                .buttonStyle(PressableStyle(scale: 0.95))
                .disabled(isActive)
                .opacity(isActive ? 0.55 : 1)
            }
        }
    }

    private var summary: some View {
        GlassCard(corner: 22, tintAlpha: 0.34) {
            VStack(alignment: .leading, spacing: 0) {
                Text("今日 · \(Clock.monthDay(Clock.today()))")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(Brand.ink.opacity(0.5))
                    .padding(.top, 12)
                    .padding(.bottom, 4)

                summaryRow("番茄数", "\(completedToday)")
                Rectangle()
                    .fill(Brand.ink.opacity(0.07))
                    .frame(height: 1)
                summaryRow("专注分钟", "\(focusMinutesToday) 分钟")
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 8)
        }
    }

    private func summaryRow(_ label: String, _ value: String) -> some View {
        HStack {
            Text(label)
                .font(.system(size: 14))
                .foregroundStyle(Brand.ink.opacity(0.62))
            Spacer(minLength: 12)
            Text(value)
                .font(.system(size: 15, weight: .semibold))
                .monospacedDigit()
                .foregroundStyle(Brand.ink.opacity(0.9))
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
                .contentTransition(.numericText())
                .animation(Motion.numeric, value: value)
        }
        .frame(minHeight: 46)
    }

    private var history: some View {
        VStack(alignment: .leading, spacing: 10) {
            SectionHeader(title: "最近", count: sessions.count)
            if sessions.isEmpty {
                EmptyHint(text: "还没有专注记录。")
            } else {
                ForEach(sessions.prefix(8)) { session in
                    HStack {
                        Image(systemName: session.completed ? "checkmark.circle.fill" : "circle.dashed")
                            .font(.system(size: 13))
                            .foregroundStyle(session.completed ? Brand.green : Brand.ink.opacity(0.3))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(session.note.isEmpty ? "专注 \(session.actualDuration ?? session.plannedDuration) 分钟" : session.note)
                                .font(.system(size: 14))
                                .foregroundStyle(Brand.ink.opacity(0.85))
                                .lineLimit(1)
                            Text(Clock.dayText(session.startTime) + " " + Clock.timeText(session.startTime)
                                 + (session.interruptedAt != nil ? " · 已中断" : ""))
                                .font(.system(size: 11))
                                .foregroundStyle(Brand.ink.opacity(0.4))
                        }
                        Spacer()
                    }
                    .padding(.vertical, 4)
                }
            }
        }
    }

    private var progress: Double {
        // 未开始 / 已结束时不要画满环：focusTotalSeconds 是 0 时 FocusTimerModel 会返回 0。
        timer.progress(settings: settings)
    }

    private var timeText: String {
        String(format: "%02d:%02d", remaining / 60, remaining % 60)
    }

    private func start(scheduleID: UUID? = nil) {
        Haptics.medium()
        settings.startFocus(minutes: minutes, prompt: note)
        // 对齐基准时刻：直接把 endAt 当 now 会显示成 25:01。
        timer.reset()
        let session = PomodoroSession(id: UUID(), scheduleID: scheduleID, startTime: Date(), plannedDuration: minutes,
                                      completed: false, note: note, phase: PomodoroPhase.focus,
                                      createdAt: Date())
        context.insert(session)
        try? context.save()
        // 开始计时即弹出全屏专注层
        showFocusOverlay = true
    }

    private func finish(completed: Bool) {
        // 防重入：层内到点 / 手动结束可能和页面自动完成撞在一起。
        guard settings.focusEndAt > 0 || timer.pausedRemaining != nil else { return }
        let elapsedSeconds = max(settings.focusTotalSeconds - remaining, 0)
        let elapsed = max(Int((Double(elapsedSeconds) / 60).rounded()), 0)
        timer.reset()
        if let last = sessions.first, last.completed == false, last.actualDuration == nil {
            last.actualDuration = max(elapsed, 1)
            last.completed = completed
            // 手动结束 ≠ 中断：interruptedAt 只由「退出聚焦」写。
            last.interruptedAt = nil
        }
        settings.clearFocus()
        try? context.save()
        if completed { Haptics.medium() } else { Haptics.rigid() }
    }

    /// 「退出聚焦」= 中断这一颗番茄：按已专注的整分钟落一条中断记录，再清掉计时。
    /// 开始计时时已经插过一条未完成记录，这里补字段而不是再插一条，避免一次专注记两条。
    private func interruptFocus() {
        // 和 finish 同一套防重入：没有在跑的番茄就直接放弃。
        guard settings.focusEndAt > 0 || timer.pausedRemaining != nil else { return }
        let endAt = settings.focusEndAt
        let total = settings.focusTotalSeconds
        let remaining = timer.remaining(settings: settings)
        // 中断按「已专注的整分钟」向下取整，最少记 1 分钟。
        let elapsedMinutes = max(max(total - remaining, 0) / 60, 1)
        let interruptedAt = Date()
        let startTime = endAt > 0 ? Date(timeIntervalSince1970: endAt - Double(total)) : Date()
        let plannedMinutes = max(total / 60, 1)
        if let last = sessions.first, last.completed == false, last.actualDuration == nil {
            last.startTime = startTime
            last.plannedDuration = plannedMinutes
            last.actualDuration = elapsedMinutes
            last.completed = false
            last.interruptedAt = interruptedAt
            last.note = note
            last.phase = PomodoroPhase.focus
        } else {
            context.insert(PomodoroSession(
                startTime: startTime,
                plannedDuration: plannedMinutes,
                actualDuration: elapsedMinutes,
                completed: false,
                interruptedAt: interruptedAt,
                note: note,
                phase: PomodoroPhase.focus,
                createdAt: interruptedAt
            ))
        }
        timer.reset()
        settings.clearFocus()
        showFocusOverlay = false
        try? context.save()
    }
}
