# Change Record — 2026-12-19: radio controls and station telemetry

## Request

- Move Save Favorite and the APS station-search control into the right-hand tuner controls, combining them with previous/play/next.
- Rename the visible APS action to “بحث المحطات”.
- Make station name and signal strength visible in the Radio page.
- Out of scope: MCU protocol/commands, radio repository behavior, RF seek semantics, favorites storage, USB, Bluetooth, steering-wheel mappings and CAN.

## Starting state and cause

- MediaHubScreen.RadioTab placed Save Favorite and APS above the saved-station list in the left card, while the right tuner card had a three-action transport strip.
- The station name/RDS text was rendered only when either parsed field was nonblank. When both were absent, the entire line disappeared without indicating that station metadata was unavailable.
- RadioSnapshotParser already reads RADIO_NAME, RADIO_TEXT, signlevel and HAVESIG. The UI did not render signalLevel anywhere. The signlevel numeric unit/range is not documented, so no percentage/bar interpretation is justified.

## Planned result before coding

- Preserve the two-card layout and weights: the RTL right-hand tuner card remains wider; the left-hand card contains only the saved-stations heading and list/empty state.
- Expand the existing transport strip into five equal-width actions (previous, play/pause, next, save, APS search). Keep its existing vertical height budget; compact only the labels/icons and inner spacing so no extra row consumes vertical space.
- Keep one station metadata row beneath the frequency, with station/RDS text or an explicit localized fallback, plus a raw numeric signalLevel and the existing hasSignal state.
- Maintain the same callbacks and APS enabled/start/stop logic.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/screens/MediaHubScreen.kt
  - app/src/test/java/com/example/MediaHubThemeIntegrationTest.kt
  - app/src/test/java/com/example/RadioSnapshotParserTest.kt
  - docs/PROJECT_MAP.md
  - docs/LESSONS_LEARNED.md
  - docs/changes/2026-12-19-radio-controls-and-station-telemetry.md
- Moved Save and APS search into the original right-side transport deck as actions four/five; left-side card now contains saved stations only.
- Changed the visible APS wording to “بحث المحطات” / localized equivalents; start/stop callbacks, enabled gating and repository command path remain the same.
- Always shows station metadata and a fallback string where RDS fields are empty. Shows signalLevel as the raw MCU value with a good/muted signal-presence tint only when the MCU key exists; missing telemetry is shown as a dash, not an invented zero.
- Added parser coverage and Compose geometry/callback/empty-RDS coverage.

## Invariants checked

- [x] Existing tuner, band switch, fine-tune slider and previous/play/next callbacks retained.
- [x] APS callback and enabled condition retained; only visible label/placement changed.
- [x] Favorites save/delete/tune callbacks and Room persistence path unchanged.
- [x] Media Hub USB/Bluetooth tabs, key mappings, repositories and serial paths untouched.
- [x] MCU Domain 1/4 command payloads, pacing, RadioRepository seek/APS logic untouched.
- [x] CAN, vehicle alerts, top strip, navigation and dashboard unchanged.
- [x] Arabic RTL ordering, all four palettes and alert-reduced viewport geometry passed the Compose integration tests in the full CI run.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused parser test | Included in `./gradlew :app:testDebugUnitTest --stacktrace --console=plain` under Robolectric; no separate filtered invocation | Passed as part of the full unit/Robolectric suite on exact PR head `04a7ec1a01bad559e819d458d8e263fee99a4f58` |
| Unit/Robolectric suite | Workflow #1058, `Run unit tests`: `./gradlew :app:testDebugUnitTest --stacktrace --console=plain` | Passed |
| Android Lint | Workflow #1058, `Run Android Lint`: `./gradlew :app:lintDebug --stacktrace --console=plain` | Passed |
| Debug APK build / verification | Workflow #1058, `Build Debug APK` (`./gradlew :app:assembleDebug --stacktrace --console=plain`) and `Verify APK` | Passed; APK found and uploaded as workflow artifact |
| PR CI (exact head SHA) | [Build Android APK #1058](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50507939875); exact head `04a7ec1a01bad559e819d458d8e263fee99a4f58` | All steps passed: unit/Robolectric tests, Android Lint, Debug APK build, APK verification and artifact upload |
| Physical head unit | Radio RDS/name and signal-level behavior; five-action hit targets | Not performed |

## Delivery

- Branch: feat/radio-controls-station-signal-ui-20261219
- PR: [#171](https://github.com/IsmailAabedah/Quick_Cockpit/pull/171) — merged by squash.
- PR head SHA validated: `04a7ec1a01bad559e819d458d8e263fee99a4f58`.
- Merge commit SHA: `2612b0ecec93e2fbc4c3ddf04ad7638d753d1eba`.
- Final main SHA verified at merge: `2612b0ecec93e2fbc4c3ddf04ad7638d753d1eba`; the documentation close-out commit follows separately.

## Remaining limitations / follow-up

- signlevel is displayed as the raw MCU number only when present; its unit/range and any suitable bar thresholds remain unverified. A missing key is displayed as a dash, not as zero.
- If the physical MCU does not supply RADIO_NAME or RADIO_TEXT for a tuned station, the UI will correctly show “اسم المحطة غير متاح”; the parser cannot synthesize an RDS station name.
- Physical API25 head-unit appearance, RDS availability and MCU telemetry values must be checked separately from Robolectric/CI.
