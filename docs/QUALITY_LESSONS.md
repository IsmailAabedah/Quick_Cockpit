# Quick Cockpit — Project-wide Quality Lessons

This is an append-only prevention log for verified failures that reveal a reusable engineering or testing rule. Lessons are project-wide: a failure discovered in the dashboard may prevent a mistake in settings, media, vehicle data, diagnostics or any later feature.

Before starting a task, scan the rules relevant to its dependency graph. Add a new entry only when the failure has a verified cause and a transferable prevention rule. Do not paste full logs, speculate about causes, or record secrets.

## QL-001 — Keep enum mappings exhaustive in test code

- **Observed:** PR #137, CI run #860, head `17e5e098ba06478aaf3dda4120dca6a94d30d5fe`. Test compilation failed at `DashboardThemeIntegrationTest.kt`: the `when (palette)` expression mapped the four active display themes but omitted other members of `ThemePalette`.
- **Verified cause:** Kotlin requires an exhaustive `when` when it is used as an expression; the enum still contains legacy/compatibility values in addition to the four active selectable themes.
- **Prevention:** Whenever test code maps an enum to a fixture/configuration, either cover every enum member or provide an intentional `else` fallback. Do not assume the values in a test iteration list are the entire enum.
- **Regression check:** The explicit fallback allowed compilation and execution of the full tests in Runs #864 and #865. The overall suite still had a separate geometry failure.
- **Status:** Compile failure corrected and regression verified; the complete PR validation subsequently passed in Run #881 on head `5282e2b9739db46c0086b05b78e1715f9cf97c6e`.

## QL-002 — Test constrained Compose components at the correct scope

- **Observed:** PR #137, CI run #864, test `narrowSpeedTileFallsBackToStackedGaugeWithoutHeaderCollision`, head `7c0beed1865ff1f5c919111044ac5778c22334e8`. A 360×300 dp full-dashboard fixture did not expose the expected stacked-gauge region as displayed.
- **Verified cause:** The test was intended to verify one tile's fallback geometry but constrained the entire dashboard and then asserted an internal tile implementation state. The dashboard's parent grid/viewport allocation is part of the result, so this fixture did not reliably guarantee that the target tile region was composed and visible.
- **Prevention:** When testing a local component's sizing/fallback algorithm, host the actual component directly in an explicitly bounded Compose fixture with enough height to render its content. Keep a separate page-level test for integration with the real dashboard, alert banner and remaining viewport; do not use an artificially tiny whole-screen host to infer local component behavior.
- **Regression check:** Replaced the full-dashboard fixture with a direct `SpeedHomeTile` fixture at 150×180 dp and explicit bounds/overlap assertions. `narrowSpeedTileUsesStackedGaugeWithoutHeaderOverlap` passed in Run #865.
- **Status:** Corrective test passed in Run #865.

## QL-003 — Give subcomposed geometry anchors finite constraints and test real boundaries

- **Observed:** PR #137, CI runs #864–#875. Runs #864–#870 exposed zero semantics bounds, stale tag consumers and test-fixture problems. Runs #871–#872 still showed a real gauge overflow: at the 125 px speed tile, the gauge ended at the tile bottom while the expected gearbox boundary was about 42 px above it. The code at those heads used an unweighted `SubcomposeLayout` child inside `CockpitGlassCard`'s `Column`. Run #873 was a separate Kotlin import error. Runs #874–#875 compiled the weighted layout, but the suite stopped at a new assertion about the parent content tag's bottom inset; neither run reached the gauge/gear geometry assertions.
- **Verified cause:** The original production defect was that the custom `SubcomposeLayout` used `fillMaxSize()` as an unweighted child of a `Column`, so it did not receive a finite remaining height. The fix is `Modifier.weight(1f).fillMaxWidth()` inside the card's `ColumnScope`. Separately, the #874/#875 test inferred the card's bottom padding from `boundsInRoot` of a custom parent layout whose child placements can extend to/over the card edge; those failures did not establish a remaining gauge-position defect.
- **Prevention:** Give a custom measured content region a finite main-axis allocation with `weight(1f)`. Test the visible behavior against independently derived outer geometry: outer card bounds minus the known effective card inset and the fixed gear-slot height. Do not use the custom parent semantics bounds as a proxy for its padding boundary.
- **Regression check:** The weighted `SubcomposeLayout` remains inside `CockpitGlassCard` with the original `effectiveContentPadding`. The integration test derives the gearbox top as `tile.bottom - effectiveCardPaddingPx - 32dpInRoutePx`, then checks the actual gauge bottom, non-overlap with title/badge, and overlay centring. Narrow layout still verifies the stacked fallback.
- **Status:** The invalid parent-padding assertion is removed. Run #881 passed the full unit suite, including the measured fixed gearbox boundary and circular narrow fallback, on head `5282e2b9739db46c0086b05b78e1715f9cf97c6e`.

## QL-004 — Respect PR workflow concurrency; never push while its CI is active

- **Observed:** PR #137 generated workflow attempts #860–#865, including cancelled and queued runs, while successive commits and PR state/metadata operations were being issued. The repository workflow uses the same concurrency group for that PR with `cancel-in-progress: true`.
- **Verified cause:** Publishing a newer PR update while an earlier run was queued or active caused overlapping workflow events in the same concurrency group; some earlier runs were cancelled or delayed. Closing/reopening and metadata changes added avoidable workflow events rather than safely reusing the existing run.
- **Prevention:** Complete the implementation, tests and documentation as one batch; publish one cohesive commit and open/update the PR once. Keep the branch unchanged until CI is terminal. If it fails, inspect logs and reports, collect all verified fixes, then publish one corrective commit. Do not close/reopen or make dummy/metadata-only updates to trigger CI. For a confirmed transient runner problem with no code change required, use the supported rerun operation only after the original run is terminal.
- **Regression check:** Follow `WORKING_RULES.md` and `CI_AND_MERGE_POLICY.md`; record run IDs and exact head SHAs in each change record. PR #137 remains the originating example; the corrected workflow is adopted for subsequent tasks.
- **Status:** Process rule documented; applies immediately to all future project work.

## QL-005 — Update every consumer when removing or renaming a test tag

- **Observed:** PR #137, CI run #870. The obsolete `dashboard_speed_gear_surface` tag was removed from production after repeated zero-bounds results, but `CockpitUiRedesignTest.defaultDashboardReservesGlobalAlertBannerSpaceWithoutClippingFourPanels` still queried it and failed with a missing-node assertion.
- **Verified cause:** The production semantics tag was removed without updating every test consumer in the same change batch; one remaining lookup in a different UI test file escaped the earlier review.
- **Prevention:** Before removing, renaming or moving a `testTag`, search the whole repository for the exact tag string and update every caller/assertion in the same batch. Re-run the search against the final tree and require zero stale references.
- **Regression check:** The temporary `gear_selector_strip_surface` tag is absent from the shared component. Circular-only geometry uses `dashboard_speed_gear_surface` on the fixed wrapper, and the full suite passed in Run #881.
- **Status:** The stale lookup was removed and did not recur in Run #881.

## QL-006 — A Column child that must fill remaining height needs weight

- **Observed:** PR #137, CI run #872. In `DashboardThemeIntegrationTest.navigationTripTextAndMetricsStayInsideTheirCardsWithGlobalAlertAcrossThemes`, the gauge extended to the bottom of the speed tile although the code reserved a 32 dp gear slot.
- **Verified cause:** The `SubcomposeLayout` was the direct content child of `CockpitGlassCard`'s `Column`, with `fillMaxSize()` but no `weight`. Column measures non-weighted children with unbounded main-axis constraints; fillMaxSize does not make that child consume the remaining finite card height/padding.
- **Prevention:** In a `ColumnScope`, use `Modifier.weight(1f)` for a content region intended to consume the remaining height. Use `fillMaxWidth()` for the cross-axis dimension. Verify the resulting child bounds remain inset within its padded parent.
- **Regression check:** The circular integration tests measure the weighted `SubcomposeLayout`, the fixed 32 dp gearbox wrapper and the clickable gauge separately, then verify that the dial ends above the measured gearbox boundary. These assertions passed in Run #881.
- **Status:** The ColumnScope weight fix is validated by the complete green Run #881.

## QL-007 — Do not import ColumnScope.weight as a top-level function

- **Observed:** PR #137, CI run #873. Kotlin compilation failed at `PremiumHomeDashboard.kt:22` with `Cannot access 'val RowColumnParentData?.weight: Float': it is internal in file`. Unit tests, Android Lint and APK assembly all stopped at the same compile error.
- **Verified cause:** `Modifier.weight(1f)` was used inside the `ColumnScope` receiver supplied by `CockpitGlassCard`'s content lambda, but a top-level `androidx.compose.foundation.layout.weight` import was added. Compose exposes this API as a `ColumnScope` member extension; the import resolves to an internal parent-data property instead.
- **Prevention:** Inside a `ColumnScope` or `RowScope` receiver, call the scope's `Modifier.weight(...)` member extension without adding a top-level import. Confirm the receiver type before importing scope-specific layout modifiers.
- **Regression check:** Keep the `weight(1f)` call inside the `CockpitGlassCard` `ColumnScope` content lambda; verify production Kotlin compilation and full PR CI.
- **Status:** Incorrect import removed; Run #874 compiled Kotlin and completed the unit test suite, confirming this compile issue is resolved.

## QL-008 — Reassess the evidence before publishing any corrective commit

- **Observed:** PR #137, runs #860–#874. Repeated commits were published before the previous failure pattern had been fully understood. Run #874's only failure was a new padding assertion; the test did not reach the gauge-alignment assertions, so treating it as proof that the gauge still failed would have been unsupported.
- **Verified cause:** The diagnostic signal was not consistently separated into production failures, test/fixture failures and failures introduced by new assertions before choosing the next code change.
- **Prevention:** After every failed run, stop code changes. Wait for the workflow to become terminal; inspect the exact JUnit XML, failing assertion, source lines and relevant parent/child measurement contracts. State what the run proves and what it did not execute. Identify one verified root cause and its regression check before editing. If evidence is insufficient, continue analysis and do not publish a commit.
- **Regression check:** The change record must state the exact failing assertion and whether downstream geometry assertions/tasks executed. A corrective commit is allowed only after the source-level diagnosis and regression test are reviewed; all related fixes/tests/docs are then batched into one commit.
- **Status:** Adopted immediately for PR #137 and all future Quick_Cockpit tasks.

## QL-009 — Assert custom-layout output against the real outer reference points

- **Observed:** PR #137, CI runs #874–#875. A newly added assertion required the semantics bounds of `dashboard_speed_content_region` to show positive top and bottom padding. Both runs reported a 7 px top inset and 0 px bottom inset and stopped before evaluating the gauge-to-gear assertions.
- **Verified cause:** The test treated the custom layout parent's semantics bounds as the authoritative padding boundary, even though the required behavior is defined by the outer card edge and the gear surface top. The parent tag is not the design reference point for this feature.
- **Prevention:** Assert the user's requested visual relationship directly. Derive fixed reference coordinates from the outer card bounds, effective viewport padding and the fixed gear-surface size; compare the actual gauge bounds to that value. Avoid introducing extra assertions about internal parent semantics unless those bounds are themselves part of the requirement.
- **Regression check:** `assertSpeedTileGeometry` derives the expected gearbox top from the tile's outer bottom, effective card padding and fixed slot height, then compares the actual `dashboard_speed_gear_surface` bounds and gauge bounds. The four-theme/six-preset matrix passed in Run #881.
- **Status:** Outer-card geometry assertions validated in Run #881.

## QL-010 — Update every test call site and fixture when changing a helper contract

- **Observed:** PR #137, CI run #876. The new zero-argument `expectedSpeedGearSurfaceHeightPx()` helper was introduced for the full-dashboard fixture, but the narrow-tile fixture still passed the old `content.height` argument. Kotlin test compilation failed before executing tests. Review of the same fixture also found it retained the old parent-padding assertion.
- **Verified cause:** The helper signature changed in one place without updating every caller, and the narrow fixture had not been included in the final assertion review.
- **Prevention:** Search the entire test source for every helper name after changing its signature. Review each fixture's actual viewport metrics rather than applying a full-dashboard default to a direct narrow-tile fixture.
- **Regression check:** The narrow direct-tile fixture now uses the active host density for its 32 dp gearbox slot and 5 dp card inset; page-level fixtures use the density installed by `CockpitPageViewport`. The exact fixed-slot bounds and gauge clearance passed in Run #881.
- **Status:** Helper call sites compile and fixture-specific density assertions passed in Run #881.

## QL-011 — Measure the custom slot, rendered child and adjacent surface separately

- **Observed:** PR #137, CI run #877. The clickable `dashboard_speed_gauge` node was reported at `Rect(422,394,602,470)`, but the failure report did not include the `dashboard_speed_gauge_stacked_region`/`overlay_region` bounds or the actual `gear_selector_strip` bounds.
- **Verified cause:** The test observed only the interactive child node. It did not distinguish a wrong custom-slot placement from a mismatch between the slot and the rendered gauge child, or from an incorrect assumed gearbox reference.
- **Prevention:** For geometry involving custom Compose layouts, report the bounds of the parent slot, the actual interactive/rendered child and the adjacent reference surface in the same diagnostic. Only change production placement after these measurements identify which level is wrong.
- **Regression check:** Circular assertions now report the overlay/stacked slot, clickable gauge, fixed gearbox wrapper, inner gear row, content viewport and outer tile separately. All passed in Run #881.
- **Status:** The measured-slot diagnostic is retained and validated in Run #881; the non-circular failure from #878 is resolved by QL-012.

## QL-012 — Scope gauge-layout changes to the selected gauge style

- **Observed:** PR #137, CI run #878. The custom measured centre-lane implementation was applied to every `GaugeStyle`, although the requested adjustment targeted the circular speedometer only. The failing case was `OBSIDIAN_SPORT` with `GaugeStyle.SEGMENTED`; the stacked-slot node filled the full content region and the gearbox child's semantics bounds were zero.
- **Verified cause:** A style-independent `SpeedHomeTile` custom layout replaced the established `Column` arrangement for circular, segmented, digital and minimalist gauges. This changed layout constraints for styles outside the requested scope.
- **Prevention:** Keep style-specific visual/layout changes inside a branch selected by the exact `GaugeStyle`. Preserve the previous implementation unchanged for every other style and test both the targeted path and the untouched legacy path.
- **Regression check:** `GaugeStyle.CIRCULAR` alone uses the measured centre-lane `SubcomposeLayout`. `SEGMENTED`, `DIGITAL` and `MINIMALIST` use the original `CockpitSectionHeader` + weighted `AdaptiveSpeedometer` + `GearSelectorStrip` `Column`; integration tests assert the legacy tags/order and absence of circular custom slots.
- **Status:** Validated in full PR Run #881 on exact head `5282e2b9739db46c0086b05b78e1715f9cf97c6e`: unit tests, Android Lint, Debug APK assembly, APK verification and artifact upload all passed.


## QL-013 — Anchor geometry assertions to the fixed layout owner, not nested semantics

- **Observed:** PR #137, CI run #879, head `1355bbc42372854a3fdf4cac9f4d93806c300298`. The non-circular integration assertion still received zero bounds after a test tag was placed on the shared `GearSelectorStrip` surface. The failing fixture used the component inside the dashboard's `LazyVerticalGrid`.
- **Verified cause:** The natural-height legacy gearbox has no fixed 32 dp wrapper, and the nested semantic bounds of its reusable surface/row were not a stable geometry reference in that grid fixture. Moving a test tag between nested semantic nodes did not make those bounds authoritative.
- **Prevention:** Put a geometry anchor on the layout node that actually owns the relevant fixed constraints. For naturally-sized reusable components, test their real bounds in a direct bounded component fixture; do not add layout-specific semantics to the shared component or infer an outer surface from a nested child.
- **Regression check:** The circular-only fixed 32 dp wrapper owns `dashboard_speed_gear_surface`; the shared `GearSelectorStrip` remains unchanged. A direct fixture checks actual header → gauge → natural-height gear bounds for all three non-circular styles across all four themes. Full suite passed in Run #881.
- **Status:** Corrected and validated in Run #881.

## QL-014 — Derive expected pixel geometry from the active Compose density

- **Observed:** During the #879 root-cause review, the narrow test fixture was found to supply `LocalCockpitMetrics` directly without using `CockpitPageViewport`, while its expected pixel geometry was calculated using `compactLayoutScale`.
- **Verified cause:** `CockpitViewportMetrics.compactLayoutScale` is a scale value; it does not itself change `LocalDensity`. Only `CockpitPageViewport` installs a route density. A direct component fixture therefore continues to measure dp with host density.
- **Prevention:** Calculate dp-to-pixel expectations from the density actually active in the fixture. Use route density only when the fixture composes the production viewport provider; do not infer an applied density transformation from metrics alone.
- **Regression check:** The direct narrow-tile test uses host density for the 32 dp gearbox slot and 5 dp card inset, while page-level tests derive route density from the actual viewport. Both paths passed in Run #881.
- **Status:** Corrected and validated in Run #881.


## Adding a lesson

Use this compact structure:

1. **Observed:** exact failing test/diagnostic, relevant run and head SHA.
2. **Verified cause:** evidence from source, report or log; distinguish facts from hypotheses.
3. **Prevention:** an actionable rule that can be applied beyond the original feature.
4. **Regression check:** test/check that protects the correction.
5. **Status:** pending, validated by an exact passing run, or superseded.

Do not remove older lessons merely because the original component later changes. Update a status or add a superseding note while retaining the history.
