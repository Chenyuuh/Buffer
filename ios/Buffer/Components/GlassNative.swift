import SwiftUI

// MARK: - 玻璃档位

/// 玻璃档位：三档材质 + 一档实心主色。
///
/// 数值对齐 glisse（MIT，`src/internal/refraction.ts` + `src/styles.css`）：
/// 半透明填充 + 0.5pt 硬边 + 1.22pt rim 亮线 + 单层大模糊投影。
/// 没有「顶部白色渐变」——那是把背景色洗成奶白的反模式。
///
/// - iOS 26：材质 / rim / 投影交给系统 `glassEffect`，这里只剩 tint 浓度；
/// - iOS 17/18：按这里的数值手搓「磨砂 + rim + tint」，亮度全部由 rim 出。
enum GlassTier {
    /// 底栏、贴在内容上的细边小面板
    case thin
    /// 内容卡片（默认）
    case regular
    /// 需要强分隔的弹层
    case thick
    /// 主色实心按钮（FAB）：iOS 26 上是 tinted glass，老系统退回纯色填充以保证对比度
    case solid

    /// 老系统回退用的系统材质
    var material: Material {
        switch self {
        case .thin: return .ultraThin
        case .regular: return .thin
        case .thick: return .regular
        case .solid: return .regular
        }
    }

    /// 材质之上那层 tint 的浓度（顶部），向下衰减模拟受光
    var fillAlpha: Double {
        switch self {
        case .thin: return 0.18
        case .regular: return 0.26
        case .thick: return 0.34
        case .solid: return 1.0
        }
    }

    /// rim 亮线强度。普通玻璃走 `--lg-rim-shine`（亮 0.30 / 暗 0.13），
    /// 字段/按钮档走 `--lg-field-shine`（亮 0.50 / 暗 0.27）。
    /// 老系统上 `.solid` 是唯一的按钮档；iOS 26 的 rim 由系统画，这里不参与。
    func shine(in scheme: ColorScheme) -> Double {
        if isSolid { return scheme == .dark ? 0.27 : 0.50 }
        return scheme == .dark ? 0.13 : 0.30
    }

    /// 投影（glisse 只有单层软投影，没有 ambient/spot 两套）：
    /// 控件 `0 1px 3px 6%`，卡片/浮层 `0 12px 40px 12%`，sheet/dialog `0 16px 48px`。
    var shadowOpacity: Double {
        switch self {
        case .thin: return 0.06
        case .regular: return 0.12
        case .thick: return 0.12
        case .solid: return 0.12
        }
    }

    var shadowRadius: CGFloat {
        switch self {
        case .thin: return 3
        case .regular: return 40
        case .thick: return 48
        case .solid: return 40
        }
    }

    var shadowY: CGFloat {
        switch self {
        case .thin: return 1
        case .regular: return 12
        case .thick: return 16
        case .solid: return 12
        }
    }

    var isSolid: Bool {
        if case .solid = self { return true }
        return false
    }
}

// MARK: - 面板本体

/// 玻璃面板：iOS 26 用原生 Liquid Glass，iOS 17/18 用材质 + tint + 双线 rim + 投影。
///
/// 用 `View`（而不是 `ViewModifier`）包一层，是因为 `body` 有 `@ViewBuilder`
/// 语义，可以直接写 `if #available` 分支。
struct GlassPanel<Content: View, S: InsettableShape>: View {
    /// 暗色下 rim 降到 0.13、硬边换成白 8%（glisse 的 `--lg-rim-shine` / `--lg-edge`）
    @Environment(\.colorScheme) private var scheme

    var shape: S
    var tint: Color
    var tintAlpha: Double?
    var tier: GlassTier
    /// 关掉就走纯材质：怀疑原生玻璃放在内容卡片上「太玻璃」时的逃生口
    var native: Bool
    /// 只在 iOS 26 生效：让玻璃随触摸产生系统级形变
    var interactive: Bool
    var content: Content

    init(shape: S,
         tint: Color,
         tintAlpha: Double?,
         tier: GlassTier,
         native: Bool,
         interactive: Bool,
         @ViewBuilder content: () -> Content) {
        self.shape = shape
        self.tint = tint
        self.tintAlpha = tintAlpha
        self.tier = tier
        self.native = native
        self.interactive = interactive
        self.content = content()
    }

    var body: some View {
        // `#if compiler(>= 6.2)`：Xcode 26 才有 iOS 26 SDK。旧工具链（Xcode 16.4 = Swift 6.1）
        // 整段不参与编译，因此这个文件在两边都能编过，`project.yml` 不用动 deployment target。
        #if compiler(>=6.2)
        if #available(iOS 26.0, *), native {
            // tint 带上档位浓度：`.solid`（主色实心）就是满浓度着色玻璃，
            // 卡片/底栏则是淡淡的白色受光，别让系统把整块面板刷成奶白。
            content.glassEffect(
                interactive
                    ? Glass.regular.tint(tint.opacity(alpha)).interactive()
                    : Glass.regular.tint(tint.opacity(alpha)),
                in: shape
            )
        } else {
            fallback
        }
        #else
        fallback
        #endif
    }

    /// iOS 17/18 回退：磨砂材质 + tint 渐变 + 0.5pt 硬边 + 1.22pt rim + 单层软投影。
    ///
    /// 这里**没有**「顶部白渐变」：早期版本用 `white .26 → clear` + `blur(10)` +
    /// `plusLighter` 伪造折射，正是 glisse 点名的反模式（大面积白色顶部渐变会把
    /// backdrop 洗成奶白，并盖掉背景的色彩）。17/18 拿不到逐像素位移，就只做
    /// 「磨砂 + rim + tint」，亮度全部由 rim 出。
    private var fallback: some View {
        content
            // 内容跟随圆角裁切（与旧 `GlassCard` 的 `.clipShape` 行为一致）
            .clipShape(shape)
            // 背景层自己裁切、自己投影：投影只落在玻璃上，不会给文字也糊一层阴影
            .background {
                ZStack {
                    if tier.isSolid {
                        shape.fill(tint)
                        // `inset 0 4px 10px var(--lg-field-inner)` 的近似：顶部 40% 高，
                        // 亮色 1.8% 黑、暗色 transparent。是「厚度转折」不是高光。
                        shape.fill(fieldShade)
                    } else {
                        shape.fill(tier.material)
                        shape.fill(
                            LinearGradient(
                                colors: [tint.opacity(alpha), tint.opacity(alpha * 0.85)],
                                startPoint: .top,
                                endPoint: .bottom
                            )
                        )
                    }
                    // 0.5pt 硬边（`--lg-edge`）：亮色黑 8%、暗色白 8%，压在 rim 下面
                    shape.strokeBorder(
                        scheme == .dark
                            ? Color.white.opacity(0.08)
                            : Color.black.opacity(0.08),
                        lineWidth: 0.5
                    )
                    // 1.22pt rim：topLeading 最亮、bottomTrailing 归零
                    shape.strokeBorder(rimGradient, lineWidth: 1.22)
                    // 色散暗示：逐像素 RGB 位移做不了，只在 rim 两角各留 5% 冷暖
                    shape.strokeBorder(dispersionRim, lineWidth: 1.22)
                }
                .clipShape(shape)
                .shadow(color: shadowColor.opacity(shadowAlpha),
                        radius: tier.shadowRadius,
                        x: 0,
                        y: tier.shadowY)
            }
    }

    /// rim 亮度剖面 `1 / .40 / .10 / 0` × shine，对应 glisse 的
    /// `0f White .30 / .42f White .12 / .75f White .03 / 1f Transparent`。
    private var rimGradient: LinearGradient {
        let shine = tier.shine(in: scheme)
        return LinearGradient(
            stops: [
                .init(color: Color.white.opacity(shine), location: 0),
                .init(color: Color.white.opacity(shine * 0.40), location: 0.42),
                .init(color: Color.white.opacity(shine * 0.10), location: 0.75),
                .init(color: Color.white.opacity(0), location: 1)
            ],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    /// 色散（`spectrum [1.12, 1.06, 1.0]`）的静态暗示：左上偏冷 `#BFD7FF`、
    /// 右下偏暖 `#FFC4AE`，中段完全透明。规格上限 0.06，这里用 0.05。
    private var dispersionRim: LinearGradient {
        LinearGradient(
            colors: [
                Color(hex: 0xBFD7FF, alpha: 0.05),
                Color(hex: 0xBFD7FF, alpha: 0),
                Color(hex: 0xFFC4AE, alpha: 0),
                Color(hex: 0xFFC4AE, alpha: 0.05)
            ],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    /// 按钮档顶部的内凹压暗：`inset 0 4px 10px var(--lg-field-inner)`，
    /// 亮色 `black 1.8%`、暗色 `transparent`；SwiftUI 没有内阴影，用顶部 40% 高的渐变近似。
    private var fieldShade: LinearGradient {
        LinearGradient(
            stops: [
                .init(color: Color.black.opacity(scheme == .dark ? 0 : 0.018), location: 0),
                .init(color: Color.black.opacity(0), location: 0.40)
            ],
            startPoint: .top,
            endPoint: .bottom
        )
    }

    /// 单层软投影：亮色按档位，暗色统一 38%（`--lg-shadow: rgb(0 0 0 / .38)`）。
    private var shadowAlpha: Double {
        scheme == .dark ? 0.38 : tier.shadowOpacity
    }

    /// 投影颜色：薄档是控件 `--lg-drop`（纯黑 6%），大面板是 `--lg-shadow`
    /// （亮 `rgb(25 25 35 / 12%)`、暗 `rgb(0 0 0 / 38%)`）。
    private var shadowColor: Color {
        switch tier {
        case .thin:
            return .black
        case .regular, .thick, .solid:
            return scheme == .dark ? .black : Color(hex: 0x191923)
        }
    }

    private var alpha: Double {
        tintAlpha ?? tier.fillAlpha
    }
}

// MARK: - 融合容器

/// 把若干玻璃面板包进同一个 `GlassEffectContainer`：它们靠近时会被系统「合并」成
/// 一个形状再分开（Liquid Glass 的标志性行为）。iOS 17/18 上不做任何事。
///
/// 注意：只放「必须互相融合」的那几个面板（底栏 + 悬浮按钮），不要把整页卡片塞进来，
/// 否则间距小于 `spacing` 的卡片会被融成一坨，而且整页变成一个渲染组。
struct GlassFusion<Content: View>: View {
    var spacing: CGFloat
    var content: Content

    init(spacing: CGFloat = 8, @ViewBuilder content: () -> Content) {
        self.spacing = spacing
        self.content = content()
    }

    var body: some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *) {
            GlassEffectContainer(spacing: spacing) {
                content
            }
        } else {
            content
        }
        #else
        content
        #endif
    }
}

// MARK: - 入口

extension View {
    /// 圆角矩形玻璃面板。
    ///
    /// - Parameters:
    ///   - corner: 连续圆角半径，默认 `Metric.cardCorner`
    ///   - tint: 玻璃染色，默认白
    ///   - tintAlpha: 老系统上 tint 渐变的顶部浓度；`nil` 时用档位默认值
    ///   - tier: 档位（thin / regular / thick / solid）
    ///   - interactive: iOS 26 让玻璃随触摸形变（`.interactive()`）。17/18 没有这层，
    ///     需要按下反馈就在外层用 `Button` + `PressableStyle`：玻璃自己抓手势会和
    ///     列表滚动抢触摸，所以这里不代劳。
    ///   - native: `false` 强制走材质实现（跳过 iOS 26 原生玻璃）
    func glassPanel(corner: CGFloat = Metric.cardCorner,
                    tint: Color = .white,
                    tintAlpha: Double? = nil,
                    tier: GlassTier = .regular,
                    interactive: Bool = false,
                    native: Bool = true) -> some View {
        let shape = RoundedRectangle(cornerRadius: corner, style: .continuous)
        return GlassPanel(shape: shape,
                          tint: tint,
                          tintAlpha: tintAlpha,
                          tier: tier,
                          native: native,
                          interactive: interactive) { self }
    }

    /// 任意形状（Capsule / Circle / …）的玻璃面板。
    func glassPanel<S: InsettableShape>(in shape: S,
                                        tint: Color = .white,
                                        tintAlpha: Double? = nil,
                                        tier: GlassTier = .thin,
                                        interactive: Bool = false,
                                        native: Bool = true) -> some View {
        GlassPanel(shape: shape,
                   tint: tint,
                   tintAlpha: tintAlpha,
                   tier: tier,
                   native: native,
                   interactive: interactive) { self }
    }
}
