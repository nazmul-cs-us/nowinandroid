# Home reading justification — 17 December 2026

Home reading **paragraphs** use word justification. Headings, source labels,
citations, prayer times, buttons and metadata keep their existing alignment.

- Android's native card uses `JUSTIFICATION_MODE_INTER_WORD` for excerpt bodies
  and full inline Hadith passages. A reused title view explicitly resets to
  `JUSTIFICATION_MODE_NONE` when it represents a heading again. The API is
  guarded for Android 26+; there is no manual spacing fallback on older systems.
- Android's Home reflection passage uses Compose `TextAlign.Justify`, with full
  paragraph width. The reflection heading and citation are unchanged.
- The shared card gains an optional paragraph-alignment parameter; shared Home
  opts into justification. Other users of the component retain their defaults.

Native paragraph layout handles final lines and script direction. No spaces,
words, punctuation, verse breaks, translations, font choices, sources or copied
text are rewritten. The existing Arabic font spans are retained, and there is
no forced letter spacing or title stretching. Native TextView measurement and
drawing remain in sync with the row-height correction.

Two regressions failed before implementation: paragraph mode was NONE instead
of INTER_WORD. Tests check excerpt/inline-passage mode, unchanged headings and
citations, exact Bengali/Arabic content, and resetting a reused heading.
Phone appearance, especially script shaping and large-text wrapping, still
requires visual verification; setting a layout mode is not an accessibility
or typography conformance claim.
