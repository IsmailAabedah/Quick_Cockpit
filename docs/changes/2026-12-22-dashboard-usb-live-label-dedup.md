# Change Record — 2026-12-22: remove duplicate live text in the dashboard USB music card

## Request

- User observed two identical “مباشر” labels below the song title in the home dashboard USB music card; one was clipped because of the narrow card.
- Keep the more useful playback-state indicator while ensuring the same visible label is rendered only once.

## Starting behavior and cause

- `MediaCard` displays the artist subtitle and may add a separate playback-state line while media is playing.
- The existing duplicate guard compared `subtitle != strings.liveBadge` directly. Trimming whitespace did not remove invisible Unicode formatting characters such as bidi marks/isolates. Metadata containing those controls could look identical to the localized badge while still bypassing the string equality guard.
- The exact ID3 artist payload from the physical head unit was not captured; the diagnosis is based on the presentation path and Unicode normalization gap, not a claim that a specific control character was observed on-device.

## Implementation

- Added `canonicalizeMediaSubtitle` and `shouldShowSeparatePlaybackBadge` as a small presentation policy.
- Remove Unicode `FORMAT` characters only for equivalence comparison. If metadata visually equals the localized playback badge, suppress the artist-subtitle copy and keep the dedicated playback-state badge as the single visible “مباشر” indicator.
- Keep distinct artist names intact and continue showing the playback-state badge when the artist is different or missing.
- Files changed:
  - `app/src/main/java/com/example/ui/components/MediaCard.kt`
  - `app/src/main/java/com/example/ui/components/MediaCardLabelPolicy.kt`
  - `app/src/test/java/com/example/ui/components/MediaCardLabelPolicyTest.kt`

## Invariants

- [x] USB ID3 parsing and values are unchanged.
- [x] Media source arbitration, isPlaying state, and USB transport commands are unchanged.
- [x] Artist metadata remains visible when it is different from the playback badge.
- [x] Missing artist metadata still results in one playback badge while playing.
- [x] Bluetooth assumed-state prefix and other source-specific behavior remain unchanged.
- [x] No card sizing, font, spacing, source chip, transport layout, or dashboard composition changes.

## Validation

- Focused unit tests: pending final PR gate.
- Full Build Android APK: pending final PR gate for the exact PR head.
- Physical head-unit visual test: not performed; the ID3 metadata text from the device was not available for inspection.


## Test-run investigation and additional regression repair

- Build Android APK #1219 (head `e37b513a479f9b6d0968276aefde405094cb7067`) timed out after 12 minutes with 203/204 tests completed. The final STARTED test was `SettingsRedesignTest.tripAndAlertHistoryDeletionRequireSeparateConfirmation`; the log stopped in its shared `@Before` setup immediately after `SETTINGS_TEST_SETUP_DISMISS_SCREENSAVER_BEGIN`.
- Root cause was traced to `dismissScreensaverAndAwait`: its `waitUntil` predicate called `Shadows.shadowOf(Looper.getMainLooper()).idleFor(1ms)`. That is not safely bounded when the main looper is processing callbacks that can repost under continuous Compose animation; the predicate never returned to let the outer 5-second timeout fire.
- Corrective change: the shared setup now advances only bounded Compose test-clock frames and checks the synchronous ViewModel/screensaver-overlay state. It no longer drains the main looper inside the wait predicate, and still restores the original `autoAdvance` value in `finally`.
- This is separate from the earlier #1216 test-body issue: that test needed to freeze Dashboard's infinite animation and finish the route-exit transition. Both protections are retained.

## Delivery

- Branch: `fix/dashboard-usb-live-label-dedup-20261222`
- PR: to be recorded after opening.
- Final validated head and merge SHA: to be recorded after CI and merge.
