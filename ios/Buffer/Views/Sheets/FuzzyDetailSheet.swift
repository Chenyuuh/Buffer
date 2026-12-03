import SwiftUI
import SwiftData

/// 缓冲事项详情：与其说是「编辑」，不如说是「看一眼还剩多少余量」
struct FuzzyDetailSheet: View {
    var fuzzy: FuzzyEvent
    var tag: Tag?

    var onEdit: () -> Void
    var onComplete: () -> Void
    var onPostpone: (Int) -> Void
    var onDelete: () -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var context
    @Query(sort: \ActivityLog.occurredAt, order: .reverse) private var logs: [ActivityLog]

    /// 拖拽水位后的 300ms 防抖落库
    @State private var persistTask: Task<Void, Never>?

    private var urgency: Urgency { fuzzy.effectiveUrgency(today: Date()) }
    /// 与卡片同一份「水位 → 档位」映射：手动拖高后这行小字也要跟着换。
    private var toneStage: UrgencyStage {
        WaterStage.stage(progress: WaterLevel.of(fuzzy), daysLeft: urgency.daysLeft)
    }
    private var relatedLogs: [ActivityLog] {
        logs.filter { $0.fuzzyEventID == fuzzy.id }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                header
                WaterCard(fuzzy: fuzzy,
                          tagColor: Brand.tagColor(argb: tag?.color ?? 0),
                          onProgressChange: { handleProgress($0) })
                if fuzzy.manualProgress != nil {
                    Button {
                        handleProgress(nil)
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "arrow.counterclockwise")
                                .font(.system(size: 10, weight: .semibold))
                            Text("恢复自动水位")
                                .font(.system(size: 12, weight: .medium))
                        }
                        .foregroundStyle(Brand.green)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                    }
                    .buttonStyle(PressableStyle(scale: 0.96))
                    .padding(.top, -8)
                }
                windowCard
                history
                actions
            }
            .padding(20)
        }
        .scrollIndicators(.hidden)
        .presentationDetents([.fraction(0.86), .large])
        .presentationBackground(.thinMaterial)
        .onDisappear {
            persistTask?.cancel()
            try? context.save()
        }
    }

    /// 拖拽只改水位，不改日期；300ms 内只落一次库
    private func handleProgress(_ value: Double?) {
        withAnimation(Motion.quick) { fuzzy.manualProgress = value }
        persistTask?.cancel()
        persistTask = Task { @MainActor in
            try? await Task.sleep(nanoseconds: 300_000_000)
            guard !Task.isCancelled else { return }
            try? context.save()
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                Text(fuzzy.title)
                    .font(.system(size: 22, weight: .semibold))
                    .foregroundStyle(Brand.ink)
                Spacer()
                Button("编辑", action: onEdit)
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(Brand.green)
            }
            Text("\(WaterStage.hint(toneStage)) · \(Clock.windowText(earliest: fuzzy.earliestEpochDay, latest: fuzzy.latestEpochDay))")
                .font(.system(size: 12))
                .foregroundStyle(Brand.ink.opacity(0.5))
        }
    }

    private var windowCard: some View {
        VStack(spacing: 10) {
            HStack(spacing: 0) {
                dateColumn("最早", Clock.civilDate(fuzzy.earliestEpochDay))
                dateColumn("还剩", nil, extra: "\(max(urgency.daysLeft, 0)) 天")
                dateColumn("最晚", Clock.civilDate(fuzzy.latestEpochDay))
            }
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(Brand.ink.opacity(0.08))
                    Capsule()
                        .fill(LinearGradient(colors: [Brand.urgency(0).color, Brand.urgency(0.5).color, Brand.urgency(1).color],
                                             startPoint: .leading, endPoint: .trailing))
                        .frame(width: max(geo.size.width * min(max(urgency.progress, 0.02), 1), 6))
                }
            }
            .frame(height: 6)
        }
        .padding(14)
        .background {
            RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Color.white.opacity(0.42))
        }
        .overlay {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .strokeBorder(Color.white.opacity(0.5), lineWidth: 0.8)
        }
    }

    private func dateColumn(_ title: String, _ date: Date?, extra: String? = nil) -> some View {
        VStack(spacing: 3) {
            Text(title)
                .font(.system(size: 11))
                .foregroundStyle(Brand.ink.opacity(0.45))
            Text(extra ?? (date.map { Clock.monthDay($0) } ?? "—"))
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(Brand.ink.opacity(0.9))
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
        }
        .frame(maxWidth: .infinity)
    }

    private var history: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("做过 \(relatedLogs.count) 次")
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(Brand.ink.opacity(0.7))
            if relatedLogs.isEmpty {
                Text("还没有做过记录")
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.ink.opacity(0.4))
            } else {
                ForEach(relatedLogs.prefix(5)) { log in
                    HStack {
                        Text(Clock.dayText(log.occurredAt))
                            .font(.system(size: 13))
                            .foregroundStyle(Brand.ink.opacity(0.7))
                        Spacer()
                        Text("\(log.durationMinutes) 分钟")
                            .font(.system(size: 12))
                            .foregroundStyle(Brand.ink.opacity(0.4))
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                    }
                }
            }
        }
    }

    private var actions: some View {
        VStack(spacing: 10) {
            Button(action: onComplete) {
                Text("做完了")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity, minHeight: 50)
                    .background(Capsule().fill(Brand.green))
            }
            .buttonStyle(.plain)

            HStack(spacing: 10) {
                Button {
                    onPostpone(7)
                    dismiss()
                } label: {
                    Text("再等一周")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(Brand.greenDeep)
                        .frame(maxWidth: .infinity, minHeight: 46)
                        .background(Capsule().fill(Color.white.opacity(0.5)))
                }
                .buttonStyle(.plain)

                Button {
                    onEdit()
                } label: {
                    Text("改窗口")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.75))
                        .frame(maxWidth: .infinity, minHeight: 46)
                        .background(Capsule().fill(Color.white.opacity(0.34)))
                }
                .buttonStyle(.plain)
            }

            HStack {
                Button("删除") {
                    onDelete()
                    dismiss()
                }
                .font(.system(size: 13))
                .foregroundStyle(Color.red.opacity(0.8))
                Spacer()
                Button("关闭") { dismiss() }
                    .font(.system(size: 13))
                    .foregroundStyle(Brand.ink.opacity(0.5))
            }
            .padding(.top, 4)
        }
    }
}
