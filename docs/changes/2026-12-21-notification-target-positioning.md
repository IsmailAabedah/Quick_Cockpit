# Change Record — 2026-12-21: notification target positioning

## Request

- User's requested outcome: correct notification navigation so the intended target reliably appears in the destination page; centring is optional and must not be forced where an item is fixed or cannot physically be centred.
- Explicitly out of scope: notification lifecycle/read semantics, live alert/banner/audio behavior, CAN/MCU decoding, dashboard composition, navigation rail, media/Bluetooth integrations, and physical system UI.

## Starting state and cause

- Current observed behavior: opening an inbox notification changed to the expected route, but the intended target was sometimes not positioned usefully within that page.
- Evidence and root cause:
  - `TripAndMaintenanceScreen.MaintenanceTab` used index 2 for the factory reminder card even though its actual LazyColumn index is 1. User-owned maintenance rows start at index 2, but the old code used `3 + itemIndex`.
  - `VehicleDetailsScreen` used `animateScrollToItem` on the correct parent section indexes but never performed a measured centring adjustment; `animateScrollToItem` alone only ensures visibility subject to list bounds.
  - Fixed child targets (doors, seatbelt, individual TPMS wheels) are nested inside their parent card and cannot be treated as independent lazy-list items.
  - The old maintenance navigation effect was keyed to entire `items` and `factoryReminders` lists, allowing unrelated emissions to restart scroll work.
- Relevant path: `NotificationCenterScreen` → `CockpitViewModel.openNotificationTarget` → route target state → `VehicleDetailsScreen` / `TripAndMaintenanceScreen.MaintenanceTab`.

## Planned result before coding

- Expected before-state: correct destination route but an off-by-one maintenance target, and no consistent optional centring in scrollable detail lists.
- Expected after-state: exact owner-card mapping; bring the target card into view; centre only when its measured size fits and the list can reach the requested offset; preserve natural edge alignment otherwise.
- Layout/behavior budget: use measured list viewport/item sizes rather than fixed dp offsets. Preserve existing LazyColumn composition, card layout, target highlighting, RTL, compact 952×600 viewport and global banner geometry.
- Nearby behavior that must remain unchanged: notification read/lifecycle behavior, nested leaf highlighting, maintenance tabs/data, vehicle information, all alert/CAN paths and navigation shell.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/components/LazyListNavigation.kt`
  - `app/src/main/java/com/example/ui/screens/NotificationTargetNavigationPolicy.kt`
  - `app/src/main/java/com/example/ui/screens/VehicleDetailsScreen.kt`
  - `app/src/main/java/com/example/ui/screens/TripAndMaintenanceScreen.kt`
  - `app/src/test/java/com/example/ui/components/LazyListNavigationTest.kt`
  - `app/src/test/java/com/example/ui/screens/NotificationTargetNavigationPolicyTest.kt`
  - `app/src/test/java/com/example/VehicleDetailsThemeIntegrationTest.kt`
  - `.github/workflows/build-apk.yml` (CI concurrency suffix only; recovery from stale runner, with the same task commands and `cancel-in-progress: true`).
- Summary: introduced a reusable measured, fit-aware lazy-list positioning helper; corrected maintenance lazy-item indexes; isolated the navigation effect from unrelated full-list emissions; added policy and measured-geometry regression checks.
- Rejected approach: no fixed dp scroll offset, no unconditional centring, and no artificial lazy-list entries for nested fixed controls.

## Invariants checked

- [x] Global alert banner position/visibility/count/reserved viewport untouched.
- [x] Top strip actions/order and existing navigation rail untouched.
- [x] Compact head-unit viewport measured from the list's actual layout; no fixed viewport assumption.
- [x] Arabic RTL and supported languages unchanged.
- [x] Four themes included in vehicle-details integration test.
- [x] Six dashboard presets unchanged.
- [x] CAN, signal freshness, warning semantics and live/stale/unavailable data untouched.
- [x] Vehicle sprite interactions/overlays untouched.
- [x] Existing route callbacks, notification read behavior and neighboring screen actions retained.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused policy/geometry tests | `NotificationTargetNavigationPolicyTest`, `LazyListNavigationTest`, `VehicleDetailsThemeIntegrationTest` via CI Gradle test task | Passed |
| Unit/Robolectric suite | Build Android APK run #1154 | 474 passed, 0 failed. One Gradle `preDebugAndroidTestBuild SKIPPED` task line; no test was skipped. |
| Android Lint | Build Android APK run #1154 | Passed |
| Debug APK build / verification | Build Android APK run #1154 | Build, APK verification and artifact upload passed; debug APK artifact ID `17427744133`. |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50779136342; exact validated head `858b9c6550d18fc6b15f625185613e5427c8b19b` | All required gates passed. |
| Physical head unit | Real ZhongHong API 25 device | Not performed. |

## Delivery

- Branch: `fix/notification-target-positioning-2026-12-21`
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/188
- PR head SHA validated: `858b9c6550d18fc6b15f625185613e5427c8b19b`
- Merge commit SHA: `5599ddad56ae3f7b75ee098268e1613eefd28319`
- Final main SHA verified: `5599ddad56ae3f7b75ee098268e1613eefd28319`

## Remaining limitations / follow-up

- Automated tests verify policy, measured Compose geometry and supported test viewports; they do not prove the physical OEM head-unit touch/scroll feel.
- Physical API 25 validation remains outstanding.
