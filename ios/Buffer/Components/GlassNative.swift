import SwiftUI

// MARK: - 玻璃档位

/// 玻璃档位：三档材质 + 一档实心主色。
///
/// 数值沿用安卓版 `ui/theme/Glass.kt` 的对应关系（半透明填充 + 顶部白高光 +
/// 1pt 白色内描边 + 柔和投影 + 按下弹簧缩放）。
///
/// - iOS 26：材质 / 高光 / 描边 / 投影交给系统 `glassEffect`，这里只剩 tint 浓度；
/// - iOS 17/18：完全按这里的数值手搓，等价于原来的 `GlassCard` 手感。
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

    /// 内描边（顶部白高光）强度
    var strokeAlpha: Double {
        switch self {
        case .thin: return 0.30
        case .regular: return 0.36
        case .thick: return 0.42
        case .solid: return 0.28
        }
    }

    /// 投影：底栏几乎不投，卡片轻投，厚层明显
    var shadowOpacity: Double {
        switch self {
        case .thin: return 0.06
        case .regular: return 0.08
        case .thick: return 0.10
        case .solid: return 0.22
        }
    }

    var shadowRadius: CGFloat {
        switch self {
        case .thin: return 8
        case .regular: return 12
        case .thick: return 16
        case .solid: return 14
        }
    }

    var shadowY: CGFloat {
        switch self {
        case .thin: return 3
        case .regular: return 5
        case .thick: return 7
        case .solid: return 6
        }
    }

    var isSolid: Bool {
        if case .solid = self { return true }
        return false
    }
}

// MARK: - 面板本体

/// 玻璃面板：iOS 26 用原生 Liquid Glass，iOS 17/18 用材质 + 高光 + 内描边 + 投影。
///
/// 用 `View`（而不是 `ViewModifier`）包一层，是因为 `body` 有 `@ViewBuilder`
/// 语义，可以直接写 `if #available` 分支。
struct GlassPanel<Content: View, S: InsettableShape>: View {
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

    /// iOS 17/18 回退：材质 + tint 渐变 + 折射高光 + 1pt 内描边 + 柔和投影。
    private var fallback: some View {
        content
            // 内容跟随圆角裁切（与旧 `GlassCard` 的 `.clipShape` 行为一致）
            .clipShape(shape)
            // 背景层自己裁切、自己投影：投影只落在玻璃上，不会给文字也糊一层阴影
            .background {
                ZStack {
                    if tier.isSolid {
                        shape.fill(tint)
                    } else {
                        shape.fill(tier.material)
                        shape.fill(
                            LinearGradient(
                                colors: [tint.opacity(alpha), tint.opacity(alpha * 0.62)],
                                startPoint: .top,
                                endPoint: .bottom
                            )
                        )
                        // 折射感的近似：一道被「弯折」进来的顶部环境光。
                        // iOS 26 之前拿不到 backdrop 采样，这里用「顶部白渐变 + 高斯模糊 +
                        // 加亮混合」伪造玻璃边缘堆积的亮度，不复制真实内容。
                        shape
                            .fill(
                                LinearGradient(
                                    colors: [Color.white.opacity(0.26), Color.white.opacity(0.0)],
                                    startPoint: .top,
                                    endPoint: .center
                                )
                            )
                            .blur(radius: 10)
                            .offset(y: -2)
                            .blendMode(.plusLighter)
                    }
                    shape.strokeBorder(
                        LinearGradient(
                            colors: [
                                Color.white.opacity(tier.strokeAlpha),
                                Color.white.opacity(tier.strokeAlpha * 0.40),
                                Color.white.opacity(0.05)
                            ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        ),
                        lineWidth: 1
                    )
                }
                .clipShape(shape)
                .shadow(color: Color.black.opacity(tier.shadowOpacity),
                        radius: tier.shadowRadius,
                        x: 0,
                        y: tier.shadowY)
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
    ///   - native: `false` 强制走材质实现（跳过 iOS 26 原生玻璃）
    func glassPanel(corner: CGFloat = Metric.cardCorner,
                    tint: Color = .white,
                    tintAlpha: Double? = nil,
                    tier: GlassTier = .regular,
                    native: Bool = true) -> some View {
        let shape = RoundedRectangle(cornerRadius: corner, style: .continuous)
        return GlassPanel(shape: shape,
                          tint: tint,
                          tintAlpha: tintAlpha,
                          tier: tier,
                          native: native,
                          interactive: false) { self }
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
