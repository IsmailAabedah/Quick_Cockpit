# Change Record — 2026-12-22: Hide Global Alert Summary in Notification Center

## Request

- User's requested outcome: do not show the global alert summary banner above the notification center because that page already presents the complete notification inbox; retain the banner on all other routes whenever there is a reason to show it.
- Explicitly out of scope: changing the top-strip notification bell/count, alert lifecycle, read state, severity/count presentation, active-alert source or notification deep links.

## Starting state and cause

- Current observed behavior: `CockpitRoot` composed `VehicleAlertCenterHost` whenever `activeAlerts.isNotEmpty()`, before composing the current route. The condition did not consider `currentRoute`, so the summary remained above `NotificationCenterScreen`.
- Evidence and root cause: the route-content `Column` in `MainActivity.kt` renders the banner before the nested `CockpitPageViewport` and route switch. This structural placement is correct for normal pages but redundant on `NOTIFICATION_CENTER`.
- Relevant parent/caller/shared-component path: `MainActivity.CockpitRoot → route-content Column → VehicleAlertCenterHost → CockpitPageViewport → CockpitAnimatedContent → NotificationCenterScreen`.

## Planned result before coding

- Expected before-state: active alert summary remains visible on every route, including the complete notification center.
- Expected after-state: show the banner exactly when active alerts exist and the current route is not `NOTIFICATION_CENTER`. When the notification center opens, remove only the summary composable so its route receives the reclaimed vertical space. When navigating elsewhere, show it again automatically if alerts remain active.
- Layout/behavior budget: preserve the banner's current placement, root metrics, width beside the RTL navigation rail, click target, one-line message, count/severity semantics and its real reserved height on ordinary routes.
- Nearby behavior that must remain unchanged: top-strip notification bell/count, active-alert state, read/unread/history state, audio, notification filters/cards, deep-link routing, global alert banner presentation on all other pages.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/MainActivity.kt`
  - `app/src/main/java/com/example/CockpitRootPolicy.kt`
  - `app/src/test/java/com/example/NotificationThemeIntegrationTest.kt`
  - `docs/PROJECT_MAP.md`
  - `docs/WORKING_RULES.md`
  - `docs/LESSONS_LEARNED.md`
  - This change record.
- Summary of the minimal change: add a pure root-route visibility policy and use it to gate only the `VehicleAlertCenterHost`; strengthen the cross-theme test to navigate from a regular route by tapping the banner, then assert that the banner is absent while all notification filters/cards remain visible and usable.
- Rejected or reverted approach: clearing or marking active alerts read on entry would alter alert lifecycle and counts. Hiding the entire top status strip would remove unrelated controls and the notification bell. Neither is appropriate.

## Invariants checked

- [x] Active alert data, lifecycle, audio, severity and count are unchanged.
- [x] The top-strip actions and notification bell/count remain in place.
- [x] The banner remains in its existing position with the same width, click behavior and reserved space on all ordinary routes.
- [x] Only the notification-center route omits the banner; its full route viewport is available to filters and events.
- [x] Arabic RTL, compact viewport and all four theme profiles are covered by the route-transition integration test.
- [x] Other route content, navigation rail and notification event interactions are unchanged.

## CI failure investigation and correction

- The first full gate, Build Android APK [#1226](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50912619309), did not report a test assertion failure. The unit-test step was terminated by its 12-minute timeout.
- The last trace marker was `SETTINGS_TEST_SETUP_DISMISS_SCREENSAVER_BEGIN` in `SettingsRedesignTest`; the matching completion marker was absent, and the test body had not started.
- The blocking setup path called `dismissScreensaver()` (a synchronous StateFlow update) and then queried `fetchSemanticsNodes()` inside a `waitUntil` predicate. That semantics query performs Compose synchronization and can wait for global idleness while the Dashboard's continuous animation remains composed; in that case, control never returns to the outer predicate for its five-second timeout.
- Corrective change: remove the semantics query and the unnecessary polling loop from the shared `@Before` helper. Freeze automatic clock advancement, dismiss the screensaver synchronously, advance one explicit Compose frame for recomposition, assert the ViewModel state, and restore the prior clock setting in `finally`. No production UI, alert, or screensaver behavior was changed.
- Verification of the corrected test harness: the next single full gate for the updated PR head is pending.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | `:app:testDebugUnitTest --tests com.example.NotificationThemeIntegrationTest` | Pending final PR gate |
| Unit/Robolectric suite | Build Android APK run [#1226](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50912619309) on head `316c07c21679110f24d966c6076bdd750017cd44` | Timed out at 12 minutes in shared `SettingsRedesignTest` setup; no assertion failure was reported. Corrected-head gate pending. |
| Android Lint | Build Android APK PR workflow | Pending |
| Debug APK build / verification | Build Android APK PR workflow | Pending |
| PR CI | Build Android APK workflow for the corrective PR head | Pending; one full run will validate the corrected test setup and app change. |
| Physical head unit | Global alert banner visibility checked on actual device | Not performed |

## Delivery

- Branch: `fix/hide-global-alert-banner-in-notification-center-20261222`
- PR: [#200](https://github.com/IsmailAabedah/Quick_Cockpit/pull/200).
- Original PR head: `316c07c21679110f24d966c6076bdd750017cd44` (failed gate #1226 due to the test setup timeout above).
- Corrective PR head SHA: Pending until the completed change-set commit is created.
- Merge commit SHA: Pending.
- Final main SHA verified: Pending.

## Remaining limitations / follow-up

- Untested behavior: physical head-unit visual behavior.
- Device-specific uncertainty: none expected for this route-only Compose condition; physical layout remains unverified.
- Known follow-up: none.
