import SwiftUI

/// 水位卡：卡底色 = 极淡状态色，水 = 饱和状态色从底部填充，水面是流动的正弦波。
///
/// 传入 `onProgressChange` 后卡片支持竖向拖拽改水位（详情页 / 编辑页），
/// 列表里保持只读（默认 nil）。拖拽只改 `manualProgress`（0…1.4），不改天数。
struct WaterCard: View {
    let fuzzy: FuzzyEvent
    var tagColor: Color = Brand.tagFallback
    var compact: Bool = false
    var onTap: () -> Void = {}
    var onComplete: () -> Void = {}
    var onProgressChange: ((Double?) -> Void)? = nil

    /// 点击涟漪（起手时间，用 TimelineView 的 t 计）
    @State private var ripples: [Ripple] = []
    /// 排水动画起点
    @State private var drainStart: Double? = nil
    /// 排空后淡出
    @State private var gone = false
    /// 拖拽中的实时水位；nil = 没在拖
    @State private var dragValue: Double? = nil
    /// 拖拽起点水位
    @State private var dragBase: Double = 0
    /// 上一次触觉所在的 5% 档
    @State private var lastTickBucket: Int = -1

    private struct Ripple: Identifiable {
        let id = UUID()
        var start: Double
        var point: CGPoint
        var life: Double = 1.1
    }

    private var urgency: Urgency { fuzzy.urgency() }

    /// 当前水位（0…1.4）。配色和文案都从它推，而不是只看日期算出来的 stage：
    /// 手动拖到 100% 后，卡片要立刻变红、描述也要换掉。
    private var progress: Double { min(max(baseLevel, 0), 1.4) }

    private var toneStage: UrgencyStage {
        WaterStage.stage(progress: progress, daysLeft: urgency.daysLeft)
    }

    private var tone: (water: Color, deep: Color, pale: Color) { Brand.waterTone(toneStage) }
    private var corner: CGFloat { compact ? 22 : 26 }
    private var cardHeight: CGFloat { compact ? 104 : 150 }

    /// 当前水位：拖拽中 > 手动 > 按日期推算
    private var baseLevel: Double {
        if let dragValue { return dragValue }
        return WaterLevel.of(fuzzy)
    }

    private var numberText: String {
        if let dragValue { return "\(Int((dragValue * 100).rounded()))" }
        switch urgency.stage {
        case .notStarted: return "\(max(urgency.daysToStart, 0))"
        case .overdue: return "\(max(-urgency.daysLeft, 0))"
        default: return "\(max(urgency.daysLeft, 0))"
        }
    }

    private var unitText: String {
        if dragValue != nil { return "%" }
        switch urgency.stage {
        case .notStarted: return "天后"
        case .overdue: return "天前"
        default: return "天"
        }
    }

    var body: some View {
        if onProgressChange == nil {
            // 列表里：只读，保留按压回弹；点击涟漪叠加在按钮之上
            Button(action: onTap) { cardBody }
                .buttonStyle(PressableStyle(scale: 0.985))
                .simultaneousGesture(
                    SpatialTapGesture().onEnded { value in
                        addRipple(at: value.location)
                    }
                )
        } else {
            // 详情 / 编辑页：竖向拖拽改水位，轻点仍然打开详情
            cardBody
                .gesture(dragGesture)
                .simultaneousGesture(
                    SpatialTapGesture().onEnded { value in
                        addRipple(at: value.location)
                        onTap()
                    }
                )
                .scaleEffect(dragValue == nil ? 1 : 0.985)
                .animation(Motion.press, value: dragValue == nil)
        }
    }

    private var cardBody: some View {
        ZStack(alignment: .topLeading) {
            tone.pale

            TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { timeline in
                Canvas { context, size in
                    let t = timeline.date.timeIntervalSinceReferenceDate
                    let level = drainedLevel(base: baseLevel, t: t)
                    drawWaves(context: &context, size: size, progress: level, time: t)
                    drawRipples(context: &context, size: size, time: t)
                }
                .allowsHitTesting(false)
            }
            .clipShape(RoundedRectangle(cornerRadius: corner, style: .continuous))

            content
        }
        .frame(height: cardHeight)
        .clipShape(RoundedRectangle(cornerRadius: corner, style: .continuous))
        .overlay {
            if toneStage == .overdue {
                RoundedRectangle(cornerRadius: corner, style: .continuous)
                    .strokeBorder(tone.deep.opacity(0.55), lineWidth: 1)
            }
        }
        .contentShape(RoundedRectangle(cornerRadius: corner, style: .continuous))
        .scaleEffect(gone ? 0.98 : 1)
        .opacity(gone ? 0 : 1)
        .animation(Motion.drain, value: gone)
        .accessibilityAddTraits(.isButton)
        .accessibilityLabel("\(fuzzy.title)，\(numberText)\(unitText)")
    }

    // MARK: 拖拽

    private var dragGesture: some Gesture {
        DragGesture(minimumDistance: 4)
            .onChanged { value in
                guard onProgressChange != nil, !gone else { return }
                if dragValue == nil {
                    dragBase = WaterLevel.of(fuzzy)
                    Haptics.soft()
                    lastTickBucket = Int((dragBase * 20).rounded())
                }
                // 卡片高度 = 1.0 水位跨度（向上拖水位涨），允许超过 100% 到 140%
                let delta = -Double(value.translation.height) / Double(cardHeight)
                let next = min(max(dragBase + delta, 0), 1.4)
                dragValue = next

                let bucket = Int((next * 20).rounded())
                if bucket != lastTickBucket {
                    lastTickBucket = bucket
                    Haptics.tick()
                }
            }
            .onEnded { _ in
                guard onProgressChange != nil, let value = dragValue else { return }
                dragValue = nil
                let rounded = (value * 100).rounded() / 100
                onProgressChange?(rounded)
            }
    }

    private func addRipple(at point: CGPoint) {
        let t = Date().timeIntervalSinceReferenceDate
        ripples.removeAll { t - $0.start > $0.life }
        ripples.append(Ripple(start: t, point: point))
    }

    /// 排水：0.42s 内把当前水位放到 0（安卓 RunDrain 240ms×2 近似）
    private func drainedLevel(base: Double, t: Double) -> Double {
        guard let drainStart else { return base }
        let k = min(max((t - drainStart) / 0.42, 0), 1)
        return base * (1 - k)
    }

    // MARK: 内容

    private var content: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .top) {
                HStack(alignment: .firstTextBaseline, spacing: 2) {
                    Text(numberText)
                        .font(.system(size: compact ? 32 : 44, weight: .heavy, design: .rounded))
                        .monospacedDigit()
                        .foregroundStyle(Brand.ink)
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                        .contentTransition(.numericText())
                        .animation(Motion.numeric, value: numberText)
                    Text(unitText)
                        .font(.system(size: compact ? 11 : 13, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.62))
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                        .contentTransition(.numericText())
                }
                Spacer(minLength: 0)
                Button(action: complete) {
                    Circle()
                        .fill(Color.white.opacity(0.28))
                        .overlay(Circle().strokeBorder(Color.white.opacity(0.85), lineWidth: 2))
                        .frame(width: compact ? 22 : 26, height: compact ? 22 : 26)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("完成 \(fuzzy.title)")
            }

            if let dragValue {
                Text("\(Int((dragValue * 100).rounded()))% · 手动")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(Brand.ink.opacity(0.72))
                    .padding(.top, 4)
                    .contentTransition(.numericText())
            } else if !compact {
                Text(WaterStage.hint(toneStage))
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.ink.opacity(0.56))
                    .padding(.top, 4)
            }

            Spacer(minLength: 0)

            if !compact {
                Text(Clock.windowText(earliest: Int64(fuzzy.earliestEpochDay), latest: Int64(fuzzy.latestEpochDay)))
                    .font(.system(size: 11))
                    .foregroundStyle(Brand.ink.opacity(0.5))
                    .padding(.bottom, 4)
            }

            HStack(spacing: 5) {
                Circle()
                    .fill(tagColor)
                    .frame(width: 6, height: 6)
                Text(fuzzy.title)
                    .font(.system(size: compact ? 12 : 13, weight: .semibold))
                    .foregroundStyle(Brand.ink)
                    .lineLimit(1)
                if fuzzy.manualProgress != nil && compact {
                    Image(systemName: "hand.draw")
                        .font(.system(size: 9))
                        .foregroundStyle(Brand.ink.opacity(0.4))
                }
                Spacer(minLength: 0)
            }
        }
        .padding(compact ? 12 : 14)
    }

    // MARK: 完成（先排水，再消失）

    private func complete() {
        guard !gone, drainStart == nil else { return }
        Haptics.medium()
        drainStart = Date().timeIntervalSinceReferenceDate
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.44) {
            withAnimation(Motion.drain) { gone = true }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.68) {
            onComplete()
        }
    }

    // MARK: 绘制

    private func drawWaves(context: inout GraphicsContext, size: CGSize, progress: Double, time: TimeInterval) {
        let w = size.width
        let h = size.height
        let p = min(max(progress, 0.08), 1)
        let surface = h * (1 - CGFloat(p))
        let amplitude = min(5, h * 0.055)
        let wavelength = max(w * 1.25, 1)
        let seed = Double(abs(fuzzy.title.hashValue % 6283)) / 1000
        // 缓慢呼吸：整片水面上下浮动 1.5pt
        let bob = CGFloat(sin(time * 0.5)) * 1.5

        func wave(_ offsetY: CGFloat, _ phaseShift: CGFloat, _ speed: Double) -> Path {
            var path = Path()
            var x: CGFloat = 0
            path.move(to: CGPoint(x: 0, y: surface + offsetY + bob))
            while x <= w {
                let angle = (x / wavelength) * .pi * 2
                    + CGFloat(seed) + phaseShift
                    + CGFloat(time * speed)
                path.addLine(to: CGPoint(x: x, y: surface + offsetY + bob + amplitude * sin(angle)))
                x += 3
            }
            path.addLine(to: CGPoint(x: w, y: h + amplitude))
            path.addLine(to: CGPoint(x: 0, y: h + amplitude))
            path.closeSubpath()
            return path
        }

        // 后层慢波 + 前层快波：两层速度不同，看起来是流动的水而不是整体平移
        context.fill(wave(-amplitude * 0.7, 0.85, 0.34), with: .color(tone.deep.opacity(0.72)))
        context.fill(wave(0, 0, 0.62), with: .color(tone.water.opacity(0.9)))
    }

    private func drawRipples(context: inout GraphicsContext, size: CGSize, time: TimeInterval) {
        guard !ripples.isEmpty else { return }
        for ripple in ripples {
            let age = time - ripple.start
            guard age >= 0, age < ripple.life else { continue }
            // 两圈错开：第二圈晚 0.16s 出发
            for lag in [0.0, 0.16] {
                let k = (age - lag) / (ripple.life - lag)
                guard k > 0, k < 1 else { continue }
                let radius = CGFloat(k) * size.width * 1.4
                let alpha = 0.28 * (1 - k)
                let line = 2.6 * (1 - k) + 0.4
                let circle = Path(ellipseIn: CGRect(
                    x: ripple.point.x - radius, y: ripple.point.y - radius,
                    width: radius * 2, height: radius * 2
                ))
                context.stroke(circle, with: .color(.white.opacity(alpha)), lineWidth: line)
            }
        }
    }
}

/// 水位 → 紧迫度档位：卡片配色、卡片描述、详情页那行小字共用这一份映射。
/// 阈值与 Kotlin `urgencyOf` 对齐：0.30 / 0.60 / 0.85 / 1.0。
enum WaterStage {
    static func stage(progress: Double, daysLeft: Int) -> UrgencyStage {
        if daysLeft < 0 || progress > 1.0 { return .overdue }
        if progress < 0.30 { return .calm }
        if progress < 0.60 { return .consider }
        if progress < 0.85 { return .soon }
        return .urgent
    }

    static func hint(_ stage: UrgencyStage) -> String {
        switch stage {
        case .notStarted, .calm: return "时间还早"
        case .consider: return "可以找时间做了"
        case .soon: return "这几天安排好"
        case .urgent: return "窗口快关了"
        case .overdue: return "窗口已过"
        }
    }
}

/// 水位（0…1.4）：手动进度优先，否则按「今天在窗口中的位置」推进，最低留 8% 底水
enum WaterLevel {
    static func of(_ fuzzy: FuzzyEvent) -> Double {
        if let manual = fuzzy.manualProgress { return min(max(manual, 0), 1.4) }
        let today = Clock.epochDayToday()
        let earliest = Int64(fuzzy.earliestEpochDay)
        let latest = Int64(fuzzy.latestEpochDay)
        guard latest > earliest else { return 1 }
        let span = Double(latest - earliest)
        return min(max(Double(today - earliest) / span, 0), 1)
    }
}
