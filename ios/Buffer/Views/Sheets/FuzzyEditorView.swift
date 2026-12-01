import SwiftUI
import SwiftData

struct FuzzyEditorView: View {
    var fuzzy: FuzzyEvent?
    var today: Date = Date()

    var onSave: (_ title: String, _ note: String, _ earliest: Int64, _ latest: Int64, _ tagID: UUID?) -> Void
    var onDelete: (() -> Void)?
    var onComplete: (() -> Void)?
    var onPostpone: ((Int) -> Void)?

    @Query(sort: \Tag.sortOrder) private var tags: [Tag]
    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var note = ""
    @State private var input = ""
    @State private var earliest: Int64 = 0
    @State private var latest: Int64 = 0
    @State private var tagID: UUID?
    @State private var loaded = false

    private var totalDays: Int { Int(max(latest - earliest, 0)) + 1 }
    private var progress: Double {
        guard latest > earliest else { return 1 }
        let todayDay = Clock.epochDay(today)
        return min(max(Double(todayDay - earliest) / Double(latest - earliest), 0), 1)
    }
    private var stage: UrgencyStage {
        if latest < Clock.epochDay(today) { return .overdue }
        if earliest > Clock.epochDay(today) { return .notStarted }
        switch progress {
        case ..<0.30: return .calm
        case ..<0.60: return .consider
        case ..<0.85: return .soon
        default: return .urgent
        }
    }
    private var isValid: Bool {
        !title.trimmingCharacters(in: .whitespaces).isEmpty && latest >= earliest
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    BufferTextField(placeholder: "要做什么？例如：把换季衣服收拾了", text: $title)

                    Text("多久之内弄完？（说个大概）")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.6))

                    BufferTextField(placeholder: "1 个月 / 2 周 / 半年…", text: $input)
                        .onChange(of: input) { _, newValue in
                            guard let span = FuzzyParser.parse(newValue) else { return }
                            apply(span)
                        }

                    FlowLayout(spacing: 8, lineSpacing: 8) {
                        ForEach(FuzzyParser.presets, id: \.self) { preset in
                            PillButton(title: preset, selected: false) {
                                input = preset
                                if let span = FuzzyParser.preset(preset) { apply(span) }
                            }
                        }
                    }

                    preview

                    Text(FuzzyParser.windowText(earliest: earliest, latest: latest))
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(Brand.ink.opacity(0.85))
                    Text("刚建的时候窗口还没开始，水面很低——这不代表「没动」。")
                        .font(.system(size: 12))
                        .foregroundStyle(Brand.ink.opacity(0.45))

                    HStack(spacing: 10) {
                        windowField(title: "最早", day: $earliest)
                        windowField(title: "最晚", day: $latest)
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

                    if let onPostpone, fuzzy != nil {
                        Text("再等等")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(Brand.ink.opacity(0.6))
                        FlowLayout(spacing: 8, lineSpacing: 8) {
                            ForEach([7, 14, 30], id: \.self) { days in
                                PillButton(title: "推迟 \(days) 天") {
                                    onPostpone(days)
                                    dismiss()
                                }
                            }
                        }
                    }

                    BufferTextField(placeholder: "备注：为什么做、做到什么程度算完", text: $note, multiLine: true)
                }
                .padding(20)
            }
            .scrollIndicators(.hidden)
            .navigationTitle(fuzzy == nil ? "新建缓冲事项" : "缓冲事项")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(fuzzy == nil ? "放进缓冲池" : "保存") {
                        onSave(title.trimmingCharacters(in: .whitespaces), note, earliest, latest, tagID)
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
                    if let onComplete, fuzzy?.status == FuzzyStatus.active {
                        Button("完成了") {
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

    // MARK: 预览卡

    private var preview: some View {
        let tone = Brand.waterTone(stage)
        return ZStack(alignment: .topLeading) {
            tone.pale
            TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { timeline in
                Canvas { context, size in
                    drawPreviewWaves(context: &context, size: size,
                                     progress: max(progress, 0.08),
                                     time: timeline.date.timeIntervalSinceReferenceDate,
                                     water: tone.water, deep: tone.deep)
                }
            }
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(alignment: .firstTextBaseline, spacing: 2) {
                        Text(stage == .overdue ? "\(max(Int(Clock.epochDay(today) - latest), 0))" : "\(max(Int(latest - Clock.epochDay(today)), 0))")
                            .font(.system(size: 40, weight: .heavy, design: .rounded))
                            .foregroundStyle(Brand.ink)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                        Text(stage == .overdue ? "天前" : "天")
                            .font(.system(size: 12))
                            .foregroundStyle(Brand.ink.opacity(0.6))
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                    }
                    Text(stage.hint)
                        .font(.system(size: 11))
                        .foregroundStyle(Brand.ink.opacity(0.55))
                }
                Spacer()
                Circle()
                    .strokeBorder(Color.white.opacity(0.85), lineWidth: 2)
                    .frame(width: 24, height: 24)
            }
            .padding(14)
        }
        .frame(height: 132)
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
    }

    private func drawPreviewWaves(context: inout GraphicsContext, size: CGSize,
                                  progress: Double, time: TimeInterval,
                                  water: Color, deep: Color) {
        let w = size.width, h = size.height
        let surface = h * (1 - CGFloat(progress))
        let amplitude = min(5, h * 0.055)
        let wavelength = max(w * 1.25, 1)

        func wave(_ offsetY: CGFloat, _ shift: CGFloat) -> Path {
            var path = Path()
            var x: CGFloat = 0
            path.move(to: CGPoint(x: 0, y: surface + offsetY))
            while x <= w {
                let angle = (x / wavelength) * .pi * 2 + shift + CGFloat(time * 0.55)
                path.addLine(to: CGPoint(x: x, y: surface + offsetY + amplitude * sin(angle)))
                x += 3
            }
            path.addLine(to: CGPoint(x: w, y: h + amplitude))
            path.addLine(to: CGPoint(x: 0, y: h + amplitude))
            path.closeSubpath()
            return path
        }

        context.fill(wave(-amplitude * 0.7, 0.85), with: .color(deep.opacity(0.72)))
        context.fill(wave(0, 0), with: .color(water.opacity(0.9)))
    }

    // MARK: 窗口日期

    private func windowField(title: String, day: Binding<Int64>) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(title)
                .font(.system(size: 11))
                .foregroundStyle(Brand.ink.opacity(0.45))
            Text(Clock.dayTextWithWeekday(day.wrappedValue))
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(Brand.ink.opacity(0.9))
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background {
            RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Color.white.opacity(0.24))
        }
        .overlay {
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(Color.white.opacity(0.32), lineWidth: 0.8)
        }
        .overlay {
            DatePicker("", selection: Binding(
                get: { Clock.civilDate(day.wrappedValue) },
                set: { day.wrappedValue = Clock.epochDay($0) }
            ), displayedComponents: [.date])
            .labelsHidden()
            .opacity(0.02)
        }
    }

    // MARK: 初始化

    private func apply(_ span: Span) {
        let window = FuzzyParser.apply(span, today: Clock.epochDay(today))
        earliest = window.0
        latest = window.1
    }

    private func loadOnce() {
        guard !loaded else { return }
        loaded = true
        if let fuzzy {
            title = fuzzy.title
            note = fuzzy.note
            earliest = Int64(fuzzy.earliestEpochDay)
            latest = Int64(fuzzy.latestEpochDay)
            tagID = fuzzy.tagID
        } else {
            apply(FuzzyParser.defaultSpan)
        }
    }
}
