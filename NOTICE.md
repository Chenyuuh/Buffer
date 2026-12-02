# 第三方组件与许可

Buffer（缓冲）自身采用 [PolyForm Noncommercial 1.0.0](LICENSE) 许可证：允许个人、学习、研究等非商业用途，禁止任何商业性使用；商业授权请与作者联系，中文说明见 [LICENSING.zh-CN.md](LICENSING.zh-CN.md)。它构建在大量优秀的开源项目之上，以下为主要依赖及其许可证（版本以 `android/gradle/libs.versions.toml` 与 `ios/project.yml` 为准）。

## Android

| 组件 | 用途 | 许可证 |
|---|---|---|
| Kotlin / Kotlin Coroutines | 语言与协程 | Apache-2.0 |
| Jetpack Compose（UI / Material3 / Animation / Foundation） | 界面与动效 | Apache-2.0 |
| AndroidX Core / Lifecycle / Activity / Navigation | 基础框架 | Apache-2.0 |
| Room | 本地数据库 | Apache-2.0 |
| DataStore Preferences | 设置持久化 | Apache-2.0 |
| WorkManager | 后台检查与提醒 | Apache-2.0 |
| Glance（AppWidget） | 桌面小组件 | Apache-2.0 |
| 标准库 `org.json` | 备份文件与更新清单解析 | 随 Android 平台分发 |

## iOS

| 组件 | 用途 | 许可证 |
|---|---|---|
| SwiftUI / SwiftData / Foundation | 界面与本地持久化 | Apple 平台 SDK（随 Xcode 分发） |
| Combine | 计时器与状态流 | Apple 平台 SDK |
| XcodeGen | 由 `project.yml` 生成 Xcode 工程（仅构建期） | MIT |

## 构建与工具链（不随应用分发）

- Gradle（Apache-2.0）、Android Gradle Plugin（Apache-2.0）
- Temurin JDK 17（GPLv2 + Classpath Exception）
- Android SDK / Build-Tools（Android SDK 许可）
- GitHub Actions（构建期 CI）

## 说明

- 上述列表用于**致谢与合规提示**，不构成法律意见；若你分发修改版，请自行核对每个依赖的许可证原文（尤其是附加条款、署名要求）。
- Apple 的 SDK 与系统框架受 Apple 开发者协议约束，本项目对其无任何主张。
- 本项目图标与「Buffer」「缓冲」名称的使用规则见 `DISCLAIMER.md` 第六条。

*最后更新：2026-12-01*
