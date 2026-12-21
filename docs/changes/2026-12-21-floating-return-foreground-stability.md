# Change Record — 2026-12-21: floating return foreground stability

## Request

- Keep the floating return button stable while opening and closing the backup/restore modal and other launcher-owned windows; prevent transient visibility blinking.
- Preserve established button behavior: tap = Back, long press = return to Quick Cockpit, free drag without edge snapping, one overlay instance and existing saved position behavior.
- Out of scope: backup/restore archive logic and modal design, CAN/vehicle data, Bluetooth/MCU integrations, the Back action implementation, gesture recognition and position storage.

## Starting state and cause

- The button visibility policy used `launcherForeground` directly. `MainActivity.onStop()` wrote `false` immediately, while `onStart()` / `onResume()` wrote `true`.
- `CockpitViewModel` also forwarded that raw foreground value from its combined settings/connectivity/vehicle/media collector, creating a second writer to the same policy field.
- `FloatingReturnService.observeController()` hid the button as soon as the policy became false, then used a separate 500 ms delay before showing it again. A transient lifecycle false/true sequence could therefore become a visible hide/show flash.
- The code path capable of producing the blink is confirmed. The exact callback sequence on the physical head unit was not captured; that device-specific trigger remains unverified.

## Planned result before coding

- Replace the raw foreground flag with one authoritative foreground arbiter.
- Treat Activity background and external-package window observations as one background candidate with a single 600 ms, non-restarting deadline.
- Confirm foreground immediately from Activity start/resume or a launcher-package window event; ignore generic `android` and `com.android.systemui` window packages.
- Keep one debounce owner. The overlay service should apply a stabilized visibility transition immediately rather than stacking a second show delay.
- Keep call, reverse and reverse-exit-grace suppressions, external touch-window recovery and all gesture/position behavior unchanged.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/service/CockpitServices.kt`
  - `app/src/main/java/com/example/CockpitViewModel.kt`
  - `app/src/test/java/com/example/service/FloatingReturnGestureTest.kt`
  - `app/src/test/java/com/example/CockpitTwelveFixesTest.kt`
  - `app/src/test/java/com/example/PhaseFourImprovementsTest.kt`
- Added `FloatingReturnForegroundArbiter` and made it the only writer of `FloatingReturnPolicyState.launcherForeground`.
- `CockpitAccessibilityService` now feeds observed window packages into the same arbiter. The launcher package cancels a pending background candidate immediately; generic system packages do not change foreground ownership; an external package schedules the same background candidate without restarting an existing deadline.
- Removed raw foreground propagation from `CockpitViewModel`'s multi-source collector and from `FloatingReturnController.update()`. The ViewModel continues to update enabled, focus, reverse and call inputs independently.
- Removed the service's extra 500 ms show debounce. The controller's stabilized policy is now the sole lifecycle/window transition debounce owner.
- Added six regression tests for exact debounce timing, repeated candidates, launcher-window cancellation, external-window evidence and ignored system packages. Updated existing controller tests to use the new foreground API.
- First CI attempt (#1147, head `dc50f6494d2a742ebaba4958e94f60933b149df8`) found three obsolete named-parameter calls in two existing tests after the controller API was centralized. Those tests were migrated to the new lifecycle API; the old parallel writer was not restored.

## Invariants checked

- [x] Floating button Back / long-press / drag semantics and position storage were not changed.
- [x] Reverse, active-call and reverse-exit-grace suppression remains in the policy.
- [x] External touch-window recovery remains separate and gated by current visibility.
- [x] Backup/restore UI and archive logic were not changed.
- [x] MainActivity lifecycle remains unchanged; only the floating-return interpretation of its signals changed.
- [x] CAN, vehicle signals, Bluetooth, MCU, USB media, route behavior and dashboard layout were not changed.
- [x] Single overlay view/instance and window position behavior were preserved.
- [x] No new permissions or dependencies were added.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused regression tests | Included in `:app:testDebugUnitTest` | Passed as part of the full suite. |
| Unit/Robolectric suite | Build Android APK run #1148 | 465 tests passed; 0 failures. |
| Android Lint | `:app:lintDebug` in run #1148 | Passed. |
| Debug APK build / verification | `:app:assembleDebug` plus APK verification in run #1148 | Passed. |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50767233239 — exact head `5c46918e140e09a3dad01152e1879942a6c198a3` | Passed; APK artifact `17423911014` and unit-test report artifact `17422548178` uploaded. |
| Physical head unit | Actual Android 7.1.2 / API 25 device | Not performed. |

## Delivery

- Branch: `fix/floating-return-foreground-stability-2026-12-21`
- PR: #187 — https://github.com/IsmailAabedah/Quick_Cockpit/pull/187
- PR head SHA validated: `5c46918e140e09a3dad01152e1879942a6c198a3`
- Merge commit SHA: `db20158fd52ec265707538987dcfce2019aadd2d`
- Main was verified at the merge commit before this documentation-only follow-up. The follow-up changes documentation only; application source remains at the validated merge commit.

## Remaining limitations / follow-up

- The physical head unit has not been used to verify the original blinking symptom after this code change.
- The precise OEM lifecycle/accessibility event sequence remains unknown until a device-side reproduction or diagnostic trace is available.
- Robolectric API 25/API 36 coverage validates policy timing and state transitions, not vendor WindowManager rendering on the physical head unit.
