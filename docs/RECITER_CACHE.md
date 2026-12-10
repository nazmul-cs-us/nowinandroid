# Reciter catalog and portraits offline

Android and iOS keep the last valid reciter catalog in persistent app storage.
After a successful fetch, opening the picker or searching reciters reuses that
catalog for 24 hours. The next request after that window refreshes it. Retry
bypasses the freshness window. Concurrent requests share a single refresh.

An unavailable service, empty response or malformed response does not replace the
last good catalog. Existing installations reuse their saved catalog; without a
saved freshness timestamp they check the service once and keep the saved list if
the check fails. Selected recording IDs and downloaded audio are unchanged.

Storage:

- Android: `quran_reciter` preferences, `catalog_json` and `catalog_updated_at`.
- iOS: the existing key/value store, `quran_reciter_catalog` and
  `quran_reciter_catalog_updated_at`.

Portraits for nine reciters ship in `core/images` as small WebP resources. They
are available offline immediately, survive restarts and normal cache cleanup, and
need no network fetch. Other names show initials. Portrait source credits and
coverage are recorded in [THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md).

This caches names, recording metadata and portrait availability. Recitation audio
continues to use the explicit download controls and its existing offline storage;
loading the catalog does not download every reciter's audio.

## Quran.com QDC recordings (Android)

Android also reads <https://api.qurancdn.com/api/qdc/audio/reciters> and each
recording's full-surah inventory. Only inventories covering all chapters 1–114
are offered as complete. Unassigned null chapter/URL placeholders in the Sudais
and Rifai inventories are ignored; ambiguous or invalid numbered chapters are
rejected. Preview URLs come from the provider inventory, not guessed filenames.

QDC uses `qdc-<recording-id>` identities, separate from MP3Quran's existing
`<person-id>-<moshaf-id>` IDs. Existing selections and files are never renamed or
deleted. QDC catalog JSON/freshness use `qdc_catalog_json` and
`qdc_catalog_updated_at`, with the same last-good/offline cache policy. A failed
provider does not hide a usable catalog from the other provider.

One QDC Surah download saves **both the full MP3 and its original timing JSON**
under `quran/reciters/qdc-<id>/`. An atomic completion manifest binds the chapter,
recording, audio length, SHA-256, and measured duration. Audio without its timing
manifest does not count as available offline. Complete ayah coverage, interval
ordering, and duration are checked before a pair is marked ready. Provider
`file_size` can be stale or absent; measured transfer bytes are authoritative.
Playback verifies the local digest and reopens the pair offline without fetching
metadata again. Bulk downloads continue past rejected pairs, report their Surah
numbers, and retry only missing pairs. They cannot claim 114 saved when some
pairs were withheld. Existing MP3Quran audio-only behavior is unchanged.

### Change reciter during playback

The Home Quran tile, Surah player, global mini-player, and expanded controller
component share a **Change reciter** chooser. It captures the Surah and play/pause
intent when opened and waits for the selected source to be ready before loading
it. Old playback offsets are not proportionally copied into another performance;
the same Surah is loaded from its beginning. Previewing never selects a voice.

This is an in-app chooser, not a native Android Auto or lock-screen selection UI.
The tested mirror adapter can fetch identical pairs through R2 after a verified
catalog is activated; otherwise it uses the original provider. The chooser/cache
update is installed, while installation of the newer mirror-capable build awaits
Samsung reconnection. R2 publication and activation remain separate; see
[QURAN_MATCHED_AUDIO_MIGRATION.md](QURAN_MATCHED_AUDIO_MIGRATION.md).

## Verification

`ReciterCatalogCacheTest` checks persistence across cache recreation, the 24-hour
window, forced refresh, offline/invalid-response fallback, clock changes,
concurrent requests and cancellation. Existing reciter UI tests check that the
cached list stays selectable offline and bundled portraits are rendered.

On iOS, fetch the catalog once, quit the app, disconnect the network, and reopen
the picker and search. Names and bundled portraits should remain visible. A new
installation with no previously fetched catalog still needs a first connection.

## Complete-Quran catalog policy

New reciter choices and search results require every surah from 1 through 114 in
that recording's catalog metadata. Having the currently opened surah, or simply
114 entries with an invalid/missing number, is insufficient. This is catalog
coverage; it does not require downloading all files before selecting a voice.

A person appears once if at least one complete recording is available. Incomplete
variants are excluded from new choices. Old locally saved partial recordings stay
in the library (under a labelled legacy section if no complete variant exists).
They can be previewed or removed, but cannot be newly selected or downloaded.
Grouping and filtering do not delete those files or change an existing selection.
