# iOS 26 continued prayer sensor experiment

## Scope

Explicitly started, finite **diagnostic** sessions using Apple's
`BGContinuedProcessingTask`. This is not always-on prayer detection and not a
claim that Core Motion works while the screen is locked. A real iPhone is
required to establish that behavior.

On iOS 26+, open prayer settings → Automatic prayer estimates → **Background
sensor experiment** → **Start sensor experiment**. Older iOS versions retain
foreground-only monitoring and show the experiment as unavailable. No session
starts automatically, from a reminder, or after an app restart.

## Behavior

- The native host registers its permitted task identifier at launch and submits
  with `.fail` strategy. A task that cannot start immediately is refused, not
  queued to collect unrelated future motion. An unstarted request times out.
- Core Motion accelerometer and gyro samples run through the existing bounded,
  timestamp-paired 50Hz windower and corrected shared geometric detector.
- The system's task Live Activity displays actual paired-window processing
  progress. Its work budget is 9,000 windows, with a separate 15-minute runtime
  cap. There is no expected prayer/rak'ah target or fabricated heartbeat progress.
- Status explicitly distinguishes app active/inactive. That is not proof that
  the phone is locked. Zero/stopped samples never become inferred prayer data.
- Missing paired input for three seconds ends the session. A hardware timeline
  gap over two seconds latches an interruption even if callbacks resume before
  the watchdog runs. Old callbacks cannot revive a stopped session.
- Stop, sensor error, submission refusal and OS expiration/cancellation stop
  sensors/timers and release the task. Force-quitting is handled by iOS; sessions
  are never resurrected by this app.
- Ordinary foreground monitoring pauses while the experiment owns the sensors,
  and resumes only if already enabled and the app is active. Opening Training
  Lab stops the experiment; an experiment cannot start while the Lab is open.
- No raw training file, labels, prayer completion mark, model asset, Focus/DND,
  location, audio, saved foreground preference or notification permission is
  changed. The system task indicator is separate from the existing prayer-time
  Live Activity. No GPU entitlement, silent audio or location keep-alive is used.

## Verification

Tests cover fresh paired progress, absence of a gyro stream, stale input,
interrupted/resumed hardware timelines and stillness without invented counts.
Kotlin source/Swift API compilation is separate from scheduling behavior.

Physical-device acceptance must check iOS 26+ Start/Stop, denied Motion access,
screen lock/unlock without a debugger, OS cancellation, no-sample interruption,
app switching, force-quit and Training Lab exclusion. Inspect actual sample
counts/timestamps; a visible Live Activity alone is **not** a passing test.
These checks do not require repeating a prayer. Classification accuracy remains
a separate experimental validation problem.

Implemented checks passed: 193 shared JVM tests (one optional private replay
skipped), four new sensor-adapter tests on the iOS simulator, shared simulator
framework compilation/linking, and native coordinator type-checking against
Xcode 26.3 in Swift 5 and Swift 6 modes. The Swift import emits an existing Compose
header warning, not an error. Generated Xcode project membership, permitted
identifier and background mode were checked. A complete Xcode application build,
physical installation, OS task scheduling and locked-screen capture have **not**
been verified. Evidence: `work/ios-continued-processing-verification.json` and
the adjacent build/type-check logs.

Apple reference:
https://developer.apple.com/documentation/backgroundtasks/performing-long-running-tasks-on-ios-and-ipados

## Floating user guide

The **User guide** button beside the experiment opens a native floating sheet.
Its header and Back/Next/Done controls reuse the app's `systemControlGlass`
component, extracted from the existing native controls rather than duplicating
the style. iOS 26 uses native Liquid Glass; older versions use the existing
material fallback. Reduce Transparency replaces glass with opaque system colors.
The instructional body always uses an opaque, scrollable reading panel.

Four shared-content steps cover starting, checking real samples, runtime and
lock-screen limitations, and stopping/reviewing. Opening, paging and dismissing
help never start or stop sensor capture or change preferences/prayer marks.
Native sheets supply modal accessibility behavior; controls have at least 48pt
touch targets, heading semantics, named dismissal, step focus, Dynamic Type and
large-detent presentation for accessibility text sizes. Paging adds no custom
motion. VoiceOver/focus return, large text, light/dark appearance and glass
contrast still need manual device/UI verification; source checks alone do not
establish accessibility conformance.
