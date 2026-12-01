import SwiftUI
import Combine

// MARK: - 计时状态（PomodoroView 与专注层共用同一份剩余秒数）

/// 番茄钟的唯一计时源。
/// 之前剩余时间散在 PomodoroView 的 `now` / `pausedRemaining` 两个 @State 里，
/// 专注层如果自己再起一个 Timer，就会和页面各算一套、出现两个不同的时间。
/// 这里把「当前时刻 + 暂停时冻结的秒数」收进一个 ObservableObject：
/// - 秒跳由内部 Timer 驱动；
/// - 剩余秒数 / 进度都从 AppSettings.focusEndAt 推导，两处界面读到的是同一份值。
final class FocusTimerModel: ObservableObject {
    @Published private(set) var now = Date()
    /// 暂停时冻结的剩余秒数；nil 表示没有暂停
    @Published private(set) var pausedRemaining: Int?

    private var ticker: AnyCancellable?

    init() {
        // 与 PomodoroView 原来的写法一致：1 秒、main、common run loop。
        ticker = Timer.publish(every: 1, on: .main, in: .common)
            .autoconnect()
            .sink { [weak self] date in
                self?.now = date
            }
    }

    /// 重新取一次当前时刻（开计时 / 页面出现时用，避免显示 25:01 这种越界值）。
    func refresh() {
        now = Date()
    }

    /// 清空暂停态，并把基准时刻对到「现在」。
    func reset() {
        pausedRemaining = nil
        now = Date()
    }

    // 以下方法要读 AppSettings（@MainActor），逐个标 @MainActor：
    // 调用方都是 View（body 已是 MainActor），而 Timer 回调只碰 now / pausedRemaining。

    @MainActor
    func isRunning(settings: AppSettings) -> Bool {
        pausedRemaining == nil && settings.focusEndAt > now.timeIntervalSince1970
    }

    @MainActor
    func isActive(settings: AppSettings) -> Bool {
        isRunning(settings: settings) || pausedRemaining != nil
    }

    @MainActor
    func remaining(settings: AppSettings) -> Int {
        if let pausedRemaining { return pausedRemaining }
        return max(settings.remainingSeconds(now: now), 0)
    }

    /// 进度 0...1。不要求 isRunning：自然到 0 的那一帧还要把圆环画满；
    /// 但 endAt 已清零（没在计时）时必须返回 0，别把环画成满格。
    @MainActor
    func progress(settings: AppSettings) -> Double {
        guard settings.focusTotalSeconds > 0, settings.focusEndAt > 0 else { return 0 }
        let total = Double(settings.focusTotalSeconds)
        let passed = total - Double(remaining(settings: settings))
        return min(max(passed / total, 0), 1)
    }

    @MainActor
    func togglePause(settings: AppSettings) {
        if let pausedRemaining {
            // 继续：从冻结的剩余秒数接着跑
            settings.focusEndAt = Date().timeIntervalSince1970 + Double(pausedRemaining)
            self.pausedRemaining = nil
        } else {
            // 暂停：把当时剩余秒数冻住，endAt 先不动
            self.pausedRemaining = max(settings.remainingSeconds(now: Date()), 0)
        }
        Haptics.soft()
        now = Date()
    }
}

// MARK: - 全屏专注层

/// 安卓 FocusOverlay 的 iOS 版本：近黑背景、超大等宽时间、呼吸圆环、底部三颗玻璃胶囊。
/// 由 PomodoroView 用 fullScreenCover 呈现；计时状态与页面共用 FocusTimerModel。
struct FocusOverlayView: View {
    @ObservedObject var settings: AppSettings
    @ObservedObject var timer: FocusTimerModel

    /// 本次专注结束（completed 区分自然走完 / 手动结束），回 PomodoroView 落库。
    var onFinish: (Bool) -> Void
    /// 「退出聚焦」= 中断本次番茄，回 PomodoroView 记一条中断记录并清掉计时。
    var onInterrupt: () -> Void

    @State private var shown = false
    @State private var closing = false

    private var remaining: Int { timer.remaining(settings: settings) }
    private var isPaused: Bool { timer.pausedRemaining != nil }

    private var totalMinutes: Int {
        settings.focusTotalSeconds > 0 ? max(settings.focusTotalSeconds / 60, 1) : 25
    }

    private var timeText: String {
        String(format: "%02d:%02d", remaining / 60, remaining % 60)
    }

    var body: some View {
        GeometryReader { geo in
            let width = geo.size.width
            let diameter = min(width * 0.78, 340)
            let timeSize = min(width * 0.26, 128)

            ZStack {
                // 背景铺满整屏（含状态栏 / Home 指示条区域），内容留在安全区内。
                FocusBackdrop()
                    .ignoresSafeArea()

                VStack(spacing: 0) {
                    topBar

                    Spacer(minLength: 12)

                    ring(diameter: diameter, timeSize: timeSize)

                    Spacer(minLength: 20)

                    bottomBar
                        .frame(maxWidth: 560)
                        .padding(.bottom, 24)
                }
                .padding(.horizontal, width > 700 ? 28 : 20)
                .padding(.top, 8)
                .frame(width: width, height: geo.size.height)
                .opacity(shown ? 1 : 0)
                .scaleEffect(shown ? 1 : 0.96)
            }
        }
        .statusBarHidden(true)
        .onAppear {
            withAnimation(.spring(response: 0.42, dampingFraction: 0.86)) {
                shown = true
            }
            closeIfFinished()
        }
        .onChange(of: remaining) { _, value in
            if value <= 0 { closeIfFinished() }
        }
    }

    // MARK: 顶部

    private var topBar: some View {
        HStack {
            Text("专注")
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(Color.white.opacity(0.5))

            Spacer()

            Image(systemName: "ellipsis")
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(Color.white.opacity(0.42))
                .frame(width: 44, height: 44)
        }
        .padding(.horizontal, 4)
    }

    // MARK: 中间圆环 + 时间

    private func ring(diameter: CGFloat, timeSize: CGFloat) -> some View {
        let stroke: CGFloat = 12
        let progress = timer.progress(settings: settings)

        return ZStack {
            Circle()
                .stroke(Color.white.opacity(0.08), lineWidth: stroke)

            if progress > 0.0005 {
                Circle()
                    .trim(from: 0, to: progress)
                    .stroke(Brand.green, style: StrokeStyle(lineWidth: stroke, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .animation(.linear(duration: 1), value: progress)
            }

            // 12 点方向的小圆点（安卓版本也有），压在圆环描边上
            Circle()
                .fill(Brand.green)
                .frame(width: 8, height: 8)
                .offset(y: -diameter / 2)

            VStack(spacing: 12) {
                Text(timeText)
                    .font(.system(size: timeSize, weight: .semibold, design: .rounded))
                    .monospacedDigit()
                    .foregroundStyle(Color.white.opacity(0.96))
                    .lineLimit(1)
                    .fixedSize(horizontal: true, vertical: false)
                    .contentTransition(.numericText(countsDown: true))
                    .animation(Motion.numeric, value: remaining)

                Text("专注 \(totalMinutes) 分钟")
                    .font(.system(size: 13))
                    .foregroundStyle(Color.white.opacity(0.55))
                    .lineLimit(1)
            }
        }
        .frame(width: diameter, height: diameter)
    }

    // MARK: 底部三颗胶囊

    private var bottomBar: some View {
        HStack(spacing: 10) {
            FocusCapsule(title: isPaused ? "继续" : "暂停") {
                timer.togglePause(settings: settings)
            }

            FocusCapsule(title: "结束") {
                finish()
            }

            // 中断语义：文案照旧，只把字色压成现有珊瑚色，提示这一步会结束番茄。
            FocusCapsule(title: "退出聚焦", tint: Color(hex: 0xCF5B4C)) {
                interrupt()
            }
        }
    }

    // MARK: 收起

    private func finish() {
        guard !closing else { return }
        closing = true
        // 在点击/到点这一刻定下结果，别等淡出动画结束再读（可能已经跨秒）。
        let completed = remaining <= 0
        withAnimation(.spring(response: 0.42, dampingFraction: 0.86)) {
            shown = false
        }
        // 等淡出 + 缩小走完，再交给 PomodoroView 落库并关层。
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.38) {
            onFinish(completed)
        }
    }

    /// 时间没走完就退出 = 中断：先淡出，再交给 PomodoroView 记一条中断记录并清掉计时。
    private func interrupt() {
        guard !closing else { return }
        closing = true
        Haptics.rigid()
        withAnimation(.spring(response: 0.42, dampingFraction: 0.86)) {
            shown = false
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.38) {
            onInterrupt()
        }
    }

    /// 时间自然走到 0：和点「结束」走同一套淡出，区别是 completed = true。
    private func closeIfFinished() {
        guard !closing, timer.pausedRemaining == nil, remaining <= 0 else { return }
        finish()
    }
}

// MARK: - 胶囊按钮

private struct FocusCapsule: View {
    let title: String
    /// 默认白 0.92；只有「退出聚焦」改成偏红的珊瑚色。
    var tint: Color = Color.white.opacity(0.92)
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(tint)
                .lineLimit(1)
                .frame(maxWidth: .infinity)
                .frame(height: 52)
                .background(Capsule().fill(Color.white.opacity(0.10)))
                .overlay(Capsule().stroke(Color.white.opacity(0.14), lineWidth: 1))
                .contentShape(Capsule())
        }
        .buttonStyle(PressableStyle(scale: 0.96))
    }
}

// MARK: - 背景

/// 近黑墨绿渐变 + 两团极低 alpha 的绿色光斑缓慢漂移。
/// 专注层刻意不用首页的 12 时段背景：专注要黑，眼睛才收得回来。
private struct FocusBackdrop: View {
    @State private var drifting = false

    var body: some View {
        GeometryReader { geo in
            ZStack {
                LinearGradient(
                    colors: [Color(hex: 0x0B0F0E), Color(hex: 0x101614)],
                    startPoint: .top,
                    endPoint: .bottom
                )

                Circle()
                    .fill(Brand.green.opacity(0.06))
                    .frame(width: geo.size.width * 0.92, height: geo.size.width * 0.92)
                    .blur(radius: 90)
                    .offset(
                        x: drifting ? -geo.size.width * 0.20 : geo.size.width * 0.16,
                        y: drifting ? -geo.size.height * 0.10 : geo.size.height * 0.12
                    )

                Circle()
                    .fill(Brand.greenDeep.opacity(0.06))
                    .frame(width: geo.size.width * 0.72, height: geo.size.width * 0.72)
                    .blur(radius: 80)
                    .offset(
                        x: drifting ? geo.size.width * 0.18 : -geo.size.width * 0.14,
                        y: drifting ? geo.size.height * 0.14 : -geo.size.height * 0.08
                    )
            }
            .clipped()
            .onAppear {
                withAnimation(.easeInOut(duration: 18).repeatForever(autoreverses: true)) {
                    drifting = true
                }
            }
        }
    }
}
