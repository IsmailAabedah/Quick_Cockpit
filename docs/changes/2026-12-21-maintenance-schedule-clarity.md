# Change Record — 2026-12-21: maintenance schedule status and safe interval clearing

## Request

- Make it clear that maintenance intervals can be configured before a service is logged, without suggesting that a service has already happened.
- Distinguish a configured schedule awaiting a baseline from a schedule with no intervals.
- Prevent accidental removal of both reminder intervals when the edit form is saved blank.
- Explicitly out of scope: altering service history, repository persistence semantics, reminder thresholds, CAN/odometer sources, navigation, audio, Bluetooth, or other screen layouts.

## Starting state and cause

- A maintenance row could save kilometer/day intervals before any service record existed. The row still displayed "غير مضبوط" because the policy's `hasKnownSchedule` flag only became true when a remaining-kilometer or remaining-day countdown could be calculated.
- The edit form accepted both interval fields blank and converted each to `null` during Save, silently clearing the schedule.
- The row already had separate Edit, Record and History actions. `updateItem` updates schedule settings only; `recordService` adds a history entry and writes the actual last-service baseline. Those domain boundaries were preserved.

## Planned result before coding

- Expected after-state: distinguish a saved schedule awaiting a real service baseline from an unconfigured schedule, and specify which input is missing when only one countdown basis is unavailable.
- Edit Schedule continues to configure intervals and general notes only. Record continues to be the only way to add completed service.
- Keep the existing compact, scrollable, IME-aware form. Add only short localized guidance and a small in-form Clear Intervals action; do not introduce a nested AlertDialog or another window.
- Arabic RTL, English and Persian labels are provided.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/data/MaintenanceSchedulePolicy.kt`
  - `app/src/main/java/com/example/ui/screens/TripAndMaintenanceScreen.kt`
  - `app/src/test/java/com/example/MaintenanceSchedulePolicyTest.kt`
  - `app/src/test/java/com/example/MaintenanceScreenLayoutTest.kt`
- The policy now separately reports whether intervals are configured and whether the app is awaiting an actual service record, the historical date, the historical odometer, or a current odometer reading.
- Maintenance rows show a neutral, localized waiting state and a short explanation for the missing baseline. A saved interval no longer appears as an unconfigured schedule just because the countdown is not yet possible.
- Save is disabled when both previously saved intervals are blank. A separate Clear Intervals action requires an explicit in-form confirmation, and it clears only the two interval fields while retaining service history and notes.
- No separate dialog/window was introduced; the existing scrollable form remains the single IME-aware parent.
- Rejected approach: making blank Save itself perform a clear, or creating a synthetic service-history record to activate the countdown. Both would make the stored data misleading.

## Invariants checked

- [x] 952×600 landscape / approximately 634×400 dp compact viewport: the Compose regression test scrolls to the clear action and verifies its horizontal bounds remain inside the form.
- [x] Arabic RTL and supported language behavior: new status and form guidance is localized in Arabic, English and Persian.
- [x] Existing callbacks and service-history separation: the edit flow still calls the schedule update callback; the Record flow and repository history transaction are unchanged.
- [x] Repository persistence and reminder calculation boundaries remain unchanged.
- [x] No changes to CAN, freshness, vehicle integrations, navigation, audio, Bluetooth, alert-banner layout or other screens.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused policy/UI coverage | Included in the full `:app:testDebugUnitTest` run; new UI case: `maintenanceScheduleShowsPendingBaselineAndRequiresExplicitClearConfirmation` | Passed |
| Unit/Robolectric suite | `./gradlew :app:testDebugUnitTest --stacktrace --console=plain` | 455 tests, 0 failures, 0 errors, 0 skipped |
| Android Lint | `./gradlew :app:lintDebug --stacktrace --console=plain` | Passed |
| Debug APK build | `./gradlew :app:assembleDebug --stacktrace --console=plain` | Passed |
| APK verification | Workflow Verify APK step | Passed; debug APK artifact uploaded |
| PR CI | [Build Android APK run #1113](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50690516635), validated head `4dee3867e4c63c1efc1f6dc91dec54e2c06938c7` | All workflow steps passed |
| Physical head unit | Not performed | Automated Robolectric viewport test only; actual hardware rendering/interaction remains unverified |

## Delivery

- Branch: `fix/maintenance-schedule-status-verified-20261221`
- PR: [#184 — Clarify maintenance schedule setup and interval clearing](https://github.com/IsmailAabedah/Quick_Cockpit/pull/184)
- PR head SHA validated: `4dee3867e4c63c1efc1f6dc91dec54e2c06938c7`
- Merge commit SHA: `7fcc4833cb46028ff99e472867bb9b9c20e9db2e`
- Main SHA verified immediately after merge and before this docs-only follow-up: `7fcc4833cb46028ff99e472867bb9b9c20e9db2e`

## Remaining limitations / follow-up

- Actual screen touch/keyboard behavior and font rendering on the physical head unit were not manually tested.
- Do not enter a made-up service date or odometer. If the last service happened previously, record its true date and actual odometer; otherwise wait until a real service is performed.
