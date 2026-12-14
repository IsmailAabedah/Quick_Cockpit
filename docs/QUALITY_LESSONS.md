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

## QL-003 — Give subcomposed geometry anchors an explicit measured size and stable bounds

- **Observed:** PR #137, CI runs #864–#868. Runs #864–#866 returned zero bounds for `dashboard_speed_gear_surface`, with the gauge reaching the card bottom. Run #867 showed the fixed-size slot had real bounds in Midnight Luxury, but its test expectation used the host density rather than the page's scaled density. Run #868 confirmed the density-aware expected value, but the tag on the inner `GearSelectorStrip` root still returned zero bounds in Obsidian Sport.
- **Verified cause:** A minimum-only modifier did not provide a reliable anchor in the manually measured `SubcomposeLayout`. Fixed constraints corrected the slot's measured height and positioning. The remaining #868 failure shows that the semantics bounds on the themed inner component root are not a stable test anchor in every profile, even when the containing subcompose slot itself is measured.
- **Prevention:** When a subcomposed child controls sibling placement, measure its slot with fixed finite constraints and put the geometry/test anchor on a dedicated wrapper that fills the measured slot. Do not depend on semantics bounds attached to a nested themed component root.
- **Regression check:** The speed tile now tags a dedicated outer `Box` measured at the fixed 32 dp slot size; `GearSelectorStrip` fills that box. The all-theme and narrow-tile tests also convert dp to px using the nested `CockpitPageViewport` density when present, then assert a nonzero surface and gauge alignment.
- **Status:** Fixed constraints and route-density expectation are in place; stable wrapper-bound correction awaits CI validation.

## QL-004 — Respect PR workflow concurrency; never push while its CI is active

- **Observed:** PR #137 generated workflow attempts #860–#865, including cancelled and queued runs, while successive commits and PR state/metadata operations were being issued. The repository workflow uses the same concurrency group for that PR with `cancel-in-progress: true`.
- **Verified cause:** Publishing a newer PR update while an earlier run was queued or active caused overlapping workflow events in the same concurrency group; some earlier runs were cancelled or delayed. Closing/reopening and metadata changes added avoidable workflow events rather than safely reusing the existing run.
- **Prevention:** Complete the implementation, tests and documentation as one batch; publish one cohesive commit and open/update the PR once. Keep the branch unchanged until CI is terminal. If it fails, inspect logs and reports, collect all verified fixes, then publish one corrective commit. Do not close/reopen or make dummy/metadata-only updates to trigger CI. For a confirmed transient runner problem with no code change required, use the supported rerun operation only after the original run is terminal.
- **Regression check:** Follow `WORKING_RULES.md` and `CI_AND_MERGE_POLICY.md`; record run IDs and exact head SHAs in each change record. PR #137 remains the originating example; the corrected workflow is adopted for subsequent tasks.
- **Status:** Process rule documented; applies immediately to all future project work.

## Adding a lesson

Use this compact structure:

1. **Observed:** exact failing test/diagnostic, relevant run and head SHA.
2. **Verified cause:** evidence from source, report or log; distinguish facts from hypotheses.
3. **Prevention:** an actionable rule that can be applied beyond the original feature.
4. **Regression check:** test/check that protects the correction.
5. **Status:** pending, validated by an exact passing run, or superseded.

Do not remove older lessons merely because the original component later changes. Update a status or add a superseding note while retaining the history.
