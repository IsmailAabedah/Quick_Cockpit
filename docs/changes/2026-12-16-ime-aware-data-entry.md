# Change Record — 2026-12-16: IME-aware data-entry forms

## Request

- User's requested outcome: prevent maintenance-table and phone-favorites forms (including editing a saved contact) from disappearing or becoming unusable when the software keyboard opens on the compact landscape head unit; identify and protect other data-entry surfaces sharing the same risk.
- Explicitly out of scope: database/schema or repository behavior, CAN/MCU/hardware paths, changing the launcher route model, removing existing inputs, or changing table data semantics.

## Starting state and cause

- Current observed behavior: opening the maintenance service-record form or favorite-contact editor and focusing a text field while the large keyboard opens can make the dialog and keyboard disappear, leaving the page/table visible without the keyboard.
- Evidence and root cause: the Activity uses `adjustResize`, but Compose dialogs own separate Android windows. The maintenance form used a fixed minimum dialog height (220dp), so it could exceed the keyboard-reduced viewport. The phone favorite editor had no maximum IME-aware height or scrollable form body. `PhoneScreen` also applied a page-wide `imePadding()` on top of the Activity resize policy.
- Relevant parent/caller/shared-component path: `MainActivity.CockpitRoot` routes to `TripAndMaintenanceScreen` / `PhoneScreen` / `NavigationScreen`; maintenance add/edit/service forms share `MaintenanceFormDialog`; standalone dialog windows are hosted by `Dialog` independently of the Activity window.

## Planned result before coding

- Expected before-state: dialogs remain fixed at their pre-keyboard geometry, exceed the available landscape height, or have no internal scroll path.
- Expected after-state: each text-entry dialog measures itself within the space visible above the keyboard; form fields scroll as needed; confirm/cancel actions remain visible; typed values and selected record identity survive resizing/recomposition.
- Layout/behavior budget: keep the same route, RTL direction, compact 952×600 head-unit viewport and visual style; cap modal width to the existing compact layout and modal height to the live available height, with no hard minimum that can cross the viewport boundary.
- Nearby behavior that must remain unchanged: persistence callbacks, favorite IDs, maintenance ledger semantics, search behavior, fuel values, global alert banner, top strip, CAN/MCU and phone/media commands.

## Implementation

- Files changed: `CockpitImeAwareDialog.kt`, `MainActivity.kt`, `TripAndMaintenanceScreen.kt`, `PhoneScreen.kt`, `NavigationScreen.kt`, `SettingsScreen.kt`, `AppDrawerScreen.kt`, `MaintenanceScreenLayoutTest.kt`, `PhoneScreenThemeIntegrationTest.kt`, `NavigationThemeIntegrationTest.kt`, `TripMaintenanceThemeIntegrationTest.kt`.
- Summary of the minimal change: add a shared IME-aware dialog window host that sets `SOFT_INPUT_ADJUST_RESIZE` on the dialog window; cap maintenance, phone favorite and navigation save-place dialogs to the live viewport; make long form bodies scroll with action rows outside their scroll regions; remove redundant full-page phone `imePadding()`; save relevant form/search state; store maintenance selection using stable row IDs; add regression assertions for service entry, fuel entry, favorite add/edit and navigation saved-place entry.
- Other reviewed candidates: contacts and call-history search, navigation search, settings search and App Drawer search remain inline in their existing page viewports and now retain query state. They do not need a standalone dialog host. Fuel entry already scrolls inside its page viewport and remains inline.
- Rejected or reverted approach: no global dialog theme or blanket keyboard modifier applied to every route; the fix is applied only at the dialog-window boundary, while inline forms keep their own scroll containers.

## Invariants checked

- [x] Global alert banner position and page viewport structure unchanged.
- [x] Top strip actions/order and navigation rail unchanged.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport considered in modal max-height constraints.
- [x] Arabic RTL and existing Arabic/English/Persian copy retained.
- [x] Existing themes and route behavior unchanged.
- [x] CAN, freshness, warning semantics and hardware paths unchanged.
- [x] Existing save/update callbacks and row IDs retained.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused regression coverage | Included in `:app:testDebugUnitTest`: maintenance service typing, fuel entry typing, phone favorite add/edit, navigation saved-place typing | Passed |
| Unit/Robolectric suite | Workflow #937, `:app:testDebugUnitTest` | 386 tests across 74 suites; 0 failures, 0 errors, 0 skipped |
| Android Lint | Workflow #937, `:app:lintDebug` | Passed |
| Debug APK build / verification | Workflow #937, `:app:assembleDebug` and APK verification | Passed; artifact uploaded |
| PR CI | [Workflow #937](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49893712249), validated exact code head `9a04010a813c807c3ceaf6f57f2b82bcf4e04600` | Passed |
| Physical head unit | Not performed | Actual vendor keyboard/window resizing must still be checked on device |

## Delivery

- Branch: `fix/ime-aware-data-entry`
- PR: [#143](https://github.com/IsmailAabedah/Quick_Cockpit/pull/143)
- PR head SHA validated: `9a04010a813c807c3ceaf6f57f2b82bcf4e04600`
- Merge commit SHA: `e254c55b36da1295a7e4b7e472d1f7b9dfff36b3`.
- Final main SHA verified after merge: `e254c55b36da1295a7e4b7e472d1f7b9dfff36b3`.

## Remaining limitations / follow-up

- Untested behavior: actual on-device keyboard presentation, animation timing and tap-to-focus behavior with the vendor IME.
- Device-specific uncertainty: Compose/Robolectric tests validate form retention and viewport composition but cannot establish how the head unit's large keyboard resizes a real Dialog window.
- Known follow-up: install the validated APK on the 952×600 head unit and test maintenance add/edit/service forms, favorite add/edit, and navigation saved-place input with the keyboard visible; verify scrolling and save/cancel reachability.
