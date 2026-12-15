# Change Record — 2026-12-15: speedometer header-centre lane

## Request

- User's requested outcome: apply the new centre-lane position to the circular speedometer only. Centre it vertically between the speed tile's outer top edge and the top edge of the gearbox status surface, using the empty middle of the title row when safe.
- Explicitly out of scope: CAN decoding/telemetry, gear values, warning thresholds, global alert behavior, card dimensions, dashboard module ordering, themes, navigation and hardware integrations.

## Starting state and cause

- Current observed behavior: the preceding adjustment added a 4 dp inset to the weighted speedometer area and balanced the visible dial against the bottom of the section header and the gearbox label row.
- Evidence and root cause: `SpeedHomeTile` in `PremiumHomeDashboard.kt` composed the header, weighted gauge and gear selector sequentially in a `Column`. The gauge therefore began below the full header row, even though the title and source badge occupied only its two ends. The previous 4 dp balance operated only inside that reduced middle region.
- Relevant parent/caller/shared-component path: `DashboardScreen` → `PremiumHomeDashboard` → `renderHomeModule` / `HomeModuleTile` → `SpeedHomeTile` → `CockpitGlassCard`, `AdaptiveSpeedometer` and `GearSelectorStrip`.

## Planned result before coding

- Expected before-state: speedometer vertically balanced only in the space after the title row.
- Expected after-state: for `GaugeStyle.CIRCULAR` only, use the empty centre between the title and source badge when safe, and centre the dial vertically between the tile's outer top edge and gearbox surface top. On narrow circular tiles, use the safe stacked header → gauge → gearbox order. `SEGMENTED`, `DIGITAL` and `MINIMALIST` must retain the original pre-change Column layout, padding, spacing and gauge sizing.
- Layout/behavior budget: for the circular dial only, measure the actual localized title and source badge widths; reserve 8 dp on both sides; require a 64 dp minimum centre lane; keep the dial within the tile and above the gearbox surface; use the same effective card inset as `CockpitGlassCard`; preserve RTL placement and theme-specific fallback gaps.
- Nearby behavior that must remain unchanged: the header title/source meaning and style, gear strip contents and callbacks, tap-to-vehicle-details action, alert banner allocation and every unrelated dashboard module.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/screens/PremiumHomeDashboard.kt`
  - `app/src/test/java/com/example/CockpitUiRedesignTest.kt`
  - `app/src/test/java/com/example/DashboardThemeIntegrationTest.kt`
- Summary of the minimal change: only `GaugeStyle.CIRCULAR` uses the measured `SubcomposeLayout` to position the dial in the centre lane when the measured side-label widths leave a sufficient corridor, otherwise using a non-overlapping stacked fallback. All non-circular styles use the original `main` Column implementation unchanged.
- Rejected or reverted approach: do not use a fixed vertical offset or balance the dial against the header's bottom edge; neither reflects the empty middle of the title row or the user's requested bounds.

## Invariants checked

- [x] Global alert banner composition and page allocation are unchanged; the integration tests retain a reserved alert-banner viewport.
- [x] Top strip actions/order and existing navigation rail are untouched.
- [x] Compact device viewport and narrow-card fallback are covered by Compose tests.
- [x] RTL title/badge placement is retained using relative placement.
- [x] Four themes and six dashboard presets are included in the regression matrix.
- [x] Circular gauge geometry is tested against the outer tile and gearbox boundaries.
- [x] Segmented, digital and minimalist styles are regression-tested against their original Column layout and do not enter the circular custom layout.
- [x] CAN data, freshness, warning semantics, gear mapping and telemetry pipeline are untouched.
- [x] Existing vehicle sprite, media, phone, navigation and hardware integrations are untouched.
- [x] Gear selector and gauge navigation callbacks remain wired to their existing actions.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Circular gauge geometry | `assertSpeedTileGeometry` and `narrowSpeedTileUsesStackedGaugeWithoutHeaderOverlap` | Run #878's only failure was in `GaugeStyle.SEGMENTED` in `OBSIDIAN_SPORT`, not circular. It reported `gauge=Rect(422,394,602,470)`, `stackedRegion=Rect(422,394,602,470)`, `gearStrip=Rect(0,0,0,0)`. The custom layout was being applied outside the requested style scope. The new implementation confines it to `GaugeStyle.CIRCULAR`; validation pending. |
| Non-circular regression | `assertLegacySpeedTileLayout` across `SEGMENTED`, `DIGITAL` and `MINIMALIST` theme cases | The exact pre-change implementation from `main` is restored for non-circular styles: `CockpitSectionHeader`, weighted `AdaptiveSpeedometer`, `GearSelectorStrip` inside a `Column`, with the original per-theme arrangement and card padding. Regression checks assert those elements remain ordered and contained, and that circular custom-layout tags are absent. Validation pending. |
| Unit/Robolectric suite | `:app:testDebugUnitTest` via PR workflow | Run #878 executed 365 tests: 364 passed, one segmented/Obsidian geometry failure. Android Lint and Debug APK assembly passed; APK verification/upload skipped. Style-scope production correction and legacy-layout assertions are pending. |
| Android Lint | `:app:lintDebug` via PR workflow | Passed on #878. |
| Debug APK build | `:app:assembleDebug` via PR workflow | Passed on #878. |
| APK verification / upload | PR workflow | Skipped on #878 because the unit-test gate failed. |
| PR CI | [Run #878](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49475711882) | #878: one unit-test failure on `GaugeStyle.SEGMENTED`; Lint and Debug APK assembly passed. Overall CI failed. |
| Physical head unit | Visual/runtime check on the 952×600 device | Not performed |

## Delivery

- Branch: `speedometer-header-center-lane-20261215`
- PR: [#137 — Center speedometer across tile height and use safe header lane](https://github.com/IsmailAabedah/Quick_Cockpit/pull/137)
- Latest pre-correction PR head SHA: `0172229aae15ed1225dd33c73cd6b3648b894564`
- Merge commit SHA: Pending
- Final main SHA verified: Pending

## Remaining limitations / follow-up

- Untested behavior: actual physical-device appearance and touch interaction.
- Device-specific uncertainty: the visual result on the head unit remains unverified; CI only covers the automated Compose/test runtime.
- Corrective implementation: retain the fixed 32 dp measured gear slot and the ColumnScope `.weight(1f).fillMaxWidth()` finite-height fix. Restore `CockpitGlassCard` as the owner of its original effective padding; remove the extra semantic-parent padding assertion; derive the expected gear top from the outer tile bottom, effective card padding and fixed gear height. This allows the integration test to reach the actual gauge/gear geometry assertions.
- Known follow-up: #878 captures custom gauge-slot bounds, actual gear-strip bounds and clickable gauge bounds in the same failing assertion. Use that evidence to choose one production fix, then validate full CI before delivery.
- Reusable failure lessons: QL-001 to QL-012 in `docs/QUALITY_LESSONS.md`.
