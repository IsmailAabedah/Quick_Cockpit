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

## Follow-up: coordinate lifetime and hierarchy safety

Workflow #1274 exposed a production exception in the cached coordinate pair: an old Contacts placeholder remained after switching to Favorites or after modal/layout transitions, and `screenCoordinates.localPositionOf(placeholderCoordinates)` threw because the two coordinates were not in the same hierarchy. The update now checks both coordinates are attached and subtracts their window origins, avoiding the shared-ancestor requirement. The phone status indicator row is also explicitly given the layout direction derived from the phone language, so RTL ordering of battery, separator, and signal does not depend on an inherited host direction.

The IME regression no longer requires the navigation rail to keep its old height: the rail belongs to the page shell and resizes with it, while PhoneScreen itself remains fixed and clipped. The alert regression checks the alert is above the route, the route moves down but retains its bottom, and the search stays inside the resulting route viewport. The History field assertion now emits its measured rectangle and route bounds before asserting visibility, making clipping failures diagnosable.

## Follow-up: top-pinned fixed page and search placement

The previous `requiredHeight(referencePageHeight)` was not sufficient to pin a larger child to the top when the route viewport shrank. The new `wrapContentHeight(align = Alignment.Top, unbounded = true)` wrapper lets the inner Phone page retain its pre-IME height while reporting the actual visible height to the route; the outer Phone viewport clips only the lower overflow.

The search overlay now moves upward only when the IME covers its original slot. Its minimum top is measured from the bottom of the library tab row, preventing the floating search field from intercepting History after a global alert consumes additional route height. The status group once again inherits the established RTL/LTR direction from `QuickCockpitTheme`; the favorite count width is aligned with the existing 60dp integration contract. The alert test fixture now uses the production banner's 24dp content height.

## Follow-up: direct-above-IME field and unclipped geometry tests

The search overlay now bottom-aligns to the resized Phone viewport with a 4dp keyboard gap. Its maximum height is the measured space between the tabs row bottom and the viewport bottom, so the field stays directly above the keyboard while the tab row remains visible. When the space is less than the original field height, only the field height is reduced; the page and tabs are not moved or hidden.

The IME test now measures internal page panels with the Compose node's unclipped position and size, then separately verifies that the fixed dial-pad content extends under the clipped viewport. The theme integration fixture now provides metrics from its real measured BoxWithConstraints dimensions rather than hard-coded 634x400dp, avoiding an artificially oversized page in a test window reduced by safe insets.

## Follow-up: correct the theme test parent chain

Workflow #1279 left only the favorite footer bottom-inset assertion failing. The production card padding and footer layout were unchanged. The synthetic theme test injected `CockpitViewportMetrics` directly, so it omitted `CockpitPageViewport`'s matching compact-density provider. At an available height below 340dp, `PhoneScreen` converted its pre-IME reference height through `compactLayoutScale` but the test measured it with host density, making the full page too tall. Both direct PhoneScreen fixtures in `PhoneScreenThemeIntegrationTest` now use `CockpitPageViewport`, matching the `MainActivity` parent contract. The footer geometry assertion remains unchanged; it was not relaxed.
