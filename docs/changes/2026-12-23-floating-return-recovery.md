# Change Record — 2026-12-23: floating-return foreground and window recovery

## Request

- User's requested outcome: comprehensively fix the floating return button disappearing or failing to return after the reverse camera / launcher transitions, preserve tap=Back and long-press=Home, then merge and finish the work.
- Explicitly out of scope: CAN decoder/frame mapping, Bluetooth/MCU commands, reverse-camera launch behavior, backup archive format, and gesture semantics.

## Starting state and cause

- Current observed behavior: the floating button could disappear after the reverse camera was used; on leaving the camera, it could flash briefly on leaving the launcher and then remain hidden. The earlier backup/restore dialog flicker was a separate pre-existing report and was not claimed as hardware-verified by this change.
- Evidence and root cause (file/symbol/line or test): source review found multiple unsafe state assumptions in the floating-return path: same-package Accessibility window events could be treated as proof that MainActivity was foreground; reverse state lacked a freshness-aware LIVE/UNKNOWN distinction at the visibility boundary; and OEM window/input-channel interruption had no complete bounded recovery path. A stale ViewModel service flag could also disagree with the actual service lifecycle. These are code-path defects addressed by the PR; the exact OEM-triggered runtime sequence was not captured on the physical head unit.
- Relevant parent/caller/shared-component path: MainActivity lifecycle/window focus → CockpitViewModel foreground and visibility synchronization → FloatingReturnController / FloatingReturnForegroundArbiter → CockpitAccessibilityService external-window tracking → FloatingReturnService WindowManager overlay and input recovery; reverse telemetry flows through LogicRepository, SystemStateRepository and VehicleDataCoordinator.

## Planned result before coding

- Expected before-state: foreground/reverse/window state could be inferred from incomplete or stale evidence, and an interrupted overlay window might not be recovered.
- Expected after-state: foreground confirmation comes from Activity lifecycle/positive focus regain; reverse safety is freshness-aware and UNKNOWN suppresses the overlay; window attachment/input recovery is bounded and policy-gated; service state is reconciled with the actual service.
- Layout/behavior budget: no visual redesign or new navigation chrome; preserve existing overlay placement and gestures.
- Nearby behavior that must remain unchanged: tap=Back, long-press=return to Quick Cockpit, drag/persisted position, reverse/call suppressions and grace period, vehicle decoding, MCU/Bluetooth and backup behavior.

## Implementation

- Files changed: `CockpitViewModel.kt`, `VehicleModels.kt`, `CockpitServices.kt`, `LogicRepository.kt`, `ReverseStatePolicy.kt`, `SystemStateRepository.kt`, `VehicleDataCoordinator.kt`, `CockpitTwelveFixesTest.kt`, `PhaseFourImprovementsTest.kt`, `FloatingReturnGestureTest.kt`, `ReverseStatePolicyTest.kt`.
- Summary of the minimal change: reject same-package Accessibility events as foreground proof; use Activity lifecycle and positive focus regain; add freshness-aware reverse-state resolution; keep UNKNOWN fail-closed; recover the same WindowManager view/params after detach or dead input channel with bounded retries; reconcile service lifecycle state; add regression coverage and diagnostics.
- Rejected or reverted approach (if relevant): do not use package identity as Activity identity, do not treat missing reverse telemetry as false, and do not solve an interrupted input channel by creating duplicate overlay views.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space — no changes in scope.
- [x] Top strip actions/order and existing navigation rail — no changes in scope.
- [x] 952×600 compact viewport — no layout redesign.
- [x] Arabic RTL and supported language/numeral behavior — no UI text/layout changes.
- [x] Four themes and day/night polarity — no theme changes.
- [x] Six dashboard presets / combined navigation + trip information — no dashboard changes.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions — decoder/frame mapping unchanged; reverse freshness handling was explicitly strengthened.
- [x] Vehicle sprite interactions/overlays — no changes in scope.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations — tap/long-press/drag and call/reverse guards preserved; no Bluetooth/MCU changes.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | Regression tests added for foreground events, focus transitions, tracker reset, reverse freshness/precedence, unknown state and service/window recovery | Included in successful full suite |
| Unit/Robolectric suite | Build Android APK run #1237 | 512 tests; 0 failures, 0 errors, 0 skipped |
| Android Lint | Build Android APK run #1237 | Passed |
| Debug APK build / verification | Build Android APK run #1237 | Build and verification passed; artifact uploaded |
| PR CI (include run URL and exact head SHA) | [Run #1237](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51158133201), head `7e83d5c69a9e99a41004bc7fd8d72cfacb8cd69f` | Passed all workflow jobs |
| Physical head unit | Android 7.1.2 OEM head unit | Not performed |

## Delivery

- Branch: `fix/floating-return-comprehensive-2026-12-22`
- PR: [#206](https://github.com/IsmailAabedah/Quick_Cockpit/pull/206)
- PR head SHA validated: `7e83d5c69a9e99a41004bc7fd8d72cfacb8cd69f`
- Merge commit SHA: `3c504c42d0ce3fe07ca00d7f4dce398c16b4694d` (squash merge)
- Final main SHA verified: `3c504c42d0ce3fe07ca00d7f4dce398c16b4694d`

## Remaining limitations / follow-up

- Untested behavior: actual post-reverse-camera foreground/window/input recovery and backup/restore dialog flicker on the target head unit.
- Device-specific uncertainty: OEM WindowManager and Accessibility event behavior on the real Android 7.1.2 unit has not been physically verified.
- Known follow-up: install the merged APK and exercise launcher exit/return, reverse-camera entry/exit, tap/long-press/drag, and backup/restore dialog visibility on the real device; capture diagnostics if any regression remains.
