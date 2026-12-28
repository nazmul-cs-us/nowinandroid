import Shared
import SwiftUI
import UIKit

extension Notification.Name {
    static let openPrayerLiveActivity = Notification.Name("openPrayerLiveActivity")
    static let openFamily = Notification.Name("openFamily")
}

@MainActor
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        application.registerForRemoteNotifications()
        FamilySystemCalls.shared.start()
        SalahContinuedProcessingBootstrap.install()
        SalahHistoryCoordinator.shared.install()
        return true
    }

    func application(
        _ application: UIApplication,
        didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data
    ) {
        PrayerNotificationCoordinator.shared.didRegisterForRemoteNotifications(
            deviceToken: deviceToken
        )
    }

    func application(
        _ application: UIApplication,
        didFailToRegisterForRemoteNotificationsWithError error: Error
    ) {
        PrayerNotificationCoordinator.shared.didFailToRegisterForRemoteNotifications(error: error)
    }
}

/// Application entry point.
///
/// Deliberately thin. This is a host for shared Kotlin, not a place for logic —
/// anything that decides behaviour belongs in `shared/` where both platforms get
/// it. The screen itself is Compose, written once in `shared/commonMain`.
@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @Environment(\.scenePhase) private var scenePhase
    @State private var showingStartup = !ProcessInfo.processInfo.arguments.contains { $0.hasPrefix("--start-") }
    @State private var showingPrayerSensorGuide = false
    @AppStorage("ios_dark_theme_config") private var savedDarkTheme = "FOLLOW_SYSTEM"

    private var appPreferredColorScheme: ColorScheme? {
        if savedDarkTheme == "LIGHT" {
            return .light
        }
        if savedDarkTheme == "DARK" {
            return .dark
        }
        return nil
    }

    init() {
        IosComposeRootKt.SetHomeHeaderEntranceReady(ready:
            ProcessInfo.processInfo.arguments.contains { $0.hasPrefix("--start-") })
        CelestialNativeBridgeKt.RegisterCelestialNativeViewProvider(
            provider: CelestialNativeViewProvider.shared
        )
        if #available(iOS 26.0, *) {
            DesktopGlass_iosKt.RegisterDesktopGlassViewProvider(provider: DesktopGlassViewProvider())
        }
        // Proves the framework is linked and shared code executes, before any UI
        // draws. Appears in the Xcode console via NSLog.
        SharedFramework.shared.logSmokeTest()
        PrayerNotificationCoordinator.shared.start()
        PrayerSensorGuide.shared.register(provider: PrayerSensorGuidePresenter.shared)
    }


    var body: some Scene {
        WindowGroup {
            ZStack {
                NativePrayerTabsView()
                    .disabled(showingStartup || showingPrayerSensorGuide)
                if showingStartup {
                    StartupSparkView {
                        withAnimation(.easeOut(duration: 0.25)) { showingStartup = false }
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                            IosComposeRootKt.SetHomeHeaderEntranceReady(ready: true)
                        }
                    }
                    .ignoresSafeArea(.container)
                    .transition(.opacity)
                    .zIndex(10)
                }
            }
                .modifier(FamilyCallPresentation())
                .onReceive(NotificationCenter.default.publisher(for: .showPrayerSensorGuide)) { _ in
                    showingPrayerSensorGuide = true
                }
                .sheet(isPresented: $showingPrayerSensorGuide) { PrayerSensorGuideSheet() }
                .preferredColorScheme(appPreferredColorScheme)
        .onReceive(NotificationCenter.default.publisher(for: Notification.Name("sharedBarAppearanceChanged"))) { notification in
            guard let value = notification.object as? String else { return }
            let fields = value.split(separator: ":")
            guard fields.count == 2, let owner = Int(fields[0]) else { return }
            NativeAppearanceBridge.shared.update(owner: owner, lightIcons: fields[1] == "system" ? nil : fields[1] == "true")
        }
                .onOpenURL { url in
                    guard url.scheme == "deenly" else { return }
                    if url.host == "family-call" {
                        NotificationCenter.default.post(name: .openFamily, object: nil)
                        if let id = FamilyCallLink().callId(input: url.absoluteString) {
                            Task { if !(await FamilyStore.shared.resumeForPush(id)) { FamilyStore.shared.message = "This call is no longer ringing. Open Family to call back." } }
                        }
                        return
                    }
                    guard url.host == "prayer-times" else { return }
                    IosComposeRootKt.OpenPrayerTimesFromLiveActivity()
                    NotificationCenter.default.post(name: .openPrayerLiveActivity, object: nil)
                }
                .onAppear { FamilyStore.shared.activityChanged(scenePhase == .active) }
                .onReceive(NotificationCenter.default.publisher(for: UIApplication.protectedDataDidBecomeAvailableNotification)) { _ in
                    FamilyStore.shared.restoreSavedSession()
                }
                .onChange(of: scenePhase) { phase in
                    FamilyStore.shared.activityChanged(phase == .active)
                    if phase == .active {
                        PrayerNotificationCoordinator.shared.refresh()
                    }
                }
        }
    }
}

@available(iOS 26.0, *)
@MainActor
private final class DesktopGlassViewProvider: NSObject, @preconcurrency DesktopGlassViewProviding {
    func createGlass(cornerRadius: Double) -> UIView {
        let view = UIVisualEffectView(effect: UIGlassEffect(style: .regular))
        view.cornerConfiguration = .corners(radius: .fixed(cornerRadius))
        view.isUserInteractionEnabled = false
        return view
    }
}

private struct StartupSparkView: UIViewControllerRepresentable {
    let onFinished: () -> Void
    func makeUIViewController(context: Context) -> UIViewController {
        IosComposeRootKt.DeenlyStartupViewController(onFinished: onFinished)
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) { }
}
