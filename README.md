# 缓冲 Buffer — 安卓工程

> 该精确的事精确，不必精确的事留出弹性。

一款把日程分成「精确」和「缓冲」两类的时间管理 App：精确日程按点提醒，缓冲事项只给一个时间窗口，
用水位（已过时间 / 窗口长度）代替「逾期红字」。

## 交付物

| 路径 | 内容 |
|---|---|
| `android/` | 完整 Kotlin + Jetpack Compose 工程（可直接用 Android Studio 打开编译） |
| `prototype/index.html` | 高保真交互原型，双击用浏览器打开即可点（含今天/记录/统计/弹层） |
| `docs/设计说明.md` | 设计取舍：双栏布局、水位算法、色彩语义、提醒策略、升级纪律 |

## 先看原型

```
用浏览器打开 prototype/index.html
```

右下 `＋` 可以新建缓冲事项，点「2 周 / 1 个月」看窗口是怎么算出来的；底部切到「记录」「统计」看另外两屏。

## 编译 APK

环境要求：**Android Studio Ladybug 或更新 + JDK 17**（AGP 8.7.3 需要 JDK 17）。

```bash
# 方式一：直接用 Android Studio 打开 android/ 目录，等待 Gradle Sync 完成
#        比用 Build > Build Bundle(s)/APK(s) > Build APK(s)

# 方式二：命令行（任选其一准备 wrapper）
cd android
gradle wrapper --gradle-version 8.9      # 已有 gradle 时
./gradlew assembleDebug                   # Windows: gradlew.bat assembleDebug
```

产物：`android/app/build/outputs/apk/debug/app-debug.apk`

### 内存：默认的 512 MiB 一定会 OOM

`:app:mergeExtDexDebug`（AGP 里的 D8）要把所有依赖的 dex 一次性合并，512 MiB 堆必挂。堆统一写在
`android/gradle.properties`，不要靠命令行临时 `-D`：

```properties
org.gradle.jvmargs=-Xmx4096m -XX:MaxMetaspaceSize=1024m -XX:+HeapDumpOnOutOfMemoryError -Dfile.encoding=UTF-8
kotlin.daemon.jvmargs=-Xmx2048m
```

`kotlin.daemon.jvmargs` 管的是**另一个** JVM：KSP/Room 的注解处理跑在 Kotlin 编译守护进程里，
它不读 `org.gradle.jvmargs`。少了这一行，日志里会先出现
`The daemon has terminated unexpectedly on startup attempt #1`，然后 KSP 任务失败。

CI（`.github/workflows/android-release.yml`）两头都设：job 级 `GRADLE_OPTS`，构建命令里再显式传一遍
`-Dorg.gradle.jvmargs="..."`，这样任何继承来的旧值都盖不住它。

**OOM 时按这个顺序查：**

1. 日志里出现 `The currently configured max heap space is '512 MiB'` —— 说明 `org.gradle.jvmargs` 根本
   没生效（常见原因：`~/.gradle/gradle.properties` 或 `GRADLE_OPTS` 里的旧值把它顶掉了）。
2. 只有 Kotlin/KSP 崩、D8 正常 —— 看 `kotlin.daemon.jvmargs`。
3. 两个都够还 OOM —— 才考虑抬 `-Xmx` / `-XX:MaxMetaspaceSize`；
   也别忘了 `-XX:+HeapDumpOnOutOfMemoryError` 会把 dump 写进工作目录，机器小的话先清掉。

### 中文路径：不需要 junction，也不需要 `-Dorg.gradle.native=false`

工程目录名是 `时间管理软件`，AGP 默认拒绝非 ASCII 路径，`android/gradle.properties` 里的
`android.overridePathCheck=true` 关掉这个校验就够了。实测在**真实中文路径**、4 GB 堆下，
KSP → Kotlin → D8 → 打包整条链路一次通过（38 个任务全部真正执行，不是缓存命中），
所以**不需要**把工程链接到 ASCII 路径（`build-safe.ps1` 的 junction 方案已经不需要），
也**不需要** `-Dorg.gradle.native=false`。

中文路径真正容易踩的是 `android/local.properties`：Java properties 按 ISO-8859-1 读取，
`sdk.dir` 里的中文必须写成 `\uXXXX` 转义（`build-apk.ps1` 就是这么生成的），
直接写中文会被读成乱码，报 `SDK location not found`。

还有一个 Windows 专属的坑：`org.gradle.jvmargs` 里带 `-Dfile.encoding=UTF-8` 时，本机
Gradle 8.9 + Temurin 17 下守护进程的 `file.encoding` 属性仍会读回 `GBK`（但
`Charset.defaultCharset()` 是 UTF-8），实测没有影响编译。如果哪天出现
`ClassNotFoundException: ...SystemApplicationClassLoaderWorker`，那就是 Gradle 按 UTF-8 写 `@argfile`、
java 启动器按 GBK 读、中文路径变乱码导致的 —— 把这一个参数从 `org.gradle.jvmargs` 里删掉再编即可。

`build-apk.ps1` 构建成功后会顺手把这一包存一份到 `dist\Buffer-<APP_VERSION_NAME>.apk`，只保留最近 10 个，用于回归对比与回滚。注意 `dist\` 从 2.7.0 起才有归档，更早的版本没有留包。

> 仓库里**没有**提交 `gradle-wrapper.jar`（二进制不便审查，也避免版本漂移）。
> Android Studio 打开工程时会按 `gradle-wrapper.properties` 里的 8.9 自动下载；命令行则执行上面那条
> `gradle wrapper --gradle-version 8.9` 生成即可。

### release 签名

```bash
# 一次性生成（请务必备份 jks 与密码）
keytool -genkeypair -v -keystore buffer-release.jks -alias buffer \
  -keyalg RSA -keysize 2048 -validity 36500
cp android/keystore.properties.example android/keystore.properties   # 填入真实路径与密码
cd android && ./gradlew assembleRelease
```

`keystore.properties` 已在 `.gitignore` 中，不要提交。

## 多代覆盖升级（硬约束）

新一代 APK 必须能**直接覆盖安装**到旧版上，且数据完整。守住这四条即可：

1. **包名与签名永不更换**：`applicationId = "com.buffer.timemanager"`，release 始终用同一份 jks。
   debug 版带 `.debug` 后缀，可与正式版并存。
2. **versionCode 单调递增**：改 `android/version.properties` 里的 `APP_VERSION_CODE`，每次发版 +1。
3. **数据库只加迁移，不删表**：数据库名固定 `buffer.db`；`@Database(version = N)` 升级时在
   `data/BufferDatabase.kt` 的 `ALL_MIGRATIONS` 里补 `Migration(N-1, N)`。
   **禁止 `fallbackToDestructiveMigration()`**。新增列必须带默认值；字段只弃用不删除。
   `room.schemaLocation` 已开启，`android/app/schemas/` 下的 JSON 请随版本提交。
4. **备份文件向后兼容**：导出 JSON 带 `format: "buffer-backup"` 与 `schemaVersion`；
   导入更高版本的文件会被拒绝并提示升级；旧文件缺字段走默认值。

发版检查清单：

- [ ] `APP_VERSION_CODE` +1、`APP_VERSION_NAME` 更新
- [ ] 若有表结构变化：写了 Migration、提交了 schema JSON
- [ ] 在真机上用旧版数据覆盖安装验证一次（不要卸载）
- [ ] 导出一次备份、在旧版上导入验证一次

## 工程结构

```
android/app/src/main/java/com/buffer/timemanager/
├── BufferApp.kt                 Application + 手工依赖容器（db / settings / repository / scheduler）
├── MainActivity.kt              单 Activity，setContent { BufferTheme { BufferRoot(...) } }
├── data/                        实体、DAO、数据库、DataStore、备份编解码、Repository
├── domain/                      Clock（时间显示与水位算法）、FuzzyParser（"1 个月"→窗口）、Statistics
├── notify/                      AlarmManager 调度、通知、广播接收器、WorkManager 周期任务
└── ui/
    ├── BufferRoot.kt            底部四页 + 弹层状态机
    ├── theme/Theme.kt           配色、水位色标、字体、圆角
    ├── components/              Common（通用控件）、WaterLevelCard、ExactEventCard、TagChip
    ├── screens/                 Today / Records / Stats / Settings
    └── sheets/                  DialogShell、CalendarDialog、ExactEditor、FuzzyEditor、LogDialog
```

设计上刻意保持精简：**没有 Hilt、没有 Navigation-Compose、没有 ViewModel 层**。
状态收集在 `BufferRoot` 里用 `collectAsStateWithLifecycle`，页面是纯函数式 Composable。
这样工程小、编译快、覆盖安装时也没有额外初始化副作用。

## 已知情况（首编译可能要动的地方）

我是在一个**没有 JDK / Android SDK / Gradle、且无法访问 Maven 与 dl.google.com** 的环境里写的这份代码，
因此**没有真正执行过一次编译**。绝大部分 API 已对照稳定版本核对过（Compose BOM 2024.12.01、Room 2.6.1 等），
但首次 Sync 若报错，最可能是这几类：

- 个别 `material-icons-extended` 图标名不存在（换一个语义接近的即可）；
- 某个 Compose API 的 `@OptIn(ExperimentalMaterial3Api::class)` 缺失；
- `libs.versions.toml` 里声明但没用到的别名（如 navigation-compose）可以删掉。

这些都是机械修正，遇到把报错贴给我即可。

模拟器/真机首次运行时，如果通知没出现：检查「通知权限」与「精确闹钟」权限（Android 12+ 需手动允许，
设置页里有「去开」按钮）。

## 版本号规则

版本号形如 `V.1.X.x`（例：`1.1.0`），三位分别对应三种改动粒度：

| 段位 | 含义 | 触发条件 | 进位方式 |
| --- | --- | --- | --- |
| 第一段 `V` | 大版本 | 由用户（产品）指定 | 只增不改，通常伴随整体重构 |
| 第二段 `X` | 中等增量更新 | 功能成组上线、交互体系调整、弹窗/页面重做 | `X + 1`，第三段归零 |
| 第三段 `x` | 小更新 | UI 微调、文案修正、间距/圆角/动效参数调整 | `x + 1` |

当前版本 **4.0.2**（code 44）：浅色背景不再「用接近白的颜色当晕染」——12 档 wash 全部换成中等明度实色（如正午 `#EFD79F`、上午 `#ABCD9B`），alpha 仍走 `WASH_GAIN=1.35` 压到 0.27–0.34，叠在白底上才是看得见的水彩而不是「一片白」；深色 wash 一色未动。弹层打开时，`MainActivity` 根节点对「背景 + 内容」整层做 `Modifier.blur(26dp, Unbounded)`（仅 API 31+，`animateDpAsState(tween(180))` 过渡），`PaintBackdrop` 新增 `paused` 冻结 30fps 时钟、只保留最后一帧，模糊只算一次；API 31 以下没有模糊，改由 `DialogShell` 的 scrim 0.55 + frost 0.86 兜底。弹窗自身加厚：浅色 frost 0.66 / 深色 0.80、`tintAlpha` 0.16、scrim 0.34。排版顺手修两处：精确日程的开始/结束日期胶囊改两行（11sp 标签 + 15sp 日期 + 12sp 星期，不再把「周二」裁成「周」）；底部按钮区在 `navigationBarsPadding()` 之外再留 8dp，「取消」离内容 20dp。数据库与签名未改动。

上一版 **4.0.1**（code 42）：修「背景全白」——浅色 12 档底色整体加深并提高雾带数量/强度（每档至少 2 条、`bandAlpha ≥ 0.035`），`normalize()` 统一把 wash alpha ×1.35 压到 0.14–0.34、半径 ≥0.62；`Scaffold` 显式透明，`themes.xml` 的 `windowBackground` 从纸色改成透明（窗口层白底才是真凶）。

上一版 **4.0.0**（code 41）：背景从「一套图案换颜色」升级成**12 个时段各一套设计语言**——新增 `ui/theme/SkySpecs.kt` 的 `PaintSpec` 数据模型与 `lerpSpec`：每个时段独立定义底色渐变、1–4 块晕染（颜色/中心/半径/alpha 逐槽位按 id 配对）、0–5 条雾带（可 18° 倾斜）、0–2 条流线暗部、0–3 个涟漪源（间隔 4–9s）、0–26 颗星，light/dark 两套色值共用其余参数；过渡只在每两小时的最后 15 分钟用 `smoothstep(0.875, 1, f)` 交叉，任意一帧都是相邻两档的逐字段插值，绝不硬切。背景上移到 `MainActivity` 的 `setContent` 根节点（`Box { PaintBackdrop; Box(pointerInput) { BufferTheme { BufferRoot } } }`），`BufferTheme` 不再自己画背景，页面与 Scaffold 全透明；所有绘制在 1.24 倍 overscan 内完成，不做任何尺寸缓存。点击屏幕任意处会在点击点泛起一次性水纹。每帧最多 25 次绘制，星点按闪烁亮度分 3 桶各一次 `drawPoints`。数据库与签名未改动。

上一版 **3.9.7**（code 38）：换了个思路——颜色不再靠「把深色白化」，而是「淡色叠在白纸上」：`hueA` 直接用原色 `TimePalette.base(hour)`，`hueB` 改成色相 **+240°**（绿对粉、蓝对杏，饱和 ×0.75、明度 +0.10）且同样不白化，`hueC` 用 `lerp(White, base, 0.18)` 当奶油高光；白化的责任全部交给铺底（浅 `lerp(base, White, 0.92)`、深 `lerp(base, Black, 0.92)`）。8 块晕染仍是 0.16–0.24，纹理淡入 200→300ms，`hueB` 固定 +240° 不再留开关。深色模式只把 A/B 压黑 35%。数据库与签名未改动。

上一版 **3.9.6**（code 37）：颜色不再白成一张纸——三色白化系数从 0.86 压到 **0.52 / 0.58 / 0.78**（主色 / 对位色 / 奶油白），`hueB` 饱和度 ×0.70；铺底改 `lerp(base, White, 0.72)` / 深色 `lerp(base, Black, 0.86)`，veil 减到 4% 白 / 10% 黑；8 块晕染单块 alpha 提到 0.16–0.24、深斑 0.20。纸纹加一层 64×64 低频密度掩码（0.72–1.00，双线性环绕），直接乘进 512 位图的每像素 alpha，运行时不增加绘制；纸纹改 `produceState` + 后台线程烘焙，未就绪时只画铺底与晕染，就绪后 200ms 淡入，冷启动不白屏。数据库与签名未改动。

上一版 **3.9.5**（code 36）：背景再往前一步，做成**流场纸纹 + 三色晕染**的手绘水彩——纸纹是一张 512×512 无缝位图：角度场 `2.2sin(2πx/512+0.7)+1.8cos(2πy/512·2−0.9)+0.9sin(2π(x+y)/512)` 驱动 55,000 根圆头短笔（粗粒 15,000 + 细沙 40,000，55% 白 / 40% 黑 / 5% 环境色），再压 30 个沉积斑；配色改为三色（A=时辰色、B=色相 +150°/饱和 ×0.55/明度 +0.12、C=奶油白），各自压到 86% 白后画 8 块柔边晕染（3/3/2 分配）+ 4 个深斑；动态加四项：纸纹 110s 漂移与 38s 呼吸缩放、晕染 31–59s 漂移、两块 B 慢旋 ±8°、光斑 52s 绕椭圆、铺底 26s 明度呼吸；最后压 10% 白 / 14% 黑 veil 保文字对比度。仍然 30fps 节流、drawWithCache 缓存、纸纹每帧一次 drawRect。数据库与签名未改动。

当前版本 **3.9.4**（code 35）：背景回到**按时辰取色**并做成板绘涂抹质感——新增 `ui/theme/PaintBackdrop.kt`，从既有 `TimePalette` 的 12 段时辰色（每 2 小时一档）按分钟插值取 `base`，派生 `light/mid/deep/accent`（+62% 白 / +30% 白 / −35% 黑 / 色相 ±14°、饱和度 ×1.1）；铺底后再画 5 块 12 点 Catmull-Rom 闭合涂抹（锚点 16/20%、82/30%、18/78%、80/82%、50/62%，半径 30–38% 屏宽，漂移周期 26/34/41/29/47s，−18° 旋转 + X 拉伸 1.25）与 2 条 accent 长扫笔（64/84dp、19/27s、Overlay），最后平铺 256×256 纸纹噪点（随机 alpha 0–26 + 每 3px 纤维）。浅色涂抹强度 0.58、深色 0.35；30fps 节流 + `drawWithCache` 缓存 Path/Brush/噪点。首页、记录、统计、设置与专注层共用这一套，专注层强制深色并保留中心压暗。数据库与签名未改动。

当前版本 **3.9.3**（code 34）：修掉真机专注层顶部的浅色横条——Dialog 窗口自身补不透明 `ColorDrawable(#070A0C)`，加 `FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS` + `setDecorFitsSystemWindows(false)`，API 34 及以下把 statusBar/navigationBar 设透明；背景换成会呼吸的四色团（薄荷/淡紫/琥珀/珊瑚，各自预渲染成 256×256 的 radial bitmap，轨道 60/80/70/50dp，周期 38/46/52/32s，珊瑚在剩余 <20% 时 alpha 0.10→0.18），叠两条 30° 极光带（alpha 0.05，24s 漂移 ±40dp），中心 0.45 半径压 0.55 黑保证倒计时对比度；动画时钟 30fps 节流、只在 draw 阶段读，尘埃压到 0.08–0.12，控件浮出时背景再暗 15%。数据库与签名未改动。

上一版 **3.9.2**（code 33）：专注层改成**全屏 Dialog**（`usePlatformDefaultWidth = false` + `decorFitsSystemWindows = false`，窗口 MATCH_PARENT、dim 0、无窗口动画），底色 #070A0C 完全不透明，状态栏/导航栏/底栏区域全被盖住；专注时不再对页面做 30f 模糊。倒计时改为**逐字符动画**：`mm:ss` 拆成 5 个固定宽高的槽位，只有真正变化的那一位滑入滑出（90ms + 1 个字高），冒号静态；字号按 `min(环直径 × 0.34, 屏宽 × 0.26)` 收敛到 56–128sp，`lineHeight` 与字号一致并关 `includeFontPadding`，`59:59` 不再被裁。呼吸光 alpha 0.16–0.22、尘埃 0.10–0.18，底部控件改白 10% 玻璃胶囊白字。数据库与签名未改动。

上一版 **3.9.1**（code 32）：修掉真机崩溃 `Corner size in Px can't be negative(topStart = -0.2385)`——专注覆盖层进场圆角用欠阻尼弹簧从 32dp 收到 0，过冲成负值，`createOutline` 直接抛。圆角改 `tween(240, FastOutSlowInEasing)`，并在源头加 `Dp.safeCorner()`（`coerceAtLeast(0.dp)`）兜底；覆盖层首次进场补 `focus=enter` 面包屑。数据库与签名未改动。

上一版 **3.9.0**（code 31）：番茄钟页统一按钮体系——主操作 `PrimaryPillButton` 56dp 渐变胶囊（与弹窗主按钮同源）、结束 48dp 玻璃胶囊、重置改成 13sp 文字按钮并带确认；新增全屏专注模式：112sp 等宽倒计时 + 计时环 + 呼吸光 + 尘埃、点屏唤出暂停/结束/退出、常亮并隐藏状态栏，前台服务把真实倒计时顶到锁屏/通知栏（系统自绘 chronometer，API 24+），退出或进程被杀后靠 DataStore 的 `focus_end_at` 恢复；Tab 切换改为 0.98/8dp 的空间连续入场，列表错峰 24ms，卡片按压统一 0.97。数据库与签名未改动。

上一版 **3.8.0**（code 30）：水位变成独立的「紧迫度」旋钮——上下拖整张卡（176dp = 100%，手指向上 = 更急，1:1 跟手）只改紧迫度，不碰任何日期；松手吸附 1% 整数并记住（`manualProgress`），「跟随时间」一键回到时间推算值，改窗口天数会自动清掉手动值。水位颜色改成 5 段连续渐变（草绿 → 黄绿 → 琥珀 → 橙 → 珊瑚），拖动中显示「紧迫度 63% · 差不多了」。数据库 v2→v3 加 `fuzzy_events.manualProgress`；清空数据补上标签与番茄钟，备份也包含番茄钟。

上一版 **2.6.0**（code 28）：缓冲池四段提醒——窗口开、过半（0.60）、快到最后（0.85）、最后一天（当天 08:30 后），每小时扫一次、逐条去重（`notifiedStage`），只有「最后一天」响铃；点通知直达该事项详情。

上一版 **2.5.0**（code 27）：桌面小组件从 2x1 扩到 4x2 / 4x3——4x2 显示今天两条精确日程 + 一条最紧迫的模糊事项，4x3 再多给缓冲池 top3 与「打开 Buffer」；空态变成半透明大加号「记一件」。

上一版 **2.4.0**（code 26）：缓冲池详情里的水位可以上下拖动——手指向上水面变高（更急），窗口的「最晚日」随之提前/推后，松手即写入并清空提醒去重；Hero 首页去掉水位带、右下角新增「记一笔」加号，问候语放大到 18sp。首页工作态两栏改为同一套列构造（表头 30dp + 10dp 间距 + 104dp 卡），精确日程卡改上下结构（20sp 起 / 14sp 止）；顺手修掉「外观」三项点了没反应——主题设置现在真的流到 BufferTheme 与全部玻璃组件。外观其它未动，数据库与签名不改。

上一版 **2.3.0**（code 25）：新增四页新手教程（品牌 → 精确日程 → 缓冲池 → 完成回顾），首次启动自动播放、设置页可「再看一遍」；底下的首页只许看、不许点。数据库与签名未改动。

上一版 **2.2.0**（code 24）：首页改成 Hero / 工作态两态——Hero 大数字与工作态徽章共用同一个数字 morph，底部水位带可点完成，轻点进工作态、下拉或点日期回 Hero；全站删除解释性小字，空态统一为「线条 + 半透明图标」。数据库与签名未改动。

更早 **2.1.2**（code 23）：修复「日历 → 点某一天」弹窗的真机崩溃——`DayScheduleDialog` 内容里自带一层 `verticalScroll`，又套在 `BufferDialog` 已经可滚的内容区里，同向嵌套时内层被外层以 Infinity 的 maxHeight 测量，Compose 抛 `IllegalStateException`。现在全弹窗只保留 `BufferDialog` 这一处有界滚动容器（`heightIn(max = 78% 屏高, ≤ 640dp)`），内层滚动已删除；其余弹窗外观、数据库与签名均未改动。

上一版 **2.1.1**（code 22）：新增 2x1 桌面小组件「Buffer 今日」——只读今日剩余的第一条未完成日程，显示时间、标题与倒计时，点一下直达编辑弹窗。数据库与签名均未改动。

再上一版 **2.1.0**（code 21）：新增「专注」番茄钟 tab（阶段机 + 圆环计时 + 今日战绩），数据库 v1→v2 加 `pomodoro_sessions` 表。

对应的 `APP_VERSION_CODE`（Android 只认这个整数）必须**严格单调递增**，否则覆盖安装会被拒绝。
规则是：每次 `APP_VERSION_NAME` 变化时 `APP_VERSION_CODE` 至少 +1；中等更新建议 +1，大版本可跳到整百（100、200…）。

**签名约定：每个版本只增不改签名。** 同一份 keystore 一路签到底，旧版本永远能被新版本覆盖安装，
桌面图标位置、`sharedUserId`、数据库路径都保持不变；只有在用户主动卸载时才会丢数据，
所以升级前建议先「导出备份」。

## 许可证

本项目采用 [PolyForm Noncommercial 1.0.0](LICENSE) 许可证：**允许个人、学习、研究等非商业用途，禁止任何商业性使用**；如需商业授权请联系作者。中文说明见 [LICENSING.zh-CN.md](LICENSING.zh-CN.md)。
