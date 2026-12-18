# Home reading rows — 17 December 2026

## Evidence and scope

Code review, native Compose/Robolectric tests and the supplied Samsung screenshot/
UIAutomator hierarchy. This is not a complete accessibility audit. The original
phone capture is under `work/device_screen_audit/20261217-105351/`.
The Dua card occupied 413px while its native row reserved 661px, followed by the
normal spacing. Other rows had different amounts of unused height.

## Changes

- The swipe-row root measures the current reading card first and constrains the
  Material reveal children to that height. Cached reveal dimensions no longer
  determine the row's height after shorter translated content arrives.
- The overflow button moves out of the passage to the source/citation header.
  The header has a stable 48dp minimum height; revealing the button cannot alter
  the passage width, line breaks or row height. The custom exclusion-band text
  remeasurement is removed in favor of native TextView measurement and drawing.
- The button is hidden at rest. A press/hover reveals it with a short trailing-
  edge slide; after interaction it hides with a timeout that respects Android's
  accessibility setting. Open swipe trays, keyboard focus and touch exploration
  keep it available. Reduced-motion settings disable the animation.
- A first tap in the trailing 64dp reveals the action without navigating. Taps
  on the main content still read normally; vertical scrolling, horizontal swipe
  actions and long-press preview are preserved. Swipe-to-delete still requires
  an explicit Delete activation.
- The card exposes a named accessibility action to open its actions without
  requiring a hidden visual target. Detaching the row cancels timers, animations
  and accessibility listeners.
- Scrolled feed content gets opaque protection over the status/gesture-bar
  regions, following the existing backdrop transition. The artwork is still
  edge-to-edge at rest and immersive readers keep their existing behavior.
  Existing bottom clearance for the floating dock is retained rather than
  adding another large list spacer; content can still scroll behind its glass.

No content, citations, translations, fonts, bookmarks, dismissal history, prayer
marks, sensor detection, audio or user settings are rewritten by these changes.

## Verification boundaries

Tests cover native row sizing after text shrink, initial overflow visibility,
press/release timeout, stable passage geometry, actual tap delivery, keyboard
focus, trailing-edge reveal, native swipe actions, save/delete behavior,
long-press previews, vertical scrolling and system-bar protection calculations.
The keyboard test explicitly exits touch mode on the attached Robolectric root;
the instrumentation stub does not deliver that transition by itself. Click
assertions drain the native queue after ACTION_UP rather than checking before
View's posted click executes. Assertions and production focus behavior are not
disabled to accommodate those test-harness differences.

The simple detached-view text-shrink fixture did not reproduce the original
phone gap before the fix; the original measurement mismatch was confirmed on
the phone. Actual post-update phone bounds, Touch Exploration/TalkBack, hardware
keyboard behavior and light/dark/large-text appearance require device checks.
Do not call those verified solely from unit or screenshot tests.

Final scoped checks: **49 tests passed**, no failures or skips. Demo debug
assembly passed. Tested APK SHA-256:
`7a7513c12520944754a5bed96c0ac83b3c8d608a0e962f1a6b3e8df6a7b49af6`.
The APK is pinned at `work/reading_row_fix/tested-app-demo-debug.apk`.
The Samsung disconnected before installation; this update is **not installed**
and the original phone-gap case has not yet been checked on the new build.
