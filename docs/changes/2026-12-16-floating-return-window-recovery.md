# Change Record — 2026-12-16: floating return overlay recovery

## Request

- Restore floating-button touch response after the factory Bluetooth call window appears and closes while another app remains open.
- Increase idle transparency while preserving clear visibility; restore the stronger appearance on touch.
- Remove the unnecessary vertical drag restriction on the right side and allow free positioning across the screen.
- Out of scope: changes to Bluetooth call signalling/protocol, MCU/serial commands, CAN, factory call UI, reverse-camera behavior, button gesture meanings, or unrelated launcher UI.

## Starting state and cause

- The overlay is a native `WindowManager` view hosted by `FloatingReturnService`, separate from the launcher Activity.
- `FloatingReturnController` already gates visibility for launcher foreground, reverse, known active calls and reverse-exit grace. The service previously toggled only the existing view's visibility. It did not rebuild the overlay's WindowManager touch target when a factory/system window had interrupted it.
- The accessibility service already received `TYPE_WINDOW_STATE_CHANGED`, but its window observer was used for a different factory-app return path. There was no floating-overlay recovery route when the original external app regained foreground.
- Drag clamping used app `resources.displayMetrics` plus an extra 12dp margin, which did not reliably represent the physical screen-coordinate bounds used by the overlay window. This could leave a dead strip near screen edges, including vertically on the right side.
- The original view-level alpha also applied to the entire icon/surface. That is not suitable for reducing video obstruction while preserving a visible control.

## Planned result before coding

- Preserve gestures and safety gates: tap = Back, long press = return to Quick Cockpit, drag = reposition; hide during known active calls/reverse and while launcher is foreground.
- Reattach the same overlay view and layout parameters when a hidden button becomes visible again. Also detect return to the previously active external app after a covering factory/system package if call-phase telemetry did not describe the incoming call.
- Never treat the covering factory/system package as the return target; do not refresh on every accessibility event.
- Use physical display bounds with a resource-metrics fallback, remove artificial drag margin and clamp only to keep the complete button inside the screen.
- Change only the disk fill alpha at idle/press; preserve an opaque arrow and high-contrast rings.

## Implementation

- `app/src/main/java/com/example/service/CockpitServices.kt`
  - Added `FloatingReturnExternalWindowTracker`: remembers one pending previously active external package, ignores `android` / `com.android.systemui` as pending targets, and clears pending state when the launcher becomes active.
  - `CockpitAccessibilityService` now sends a package-scoped recovery broadcast on the tracked return transition, gated by `FloatingReturnController.state.value.shouldBeVisible`.
  - `FloatingReturnService` debounces the request and refreshes the existing touch window only if the button stayed visible. A hidden button relies on the normal hidden-to-visible transition instead.
  - The controller observer now cancels an interrupted touch/long-press/drag when hiding and reattaches the same view on a real hidden-to-visible transition. It does not reattach for unrelated policy-state changes.
  - Drag defaults, saved-position restoration and live movement now use `Display.getRealSize` with resource metrics as fallback and zero artificial margin.
  - The layered button background changes only its disk fill between idle alpha 92 and pressed alpha 214; the outer ring and cyan accent remain opaque enough to locate, and the arrow resource is white/opaque.
- `app/src/test/java/com/example/service/FloatingReturnGestureTest.kt`
  - Added regression tests for call-end reattachment, external-app return tracking, factory-package entry false-positive prevention, system-package events, launcher reset, background-only opacity and full vertical drag range.
- `app/src/main/res/drawable/ic_floating_back.xml`
  - Changed the arrow fill to opaque white.
- No call protocol, Bluetooth repository, CAN, MCU, reverse-camera, database or launcher-page behavior was changed.

## Invariants checked

- [x] Tap / long press / drag meanings unchanged.
- [x] Reverse and known active-call visibility suppression retained.
- [x] Existing saved button position retained across touch-window refresh.
- [x] No edge snap; the full button remains within display bounds.
- [x] No CAN, MCU, Bluetooth serial protocol or call UI modifications.
- [x] No dashboard, alert banner, navigation rail or page geometry modifications.

## Validation actually completed

| Check | Exact workflow / evidence | Result |
|---|---|---|
| Unit tests | GitHub Actions run [#49901819413](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49901819413), final PR head `5f72680f8592fe83ce83384faa9f2ca1205fc67d`; uploaded XML report artifact | **393 tests**, 0 failures, 0 errors, 0 skipped |
| Floating-button regression tests | `FloatingReturnGestureTest` in the same report | 26 tests, 0 failures/errors/skips |
| Android Lint | Same final-head workflow | Passed |
| Debug APK build | Same final-head workflow | Passed |
| APK verification and artifact upload | Same final-head workflow | Passed |
| PR CI exact head | [Run #49901819413](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49901819413), head `5f72680f8592fe83ce83384faa9f2ca1205fc67d` | Success |
| Physical head unit | Factory incoming call, return-to-app touch, drag/tap/long-press, video visibility | Not performed |

## Delivery

- Branch: `fix/floating-return-window-recovery`
- PR: [#144](https://github.com/IsmailAabedah/Quick_Cockpit/pull/144)
- PR head SHA validated: `5f72680f8592fe83ce83384faa9f2ca1205fc67d`
- Squash merge commit SHA: `af0efce674d66a91e69b7ddf5aeecb93d843a0db`
- Documentation follow-up: recorded in `docs/PROJECT_MAP.md`, `docs/LESSONS_LEARNED.md`, and this file.

## Remaining limitations / follow-up

- Automated tests validate policy, package transitions, gesture calculations and appearance constants; they cannot confirm the vendor WindowManager/input behavior during a real factory Bluetooth incoming call.
- Perform the physical call-window return sequence on the head unit before treating the field issue as hardware-verified.
