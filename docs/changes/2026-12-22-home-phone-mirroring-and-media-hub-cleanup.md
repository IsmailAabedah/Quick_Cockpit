# Change Record — 2026-12-22: Home phone mirroring action and Media Hub cleanup

## Request

- User requested that the Phone Link chip in the Dashboard home music card launch the phone screen-mirroring app and be labeled “انعكاس الهاتف”.
- User requested removing the complete phone-sharing action section from the Media Hub page and expanding the remaining source buttons into the available space.
- Explicitly out of scope: implementing a new mirroring transport, changing EasyConnected launch internals, altering phone-page shortcuts, changing media source state semantics or touching CAN/MCU/Bluetooth transport behavior.

## Starting state and cause

- Baseline main: 0d04d25629eaee09ed6108c7cb19374536de4ba8.
- The Dashboard MediaCard represented MediaSourceType.PHONE_LINK as a normal source chip and invoked onSelectSource(PHONE_LINK) on click.
- The Media Hub toolbar separately contained an EasyConnected launch button. It consumed horizontal room after the five real source tabs and duplicated a phone-link action on the media page.
- The established EasyConnected launch route already exists: MainActivity forwards the Dashboard callback to CockpitViewModel.launchEasyConnected(7), which calls AppCatalogRepository.launchEasyConnected(7) and uses the existing net.easyconn.start.ec intent with fallback to the discovered phone-link app.

## Planned result before coding

- Expected before-state: Dashboard phone chip selects PHONE_LINK media source; Media Hub shows five source tabs plus Audio and Phone Link actions.
- Expected after-state: Dashboard phone chip displays “انعكاس الهاتف” (localized equivalents for English/Persian) and launches the existing EasyConnected action without changing media source. Media Hub shows only the five source tabs and Audio action; all five tabs have equal widths and span their allocated weighted viewport.
- Layout budget: preserve the existing media toolbar height, tab gaps, Audio action size/position, source-tab ordering and RTL behavior. Calculate each tab width from the measured remaining width after reserving the Audio action and four inter-tab gaps; retain the compact minimum-width fallback and horizontal scrolling only where the actual measured width cannot fit all five tabs.
- Nearby behavior unchanged: Radio, USB, Bluetooth, AUX and Video selection; PHONE_LINK telemetry mapping to Bluetooth; factory-app launch and transport callbacks; Phone page's existing shortcut; all media playback and hardware paths.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/components/MediaCard.kt
  - app/src/main/java/com/example/ui/screens/DashboardScreen.kt
  - app/src/main/java/com/example/ui/screens/PremiumHomeDashboard.kt
  - app/src/main/java/com/example/ui/screens/MediaHubScreen.kt
  - app/src/main/java/com/example/MainActivity.kt
  - app/src/main/java/com/example/ui/strings/LocalizedStrings.kt
  - app/src/test/java/com/example/MediaHubThemeIntegrationTest.kt
  - app/src/test/java/com/example/MediaCardPhoneMirrorActionTest.kt
  - docs/PROJECT_MAP.md
  - docs/LESSONS_LEARNED.md
  - this change record.
- Summary:
  - Forwarded the existing Dashboard launch callback through the active PremiumHomeDashboard path.
  - Converted the home Phone Link chip to call the mirroring launch callback and use phoneLinkLaunch localized text; ordinary source chips retain source selection.
  - Removed the Media Hub EasyConnected callback and toolbar action. The Audio action remains and the five source tabs use exact equal widths derived from the measured available tab viewport.
  - Updated regression coverage for launch-only behavior, absence of the Media Hub button and equal-width/fill geometry across themes.
- No EasyConnected intent, package discovery, phone page, playback, Bluetooth, MCU or CAN integration code was changed.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space: not touched.
- [x] Top strip actions/order and existing navigation rail: not touched.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport: toolbar retains its existing height/gap and measured width allocation; compact minimum width and scroll fallback remain.
- [x] Arabic RTL and supported language/numeral behavior: Arabic requested label retained; English/Persian label localized; ordering is unchanged.
- [x] Four themes and day/night polarity: new home action test and Media Hub geometry tests iterate through all four theme palettes.
- [x] Six dashboard presets / combined navigation + trip information: module order and layout are unchanged; callback is passed through the active shared home-media tile.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions: not touched.
- [x] Vehicle sprite interactions/overlays: not touched.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations: source selection for the four other media sources, Audio action, transport controls, factory apps and Phone page shortcut preserved.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused regression tests | `:app:testDebugUnitTest` in Build Android APK run #1230 | Passed as part of the complete unit/Robolectric suite |
| Unit/Robolectric suite | Build Android APK run [#1230](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50921200543), exact PR head `5e820fb51f45dcc2b120376f8d99dbac84cc26a4` | Passed |
| Android Lint | Build Android APK run #1230 | Passed |
| Debug APK build / verification | Build Android APK run #1230 | Passed; APK artifact uploaded |
| PR CI | PR #202, Build Android APK run [#1230](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50921200543) | Success on the exact final PR head |
| Post-merge workflow | Build Android APK run [#1231](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50923392493) on merge commit | Passed; detected the successful PR gate and skipped the duplicate build |
| Physical head unit | Not performed | Not performed |

## Delivery

- Implementation branch: `feat/home-phone-screen-mirror-20261222`
- PR: [#202 — merged by squash](https://github.com/IsmailAabedah/Quick_Cockpit/pull/202)
- PR head SHA validated by the successful gate: `5e820fb51f45dcc2b120376f8d99dbac84cc26a4`
- Merge commit SHA: `08fd72b74940d6ae752e1e1ab076b25ec1cc0dcc`
- Final `main` SHA verified: `08fd72b74940d6ae752e1e1ab076b25ec1cc0dcc`
- Post-merge duplicate-build guard: run #1231 succeeded and skipped the APK rebuild because PR #202's exact-head gate had already passed.

## Remaining limitations / follow-up

- The app launch route is the already-established EasyConnected integration. Availability and OEM behavior still depend on the head unit's installed phone-link application.
- Physical API 25 head-unit rendering, actual app launch and touch behavior were not tested.
