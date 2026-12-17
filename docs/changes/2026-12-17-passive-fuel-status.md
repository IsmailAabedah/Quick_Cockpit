# Change Record — 2026-12-17: passive full/partial fuel status

## Request

- User's requested outcome: explain and fix the confusing fuel-history gas-station/check icon behavior, considering the full data flow rather than only changing its appearance.
- Explicitly out of scope: changing fuel totals, consumption formulas, full/partial classification meaning, fuel-row deletion, or the fuel-entry validation rules.

## Starting state and cause

- Current observed behavior: the history-row gas-station/check icon was an interactive toggle. Each press changed the row's fullTank value and showed the same generic “Fuel entry updated” feedback, regardless of direction.
- Root cause: a state indicator and a history-edit command shared one icon-only control. The callback path extended from FuelLogHistoryCard through FuelLogTab, TripAndMaintenanceScreen, MainActivity, CockpitViewModel, and TripRepository; a generic feedback enum/text was tied to the update command.
- Why the flag matters: FuelAnalyticsCalculator uses full-tank markers for measured full-to-full intervals and separates partial-only sequences for estimated readings. A casual history tap could therefore change analytics inputs, not just the icon.

## Planned result before coding

- Expected before-state: history icon is passive, clearly communicates the saved classification, and cannot rewrite an existing row.
- Expected after-state: the add-refill form is the only place where a new entry is classified as partial (default) or full (explicit checkbox). History shows a localized status pill and a passive tank-fill icon based on the stored value.
- Layout/behavior budget: preserve the existing row layout, 38dp status/delete column slots, text arrangement, RTL behavior and separate delete target.
- Nearby behavior that must remain unchanged: add/delete flow, persistence of the fullTank value on new records, totals, measured/estimated consumption logic, numeral normalization and analytics periods.

## Implementation

- Files changed:
  - .github/workflows/build-apk.yml
  - app/src/main/java/com/example/CockpitViewModel.kt
  - app/src/main/java/com/example/MainActivity.kt
  - app/src/main/java/com/example/data/TripRepository.kt
  - app/src/main/java/com/example/ui/feedback/LauncherFeedback.kt
  - app/src/main/java/com/example/ui/screens/TripAndMaintenanceScreen.kt
  - app/src/test/java/com/example/MaintenanceScreenLayoutTest.kt
  - app/src/test/java/com/example/TripMaintenanceThemeIntegrationTest.kt
- Summary:
  - Replaced the interactive history toggle with a custom passive tank-fill graphic and localized semantic description.
  - Preserved the existing full/partial status pill and the independent delete action.
  - Removed the now-unused update callback, ViewModel/repository command, and generic FUEL_UPDATED feedback key/text.
  - Added deterministic UI coverage for partial and full entry creation and for icon passivity on API 25 and API 36.
  - Raised the unit-test job timeout from 5 to 8 minutes for the expanded Compose/Robolectric suite; individual test waits remain bounded.
- Rejected approach: only hiding/disabling the icon click handler. That would leave the update command reachable through the rest of the application layers.

## Invariants checked

- [x] Existing fuel entry and delete controls remain separate.
- [x] Full/partial flag still flows from the add form into FuelLogEntity.
- [x] Fuel analytics calculation code and semantics were not changed.
- [x] Arabic/English/Persian labels remain localized.
- [x] 952×600 / approximately 634×400 dp compact screen exercised by the UI test.
- [x] API 25 and API 36 covered by the fuel status test.
- [x] CAN parser, live vehicle logic and odometer freshness policy unchanged.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Unit/Robolectric suite | GitHub Actions run #975 | 411 tests; 0 failures; 0 errors |
| Android Lint | GitHub Actions run #975 | Passed |
| Debug APK build | GitHub Actions run #975 | Passed |
| APK verification and upload | GitHub Actions run #975 | Passed; artifact uploaded |
| PR CI | [Run #975](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50013199820), validated head 40f571df5e61913de0e10e135cfc4bc5aeb3b779 | Success |
| Physical head unit | Not performed | No physical device test claimed |

## Delivery

- Branch: fix/fuel-fill-state-icon
- PR: [#151](https://github.com/IsmailAabedah/Quick_Cockpit/pull/151)
- PR head SHA validated: 40f571df5e61913de0e10e135cfc4bc5aeb3b779
- Merge commit SHA: 35216d7f27372fee1ccbf42f7a528586c77e5829
- Final main SHA at merge: 35216d7f27372fee1ccbf42f7a528586c77e5829

## Remaining limitations / follow-up

- The fuel-history UI regression fixture uses deterministic in-memory callback state. It verifies the screen's values and interaction semantics; it does not claim a new end-to-end Room persistence test.
- Physical display/touch behavior on the ZhongHong head unit was not exercised.
