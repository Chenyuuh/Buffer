# iOS 版：从这台 Windows 到 iPhone 上的完整流程

安卓版的代码和这个 iOS 版**共用同一份数据格式**（`buffer-backup` JSON），可以从安卓导出、到 iOS 恢复。

整条链路是这样的：

```
Windows（改代码） → GitHub 仓库 → GitHub Actions（macOS 机器编译）→ 下载 unsigned IPA
       → Windows 上用 Sideloadly + 免费 Apple ID 签名 → 装进 iPhone
```

免费的 Apple ID 签出来的证书**7 天过期**，到期后重签一次就行。重签覆盖安装，**数据不会丢**。

---

## 一、把仓库推到 GitHub

在 `D:\DSH本地工作区\时间管理软件\` 打开 PowerShell：

```powershell
git init
git add .
git commit -m "Buffer: android + ios + docs"
git branch -M main
```

然后在 GitHub 上新建一个**私有**仓库（不要公开，里面有你自己的作息数据样例和截图），假设叫 `buffer`：

```powershell
git remote add origin https://github.com/<你的用户名>/buffer.git
git push -u origin main
```

> 私有仓库同样能用免费 Actions（每月 2000 分钟）。一次 iOS 构建大约 3–6 分钟。

---

## 二、等 Actions 出 IPA

推上去之后，打开仓库的 **Actions → Build iOS**：

1. 它会先 `brew install xcodegen`，再用 `ios/project.yml` 生成 `Buffer.xcodeproj`；
2. `xcodebuild` 用 `CODE_SIGNING_ALLOWED=NO` 编译（**不需要任何证书、不需要 Apple ID**）；
3. 把 `.app` 塞进 `Payload/` 打成 `Buffer-unsigned.ipa`；
4. 页面上会出现 artifact：**Buffer-unsigned-ipa**，下载即可。

如果失败，还额外有 `build-log` artifact，里面是完整的 `xcodebuild` 输出——把最后 100 行发我，我照着修。

---

## 三、签名并装进 iPhone

1. Windows 上装 [Sideloadly](https://sideloadly.io/)（免费，替代 AltStore 的一条龙方案）；
2. iPhone 用数据线连电脑，Sideloadly 会自动识别；
3. 把下载的 `Buffer-unsigned.ipa` 拖进 Sideloadly；
4. Apple ID 填你的真实账号（**只是拿去和 Apple 服务器换一张开发证书，不走任何第三方**），密码那栏填 **App 专用密码**（Apple ID 页面 → 登录与安全 → App 专用密码）；
5. 点 Start，等它签名 + 安装。

装完第一次打开会提示「未受信任的开发者」：

> 设置 → 通用 → VPN 与设备管理 → 开发者应用 → 选你的 Apple ID → 信任

---

## 四、7 天到期怎么办

到期后 App 打不开（闪退）。**不要删 App**（删了数据就没了），直接：

1. 重新跑一次 Actions 拿最新 IPA（或直接用上次那个）；
2. Sideloadly 再签一次、装一次——**覆盖安装，数据保留**。

想省事就买 Apple 开发者账号（688 元/年），证书一年有效，还能用 TestFlight 发给别人测。

---

## 五、数据怎么从安卓搬过来

1. 安卓版：设置 → 数据 → **导出备份**，得到 `buffer-backup-*.json`（用微信/QQ/数据线传到电脑再传到 iPhone 的「文件」App 都行）；
2. iOS 版：设置 → 数据 → **从备份恢复** → 选那个 json；
3. 导入是**覆盖式**的：会先清空当前数据再写入，导入前建议先导出一份 iOS 现有数据。

`tags / exactEvents / fuzzyEvents / activityLogs / todos / pomodoroSessions` 六张表、字段名和类型两端完全一致，包括 `manualProgress` 这种用于手动拖水位的字段。

---

## 六、改代码之后

```powershell
git add .
git commit -m "改了什么"
git push
```

Actions 会自动重跑。手机上再走一遍「下载 IPA → Sideloadly 覆盖安装」即可。

---

## 附：本机没有 Mac 时，哪些事做不了

- **不能**在 Windows 上跑 iOS 模拟器或 `xcodebuild`；
- **不能**用 Xcode 的 SwiftUI 预览；
- 所以 iOS 端的界面验收只能靠「装到手机上肉眼看」——这也是我每次交付安卓版都坚持给 APK 的原因。

如果哪天有 Mac 了，`ios/` 目录直接 `xcodegen generate && open Buffer.xcodeproj` 就能跑，不用改任何配置。
