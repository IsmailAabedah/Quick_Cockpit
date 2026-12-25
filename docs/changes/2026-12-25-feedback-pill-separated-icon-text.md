# Change Record — 2026-12-25: separate feedback icon and message

## Request

- Give the transient bottom feedback pill a distinct icon compartment and message compartment, separated by a subtle vertical divider.
- Centre the status icon within its own compartment and centre the message within the remaining message compartment.
- Keep the existing pill lifecycle, dimensions policy, text content, truncation and root overlay behavior unchanged.

## Starting state and cause

- Baseline `main`: `d970284d7077effd1ca929693ca227f769d0d7ef`.
- `MainActivity.CockpitRoot` hosts `LauncherFeedbackHost` at `Alignment.BottomCenter` as a root overlay, outside the weighted page column.
- `LauncherFeedbackHost` previously placed the message and icon as overlapping children of one inner `Box`. The message was centred in the whole inner box while the icon was placed independently at `Alignment.CenterStart` using a calculated `iconStartInset`.
- Because the icon did not occupy a real layout compartment, there was no visual boundary between it and the message, and the message remained centred against the overall pill rather than a dedicated message region.

## Planned result before coding

- Replace the overlapping Box with a logical-direction-aware Row.
- Reserve a 40dp logical-start compartment for the icon; centre the 18dp icon in it.
- Add a 1dp severity-coloured divider with a restrained 34% opacity and 16dp height.
- Give the remaining width to the message compartment and centre the measured one-line Text within that compartment.
- Keep the existing pill width formula (`messageWidth + 80dp`, clamped to 180–500dp), 13dp horizontal/8dp vertical internal padding, 420dp text cap, explicit ellipsis, source accessibility description, and natural message-driven height.
- Let Row arrange the icon compartment at the right in RTL and at the left in LTR.

## Implementation

- `app/src/main/java/com/example/ui/feedback/LauncherFeedback.kt`
  - Replaced the overlay placement and hand-calculated icon inset with a fixed icon compartment, a vertical separator, and a flexible message compartment.
  - Retained all event types, severity icon mapping/tints, text measurement/truncation, semantics, overlay animation and dismissal timing.
- `app/src/test/java/com/example/LauncherFeedbackLayoutTest.kt`
  - Updated centring assertions to target the message compartment rather than the whole pill.
  - Added checks for icon-centre alignment, divider visibility, message fit, and the correct logical-start ordering in RTL/LTR.
  - Exercised short and long Arabic/English messages, over-limit ellipsis/accessibility behavior, and all four severity icon variants.

## Invariants checked

- [x] Root overlay remains at BottomCenter and outside the page layout; no MainActivity or viewport changes.
- [x] Existing event priority, duration, dismissal and localized message source remain untouched.
- [x] Existing pill width calculation, outer margins, internal padding, text cap, ellipsis and full accessibility description remain unchanged.
- [x] RTL/LTR ordering is explicitly asserted in the layout regression.
- [x] All four status kinds use the same icon slot and separator geometry.
- [ ] Physical head-unit appearance on Android 7.1.2 — not performed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused layout regression | `:app:testDebugUnitTest` — `LauncherFeedbackLayoutTest` on Robolectric API 25 and API 36 | Passed both test variants (2 tests, 0 failures, 0 errors, 0 skipped), included in the full unit-test task rather than run separately. |
| Unit/Robolectric suite | Build Android APK run [#1324](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51749158331), exact head `4bc9e5de15417aa4b2e777adcb3a90fcd648a1d5` | Passed 559 tests across 97 suites: 0 failures, 0 errors, 0 skipped. |
| Android Lint | Build Android APK run #1324, same exact head | Passed. |
| Debug APK build / verification | Build Android APK run #1324, same exact head | Debug APK build and APK verification passed. |
| APK artifact upload | Build Android APK run #1324 | Passed; artifact `quick-cockpit-debug-apk`, ID `17833862819`, 38,226,382 bytes. Unit-test report artifact ID: `17834353168`. |
| Preliminary compile attempt | Build Android APK run #1323 on initial head `312ed4fedbb298c5414955bc7811d940b2e5e760` | Failed before tests because the Compose `background` import used the `foundation.layout` package. Corrected to `androidx.compose.foundation.background`; no other implementation change was made in that correction. |
| Final PR gate | PR [#230](https://github.com/IsmailAabedah/Quick_Cockpit/pull/230), Build Android APK run #1324 | Completed with overall conclusion `success` on exact PR head `4bc9e5de15417aa4b2e777adcb3a90fcd648a1d5`. |
| Physical head unit | Android 7.1.2 target device | Not performed. |

## Delivery

- Branch: `fix/feedback-pill-icon-divider-20261225`.
- PR: [#230](https://github.com/IsmailAabedah/Quick_Cockpit/pull/230), squash-merged.
- PR head SHA validated: `4bc9e5de15417aa4b2e777adcb3a90fcd648a1d5`.
- Merge commit SHA: `a2d5d45ed8d5e509c343c77e8ca7655e65a3444c`.
- Final `main` SHA verified: `a2d5d45ed8d5e509c343c77e8ca7655e65a3444c`.

## Remaining limitations / follow-up

- Robolectric layout coverage does not replace a visual check on the physical Android 7.1.2 head unit.
