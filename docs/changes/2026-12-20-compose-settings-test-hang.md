# Change Record — 2026-12-20: keep Compose settings tests from hanging CI

## Request

- Investigate why Android CI appeared to remain active after the unit-test stage and correct the cause, not just raise the timeout.
- Keep the correction confined to test infrastructure and CI; do not modify production screensaver, audio, vehicle, USB, Bluetooth, CAN, MCU, steering-wheel, radio or navigation behavior.

## Failure evidence and source review

- On PR #174 head 7e03a6ae73be09430e4ec33a21afc058a621cd35, Build Android APK run #1073 timed out its 12-minute unit-test step. The job log showed 186 tests started and 185 passed; the only test without a terminal event was SettingsRedesignTest.fixedWeatherCityPersistsCoordinatesAndDisablesVehicleGpsMode. Lint and Debug APK assembly then succeeded despite the failed test step, adding 3 minutes 23 seconds before the overall job completed. APK verification and upload were skipped.
- The preceding run #1072 on head 82dbbaf3eb68cde2653e3cf831435036b9afbf48 similarly timed out with SettingsRedesignTest.separatedDayNightAndGaugeStyleUpdateDashboardAndResetRequiresConfirmation as its only test without a terminal event. That test passed in under one second in an earlier successful full-suite run, indicating an intermittent synchronization issue rather than a consistently slow test.
- Source review found unbounded ShadowLooper.idle() calls inside bounded waitUntil predicates and a settings test that activated the app's infinite-animation screensaver. The weather settings test also polled DataStore before its explicit screensaver dismissal. The dedicated ScreensaverThemeIntegrationTest already owns active screensaver rendering coverage with a frozen Compose clock.
- The run-level appearance of a stuck CI job had a separate workflow cause: Lint and APK assembly were explicitly configured with always(), so they continued after the unit-test timeout.

## Corrective changes

- Dismiss the MainActivity screensaver in SettingsRedesignTest @Before, before any state or DataStore wait; remove the unrelated animated-screensaver exercise from the settings regression method.
- Replace every unbounded main-looper idle in SettingsRedesignTest with idleFor(1 ms). Compose frames remain explicitly advanced where a frozen Compose clock is used.
- Add small per-test stage markers around the previously stalled weather-settings flow so a future failure identifies its exact phase in the CI console.
- Pipe unit-test output through tee to app/build/ci-unit-test-output.log and include that file in the always-uploaded test-report artifact, preserving the last emitted test event even if Gradle is terminated.
- Let Lint and APK assembly use normal success gating. The report upload still runs after a unit-test failure, but unrelated build stages no longer prolong a failed run.

## Scope and invariants

- No production Kotlin or manifest code is changed in this follow-up.
- The screensaver itself and its animation are unchanged; its visual integration coverage remains in ScreensaverThemeIntegrationTest.
- All master-volume stream/MCU synchronization and the native 0–30 scale remain unchanged.
- USB, Bluetooth, CAN, steering-wheel/MCU, radio, navigation, EQ, mute, and serial paths are untouched.

## Validation status

- Changes are prepared on PR #174; exact-head CI validation is pending. The full unit-test suite, Android Lint, Debug APK assembly, APK verification and artifact upload must all pass on the final PR head before merge.
- Physical head-unit validation is not part of this test-harness correction.


## Follow-up: stale concurrency slot

- The intermediary Build APK run #1074 on `5ff98700ba16e4bbd7622033f41e59c4195735a4` completed the full unit-test suite and uploaded 84 XML suites / 450 tests with zero failures/errors, but remained reported as `in_progress` at Android Lint with no job metadata update since 05:53:05Z. The final-head run #1075 on `f3f59890e2c886058110042374de5a2ecd24df70` remained `pending` with no jobs, showing that the stale run was holding the same concurrency slot.
- Bumped the workflow concurrency-group version to `ci-recovery-v3` so the corrected exact-head validation can run independently of the orphaned earlier group. The next run must still be checked on its exact head; neither #1074's tests nor #1075's pending state prove the final code has passed.
