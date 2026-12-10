# Matched QDC audio preparation and app support

## Scope and current state

The initial replacement is the **Quran.com QDC recitation 7**, Mishary Rashid
Al-Alafasy, with one full-surah MP3 and that recording's provider-supplied ayah
timestamps. It is not the old Arabic OGG audio with a different recording's
timestamps attached.

The local staging tool is `scripts/prepare_matched_quran_audio.py`. Candidate data
lives in the Git-ignored `work/quran/alafasy-qdc-7-20261210-v1/`. Its `index.json`
records actual preparation results; metadata-only checks never count as checked
audio. The first full preparation checked **111 audio-and-timing pairs**; Surahs
14, 60, and 82 are blocked. **There is no R2 publication, default-source change,
or APK change in that initial preparation step.** Existing downloaded recordings
and reciter selections remain untouched.

The requester subsequently expanded publication to **all 14 QDC variants**,
confirmed permission to publicly redistribute them, and requested paired offline
caching and shared playback reciter controls. This permission is the requester's
attestation, not an independent legal review. Android QDC support, paired caching,
and in-app playback controls have since been implemented, tested, and installed
on the Samsung; see [RECITER_CACHE.md](RECITER_CACHE.md). The first R2 attempt
stopped at the Wrangler sign-in guard before any write. The requester then
completed OAuth successfully, and the correct native macOS Wrangler profile was
verified. The authorized 14-variant batch has been restarted; its live outcome is
recorded in `work/quran/qdc-all-20261210-v1/publication.json` and the per-variant
`published.json` markers. A started job is not proof that all uploads completed.

## Source and known exceptions

- Catalog: <https://api.qurancdn.com/api/qdc/audio/reciters>
- Per-surah response, for example:
  <https://api.qurancdn.com/api/qdc/audio/reciters/7/audio_files?chapter=1&segments=true>
- Every response pairs `audio_url` with `verse_timings`; `timestamp_from` and
  `timestamp_to` are milliseconds. Preserve those boundaries without stretching,
  truncation, or interpolation.
- The original response bytes are kept in `NNN.provider.json`. Measured audio
  length and SHA-256 belong in the sidecar, because provider `file_size` values
  have proved stale.

The 2026-12-10 metadata audit checked all 114 chapters against their expected
ayah counts. **112 passed the structural and declared-duration checks**. These
two are held, not automatically repaired:

| Surah | Provider issue |
| --- | --- |
| 14, Ibrahim | Declared duration is 1,202,000 ms, but the final supplied ayah ends at 1,216,480 ms. A remote MP3 probe reported about 1,213,574 ms; none of these numbers authorizes changing an ayah boundary. |
| 60, Al-Mumtahanah | Ayah 11 ends at 370,440 ms, while ayah 12 starts at 364,870 ms, overlapping by 5,570 ms. |

Downloading and probing the eligible recordings exposed an additional exception:
**Surah 82, Al-Infitar**. The associated MP3 measures about **129,822 ms**, while
the declared duration is **111,000 ms** and the supplied timestamps end near
that shorter duration. It is also held; no proportional adjustment is made.

The alternate Alafasy streaming variant (QDC ID 173) was checked for Surahs 14
and 60. It pairs different recordings with different timestamps and still has
overlapping intervals (60 ms and 20 ms respectively). It was not silently mixed
into the ID 7 collection.

The alternate Quran.com v4 chapter-recitation API returned the same recording
IDs, audio URLs, and problematic intervals, not corrected replacements. QUL's
Alafasy resource page was also checked; downloads require sign-in and its license
is labelled **Not yet confirmed**. It was not treated as a verified replacement.

Structural checks, file hashes, and duration checks do **not** establish that a
person has listened to and verified every ayah boundary. Do not claim otherwise.

## Live timestamp catalog count

On 2026-12-10 QDC listed **14 recording variants from 10 distinct reciters**.
Surahs 1 and 114 returned ayah timestamps for each variant. This is a coverage
sample, not an all-surah accuracy audit of every variant.

| QDC recording ID | Reciter | Variant |
| --- | --- | --- |
| 97 | Yasser Ad-Dussary | Murattal |
| 2 | Abdul Basit Abdul Samad | Murattal |
| 1 | Abdul Basit Abdul Samad | Mujawwad |
| 3 | Abdur-Rahman As-Sudais | Murattal |
| 4 | Abu Bakr Al-Shatri | Murattal |
| 5 | Hani Ar-Rifai | Murattal |
| 6 | Mahmoud Khalil Al-Husary | Murattal |
| 12 | Mahmoud Khalil Al-Husary | Muallim |
| 10 | Saud Ash-Shuraym | Murattal |
| 161 | Khalifah Al-Tunaiji | Murattal |
| 7 | Mishary Rashid Al-Alafasy | Murattal |
| 173 | Mishary Rashid Al-Alafasy | Streaming recording |
| 9 | Muhammad Siddiq Al-Minshawi | Murattal |
| 168 | Muhammad Siddiq Al-Minshawi | Children repeat |

The endpoint's top-level `id` selects the recording. Do not substitute the
separate `reciter_id` person identifier. Every variant keeps its own audio URLs,
timings, and cache namespace.

The all-variant metadata audit is staged at
`work/quran/qdc-all-20261210-v1/collection.json`. All 14 return timestamp metadata,
but not every interval passes validation. ID 10 (Shuraym), for example, currently
has overlaps throughout the audited metadata. Catalog availability is not proof
of timing accuracy. Client downloads and publication withhold unacceptable pairs.

## Local commands

Python's standard library is sufficient. Audio checks additionally require
`ffprobe`. These commands upload nothing:

```sh
python3 scripts/prepare_matched_quran_audio.py prepare \
  --output work/quran/alafasy-qdc-7-20261210-v1 \
  --release alafasy-qdc-7-20261210-v1

python3 scripts/prepare_matched_quran_audio.py prepare \
  --output work/quran/alafasy-qdc-7-20261210-v1 \
  --release alafasy-qdc-7-20261210-v1 --download

python3 -m unittest discover -s scripts -p test_prepare_matched_quran_audio.py -v
```

`prepare --reciter ID` stages another variant. The expanded catalog audit uses:

```sh
python3 scripts/prepare_matched_quran_audio.py prepare-all \
  --output work/quran/qdc-all-20261210-v1 --release qdc-all-20261210-v1 --workers 3
```

`--metadata-dir DIRECTORY` can reuse the original per-surah audit JSON files
named `001.json` through `114.json`. A release's saved source snapshots cannot be
silently changed on resume: use a new release directory for changed sources.

Exit **2** with `complete: false` is an incomplete candidate, not a published
release. Bad metadata does not trigger an audio download. Corrupt or unrelated
existing files are preserved and refused rather than overwritten. Complete
audio pairs have actual measured duration, byte length, and digest checks.

## Publication gates

Publishing is a separate `publish` or `publish-all` subcommand. It refuses to write unless:

1. Audio and timing pairs pass verification. By default all 114 are required.
   The requester chose publication with invalid pairs withheld: `--allow-partial`
   permits only checked pairs, retaining `complete: false` and the exact withheld
   Surah states. Metadata-only and rejected entries are not published as usable
   audio/timing pairs.
2. The operator explicitly supplies `--confirm-redistribution-rights` based on
   actual permission, not an assumption that a free app implies permission. This
   confirmation has been supplied for the current 14 variants.
3. Wrangler is authenticated against the intended account. This has now been
   verified using the native macOS profile, as described below.

### Wrangler profile mismatch resolved

The requester's successful `wrangler login` wrote to Wrangler's native macOS
profile under `~/Library/Preferences/.wrangler/`. This agent inherited
`XDG_CONFIG_HOME=~/.config`, which selected a different, expired profile. File
existence/modification metadata was checked; no credential contents were read or
copied. `env -u XDG_CONFIG_HOME wrangler whoami` successfully verified account
`a535d591f409b4a31c39625dc1ffd6c7`. For this environment, prefix the batch command
with `env -u XDG_CONFIG_HOME` to use that same signed-in profile. Do not copy token
files or expose credentials in commands or logs.

After successful sign-in, the authorized storage-bounded batch command is:

```sh
env -u XDG_CONFIG_HOME python3 scripts/prepare_matched_quran_audio.py publish-all \
  --output work/quran/qdc-all-20261210-v1 --release qdc-all-20261210-v1 \
  --expected-variants 14 --workers 2 --confirm-redistribution-rights \
  --allow-partial --discard-uploaded-audio
```

It stages one variant at a time and records a resumable `published.json` marker
only after public index readback succeeds. `--discard-uploaded-audio` frees only
new staging MP3s after verified R2 publication; provider JSON, timing manifests,
previous candidates, and phone downloads are preserved. A changed authorized
variant count is refused. Interrupted publication acknowledgements are recovered
through readback, never by blindly repeating writes.

[QuranicAudio's About page](https://quranicaudio.com/about) explicitly permits
personal downloads and prohibits commercial use. That is not treated here as a
blanket public-mirroring grant. Publication relies on the explicit requester
permission confirmation described above.

Only `starception-assets/audio/quran/matched/<new-release>/` is a target. The
publisher uses `wrangler r2 object put --remote`, validates public CDN readback
against local hashes, and writes the release index last. Existing versioned
objects with different bytes cannot be overwritten. The global `manifest.json`,
old OGG objects, and private `starception-userdata` bucket/Worker are not touched.

The legacy `scripts/s3_upload.py` contains hard-coded credentials and is not
imported or used by this tool. Rotate those credentials separately; do not paste
them into commands or commit them again.

## Activation remains a separate step

The app now has a tested `QdcMirrorCatalog` adapter. After acknowledged R2
publication, compile the activation catalog from the published source indexes:

```sh
env -u XDG_CONFIG_HOME python3 scripts/prepare_matched_quran_audio.py activate \
  --output work/quran/qdc-all-20261210-v1 --expected-variants 14
```

This default writes only a local `catalog.activation.json`. Adding `--upload`
and `--confirm-redistribution-rights` explicitly publishes the scoped pointer at
`audio/quran/matched/catalog.json`, preserving a recovery copy of an earlier
compatible pointer. It does not edit the global asset manifest. Each available
MP3 and original provider response is bound to its SHA-256, chapter, and recording
identity. Withheld pairs are not presented as available.

The client retains original QDC source identity while downloading the identical
recording through R2. It verifies metadata and audio digests. An unpublished or
unreachable mirror falls back to the exact provider; integrity failures do not
silently accept another recording. A completed local pair reopens offline
without another mirror/metadata request. Mirror tests and the build pass. The
mirror-capable APK was built, but its installation attempt found Samsung
disconnected; the earlier QDC chooser/paired-cache update is already installed.

After activation and installation, test playback, seeking, offline reopening,
and ayah highlighting on Samsung. Any switch from the legacy recording remains
explicit and labelled; do not rename cached files or reinterpret old download
IDs. No R2 mirror pointer has been activated yet. Uploaded objects alone must
not be described as a completed app-level transport/default-source migration.
