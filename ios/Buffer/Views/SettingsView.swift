import SwiftUI
import SwiftData
import UniformTypeIdentifiers
import UserNotifications

/// 备份文件包装（导出用）
struct BackupDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    var data: Data

    init(data: Data) { self.data = data }

    init(configuration: ReadConfiguration) throws {
        data = configuration.file.regularFileContents ?? Data()
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}

struct SettingsView: View {
    @ObservedObject var settings: AppSettings
    var onNotificationPermissionChange: () -> Void
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.modelContext) private var context

    @Query private var tags: [Tag]
    @Query private var fuzzies: [FuzzyEvent]
    @Query private var logs: [ActivityLog]
    @Query private var todos: [TodoItem]

    @State private var document: BackupDocument?
    @State private var showExporter = false
    @State private var showImporter = false
    @State private var showClearConfirm = false
    @State private var message: String?
    @State private var notificationStatus: UNAuthorizationStatus = .authorized
    @State private var showCleanConfirm = false

    private var appVersion: String {
        (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? "1.0.0"
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("设置")
                    .font(.system(size: 34, weight: .heavy))
                    .foregroundStyle(Brand.ink)

                appearanceGroup
                if notificationStatus == .notDetermined || notificationStatus == .denied { notifyBanner }
                reminderGroup
                dataGroup
                aboutGroup
            }
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .padding(.bottom, 96)
        }
        .scrollIndicators(.hidden)
        .task(id: scenePhase) {
            if scenePhase == .active { notificationStatus = await ReminderService.shared.authorizationStatus() }
        }
        .fileExporter(
            isPresented: $showExporter,
            document: document,
            contentType: .json,
            defaultFilename: defaultFileName
        ) { result in
            switch result {
            case .success: message = "已导出备份"
            case .failure(let error): message = "导出失败：\(error.localizedDescription)"
            }
        }
        .fileImporter(isPresented: $showImporter, allowedContentTypes: [.json]) { result in
            handleImport(result)
        }
        .alert("完成", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("好", role: .cancel) { message = nil }
        } message: {
            Text(message ?? "")
        }
        .confirmationDialog("合并重复记录？", isPresented: $showCleanConfirm, titleVisibility: .visible) {
            Button("合并") { cleanDuplicates() }
            Button("取消", role: .cancel) {}
        } message: {
            Text("同一分钟、同一内容、绑定同一条日程的记录会合成一条，保留最早的时间。")
        }
        .confirmationDialog("确定清空全部数据？", isPresented: $showClearConfirm, titleVisibility: .visible) {
            Button("清空", role: .destructive) { clearAll() }
            Button("取消", role: .cancel) {}
        } message: {
            Text("日程、缓冲池、记录、待办都会删除，无法撤销。建议先导出一份备份。")
        }
    }

    // MARK: 外观

    private var appearanceGroup: some View {
        InsetGroup(title: "外观") {
            VStack(alignment: .leading, spacing: 10) {
                Text("主题")
                    .font(.system(size: 15))
                    .foregroundStyle(Brand.ink.opacity(0.85))
                FlowLayout(spacing: 8, lineSpacing: 8) {
                    ForEach(ThemeMode.allCases, id: \.self) { mode in
                        PillButton(title: mode.label, selected: settings.themeMode == mode) {
                            withAnimation(Motion.base) { settings.themeMode = mode }
                        }
                    }
                }
            }
            .padding(.vertical, 10)
        }
    }

    private var notifyBanner: some View {
        GlassCard(corner: 22) {
            HStack(spacing: 10) {
                Image(systemName: "bell.slash")
                    .foregroundStyle(Brand.amber)
                Text("系统通知权限没开，下面的提醒开关不会生效")
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.ink.opacity(0.66))
                Spacer(minLength: 0)
                Button("去开") {
                    if notificationStatus == .notDetermined {
                        Task {
                            _ = await ReminderService.shared.requestAuthorization()
                            notificationStatus = await ReminderService.shared.authorizationStatus()
                            onNotificationPermissionChange()
                        }
                    } else if let url = URL(string: UIApplication.openSettingsURLString) {
                        UIApplication.shared.open(url)
                    }
                }
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(Brand.green)
            }
            .padding(14)
        }
    }

    // MARK: 提醒

    private var reminderGroup: some View {
        InsetGroup(title: "提醒") {
            toggleRow("精确日程提醒", detail: "到点前按你设置的时间提醒一次", isOn: $settings.remindersEnabled)
            settingDivider
            toggleRow("缓冲节点提醒", detail: "窗口过半、快结束时各提醒一次", isOn: $settings.fuzzyNotifyEnabled)
            settingDivider
            toggleRow("每天 8:30 一句话摘要", detail: "今天有什么、哪件快到期，两行看完", isOn: $settings.dailyDigestEnabled)
            settingDivider
            toggleRow("每周从周一算起", detail: "影响统计里的周划分", isOn: $settings.weekStartMonday)
        }
    }

    /// 组内分隔线：左缩进 18pt（对齐安卓 HorizontalDivider + 18dp start padding）
    private var settingDivider: some View {
        Rectangle()
            .fill(Brand.ink.opacity(0.07))
            .frame(height: 1)
            .padding(.leading, 18)
    }

    private func toggleRow(_ title: String, detail: String, isOn: Binding<Bool>) -> some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 15))
                    .foregroundStyle(Brand.ink.opacity(0.88))
                Text(detail)
                    .font(.system(size: 11))
                    .foregroundStyle(Brand.ink.opacity(0.45))
            }
            Spacer(minLength: 0)
            Toggle("", isOn: isOn)
                .labelsHidden()
                .tint(Brand.green)
        }
        .padding(.vertical, 9)
    }

    // MARK: 数据

    private var dataGroup: some View {
        InsetGroup(title: "数据") {
            Text("数据只存在这台手机上，没有账号、没有服务器。换手机就导出一份 JSON。")
                .font(.system(size: 11))
                .foregroundStyle(Brand.ink.opacity(0.45))
                .padding(.vertical, 8)

            rowButton(icon: "square.and.arrow.down", tint: Brand.green, title: "导出备份", detail: "生成 buffer-backup 格式的 JSON") {
                exportBackup()
            }
            settingDivider
            rowButton(icon: "square.and.arrow.up", tint: Brand.blue, title: "从备份恢复", detail: "会用备份内容替换当前所有数据") {
                showImporter = true
            }
            settingDivider
            rowButton(icon: "arrow.triangle.merge", tint: Brand.amber, title: "整理记录", detail: "合并同一分钟内的重复记录") {
                showCleanConfirm = true
            }
            settingDivider
            rowButton(icon: "trash", tint: Color(hex: 0xC0482F), title: "清空所有数据", detail: "日程、缓冲池、记录、待办全部删除，不可恢复") {
                showClearConfirm = true
            }
        }
    }

    private func cleanDuplicates() {
        let logs = (try? context.fetch(FetchDescriptor<ActivityLog>())) ?? []
        var seen: [String: ActivityLog] = [:]
        var removed = 0
        for log in logs.sorted(by: { $0.occurredAt < $1.occurredAt }) {
            let minute = Int(log.occurredAt.timeIntervalSince1970 / 60)
            let key = "\(log.content)|\(log.exactEventID?.uuidString ?? "-")|\(minute)"
            if let keep = seen[key] {
                if keep.tagID == nil { keep.tagID = log.tagID }
                if keep.note.isEmpty { keep.note = log.note }
                keep.durationMinutes = max(keep.durationMinutes, log.durationMinutes)
                context.delete(log)
                removed += 1
            } else {
                seen[key] = log
            }
        }
        try? context.save()
        Haptics.medium()
        message = removed > 0 ? "合并了 \(removed) 条重复记录" : "记录很干净，没有要整理的"
    }

    private func rowButton(icon: String, tint: Color, title: String, detail: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(tint)
                    .frame(width: 24)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 15))
                        .foregroundStyle(Brand.ink.opacity(0.88))
                    Text(detail)
                        .font(.system(size: 11))
                        .foregroundStyle(Brand.ink.opacity(0.45))
                        .lineLimit(2)
                }
                Spacer(minLength: 0)
            }
            .padding(.vertical, 9)
        }
        .buttonStyle(PressableStyle(scale: 0.99))
    }

    // MARK: 关于

    private var aboutGroup: some View {
        InsetGroup(title: "关于 Buffer") {
            VStack(alignment: .leading, spacing: 4) {
                Text("Buffer · v\(appVersion)")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(Brand.ink.opacity(0.85))
                Text("精确 + 模糊双轨的时间管理：准点的事精确，不必准点的事留出窗口。数据只在本机。")
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.inkSoft.opacity(0.75))
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.vertical, 8)

            settingDivider
            rowButton(icon: "checkmark.seal", tint: Brand.blue, title: "隐私说明", detail: "没有账号，没有服务器") {
                message = "Buffer 的全部数据都存在这台手机上。备份由你自己导出；没有账号，也不会上传任何内容。使用情况只用于本机的生活小票（安卓版）。"
            }
            settingDivider
            rowButton(icon: "doc.text", tint: Brand.ink.opacity(0.6), title: "开源许可", detail: "PolyForm Noncommercial 1.0.0") {
                message = "Buffer 使用 PolyForm Noncommercial 1.0.0，禁止商用。界面基于 SwiftUI；安卓版使用 Jetpack Compose、Room、Glance、Kotlin（Apache 2.0），玻璃规范参考 glisse（MIT）。"
            }
            settingDivider
            rowButton(icon: "arrow.up.right.square", tint: Brand.greenDeep, title: "检查更新", detail: "打开 GitHub Releases") {
                if let url = URL(string: "https://github.com/Chenyuuh/Buffer/releases") {
                    UIApplication.shared.open(url)
                }
            }
        }
    }

    private var defaultFileName: String {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyyMMdd-HHmm"
        return "buffer-backup-\(formatter.string(from: Date()))"
    }

    // MARK: 动作

    private func exportBackup() {
        do {
            let data = try BackupService.export(context: context, appVersion: appVersion)
            document = BackupDocument(data: data)
            showExporter = true
        } catch {
            message = "导出失败：\(error.localizedDescription)"
        }
    }

    private func handleImport(_ result: Result<URL, Error>) {
        switch result {
        case .failure(let error):
            message = "读取失败：\(error.localizedDescription)"
        case .success(let url):
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            do {
                let data = try Data(contentsOf: url)
                let summary = try BackupService.importFile(data, context: context)
                message = "导入完成：\(summary.text)"
            } catch {
                message = error.localizedDescription
            }
        }
    }

    private func clearAll() {
        for item in (try? context.fetch(FetchDescriptor<ExactEvent>())) ?? [] { context.delete(item) }
        for item in (try? context.fetch(FetchDescriptor<FuzzyEvent>())) ?? [] { context.delete(item) }
        for item in (try? context.fetch(FetchDescriptor<ActivityLog>())) ?? [] { context.delete(item) }
        for item in (try? context.fetch(FetchDescriptor<TodoItem>())) ?? [] { context.delete(item) }
        for item in (try? context.fetch(FetchDescriptor<PomodoroSession>())) ?? [] { context.delete(item) }
        try? context.save()
        message = "已清空"
    }
}

/// 设置页的分组容器（iOS 风格 inset group，玻璃底）
struct InsetGroup<Content: View>: View {
    var title: String
    @ViewBuilder var content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title)
                .font(.system(size: 13, weight: .semibold))
                .tracking(1.2)
                .foregroundStyle(Brand.green.opacity(0.85))
                .padding(.leading, 4)
            VStack(spacing: 0) {
                content
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 6)
            .background {
                RoundedRectangle(cornerRadius: 22, style: .continuous).fill(.ultraThinMaterial)
            }
            .overlay {
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .strokeBorder(Color.white.opacity(0.32), lineWidth: 0.8)
            }
        }
    }
}
