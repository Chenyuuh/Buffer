# 在本文件夹里安装 JDK 17 + Android SDK

> 参考流程：<https://blog.csdn.net/dally2/article/details/142790150>（CSDN《Android 开发环境搭建》，JDK + Android SDK + 环境变量 + adb 验证）
> 本仓库把它自动化并**全部装进本文件夹的 `devtools\`**，不污染系统目录。

---

## 0. 先说清楚一件事

这次我没法直接替你执行安装：当前会话里我只剩下「读写文件」的能力，没有命令行、也没有网络下载能力，所以**我不能运行安装程序、不能下载 zip、不能验证结果**。

所以我做的是：把博客里的每一步写成**可一键运行的脚本**，你双击运行，它自己下载、解压、配置环境变量、生成 `gradlew`，最后打印体检结果。全程不需要你手动点安装向导。

---

## 1. 一键安装（推荐）

双击仓库根目录的：

```
一键安装环境.bat
```

或者等价地双击 `tools\install-dev-env.bat`。

它做的事（约 10–20 分钟，取决于网速，需要约 **6 GB** 磁盘）：

| 步骤 | 内容 | 安装到 |
|---|---|---|
| 1 | **Temurin JDK 17**（LTS，AGP 8.7 官方要求的版本） | `devtools\jdk-17` |
| 2 | **Android command-line tools**（Google 官方 `commandlinetools-win` 包） | `devtools\android-sdk\cmdline-tools\latest` |
| 3 | `sdkmanager` 自动接受 license，安装 `platform-tools`、`platforms;android-35`、`build-tools;35.0.0` | `devtools\android-sdk` |
| 4 | 写 `android\local.properties`（`sdk.dir`）、给 `android\gradle.properties` 追加 `org.gradle.java.home`、生成 `android\gradlew` + `gradlew.bat` + `gradle\wrapper\gradle-wrapper.jar` | `android\` |
| 5 | 设置用户级环境变量 `JAVA_HOME` / `ANDROID_HOME` / `ANDROID_SDK_ROOT`，并往用户 `Path` 里加 `jdk-17\bin`、`platform-tools`、`cmdline-tools\latest\bin` | 用户环境变量 |

下载的 zip 缓存在 `devtools\downloads\`，重跑脚本会跳过已完成的部分（断网重试也安全）。
下载时会显示实时进度（百分比 / 已下载 MB / 速度），一个包 100~200 MB，1 分钟到 10 分钟不等。

镜像策略（脚本自动按顺序尝试）：

- **JDK**：清华大学 TUNA 的 Adoptium 镜像（会动态读取目录，取最新的 17.x 包）→ 备用直链 → Adoptium 官方 API
- **Android 命令行工具**：`dl.google.com` 的两个官方包名；
- **Gradle**：`services.gradle.org` → `downloads.gradle.org`

全部失败时脚本会打印**确切的目标路径**，你把文件用浏览器下好、按那个名字放进去、再跑一次即可。

装完它会打印一份体检：

```
  Current state
    JDK 17            : yes  (...\devtools\jdk-17)
    cmdline-tools     : yes  (...\devtools\android-sdk)
    platform-tools    : yes
    platforms;35      : yes
    build-tools;35.0.0: yes
    android\gradlew   : yes
    java -version     : openjdk version "17.0.x" ...
    adb version       : Android Debug Bridge version 1.0.41
```

随时可以单独体检：双击 `tools\check-env.bat`。

### 常用参数

```powershell
# 装到纯英文路径（如果中文路径导致某些工具异常）
powershell -NoProfile -ExecutionPolicy Bypass -File tools\install-dev-env.ps1 -InstallRoot "D:\android-env"

# 只装工具、不改用户环境变量（想手动配 PATH 时）
... -SkipUserEnv

# 不生成 gradlew（打算只用 Android Studio 构建）
... -SkipGradleWrapper

# 只体检
... -Verify
```

---

## 2. 和博客里的步骤怎么对应

博客写的是 2017 年前后的手工流程，有些步骤现在已经不适用了，对照表如下：

| 博客步骤 | 现在怎么做 | 说明 |
|---|---|---|
| 安装 JDK 1.8，配 `JAVA_HOME` | 脚本装 **JDK 17**，并设置 `JAVA_HOME` | AGP 8.7.3 要求 JDK **17**；用 8 会直接构建失败。JDK 17 向下兼容，老项目也能用 |
| 从 AndroidDevTools 下载 GUI 版 SDK 安装器，勾选 tools + Android 10 + Extras | 下载 **command-line tools**，用 `sdkmanager` 命令行装包 | Google 已停发 GUI 安装器；命令行可脚本化、可复现、不需要点 27 个勾 |
| 新建 `ANDROID_HOME`，Path 加 `%ANDROID_HOME%\tools` 和 `platform-tools` | 脚本设置 `ANDROID_HOME`+`ANDROID_SDK_ROOT`，Path 加 `platform-tools` 和 `cmdline-tools\latest\bin` | 新版 SDK 里没有 `tools\` 目录，被 `cmdline-tools` 取代 |
| `adb version` 验证 | 脚本自动跑 `java -version` / `adb version` / `sdkmanager --version` | — |
| —— | 额外生成 `local.properties` 与 `gradlew` | 让 Android Studio 和命令行都能直接构建 |

镜像站仍然有用（下载慢或连不上 Google 时）：<https://www.androiddevtools.cn/>

---

## 3. 手动安装（想自己一步步来）

如果你更想照博客亲手点一遍，按这个顺序：

1. **JDK 17**：装 Temurin 17（<https://adoptium.net/temurin/releases/?version=17>），装完确认
   ```bat
   "%JAVA_HOME%\bin\java.exe" -version
   ```
   并在「系统属性 → 环境变量」里加 `JAVA_HOME`。

2. **Android SDK 命令行工具**：下载 `commandlinetools-win-*.zip`
   （<https://developer.android.com/studio#command-line-tools-only> 或上面的镜像），解压成：
   ```
   D:\somewhere\android-sdk\cmdline-tools\latest\bin\sdkmanager.bat
   ```
   注意：zip 里的顶层目录 `cmdline-tools` 需要重命名/移动到 `latest` 下，否则 `sdkmanager` 会报 "Could not determine SDK root"。

3. **装包**：
   ```bat
   set ANDROID_HOME=D:\somewhere\android-sdk
   set JAVA_HOME=D:\somewhere\jdk-17
   "%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root=%ANDROID_HOME% --licenses
   "%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root=%ANDROID_HOME% "platform-tools" "platforms;android-35" "build-tools;35.0.0"
   ```

4. **环境变量**：`ANDROID_HOME`、`ANDROID_SDK_ROOT`，Path 追加
   `%ANDROID_HOME%\platform-tools` 与 `%ANDROID_HOME%\cmdline-tools\latest\bin`。

5. **项目指向 SDK**：在 `android\local.properties` 写一行（注意反斜杠要双写）
   ```properties
   sdk.dir=D:\\somewhere\\android-sdk
   ```
   并在 `android\gradle.properties` 加一行 `org.gradle.java.home=D:/somewhere/jdk-17`（正斜杠即可）。

6. **验证**：
   ```bat
   adb version
   cd android
   gradlew.bat --version
   ```

---

## 4. 编译这个 App

```bat
cd android
gradlew.bat assembleDebug
```

产物：`android\app\build\outputs\apk\debug\app-debug.apk`

装到手机（先开 USB 调试）：

```bat
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

`-r` 表示覆盖安装、保留数据——这正是本工程要求的升级方式（详见 `README.md` 与 `docs\设计说明.md` 的「覆盖升级」章节）。

打正式包（需要自己的签名，一次性）：

```bat
keytool -genkeypair -v -keystore buffer-release.jks -alias buffer ^
        -keyalg RSA -keysize 2048 -validity 36500
copy keystore.properties.example keystore.properties
```

然后 `gradlew.bat assembleRelease`。**`buffer-release.jks` 和密码必须长期保存**：以后每一代 APK 都要用同一把钥匙签名，否则无法覆盖安装。

也可以直接用 Android Studio 打开 `android\` 文件夹（SDK Location 指向 `devtools\android-sdk` 即可），它会复用同一套环境。

---

## 5. 常见问题

**下载卡住 / 报 TLS 或 403**
先换网络（或连手机热点）再跑一次。脚本已内置镜像回退；实在不行就手动下载，按这些**固定文件名**放进 `devtools\downloads\`，再跑脚本（会直接复用缓存）：

| 文件 | 放进去的名字 | 来源 |
|---|---|---|
| JDK 17 | `OpenJDK17U-jdk_x64_windows_hotspot.zip` | <https://mirrors.tuna.tsinghua.edu.cn/Adoptium/17/jdk/x64/windows/> 里最新的 `.zip` |
| 命令行工具 | `commandlinetools-win-latest.zip` | <https://developer.android.com/studio#command-line-tools-only> |
| Gradle | `gradle-8.9-bin.zip` | <https://services.gradle.org/distributions/> |

**窗口里出现一堆 `'xxx' is not recognized as an internal or external command`**
那是 `.bat` 外壳在中文系统上的老毛病（批处理被按 GBK 解析），**不影响安装本身**——只要后面出现绿色的 `Buffer - local Android dev environment` 就说明真正的安装脚本已经跑起来了。新版的 `.bat` 已改成纯 ASCII，不再出现这些噪音。如果嫌吵，也可以完全绕开 `.bat`，直接在 cmd 里运行：

```bat
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\DSH本地工作区\时间管理软件\tools\install-dev-env.ps1"
```

**`sdkmanager` 报 `Failed to download any source lists` / `Failed to find package 'platform-tools'`**
这表示 sdkmanager 连不上 Google 的包清单（`repository2-3.xml`）。最常见的成因不是没网，而是**机器只能通过系统代理上网**：脚本里下载 zip 用的 .NET 会自动读取 Windows 代理设置，而 Java（sdkmanager 跑在 JVM 里）默认不读——于是「zip 能下、清单下不了」。

脚本现在的重试顺序：

1. 直连 `sdkmanager`
2. 加 `-Djava.net.useSystemProxies=true`（让 JVM 使用 Windows 代理）
3. 用脚本自动检测到的系统代理（`--proxy=http --proxy_host=… --proxy_port=…`）
4. **直接下载 Google 官方 zip 解包安装**（和 sdkmanager 装的是同一批文件，只是绕开 sdkmanager）

手动指定代理端口：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\install-dev-env.ps1 -ProxyHost 127.0.0.1 -ProxyPort 7890
```

**`sdkmanager` 报 `JAVA_HOME is not set`**
说明它是被单独调用的。脚本运行时会临时设置 `JAVA_HOME`，所以只在手动敲命令时需要自己设。

**license 一直 wait 输入**
`--licenses` 会连续问很多次，手动时按 `y` 回车直到结束；脚本已自动喂 60 个 `y`。

**路径里有中文（本目录就是「时间管理软件」）会影响吗？**
绝大多数情况没问题。若 Gradle/NDK 报诡异错误，用 `-InstallRoot "D:\android-env"` 把工具装到纯英文路径，项目本身留在中文目录也可以（`local.properties` 会自动指向新位置）。

**能不能只装 JDK、不装 SDK？**
可以，跑 `install-dev-env.ps1` 中途 Ctrl+C，或手动只做第 1 步。但这样无法编译 APK。

**怎么卸载干净？**
删掉整个 `devtools\` 文件夹，再到「环境变量」里删掉 `JAVA_HOME`、`ANDROID_HOME`、`ANDROID_SDK_ROOT` 以及 Path 里那三条（这一步用系统设置界面点几下即可）。`android\local.properties` 也一并删掉（它本来就不该进版本库）。

**磁盘占用**
JDK ≈ 320 MB，SDK（platform-tools + android-35 + build-tools）≈ 1.6 GB，Gradle 发行包 ≈ 130 MB，下载缓存 ≈ 700 MB。合计约 **2.8 GB**（之前说的 6 GB 是留给 Gradle 缓存和构建产物的余量）。

---

## 6. 相关文件

| 路径 | 作用 |
|---|---|
| `一键安装环境.bat` | 根目录一键入口 |
| `tools\install-dev-env.ps1` | 安装脚本本体（PowerShell 5.1，可重复运行） |
| `tools\install-dev-env.bat` | 双击入口（带暂停与结果提示） |
| `tools\check-env.bat` | 只体检，不安装 |
| `android\version.properties` | 版本号（每次发版 +1） |
| `android\keystore.properties.example` | 签名配置模板 |
