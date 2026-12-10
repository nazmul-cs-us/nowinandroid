# Arabic font resources

Amiri and Scheherazade resources are unmodified TrueType files distributed by
[Google Fonts](https://github.com/google/fonts). Both are licensed under SIL OFL 1.1.
Their licenses ship in the APK from
`core/designsystem/src/main/assets/font_licenses/`.

The same bytes are retained in `app/src/main/res/font/` and
`core/designsystem/src/main/res/font/` because Android resource merging can prefer
the app copy. Font families and selection mappings are defined only in the core
design system; the legacy app `QuranFonts` object delegates to it.

These resources replace files that contained GitHub HTML pages rather than fonts.
Downloads were checked against these upstream Git blob IDs before being installed:

| Resource | Google Fonts path | Git blob ID |
| --- | --- | --- |
| `amiri_regular.ttf` | `ofl/amiri/Amiri-Regular.ttf` | `14dfa0d6c80db50460d23daa306a7ac92e74676f` |
| `amiri_bold.ttf` | `ofl/amiri/Amiri-Bold.ttf` | `017afa9adb8ce417b08796d22d9204569ad211c7` |
| `scheherazade_regular.ttf` | `ofl/scheherazadenew/ScheherazadeNew-Regular.ttf` | `80e1be589d5d687b0764904bf5a37627587d9bd6` |
| `scheherazade_bold.ttf` | `ofl/scheherazadenew/ScheherazadeNew-Bold.ttf` | `2a00cce1d5b318cc7e5e347375a758a862d6e7eb` |

`ArabicFontConsistencyTest` checks all seven choices against Android's font loader,
so an invalid font file cannot be hidden behind a matching selection key again.
