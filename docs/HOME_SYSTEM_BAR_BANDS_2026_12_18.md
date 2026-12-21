# Home top/bottom dark bands — 18 December 2026

## Cause

The Home draw overlay assumed its local top/bottom were the window's system-bar
edges. A held prayer/sync banner displaces and resizes that surface inside
`PullToSyncContainer`, which also consumes its layout inset. Painting another
full top inset inside the displaced sheet creates a dark strip below the
banner. The same assumption can place bottom protection inside content that
already ends above the gesture area. SafeDrawing also includes more than just
system bars and is not an appropriate mask size when the keyboard is involved.

## Correction

- Measure Home's actual top in window coordinates and the root window height.
- Intersect the real status/navigation-bar regions with the measured surface.
  Paint only their overlap, translated back into local drawing coordinates.
- Use explicit statusBars/navigationBars insets for the masks; preserve the
  existing SafeDrawing/layout inset contracts elsewhere.
- Retain scrolled-feed opacity/contrast behavior and the normal feed canvas
  color. Keep the opening artwork clear. Expanded reader protection remains
  limited to the actual gesture area; it cannot paint an extra internal strip.
- No changes to prayer calculations/detection, marks, notifications, playback,
  widget appearance, recommendations, or reading content/progress.

## Verification

Regression checks cover banner displacement, content already inset at both
edges, partial overlaps, translated surfaces, unknown geometry, hidden bars,
and the original edge-to-edge protection. Native Compose pixel checks verify
that the first/last reading pixels remain untouched when already outside the
bars, that real gesture areas remain protected, and that showing/dismissing a
banner does not leave a second strip.

Build, installation, and physical banner-state verification are tracked
separately in `work/reading_row_fix/dark-bands-20261218/`.

`checks-v2.log` completed successfully: 75 selected regression checks, no
failures/errors/skips, and demoDebug APK assembly. The pixel checks use the
project's native Robolectric capture path and exact pixel assertions, not
baseline replacement. The initial Android PixelCopy capture method timed out
in this test environment; no product assertions were removed or weakened.

Tested APK SHA-256:
`b431c2c9545efed4a45c8acf0919660c96ccc069ffa0ae6dbbe637f8075e21ab`.
Salah model and normalization assets match their prior hashes inside the APK.
The initial wait for the Samsung expired without installation. After the user
reconnected it, installation succeeded on Samsung `R5GYC5FPXWT` at 19:34 local
time and the installed APK hash matched. Existing preferences/DataStore files,
training recordings, and DND matched across installation. Evidence is in
`work/reading_row_fix/dark-bands-20261218/install-20261218-193420/`.
Physical banner-state visual validation remains pending; no other device was
targeted.

## Follow-up: transparent network/status bar

The user's 19:40 screenshot confirmed that the first correction still left a
dark fill in the *actual* network/status bar. That was intentional in the first
revision's readability policy, but did not match the requested full-bleed look.

Normal Home now paints no opaque system-bar fill. Instead its scrolling
foreground is clipped outside the real status/gesture regions, leaving the
separate Home backdrop continuous. Expanded readers retain only their actual
gesture-area canvas. The existing window-coordinate/banner overlap calculation
is retained; no settings, reader content or navigation state is changed.

Two additional native pixel regressions compare the real backdrop against both
system-bar regions, with and without a displaced banner, while asserting that
the readings remain visible immediately outside those regions. A further
contract test prevents normal Home from opting back into opaque bar painting.

`checks-transparent-bars.log` passed: 78 selected checks, no failures/errors/
skips, plus APK assembly. Tested APK SHA-256:
`da8feae22e3a82c2cb021468b2976aaa446848adc0f5f3e35164a8d9afaae992`.
Artifacts are under `transparent-bars/` within the work directory above.
After reconnection, the follow-up installed at 19:55 local time on Samsung
`R5GYC5FPXWT`. Installed hash, unchanged preferences/DataStore, recordings and DND
were verified. Evidence is in
`transparent-bars/install-20261218-195546/`. A normal Home launch was requested
for screenshot validation, but Home was not visible (possibly keyguard); no
unlock was attempted and no unrelated screen was captured. Actual on-device
status-bar continuity remains pending visual verification.
