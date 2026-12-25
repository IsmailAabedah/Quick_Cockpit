# Change Record — 2026-12-25: trip manual controls and auto-start suppression

## Request

- User's requested outcome: preserve automatic trip creation when the car starts; after the driver chooses End & Save, show Start Trip and disable New Trip; New Trip must save the current trip and immediately create a separate trip.
- Explicitly out of scope: CAN decoding, vehicle signal definitions, distance/speed/ODO calculations, trip history deletion semantics, backup schema, and physical-device testing.

## Starting state and cause

- Current observed behavior: `TripRepository.tickOneSecond()` creates a trip whenever no active trip exists and a fresh power signal reports ACC, IGNITION_ON or CRANKING.
- Manual end called `endCurrentTrip()`, set `activeTripEntity` to null, and left the automatic-start condition true. The next one-second tick therefore created another trip immediately.
- The UI rendered Start Trip when inactive but left the old Reset Trip action enabled; the reset action could also create a trip when nothing was active.
- Evidence: `TripRepository.kt` lifecycle methods and `TripsTab` action row; `CockpitViewModel` is the action owner and passes current vehicle updates into the repository.

## Planned result before coding

- Expected before-state: manual end is followed by unintended automatic trip recreation; Reset label does not describe the operation.
- Expected after-state: manual end saves and suppresses automatic recreation for the current process/ignition session; the primary action becomes Start Trip; New Trip is disabled. New Trip is accepted only with an active trip, archives it, and creates a new zeroed active trip.
- Re-arm behavior: a fresh OFF followed by a live power-on update, or a new live transition into CRANKING, releases the suppression. A new application process begins with suppression cleared so the existing automatic-start-at-app-start behavior remains intact.
- Layout/behavior budget: retain the existing two-button row, weights, 40dp heights, spacing, card geometry, RTL order and all neighboring trip metrics.
- Nearby behavior that must remain unchanged: automatic trip start in the normal case, automatic end on fresh OFF, all trip calculations, history persistence/deletion, fuel/maintenance/TPMS tabs, backup coordination and all CAN parsing.

## Implementation

- Files changed: `TripRepository.kt`, `TripAndMaintenanceScreen.kt`, `CockpitViewModel.kt`, `MainActivity.kt`, `LocalizedStrings.kt`, `LauncherFeedback.kt`, trip lifecycle/UI/feedback tests, and this record.
- Summary of the minimal change: add repository-owned process-local manual-end suppression under the existing mutex; observe only fresh power-mode transitions already supplied by the existing vehicle-state flow; publish new-trip live metrics immediately; rename Reset to New Trip and End to End & Save in Arabic, English and Persian; disable New Trip while inactive; add lifecycle and UI regression coverage.
- Rejected approach: persistent Room/DataStore suppression was not added because it could survive a missed shutdown signal and lock out automatic starts indefinitely. No database migration or CAN pipeline edit is required.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space: untouched.
- [x] Top strip actions/order and existing navigation rail: untouched.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport: existing two-column action geometry retained.
- [x] Arabic RTL and supported language/numeral behavior: Arabic, English and Persian labels/feedback updated.
- [x] Four themes and day/night polarity: shared theme-aware button components retained.
- [x] Six dashboard presets / combined navigation + trip information: untouched.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions: decoder and vehicle pipeline untouched; re-arm accepts only fresh live power samples.
- [x] Vehicle sprite interactions/overlays: untouched.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations: verified by source review.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Unit/Robolectric suite (includes trip lifecycle, trip UI and feedback tests) | `./gradlew :app:testDebugUnitTest --stacktrace --console=plain` via CI run #1328 | Passed |
| Android Lint | `./gradlew :app:lintDebug --stacktrace --console=plain` via CI run #1328 | Passed |
| Debug APK build / verification | `./gradlew :app:assembleDebug --stacktrace --console=plain` plus APK existence verification, CI run #1328 | Passed |
| PR CI | [Build Android APK #1328](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51757036415), exact PR head `b4586481219edad37259bec99843e9fa299cf3b7` | Passed |
| Post-merge verification | [Workflow #1329](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51758325812): merged-PR validation recognized; duplicate APK build skipped | Passed |
| Local Gradle execution | Not run; repository clone was unavailable in the execution environment | Not run |
| Physical head unit | Not performed; user explicitly requested code-based implementation without vehicle testing | Not performed |

## Delivery

- Branch: `fix/trip-manual-end-suppression`
- PR: [#232](https://github.com/IsmailAabedah/Quick_Cockpit/pull/232) — merged by squash.
- PR head SHA validated: `b4586481219edad37259bec99843e9fa299cf3b7`.
- Merge commit SHA: `18ef4b70d8223261067a32039edb21c3c5aa524e`.
- Main SHA immediately after merge: `18ef4b70d8223261067a32039edb21c3c5aa524e`.
- Follow-up documentation-only commits record the successful post-merge check; they do not modify application source and are excluded from the Android build workflow by its path filters.

## Remaining limitations / follow-up

- Untested behavior: if the app remains alive but the head unit suppresses both OFF and the CRANKING transition while asleep, the app cannot infer a new ignition session from a later steady IGNITION_ON value alone. This is intentionally not guessed or replaced with a timer.
- Device-specific uncertainty: physical sleep/wake delivery of CAN callbacks was not tested.
- Known follow-up: none unless physical integration later demonstrates that the existing fresh CRANKING event is unavailable after screen wake.
