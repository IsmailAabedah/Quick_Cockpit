# Change Record — 2026-12-21: Preserve Arabic/Persian IME state while normalizing numeric input

## Request

- User's requested outcome: Fix Arabic and Persian on-screen keyboards returning to their letter layout after every digit, while retaining support for localized digits in all relevant forms.
- Explicitly out of scope: Changing keyboard apps or Android system settings, redesigning input fields/dialogs, changing displayed numeral style, changing business validation limits, or touching live vehicle/CAN data.

## Starting state and cause

- Current observed behavior: The user reported that with an Arabic or Persian keyboard, tapping a digit from its numeric sub-layout caused the keyboard to return to letters after that one digit. The English keyboard did not show the issue.
- Evidence and root cause: PR #150 had added `NumeralFormatter.normalizedInputCallback` to editable Compose fields. It normalized Arabic-Indic/Persian digits and immediately wrote the different ASCII string back into the field state from `onValueChange`. The app was therefore replacing text during the IME editing/composition cycle rather than preserving the exact string being edited.
- Mechanism assessment: Replacing in-progress composing text can invalidate the IME's current composing state. This is consistent with the language-specific layout reset reported by the user. The exact internal transition of the physical keyboard's IME was not instrumented; physical verification remains a separate check.
- Relevant input/caller paths: Fuel entry's `CompactFuelField`; maintenance schedule/service/custom-item forms; navigation saved-place and destination search; phone contacts/history and favorite editor; Settings search; App Drawer search. Numeric validation and phone-number persistence consume values downstream of those callbacks.

## Planned result before coding

- Expected before-state: Each Arabic/Persian digit is immediately replaced in Compose state with an ASCII digit. The locale-specific keyboard can lose its active numeric sub-layout.
- Expected after-state: Editable fields retain the exact localized string while typing. Numeric values are canonicalized only when parsed, validated, compared or saved. Search queries retain their typed text but use normalized derived/submitted values for matching.
- Layout/behavior budget: No layout, sizing, padding, focus, keyboard options, dialog hierarchy or RTL changes.
- Nearby behavior that must remain unchanged: Fuel/maintenance validation limits and saved model values; phone-number normalization; search matching; display numeral style; CAN/live telemetry and all hardware integrations.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/theme/NumeralFormatter.kt`
  - `app/src/main/java/com/example/ui/screens/TripAndMaintenanceScreen.kt`
  - `app/src/main/java/com/example/ui/screens/NavigationScreen.kt`
  - `app/src/main/java/com/example/ui/screens/PhoneScreen.kt`
  - `app/src/main/java/com/example/ui/screens/SettingsScreen.kt`
  - `app/src/main/java/com/example/ui/screens/AppDrawerScreen.kt`
  - `app/src/main/java/com/example/ui/screens/AppDrawerFiltering.kt`
  - `app/src/main/java/com/example/ui/screens/PhoneScreenPolicy.kt`
  - `app/src/test/java/com/example/NumeralFormatterInputTest.kt`
  - `app/src/test/java/com/example/TripMaintenanceThemeIntegrationTest.kt`
  - `app/src/test/java/com/example/MaintenanceScreenLayoutTest.kt`
  - `app/src/test/java/com/example/PhoneScreenThemeIntegrationTest.kt`
  - `app/src/test/java/com/example/AppDrawerFilterTest.kt`
  - `app/src/test/java/com/example/ui/screens/PhoneScreenPolicyTest.kt`
  - `.github/workflows/build-apk.yml` (CI concurrency recovery suffix only: v6 → v7; no test/build gate was skipped or weakened).
- Summary of the minimal change:
  - Removed `normalizedInputCallback`; no field callback now canonicalizes and writes transformed digits back while the IME is editing.
  - Added `parseInputInt` and `parseInputDouble`, which normalize localized digits immediately before numeric parsing.
  - Moved normalization of maintenance date parsing to the parse boundary. Kept Arabic decimal/grouping separators in service odometer/cost fields until parsing.
  - Preserved phone-number normalization at the existing `PhoneNumberPolicy` validation/save boundary.
  - Preserved numeric search behavior by normalizing derived search terms in App Drawer, phone filtering, Settings matching and the submitted navigation query rather than mutating text-field state.
- Rejected/reverted approach: Immediate normalization in `onValueChange` was removed. It fixes parsing but is not safe for locale-specific IME composition.

## Invariants checked

- [x] No layout or dialog geometry changes.
- [x] Arabic RTL and supported Arabic/Persian/English text-field behavior retained.
- [x] Original digits remain visible in Compose field state after localized text input.
- [x] Numeric parse/save paths still produce correct numeric values.
- [x] Phone favorite number normalization remains canonical at save/check boundaries.
- [x] Arabic/Persian digit search still matches ASCII-numbered contacts/apps.
- [x] Fuel/maintenance business rules and validation bounds unchanged.
- [x] Display numeral formatting and live vehicle/CAN data untouched.
- [x] Existing navigation, phone, media, Bluetooth, MCU and hardware integrations outside this input path untouched.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused tests | `NumeralFormatterInputTest`, fuel save flow in `TripMaintenanceThemeIntegrationTest`, maintenance and phone UI regressions, App Drawer and phone search policy tests | Passed in the complete suite |
| Unit/Robolectric suite | [Build Android APK run #50687655347](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50687655347), exact head `90a3cf37a8034630c6b7e7a3d289377acf79faa9` | 450 tests; 0 failures, 0 errors, 0 skipped |
| Android Lint | Run #50687655347 | Success |
| Debug APK build / verification | Run #50687655347 | Build, APK verification and artifact upload succeeded |
| PR CI | [Run #50687655347](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50687655347) — exact head `90a3cf37a8034630c6b7e7a3d289377acf79faa9` | All jobs and steps succeeded |
| Physical head unit | Not performed | Automated Compose/Robolectric input tests do not exercise the physical keyboard's IME layout switching |

## Delivery

- Branch: `fix/localized-ime-digit-entry-20261221`
- PR: [#181 — Fix Arabic/Persian digit entry without interrupting the keyboard](https://github.com/IsmailAabedah/Quick_Cockpit/pull/181)
- PR head SHA validated: `90a3cf37a8034630c6b7e7a3d289377acf79faa9`
- Merge commit SHA: `36ca2d156ffee45bf1c4aefc7197b867c4d7341b`
- Final main SHA verified: `36ca2d156ffee45bf1c4aefc7197b867c4d7341b`

## Remaining limitations / follow-up

- Untested behavior: Real physical typing through the Arabic/Persian keyboard on the ZhongHong head unit was not performed. The field-state tests verify that text is no longer rewritten during input; only a physical keyboard session can confirm the IME no longer changes layouts after each digit.
- Device-specific uncertainty: Third-party keyboards can implement composition and numeric-pane switching differently. This implementation avoids modifying composing text, but does not control keyboard-internal mode state.
- Known follow-up: On the head unit, test several consecutive Arabic-Indic digits and Persian digits in fuel and maintenance numeric fields, then verify the keyboard stays on the numeric pane until the user switches it manually.
