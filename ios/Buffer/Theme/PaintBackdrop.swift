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

struct PaintBackdrop: View {
    @Environment(\.isBufferDark) private var isDark

    private static let palettes: [[RGB]] = [
        [RGB(hex: 0xA8BFF4), RGB(hex: 0xC9BAED), RGB(hex: 0x574CCA), RGB(hex: 0x6CE1EA)],
        [RGB(hex: 0x9BDBD8), RGB(hex: 0xB4C7F3), RGB(hex: 0x107C98), RGB(hex: 0x70E9BF)],
        [RGB(hex: 0xB8B8EC), RGB(hex: 0xF4C2D6), RGB(hex: 0x7750B4), RGB(hex: 0xFFB382)],
        [RGB(hex: 0xFFC4B3), RGB(hex: 0xF9E0A6), RGB(hex: 0xBD5A6D), RGB(hex: 0xFFDB77)],
        [RGB(hex: 0xA4D2FA), RGB(hex: 0xD8CCFC), RGB(hex: 0x2868BF), RGB(hex: 0x75E2DF)],
        [RGB(hex: 0xA4DCDA), RGB(hex: 0xC6E7F5), RGB(hex: 0x177F8A), RGB(hex: 0x84ECA6)],
        [RGB(hex: 0xB3E3BA), RGB(hex: 0xFFE6A3), RGB(hex: 0x428451), RGB(hex: 0xF2F479)],
        [RGB(hex: 0xCBE6A2), RGB(hex: 0xFCE1AB), RGB(hex: 0x718334), RGB(hex: 0xA2F4DB)],
        [RGB(hex: 0xFFDBA3), RGB(hex: 0xF8BBC5), RGB(hex: 0xAF6744), RGB(hex: 0xFFAB7D)],
        [RGB(hex: 0xF7B8C6), RGB(hex: 0xCEC4F4), RGB(hex: 0xA74E83), RGB(hex: 0xFFB480)],
        [RGB(hex: 0xC3B5F1), RGB(hex: 0xEACAF1), RGB(hex: 0x664DB0), RGB(hex: 0x9DBFFB)],
        [RGB(hex: 0xACBFF1), RGB(hex: 0xC4DAED), RGB(hex: 0x36539D), RGB(hex: 0x7CDDD4)],
    ]

    var body: some View {
        TimelineView(.periodic(from: Calendar.current.startOfDay(for: Date()), by: 60)) { timeline in
            let clock = Calendar.current.dateComponents([.hour, .minute], from: timeline.date)
            let hour = Double(clock.hour ?? 0) + Double(clock.minute ?? 0) / 60
            let index = Int(hour) / 2
            let blend = max(0, (hour.truncatingRemainder(dividingBy: 2) - 1.75) * 4)
            let palette = zip(Self.palettes[index], Self.palettes[(index + 1) % 12]).map {
                $0.0.lerp(to: $0.1, blend * blend * (3 - 2 * blend))
            }
            wallpaper(palette)
        }
        .ignoresSafeArea()
        .accessibilityHidden(true)
        .allowsHitTesting(false)
    }

    private func wallpaper(_ palette: [RGB]) -> some View {
        let accent = palette[2]
        let light = palette[3].color
        let top = isDark ? RGB(hex: 0x091021).lerp(to: accent, 0.34) : palette[0]
        let bottom = isDark ? RGB(hex: 0x08121B).lerp(to: palette[1], 0.15) : palette[1]
        return GeometryReader { geo in
            let w = geo.size.width
            let h = geo.size.height
            let side = max(w, h)
            ZStack {
                LinearGradient(colors: [top.color, bottom.color], startPoint: .topLeading,
                               endPoint: UnitPoint(x: 0.42, y: 1))
                glow(accent.color, isDark ? 0.57 : 0.28, at: UnitPoint(x: 1, y: 0.32), radius: side * 0.54)
                glow(light, isDark ? 0.20 : 0.68, at: UnitPoint(x: -0.06, y: 0.72), radius: side * 0.54)
                glow(isDark ? light : .white, isDark ? 0.11 : 0.68,
                     at: UnitPoint(x: 0.78, y: 0.05), radius: side * 0.34)
                RoundedRectangle(cornerRadius: w * 0.18)
                    .fill(LinearGradient(colors: [accent.color.opacity(isDark ? 0.46 : 0.34),
                                                  accent.color.opacity(isDark ? 0.16 : 0.10)],
                                         startPoint: .topLeading, endPoint: .bottomTrailing))
                    .frame(width: w * 0.66, height: h * 0.46)
                    .rotationEffect(.degrees(-12))
                    .position(x: w * 0.89, y: h * 0.17)
                RoundedRectangle(cornerRadius: w * 0.14)
                    .fill(LinearGradient(colors: [light.opacity(isDark ? 0.20 : 0.55),
                                                  light.opacity(isDark ? 0.06 : 0.16)],
                                         startPoint: .topLeading, endPoint: .bottomTrailing))
                    .frame(width: w, height: h * 0.40)
                    .rotationEffect(.degrees(14))
                    .position(x: w * 0.20, y: h * 0.86)
            }
            .clipped()
        }
    }

    private func glow(_ tint: Color, _ alpha: Double, at center: UnitPoint, radius: CGFloat) -> some View {
        RadialGradient(stops: [.init(color: tint.opacity(alpha), location: 0),
                               .init(color: tint.opacity(alpha * 0.46), location: 0.46),
                               .init(color: tint.opacity(0), location: 1)],
                       center: center, startRadius: 0, endRadius: radius)
    }
}
