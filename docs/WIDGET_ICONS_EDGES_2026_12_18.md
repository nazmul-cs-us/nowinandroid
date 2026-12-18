# Expressive widget icons and edges — 18 December 2026

The existing placed ExpressiveToolbar widget keeps its receiver identity, clover
shape, saved Home artwork choice, opacity and color mode. No launcher widget
needs to be removed or re-added.

- Replace notes/upload sample controls with Home in the center and Saved,
  Course, Family and Interests in the corners. Reuse the actual navigation
  icons (including the dedicated Family asset), not unrelated sample symbols.
- Route each control through the existing cold/warm-start widget navigation
  bus. Only the five visible app tabs are accepted; hidden For You and unknown
  intent values are rejected. Existing Hadith, Dua and Surah destinations keep
  their wire format and behavior. No action starts playback or a call.
- Glance does not provide Compose UI density/layout-direction locals. Supply
  them in the production icon renderer before rasterizing navigation vectors.
  The RemoteViews regression tests caught this omission in the first attempt.
- Render illustrated plates at the launcher allocation's device-pixel size
  instead of stretching a fixed 512px image. Limit either dimension to 1280px
  and keep a byte-bounded 12MiB render cache. Preserve rectangular aspect ratios
  and the existing square clover bounds.
- Home artwork no longer inherits Glass look's translucent contour, which
  looked like a pale halo against the dark photograph. Glass retains its rim.
  Device-pixel artwork bitmaps use no implicit bitmap-density scaling.

## Verification

`work/widget-icons-edges-checks-v2.log`: build/assembly successful; 20 selected
checks passed, none failed or skipped. Tests cover five real action semantics,
compact Home-only layout, accepted/forged intent targets, existing reader
intent compatibility, large Samsung pixel sizing, clean dark artwork edges,
surface masks, saved appearance contracts and existing poster references.

Pinned APK:
`work/widget_screen_audit/icons-edges-update/tested-app-demo-debug.apk`

SHA-256:
`528ba8845ac4111f2868dd9edafeef84f8525398980570fd9d7877bc65e5fb59`

The first installation attempt was blocked by disconnection, before any update
was started. After reconnection, installation succeeded on Samsung `R5GYC5FPXWT`
and the installed APK hash matched the pinned APK. No other device was targeted.
Bundled debug Salah model and normalization hashes were checked inside the
pinned APK and are unchanged.

Physical screenshots confirm the navigation icons and clean Home artwork
silhouette. Tapping the actual placed widget verified Saved, Course, Interests,
Family (Chats), and Home routing, including a cold Activity launch and later
warm launches. This is scoped launcher/UI validation, not a general app audit.
Evidence: `work/widget_screen_audit/icons-edges-update/install-113007/`.

All existing preference and DataStore files matched across installation,
including the Home artwork selection. Training recordings and system DND also
matched. Some SQLite database/WAL/SHM binary files changed. Their live tar copies
were not transactionally consistent enough for a logical-table comparison, so
no claim of identical SQLite contents is made. No databases were cleared,
restored, or modified by a development command.
