import CoreMotion
import Shared
import UIKit

/// iOS records a bounded interval. The app only analyzes it after returning to the foreground.
@MainActor
final class SalahHistoryCoordinator: NSObject, @preconcurrency SalahHistoryProvider {
    static let shared = SalahHistoryCoordinator()
    private let defaults = UserDefaults.standard
    private let enabledKey = "prayerRecovery.enabled"
    private let untilKey = "prayerRecovery.requestedUntil"
    private let awayKey = "prayerRecovery.awaySince"
    private let scheduleKey = "prayerRecovery.times"
    private let queueKey = "prayerRecovery.pending"
    private let recorder = CMSensorRecorder()
    private var analysis: Task<Void, Never>?
    private var enabled: Bool { defaults.bool(forKey: enabledKey) }
    private var supported: Bool { CMSensorRecorder.isAccelerometerRecordingAvailable() }
    private var blocked: Bool {
        let status = CMSensorRecorder.authorizationStatus()
        return status == .restricted || status == .denied
    }

    func install() {
        SalahHistory.shared.register(provider: self)
        NotificationCenter.default.addObserver(self, selector: #selector(activate(_:)),
            name: UIApplication.didBecomeActiveNotification, object: nil)
        NotificationCenter.default.addObserver(self, selector: #selector(leave(_:)),
            name: UIApplication.didEnterBackgroundNotification, object: nil)
        publish(enabled ? "Checking motion access…" : "Off")
    }

    private func publish(_ message: String) {
        SalahHistory.shared.update(available: supported, enabled: enabled,
            message: supported ? message : "Motion history is unavailable on this device.")
    }

    func configureRecovery(enabled: Bool) {
        defaults.set(enabled, forKey: enabledKey)
        if enabled {
            resume()
        } else {
            analysis?.cancel()
            analysis = nil
            for key in [untilKey, awayKey, queueKey, scheduleKey] { defaults.removeObject(forKey: key) }
            publish("Off")
        }
    }

    @objc private func activate(_ notification: Notification) { resume() }

    @objc private func leave(_ notification: Notification) {
        analysis?.cancel()
        analysis = nil
        guard enabled, supported, !blocked else { return }
        // Mark the start before suspension so a cold launch can recover the same interval.
        defaults.set(Date(), forKey: awayKey)
        // The schedule published on relaunch may start on a different day or in a new time zone.
        defaults.set(PrayerNotificationCoordinator.shared.recoveryPrayerTimes(), forKey: scheduleKey)
    }

    private var pending: [DateInterval] {
        get {
            guard let data = defaults.data(forKey: queueKey) else { return [] }
            return (try? JSONDecoder().decode([DateInterval].self, from: data)) ?? []
        }
        set { defaults.set(try? JSONEncoder().encode(newValue), forKey: queueKey) }
    }

    private func resume() {
        guard enabled, supported else { return }
        guard !blocked else {
            configureRecovery(enabled: false)
            publish("Motion access is off. Allow Motion & Fitness in Settings, then enable recovery.")
            return
        }
        let now = Date()
        let until = defaults.object(forKey: untilKey) as? Date ?? .distantPast
        var intervals = pending.filter { now.timeIntervalSince($0.end) < 3 * 86_400 }
        if let start = defaults.object(forKey: awayKey) as? Date {
            let end = min(until, now)
            let earliest = max(start, now.addingTimeInterval(-3 * 86_400))
            if end.timeIntervalSince(earliest) >= 20 {
                let times = defaults.array(forKey: scheduleKey) as? [Date] ?? []
                intervals += Self.prayerWindows(start: earliest, end: end, prayers: times)
            }
            defaults.removeObject(forKey: awayKey)
            defaults.removeObject(forKey: scheduleKey)
        }
        pending = intervals
        let duration: TimeInterval = 12 * 3600
        if until.timeIntervalSince(now) < duration - 60 {
            recorder.recordAccelerometer(forDuration: duration)
            defaults.set(now.addingTimeInterval(duration), forKey: untilKey)
        }
        guard CMSensorRecorder.authorizationStatus() == .authorized else {
            publish("Waiting for Motion & Fitness permission.")
            return
        }
        let end = defaults.object(forKey: untilKey) as? Date ?? now
        let status = "Recording requested until " + DateFormatter.localizedString(from: end, dateStyle: .short, timeStyle: .short)
        analysis?.cancel()
        guard !intervals.isEmpty else { publish(status); return }
        recover(status: status)
    }

    // Join overlapping windows so Maghrib and Isha cannot produce duplicate reviews.
    // If no local schedule covers this date, use the ordered motion checks alone.
    private static func prayerWindows(start: Date, end: Date, prayers: [Date]) -> [DateInterval] {
        guard let first = prayers.first, let last = prayers.last,
              first <= start.addingTimeInterval(12 * 3600), last >= end.addingTimeInterval(-12 * 3600)
        else { return [DateInterval(start: start, end: end)] }
        var windows = [DateInterval]()
        for prayer in prayers {
            let lower = max(start, prayer.addingTimeInterval(-300))
            let upper = min(end, prayer.addingTimeInterval(7200))
            guard upper.timeIntervalSince(lower) >= 20 else { continue }
            if let previous = windows.last, lower <= previous.end {
                windows[windows.count - 1] = DateInterval(start: previous.start, end: max(previous.end, upper))
            } else {
                windows.append(DateInterval(start: lower, end: upper))
            }
        }
        return windows
    }

    private func recover(status: String) {
        publish("Checking recorded motion…")
        analysis = Task {
            let intervals = pending
            let worker = Task.detached(priority: .utility) { SalahMotionReplay.read(intervals) }
            let result = await withTaskCancellationHandler(operation: { await worker.value }, onCancel: { worker.cancel() })
            guard !Task.isCancelled, enabled, !blocked else { return }
            for estimate in result.estimates {
                SalahHistory.shared.review(startedAt: estimate.start, rakahs: estimate.count)
            }
            pending = result.retry
            // Apple documents a delivery delay of up to three minutes. Retry a
            // recent incomplete tail once, keeping the pending range across exits.
            if let latest = result.retry.map(\.end).max(), latest.timeIntervalSinceNow > -185 {
                publish("Waiting for recent motion data. Recovery will retry in a few minutes.")
                let delay = max(1, 186 + latest.timeIntervalSinceNow)
                do { try await Task.sleep(nanoseconds: UInt64(delay * 1e9)) } catch { return }
                guard !Task.isCancelled, enabled, !blocked else { return }
                recover(status: status)
            } else {
                publish(result.retry.isEmpty ? status : "Some motion history was unavailable. Reopen to retry. " + status)
            }
        }
    }
}

private struct SalahMotionReplay: Sendable {
    var estimates: [(start: Int64, count: Int32)] = []
    var retry: [DateInterval] = []

    static func read(_ intervals: [DateInterval]) -> Self {
        var result = Self()
        let recorder = CMSensorRecorder()
        for interval in intervals {
            let detector = RecordedSalahDetector()
            var cursor = interval.start
            var latest = Date.distantPast
            var missing = false
            while cursor < interval.end {
                if Task.isCancelled { return result }
                let end = min(cursor.addingTimeInterval(600), interval.end)
                // Bound autoreleased Core Motion objects even for a full night of 50 Hz samples.
                autoreleasepool {
                    guard let list = recorder.accelerometerData(from: cursor, to: end) else {
                        missing = true
                        return
                    }
                    var iterator = NSFastEnumerationIterator(list)
                    while let sample = iterator.next() as? CMRecordedAccelerometerData {
                        if Task.isCancelled { return }
                        let date = sample.startDate
                        guard date >= cursor && date < end else { continue }
                        latest = date
                        let g = sample.acceleration
                        detector.sample(timeMs: Int64(date.timeIntervalSince1970 * 1000), gx: g.x, gy: g.y, gz: g.z)
                    }
                }
                cursor = end
            }
            if missing || latest == .distantPast ||
                (interval.end.timeIntervalSinceNow > -185 && interval.end.timeIntervalSince(latest) > 1) {
                result.retry.append(interval)
                continue
            }
            for estimate in detector.finish() {
                result.estimates.append((estimate.startedAt, estimate.rakahs))
            }
        }
        return result
    }
}
