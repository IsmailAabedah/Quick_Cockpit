# Change Record — 2026-12-24: Keep Phone Contacts and History Search Above the IME

## Request

Keep the Phone page fixed when the software keyboard opens. Only the active search field should move above the keyboard. The same defect affects both Contacts search and History search. Preserve the global vehicle-alert banner and all unrelated Phone behavior.

## Starting behavior and root cause

- The Activity uses `adjustResize`; the keyboard reduces the real route viewport.
- PR #198 restored the pre-IME reference for responsive metrics, but its implementation intentionally kept the real Phone constraints resized. Its tests expected the weighted panel bodies and results area to shrink. This stabilized some top coordinates but did not keep the complete page geometry fixed, and it did not guarantee that the search field remained above the keyboard.
- Contacts and History originally composed their text fields inline inside the library panel. On the compact 952×600 head unit, that original vertical position can fall behind the keyboard after the Activity viewport is resized.

## Implementation

- Wrap the Phone page in a measured, clipped outer viewport that keeps the real resized height.
- Keep the inner Phone page at the dynamically measured pre-IME route height. Convert that reference through `CockpitViewportMetrics.compactLayoutScale` before using `requiredHeight`, so the page retains the same physical pixel size despite the compact `LocalDensity` used by `CockpitPageViewport`.
- Leave a measured placeholder at the original search slot inside the library panel. Render one actual `OutlinedTextField` in the Phone root overlay; align it to the placeholder while the keyboard is hidden and to the bottom of the resized viewport while the keyboard is visible.
- Reuse that same TextField for Contacts and History while binding to their separate `contactsQuery` and `historyQuery` state. Favorites continues to show no search field.
- Keep `adjustResize`, `MainActivity`, `CockpitPageViewport`, `VehicleAlertCenterHost`, modal hosts and all phone data/control paths otherwise unchanged.

## Invariants reviewed

- The navigation rail, top status strip and global vehicle-alert banner remain outside the Phone route and keep their current structural relationships.
- A banner shown before or during IME use still consumes real route height and is not overlapped or clipped.
- Toolbar, dial pad, library panel, tabs and weighted results retain pre-IME geometry when only the keyboard appears. The field alone moves.
- Contacts and History keep independent query/filter results. Switching between them does not replace the actual TextField node.
- Favorite editing, confirmation dialogs, phone connection status, dial actions, Bluetooth/serial command paths, call safeguards, RTL field content, themes and other routes are not intentionally changed.

## Validation status at implementation commit

- Replaced the earlier metrics-only Phone IME regression with API 25/API 36 Compose/Robolectric cases for Contacts and History, the persistent field node, unchanged page bounds, sequential Arabic/Persian/English input, and an alert appearing while the keyboard remains open.
- The single final `Build Android APK` gate is to run against the exact PR head after code review. No intermediate or duplicate full workflow is planned.
- Physical OEM keyboard validation on the Android 7.1.2 head unit has not been performed; the simulated viewport regression is not a hardware test.

## CI correction

The first PR workflow reached Kotlin compilation and identified an invalid Compose alignment symbol (`Alignment.TopLeft`) at the root Box and search overlay. The corrected implementation uses direction-aware `TopStart`/`TopEnd` alignment with a physical pixel offset, and the regression now asserts that the closed-keyboard field exactly matches its reserved slot in RTL. The next workflow is the one final validation run after this correction.

## Follow-up: Activity-level parent chain

The focused regression fixture now models the Activity's layout ownership: Scaffold content inset for the IME; pre-IME root and page-shell metrics; fixed top-strip and navigation-rail siblings; the optional alert banner as a route-column sibling; and the nested `CockpitPageViewport`. It no longer changes only an isolated Phone container's height. The tests assert stable route origin/width, stable Phone panel bounds, separate Contacts and History query state, visible search placement above the IME, and route-height reservation when the alert appears. This follow-up also fixes the two test-source compilation defects found by workflow #1271: missing `Modifier.testTag` import and incorrect use of `Density` as a scalar.
