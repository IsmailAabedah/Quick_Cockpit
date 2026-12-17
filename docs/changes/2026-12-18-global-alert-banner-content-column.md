# Change Record — 2026-12-18: global alert banner stays within route content

## Request

- User requested that the global notification banner begin after the vertical navigation rail, aligned with the route-content area rather than extending across the whole display.
- Explicitly out of scope: changing alert content, severity/count behavior, click destination, top status strip, rail items/dimensions, route content, or notification history.

## Starting state and cause

- The root `Column` placed `VehicleAlertCenterHost` between `TopStatusStrip` and the full-width `CockpitPageViewport`.
- `VehicleAlertCenterHost` uses `fillMaxWidth()`; the page viewport then placed the rail and route content as siblings in one `Row`. The banner therefore crossed the rail's horizontal area and its height reduced the shared viewport, compressing the rail as well as the page.
- The rail width and route compact density were derived from that alert-reduced viewport, so a static left/right offset would have left the underlying layout coupling unresolved.

## Planned result before coding

- Keep the banner at the same vertical position below the top status strip, but move it into the weighted route-content column to the left of the right-hand rail in RTL.
- Measure a full-height page shell after the top status strip and provide shell metrics to the rail without applying the route's compact density.
- Put a nested measured route viewport below the banner so responsive page metrics still account for the banner's actual height; preserve the original root metrics for banner presentation and the full-shell width for route width thresholds.
- Preserve top-strip actions, nav rail item set, banner presentation/click/count/severity, all route callbacks and the notification center.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/MainActivity.kt`
  - `app/src/main/java/com/example/ui/components/CockpitSurfaces.kt`
  - `app/src/test/java/com/example/CockpitUiRedesignTest.kt`
  - `docs/WORKING_RULES.md`
  - `docs/PROJECT_MAP.md`
  - `docs/LESSONS_LEARNED.md`
- Measure the page shell with `BoxWithConstraints`; provide its metrics to the rail at host density. Place the alert banner in the weighted route column using the existing root metrics, then nest `CockpitPageViewport` below it with the full-shell width as its metrics-width override.
- Add a regression test using the 634×400 dp viewport and explicit RTL. The nested viewport retains host density for the pre-existing pixel-based dial/gear geometry assertions while still measuring the true alert-reduced height. Assert the banner remains inside the route column, the nav rail spans the full shell height, and clearing the alert leaves rail bounds unchanged while the route viewport expands.

## Invariants checked

- [x] Alert source, count/severity, click-through and notification-center destination remain unchanged; only their layout parent changed.
- [x] Top status strip action order/position remains unchanged.
- [x] Navigation rail item set and callbacks are unchanged; automated bounds checks confirm that it retains the full page-shell height independently of banner visibility.
- [x] Head-unit landscape geometry represented by a 952×600 px / approximately 634×400 dp RTL test fixture.
- [x] Arabic RTL geometry explicitly tested. Persian/English localization strings and banner content were not changed; separate language-specific geometry fixtures were not added.
- [x] Route viewport retains measured remaining height, and banner-visible/hidden states are both covered by the regression test.
- [x] No CAN parser, signal freshness, warning semantics or hardware integration code was changed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Source/diff review | GitHub PR diff | Reviewed; no route-switch or unrelated alert logic changes |
| Focused layout test | `:app:testDebugUnitTest` (includes `CockpitUiRedesignTest`) | Passed |
| Full unit/Robolectric suite | `:app:testDebugUnitTest` | Passed |
| Android Lint | `:app:lintDebug` | Passed |
| Debug APK build / verification | `:app:assembleDebug` + workflow APK verification | Passed |
| PR CI | Head `a783668c240ce52c2334760f5316a720b5ca3561`, run [#50173285708](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50173285708) | Passed; run completed successfully |
| Physical head unit | 952×600 px device | Not performed |

## Delivery

- Branch: `global-alert-content-column-20261218`
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/157
- PR head SHA validated: `a783668c240ce52c2334760f5316a720b5ca3561`
- Merge commit SHA: `5ecca622dc4461d924c30c4f924ee468562da5c1`
- Final main SHA verified: `5ecca622dc4461d924c30c4f924ee468562da5c1`
- Debug APK artifact: `17172315712` (37,923,978 bytes; expires 2026-12-31)
- Unit test reports artifact: `17172315398` (165,012 bytes; expires 2026-12-24)

## Remaining limitations / follow-up

- An intermediate test compilation exposed a missing `fillMaxHeight` test import; it was corrected before the successful final CI run. The new shell fixture sets `minimumLayoutScale = 1f` only to preserve the pre-existing host-density dial/gear geometry assertions while still measuring the alert-reduced height.
- Automated layout bounds are Robolectric evidence, not a substitute for checking the final banner width and nav-rail touch behavior on the physical 952×600 head unit.
- Physical-device rendering and interaction have not been performed.
