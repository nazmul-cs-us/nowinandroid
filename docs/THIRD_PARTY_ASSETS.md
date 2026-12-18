# Third-party assets

## Home and prayer-widget mosque icon

- Asset: [Mosque (`15018020`) by ARIF MIFTAHUL ANWAR](https://www.flaticon.com/free-icon/mosque_15018020)
- Original PNG: https://cdn-icons-png.flaticon.com/512/15018/15018020.png
- Local file: `app/src/main/res/drawable-nodpi/flaticon_mosque_15018020.png`
- SHA-256: `7bfaeb002aea514eef3666efc361197d95aef7e0a6716bc359d58051193874ea`
- License: Flaticon License, personal/commercial use with attribution as shown
  on the source page, verified in the browser on 18 December 2026.
- Credit and source link: Settings > About; bundled notice:
  `app/src/main/assets/licenses/flaticon_mosque_15018020.txt`.

The user selected this exact icon for Home and prayer-related widget headers.
The original transparent 512px PNG is unchanged; normal icon tinting follows
the existing theme. No legacy artwork is deleted or restored.

## Today's Prayers NASA sun and moon

- Sun asset: [NASA Solar Dynamics Observatory 171 Å image](https://sdo.gsfc.nasa.gov/assets/img/latest/latest_1024_0171.jpg)
- SDO usage guidance: [SDO Data Rights and Rules](https://sdo.gsfc.nasa.gov/data/rules.php)
- Moon asset: [NASA SVS Moon Phase and Libration](https://svs.gsfc.nasa.gov/5587)
- Local files:
  - `app/src/main/res/drawable-nodpi/prayer_widget_sun_real_nasa_v1.webp`
  - `app/src/main/res/drawable-nodpi/prayer_widget_moon_real_nasa_v1.webp`
- Credit: Sun imagery courtesy of NASA/SDO and the AIA science team; Moon
  visualization by NASA Scientific Visualization Studio using Lunar Reconnaissance
  Orbiter data.

The 1024 px source images are tightly cropped into 512 px WebP textures. Circular
masking, directional shading, and glow are rendered by the widget at runtime.

## Prayer Now native sun and moon

- Source package: `/Users/smarterai/Downloads/celestial-native`
- License: MIT
- Android: Kotlin, `GLSurfaceView`, and OpenGL ES shaders
- iOS: Swift, `MTKView`, and Metal shaders
- Bundled license: `app/src/main/assets/licenses/celestial_native_mit.txt`

The Prayer Now tile renders both bodies procedurally at native display resolution.
It requires no WebView, JavaScript, remote model, texture download, or network access.

## Legacy Today's Prayers 3D sun and moon

- Assets: Fluent Emoji `Sun` and `Crescent moon` 3D artwork
- Source: [Microsoft Fluent Emoji](https://github.com/microsoft/fluentui-emoji)
- Local files:
  - `app/src/main/res/drawable-nodpi/prayer_timeline_sun_3d.webp`
  - `app/src/main/res/drawable-nodpi/prayer_timeline_moon_3d.webp`
- License: MIT; bundled at
  `app/src/main/assets/licenses/microsoft_fluentui_emoji.txt`

These former prayer-timeline assets are retained for compatibility but are no longer
referenced by the current widget renderer. Retain the bundled Microsoft copyright and
MIT license when redistributing them.

## Settings widget icon

- Asset: Widget icon (`8338851`)
- Source: [Flaticon](https://www.flaticon.com/free-icon/widget_8338851)
- Local file: `app/src/main/res/drawable-nodpi/flaticon_widget_8338851.png`

The icon is used at the user's explicit request. Retain this source attribution when replacing,
redistributing, or reviewing the asset under Flaticon's applicable license terms.

## Further Reading Open icon

- Asset: [Open Email by juicy_fish on Flaticon](https://www.flaticon.com/free-icon/open-email_5804404)
- Local file: `app/src/main/res/drawable-nodpi/flaticon_open_email_5804404.png`
- License: Flaticon License with attribution. Credit is bundled in `app/src/main/assets/licenses/flaticon_open_email.txt`.

## Family navigation icons

The iOS asset catalog contains the supplied PNGs. Android bundles the same
artwork at standard display densities for 24 dp icons. Family settings links
to Flaticon and lists the credited creators.

- Chat by Pixel perfect. [Flaticon](https://www.flaticon.com/free-icon/chat_589708)
- Group by Magnific. [Flaticon](https://www.flaticon.com/free-icon/group_681494)
- Notifications. [Flaticon](https://www.flaticon.com/free-icon/notificaiton_17213912)
- Settings by srip. [Flaticon](https://www.flaticon.com/free-icon/settings_900797)

## Remembrance & Dhikr and Full Prayer icons

- Rosary (`7190774`) by Magnific: [Flaticon source](https://www.flaticon.com/free-icon/rosary_7190774)
  - Original PNG: https://cdn-icons-png.flaticon.com/512/7190/7190774.png
  - Bundled file: `core/designsystem/src/main/res/drawable-nodpi/topic_remembrance_dhikr.png`
  - The existing topic resource identity is retained; Android and iOS use the same source file.
- Prayer rug (`7221036`) by Deylotus Creative Design: [Flaticon source](https://www.flaticon.com/free-icon/prayer-rug_7221036)
  - Original PNG: https://cdn-icons-png.flaticon.com/512/7221/7221036.png
  - Bundled file: `core/images/src/commonMain/composeResources/drawable/flaticon_prayer_rug_7221036.png`
  - Used for the Full Prayer action in Salah Training, without recoloring.

Both original 512 px PNGs retain their colors and transparency. The source pages
were checked on 2026-12-10 and allow personal and commercial use with attribution
under the Flaticon License. Credits and source links appear in Settings > About;
the bundled notice is `app/src/main/assets/licenses/flaticon_prayer_icons.txt`.

## Shamai'l At-Tirmidhi topic icon

- Asset: Quran icon (`4556746`)
- Source: [Flaticon](https://www.flaticon.com/free-icon/quran_4556746)
- Local file: `core/designsystem/src/main/res/drawable-nodpi/topic_shamayele_tirmidhi.png`

The icon is used at the user's explicit request. Retain this source attribution when replacing,
redistributing, or reviewing the asset under Flaticon's applicable license terms.

## Shamai'l At-Tirmidhi text dataset

- Arabic and Bengali selection: [Hadith.one](https://hadith.one/bn/book/357/1)
- English parallel edition: [Habibur.com](https://hadith.habibur.com/shamail/)
- Four-field validation (Arabic, Bengali, English, explanation):
  [HadithBD](https://www.hadithbd.com/hadith/shamail-tirmidhi/section/1)
- Local fetch/build script: `scripts/fetch_shamayele_tirmidhi_online.py`

The delivered database contains 56 chapters and 322 narration records. The printed source
numbering ends at 320 because numbers 261 and 264 are each used for two distinct records.

## Getty home artwork

The five home covers, Explore cards, and expanded readers share a bundled gallery
of twelve reviewed images: eight Islamic architectural or ornamental details from
the Alhambra and four calm, human-free nature scenes. Android and iOS use the same
images and persisted rotation policy. Every day is the default; Appearance settings
also offer hourly, weekly, monthly, and Keep current. The gallery cycles offline;
it does not download arbitrary Getty search results.

The compact settings card shows today's five images and one refresh picker.
Artwork credits and source links appear in the About the artwork dialog.
Controls stack vertically on narrow screens or with larger text.

Digital image courtesy of Getty’s Open Content Program.

- Image license: [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)
- Usage guidance: [Getty Open Content FAQs](https://www.getty.edu/projects/open-content-program/faqs/)
- Reviewed allowlist, source URLs, source SHA-256 digests, category, and review notes:
  `core/images/artwork/getty-home-artwork.json`
- Rebuild: `python tools/prepare_getty_home_artwork.py` (requires Pillow)
- Approval checks: `python -m unittest discover -s tools -p test_prepare_getty_home_artwork.py`
- Generated runtime catalog: `core/images/src/commonMain/kotlin/com/starception/submission/core/images/HomeArtworkCatalog.kt`
- Local images: `core/images/src/commonMain/composeResources/drawable/`
- Adaptations: remove scan borders using recorded crop rectangles, portrait cropping,
  WebP compression, and a darker, desaturated version for Prayer Now at night.

| Artwork | Artist/photographer | Category | Getty record |
| --- | --- | --- | --- |
| [Archways, the Alhambra] | Unknown | Islamic Architecture | [107JW5](https://www.getty.edu/art/collection/object/107JW5) |
| [Archway, the Alhambra] | Unknown | Islamic Architecture | [107JW6](https://www.getty.edu/art/collection/object/107JW6) |
| [Interior of Alhambra] | Unknown | Islamic Architecture | [104KMH](https://www.getty.edu/art/collection/object/104KMH) |
| Alhambra | Unknown | Islamic Architecture | [104G6V](https://www.getty.edu/art/collection/object/104G6V) |
| [Archway in the Alhambra] | Unknown | Islamic Pattern | [107JSE](https://www.getty.edu/art/collection/object/107JSE) |
| [Archway in the Alhambra] | Unknown | Islamic Pattern | [107JVV](https://www.getty.edu/art/collection/object/107JVV) |
| Panel from the Alhambra | Hugh Owen | Islamic Pattern | [107VD6](https://www.getty.edu/art/collection/object/107VD6) |
| [Three tiles from The Alhambra] | William Chaffers | Islamic Pattern | [108VZD](https://www.getty.edu/art/collection/object/108VZD) |
| Study of Clouds with a Sunset near Rome | Simon Alexandre Clément Denis | Calm Nature | [10986B](https://www.getty.edu/art/collection/object/10986B) |
| Mount Snowdon through Clearing Clouds | Alfred William Hunt | Calm Nature | [109KKN](https://www.getty.edu/art/collection/object/109KKN) |
| [Seascape] | Paul Martin | Calm Nature | [10492H](https://www.getty.edu/art/collection/object/10492H) |
| [Water Lilies] | Eugène Atget | Calm Nature | [104JKW](https://www.getty.edu/art/collection/object/104JKW) |

The CC0 metadata and reviewed source images were checked by 2026-11-08. The builder
rejects missing review metadata, human figures, subjects outside Islamic architecture,
Islamic patterns, and calm nature, and non-CC0 licenses. It then rechecks each source
record's license and image digest before rebuilding. Review the complete source image
before setting `reviewed: true`; category or keyword matching alone is insufficient.
There is no automatic image-classification or religious-compliance claim. No Getty
endorsement is implied.

## Reciter identification portraits

The compact reciter portraits come from Quran.com's public frontend image set,
[pinned revision aff1a035b09b66f28047b3216edcae4c5c949a49](https://github.com/quran/quran.com-frontend-next/tree/aff1a035b09b66f28047b3216edcae4c5c949a49/public/images/reciters).
They are identification photos, separate from Home's reviewed artwork feed.
Source credit: Quran.com / Quran Foundation. The source repository does not supply
individual photographer credits or per-image license metadata; these photos are
not designated CC0/public domain by Deenly.

| Reciter | Source file | Bundled resource |
| --- | --- | --- |
| Abdul Basit Abdul Samad | `1.jpg` | `reciter_abdul_basit.webp` |
| Abdul Rahman Al-Sudais | `3.jpeg` | `reciter_sudais.webp` |
| Mahmoud Khalil Al-Husary | `6.jpg` | `reciter_husary.webp` |
| Mishary Rashid Al-Alafasy | `7.jpg` | `reciter_alafasy.webp` |
| Muhammad Siddiq Al-Minshawi | `9.jpg` | `reciter_minshawi.webp` |
| Saud Al-Shuraim | `10.jpg` | `reciter_shuraim.webp` |
| Maher Al-Muaiqly | `12.jpg` | `reciter_maher.webp` |
| Abu Bakr Al-Shatri | `4.jpg` | `reciter_abu_bakr_shatri.webp` |
| Hani Ar-Rifai | `5.jpg` | `reciter_hani_rifai.webp` |

Images are resized proportionally to a maximum of 192 pixels and compressed to
WebP (quality 85). They ship in `core/images` for offline Android/iOS use.
Explicit name aliases select portraits; unmatched names display initials rather
than an unrelated person's photo.

Selection lists remove repeated IDs and equivalent recordings (same person,
server, style and surah coverage). Different riwayat/styles or recording servers
remain selectable when their catalog contains all 114 surahs. Existing selected/downloaded IDs remain accessible; deduplication
never deletes audio. The bundled Alafasy default and MP3Quran recordings are
separate audio sources, labelled as default versus the catalog's recording style.

Reciter pickers and the offline library now render one person per row. All eligible complete
recordings, including Alafasy's separate default/CDN option, remain in that
person's recording selector. Known names use one consistent display spelling.
Full recording labels wrap; unsupported names still use initials. Library
recording changes only change the preview/download target. In a selection picker,
choosing a recording selects that original source ID. Existing saved files stay
under their original recording IDs and are never migrated or deleted by grouping.

### Additional offline reciter portraits

The initial expansion contained 44 bundled portraits (35 added). Android and iOS use
these same local resources, with no image request needed during browsing.
Full-name aliases are shared with person grouping; they do not change recording IDs
or the requirement for all 114 surahs.

[Source manifest](reciter-portrait-sources.json) records source filenames, exact name
aliases, asset hashes and pinned revisions. Seven additional named photos come from
[abdoul-so/quran-app-reciters](https://github.com/abdoul-so/quran-app-reciters)
under its MIT license. The other 28 added photos come from
[abodehq/MP3Quran-V2](https://github.com/abodehq/MP3Quran-V2), whose README allows
reuse only in free Islamic apps. Deenly's owner confirmed the app is entirely free.
Both notices are bundled in `composeResources/files/reciter_portrait_notices.txt`.
Reassess those restricted assets before introducing paid features.

Identity mappings use the legacy database's Arabic/English names, never its numeric
image IDs as current catalog IDs. A conflicting bilingual label (`reciter35.jpg`)
and an identical image assigned to two people (`reciter49.jpg`, `reciter50.jpg`)
are excluded. Existing portraits are retained.

### Live portrait coverage, 2026-11-16

The collection now has **105** bundled portraits, including **61** additional
portraits obtained from named Assabile profiles. The live MP3Quran catalog has
174 people with at least one complete 114-surah recording; **103** now resolve to
bundled photos, and **71** still need a reliable portrait. Two bundled people do
not currently have an eligible complete recording and are not offered merely
because a portrait is available.

[Coverage report](reciter-portrait-coverage.json) records every eligible person's
actual coverage. [Source manifest](reciter-portrait-sources.json) records profile
names, current image URLs, hashes, mappings, and retained existing images. New
Assabile photos use the current profile's `og:image` URL; the old `/media/person/`
links no longer work. Attribution is included in the bundled portrait notices.
Photos remain copyright their respective rights holders and are not designated
CC0 or public domain.

A unique exact Arabic full-name match supplies most mappings. Additional explicit
full-name variants (including Abdulhadi Ahmad Kanakeri and Ali Abdul Rahman
Al-Hudhaifi) were reviewed using the named profiles. Source name/logo cards are
excluded, as are conflicting identities. Existing photos remain unchanged.
Unknown names keep initials. Search suggestions are discovery leads, never an
identity match by themselves: they often suggest a different person. In particular,
Raad Al-Kurdi must not receive Mustafa Raad Al-Azzawi's photo, Ahmed Al-Hudhaifi
must not receive Ali Al-Hudhaifi's, and Okasha Kameny must not receive Abdul Aziz
Okocha's. Full-name aliases handle both Arabic and English catalog spellings.

Google search returned HTTP 429 during this research. The source profile pages
and live MP3Quran API were used directly; no search-engine thumbnail URLs are
loaded by the app. All shipped photos decode locally, at a maximum of 192px.
