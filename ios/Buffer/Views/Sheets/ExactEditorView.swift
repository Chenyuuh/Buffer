import SwiftUI
import SwiftData

struct ExactEditorView: View {
    var event: ExactEvent?
    var initialDay: Date?

    var onSave: (_ title: String, _ note: String, _ start: Date, _ end: Date,
                 _ tagID: UUID?, _ reminder: Int, _ repeatRule: String) -> Void
    var onDelete: (() -> Void)?
    var onComplete: ((UUID?) -> Void)?

    @Query(sort: \Tag.sortOrder) private var tags: [Tag]
    @Environment(\.closeGlassDialog) private var dismiss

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
        GlassDialogForm(title: event == nil ? "新建精确日程" : "精确日程") {
            VStack(alignment: .leading, spacing: 14) {
                BufferTextField(placeholder: "要做什么？", text: $title, prominent: true)

                HStack(spacing: 10) {
                    compactField(title: "开始", date: $start, icon: "calendar")
                    compactField(title: "结束", date: $end, icon: "calendar")
                }

                Text("共 \(Clock.durationText(max(Int(end.timeIntervalSince(start) / 60), 0)))")
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.ink.opacity(0.5))

                DisclosureGroup("更多选项") {
                    VStack(alignment: .leading, spacing: 12) {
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
                    .padding(.top, 10)
                }
                .tint(Brand.ink)
            }
        } actions: {
            if let onDelete, event != nil {
                HStack {
                    Button("删除", role: .destructive) {
                        onDelete()
                        dismiss()
                    }
                    .foregroundStyle(Color.red)
                    Spacer()
                    if let onComplete, event?.done == false {
                        Button("标记完成") { onComplete(tagID) }
                            .foregroundStyle(Brand.ink)
                    }
                }
                .font(.system(size: 15, weight: .medium))
                .buttonStyle(.plain)
            }
            HStack(spacing: 10) {
                GlassDialogButton(title: "取消", action: dismiss)
                GlassDialogButton(title: event == nil ? "添加" : "保存", primary: true) {
                    onSave(title.trimmingCharacters(in: .whitespaces), note, start, end, tagID, reminder, repeatRule)
                    dismiss()
                }
                .disabled(!isValid)
                .opacity(isValid ? 1 : 0.45)
            }
        }
        .onAppear(perform: loadOnce)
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
