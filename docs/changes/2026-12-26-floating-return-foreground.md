# Change Record — 2026-12-26: Floating return foreground ownership

## Request

- User's requested outcome: eliminate sticky or incorrectly visible floating return button behavior across in-app dialogs, IME transitions, reverse-camera/factory windows, external apps and future window/lifecycle combinations.
- Explicitly out of scope: redesigning the overlay, changing its gestures or saved position, changing CAN decoding or vehicle signal semantics, factory camera launch behavior, Bluetooth/MCU protocols, or forcing the button hidden whenever an in-app modal is open.

## Starting state and cause

- Current observed behavior: the overlay could remain visible after the launcher was active again; the Navigation save-location dialog (which uses a text field/IME) and reverse-camera return were observed as problematic, while the Settings destructive confirmation dialog did not consistently reproduce the same symptom.
- Evidence and root cause:
  - `CockpitAccessibilityService.onAccessibilityEvent()` forwarded every non-launcher `TYPE_WINDOW_STATE_CHANGED` package to `FloatingReturnForegroundArbiter` as background evidence.
  - An Accessibility window-state event reports a top-window package/class, not authoritative ownership or lifecycle state for `MainActivity`. IMEs and transient OEM/factory windows can therefore be reported independently of whether the launcher Activity has resumed; a delayed event could demote the arbiter after a return.
  - `MainActivity.dispatchTouchEvent()` / `onKeyDown()` already funnel through `CockpitViewModel.onUserInteraction()`, but that method previously updated only screensaver idle state and did not reconcile the floating-return foreground arbiter. The ViewModel's own foreground mirror could consequently be `true` while the controller remained stale.
  - Some translucent or factory windows can pause an Activity without immediately stopping it, so `onPause()` also needed to start the same stabilized background candidate as `onStop()`.
- Relevant parent/caller/shared-component path:
  - `MainActivity`: `onStart()`, `onResume()`, `onPause()`, `onStop()`, `onWindowFocusChanged()`, `dispatchTouchEvent()`, `onKeyDown()`.
  - `CockpitViewModel`: foreground/lifecycle bridge and direct input reconciliation.
  - `FloatingReturnController` / `FloatingReturnForegroundArbiter`: single owner of `launcherForeground` and 600 ms stabilization.
  - `CockpitAccessibilityService` / `FloatingReturnExternalWindowTracker`: external package observation and touch-window recovery.
  - `FloatingReturnService`: existing WindowManager rendering, reattachment and gesture behavior.

## Planned result before coding

- Expected before-state: an external package/IME/factory window event could independently start a background decision; after an interruption, positive input delivered to the launcher did not necessarily clear a stale controller-only background state.
- Expected after-state:
  - Activity lifecycle and focus regain own foreground decisions; direct Activity touch/key input is an additional positive signal.
  - `onPause()` and `onStop()` share one non-restarting 600 ms background candidate. `onResume()`, focus regain or direct Activity input cancels it immediately.
  - Accessibility package events are not foreground evidence. The existing external-window tracker remains solely responsible for touch-window recovery.
  - No blanket hide behavior is added for in-window Compose dialogs. A user's touch/key dismissal is ordinary positive evidence that the Activity is active.
- Layout/behavior budget: no UI layout or visual geometry changes; retain the existing WindowManager view, position, alpha, drag calculations and gesture timing.
- Nearby behavior that must remain unchanged: tap = Back; long press = return to launcher; free drag/no edge snapping; reverse UNKNOWN/LIVE fail-safe; reverse-exit grace; active-call suppression; same-view touch-window recovery.

## Implementation

- Files changed in the application PR:
  - `app/src/main/java/com/example/service/CockpitServices.kt`
  - `app/src/main/java/com/example/CockpitViewModel.kt`
  - `app/src/test/java/com/example/service/FloatingReturnGestureTest.kt`
  - `docs/PROJECT_MAP.md`
  - `docs/LESSONS_LEARNED.md`
- Summary of the minimal change:
  - Removed the Accessibility-package-to-foreground-arbiter path and removed the arbiter's package-based background method.
  - Added an explicit positive foreground signal for direct user interaction delivered through MainActivity.
  - Routed ViewModel user interaction to the controller even if the ViewModel foreground mirror was already true, and reset external-window tracking on interaction.
  - Added the same 600 ms non-restarting lifecycle candidate from `onPause()` as from `onStop()`.
  - Kept external-window package observation and the existing debounced touch-window recovery path intact.
  - Replaced obsolete package-arbiter unit tests with pause/resume, direct-interaction, controller-level visibility, IME/external-window, and real-background-candidate regressions.
- Rejected approach: do not treat every external package as proof the launcher is background; do not hardcode a large keyboard package allowlist; do not hide the overlay on all modal opens; do not alter accessibility content retrieval or inspect screen content.

## Invariants checked

- [x] No change to global alert banner, top strip, route viewport, or navigation rail.
- [x] No change to 952×600 / approximately 634×400 dp geometry; overlay position/drag behavior preserved.
- [x] No language, RTL or numeral changes.
- [x] No theme or dashboard preset changes.
- [x] CAN decoder, frames, polarity, freshness and signal meaning unchanged.
- [x] Reverse UNKNOWN/LIVE fail-safe and reverse-exit grace unchanged.
- [x] Floating-button gestures, persisted position and same-view WindowManager recovery preserved.
- [x] No factory camera launch, Bluetooth, MCU, navigation or trip behavior changed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | No separate focused run was launched; regression tests ran in the full suite. | Included in full unit test run |
| Unit/Robolectric suite | Build Android APK workflow [#1349](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51969774386), exact PR head `cf08757d4485d0272f785c1b2d0f3d4eb5963455`. | Passed |
| Android Lint | Same workflow #1349, exact head above. | Passed |
| Debug APK build / verification | Same workflow #1349. | Build and APK verification passed |
| Artifact upload | Same workflow #1349. | Debug APK and unit-test report artifacts uploaded |
| PR CI | [PR #241](https://github.com/IsmailAabedah/Quick_Cockpit/pull/241), run #1349. | Successful on exact PR head |
| Physical head unit | Android 7.1.2 / 952×600 device interaction. | Not performed; vendor camera/IME event ordering remains to be confirmed on device |

## Delivery

- Application branch: `fix/floating-return-foreground-20261226`
- Application PR: [#241](https://github.com/IsmailAabedah/Quick_Cockpit/pull/241)
- PR head SHA validated: `cf08757d4485d0272f785c1b2d0f3d4eb5963455`
- Merge method: Squash
- Merge commit SHA: `bda808e8153313cc45a908d0d03df448743e1deb`
- Merge time: 2026-12-26T16:42:18Z
- Final main SHA verified at time of record creation: `bda808e8153313cc45a908d0d03df448743e1deb`

## Remaining limitations / follow-up

- Validate on the actual head unit by opening Save Location, invoking/hiding the OEM keyboard, dismissing Navigation and Settings dialogs through buttons/scrim/Back, entering and leaving the factory reverse-camera UI, and confirming the overlay only appears while the launcher is truly backgrounded.
- The exact factory call/camera package/class and vendor window ordering have not been captured on the physical device; no guessed package-specific safety rules were added.
- No claim is made that CI proves OEM WindowManager or physical touch-channel behavior.
