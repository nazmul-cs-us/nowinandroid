# Full widget catalog review — 18 December 2026

## Evidence and scope

Scrolled the Samsung launcher's complete Deenly list of 17 providers, without
adding, removing or resizing a placed widget. Original captures and hierarchy
files are in `work/widget_screen_audit/all-widgets-20261218/` (captures 00–08).
The repeated final hierarchy confirms the bottom of the list was reached.

The review found stale/translucent packaged prayer previews, a cramped Daily
Reminder citation, outdated quick-action previews, generic notes/mic/video
controls, and sample settings/checklist controls that did not represent saved
app state. The list widget also used invented view counts and could randomly
empty its data on refresh.

## Implementation

- All 17 catalog entries now request the real Glance composition, using their
  supported footprint. The tall timeline preview has a portrait footprint.
  Existing fallback artwork files are not restored, replaced or deleted.
- Non-interactive synthetic-ID collection previews render a bounded set of
  their actual rows/cells directly. Placed widgets retain scrolling collection
  adapters. This avoids both empty detached adapters and mock preview XML.
- Daily Reminder's snapshot uses the real source text and a two-line citation.
  Its placed citation also stacks source and reference rather than squeezing
  both into one narrow row. Arabic and full text remain in the placed reader.
- Preview generation failures show an explicit unavailable message, not an old
  sample screenshot. Cancellation propagates. Registration is serialized and
  keyed by saved appearance so changing widget background is no longer ignored
  by a process-wide one-shot flag. Launcher rejection is logged, not called a
  successful registration.
- The other shortcut toolbar now uses the five app-tab icons and real targets,
  like the updated clover widget. Its decorative brand cell no longer displaces
  the last shortcut at 4x1. Search uses explicit text search, not automatic audio
  capture, and its remaining buttons use app-tab shortcuts.
- Secondary headers use the same single-line Ubuntu font treatment. Provider
  identities remain stable; labels change to App Shortcuts / Search & Shortcuts
  where the old labels described unsupported prayer/recording actions.
- Prayer Settings now offers clearly labelled links to the app's real settings,
  not in-memory ON/OFF switches. It changes no audio, DND or notification setting.
- Prayer Checklist reads actual calculated times and existing saved prayer
  marks. Row taps open Home for review; they do not create, remove, or confirm a
  prayer mark. No inference, sensor labels, or completion provenance is changed.
- Quran Surahs uses canonical chapter numbers, names and revelation metadata,
  with cached artwork or the bundled Quran icon. No invented popularity counts,
  fake Like action, random empty refresh, or third-party photo download. Both
  the row and its trailing arrow open the named chapter. Reading progress is
  never advanced by a widget refresh.
- Prayer Insight uses the existing bundled mountain art rather than unrelated
  remote sample photos. Missing location produces a truthful setup prompt, not
  canned time-specific advice.

## Validation status

`work/widget-all-ui-final-checks-v4.log` completed successfully: 26 widget tests,
zero failures, errors or skips, plus demoDebug APK assembly. Native render
checks cover both Dynamic color and Home artwork. Assertions now check visible
body/citation bounds and Quran labels, not just text-node existence. They also
exercise the real Quran grid repository with missing local artwork.

The first catalog build (`fe6c44f3…`) was installed on Samsung `R5GYC5FPXWT`;
preferences/DataStore files, recordings and system DND matched across install.
Device validation found two more issues: a stale `SurahArtwork.PLACEHOLDER`
getter in the grid's missing-art path and hosts squeezing live RemoteViews
instead of scaling the completed preview. The final build removes that getter
dependency and rasterizes each actual composition at its declared footprint
before displaying it in the in-app gallery or launcher picker. Home artwork's
location/date header also uses light ink independently of saved light mode.
No deleted artwork was restored.

Final tested APK SHA-256:
`9e9878df52b60c4de5262966104a2eb41104d2ef8ac81d092a63f0891585530c`.
It is pinned at `work/widget_screen_audit/all-widgets-20261218/tested-app-demo-debug.apk`.
The Samsung disconnected before this final correction could be installed; no
other connected device was targeted. The final native picker review is pending.

Code/rendering tests, launcher preview publication, installation, and actual
placed-widget behavior are separate evidence. Preview quality alone does not
verify every resize, font scale, action, Android version, or launcher. Android
15+ uses the generated previews; older platform fallback metadata still exists
and has not received a full physical review. The legacy Daily Reminder fallback
no longer contains an invented quotation attributed to a Bukhari reference.

### Subsequent icon build and installation

The user-selected mosque asset `15018020` was then applied to Home and prayer
widgets, with attribution. That combined build passed 27 widget checks and was
installed on Samsung `R5GYC5FPXWT`; installed SHA-256 matches
`d807531520812bf9da3e1c8f6450fb1dbb4b4180fd5d93de594337105ae4f3ba`.
The actual launcher screenshot confirms the new mosque on the placed widget.
Existing preferences/DataStore files, training recordings, and system DND matched
across installation. Evidence is in
`work/widget_screen_audit/mosque-home-15018020-20261218/install-151615/`.
This confirms installation and the placed icon, not a complete post-install
re-scroll of all 17 picker previews or a fix for the reported prayer undercount.
