import Shared
import SwiftUI

extension Notification.Name {
    static let showPrayerSensorGuide = Notification.Name("showPrayerSensorGuide")
}

@MainActor
final class PrayerSensorGuidePresenter: NSObject, @preconcurrency PrayerSensorGuideProviding {
    static let shared = PrayerSensorGuidePresenter()
    func showGuide() { NotificationCenter.default.post(name: .showPrayerSensorGuide, object: nil) }
}

/// Native glass presentation only; guide content and ordering live in shared Kotlin.
struct PrayerSensorGuideSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @AccessibilityFocusState private var stepFocused: Bool
    @State private var index = 0
    private let guide = PrayerSensorGuide.shared

    var body: some View {
        VStack(spacing: 12) {
            HStack(alignment: .top, spacing: 12) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(guide.title).font(.title2.bold()).accessibilityAddTraits(.isHeader)
                    Text("Step \(index + 1) of \(guide.steps.count)").font(.subheadline)
                }
                Spacer(minLength: 0)
                Button { dismiss() } label: {
                    Text("Close").frame(minWidth: 48, minHeight: 48).contentShape(Rectangle())
                }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Close prayer monitoring guide")
                    .accessibilityHint("Only closes help. Any sensor session continues.")
                    .accessibilityIdentifier("prayer-guide-close")
            }
            .padding(16)
            .systemControlGlass(in: RoundedRectangle(cornerRadius: 24, style: .continuous), interactive: false)

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    Text(guide.notice).font(.subheadline.weight(.semibold))
                    Divider()
                    Text(guide.steps[index].title).font(.title3.bold())
                        .accessibilityAddTraits(.isHeader)
                        .accessibilityFocused($stepFocused)
                        .accessibilityIdentifier("prayer-guide-step-title")
                    Text(guide.steps[index].body).font(.body)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
            }
            .id(index) // Start each step at the top; no motion-heavy page transition.
            .background(Color(uiColor: .secondarySystemGroupedBackground),
                in: RoundedRectangle(cornerRadius: 24, style: .continuous))

            HStack(spacing: 12) {
                Button { index -= 1 } label: {
                    Text("Back").frame(minWidth: 72, minHeight: 48).contentShape(Capsule())
                }
                    .disabled(index == 0)
                    .accessibilityIdentifier("prayer-guide-back")
                    .systemControlGlass(in: Capsule())
                Spacer()
                Button {
                    if index == guide.steps.count - 1 { dismiss() } else { index += 1 }
                } label: {
                    Text(index == guide.steps.count - 1 ? "Done" : "Next")
                        .frame(minWidth: 72, minHeight: 48).contentShape(Capsule())
                }
                .accessibilityIdentifier("prayer-guide-next")
                .accessibilityHint(index == guide.steps.count - 1 ? "Only closes help. Any sensor session continues." : "Shows the next instruction.")
                .systemControlGlass(in: Capsule())
            }
            .buttonStyle(.plain)
            .font(.headline)
        }
        .foregroundStyle(.primary)
        .padding(16)
        .background(Color(uiColor: .systemGroupedBackground).opacity(reduceTransparency ? 1 : 0.12))
        .presentationDetents(dynamicTypeSize.isAccessibilitySize ? [.large] : [.medium, .large])
        .presentationDragIndicator(.visible)
        .modifier(FloatingGuidePresentation())
        .onChange(of: index) { _ in stepFocused = true }
    }
}

private struct FloatingGuidePresentation: ViewModifier {
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @ViewBuilder func body(content: Content) -> some View {
        if #available(iOS 16.4, *) {
            content.presentationCornerRadius(28)
                .presentationBackground(reduceTransparency ? Color(uiColor: .systemGroupedBackground) : .clear)
        } else {
            content
        }
    }
}
