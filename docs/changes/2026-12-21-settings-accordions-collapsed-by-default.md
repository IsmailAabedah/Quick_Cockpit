# Change Record — 2026-12-21: settings accordions collapsed by default

## Request

- User's requested outcome: make every expandable settings section closed by default when entering the Settings page.
- Explicitly out of scope: changing settings values, category order, search matching/results, controls or callbacks, persistent settings storage, route/page geometry, themes, CAN/vehicle signals or hardware integrations.

## Starting state and cause

- Current observed behavior: the first accordion in each Settings category opened automatically.
- Evidence and root cause:
  - `SettingsScreen.kt` seeded an initial expanded-section key for each of the six categories: `display-home-editor`, `media-source`, `alert-voice-engine`, `language-interface`, `navigation-app` and `vehicle-odometer`.
  - Three settings sections in `SettingsSectionsPartB.kt` also retained explicit `initiallyExpanded = true` overrides for Language, Navigation App and Odometer. The page-level controller currently overrides those values, but they contradicted the desired default and could reappear in standalone composition or later refactoring.
- Relevant path: `SettingsScreen` → category-scoped `SettingsAccordionController` → each `SettingsSectionBlock`; search result selection also writes the target category/section key.

## Planned result before coding

- Expected before-state: category navigation opens a default first section even though the user did not choose it.
- Expected after-state: every category begins with an empty expanded key, all sections stay collapsed until the user opens one, and returning to a category preserves only the section the user explicitly opened.
- Layout/behavior budget: no visual/layout changes to section headers, card spacing, category rail, content scroll, RTL or responsive metrics.
- Nearby behavior that must remain unchanged: one-section-at-a-time expansion, search deep links to the intended section, all setting values/callbacks, category order and backup/restore entry points.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/screens/SettingsScreen.kt`
  - `app/src/main/java/com/example/ui/screens/SettingsSectionsPartA.kt`
  - `app/src/main/java/com/example/ui/screens/SettingsSectionsPartB.kt`
  - `app/src/test/java/com/example/SettingsRedesignTest.kt`
  - `.github/workflows/build-apk.yml` (CI concurrency recovery suffix only; all Gradle commands and gates retained).
- Summary:
  - Removed the six default expanded keys. The active section key now initializes from the user's per-category map or an empty string.
  - Removed the three remaining `initiallyExpanded = true` settings overrides.
  - Preserved the category-scoped selection map and explicit search-navigation key assignment.
  - Extended the integration test to visit all six categories, verify the first section is collapsed, return to the first category and re-check, then exercise manual expand/collapse/search behavior.
  - Added a test tag to the existing horizontally scrollable weather-city row so the test can scroll its vertical parent then its horizontal child. This is test identification only; it does not change the layout.
  - Made tests scroll category chips into view before clicking them in the horizontally scrollable compact category rail.
- Rejected approach: no blanket reset on every recomposition/category switch (that would erase a user's in-session choice); no change to the shared accordion component's expansion mechanics; no default-open exceptions.

## Invariants checked

- [x] No changes to saved settings values or persistence.
- [x] Six category order and category navigation retained.
- [x] Explicit user expansion/collapse remains functional.
- [x] Search-result navigation still opens the exact matching section.
- [x] Arabic RTL and supported languages unchanged.
- [x] Four themes and compact-screen behavior remain covered by existing Settings integration coverage.
- [x] Global alert banner, navigation rail, CAN, media, Bluetooth and hardware interfaces untouched.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused settings tests | Build Android APK run #1164 | `settingsAccordionAndSearchNavigateToTheExactGroup`, `fixedWeatherCityPersistsCoordinatesAndDisablesVehicleGpsMode` and `remoteKeySensitivityAppearsOnlyWhenTheExperimentalAlertIsEnabled` passed. |
| Unit/Robolectric suite | Build Android APK run #1164 | 474 passed, 0 failed. One Gradle `preDebugAndroidTestBuild SKIPPED` task line; no test was skipped. |
| Android Lint | Build Android APK run #1164 | Passed |
| Debug APK build / verification | Build Android APK run #1164 | Build, APK verification and artifact upload passed; debug APK artifact ID `17431684903`. |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50786525439; exact validated head `10aa436d10d6e27d8cd0e39a0f5519c10f021bce` | All required gates passed. Unit test report artifact ID `17431497767`. |
| Physical head unit | Real ZhongHong API 25 device | Not performed. |

## Delivery

- Branch: `fix/settings-accordions-collapsed-by-default-2026-12-21`
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/189
- PR head SHA validated: `10aa436d10d6e27d8cd0e39a0f5519c10f021bce`
- Merge commit SHA: `1ade4e9b3639b7c2ad2a5ee956674b72c8f6b5f2`
- Final main SHA verified: `1ade4e9b3639b7c2ad2a5ee956674b72c8f6b5f2`

## Remaining limitations / follow-up

- Automated tests verify default collapsed state, manual toggles, category switching and search deep links; physical head-unit touch/display behavior was not verified on the API 25 device.
