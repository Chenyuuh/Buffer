#!/usr/bin/env swift
//
//  make_icon.swift — 生成 Buffer iOS 应用图标（1024×1024 PNG，无 alpha 通道）
//
//  ── 几何来源 ────────────────────────────────────────────────────────────
//  android/app/src/main/res/drawable/ic_launcher_foreground.xml
//  那是 108dp 画布（viewport 108×108，y 轴向下）里的「水滴」：
//
//      M54,26  C54,26 66,42 66,53  A12,12 0 0,1 42,53  C42,42 54,26 54,26 Z
//
//  拆开看就是三笔：
//    1. 尖端 (54,26) → 右肩 (66,53)：三次贝塞尔，起点控制柄退化到尖端本身，
//       所以顶端是一个竖直切线的尖角；终点控制柄 (66,42) 让右侧先鼓后收。
//    2. 底部半圆：(66,53) 顺时针扫到 (42,53)，半径 12、圆心 (54,53)，
//       底点 (54,65)。半圆直径 24 == 水滴最大宽度，所以下半身是一个正圆球。
//    3. 左肩 (42,53) → 尖端：与 (1) 镜像（控制柄 (42,42)、(54,26)）。
//  外接盒：x 42…66（宽 24），y 26…65（高 39）。宽高比 24:39 ≈ 0.615。
//
//  注：安卓那份 vector 里是 4 层**纯色**路径（无 aapt gradient）：
//    水滴 #8FD9BE / 液面 #5CC49E / 两条水位线 #2E6B58。
//  这里按 iOS 需求重画成「线性渐变 + 深色液面 + 白色高光」。
//
//  ── 用法 ───────────────────────────────────────────────────────────────
//      swift ios/tools/make_icon.swift              # 输出到 Assets.xcassets
//      swift ios/tools/make_icon.swift /tmp/a.png   # 指定输出路径
//  输出路径默认按**脚本自身位置**解析（<repo>/ios/tools/… → ios/…），
//  因此从仓库根目录或从 ios/ 里跑都能落对地方。
//
//  ── 为什么最后要过一道 RGB 上下文 ─────────────────────────────────────
//  iOS 要求 AppIcon 不含 alpha 通道。合成时用 RGBA 上下文（要混合），
//  但导出前把成品重绘进一个 noneSkipLast（RGBX）上下文，PNG 就没有 alpha 了。
//

import AppKit
import CoreGraphics
import Foundation
import ImageIO

// MARK: - 可调参数（改这里就能换个头像）

/// 画布边长（px）。写死，不依赖任何窗口尺寸。
let canvasSize: CGFloat = 1024
/// 水滴（含尖底）占画布高度的比例。需求区间 0.62–0.68。
let dropHeightFraction: CGFloat = 0.65
/// 整体上移量（占画布比例），让底部留白略多于顶部 —— 视觉重心。
let opticalShiftFraction: CGFloat = 0.012
/// 是否带上安卓那两条水位线。默认关闭：小尺寸（60pt）下两条线会读成噪点。
let includeLevelBars = false
/// 带水位线时，整组（水滴+线）占画布高度的比例（此时水滴会被压到 ~58%）。
let markHeightFractionWithBars: CGFloat = 0.80

// 颜色（sRGB，#RRGGBB）
let paperHex: UInt32 = 0xF7F6F2   // Brand.paper，与安卓 ic_launcher_background 相同
let greenTopHex: UInt32 = 0x3E7C6B // Brand.green
let greenBottomHex: UInt32 = 0x2F6255 // Brand.greenDeep

let gradientStart = CGPoint(x: 50, y: 24)  // 单位空间（108 画布）坐标，稍微斜一点更有体积
let gradientEnd = CGPoint(x: 58, y: 66)

// 液面：安卓 layer 2 的双 S 波浪。那边是「浅色叠在更浅的底上」；换到深绿底上，
// 同样的「液面与主体不同色」用一层深绿阴影表达 —— 底部不至于被洗白。
let waveShadeHex: UInt32 = 0x0E3A30
let waveAlpha: CGFloat = 0.16

// 高光：沿左翼内侧描一道白色短弧（光从左上来，常规打光）
let highlightAlpha: CGFloat = 0.55
let highlightInset: CGFloat = 2.5   // 从左翼轮廓往内缩多少（单位空间）
let highlightWidth: CGFloat = 3.6   // 3.6 单位 × 17.07px ≈ 61px ≈ 6.0% 画布
let highlightStartT: CGFloat = 0.465 // 左翼贝塞尔参数区间：避开尖端，也避开液面
let highlightEndT: CGFloat = 0.83

// MARK: - 安卓 108 单位空间里的关键点

let dropApex = CGPoint(x: 54, y: 26)
let dropRightShoulder = CGPoint(x: 66, y: 53)
let dropLeftShoulder = CGPoint(x: 42, y: 53)
let dropCapCenter = CGPoint(x: 54, y: 53)
let dropCapRadius: CGFloat = 12

/// 水滴外接盒（单位空间）
let dropBox = CGRect(x: 42, y: 26, width: 24, height: 39)

/// 水位线（安卓 layer 3/4，仅在 includeLevelBars 时使用）
let levelBar1 = CGRect(x: 40, y: 66, width: 28, height: 6)
let levelBar1Radius: CGFloat = 2
let levelBar2 = CGRect(x: 44.4, y: 76, width: 19.2, height: 4)
let levelBar2Radius: CGFloat = 1.6

/// 贝塞尔 / 单位空间的小工具
struct Cubic {
    let p0: CGPoint
    let p1: CGPoint
    let p2: CGPoint
    let p3: CGPoint

    /// 尖端 → 右肩
    static let rightFlank = Cubic(
        p0: dropApex,
        p1: dropApex,
        p2: CGPoint(x: 66, y: 42),
        p3: dropRightShoulder
    )

    /// 左肩 → 尖端（pathData 里 C42,42 54,26 54,26 的方向）
    static let leftFlankToApex = Cubic(
        p0: dropLeftShoulder,
        p1: CGPoint(x: 42, y: 42),
        p2: dropApex,
        p3: dropApex
    )

    /// 尖端 → 左肩（高光取样用，方向与上面相反）
    static let leftFlankFromApex = Cubic(
        p0: dropApex,
        p1: dropApex,
        p2: CGPoint(x: 42, y: 42),
        p3: dropLeftShoulder
    )

    func point(_ t: CGFloat) -> CGPoint {
        let mt = 1 - t
        let a = mt * mt * mt
        let b = 3 * mt * mt * t
        let c = 3 * mt * t * t
        let d = t * t * t
        return CGPoint(
            x: a * p0.x + b * p1.x + c * p2.x + d * p3.x,
            y: a * p0.y + b * p1.y + c * p2.y + d * p3.y
        )
    }

    /// 一阶导数（切向量，未归一化）
    func tangent(_ t: CGFloat) -> CGPoint {
        let mt = 1 - t
        let a = 3 * mt * mt
        let b = 6 * mt * t
        let c = 3 * t * t
        return CGPoint(
            x: a * (p1.x - p0.x) + b * (p2.x - p1.x) + c * (p3.x - p2.x),
            y: a * (p1.y - p0.y) + b * (p2.y - p1.y) + c * (p3.y - p2.y)
        )
    }
}

// MARK: - 颜色

let srgbSpace = CGColorSpace(name: CGColorSpace.sRGB)!

func color(_ hex: UInt32, alpha: CGFloat = 1) -> CGColor {
    let r = CGFloat((hex >> 16) & 0xFF) / 255
    let g = CGFloat((hex >> 8) & 0xFF) / 255
    let b = CGFloat(hex & 0xFF) / 255
    return CGColor(colorSpace: srgbSpace, components: [r, g, b, alpha])!
}

// MARK: - 路径

/// 底部半圆：从 (66,53) 经 (54,65) 到 (42,53)。
/// 用两段三次贝塞尔写死（k = 4/3·(√2−1)），避免 CGPath.addArc 在翻转坐标系里
/// 顺时针/逆时针语义含糊的问题。
func addCapArc(to path: CGMutablePath) {
    let k: CGFloat = 0.5522847498307936 * dropCapRadius // 6.6274
    // 四分之一：右肩 → 底点
    path.addCurve(
        to: CGPoint(x: 54, y: 65),
        control1: CGPoint(x: 66, y: 53 + k),
        control2: CGPoint(x: 54 + k, y: 65)
    )
    // 四分之一：底点 → 左肩
    path.addCurve(
        to: dropLeftShoulder,
        control1: CGPoint(x: 54 - k, y: 65),
        control2: CGPoint(x: 42, y: 53 + k)
    )
}

/// 水滴轮廓（闭合，单位空间）
func makeDropPath() -> CGPath {
    let p = CGMutablePath()
    p.move(to: dropApex)
    // 右翼
    p.addCurve(
        to: dropRightShoulder,
        control1: Cubic.rightFlank.p1,
        control2: Cubic.rightFlank.p2
    )
    // 底部半圆
    addCapArc(to: p)
    // 左翼回到尖端
    p.addCurve(
        to: dropApex,
        control1: Cubic.leftFlankToApex.p1,
        control2: Cubic.leftFlankToApex.p2
    )
    p.closeSubpath()
    return p
}

/// 液面区域：上边界是安卓 layer 2 的双 S 形波浪，下边界一路铺到水滴外，
/// 靠「裁剪到水滴」收成水滴的底形 —— 这样永远不会在底部留一道缝。
func makeWavePath() -> CGPath {
    let p = CGMutablePath()
    p.move(to: CGPoint(x: 39, y: 57.6))
    p.addLine(to: CGPoint(x: 43, y: 54))
    // M43,54 C47,50 51,58 55,54 C59,50 63,58 65,54
    p.addCurve(
        to: CGPoint(x: 55, y: 54),
        control1: CGPoint(x: 47, y: 50),
        control2: CGPoint(x: 51, y: 58)
    )
    p.addCurve(
        to: CGPoint(x: 65, y: 54),
        control1: CGPoint(x: 59, y: 50),
        control2: CGPoint(x: 63, y: 58)
    )
    p.addLine(to: CGPoint(x: 69, y: 57.6))
    p.addLine(to: CGPoint(x: 69, y: 82))
    p.addLine(to: CGPoint(x: 39, y: 82))
    p.closeSubpath()
    return p
}

/// 高光：把左翼贝塞尔按参数区间取样，逐点沿「内法线」内缩，串成一条折线。
/// 40 个采样点在 1024 画布上间距约 2px，肉眼就是光滑曲线。
func makeHighlightPath() -> CGPath {
    let steps = 40
    let p = CGMutablePath()
    var first = true
    for i in 0...steps {
        let t = highlightStartT + (highlightEndT - highlightStartT) * CGFloat(i) / CGFloat(steps)
        let pt = Cubic.leftFlankFromApex.point(t)
        let d = Cubic.leftFlankFromApex.tangent(t)
        let len = max(sqrt(d.x * d.x + d.y * d.y), 0.0001)
        // 内法线 = (dy, -dx)/|d|；再按「指向中轴 x=54」兜一次，
        // 这样不管取样哪一侧翼，偏移方向都一定朝水滴内部。
        var nx = d.y / len
        var ny = -d.x / len
        if (pt.x - dropCapCenter.x) * nx > 0 {
            nx = -nx
            ny = -ny
        }
        let q = CGPoint(x: pt.x + nx * highlightInset, y: pt.y + ny * highlightInset)
        if first {
            p.move(to: q)
            first = false
        } else {
            p.addLine(to: q)
        }
    }
    return p
}

/// 圆角矩形（单位空间）——水位线用
func makeRoundedRect(_ rect: CGRect, radius: CGFloat) -> CGPath {
    let r = min(radius, min(rect.width, rect.height) / 2)
    let p = CGMutablePath()
    let k: CGFloat = 0.5522847498307936 * r
    p.move(to: CGPoint(x: rect.minX + r, y: rect.minY))
    p.addLine(to: CGPoint(x: rect.maxX - r, y: rect.minY))
    p.addCurve(
        to: CGPoint(x: rect.maxX, y: rect.minY + r),
        control1: CGPoint(x: rect.maxX - r + k, y: rect.minY),
        control2: CGPoint(x: rect.maxX, y: rect.minY + r - k)
    )
    p.addLine(to: CGPoint(x: rect.maxX, y: rect.maxY - r))
    p.addCurve(
        to: CGPoint(x: rect.maxX - r, y: rect.maxY),
        control1: CGPoint(x: rect.maxX, y: rect.maxY - r + k),
        control2: CGPoint(x: rect.maxX - r + k, y: rect.maxY)
    )
    p.addLine(to: CGPoint(x: rect.minX + r, y: rect.maxY))
    p.addCurve(
        to: CGPoint(x: rect.minX, y: rect.maxY - r),
        control1: CGPoint(x: rect.minX + r - k, y: rect.maxY),
        control2: CGPoint(x: rect.minX, y: rect.maxY - r + k)
    )
    p.addLine(to: CGPoint(x: rect.minX, y: rect.minY + r))
    p.addCurve(
        to: CGPoint(x: rect.minX + r, y: rect.minY),
        control1: CGPoint(x: rect.minX, y: rect.minY + r - k),
        control2: CGPoint(x: rect.minX + r - k, y: rect.minY)
    )
    p.closeSubpath()
    return p
}

// MARK: - 布局

/// 需要参与居中的整体外接盒（单位空间）
func markBox() -> CGRect {
    guard includeLevelBars else { return dropBox }
    return dropBox.union(levelBar1).union(levelBar2)
}

/// 单位空间 → 画布像素的缩放比（恒以水滴高度为准，保证 62–68% 不跑偏）
func markScale() -> CGFloat {
    if includeLevelBars {
        return canvasSize * markHeightFractionWithBars / markBox().height
    }
    return canvasSize * dropHeightFraction / dropBox.height
}

// MARK: - 绘制

func drawIcon(in ctx: CGContext) {
    let scale = markScale()
    let box = markBox()

    // 单位空间 → 画布（先翻 y 轴，再摆到居中位置）
    //
    // 画布坐标系原点在左下，安卓/UIKit 的心智模型原点在左上，所以先
    // translate(0, canvas) + scale(1, -1) 把 y 轴翻过来；之后 (x, y) 的 y
    // 就是从顶部往下量的像素，和 pathData 完全一致。
    ctx.saveGState()
    ctx.translateBy(x: 0, y: canvasSize)
    ctx.scaleBy(x: 1, y: -1)

    let originX = (canvasSize - box.width * scale) / 2 - box.minX * scale
    let originY = (canvasSize - box.height * scale) / 2 - box.minY * scale
        - canvasSize * opticalShiftFraction
    ctx.translateBy(x: originX, y: originY)
    ctx.scaleBy(x: scale, y: scale)

    let drop = makeDropPath()

    // 1) 水滴 + 线性渐变
    ctx.saveGState()
    ctx.addPath(drop)
    ctx.clip()
    // clip() 不会清空 current path：不清的话，下面 fill 波浪时会把水滴路径一起填掉
    ctx.beginPath()
    let gradient = CGGradient(
        colorsSpace: srgbSpace,
        colors: [color(greenTopHex), color(greenBottomHex)] as CFArray,
        locations: [0, 1] as [CGFloat]
    )!
    ctx.drawLinearGradient(
        gradient,
        start: gradientStart,
        end: gradientEnd,
        options: [.drawsBeforeStartLocation, .drawsAfterEndLocation]
    )

    // 2) 液面（深绿阴影，落在水滴下半部；上边界是波浪，底部靠水滴 clip 收形）
    ctx.setFillColor(color(waveShadeHex, alpha: waveAlpha))
    ctx.addPath(makeWavePath())
    ctx.fillPath()

    // 3) 白色高光弧：圆头圆角描边，一条就够（叠两层在小尺寸下反而糊）
    ctx.setLineCap(.round)
    ctx.setLineJoin(.round)
    ctx.setStrokeColor(color(0xFFFFFF, alpha: highlightAlpha))
    ctx.setLineWidth(highlightWidth)
    ctx.addPath(makeHighlightPath())
    ctx.strokePath()

    ctx.restoreGState() // 取消水滴裁剪

    // 4) 可选：两条水位线
    if includeLevelBars {
        ctx.setFillColor(color(0x2E6B58))
        ctx.addPath(makeRoundedRect(levelBar1, radius: levelBar1Radius))
        ctx.fillPath()
        ctx.addPath(makeRoundedRect(levelBar2, radius: levelBar2Radius))
        ctx.fillPath()
    }

    ctx.restoreGState() // 结束单位空间变换
}

func render() -> CGImage {
    // 合成用 RGBA（要混合）
    let ctx = CGContext(
        data: nil,
        width: Int(canvasSize),
        height: Int(canvasSize),
        bitsPerComponent: 8,
        bytesPerRow: 0,
        space: srgbSpace,
        bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
    )!

    ctx.interpolationQuality = .high
    ctx.setAllowsAntialiasing(true)

    // 纸白底：铺满，图标必须不透明
    ctx.setFillColor(color(paperHex))
    ctx.fill(CGRect(x: 0, y: 0, width: canvasSize, height: canvasSize))

    drawIcon(in: ctx)

    let composed = ctx.makeImage()!

    // 再过一道无 alpha 的 RGB 上下文，PNG 里就真的没有 alpha 通道
    let rgb = CGContext(
        data: nil,
        width: Int(canvasSize),
        height: Int(canvasSize),
        bitsPerComponent: 8,
        bytesPerRow: 0,
        space: srgbSpace,
        bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue
    )!
    rgb.interpolationQuality = .high
    rgb.draw(composed, in: CGRect(x: 0, y: 0, width: canvasSize, height: canvasSize))
    return rgb.makeImage()!
}

// MARK: - 输出

/// argv 里的相对路径按当前工作目录补全（CI 里传的是 tools/make_icon.swift）
func absoluteURL(_ path: String) -> URL {
    if path.hasPrefix("/") {
        return URL(fileURLWithPath: path).standardizedFileURL
    }
    return URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
        .appendingPathComponent(path)
        .standardizedFileURL
}

func outputURL() -> URL {
    if CommandLine.arguments.count > 1 {
        return absoluteURL(CommandLine.arguments[1])
    }
    // 脚本在 <repo>/ios/tools/make_icon.swift，Assets 在 <repo>/ios/Buffer/…
    let scriptURL = absoluteURL(CommandLine.arguments[0])
    let iosDir = scriptURL.deletingLastPathComponent().deletingLastPathComponent()
    return iosDir
        .appendingPathComponent("Buffer/Assets.xcassets/AppIcon.appiconset/icon-1024.png")
}

let url = outputURL()
let fm = FileManager.default
try? fm.createDirectory(
    at: url.deletingLastPathComponent(),
    withIntermediateDirectories: true
)
try? fm.removeItem(at: url)

/// 出错时写 stderr 并退出。（用 write(contentsOf:) 而不是已弃用的 write(_:)，CI 日志少条警告）
func fail(_ message: String) -> Never {
    try? FileHandle.standardError.write(contentsOf: Data((message + "\n").utf8))
    exit(1)
}

let image = render()
guard let dest = CGImageDestinationCreateWithURL(
    url as CFURL,
    "public.png" as CFString,
    1,
    nil
) else {
    fail("✗ 无法创建 PNG 目标：\(url.path)")
}
CGImageDestinationAddImage(dest, image, nil)
guard CGImageDestinationFinalize(dest) else {
    fail("✗ PNG 写入失败：\(url.path)")
}

// 打印一点布局信息，方便 CI 日志里核对
let scale = markScale()
let box = markBox()
let top = (canvasSize - box.height * scale) / 2 - canvasSize * opticalShiftFraction
let bottom = canvasSize - (top + box.height * scale)
print("✓ 图标已生成 \(url.path)")
print(String(format: "  画布 %.0f×%.0f  水滴高 %.1f%%  上留白 %.1f%%  下留白 %.1f%%",
             canvasSize, canvasSize,
             dropBox.height * scale / canvasSize * 100,
             top / canvasSize * 100,
             bottom / canvasSize * 100))
