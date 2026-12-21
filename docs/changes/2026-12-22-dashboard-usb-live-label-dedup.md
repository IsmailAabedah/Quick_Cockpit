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

- `MediaCardLabelPolicyTest`: 5/5 cases passed in Build Android APK #1220, covering plain/bidi duplicate text, distinct artist metadata, missing artist metadata and paused playback.
- Full JUnit/Robolectric suite: Build Android APK #1220 passed 488 tests (0 failures, 0 errors, 0 skipped) on exact head `6c8fbc39e9b45051e078af37566ae0032893c0a2`.
- The same run verified the previously unstable SettingsRedesignTest setup: all 8 screensaver setup begin markers had corresponding completion markers, and the trip/alert deletion test reached both completion stages. Unit test step completed in 2m32s.
- Android Lint: success in #1220.
- Debug APK assembly, verification and artifact upload: success in #1220. APK artifact SHA-256 digest: `12658efc06a7a263587b658de1fedd3904c6f4ae75a887eb0a507faf8e41ac52`.
- Post-merge verification: #1221 succeeded on merge SHA `b1a8b8194add20dc3c0416253a4389587ece569c`; the validation detector skipped the duplicate Build APK job.
- CI incident: #1219 timed out after 12 minutes, with 203/204 tests completed. The final setup marker showed the shared `@Before` helper was stuck while draining the main looper from inside `waitUntil`. Removing that looper drain and advancing bounded Compose frames resolved the setup hang.
- Run links: [#1219](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50899550642), [#1220](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50902522644), [#1221](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50903524006).
- Physical head-unit visual test: not performed; the exact ID3 artist payload from the device was not captured.


## Test-run investigation and additional regression repair

- Build Android APK #1219 (head `e37b513a479f9b6d0968276aefde405094cb7067`) timed out after 12 minutes with 203/204 tests completed. The final STARTED test was `SettingsRedesignTest.tripAndAlertHistoryDeletionRequireSeparateConfirmation`; the log stopped in its shared `@Before` setup immediately after `SETTINGS_TEST_SETUP_DISMISS_SCREENSAVER_BEGIN`.
- Root cause was traced to `dismissScreensaverAndAwait`: its `waitUntil` predicate called `Shadows.shadowOf(Looper.getMainLooper()).idleFor(1ms)`. That is not safely bounded when the main looper is processing callbacks that can repost under continuous Compose animation; the predicate never returned to let the outer 5-second timeout fire.
- Corrective change: the shared setup now advances only bounded Compose test-clock frames and checks the synchronous ViewModel/screensaver-overlay state. It no longer drains the main looper inside the wait predicate, and still restores the original `autoAdvance` value in `finally`.
- This is separate from the earlier #1216 test-body issue: that test needed to freeze Dashboard's infinite animation and finish the route-exit transition. Both protections are retained.

## Delivery

- Branch: `fix/dashboard-usb-live-label-dedup-20261222`
- PR: [#196 — Remove duplicate live label in dashboard USB music card](https://github.com/IsmailAabedah/Quick_Cockpit/pull/196)
- Exact validated head: `6c8fbc39e9b45051e078af37566ae0032893c0a2`
- Squash merge / verified main SHA: `b1a8b8194add20dc3c0416253a4389587ece569c`
- The post-merge workflow #1221 confirmed the PR head had already passed and skipped rebuilding the APK.
