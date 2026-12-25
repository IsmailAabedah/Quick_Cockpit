# Change Record — 2026-12-25: Vehicle Details visual polish

## Request

- User's requested outcome: refine the Vehicle Details page for the compact head unit, make the status information more consistent and visually legible, add current speed, and improve the light-indicator layout.
- Explicitly out of scope: adding key/remote-key information; displaying the non-working A/C sensor on this page; changing CAN decoding, vehicle telemetry semantics, TPMS policy, odometer source selection, alerts, sprite behavior, factory-app integrations, or adding OBD content.

## Starting state and cause

- Current observed behavior: the page composed the showroom before the information list in an RTL Row; speed was absent from the status card; some telemetry metrics occupied a singleton full-width row; exterior-light cells were laid out in narrow three-cell rows; section-title color and dynamic status-badge color were not independently configurable.
- Evidence and root cause: VehicleDetailsScreen.kt contained the two sibling columns, the status TelemetryGridTile rows, and the LightMatrixCell grid. The standalone brake-pedal row and full-width odometer placement were explicit in the Compose tree. The section title color was fixed inside CockpitSectionHeader.
- Relevant parent/caller/shared-component path: MainActivity.CockpitRoot supplies VehicleDetailsScreen; QuickCockpitTheme provides language-driven LocalLayoutDirection, theme palette and semantic colors; VehicleDataCoordinator supplies VehicleState.speedKmh, odometer and light signals; notification deep links rely on the existing status/TPMS/lighting LazyColumn order.

## Planned result before coding

- Expected before-state: RTL physical order did not put the primary information list first; speed was not part of this page's status card; status rows were uneven; three-column light rows compressed labels; stable titles were visually too close in emphasis to state values/badges.
- Expected after-state: information list first in logical order (right in Arabic/Persian RTL, left in English LTR); showroom second; speed and odometer paired at the top; all remaining status metrics arranged as five equal two-cell rows; twelve lighting indicators arranged as six equal two-cell rows; section titles receive a deliberate theme accent independent from freshness badges; field labels are subdued while values and provenance remain clear.
- Layout/behavior budget: keep the existing measured page viewport, sibling weights (information list 1.28, showroom 0.92), card padding/section gaps, compact 634×400dp behavior, scroll ownership, and theme-driven direction. No fixed offsets or changes to the root page shell.
- Nearby behavior that must remain unchanged: CAN/vehicle data flow and all freshness semantics; ICM-first then BCM odometer selection and mismatch warning; TPMS values/history and thresholds; door/belt/lights HUD; notification section index ordering; vehicle sprite startup rotation, manual drag, hood preview and factory-settings action; all other pages' default section-header appearance.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/screens/VehicleDetailsScreen.kt
  - app/src/main/java/com/example/ui/components/CockpitSurfaces.kt
  - app/src/test/java/com/example/VehicleDetailsThemeIntegrationTest.kt
- Summary of the minimal change:
  - Put the primary information LazyColumn first in the logical Row; retained existing weights and showroom interactions.
  - Added current-speed presentation from the existing VehicleState.speedKmh; used NumeralFormatter.formatSpeed, the configured KMH/MPH preference and numeral style, the actual CAN/GPS/SIM source, and the existing LIVE/STALE/UNKNOWN/UNAVAILABLE distinctions. An unavailable value is not shown as a numeric current speed.
  - Paired the speed tile with the existing ICM/BCM odometer tile. Reorganized the remaining status values into five balanced pairs.
  - Removed only the A/C tile and its screen-local formatting. The VehicleState field and its upstream data path remain untouched.
  - Reflowed the twelve existing exterior-light cells into six equal two-column rows, preserving each cell's signal, status and semantic mapping.
  - Extended CockpitSectionHeader with an optional titleColor whose default remains unchanged for all existing callers. Applied the theme-primary title accent to the Vehicle Details headers and refined metric label/value/supporting-text hierarchy.
  - Added regression checks for row/cell geometry, all four themes, RTL/LTR for Arabic/Persian/English, speed unit/source/freshness handling and A/C absence. Bidi format controls are normalized only in test string comparisons.
- Rejected or reverted approach: no data-pipeline change, no key information, no OBD section, and no global theme or shared-header default redesign.

## Invariants checked

- [x] Global alert banner/root viewport and navigation rail left unchanged.
- [x] 952×600 landscape / approximately 634×400dp compact viewport retained; no fixed offsets introduced.
- [x] Arabic RTL, Persian RTL and English LTR covered by layout assertions.
- [x] Four themes retained; existing day/night theme resolution unchanged.
- [x] CAN signals, live/stale/unavailable meanings and warning semantics unchanged.
- [x] Vehicle sprite behavior, overlays, drag, hood preview and factory settings action unchanged.
- [x] Existing callbacks, route behavior, TPMS/lighting notification item order and neighboring controls unchanged.
- [x] The A/C presentation was removed only from this route; upstream signal data was not modified.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused Vehicle Details regression | VehicleDetailsThemeIntegrationTest within the CI unit-test task | Passed, including paired-row geometry, six lighting pairs, RTL/LTR, configured speed units, source/freshness and A/C absence |
| Unit/Robolectric suite | Build Android APK run #1334, :app:testDebugUnitTest | 582 tests passed; 0 failures; 0 errors |
| Android Lint | Build Android APK run #1334, :app:lintDebug | Passed |
| Debug APK build / verification | Build Android APK run #1334, :app:assembleDebug and APK verification | Passed; artifact uploaded |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51761411704, exact validated PR head 4e786d45f18c3050ddad307a05d1bcd6c71f4cc8 | Full workflow succeeded |
| Physical head unit | ZhongHong Android 7.1.2 device | Not performed |

## Delivery

- Branch: feat/vehicle-details-visual-polish-20261225
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/233
- PR head SHA validated: 4e786d45f18c3050ddad307a05d1bcd6c71f4cc8
- Merge commit SHA: be9dece56fa1a71f97d6809d0ce3ff2ba4c8ed51
- Final main SHA verified after merge: be9dece56fa1a71f97d6809d0ce3ff2ba4c8ed51

## Remaining limitations / follow-up

- Untested behavior: physical readability, touch geometry and actual CAN/GPS runtime rendering on the target head unit were not checked on-device.
- Device-specific uncertainty: automated tests verify Compose presentation and model-state handling, not the physical Android 7.1.2 panel or its real-world telemetry stream.
- Known follow-up: visually inspect the merged design on the head unit when it is available; preserve the distinction between automated validation and physical-device verification.
