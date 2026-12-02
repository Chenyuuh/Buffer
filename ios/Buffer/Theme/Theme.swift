import SwiftUI

// MARK: - 颜色工具

struct RGB: Hashable {
    var r: Double
    var g: Double
    var b: Double

    init(_ r: Double, _ g: Double, _ b: Double) {
        self.r = r; self.g = g; self.b = b
    }

    init(hex: UInt32) {
        self.r = Double((hex >> 16) & 0xFF) / 255.0
        self.g = Double((hex >> 8) & 0xFF) / 255.0
        self.b = Double(hex & 0xFF) / 255.0
    }

    static let white = RGB(1, 1, 1)

    var color: Color { Color(red: r, green: g, blue: b) }

    var hex: String { String(format: "#%02X%02X%02X", Int(r * 255), Int(g * 255), Int(b * 255)) }

    func lerp(to other: RGB, _ t: Double) -> RGB {
        let k = min(max(t, 0), 1)
        return RGB(r + (other.r - r) * k, g + (other.g - g) * k, b + (other.b - b) * k)
    }

    func mix(_ other: RGB, _ amount: Double) -> RGB { lerp(to: other, amount) }
}

extension Color {
    init(hex: UInt32, alpha: Double = 1) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255.0,
            green: Double((hex >> 8) & 0xFF) / 255.0,
            blue: Double(hex & 0xFF) / 255.0,
            opacity: alpha
        )
    }
}

// MARK: - 品牌色

enum Brand {
    static let green = Color(hex: 0x3E7C6B)
    static let greenDeep = Color(hex: 0x2F6255)
    static let greenSoft = Color(hex: 0xD7EAE3)
    static let blue = Color(hex: 0x4C6B8A)
    static let amber = Color(hex: 0xB4763F)
    static let ink = Color(hex: 0x101413)
    static let inkSoft = Color(hex: 0x5C625F)
    static let paper = Color(hex: 0xF7F6F2)

    /// 紧迫度渐变：草绿 → 黄绿 → 琥珀 → 橙 → 珊瑚
    static func urgency(_ p: Double) -> RGB {
        let stops: [(Double, UInt32)] = [
            (0.00, 0x4FAE7E),
            (0.35, 0x8FBF5A),
            (0.60, 0xE3B44C),
            (0.80, 0xE08A47),
            (1.00, 0xCF5B4C)
        ]
        let t = min(max(p, 0), 1)
        for i in 0..<(stops.count - 1) {
            let (a, ca) = stops[i]
            let (b, cb) = stops[i + 1]
            if t <= b {
                let k = (t - a) / (b - a)
                return RGB(hex: ca).lerp(to: RGB(hex: cb), k)
            }
        }
        return RGB(hex: stops.last!.1)
    }
}

// MARK: - 间距与圆角

enum Metric {
    static let xs: CGFloat = 4
    static let s: CGFloat = 8
    static let m: CGFloat = 12
    static let l: CGFloat = 16
    static let xl: CGFloat = 20
    static let xxl: CGFloat = 24

    static let cardCorner: CGFloat = 28
    static let sheetCorner: CGFloat = 34

    /// 滚动内容底部留白：FAB（54 + 18）与底栏（64 + 安全区 + 12）取大者
    static let bottomInset: CGFloat = 104
    /// 首页不是滚动页，只需要让最后一张卡躲开 FAB
    static let fabClearance: CGFloat = 72
}

// MARK: - 动效常量

enum Motion {
    static let quick = Animation.spring(response: 0.22, dampingFraction: 0.9)
    static let base = Animation.spring(response: 0.34, dampingFraction: 0.82)
    static let bouncy = Animation.spring(response: 0.42, dampingFraction: 0.58)
    static let soft = Animation.spring(response: 0.42, dampingFraction: 0.78)

    /// 按压：安卓 spring(dampingRatio 0.42, stiffness 700) → response ≈ 2π/√700 ≈ 0.24
    static let press = Animation.spring(response: 0.24, dampingFraction: 0.42)
    /// 玻璃按下：glisse 触摸 spring(515, 27.3) → ζ ≈ 0.60，response ≈ 0.28s
    static let pressIn = Animation.spring(response: 0.29, dampingFraction: 0.60)
    /// 玻璃抬起：spring(250, 11.8) → ζ ≈ 0.37，约 29% 过冲、0.6–0.7s 收住
    static let pressOut = Animation.spring(response: 0.63, dampingFraction: 0.37)
    /// 列表错峰入场
    static let drift = Animation.spring(response: 0.42, dampingFraction: 0.86)
    /// 数字滚动
    static let numeric = Animation.spring(response: 0.36, dampingFraction: 0.78)
    /// 排水：安卓 spring(0.55, 520) → response ≈ 2π/√520 ≈ 0.276
    static let drain = Animation.spring(response: 0.28, dampingFraction: 0.55)
}
