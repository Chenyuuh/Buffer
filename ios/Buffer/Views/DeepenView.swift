import SwiftUI

/// Deepen = 专注（番茄钟）+ 习惯。右上角切换，位置和安卓对齐。
struct DeepenView: View {
    @EnvironmentObject private var settings: AppSettings
    @Binding var habitsMode: Bool
    @Binding var focusSchedule: ExactEvent?
    var onEditHabit: (Habit?) -> Void

    @Namespace private var thumbSpace

    var body: some View {
        VStack(spacing: 0) {
            HStack(alignment: .center) {
                Text("Deepen")
                    .font(.system(size: 32, weight: .bold))
                    .tracking(-0.6)
                    .foregroundStyle(Brand.ink)
                Spacer(minLength: 8)
                switcher
            }
            .padding(.horizontal, 18)
            .padding(.top, 10)
            .padding(.bottom, 8)

            if habitsMode {
                HabitsView(onEdit: onEditHabit)
                    .transition(.opacity)
            } else {
                PomodoroView(scheduleToStart: $focusSchedule)
                    .environmentObject(settings)
                    .transition(.opacity)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .animation(.spring(response: 0.34, dampingFraction: 0.86), value: habitsMode)
    }

    private var switcher: some View {
        HStack(spacing: 0) {
            segment("专注", active: !habitsMode) { habitsMode = false }
            segment("习惯", active: habitsMode) { habitsMode = true }
        }
        .padding(3)
        .frame(width: 132, height: 36)
        .glassPanel(in: Capsule(), tier: .thin)
    }

    private func segment(_ title: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button {
            Haptics.tick()
            withAnimation(.spring(response: 0.36, dampingFraction: 0.78)) {
                action()
            }
        } label: {
            Text(title)
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(active ? Brand.greenDeep : Brand.ink.opacity(0.5))
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background {
                    if active {
                        Capsule()
                            .fill(Brand.green.opacity(0.16))
                            .matchedGeometryEffect(id: "deepenThumb", in: thumbSpace)
                    }
                }
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
