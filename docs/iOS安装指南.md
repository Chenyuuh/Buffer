# iOS 版安装指南（没有 Mac 也能装）

这条路不需要 Mac、不需要 99 美元的开发者账号，用的是 GitHub 的免费 macOS 机器编译 + 你自己的 Apple ID 免费签名。

**代价先讲清楚**：免费签名的 App **7 天后会失效**，打不开。到期后重新签一次就恢复，**数据不丢**（App 被覆盖安装，沙盒保留）。想彻底免掉这事只有两条路：$99/年开发者账号（1 年有效）或等我有 Mac。

---

## 一、把代码传到 GitHub

1. 注册/登录 [github.com](https://github.com)，点右上角 **+ → New repository**，名字填 `buffer`，选 **Private**，不用勾任何初始化选项，Create。
2. 在你电脑上打开命令行（Win 键 → 输入 `powershell` → 回车），逐行执行（把 `<你的用户名>` 换成实际的）：

```powershell
cd "D:\DSH本地工作区\时间管理软件"
git init
git add .
git commit -m "Buffer ios + android"
git branch -M main
git remote add origin https://github.com/<你的用户名>/buffer.git
git push -u origin main
```

> 工作区里已经有 `android/`、`ios/`、`docs/`、`prototype/` 等目录，一起推上去没问题。`android/devtools/`、`.buildhome/`、`.tmp/`、`.gradle-home/` 体积很大，**在第一次 `git add .` 之前**先建一个 `.gitignore`（我放在仓库根目录了，直接生效）。如果发现推送特别慢，就是这些目录被加进去了，执行 `git rm -r --cached android/devtools` 再提交。

## 二、让 GitHub 编译

1. 打开仓库页面的 **Actions** 标签。
2. 左边选 **Build iOS IPA**，右边点 **Run workflow → Run workflow**。
3. 等约 5–10 分钟（第一次要装 XcodeGen、编译整个工程）。跑完那一行会出现绿色对勾。
4. 点进这次运行，页面底部 **Artifacts** 里下载 `Buffer-unsigned-ipa`，解压得到 `Buffer-unsigned.ipa`。

> 如果失败：点开红色那一步看日志，把 `error:` 开头的几行发我，我改。

## 三、装到 iPhone

1. 电脑上装 **Sideloadly**：<https://sideloadly.io/>（Windows 版，装完打开）。
2. iPhone 用数据线连电脑，手机上点「信任此电脑」。
3. Sideloadly 界面：
   - **IPA**：选刚下载的 `Buffer-unsigned.ipa`
   - **Apple ID**：填你的 Apple ID 邮箱（免费账号即可；密码会被用来生成签名证书，Sideloadly 本地处理，也可以用 App 专用密码）
   - 点 **Start**，中途可能要求输入密码和验证码。
4. 装完第一次打开会提示「不受信任的开发者」：
   **设置 → 通用 → VPN与设备管理 → 开发者App → 你的 Apple ID → 信任**。
5. 回到桌面，Buffer 就能打开了。

## 四、7 天到期怎么办

到期后点 App 会闪退。把 iPhone 再连电脑，Sideloadly 里重新选同一个 ipa、点 Start **覆盖安装**即可，**所有数据都还在**。想少折腾就每周固定重签一次。

## 五、把安卓的数据搬过来

1. 安卓端：**设置 → 数据 → 导出备份**，会生成 `buffer-backup-*.json`（通过微信/QQ/数据线传到电脑或 iCloud Drive）。
2. iPhone 上把这份 json 存到「文件」App（比如 iCloud Drive 或「我的 iPhone」）。
3. iOS 版：**设置 → 数据 → 从备份恢复 → 选择文件**，选中那份 json。
4. 会提示导入结果（标签 / 日程 / 缓冲 / 记录 / 随手记 / 番茄各多少条）。**导入是覆盖式的**，会清空现有数据后写入。

## 六、常见问题

| 现象 | 原因 / 处理 |
|---|---|
| Actions 里 `xcodegen: command not found` | 工作流里已有 `brew install xcodegen` 这一步，若仍报错说明缓存异常，重新 Run 一次 |
| 编译报 `No such module 'SwiftData'` | 部署版本被改低了；`project.yml` 里必须是 `iOS: "17.0"` |
| Sideloadly 报 `Unable to verify` | Apple ID 开了两步验证，改用 App 专用密码（appleid.apple.com → 登录与安全 → App 专用密码） |
| 装完图标是白的 / 没有图标 | `Assets.xcassets` 缺图，先跑起来不影响使用，图标我后面补 |
| 打开就闪退 | 大概率是签名没通过；先在「VPN与设备管理」里信任，再不行重签 |
| 通知不来 | 首次启动要允许通知权限；免费签名重启手机后可能需要重新信任 |
