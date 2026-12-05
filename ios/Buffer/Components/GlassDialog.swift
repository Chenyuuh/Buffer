import SwiftUI

private struct CloseGlassDialogKey: EnvironmentKey {
    static let defaultValue: () -> Void = {}
}

extension EnvironmentValues {
    var closeGlassDialog: () -> Void {
        get { self[CloseGlassDialogKey.self] }
        set { self[CloseGlassDialogKey.self] = newValue }
    }
}

struct GlassDialog<Content: View>: View {
    var onClose: () -> Void
    @ViewBuilder var content: () -> Content

    var body: some View {
        GeometryReader { geometry in
            ZStack {
                Color.clear
                    .contentShape(Rectangle())
                    .onTapGesture(perform: onClose)
                    .accessibilityHidden(true)
                content()
                    .frame(width: max(1, min(geometry.size.width - 32, 440)))
                    .frame(maxHeight: max(1, geometry.size.height - 24))
                    .glassPanel(corner: 34, tier: .regular)
                    .environment(\.closeGlassDialog, onClose)
                    .accessibilityAddTraits(.isModal)
                    .accessibilityAction(.escape) { onClose() }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }
}

struct GlassDialogForm<Content: View, Actions: View>: View {
    var title: String
    @ViewBuilder var content: () -> Content
    @ViewBuilder var actions: () -> Actions
    @State private var contentHeight: CGFloat?

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(title)
                .font(.system(size: 28, weight: .semibold))
                .foregroundStyle(Brand.ink)
                .accessibilityAddTraits(.isHeader)
            ScrollView {
                content()
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { contentHeight = $0 }
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollIndicators(.hidden)
            .scrollDismissesKeyboard(.interactively)
            .frame(maxHeight: contentHeight ?? .infinity)
            actions()
        }
        .padding(20)
    }
}

struct GlassDialogButton: View {
    var title: String
    var primary = false
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(primary ? Color.white : Brand.ink)
                .frame(maxWidth: .infinity, minHeight: 48)
                .glassPanel(in: Capsule(), tint: primary ? Brand.green : .white,
                            tier: primary ? .solid : .thin, interactive: true)
        }
        .buttonStyle(PressableStyle(scale: 0.96))
    }
}
