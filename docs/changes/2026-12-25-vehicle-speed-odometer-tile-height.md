# Change Record — 2026-12-25: Equal height for speed and odometer tiles

## Request

- User's requested outcome: make the speed and distance/odometer cards the same visual size so the odometer card no longer leaves an external blank area underneath it.
- Explicitly out of scope: changing telemetry values, speed-unit conversion, odometer formatting/source selection, freshness semantics, card typography, or other status rows.

## Starting state and cause

- Current observed behavior: in the first status row, the speed card was taller than the odometer card.
- Evidence and root cause: the speed value uses the emphasized 21sp style while the odometer uses the regular body style. The Row measured each tile at its own content height; it did not stretch the shorter card to the tallest child's height.
- Relevant parent/caller/shared-component path: VehicleDetailsScreen's status Column → first Row → TelemetryGridTile → shared CockpitMetricSurface. The mismatch was local to the Row's cross-axis sizing, not the shared surface or data model.

## Planned result before coding

- Expected before-state: speed and odometer borders have equal widths but different heights/bottom edges.
- Expected after-state: both cards share the same outer height and bottom edge, with the taller card's intrinsic height determining the row height.
- Layout/behavior budget: dynamic intrinsic sizing only; no fixed dp height, text-size reduction, changed padding, viewport resize, or RTL-specific offset.
- Nearby behavior that must remain unchanged: speed and odometer values, KMH/MPH preference, numeral formatting, CAN/GPS/SIM source and freshness, ICM-first then BCM fallback, warning semantics, all other metric rows and vehicle cards.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/screens/VehicleDetailsScreen.kt
  - app/src/test/java/com/example/VehicleDetailsThemeIntegrationTest.kt
- Summary of the minimal change:
  - Set the speed/odometer Row to `height(IntrinsicSize.Min)`.
  - Applied `fillMaxHeight()` to both tile modifiers so the two outer surfaces use the same row height.
  - Extended the existing all-four-theme layout regression to assert equal height and matching bottom edges for every paired status row, in addition to the existing top/width assertions.
- Rejected or reverted approach: no fixed card height, no change to 21sp speed emphasis, no global CockpitMetricSurface modification, and no content-padding workaround.

## Invariants checked

- [x] Compact 952×600 / approximately 634×400dp viewport unchanged.
- [x] Arabic RTL, Persian RTL and English LTR behavior unchanged; sizing uses intrinsic measurements rather than physical offsets.
- [x] All four design palettes covered by the existing Vehicle Details layout test.
- [x] Speed values, units, source/freshness and unavailable-state behavior unchanged.
- [x] Odometer ICM/BCM source choice and formatting unchanged.
- [x] CAN decoder, vehicle data pipeline, TPMS, notifications, showroom interactions and sibling cards unchanged.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused Vehicle Details geometry | VehicleDetailsThemeIntegrationTest inside Build Android APK run #1339 | Passed; equal height and matching bottom edge assertions passed for the paired status rows in all four palettes |
| Unit/Robolectric suite | Build Android APK run #1339, :app:testDebugUnitTest | 585 passed; 0 failures |
| Android Lint | Build Android APK run #1339 | Passed |
| Debug APK build / verification | Build Android APK run #1339 | Passed; artifact uploaded |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51765167460, exact validated head 0d94c540d845c54a254a044458d8b7c6ffc8e4e1 | Full workflow succeeded |
| Physical head unit | ZhongHong Android 7.1.2 device | Not performed |

## Delivery

- Branch: fix/vehicle-speed-odometer-equal-height-20261225
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/237
- PR head SHA validated: 0d94c540d845c54a254a044458d8b7c6ffc8e4e1
- Merge commit SHA: 094d433f25232a6146dfad3b30cb8a75ccafd0c5
- Final main SHA verified after code merge: 094d433f25232a6146dfad3b30cb8a75ccafd0c5

## Remaining limitations / follow-up

- Untested behavior: physical display appearance was not inspected on the head unit.
- Device-specific uncertainty: Robolectric confirms Compose bounds in the compact viewport; it does not replace checking the actual Android 7.1.2 screen.
- Known follow-up: visually confirm the shared card baseline on the physical head unit when available.
