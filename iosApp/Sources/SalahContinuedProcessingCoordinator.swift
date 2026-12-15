import BackgroundTasks
import CoreMotion
import Shared
import UIKit

/// Opt-in diagnostic, not an always-on background mode. Never plays audio or changes Focus.
@MainActor
enum SalahContinuedProcessingBootstrap {
    static func install() {
        if #available(iOS 26.0, *) {
            SalahContinuedProcessingCoordinator.shared.register()
        }
    }
}

@available(iOS 26.0, *)
@MainActor
final class SalahContinuedProcessingCoordinator: NSObject, @preconcurrency SalahContinuedProcessingProvider {
    static let shared = SalahContinuedProcessingCoordinator()
    private let motion = CMMotionManager()
    private var task: BGContinuedProcessingTask?
    private var engine: SalahContinuedSensorEngine?
    private var timer: Timer?
    private var identifier: String?
    private var generation = UUID()
    private var startUptime: TimeInterval = 0
    private var registered = false
    private let duration: TimeInterval = 15 * 60
    private var prefix: String { (Bundle.main.bundleIdentifier ?? "com.starception.submission") + ".salah-session" }

    func register() {
        guard !registered else { return }
        registered = BGTaskScheduler.shared.register(forTaskWithIdentifier: prefix + ".*", using: .main) { [weak self] task in
            MainActor.assumeIsolated {
                guard let self, let task = task as? BGContinuedProcessingTask else {
                    task.setTaskCompleted(success: false); return
                }
                self.begin(task)
            }
        }
        SalahContinuedProcessing.shared.register(provider: self)
        publish(false, registered ? "Ready · experimental, user-started sessions only." : "Background task registration failed; foreground monitoring remains available.")
    }

    func start() {
        guard registered, identifier == nil, UIApplication.shared.applicationState == .active else { return }
        guard motion.isAccelerometerAvailable, motion.isGyroAvailable else {
            publish(false, "Accelerometer and gyroscope are required; unavailable on this device."); return
        }
        generation = UUID()
        let id = prefix + "." + generation.uuidString
        identifier = id
        let request = BGContinuedProcessingTaskRequest(identifier: id, title: "Prayer sensor experiment",
            subtitle: "Checking sensor continuity · not verified prayer tracking")
        // A delayed start would no longer reflect the person's explicit session.
        request.strategy = .fail
        publish(true, "Requesting background runtime…")
        let token = generation
        do {
            timer = Timer.scheduledTimer(withTimeInterval: 10, repeats: false) { [weak self] _ in
                MainActor.assumeIsolated {
                    guard let self, self.generation == token, self.task == nil else { return }
                    self.finish("Background task did not start; use app-open monitoring.", success: false)
                }
            }
            try BGTaskScheduler.shared.submit(request)
        }
        catch { finish("iOS refused background runtime. Use app-open monitoring.", success: false) }
    }

    private func begin(_ task: BGContinuedProcessingTask) {
        guard task.identifier == identifier else { task.setTaskCompleted(success: false); return }
        timer?.invalidate(); timer = nil
        self.task = task
        let token = generation
        startUptime = ProcessInfo.processInfo.systemUptime
        engine = SalahContinuedSensorEngine(wallAnchorMs: Int64(Date().timeIntervalSince1970 * 1000),
            sensorAnchorNs: nowNs())
        // Real work units only: paired 100ms sensor windows, never a rak'ah target
        // or elapsed-time heartbeat masquerading as analysis progress.
        task.progress.totalUnitCount = 9000
        task.expirationHandler = { [weak self] in
            Task { @MainActor in
                guard self?.generation == token else { return }
                self?.finish("Stopped by iOS or cancelled in the system activity.", success: false)
            }
        }
        motion.accelerometerUpdateInterval = 0.02
        motion.gyroUpdateInterval = 0.02
        motion.startAccelerometerUpdates(to: .main) { [weak self] data, error in
            MainActor.assumeIsolated {
                guard let self, self.generation == token else { return }
                if error != nil { self.finish("Motion access failed; session stopped.", success: false); return }
                guard let data else { return }
                self.engine?.accelerometer(timeNs: Int64(data.timestamp * 1e9), x: data.acceleration.x,
                    y: data.acceleration.y, z: data.acceleration.z, arrivalNs: self.nowNs())
            }
        }
        motion.startGyroUpdates(to: .main) { [weak self] data, error in
            MainActor.assumeIsolated {
                guard let self, self.generation == token else { return }
                if error != nil { self.finish("Motion access failed; session stopped.", success: false); return }
                guard let data else { return }
                self.engine?.gyroscope(timeNs: Int64(data.timestamp * 1e9), x: data.rotationRate.x,
                    y: data.rotationRate.y, z: data.rotationRate.z, arrivalNs: self.nowNs())
            }
        }
        timer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { guard self?.generation == token else { return }; self?.checkHealth() }
        }
        publish(true, "Waiting for paired motion samples · background support unverified.")
    }

    private func checkHealth() {
        guard let engine, let task else { return }
        if let failure = engine.failureMessage { finish(failure, success: false); return }
        let elapsed = ProcessInfo.processInfo.systemUptime - startUptime
        let age = engine.lastWindowArrivalNs == 0 ? elapsed : Double(nowNs() - engine.lastWindowArrivalNs) / 1e9
        guard age <= 3 else { finish("Sensor input stopped for over 3 seconds; no continued-capture claim.", success: false); return }
        task.progress.completedUnitCount = min(task.progress.totalUnitCount, engine.processedWindows)
        let message = "\(engine.processedWindows) paired windows analyzed · \(engine.observedRakahs) experimental rak’ahs · " +
            (UIApplication.shared.applicationState == .active ? "app active" : "app inactive")
        publish(true, message)
        task.updateTitle("Prayer sensor experiment", subtitle: message)
        if elapsed >= duration || engine.processedWindows >= 9000 { finish("Session limit reached.", success: true) }
    }

    func stop() { finish("Stopped by you.", success: true) }
    private func finish(_ reason: String, success: Bool) {
        generation = UUID() // Ignore already queued callbacks from the old session.
        timer?.invalidate(); timer = nil
        motion.stopAccelerometerUpdates(); motion.stopGyroUpdates()
        let summary = engine.map { " \($0.processedWindows) windows analyzed; \($0.observedRakahs) experimental rak’ahs. Nothing marked complete." } ?? ""
        engine = nil
        let oldTask = task; task = nil
        let oldID = identifier; identifier = nil
        oldTask?.setTaskCompleted(success: success)
        if let oldID { BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: oldID) }
        publish(false, reason + summary)
    }
    private func publish(_ running: Bool, _ message: String) {
        SalahContinuedProcessing.shared.update(available: registered, running: running, message: message)
    }
    private func nowNs() -> Int64 { Int64(ProcessInfo.processInfo.systemUptime * 1e9) }
}
