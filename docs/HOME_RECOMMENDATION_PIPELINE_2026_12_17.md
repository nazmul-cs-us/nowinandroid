# Home recommendation pipeline — 17 December 2026

## Scope and grounding

Improve Today's reading and Suggested reading without changing model binaries,
canonical Arabic, translations, citations, destinations, bookmarks, prayer marks
or saved reading progress. Old User guide/widget/justification work is retained.
No model download or cloud request is triggered by this development task.

## Changes

1. **Context survives heading generation.** Android's ANSWER prompt includes
   bounded app situation, including local time/prayer context. Previously the
   caller supplied it but the ANSWER route omitted it.
2. **Relevant contiguous source windows.** `groundedPromptWindow` selects an
   unchanged bounded window from the full passage instead of always taking its
   opening 600 characters. The original checksum is checked before selection;
   the selected window has its own checksum and exact-span validation. It is
   not an invented summary or concatenation of disjoint quotes.
3. **Bounded actual source reranking.** Eligible Home topical readings can be
   compared by the on-device model. It receives at most three already-verified
   candidates and returns only an alias mapped to an existing canonical ID.
   Unknown, excluded or malformed choices are ignored. A 15-second deadline
   includes waiting for the inference mutex; cancellation kills the native
   process through the existing cleanup path. Rule-ranked verified fallback
   remains available if the model cannot answer in budget.
4. **Deterministic routine selection is preserved.** Morning/evening/bedtime
   Interest routines and the fixed reading-Surah constraint are not model-
   reranked. The model can enrich their heading, not replace their source.
5. **Broader valid retrieval, stricter timing.** Generic Home topic searches
   compare the bounded query pool rather than stopping at its first hit list.
   Friday-prayer priority is retained. Guidance candidates explicitly tied to
   another time window are not used as arbitrary noon fallback. Home does not
   silently clear the user's dismissals when its current pool is exhausted.
6. **Consistent all-day context.** Reading time, retrieval and ranking use the
   calculated prayer-window routine when valid, then the known current prayer,
   then a defined clock fallback. Includes before Fajr, after Isha, midday,
   evening, midnight and an Isha crossing midnight. An upcoming Fajr alone is
   not treated as proof that morning has begun.
7. **Fresh display, preserved history.** Old cached candidates remain available
   for history/anti-repetition but are not displayed as current-day/current-
   context recommendations. Foreground/session/day presentation changes are
   frozen while an expanded reader or inline preview is open. Model download
   readiness can trigger one bounded featured reranking attempt; heading work
   waits for that attempt rather than occupying inference first.
8. **Less repetition.** Featured source history grows from four to twelve IDs.
   Exhausted pools offer the oldest relevant alternatives to reranking. Home
   also deduplicates normalized source bodies within each content kind, rather
   than relying only on record IDs or AI headings. This is duplicate-passage
   detection, not a claim of embedding-based semantic deduplication.
9. **Resume unfinished reading.** Home can select a valid unfinished Surah read
   within the last 30 days. Complete, corrupt, future-dated or expired progress
   is ignored. The cover, recommendation constraint, audio target and expanded
   reader use the same Surah. Selection stays fixed while a reader/preview is
   open. With no valid resume, the existing daily/Friday fallback remains.
10. **Honest labels.** The static AI-suggested label becomes Suggested reading.
    `modelGenerated` still means heading assistance, not ranking. A separate
    optional `modelRanked` cache marker records an accepted model source choice.
    UI distinguishes AI-ranked from AI-assisted heading; fallback is not called
    AI-selected. Older cache records remain readable with the flag false.
11. **iOS artifact compatibility.** Shared heading inference uses the ANSWER
    schema with exact source spans, context and the same window selector. The
    iOS knowledge path and explicit download hook use the existing verified
    knowledge-v3 artifact/category instead of the question-v5 artifact. Other
    question tasks retain their question-model path. No old model file is
    deleted or silently replaced on a device.

The new source-reranking/progress integration above is in Android Home. Shared
iOS gets the prompt/window/schema/artifact/label fixes; full Android/iOS ranking
and personalization parity is not implied by shared source compilation.

## Verification and limits

Tests cover all time windows, prayer boundaries, midnight/day transitions,
before-Fajr/after-Isha behavior, an Isha after midnight, frozen active reading,
stale-cache visibility, source identity and malformed model selection, checksum
protection, long-source evidence after the opening, and read-only unfinished
progress selection. Existing source parser and routine invariants remain tested.

Three FluidHomeReveal screenshot references still contained the old artwork and
AI-suggested label. The comparison was inspected: current nature artwork and the
neutral label are intended; geometry was unchanged. Old references were copied
to `work/home_recommendations_audit/previous-fluid-references/` before scoped
recording. No source artwork is restored and unrelated baselines are not reset.

These are pipeline/contract checks, not a measured improvement in model relevance
or a human quality benchmark. Real on-device candidate choices, latency, Bengali
display quality and relevance across natural daily use still need evaluation.
The compact model may time out or fail validation; that must remain an honest
verified-source fallback, never a fabricated successful AI recommendation.

### Final local verification

`work/home-recommendations-final-checks-v2.log` finished successfully, including
APK assembly and normal verification against the reviewed scoped screenshots:

| Target | Tests | Failures | Skipped |
| --- | ---: | ---: | ---: |
| Android app selected regression suite | 152 | 0 | 0 |
| Core model Android JVM | 54 | 0 | 0 |
| Core model iOS simulator | 54 | 0 | 0 |
| Shared Android JVM | 204 | 0 | 1 |
| Shared iOS simulator heading suite | 2 | 0 | 0 |

Shared iOS simulator source compilation also passed. This is not a full Xcode
app build or physical iOS validation. Working-source hashes were unchanged
during the run. The tested APK and test XMLs are preserved under
`work/home_recommendations_verified_20261217/`; the latest-tested pointer is
`work/latest-tested-android-update.json`. APK SHA-256:
`85021456d06d4cfc978340c8fdf013d932f87896da3da8a653b2187012e5e24e`.
Bundled debug Salah model and normalization hashes were verified inside the APK
and remain unchanged. Installation remains pending: Samsung `R5GYC5FPXWT` was
disconnected; no other connected device was targeted.
