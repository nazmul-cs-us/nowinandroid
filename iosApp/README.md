# iOS and Apple Silicon

## Generate the project after cloning

Install Xcode, JDK 21, and XcodeGen, then run from the repository root:

```sh
brew install xcodegen git-lfs
git lfs install
git submodule sync --recursive
git submodule update --init --recursive -- third_party/compose-cupertino
git lfs pull
cd iosApp
xcodegen generate && open iosApp.xcodeproj
```

The database copies under `app/src/main/assets/databases/` are excluded from
Git. An optional source directory includes only the three supported databases
when present, so fresh clones can generate and build the project without missing
resource copy steps. (`optional: true` on individual files only suppresses
XcodeGen's validation; it still creates copy steps for absent files.)
If genuine local copies exist, XcodeGen includes them; regenerate the
project after adding them. Do not create empty database placeholders.

Quran and Quranic Duas have manifest-backed runtime downloads; first use
requires internet when no bundled/cache copy exists. Fortress v2 currently has
no matching published manifest entry. Restore
`app/src/main/assets/databases/fortress_of_the_muslim_v2.db` from your asset
backup, or rebuild it from the repository root with:

```sh
mkdir -p app/src/main/assets/databases
python3 scripts/build_fortress_v2.py
cd iosApp
xcodegen generate
```

The Fortress builder requires internet and prints any failed chapter downloads;
check its output before using the resulting database. Project generation alone
does not verify content availability or complete an Xcode build.

The on-device AI runner uses CPU inference in the iOS Simulator. Simulator
Metal residency-set allocation can abort during model loading, especially with
Metal API validation enabled. Physical devices retain llama.cpp's default GPU
selection. CPU inference in the simulator can take longer than on a device.

## iPad and Apple Silicon Macs

Deenly uses the existing iOS app on Apple Silicon Macs through Apple's
"Designed for iPad" support. The app target explicitly enables
`SUPPORTS_MAC_DESIGNED_FOR_IPHONE_IPAD` and includes the iPad device family.
It uses the iOS arm64 frameworks, including Shared and llama; no macOS or
Mac Catalyst framework slices are needed for this route. Intel Macs are not
supported.

On an Apple Silicon Mac with Xcode, the project's JDK, and XcodeGen installed:

```sh
cd iosApp
xcodegen generate
xcodebuild -project iosApp.xcodeproj -scheme iosApp -showdestinations
xcodebuild -project iosApp.xcodeproj -scheme iosApp \
  -destination 'platform=macOS,variant=Designed for [iPad,iPhone]' \
  DEVELOPMENT_TEAM=YOUR_TEAM_ID build
```

Alternatively, select **My Mac (Designed for iPad)** in Xcode and run the app
with your development signing team. Test window resizing, mouse and keyboard
navigation, Quran playback, location permission and manual city selection,
notifications, and on-device voice/AI features before releasing. Macs do not
provide the iPhone motion sensors or compass; posture recording and compass
heading need to handle unavailable hardware. Live Activities are subject to
the host's availability checks.

The app sizes itself to the current window, including Split View and Stage
Manager. Windows at least 600 points wide and 360 points tall show a leading
rail. The Voice button sits below the rail on tabs that support Voice. Smaller
windows use native tabs. Full-screen readers use the whole window with a
bounded reading column.

When the rail is visible, use ⌘1 for Home, ⌘2 for Saved, ⌘3 for Course, ⌘4
for Family, ⌘5 for Interests and ⌘6 for More. On Home, click a page indicator
to change insights. Select **Tune schedule** and click a prayer card to reveal
its minute controls. The dashboard stacks when two panes would crowd the
prayer cards at the current text size. Family shows chats beside the list
when at least 680 points remain after navigation.

Run the following checks on a landscape iPad simulator using the iosApp
scheme. The rotation check requires an iPad simulator that can rotate.

- `AndroidParityUITests.testDesktopHomePlacesPrayerTimesBesideInsights`
- `AndroidParityUITests.testWideWindowKeepsOneLeadingRailAcrossTabs`
- `AndroidParityUITests.testIPadKeepsSelectedInsightAcrossRotation`
- `AndroidParityUITests.testIPadReadersFillWindowWithReadableContent`
- `FamilyWindowUITests.testFamilyFitsWideWindowsWithOrWithoutASavedSession`

On a Mac, resize a window while reading a surah, composing a Family message,
and viewing Course or Interests. Verify that the selected content and draft
survive the transition to compact navigation.

For distribution, upload the signed iOS archive and enable Apple Silicon Mac
availability under **Pricing and Availability → iPhone and iPad Apps on Apple
Silicon Macs** in App Store Connect. This account setting must be checked
separately from the Xcode build setting. Validate the release on a real Mac
before claiming Mac compatibility in the store.

## Live Activity design and verification

The Live Activity follows Apple's guidance for concise, related content across
Lock Screen, expanded, compact, and minimal presentations:
https://developer.apple.com/design/human-interface-guidelines/live-activities

It shows one prayer, its adhan time, and a countdown labelled **Window ends in**.
The countdown targets the end of the configured prayer notification window
(`activeMinutes`), not the adhan itself or a religious ruling about a prayer's
latest permissible time. The progress indicator represents that same configured
window. All presentations share the teal tint, prayer-window information, and
one deep link to the prayer screen.

| Anatomy | Content | How iOS displays it |
| --- | --- | --- |
| Compact | Prayer name (symbol fallback) leading; live countdown trailing; 48pt slots aligned toward the camera | Typically one active Live Activity |
| Minimal | One centered countdown in a 40pt oval footprint | Multiple active Live Activities; also used in StandBy |
| Expanded | Identity leading, larger countdown trailing, adhan details and progress below the camera | Touch and hold compact or minimal |
| Lock Screen | Same identity/countdown anchors, shared details below, 14pt margin | Lock Screen banner; enlarged by the system in StandBy |

The system selects the presentation. The app does not create or manually switch
between four separate activities. The compact and minimal sizes stay within the
smaller reference dimensions in Apple's Specifications; actual device rendering
still needs checking.
There is no full app icon, precise location, full-day schedule, or percentage-based
claim about the best time to pray. Timer text uses a bounded system timer and a
reserved width instead of shrinking to tiny text or counting upward after expiry.

The app reconciles its current prayer on foreground entry even if the schedule
payload hasn't changed. It ends expired activities when it can execute and uses
`staleDate` to show an explicit outdated/ended state while suspended. A stale date
**does not end** a Live Activity, and a sleeping local task is not a reliable
background scheduler. Guaranteed ending while suspended or terminated requires
ActivityKit APNs end events; this local-only implementation doesn't configure a
per-activity push token when creating an activity.

On a Mac, generate the project and open `PrayerLiveActivityWidget.swift` in Xcode.
Its **Anatomy** preview entries use `ActivityAttributes.previewContext` for real
compact, minimal, expanded, and Lock Screen presentations (iOS 16.2+ previews).
These aren't hand-drawn island shapes or plain Lock Screen views. The remaining
previews cover upcoming, active-window, expired, stale, large-text, and
right-to-left content. Before release, build and test on iPhone:

- Leave Deenly to see compact; start a Timer or another Live Activity to check
  minimal; touch and hold the island to check expanded; lock the phone for the
  Lock Screen layout. Confirm taps still open the prayer screen.
- Check long prayer names, all supported languages, and a countdown near the
  eight-hour limit (three-digit minutes in compact/minimal) for clipping.
- Check light/dark appearances, Dynamic Type, VoiceOver, StandBy, and Always-On.
- Background the app across adhan and window expiry: labels must stay factual,
  timers must stop at zero, and stale content must not look like a fresh event.
- Resume with an unchanged schedule, change location, disable Live Activities,
  and confirm that the old activity is updated or ended appropriately.
- Tap every presentation and confirm it opens the prayer screen.

The source changes have not been built with Xcode in the Linux workspace.

## Push configuration

Family call provisioning, the shared contact profile, older-iOS native tabs,
voice-call layout and prayer Focus guidance are documented in the
[15 November parity follow-up](../docs/ANDROID_IOS_PARITY_2026_11_15.md).
The normal project uses in-app calls; native background incoming calls require
the optional `project-push.yml` build and server APNs configuration. Family
settings distinguish device registration from verified push delivery.

No APNs provider key, certificate, or backend credential belongs in this app.
The app only registers with APNs, stores token snapshots in `UserDefaults` under
`ios_prayer_push_token_snapshot`, and optionally sends the snapshot to an HTTPS
endpoint.

## Local and simulator builds

Generate and build without signing:

```sh
cd iosApp
xcodegen generate
xcodebuild -project iosApp.xcodeproj -scheme iosApp \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build
```

## Missing compose-cupertino submodule

The Gradle composite build needs the pinned `third_party/compose-cupertino`
submodule, including its `cupertino-adaptive` project. A plain clone without
submodule initialization can fail with `Project with path ':cupertino-adaptive'
not found in build ':compose-cupertino'`.

From the repository root:

```sh
git submodule sync --recursive
git submodule update --init --recursive -- third_party/compose-cupertino
```

The committed URL uses HTTPS so Git doesn't require SSH-key setup. The sync
command updates older checkouts that still remember the SSH URL. If Git reports
that it cannot access the repository, authenticate with an account that has
access to `nazmul-cs-us/compose-cupertino`. Keep the fork and pinned commit;
updating a submodule for setup should not switch to an unrelated upstream fork
or use `--remote`.

## Troubleshooting generated-project build errors

After pulling new Swift files or package changes, close Xcode and run
`cd iosApp && xcodegen generate`, then reopen `iosApp.xcodeproj`. Resolve packages
with `xcodebuild -resolvePackageDependencies -project iosApp.xcodeproj -scheme iosApp`.
The spec pins CocoaLumberjack to 3.8.5 because newer releases can require a higher
iOS deployment target than XMPPFramework declares. Keep this constraint when
resolving packages; changing only the app's deployment target does not fix the
dependency's own platform mismatch.

For device signing, set `DEVELOPMENT_TEAM = YOUR_TEAM_ID` in the uncommitted
`iosApp/Config/Local.xcconfig` (create the file if needed). All three app/extension
targets inherit this setting. Alternatively select the same Team for `iosApp`,
`PrayerLiveActivityExtension`, and `PrayerWidgetExtension` in Xcode's Signing &
Capabilities editor after generating the project.

If Xcode tries to copy `iosApp/AppIcon-1024.png` into
`PrayerLiveActivityExtension`, its generated project contains an obsolete or
locally edited resource reference. The current `project.yml` doesn't bundle an
app icon in that extension. Regenerate the project from the updated spec, rather
than creating another icon file or editing the generated `.pbxproj`.

From the repository root on your Mac:

```sh
bash scripts/build_ios_simulator.sh
```

This regenerates the project, builds the simulator scheme using a separate,
reusable Derived Data directory under `work/`, and saves the full build output in
`work/ios-simulator-build.log`. It doesn't delete your existing Xcode Derived
Data or disable previews. Open the generated `iosApp/iosApp.xcodeproj` afterward.

`Command Ld failed` alone doesn't identify a linker cause. If `__preview.dylib`
still fails, inspect the complete failed link step for `ld:` diagnostics and
share those lines with the failing command. `__preview.dylib` is part of Xcode's
Debug dylib layout, even in ordinary Debug builds; it doesn't by itself prove a
problem in a preview declaration. `ENABLE_DEBUG_DYLIB=NO` can bypass that layout
for an affected target, but also makes that executable target ineligible for
modern previews. Keep it enabled unless a confirmed compatibility issue calls
for that tradeoff. See Apple's documentation:
https://developer.apple.com/documentation/xcode/understanding-build-product-layout-changes

## Device configuration

Pass signing and backend values externally, either on the command line or in an
uncommitted `Config/Local.xcconfig`:

```xcconfig
DEVELOPMENT_TEAM = YOUR_TEAM_ID
APNS_ENVIRONMENT = development
SLASH = /
PRAYER_PUSH_BACKEND_URL = https:$(SLASH)$(SLASH)push.example.com/v1/apple-tokens
```

Use `APNS_ENVIRONMENT = production` with the production provisioning setup.
The Push Notifications capability, Live Activities capability, matching app and
extension identifiers, and provisioning profiles must exist in the Apple
Developer account. The backend separately requires an APNs provider key or
certificate and must route ordinary APNs, Live Activity update/end tokens, and
iOS 17.2 push-to-start tokens using Apple's required topics and payloads.

When `PRAYER_PUSH_BACKEND_URL` is a valid HTTPS URL, the app posts JSON containing
`bundleIdentifier`, `apnsDeviceToken`, `liveActivityTokens`, `pushToStartToken`,
and `updatedAt`. The endpoint should treat token replacement as an upsert. The
request intentionally has no embedded authorization header; add server-side
abuse controls or an app-attestation exchange if the endpoint is public.

### Embedded binary certificate mismatch on iPhone

All embedded extensions must use the **same signing certificate** as `iosApp`.
Select the same Team and Automatic signing for `iosApp`,
`PrayerLiveActivityExtension`, and `PrayerWidgetExtension`; check Debug build
settings for stale manual profile or distribution-certificate overrides. Set the
team in `Config/Local.xcconfig` so regeneration keeps it shared:

```xcconfig
DEVELOPMENT_TEAM = YOUR_TEAM_ID
CODE_SIGN_STYLE = Automatic
CODE_SIGN_IDENTITY[sdk=iphoneos*] = Apple Development
```

If the extensions are reported as **Ad Hoc Code Signed** while the parent has an
Apple Development certificate, close Xcode and run this from the repository root
on the Mac:

```bash
git pull --ff-only origin main
bash iosApp/tools/repair-device-signing.sh
open iosApp/iosApp.xcodeproj
```

The repair reads the actual app target's `DEVELOPMENT_TEAM` from Xcode's resolved
Debug device build settings. It shares that team with both extensions through a
managed block in the uncommitted `Config/Local.xcconfig`, selects automatic Apple
Development signing, enables required device signing, and clears manual profile
selectors for Debug device builds. It preserves other local settings, including
Release-specific provisioning, and regenerates `project.yml` for the personal-team
build. Repeated runs replace the same block. It does not read private keys,
re-sign existing binaries, or change certificates/profiles.

The generated app and both extension Debug targets now explicitly select Apple
Development signing through the `debugDeviceSigning` setting group in
`project.yml`. After regeneration, the repair asks Xcode for the resolved settings
of all three targets. It prints one PASS/FAIL line per target and fails if an
extension still resolves to ad hoc signing, the team differs, signing is disabled,
or a target is missing. A generated project alone does not establish that the
settings took effect. Share only these PASS/FAIL lines if verification fails.

If no generated project/team is available, supply the actual ten-character Team ID
shown in your Apple account/Xcode settings:

```bash
bash iosApp/tools/repair-device-signing.sh YOUR_TEAM_ID
```

Do not infer the Team ID from a signing certificate's display name or suffix.
The common `Config/Build.xcconfig` also explicitly selects development signing for
Debug device builds in all three targets. Simulator builds remain unsigned.

Regenerate the personal-team project with `xcodegen generate --spec project.yml`,
reopen it, select the iPhone and Debug configuration, and use Product → Clean
Build Folder before running. Regeneration removes target overrides made in the
generated project. Do not mix a manually signed extension with an automatically
signed parent. Each target has its own bundle ID/profile, while the certificate
must match. `project-push.yml` is reserved for paid APNs provisioning.

If all three resolved settings checks pass but Xcode still validates an older
ad hoc extension, build into a separate Derived Data directory from `iosApp/`:

```bash
xcodebuild -project iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination 'generic/platform=iOS' -derivedDataPath ../work/ios-device-signed \
  -allowProvisioningUpdates build
```

This uses the shared team and normal development signing, leaving the existing
Xcode Derived Data directory intact. Provisioning still needs the Apple account
configured in Xcode. A successful signed device build is required before claiming
that the certificate mismatch is resolved.

If it persists, expand the error to identify the embedded path, or inspect the
built `.app` on the Mac:

```bash
bash tools/check-embedded-signing.sh /path/to/Debug-iphoneos/iosApp.app
```

If the mismatched binary is `Shared.framework`, also run `./gradlew :shared:clean`
from the repository root, then rebuild in Xcode. This removes a previously signed
Kotlin framework so Gradle embeds/signs it with the current app identity.

This diagnostic reads public code-signing metadata and compares leaf certificate
fingerprints. It does not change certificates, provisioning profiles or keys.

Repair regression checks run with
`python3 -m unittest discover -s iosApp/tools -p test_repair_device_signing.py`.
They exercise team selection, local config preservation/idempotency and failure
handling with command fixtures. They do not establish a successful Xcode device
build or provisioning result; those must be checked on the Mac.
