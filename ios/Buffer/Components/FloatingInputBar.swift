import SwiftUI

/// 随手记的浮动输入条。
///
/// 真正的 `TextField` 留在卡片里、继续持有键盘焦点；这里只把同一份文字
/// 画成贴在键盘上方的胶囊 + 发送键，避免两个输入框抢焦点、也避免整页被顶。
/// 背景是一整条向上渐隐的高斯模糊，页面主体保持不动。
struct FloatingInputBar: View {
    var text: String
    var onSubmit: () -> Void

    private var canSubmit: Bool {
        !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        HStack(spacing: 8) {
            HStack(spacing: 0) {
                Text(text.isEmpty ? "随手记一句" : text)
                    .font(.system(size: 15))
                    .foregroundStyle(text.isEmpty ? Brand.ink.opacity(0.38) : Brand.ink)
                    .lineLimit(1)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 13)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Capsule().fill(Color.white.opacity(0.26)))
            .overlay(Capsule().strokeBorder(Color.white.opacity(0.34), lineWidth: 0.8))

            Button(action: onSubmit) {
                Image(systemName: "plus")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(.white)
                    .frame(width: 46, height: 46)
                    .background(Circle().fill(Brand.green.opacity(canSubmit ? 1 : 0.4)))
            }
            .buttonStyle(PressableStyle(scale: 0.94))
            .disabled(!canSubmit)
            .accessibilityLabel("添加随手记")
        }
        .padding(.horizontal, 16)
        .padding(.top, 24)
        .padding(.bottom, 10)
        .background {
            Rectangle()
                .fill(.ultraThinMaterial)
                .mask {
                    // 顶 24pt 渐隐进页面，底边贴住键盘不露硬边。
                    LinearGradient(stops: [
                        .init(color: .clear, location: 0),
                        .init(color: .black, location: 0.3),
                        .init(color: .black, location: 1)
                    ], startPoint: .top, endPoint: .bottom)
                }
        }
    }
}
