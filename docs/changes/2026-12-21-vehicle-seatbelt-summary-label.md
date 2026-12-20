# Change Record — 2026-12-21: Vehicle seatbelt summary label

## Request

- User's requested outcome: make the two short labels under the 3D vehicle unambiguous by explicitly identifying the "مربوط / غير مربوط" state as the driver seatbelt state.
- Explicitly out of scope: change to CAN decoding, raw signal polarity, seatbelt evaluation, freshness policy, alert thresholds, semantic colors, vehicle sprite rendering, door summary or any other vehicle status.

## Starting state and cause

- Current observed behavior: the two summary pills below the vehicle sprite show "الأبواب مغلقة" and only "مربوط" / "غير مربوط".
- Evidence and root cause: VehicleDetailsScreen.kt reads vehicleState.driverSeatbelt, maps BUCKLED and UNBUCKLED to strings.seatbeltBuckled / seatbeltUnbuckled, and passes the resulting short value directly to CockpitStatusPill. The localized values intentionally do not contain the signal name, so the pill is ambiguous when read independently.
- Relevant parent/caller/shared-component path: VehicleDetailsScreen → quick live summary pills → CockpitStatusPill. The screen already has strings.seatbeltTitle in Arabic, English and Persian.

## Planned result before coding

- Expected before-state: "مربوط" or "غير مربوط" displayed without naming the item.
- Expected after-state: "حزام الأمان: مربوط" or "حزام الأمان: غير مربوط". Unknown/unavailable values also retain the context, e.g. "حزام الأمان: غير متاح".
- Layout/behavior budget: preserve the same pill, typography, one-line ellipsis, weight, padding, position and row height. Use the existing localized seatbeltTitle; do not add redundant translations.
- Nearby behavior that must remain unchanged: driver-seatbelt signal source/value, live/stale/unavailable distinction, status color, door pill, notification focus border, live CAN pipeline, HUD, sprite and all other screen content.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/screens/VehicleDetailsScreen.kt
  - app/src/test/java/com/example/VehicleDetailsThemeIntegrationTest.kt
  - app/src/test/java/com/example/CockpitUiRedesignTest.kt
- Summary of the minimal change: renamed the intermediate formatted value to beltStateText and prefixed it with strings.seatbeltTitle only when rendering the seatbelt summary pill. The shared localization values and displaySignalValue formatter remain unchanged.
- Regression coverage: added a Compose integration test that checks BUCKLED, UNBUCKLED and UNKNOWN/UNAVAILABLE presentation in Arabic, English and Persian. Updated the older Arabic unavailable-state assertion to expect the now-qualified full label.
- First validation finding: the new three-language state test passed, but one older test expected the seatbelt pill text to equal only "غير متاح". The observed rendered text was "حزام الأمان: غير متاح", so that stale exact-text expectation was updated. No application behavior was weakened.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space: untouched.
- [x] Top strip actions/order and existing navigation rail: untouched.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport: integration test uses the 634×400 dp fixture.
- [x] Arabic RTL and supported language/numeral behavior: Arabic, English and Persian seatbelt labels are asserted.
- [x] Four themes and day/night polarity: no theme or day/night logic changed; existing four-theme VehicleDetails integration test remains in the suite.
- [x] Six dashboard presets / combined navigation + trip information: untouched.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions: signal path, freshness formatter and semantic colors are unchanged; unavailable wording is covered.
- [x] Vehicle sprite interactions/overlays: untouched.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations: untouched.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | VehicleDetailsThemeIntegrationTest.vehicleDetailsSeatbeltSummaryNamesTheBeltForBothStatesInEveryLanguage within the full suite | Passed for Arabic, English and Persian; buckled, unbuckled and unavailable. |
| Unit/Robolectric suite | ./gradlew :app:testDebugUnitTest --stacktrace --console=plain | 448/448 passed, 83 suites, 0 failures, 0 errors, 0 skipped. The JUnit XML artifact was downloaded and counted. |
| Android Lint | ./gradlew :app:lintDebug --stacktrace --console=plain | Passed. |
| Debug APK build / verification | ./gradlew :app:assembleDebug --stacktrace --console=plain plus workflow APK verification and upload | Build passed; verification and artifact upload passed. |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50684808941, exact head 105d73f15359a71cceda0cfd08faf64039b2bb94 | Completed successfully; unit tests, report upload, Lint, Debug APK build, verification and upload all passed. |
| Physical head unit | Not performed | Actual visual confirmation on the 952×600 API 25 head unit remains outstanding. |

## Delivery

- Branch: fix/vehicle-seatbelt-summary-label-20261221
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/179
- PR head SHA validated: 105d73f15359a71cceda0cfd08faf64039b2bb94
- Merge commit SHA: c140631b9dc27e2162311f9aebb0689d92ca7e12
- Final main SHA verified: c140631b9dc27e2162311f9aebb0689d92ca7e12

## Remaining limitations / follow-up

- Untested behavior: no automated checks remain outstanding for this change.
- Device-specific uncertainty: physical appearance and touch behavior have not been retested on the actual head unit.
- Known follow-up: install the merged APK and visually confirm that the full Arabic and Persian labels are not visually truncated in the compact status pills.
