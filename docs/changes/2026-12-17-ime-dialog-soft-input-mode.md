# Change Record — 2026-12-17: full-width dialog IME window policy

## Request

- User-reported outcome: the prior keyboard fix did not resolve the dialog disappearing with the keyboard when editing table/form entries on the emulator.
- Explicitly out of scope: database/schema and repository behavior, form data semantics, CAN/MCU/Bluetooth/factory UI paths, route/navigation changes, and unrelated screen redesign.

## Starting state and cause

- Current observed behavior: the user tested the previous IME-aware dialog change in the emulator and reported the same failure; the dialog and keyboard still disappeared during text entry.
- Evidence from the first corrective CI run: API 36 showed the full-width Compose dialog's actual window adjustment mode was `ADJUST_PAN` (value 32), while the first regression assertion expected `ADJUST_NOTHING` (value 48). That test failed; it exposed an incorrect assumption in the first correction rather than a production-code compilation issue.
- Root cause: the shared dialog had not disabled decor fitting previously. After setting `decorFitsSystemWindows = false`, the project's pinned Compose UI version did not select the modern Android S+ adjustment mode automatically, leaving the inherited `ADJUST_PAN`. The previous unconditional `ADJUST_RESIZE` policy was also unsuitable for the modern inset-driven dialog window.
- Relevant path: `MainActivity.CockpitRoot` routes to `TripAndMaintenanceScreen`, `PhoneScreen` and `NavigationScreen`; all standalone entry dialogs use `CockpitImeAwareDialog`. Maintenance add/edit/service forms share `MaintenanceFormDialog`.

## Planned result before coding

- Expected before-state: a full-width dialog receives neither a reliable resized viewport nor the correct modern IME inset policy; the keyboard transition can leave the form outside the usable window.
- Expected after-state: the dialog receives IME insets directly; on API 25 / Android R and below it uses `ADJUST_RESIZE`; on API 31+ / Android S and above it uses `ADJUST_NOTHING` so Compose consumes IME insets without pan/resize conflict. The form remains composed, scrollable, and retains its current values and selected record.
- Layout/behavior budget: keep the current compact landscape dialog width, height cap, style, RTL, scroll regions and button row. Only change shared dialog-window setup and regression tests.
- Nearby behavior unchanged: maintenance data, phone favorite IDs and callbacks, navigation destination persistence, fuel inline entry, search state, global alert banner, navigation rail, CAN/MCU and hardware behavior.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/components/CockpitImeAwareDialog.kt`
  - `app/src/test/java/com/example/MaintenanceScreenLayoutTest.kt`
- Shared dialog host now sets `decorFitsSystemWindows = false` and applies the explicit API-dependent window policy through `DialogWindowProvider`: `ADJUST_RESIZE` below Android S; `ADJUST_NOTHING` on Android S+.
- Kept one `imePadding()` at the dialog window boundary, existing available-height measurement, independent scroll body, and fixed action area.
- Added separate Robolectric tests for API 25 and API 36 that assert the actual dialog window adjustment flag and confirm the form remains displayed.
- Rejected approach: do not merely change the test's expected value to match `ADJUST_PAN`; do not restore unconditional `ADJUST_RESIZE` on Android S+.

## Invariants checked

- [x] Shared forms keep their existing persistence callbacks, values, stable row IDs and save/cancel behavior.
- [x] Fuel logging and inline searches retain their original page/scroll containers.
- [x] 952×600 compact landscape sizing and independent form scroll regions remain in place.
- [x] Arabic RTL and supported languages unchanged.
- [x] Global alert banner, top strip and navigation rail unchanged.
- [x] CAN, freshness rules, MCU/serial, Bluetooth, factory call and reverse-camera paths unchanged.

## Validation actually completed

| Check | Exact workflow / evidence | Result |
|---|---|---|
| Regression: legacy window policy | `fullWidthMaintenanceDialogUsesResizeOnLegacyAndroid`, API 25 | Passed; actual dialog window reports `ADJUST_RESIZE` |
| Regression: modern window policy | `fullWidthMaintenanceDialogUsesNothingOnAndroid12AndAbove`, API 36 | Passed; actual dialog window reports `ADJUST_NOTHING` |
| Unit/Robolectric suite | [Workflow #947](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49909337226), head `5214f5037ba26b9268ec3ecf9cc45c4d00eac6e4`, `:app:testDebugUnitTest` | Passed |
| Android Lint | Same workflow / exact head SHA | Passed |
| Debug APK build | Same workflow / exact head SHA, `:app:assembleDebug` | Passed |
| APK verification and artifact upload | Same workflow / exact head SHA | Passed; debug APK artifact ID `17050787315` |
| PR CI | [Workflow #947](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49909337226), exact head `5214f5037ba26b9268ec3ecf9cc45c4d00eac6e4` | Success |
| Physical emulator / head-unit keyboard | No fresh interactive keyboard run was performed by the assistant after this correction | Not performed |

## Delivery

- Branch: `fix/ime-dialog-window-insets`
- PR: [#145](https://github.com/IsmailAabedah/Quick_Cockpit/pull/145)
- PR head SHA validated: `5214f5037ba26b9268ec3ecf9cc45c4d00eac6e4`
- Squash merge commit SHA: `b698c6cca23d21c5aa0663dd107f9e7dbe124218`
- Documentation follow-up: this record, `docs/PROJECT_MAP.md` and `docs/LESSONS_LEARNED.md`.

## Remaining limitations / follow-up

- The API 25 and API 36 tests verify the actual window adjustment mode and that the form remains present. They do not render a vendor software keyboard or validate the real keyboard's animation and screen geometry.
- The user should install the validated Debug APK artifact and retest opening a text field in maintenance registration/edit and favorite-contact edit with the emulator keyboard visible. Physical head-unit verification remains pending.
