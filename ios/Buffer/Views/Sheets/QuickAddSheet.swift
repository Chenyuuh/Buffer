import SwiftUI
import SwiftData

/// 「说一句，拆成几件事」：输入一句话，实时拆成若干条草稿，确认后一次写入。
struct QuickAddSheet: View {
    var today: Date = Clock.today()
    var onCreate: ([QuickDraft]) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @FocusState private var focused: Bool

    private var drafts: [QuickDraft] { QuickAddParser.parse(text, today: today) }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    TextField("明天早上 9 点开会，下午 3 点取快递", text: $text, axis: .vertical)
                        .font(.system(size: 18, weight: .regular))
                        .lineLimit(2...5)
                        .focused($focused)
                        .padding(16)
                        .background {
                            RoundedRectangle(cornerRadius: 22, style: .continuous)
                                .fill(Color.white.opacity(0.24))
                        }
                        .overlay {
                            RoundedRectangle(cornerRadius: 22, style: .continuous)
                                .strokeBorder(Color.white.opacity(0.34), lineWidth: 0.8)
                        }

                    if drafts.isEmpty {
                        EmptyHint(text: "有钟点的进精确日程，只有日期的进缓冲池")
                            .padding(.top, 4)
                    } else {
                        SectionHeader(title: "会拆成 \(drafts.count) 件")
                        VStack(spacing: 8) {
                            ForEach(drafts) { draft in
                                draftRow(draft)
                            }
                        }
                    }
                }
                .padding(20)
            }
            .scrollIndicators(.hidden)
            .navigationTitle("说一句")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("建立") {
                        onCreate(drafts)
                        dismiss()
                    }
                    .disabled(drafts.isEmpty)
                }
            }
            .presentationBackground(.thinMaterial)
            .onAppear {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { focused = true }
            }
        }
    }

    private func draftRow(_ draft: QuickDraft) -> some View {
        HStack(spacing: 10) {
            Text(draft.isExact ? "精确" : "缓冲")
                .font(.system(size: 11, weight: .medium))
                .foregroundStyle(draft.isExact ? Brand.blue : Brand.green)
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(Capsule().fill((draft.isExact ? Brand.blue : Brand.green).opacity(0.12)))

            VStack(alignment: .leading, spacing: 2) {
                Text(draft.title)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(Brand.ink)
                    .lineLimit(1)
                Text("\(Clock.monthDay(draft.date)) · \(draft.timeText)")
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.ink.opacity(0.55))
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 12)
        .frame(height: 54)
        .background {
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .fill(Color.white.opacity(0.18))
        }
    }
}
