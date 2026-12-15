# Android User guide glass

The existing contextual **User guide** now uses the app's existing
`io.github.kyant0:backdrop:1.0.6` implementation for its floating header and
navigation controls. It is not an iOS-only feature or a second help flow.
No new graphics dependency, sensor listener or animated tilt effect is added.

`AppGuideGlassLayer` captures the page separately from the spotlight scrim and
guide, avoiding a backdrop that recursively samples its own glass. The app-wide
walkthrough and the reciter browser use separate local captures, so the reciter
sheet samples its own content rather than the window underneath it.

The shared guide accepts a platform renderer via `LocalAppGuideGlassRenderer`.
Android versions before API 31, and hosts without a renderer, keep an opaque
Material fallback.

## Correction after device feedback

The first device screenshot looked like a frosted white card: an opaque outer
Surface still covered the page and the inset panels used 82–88% tint. The user
rejected that appearance. The corrected renderer now owns the **whole** rounded
floating plate, not just two inset rectangles. There is no opaque outer Surface.

It uses the existing library's live backdrop with 3dp blur and a 20dp/32dp
depth-enabled lens. Surface tint drops to 20% light / 38% dark. A separate
translucent reading wash (50% light / 26% dark) maintains text separation without
restoring the solid white card. The header and controls are lightly outlined
parts of the same glass plate rather than separately frosted cards.

The existing navigation appearance sampler selects light/dark ink from the
actual page under the guide, with hysteresis. Its 12×4-pixel readback runs only
while the plate is composed and the lifecycle is resumed; it uses no motion
sensors. This is live lens refraction, not an opaque background with a glass
label. Actual contrast and appearance still require device checks on varied
artwork; the translucency values alone are not a contrast certification.

The existing touch-through spotlight, navigation, visits, acknowledged steps,
opt-out, replay, single-guide ownership, scrolling, IME/safe-area positioning
and five-tab navigation remain in place. Back, Next/Done and Skip retain their
existing actions and have a minimum 48dp target. This style update does not
reset guide progress or enable help when the user has disabled it, and does not
alter prayer detection, recordings, marks, volumes, audio or permissions.

Verification includes the existing walkthrough and reciter regressions plus an
Android-library-backed render/navigation test. Device appearance, TalkBack and
glass contrast require separate manual verification; compilation and Compose
tests are not a complete accessibility audit.

## First build and installation (before the appearance correction)

All 80 scoped Android tests passed, including 16 guide tests and the reciter
regressions. The new library-backed test renders the real glass panel and
checks Next/Back/Skip behavior. Its screenshot is
`app/build/outputs/app-guide/android-glass-user-guide.png` (Compose/Robolectric,
not a phone screenshot).

Installed on Samsung `R5GYC5FPXWT` only. Installed APK SHA-256 matches the tested
build: `068d4b51100d74ef9e5ac9146532ab4418f4268cd2d41c8e2bd96194c3f9937a`.
Immediately after update, all 30 existing preference files, three raw recordings
and 19 protected static-file hashes matched the fresh snapshot; alarm settings
and DND were unchanged. App startup was observed without a fatal exception.
The guide was not restarted or force-enabled to manufacture a device screenshot.
Installation evidence is under
`work/android_glass_guide/install_20261215-193852/`.

## Corrected lens build

All 81 scoped Android tests passed, including a regression requiring the renderer
to own the entire 24dp floating plate (rather than opaque inset-only panels).
The corrected APK was installed on the same Samsung with SHA-256
`a86442d281b7871d4309456be3f778e5a0f2598f881ae120020a1bd6c4713c8c`.
Existing preference-file hashes, raw recordings, alarm and DND matched the
fresh pre-install snapshot. Guide progress was not reset.

The actual Samsung screenshot now shows artwork and refracted content through
the guide, not the earlier solid white card. Evidence and screenshot:
`work/android_glass_guide/liquid_correction_20261215-195608/`.
This visual check is not a full contrast/TalkBack audit.

## Quieter visual refinement

Following the request for a more elegant presentation, the guide keeps the same
live lens but removes the two large outlined header/footer rectangles. A small
neutral capsule holds the step icon/count; dismissal is a quiet text action.
The primary navigation action becomes an individual rounded pill, with Back
remaining unobtrusive. Targets remain at least 48dp high.

Multi-step progress is thinner and lower-contrast; a one-step tip omits the
redundant full-width progress bar. The reading area has calmer title hierarchy
and more internal breathing room, while the outer plate has a finer rim.
Navigation callbacks, acknowledgment logic and saved progress are unchanged.

All 82 scoped Android tests passed for the refined version, including the
single-step Close/Done and minimum touch-target regression. Installed on
Samsung `R5GYC5FPXWT` with tested APK SHA-256
`8dc5cd38cc83eb711b9af83f917484287003d83da359f90c558eab812f4d4265`.
Fresh before/after checks preserved all 30 existing preference files, three
recordings, 19 protected static files, guide progress, alarm settings and DND.
Evidence: `work/android_glass_guide/refined_20261215-200540/`.
