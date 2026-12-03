import Foundation
import SwiftUI

// MARK: - 深浅色环境值

private struct BufferDarkKey: EnvironmentKey {
    static let defaultValue = false
}

extension EnvironmentValues {
    var isBufferDark: Bool {
        get { self[BufferDarkKey.self] }
        set { self[BufferDarkKey.self] = newValue }
    }
}

// MARK: - 背景

/// 12 时段动态背景 —— 纯 SwiftUI 视图叠加，不用 Canvas。
///
/// 上一版用 `Canvas` 画：几块半径接近满屏的晕染叠在一起，整屏退化成一块单色，
/// 在 iPad 上从早到晚看不出差别。这一版改成「几个真实的 SwiftUI 视图」：
///
/// 1. `LinearGradient` 底色（顶→底，12 档色相差异明显）
/// 2. 3~4 个 `Ellipse` + `RadialGradient` 晕染，半径按**短边**算，视图级 `.blur`
/// 3. 1~2 条很淡的斜向光带
/// 4. 入夜后的极淡星点
/// 5. 四角压暗
///
/// 每块晕染有自己的相位与周期（20~50s），位移 8~20pt，所以肉眼能看出「在慢慢动」。
struct PaintBackdrop: View {
    @Environment(\.isBufferDark) private var isDark

    /// 需要彻底静止时置 true（例如低电量模式）
    var paused: Bool = false

    /// 20fps：够看出漂移，又不会把 GPU 拉满
    private static let frameInterval: Double = 1.0 / 20.0

    /// 视图级 blur 半径。放 38 而不是 40：晕染边缘更实一点，短边上更不容易糊成一片。
    private static let washBlur: CGFloat = 38

    var body: some View {
        GeometryReader { geo in
            let size = geo.size
            // 短边：iPad 缩放兼容窗口是 375×667 这种竖长比例，按宽算会让
            // 横向永远铺满、纵向盖死，按短边算才在两种比例下都稳定。
            let shortSide = max(min(size.width, size.height), 1)

            TimelineView(.animation(minimumInterval: Self.frameInterval, paused: paused)) { timeline in
                let now = timeline.date
                let t = now.timeIntervalSinceReferenceDate
                // 每帧都重新取 spec：跨整点、跨时段会自动变，不依赖 onAppear / Timer
                let spec = SkySpecs.spec(date: now, dark: isDark)

                ZStack {
                    base(spec)
                    washes(spec, t: t, size: size, shortSide: shortSide)
                    bands(spec, size: size)
                    stars(spec, size: size)
                    vignette(spec, size: size)
                }
                .frame(width: size.width, height: size.height)
                .clipped()
            }
        }
        .ignoresSafeArea()
        // 背景只负责画，不参与命中测试，免得挡住上面的卡片
        .allowsHitTesting(false)
    }

    // MARK: 底色

    @ViewBuilder
    private func base(_ spec: SkySpec) -> some View {
        LinearGradient(
            colors: [spec.top.color, spec.bottom.color],
            startPoint: .top,
            endPoint: .bottom
        )
    }

    // MARK: 晕染

    @ViewBuilder
    private func washes(_ spec: SkySpec, t: Double, size: CGSize, shortSide: CGFloat) -> some View {
        ForEach(spec.washes) { wash in
            // 半径单位是短边倍数；d 同时是 frame 的一半和 RadialGradient 的 endRadius，
            // 三者必须一致，否则渐变会在椭圆内部提前收成 0、或者到不了边而出现硬圈。
            let d = CGFloat(wash.radius) * shortSide
            let omega = 2 * Double.pi / max(wash.period, 1)
            let dx = CGFloat(cos(t * omega + wash.phase)) * CGFloat(wash.driftX)
            let dy = CGFloat(sin(t * omega + wash.phase * 1.27)) * CGFloat(wash.driftY)

            Ellipse()
                .fill(
                    RadialGradient(
                        colors: [
                            wash.rgb.color.opacity(wash.alpha),
                            wash.rgb.color.opacity(wash.alpha * 0.42),
                            wash.rgb.color.opacity(0)
                        ],
                        center: .center,
                        startRadius: 0,
                        endRadius: max(d, 1)
                    )
                )
                .frame(width: d * 2, height: d * 2)
                // 纵向拉长：Ellipse 在正方形 frame 里是正圆，靠 scaleEffect 变椭圆，
                // 渐变跟着一起拉伸，外圈仍然精确落在椭圆边缘
                .scaleEffect(x: 1, y: 1.2, anchor: .center)
                .rotationEffect(.degrees(wash.angle))
                // 视图级 blur（不是 Canvas 的 addFilter），真机上一定生效
                .blur(radius: Self.washBlur)
                .offset(
                    x: CGFloat(wash.cx) * size.width - size.width / 2 + dx,
                    y: CGFloat(wash.cy) * size.height - size.height / 2 + dy
                )
        }
    }

    // MARK: 斜向光带

    @ViewBuilder
    private func bands(_ spec: SkySpec, size: CGSize) -> some View {
        if spec.bandCount > 0 && spec.bandAlpha > 0.001 {
            ForEach(0..<spec.bandCount, id: \.self) { i in
                let h = size.height * (0.18 + 0.06 * CGFloat(i))
                let a = spec.bandAlpha * (isDark ? 0.55 : 1.0)
                Rectangle()
                    .fill(
                        LinearGradient(
                            colors: [
                                Color.white.opacity(0),
                                Color.white.opacity(a),
                                Color.white.opacity(0)
                            ],
                            startPoint: .leading,
                            endPoint: .trailing
                        )
                    )
                    .frame(width: size.width * 1.6, height: h)
                    .rotationEffect(.degrees(spec.bandAngle))
                    .blur(radius: 30)
                    .offset(y: (CGFloat(i) - 0.4) * size.height * 0.42)
            }
        }
    }

    // MARK: 星点

    @ViewBuilder
    private func stars(_ spec: SkySpec, size: CGSize) -> some View {
        if spec.starCount > 0 && spec.starAlpha > 0.001 {
            let alpha = spec.starAlpha * (isDark ? 1.0 : 0.22)
            let color: Color = isDark ? Color.white : Color(hex: 0x101413)
            ForEach(0..<spec.starCount, id: \.self) { i in
                let p = Self.starPoint(i)
                let d: CGFloat = i % 5 == 0 ? 1.9 : 1.2
                Circle()
                    .fill(color.opacity(alpha * (i % 3 == 0 ? 1.0 : 0.55)))
                    .frame(width: d, height: d)
                    .offset(
                        x: p.x * size.width - size.width / 2,
                        y: p.y * (size.height * 0.80) - size.height / 2
                    )
            }
        }
    }

    /// 金比例散布的固定星点：位置确定、不闪烁（20fps 下随机闪烁会像脏点）
    private static func starPoint(_ i: Int) -> CGPoint {
        let a = (Double(i) * 0.6180339887498949).truncatingRemainder(dividingBy: 1)
        let b = (Double(i + 7) * 0.7548776662466927).truncatingRemainder(dividingBy: 1)
        return CGPoint(x: CGFloat(a), y: CGFloat(b))
    }

    // MARK: 暗角

    @ViewBuilder
    private func vignette(_ spec: SkySpec, size: CGSize) -> some View {
        if spec.vignette > 0.001 {
            Rectangle()
                .fill(
                    RadialGradient(
                        colors: [Color.clear, Color.black.opacity(spec.vignette)],
                        center: .center,
                        startRadius: 0,
                        endRadius: max(size.width, size.height) * 0.62
                    )
                )
        }
    }
}

// MARK: - 预览

struct PaintBackdrop_Previews: PreviewProvider {
    static var previews: some View {
        PaintBackdrop()
            .environment(\.isBufferDark, false)
    }
}
