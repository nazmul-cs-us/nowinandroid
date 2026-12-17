# Early-cycle Salah undercounts — 16 December 2026

## Preserved evidence

User report: two four-rak’ah prayers were estimated as three and two.

- Afternoon saved result: candidate start 14:46:10.336, end 14:50:18.528,
  estimate three. The original 3,664-window recording covers
  14:43:48.157–14:50:23.312 and retains its original unclassified/unreviewed labels.
- Evening saved result: candidate start 19:09:43.477, end 19:12:58.715,
  estimate two. Only diagnostic logs were found for that prayer; no evening raw
  JSONL was found in the app's private/external recording inventory.
- The installed APK at inspection was
  `8dc5cd38cc83eb711b9af83f917484287003d83da359f90c558eab812f4d4265`.

Read-only copies, checksums and analysis:
`work/salah_recording_audit/two_four_rakah_undercounts_20261216-201605/`.
The recognition inputs never include the saved target count, pocket selection,
participant, draft labels or expected number of cycles. Replay strips those
fields and supplies no model predictions. No existing mark or review summary
is corrected automatically from the analysis.

## Failures and correction

1. **Small initial bow.** The afternoon's first ordered bow-like phone movement
   is approximately 3.44° between raw stable gravity holds, below the 5° initial
   gate. The initial candidate threshold is now 3°. This does not confirm a
   prayer: the separate return, both floor holds and intervening sit remain
   mandatory. The stricter initial/continuation distinction is retained.
2. **Lateral floor movement.** A trouser-pocket phone's lateral displacement in
   prostration need not have the same sign as its bow displacement. The initial
   floor gate now requires a distinct held displacement from standing and bow,
   corroborated by the ordered sit and matching second floor hold, rather than
   a bow-half-plane assumption. The existing distinct-floor protections remain.
3. **Premature return frame.** A bow can contain an intermediate sideways
   plateau accepted as a bounded return. The original standing reference is now
   retained. A subsequent clearly standing hold can recover that frame before
   the first prostration, instead of inheriting the intermediate alignment.
4. **Completion during a settling floor candidate.** In raw replay, the
   ten-second evidence cutoff could land a few callbacks before a real 800ms
   floor hold became stable. A geometrically plausible floor candidate can now
   receive a bounded settling allowance: at most two extra seconds beyond the
   evidence deadline, and at most one second since its last plausible input.
   This does not refresh accepted evidence, advance a stage, or increment a
   count. Repeated unstable candidates still expire. Gaps, invalid inputs and
   vehicle suppression retain their independent reset/veto behavior.
5. **Unconfirmed setup tilt blocking the first real cycle.** The evening logs
   show an early phone-setup tilt trapping recognition in RETURN while a new
   long standing frame is held. After a 15-second stable unconfirmed hold, the
   detector retains an alternative standing interpretation. A proper return to
   the original frame still takes priority (so a genuine long bow is preserved).
   Otherwise a new distinct bow can establish the alternative frame. No
   completed cycle is discarded to perform this recovery.
6. **Short return repeatedly split by jitter.** A return candidate previously
   restarted whenever the relative closeness to standing/bow flipped near the
   boundary. It now starts a new hold when departing the held bow, not whenever
   wobble crosses the midpoint again.

The session-wrapper settling policy is identical in Android and shared iOS.
Motion estimates still have no calibrated probability and do not auto-complete
daily prayers. The vehicle guard, audio/Focus/DND choices, notifications,
training eligibility and model assets are not relaxed or changed by this fix.

## Evidence strength

- Before correction, standalone afternoon raw replay returned `[1]` while the
  live background service had saved three. These are different input histories
  and window alignments, not identical serialized detector states. Do not claim
  that raw replay exactly reproduced the live result of three.
- The corrected original-window replay returns `[4]` as one session. Ten start
  offsets, omitting only up to the first ~6 seconds of phone setup while
  preserving the prayer, each also return `[4]`. These test start sensitivity;
  they are not reconstructed sub-window hardware-phase tests.
- Older original two-, three- and both four-rak’ah recordings still return
  `[2]`, `[3]`, `[4]`, `[4]`. All three NOT_PRAYING raw recordings remain empty.
- Evening diagnostic-direction probes change from `[2]` to `[4]` with the
  corrected reference/return handling, across four gyro sensitivity settings.
  **These are approximate derived-mean probes, not raw replay.** Rounded pitch
  and roll cannot recreate the original samples (especially near ±90°), and
  magnitude of mean gyro cannot recover true gyro RMS. The code must not be
  tuned to force four by treating these approximations as ground truth.
- Synthetic regressions cover the observed small bow, lateral prostration,
  returned-frame recovery, setup-tilt recovery, genuine prolonged bow, settling
  deadline, finite grace, and vehicle veto. Failing pre-fix evidence is retained.

No physical re-prayer validation has been performed. Sensor-only recognition
remains experimental; neither these cases nor the negative controls establish
general accuracy for all placements and non-prayer activities.

## Final verification and installation status

- Prayer-engine JVM and iOS simulator: 64 passing tests on each target.
- Shared JVM: 201 passing checks; one existing optional private replay skipped.
- Shared iOS simulator: ten selected motion/parity tests passing.
- Android: 73 targeted checks passing; one existing optional check skipped.
- Shared iOS simulator source compilation and Android demo debug assembly passed.
- Final raw replays: afternoon `[4]` at all ten start offsets; older recordings
  `[2]`, `[3]`, `[4]`, `[4]`; no confirmations for the three NOT_PRAYING controls.
- Experimental model/normalization and original copied evidence hashes remain
  unchanged. No new model was trained or made authoritative.
- Tested APK SHA-256:
  `ff388d4885c649e34d11c7cf2a0104d94ac5cead4c683bfe00e77963ed025b93`.

The initial installation preflight found Samsung `R5GYC5FPXWT` disconnected,
before any install or write was attempted.

On 17 December, after reconnection and an explicit install request, the pinned
tested APK was successfully installed on that Samsung. Its installed hash was
verified against the tested hash above. Immediately afterward all existing user
preference files matched the fresh snapshot; only Firebase heartbeat library-key
ordering changed, which was separately inspected as runtime bookkeeping.

The phone disconnected before the remaining post-install recording/media hash,
alarm/DND and startup sensor-health checks could finish. Those checks are
**incomplete**, not claimed as passed. Evidence:
`work/salah_recording_audit/two_four_rakah_undercounts_20261216-201605/install_20261217-101534/`.
Live counting remains unverified; in particular, the evening evidence remains an
approximate diagnostic reconstruction, not a raw replay or hardware success.
