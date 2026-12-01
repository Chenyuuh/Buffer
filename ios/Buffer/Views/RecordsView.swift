import SwiftUI
import SwiftData

struct RecordsView: View {
    @Query(sort: \ExactEvent.startAt, order: .reverse) private var exacts: [ExactEvent]
    @Query(sort: \FuzzyEvent.createdAt, order: .reverse) private var fuzzies: [FuzzyEvent]
    @Query(sort: \ActivityLog.occurredAt, order: .reverse) private var logs: [ActivityLog]
    @Query(sort: \Tag.sortOrder) private var tags: [Tag]
    @Environment(\.modelContext) private var context

    var onTapExact: (ExactEvent) -> Void = { _ in }
    var onTapFuzzy: (FuzzyEvent) -> Void = { _ in }
    var onEditLog: (ActivityLog) -> Void = { _ in }

    private enum Filter: String, CaseIterable {
        case all = "全部"
        case exact = "精确"
        case fuzzy = "缓冲"
        case log = "记录"
    }

    @State private var filter: Filter = .all

    private var tagColors: [UUID: Int64] {
        Dictionary(uniqueKeysWithValues: tags.map { ($0.id, $0.color) })
    }

    private func color(for tagID: UUID?) -> Color {
        guard let tagID, let argb = tagColors[tagID] else { return Brand.tagFallback }
        return Brand.tagColor(argb: argb)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("记录")
                .font(.system(size: 34, weight: .heavy))
                .foregroundStyle(Brand.ink)
                .padding(.horizontal, 20)
                .padding(.top, 8)

            ScrollView(.horizontal) {
                HStack(spacing: 8) {
                    ForEach(Filter.allCases, id: \.self) { item in
                        PillButton(title: item.rawValue, selected: filter == item) {
                            withAnimation(Motion.base) { filter = item }
                        }
                    }
                }
                .padding(.horizontal, 20)
            }
            .scrollIndicators(.hidden)
            .padding(.top, 10)

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if filter == .all || filter == .exact {
                        section(title: "精确日程", count: exacts.count) {
                            if exacts.isEmpty {
                                EmptyHint(text: "还没有精确日程")
                            } else {
                                monthGroups(exacts: exacts)
                            }
                        }
                        .staggerIn(0)
                    }

                    if filter == .all || filter == .fuzzy {
                        section(title: "缓冲池", count: fuzzies.count) {
                            if fuzzies.isEmpty {
                                EmptyHint(text: "池子是空的")
                            } else {
                                ForEach(fuzzies) { fuzzy in
                                    fuzzyRow(fuzzy)
                                }
                            }
                        }
                        .staggerIn(1)
                    }

                    if filter == .all || filter == .log {
                        section(title: "活动记录", count: logs.count) {
                            if logs.isEmpty {
                                EmptyHint(text: "还没有记录")
                            } else {
                                ForEach(logs) { log in
                                    logRow(log)
                                }
                            }
                        }
                        .staggerIn(2)
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 14)
                .padding(.bottom, Metric.fabClearance)
            }
            .scrollIndicators(.hidden)
        }
    }

    private func section<Content: View>(title: String, count: Int, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            SectionHeader(title: title, count: count)
            content()
        }
    }

    @ViewBuilder
    private func monthGroups(exacts: [ExactEvent]) -> some View {
        let grouped = Dictionary(grouping: exacts) { Clock.monthDay($0.startAt) }
        ForEach(grouped.keys.sorted(by: >), id: \.self) { key in
            VStack(alignment: .leading, spacing: 6) {
                Text(key)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(Brand.ink.opacity(0.45))
                ForEach(grouped[key] ?? []) { event in
                    exactRow(event)
                }
            }
        }
    }

    private func exactRow(_ event: ExactEvent) -> some View {
        Button { onTapExact(event) } label: {
            HStack(spacing: 10) {
                RoundedRectangle(cornerRadius: 2)
                    .fill(color(for: event.tagID))
                    .frame(width: 4, height: 34)
                VStack(alignment: .leading, spacing: 2) {
                    Text(event.title)
                        .font(.system(size: 14, weight: .medium))
                        .strikethrough(event.done)
                        .foregroundStyle(Brand.ink.opacity(event.done ? 0.45 : 0.9))
                        .lineLimit(1)
                    Text("\(Clock.hm(event.startAt)) – \(Clock.hm(event.endAt)) · \(event.durationText)")
                        .font(.system(size: 11))
                        .foregroundStyle(Brand.ink.opacity(0.45))
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
                if event.repeatRule != RepeatRule.none {
                    Image(systemName: "repeat")
                        .font(.system(size: 11))
                        .foregroundStyle(Brand.ink.opacity(0.4))
                }
            }
            .padding(12)
            .background {
                RoundedRectangle(cornerRadius: 18, style: .continuous).fill(.ultraThinMaterial)
            }
            .overlay {
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .strokeBorder(Color.white.opacity(0.3), lineWidth: 0.8)
            }
        }
        .buttonStyle(PressableStyle(scale: 0.985))
    }

    private func fuzzyRow(_ fuzzy: FuzzyEvent) -> some View {
        Button { onTapFuzzy(fuzzy) } label: {
            HStack(spacing: 10) {
                Circle()
                    .fill(color(for: fuzzy.tagID))
                    .frame(width: 8, height: 8)
                VStack(alignment: .leading, spacing: 2) {
                    Text(fuzzy.title)
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(fuzzy.isActive ? 0.9 : 0.5))
                        .lineLimit(1)
                    Text("\(FuzzyParser.windowText(earliest: Int64(fuzzy.earliestEpochDay), latest: Int64(fuzzy.latestEpochDay))) · \(fuzzy.effectiveUrgency().stage.short)")
                        .font(.system(size: 11))
                        .foregroundStyle(Brand.ink.opacity(0.45))
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
                Text(fuzzy.status == FuzzyStatus.active ? "在池" : "已归档")
                    .font(.system(size: 10, weight: .medium))
                    .foregroundStyle(Brand.ink.opacity(0.4))
            }
            .padding(12)
            .background {
                RoundedRectangle(cornerRadius: 18, style: .continuous).fill(.ultraThinMaterial)
            }
            .overlay {
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .strokeBorder(Color.white.opacity(0.3), lineWidth: 0.8)
            }
        }
        .buttonStyle(PressableStyle(scale: 0.985))
    }

    private func logRow(_ log: ActivityLog) -> some View {
        HStack(alignment: .top, spacing: 10) {
            RoundedRectangle(cornerRadius: 2)
                .fill(color(for: log.tagID))
                .frame(width: 4, height: 30)
            VStack(alignment: .leading, spacing: 2) {
                Text(log.content)
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(Brand.ink.opacity(0.88))
                Text("\(Clock.monthDay(log.occurredAt)) \(Clock.hm(log.occurredAt))" + (log.durationMinutes > 0 ? " · \(Clock.durationText(log.durationMinutes))" : ""))
                    .font(.system(size: 11))
                    .foregroundStyle(Brand.ink.opacity(0.45))
                    .lineLimit(1)
            }
            Spacer(minLength: 0)
            Button {
                onEditLog(log)
            } label: {
                Text("改")
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.green)
            }
            .buttonStyle(.plain)
            Button {
                context.delete(log)
                try? context.save()
                Haptics.rigid()
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 11))
                    .foregroundStyle(Brand.ink.opacity(0.32))
            }
            .buttonStyle(.plain)
        }
        .padding(12)
        .background {
            RoundedRectangle(cornerRadius: 18, style: .continuous).fill(.ultraThinMaterial)
        }
        .overlay {
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(Color.white.opacity(0.3), lineWidth: 0.8)
        }
    }
}
