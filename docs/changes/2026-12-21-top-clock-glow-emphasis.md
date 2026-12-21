# Change Record — 2026-12-21: top-bar clock emphasis with a theme-aware glow

## Request

- User's requested outcome: make the top-bar clock more prominent and easier to read without increasing its font size, which is already at the practical configured maximum.
- Explicitly out of scope: increasing clock size; recolouring the digits; changing date, temperature or divider treatment; changing top-strip height, spacing outside the clock wrapper, action order, touch targets, callbacks, page viewport or alert banner.

## Starting state and cause

- Current observed behavior: `TopStatusStrip` rendered the clock inside a rounded rectangle with a primary-colour fill and a visible primary-colour border. The time text itself already used the bold digital font and `onSurface` foreground.
- Evidence and root cause (file/symbol/line or test): `app/src/main/java/com/example/ui/components/TopStatusStrip.kt`, clock readout `Box`. Existing fill opacity was 0.075 in daylight / 0.12 at night, with a 1 dp border at 0.42 opacity (0.50 for Obsidian Sport). The frame made the clock look like a separate button/card rather than a key readout.
- Relevant parent/caller/shared-component path: `MainActivity`'s Compose root hosts `TopStatusStrip` before the weighted page viewport. The strip already owns its height and compact metrics; no root/page restructuring was necessary.

## Planned result before coding

- Expected before-state: outlined/fill-backed clock frame visually separated from the date and rest of the strip.
- Expected after-state: remove the rectangle fill and border; retain a soft radial glow behind the clock digits, tinted with the current design profile's primary colour. Keep the time text crisp and unchanged.
- Layout/behavior budget (bounds, dp, padding, gaps, order, RTL, banner state, theme/state variants as relevant): preserve the old clock wrapper's exact content padding: 5 dp horizontal in compact mode (6 dp regular), 1 dp vertical. Do not add width, height, margins or spacing. Keep the 44 dp compact top strip and every neighbouring bound/order unchanged.
- Nearby behavior that must remain unchanged: time formatting/update cadence, numeral style, date and Western date numerals, ambient temperature, Wi-Fi/Bluetooth/settings/diagnostics/notifications/exit actions, navigation rail, global alert banner and weighted page viewport.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/components/TopStatusStrip.kt`
  - `app/src/test/java/com/example/TopStatusStripThemeIntegrationTest.kt`
- Summary of the minimal change: replace the old filled/bordered clock Box treatment with a `drawBehind` radial gradient using the active theme's primary colour. Glow opacity is profile-specific and reduced in daylight mode. Keep the existing digital font, size, Bold weight and `onSurface` text colour unchanged. Retain the former content inset exactly.
- Rejected or reverted approach (if relevant): no clock-size increase or decorative digit tint; both would be less suitable because the size is already capped and a theme accent on the text could reduce foreground contrast. The first test attempt tagged the Box after `padding`, which measured only the inner text bounds; after the initial CI failure, the tag was moved before `padding` so tests measure the full glow wrapper and separately assert the original content inset. No visible UI change was required for that test correction.

## Invariants checked

- [x] Top strip actions/order and existing navigation rail: integration test confirms all original controls, callback behavior and physical RTL ordering remain.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport: integration test runs with `land-hdpi-952x600`.
- [x] Arabic RTL and supported language/numeral behavior: Arabic configuration and RTL readout ordering are checked; Western date digits remain enforced.
- [x] Four themes and day/night polarity: all four design profiles are exercised; glow opacity has an explicit, lower daylight branch. Pixel-level colour perception is not asserted by Robolectric.
- [ ] Global alert banner position, visibility, count and reserved viewport space: not applicable; no root or banner layout file changed.
- [ ] Six dashboard presets / combined navigation + trip information: not applicable.
- [ ] CAN, freshness, warning semantics and live/stale/unavailable distinctions: not applicable; no vehicle/data code changed.
- [ ] Vehicle sprite interactions/overlays: not applicable.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations: top-strip callbacks/order are exercised; no hardware integration code changed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | `TopStatusStripThemeIntegrationTest` in Robolectric API 25 and API 36, `land-hdpi-952x600` | 2 test executions passed; four profiles checked in each execution |
| Unit/Robolectric suite | Build Android APK workflow #1215, run ID `50888410311` | 483 tests; 0 failures, 0 errors, 0 skipped |
| Android Lint | `:app:lintDebug` in workflow #1215 | Success |
| Debug APK build / verification | `:app:assembleDebug` and Verify APK in workflow #1215 | Build, verification and artifact upload succeeded |
| PR CI (include run URL and exact head SHA) | [Build Android APK #1215](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50888410311), source/test head `c774b8050de28ba36b160b91863f40731e8640cd` | Success |
| Physical head unit | Actual Android 7.1.2/API 25 car display | Not performed |

## Delivery

- Branch: `ui/top-clock-glow-20261221`
- PR: [#192 — Remove the top clock frame and add a theme-aware glow](https://github.com/IsmailAabedah/Quick_Cockpit/pull/192)
- PR head SHA validated for the application/test change: `c774b8050de28ba36b160b91863f40731e8640cd`
- Merge commit SHA: to be recorded in PR #192 merge metadata.
- Final main SHA verified: to be recorded after PR #192 is merged.

## Remaining limitations / follow-up

- Untested behavior: perceived glow intensity and pixel-level legibility were not screenshot-tested; automated tests validate layout and behavior, not subjective visual calibration.
- Device-specific uncertainty: actual brightness/contrast on the physical head unit remains unverified. Confirm the final appearance on the display before treating the visual tuning as fully device-validated.
- Known follow-up: retain the subtle, non-animated glow; no additional clock animation or text-size change is planned.
