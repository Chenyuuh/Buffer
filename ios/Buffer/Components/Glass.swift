import SwiftUI
import UIKit

// MARK: - 玻璃容器

struct GlassCard<Content: View>: View {
    var corner: CGFloat = Metric.cardCorner
    var tint: Color = .white
    var tintAlpha: Double = 0.30
    var content: () -> Content

    init(corner: CGFloat = Metric.cardCorner,
         tint: Color = .white,
         tintAlpha: Double = 0.30,
         @ViewBuilder content: @escaping () -> Content) {
        self.corner = corner
        self.tint = tint
        self.tintAlpha = tintAlpha
        self.content = content
    }

    var body: some View {
        // 手感统一收到 GlassNative 里：iOS 26 走原生 `glassEffect`，17/18 走材质三档。
        // 旧的白色叠层顶部浓度是 `tintAlpha + 0.10`，原样带过去，观感不变。
        content()
            .glassPanel(corner: corner,
                        tint: tint,
                        tintAlpha: tintAlpha + 0.10,
                        tier: .thin)
    }
}

// MARK: - 胶囊按钮

struct PillButton: View {
    var title: String
    var selected: Bool = false
    var accent: Color = Brand.green
    var enabled: Bool = true
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(selected ? accent : Color.primary.opacity(0.78))
                // 胶囊里永远单行：宽度按文字实测撑开，父容器压不窄它。
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
                .padding(.horizontal, 14)
                .frame(height: 34)
                .background {
                    Capsule()
                        .fill(selected ? accent.opacity(0.16) : Color.white.opacity(0.22))
                }
                .overlay {
                    Capsule().strokeBorder(Color.white.opacity(selected ? 0.5 : 0.28), lineWidth: 0.8)
                }
                .opacity(enabled ? 1 : 0.45)
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

// MARK: - 主/次按钮

struct PrimaryPillButton: View {
    var title: String
    var enabled: Bool = true
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity)
                .frame(height: 56)
                .background {
                    Capsule().fill(
                        LinearGradient(
                            colors: [Brand.green, Brand.green.opacity(0.86)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                }
                .shadow(color: Brand.green.opacity(enabled ? 0.28 : 0), radius: 12, y: 6)
                .opacity(enabled ? 1 : 0.4)
        }
        .buttonStyle(PressableStyle(scale: 0.97))
        .disabled(!enabled)
    }
}

struct SecondaryPillButton: View {
    var title: String
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(Color.primary.opacity(0.88))
                .frame(maxWidth: .infinity)
                .frame(height: 48)
                .background {
                    Capsule().fill(Color.white.opacity(0.28))
                }
                .overlay {
                    Capsule().strokeBorder(Color.white.opacity(0.42), lineWidth: 0.8)
                }
        }
        .buttonStyle(PressableStyle(scale: 0.97))
    }
}

struct PressableStyle: ButtonStyle {
    var scale: CGFloat = 0.97

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? scale : 1)
            .animation(Motion.press, value: configuration.isPressed)
    }
}

// MARK: - 触觉

/// 和安卓对齐的三档反馈：轻（随手记/复制）、中（完成）、硬（删除）。
enum Haptics {
    static func soft() {
        let g = UIImpactFeedbackGenerator(style: .soft)
        g.prepare()
        g.impactOccurred()
    }

    static func medium() {
        let g = UIImpactFeedbackGenerator(style: .medium)
        g.prepare()
        g.impactOccurred()
    }

    static func rigid() {
        let g = UIImpactFeedbackGenerator(style: .rigid)
        g.prepare()
        g.impactOccurred()
    }

    /// 选择感（拨动水位每 5%、步进按钮）
    static func tick() {
        UISelectionFeedbackGenerator().selectionChanged()
    }
}

// MARK: - 错峰入场

/// 列表逐个淡入 + 8pt 上移，间隔 40ms（安卓同款错峰）。
private struct StaggerIn: ViewModifier {
    var index: Int
    var step: Double

    @State private var shown = false

    func body(content: Content) -> some View {
        content
            .opacity(shown ? 1 : 0)
            .offset(y: shown ? 0 : 8)
            .onAppear {
                guard !shown else { return }
                withAnimation(Motion.drift.delay(Double(max(index, 0)) * step)) {
                    shown = true
                }
            }
    }
}

extension View {
    func staggerIn(_ index: Int, step: Double = 0.04) -> some View {
        modifier(StaggerIn(index: index, step: step))
    }
}

// MARK: - 数字徽章

/// 安卓 CountBadge：22pt 圆形、灰底、13pt 数字（首页分区标题用）
struct CountBadge: View {
    var count: Int
    var accent: Color = Brand.green
    var size: CGFloat = 22

    var body: some View {
        Text("\(count)")
            .font(.system(size: 13, weight: .semibold))
            .monospacedDigit()
            .foregroundStyle(accent)
            .contentTransition(.numericText())
            .animation(Motion.base, value: count)
            .frame(width: size, height: size)
            .background(Circle().fill(Color.black.opacity(0.06)))
    }
}

// MARK: - 分组标题 / 空态

struct SectionHeader: View {
    var title: String
    var count: Int? = nil
    var accent: Color = Brand.green
    var trailing: AnyView? = nil

    var body: some View {
        HStack(spacing: 6) {
            Text(title)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(Color.primary.opacity(0.9))
                .lineLimit(1)
            if let count {
                CountBadge(count: count, accent: accent)
            }
            Spacer(minLength: 0)
            if let trailing { trailing }
        }
        .frame(minHeight: 30)
    }
}

struct EmptyHint: View {
    var text: String
    var body: some View {
        Text(text)
            .font(.system(size: 12))
            .foregroundStyle(Color.primary.opacity(0.42))
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.vertical, 6)
    }
}

// MARK: - 输入框

struct BufferTextField: View {
    var placeholder: String
    @Binding var text: String
    var multiLine: Bool = false

    var body: some View {
        Group {
            if multiLine {
                TextField(placeholder, text: $text, axis: .vertical)
                    .lineLimit(2...4)
            } else {
                TextField(placeholder, text: $text)
            }
        }
        .font(.system(size: 15))
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .background {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .fill(Color.white.opacity(0.26))
        }
        .overlay {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .strokeBorder(Color.white.opacity(0.34), lineWidth: 0.8)
        }
    }
}

// MARK: - 流式换行布局

/// 胶囊排的通用流式布局：按可用宽逐行摆放，放不下就换行，**绝不压缩子视图**。
/// 子视图用 `.fixedSize` 保持自身宽度，这里只负责排位置。
/// - `maxWidth`：兜底宽度。`proposal.width` 为 nil（如横向 ScrollView）或无穷大时按它排版，
///   避免整排被摊成一条超长单行。
struct FlowLayout: Layout {
    var spacing: CGFloat = 8
    var lineSpacing: CGFloat = 8
    var maxWidth: CGFloat?

    private struct Line {
        var indices: [Int] = []
        var width: CGFloat = 0
        var height: CGFloat = 0
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let natural = naturalWidth(subviews: subviews)
        let width = usableWidth(proposal: proposal, natural: natural)
        let lines = arrange(subviews: subviews, width: width)
        let height = lines.reduce(0) { $0 + $1.height }
            + lineSpacing * CGFloat(max(lines.count - 1, 0))
        return CGSize(width: width, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let natural = naturalWidth(subviews: subviews)
        // 与 sizeThatFits 保持同一套宽度推导：能拿到有限宽度就按它换行，
        // 拿不到（横向 ScrollView）才退回自然宽，避免排出来和量出来不一致。
        var width: CGFloat
        if let proposed = proposal.width, proposed.isFinite, proposed > 0 {
            width = proposed
        } else if bounds.width > 0 {
            width = bounds.width
        } else {
            width = natural
        }
        if let maxWidth, width > maxWidth { width = maxWidth }
        width = max(width, 1)
        let lines = arrange(subviews: subviews, width: width)

        var y = bounds.minY
        for line in lines {
            var x = bounds.minX
            for index in line.indices {
                let size = subviews[index].sizeThatFits(.unspecified)
                subviews[index].place(
                    at: CGPoint(x: x, y: y + (line.height - size.height) / 2),
                    anchor: .topLeading,
                    proposal: ProposedViewSize(width: size.width, height: size.height)
                )
                x += size.width + spacing
            }
            y += line.height + lineSpacing
        }
    }

    // MARK: 内部

    private func naturalWidth(subviews: Subviews) -> CGFloat {
        let total = subviews.reduce(CGFloat.zero) { $0 + $1.sizeThatFits(.unspecified).width }
        return total + spacing * CGFloat(max(subviews.count - 1, 0))
    }

    private func usableWidth(proposal: ProposedViewSize, natural: CGFloat) -> CGFloat {
        var width = natural
        if let proposed = proposal.width, proposed.isFinite, proposed > 0 {
            width = proposed
        }
        if let maxWidth, width > maxWidth { width = maxWidth }
        return max(width, 1)
    }

    private func arrange(subviews: Subviews, width: CGFloat) -> [Line] {
        var lines: [Line] = []
        var current = Line()
        for (index, subview) in subviews.enumerated() {
            let size = subview.sizeThatFits(.unspecified)
            // 单个子视图比整行还宽时也不能让它为负宽，原样占一行。
            let itemWidth = min(size.width, width)
            if current.indices.isEmpty {
                current = Line(indices: [index], width: itemWidth, height: size.height)
            } else if current.width + spacing + itemWidth <= width + 0.5 {
                current.indices.append(index)
                current.width += spacing + itemWidth
                current.height = max(current.height, size.height)
            } else {
                lines.append(current)
                current = Line(indices: [index], width: itemWidth, height: size.height)
            }
        }
        if !current.indices.isEmpty { lines.append(current) }
        return lines
    }
}
