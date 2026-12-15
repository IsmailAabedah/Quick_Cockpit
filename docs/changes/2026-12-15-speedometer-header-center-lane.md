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
| Focused test | `speedGaugeOverlayWidthUsesTheWidestMeasuredHeaderSide`; `narrowSpeedTileUsesStackedGaugeWithoutHeaderOverlap`; cross-theme gauge/gear geometry | #872 is the last run that reached the actual gauge geometry assertion. It failed in Obsidian Sport with gauge bounds `Rect(422,394,602,470)`, while the expected gear top was `427.76`; at that head the custom layout was still an unweighted Column child. #874 and #875 ran 365 tests and each stopped at the subsequently-added parent-padding assertion (`topInset=7`, `bottomInset=0`) before gauge geometry was evaluated. That assertion has been removed. #876 will validate the weighted layout against the outer tile/card-padding/gear-height reference points. |
| Unit/Robolectric suite | `:app:testDebugUnitTest` via PR workflow | #860: enum exhaustiveness compile failure, corrected. #861–#863: cancelled/queued by repeated PR events. #864: two geometry/fixture failures. #865: narrow fallback passed; gearbox anchor bounds failed. #866: fixed slot still had a zero-height measurement. #867: density expectation mismatch. #868–#869: nested semantics bounds were zero in Obsidian Sport. #870: two stale semantics assertions (removed tag lookup and child display); fixed. #871: one Obsidian geometry failure. #872: one actual gauge overflow at the tile bottom. #873: invalid top-level `weight` import stopped compilation before tests. #874: 365 tests, 364 passed; one newly-added parent-padding assertion failed before gauge geometry. #875: same parent-padding assertion failed; gauge geometry again did not execute. The invalid import and speculative padding relocation are now removed; the gauge-to-gear assertion uses outer card geometry. |
| Android Lint | `:app:lintDebug` via PR workflow | Passed on #874 and #875. #873 failed due the Kotlin import compile error. |
| Debug APK build | `:app:assembleDebug` via PR workflow | Passed on #874 and #875. #873 failed due the Kotlin import compile error. |
| APK verification / upload | PR workflow | Skipped on #860–#875 because the unit-test gate failed; no successful APK artifact is claimed. |
| PR CI | [Run #860](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49405251606), [Run #864](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49406172087), [Run #865](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49408569390), [Run #866](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49411410883), [Run #867](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49414596091), [Run #868](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49415679601), [Run #869](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49416718126), [Run #870](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49418007379), [Run #871](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49419029711), [Run #872](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49420052393), [Run #873](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49422209682), [Run #874](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49422711932), [Run #875](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49424661238) | #875: unit test task failed on the padding semantics assertion; Android Lint and Debug APK assembly passed; APK verification/upload skipped. Overall CI failed. |
| Physical head unit | Visual/runtime check on the 952×600 device | Not performed |

## Delivery

- Branch: `speedometer-header-center-lane-20261215`
- PR: [#137 — Center speedometer across tile height and use safe header lane](https://github.com/IsmailAabedah/Quick_Cockpit/pull/137)
- Latest pre-correction PR head SHA: `fb8467ad293775648921a6fec1dcc68c35518d68`
- Merge commit SHA: Pending
- Final main SHA verified: Pending

## Remaining limitations / follow-up

- Untested behavior: actual physical-device appearance and touch interaction.
- Device-specific uncertainty: the visual result on the head unit remains unverified; CI only covers the automated Compose/test runtime.
- Corrective implementation: retain the fixed 32 dp measured gear slot and the ColumnScope `.weight(1f).fillMaxWidth()` finite-height fix. Restore `CockpitGlassCard` as the owner of its original effective padding; remove the extra semantic-parent padding assertion; derive the expected gear top from the outer tile bottom, effective card padding and fixed gear height. This allows the integration test to reach the actual gauge/gear geometry assertions.
- Known follow-up: validate the actual gauge-to-gear geometry on #876, then update the record with final passing CI and merge SHAs before delivery.
- Reusable failure lessons: QL-001 to QL-009 in `docs/QUALITY_LESSONS.md`.
