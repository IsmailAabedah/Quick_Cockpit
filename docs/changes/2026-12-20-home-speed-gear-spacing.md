# Change Record — 2026-12-20: home speed gauge and gearbox spacing

## Request

- Raise every selectable speed-gauge style slightly so it no longer visually touches the gearbox status strip.
- Balance the gearbox labels/cells and make every gear letter bold and easier to read.
- Preserve the current dashboard layout, speed/gear data and controls; do not alter unrelated cards or vehicle integrations.

## Starting state and cause

- The circular style used its entire measured vertical viewport down to the gearbox surface, leaving no deliberate optical clearance.
- The three non-circular styles used a weighted gauge with only a 4dp top inset, then placed the gearbox strip at the next Column position. Their bottom edge therefore remained crowded against the strip.
- The shared `GearSelectorStrip` used equal weighted cells but only filled its width; its inner Row was not explicitly centred within the fixed gearbox surface. Compact labels were 10sp and unselected letters used Medium rather than Bold.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/screens/PremiumHomeDashboard.kt`
  - `app/src/main/java/com/example/ui/components/Gauges.kt`
  - `app/src/test/java/com/example/SpeedHomeTileLayoutTest.kt`
- The circular layout reserves a measured 4dp lower clearance before computing the dial viewport. Its header reference and centre-lane / narrow fallback behavior remain intact; reducing the dial's available height naturally moves its centre slightly upward and only contracts its diameter when height-limited.
- The three non-circular styles use a 2dp top / 6dp bottom inset, lifting the visible gauges by 2dp and leaving a comfortable measured visual gap above the gearbox. Their gearbox strip now occupies a consistent 32dp measured slot, matching the circular path.
- Added opt-in shared-strip parameters and enabled them only in the home speed tile: the Row and equal-width cells fill and centre vertically, and all gear letters use Bold with a one-step compact text-size increase. Other `GearSelectorStrip` callers retain their prior defaults.
- Updated the geometry regression test to assert the real 4dp circular and at least 4dp of non-circular visible-content clearance, with a measured 2dp upward shift of non-circular gauge content, balanced equal-width cells, uniform horizontal spacing and vertical centring across gauge styles and design profiles.

## Invariants checked

- [x] Only the home speed tile and opt-in gearbox-strip presentation changed.
- [x] Speed values, units, numerals, gauge selection, click callback and gear/sport-step data remain unchanged.
- [x] Existing shared `GearSelectorStrip` callers keep their previous behavior through default arguments.
- [x] Gear mapping, CAN decoder, signal freshness, vehicle state, MCU commands and all hardware integrations remain untouched.
- [x] Dashboard grid, alert banner, navigation rail, media, navigation, trip and vehicle tiles remain untouched.
- [x] Arabic RTL, Persian and English header placement continue to use the existing measured geometry.

## Validation

- Initial code-head verification at `f835285a97a928c0267b8835d87f516a5059d727`: 447 unit tests passed across 83 suites, with 0 failures, errors or skipped tests.
- Android Lint: passed.
- Debug APK build, APK verification and artifact upload: passed.
- Build Android APK workflow run #1090 (exact code head `f835285a97a928c0267b8835d87f516a5059d727`): https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50671612659
- The workflow recovery suffix was advanced from `ci-recovery-v3` to `ci-recovery-v4` after run #1092 stopped updating at Android Lint; this changes concurrency isolation only, not build/test commands. A fresh exact-head CI run is required for the final revision.
- Physical API 25 head-unit appearance: not re-tested in software; the owner will validate the updated spacing on the display.

## Delivery

- Branch: `fix/home-speed-gear-spacing-20261220`
- Pull request and exact CI head: to be recorded after opening and validation.
- Merge commit: to be recorded after successful exact-head validation.
