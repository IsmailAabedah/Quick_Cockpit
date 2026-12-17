# Change Record — 2026-12-18: circular speedometer uses the header centre lane

## Request

- Enlarge the circular speedometer by reclaiming the unused centre of its header row.
- Start the circular measurement region at the **top of the header row inside the card's content padding** and end it at the measured top of the gearbox status surface.
- Measure the title and source badge independently; the circle must not collide with either side item.
- Account for the true card constraints, including compact sizing and the global alert banner's reduced viewport.
- Keep non-circular gauge styles on their existing layout.

## Starting behavior and root cause

- On `main` at `fcbd583fcfb69270e78c51b725595252c8662c29`, `SpeedHomeTile` composed the header, a weighted `AdaptiveSpeedometer` and `GearSelectorStrip` in one `Column`. The gauge could only use the vertical region below the complete header.
- The header title and source badge occupy opposing horizontal sides, leaving a middle lane unused by text. That space was not represented in the old Column constraints.
- The previous PR #137 was not reused as-is. Its centre mode extended the dial region to the outer card top (negative content offset); the refined request starts at the header-row top **inside** the card's content padding.
- Relevant path: `DashboardScreen` → `PremiumHomeDashboard` → `HomeModuleTile` → `SpeedHomeTile` → `CockpitGlassCard`, `AdaptiveSpeedometer` and `GearSelectorStrip`.

## Planned result

- Circular mode only: a weighted `SubcomposeLayout` measures the actual localized title and badge; its centred dial lane subtracts the wider measured header item on both sides plus 8 dp clearance.
- Overlay mode: the gauge region starts at y=0 of the measured content region and ends at the fixed gearbox wrapper's top. Its visible circular canvas remains inside those bounds and outside both measured label rectangles.
- Narrow mode: when the measured centre lane is less than 64 dp, use the stacked title → dial → gearbox composition.
- Compression: reserve space for the header and gearbox from the real weighted height. The gearbox slot is normally 32 dp and can contract to 24 dp only when necessary; the gauge uses the remainder without negative offsets.
- Non-circular modes retain the original Column, per-profile spacing/padding, gauge style and touch-feedback callback.

## Implementation

- `app/src/main/java/com/example/ui/screens/PremiumHomeDashboard.kt`: adds the circular-only measured layout and independent title/source-badge composables; starts the centre-lane viewport at the content/header top (not the card top); uses measured widths and symmetric clearance; adds a stacked fallback; retains `touchFeedbackClickable` and the existing Vehicle Details route; leaves the non-circular Column path unchanged.
- `app/src/test/java/com/example/CockpitUiRedesignTest.kt`: replaces the old header-bottom balancing check in the banner-visible full-dashboard test with assertions for content-top → gear-top centering and visible-circle clearance from both measured header items.
- `app/src/test/java/com/example/SpeedHomeTileLayoutTest.kt`: adds coverage for four visual profiles × three languages, narrow fallback, compressed height, all three non-circular styles, and the pure safe-lane width policy.
- `docs/PROJECT_MAP.md` and `docs/LESSONS_LEARNED.md`: record the coordinate contract, fallbacks and measured-layout lessons.

## Invariants checked

- [x] Global alert banner remains in its original layout position and continues to consume real viewport height.
- [x] Circular style alone uses the custom measured layout.
- [x] Non-circular style order, spacing, card padding and interaction callback remain unchanged.
- [x] Actual title and badge bounds remain clear of the visible circle in RTL and LTR.
- [x] Gearbox surface remains within the padded card and the dial ends at its top.
- [x] Compact and ultra-compact constraints do not cause negative sizes, label/gear overlap or card overflow.
- [x] No CAN, telemetry, gear mapping, warning, media, navigation or hardware integration semantics are changed.
- [x] 952×600 / approximately 634×400 dp viewport assumptions and supported languages/themes are covered by regression tests.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Source and call-path review | `PremiumHomeDashboard.kt`, `CockpitSurfaces.kt`, `Gauges.kt`, dashboard callers and existing tests | Reviewed on the base SHA above. |
| Focused Compose/Robolectric tests | `:app:testDebugUnitTest` | **Passed** on exact PR head `c461482ab9291a4cb16a068e13393d4e74de679e` (workflow #50158319713); unit/Robolectric report artifact uploaded. |
| Full unit/Robolectric suite | `:app:testDebugUnitTest` | **Passed** (same exact-head workflow #50158319713). |
| Android Lint | `:app:lintDebug` | **Passed** (workflow #50158319713). |
| Debug APK build | `:app:assembleDebug` | **Passed** (workflow #50158319713). |
| APK verification/artifact | Normal PR workflow | **Passed**: APK verification and upload succeeded. Debug APK artifact #17165610886 (37,920,674 bytes; expires 2026-12-31); test report artifact #17165156985 (expires 2026-12-24). |
| Physical head unit | Actual 952×600 px unit | Not performed. |

## Delivery

- Branch: `circular-speedometer-header-row-origin-20261218`.
- PR: [#156](https://github.com/IsmailAabedah/Quick_Cockpit/pull/156) — merged by Squash.
- Exact validated PR head SHA: `c461482ab9291a4cb16a068e13393d4e74de679e`.
- Pre-merge CI: [workflow #50158319713](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50158319713) — succeeded on the exact head; tests, lint, APK build, APK verification and artifact uploads all passed.
- Merge commit: `8b3db602c22daa507dbe82ff65a604247c7ada63`.
- Final `main` SHA after merge: `8b3db602c22daa507dbe82ff65a604247c7ada63`.
- Post-merge push workflow: [#50160304912](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50160304912) uses the repository's already-validated-merge detection; it does not replace the successful pre-merge gate.

## Remaining limitations

- Physical appearance/touch response and vendor rendering remain unverified until the built APK is installed and inspected on the head unit.
- The new PR replaces the stale outer-card-top version in PR #137; #137 is to be closed after the replacement PR is opened.
