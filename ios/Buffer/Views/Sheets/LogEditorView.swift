import SwiftUI
import SwiftData

struct LogEditorView: View {
    var log: ActivityLog?
    var initialContent: String = ""
    var initialMinutes: Int = 30
    var initialTagID: UUID?
    var initialNote: String = ""

    var onSave: (_ content: String, _ minutes: Int, _ tagID: UUID?, _ occurredAt: Date, _ note: String) -> Void
    var onDelete: (() -> Void)?

    @Query(sort: \Tag.sortOrder) private var tags: [Tag]
    @Environment(\.dismiss) private var dismiss

    @State private var content = ""
    @State private var minutes = 30
    @State private var tagID: UUID?
    @State private var occurredAt = Date()
    @State private var note = ""
    @State private var loaded = false

    /// 自定义时长（1…1440 分）
    @State private var customText = ""
    @State private var customActive = false
    @State private var showCustomField = false
    @FocusState private var customFocused: Bool

    private var isValid: Bool { !content.trimmingCharacters(in: .whitespaces).isEmpty }

    private let durationPresets = [5, 15, 30, 45, 60, 90, 120]

    /// 输入框里的有效分钟数；空/非法为 nil。
    private var customValue: Int? {
        let digits = customText.filter { $0.isNumber }
        guard !digits.isEmpty, let raw = Int(digits) else { return nil }
        return min(max(raw, 1), 1440)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    BufferTextField(placeholder: "刚做完了什么？", text: $content)

                    BufferTextField(placeholder: "备注（可不填）", text: $note, multiLine: true)

                    Text("用了多久")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.6))

                    VStack(alignment: .leading, spacing: 8) {
                        // 七个预设 + 自定义：放不下就换行，胶囊绝不压缩。
                        FlowLayout(spacing: 8, lineSpacing: 8) {
                            ForEach(durationPresets, id: \.self) { value in
                                PillButton(title: "\(value) 分",
                                           selected: minutes == value && !customActive) {
                                    minutes = value
                                    customFocused = false
                                    withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) {
                                        customActive = false
                                        showCustomField = false
                                    }
                                }
                            }
                            PillButton(title: "自定义",
                                       selected: customActive && customValue != nil) {
                                openCustom()
                            }
                        }

                        if showCustomField {
                            HStack(spacing: 8) {
                                HStack(spacing: 4) {
                                    TextField("分钟", text: $customText)
                                        .keyboardType(.numberPad)
                                        .multilineTextAlignment(.trailing)
                                        .font(.system(size: 15, weight: .medium))
                                        .foregroundStyle(Brand.ink)
                                        .focused($customFocused)
                                        .frame(width: 76)
                                        .onChange(of: customText) { _, newValue in
                                            let digits = String(newValue.filter { $0.isNumber }.prefix(4))
                                            if digits != newValue {
                                                customText = digits
                                                return
                                            }
                                            if let value = customValue { minutes = value }
                                        }
                                    Text("分")
                                        .font(.system(size: 13))
                                        .foregroundStyle(Brand.ink.opacity(0.55))
                                        .lineLimit(1)
                                        .fixedSize()
                                }
                                .padding(.horizontal, 10)
                                .frame(height: 34)
                                .background(Capsule().fill(Color.white.opacity(0.26)))
                                .overlay(Capsule().strokeBorder(Color.white.opacity(0.40), lineWidth: 0.8))

                                Button(action: commitCustom) {
                                    Text("完成")
                                        .font(.system(size: 14, weight: .medium))
                                        .foregroundStyle(Brand.green)
                                        .lineLimit(1)
                                        .fixedSize(horizontal: true, vertical: false)
                                        .padding(.horizontal, 14)
                                        .frame(height: 34)
                                        .background(Capsule().fill(Brand.green.opacity(0.14)))
                                }
                                .buttonStyle(.plain)

                                Spacer(minLength: 0)
                            }
                            .transition(.opacity.combined(with: .move(edge: .top)))
                        }
                    }

                    HStack {
                        Text("时间")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(Brand.ink.opacity(0.6))
                        Spacer()
                        DatePicker("", selection: $occurredAt, displayedComponents: [.date, .hourAndMinute])
                            .labelsHidden()
                    }

                    Text("标签")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.6))
                    FlowLayout(spacing: 8, lineSpacing: 8) {
                        PillButton(title: "未分类", selected: tagID == nil) { tagID = nil }
                        ForEach(tags) { tag in
                            PillButton(title: tag.name, selected: tagID == tag.id) { tagID = tag.id }
                        }
                    }
                }
                .padding(20)
            }
            .scrollIndicators(.hidden)
            .navigationTitle(log == nil ? "记一笔" : "改记录")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        onSave(content.trimmingCharacters(in: .whitespaces), minutes, tagID, occurredAt,
                               note.trimmingCharacters(in: .whitespacesAndNewlines))
                        dismiss()
                    }
                    .disabled(!isValid)
                }
                ToolbarItemGroup(placement: .bottomBar) {
                    if let onDelete {
                        Button("删除", role: .destructive) {
                            onDelete()
                            dismiss()
                        }
                    }
                    Spacer()
                }
            }
            .presentationBackground(.thinMaterial)
            .onAppear(perform: loadOnce)
        }
    }

    private func openCustom() {
        Haptics.tick()
        withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) {
            showCustomField = true
            customActive = true
        }
        if customText.isEmpty { customText = "\(minutes)" }
        DispatchQueue.main.async { customFocused = true }
    }

    /// 收键盘：把输入夹进 1…1440 并落到 minutes。
    private func commitCustom() {
        if let value = customValue {
            minutes = value
            customText = "\(value)"
        } else {
            customText = ""
        }
        customFocused = false
    }

    private func loadOnce() {
        guard !loaded else { return }
        loaded = true
        if let log {
            content = log.content
            minutes = min(max(log.durationMinutes, 1), 1440)
            tagID = log.tagID
            occurredAt = log.occurredAt
            note = log.note
        } else {
            content = initialContent
            minutes = min(max(initialMinutes, 1), 1440)
            tagID = initialTagID
            occurredAt = Date()
            note = initialNote
        }
        // 已保存的时长不在预设里 → 直接展开自定义并回填
        if !durationPresets.contains(minutes) {
            customText = "\(minutes)"
            customActive = true
            showCustomField = true
        }
    }
}
