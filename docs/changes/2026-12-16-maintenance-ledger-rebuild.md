# Change Record — 2026-12-16: maintenance ledger rebuild

## Request

- User's requested outcome: Rebuild the maintenance subsystem professionally, correcting record creation/editing, persistence, schedule calculation, factory reminders and notification synchronization.
- Explicitly out of scope: CAN decoding or signal semantics; live vehicle-alert/audio behavior owned by `AlertEngine`; destructive database migration or removal of existing service history.

## Starting state and cause

- Current observed behavior: Completed operations were appended to `maintenance_history`, but every newly entered operation replaced the maintenance item's last-service summary regardless of whether the new entry was chronologically older. Schedule editing could directly alter the stored odometer summary without correcting its history row. The history UI had no per-operation correction path and observed only the newest 2,000 rows globally.
- Evidence and root cause: `MaintenanceRepository.recordService` updated `maintenance_items` using the submitted operation rather than the newest history row; `MaintenanceTab` exposed `lastServiceOdoKm` as an ordinary edit field; `MaintenanceHistoryDao.observeAll` applied a global limit. `evaluateReminders` had no normal odometer/time-driven caller, and its unknown-schedule branch could remove a system notification even when a mileage baseline existed but the live odometer was temporarily unavailable.
- Relevant path: `MaintenanceTab → CockpitViewModel → MaintenanceRepository → Room (maintenance_items / maintenance_history)`; due-state path: `CockpitViewModel → MaintenanceSchedulePolicy → MaintenanceRepository → NotificationEventRepository + Android NotificationManager`; external factory source: `Settings.System`.

## Planned result before coding

- Expected before-state: Maintenance item summary and historical operation rows could disagree; backfilled operations could roll back the active schedule; history rows could not be corrected individually; due notifications could remain stale or be evaluated only on limited lifecycle paths.
- Expected after-state: History is authoritative for completed service operations. The item's last-service date/odometer are rebuilt from the newest history row. Schedule settings are separately editable. New records include service details and next intervals; a specific historical row can be corrected. Reminder evaluation uses the selected fresh odometer, runs on odometer changes and hourly calendar checks, and preserves unknown state when data is stale/unavailable.
- Nearby behavior that must remain unchanged: Room data retention and backup compatibility; factory settings as a distinct reminder source; notification inbox semantics; all CAN and live AlertEngine behavior.

## Implementation

- Files changed: `AppDatabase.kt`, `MaintenanceRepository.kt`, `TripAndMaintenanceScreen.kt`, `CockpitViewModel.kt`, `MainActivity.kt`, `MaintenanceRepositoryNotificationTest.kt`, `MaintenanceScreenLayoutTest.kt`, `PROJECT_MAP.md`, this change record, and `docs/LESSONS_LEARNED.md`.
- Summary: Added stable latest-history queries and unbounded history observation; made last-service values history-derived; added per-entry history correction; stopped direct editing of the latest-service odometer; made service odometer optional without reusing the previous value; preserved state for older backfilled operations; switched factory reminders to the selected fresh odometer; added coalesced reminder evaluation on kilometre changes and hourly checks; retained events when odometer availability is temporarily lost; refreshed Android reminder payloads on meaningful state changes without repeated alert sounds.
- Database migration: None required; the table schema is unchanged.

## Invariants checked

- [x] Global alert banner and live vehicle alert ownership left unchanged.
- [x] CAN decoder, selected signal meanings, freshness logic and warning thresholds left unchanged.
- [x] Four themes and RTL/LTR string branches retained; maintenance form uses existing dialog and viewport layout.
- [x] Android 7.1.2 / API 25-compatible notification APIs retained.
- [ ] Backup restore compatibility verified by automated test.
- [ ] All changed Kotlin source and full diff reviewed.
- [ ] Unit/Robolectric tests, Android Lint and APK workflow passed.
- [ ] Physical head unit verified.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused maintenance tests | Pending |
| Unit/Robolectric suite | Pending |
| Android Lint | Pending |
| Debug APK build / verification | Pending |
| PR CI | Pending |
| Physical head unit | Not performed |

## Delivery

- Branch: `fix/maintenance-ledger-rebuild`
- PR: Pending
- PR head SHA validated: Pending
- Merge commit SHA: Pending
- Final main SHA verified: Pending

## Remaining limitations / follow-up

- Physical Android 7.1.2 head-unit notification delivery and real factory `Settings.System` values require on-device validation.
- Reminder evaluation runs while the launcher process is alive and is refreshed on resume; this change does not add a separate background worker for a force-stopped application.
