# Widget background choices — 17 December 2026

Settings → Widgets → Background type now offers:

- **Basic** and **Dynamic color**: existing behavior, unchanged defaults.
- **Glass look**: a rendered shaded plate and fine reflective contour. This is
  not the app's live Backdrop refraction and does not sample launcher wallpaper.
- **Home artwork**: the existing bundled mountain-lake image from Home, with a
  readability veil. It is not a new download or a promise to follow online Home
  artwork rotations. No deleted artwork is restored.

The options apply through the shared widget theme, including the expressive
clover/cookie widget. Its silhouette and actions are retained. Rectangular
widgets retain their layouts and existing inner content illustrations.

## Settings and rendering contracts

The enum uses appended string values; existing BASIC/DYNAMIC_COLOR preferences
remain valid. Default selection, background switch, color mode and stored opacity
are unchanged. Background off removes the plate; the existing enabled-opacity
floor and 100%-solid endpoint remain intact. Selecting a new type changes only
that presentation choice. No style is selected automatically on installation.

Both the settings preview and actual widgets use `WidgetSurfaceArtwork` for new
backgrounds. Rasters are bounded, cached, center-cropped without distorting the
mountain source, and masked using the actual cookie vector where appropriate.
Artwork uses a dark readability palette, and its veil accounts for final plate
alpha over a bright wallpaper. Light/dark mode still changes the shading, not
the stored preference. Glass look uses mode-appropriate foregrounds rather than
forcing white text onto the pale low-opacity plate.

`WidgetScaffold` retains AndroidX Scaffold's title/content/padding contract and
delegates directly to the original component for old styles. New styles paint
the **one** launcher background view rather than adding an unmarked outer image
or duplicate background IDs. Bare surfaces and the cookie likewise retain their
own existing background marker. This keeps launcher background/opacity targeting
attached to the actual plate. Actual One UI controls still need device checks.

The widget gallery/picker previews are refreshed when the saved appearance
changes, not only when the provider list changes. No extra launcher permissions,
live wallpaper reads, network downloads, sensor listeners, audio or prayer data
changes are introduced.

## Verification boundaries

Tests cover preference defaults/round-trips, preserved opacity/off behavior,
bundled artwork availability, transparent cookie corners, light/dark backgrounds,
white body-text contrast at the lowest enabled opacity, and actual Glance
RemoteViews with exactly one launcher background marker for old/new paths.
Background-only images are exported under
`app/build/outputs/widget-background-choices/`; they are renderer previews, not
screenshots of an installed home-screen widget.

Phone checks must cover selecting each option, resizing, One UI opacity controls,
light/dark modes, disabled backgrounds and existing widget actions. Pixel tests
do not establish complete accessibility or launcher compatibility by themselves.

## Build status

All 60 scoped tests passed, including seven new choice/rendering tests, two
RemoteViews marker tests, the existing artwork-reference tests and all 49 reading/
swipe/inset checks. Demo debug assembly passed. APK SHA-256:
`1b0c14357f62751f2d697f9633c11404b742f80e30459c67114ddd38f79bee67`.
Pinned APK: `work/widget_background_choices/tested-app-demo-debug.apk`.

The Samsung was disconnected at installation preflight. This feature is built
but **not installed**; no widget style, opacity, artwork or color-mode preference
was changed on the phone. Physical launcher rendering and One UI opacity controls
remain unverified. After installation, select a new type in Settings → Widgets;
the update deliberately does not replace the user's existing choice.
