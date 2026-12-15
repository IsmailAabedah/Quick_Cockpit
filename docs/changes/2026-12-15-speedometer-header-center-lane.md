# Change Record — 2026-12-15: speedometer header-centre lane

## Request

- User's requested outcome: centre the dashboard speedometer vertically between the speed tile's outer top edge and the top edge of the gearbox status surface, using the empty middle of the title row when it is safe.
- Explicitly out of scope: CAN decoding/telemetry, gear values, warning thresholds, global alert behavior, card dimensions, dashboard module ordering, themes, navigation and hardware integrations.

## Starting state and cause

- Current observed behavior: the preceding adjustment added a 4 dp inset to the weighted speedometer area and balanced the visible dial against the bottom of the section header and the gearbox label row.
- Evidence and root cause: `SpeedHomeTile` in `PremiumHomeDashboard.kt` composed the header, weighted gauge and gear selector sequentially in a `Column`. The gauge therefore began below the full header row, even though the title and source badge occupied only its two ends. The previous 4 dp balance operated only inside that reduced middle region.
- Relevant parent/caller/shared-component path: `DashboardScreen` → `PremiumHomeDashboard` → `renderHomeModule` / `HomeModuleTile` → `SpeedHomeTile` → `CockpitGlassCard`, `AdaptiveSpeedometer` and `GearSelectorStrip`.

## Planned result before coding

- Expected before-state: speedometer vertically balanced only in the space after the title row.
- Expected after-state: in normal-width tiles, the measured gauge lane uses the empty centre between the title and source badge; the gauge's vertical bounds extend from the tile's outer top edge to the measured top of the gearbox surface. On narrow tiles, use the safe stacked header → gauge → gearbox order.
- Layout/behavior budget: measure the actual localized title and source badge widths; reserve 8 dp on both sides; require a 64 dp minimum centre lane (92 dp for the segmented renderer); keep the gauge within the tile and above the gearbox surface; use the same effective card inset as `CockpitGlassCard`; preserve RTL placement and theme-specific fallback gaps.
- Nearby behavior that must remain unchanged: the header title/source meaning and style, gear strip contents and callbacks, tap-to-vehicle-details action, alert banner allocation and every unrelated dashboard module.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/screens/PremiumHomeDashboard.kt`
  - `app/src/test/java/com/example/CockpitUiRedesignTest.kt`
  - `app/src/test/java/com/example/DashboardThemeIntegrationTest.kt`
- Summary of the minimal change: use a measured `SubcomposeLayout` for the speed tile; position the gauge in the centre lane only when the measured side-label widths leave a sufficient corridor; otherwise retain a non-overlapping stacked arrangement. The vertical reference points are the outer tile top and gearbox surface top.
- Rejected or reverted approach: do not use a fixed vertical offset or balance the dial against the header's bottom edge; neither reflects the empty middle of the title row or the user's requested bounds.

## Invariants checked

- [x] Global alert banner composition and page allocation are unchanged; the integration tests retain a reserved alert-banner viewport.
- [x] Top strip actions/order and existing navigation rail are untouched.
- [x] Compact device viewport and narrow-card fallback are covered by Compose tests.
- [x] RTL title/badge placement is retained using relative placement.
- [x] Four themes and six dashboard presets are included in the geometry regression matrix.
- [x] All four gauge renderers are exercised; segmented mode uses a larger safe minimum lane.
- [x] CAN data, freshness, warning semantics, gear mapping and telemetry pipeline are untouched.
- [x] Existing vehicle sprite, media, phone, navigation and hardware integrations are untouched.
- [x] Gear selector and gauge navigation callbacks remain wired to their existing actions.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | `speedGaugeOverlayWidthUsesTheWidestMeasuredHeaderSide`; `narrowSpeedTileUsesStackedGaugeWithoutHeaderOverlap`; cross-theme gauge/gear geometry | #877 compiled and ran 365 tests; 364 passed, one failed in Obsidian Sport/Luxury Cockpit. The selected gauge bounds were `Rect(422,394,602,470)`, while the expected gear top was `421.16`. This is the first run after removing the parent-padding assertion to reach the gauge geometry check. The failure message did not yet include the custom slot bounds or actual gear-strip bounds, so it does not identify whether the offset originates in the custom parent placement or the child gauge node. #878 adds those exact measurements to the same failing assertion; no production change is made until they are available. |
| Unit/Robolectric suite | `:app:testDebugUnitTest` via PR workflow | #876 failed test-source compilation from one stale `expectedSpeedGearSurfaceHeightPx(content.height)` call; corrected. #877 compiled and ran 365 tests: 364 passed, one Obsidian Sport geometry failure with gauge bounds `Rect(422,394,602,470)`; narrow fallback passed. |
| Android Lint | `:app:lintDebug` via PR workflow | Passed on #876 and #877. |
| Debug APK build | `:app:assembleDebug` via PR workflow | Passed on #876 and #877. |
| APK verification / upload | PR workflow | Skipped on #876–#877 because the unit-test gate failed. |
| PR CI | [Run #876](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49473063024), [Run #877](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49473922347) | #877: 365 tests, one Obsidian Sport gauge geometry failure; Lint and Debug APK assembly passed; APK verification/upload skipped. Overall CI failed. |
| Physical head unit | Visual/runtime check on the 952×600 device | Not performed |

## Delivery

- Branch: `speedometer-header-center-lane-20261215`
- PR: [#137 — Center speedometer across tile height and use safe header lane](https://github.com/IsmailAabedah/Quick_Cockpit/pull/137)
- Latest pre-correction PR head SHA: `e431bb2e02232b72c20474766204cebe13a353aa`
- Merge commit SHA: Pending
- Final main SHA verified: Pending

## Remaining limitations / follow-up

- Untested behavior: actual physical-device appearance and touch interaction.
- Device-specific uncertainty: the visual result on the head unit remains unverified; CI only covers the automated Compose/test runtime.
- Corrective implementation: retain the fixed 32 dp measured gear slot and the ColumnScope `.weight(1f).fillMaxWidth()` finite-height fix. Restore `CockpitGlassCard` as the owner of its original effective padding; remove the extra semantic-parent padding assertion; derive the expected gear top from the outer tile bottom, effective card padding and fixed gear height. This allows the integration test to reach the actual gauge/gear geometry assertions.
- Known follow-up: #878 captures custom gauge-slot bounds, actual gear-strip bounds and clickable gauge bounds in the same failing assertion. Use that evidence to choose one production fix, then validate full CI before delivery.
- Reusable failure lessons: QL-001 to QL-011 in `docs/QUALITY_LESSONS.md`.
