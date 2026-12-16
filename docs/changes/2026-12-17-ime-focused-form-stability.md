# Change Record — 2026-12-17: IME-focused form stability

## Request

- User requested verification that the disappearing-form/keyboard correction covered every affected maintenance table and other expected input locations, and asked that the verified solution be added to project lessons.
- Preserve existing data operations, UI design, modal semantics, inline entry paths and device-specific integrations.

## Starting state and cause

- In compact/regular modal forms, the live available height selected separate Compose layout branches. The maxHeight < 230.dp transition occurred when the software keyboard reduced the viewport.
- On crossing the threshold, the focused TextField was removed from the old branch and recreated in a different subtree. Focus was lost, the IME dismissed, the viewport expanded, and the compact/regular branch could flip again. This explains the observed cycle in which the keyboard and form disappeared and the form later returned without the keyboard.
- A previous dialog-window IME-policy correction was insufficient by itself: the remaining defect was the form's conditional composition tree, not just the Android window's soft-input mode.
- Relevant paths: MainActivity.CockpitRoot → CockpitModalOverlayHost → CockpitImeAwareDialog → the screen-specific form; the standalone Dialog fallback remains for screens composed without the Activity modal host.

## Planned result before coding

- Keep every focused field under the same Compose parent chain at every viewport height.
- Allow the live height condition to change visual metrics only. Keep the title, fields and actions in one stable vertically scrollable form tree so shrinking height cannot dispose/recreate a focused field.
- Apply the correction to all modal form families that used the affected structure, without migrating unrelated inline inputs or altering their behavior.

## Implementation

- Application files changed by PR #147:
  - app/src/main/java/com/example/ui/screens/TripAndMaintenanceScreen.kt
  - app/src/main/java/com/example/ui/screens/PhoneScreen.kt
  - app/src/main/java/com/example/ui/screens/NavigationScreen.kt
  - app/src/test/java/com/example/MaintenanceScreenLayoutTest.kt
- MaintenanceFormDialog now renders one stable Column tree. This shared component covers maintenance schedule edits, adding a custom maintenance item, and service-record creation/editing.
- The phone favorite add/edit form and navigation saved-place form now each retain their fields and action row in one stable scrollable Column; compact height changes spacing, sizing and typography rather than switching the form subtree.
- No changes were made to the data repositories, persistence/schema, navigation destinations, window/IME configuration, manifest, dependencies, CAN/MCU, serial, Bluetooth, factory apps or unrelated screens.
- The fuel form in FuelLogTab and page-level search fields remain inline in their existing scroll containers. They do not use the same responsive modal branch that caused this issue and were intentionally left unchanged.

## Coverage review

| Input area | Coverage |
|---|---|
| Maintenance schedule edit | Covered through shared MaintenanceFormDialog |
| Custom maintenance-item creation | Covered through shared MaintenanceFormDialog |
| Service record create/edit (maintenance table/history) | Covered through shared MaintenanceFormDialog |
| Phone favorite add/edit | Stable modal tree updated |
| Navigation saved-place creation | Stable modal tree updated |
| Fuel log entry | Inline form; separate scroll path, unchanged |
| Phone contact/call-history search, navigation search, Settings search, App Drawer search | Inline page fields; separate path, unchanged |
| Diagnostics simulation tools and backup/restore dialogs | Reviewed; no corresponding modal text-entry form using the failing compact/regular branch |

The implementation was checked across all current call sites of the three affected modal form families. The regression suite directly exercises one representative form for each family; maintenance schedule edit and custom-item creation inherit the same corrected MaintenanceFormDialog wrapper, rather than duplicating the responsive layout.

## Invariants checked

- [x] Maintenance and phone persistence callbacks, selected IDs and save/cancel behavior left unchanged.
- [x] Fuel entry and inline search containers left unchanged.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport contract preserved.
- [x] Arabic RTL and supported languages preserved.
- [x] Global alert banner, top strip, navigation rail and route behavior untouched.
- [x] CAN, freshness policy, MCU/serial, Bluetooth, factory calls and reverse-camera paths untouched.
- [x] No dependencies, manifest or window soft-input policy changed in PR #147.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Phone favorite focus regression | phoneFavoriteFormRetainsFocusWhenKeyboardShrinksViewport, API 25 and API 36; start 320dp, touch/focus, shrink to 124dp | Passed |
| Navigation save-place focus regression | navigationSavePlaceFormRetainsFocusWhenKeyboardShrinksViewport, API 25 and API 36; same viewport transition | Passed |
| Maintenance service-form focus regression | maintenanceServiceFormRetainsFocusWhenKeyboardShrinksViewport, API 25 and API 36; same viewport transition | Passed |
| Unit/Robolectric suite | [Workflow #49927869600](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49927869600), PR head fe699a1800d7025413e1367694c831b9edb56975 | Passed |
| Android Lint | Same workflow / exact head SHA | Passed |
| Debug APK build and verification | Same workflow / exact head SHA | Passed |
| APK artifact upload | Artifact 17059066629, same workflow / exact head SHA | Passed |
| User confirmation | After merge, the user confirmed that the recurring disappearing-form/keyboard issue was finally resolved; the precise test device was not specified in that message | Confirmed by user; device context not specified |

## Delivery

- Branch: fix/ime-stable-focused-form-tree
- PR: [#147](https://github.com/IsmailAabedah/Quick_Cockpit/pull/147)
- PR head SHA validated: fe699a1800d7025413e1367694c831b9edb56975
- Squash merge commit SHA: f31c08b9d98bd88bc3c385e8aeefe301a5ec003a
- Final main SHA verified after merge: f31c08b9d98bd88bc3c385e8aeefe301a5ec003a

## Remaining limitations / follow-up

- Automated focus tests simulate the viewport reduction; they do not generate or inspect the vendor keyboard itself. User confirmation indicates the reported behavior is resolved, but the exact hardware/emulator context was not included in the confirmation.
- Keep the regression rule in place for future modal forms: stable focusable subtree first; responsive styling second.
