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

- [ ] Alert source, count/severity, click-through and notification-center destination remain unchanged.
- [ ] Top status strip action order/position remains unchanged.
- [ ] Navigation rail item set and configured width remain unchanged; its vertical bounds are independent of banner visibility.
- [ ] 952×600 landscape / approximately 634×400 dp compact viewport.
- [ ] Arabic RTL; Persian/English page content and existing localized banner presentation.
- [ ] Route viewport responsive metrics and banner-visible/hidden behavior.
- [ ] CAN, freshness, warning semantics and hardware integrations unchanged.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Source/diff review | GitHub PR diff | Reviewed; no route-switch or unrelated alert logic changes |
| Focused layout test | `:app:testDebugUnitTest --tests com.example.CockpitUiRedesignTest` | Pending |
| Full unit/Robolectric suite | `:app:testDebugUnitTest` | Pending |
| Android Lint | `:app:lintDebug` | Pending |
| Debug APK build / verification | `:app:assembleDebug` + workflow APK verification | Pending |
| PR CI | Exact PR head SHA and workflow URL | Pending |
| Physical head unit | 952×600 px device | Not performed |

## Delivery

- Branch: `global-alert-content-column-20261218`
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/157
- PR head SHA validated: Pending
- Merge commit SHA: Pending
- Final main SHA verified: Pending

## Remaining limitations / follow-up

- Intermediate test compilation exposed a missing `fillMaxHeight` test import; it was added. The existing dial/gear assertions are host-density calibrated, so the new shell-geometry fixture sets `minimumLayoutScale = 1f` while retaining the true measured remaining viewport height.
- Automated layout bounds are Robolectric evidence, not a substitute for checking the final banner width and nav-rail touch behavior on the 952×600 head unit.
- Physical-device rendering and interaction remain to be checked.
