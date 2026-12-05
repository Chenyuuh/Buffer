import SwiftUI
import SwiftData

struct StatsView: View {
    var weekStartsMonday: Bool
    var onEditLog: (ActivityLog) -> Void
    @Query(sort: \ActivityLog.occurredAt, order: .reverse) private var logs: [ActivityLog]
    @Query(sort: \ExactEvent.startAt) private var exacts: [ExactEvent]
    @Query private var fuzzies: [FuzzyEvent]
    @Query(sort: \Tag.sortOrder) private var tags: [Tag]

    private var week: WeekStats {
        Statistics.week(logs: logs, tags: tags)
    }

    @State private var weekMode = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack(alignment: .center) {
                    Text("统计")
                        .font(.system(size: 34, weight: .heavy))
                        .foregroundStyle(Brand.ink)
                    Spacer(minLength: 8)
                    PillButton(title: "周历", selected: weekMode) {
                        Haptics.soft()
                        withAnimation(Motion.base) { weekMode.toggle() }
                    }
                }
                .padding(.bottom, 2)

                if weekMode {
                    WeekTimelineView(weekStartsMonday: weekStartsMonday, onEditLog: onEditLog)
                } else {
                    overview.staggerIn(0)
                    weekChart.staggerIn(1)
                    tagBreakdown.staggerIn(2)
                    poolHealth.staggerIn(3)
                    todaySummary.staggerIn(4)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .padding(.bottom, Metric.fabClearance)
        }
        .scrollIndicators(.hidden)
    }

    // MARK: 总览

    private var overview: some View {
        GlassCard(corner: 26) {
            VStack(alignment: .leading, spacing: 6) {
                Text("最近 7 天")
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.ink.opacity(0.45))
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text(Clock.durationText(week.totalMinutes))
                        .font(.system(size: 32, weight: .heavy, design: .rounded))
                        .foregroundStyle(Brand.ink)
                    Text("共 \(week.logCount) 条记录")
                        .font(.system(size: 12))
                        .foregroundStyle(Brand.ink.opacity(0.45))
                }
                Text("日均 \(Clock.durationText(week.averagePerDay))")
                    .font(.system(size: 12))
                    .foregroundStyle(Brand.ink.opacity(0.5))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(18)
        }
    }

    // MARK: 七日柱状

    private var weekChart: some View {
        GlassCard(corner: 26) {
            VStack(alignment: .leading, spacing: 12) {
                Text("每天投入")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Brand.ink.opacity(0.8))

                HStack(alignment: .bottom, spacing: 8) {
                    ForEach(week.days) { day in
                        VStack(spacing: 6) {
                            Spacer(minLength: 0)
                            RoundedRectangle(cornerRadius: 5, style: .continuous)
                                .fill(Brand.green.opacity(day.minutes > 0 ? 0.75 : 0.18))
                                .frame(height: barHeight(day.minutes))
                            Text(day.weekdayLabel)
                                .font(.system(size: 10))
                                .foregroundStyle(Brand.ink.opacity(0.45))
                        }
                        .frame(maxWidth: .infinity)
                    }
                }
                .frame(height: 96)

                if !week.hasData {
                    Text("这七天还没有记录")
                        .font(.system(size: 12))
                        .foregroundStyle(Brand.ink.opacity(0.42))
                }
            }
            .padding(18)
        }
    }

    private func barHeight(_ minutes: Int) -> CGFloat {
        let maxValue = max(week.maxDayMinutes, 1)
        return max(3, CGFloat(minutes) / CGFloat(maxValue) * 64)
    }

    // MARK: 标签分布

    private var tagBreakdown: some View {
        GlassCard(corner: 26) {
            VStack(alignment: .leading, spacing: 10) {
                Text("时间花在")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Brand.ink.opacity(0.8))

                if week.byTag.isEmpty {
                    Text("还没有带标签的记录")
                        .font(.system(size: 12))
                        .foregroundStyle(Brand.ink.opacity(0.42))
                } else {
                    ForEach(week.byTag) { item in
                        VStack(alignment: .leading, spacing: 4) {
                            HStack {
                                Text(item.name)
                                    .font(.system(size: 13))
                                    .foregroundStyle(Brand.ink.opacity(0.82))
                                Spacer()
                                Text(Clock.durationText(item.minutes))
                                    .font(.system(size: 12))
                                    .foregroundStyle(Brand.ink.opacity(0.5))
                            }
                            GeometryReader { geo in
                                ZStack(alignment: .leading) {
                                    Capsule().fill(Brand.ink.opacity(0.08))
                                    Capsule()
                                        .fill(item.color)
                                        .frame(width: max(4, geo.size.width * fraction(item.minutes)))
                                }
                            }
                            .frame(height: 6)
                        }
                    }
                }
            }
            .padding(18)
        }
    }

    private func fraction(_ minutes: Int) -> CGFloat {
        guard week.totalMinutes > 0 else { return 0 }
        return CGFloat(minutes) / CGFloat(week.totalMinutes)
    }

    // MARK: 缓冲池健康度

    private var poolHealth: some View {
        let active = fuzzies.filter(\.isActive)
        let rate = Statistics.completionRate(fuzzies)
        let early = Statistics.averageEarlyDays(fuzzies)

        return GlassCard(corner: 26) {
            VStack(alignment: .leading, spacing: 12) {
                Text("缓冲池健康度")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Brand.ink.opacity(0.8))

                HStack(spacing: 10) {
                    statTile(title: "完成率", value: String(format: "%.0f%%", rate * 100))
                    statTile(title: "平均提前", value: early.map { String(format: "%.1f 天", $0) } ?? "—")
                    statTile(title: "在池", value: "\(active.count) 件")
                }
            }
            .padding(18)
        }
    }

    private func statTile(title: String, value: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title)
                .font(.system(size: 11))
                .foregroundStyle(Brand.ink.opacity(0.45))
            Text(value)
                .font(.system(size: 16, weight: .semibold, design: .rounded))
                .foregroundStyle(Brand.ink.opacity(0.9))
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background {
            RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Color.white.opacity(0.22))
        }
    }

    // MARK: 今天小结

    private var todaySummary: some View {
        let todayStart = Clock.startOfDay(Clock.today())
        let todayLogs = logs.filter { $0.occurredAt >= todayStart }
        let minutes = todayLogs.reduce(0) { $0 + max($1.durationMinutes, 0) }
        let todayExacts = exacts.filter { $0.overlaps(Clock.today()) }
        let summary = (minutes > 0 ? "记了 \(Clock.durationText(minutes))" : "还没记录")
            + " · 准点日程 \(todayExacts.count) 件"

        return GlassCard(corner: 26) {
            VStack(alignment: .leading, spacing: 6) {
                Text("今天")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Brand.ink.opacity(0.8))
                Text(summary)
                    .font(.system(size: 13))
                    .foregroundStyle(Brand.ink.opacity(0.6))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(18)
        }
    }
}
