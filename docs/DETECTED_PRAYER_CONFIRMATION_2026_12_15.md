# Detected-prayer confirmation and completion provenance

## User flow

1. The existing silent **Prayer detected** notification remains an estimate. It
   does not check off Today's Salah.
2. When a confirmed detection session ends, a separate silent **Confirm detected
   prayer** notification offers **Confirm prayer completed**. The summary is also
   available inside the expanded Today's Salah tile if notifications are blocked
   or dismissed.
3. Opening the action only opens a review dialog. No prayer is preselected. The
   user chooses the prayer and calendar date, then explicitly confirms marking it.
   The estimated rak'ah count never chooses or restricts the prayer.
4. **Not now** leaves the suggestion pending. **Not a daily prayer / dismiss
   suggestion** consumes it without marking any daily prayer.

The date defaults to the detected session's candidate-start date, not the day an
old notification happens to be opened. The user can correct the date within the
tracker's recent-history window. Future dates and non-daily prayer keys are
rejected. A model/motion session ending is not itself proof that the user completed
a prayer; the dialog states that detection can be wrong.

## Honest origin labels

- The current experimental counter uses motion sequences, so its suggestions say
  **Automatic detection · experimental**, not that an AI verified the prayer.
- Actual model-based suggestions say **AI detection suggestion**.
- After confirmation, Today's Salah shows an **Auto** or **AI** badge and the
  expanded tile states **Suggested by automatic/AI detection · confirmed by you**.
- Existing manual marks stay manual. Confirming an already-marked prayer does not
  overwrite its source. Unmarking clears the detection provenance; a later manual
  mark remains manual.

Completion confirmation is **not** ML label review. No raw recording, draft label,
`human_reviewed` flag, training eligibility, or model asset is modified. Old sensor
recordings are not automatically imported as completed daily prayers.

## Persistence and notification safety

`DetectedPrayerSessions` stores bounded, recent summary records in the new private
`salah_detection_suggestions` preference file. Summaries have random session IDs,
timestamps, estimated count, method and review state, but no raw sensor data.

`PrayerTracker` retains its existing `prayed_prayers_<date>` string sets for
compatibility. A new user-confirmed completion writes the selected prayer and its
`detected_confirmation_<date>_<prayer>` provenance together. Session review is
consumed afterwards. Repeated taps/replayed actions cannot mark a second prayer
or overwrite a pre-existing manual completion. Confirmation work runs off Main;
UI feedback and dismissal return explicitly to Main.

Review PendingIntents are immutable and unique per session, using explicit
MainActivity intents. There is no background activity launch or exported marking
receiver. Notification taps never perform bookkeeping directly. Reviews use a
per-session notification tag, so dismissing an old review cannot cancel a newer
session's start notification. Permission/app/channel blocks are respected; pending
summaries remain available in-app. Voice, DND and existing notification choices are
unchanged. No new tab or Qibla/navigation rearrangement is introduced.

Tests cover explicit selection and consent, dismiss/cancel, legacy/manual records,
idempotency, multiple sessions, date/midnight handling, permission denial, truthful
provenance, and preservation of unreviewed raw recording files.

## Verified build and installation

The final targeted Android run passes **64 tests**, with one optional private-input
test skipped. This includes 11 session/provenance persistence tests, 14 notification
tests and 6 confirmation UI tests, plus existing detection/status regressions.
The demoDebug APK builds successfully.

Installed and launched on Samsung `R5GYC5FPXWT` on 15 December at approximately
11:16 local time. Built and installed APK SHA-256 both equal
`9ab5ad52575cd2bd8cd55f5018e37905ab87bb2704e35264a9a16357638c7260`.
Protected preferences—including the existing daily prayer marks—and all three
on-device recording hashes are unchanged. System DND remains off; other settings
and model/normalization assets are preserved.

No fake detection suggestion or prayer completion was injected on the real phone.
The new completion journey is verified by targeted UI/unit tests, **not yet by a
new actual detected session followed by on-device user confirmation**. Existing
recordings are not retrospectively marked as prayed or relabelled by this update.

Evidence: `work/salah_recording_audit/install_confirmation_20261215-111619/`.
