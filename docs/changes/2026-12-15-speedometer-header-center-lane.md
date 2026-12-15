# Change Record — 2026-12-15: circular speedometer centre-lane layout

## Request

- Apply the new centre-lane positioning to `GaugeStyle.CIRCULAR` only.
- Centre the circular dial vertically between the speed tile's outer top edge and the top edge of the gearbox status surface.
- Use the empty horizontal centre of the header only when measured title and source badge widths leave a safe corridor; otherwise use the stacked title → circular dial → gearbox fallback.
- Keep `SEGMENTED`, `DIGITAL` and `MINIMALIST` on their original Column layout, spacing, padding and gauge sizing.

## Root-cause review

- Original constraint: the previous circular dial occupied the weighted region below the entire title row, even though the title and source badge used only its two ends. A 4 dp inset could not place the dial in the empty middle lane or balance it against the outer tile/gearbox boundaries.
- Measurement contract: the circular path uses a weighted `SubcomposeLayout`, measures the localized title and badge, and reserves a fixed 32 dp gearbox wrapper. The visible gauge is laid out between the card's outer top edge and that wrapper's top edge.
- Non-circular scope: the three non-circular renderers remain in the original `CockpitSectionHeader` → weighted `AdaptiveSpeedometer` → natural-height `GearSelectorStrip` Column. The existing per-theme spacing and padding are unchanged.
- Test root causes found during review:
  - Nested semantics bounds from the natural-height gear row/shared surface were not a reliable geometry anchor inside the dashboard `LazyVerticalGrid`. A tag on the shared component did not fix this (#879). The fixed circular wrapper is now the geometry anchor; legacy gear ordering is checked in a direct bounded component fixture.
  - The narrow direct-tile fixture supplied `LocalCockpitMetrics` but did not use `CockpitPageViewport`; therefore it retained host density. Its expected pixel geometry must not apply route scaling unless the viewport provider installs that density.
- Relevant call path: `DashboardScreen` → `PremiumHomeDashboard` → `HomeModuleTile` → `SpeedHomeTile` → `CockpitGlassCard`, `AdaptiveSpeedometer`, `GearSelectorStrip`.

## Implementation

- Production change is confined to the circular branch in `app/src/main/java/com/example/ui/screens/PremiumHomeDashboard.kt`.
- The fixed gearbox wrapper in that branch owns the `dashboard_speed_gear_surface` test anchor. The reusable `GearSelectorStrip` component itself remains unchanged.
- `SEGMENTED`, `DIGITAL` and `MINIMALIST` retain their original Column composition and are covered by direct bounded layout tests across all four themes.
- No CAN decoding, telemetry freshness, gear values/mapping, warnings, alerts, media, navigation, hardware integration, card dimensions or dashboard ordering were changed.

## Validation actually completed

| Check | Exact workflow / test | Result |
|---|---|---|
| Previous failure diagnosis | PR #137, Run #879, head `1355bbc42372854a3fdf4cac9f4d93806c300298` | Failed only at the legacy test's zero-bounds gearbox semantics anchor. Android Lint and APK assembly passed; APK verification/upload were skipped. |
| Circular center-lane and stacked fallback | `assertSpeedTileGeometry`, `narrowSpeedTileUsesStackedGaugeWithoutHeaderOverlap` | Passed in Run #881. The tests measure the fixed 32 dp gearbox wrapper, gauge slot/child, tile, title and badge. |
| Non-circular regressions | `nonCircularGaugeStylesKeepTheOriginalHeaderGaugeAndGearOrder` | Passed in Run #881 for SEGMENTED, DIGITAL and MINIMALIST across all four theme palettes. The test checks header → gauge → gear bounds and confirms the circular custom viewport is absent. |
| Dashboard theme integration | Four themes and six dashboard presets, with global alert space reserved | Passed in Run #881. |
| Unit/Robolectric suite | `:app:testDebugUnitTest` | Passed in Run #881. |
| Android Lint | `:app:lintDebug` | Passed in Run #881. |
| Debug APK assembly | `:app:assembleDebug` | Passed in Run #881. |
| APK verification | Workflow APK verification step | Passed in Run #881. |
| APK artifact | `quick-cockpit-debug-apk` | Uploaded successfully in Run #881. |
| Full PR CI | [Run #881](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49495355725) | All required steps passed on exact implementation head `5282e2b9739db46c0086b05b78e1715f9cf97c6e`. |
| Physical head unit | Actual 952×600 device appearance/touch behavior | Not performed; automated CI does not establish physical-device rendering. |

## Delivery

- Branch: `speedometer-header-center-lane-20261215`
- PR: [#137 — Center speedometer across tile height and use safe header lane](https://github.com/IsmailAabedah/Quick_Cockpit/pull/137)
- Implementation head validated by Run #881: `5282e2b9739db46c0086b05b78e1715f9cf97c6e`
- PR remains open and unmerged. No merge was performed.
- Merge commit SHA: Pending.
- Final main SHA verified: Pending.

## Reusable lessons

- QL-003, QL-006 and QL-009: give the measured Compose region finite constraints and compare geometry to the actual outer references.
- QL-012: apply a visual/layout change only to the exact requested gauge style.
- QL-013: anchor geometry tests to the fixed layout owner, not nested semantics from a reusable child.
- QL-014: use the active Compose density when converting expected dp geometry to pixels.

## Remaining limitation

- Physical head-unit rendering and touch behavior remain unverified. Confirm the dial's actual appearance on the 952×600 head unit before treating physical visual acceptance as complete.
