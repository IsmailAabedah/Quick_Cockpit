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


## 2026-12-17 — IME-safe Compose dialogs across Android window policies

- A Compose `Dialog` owns a separate Android window. The Activity's `windowSoftInputMode` does not prove that the dialog window is configured correctly.
- For a full-width dialog, set `DialogProperties(decorFitsSystemWindows = false)` so IME insets are delivered to Compose. Apply `imePadding()` once at the dialog-window boundary and measure the form within the resulting available height.
- Do not assume the project's pinned Compose UI version will select the intended soft-input mode automatically. With `decorFitsSystemWindows = false`, API 36 testing showed the dialog inherited `ADJUST_PAN` unless explicitly configured. Set `SOFT_INPUT_ADJUST_RESIZE` through Android R/API 30, and `SOFT_INPUT_ADJUST_NOTHING` on Android S/API 31 and above. Forcing `ADJUST_RESIZE` on S+ conflicts with Compose's inset-driven window layout.
- Keep long form bodies vertically scrollable and keep confirm/cancel actions outside that scroll region. Do not solve a dialog-window issue by stacking page-wide `imePadding()` on an Activity that already uses `adjustResize`.
- Persist form values and stable selected record IDs across recomposition; resolve database entities from the current repository-backed list rather than saving entity objects.
- Keep modal and inline entry paths distinct: maintenance schedule/service, phone favorite add/edit and navigation saved-place forms use the shared dialog host; fuel entry and search fields stay in their existing inline scroll containers.
- Regression tests must inspect the actual dialog window's `SOFT_INPUT_MASK_ADJUST` value on both API 25 and API 36, and separately verify that text entry does not discard the form or its values. Passing test-text injection does not prove a real software keyboard resized the dialog; perform an emulator/head-unit IME interaction before declaring the visual behavior physically verified.


## 2026-12-16 — Floating return overlay recovery after factory/system windows

- A floating `WindowManager` view can remain drawn after an external factory/system window but lose a working touch target. Do not assume that setting `View.VISIBLE` or observing a visibility-state change restores the input channel. When the overlay returns from a hidden state, cancel any interrupted gesture and reattach the same view with its existing `LayoutParams`; preserve its persisted position and gestures. Keep a guarded update/add fallback for vendor-specific detach behavior.
- Call state and window state are not interchangeable. Incoming factory call UI may not update the head unit's known Bluetooth call-phase signal. Use the normal call-state hide/show transition when it is available, but use the already-enabled accessibility window-state events as a separate recovery signal when an external app regains focus after a covering factory/system package.
- Package-window tracking should remember only the app underneath a covering window, not the covering package. Otherwise entering a previously seen factory dialer can be mistaken for returning to the app underneath. Ignore generic `android` and `com.android.systemui` packages as return targets, clear pending return state when the launcher itself becomes active, and test both return and entry sequences.
- Do not reattach on every accessibility event or every state-flow emission. Debounce external-window recovery, skip it when the overlay is already hidden (the visibility policy owns its later reattach), and recheck `shouldBeVisible` immediately before touching WindowManager. Recovery must never bypass reverse/call suppression or restart the service unnecessarily.
- Overlay position calculations must use the same coordinate space as its `WindowManager.LayoutParams`. For `TYPE_PHONE` / `FLAG_LAYOUT_IN_SCREEN` on the legacy head unit, use the real display dimensions (with a safe resource-metrics fallback) consistently for default placement, persisted-position clamping and every drag update. Remove artificial margins when the intended behavior is full-screen movement; clamp only the button's full bounds and never snap it to an edge.
- To make an overlay less obstructive over video, change the background disk alpha rather than fading the whole `ImageView`. Preserve a fully opaque glyph and high-contrast outer/accent rings, and make the pressed fill noticeably stronger than the idle fill.
- Regression coverage should model known call-state hide/show, external-app → covering factory/system package → return, entry into the previously seen factory package, launcher return clearing, transparent/pressed appearance levels, and vertical movement to the bottom edge. A green Robolectric suite validates policy and gesture math, but does not replace a physical head-unit call/overlay interaction check.
- Validate the exact final PR head SHA. A workflow for an earlier SHA that was cancelled or still running is not a substitute. Record physical device testing as not performed unless it was actually carried out.


## 2026-12-17 — Do not build the APK for documentation-only changes

- A documentation commit can trigger the repository's normal push workflow even though it cannot change the Android binary. A downstream job that later decides to skip the build is still an unnecessary workflow/runner invocation.
- Put a narrow `paths-ignore` filter directly on both `push` and `pull_request` for `docs/**`, `.github/workflows/**` and the root `README.md`. This prevents a run from being created when every changed file is ignored.
- Keep the ignored set narrow: if even one application, Gradle, manifest, resource or asset path changes in the same commit/PR, the full tests, lint and APK gate must run. Keep manual dispatch for intentional verification, not routine documentation edits.
- Record this rule in `WORKING_RULES.md` and `CI_AND_MERGE_POLICY.md` so future edits preserve it.
