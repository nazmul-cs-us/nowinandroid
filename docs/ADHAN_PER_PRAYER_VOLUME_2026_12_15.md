# Per-prayer adhan volume correction — 15 December 2026

## Checked behavior

The Samsung's stored settings at inspection were master 5%, Asr override 100%,
and no overrides for Fajr/Dhuhr/Maghrib/Isha (therefore 5%). Its speaker alarm
stream was at index 15/15. Stored playback logs showed the service applying each
prayer's resolved value, including 5% with gain 0.0025. No sound was triggered and
no volume changed during this inspection.

The editing path was not a reliable per-prayer control:

- Every prayer opened Android's one shared alarm-volume bar at the device level,
  not that prayer's saved percentage.
- Its global VOLUME_CHANGED listener did not filter the changed stream and could
  remain armed after leaving Settings. Unrelated volume changes could overwrite
  the last selected prayer.
- Independent IO read/copy/save jobs could race, and the partial setter started
  from an asynchronously initialized flow rather than persisted values.

## New control

The same Home/Settings speaker icons now open a clearly titled prayer-specific
editor. It loads the selected prayer's effective stored value, edits a local
0–100 draft, and writes only after **Save &lt;prayer&gt; volume**. Cancel writes nothing.
**Use default** clears only that prayer's nullable override when saved; merely
opening/saving an unchanged default does not turn it into an unrelated override.
Zero remains muted. Saving a level never enables a disabled adhan toggle.

The editor does not play a preview, write an AudioManager stream, register a global
volume-change listener, or replace other prayers' settings. Android alarm volume
remains the overall playback ceiling, and a muted-device warning is informational.
The existing player-gain curve, adhan scheduling, volume-key mute behavior, other
audio settings and user choices are unchanged.

The repository serializes notification initialization and partial volume edits,
reads persisted preferences for each partial edit, commits an explicit volume
Save before reporting success, and publishes the updated flow. Existing streamed
settings interactions retain their asynchronous write behavior. Backup mirroring
is serialized and reads the newest stored JSON so an older queued edit cannot
replace a newer prayer's backup values.

## Verification

Targeted tests cover different saved levels, reopening/repository recreation,
concurrent edits of different prayers, preservation of all non-volume fields,
default/zero/clamping, unknown prayers, draft/cancel behavior, changing the selected
prayer, and immunity to unrelated system volume broadcasts. Existing playback
gain/selection tests are retained. Tests do not play audio on the real device.

Inspection/build evidence is under `work/adhan_volume_audit/20261215-115242/`.
The approved volume work was temporarily paused for the driving false-positive
safety correction; both changes remain separately documented and tested.
