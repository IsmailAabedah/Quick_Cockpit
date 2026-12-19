# Change Record — 2026-12-20: prevent Compose tests hanging on the animated screensaver

## Request

- User's requested outcome: Investigate the apparently stuck Android CI run comprehensively and fix its actual cause.
- Explicitly out of scope: Changing production screensaver behavior, extending the CI timeout to mask a blocked test, modifying radio runtime behavior, or changing USB/Bluetooth/CAN/MCU/steering-wheel integrations.

## Starting state and cause

- Current observed behavior: Build Android APK workflow run #1063 for PR #172 exceeded the 8-minute `Run unit tests` step timeout. The last logged test was `SettingsRedesignTest.separatedDayNightAndGaugeStyleUpdateDashboardAndResetRequiresConfirmation`; the workflow then ran lint and APK assembly successfully, but skipped APK verification/upload because unit tests had failed.
- Evidence and root cause: `SettingsRedesignTest` called `composeTestRule.waitForIdle()` before obtaining the ViewModel and dismissing the screensaver. `ScreensaverOverlay` uses `rememberInfiniteTransition` with an `infiniteRepeatable` glow animation, so the Compose tree cannot reach global idleness while that overlay is visible. The test only called `vm.dismissScreensaver()` after the unbounded wait. Several other tests in the same class also used unbounded global-idle waits around route changes.
- Relevant parent/caller/shared-component path: `SettingsRedesignTest` → `MainActivity.CockpitRoot` → `ScreensaverOverlay`; `CockpitViewModel.dismissScreensaver()` owns the overlay state.

## Planned result before coding

- Expected before-state: Tests depended on global Compose idleness even when an infinite animation could remain active, and dismissed the overlay only after waiting.
- Expected after-state: Tests dismiss the screensaver first, use bounded `waitUntil` checks for the state and semantic node that matter, and avoid unbounded global-idleness waits across route changes.
- Layout/behavior budget: Test-harness-only correction. No app UI dimensions, visual styling, timing policy, animation behavior or production state logic changes.
- Nearby behavior that must remain unchanged: Settings navigation, day/night and gauge-style persistence, reset confirmation, route transitions, and all radio/media/device integrations.

## Implementation

- Files changed: `app/src/test/java/com/example/SettingsRedesignTest.kt`, this change record.
- Summary of the minimal change: Added helpers that freeze `composeTestRule.mainClock.autoAdvance`, dismiss the screensaver through the ViewModel, and advance frames explicitly until the overlay semantic node disappears and the Settings navigation node is present. The principal regression test deliberately composes the animated screensaver and dismisses it using the same frozen-clock pattern already used in `ScreensaverThemeIntegrationTest`. Removed all 17 unbounded `waitForIdle()` calls from this test class; existing bounded state/semantics waits remain, and the confirmation dialog is explicitly awaited to close.
- Rejected or reverted approach: Do not merely raise the 8-minute CI timeout; that would leave an unbounded test synchronization defect in place.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space: production files untouched.
- [x] Top strip actions/order and existing navigation rail: production files untouched.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport: no production layout changes.
- [x] Arabic RTL and supported language/numeral behavior: no production strings or localization changes.
- [x] Four themes and day/night polarity: production theme behavior untouched; settings test assertions retained.
- [x] Six dashboard presets / combined navigation + trip information: untouched.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions: untouched.
- [x] Vehicle sprite interactions/overlays: untouched.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations: unchanged.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | `:app:testDebugUnitTest --tests com.example.SettingsRedesignTest` | Pending new PR workflow run. |
| Unit/Robolectric suite | `:app:testDebugUnitTest`, PR #172 workflow #1063 on `88a5d9a75f87da4d79cf6391f05d68bc9fbb74fb` | Failed: test step timed out after 8 minutes while the named settings test was running. |
| Android Lint | PR #172 workflow #1063, exact same head | Passed: `:app:lintDebug`, BUILD SUCCESSFUL in 2m 18s. |
| Debug APK build / verification | PR #172 workflow #1063, exact same head | `:app:assembleDebug` passed in 35s; APK verification and upload were skipped because unit tests had already failed. |
| PR CI (include run URL and exact head SHA) | [Workflow #1063](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50541737700), head `88a5d9a75f87da4d79cf6391f05d68bc9fbb74fb` | Failed due to the unbounded test wait described above. Corrective run pending after this commit. |
| Physical head unit | Not performed. | Automated test synchronization evidence only. |

## Delivery

- Branch: `feat/radio-secondary-controls-row-20261220`
- PR: [#172](https://github.com/IsmailAabedah/Quick_Cockpit/pull/172)
- PR head SHA validated: Pending corrective CI run.
- Merge commit SHA: Not merged.
- Final main SHA verified: Not applicable; PR remains open.

## Remaining limitations / follow-up

- Untested behavior: Full unit/Robolectric suite on the corrected test harness; await the new exact-head PR workflow. The intermediate workflow #1064 began before this frozen-clock refinement and is not the merge-gating run.
- Device-specific uncertainty: Physical notification-banner appearance and radio touch ergonomics remain unverified on the API 25 head unit.
- Known follow-up: Inspect the next workflow's unit-test completion, APK verification and artifact upload before any merge.
