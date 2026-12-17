# Change Record — 2026-12-17: Arabic and Persian digit input normalization

## Request

- User's requested outcome: Automatically convert Arabic-Indic and Persian digits entered into the fuel log, and other app input fields, to the numeric representation accepted by the app so users are not restricted to Western keyboard digits.
- Explicitly out of scope: Changing the displayed numeral style, live vehicle/CAN values, fuel validation limits/business rules, database schema, or software-keyboard/dialog layout.

## Starting state and cause

- Current observed behavior: The fuel entry form accepted input glyphs from Arabic/Persian keyboards visually but rejected otherwise valid values with messages such as “Enter a valid fuel quantity.”
- Evidence and root cause: `FuelLogTab` parsed the strings with `toDoubleOrNull()`; several maintenance fields also used `toIntOrNull()` / `toDoubleOrNull()`. The UI state retained Arabic-Indic/Persian code points rather than ASCII digits. Existing `Char.isDigit` filters accepted these characters without converting them. The existing `NumeralFormatter.formatDigits` handled output presentation only and had no input-side normalization.
- Relevant parent/caller/shared-component path: Fuel inputs use the shared `CompactFuelField`; maintenance schedule/service/custom-item fields, navigation fields, phone favorites/search, Settings search and App Drawer search each own Compose `onValueChange` handlers.

## Planned result before coding

- Expected before-state: Input state can contain Arabic-Indic or Persian digit glyphs; numeric parsing/validation may reject valid values.
- Expected after-state: Convert supported localized digits to ASCII as soon as text enters Compose state, before existing filters, validation, or persistence. Decimal/group separators from Arabic keyboards are normalized consistently.
- Layout/behavior budget: No visual/layout changes. Preserve RTL, field tags, existing input limits, filter rules, dialog trees, keyboard behavior, focus retention and all existing validation/business rules.
- Nearby behavior that must remain unchanged: Output numeral styling via `formatDigits`; live CAN and odometer source values; read-only fields; existing fuel/maintenance persistence and callback flows.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/theme/NumeralFormatter.kt`
  - `app/src/main/java/com/example/ui/screens/TripAndMaintenanceScreen.kt`
  - `app/src/main/java/com/example/ui/screens/NavigationScreen.kt`
  - `app/src/main/java/com/example/ui/screens/PhoneScreen.kt`
  - `app/src/main/java/com/example/ui/screens/SettingsScreen.kt`
  - `app/src/main/java/com/example/ui/screens/AppDrawerScreen.kt`
  - `app/src/test/java/com/example/NumeralFormatterInputTest.kt`
  - `app/src/test/java/com/example/TripMaintenanceThemeIntegrationTest.kt`
  - `app/src/test/java/com/example/MaintenanceScreenLayoutTest.kt`
- Summary of the minimal change:
  - Added `normalizeInputDigits` and `normalizedInputCallback` as shared pure input helpers.
  - Converted U+0660–U+0669 and U+06F0–U+06F9 to ASCII digits; converted U+066B to decimal point, removed U+066C grouping separator, and mapped U+2212 to minus.
  - Applied normalization at all discovered editable Compose text-field callbacks in the above screens, before existing per-field filtering and state assignment.
  - Kept `formatDigits` and all output/live-data paths unchanged.
- Rejected or reverted approach: No per-screen parser patches or save-only normalization; these would leave other fields and in-progress validation inconsistent.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space unchanged (no alert UI changes).
- [x] Top strip actions/order and existing navigation rail unchanged.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport covered by existing integration/layout tests.
- [x] Arabic RTL and supported language/numeral behavior preserved; conversion is input-only.
- [x] Four themes unchanged.
- [x] Six dashboard presets / combined navigation + trip information untouched.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions untouched.
- [x] Vehicle sprite interactions/overlays untouched.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations unchanged.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | `NumeralFormatterInputTest`, fuel input/save case in `TripMaintenanceThemeIntegrationTest`, and localized-input cases in `MaintenanceScreenLayoutTest` | Passed |
| Unit/Robolectric suite | GitHub Actions run #961, commit `1de3c86bf4fdcda669f04ef926ef061d1358123d` | 410 tests, 0 failures/errors |
| Android Lint | GitHub Actions run #961 | Success |
| Debug APK build / verification | GitHub Actions run #961 | Build, APK verification and artifact upload succeeded; artifact `quick-cockpit-debug-apk` (#17090765696, 37,917,309 bytes) |
| PR CI (include run URL and exact head SHA) | [Run #961](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49997978999) — `1de3c86bf4fdcda669f04ef926ef061d1358123d` | All jobs and steps succeeded |
| Physical head unit | Not performed | Automated tests only; no claim of physical-device verification |

## Delivery

- Branch: `fix/localized-digit-input-normalization`
- PR: [#150 — Normalize Arabic and Persian digits in text inputs](https://github.com/IsmailAabedah/Quick_Cockpit/pull/150)
- PR head SHA validated: `1de3c86bf4fdcda669f04ef926ef061d1358123d`
- Merge commit SHA: `326326de4d555f6a731e3221b0e70c505b884cdc`
- Final main SHA verified before documentation update: `326326de4d555f6a731e3221b0e70c505b884cdc`

## Remaining limitations / follow-up

- Untested behavior: Physical typing on the ZhongHong head unit keyboard was not exercised; automated Compose/Robolectric tests inject both numeral systems and verify canonical values and persistence.
- Device-specific uncertainty: A third-party keyboard may choose different punctuation characters beyond the Arabic decimal/group separators handled here.
- Known follow-up: None for the requested normalization. Future editable text fields should use `NumeralFormatter.normalizedInputCallback` so they inherit the same behavior.
