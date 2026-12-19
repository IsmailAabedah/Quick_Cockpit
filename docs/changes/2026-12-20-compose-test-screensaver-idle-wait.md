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
| Focused regression | `SettingsRedesignTest.separatedDayNightAndGaugeStyleUpdateDashboardAndResetRequiresConfirmation` within `:app:testDebugUnitTest` | Passed on the final PR head; the test composes the active infinite-animation screensaver, freezes the Compose clock and dismisses it through the bounded helper. |
| Unit/Robolectric suite | `:app:testDebugUnitTest`, workflow #1067 on `904b1638346e5c6e4ba720893c333bec506ac3c8` | Passed: 445 tests across 83 suites, 0 failures, 0 errors. |
| Android Lint | PR #172 workflow #1067, exact same head | Passed. |
| Debug APK build / verification | PR #172 workflow #1067, exact same head | Build, APK verification and artifact upload all passed; `quick-cockpit-debug-apk` artifact ID `17332928209`. |
| PR CI (include run URL and exact head SHA) | [Workflow #1067](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50546306663), exact head `904b1638346e5c6e4ba720893c333bec506ac3c8` | All steps succeeded. The earlier #1063 timeout is resolved without increasing the 8-minute test timeout. |
| Physical head unit | Not performed. | Automated test synchronization evidence only. |

## Delivery

- Branch: `feat/radio-secondary-controls-row-20261220`
- PR: [#172](https://github.com/IsmailAabedah/Quick_Cockpit/pull/172)
- PR head SHA validated: `904b1638346e5c6e4ba720893c333bec506ac3c8`
- Merge commit SHA: `092af6aae8983a46052a30315ff19a103d7bef3d`
- Main code merge SHA verified: `092af6aae8983a46052a30315ff19a103d7bef3d`

## Remaining limitations / follow-up

- Untested behavior: None within the automated suite; the final run #1067 passed all 445 unit/Robolectric tests. Physical launcher/screensaver behavior on the API 25 head unit was not tested.
- Device-specific uncertainty: Physical notification-banner appearance and radio touch ergonomics remain unverified on the API 25 head unit.
- Known follow-up: Physical head-unit validation only; the exact-head CI gate passed and PR #172 is merged.
