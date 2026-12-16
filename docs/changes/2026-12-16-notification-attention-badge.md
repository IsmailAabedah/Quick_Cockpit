# Change Record — 2026-12-16: notification attention badge

## Request

- User's requested outcome: make the top-bar bell count events that still need attention, rather than treating every unread event the same.
- Vehicle-condition alerts must remain counted after the user reads/opens them and leave the badge only when the condition is resolved or cancelled.
- Maintenance and system reminders must leave the badge when read or completed, while remaining in the notification inbox until their normal lifecycle ends.
- Explicitly out of scope: changing event producers, event lifecycle transitions, the notification database/schema, live alert visibility/audio, CAN parsing, Android notification posting, notification navigation, or the notification-center filters.

## Starting state and cause

- Current observed behavior: opening any notification row navigates to its target and calls `NotificationEventRepository.markRead(id)`. The top-bar bell was wired to `NotificationCenterPolicy.counts(events).unread`, so reading an active vehicle-condition event immediately removed it from the bell even though its status remained `ACTIVE`.
- Evidence and root cause:
  - `MainActivity.CockpitRoot` passed `NotificationCenterPolicy.counts(notificationEvents).unread` to `TopStatusStrip`.
  - `CockpitViewModel.openNotificationTarget` marks the clicked event as read before routing; the external-notification path also marks the keyed event read.
  - `NotificationEventRepository.markRead` changes only `isRead`; it does not change `status`.
  - `NotificationCenterPolicy.counts` correctly defines unread as active plus `!isRead`, but that general unread metric was incorrectly reused for the bell's different purpose.
  - Vehicle lifecycle changes are owned by `AlertEngine` / `NotificationEventRepository.syncVehicleAlerts`; maintenance reminder creation and completion are owned by `MaintenanceRepository` and `NotificationEventRepository.upsertMaintenanceReminder/finishEvent`.
- Relevant parent/caller/shared-component path:
  - `AlertEngine` → `NotificationEventRepository` → `notificationEvents` StateFlow → `MainActivity` → `NotificationCenterPolicy.attentionCount` → `TopStatusStrip` badge.
  - `MaintenanceRepository` → `NotificationEventRepository` → same event flow; opening from the in-app center or Android notification marks the record read but leaves its lifecycle active.
  - `NotificationCenterScreen` retains the existing All/Active/Unread/Maintenance/History filtering and read-state presentation.

## Planned result before coding

- Expected before-state: a vehicle condition and a maintenance reminder both disappear from the bell when read.
- Expected after-state:
  - `ACTIVE` `VEHICLE`: counted whether read or unread; removed only on `RESOLVED` / `CANCELLED`.
  - `ACTIVE` `MAINTENANCE` or `SYSTEM`: counted only while unread; reading removes only its badge contribution, not the event row or its `ACTIVE` status.
  - Terminal events: never counted.
  - General unread counts and the Unread filter remain based on `ACTIVE && !isRead`.
- Layout/behavior budget: preserve the existing top status strip geometry, icon position, badge placement, all filters, inbox routing, scroll anchoring, event lifecycle, and notification persistence.
- Nearby behavior that must remain unchanged: live vehicle banner/audio, AlertEngine, maintenance evaluation, Android notification intents, backups/restores, CAN/MCU and vehicle data.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/screens/NotificationCenterPolicy.kt`
  - `app/src/main/java/com/example/MainActivity.kt`
  - `app/src/main/java/com/example/ui/components/TopStatusStrip.kt`
  - `app/src/test/java/com/example/ui/screens/NotificationCenterPolicyTest.kt`
  - `app/src/test/java/com/example/TopStatusStripThemeIntegrationTest.kt`
- Summary of the minimal change:
  - Added pure `NotificationCenterPolicy.attentionCount`: count every active `VEHICLE` event, and count other active categories only while unread. Unknown categories use read-to-dismiss until explicitly assigned another lifecycle policy.
  - Connected only the top-bar badge to `attentionCount`; renamed the component parameter to `pendingNotificationCount` to prevent semantic confusion.
  - Left `counts(...).unread`, all filter logic, `markRead`, `markReadByKey`, `finishEvent`, repository producers, and database schema unchanged.
  - Added a regression sequence that checks mixed read/unread active vehicle, maintenance, system and terminal events before and after reading and vehicle resolution.
- Rejected or reverted approach: counting every active event would incorrectly keep read maintenance reminders on the bell; changing `markRead` to resolve a vehicle event would falsely claim that reading fixed the condition.

## Invariants checked

- [x] Global alert banner source and lifecycle remain owned by AlertEngine.
- [x] Top strip actions/order, badge position, and navigation rail remain unchanged.
- [x] Compact 952×600 landscape layout unchanged; no geometry edits.
- [x] Arabic RTL and supported language behavior unchanged.
- [x] Four themes/day-night behavior unchanged.
- [x] Six dashboard presets and combined navigation/trip information unchanged.
- [x] CAN, signal freshness, warning semantics and live/stale/unavailable distinctions unchanged.
- [x] Vehicle sprite interactions/overlays unchanged.
- [x] Existing notification callbacks, routes, filters, external intents, scroll anchors, and Android/MCU integrations unchanged.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused policy coverage | `NotificationCenterPolicyTest` in workflow #930 | PASS — 6 tests, 0 failures/errors |
| Unit/Robolectric suite | [Workflow #930](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49883672515), `:app:testDebugUnitTest` | PASS — 384 tests across 74 XML suites; 0 failures, 0 errors, 0 skipped |
| Top-bar integration | `TopStatusStripThemeIntegrationTest` in workflow #930 | PASS |
| Android Lint | Workflow #930, `:app:lintDebug` | PASS |
| Debug APK build / verification | Workflow #930, `:app:assembleDebug` and APK verification | PASS |
| PR CI (include run URL and exact head SHA) | Workflow #930, exact PR head `9af4f04b67bc1e87ce7fda4d225e54055adf40dd` | PASS — all workflow steps, including artifact upload |
| Physical head unit | No physical session during this cloud task | Not performed |

## Delivery

- Branch: `fix/notification-attention-badge`
- PR: [#142 — count notifications requiring attention](https://github.com/IsmailAabedah/Quick_Cockpit/pull/142) — merged by squash.
- PR head SHA validated: `9af4f04b67bc1e87ce7fda4d225e54055adf40dd`.
- Merge commit SHA: `4fbb2d7edce835cd5f96e60a27724f4eca138b74`.
- Final main SHA verified: `4fbb2d7edce835cd5f96e60a27724f4eca138b74`.

## Remaining limitations / follow-up

- No physical head-unit check was performed. The badge policy is a deterministic calculation over persisted notification fields and was covered by unit tests; actual in-car display verification remains a device-side check.
- If a future event category represents a persistent condition rather than a read-to-dismiss reminder, explicitly add that category to `attentionCount` and cover its lifecycle with a regression test.
