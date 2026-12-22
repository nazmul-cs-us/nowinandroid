# Home recommendation experiment

**Offline candidate, revision 3.** The installed v3 model remains active. The new component is a ten-output linear classifier trained on frozen token embeddings from the local merged Deenly Knowledge v6 Qwen checkpoint. It scores individual passages. The transformer and text generation weights are unchanged. The model cannot create a quotation, reference or artwork title.

## Reproduce locally

Run in the repository root with Python 3.11 and the dependencies in training/quiz_model/requirements-hf.txt. The local checkpoint must include tokenizer.json, the safetensors index and the embedding shard. The default checkpoint path is build/knowledge-model/deenly-knowledge-v6-trained/merged.

```sh
source .venv-knowledge-model/bin/activate
python training/quiz_model/fetch_sources.py --home-ranker --output-dir build/recommendation-v4/sources
TOKENIZERS_PARALLELISM=false python training/home_ranker/train.py
python training/home_ranker/verify.py
```

The output directory is build/recommendation-v4/revision3. Use --out on both scripts for another run. The files include the trained head, ordered intents, evaluation, score table and audit. The score table contains local record keys, exact English text hashes, neural scores and context-adjusted scores. Bukhari keys start with b, Quran keys use q followed by surah and ayah, and other keys use the database stem and row ID. These are internal database keys. Display original sources and citations through the app's repositories.

## Evaluation and limits

The run verified 74,189 records including 6,236 Quran verses, 67,648 Hadith records and 305 duas. Arabic and Bengali Quran verse keys were checked for alignment. Only English content was ranked. The datasets carry database provenance, which does not establish the religious grading of individual narrations.

Training used 54,866 records, validation 6,731 and testing 6,760. Exact normalized copies share a partition. The remaining 58 development records and 5,774 records from Sunan an-Nasa'i and matching copies were excluded from the final fit. Different translations or paraphrases of the same teaching may still occur across splits. Earlier experiments included an-Nasa'i. The final examples were selected by the coding assistant before the third fit and have no independent expert review.

Epoch 7 had the best validation score. Macro average precision was 0.9534 on automatically assigned topic labels. Fajr was lowest at 0.7977. This measures agreement with text patterns. It cannot establish accuracy or usefulness on the live home tiles.

Of 13 hand-selected three-way checks from an-Nasa'i, the neural head chose 11 preferred passages and tied twice on Qibla. The rules alone and the combined approach each chose all 13. The audit replays all six candidate orders, checks exclusions and confirms every score row's source text hash. It treats ties and nonpositive scores as abstentions. Scores are uncalibrated. The rules-only comparison uses the new experimental rules, not production v3.

Keep this candidate offline. Before considering release, collect independently reviewed live candidate sets with several plausible same-topic choices and explicit no-match cases. Compare against production v3 and rules alone, including prayer windows, Friday restrictions, language, duplicate rate, reading progress, source fidelity and Android latency. The five daily-prayer scores assume a weekday. Friday cases require separate scheduling. The current head cannot determine the reader's exact surah progress or replace the app's eligibility checks.

## Semantic retrieval and the 99% release criterion

This separate offline experiment uses the same verified databases as revision 3. It compares a frozen English sentence encoder to the encoder plus a newly trained 384-by-10 linear head. The contextual ranking uses 80% maximum chunk cosine and 20% sigmoid topic score. Neither is a calibrated probability. The model reads English and returns database keys. Arabic and Bengali alignment checks do not evaluate translation quality.

Run the source fetch above, then run the following from the project root. The encoder is [all-MiniLM-L6-v2](https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2/tree/1110a243fdf4706b3f48f1d95db1a4f5529b4d41). The APK does not need the encoder for this experiment.

```sh
set -e
source .venv-knowledge-model/bin/activate
D=build/recommendation-v4/minilm
mkdir -p "$D"
for f in config.json tokenizer.json tokenizer_config.json vocab.txt special_tokens_map.json model.safetensors; do
  curl -fsSL --retry 2 "https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2/resolve/1110a243fdf4706b3f48f1d95db1a4f5529b4d41/$f" -o "$D/$f"
done
python training/home_ranker/semantic.py
python training/home_ranker/retrieve.py
python training/home_ranker/benchmark.py
python training/home_ranker/audit_candidate.py
python -m unittest discover -s training/home_ranker
```

The output directory is build/recommendation-v4/semantic. Indexing uses overlapping 192-token windows with a 32-token stride. Training uses weak labels, with the same exclusion rules as revision 3. The 13 old an-Nasa'i comparisons are regression checks, already seen in development. They measure selection among three passages and cannot establish full-corpus relevance.

The benchmark runs 2,000 simulated cases per tile, including 100 empty pools each. It checks exclusions, duplicate normalized English text, weekday eligibility, and exact ayah continuity. It simulates available sources and recent history. It does not replay actual users. A raw cosine cutoff of 0.45 applies except for direct verse lookup and explicit morning, evening and bedtime chapters in Fortress of the Muslim. Those chapters constrain eligibility before ranking. Some chapters contain usage instructions which still require review. The benchmark deliberately reuses contexts. Its counts measure routing behavior and coverage only.

The file `review.csv` lists distinct semantic choices once per tile and intent. Review for topic, day, time, applicability, grading, context, wording and reference fidelity. The local reference must be resolved against the named database before display. Use this list for development feedback only. Do not expand the ratings across repeated simulated cases and claim independent accuracy.

For release, independently sample previously unseen end-to-end scenarios, including empty pools, stale data and difficult adjacent topics. Preserve a separate test set after tuning. Collect a CSV with columns scenario_id, tile, selected_id, reviewer, verdict. Allowed tiles are prayer, salah, reading, qibla and guidance. Each adjudicated case needs a distinct ID. Use relevant, irrelevant or unsafe for displayed suggestions and correct_abstention or missed for blank selections. A wrong citation or unsafe religious claim counts as unsafe. Verify independent review and provenance outside the script. The CSV alone cannot prove independence.

```sh
python training/home_ranker/release_gate.py independently_reviewed.csv
```

The proposed gate requires at least 2,000 independently reviewed cases per tile, a 99% lower precision bound on each tile, no unsafe outputs and at least 90% coverage excluding correct abstentions. The bound uses a one-sided Wilson score with a five-tile Bonferroni adjustment. The coverage threshold is an experimental safeguard against abstaining on most requests. The script has no deployment privileges.

### Semantic run results

The combined head selected 12 of 13 preferred records on the reused diagnostic, compared with 10 of 13 using sentence similarity alone. The combined scorer preferred local an-Nasa'i record 2902 over 490 for one Qibla query. This diagnostic omits production safeguards and is not a live app score.

The routing simulation returned 9,434 records. It withheld all 500 empty pools, plus 66 additional guidance cases. The four other tiles covered all 1,900 nonempty scenarios each. Guidance covered 1,834 of 1,900. The first run covered 1,627 guidance cases. That change reflects source chapter filtering in place of a cosine cutoff for timed duas. No human relevance labels were collected. The release gate remains closed.

### Final context audit

The ordinary prayer feed now excludes travel-specific guidance and entries with explicit weak or fabricated grade markers. This screening does not independently authenticate any narration. Qibla retrieval now checks both direct instructions and the change of prayer direction from Jerusalem to Makkah. The unfiltered single-query diagnostic is retained for comparison. The contextual path passed both previously observed Qibla regression cases. These examples influenced development.

The final export audit checked 13,084 ranked tile and passage pairs against the original databases, replayed source constraints on 10,000 scenarios, and verified the unmodified review texts and their hashes. There are 238 distinct semantic choices in the review packet. None has independent approval. This package is for offline evaluation and is not approved for distribution as an app update.

For local reproduction, extract the archive at the repository root, use the existing source manifest and database fetch command, and run the audit. The index and model artifacts are in build/recommendation-v4/semantic. Use only trusted locally built PyTorch files.

### Android demo integration

The demoDebug variant reads a precomputed ranking table from `app/src/demoDebug/assets/home_semantic.tsv`. Run `python training/home_ranker/export_android.py` after the semantic export audit. The input rankings and source databases must match the audit hashes. If exporting a different table, update the cache version in HomeSemanticRankings to the first 12 characters of the new SHA-256 digest prefixed with `semantic-`.

Each tab-separated line contains an intent, Android source ID and the SHA-256 digest of the original English passage. Order within each intent determines preference. The loader verifies the text before displaying a candidate. Exact reading progress and time-specific routine restrictions still apply. Local asset availability and source type constrain selection. The app retains existing behavior for unsupported routes. The v3 text generator remains separate. The demo requires no encoder inference to use the new rankings. Production builds do not include this table.
