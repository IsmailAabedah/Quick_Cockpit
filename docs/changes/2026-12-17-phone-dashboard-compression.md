# Change Record — 2026-12-17: Phone compression parity and control polish

## Request

- Add a top inset to the first row in both Phone lower cards.
- Give Refresh a themed frame matching its adjacent tabs, but keep the same height and a narrower footprint.
- Restore the complete Arabic search placeholder after reducing the field height.
- Use the same square-and-arrow external-open icon as other launcher surfaces for the factory-app shortcut.
- Make the Phone page compress and redistribute its content like Dashboard when the global alert banner reduces available height; remove excess blank space below Call/Redial and avoid overflow in the neighboring library panel.

## Starting state and root cause

- `MainActivity.CockpitRoot` places the active global vehicle-alert banner between `TopStatusStrip` and the weighted `CockpitPageViewport`. The banner is structural and consumes actual viewport height.
- Dashboard's `PremiumHomeDashboard` calculates the space remaining after its outer gutters and inter-row gaps, then allocates that space among its grid rows with weights.
- The previous Phone-specific `minimumLayoutScale = 0.94f` overrode the shared `CockpitPageViewport` minimum of 0.88. The phone page therefore kept larger physical geometry than Dashboard after its viewport was shortened.
- Phone's dial panel also used fixed number/key/action dimensions. In the compact viewport the sum of those heights could exceed the actual panel content height; `Arrangement.SpaceBetween` cannot compress fixed-size children when their total exceeds its constraints. That produced a bottom overflow rather than balanced distribution.
- Compose's merged semantics tree did not provide a reliable outer-card vs inner-content measurement for the regression assertion. A dedicated inner content tag and unmerged-tree measurement were needed to distinguish the frame inset from the call-row placement.

## Implementation

Files changed in PR #154:

- `app/src/main/java/com/example/MainActivity.kt`
- `app/src/main/java/com/example/ui/screens/PhoneScreen.kt`
- `app/src/test/java/com/example/PhoneScreenThemeIntegrationTest.kt`

Changes:

- Removed the Phone-only 0.94 geometry floor. Phone now uses the same measured-height scale and 0.88 minimum as Dashboard and every other route. The global banner stays in its original structural position and continues consuming actual space.
- Added a responsive top inset inside the dial and library cards.
- Changed the dial panel to a full-height `SpaceBetween` composition for the number field, keypad and Call/Redial row, with dimensions that adapt to measured compact state:
  - Number field: 32/34/42 dp.
  - Keypad key: 26/26/32 dp.
  - Call/Redial buttons: 32/34/36 dp.
  - Keypad vertical gap: 4/5/7 dp.
  - Inner bottom inset: 3/4/5 dp.
- Added `phone_dialpad_content` so the test can separately measure the padded content area and outer card using the unmerged semantics tree.
- Changed Refresh to `CockpitSecondaryButton`, preserving its 30/34 dp square footprint, enabled conditions, callback and icon size while adding the same profile-aware fill/border/corner treatment as adjacent tabs.
- Restored the search field to 50/52/54 dp with a 5 dp horizontal inset. The Arabic placeholder uses `bodySmall`, one line and no wrapping; a dedicated test tag verifies its actual measured text bounds.
- Replaced the factory shortcut glyph with `Icons.AutoMirrored.Filled.OpenInNew`, matching the external-open glyph used elsewhere in the launcher. The existing `phone_bt_settings` tag and `openFactoryBtSettings()` callback remain unchanged.
- Kept Phone Link, phone commands, favorites state, call protections, serial protocol and Dashboard layout unchanged.

## Invariants checked

- [x] Global alert banner position, visibility source, count behavior and real viewport consumption are unchanged.
- [x] `TopStatusStrip`, navigation rail, Dashboard grid and dashboard presets are unchanged.
- [x] Phone uses shared `CockpitPageViewport` scaling; no route-specific density override remains.
- [x] Arabic RTL number/options order and Call/Redial order remain intact.
- [x] Search input state and digit-normalization callback are unchanged.
- [x] Refresh callback, connection/loading gates and size are unchanged.
- [x] Factory-app launch callback and Phone Link callback are unchanged.
- [x] Four themes, call command flow, favorites, CAN and vehicle/safety behavior are unchanged.

## Validation actually completed

| Check | Exact workflow / evidence | Result |
|---|---|---|
| Unit/Robolectric tests | Run #50050261452, exact PR head `09df1f4f9403fa6ed18b7f09e6acfee3f30aca01`; downloaded XML report artifact | 412 tests, 0 failures, 0 errors, 0 skipped |
| Phone layout regression matrix | `PhoneScreenThemeIntegrationTest.phoneLayoutKeepsIntentionalSpacingAndFitsWithAndWithoutGlobalAlertBanner` | Passed across 4 themes × 2 connection states × 2 alert states |
| Android Lint | Workflow #50050261452, `Run Android Lint` | Success |
| Debug APK build | Workflow #50050261452, `Build Debug APK` | Success |
| APK verification | Workflow #50050261452, `Verify APK` | Success |
| APK artifact upload | Artifact `quick-cockpit-debug-apk`, ID `17115842854`, 37,909,494 bytes | Uploaded successfully |
| PR gate | PR #154 / run #50050261452 on exact current head | Success |
| Merge | PR #154 squash merge, commit `d49fcc537cc73d2f71bcd011290931df429f44a4` | Merged; `main` fetched and verified at merge commit |
| Physical head unit | Not performed | Actual device rendering/touch behavior remains unverified |

## Delivery

- Branch: `fix/phone-layout-weighted-alert-scaling-2026-12-17`
- PR: [#154](https://github.com/IsmailAabedah/Quick_Cockpit/pull/154)
- Validated PR head SHA: `09df1f4f9403fa6ed18b7f09e6acfee3f30aca01`
- Merge method: Squash
- Merge commit: `d49fcc537cc73d2f71bcd011290931df429f44a4`
- `main` verified after merge at the merge SHA above.

## Remaining limitations

- No physical head-unit interaction or screenshot inspection was performed.
- Robolectric covers the measured 634×400 dp layout with the four themes and both alert states, but does not prove actual vendor-window behavior or tactile perception on the vehicle head unit.
