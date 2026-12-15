# Lessons Learned

This file records verified implementation lessons that should shape future maintenance and data-lifecycle work.

## 2026-12-16 — Maintenance ledger consistency

- A completed maintenance operation belongs in `maintenance_history`; the schedule row's last-service date and odometer are derived snapshot fields, not a second independently editable record.
- When a service is backfilled with an older date, preserve the newest existing service snapshot. Do not close a due reminder or acknowledge a factory reminder unless the inserted operation actually becomes the latest service.
- When a historical operation is corrected, recompute the latest snapshot from all remaining history rows ordered by service date and row ID. Edits to cost/workshop/notes alone must not move the schedule.
- An absent odometer on a new service record is meaningful. Do not silently reuse a previous operation's odometer reading.
- An unavailable or stale live odometer is not evidence that a mileage reminder is resolved. Preserve the current reminder state until a fresh selected source is available; cancel only when the schedule itself has no valid baseline or is explicitly disabled.
- The schedule configuration (kilometre/day intervals, per-item notification toggle and general notes) is distinct from the data describing one completed service operation.
- Evaluate reminders from the selected, freshness-checked odometer source. Trigger evaluation on odometer-kilometre changes, schedule/service/history mutations, application resume, and periodic calendar-time checks.
- Keep reminder evaluation idempotent and coalesce rapid vehicle-data updates. Update Android notification content for meaningful state changes, but use `setOnlyAlertOnce` to avoid repeatedly sounding the same reminder.
- Tests should assert ledger/snapshot/event lifecycle behavior, not merely that the UI dialog renders.

