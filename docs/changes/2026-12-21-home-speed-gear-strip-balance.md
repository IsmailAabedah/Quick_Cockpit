# Change Record — 2026-12-21: balance home speed gear strip

## Request

- User's requested outcome: lower the P/R/N/D/S indicators in the home speed tile by a very small amount to balance the perceived top/bottom spacing, and make the gear labels clearer with bold weight.
- Explicitly out of scope: changing the speed gauge, card dimensions, the 32dp gear surface, CAN decoding, gear mapping, other gear-strip callers, or unrelated dashboard modules.

## Starting state and cause

- The home speed tile rendered its gear strip without a local vertical offset in both circular and non-circular gauge layouts.
- Both home-tile call sites already enabled `boldLabels = true`; the shared `GearSelectorStrip` component already renders those labels with `FontWeight.Bold` when that opt-in is set. No shared typography default change was needed.
- The user requested a small downward visual correction. The selected implementation scope was limited to the two `SpeedHomeTile` call sites so other gear strips retain their existing placement and typography.
- Relevant path: `PremiumHomeDashboard` → `HomeModuleTile("speed")` → `SpeedHomeTile` → `GearSelectorStrip` → `CockpitMetricSurface`.

## Planned result before coding

- Keep the outer gearbox surface at 32dp and move only the rendered home speed gear strip down by 1dp.
- Apply the same adjustment to the circular and non-circular branches.
- Preserve bold P/R/N/D/S labels, selected-gear colors, sport-step text, equal-width cells, uniform gaps, RTL behavior and all CAN-backed gear state.
- Leave the dial, card sizing, gauge geometry, alert banner and all other callers unchanged.

## Implementation

- `app/src/main/java/com/example/ui/screens/PremiumHomeDashboard.kt`: applied `Modifier.offset(y = 1.dp)` to the two `GearSelectorStrip` call sites owned by `SpeedHomeTile` only. Kept `boldLabels = true` and the fixed 32dp outer surface unchanged.
- `app/src/test/java/com/example/SpeedHomeTileLayoutTest.kt`: replaced the obsolete exact-centre assertion with a density-rounded 1dp downward-offset assertion; added containment checks for the row and every gear cell; kept equal-width, uniform-gap and state-label checks.
- The first CI attempt on intermediate head `61bb7c4b51e222b6234052bdcd00da2a41c2c7f9` failed five layout assertions because they still required exact vertical centring. The failure identified a stale test expectation, not a Kotlin compilation or layout-clipping error. The geometry tests were updated to assert the intended offset and containment, then the final head was validated independently.

## Invariants checked

- [x] Gear surface remains 32dp; shifted row and each gear cell remain fully inside it.
- [x] Circular and non-circular gauge size, position, available clearance and card geometry remain unchanged.
- [x] Bold labels remain opt-in at the two home speed call sites; shared component defaults and other callers remain unchanged.
- [x] Equal-width gear cells, uniform spacing, active gear colors, sport-step label and unavailable-state marker remain covered.
- [x] Arabic RTL, Persian/English labels and existing numeral formatting remain unchanged.
- [x] Four themes and compact/narrow/alert-compressed layout coverage remain in `SpeedHomeTileLayoutTest`.
- [x] CAN decoder, gear mapping, freshness policy, alert banner, navigation rail, media, Bluetooth, audio and vehicle integrations remain untouched.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused geometry regression | `SpeedHomeTileLayoutTest` in `:app:testDebugUnitTest` | 6 tests passed; 0 failures/errors |
| Unit/Robolectric suite | Build Android APK run #1145, exact head `9ecad97e6942528735cb9e24f0ef605a38a44e69` | 84 suites; 458 tests; 0 failures, 0 errors, 0 skipped |
| Android Lint | Build Android APK run #1145 | Passed |
| Debug APK build / verification | Build Android APK run #1145 | Build and verification passed |
| APK artifact upload | Build Android APK run #1145 | `quick-cockpit-debug-apk` uploaded (artifact ID `17416091828`) |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50749007692 | Passed on the exact final PR head |
| Physical head unit | Not performed | Actual device visual balance not physically confirmed |

## Delivery

- Branch: `fix/home-speed-gear-strip-balance`
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/186
- Validated PR head SHA: `9ecad97e6942528735cb9e24f0ef605a38a44e69`
- Squash merge commit: `ffa51ac3d53c3745b63fe3c41cacd67e1f1a99eb`
- Final main SHA after project-map and lessons updates: `1a0275f10aadc9c45dcf0470bbcb923718ae921b`

## Remaining limitations / follow-up

- A real screenshot or physical API 25 head-unit inspection was not performed. The exact visual result on the car's display still requires on-device confirmation.
- CI geometry tests cover the compact 952×600 fixture and relevant theme/language/gear-state variants, but do not replace physical touch/appearance checks.
