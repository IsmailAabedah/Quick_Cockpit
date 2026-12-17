# Change Record — 2026-12-17: Phone page layout polish and alert-responsive sizing

## Request

Polish the Phone screen while preserving the four-theme Quick Cockpit visual system and Arabic RTL behavior:

- Add breathing room between the phone status/shortcut header and the two lower panels.
- Move the advanced three-dot menu to the number-entry row, immediately to the left of Delete.
- Separate the Contacts/History/Favorites tabs from the search control.
- Reduce the search field's height and inset it from the panel edges.
- Increase spacing between keypad controls and between Call/Redial.
- Improve whole-page behavior when the global alert banner reduces the available height.
- Replace the factory shortcut's Bluetooth glyph with a clearer app-launch glyph.

## Starting layout and root cause

- The phone page used a generic screenGap for all page-level children and one shared panelGap across both panels. This did not provide enough separation in the toolbar-to-panels relationship or independently tune the library and dial pad content.
- Advanced dial options occupied a separate title-height row. The number entry row below it duplicated the vertical structure and consumed scarce height on the compact 634×400 dp head-unit viewport.
- The library tabs and search field shared the same small generic gap. The search field used a 48/56 dp minimum-height rule and filled the full card width.
- Keypad row/column spacing and the Call/Redial gap were independently too small to make the controls visually distinct.
- The global alert banner is a structural child of the root Column, between TopStatusStrip and the weighted CockpitPageViewport. It removes real height from the page. CockpitPageViewport also converts measured height to a compact geometry density, clamp(heightDp / 340, 0.88, 1.0), and inversely adjusts fontScale. For the PHONE route this second-stage scaling could shrink fixed control geometry as low as 0.88 after the banner had already shortened the viewport, while text stayed approximately the same physical size. This produced a disproportionate compact layout; moving or hiding the banner would have treated the symptom incorrectly.

## Implementation

Files changed in PR #153:

- app/src/main/java/com/example/ui/screens/PhoneScreen.kt
- app/src/main/java/com/example/ui/components/CockpitSurfaces.kt
- app/src/main/java/com/example/MainActivity.kt
- app/src/test/java/com/example/PhoneScreenThemeIntegrationTest.kt

Changes:

- Added a dedicated responsive 8/9/10 dp gap between the status/shortcut card and the weighted lower panels.
- Added separate responsive metrics for internal dial-pad spacing, keypad row/column spacing, library spacing, horizontal panel separation and Call/Redial separation.
- Removed the standalone options-only row. Moved the existing MoreVert dropdown into the number-entry row after Backspace. In Arabic RTL it is visually to the left of Delete. All menu actions, confirmation flow and callbacks remain unchanged.
- Reduced search control height to 44/46/48 dp, added a 5 dp horizontal inset and a theme-consistent small shape. Kept the existing query state, localized/normalized input callback, and contacts/history test tags.
- Increased keypad row/column separation and the distance between Call and Redial. Kept the existing button heights, enabled conditions, actions and touch-target policy.
- Replaced the factory shortcut's Bluetooth glyph/description with an Apps glyph and Open factory app wording. Kept the phone_bt_settings tag and existing openFactoryBtSettings() callback. Phone Link retains its ScreenShare glyph and launchEasyConnected(7) callback.
- Added minimumLayoutScale to CockpitPageViewport with the old 0.88 default. In MainActivity, only CockpitRoute.PHONE opts into a 0.94 floor. The alert banner's position, visibility source, layout ownership and real height consumption were not changed.

## Invariants checked

- [x] TopStatusStrip implementation, height, actions and position are unchanged.
- [x] Global vehicle-alert banner is not hidden, moved, overlaid, clipped or bypassed; it still consumes actual height.
- [x] Non-phone CockpitPageViewport callers retain the previous 0.88 minimum.
- [x] Dial, redial, keypad, advanced menu options, serial commands, phone-favorite state and EasyConnected callbacks are preserved.
- [x] Arabic RTL order: MoreVert is left of Delete; Call remains right of Redial.
- [x] The four visual design profiles remain supported.
- [x] No CAN parsing, vehicle telemetry, safety policy, Bluetooth command protocol or hardware integration was modified.

## Validation actually completed

| Check | Evidence | Result |
|---|---|---|
| Unit/Robolectric suite | Workflow run #50035273453, exact PR head 51f5984cabc2577e700ac3a027f2a25f7dcda28e; downloaded XML test report artifact | 412 tests, 0 failures, 0 errors, 0 skipped |
| Phone layout geometry matrix | PhoneScreenThemeIntegrationTest.phoneLayoutKeepsIntentionalSpacingAndFitsWithAndWithoutGlobalAlertBanner | Passed across 4 themes × 2 connection states × 2 alert states |
| Android Lint | Same workflow run, Run Android Lint step | Success |
| Debug APK build | Same workflow run, Build Debug APK step | Success |
| APK verification | Same workflow run, Verify APK step | Success |
| Debug APK artifact | quick-cockpit-debug-apk, artifact ID 17105618949, 37,908,702 bytes | Uploaded successfully |
| PR CI | PR #153, run #50035273453 | Success on exact final PR head SHA |
| Merge | Squash merge commit 2685c46aecd82bfaebe6c0f7bf02488d5aca1e32 | PR #153 merged; main verified at merge SHA |
| Physical head unit | Not performed | Hardware rendering/touch behavior remains unverified |

## Delivery

- Branch: fix/phone-screen-layout-polish-2026-12-17
- PR: #153
- Validated head SHA: 51f5984cabc2577e700ac3a027f2a25f7dcda28e
- Merge method: Squash
- Merge commit SHA: 2685c46aecd82bfaebe6c0f7bf02488d5aca1e32
- main was fetched after merge and confirmed at the merge commit. A later docs-only commit records this result.

## Remaining limitations

- No physical head-unit interaction or screenshot inspection was performed.
- Compose geometry coverage proves measured layout constraints under the test viewport/density; it does not prove vendor launcher overlays, Bluetooth factory-window behavior, or hardware touch response on the actual device.
