# Time-aware Interests recommendations

Home now retrieves the same Fortress records available under Interests →
**Morning & Evening**, instead of relying on a generic prayer/guidance keyword
search to discover them. Interests topic ID 21 is not a Fortress chapter ID:
morning/evening records come from chapter 27 and before-sleep records from 28.
Original invocation IDs, Arabic, translations, references, instructions and
recorded audio identities are retained. No new dua text is generated.

## Discovery priority

When a valid calculated local timetable is available:

- Morning: Fajr until two hours after sunrise, capped at Dhuhr.
- Evening: Asr until Isha.
- Before sleep: Isha until the next Fajr, including Isha after midnight.
- Other periods: retain ordinary topical recommendations.

These are product discovery windows, **not religious rulings** about the valid
or obligatory times for adhkar. A safe clock/current-prayer fallback is used
when calculations are missing or invalid; an upcoming Fajr does not by itself
make the preceding night a morning period. No prayer-completion or sleep state
is inferred from the experimental Salah detector.

Explicit morning-only/evening-only wording is filtered conservatively. The app
does not turn one Arabic variant into another. Original notes remain attached.

The active routine can be featured on Prayer Now and AI Suggested. Prayer-only
and Quran-reading tile identities remain unchanged. Missing routine content
falls back to the existing featured Surah/hadith rather than leaving an empty
Home cover. Typed questions retain their explicit intent, even outside the
automatic routine's discovery period.

## Model, caching and interaction

Eligibility, retrieval and fast initial ranking are deterministic. The existing
on-device knowledge model can enrich a verified source's heading; it cannot
invent the body, citation or destination. This change does **not** train a new
personalization model or change any model weights.

Cache context includes the active routine. Old morning headings and bedtime
records cannot be restored into the wrong period. Optional routine
metadata is backward-compatible with existing cached records; existing audio fields, source-kind
ordinals and stored recording IDs are unchanged. The visible recommendation
context waits for idle Home and does not roll over while an insight or inline
reading is open. No page is selected automatically and no playback starts.

Tests cover timetable boundaries, late dawn, midnight Isha, fallback selection,
Arabic variants, unchanged typed-question behavior, exact record/audio cache
round trips, stale-cache rejection and actual bundled chapter records. The
tests inject time; they do not change the phone clock or prayer settings.
