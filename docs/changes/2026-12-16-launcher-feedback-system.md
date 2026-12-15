# Change Record — 2026-12-16: unified launcher operation feedback

## Request

- Add a consistent bottom-floating message for meaningful user operations across the launcher, including confirmations, failures, warnings and useful no-op information.
- Ensure messages are localized and truthful, and repair weak result handling where an operation could be reported as successful without a confirmed change.
- Out of scope: live vehicle/CAN/AlertEngine warnings, safety audio, repeated media transport controls, and unacknowledged hardware commands.

## Starting state and cause

- `MainActivity.CockpitRoot` collected `CockpitViewModel.toastMessage` and displayed a Material Snackbar; the flow carried only raw strings and had no type, localization contract, event identity or deduplication.
- Message coverage was inconsistent. Several persisted actions were silent, while some operations returned `Unit` or swallowed failures, so a success confirmation could not be based on a reliable result.
- Examples found in the source: trip end did not report whether an active trip was actually closed; fuel/DB delete/update calls did not expose affected-row counts; phone favorites were written with `SharedPreferences.apply()`; saved-navigation writes did not confirm persistence; maintenance row updates did not verify affected rows.
- Relevant path: screen callbacks → `CockpitViewModel` → repository/DAO/platform service → typed feedback state → root Compose host.

## Planned result before coding

- Replace the string-only snackbar channel with typed `LauncherFeedbackEvent` values and a single `LauncherFeedbackHost`.
- Display four semantic kinds: success, error, warning and information, with bounded durations, a compact bottom pill, entry/exit animation, deduplication and keyed dismissal.
- Resolve message keys in Arabic, English and Persian.
- Show success only after persistence/service results confirm it. Give no-op/empty outcomes their own information message; log technical exceptions and show safe localized text.
- Keep the host outside the weighted page column in the root measured box. Its approximate surface height is 34 dp plus small outer spacing; it must not consume page height or overlap/reposition the global vehicle-alert banner.
- Preserve all media transport silence, live vehicle alerts, hardware integrations and backup dialog progress/details.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/feedback/LauncherFeedback.kt` (new)
  - `app/src/main/java/com/example/MainActivity.kt`
  - `app/src/main/java/com/example/CockpitViewModel.kt`
  - `app/src/main/java/com/example/data/AppDatabase.kt`
  - `app/src/main/java/com/example/data/TripRepository.kt`
  - `app/src/main/java/com/example/data/MaintenanceRepository.kt`
  - `app/src/main/java/com/example/data/NotificationEventRepository.kt`
  - `app/src/main/java/com/example/data/PhoneFavoritesStore.kt`
  - `app/src/main/java/com/example/data/NavigationRepository.kt`
  - `app/src/main/java/com/example/data/AppCatalogRepository.kt`
  - `app/src/main/java/com/example/data/ConnectivityRepository.kt`
  - `app/src/test/java/com/example/LauncherFeedbackTextTest.kt` (new)
  - `app/src/test/java/com/example/data/PhoneFavoritesStoreTest.kt` (new)
  - `app/src/test/java/com/example/TripDaoDeletionTest.kt`
  - `docs/PROJECT_MAP.md`
  - `docs/WORKING_RULES.md`
  - `docs/changes/2026-12-16-launcher-feedback-system.md`
- `MainActivity` now observes one typed feedback event and composes a non-layout host over the existing measured root. The old Snackbar string collector was removed.
- `CockpitViewModel` owns localized typed event creation, per-event IDs, duplicate suppression, safe dismissal and exception logging.
- Feedback coverage includes trip lifecycle/history, fuel entries, maintenance, navigation destinations, app/radio/phone favorites, equalizer/MCU confirmation failures, permission/platform failures, reset/layout, diagnostics and floating-return service state.
- Media track/volume/source actions and live vehicle/AlertEngine notifications remain silent in this channel. Backup/restore keeps detailed progress/results in its existing dialog to avoid duplicate messaging.
- Repository truthfulness improvements: affected-row counts for trip, fuel, maintenance and notification-history mutations; explicit trip end/reset/start outcomes; synchronous checked writes for phone favorites and navigation destination lists; checked maintenance/history updates; brightness writes verify `Settings.System.putInt`; app-info/uninstall and connectivity launch helpers return whether launch succeeded.
- No Room schema version change, migration, dependency addition, CAN decoder change or live alert behavior change.

## Invariants checked

- [x] Global alert banner remains in its existing Column position and the feedback host does not consume the weighted page viewport.
- [x] Top strip actions/order and existing navigation rail are unchanged.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport considered in the overlay width/height budget.
- [x] Arabic RTL and Arabic/Persian/English message resolution are covered by a localization test.
- [x] Semantic status colors are drawn from the existing theme semantic palette; all four themes and day/night remain the source of theme colors.
- [x] Six dashboard presets and combined navigation + trip information are untouched.
- [x] CAN, freshness, warning semantics, live/stale/unavailable distinctions and AlertEngine are untouched.
- [x] Vehicle sprite interactions/overlays are untouched.
- [x] Existing callbacks, route behavior, media controls, factory integrations and MCU/Bluetooth command behavior remain unchanged except where a result was needed to report a confirmed platform launch/write failure.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused tests | `:app:testDebugUnitTest` via Build Android APK workflow | Passed on final PR head (retry attempt 2); first attempt had one transient Compose/Robolectric teardown race in `MaintenanceScreenLayoutTest` |
| Unit/Robolectric suite | `:app:testDebugUnitTest` via Build Android APK workflow | Passed |
| Android Lint | `:app:lintDebug` via Build Android APK workflow | Passed |
| Debug APK build / verification | `:app:assembleDebug` and workflow APK verification | Passed |
| Artifact upload | `quick-cockpit-debug-apk` | Passed; artifact ID `16941351542` |
| PR CI | [Run 49669662760](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49669662760), attempt 2, final PR head `20817c71fbfc96deca28cb35fe4c58e3e73d5a13` | Passed |
| Physical head unit | Not performed; no direct device session is available during cloud validation | Not performed |

## Delivery

- Branch: `feature/launcher-feedback-system`
- PR: [#139](https://github.com/IsmailAabedah/Quick_Cockpit/pull/139) (merged).
- PR head SHA validated: `20817c71fbfc96deca28cb35fe4c58e3e73d5a13`.
- Merge commit SHA: `a3064e47b3088ab98a8affdab28a10715f6bf340`.
- Final main SHA verified: `a3064e47b3088ab98a8affdab28a10715f6bf340`.
- Post-merge workflow: [Run 49671422055](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49671422055) completed successfully; duplicate full build was skipped because the exact PR head had already passed the required gate.

## Remaining limitations / follow-up

- Actual message placement/touch-through on the physical 952×600 head unit and all four themes still requires device validation. The code keeps the host outside layout and uses a compact, non-clickable surface, but a physical screenshot/touch check was not available here.
- Opening an external app/Settings screen or sending an MCU/Bluetooth command is not presented as a successful operation unless the owning API provides an accepted/confirmed result; this intentionally avoids false success messages.
- Backup/restore progress and detailed result continue to use the existing backup dialog rather than a duplicate global floating message.
