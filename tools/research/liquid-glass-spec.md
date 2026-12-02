# Liquid Glass 实现规格（提炼自 0kzh/glisse）

> 源码：`tools/research/glisse`（HEAD `b0f5f55`，2026-12-01）。本文件独立成篇，照此可重做玻璃，无需再翻仓库。

## 一、仓库概况

- 本体不是"纯 skill"，而是一个可 `npm install glisse` 的 React 组件库（v1.0.2，MIT，作者 Kelvin Zhang），另附一份给 agent 的 skill：`skills/glisse/SKILL.md`（163 行）。**skill 只讲"怎么用库"，实现全在 `src/`**。
- 规模：163 文件 / 2.0 MB。核心 `src/internal/`：`lens.ts` 1362 行（SVG 滤镜 + 位移图）、`refraction.ts` 1365 行（玻璃参数与 rim 灯，数值最全）、`optics.ts` 913 行（WebGL2 片元着色器）、`drawn.ts` 1023 行（Canvas2D 逐像素备用）、`press.ts` 234 行、`spring.ts` 121 行；样式集中在一个 `src/styles.css`（4100 行）。
- 许可：MIT → 可借鉴代码，保留版权与许可声明。
- demo：有。`site/` 是 Vite+React 文档站（约 70 个 examples，4 张壁纸 `backdrops/{ipad,sky,sonoma,ventura}.webp`），在线 https://glisse.kelvinzhang.ca；测试 `test/*.test.tsx`（含像素级断言）。
- 抓取备注：本机 `git clone` 走 schannel 报 `SEC_E_NO_CREDENTIALS`，github.com 又被 DNS 污染到 20.6.7.17，clone / zip / `-k` 全失败；最终用 node 的 fetch（OpenSSL）从 `codeload.github.com/.../tar.gz/refs/heads/main` 下载后解压。

## 二、分层配方

玻璃 = 7 层，**顺序即绘制顺序**（自下而上）：

| # | 层 | 实现 | 亮色 | 暗色 |
|---|---|---|---|---|
| 1 | 背景采样/磨砂 | `backdrop-filter` | `blur(16px) saturate(1.5)` | 同左 |
| 2 | 色调（veil） | `background-color` | `rgb(255 255 255 / .60)` | `rgb(40 40 40 / .62)` |
| 3 | 微压暗 | `--lg-lens` | `rgb(0 0 0 / .03)` | `rgb(255 255 255 / .055)` |
| 4 | 边缘弯折+色散 | SVG feDisplacementMap / WebGL | band ≤36px，strength 2，dispersion 0.6 | 同左 |
| 5 | 边缘亮线 rim | 1.22px 线 + 0.5px 硬边 | shine 0.30 | shine 0.13 |
| 6 | 内阴影 | 仅控件/浮起菜单 | `inset 0 4px 10px rgb(0 0 0 / .018)` | 透明 |
| 7 | 外投影 | 单层软阴影 | `0 12px 40px rgb(25 25 35 / .12)` | `rgb(0 0 0 / .38)` |
| 8 | 按压高光 | `::after` 径向渐变 | 240px，0.035→0.025→0 | 同左 |

### 1) 磨砂：只有两个参数

```css
.lg-glass{
  background-color: var(--lg-glass);
  backdrop-filter: blur(var(--lg-blur,3px)) brightness(var(--lg-gain,1)) saturate(var(--lg-saturate,1.5));
  box-shadow: inset 0 0 0 .5px var(--lg-edge), 0 1px 3px var(--lg-drop);
}
```

- 默认 `--lg-blur: 3px`（`<Glass>`、按钮、tab bar：薄而锐利）；`variant="regular"` 16px；菜单卡 12px；dialog/modal/sheet/sidebar 16px；tooltip 12px；"弹窗叠弹窗" 30px。
- 饱和度 **1.5**（`--lg-saturate`），字段型控件 **1.95**（亮）/1.7（暗），暗色 gain 1.1。注意是**提**饱和，不是降。
- `clear` 变体：`blur(0.5px)` + `rgb(255 255 255 / .14)`，只配粗体大字、压在图片/视频上。

### 2) 色调

- 亮 `rgb(255 255 255 / .60)`；暗 `rgb(40 40 40 / .62)`；按下 `rgb(236 236 240 / .85)`。
- `clear` 0.14；`clear+tint` 70%；`tint` 用 `color-mix(in srgb, var(--lg-tint) 86%, transparent)`。
- 上面再覆 3% 黑（亮）/ 5.5% 白（暗）的"镜头纱"，让玻璃轻微压暗/提亮背景。

### 3) 边缘弯折（真正的 Liquid Glass 标志）

- band（斜面宽度）= `min(短边 × 0.3, 36px)`；`strength 2`；位移行程 `reach = strength × band`（最大 72px）；`dispersion 0.6` → 红/绿/蓝系数 `[1.12, 1.06, 1.0]`。
- 剖面（Apple 官方 shader 同式）：`pull = reach × (1 − sqrt((2−x)·x))`，`x = clamp(−edge/band, 0, 1)` → 最外缘位移最大，band 深处归零，即"边缘把背后内容往里压"。
- 采样：沿法线取 7 个点（步长 1/3），R 取远端 3 点、G 取中 5 点、B 取近端 3 点加权，alpha 取 7 点均值 → 色散不出带纹。
- 超过 80000 CSS px² 的玻璃自动降级：只磨砂 + rim，不弯折。

### 4) 边缘亮线 rim（实测标定：iOS 26.1 @3x 的 `.glassEffect()`）

- 线宽 **1.22px**；下面还有 **0.5px** 的 `--lg-edge` 硬边线（亮 `rgb(0 0 0 / .08)`，暗 `rgb(255 255 255 / .08)`）。
- 亮度剖面 `(1 − (d/1.22)^1.5)`（d = 深入边缘的距离），角向因子 `facing^1.5`（`facing = |n_x + n_y|`，正对光的边 1、转角 1.414→截断），亮线在 1.2px 内消失。
- `--lg-rim-shine`：亮 0.30、暗 0.13；页面色调 `--lg-lens-shine`：亮 −1.5（边缘压暗、白线细）、暗 +1（边缘提亮）。
- 字段型（按钮/输入）另有一档更"实"的写法：线仍 1.2px，另加内发光 `glow = 0.31·exp(−d/2.1)·(1−d/7)`，`lit = shine·facing³·max(line, glow)`，shine 0.5。
- 浮起（drag）时菜单另加三条内阴影：`inset 0 1px 1px rgb(255 255 255 / .22)`、`inset 0 −1px 1px … / .08`、`inset 0 0 10px … / .12`。

### 5) 内阴影 / 高光（关键：**没有**大面积白色顶部渐变）

- 亮不靠叠白，而靠"背景提饱和 + rim + 3% 压暗"。控件只有 1.8% 黑的内凹（`inset 0 4px 10px`），几乎不可见，是"厚度转折"不是"高光"。
- 只有在元素被拖起时，才加 1px/10px、12–22% 的白色内发光。

### 6) 外投影（**无** ambient/spot 之分）

- 控件 `0 1px 3px rgb(0 0 0 / .06)`。
- 菜单/面板/dialog `0 12px 40px`（亮 `rgb(25 25 35 / .12)`，暗 `rgb(0 0 0 / .38)`）。
- sheet `0 16px 48px`；dialog 也是 `0 16px 48px`。
- 全部 0 x-offset、单层、大模糊 —— 不是"近距离点光 + 环境光"两套。

### 7) 圆角 / 间距 / 层级

- 控件高度 28 / 32 / 40，横向 padding 12 / 14 / 16，字号 13 / 13 / 14，圆角 = 高度一半（胶囊）。
- dialog 圆角 26px、宽 `min(100% − 32px, 300px)`、padding `20 16 16`；sheet 圆角 36（大）/28；卡片圆角由调用方给（示例用 24）。
- 角形：默认 `round`，可 `--lg-corner-shape: squircle`（镜头数学按 iOS 的 4 次超椭圆推，`surface = (1−(1−t)^4)^0.25`）。
- 层级：dialog/sheet/modal 用原生 `<dialog>` 的 top layer，菜单走 portal —— 不靠 z-index 堆。

## 三、关键代码摘录（原样）

`src/internal/refraction.ts:31-43`：

```ts
export const GLASS: LensOptions = {
  strength: 2, strengthProperty: "--lg-glass-bend",
  dispersion: 0.6, dispersionProperty: "--lg-glass-dispersion",
  depth: 0.3, maxDepth: 36, dome: 0, splay: 1,
  relative: true, bezel: true, paintsLight: true,
};
```

`src/internal/refraction.ts:47-48, 96-113`（rim 亮度）：

```ts
const RIM_WIDTH = 1.22;   // in CSS px
const EDGE_WIDTH = 0.5;

const depth = -at.distance;
const nx = Math.sign(x) * at.x; const ny = Math.sign(y) * at.y;
const facing = Math.abs(nx + ny);                       // 1 沿受光边，√2 在角上
const along = Math.max(0, depth) / (RIM_WIDTH * Math.sqrt(Math.max(1, facing)));
const cover = clamp((depth + half) * density, 0, 1);
const lined = clamp((Math.min(EDGE_WIDTH, depth + half) - Math.max(0, depth - half)) * density, 0, 1);
const light = along < 1 ? shine * Math.min(1, facing) ** 1.5 * (1 - along ** 1.5) * cover : 0;
const line = edge[3] * lined * (1 - light);
```

`src/internal/lens.ts:262-274`（斜面剖面，折射率 1.5、超椭圆指数 4）：

```ts
const t = Math.max(0.004, i/(samples.length-1));
const surface = (1 - (1-t)**4)**0.25;
const incident = Math.atan((1-t)**3 / surface**3);
const refracted = Math.asin(Math.sin(incident)/1.5);
samples[i] = Math.tan(incident - refracted) * (0.6 + surface);
```

`src/internal/lens.ts:761`（色散）：

```ts
const spectrum = [1 + 0.2*dispersion, 1 + 0.1*dispersion, 1];
```

`src/internal/optics.ts:136-139, 164-181`（WebGL 弯折与合成）：

```glsl
float x = clamp(-edge / max(depth, 0.001), 0.0, 1.0);
float pull = bend * (1.0 - sqrt((2.0 - x) * x));
vec2 base = size * 0.5 + from / zoom - out_ * pull;
vec2 spread = out_ * pull * split;
```

```glsl
shown.rgb = min(shown.rgb * gain, shown.a);
float grey = dot(shown.rgb, vec3(0.2126, 0.7152, 0.0722));
shown.rgb = clamp(mix(vec3(grey), shown.rgb, saturation), 0.0, shown.a);
shown = shown * (1.0 - tint.a) + vec4(tint.rgb * tint.a, tint.a);
float lit = light.y * (0.3 + 0.7 * max(key, 0.6 * fill)) * max(line * line, 0.45 * glow * glow);
shown = shown * (1.0 - lit) + vec4(lit);
colour = shown * clamp(0.5 - edge, 0.0, 1.0);
```

`src/styles.css:196-207`（唯一必需的玻璃 CSS）：

```css
.lg-glass{
  position:relative;
  background-color: var(--lg-glass);
  background-image: var(--lg-rim, none);
  background-size: 100% 100%;
  --lg-finish: brightness(var(--lg-gain,1)) saturate(var(--lg-saturate,1.5));
  backdrop-filter: blur(var(--lg-blur,3px)) var(--lg-filter, var(--lg-finish));
  box-shadow: inset 0 0 0 0.5px var(--lg-edge), 0 1px 3px var(--lg-drop);
}
```

`src/styles.css:251-270`（按压高光；`interactive` 版是 180px / 0.2 → 0.07）：

```css
.lg-glass::after{
  background: radial-gradient(circle 240px at var(--lg-x,50%) var(--lg-y,50%),
    rgb(255 255 255 / 0.035), rgb(255 255 255 / 0.025) 50%, transparent);
  opacity:0; transition: opacity 220ms ease-in-out;
}
.lg-glass[data-pressed]::after{ opacity:1; transition-duration:0s; }
```

`src/styles.css:49-56`（字段型玻璃的独立参数）：

```css
--lg-field-glass: rgb(252 252 252 / 0.5);
--lg-field-glass-active: rgb(236 236 240 / 0.8);
--lg-field-saturate: 1.95;
--lg-field-gain: 1;
--lg-field-shine: 0.5;
--lg-field-outline: rgb(0 0 0 / 0.06);
--lg-field-shade: rgb(0 0 0 / 0.07);
--lg-field-inner: rgb(0 0 0 / 0.018);
```

`src/internal/press.ts:14-18`（弹簧：`[stiffness, damping]`，质量 1）：

```ts
const POINTER: Feel = { grow: 6,  press: [417.6, 29.2], release: [230, 23.7] };
const TOUCH:   Feel = { grow: 15, press: [515, 27.3], release: [250, 11.8] };
```

`src/internal/press.ts:67-85`（缩放与拖拽拉伸）：

```ts
const base = 1 + feel.grow / Math.max(width, height);
const rubber = 1 - 1 / (1 + length / height / (5 * aspect));
const stretch = 1 + (6 / height) * rubber * Math.abs(Math.abs(nx) - Math.abs(ny));
// target: base*(horizontal?stretch:1/stretch), base*(horizontal?1/stretch:stretch),
//         nx*8*rubber, ny*8*rubber
```

## 四、动效与交互规格

- 按下：`spring(515, 27.3)`（触摸）/ `spring(417.6, 29.2)`（指针）；ζ 分别 0.60 / 0.71。
- 抬起：`spring(250, 11.8)` / `spring(230, 23.7)`；触摸 ζ=0.37 → 约 29% 过冲回弹，settle ≈ 0.6–0.7s；指针 ≈ 0.3s。
- 缩放：`1 + grow / max(w,h)`（grow 15 触摸 / 6 指针）。360pt 宽的 bar ≈ +4%；小控件会算到 +30%，**必须自己 clamp 到 ~1.06**。
- 拖拽：沿拖拽方向的轴拉伸、另一轴压缩，`stretch = 1 + (6/h)·rubber·||n_x|−|n_y||`，整体平移 `n·8·rubber` px。
- 高光跟手：指针位置写进 `--lg-x/--lg-y`（百分比），`::after` 径向渐变随动；键盘触发从中心亮，最短保持 120ms。
- 首帧预演：`20` 帧、`scale = 1 + (grow/max)·min(1, 2·amount)`、`translate = 4.5·pull`，避免"第一次按下才现搭"。
- 变色：`background-color` transition 200ms；按下瞬间 duration 0。
- 无倾斜响应：rim 静态（左上主光 45°、右下补光 30°，补光权重 0.6），不做陀螺仪；只有指针/触摸移动高光。
- 弹性实现是解析解（临界/过阻尼/欠阻尼三分支），`dt = min(0.1, …)`，收敛阈值 `1e-4 / 1e-3`，`prefers-reduced-motion` 或页面隐藏时瞬跳。

## 五、反模式

1. 玻璃必须压在内容/图片/视频/滚动内容上；平白页上只有一圈淡边。
2. 背景媒体必须 `data-glisse-backdrop`（否则只有 Chromium 能弯折实时页面），且同源/CORS，因为要读像素。
3. 形状只能来自 `border-radius`；`clip-path`、`overflow:hidden` 包裹会把 rim 与阴影一起切掉。
4. 不要在玻璃里再包一层玻璃（双重 pane），按钮本身已经是玻璃。
5. `clear` 只配粗体大字；正文小字必须 `regular`。
6. 不要用 `--lg-glass-bend: 0` 省性能（仍然做弯折运算），要用 `data-glisse-refraction="off"`。
7. 不要覆盖控件高度、图标尺寸、`dark:` 变量；不要自己写 reduced-transparency/contrast/motion 媒体查询。
8. 不要用大面积白色顶部渐变模拟高光 —— 会"奶"，且会盖掉 backdrop 的色彩。

## 六、对我们项目的迁移建议

**两个客户端的共同缺口：没有采样背后内容。** 这是与 glisse 最大的差距，其它都是它的后果。

### Android — `android/app/src/main/java/com/buffer/timemanager/ui/theme/Glass.kt`

现状：`LiquidGlassSurface`(L303) 只有"半透明竖向渐变 + 3 层白描边 + 顶部白渐变 + 彩色投影"；`glassEdge`(L240) 是 4/2.4/1.2dp、alpha 0.06/0.10/0.20 三条白线 + 对角白 0.92→0.28→0.10→粉/蓝 0.38/0.42；`glassBlurBehind`(L164) 用 30dp 模糊 + 饱和度 **0.92**。

按 glisse 的改法（按收益排序）：

1. **先加采样层**（最重要）。两条路：
   - API 33+：把背景位图（`PaintBackdrop` 的 snapshot 或 `SkySpecs` 的 bitmap）画进一个 `graphicsLayer`，对它套 `RenderEffect.createRuntimeShaderEffect(shader, "backdrop")`，uniform 传 `size/radius/depth=band/reach=2·band/spectrum=[1.12,1.06,1.0]/shine/edgeAlpha`；AGSL 核心就是：`x = clamp(-sdRoundBox(p)/band, 0, 1)`；`pull = reach*(1-sqrt((2-x)*x))`；沿法线取 7 点（R/G/B 各用 `spectrum` 缩放位移）；最后按 `d<1.22` 叠白线、按 `d<0.5` 叠 8% 黑边。band = `min(w,h)*0.3` 上限 36dp。
   - 低端/性能：不做弯折，只把"磨砂 + 饱和 + rim"做对：背景层加 `RenderEffect.createBlurEffect(16dp)` + `ColorMatrix.setSaturation(1.5f)`，卡片只做 tint + rim（glisse 在 >80000px² 时也这么降级）。
2. **改 `glassEdge`**：删掉三条粗白线，换成
   - `d=0.5dp` 的硬边：亮 `Black 8%` / 暗 `White 8%`；
   - `d=1.22dp` 的 rim：4 条同心 stroke（1.22/0.9/0.6/0.3dp）alpha `0.30×{1, .55, .24, .06}`（暗 `0.13×`），剖面即 `(1-(d/1.22)^1.5)`；
   - 角向：`linearGradient(Zero → (w,h))` 色标改 `0f White .30 / .42f White .12 / .75f White .03 / 1f Transparent`，**去掉**粉/蓝 0.38/0.42（色散交给位移层，rim 里只会显脏）。
3. **删掉 `LiquidGlassSurface` 里 L345-355 的顶部白渐变**（0.42/0.10）和 L357-361 的 1.5dp 底黑边（暗 0.18），它们和 rim/tint 叠加会"奶"。
4. **填充**：`fillAlpha` 在有了真实 backdrop 模糊后升到 **0.55–0.60**，竖向渐变改纯色（glisse 是平涂 0.6，靠背景色彩变化出层次）；没有模糊前**维持 0.26**，否则发灰。
5. **投影**：`elevation=22.dp + ambient .06/spot .10` → 单层 y=12dp、blur=40dp、black **12%**（小控件 y=1dp、blur=3dp、6%）。Compose `Modifier.shadow` 不支持 y-offset，用 `drawBehind` + `Paint.setShadowLayer(40.dp.toPx(), 0f, 12.dp.toPx(), …)`。
6. **按压态**（现在完全没有）：`spring(stiffness=515f, dampingRatio=0.60f)` 下、`spring(250f, 0.37f)` 上，`scale = 1 + 15f/max(w,h)`（clamp ≤1.06）；加 `pointerInput` 写 `Offset` → `radialGradient(radius=180.dp, White .20 → .07@55% → 0)`，淡入 220ms、按下 0ms。
7. **`glassBlurBehind`**：`saturation 0.92 → 1.5`（方向反了），`radiusDp 30 → 16`（只有"弹窗叠弹窗"才 30），暗色补 `gain 1.1`。`GlassBackdrop`/`PaintBackdrop` 保持——彩色流动背景正是"玻璃下面要有东西"的前提。

### iOS — `ios/Buffer/Components/GlassNative.swift` / `Glass.swift`

现状：iOS 26 走 `glassEffect`（正确）；17/18 的 `GlassPanel.fallback`(L141-193) = 材质 + tint 渐变 `[alpha, alpha*0.62]` + 顶部 `white .26 / blur 10 / offset −2 / plusLighter` 伪造折射 + 1pt 描边 + 阴影 8–16。

改法：

1. **删掉伪造折射那层**（`fill(LinearGradient(white .26→0)).blur(10).offset(y:-2).blendMode(.plusLighter)`）——这是"奶白"的主因；glisse 的做法是 rim 出光，不是叠白。
2. **改成 rim 双线**：`shape.strokeBorder(Color.black.opacity(0.08), lineWidth: 0.5)`（暗 `white 0.08`）+ `strokeBorder(LinearGradient([white .30, .12, .03, clear], topLeading→bottomTrailing), lineWidth: 1.22)`；暗色 shine 0.13。字段/按钮档位 shine 0.5，并补 `inset 0 4px 10px black 1.8%`（SwiftUI 用顶部 `black 0.018 → clear` 的 40% 高渐变近似）。
3. **tint 渐变**：`[alpha, alpha*0.62]` → `[alpha, alpha*0.85]`（glisse 基本平涂），thin 0.18 / regular 0.26 / thick 0.34 保留。
4. **阴影**：卡片 `radius 12, y 5, 8%` → `radius 40, y 12, 12%`；thin 档 `radius 3, y 1, 6%`。仍保持"背景层自己投影"，不要给文字糊阴影。
5. **press**：`glassPanel(corner:)`(L242-254) 写死 `interactive: false` → 暴露参数，可点卡片传 true，iOS 26 即 `.interactive()`；17/18 用 `.animation(.spring(response: 0.29, dampingFraction: 0.60), value:)` 下、`.spring(response: 0.63, dampingFraction: 0.37)` 上，`scale = 1 + 15/max(w,h)`（clamp 1.06）。`PressableStyle(scale: 0.97)` 的 linear 动画改为上述 spring。
6. `GlassCard`(L6-31) 目前 `tintAlpha + 0.10` 且 `.thin` 档 → 卡片应 `regular` 且不再 +0.10；`RoundedRectangle(style: .continuous)` 的 26 圆角与 glisse dialog 一致，保留。
7. 色散：SwiftUI 无法逐像素位移，不建议硬做；用 rim 的冷暖两端（白→极淡的 `#BFD7FF`/`#FFC4AE`）已经足够暗示，但**透明度压到 0.06 以下**，否则脏。
