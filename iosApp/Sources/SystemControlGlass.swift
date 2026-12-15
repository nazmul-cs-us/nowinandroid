import SwiftUI

/// Shared by the existing native controls and the prayer guide sheet.
extension View {
    func systemControlGlass<S: InsettableShape>(in shape: S, interactive: Bool = true) -> some View {
        modifier(SystemControlGlass(shape: shape, interactive: interactive))
    }
}

private struct SystemControlGlass<S: InsettableShape>: ViewModifier {
    let shape: S
    let interactive: Bool
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency

    @ViewBuilder
    func body(content: Content) -> some View {
        if reduceTransparency {
            content.background(Color(uiColor: .secondarySystemGroupedBackground), in: shape)
                .overlay { shape.strokeBorder(Color.primary.opacity(0.2)) }
        } else if #available(iOS 26.0, *) {
            content.glassEffect(interactive ? .regular.interactive() : .regular, in: shape)
        } else {
            content.background(.regularMaterial, in: shape)
                .overlay { shape.strokeBorder(Color.primary.opacity(0.12)) }
                .shadow(color: .black.opacity(0.16), radius: 8, y: 3)
        }
    }
}
