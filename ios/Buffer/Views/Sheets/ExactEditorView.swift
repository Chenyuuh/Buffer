import SwiftUI
import SwiftData

struct ExactEditorView: View {
    var event: ExactEvent?
    var initialDay: Date?

    var onSave: (_ title: String, _ note: String, _ start: Date, _ end: Date,
                 _ tagID: UUID?, _ reminder: Int, _ repeatRule: String) -> Void
    var onDelete: (() -> Void)?
    var onComplete: (() -> Void)?

    @Query(sort: \Tag.sortOrder) private var tags: [Tag]
    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var note = ""
    @State private var start = Date()
    @State private var end = Date().addingTimeInterval(3600)
    @State private var tagID: UUID?
    @State private var reminder = 10
    @State private var repeatRule = "NONE"
    @State private var loaded = false

    private let reminderOptions: [(Int, String)] = [
        (-1, "不提醒"), (0, "准时"), (5, "提前 5 分"), (10, "提前 10 分"),
        (15, "提前 15 分"), (30, "提前 30 分"), (60, "提前 1 小时"), (1440, "提前 1 天")
    ]
    private let repeatOptions: [(String, String)] = [
        ("NONE", "不重复"), ("DAILY", "每天"), ("WEEKLY", "每周"), ("MONTHLY", "每月")
    ]

    private var isValid: Bool {
        !title.trimmingCharacters(in: .whitespaces).isEmpty && end > start
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    BufferTextField(placeholder: "要做什么？例如：周三 3 点和产品对一下", text: $title)

                    HStack(spacing: 10) {
                        compactField(title: "开始", date: $start, icon: "calendar")
                        compactField(title: "结束", date: $end, icon: "calendar")
                    }

                    Text("共 \(Clock.durationText(max(Int(end.timeIntervalSince(start) / 60), 0)))")
                        .font(.system(size: 12))
                        .foregroundStyle(Brand.ink.opacity(0.5))

                    Text("提前提醒")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.6))
                    FlowLayout(spacing: 8, lineSpacing: 8) {
                        ForEach(reminderOptions, id: \.0) { option in
                            PillButton(title: option.1, selected: reminder == option.0) {
                                reminder = option.0
                            }
                        }
                    }

                    Text("重复")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.6))
                    FlowLayout(spacing: 8, lineSpacing: 8) {
                        ForEach(repeatOptions, id: \.0) { option in
                            PillButton(title: option.1, selected: repeatRule == option.0) {
                                repeatRule = option.0
                            }
                        }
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

                    BufferTextField(placeholder: "备注", text: $note, multiLine: true)
                }
                .padding(20)
            }
            .scrollIndicators(.hidden)
            .navigationTitle(event == nil ? "新建精确日程" : "精确日程")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        onSave(title.trimmingCharacters(in: .whitespaces), note, start, end, tagID, reminder, repeatRule)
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
                    if let onComplete {
                        Button("标记完成") {
                            onComplete()
                            dismiss()
                        }
                    }
                }
            }
            .presentationBackground(.thinMaterial)
            .onAppear(perform: loadOnce)
        }
    }

    private func compactField(title: String, date: Binding<Date>, icon: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 4) {
                Image(systemName: icon).font(.system(size: 10))
                Text(title).font(.system(size: 11))
            }
            .foregroundStyle(Brand.ink.opacity(0.45))

            Text(Clock.dayText(date.wrappedValue))
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(Brand.ink.opacity(0.9))
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)

            DatePicker("", selection: date, displayedComponents: [.date, .hourAndMinute])
                .labelsHidden()
                .datePickerStyle(.compact)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background {
            RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Color.white.opacity(0.24))
        }
        .overlay {
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(Color.white.opacity(0.32), lineWidth: 0.8)
        }
    }

    private func loadOnce() {
        guard !loaded else { return }
        loaded = true
        if let event {
            title = event.title
            note = event.note
            start = event.startAt
            end = event.endAt
            tagID = event.tagID
            reminder = event.reminderOffsetMinutes
            repeatRule = event.repeatRule
        } else {
            let base = initialDay ?? Date()
            let calendar = Calendar.current
            var components = calendar.dateComponents([.year, .month, .day], from: base)
            components.hour = 9
            components.minute = 0
            let begin = calendar.date(from: components) ?? base
            start = begin
            end = begin.addingTimeInterval(3600)
        }
    }
}
