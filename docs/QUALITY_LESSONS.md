# Quick Cockpit — Project-wide Quality Lessons

This is an append-only prevention log for verified failures that reveal a reusable engineering or testing rule. Lessons are project-wide: a failure discovered in the dashboard may prevent a mistake in settings, media, vehicle data, diagnostics or any later feature.

Before starting a task, scan the rules relevant to its dependency graph. Add a new entry only when the failure has a verified cause and a transferable prevention rule. Do not paste full logs, speculate about causes, or record secrets.

## QL-001 — Keep enum mappings exhaustive in test code

- **Observed:** PR #137, CI run #860, head `17e5e098ba06478aaf3dda4120dca6a94d30d5fe`. Test compilation failed at `DashboardThemeIntegrationTest.kt`: the `when (palette)` expression mapped the four active display themes but omitted other members of `ThemePalette`.
- **Verified cause:** Kotlin requires an exhaustive `when` when it is used as an expression; the enum still contains legacy/compatibility values in addition to the four active selectable themes.
- **Prevention:** Whenever test code maps an enum to a fixture/configuration, either cover every enum member or provide an intentional `else` fallback. Do not assume the values in a test iteration list are the entire enum.
- **Regression check:** The explicit fallback allowed compilation and execution of the full tests in Runs #864 and #865. The overall suite still had a separate geometry failure.
- **Status:** Compile failure corrected and regression verified; overall PR validation remains pending.

## QL-002 — Test constrained Compose components at the correct scope

- **Observed:** PR #137, CI run #864, test `narrowSpeedTileFallsBackToStackedGaugeWithoutHeaderCollision`, head `7c0beed1865ff1f5c919111044ac5778c22334e8`. A 360×300 dp full-dashboard fixture did not expose the expected stacked-gauge region as displayed.
- **Verified cause:** The test was intended to verify one tile's fallback geometry but constrained the entire dashboard and then asserted an internal tile implementation state. The dashboard's parent grid/viewport allocation is part of the result, so this fixture did not reliably guarantee that the target tile region was composed and visible.
- **Prevention:** When testing a local component's sizing/fallback algorithm, host the actual component directly in an explicitly bounded Compose fixture with enough height to render its content. Keep a separate page-level test for integration with the real dashboard, alert banner and remaining viewport; do not use an artificially tiny whole-screen host to infer local component behavior.
- **Regression check:** Replaced the full-dashboard fixture with a direct `SpeedHomeTile` fixture at 150×180 dp and explicit bounds/overlap assertions. `narrowSpeedTileUsesStackedGaugeWithoutHeaderOverlap` passed in Run #865.
- **Status:** Corrective test passed in Run #865.

## QL-003 — Measure subcomposed geometry anchors with fixed constraints

- **Observed:** PR #137, CI runs #864–#870. Runs #864–#866 returned zero bounds for the gearbox tag with a minimum-only slot. Run #867 confirmed a fixed 32 dp slot in Midnight Luxury but exposed a host-versus-route density expectation error. Runs #868–#869 showed that child/wrapper semantics bounds remained zero in Obsidian Sport. Run #870 confirmed that a geometry assertion derived from the parent content bounds is the appropriate replacement, but a visibility assertion on the child Row was also unreliable in the all-theme Obsidian fixture.
- **Verified cause:** The manually measured `SubcomposeLayout` needs an explicitly constrained gearbox placeable; minimum-only sizing did not provide a reliable height. A fixed 32 dp slot is now used. Separately, semantics bounds/visibility for nested content inside that manually measured subcomposition are not a reliable cross-theme geometry oracle, even when the fixed slot itself is measured and placed.
- **Prevention:** Measure sibling-placement anchors with finite fixed constraints. For geometry assertions inside a manual `SubcomposeLayout`, derive the known anchor top from the measured content region and fixed slot height, then validate the visible gauge against that boundary. In cross-theme fixtures, assert that the nested gear row exists rather than requiring semantics bounds to prove visibility; keep an independent fixture that verifies the gear row is displayed and has usable bounds.
- **Regression check:** Cross-theme tests derive the fixed gearbox top as `content.bottom - expectedSpeedGearSurfaceHeightPx(content.height)`, using the same route-density conversion as `CockpitPageViewport`; overlay mode verifies gauge bottom and centre against that boundary, while stacked mode verifies no overlap. The alert-banner dashboard test independently verifies the gear row is displayed and contained within the fixed slot.
- **Status:** Fixed-size production measurement and semantics-independent geometry checks are in place; revised assertions await CI validation.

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
- **Regression check:** The old tag is removed from both production and test sources. The affected alert-banner test now derives the gearbox boundary from `dashboard_speed_content_region` plus the fixed 32 dp slot height; the cross-theme test uses the same geometry contract.
- **Status:** Consumer updates are prepared; validation is pending on the corrective PR head.

## Adding a lesson

Use this compact structure:

1. **Observed:** exact failing test/diagnostic, relevant run and head SHA.
2. **Verified cause:** evidence from source, report or log; distinguish facts from hypotheses.
3. **Prevention:** an actionable rule that can be applied beyond the original feature.
4. **Regression check:** test/check that protects the correction.
5. **Status:** pending, validated by an exact passing run, or superseded.

Do not remove older lessons merely because the original component later changes. Update a status or add a superseding note while retaining the history.
