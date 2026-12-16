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

## 2026-12-16 — Launcher-wide operation feedback

- Use one typed, root-level feedback host rather than independent Snackbar/Toast calls per screen. A single host keeps position, duration, theme semantics, RTL and dismissal behavior consistent.
- Treat feedback as the result of an operation, not as a decorative tap response: success must follow confirmed persistence or a positive platform result; exceptions must map to a safe localized error; empty/no-op outcomes need their own informational result.
- Give events identity and make dismissal identity-aware. An older timer must never dismiss a newer message; suppress rapid duplicate events without suppressing a distinct operation.
- Preserve message priority while a message is visible: a short success/info event should not erase an active error/warning. Higher-priority feedback may replace lower-priority feedback immediately.
- Keep localization in a centralized message catalog (Arabic, English, Persian) and keep the host outside the weighted page layout so it overlays without shrinking the dashboard or shifting the vehicle-alert banner.
- Verify writes before success. DAO mutations should expose affected-row counts where zero rows is a meaningful no-op; preferences/file/platform writes should report whether they actually persisted/applied.
- A destructive file operation must inspect delete results and confirm the target files are gone. A loop that merely calls `File.delete()` is not evidence of success.
- Do not mirror every interaction into feedback. Repeated media transport/volume controls, live CAN/AlertEngine warnings, and commands with no hardware acknowledgement remain on their existing channels. Backup/restore keeps its detailed progress/result dialog to avoid duplicate or misleading global messages.
- Test the policy itself (localization, priority, duplicate suppression, event-safe dismissal) and the underlying result contracts (successful write, no-op, failed write/delete), not just whether the pill is visible.
- A flaky Compose/Robolectric test that leaves an asynchronous Room query running after test teardown must be rerun and investigated; do not bypass the suite. In this implementation, the first attempt exposed one such transient and the full retry passed.

## 2026-12-16 — Compose switch hit targets and pointer-test visibility

- Keep a full-row hit target for settings rows that pair descriptive text with a Material Switch; keep the Switch's own native toggle target too. Do not replace the row target with a label-only clickable sibling that leaves a dead area between label and switch.
- A tagged Compose semantics node can exist while it is outside the visible bounds of a vertically scrolling settings section. For pointer-input regression tests, target the unmerged Switch node, call `performScrollTo()`, assert it is displayed, and only then inject a real touch.
- Assert the persisted/ViewModel state transition separately from the rendered Switch state. This distinguishes a callback/persistence failure from a recomposition or semantics update failure.
- Preserve Material Switch's native interaction path. Invoke its existing checked-change callback first, then schedule the optional click acknowledgement; do not replace the Switch's toggle pipeline with a custom press/release adapter.
- Treat a workflow run cancelled by `cancel-in-progress` as a cancellation, not a code failure. Group related file and documentation changes and validate the exact final PR head SHA.



## 2026-12-16 — Notification badge tracks pending attention, not unread state

- `isRead` and event `status` represent different facts. Opening an inbox row calls `markRead`; it must not implicitly resolve or cancel an underlying event.
- Active `VEHICLE` records represent conditions that remain actionable until their producer changes their lifecycle to `RESOLVED` or `CANCELLED`. Keep them in the top-bar badge even after reading.
- Active `MAINTENANCE` and `SYSTEM` reminder/information records are read-to-dismiss for badge purposes: count them while unread, then stop counting after reading while retaining the active record in the inbox until its normal completion.
- Keep the general unread filter/count independent from the top-bar attention count. Do not use `counts(...).unread` as a substitute for the bell's pending count.
- Implement the distinction as a pure policy over existing category, status and read fields. No schema migration or mutation of `markRead` / `finishEvent` is needed.
- Regression tests should mix active read/unread vehicle events, active read/unread reminders, and terminal rows, then prove reading and resolving each type change only the intended count.
