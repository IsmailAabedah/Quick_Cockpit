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

## QL-003 — Give subcomposed geometry anchors a bounded, explicitly padded viewport

- **Observed:** PR #137, CI runs #864–#874. Runs #864–#866 returned zero bounds for the gearbox tag with a minimum-only slot. Runs #867–#870 exposed density and unstable nested semantics assertions. Runs #871–#872 showed the gauge reaching the card/content bottom when the custom layout was not bounded correctly. Run #874 compiled and ran 365 tests; 364 passed, and the sole failure was the new lower-padding assertion: the tagged content viewport had a 7 px top inset but a 0 px bottom inset. That failure occurred before the test reached its gauge-to-gear geometry assertions.
- **Verified cause:** The custom `SubcomposeLayout` derives the gear top and gauge position from its own measured content rectangle. Keeping the card padding only on the ancestor did not make the lower padding part of this geometry-critical rectangle in the compact Obsidian fixture. The #874 report does not prove that gauge alignment itself failed; it proves the tagged measured rectangle omitted the bottom inset.
- **Prevention:** Put geometry-critical padding on the measured viewport whose bounds are used by custom layout calculations. Set the outer card padding to zero for that component, apply the same computed padding directly to the measured viewport, and attach the geometry tag after the padding. Keep a separate assertion for the actual gauge/gear boundary; do not infer a gauge failure from a padding assertion that stopped earlier execution.
- **Regression check:** The speed card now passes `contentPadding = 0.dp` to the outer card and applies `effectiveContentPadding` to the weighted `dashboard_speed_content_region`. Cross-theme and narrow-tile tests require positive top and bottom insets, then check the gauge against the fixed 32 dp gearbox boundary and centre it when overlay mode is selected.
- **Status:** Structural padding correction prepared from the exact #874 bounds; #875 full CI validation is pending.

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
- **Status:** The stale lookup was removed and did not recur in Run #871; final full-suite validation is still pending.

## QL-006 — A Column child that must fill remaining height needs weight

- **Observed:** PR #137, CI run #872. In `DashboardThemeIntegrationTest.navigationTripTextAndMetricsStayInsideTheirCardsWithGlobalAlertAcrossThemes`, the gauge extended to the bottom of the speed tile although the code reserved a 32 dp gear slot.
- **Verified cause:** The `SubcomposeLayout` was the direct content child of `CockpitGlassCard`'s `Column`, with `fillMaxSize()` but no `weight`. Column measures non-weighted children with unbounded main-axis constraints; fillMaxSize does not make that child consume the remaining finite card height/padding.
- **Prevention:** In a `ColumnScope`, use `Modifier.weight(1f)` for a content region intended to consume the remaining height. Use `fillMaxWidth()` for the cross-axis dimension. Verify the resulting child bounds remain inset within its padded parent.
- **Regression check:** The dashboard theme test asserts positive top and bottom card insets around `dashboard_speed_content_region` across all profiles; the narrow-tile test repeats the inset check.
- **Status:** The ColumnScope weight call compiled in Run #874 after the invalid import was removed. Run #874 then showed that the tagged measured region still lacked its lower inset; the viewport-local padding correction is now included under QL-003/QL-008. Runtime geometry validation remains pending.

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

## Adding a lesson

Use this compact structure:

1. **Observed:** exact failing test/diagnostic, relevant run and head SHA.
2. **Verified cause:** evidence from source, report or log; distinguish facts from hypotheses.
3. **Prevention:** an actionable rule that can be applied beyond the original feature.
4. **Regression check:** test/check that protects the correction.
5. **Status:** pending, validated by an exact passing run, or superseded.

Do not remove older lessons merely because the original component later changes. Update a status or add a superseding note while retaining the history.
