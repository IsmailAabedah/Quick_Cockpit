# Change Record — 2026-12-22: Navigation workspace redesign

## Request

- User requested a comprehensive navigation-page review and then authorized implementation of the complete recommended improvements, prioritizing a highly professional result for the compact automotive display.
- Explicitly out of scope: embedding a new map engine, changing Neshan's external navigation behavior, inventing route/traffic/ETA data, changing GPS collection or freshness policy, or adding a new launcher navigation rail.

## Starting state and cause

- Baseline `main`: `987b0a746a707ddafc80d39d4b15abe6920e7865`.
- `NavigationScreen` was split into two near-equal cards: a GPS/app-controls panel and a search/nearby/saved-places panel. Secondary information (raw coordinates, network Online/Offline state, a permanent Neshan offline note, direction placeholder text) occupied persistent space beside core destination tasks.
- The GPS panel also contained a Phone Link / screen-mirroring button, despite that action belonging to the Dashboard. The preferred-app chooser rendered as a horizontally scrolling strip rather than a compact selection control.
- The screen is a launch/workspace layer, not a map renderer. Search and coordinate requests are handed to the installed preferred navigation app through `AppCatalogRepository`; the project intentionally relies on Neshan's downloaded maps as its offline fallback.
- GPS source data and freshness are owned by `ConnectivityRepository` and `GpsFreshnessPolicy`. Location remains fresh for 15 seconds; dynamic speed/bearing data remains fresh for 4 seconds. The UI redesign leaves these rules unchanged.

## Planned result before coding

- Expected after-state: a wider primary panel for destination search, nearby categories and saved destinations; a narrower secondary panel for GPS state/accuracy, selected map app, launch navigation, current location and save location.
- Layout budget: the primary panel uses weight 1.24 and the GPS/app panel weight 0.96, measured inside the actual route viewport. The existing RTL Row order places search/places on the right. Both panels scroll independently when the global banner or a smaller viewport reduces available height.
- Remove persistent coordinate display, Online/Offline status pill, static provider-specific offline note and the misplaced phone-mirroring button. Do not remove nearby categories, search, preferred app, GPS status, current-location launch, or local saved places.
- Add a compact preferred-app dropdown; contextual permission/GPS recovery action; four pinned destination slots; local rename; delete confirmation; and backup-compatible persistence for the pin flag.
- Preserve the existing five nearby-category query terms, including the Persian strings currently used for provider compatibility.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/screens/NavigationScreen.kt`
  - `app/src/main/java/com/example/MainActivity.kt`
  - `app/src/main/java/com/example/CockpitViewModel.kt`
  - `app/src/main/java/com/example/data/NavigationRepository.kt`
  - `app/src/main/java/com/example/model/NavigationModels.kt`
  - `app/src/main/java/com/example/ui/strings/NavigationUiStrings.kt`
  - `app/src/test/java/com/example/NavigationThemeIntegrationTest.kt`
  - `app/src/test/java/com/example/NavigationRepositoryTest.kt`
  - `app/src/test/java/com/example/NavigationUiStringsTest.kt`
  - `app/src/test/java/com/example/CockpitUiRedesignTest.kt`
  - `app/src/test/java/com/example/MaintenanceScreenLayoutTest.kt`
  - `app/src/test/java/com/example/SettingsThemeIntegrationTest.kt`
  - `docs/PROJECT_MAP.md`
  - `docs/LESSONS_LEARNED.md`
  - `docs/WORKING_RULES.md`
  - `docs/CI_VALIDATION_POLICY.md`
  - this change record.
- Summary:
  - Rebalanced the two panels around the driver’s most common task: finding a destination or reopening a saved place.
  - Removed raw coordinates and misleading persistent network/provider copy from the normal surface. Removed the navigation-page Phone Link control while keeping the Dashboard and Phone-page mirroring shortcuts intact.
  - Replaced the installed-app horizontal strip with a compact dropdown, keeping the existing preferred-package state and launch fallback.
  - Made GPS permission and disabled-provider actions contextual. Kept the existing GPS freshness windows and bearing/speed gate untouched.
  - Added a four-slot pin limit, local destination rename, delete confirmation, and `isPinned` support in preferences and backup JSON. Older backup records default to unpinned; over-limit new backup payloads are rejected.
  - Updated Arabic, Persian and English action labels and accessibility descriptions for opening a saved destination and opening its options.
  - Suppressed the direction readout/compass entirely when no valid fresh bearing is available, rather than filling the UI with a placeholder; a disabled GPS provider uses the muted semantic color while missing permission/searching remains a warning state.
  - Differentiated the four-pin limit from other pin persistence failures in the user-facing result.
  - Strengthened repository CI documentation with a mandatory stop when a same-ref stale run cannot be cancelled and cancellation cannot be verified.
- No changes were made to GPS provider registration, freshness thresholds, Neshan deep-link formats, nearby-category query terms, navigation-app discovery rules, CAN/MCU/Bluetooth paths, Dashboard navigation quick-card behavior, or the global alert banner.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space: route continues to fill the measured viewport; no shell/banner changes.
- [x] Top strip actions/order and existing navigation rail: not changed.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport: both panels use weighted measured widths and independent scrolling.
- [x] Arabic RTL and supported language/numeral behavior: new labels added in Arabic, Persian and English; numeric formatting remains through `NumeralFormatter`.
- [x] Four themes and day/night polarity: integration test iterates all four theme palettes.
- [x] Six dashboard presets / combined navigation + trip information: dashboard code and its navigation quick card remain unchanged.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions: GPS freshness/source code untouched; UI displays only existing fresh state.
- [x] Vehicle sprite interactions/overlays: not touched.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations: Dashboard/Phone mirroring launch paths remain; preferred navigation, current-location launch, saved-coordinate launch and Neshan fallback remain connected.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused navigation UI | `NavigationThemeIntegrationTest`, `CockpitUiRedesignTest`, `MaintenanceScreenLayoutTest`, `SettingsThemeIntegrationTest` | Passed in the complete suite; GPS permission/provider case ran on API 25 and API 36; all four palettes covered by the theme integration tests |
| Repository persistence | `NavigationRepositoryTest` | Passed: four-pin limit, rename/pin persistence, legacy backup defaults, and backup round-trip |
| Localized navigation actions | `NavigationUiStringsTest` | Passed for Arabic, Persian and English |
| Unit/Robolectric suite | Build Android APK run [#1234](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50931353038), exact PR head `8073b1a2f71a67e118a45b101951749f591d6d1b` | **501 tests, 0 failures, 0 errors, 0 skipped** |
| Android Lint | Build Android APK run #1234 | Passed |
| Debug APK build / verification | Build Android APK run #1234 | Passed; APK artifact `quick-cockpit-debug-apk` (ID `17494746061`, 38,163,689 bytes) uploaded successfully |
| Unit test report artifact | Build Android APK run #1234 | `quick-cockpit-unit-test-reports` (ID `17494511241`, 223,753 bytes) uploaded successfully |
| Post-merge workflow | Run [#1235](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50932644027) on merge commit | Passed; recognized PR #204's exact-head success and skipped the duplicate APK build |
| Physical head unit | Not performed | Not performed |

## Delivery

- Implementation branch: `feat/navigation-screen-redesign-20261222`
- PR: [#204 — merged by squash](https://github.com/IsmailAabedah/Quick_Cockpit/pull/204)
- PR head SHA validated by the successful gate: `8073b1a2f71a67e118a45b101951749f591d6d1b`
- Merge commit SHA: `6024e184e7c70ba9689498d1912af2d78bd4a2f2`
- Final `main` SHA verified: `6024e184e7c70ba9689498d1912af2d78bd4a2f2`
- Post-merge duplicate-build guard: run #1235 succeeded and skipped the APK rebuild because PR #204's exact-head gate had already passed.

## Validation incidents and corrective follow-up (2026-12-22)

- Build Android APK run #1232 on initial PR head `8063db8630cf8c927267de012446239745c49078` failed while compiling unit-test sources: an older `MaintenanceScreenLayoutTest` call did not supply the new destination-management callbacks, and the Navigation theme test referenced an unavailable Compose `assertDoesNotExist` extension. Both test fixtures were corrected.
- Run #1233 on `328962fac967b136db66e517b3807c8b16712e1f` then exposed a stale `CockpitUiRedesignTest` assertion that required a compass with no fresh bearing and the removed phone-link action. Its unit-test step also timed out at 12 minutes while a Settings theme test was starting from Dashboard. The root cause was the Settings theme test calling `waitForIdle()` while the outgoing Dashboard still held the continuous MediaCard animation, together with a dual-SDK `@Config` at class scope duplicating every test in the Navigation theme class.
- The final correction updated the legacy UI assertions, limited API 25/API 36 execution to the GPS recovery test that needs both versions, and changed Settings theme test navigation to pause Compose clock advancement, dismiss the screensaver through the synchronous ViewModel state, finish the finite Dashboard exit, and only then wait for Compose idle.
- Build Android APK run #1234 on exact PR #204 head `8073b1a2f71a67e118a45b101951749f591d6d1b` passed all 501 tests, Android Lint, Debug APK assembly, APK verification and artifact upload. No physical head-unit validation was performed.

## Remaining limitations / follow-up

- The launcher still delegates actual maps, results and turn-by-turn guidance to the selected external application; no embedded map or route-status feed was added.
- Physical API 25 head-unit rendering, touch accuracy and OEM location-settings behavior have not been tested.
- Confirm that the selected map app's provider-specific search terms continue to return useful results on the actual device; their existing Persian strings were intentionally preserved.


## Validation incident and corrective follow-up (2026-12-22)

- Build Android APK run #1233 on exact head `328962fac967b136db66e517b3807c8b16712e1f` did not pass: the legacy `CockpitUiRedesignTest.navigationHubOpensAndDisplaysLaunchControlsOn952x600` expected the conditional compass and the removed phone-link button to be displayed. The unit-test step then reached its 12-minute timeout while the first `SettingsThemeIntegrationTest` case was starting. Android Lint and APK build were skipped.
- The uploaded test artifact `quick-cockpit-unit-test-reports` (artifact ID `17493414037`) included the runner output. NavigationRepositoryTest, NavigationThemeIntegrationTest (including API 25 cases), and NavigationUiStringsTest cases recorded before the timeout passed.
- Corrective actions now included in the next source head: update the old navigation integration assertions, restrict the dual-SDK matrix to the GPS recovery test only, and route Settings theme tests out of Dashboard with the Compose clock paused so infinite MediaCard animation cannot block `waitForIdle()`.
- The PR remains unmerged until a single new full gate succeeds on the corrected exact head. Physical API 25 head-unit UI validation remains outstanding.
