import Foundation

// MARK: - 一块晕染

/// 一块晕染：颜色 + 中心不透明度 + 归一化圆心 + 「短边倍数」半径 + 漂移参数。
///
/// `radius` 的单位是**屏幕短边**而不是屏宽：iPad 缩放兼容窗口下屏宽和短边差很多，
/// 按宽算会让晕染在竖屏上永远铺不满、在横屏上互相盖死。
struct Wash: Identifiable, Equatable {
    var id: Int
    var rgb: RGB
    /// 中心不透明度（0.28…0.60）。外圈由 RadialGradient 衰减到 0。
    var alpha: Double
    /// 圆心横向位置，0…1（占屏宽）
    var cx: Double
    /// 圆心纵向位置，0…1（占屏高）
    var cy: Double
    /// 椭圆半径 = radius × min(宽, 高)
    var radius: Double
    /// 旋转角（度）
    var angle: Double
    /// 漂移周期（秒），20…50
    var period: Double
    /// 漂移相位（弧度），每块不同，避免同频同相
    var phase: Double
    /// 横向漂移幅度（pt），8…20
    var driftX: Double
    /// 纵向漂移幅度（pt），8…20
    var driftY: Double

    func lerp(to other: Wash, _ t: Double) -> Wash {
        let k = min(max(t, 0), 1)
        var w = self
        w.rgb = rgb.lerp(to: other.rgb, k)
        w.alpha = alpha + (other.alpha - alpha) * k
        w.cx = cx + (other.cx - cx) * k
        w.cy = cy + (other.cy - cy) * k
        w.radius = radius + (other.radius - radius) * k
        w.angle = angle + (other.angle - angle) * k
        return w
    }
}

// MARK: - 一个时段的完整规格

struct SkySpec: Equatable {
    var top: RGB
    var bottom: RGB
    var washes: [Wash]
    /// 斜向光带条数
    var bandCount: Int
    var bandAlpha: Double
    /// 光带角度（度）
    var bandAngle: Double
    /// 星点数量（入夜才有）
    var starCount: Int
    var starAlpha: Double
    /// 四角压暗强度（0…0.08），给整屏一点纵深
    var vignette: Double

    func lerp(to other: SkySpec, _ t: Double) -> SkySpec {
        let k = min(max(t, 0), 1)
        var out = self
        out.top = top.lerp(to: other.top, k)
        out.bottom = bottom.lerp(to: other.bottom, k)

        let count = max(washes.count, other.washes.count)
        var merged: [Wash] = []
        merged.reserveCapacity(count)
        for i in 0..<count {
            let a: Wash? = i < washes.count ? washes[i] : nil
            let b: Wash? = i < other.washes.count ? other.washes[i] : nil
            switch (a, b) {
            case let (.some(x), .some(y)):
                var v = x.lerp(to: y, k)
                v.id = i
                merged.append(v)
            case let (.some(x), .none):
                var v = x
                v.id = i
                v.alpha = x.alpha * (1 - k)
                merged.append(v)
            case let (.none, .some(y)):
                var v = y
                v.id = i
                v.alpha = y.alpha * k
                merged.append(v)
            case (.none, .none):
                break
            }
        }
        out.washes = merged

        out.bandCount = Int((Double(bandCount) + (Double(other.bandCount) - Double(bandCount)) * k).rounded())
        out.bandAlpha = bandAlpha + (other.bandAlpha - bandAlpha) * k
        out.bandAngle = bandAngle + (other.bandAngle - bandAngle) * k
        out.starCount = Int((Double(starCount) + (Double(other.starCount) - Double(starCount)) * k).rounded())
        out.starAlpha = starAlpha + (other.starAlpha - starAlpha) * k
        out.vignette = vignette + (other.vignette - vignette) * k
        return out
    }
}

// MARK: - 设计表

/// 12 个时段的设计表。
///
/// 设计原则（这是上一版失效的根因，要记住）：
/// - 底色**不要**再全部挤在 0xF2…0xFC 这一段，正午暖米绿、傍晚粉橘、深夜靛蓝要在
///   渐变本身上就能分辨；
/// - 每档至少 3 块 wash，中心 alpha 0.30–0.60；wash 半径 0.24–0.62 短边，**不能**
///   铺满整屏，否则几块一叠又退化成一块单色；
/// - 漂移位移 8–20pt，周期 20–50s，每块相位不同，肉眼能看出「在动」。
enum SkySpecs {

    // MARK: 种子

    /// 一块 wash 的种子（只存设计值，运行时再补 id / 深色变换）
    private struct WashSeed {
        let hex: UInt32
        let alpha: Double
        let cx: Double
        let cy: Double
        let radius: Double
        let angle: Double
        let period: Double
        let phase: Double
        let dx: Double
        let dy: Double

        init(_ hex: UInt32, _ alpha: Double, _ cx: Double, _ cy: Double, _ radius: Double,
             _ angle: Double, _ period: Double, _ phase: Double, _ dx: Double, _ dy: Double) {
            self.hex = hex
            self.alpha = alpha
            self.cx = cx
            self.cy = cy
            self.radius = radius
            self.angle = angle
            self.period = period
            self.phase = phase
            self.dx = dx
            self.dy = dy
        }
    }

    private typealias W = WashSeed

    /// 一个档位的种子。注意字段声明顺序必须和调用方的实参顺序一致（成员初始化器按声明顺序）。
    private struct BandSeed {
        let top: UInt32
        let bottom: UInt32
        let darkTop: UInt32
        let darkBottom: UInt32
        /// count, alpha, angleDeg
        let bands: (Int, Double, Double)
        /// count, alpha
        let stars: (Int, Double)
        let vignette: Double
        let washes: [WashSeed]
    }

    /// 深色模式下 wash 的压暗量：混 30% 黑、alpha 乘 0.52
    private static let darkWashMix: Double = 0.30
    private static let darkWashAlpha: Double = 0.52

    // MARK: 12 档

    private static let seeds: [BandSeed] = [
        // 00–02 深夜 · 紫罗兰（暗处一方紫）
        BandSeed(top: 0xE4D6F2, bottom: 0xF0E9FA,
                 darkTop: 0x0C0F16, darkBottom: 0x10131B,
                 bands: (1, 0.06, -20.0), stars: (22, 0.55), vignette: 0.06,
                 washes: [
                     W(0x9A63D4, 0.46, 0.34, 0.26, 0.58, -18, 38, 0.0, 14, 10),
                     W(0xB487DC, 0.42, 0.78, 0.60, 0.44, 14, 27, 1.9, 11, 16),
                     W(0xC89BC6, 0.32, 0.52, 0.90, 0.30, -6, 44, 3.4, 18, 12),
                 ]),
        // 02–04 黎明前 · 薰衣草
        BandSeed(top: 0xEFD9E6, bottom: 0xF7EBF1,
                 darkTop: 0x0F0E16, darkBottom: 0x14121B,
                 bands: (1, 0.06, -16.0), stars: (12, 0.40), vignette: 0.06,
                 washes: [
                     W(0xC06FA4, 0.48, 0.62, 0.24, 0.54, 16, 31, 0.8, 12, 14),
                     W(0xD894AE, 0.44, 0.26, 0.58, 0.44, -12, 46, 2.6, 16, 9),
                     W(0xE2A2BA, 0.34, 0.80, 0.88, 0.28, 8, 22, 4.4, 9, 13),
                 ]),
        // 04–06 晨曦 · 玫瑰蜜桃
        BandSeed(top: 0xF7DCE0, bottom: 0xFDF1EF,
                 darkTop: 0x141013, darkBottom: 0x181316,
                 bands: (2, 0.10, -12.0), stars: (0, 0.00), vignette: 0.05,
                 washes: [
                     W(0xE193A6, 0.50, 0.28, 0.30, 0.56, -22, 29, 0.3, 13, 15),
                     W(0xF0B9B4, 0.44, 0.76, 0.52, 0.42, 12, 41, 2.2, 17, 11),
                     W(0xF2CFA6, 0.38, 0.48, 0.90, 0.30, -8, 24, 3.9, 10, 12),
                     W(0xE6B7C6, 0.30, 0.92, 0.14, 0.24, 20, 35, 5.1, 8, 9),
                 ]),
        // 06–08 清晨 · 青蓝
        BandSeed(top: 0xDCEBF1, bottom: 0xF1F8F5,
                 darkTop: 0x0F1314, darkBottom: 0x131819,
                 bands: (2, 0.08, -22.0), stars: (0, 0.00), vignette: 0.05,
                 washes: [
                     W(0x7FAECB, 0.50, 0.70, 0.24, 0.56, 18, 33, 1.2, 14, 12),
                     W(0xA8CFD8, 0.42, 0.24, 0.54, 0.44, -14, 26, 3.0, 12, 15),
                     W(0xC6DFC8, 0.34, 0.54, 0.92, 0.30, 6, 48, 4.7, 18, 10),
                 ]),
        // 08–10 上午 · 薄荷田
        BandSeed(top: 0xDEEDCC, bottom: 0xF4F9E9,
                 darkTop: 0x10140F, darkBottom: 0x141A12,
                 bands: (2, 0.08, -26.0), stars: (0, 0.00), vignette: 0.05,
                 washes: [
                     W(0x89B96E, 0.52, 0.24, 0.30, 0.58, -20, 28, 0.5, 15, 11),
                     W(0xB2D394, 0.44, 0.78, 0.62, 0.42, 16, 39, 2.4, 13, 16),
                     W(0xD3E3A6, 0.36, 0.48, 0.92, 0.28, -4, 23, 4.1, 9, 12),
                 ]),
        // 10–12 午前 · 柠檬草
        BandSeed(top: 0xEDEDB6, bottom: 0xFAFBE0,
                 darkTop: 0x13140E, darkBottom: 0x171A11,
                 bands: (2, 0.09, -24.0), stars: (0, 0.00), vignette: 0.05,
                 washes: [
                     W(0xB2BA4E, 0.48, 0.72, 0.30, 0.54, 20, 34, 1.6, 16, 12),
                     W(0xD0D67C, 0.44, 0.26, 0.66, 0.44, -16, 27, 3.3, 11, 14),
                     W(0xEFE795, 0.38, 0.52, 0.12, 0.30, 8, 45, 4.9, 17, 9),
                 ]),
        // 12–14 正午 · 暖奶油（偏米绿，不再是纸黄）
        BandSeed(top: 0xF6EEDA, bottom: 0xFDF8EC,
                 darkTop: 0x14130E, darkBottom: 0x181A12,
                 bands: (1, 0.07, -18.0), stars: (0, 0.00), vignette: 0.05,
                 washes: [
                     W(0xDCC47E, 0.44, 0.50, 0.22, 0.52, -10, 36, 0.2, 14, 10),
                     W(0xEBD8A6, 0.40, 0.20, 0.68, 0.42, 14, 25, 2.1, 12, 15),
                     W(0xF2E4BE, 0.36, 0.84, 0.76, 0.30, -14, 42, 3.7, 18, 11),
                 ]),
        // 14–16 午后 · 沙金
        BandSeed(top: 0xF5E0BC, bottom: 0xFCF2DF,
                 darkTop: 0x14110D, darkBottom: 0x1A1712,
                 bands: (2, 0.10, -20.0), stars: (0, 0.00), vignette: 0.05,
                 washes: [
                     W(0xCFA05C, 0.46, 0.30, 0.34, 0.56, -24, 30, 0.7, 15, 13),
                     W(0xE7C68E, 0.44, 0.80, 0.64, 0.42, 18, 40, 2.7, 13, 15),
                     W(0xF3DEB6, 0.34, 0.52, 0.92, 0.28, -6, 21, 4.3, 10, 11),
                 ]),
        // 16–18 斜阳 · 橙
        BandSeed(top: 0xF9D9B4, bottom: 0xFDEBD3,
                 darkTop: 0x15100D, darkBottom: 0x1A1512,
                 bands: (2, 0.12, -16.0), stars: (0, 0.00), vignette: 0.05,
                 washes: [
                     W(0xCE6832, 0.54, 0.72, 0.28, 0.60, 22, 32, 1.4, 14, 12),
                     W(0xEFA96E, 0.48, 0.22, 0.58, 0.44, -18, 26, 3.1, 12, 16),
                     W(0xF6C88C, 0.38, 0.56, 0.92, 0.30, 10, 44, 4.6, 17, 10),
                 ]),
        // 18–20 黄昏 · 粉橘（全天最「有颜色」的一档）
        BandSeed(top: 0xF9DADE, bottom: 0xFDF0F2,
                 darkTop: 0x150F12, darkBottom: 0x1A1317,
                 bands: (2, 0.10, -14.0), stars: (0, 0.00), vignette: 0.06,
                 washes: [
                     W(0xD77E9A, 0.52, 0.32, 0.26, 0.56, -20, 30, 0.4, 14, 13),
                     W(0xEFA8AE, 0.46, 0.78, 0.56, 0.42, 16, 38, 2.3, 16, 12),
                     W(0xE7A5C4, 0.40, 0.20, 0.88, 0.32, -8, 24, 4.0, 10, 15),
                     W(0xF2B98C, 0.34, 0.62, 0.94, 0.24, 12, 47, 5.3, 8, 9),
                 ]),
        // 20–22 夜 · 梅子紫
        BandSeed(top: 0xE6DFF0, bottom: 0xF4F0F9,
                 darkTop: 0x110F15, darkBottom: 0x151219,
                 bands: (1, 0.07, -22.0), stars: (10, 0.35), vignette: 0.06,
                 washes: [
                     W(0x9268B4, 0.46, 0.58, 0.28, 0.56, 18, 35, 1.0, 13, 12),
                     W(0xB289BE, 0.42, 0.24, 0.60, 0.44, -14, 29, 2.9, 15, 14),
                     W(0xCBA2C0, 0.34, 0.80, 0.90, 0.28, 6, 43, 4.8, 11, 10),
                 ]),
        // 22–24 深夜 · 靛蓝（这一档是「夜里」的锚点，必须一眼认出来）
        BandSeed(top: 0xD4DBF0, bottom: 0xE6EBF7,
                 darkTop: 0x0D0E15, darkBottom: 0x11121A,
                 bands: (1, 0.06, -18.0), stars: (18, 0.50), vignette: 0.06,
                 washes: [
                     W(0x3E5098, 0.44, 0.38, 0.22, 0.62, -16, 37, 0.6, 14, 11),
                     W(0x6375B6, 0.42, 0.78, 0.56, 0.46, 12, 28, 2.5, 12, 15),
                     W(0x34467E, 0.30, 0.16, 0.46, 0.34, -6, 46, 4.2, 16, 12),
                     W(0x8A9CCB, 0.30, 0.58, 0.92, 0.26, 16, 22, 5.5, 10, 9),
                 ]),
    ]

    // MARK: 构造

    private static func spec(from seed: BandSeed, dark: Bool) -> SkySpec {
        let ink = RGB(hex: 0x000000)

        var washes: [Wash] = []
        washes.reserveCapacity(seed.washes.count)
        for (idx, w) in seed.washes.enumerated() {
            let rgb = dark ? RGB(hex: w.hex).mix(ink, darkWashMix) : RGB(hex: w.hex)
            let alpha = dark ? w.alpha * darkWashAlpha : w.alpha
            washes.append(
                Wash(id: idx, rgb: rgb, alpha: alpha,
                     cx: w.cx, cy: w.cy, radius: w.radius, angle: w.angle,
                     period: w.period, phase: w.phase,
                     driftX: w.dx, driftY: w.dy)
            )
        }

        return SkySpec(
            top: dark ? RGB(hex: seed.darkTop) : RGB(hex: seed.top),
            bottom: dark ? RGB(hex: seed.darkBottom) : RGB(hex: seed.bottom),
            washes: washes,
            bandCount: seed.bands.0,
            bandAlpha: seed.bands.1,
            bandAngle: seed.bands.2,
            starCount: seed.stars.0,
            starAlpha: seed.stars.1,
            vignette: seed.vignette
        )
    }

    private static func smoothstep(_ edge0: Double, _ edge1: Double, _ x: Double) -> Double {
        let t = min(max((x - edge0) / (edge1 - edge0), 0), 1)
        return t * t * (3 - 2 * t)
    }

    // MARK: 取某一时刻

    /// 在 hour（0..24）处的规格；只在每两小时的最后一小段交叉过渡
    static func spec(hour: Double, dark: Bool) -> SkySpec {
        let h = ((hour.truncatingRemainder(dividingBy: 24)) + 24).truncatingRemainder(dividingBy: 24)
        let index = Int(h / 2.0) % 12
        let nextIndex = (index + 1) % 12
        let within = (h.truncatingRemainder(dividingBy: 2.0)) / 2.0
        // 最后 22% 的开始过渡，跨整点时不跳色
        let p = smoothstep(0.78, 1.0, within)

        let a = spec(from: seeds[index], dark: dark)
        guard p > 0 else { return a }
        let b = spec(from: seeds[nextIndex], dark: dark)
        return a.lerp(to: b, p)
    }

    static func spec(date: Date = Date(), dark: Bool) -> SkySpec {
        spec(hour: hour(of: date), dark: dark)
    }

    /// 当地时刻（0..24，含小数）。
    ///
    /// 背景每帧（20fps）都要取一次，所以这里**不用 Calendar**——`dateComponents`
    /// 每次都走一遍 NSCalendar，20 次/秒不划算。用 timeIntervalSince1970 + 时区偏移
    /// 的整数秒算术，结果和 Calendar 一致（偏移取 `secondsFromGMT(for:)`，夏令时也正确）。
    static func hour(of date: Date) -> Double {
        let offset = Double(TimeZone.current.secondsFromGMT(for: date))
        let raw = (date.timeIntervalSince1970 + offset).truncatingRemainder(dividingBy: 86_400)
        let seconds = raw < 0 ? raw + 86_400 : raw
        return seconds / 3_600
    }
}
