# Lessons Learned


## 2026-12-30 — Keep Dashboard and Media Hub USB playback on one local owner and queue

- The Dashboard MediaCard USB chip must not use the generic factory source-selection path. That path selects OEM Logic source 1 and starts the factory player, while the Media Hub USB page is backed by the app-owned local MediaPlayer/source-15 session. Route the dashboard chip to an explicit local Play/Resume operation and keep the existing card layout untouched.
- Reuse a live local session idempotently: an already-playing song must not restart; a paused song must resume from the same MediaPlayer position. If the session was suspended by another source, reopen the same track and seek to the saved position. On first use, start the first track in the selected folder or the full library.
- Make the selected folder app-scoped. The Media Hub's Compose state is destroyed when the user navigates away; don't use that composable lifetime as the source of truth. The factory repository's transient navigation session is separate and may be cleared on disposal without clearing the launcher-selected folder. Publish the selection in MediaState so the browser can restore the chip.
- Dashboard and Media Hub local Next/Previous must use one resolver over the latest mounted filesystem index. If the current track is in the selected folder, move within that folder. If it isn't, enter the selected scope at its first/last track according to direction. No selection means All tracks; a folder missing from a replacement USB stick must reset to All tracks. Explicit Play All clears the selected folder; Play Folder sets it.
- A local NEXT/PREV request must observe the current source-intent generation without incrementing it before scanning or waiting for the transition gate. Otherwise a quick transport tap can cancel the USB acquisition that would make the local owner available. Once inside the gate, re-check the generation and confirmed source-15 owner; any later source-selection request still invalidates stale transport work.
- Pause must capture MediaPlayer.currentPosition on the dedicated player thread at the moment Pause completes. A periodic StateFlow progress sample can lag and is not adequate as the durable resume position. Keep the controller, Logic source-15 ownership, OEM stable-pause gate, Android audio-focus checks and call/reverse interlocks as the only playback owner/safety path.
- Regression coverage must protect the same folder normalization/descendant scope for both pages, the out-of-folder directional entry rule, and persistence of the selected folder after the Media Hub clears its transient OEM navigation session. Physical head-unit verification must still confirm A2DP/factory handoff and exact resume timing; tests do not prove that OEM callback timing.



## 2026-12-30 — Preserve explicit Media Hub tab intent during source handoff

- The Media Hub's active-source-following Compose effect must not overwrite a tab the user has just selected. During a legitimate handoff, `MediaState.activeSource` may continue to report the previous route while the new route is still acquiring Logic focus and audio ownership; blindly following it causes a visible tab bounce even when the source coordinator is behaving correctly.
- Keep the requested tab pending until both the raw Logic source read-back and the resolved media owner confirm the destination. Require source 15 plus `usbLocalPlaybackActive` for local USB; Logic source 1 is only the temporary factory USB bridge and is not proof that the local player owns audio. When leaving local USB, do not release the selected destination tab until the local lease is no longer active and the resolved active source agrees.
- After confirmation, clear the pending tab and resume automatic following of external source changes. A failed or superseded request should leave the requested page visible so its current status/error can be inspected instead of unexpectedly ejecting the user back to the previous tab.
- Apply the same request-vs-observation policy to Radio, Bluetooth and AUX tab selection, not just USB. Video remains a view-only tab and does not trigger an audio-source request.
- Regression tests cover Bluetooth → USB across the factory source-1 bridge, USB source-15 ownership confirmation, USB → Bluetooth while the local lease is being released, and ordinary Radio/AUX requests. This is UI reconciliation only: do not change serial commands, A2DP, factory Binder transactions, Logic ownership, source-transition locks, Android audio focus, CAN or media playback timing.
- Automated policy tests and the final Build Android APK gate do not replace testing on the Android 7.1.2 head unit; confirm the actual visible tab remains on USB throughout the takeover and that audio still starts only after the existing ownership handshake succeeds.


## 2026-12-26 — Keep inline metadata dividers contrast-safe in both polarities

- Do not reuse the subdued `outlineVariant` + horizontal `separatorAlpha` combination for compact vertical metadata dividers. In light themes, a pale outline variant multiplied by a low alpha can disappear on real automotive displays.
- Give inline dividers their own width and polarity-specific contrast tokens, leaving horizontal section separators untouched. Use the theme's `outline` role in daylight and `onSurfaceVariant` in night mode so both select colors designed for their background polarity.
- Preserve contextual contrast when a shared divider is placed inside a semantic surface (for example, an amber door-warning pill): allow an explicit tint from the owning foreground instead of forcing the neutral surface color into that context.
- Validate actual theme color resolution across all four profiles and both day/night modes, and assert the minimum divider/background contrast as well as physical dp width. Compose geometry tests alone do not catch a low-contrast color.
- Validation outcome: PR #243 passed the single final Build Android APK gate (#1351) on head `db5f17101f80126e7b3720f8e4d2dfcaeb55d8df`; unit tests, Lint, Debug APK build, APK verification and artifact upload all succeeded. The color regression test passed for all four palettes in both DAY and NIGHT modes at ≥3:1 contrast against `colorScheme.surface`. The PR was squash-merged as `34b29c7331b223864ed4545e2a8c8927691aa9d0`. This remains automated theme-color validation, not physical-device verification; always inspect both polarities on the target head unit before declaring final visual sign-off.

## 2026-12-26 — Keep Accessibility window events out of foreground ownership

- An Accessibility `TYPE_WINDOW_STATE_CHANGED` event identifies the package/class of a topmost window; it does not prove that the launcher's Activity has stopped. IMEs and transient OEM/factory windows can emit delayed events after the Activity has resumed. Never let package identity alone start the floating-return background debounce.
- Keep two independent responsibilities: `MainActivity` lifecycle, focus regain and direct Activity input own foreground evidence; `FloatingReturnExternalWindowTracker` may use external package transitions only to recover the overlay's WindowManager touch target. Do not merge the two signals or use a package allowlist as a substitute for Activity lifecycle.
- `MainActivity.dispatchTouchEvent()` and `onKeyDown()` already funnel through `CockpitViewModel.onUserInteraction()`. That path must explicitly confirm foreground in the arbiter even when the ViewModel's own foreground mirror is already `true`; otherwise a stale controller-only background state can survive a real interaction.
- Preserve the 600 ms non-restarting lifecycle stabilization from both `onPause()` and `onStop()`; `onResume()` or direct Activity input cancels it. Focus loss and IME package events alone must never change foreground ownership. A modal opening is not a blanket hide condition; a user's dialog-close touch/key is simply valid positive Activity input.
- Regression coverage should exercise a real synthetic IME `TYPE_WINDOW_STATE_CHANGED` event while the launcher is resumed, prove that it cannot demote foreground, prove it cannot cancel a genuine `onStop()` candidate, and prove direct user interaction cancels/restores foreground before and after the debounce deadline. Keep reverse UNKNOWN/LIVE and call suppression tests intact. These tests do not replace a physical vendor-camera/IME validation.

## 2026-12-25 — Scope Compose status-label tests through the actual Text node

- The repository pins Compose BOM 2024.09.00. Do not assume newer SemanticsConfiguration convenience APIs such as getOrNull() exist in this version; the test compiler rejects APIs not present in the pinned Compose artifact.
- When a test needs to verify one label inside a reusable status pill, add an optional test tag to the actual Text node while preserving the existing container tag used for layout/visibility checks. Assert the value with the supported Compose test matcher (onNodeWithTag(..., useUnmergedTree = true).assertTextContains(...)) rather than manually walking SemanticsNode.children and configuration internals.
- Use runCatching only as a bounded waitUntil predicate for an expected asynchronous text transition, then repeat the exact matcher assertion outside the predicate so a final mismatch still fails with a meaningful test diagnostic.
- A successful application-source compile does not prove the unit-test source compiles. Confirm compileDebugUnitTestKotlin and the actual focused/full test result before claiming the UI regression is fixed.

## 2026-12-26 — Validate shared Compose refactors against source and pinned test APIs

- Treat changes to a shared composable's parameters as repository-wide API migrations. Search every call site before editing. When a component must support both a single label and a structured row (for example, `HudPill`), preserve the established text call contract and add a distinct, explicit overload/parameter for the new form; do not silently replace the old signature and then discover unrelated callers only through CI.
- A Compose function cannot be invoked from an ordinary non-composable callback such as the lambda passed to `forEachIndexed`. When emitting repeated composables from imperative code, use a normal `for` loop or a Compose-aware lazy/layout DSL. Do not move composables into a regular collection callback to reduce boilerplate.
- After inserting or moving a helper composable, inspect the complete surrounding scope and brace structure. A missing closing brace can make a supposedly file-level helper (such as a gauge unit label) a local declaration inside the preceding composable. Check the full enclosing function, not only the compiler's reported line.
- New Compose layout primitives still require their exact imports. Review imports alongside the changed call sites; a missing `Row` import in a distant screen can be the only remaining application-source compile failure after the main refactor is correct.
- The repository pins Compose BOM 2024.09.00. Use only test APIs actually present in the resolved dependency set; do not infer availability from current online examples or a newer Compose version. During this change, `SemanticsNodeInteractionCollection.filter()`, `onFirst()`, `onNode()` and `SemanticsConfiguration.getOrNull()` were unavailable in the project's test API. Prefer established matchers such as `onNodeWithTag`, `onAllNodesWithTag(...).fetchSemanticsNodes()`, and supported assertions.
- A refactor from a single joined `Text` to a multi-child `Row` changes the semantics tree and the shape of text assertions. Replace stale bullet-joined string expectations with assertions against the intended accessible row/text contract; do not assume the old single Text node still exists.
- Keep separate test hooks for separate responsibilities: retain a container tag for visibility/geometry checks and, when one label inside a reusable status component must be verified, add an optional tag to the actual label `Text`. Use `useUnmergedTree = true` only when the specific child node is intentionally needed. Avoid walking `SemanticsNode.children` or reading internal configuration values when a public matcher can assert the user-visible text.
- Diagnose test failures before relaxing assertions. Distinguish a genuine UI regression from an obsolete expectation caused by a deliberate semantics restructure, and update tests to assert the new user-facing contract while preserving accessibility coverage.
- Before the one final full Android gate, review all changed composable scopes, imports, shared-component call sites, pinned test APIs, semantics expectations and the entire diff together. A successful app-source compile alone is insufficient: unit-test source compilation and test execution must also complete before Lint/APK results can validate the change.

This sequence was exposed concretely by PR #239: #51793000619 found a composable-scope/signature problem; #51797880817 found the missing `Row` import; #51798137113 exposed stale text/semantics assertions; #51811751820 and #51812091970 used unavailable Compose test-query APIs; and #51812605101 used unavailable `SemanticsConfiguration.getOrNull()`. The consolidated correction passed the complete workflow #51816174959 on head `227a53f4fdc683a24844769700841ba3b2e828e2`. The PR was then squash-merged as `6a67794830b54a5eebdeebc81acb5fbf308cd2ab`. Automated validation did not include a physical head-unit test.



This file records verified implementation lessons that should shape future maintenance and data-lifecycle work.

## 2026-12-23 — Serialize USB playback navigation and resolve tracks by verified identity

- The ZhongHong USB AIDL surface used by this app exposes transport operations (NEXT/PREVIOUS/PLAY/PAUSE) and metadata reads, but no verified direct play-by-provider-row/path transaction. Do not fabricate an AIDL command or claim a provider row is directly playable.
- Never persist a folder's visible row indexes as transport state. A provider refresh/reorder makes those indexes stale, and a USB folder selection must not survive disposal of the USB browser and silently constrain the Dashboard. Store the selected folder path, derive membership against the current library snapshot, and clear the scope when the USB browser leaves composition or the media source changes.
- The ContentProvider query currently does not establish an order contract shared with UsbMusicService. Treat provider order as a display list and, at most, a direction hint. For multi-step navigation, use the requested NEXT/PREV direction and verify each resulting live AIDL metadata snapshot before issuing another command; never choose the shorter global-list direction for a folder-scoped NEXT/PREV.
- Resolve a tapped row against the latest provider snapshot by stable file path, not by the stale UI index. Map live playback metadata to a library row using title/name/path plus available artist/album fields. When multiple rows remain indistinguishable, return an explicit ambiguous result rather than selecting the first candidate.
- Serialize USB transport commands, player snapshot reads, library refreshes and multi-step selection behind one repository mutex. Re-query metadata between steps and stop on a transaction failure, unchanged/unconfirmed metadata, a full playlist cycle, or a bounded safety limit.
- Preserve explicit USB pause intent across delayed Binder callbacks and stale player snapshots. A metadata observation of `isPlaying=true` must not clear a user's explicit Pause override; clear that override only on a new explicit playback intent (Play/Play-Pause, track selection or transport action). Tests for asynchronous serialized commands should await the observed state/transaction with a bounded timeout rather than rely on a fixed 150–200 ms delay.
- The app must not report a track selection as complete merely because it sent a series of Binder commands. Confirm the requested track from the service's returned metadata. If the vendor service does not expose sufficient metadata to distinguish duplicate files, fail safely and record that direct selection is unsupported for that ambiguous pair.
- Regression coverage should include repeated titles with different artists/albums, indistinguishable duplicates, stale row indexes after provider reorder, missing/deleted target paths, normalized folder paths and empty/normalized playback metadata keys. A green JVM/Robolectric suite still does not prove the vendor service's queue order, timing, or Binder behavior on the physical Android 7.1.2 head unit.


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
- Keep long form bodies vertically scrollable. A pinned action row is acceptable only when it does not cause the focused field or its ancestors to be moved between conditional Compose branches as the IME changes the viewport. In the affected compact forms in this project, keep the title, fields and confirm/cancel actions in one stable vertical scroll container. Do not solve a dialog-window issue by stacking page-wide `imePadding()` on an Activity that already handles IME insets.
- Persist form values and stable selected record IDs across recomposition; resolve database entities from the current repository-backed list rather than saving entity objects.
- Keep modal and inline entry paths distinct: maintenance schedule/service/custom-item forms, phone favorite add/edit and navigation saved-place forms use CockpitImeAwareDialog; normal launcher composition renders these through the Activity-window CockpitModalOverlayHost. Fuel entry and search fields remain in their existing inline scroll containers.
- For the standalone fallback Dialog, regression tests inspect the actual window's SOFT_INPUT_MASK_ADJUST value on API 25 and API 36. Separately, test the normal Activity-hosted modal forms by opening above the compact-height threshold, touching and focusing a real field, shrinking the available viewport below the threshold, and asserting that the same field remains focused, visible and editable. Test-text injection alone does not prove real keyboard geometry; record actual emulator/head-unit interaction separately.


## 2026-12-17 — Keep IME-focused Compose fields in a stable subtree

- Root cause: the maintenance, phone-favorite and navigation save-place forms selected separate compact/regular Compose branches using the live available height. When the software keyboard reduced that height below the threshold, the focused TextField was removed from one branch and recreated under another. The field lost focus, the IME closed, the viewport grew again, and the form could flip back to its previous branch. This is a focus/composition lifecycle loop, not merely a dialog-size problem.
- Keep every focusable text field under the same composable parent chain for every IME viewport size. A height threshold such as maxHeight < 230.dp may adjust padding, spacing, typography, widths or field dimensions; it must not replace the form with a structurally different subtree, change keys, reparent fields, or conditionally remove the focused field.
- Use one stable scroll parent for the compact form. In the corrected maintenance, phone-favorite and navigation forms, the title, inputs and action row remain in one scrollable Column; only their visual metrics change as the viewport contracts.
- The maintenance fix belongs in the shared MaintenanceFormDialog, so it covers maintenance-schedule edits, custom maintenance-item creation, and service-record creation/editing. The same stable-tree rule was applied to phone favorite add/edit and navigation saved-place forms.
- Keep inline forms/search fields on their existing page scroll containers when they do not use the affected modal branch. Do not migrate fuel entry or inline search into dialogs as a workaround.
- Regression guard: on API 25 and API 36, render each affected modal at 320dp, scroll to a field, inject a real touch and assert focus, then shrink the host viewport to 124dp while that same field is focused. Assert the same semantic node remains focused and visible, and verify text can still be entered. Starting the test at an already-small height or using only performTextInput does not exercise the branch-transition failure.
- User subsequently confirmed that the merged correction resolved the previously recurring disappearing-form/keyboard behavior. The exact device context was not specified in that confirmation; keep automated test evidence and physical-device claims distinct.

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


## 2026-12-17 — Favorite menu labels must describe the next action

- A contextual menu action should say what pressing it will do, not merely repeat the current state. For favorites, show `Add to favorites` when `isFavorite == false` and `Remove from favorites` when `isFavorite == true`.
- Derive the label from the same state-bearing item passed to the action callback. Keep the toggle/persistence path unchanged unless the request explicitly includes behavior changes; this avoids splitting presentation state from the actual favorite state.
- Give each action its own localized resource/value in every supported language. Do not reuse an ambiguous one-word label such as “Favorite” for both directions.
- Regression tests should exercise both transitions (not favorite → favorite → not favorite), reopen the contextual menu after each state update, and cover every presentation mode that exposes the menu (grid and list). Verify all supported locales.
- A successful build alone is insufficient for a state-dependent menu fix: assert the actual text presented by the reopened menu and verify the callback receives the previous state in both directions.


## 2026-12-17 — Center empty states in the remaining LazyColumn viewport

- An empty-state item inside a `LazyColumn` is measured from its content by default. It therefore sits at the list's start instead of occupying the available page area.
- When the list is empty, use the item scope's `fillParentMaxSize()` on a parent container and align the existing empty-state group with `Alignment.Center`. This centers it within the list viewport that remains after the filter/header row has been measured, without guessing a fixed vertical offset.
- Keep the header/filter row outside the list and apply the fill behavior only to the empty item. Do not change the sizing or placement of actual notification rows, scroll anchors, filter state, or the global vehicle-alert banner.
- Regression tests should render the empty list at the compact 634×400 dp viewport and compare the actual empty-state group's horizontal and vertical centers with the event-list viewport's centers. Check each visual theme and assert the intended localized message is still present; a visibility-only assertion does not prove centering.

## 2026-12-17 — Normalize localized digits at consumption boundaries (corrected 2026-12-21)

- Numeric parsers such as `toDoubleOrNull()` and `toIntOrNull()` expect ASCII numeral characters. Arabic-Indic (`٠١٢...`) and Persian (`۰۱۲...`) input must still be converted before parsing, validation and persistence.
- **Correction to the original 2026-12-17 guidance:** do not normalize or replace the text inside a Compose `onValueChange` callback. Rewriting the user's in-progress text (for example, Persian `۵` to ASCII `5`) while an IME is composing can invalidate its composing state. Locale-specific keyboards may then leave their numeric sub-layout and return to letters after each digit.
- Keep the exact localized string in field state for the whole editing session. Normalize only when a completed value is consumed: numeric parsing, validation, date parsing, duplicate checking or persistence. Shared helpers such as `parseInputInt`, `parseInputDouble` and `normalizeInputDigits` belong at those boundaries, never in the field callback.
- For search fields, keep the query exactly as typed and normalize a derived comparison key or the submitted query. Do not write the normalized query back into the text field; this preserves keyboard composition while retaining matching behavior.
- Use one pure helper in `NumeralFormatter`: map U+0660–U+0669 and U+06F0–U+06F9 to ASCII `0`–`9`; map Arabic decimal separator U+066B to `.`; remove Arabic thousands separator U+066C; normalize U+2212 to `-`. Field-specific filters must retain supported localized digits and separators until the parse boundary.
- Keep input normalization separate from `formatDigits`, which is output presentation governed by the selected numeral style. Do not change gauges, historical/live vehicle values, or read-only displays.
- Regression tests should assert both sides of the contract: field text still contains the original Arabic/Persian glyphs after input, while the saved/parsed model contains the correct numeric value. Cover fuel save, maintenance numbers/date, phone favorites, and number-based search. Compose text injection proves the state/callback behavior but does not prove a physical keyboard's IME mode; record head-unit keyboard testing separately and never claim it from Robolectric alone.

## 2026-12-17 — Fuel history status is passive; classification belongs to entry creation

- A fuel history-row icon had been implemented as a toggle that rewrote FuelLogEntity.fullTank. That conflated a status indicator with an edit command, and both directions emitted the same generic “fuel entry updated” message. The visible pill already represented the current classification, but the icon's behavior made the row ambiguous.
- fullTank is not decorative: FuelAnalyticsCalculator uses consecutive full-tank markers to delimit measured full-to-full intervals, and it uses uninterrupted partial-only runs for estimates. Changing a historical marker can therefore change consumption results.
- Keep classification selection in the add-refill form: default to partial, let the user explicitly mark a refill as full, and persist the chosen flag with the new record. In history, show an explicit localized status label and a passive visual indicator derived from that saved flag. Keep deletion a separate, clearly destructive action.
- When an operation is not intended from a status icon, remove its mutation path end-to-end: composable callback/parameter, root wiring, ViewModel command, repository method, and operation-feedback enum/text. Hiding the click handler alone leaves a hidden mutation route; retaining a generic success message also preserves the original ambiguity.
- Regression coverage must prove both classifications are passed from the form, the history icon has no click action, and touching it neither adds/removes a row nor changes the saved state. Test API 25 and a modern API. Keep UI-state tests deterministic; test actual Room persistence separately rather than coupling a visual interaction test to a long-lived app database, live vehicle odometer, or hardware state.
- Compose identity matters in fixtures too: when a screen derives a sorted list with remember(fuelLogs), replace the list with a new immutable snapshot after each insertion/deletion. Mutating the same list instance can leave the remembered sorted list stale and make a correct callback look like a failed save. Match the production StateFlow snapshot behavior.
- The full workflow covers 411 tests, Android Lint, and Debug APK verification. Physical head-unit behavior was not tested as part of this change.



## 2026-12-17 — Phone page spacing, RTL dial options and alert-responsive sizing

- The page viewport is already shortened when the global alert banner is inserted above it. CockpitPageViewport then applies a height-derived geometry density (minimum 0.88) while counter-scaling fontScale. This second compression can make fixed controls and gaps disproportionately tight relative to readable text. Do not remove or overlay the banner to address the effect.
- Give the PHONE route a narrowly scoped 0.94 minimum geometry scale. This limits the second-stage geometry reduction while still allowing a measured 6% compact adjustment; keep the shared default (0.88) for all other routes. The route-specific floor must be verified with the banner present and absent, and should not be raised globally.
- On a compact split-panel screen, use independent responsive spacing tokens for toolbar-to-panel gap, gaps inside each panel, keypad row/column gaps, and Call/Redial separation. Separate the top status card from the weighted panel row with an explicit spacer; do not rely on a tiny generic Arrangement.spacedBy that also affects unrelated child pairs.
- When moving an RTL action into a row, reason from actual LayoutDirection and child order. In the number-entry row, place BasicTextField, Backspace, then MoreVert: the final MoreVert control is visually left of Delete in Arabic RTL. Test measured centers and same-row vertical bounds, not only tag presence.
- A compact search field should be constrained by a deliberate fixed responsive height and horizontal inset. Preserve its existing normalized input callback, state owner, locale behavior and test tag; add a tab-row tag so the tab/search gap can be asserted independently.
- Test both connected/disconnected phone states, alert/banner visible/hidden, and all four theme profiles. Assert actual bounds for the toolbar/panel gap, panel alignment, action order, search inset/height, keypad spacing, call-action gap and containment. Test only the PHONE route density override to ensure the shared viewport's other callers keep their default.
- The exact PR #153 head 51f5984cabc2577e700ac3a027f2a25f7dcda28e passed 412 tests (0 failures, 0 errors, 0 skipped), Android Lint, Debug APK build, APK verification and artifact upload in workflow run #50035273453. Physical head-unit interaction was not performed.


## 2026-12-17 — Align Phone compression with Dashboard's measured viewport

- The global vehicle-alert banner already reduces the weighted route viewport. `CockpitPageViewport` then applies one height-derived geometry scale and counter-scales font size. A Phone-only 0.94 minimum floor made the phone page compress less than Dashboard and the other routes, even though all pages received the same remaining viewport. Remove per-route density exceptions for layout parity unless the route has a measured reason and a regression matrix proving it.
- Dashboard's responsive grid subtracts its real outer insets/gaps and divides remaining height among weighted rows. Phone should follow the same principle: its two main cards share the weighted row, and its own control heights must fit the measured card content area. A `SpaceBetween` column alone cannot fix overflow when the sum of fixed-height children is larger than the available content height.
- The first Phone layout used very short fixed keypad keys with `Arrangement.SpaceBetween`; that left oversized gaps on a clear viewport and could still overflow when fixed children exceeded the compact card. The refinement replaces the fixed key height with a `BoxWithConstraints` budget derived from the dial card's actual inner height. Number field, four keypad rows, and Call/Redial now share that measured vertical budget with small explicit section/row gaps; the key height grows when space is available and contracts when the global alert reduces it.
- `CockpitGlassCard` already applies its content padding on all four sides. Do not stack a separate top or bottom inset on only one side of the dial/library content. Compare the first full-width row's top inset with its measured left/right card inset, and compare the dial content's bottom inset with the same value.
- The refresh control should reuse the shared `CockpitSecondaryButton` visual treatment rather than hand-drawing a border. Give it the same height and a narrower width, preserve its original enabled conditions and callback.
- If a shorter Material `TextField` clips its localized placeholder, validate actual text bounds and restore enough height rather than hiding or abbreviating the Arabic text. Here the responsive search field is 50/52/54 dp, remains below the stock 56 dp height, uses `bodySmall` single-line placeholder text and retains the 5 dp horizontal inset.
- Use the exact `OpenInNew` icon family already adopted elsewhere in the launcher for an external factory-app launch; change presentation/accessibility description only, not the existing factory-app callback.
- Regression coverage must exercise all four visual profiles × connected/disconnected × global alert hidden/visible, with measured bounds for the header/panel gap, card insets, refresh frame, search placeholder, number/menu RTL order, keypad spacing, Call/Redial bottom alignment and inner-vs-outer content inset.
- Exact PR #154 head `09df1f4f9403fa6ed18b7f09e6acfee3f30aca01` passed 412 tests (0 failures, 0 errors, 0 skipped), Android Lint, Debug APK build, APK verification and artifact upload in workflow run #50050261452. Physical head-unit testing was not performed.
## 2026-12-17 — Phone header duplication, external call UI and RTL contact alignment

- Two header shortcuts entered the factory Bluetooth app through different factory actions, but the owner observed the same factory window from both. Keep one recovery entry point: the Bluetooth settings action is still useful while disconnected, whereas the duplicate factory-dialer shortcut added no separate usable destination. Do not remove the underlying factory launch/recovery APIs when only the duplicate UI affordance is being removed.
- The vendor's factory phone app takes over the foreground call UI. A second in-launcher call-control bar cannot be reached reliably while that window owns the screen and also consumes the compact page viewport. Remove that duplicate visual surface and its call-duration-only timer state/collector; preserve the ordinary phone dial/advanced command path, pacing and call-safety behavior.
- Keep Phone Link's EasyConnected launch callback unchanged when improving its glyph. A screen-mirroring icon describes the action more clearly than a generic swap-arrows icon without changing integration behavior.
- Place connection text, live signal and battery indicators in one compact header cluster. Keep the separator conditional on both readings so missing telemetry is not presented as a complete pair.
- In RTL contact rows, apply `TextAlign.End` to the number's text region rather than moving the call/favorite controls. Keep the name on the row above, the dial hit area intact and the favorite action as a separate sibling. Regression tests should compare real bounds to prove the number is right-aligned and below the name while both actions remain left.
- Compose merges semantics for a clickable row. If a test needs bounds for a nested text/icon tag, query `useUnmergedTree = true`; separately assert the parent clickable action in the merged tree when that is the behavior under test. Update all repository-wide test call sites and UI expectations when a composable API or visible button is removed. A focused screen test alone will miss external test call sites and broad navigation expectations.
- Validate the exact PR head. The final gate for PR #152 passed 412 tests (0 failures, 0 errors, 0 skipped), Android Lint, Debug APK build and APK verification/upload. Physical head-unit interaction was not performed.


## 2026-12-17 — Phone screen spacing, keypad sizing and favorite footer

- A semantic bounds test for an inset must tag the outer surface before any internal padding modifier. A tag placed after `padding(start/end)` measures the reduced content child, not the frame; it creates a false top-versus-side mismatch even when `CockpitGlassCard` padding is symmetric.
- The Phone cards get their uniform inner frame from `CockpitGlassCard(contentPadding = ...)`. The prior extra `panelTopInset` and `dialPanelBottomInset` were stacked on top of that padding, making the top and bottom look heavier than the side margins. Use only the shared card padding for the first row and bottom edge in both cards.
- The dialer must budget painted controls and interactive hit areas separately. The Call/Redial visuals follow the active theme's `controlHeight`, but their parent row reserves 48 dp and is measured independently from clickable children. Tests use that non-clickable parent as the layout boundary; a child semantics rectangle can extend beyond its painted shape.
- The keypad must not use `Arrangement.SpaceBetween` with fixed-height keys or a manually subtracted height followed by a minimum floor. Keep the number field and 48 dp action row as explicit sections, then give the remaining `ColumnScope.weight(1f)` region to four keypad rows that each use `weight(1f)`. This fills the actual card remainder and contracts with the global alert without a forced floor that can overflow.
- Keep keypad keys as fixed-fill themed surfaces with the shared `touchFeedbackClickable` modifier rather than Material `OutlinedButton`; its 40 dp component minimum can override a smaller weighted row. Retain the profile outline/fill, pressed overlay, LTR digit order and click acknowledgement.
- Scope `LocalMinimumInteractiveComponentSize` only to the number-entry controls and the separately reserved action row. Do not use it around the complete dialer, because it can silently alter the measured height budget of unrelated children.


- Increase the number-entry row and keypad typography together with key heights; keep the digits in their left-to-right keypad sequence and preserve the existing dial-number state, confirmation flow, safety gate and callbacks.
- Use `CockpitSecondaryButton` for the factory-app and Phone Link shortcuts so both receive the shared theme border/fill/corner treatment. Preserve the factory recovery action while disconnected and Phone Link's existing connection/address enable gate.
- The Refresh width can grow modestly without changing neighboring tab equality: keep Contacts, History and Favorites on equal weights, and give Refresh a fixed width that remains smaller than each tab but larger than its previous 30/34 dp square footprint.
- Render favorites without the redundant heading and saved-on-device helper line. Put Add at the physical bottom-left and the count at the physical bottom-right in an LTR-anchored footer row, while leaving the favorite list in the weighted viewport above it. Give the count a deliberate minimum text width so the Arabic label is not measured or clipped down to only its leading numeral.
- Regression guard: verify symmetric top/side and bottom/side insets for both cards, equal weighted keypad-row heights and containment, the reserved 48 dp action parent and each clickable child's containment, the alert-visible/hidden matrix across all four themes and both connection states, equal tab widths with a larger-but-narrower Refresh, and the footer's left/right and bottom anchoring. Check that the old favorite strings are absent and Add/Edit still call the original state handlers. Do not claim physical head-unit validation from Robolectric.

## 2026-12-18 — Circular speedometer uses the measured header centre lane

- The old speed tile gave the circular gauge only the weighted space below the entire heading row. The title and source badge occupy opposite sides of that row, so the unused middle above the dial was discarded.
- Measure the localized title and source badge as separate children. Size the centred lane using the wider measured side plus a clearance on both sides; use `placeRelative` so the arrangement remains correct in Arabic/Persian RTL and English LTR. Never estimate word widths from character counts.
- The requested upper reference is the **top edge of the header row inside the card's content padding**, not the outer card edge and not the bottom of the header. The fixed gearbox surface's top is the lower reference. Centre the circular gauge viewport between these measured coordinates.
- If the horizontal lane is below the safe minimum, stack the dial after both header items. Keep a bounded gear slot at the bottom; when a very short card cannot reserve the usual 32 dp, contract the slot only after preserving minimum space for the measured header. Use the actual weighted card constraints so a visible global alert naturally recomputes the geometry.
- Scope the custom subcomposition to `GaugeStyle.CIRCULAR` only. Preserve the existing non-circular Column, spacing, padding, gauge, gearbox and `touchFeedbackClickable` callback path unchanged.
- Regression checks assert the visible circular dial bounds, not only its wide layout rectangle; compare the circle against both actual header item bounds and the gearbox surface. Cover all four visual profiles, Arabic/Persian/English placement, a narrow stacked fallback, an alert-reduced viewport, and unchanged non-circular styles. Use the density actually installed by the test fixture.
- Physical device rendering remains a separate acceptance check; a passing Compose/Robolectric suite cannot establish the final appearance on the 952×600 head unit.


## 2026-12-18 — Keep the global alert banner inside the route-content column

- The former root `Column` placed the full-width alert banner above the page viewport. Because the navigation rail and route screen shared that viewport in a `Row`, the banner crossed the rail's horizontal area and its height reduced the shared viewport, compressing the rail as well as the page.
- Keep a full-height measured page shell beside the existing rail. Measure the shell after the top status strip, provide its metrics to the rail without applying the route's compact density, and place the alert at the top of the route-content `Column`. A nested measured `CockpitPageViewport` below the banner then consumes only route height.
- Do not use a guessed width, fixed x-offset or hardcoded rail width. Derive the banner width from the actual weighted route-content column. Preserve the old route width metrics when a nested viewport becomes horizontally narrower by passing the measured full-shell width as its metrics width override. Keep the banner on the pre-existing root metrics so its visual treatment does not change.
- Regression tests should use RTL explicitly and compare banner, route-column, rail and shell bounds. Toggle the banner off and prove the rail bounds remain stable while the route viewport regains the reserved height. Cover compact head-unit geometry and keep physical-device validation separate from Robolectric evidence.


## 2026-12-18 — Keep launcher master volume on the factory STREAM_MUSIC path

- Root cause: the launcher previously wrote MCU Domain 2 `SYS_VOL` directly, but the factory physical-volume-key path reads Android `AudioManager.STREAM_MUSIC`, adjusts that stream, and its `VOLUME_CHANGED_ACTION` receiver mirrors the stream value back into `SYS_VOL`. A stale Android stream could therefore overwrite the launcher's newer MCU value on the next steering-wheel volume-key press.
- On the verified `aosp_zh_dragon` / ProductId 1 path, route only the launcher's `SYS_VOL` control through `MasterVolumeCoordinator`: set and read back `STREAM_MUSIC`, then wait for a fresh MCU Domain 2 `SYS_VOL` read to confirm the factory mirror. Do not call SystemState2 volume setters/notifications as a substitute; those update broker/cache state, not the Android source stream.
- Android does not emit a volume-change broadcast when the requested stream value is already current. In that no-op branch only, read MCU first and use the existing confirmed `SYS_VOL` write if the MCU value differs. Never use a direct-MCU fallback after changing `STREAM_MUSIC`; a missing factory mirror must remain a visible failed confirmation instead of recreating the source mismatch.
- Treat broker `notifyVOL` / SystemState2 volume updates as a debounced signal to re-read MCU Domain 2, not as a value to copy into launcher state. MCU read-back remains the authoritative displayed value. Serialize app requests and refreshes to avoid overlapping slider writes and delayed physical-key notifications.
- Restore is a multi-step consistency operation: after the existing MCU snapshot restore is confirmed, align `STREAM_MUSIC` to restored `SYS_VOL`, then reapply the original `SYS_MUTE` snapshot. The factory receiver intentionally clears MCU mute when a stream-3 volume change occurs; without the final mute restoration, an audio restore could silently lose its saved mute state.
- Preserve the separate audio paths: Bluetooth call volume uses `STREAM_VOICE_CALL` / `SYS_BTVOL`, navigation uses its own stream / `SYS_GPSVOL`, and Bluetooth serial/USB/media-source logic is not involved. Do not intercept or replay steering-wheel volume keys. The factory's normal behavior of unmuting after a master-stream change remains unchanged.
- Regression tests should cover changed-stream factory mirroring, no-op reconciliation and no-op equality, unavailable MCU reads, stream maximum bounds, lack of direct-write fallback on mirror failure, debounced broker refresh, 0–30 clamping, and post-restore stream/mute consistency. A passing unit/Robolectric/CI run does not prove physical Binder/factory receiver behavior on the head unit; record device testing separately.


## 2026-12-18 — Avoid JVM setter collisions in Kotlin test doubles

- A mutable Kotlin property such as `var volume: Int` generates a JVM setter named `setVolume(int)`. If the same fake class implements an interface with a method of that name and signature, the test source fails with `CONFLICTING_JVM_DECLARATIONS` before any test executes.
- Give fake-state properties names that describe their role but do not duplicate interface mutators, for example `currentValue` when the interface already exposes `setVolume(value)`.
- When a CI test step fails, inspect the compiler/test log and identify whether tests actually started. A compile-time failure is not a behavioral test failure; fix the test double at its source, then rerun the full test task.

## 2026-12-18 — Validate CI against the exact final pull-request head

- A commit pushed while an earlier PR workflow is running can leave multiple workflow runs associated with different commit SHAs. The older run may fail even after its specific source issue has been corrected in a newer commit.
- Before accepting or diagnosing a result, compare the workflow run's `head_sha` with the current PR head SHA. Only a completed successful run for the exact final head validates that PR version.
- Do not merge based on an earlier run's green Lint/build steps if its unit tests failed, and do not report an older run's failure as the result for a corrected head. Wait for the exact-head gate to complete.

## 2026-12-18 — Batch related GitHub edits before triggering CI

- For one implementation task, prepare and review the complete set of related file changes, then commit them together (tree/commit or one coherent PR update) rather than creating a separate contents-API commit for each file.
- Sequential single-file commits create avoidable commit noise, repeatedly update the PR head and can queue obsolete CI runs. They also make it harder to distinguish the final validation result from runs against intermediate states.
- Preserve separate commits only when they represent genuinely independent, reviewable changes or when a correction is intentionally isolated after a failed validation.

## 2026-12-18 — Preserve all saved audio state when synchronizing the master stream

- On the verified factory path, changing Android `STREAM_MUSIC` causes the factory receiver to mirror `SYS_VOL` and clear `SYS_MUTE` when mute was active. That side effect is factory behavior, not an extra mute action from the launcher.
- A restore operation that aligns `STREAM_MUSIC` after restoring the MCU snapshot must reapply the snapshot's original `SYS_MUTE` value afterward; otherwise, restoring the volume can silently undo the user's saved mute setting.
- Keep this sequence explicit and ordered. Future restore regression coverage should assert both the final stream/`SYS_VOL` value and the final saved `SYS_MUTE` value, including the already-aligned stream no-op case. Do not infer mute preservation merely because the volume read-back succeeded.

## 2026-12-18 — Keep the audio-control toolbar outside the scrollable body

- The Media Hub audio panel owns a fixed title/back row and a separate weighted AudioControlScreen scroll body. Keep the toolbar outside the inner verticalScroll; moving it into the body makes the back action disappear while the user adjusts lower controls.
- Keep master volume limited to the title/value/mute row and the minus/slider/plus row. The 0–30 range remains enforced by AudioControlPolicy; continue to send the established SYS_VOL path and do not reintroduce a separate MCU volume writer.
- Preset profiles are enum-backed settings mapped only to the already-confirmed bass, SYS_MID and treb keys. Any new preset must stay within the existing 0–14 range and use McuRepository.applyEqPreset() so the three-band confirmation/rollback behavior remains intact. The custom equalizer is visible only for AudioEqPreset.CUSTOM.
- Reuse SettingsSectionBlock for new page-local foldable groups, with an explicit stable section key and collapsed default. Do not create a second accordion implementation or store transient open/closed state in persistent settings unless persistence is requested.
- Include the audio panel itself in compressed-viewport regression coverage: the header must keep a stable measured position while the inner body scrolls, and the control sections must remain reachable in the height left after the global alert banner.

## 2026-12-18 — Match Compose UI test assertions to the pinned test API

- Do not import an assertion extension based on a newer or different Compose UI test reference. Compile-time API availability is determined by the repository's resolved Compose BOM; assertDoesNotExist is not available through the pinned androidx.compose.ui.test package in this project.
- For absence checks, query onAllNodesWithTag(tag).fetchSemanticsNodes() and assert the returned collection is empty. This proves the conditionally composed control is removed from the semantics tree without requiring a newer assertion helper.
- For scrollable screens, call performScrollTo() before asserting a child is displayed. Also prove that scrolling actually moved the body while the fixed toolbar stayed at the same bounds; merely asserting the toolbar still exists does not exercise the pinned-toolbar requirement.
- Preserve the complete interactive hit target when replacing Material IconButton with a custom surface. Keep the visual glyph/card compact if desired, but provide a full 48 dp clickable parent and test its measured bounds.

## 2026-12-18 — Preserve physical hit targets inside compact route density

- `CockpitPageViewport` deliberately scales descendant geometry by `CockpitViewportMetrics.compactLayoutScale`. A control declared as `48.dp` inside that local density can therefore measure below 48 dp against the host density even though its source modifier says 48 dp.
- When a specific interactive target must remain at least 48 host dp, compensate its local dp size by dividing by the measured compact scale (for example, `48.dp / metrics.compactLayoutScale`). Apply this only to the target/container that owns the requirement; do not disable compact density for the whole route or enlarge unrelated controls.
- Regression coverage must compare the target's measured root bounds to the host test density, including compact-height viewports and all theme palettes. The value in source code is not proof of the final measured hit area.

## 2026-12-18 — Wait for asynchronous settings writes in Compose integration tests

- `ComposeTestRule.waitForIdle()` waits for Compose to become idle; it does not guarantee that a repository write launched on `Dispatchers.IO` has completed or that its resulting `StateFlow` update has been rendered.
- After an interaction that saves settings asynchronously (for example, selecting `AudioEqPreset.CUSTOM` through `CockpitViewModel`), wait for the observable UI result with a bounded `waitUntil` predicate. In Robolectric, advance the main looper in the predicate when the UI update is posted there.
- Prefer waiting for the actual semantic node/state over fixed sleeps. Keep the timeout bounded so a real failure still produces a useful test result.

## 2026-12-18 — Join repository test scopes before closing Room databases

- Calling `CoroutineScope.cancel()` requests cancellation but does not wait for child coroutines running on an IO dispatcher to finish. A child may still be completing a Room transaction after the test's `@After` method closes its in-memory database.
- In repository test fixtures, capture the scope's root `Job`, call `cancelAndJoin()` before closing the database, and keep database lifetime longer than every coroutine that can access it.
- When a later test fails with `UncaughtExceptionsBeforeTest`, inspect suppressed exceptions and the preceding test's teardown; the visible failure may be a leaked asynchronous operation from the prior fixture, not the test named at the top of the report.


## 2026-12-18 — Measure control spacing after compact viewport scaling

- `CockpitPageViewport` scales descendant geometry by the active compact-layout factor. A local `Arrangement.spacedBy(8.dp)` becomes only 7.04 host dp at the 0.88 minimum scale; it cannot satisfy a measured 12 dp visual-gap requirement.
- For spacing that has a minimum physical/host-dp requirement, calculate against the smallest permitted scale before choosing the local dp value. In this case 16 local dp leaves about 14 host dp at scale 0.88.
- Include the shared card content inset when calculating effective horizontal padding, then assert the actual child/card bounds in Compose tests across every design profile. Source-level padding values alone do not prove the rendered spacing.

## 2026-12-18 — Omit optional row labels instead of composing empty text

- `CockpitSwitchRow` always rendered its title `Text`, so passing an empty string removed the visible wording but still reserved a title line and kept the subtitle lower than intended.
- When a row is intentionally subtitle-only, skip the title node when `label.isBlank()`; continue rendering the subtitle, full-row click target and Switch unchanged.
- Check the call sites before changing a shared component. In the audio-panel change, the Loudness row was the only caller with an intentionally blank label; other settings rows keep their titles. Regression coverage should verify both subtitle visibility and the original switch callback/key.

## 2026-12-18 — Keep Compose test fixtures in the test's lexical scope

- A value passed as an argument to a rendering helper is not automatically visible in the caller's test body. Do not reference the helper parameter name from assertions outside that helper.
- When assertions need the initial fixture state after rendering, declare the fixture once in the test scope, pass that same instance into the render helper, and assert against that local instance. This avoids a Kotlin compile failure and guarantees the test checks the state actually rendered.


## 2026-12-18 — Require the final exact-head gate before merging a UI regression fix

- An earlier workflow attempt can fail because of a test-source compile error even when Android Lint and APK assembly pass. Fix the actual test compile error and validate the new exact head; do not infer success from partial steps or from a previous successful SHA.
- Record the final gate's exact commit SHA and each required stage: unit tests, lint, APK build, APK verification and artifact upload. Only then merge with an expected-head SHA to prevent a race against unvalidated changes.
- Keep physical head-unit validation explicitly separate from automated Compose geometry and callback tests; successful CI does not prove real MCU/Binder behavior.


## 2026-12-19 — Keep the audio enhancement heading and remove only its blank child title

- The localized "تحسينات الصوت" row is the named section heading and must remain visible. Do not remove the parent heading when the request is to remove the empty title line inside the Loudness switch row.
- For a subtitle-only feature, keep CockpitSwitchRow(label = "") and ensure the shared component does not compose a Text for that blank label. Preserve the explanatory subtitle, Switch, full-row touch target, enabled state and original SYS_LOUD mapping.
- Regression coverage must assert that the section heading exists, the obsolete/empty child title is absent, and the subtitle is vertically centred in the switch row. Checking only for a title's absence can accidentally approve removal of the entire section heading.
- For the master-volume single row in Arabic RTL, keep the order title, minus, weighted slider, plus, numeric value, then mute. A small default Row spacing is insufficient between the value badge and mute: add a dedicated 16 dp local spacer between them and assert at least 12 host dp between their measured root bounds after compact scaling.
- With the existing 4 dp Row spacing, the dedicated 16 dp spacer yields a 20 dp local separation. At the minimum 0.88 compact scale this remains 17.6 host dp; still assert the actual bounds because the measured hit/visual bounds, not source values, decide whether the gap is sufficient.
- In compact CockpitPageViewport density, Compose regression tests should measure the value-to-mute gap, plus-to-value gap, horizontal card insets, same-row alignment and slider width in the host coordinate space across all four themes.
- A layout-only correction must leave SYS_VOL, SYS_MUTE, SYS_LOUD command routes, the 0–30 range and connection gating unchanged. Do not broaden this task into MCU, Bluetooth, USB, radio, steering-wheel or CAN changes.

## 2026-12-19 — Align a subtitle with a heading that has a leading icon

- When a card places an icon-plus-title header above a subtitle-only control row, the text can appear horizontally offset even though both composables are start-aligned: the header text begins after its icon and icon/text gap, while the subtitle begins at the row's full text-column edge.
- Preserve the header icon and the switch/control position. Add an optional directional start inset to the shared row's **text column only**, defaulting to zero so existing callers remain unchanged. Calculate the inset from the header icon width + header icon/text gap - the existing row's own start padding. In this card, 19 dp + 7 dp - 4 dp = 22 dp.
- Do not pad the whole switch row to solve a text alignment issue; that would also move the switch and alter its hit target/available width.
- Regression tests should compare the actual measured text bounds at the reading-start edge (right edge for Arabic RTL; logical start for other layout directions) with a small pixel tolerance, across the four theme profiles. Keep the existing vertical-centering and callback assertions too.
- This is presentation-only: preserve the section title, switch placement, subtitle content and SYS_LOUD mapping. Physical head-unit appearance remains a separate validation step.


## 2026-12-19 — Keep backup file access platform-scoped and volume-aware

- A system document picker that does not launch on a legacy head unit is not repaired by adding broad storage privileges. Keep SAF for API 29+ (especially with a modern target SDK) and use a backup-only direct-file browser only on API 23–28, where the existing READ/WRITE runtime permissions have their legacy meaning.
- Treat restore and write permissions separately. Browsing/restoring needs read access; saving or selecting an automatic destination needs a real temporary write → fsync → read-back → delete probe. `File.canWrite()` is only a preliminary hint, never a successful write test.
- Identify removable storage by a stable logical root ID and a relative folder path. Resolve it again whenever it is browsed or an automatic job executes. Confirm that a USB mount is actually present; an empty mount-point directory is not an attached drive. When the saved volume disappears, report it as unavailable and never silently use another root.
- Keep the file browser separate from media discovery and playback. Sharing a physical path such as `/storage/udisk1` with the USB media implementation does not justify changing its scan, mount, permission, or transport lifecycle.
- Use canonical-path containment and reject traversal/symlink escapes. A restore browser should show only supported backup formats and pass selected files through the existing codec/importer; it should not become a general-purpose file manager with arbitrary file operations.
- Automatic retention is a destructive operation: delete only files bearing the application's exact generated automatic-backup prefix and suffix. Never include manually named backups or unrelated user files.
- On compact landscape screens, keep folder navigation and long lists in a weighted scroll region while the filename editor and commit actions remain fixed. Keep the editor in the same Compose subtree during IME resize, and test the actual compressed viewport rather than assuming a source-level maxHeight is enough.
- A Robolectric filesystem test proves path and archive logic, not the head unit's mount table or USB write policy. Physical validation must separately test internal storage, each USB socket, disconnect/reconnect, permissions, the keyboard and rendered Arabic RTL.

## 2026-12-30 — Use the captured Radio-specific Logic key codes, not guessed Android aliases

- Do not infer Radio steering key codes from old coordinator branches or Android keycode names. The vehicle's ZhongHong Domain 2 field capture records `(113, 0)` for Radio NEXT and `(114, 0)` for Radio PREVIOUS; USB/Bluetooth captures use `(87, sourceId)` and `(88, sourceId)`.
- Map 113 to Radio NEXT and 114 to Radio PREVIOUS only when the live Logic/optimistic source policy confirms Radio. Keep 87/88 unchanged for generic media sources; leave 89/90 (Android REWIND/FAST_FORWARD) ignored rather than repurposing them.
- The vehicle also exposes an MCU Domain 4 hard-key callback, but the factory already executes ordinary NEXT/PREV on the active source. Do not issue a second station action from that channel as well as the Logic media-button callback, or the tuner may skip twice.
- Regression tests must cover the observed 113/114 Radio values and prove they remain ignored when Radio is not the active source.

## 2026-12-26 — Make steering-wheel Radio navigation callback-time and read-back verified

- The first steering-wheel preset patch added an unsupported three-way source gate: event `extra`, raw Logic source and resolved MediaState all had to equal Radio. `LogicRepository` copies `extra` verbatim from the vendor callback, and the target-unit meaning of that value was never verified; this could silently discard every Radio NEXT/PREVIOUS event. The follow-up removed that gate, but still relied only on `MediaState.activeSource`, which is a combine-derived snapshot and can lag the Logic callback that just updated `LogicRepository.state`.
- Route only the Radio interception decision using the live Logic source first. Honor a still-current explicit optimistic source selection, and fall back to the resolved MediaState only when Logic reports NONE/UNKNOWN and the Radio tuner itself is active. A call remains higher priority. Never use `LogicMediaButtonEvent.sourceId` as an ownership gate. For every non-radio decision, preserve the original `nextCurrent()` / `prevCurrent()` calls; do not alter USB/Bluetooth repositories, mappings, or serial routes.
- Make `RadioRepository.stepToSavedPreset()` read a fresh Domain 1 snapshot before choosing the current band/frequency. Filter invalid saved frequencies, keep FM and AM separate, sort/deduplicate, wrap in both directions, and do not select the same sole preset when it is already tuned. A real target is successful only after a fresh MCU read-back reports the exact requested band and frequency; accepting the Binder write or receiving any non-null snapshot is not confirmation.
- If no different saved station is available (empty band or the single preset is already current), issue one directional RF seek and verify a stable frequency/signal. A steering-key press must not start the long full-band APS scan. Preserve the existing Dashboard/Android previous-next empty-list behavior separately: its caller may opt into the legacy seek + APS population fallback, while the coordinator's steering-wheel caller must not. The explicit Media Hub APS action stays separate. If the fresh tuner snapshot reports an active seek/APS scan, return a busy result without sending another radio command. A missing favorites DAO is a database-unavailable condition, not an empty list and must not trigger RF seek. Serialize the operation with manual tune/seek/APS through the existing radio mutex.
- When live Logic has already changed to a non-radio source but the combined MediaState still says Radio, do not call the generic transport function against that stale snapshot because its own dispatch would still seek the tuner. Wait briefly for MediaState to catch up, then invoke the unchanged generic transport call; drop only the stale transition event if the state does not resolve within the bounded window.
- Test the repository against a fake radio-only MCU port so tests exercise actual command selection and read-back, not just the pure station-order function. Cover FM/AM, wraparound, single/empty favorites, rejected/unconfirmed tune, unavailable snapshots, failed seek, busy tuner, missing DAO, Dashboard APS compatibility, and rapid sequential presses. Inject a monotonic clock for timeout-driven repository tests so virtual-time tests do not wait on wall-clock time; production defaults to `SystemClock.elapsedRealtime()`. Rethrow coroutine cancellation instead of converting it to an ordinary failure. Keep the vendor Binder transaction format and Domain IDs unchanged. Physical ZhongHong tuner behavior still requires a head-unit check; a green software test is not hardware proof.

## 2026-12-19 — Keep Media Hub radio actions with the tuner and expose raw station telemetry

- The RTL RadioTab is split into a wider tuner card on the right and a saved-stations card on the left. Keep the left card's heading and scrolling list/empty state only; do not put save/search actions back above the saved-stations list.
- The tuner actions now use one rounded two-row deck: previous/play-pause/next in the upper row and Save Current Station/APS Search directly below. Keep the secondary actions inside the same frame, use horizontal icon/label composition in their wider lower-row buttons, and size both rows from the measured remaining viewport. The prior five-in-one-row arrangement was a compact intermediate design; it is superseded by the owner's 2026-12-20 two-row instruction.
- Regression tests must assert row ordering, icon/label containment, callbacks, RTL card ownership, and that the entire frame and lower-row buttons remain within the actual tuner/content viewport in the notification-compressed state across all four themes.
- RadioSnapshotParser already reads RADIO_NAME, RADIO_TEXT, signlevel and HAVESIG; the page previously displayed only optional station details and did not render signal level at all. Always reserve one metadata row, show a localized fallback when both RDS strings are empty, and show the MCU-reported signlevel value beside its signal-presence state.
- Do not convert signlevel to a percentage or fabricate bar thresholds until the vendor's numeric range and units are verified. Preserve a separate availability flag so a missing key is not rendered as a measured zero. Parser tests should protect the vendor keys; Compose tests should assert actual text visibility, action callbacks, RTL card ownership and containment in the compressed viewport.
- Renaming the visible APS action to “بحث المحطات” is presentation-only. Preserve the existing onStartApsScan / onStopApsScan behavior, enabled condition, repository command flow, manual directional seek, favorites persistence and all USB/Bluetooth integrations.

- Test-environment lesson: parser tests that construct Android `org.json.JSONObject` must run with Robolectric. Plain local JUnit exposes the Android stub; `JSONObject.put()` throws before parser code is reached. The initial workflow exposed this, and the test was annotated with `RobolectricTestRunner` before the successful final run.
- Final verification: PR #171 passed the complete `:app:testDebugUnitTest`, Android Lint, Debug APK build, APK verification and artifact upload in Build Android APK workflow #1058 on exact head `04a7ec1a01bad559e819d458d8e263fee99a4f58`. The PR was squash-merged as `2612b0ecec93e2fbc4c3ddf04ad7638d753d1eba`.
- These checks validate Compose geometry/data rendering and software behavior, not physical RDS reception, the vendor `signlevel` scale or actual API25 head-unit touch ergonomics. Physical screen verification remains outstanding.


## 2026-12-20 — Keep radio secondary actions in a separate lower row without escaping the alert-reduced viewport

- A five-button one-row strip made the two secondary actions visually cramped and did not match the owner's requested hierarchy. Keep only previous/play-pause/next on the upper row; put Save Current Station and APS Search below them inside the same rounded deck.
- Use measured CockpitViewportMetrics for row heights and spacing. The deck is a single framed Column with two explicit row tags; secondary actions use horizontal icon/label composition to use their half-width cells effectively.
- Test the full deck and both rows against tuner-card, route-content and outer viewport bounds in the notification-compressed case, not just visibility or card containment. Preserve the existing callbacks, APS start/stop logic, favorite frequency/band/label persistence, tuning controls, metadata and USB/Bluetooth paths.
- Keep the new Arabic label “حفظ المحطة الحالية” and equivalent English/Persian strings presentation-only.


- CI test calibration for the two-row deck: the alert-compressed viewport geometry test passed. The normal-viewport test initially used an arbitrary 80 dp minimum for the frame's semantics bounds and failed even though each row and touch target had independent geometry checks. Compare the frame height to the sum of its measured rows instead of assuming the semantics wrapper includes every internal gap/inset; keep the explicit per-row touch-size and all viewport/card containment assertions.


- Follow-up CI calibration: the primary row's touch target is measured relative to its actual row height because `RadioTransportAction` applies a known 2 dp vertical inset. Assert the clickable action retains at least the row height minus the combined 4 dp inset, and separately assert it stays inside the row. This avoids an arbitrary 38 dp absolute bound that ignored the component's own padding; keep the compressed-viewport containment assertions intact.


- Radio secondary actions: horizontal save/search buttons must not inherit the 2 dp vertical content inset used by the stacked primary buttons. That inset reduced the measured clickable semantics height below the lower-row target (38 dp row measured as 34 dp). Keep the lower-row clickable area at the full row height with horizontal-only inner padding; this improves the actual hit target without increasing deck height or consuming more of the alert-reduced viewport. Keep the 36 dp regular target and 29 dp compressed target assertions.

## 2026-12-20 — Budget the Radio tuner from the actual card height, not only the route height

- A 320 dp host window can clamp a nominal 342 dp Compose fixture. The Media Hub still reserves its 64 dp compact source toolbar, then the tuner card has to fit the tuner header, frequency/metadata surface, fine-tuning controls and a two-row transport deck.
- A vertical `Column` measures later fixed-height children with the remaining constraints. When earlier tuner sections consume too much height, the transport rows can be silently shrunk even though `RadioTransportDeck` declares 40/38 dp sizes. Run #1066 diagnostics showed `row=16dp`, `save=16dp`, `search=16dp`, `frame=60dp`, `tuner=254.67dp`, `viewport=320dp`; the frame still remained inside the card and viewport.
- For the intermediate 320–350 dp host-window case, use a second-stage compact mode based on the tuner card's actual measured interior height. Reclaim space from nonessential gaps, the frequency metric inset, fine-tuning panel padding/ticks/slider/buttons and card padding. Keep the 64 dp compact toolbar, readout, station/signal metadata, fine-tuning controls and both transport rows visible.
- Keep the lower-row action height large enough in host coordinates after `CockpitPageViewport` density scaling. Do not lower the 36 dp regular hit-target assertion. The 284 dp ultra-compact notification viewport retains its separate 29 dp target and must remain inside the tuner card/outer viewport.
- Regression checks must report the actual primary/lower row and action heights plus card/frame/viewport bounds. A green containment check alone does not prove a usable hit target. This is Compose/Robolectric geometry evidence; physical API 25 head-unit banner and touch behavior remain separately unverified.

## 2026-12-20 — Pin the radio action deck and scroll only the adjustment region when alerts compress the page

- A vertical `Column` that places the tuner header, frequency/metadata, fine-tuning controls and a two-row action deck one after another can leave unused space below the deck in a normal viewport, yet squeeze or clip the lower action row when the route becomes shorter. Keeping the deck inside the same unweighted sequence does not reserve its height ahead of earlier controls.
- Keep the transport deck as a fixed-height sibling at the bottom of the tuner card and give only the tuning-controls region the remaining `weight(1f)`. Make that region internally scrollable when its natural content exceeds the measured space. This uses the spare space in normal mode, keeps the deck visible in compressed mode, and avoids dropping the tuning controls from the composition.
- Determine the second-stage compact tuner mode from the actual `RadioTab` card interior (`maxHeight < 280.dp`), not from `!metrics.isUltraCompactHeight`; the alert can put the route into the ultra-compact class while the measured tuner card still needs the second-stage spacing/readout/slider reductions.
- For a normal-state layout regression, measure the deck's left, right and bottom insets against the tuner-card bounds and assert they are equal. For the alert-compressed path, test a genuinely short `CockpitPageViewport`, keep both action rows and hit targets inside the card/viewport, reach the final fine-tuning control through the adjustment scroll region, and assert the deck's bottom coordinate does not change after scrolling. Run across all four themes.
- Preserve the existing RadioTransportDeck actions, callbacks, APS start/stop flow, seek/tuning behavior, saved-station persistence, station telemetry and USB/Bluetooth/CAN/MCU/steering integrations. Compose geometry tests do not prove physical API 25 head-unit appearance or touch feel.
- PR #173 passed the full `:app:testDebugUnitTest`, Android Lint, Debug APK build, APK verification and artifact upload on exact head `5b89c4f4a4872f263077907c4b49f0de40993024` in Build Android APK run #1069 (attempt 2): https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50549160640. It was squash-merged as `00d71346bb6378dede791061065a0001c4b3289a`.


## 2026-12-20 — Bound Robolectric main-looper drains around animated Compose content

- A Compose integration test can appear to hang inside a bounded waitUntil even when its timeout is only five seconds: the predicate itself calls Shadows.shadowOf(Looper.getMainLooper()).idle(), and the call may not return while an animated MainActivity surface is active. The test-task timeout then interrupts the entire Gradle test step rather than reporting the local wait condition.
- For MainActivity tests that poll ViewModel/DataStore state, dismiss the app screensaver before the first asynchronous wait. Use a bounded idleFor(1, TimeUnit.MILLISECONDS) to process immediate main-looper posts; advance Compose frames explicitly when a frozen Compose clock is required. Keep active screensaver animation coverage in the dedicated ScreensaverThemeIntegrationTest, not mixed into unrelated settings persistence tests.
- Preserve CI evidence when Gradle is terminated: pipe test output through tee into an artifact path and keep the report-upload step under always(). Lint and APK assembly should retain normal success gating so they do not add several minutes after a failed/timed-out unit-test step. A successful Lint or APK assembly does not override a failed unit-test gate.


## 2026-12-20 — Isolate corrected CI from a stale Actions concurrency slot

- A previous workflow run can remain reported as `in_progress` with no recent job-step updates while a newer run for the same pull-request ref remains `pending` in the same concurrency group. In that state, the new source head may be correct but its validation never starts.
- When evidence shows a stale runner is holding the group, change the workflow concurrency-group version for the recovery run rather than repeatedly polling or extending test timeouts. Keep `cancel-in-progress: true` within the new group so later commits still supersede obsolete runs.
- Verify the new run's `head_sha` equals the latest PR head and inspect its jobs; a queued or successful run on an older SHA is not validation of the current code.

## 2026-12-20 — Use a fully opaque screensaver backdrop with a quiet text-safe center

- A screensaver is a full-screen replacement surface, not a transparent tint over the launcher. Its base background must be fully opaque before any decorative artwork is drawn; translucent decorative strokes are acceptable only when they composite over that opaque base and cannot reveal the page underneath.
- Keep the central clock/date field low-luminance and visually quiet. Put metallic contours, diagonal rails and texture near the edges rather than behind the primary text.
- Keep information panels and chips on opaque dark surfaces when the background contains artwork. Verify the real background and panel stop alpha values and contrast ratios for bright clock/date text plus each profile accent.
- Preserve distinct visual identities for all four profiles while keeping every screen-saver background dark enough for readable white information, including Daylight Silver. Do not change the selected theme identity just because the screensaver uses a dark nighttime presentation.
- Avoid perpetual glow animation when it adds no information; subtle static edge detailing is sufficient and consumes less UI work.


## 2026-12-20 — Measure the rendered speed-gauge content, not only its Compose wrapper

- A test tag on the `AdaptiveSpeedometer` call site can report the wrapper's measured bounds, which include or exclude modifier padding differently from the actual gauge artwork. Do not infer the visible dial/content edge from that outer tag. Add a dedicated, style-specific visual-area tag inside each rendered non-circular gauge (and preserve the same layout alignment) before asserting its centre or clearance from the gearbox strip.
- Keep separate geometry expectations for the circular measured-layout path and the three legacy Column styles. The circular mode reserves a measured 4dp lower clearance; the non-circular content uses a small asymmetric inset to lift it 2dp while keeping at least 4dp visual clearance. Check across all four design profiles and all selectable styles.
- When a geometry assertion fails, include measured tile/header/gauge/gear-surface bounds and the expected clearance in the assertion message. This distinguishes a real layout regression from a semantics-wrapper measurement mistake and avoids guessing at offsets.
- Extend shared composables with opt-in parameters when only one screen needs a new visual treatment. For `GearSelectorStrip`, keep `boldLabels` and `fillHeight` false by default and enable them only for the home speed tile, preserving all other call sites.
- Keep the home gear strip in a fixed, measured 32dp surface, give every gear state an equal-width cell, and assert equal widths, uniform gaps and vertical centring. Test both the five valid positions and the unavailable marker path.
- CI calibration for this change: the original legacy dashboard test expected the circular gauge to touch the gearbox surface, and the first non-circular test measured the outer gauge tag rather than the visible content. Update those assertions to the new intended clearance and measure the actual inner visual area; do not remove or weaken the geometry checks. Final evidence is to be recorded against the exact PR head after the documentation update.


## 2026-12-20 — Recover a stale lint-stage Actions runner without changing build semantics

- A workflow can pass unit tests and report upload yet remain indefinitely marked as in progress at Android Lint, with no updated job/run timestamps and no downloadable live job log. Repeated polling does not recover the runner.
- When the active run is observably stale at a later gate, increment only the workflow concurrency-group recovery suffix (for example, `ci-recovery-v3` to `ci-recovery-v4`) and keep `cancel-in-progress: true`. This lets the fresh PR-head run use a separate concurrency slot rather than waiting behind the stale one.
- Do not change task commands, test timeouts or skip gates to get green. Confirm the new run's `head_sha` matches the PR head, then require unit tests, report upload, Android Lint, Debug APK build and APK verification to pass.


## 2026-12-21 — Keep vehicle showroom action tests aligned with the visible controls

- When removing a screen-level action, update every UI test that asserts its test tag or invokes it. A new focused integration test is not sufficient: older route tests and sprite-showcase tests can still encode the removed control, including repeated API 25/API 36 executions.
- Assert both sides of the intended result: the removed tag has zero nodes, while every remaining action is still visible. For a shared vehicle preview, keep separate coverage for the visible screen controls and for the sprite renderer's drag, animation, lighting and sensor behavior.
- Keep the removal scoped to the owning screen when the request is to remove a button rather than dismantle shared renderer capability. Inspect all callers before deleting a reusable composable parameter or lower-level camera/state-machine function.
- To split a row evenly, give both visible children the same Modifier.weight(1f) and the same explicit height, retaining the intended gap. Test their measured bounds (not merely their existence) across the design profiles so a wrap-content control cannot become narrower unnoticed.
- Use APIs supported by the repository's pinned Compose UI Test dependency. Here assertDoesNotExist did not compile; use onAllNodesWithTag(...).assertCountEquals(0) or inspect the fetched semantics-node count instead.


## 2026-12-21 — Name the signal before showing a terse safety-state value

- A compact status pill must identify what a value describes. Showing only "Buckled / Unbuckled" is ambiguous when the pill is viewed away from its larger screen context; prefix it with the localized signal title at the presentation boundary (for example, "Seatbelt: Buckled").
- Do not change shared dictionary values such as seatbeltBuckled or seatbeltUnbuckled to include a title. Other settings, diagnostics and alert surfaces may rely on the concise state label; qualify it only where the context needs clarification.
- Preserve the existing freshness formatter and semantic colors when adding context. Stale values must remain visibly stale, and unavailable/unknown values should still name the signal (for example, "Seatbelt: Unavailable").
- Add state-transition coverage for buckled, unbuckled and unavailable values in every supported language. When a UI label gains a prefix, update older exact-text assertions to match the full rendered label; a Compose text assertion may compare the complete node text rather than a substring unless substring matching is explicitly enabled.


## 2026-12-21 — Distinguish a configured maintenance interval from a completed service baseline

- A saved kilometer/day interval is schedule configuration; it is not evidence that maintenance was performed and is not, by itself, enough to calculate a countdown. Keep the edit-schedule and Record-service actions separate. Never create a history entry or fabricate a last-service date/odometer just to make a reminder status appear active.
- When an interval exists but its required baseline is missing, show the precise missing prerequisite (record the actual last service, add its date, add its odometer, or restore the current odometer reading). Do not label the saved interval as "Not set" merely because remaining distance/time cannot yet be calculated.
- Never let a blank Save silently clear both previously configured intervals. Keep ordinary saving available for valid intervals and for removing only one interval while another remains; clearing the whole schedule must be a distinct, explicit confirmation. State that service history and notes are retained.
- In a compact 952×600 / approximately 634×400 dp screen, place that confirmation inside the existing scrollable, IME-aware form rather than opening a second dialog. Keep one scroll parent and test that the action remains within the form's measured width and can be scrolled into view.
- `CockpitStatusPill` places its label in a child `Text` inside a non-merging `Row`. A test tag on the wrapper proves wrapper visibility only; assert label text against the visible text node (for example, `onNodeWithText`) rather than expecting `assertTextContains` on the wrapper tag.


## 2026-12-21 — Keep backup and restore stages inside one IME-aware modal

- Stacking the backup manager, a separate direct-file browser dialog and a restore-confirmation dialog creates multiple window/focus transitions on a short landscape head unit. Keep one CockpitImeAwareDialog on the default CockpitModalOverlayHost path and represent manager, browser, restore preview and restore confirmation as internal content states. Do not introduce nested Android Dialogs for the same workflow.
- On the 952×600 px / approximately 634×400 dp display, give the file/root list the weighted scroll region. Keep the filename or new-folder editor, typed operation/result panel and footer outside the LazyColumn; show only the editor needed for the current action. Keep the input field's Compose parent chain stable while the IME changes the available height. In the manager stage, likewise keep the header, status panel and footer outside the weighted content scroll.
- Use one shared typed status panel for progress and final outcomes, and keep detailed backup/restore feedback inside the owning modal rather than duplicating it in the global transient-feedback host. Disable Back/dismissal while the storage preparation or archive operation is active.
- A new folder name must be one path segment, not a relative path. Reject dot/hidden names, separators, traversal, control characters, empty/overlong names and trailing dot/space; resolve under the chosen stable root, enforce canonical containment, probe real write access, verify the created directory, and remove it if verification fails.
- Keep the archive logic in BackupRestoreCoordinator: direct File and SAF Uri inputs share archive validation, preview, module selection, restore safety snapshots and rollback. For direct manual backup creation, do not create an empty final file before archive creation; use the existing temporary-archive/verify/finalize path so a failed backup is not exposed as a valid destination.
- Regression guard: BackupDialogWorkflowTest verifies one modal remains open through direct-save preparation, progress and result, and that Back is disabled while busy, using a land-hdpi-952x600 Robolectric viewport. BackupStorageRepositoryTest covers API 25 folder creation and unsafe-name rejection. These tests do not replace a real API 25 keyboard/USB test.

## 2026-12-21 — Deduplicate lifecycle helpers and preserve neighboring screen functions during large Kotlin edits

- A broad ViewModel block replacement left two identical sets of private backup lifecycle helpers and duplicate imports. The resulting Kotlin errors cascaded into ambiguous overloads and unrelated-looking negation/operator errors. Fix the declarations at their source; do not chase each downstream ambiguity separately.
- A SettingsScreen replacement also removed the existing HomeCockpitCustomizationCard function even though the call site remained. Restore a deleted neighboring composable from the verified base source, then confirm there is exactly one definition and one intended call site.
- For multi-file GitHub contents edits, fetch the current file/blob SHA immediately before each replacement, use sequential writes for the same branch, inspect the complete PR diff, and search the edited file for required definitions/imports/call sites before relying on CI. Do not build a later replacement from a stale or partial source snapshot.
- CI recovery should change only the concurrency-group suffix when a stale slot is evidenced. Do not change Gradle commands, task semantics or test timeouts. The final gate must be tied to the exact PR head SHA, not merely a nearby commit.
- PR #185 passed all 458 unit/Robolectric tests (0 failures/errors), Android Lint, Debug APK assembly, APK verification and artifact upload on exact head 010a7faaf49cc858f447a2578d8065af5ea8d117 in Build Android APK run #1138, then squash-merged as ecc13872106b98d16f554e3de85d5016cd25291a. Physical head-unit USB/keyboard validation remains separate.

## 2026-12-21 — Test intentional visual offsets against the requested geometry

- A visual 1dp offset of the home speed gear strip intentionally moves the rendered row away from the surface midpoint. The original shared geometry helper required exact centring, so five layout cases failed even though the offset was the requested behavior. Update the assertion to encode the intended centre displacement instead of weakening or deleting the geometry check.
- Convert the dp offset to physical pixels using the test density and the same rounding behavior as Compose (`roundToInt`). Assert the measured row is displaced by exactly the rounded 1dp amount within a tight pixel tolerance. Preserve the fixed 32dp surface, equal-width cells, uniform gaps and the shared row/cell vertical alignment.
- Add explicit containment assertions for both the shifted row and every gear cell against the fixed outer surface. A centre-offset assertion alone does not prove that the visual content remains visible inside its allocated viewport, especially in narrow or compressed tiles.
- Keep the change local to `SpeedHomeTile`: its two home-tile call sites already opt in to `boldLabels = true`. Do not change the shared `GearSelectorStrip` default or unrelated callers merely to make the home labels bold.
- PR #186 initially exposed five obsolete centring assertions. After updating the geometry checks, the exact final head `9ecad97e6942528735cb9e24f0ef605a38a44e69` passed all 458 unit/Robolectric tests (84 suites; 0 failures, errors or skips; all 6 `SpeedHomeTileLayoutTest` cases passed), Android Lint, Debug APK build, APK verification and artifact upload in Build Android APK run #1145: https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50749007692. The change was squash-merged as `ffa51ac3d53c3745b63fe3c41cacd67e1f1a99eb`. Physical head-unit visual confirmation remains separate.


## 2026-12-21 — Centralize floating-return foreground ownership and stabilize background transitions

- Do not let `MainActivity.onStop()` directly make an overlay visible/hidden. An Activity stop is a background candidate; a short OEM/dialog/window transition can produce a stop/start sequence even though the user is still in the launcher.
- Give `launcherForeground` one writer. Activity start/resume and a launcher-package window event restore foreground immediately. Activity stop and external-package events share one non-restarting 600 ms candidate. Repeated false signals must not restart its deadline; generic `android` / `com.android.systemui` events must neither confirm foreground nor cancel a pending candidate.
- Do not also forward the raw foreground flag through a broad ViewModel `combine` collector. Keep settings, focus, reverse and call inputs separate from lifecycle ownership; unrelated data-flow emissions must not be able to overwrite the foreground decision.
- Put the transition debounce in one place. Once the arbiter has stabilized the policy, the native overlay service should apply its visibility transition immediately. A second show debounce creates asymmetric timing and makes it harder to reason about short hide/show flashes.
- Keep immediate suppressions intact: confirmed launcher foreground, reverse, active call and reverse-exit grace still hide the button. Preserve the separate external-window touch-target recovery path; it is not a visibility signal and must not run on every window event.
- Regression guard: test the exact deadline, repeated candidate signals, a launcher event cancelling a pending background candidate, external-package candidates using the same timer, and ignored system packages. The exact PR #187 head `5c46918e140e09a3dad01152e1879942a6c198a3` passed 465 unit/Robolectric tests (0 failures), Android Lint, Debug APK build, APK verification and artifact upload in Build Android APK run #1148: https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50767233239.
- Robolectric API 25/API 36 tests verify policy transitions, not OEM-specific WindowManager behavior. Do not claim physical head-unit resolution until the backup-modal scenario is checked on the actual device; the exact original event sequence was not captured.


## 2026-12-21 — Resolve notification deep links against measured lazy-list geometry

- A `LazyColumn` index counts its declared lazy items, not the number of records rendered inside a composite item. When a screen has a header, a composite reminder card and then database rows, the first database row starts after both preceding lazy items. Keep index mapping in a small policy with explicit named constants and regression tests; do not infer positions from nested `forEach` children.
- `animateScrollToItem(index)` makes an item visible but does not centre it. For optional centring, use the measured item size and the list's usable viewport bounds. Only issue the additional scroll when the item is smaller than the viewport and `canScrollForward` / `canScrollBackward` confirms the required direction is reachable. At the start/end of content, preserve the natural edge-aligned position instead of attempting an impossible centre. If the item fills or exceeds the viewport, leave it start-aligned.
- Some notification targets are fixed descendants inside a parent card, not lazy-list entries. Scroll the owning card and keep the leaf target's existing local highlight; do not add fake list rows or alter the page structure to force a centred position.
- A navigation effect should not depend on every value in a backing data collection when only the target identity/index and a specific initial-loading condition matter. Broad data-list keys can cancel and restart scroll work on unrelated repository emissions. Narrow effect keys and wait only for the data required to resolve the selected target.
- Regression guard: test the exact route/index mapping, measured centring offset including viewport start offset, items equal to/larger than the viewport, unreachable top/bottom centring, and actual rendered card bounds in the compact landscape viewport. PR #188 passed 474 unit/Robolectric tests (0 failed), Android Lint, Debug APK assembly, verification and artifact upload on exact head `858b9c6550d18fc6b15f625185613e5427c8b19b` in Build Android APK run #1154: https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50779136342; it was squash-merged as `5599ddad56ae3f7b75ee098268e1613eefd28319`. Physical API 25 head-unit visual validation remains separate and was not performed for this change.


## 2026-12-21 — Keep every Settings accordion collapsed on initial entry

- The six settings categories must start with an empty expanded-section key. Do not seed the first section's key as a per-category default; selecting a category is not user intent to expand its first item.
- `SettingsAccordionController` already represents the collapsed state with an empty key and allows only the selected section to expand. Keep the per-category state map so an explicitly opened section is retained when the user switches categories. Search navigation is a deliberate override and must continue to open the exact matching category/section.
- Remove any `initiallyExpanded = true` overrides from settings sections as well as removing controller-level default keys. Controller state currently takes precedence on the main page, but stale explicit defaults leave contradictory behavior for standalone composition and future refactoring.
- Regression guard: visit all six categories and assert their first `SettingsSectionBlock` is collapsed; return to the first category and assert it remains collapsed; then test explicit expand/collapse and search-result expansion. On the compact layout, scroll category chips into view before clicking them. For nested content, scroll the vertical owner row into view before scrolling its horizontal child (for example, weather-city tiles).
- PR #189 passed 474 unit/Robolectric tests (0 failures). The only `SKIPPED` log entry was the Gradle task `preDebugAndroidTestBuild`, not a test. Android Lint, Debug APK assembly, APK verification and artifact upload all passed on exact head `10aa436d10d6e27d8cd0e39a0f5519c10f021bce` in Build Android APK run #1164: https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50786525439. The PR was squash-merged as `1ade4e9b3639b7c2ad2a5ee956674b72c8f6b5f2`. Physical API 25 settings-page verification was not performed.


## 2026-12-21 — Keep Loudness bass attenuation separate from the logical EQ target

- The confirmed MCU contract exposes `SYS_LOUD` as a Boolean switch, not a numeric Loudness-strength value. Never invent a `SYS_LOUD` level key or claim the existing slider controls OEM DSP strength; use only the confirmed `bass` EQ key as an explicitly documented compensation.
- Persist the logical Bass target separately from the temporarily attenuated value sent to the MCU. Calculate each effective value from that logical target, never from the previously attenuated read-back; otherwise repeated changes compound the reduction or overwrite the user's preset/custom value.
- Before a bass-dependent operation, refresh Domain 2 and reconcile the saved logical target against the expected effective bass. Reuse the saved target only when the live MCU value matches; otherwise treat the newly confirmed MCU value as an external/factory EQ change and use it as the new base.
- A clamped value loses information: when effective Bass reaches 0 or 14, adding the previous reduction back cannot always reconstruct the original target. The persisted base is therefore essential; missing-base recovery is only a conservative fallback. Regression coverage must include both clamp boundaries, missing-base fallback, externally changed factory EQ, disabled Loudness and repeated calculations that must not compound.
- Serialize the ViewModel's preference/hardware operation as one command and serialize MCU writes within `McuRepository`. On enable, confirm attenuated Bass before turning Loudness on; on disable, turn Loudness off before restoring the base. Roll back the first write if the second write fails, and only report success after read-back confirmation.
- Keep the slider's drag state independent of transient MCU state revisions so a fresh Domain 2 read does not visibly reset the user's in-progress selection.
- Regression/validation record: PR #190 passed the complete Build Android APK gate on exact head `f0d956e41728cd16a9109394d630e0cceb435fbe` in run #1181 (unit/Robolectric, Android Lint, Debug APK assembly, verification and artifact upload); squash merge `4690363a615b3e0d47c317cdcbf64d6b4c747671` is the verified `main` head. No physical head-unit sound calibration was performed.


## 2026-12-21 — Size and truncate the launcher operation-feedback pill safely

- Robolectric's API 25 Compose text stack can return invalid metrics for a long RTL Arabic line: a 498×27px layout with a 444px maximum height, zero-width glyph bounds and a visible text end of zero, despite no horizontal overflow. Do not distort production text sizing to satisfy those invalid glyph metrics. Keep API 25 assertions on source-text retention, one-line structure, horizontal fit, pill geometry and Text-container centring; validate rendered glyph extents on the API 36 test stack, and keep physical API 25 display validation as a separate device check.
- When paragraph width collapses to only the widest Arabic word, measure word runs individually and preserve whitespace. Apply the conservative character-count fallback only when measured advances are implausibly small; a large blanket fallback can make normal localized messages hit the cap and damage the intended content spacing. Review the complete localized message catalogue before changing fallback coefficients.
- A width cap must never silently discard message tails. When a message exceeds 420dp, construct a shortened visible one-line string with an explicit ellipsis before Compose layout, while exposing the complete source message as the Text content description for accessibility. Add a regression with a source longer than the cap and assert the visible ellipsis, shorter displayed string, and unchanged accessible source.
- Compose tests containing a deliberately infinite animation must not call global `waitForIdle()` while that animated content remains composed. Freeze the clock, advance finite route-exit transitions while the continuous animation stays paused, and only resume normal idle waits after the outgoing content is disposed.
- Regression/validation record: PR #191 passed all 482 JUnit/Robolectric tests (0 failures, 0 errors, 0 skipped), Android Lint, Debug APK assembly, APK verification and artifact upload on exact head `76f44ee7ab0dc648b8d17bce11d7dd4338395323` in Build Android APK run #1211: https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50881249676. The final APK SHA-256 is `05202577bdaf89d24d2d3e1fc2c36984bfaa0ce41021940815a69e1aa5760bb6`. Physical API 25 head-unit appearance was not tested.


## 2026-12-25 — Give the transient feedback icon and message independent compartments

- Do not centre a status message in the same full-width box that also contains an overlaid icon. A centred Text can remain geometrically centred on the pill while the icon has no actual reserved area, making the two elements appear crowded or visually unbalanced.
- Use one logical-direction-aware `Row`: a fixed 40dp logical-start icon compartment with the 18dp icon centred inside it, a restrained 1dp severity-coloured divider, and a flexible message compartment that centres its own Text. Row must provide the RTL/LTR mirroring; do not calculate a manual icon inset or overlay the icon above the message.
- Preserve the existing message measurement, pill-width formula, maximum text width, ellipsis, accessibility source text, vertical padding, natural height, live-region semantics, event priority and dismissal animation. The icon slot and divider must fit inside the already-reserved pill width without changing the existing width formula.
- Regression guard: `LauncherFeedbackLayoutTest` verifies icon-centre alignment, message-container and rendered-line centring within the message compartment, divider visibility, text fit, and logical-start ordering in RTL/LTR. It also covers short/long Arabic and English messages, the existing overflow/accessibility behavior and all four feedback kinds on Robolectric API 25/API 36.
- Verified delivery: PR [#230](https://github.com/IsmailAabedah/Quick_Cockpit/pull/230) was squash-merged as `a2d5d45ed8d5e509c343c77e8ca7655e65a3444c`. Build Android APK [#1324](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51749158331) passed on exact head `4bc9e5de15417aa4b2e777adcb3a90fcd648a1d5`: 559 tests, 0 failures, 0 errors, 0 skipped; Android Lint, Debug APK build, verification and artifact upload all passed. Physical Android 7.1.2 display verification remains unperformed.

## 2026-12-22 — Batch CI changes and keep documentation-only work out of validated code PRs

- GitHub's `paths-ignore` rules are evaluated against the full set of changed files in a PR, not just the newest commit. A docs-only commit added to a PR that still contains app/test changes still launches the full Android workflow.
- On 2026-12-21, Build Android APK #1215 passed the clock-emphasis code/test head `c774b8050de28ba36b160b91863f40731e8640cd`. A later docs-only commit `9e40240a187f3dd8a25536a70a4c57391c1ee4a2` was added to that same mixed PR and triggered #1216. This was avoidable: all planned records should have been completed before the first gate, or the later documentation should have been a separate docs-only PR.
- The workflow already had a workflow/ref concurrency group with `cancel-in-progress: true`. This correctly supersedes a pending or still-running revision on the same PR/ref, but it cannot cancel a run that already completed. In this incident #1215 had completed before #1216 was triggered, so concurrency was not expected to erase it.
- Mandatory regression guard: finish the entire task branch before opening its PR; use one full Android gate for the final code head; preserve the same-ref `cancel-in-progress: true` safeguard; never append docs-only commits to a validated mixed code PR; and require a green gate for the exact current code PR head.
- Detailed operating procedure: [CI_VALIDATION_POLICY.md](CI_VALIDATION_POLICY.md). No Android source/build behavior changed as part of this policy update.

## 2026-12-21 — Emphasize the top-bar clock without changing its layout

- When the clock font is already at its size limit, improve its visual hierarchy through contrast and restrained background treatment rather than enlarging it or changing its text color. Keep the clock's high-contrast `onSurface` foreground; use the active theme's primary color only for a soft radial wash behind the digits.
- Removing a decorative frame must not change the measured clock slot. Preserve the old horizontal and vertical content insets exactly (5/6 dp horizontally, 1 dp vertically) and draw the radial gradient behind the same padded Box. Avoid changing the status-strip height, date/divider spacing, temperature readout or adjacent action targets.
- In Compose, a `testTag` placed after `padding` measures the inner content bounds, not the full padded wrapper. If a geometry assertion needs the outer component bounds, put the tag before `padding`; then assert the expected inner insets separately. The initial API 25/API 36 run exposed this mismatch (expected 7.5 px inset, measured 0); the corrected test measures the wrapper and its text insets independently.
- Regression guard: `TopStatusStripThemeIntegrationTest` runs the compact `land-hdpi-952x600` layout on Robolectric API 25 and API 36, loops over all four design profiles, verifies glow/text centring and preserved insets, confirms the clock remains inside the original strip, and rechecks RTL readout order and all top-bar callbacks.
- Regression/validation record: PR #192 passed 483 JUnit/Robolectric tests (0 failures, 0 errors, 0 skipped), Android Lint, Debug APK assembly, APK verification and artifact upload in Build Android APK run #1215 on source/test head `c774b8050de28ba36b160b91863f40731e8640cd`: https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50888410311. APK SHA-256: `093b3afe073fab3c43ee2ef3067595adf7a6029ab276d71bf474c208f8371c6b`. Physical API 25 head-unit appearance was not tested.

## 2026-12-22 — Prevent Compose idle deadlocks when leaving Dashboard with continuous animations

- A Dashboard `MediaCard` may keep an infinite rotation animation composed while `AnimatedContent` is still retaining the outgoing Dashboard during navigation. Compose semantics actions such as `performClick()` can wait for global Compose idleness; calling one before freezing that continuous animation can block inside the action itself, so a later bounded `waitUntil` cannot rescue the test.
- Before the first semantics action that leaves Dashboard, set `mainClock.autoAdvance = false` and advance/drain only bounded Compose frames and main-looper work. After requesting the destination, use a bounded `waitUntil` that advances frames and checks both the route state and destination node. Then advance the finite outgoing-route transition while the infinite animation remains paused. Restore automatic clock advancement and call `waitForIdle()` only after the outgoing Dashboard has been disposed.
- Keep failure cleanup safe: if an assertion fails while Dashboard is still active, navigate to a finite route with the clock paused and finish the exit before allowing Compose rule teardown. Do not leave the clock paused indefinitely or allow the continuous animation to leak into teardown.
- Regression guard: `SettingsRedesignTest.tripAndAlertHistoryDeletionRequireSeparateConfirmation` covers Dashboard → Settings and separately opens/cancels both trip-history and alert-archive deletion confirmation dialogs. Its `TRIP_ALERT_STAGE` markers verify the route became ready and both confirmation paths completed.
- Verified incident: Build Android APK #1216 timed out in that test after 203 earlier tests had passed; the test had no pass/fail completion record. After applying the clock/transition sequence, Build Android APK #1217 passed all 483 tests (0 failures, 0 errors, 0 skipped); this exact test passed in 0.189 seconds. Android Lint, Debug APK build, APK verification and artifact upload also passed on exact head `3a700c2de79dbc6d4b69c1ab187c79ae8c8d21e5`. See [#1216](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50889866040) and [#1217](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50895801061). No production application code was changed to fix this test deadlock.

## 2026-12-22 — Avoid duplicate live badges when ID3 text contains invisible Unicode controls (superseded for the home USB card on 2026-12-25)

- Historical behavior: the Dashboard `MediaCard` rendered the artist metadata as a subtitle and a separate playback-state badge. Exact string comparison could show duplicate text when ID3 metadata contained invisible Unicode `FORMAT` characters, so the former policy compared normalized visible strings and suppressed only a duplicate artist subtitle.
- This policy was superseded for the home USB card on 2026-12-25. The current requirement is to never render the USB artist in the home `MediaCard`; the localized playback/unavailable state is the single second row directly below the track title. Do not revive the former artist-plus-badge layout for USB.
- The historical Unicode comparison issue is retained here for context. It does not justify changing USB metadata parsing, and it does not change artist/status presentation for Bluetooth or other non-USB sources.

## 2026-12-22 — Keep shared Compose test setup independent of semantics idleness

- A wall-clock-bounded `ComposeTestRule.waitUntil` does not make a blocking call inside its predicate bounded. In particular, `fetchSemanticsNodes()` performs Compose semantics synchronization and may wait for global Compose idleness before it returns.
- The Dashboard can retain a `MediaCard` infinite animation while its route remains composed. In that state, a semantics-tree query in a shared `@Before` helper may block even after the underlying ViewModel state has already changed synchronously. The outer `waitUntil` timeout cannot fire until that query returns.
- For settings setup, `CockpitViewModel.dismissScreensaver()` is the authoritative synchronous state transition. Freeze automatic Compose clock advancement, call it, advance one explicit frame for recomposition, assert `screensaverVisible == false` directly on the ViewModel, and restore the previous clock setting in `finally`. Do not add a semantics-tree query, global idle wait or main-looper drain to this shared setup path. Keep rendered screensaver assertions in dedicated tests that can reach Compose idleness.
- This is a test-harness correction only. Do not alter production screensaver visibility, stop or remove the Dashboard animation, or change lifecycle behavior to accommodate Robolectric setup.
- Regression guard: all eight `SettingsRedesignTest` setup begin markers must have matching completion markers; `tripAndAlertHistoryDeletionRequireSeparateConfirmation` must reach both `settings_ready` and `confirmation_paths_complete`.
- Verified incidents and resolution: Build Android APK #1219 exposed a main-looper drain hang in the setup predicate; removing that drain fixed #1220. A later run #1226 then exposed the remaining semantics-idle blocker: it timed out after 12 minutes at `SETTINGS_TEST_SETUP_DISMISS_SCREENSAVER_BEGIN`, with no matching completion marker and no test-body start. After removing the semantics query and unnecessary wait loop, run #1227 passed all 494 JUnit/Robolectric tests (0 failures, 0 errors, 0 skipped); all eight setup marker pairs completed and the deletion-confirmation test reached both completion stages. Android Lint, Debug APK assembly, verification and artifact upload also passed on exact PR #200 head `0ceed568668142cb5f909510f5cc819a052621fd`. PR #200 was squash-merged as `3e9c36b9317a447a4b90e7c579ebee47d3162ad0`, verified as `main`, and post-merge run #1228 skipped the duplicate APK build after recognizing the successful PR gate. No physical head-unit UI test was performed.


## 2026-12-22 — Stabilize Phone responsive metrics when the IME resizes the window (historical PR #198)

- The original regression came from using the Activity's resized height as if the physical display had become shorter. `MainActivity.CockpitRoot` and `CockpitPageViewport` both needed the pre-IME reference (`availableHeight + WindowInsets.ime.bottom`) for breakpoints and compact-density calculations.
- PR #198 restored that reference for the Phone shell and route metrics, but deliberately left the real route constraints resized. Its regression test expected the dial/library panel bodies and weighted results viewport to become shorter. That preserved a search field's old coordinates but did **not** keep the complete Phone page fixed; the lower portion could still move or be compressed and the keyboard could cover the field on a compact screen.
- Do not treat stable responsive metrics as proof that the actual Phone page has retained its full pre-IME layout. The route still receives real resized constraints, and the page itself must choose how to present that state.

## 2026-12-24 — Phone IME and alert viewport rules (old inline-search placement superseded 2026-12-25)

- Keep the Activity `adjustResize` policy. Do not globally switch to `adjustPan` or `adjustNothing`, add a second `imePadding`, or move search into a separate Dialog/Popup window.
- For the Phone route, capture the pre-IME content height at the Activity root while the keyboard is hidden. Prefer the measured root-height delta when `adjustResize` contracts that root, and fall back to the reported `WindowInsets.ime` inset when the root does not resize. Retain the full-height baseline while the keyboard is open, and reset it when display configuration changes. Pass the same effective inset to root-shell and page-shell/nav-rail metrics. Navigation keeps its existing pre-IME `CockpitPageViewport` form metrics; Phone does not.
- The global `VehicleAlertCenterHost` is a sibling inside the page shell, not a window inset. It reduces only the Phone route viewport; never use the alert-compressed route height as the Activity IME baseline. Preserve the alert's vertical slot and let its real height further reduce the Phone route.
- Inside `PhoneScreen`, measure the page to the actual route constraints with a full-size, top-aligned body. Phone's `CockpitPageViewport` must not add the Activity IME inset back to its own height: the route's actual reduced height determines `LocalCockpitMetrics` and compact density. Responsive panels, gaps and control chrome then adapt to the combined IME+alert viewport while the top of the Phone page stays anchored. Do not keep a pre-IME oversized page and clip the search field off-screen.
- Historical Phone search layout rule (superseded 2026-12-25): Contacts/History previously kept one editable field inline beneath the tabs inside a stable 56dp frame, with special ultra-compact collapsing of the toolbar/dial-pad branches. That was replaced because the requirement is for the same editor to move into a floating panel while the four library actions stay fixed. The current route-owned editor intentionally uses a measured empty anchor plus `absoluteOffset`; follow the 2026-12-25 single-moving-editor contract below, not this older inline-field placement rule. Favorites still has no search, and favorite-edit/other modal fields remain on their existing host.
- The Activity-root resize / pre-IME metric checks remain valid. The old assertion that the editable field stays inline below the tabs is historical and was replaced by `PhoneScreenImeViewportTest`'s single-editor, anchor-alignment, route-panel containment and alert+IME assertions on API 25 and API 36. Robolectric viewport simulation does not emulate the OEM keyboard's real `InputConnection`.
- The physical Android 7.1.2 head-unit keyboard remains the final integration check. Do not describe Robolectric results as a hardware test.

## 2026-12-24 — Query the editor that is active after a tab switch

Contacts and History now share the same single editor node/tag (`phone_search_editor`) and the same measured frame anchor. After switching tabs, reuse that editor node but assert the active per-tab query changes correctly: Contacts and History must retain independent values. Keep the anchor (`phone_search_field_frame`) separate from the editable field for geometry checks.

## Historical attempt (superseded 2026-12-24) — Yield the toolbar and dial pad below 220dp

The earlier compact-IME workaround collapsed the toolbar height and dial-pad width below 220dp so the library could take the full route. It preserved the editor and made the 56dp frame fit, but it also changed the library/tab coordinates: the Contacts, History, Favorites and Refresh actions moved together with the search field. That does not meet the later requirement to keep these actions fixed while only the search field moves above the keyboard. Retain the toolbar/dial-pad yield only for a genuinely ultra-compact route with the IME hidden; never use it as the Phone IME response.

The previous regression proved that the 28px frame was caused by the physical route-height budget, not editor semantics. The current solution resolves the IME reference height at the route viewport and gives the search frame its own stable bottom-docking position within the library card, while the actual route constraints remain reduced.

## 2026-12-22 — Do not duplicate the global alert summary inside the notification center

- `VehicleAlertCenterHost` is a route-content summary placed above the current screen; it is not part of the notification data model. When `CockpitRoute.NOTIFICATION_CENTER` is active, omit only this summary so the complete inbox/history gets the full route viewport.
- Keep the exception route-scoped and presentation-only. Do not mark alerts read, resolve/cancel them, change the attention count, or hide the top-strip notification bell. On every other route the banner remains visible whenever active alerts exist, and it reappears automatically when navigating away from the notification center.
- Regression guard: verify every ordinary `CockpitRoute` still allows the banner when active alerts exist; verify the notification-center route suppresses it; and exercise the real presentation transition in Compose across all four themes: banner visible on a normal route, tap opens the notification center, banner disappears, filters/events remain visible and interactive.

## 2026-12-22 — Make the Dashboard phone chip a screen-mirroring launch action

- The home MediaCard previously treated its Phone Link chip like an audio source and called onSelectSource(PHONE_LINK), while the Media Hub separately exposed an EasyConnected launch button. This split made the home chip's mirroring affordance behave like source selection and duplicated the launch action on the media page.
- Keep one clear launch path on the Dashboard: label the home chip with the localized phoneLinkLaunch string and forward its click to the existing launchEasyConnected(7) callback. It is launch-only; it must not change the media source. Preserve ordinary source-selection behavior for Radio, USB, Bluetooth and AUX.
- Remove the redundant Phone Link action from the Media Hub toolbar. Let the five remaining source tabs expand to equal widths in the available weighted tab area, with the Audio action remaining in place. Keep PHONE_LINK state mapped to Bluetooth for media telemetry.
- Regression guards: Compose test the home phone chip across all four themes and assert it calls only the mirroring launch callback; assert other source chips still select normally. Media Hub tests assert the Phone Link toolbar action is absent in normal and compressed viewports, five tabs have equal widths and fill their available area, and the remaining audio/source actions still work.


## 2026-12-22 — Keep the navigation launcher focused on the driver's next action

- The former NavigationScreen gave nearly equal width to a GPS/app-controls panel and a search/places panel, while keeping coordinate strings, an online/offline badge, a fixed Neshan offline note and a phone-mirroring shortcut in the always-visible layout. Those details competed with the two repeated driver tasks: finding a destination and reopening a saved place.
- Treat this screen as a lightweight launcher and saved-place workspace, not a second map client. Give search and saved destinations the wider panel; make GPS state/accuracy compact and truthful; show the preferred map app as a selector; place the primary launch action before current-location/save actions. Remove persistent coordinates and network claims from the normal surface, and keep the provider-specific Persian nearby-search terms unchanged until actual search compatibility is tested.
- GPS data already has independent freshness windows in `GpsFreshnessPolicy`; presentation changes must not weaken or duplicate that data policy. Display the direction arrow only when the repository supplies a fresh bearing and the existing speed gate is met.
- Keep saved-place improvements additive: four pin slots, local rename, confirmed deletion, and `isPinned=false` for pre-existing backup records. Persist the pin bit in both the local SharedPreferences record and backup JSON; reject over-limit backup data rather than silently accepting an invalid new backup.
- Regression guard: exercise the redesigned route across all four palettes and API 25/API 36, including preferred-app selection, current-location launch, save/rename/pin/delete-cancel, search forwarding, and the permission-vs-provider recovery action. Repository tests cover the four-pin limit, persistence, backup round-trip, and old backups without the field.


## 2026-12-22 — Avoid test-suite timeout from Dashboard animations and SDK-wide duplication

- The navigation UI redesign made the direction compass conditional on a fresh GPS bearing and removed the Navigation-page phone-mirroring action. A legacy `CockpitUiRedesignTest` still asserted that both elements were always displayed. Update integration expectations when a UI contract intentionally becomes conditional or an action moves to its owning screen; retain positive coverage in the dedicated `NavigationThemeIntegrationTest` using an injected fresh GPS state.
- Applying `@Config(sdk = [25, 36])` at a Compose test-class level runs every test in that class on both SDKs, multiplying the whole class's UI-rendering cost. Keep the class on its normal SDK and put the dual-SDK annotation only on the one regression method that actually needs API 25 coverage.
- `SettingsThemeIntegrationTest` began on the Dashboard and called `waitForIdle()` before leaving it. The Dashboard retains an infinite MediaCard animation, so global idle can block before the test body progresses. Dismiss the screensaver through the synchronous ViewModel state, navigate to Settings while Compose clock advancement is paused, finish the finite outgoing Dashboard transition, and only then resume automatic clock advancement and call `waitForIdle()`.
- Regression guard: verify the obsolete Navigation phone button is absent, verify direction compass is absent without fresh bearing and present in the injected-live-bearing Navigation test, keep GPS permission/provider actions covered independently, and ensure the Settings theme tests enter their route without an idle wait on the Dashboard.
- Confirmed incident: Build Android APK run #1233 (PR #204 head `328962fac967b136db66e517b3807c8b16712e1f`) exposed the stale compass assertion at `CockpitUiRedesignTest.kt:524` and timed out its unit-test step after 12 minutes while `SettingsThemeIntegrationTest.themePickerExposesExactlyFourSelectableThemesWithoutCustomOrRetiredChoices` had just started. The unit-test report artifact was `quick-cockpit-unit-test-reports` (ID `17493414037`). No Android Lint or APK build ran in that attempt.


## 2026-12-23 — Keep floating-return foreground, reverse safety and window recovery as separate evidence

- A package-name Accessibility event is not proof that the owning launcher Activity resumed: an app-owned non-focusable overlay can emit same-package window events. Use Activity lifecycle and positive window-focus regain as foreground confirmation; ignore same-package window events in both foreground arbitration and external-window return tracking.
- Treat reverse telemetry as LIVE true / LIVE false / UNKNOWN, not as a bare Boolean. Clear source timestamps on disconnect/stop, require fresh evidence before permitting the floating overlay, and never interpret missing/stale telemetry as confirmed not-reversing. Preserve reverse-exit grace and call suppression.
- Recover the existing overlay view and its LayoutParams after OEM window detach or a broken input channel. Keep initial-attach retries distinct from post-attach recovery, bounded, and gated by the current visibility/safety policy. Reconcile the ViewModel's service flag with the actual service lifecycle.
- Regression guard: cover self-package events, lifecycle/focus transitions, external-window tracker reset, unknown reverse suppression, timestamp/source precedence, settings fallback, stale service flags, and bounded window recovery. A green Robolectric/build gate does not verify OEM WindowManager behavior on the physical head unit.
- Confirmed validation and delivery: PR #206 was validated on exact head `7e83d5c69a9e99a41004bc7fd8d72cfacb8cd69f` by Build Android APK run #1237 (512 tests, 0 failures/errors/skips; Lint, Debug APK build, verification and artifact upload all passed), then squash-merged to `main` as `3c504c42d0ce3fe07ca00d7f4dce398c16b4694d`. Physical Android 7.1.2 head-unit verification remains outstanding.


## 2026-12-23 — Route steering-wheel Radio by resolved source, not the unverified callback extra

- `LogicRepository.handleEvent("onMediaButtonPressed")` reads `value` as the key code and copies `extra` into `LogicMediaButtonEvent.sourceId` (or substitutes the current Logic source ID when `extra` is not numeric). The project has no verified target-head-unit evidence that this callback's `extra` is always a media source ID.
- PR #170 added a gate requiring both that unverified event field and the current raw Logic source ID to equal Radio ID `0`, in addition to `MediaState.activeSource == RADIO`. If either assumption is false, the steering event is silently discarded. The tests hard-coded `0` and therefore did not verify the real vendor callback contract.
- Use the coordinator's resolved `MediaState.activeSource` for steering NEXT/PREVIOUS ownership, matching the same source decision already used by the pre-existing `nextCurrent()` / `prevCurrent()` route. When it is RADIO, call `RadioRepository.stepToSavedPreset()`; otherwise preserve the exact generic transport call.
- Do not alter `LogicRepository`, the vendor callback parsing, key-code mapping, `nextCurrent()` / `prevCurrent()`, USB/Bluetooth repositories, or the Media Hub's manual RF seek path merely to work around the unverified `extra` value.
- Regression guard: policy tests assert that only RADIO selects saved-preset routing and every other source remains on the generic route. Keep vendor `extra` out of the route decision. Unit tests prove software dispatch policy, not the hardware callback payload or MCU tuner response; physical verification remains a separate check.
- Confirmed validation and delivery: PR #208 was validated on exact head `fc13b3e4dca5b5dd6ef644dc92ae772dd25c0fc3` by Build Android APK run [#1240](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51174929791); unit tests, Android Lint, Debug APK assembly, APK verification and artifact upload all passed. It was squash-merged to `main` as `9be992e2a3ac12081d7a56b664a5be023d7963bd`. Physical steering-wheel Radio NEXT/PREVIOUS and USB/Bluetooth regression checks on the Android 7.1.2 head unit were not performed and remain outstanding.


## 2026-12-23 — Enter Trip Maintenance integration tests without Dashboard idle blockers

- `TripMaintenanceThemeIntegrationTest.tripFuelMaintenanceAndTpmsSurfacesRenderAcrossAllThemes` must not leave the Dashboard by clicking a semantics node while the Dashboard's infinite `MediaCard` animation is active. A wall-clock `waitUntil` cannot protect a blocking semantics query placed inside its predicate: `fetchSemanticsNodes()` may itself wait forever for global Compose idleness.
- Enter the target route through the synchronous `CockpitViewModel.navigateTo(CockpitRoute.TRIP_MAINTENANCE)` state change while `mainClock.autoAdvance` is disabled. Dismiss the screensaver through the ViewModel, advance one frame, assert route/screensaver state directly, then advance the finite `CockpitAnimatedContent` transition (700 ms is safely above its 220/160 ms enter/exit tweens) and drain only a 1 ms main-looper slice.
- Only after the outgoing Dashboard has been disposed may the test restore automatic clock advancement, call `waitForIdle()`, or perform semantics actions/queries. Wait predicates for theme updates must read ViewModel state only; never put `fetchSemanticsNodes()` in them.
- The first attempted bounded-frame correction still timed out because it retained the Dashboard semantics click and placed `fetchSemanticsNodes()` inside `waitForUi`. Build Android APK run #1247 timed out in this exact Trip Maintenance test after the test-start marker and before any subsequent test completed; the log showed no test assertion failure. The replacement now follows the proven route-entry pattern already used by `SettingsThemeIntegrationTest.openSettingsRouteWithoutDashboardIdleWait`.
- Regression guard: this test must reach Trip & Maintenance without any semantics synchronization while Dashboard is retained, then assert all four route tabs and the fuel analytics metrics across the four supported themes.


## 2026-12-23 — Keep fuel-entry integration waits independent of Compose semantics synchronization

- The API 36 execution of `TripMaintenanceThemeIntegrationTest.fuelEntrySavesBothClassificationsAndHistoryIconsRemainReadOnly` stalled after its JUnit `STARTED` marker; the API 25 execution of the same test passed. The test used `fetchSemanticsNodes()` from inside several `waitUntil` predicates while waiting for tags that become available through the same synchronous UI callbacks it immediately exercises.
- A wall-clock `waitUntil` timeout cannot fire while its condition is blocked in Compose semantics synchronization. For this static screen fixture, perform the semantic actions/assertions directly and let the Compose test action synchronize composition. The fixture's `onAddFuelLog` callback updates both the Compose state and the synchronized verification list synchronously, so assert the saved-record count directly after the save click instead of polling it.
- Keep waits on plain ViewModel/repository state only when an operation is genuinely asynchronous. Do not poll the semantics tree inside a wait predicate; use a direct semantic assertion/action after the owning synchronous state transition.
- Regression guard: the fuel test must still cover both partial and full refills, Arabic/Persian digit parsing, correct numeric persistence, read-only history icons, and API 25/API 36 execution without semantics queries inside `waitUntil`.


## 2026-12-23 — Keep Navigation place-name input state inside its hosted modal

- The default `CockpitImeAwareDialog` path registers modal content with the Activity-root `CockpitModalOverlayHost`; the editor is therefore composed in a different scope from the `NavigationScreen` state owner. Previously, every character updated `newPlaceName` / `editingPlaceName` in the route, recomposed that owner, and refreshed the content lambda consumed by the root overlay while the IME was composing or committing text. This cross-composition round trip was an avoidable input-path difference from keeping the editor's draft beside the editor itself.
- Keep the 36-character draft in `NavigationPlaceNameDialog` using local remembered state. Send the trimmed value to the route only on confirm. When a validation error is visible, clear it on the first edit through a conditional callback; do not route every character through `NavigationScreen`. Preserve save/rename validation, limits, callbacks and failure messages.
- The previous `fillMaxHeight()` restoration was still needed for the bounded scroll viewport, but it changed only modal geometry and did not eliminate the route-state update on each keystroke. Do not treat that layout-only change as a text-input fix.
- Navigation now shares Phone's pre-IME responsive-metric policy at all three Activity levels (root shell, page shell/nav rail and `CockpitPageViewport`). The real available constraints still shrink above the keyboard; only breakpoint/density calculations use the pre-IME reference height. Keep the focused editor in the same modal parent chain and avoid IME-threshold branches or keys.
- The regression test opens the real Navigation save-place form through the root host, inputs Arabic (`سراج`), Persian (`چراغ`) and English (`Garage`) sequentially, contracts its viewport from 400dp to 220dp while focused, checks exact editable text and route metrics, then checks the exact saved callback value on API 25 and API 36. This uses Compose `performTextInput()`; it proves Compose state/callback behavior, not the physical OEM keyboard's composing `InputConnection` sequence. Physical head-unit verification remains necessary.


## 2026-12-23 — Assert editable text independently from field labels and do not poll Compose semantics

- Material text fields with a visible label expose both the label's `Text` and the editable value in merged semantics. `assertTextEquals(value)` can therefore fail even when `EditableText` contains the exact expected input. For exact editor-value assertions, read `SemanticsProperties.EditableText`; reserve `assertTextContains` for substring checks.
- Never call `fetchSemanticsNodes()` from inside `waitUntil` predicates. The semantics query itself may wait for global Compose idleness, so the outer wall-clock timeout cannot fire if that query blocks. Perform the action that owns the state change, then make a direct semantics assertion; use `waitUntil` only for plain state values.
- Regression guard: the Navigation place-name input test checks the exact `EditableText` at each input/resize stage and the exact callback value after save. Settings theme tests must assert rendered sections directly after their click actions without semantics polling inside a wait predicate.

## 2026-12-23 — Model Activity content constraints and coroutine time deterministically in tests

- A `Modifier.height(400.dp)` request inside `createAndroidComposeRule<MainActivity>()` does not guarantee `BoxWithConstraints.maxHeight == 400.dp`; the Activity's actual decor/content constraints can cap it. In the 952×600 land-hdpi Robolectric fixture, the measured content height was 320dp. IME-resize tests must capture the measured pre-IME baseline, assert that it is large enough for the planned contraction, and derive the inset as `baselineHeight - resizedHeight`. Never compare a measured route metric to a requested modifier height.
- `AlertAudioQueue` expects state updates on the same application/main scope that runs its worker. A test mixing `Dispatchers.Unconfined` worker delays with `runBlocking` updates allows timer resumptions on a different execution context and races mutable queue state. Use `runTest`, `backgroundScope`, `testScheduler.currentTime`, `advanceTimeBy` and `runCurrent` for deterministic coalescing/debounce tests; do not mask the race with a longer wall-clock sleep.
- Regression tests for an Activity-root modal should model the modal host as a sibling of the route viewport, assert that ordinary keystrokes do not recompose the route owner, and force a validation-error parent recomposition to confirm that the local editor draft is retained.
- When the Activity content viewport itself contracts, its `BoxWithConstraints` / route viewport may legitimately recompose even though the pre-IME responsive metrics remain stable. Capture a fresh route-composition baseline after that geometry change, then assert that each subsequent keystroke leaves the count unchanged. Do not compare post-resize keystrokes to a pre-resize count.


## 2026-12-23 — Match nearby-search intents to the selected map provider

- The nearby buttons and typed destination search both reached `AppCatalogRepository.launchNavigationUri()` with the same `geo:latitude,longitude?q=...` Intent regardless of provider. That URI is a documented Google Maps categorical-search contract; a successful `startActivity()` only proves that an Activity launched, not that it interpreted the `q` parameter as a search. Neshan can open the map at the supplied coordinate while ignoring the category query, which looks like a successful handoff but silently performs the wrong action.
- Do not use the navigation-coordinate fallback loop for keyword searches. It may jump from the selected provider to Neshan or another installed map and still report success. Search handoff must remain scoped to the user's selected provider.
- Use Android's navigation-app search contract (`ACTION_VIEW` + `CATEGORY_DEFAULT` + `geo:` + `q`), not the separate generic `ACTION_SEARCH` action. Android's navigation-app guidance specifies `geo:0,0?q=restaurants nearby` and recommends that a receiving app show a list of matching locations. Google Maps gets the coordinate-biased `geo:lat,lon?q=...` form documented for categorical searches. For Neshan, Balad and other selected providers, send `geo:0,0?q=...`; for a nearby category, append `نزدیک من` while keeping typed destination queries unmodified. Pass current GPS coordinates into the search intent only for category actions, and only use those coordinates to bias Google Maps. This prevents a map provider from interpreting the current GPS coordinate as the pin to display while discarding q. No Neshan package-targeted text-search URI was verified in the reviewed app-link references. Neshan's official Android starter documents keyword/place search through its REST `/v1/search` service, which requires a Neshan service key; use that route only if the product owner configures the key and an in-app result-selection flow. Until then, only the standard Android `geo:` intent handoff can be attempted and must be confirmed on-device.
- Recognize Balad's current package `com.baladmaps` (retain legacy `ir.balad` recognition) in the navigation-app catalog; package recognition and the selected-app dropdown are part of the end-to-end search path. For additional providers, only surface launchers that advertise a default `geo:` handler, and package-scope the actual handoff to the user's selected app.
- Regression guard: verify every nearby category forwards its original Persian query and fresh GPS center; typed search must pass no nearby center. Verify Google receives GPS-biased q, while Neshan/Balad/other providers receive package-scoped `geo:0,0?q=` with the nearby qualifier. A pure Intent/Robolectric test validates URI construction, not that a closed-source provider renders expected results on the physical head unit.

## 2026-12-23 — Discover additional navigation apps through their geo intent filter

- Do not rely only on hard-coded package names or application labels to populate the Navigation App selector. Query installed launcher apps that also advertise a default `ACTION_VIEW` handler for the `geo:` scheme, using the existing narrow manifest `<queries>` declaration. Add only those launcher packages to the navigation catalog; do not request `QUERY_ALL_PACKAGES` or list every installed app.
- Regression guard: known Balad identifiers and label matches remain recognized; an otherwise unknown package is recognized only when the package manager reports its default `geo:` search handler.

## 2026-12-23 — Parse geo: query assertions as an opaque URI

- Android's `Uri.parse("geo:0,0?q=...")` creates an opaque URI. Calling `Uri.getQueryParameter()` on it throws `UnsupportedOperationException: This isn't a hierarchical URI`; this is a test parsing mistake, not a malformed `geo:` URI.
- For tests of standard `geo:` search intents, inspect `schemeSpecificPart`, split its query portion after `?`, and percent-decode the matching parameter. Do not change the production URI into an artificial hierarchical URI just to satisfy test accessors.
- Regression guard: test the exact coordinate prefix, `q` query value, action, category, and selected package independently.

## 2026-12-23 — Keep repository API visibility compatible with internal result types

- If a repository method returns an `internal` result type, the method itself must not remain `public`; Kotlin rejects a public API that exposes an internal return type. Keep the method `internal` when all callers live in the same module, or deliberately promote the result type if it is intended to be public.
- Regression guard: after introducing a typed repository launch result, inspect every method signature and its callers before CI. The app module can still call internal methods across packages; visibility is module-scoped, not package-scoped.

## 2026-12-23 — Keep the factory wheel baseline and MCU master volume synchronized without relying on OEM broadcast delivery

- The physical master-volume keys read Android `STREAM_MUSIC`, while the audio UI reads MCU Domain 2 `SYS_VOL`. Changing only MCU produces the stale baseline observed on the next wheel press. Changing only `STREAM_MUSIC` and waiting for the factory app to mirror it is also insufficient: the OEM receiver may not update MCU within the launcher's confirmation window, so the slider reports failure despite the stream write succeeding.
- The launcher must request `android.permission.MODIFY_AUDIO_SETTINGS`. For a changed slider value, set and read back `STREAM_MUSIC` first; only after that succeeds, check MCU and use the existing read-back-confirmed `SYS_VOL` transaction when the OEM receiver has not already applied the same target. The two writes are idempotent because they share one target. Never perform a direct MCU write before confirming the Android stream.
- If MCU confirmation fails, use the fresh MCU value to restore the Android stream baseline, falling back to its pre-operation value when MCU read-back is unavailable. This avoids leaving the factory wheel's source different from the value shown by MCU.
- Regression guard: simulate both an absent OEM mirror (the launcher must still confirm by its own MCU transaction) and an already-completed OEM mirror (no duplicate MCU write); assert the stream write occurs before the MCU transaction; assert a refused stream write never reaches MCU; and verify failed MCU confirmation restores the stream baseline. Keep the 0–30 factory scale and the restore-time mute reapplication unchanged.
- A green Robolectric test proves only the launcher's ordering and transaction policy. The closed-source MainLogic receiver and live MCU service still require a physical head-unit check; do not claim those are emulated by CI.


## 2026-12-24 — Exercise the Activity parent chain in Phone IME tests

A Phone-only fixture that directly changes its measured height is not enough to validate the Activity's keyboard behavior. Mirror the parent path: `Scaffold(contentWindowInsets)` → Activity root metrics → fixed top-strip slot → page-shell metrics/nav-rail sibling → optional global alert sibling → `CockpitPageViewport` → `PhoneScreen`. Exercise both the reported-inset path and the compatibility path where `adjustResize` contracts the Activity root but the reported IME inset is zero. In the zero-inset case, capture the pre-IME height at the Activity root and verify it restores root/page-shell/route reference metrics. The alert banner must remain a child of the Activity root: when it appears during keyboard use, root height and the IME baseline stay unchanged while the alert separately reduces the route viewport. Assert that the Phone page remains top-anchored, the complete outer Contacts/History search frame remains below the tabs and wholly inside the route, and the inner editor remains inside its frame, focused and able to accept text when the keyboard opens and the alert appears.

When using Compose test tags in a test source, import `androidx.compose.ui.platform.testTag`. Convert test tolerances to pixels with the scalar `Density.density` or `Dp.toPx()`; do not multiply a number by the `Density` object itself.


## 2026-12-24 — Cached Phone search coordinates must survive detach/reparent

Historical note: the cached-coordinate TextField overlay described in this earlier implementation was subsequently removed. The production Contacts/History field is again inline under the tab row, so there is no placeholder-coordinate cache or cross-hierarchy position calculation to maintain. Do not reintroduce an absolute-offset overlay to chase keyboard placement; fix the Activity/route viewport measurements instead.

Phone IME tests must assert only Phone page geometry as fixed. The nav rail is a page-shell sibling outside PhoneScreen and legitimately follows the shortened page-shell height when the IME appears; its left/top/width remain stable, but its height must not be asserted equal to the pre-IME height. The global alert is a sibling above the route: it moves the route viewport down while the viewport's bottom remains fixed. `PhoneScreenImeViewportTest` must validate those distinct contracts independently.


## 2026-12-24 — Oversized Phone content must be top-pinned under adjustResize

The previous compact variant forced Material3 `OutlinedTextField` to 50dp, below its intrinsic 56dp minimum. That produced a compressed outline and consumed the small remaining library budget. Keep the 56dp field. The old toolbar/dial-pad yield is permitted only for an ultra-compact route with the IME hidden; when the keyboard is visible, preserve the tab controls and dock the search field alone.

Historical note: the earlier implementation kept the complete Phone page at its pre-IME height inside the shorter route viewport. That kept the toolbar pinned but clipped lower content, including the inline search field. Do not restore that oversized fixed-height child or rely on `wrapContentHeight(unbounded = true)` to clip the keyboard region. The Phone route must use its actual remaining constraints and let its responsive contents reflow; the Activity root/page shell alone retain pre-IME baseline metrics.

The floating search overlay and its cached coordinates were removed after device-level reports showed that the page still shifted and the field frame behaved abnormally. Keep Contacts/History search inline in the library Column. The Activity root is the only safe place to distinguish IME contraction from alert compression: the notification banner reduces a route child viewport, not the Activity root. Never derive keyboard height from the alert-compressed route viewport, and never shrink the inline search TextField to whatever one-pixel remainder is left below the tabs.


## 2026-12-24 — Measure full page bounds independently of clipping

`SemanticsNode.boundsInRoot` is clipped to the Compose root/clip parents, so a fixed Phone child extending under the keyboard reports a smaller bottom edge even when its measured layout dimensions did not change. To assert the fixed-page invariant, use `SemanticsNode.positionInRoot` plus `SemanticsNode.size` to construct the unclipped rectangle, and separately assert that the visible viewport clips the lower overflow. Do not use `boundsInRoot` to compare the entire card after `clipToBounds` is active.

A direct `PhoneScreen` theme test must derive `CockpitViewportMetrics` from the actual `BoxWithConstraints` width/height. Hard-coding 634x400dp while the Activity test window has already consumed system insets creates a reference-height page taller than the fixture and hides the favorite footer. Mirror the production parent constraints instead of giving the test metrics a larger artificial height.

For Phone contacts/call-history search, preserve the inline 56dp visual frame and independent Contacts/History editor state. Measure the outer frame separately from the inner editable semantics node. With the IME hidden, an actually ultra-compact route below 220dp may yield the toolbar/dial-pad siblings and let the library take the full route width. With the IME visible, do not use that mode: preserve the toolbar, dial pad and all four tab actions, and dock the same field to the bottom of the resized library card. Assert the field remains fully inside the route, below the tabs and above the keyboard, with the original editor still focused and accepting text. Do not demand identical vertical bounds for the field across an IME resize; assert that the tab row stays fixed.


## 2026-12-24 — Direct PhoneScreen fixtures must include CockpitPageViewport

PhoneScreen's fixed page height is expressed in the route's compact `LocalDensity` coordinate system. A test that injects `CockpitViewportMetrics` directly without also applying `CockpitPageViewport` supplies host density rather than route density. At heights below 340dp, `PhoneScreen` inverses `compactLayoutScale` for its reference height while the test lacks the matching density multiplication; its page becomes artificially taller and the favorite footer no longer reaches the library-card bottom. Direct screen fixtures should use the same `CockpitPageViewport` wrapper as `MainActivity` and let it provide both metrics and density together. Do not widen the footer margin assertion to hide this mismatch.


## 2026-12-24 — Give Settings confirmation buttons an explicit visual gap

The three Data Cleanup & Reset confirmations were supplying their filled Confirm and outlined Cancel controls through separate Material3 `AlertDialog` action slots. The compact built-in action-row spacing was not enough for these larger custom button surfaces, making the controls read visually as one attached control on the compact landscape display. Render both controls together in `SettingsConfirmationActions` using a single full-width Row with `Arrangement.spacedBy(12.dp, Alignment.End)`. Keep the confirm action first so the established RTL ordering remains natural; retain each dialog's own callback, reset-critical color and localized labels. Do not modify the emergency-exit dialog as part of this scoped data-cleanup fix.

Regression guard: measure the rendered distance between the confirmation and cancel button bounds in the reset-settings, clear-trip-history and clear-alert-archive dialogs. Assert a visible gap of at least 10dp, then still click Cancel and verify the dialog closes without invoking the destructive operation.


## 2026-12-24 — Host Settings confirmation dialogs outside AnimatedContent

The spacing-only repair kept the destructive-operation AlertDialogs inside `VehicleSystemSection`, a child of category-level `CockpitAnimatedContent`, and controlled them with separate local Boolean states. AnimatedContent retains outgoing/incoming content during transitions, so a modal window owned by an animated child is coupled to a composition that may be retained and then disposed; separate local flags also cannot coordinate separate child instances. The source therefore did not guarantee a single, stable modal owner. Host one nullable `SettingsSystemConfirmation` state at the `SettingsScreen` root and compose one AlertDialog as a sibling outside category AnimatedContent. Section buttons only submit the enum; the root ignores overlapping requests while a dialog is open, clears the request before dispatching the existing operation callback, and owns dismissal. This removes the transient-content lifecycle from the confirmation window rather than relying on timing.

Regression guard: for reset settings, clear trip history and clear archived alerts, assert exactly one tagged confirmation dialog exists, the expected title is the only one present, the two buttons retain their measured 12dp row gap, and Cancel removes the dialog without dispatching the destructive operation. A spacing-only assertion does not validate modal ownership or lifecycle.



## 2026-12-24 — Render Arabic Settings confirmations in the Activity window

Moving the confirmation state outside category `AnimatedContent` solved ownership, but retaining Material3 `AlertDialog` still opened a separate Android Dialog window. The application direction is supplied through Compose's `LocalLayoutDirection`; the separate platform window has its own decor/layout-direction initialization path, matching the reported brief LTR presentation followed by RTL. Do not use a platform `AlertDialog` for these in-app Settings confirmations. Render them through the existing `CockpitImeAwareDialog` / `CockpitModalOverlayHost`, which stays in the Activity's Compose hierarchy, and provide `LocalLayoutDirection` explicitly from the selected language on the dialog content itself.

Regression guard: on Arabic settings, assert the Confirm action is physically to the right of Cancel on the first rendered frame and on every sampled frame for the next 500ms, while exactly one confirmation surface remains composed. Cover reset settings, clear trip history and clear archived alerts. Run the same focused in-window direction test on API 25 and API 36; a final-state RTL assertion alone would miss the original transient.


## 2026-12-24 — Keep Phone search inline and resolve IME from the Activity root

The prior floating search overlay was a workaround around simulated insets. It cached coordinates from the Phone root and placeholder, applied a physical absolute offset, and reduced the TextField height to the remaining space with only a one-pixel lower bound. That combination can produce a detached-looking or clipped outline when the keyboard and global alert consume most of a compact landscape viewport. Keep Contacts/History search as one inline TextField under the library's fixed tab row. The same field may change alignment within its existing parent so it docks above the resized keyboard area; never reparent it, use cached coordinates/absolute offsets, dynamically collapse its height, or shift the tab controls as a workaround.

The root Activity content height and the route height have different owners. `adjustResize` changes the Activity root when the keyboard opens; the global vehicle-alert banner is inserted lower in the page shell and only reduces the route viewport. Capture the pre-IME height from the Activity root while the keyboard is hidden, then prefer the measured root-height delta when resolving Phone's effective IME inset. Use the reported `WindowInsets.ime` value only when the root itself did not resize. Pass the same effective inset to root-shell, page-shell/nav-rail and Phone route reference metrics (`preserveLayoutMetricsDuringIme=true`). The Phone route's actual measured constraints remain reduced; only its responsive metric/density reference is restored so the toolbar, dial panel and library tab controls do not jump. Navigation retains its existing pre-IME route form metrics. Never calculate the IME fallback from the alert-compressed route height, because that child height has a separate owner.

Regression guard: on API 25 and API 36, simulate `adjustResize` changing the root viewport while the reported IME inset remains zero; assert that reference metrics recover the pre-IME root height. Verify the toolbar, dial panel and all four Contacts/History/Favorites/Refresh action bounds remain fixed while the route's actual height contracts. The complete Contacts/History frame must dock to the bottom of the resized library content with a visible gap above the keyboard, stay below the fixed tabs, and retain focus/query state through tab switching. Then show the global alert while the keyboard remains open: the Activity root delta must stay unchanged, the alert must separately reduce the route, and the same field must remain fully visible. These Robolectric tests validate measured Compose geometry, not an actual OEM keyboard; do not claim physical head-unit validation without running on the device.

### Tab-specific Compose semantics after switching tabs

When Contacts and History share a visual search-field position but expose tab-specific semantics tags, a test must query the node belonging to the active tab after recomposition. After switching to History, query `phone_history_search`, not the stale `phone_contacts_search` node. Otherwise, a stale selector can produce a false failure at the end of an input/focus test even though the active editor and its independent query state are correct.

Regression guard: switch tabs while the editor remains focused, wait for the tab state to settle, then assert the active tab and its matching input semantics tag together. Verify focus and query state on that active node; do not reuse a tag captured from the previous tab.

## 2026-12-24 — Superseded experiment: dock the active Phone search field in the toolbar

PR #223 tested moving a single 56dp editor into the toolbar slot while the keyboard was visible. The measured tests caught the smaller-library bottom-docking variant clipping the editor (48px in one alert+IME case). Moving the editor to the toolbar avoided that one clipping path, but user testing still found the field visually misplaced and the header compressed. This experiment is retained only to explain the earlier regressions. **It is not the current layout rule.** Do not reintroduce a field in the toolbar, a second TextField, or an absolutely positioned editor. At that point the Activity-level dimmed modal described in the next lesson became the current rule. That implementation was itself superseded on 2026-12-25 by the route-owned single-editor rule below. The toolbar experiment's prohibition on absolute positioning applied to that old approach only; the current rule deliberately uses one measured `absoluteOffset` editor inside the Phone route.


## 2026-12-24 — Superseded: use the Activity modal host for Phone search instead of moving the editor over page chrome

The field-only docking attempt did not solve the reported visual behavior: the editor still appeared to float over other Phone content, and the toolbar's content was conditionally removed while the IME occupied the toolbar slot. A position that is numerically clear of the tab row can still look like an overlap and leaves the rest of the page visually busy. Do not use the toolbar as a search-editor parking space or hide its normal status/shortcut row to make room.

Keep the Contacts/History search affordance as a fixed, 56dp inline trigger directly below the Contacts/History/Favorites/Refresh row. Tapping it opens the actual editable field in the already-mounted Activity-level `CockpitImeAwareDialog` / `CockpitModalOverlayHost`. Reuse that shared host: it renders in the Activity window, applies the existing 0.56 black scrim, consumes outside taps, handles Back, and constrains content to `WindowInsets.safeDrawing` (including the IME). Give the modal a clear title, close action and clear-query action. The query stays owned by PhoneScreen, with separate saveable Contacts and History values. Do not create a second Android Dialog window or a new positional overlay.

This separation gave each layout a single responsibility in the historical Activity-modal design: the Phone route kept its toolbar and library action row in their normal slots; the modal owned focused text entry. That design was superseded on 2026-12-25 by the route-owned single moving TextField below. Robolectric test note: for mixed right-to-left and left-to-right input, avoid `assertTextContains` on the TextField node. Its generic text matcher can report a false negative even while the node's `EditableText` contains the entered sequence. Read `fetchSemanticsNode().config[SemanticsProperties.EditableText].text` and compare the exact value instead, following the working helper in `NavigationPlaceNameImeInputTest`; this checks the editable model value directly. The Activity root remains the IME measurement owner. The global vehicle-alert banner remains a page-shell sibling that reduces only the route viewport; it must not enter the IME-height fallback or resize the Activity modal host. Do not alter the alert's visibility, ordering, count or notification-center behavior to solve a search problem.

Regression guard: on API 25 and API 36, open the real modal from the inline trigger, assert its dim scrim and a focused full-height editor, then contract the Activity root for the IME. The Phone toolbar, Contacts/History/Favorites/Refresh bounds and inline trigger must remain unchanged; the modal host must reserve the keyboard region and the editor must remain entirely inside it and continue accepting text. Verify separate Contacts and History query values after switching. Repeat with the vehicle alert appearing during IME use: the route must move down and lose only the alert's measured height, while the Activity modal host and dialog bounds remain unchanged and the four library actions retain their inset in the alert-compressed card. Test the standalone modal fallback across all four themes. These Robolectric tests do not establish physical keyboard or touch behavior on the Android 7.1.2 head unit.

Historical implementation note: this fixed-trigger plus separate modal-editor design was superseded on 2026-12-25 after the owner reported that text was not visibly drawn during keyboard use. Do not treat this as the current Phone search contract. The Activity modal host remains correct for other in-launcher forms.

## 2026-12-25 — Keep one Phone search TextField and move it inside the route

- The previous Phone implementation used a fixed inline search trigger plus a separate editable TextField in the Activity modal host. Both reflected the same query state, but they were two different inputs. The owner observed that the text was not visibly drawn while the keyboard was open, even though the query appeared after the IME was dismissed or Search was submitted. The previous regression test read EditableText state only; it did not establish that the text was visibly rendered during IME use.
- Compose exactly one Contacts/History OutlinedTextField in the Phone root overlay. The normal library slot is a measured, noninteractive anchor that reserves the same layout space; it is not another TextField or an independently clickable trigger. Keep the actual TextField mounted under the same Phone root parent chain and move only its measured position and width with animation. Do not remove/recreate it, change keys, or move it through separate modal and page branches.
- Measure the Phone root and its inline anchor with `onGloballyPositioned`; convert the anchor into Phone-root local coordinates using `LayoutCoordinates.localPositionOf` so the offset has an explicit receiving origin. Do not mix window/screen coordinates with parent-local coordinates or derive an offset from a guessed IME/alert height. The overlay and scrim belong to the Phone route, not the Activity root: they stay inside the current Phone viewport and leave the top strip, navigation rail and global alert banner outside the scrim.
- Keep the field at the native 56dp height in both modes. Set its editable text color explicitly to onSurface and use TextDirection.Content; keep Contacts and History query state independent. A very short remaining viewport may omit decorative panel header content, but must never shrink or replace the focused input.
- Material 3 `OutlinedTextField` uses a transparent container by default, so explicitly set the Phone search field's focused, unfocused, disabled and error container colors to `surface`; keep the surrounding panel on `surfaceVariant` when its header/card chrome is visible. That color separation alone does not remove every apparent halo: in the `maxHeight < 124.dp` branch the header and vertical padding are removed, so `panelHorizontalPadding` must also become `0.dp`. Otherwise the panel itself remains 8dp wider on each side and its pale surface is visible outside the gold outline. Regression coverage must force a genuinely very-short route viewport and assert that the panel and TextField bounds coincide, not merely that the TextField is contained by the panel or that two colors are mathematically unequal.
- In a deliberately tiny IME viewport, do not add a separate fixed-dp assertion against the semantics bounds of a Material `OutlinedTextField` unless the test measures the same density/layout layer used by the composable. For this surface-boundary regression, the meaningful invariant is exact outer panel/editor bounds equality plus a non-zero visible focused field; keep native field-height assertions in the established regular viewport tests.
- `CockpitPageViewport` adapts geometry through `LocalDensity`; it does not apply a `graphicsLayer` scale to the Phone route. The earlier claim that `positionInRoot()` was being double-scaled by that component was unverified and is withdrawn. Use `LayoutCoordinates.localPositionOf` to express the anchor relative to the actual overlay parent, then handle RTL separately through the parent's alignment direction.
- `LayoutCoordinates.localPositionOf` gives the anchor's physical position in the Phone root. `Modifier.offset(x = ...)` is layout-direction-aware and mirrors that X position in RTL, so the editor can land on the opposite side even though the measured coordinates are correct. Apply the measured physical X/Y to both the floating panel and the editor with `Modifier.absoluteOffset`; retain an RTL bounds assertion comparing the editor against its anchor.
- `Modifier.absoluteOffset` is not sufficient if its parent `Box` still uses the default `Alignment.TopStart`: the parent aligns children to the right in RTL before the physical offset is applied. Provide `LayoutDirection.Ltr` only to the positioning Box so `TopStart` resolves to physical left, then restore the captured Phone direction inside the panel and TextField so their content remains RTL. Test the collapsed editor against its anchor and the expanded panel inside the route viewport under RTL.
- When the modal panel must block taps on its blank background, place its no-op pointer shield behind the header content inside the panel. A pointer handler on the parent Surface can intercept the close button; a sibling shield above the moving TextField can intercept typing. Test that the close control remains operable.
- The first positioning version also used `Modifier.offset` with coordinates measured as physical X values. That modifier is layout-direction-aware, so in RTL its X position is mirrored. `absoluteOffset` is required for physical offsets, but its parent `Box` must also provide a physical-left origin.
- Do not change MainActivity's Activity-root IME fallback, the page-shell alert sibling, CockpitPageViewport, the shared CockpitImeAwareDialog, or other forms that still use CockpitModalOverlayHost. Phone search alone is route-owned.
- Regression guard: on API 25 and API 36 assert exactly one search TextField before/during use, stable Compose semantics node identity as it moves and as the IME changes the route, exact mixed Arabic/English EditableText while the keyboard is visible, full 56dp field height, and editor/panel containment within the current Phone viewport. Assert that the toolbar and four library actions do not move, Search/close return the same field to its anchor, Contacts/History keep separate queries, and alert+IME independently resizes only the route. Exercise all four themes and both alert-visible/hidden layouts. These Robolectric tests do not replace physical Android 7.1.2 keyboard/touch validation.

- Documentation-only closure must not trigger another APK build when the exact application head already has a successful full PR gate. Record the validated head SHA and workflow run in the change record, then commit lesson/map/change-record edits only. The repository workflow deliberately ignores `docs/**`, `README.md` and workflow-only changes, so do not dispatch or manually start `Build Android APK` just to validate documentation. A documentation commit is not a new application-code validation.


## 2026-12-25 — Assert mixed-direction text in logical insertion order

Compose text-field values and the `EditableText` semantics property expose the logical Unicode string, not the visual reading order produced by the bidirectional text algorithm. In a test that enters `Amir` and then calls `performTextInput(" سراج")` while the caret remains at the end, the correct value is `Amir سراج`. Expecting ` سراجAmir` confuses RTL visual ordering with the actual insertion sequence and creates a false regression on every API level. Keep the application's query value unchanged; correct the test's expected logical value. Test visual placement/direction separately through rendered text bounds or screenshot-based assertions when that is the behavior under test.


## 2026-12-25 — Manual trip end must suppress the automatic empty-trip fallback

- Automatic trip creation remains the normal path: when no active trip exists and the current power signal is fresh and alive, TripRepository starts a trip. A manual End & Save is the one explicit exception; without a repository-owned suppression flag, the next one-second tick recreates a trip immediately.
- Keep the suppression decision inside TripRepository and under its existing lifecycle mutex. Disabling a UI button alone is not protection against the periodic repository loop.
- Treat End & Save and New Trip as different operations. Manual end suppresses recreation; New Trip first closes the current active row, then inserts a separate active row. Reject New Trip when there is no active row to replace.
- New trip creation must publish a fresh active LiveTripMetrics snapshot immediately; otherwise the UI can continue to show an inactive trip until the next polling tick.
- Re-arm only from evidence already represented in fresh vehicle-state updates (OFF followed by power-on, or a new CRANKING transition). Repeated snapshots of the same CRANKING frame are not a new ignition event. Do not invent a timeout or persist a suppression flag that can remain stuck if the head unit sleeps before the shutdown signal is observed.
- Keep the suppression process-local so a fresh application process preserves the existing auto-start behavior. Be explicit that if the still-running process misses both OFF and CRANKING during head-unit sleep, a steady ON value alone cannot prove that a new ignition cycle occurred.
- Regression tests should cover automatic start, manual-end suppression, OFF/ON re-arm, CRANKING edge re-arm, duplicate CRANKING snapshots, manual start, New Trip archive/replacement, and process-restart behavior. UI tests must assert that New Trip is disabled when the live trip is inactive.

## 2026-12-25 — Keep Vehicle Details telemetry rows balanced and status hierarchy explicit

- In a Compose Row, children follow the current LocalLayoutDirection. For the Arabic-first Vehicle Details route, the first weighted information column occupies the physical right side; place the primary information list first and the showroom second. This naturally mirrors the information/showroom order for English LTR. Do not hard-code physical X offsets to achieve the page's directional order.
- Pair telemetry values in a consistent two-column grid instead of leaving an isolated full-width metric below the grid. For the compact 634×400dp head-unit viewport, keep speed and odometer together, then pair power/engine, gear/handbrake, central/child lock, and winter mode/brake pedal. Use equal weights and regression tests that compare the actual cell bounds (same row and equal width), not merely tag presence.
- A section title and its live-status badge represent different concepts. The title is stable section identity; the badge reports current freshness/severity. Let CockpitSectionHeader accept an optional title color while preserving its existing onSurface default, and opt only the relevant Vehicle Details headers into the theme primary. Do not recolor the status badge to match a decorative theme accent.
- Keep metric labels, values, and provenance/freshness as three separate visual levels: subdued label, prominent readable value, and concise supporting line. Preserve semantic status colors. A cached number may remain visible with a stale marker, but an unavailable/unknown speed must not be presented as a current numeric reading.
- For speed presentation, consume VehicleState.speedKmh and its actual source/status; use the shared NumeralFormatter.formatSpeed with the saved speed-unit and numeral preferences. Do not recompute conversions in the screen or infer CAN/GPS provenance from the numeric value. Only show source labels that the model actually supplies (CAN, GPS, or SIM).
- When an individual vehicle sensor is known to be unusable but the user asks to remove its display, remove its tile and presentation-only formatting from that screen. Do not delete the model field, decoder, coordinator assignment, or repository path unless a data-pipeline change was explicitly requested; another screen or diagnostic consumer may still depend on it.
- Reflow a dense indicator matrix by moving each existing cell as a unit. Preserve the label, signal field, semantic colors, freshness handling, and callbacks together; do not reconstruct the cells from a new parallel mapping that can pair a label with the wrong signal. Two equal columns with enough text width are preferable to three cramped columns on this display.
- Preserve the ordered LazyColumn section items when notification deep links use stable item indices. A local brace error can close the list before later item blocks and either fail compilation or detach whole cards; review the final Compose scope around every item block after rearranging nested rows/columns.
- UI layout tests should check real geometry across all four themes and both RTL/LTR directions, and should cover LIVE/STALE/UNAVAILABLE speed plus configured units/source. Mixed Arabic/Latin strings may include Unicode FORMAT controls for bidi presentation; normalize those controls only in test comparisons, never by rewriting the actual UI text or user-facing data.
- Automated Robolectric/layout validation is not physical head-unit validation. Record the latter as not performed unless the Android 7.1.2 display was actually exercised.

## 2026-12-25 — Reserve the home USB media-card second row for playback state

- The Dashboard `MediaCard` is shared by the home dashboard layout presets, while the standalone `MediaHubScreen` owns its own USB/music presentation. Scope a request about the home music card to `MediaCard`; do not change the Media Hub page or its USB tab as a side effect.
- For `MediaSourceType.USB_MUSIC` in the home card, do not render artist ID3 metadata, even when it is present. Use the one row immediately below the track title for the status: unavailable takes priority when the USB is not mounted; otherwise show the localized live badge when playing, or the localized not-playing label when paused/stopped. Give that status row the full metadata-column width.
- Keep this presentation-only. Preserve `UsbMediaRepository` title/artist/album reads, `MediaState`, source selection, USB transport operations and all Media Hub behavior. Non-USB source presentation remains on its existing subtitle/status path.
- Regression guard: `MediaCardUsbHomePresentationTest` verifies that the artist is absent, the USB status is directly below the title and spans the metadata column across all four themes and regular/ultra-compact card sizes; it also checks Arabic, English and Persian paused/unavailable labels and unchanged Bluetooth artist/status presentation. `MediaCardLabelPolicyTest` covers mounted/playing, mounted/not-playing, unmounted priority and localized labels.
- A Compose/Robolectric test validates the composable contract, not the physical Android 7.1.2 head unit. Record hardware display validation separately; never infer it from a passing CI run.

## 2026-12-25 — Equalize cards with different intrinsic content heights in a Compose Row

- A Compose Row does not automatically stretch each child surface to the row's tallest child's measured height. If adjacent cards contain different typography (for example, a 21sp emphasized value beside a regular body-size value), their outer borders can end at different vertical positions even when their widths are equal.
- For a small, content-driven pair of cards, set the Row's height from its tallest child's intrinsic minimum height with `height(IntrinsicSize.Min)`, then apply `fillMaxHeight()` to both card modifiers. The taller card determines the row height and both surfaces fill that same height. This avoids brittle fixed dp heights and preserves responsive text/theme sizing.
- Regression guard: measure both tagged cards with `boundsInRoot` and assert equal width, height, top and bottom positions. Run the geometry assertion across all supported theme palettes and in the actual compact viewport.
- Keep this local to the row that needs equalized cards; do not change the global metric surface or its content padding to compensate for a single layout mismatch.



## 2026-12-26 — Resolve Bluetooth pause state from observations, not stale flags

- The Bluetooth home/media UI reads `MediaState.isPlaying` from `BluetoothRepository.BtState.isPlaying`. `refreshCoarseState()` sampled `AudioManager.isMusicActive` only into a separate field; it did not refresh the Bluetooth playback flag. Consequently, a phone-side pause could leave the last `isPlaying=true` value on screen.
- A vendor metadata/play-state broadcast without a Boolean `playing` / `isPlaying` extra must not copy the previous Boolean forward as though it were a new observation. Parse only the already-used Boolean extras; preserve explicit `false`, and treat absent/malformed state as unknown so a stale live badge cannot become permanent.
- Prefer a read-only `MediaSessionManager` observer for the existing factory package `com.zhonghong.bluetooth`: register only when the Notification Listener is enabled, rebind on service/session changes, attach one `MediaController.Callback`, and unregister on session destruction, listener disconnection or repository stop. Map actual session states; `STATE_NONE` and buffering are not proof of PAUSED.
- `AudioManager.isMusicActive` is system-wide, not Bluetooth-specific. It is only a last-resort *assumed* signal while Logic source is 3/4099, Bluetooth is connected and no Bluetooth call is active. Require three consecutive agreeing samples at 750ms intervals; do not let it override the most recent explicit MediaSession/vendor state until that observation is 4.5 seconds old. Keep the assumed marker visible to the UI and do not apply this fallback to USB, Radio, phone calls or third-party sources.
- Keep playback observation completely separate from transport control. Do not send `MediaController.TransportControls` for Bluetooth; the existing `/dev/goc_serial` `AT#` music/phone commands, pacing, debounce, call handling and A2DP acquisition remain unchanged.
- Regression coverage must include MediaSession playing/paused/stopped/unknown mapping, explicit Boolean false, malformed/missing extras, fallback stability and hysteresis, freshness precedence, Logic source scoping, and a visible paused fallback label. A passing Robolectric/CI run proves the policy and code path only; actual OEM MediaSession publication, broadcasts, routing and pause/resume transitions must be verified on the `zh_dragon` head unit before calling the integration hardware-confirmed.


### Validation outcome — PR #247 (2026-12-26)

- PR #247, head `200d558aeff3a5bf676b6af4c5e2d81d89b459bd`, was squash-merged as `fe53abb61c59bf735dc4fe53305ed49a43b72e62`; the repository `main` ref was subsequently read back and matched that exact merge SHA.
- The single full PR gate for the exact PR head was workflow run [#1358](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51998255772). Unit tests, Android Lint, Debug APK build, APK verification, and both report/APK artifact uploads all completed successfully.
- The automatic post-merge push workflow [#1359](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/52000803469) also completed successfully. Its validation-detection job found the PR head already passed and skipped the duplicate APK build; this is not a second full test/build run.
- The earlier automatic run #1357 targeted the superseded commit `4e29cf2953b8173e07c7ff317fdcfae7c39c76de` and ended `cancelled`. Do not use it as evidence for the merged head.
- The tests establish the Android code/policy/UI behavior under the CI environment only. The factory MediaSession publication, vendor broadcast payloads and phone-side pause/resume still have to be exercised on the physical ZhongHong `zh_dragon` head unit; that test was not performed during this task.


## 2026-12-27 — Route Logic media buttons from the authoritative source snapshot

- `LogicRepository.handleEvent("onSourceChanged")` updates its StateFlow synchronously before the event is emitted; `MediaState` is combine-derived and can lag during transitions. Steering-wheel and factory Logic media-button callbacks must resolve the current source from `LogicRepository.state.value.sourceId`, not the stale combined snapshot or the unverified vendor `extra/sourceId` callback field.
- Treat factory button meanings independently: 87/88 = next/previous, 85/79 = toggle, 126/127 = explicit play/pause. Codes 89/90 are rewind/fast-forward, not track skips; the exported USB AIDL does not expose those operations, and 86 is a no-op.
- Keep page buttons on their existing UI-facing state path; apply authoritative Logic-source routing only to Logic media-button events. Explicit PLAY, PAUSE and toggle stay distinct for each active source. During Bluetooth calls, issue no media command. Bluetooth uses only its existing approved serial commands; generic non-Bluetooth media keys must not invoke the A2DP acquire handshake.
- Regression guards: `LogicMediaButtonPolicyTest` validates source authority, unknown-source fallback, active-call guard and supported factory key codes; `BluetoothMusicCommandTest` validates dedicated AT#MS/AT#MJ controls.


## 2026-12-27 — Freeze Dashboard animation before Settings accordion semantics actions

- `SettingsRedesignTest.settingsAccordionAndSearchNavigateToTheExactGroup` can start while a previously playing Dashboard `MediaCard` remains composed with an infinite rotation. A direct `performClick()` on the Settings navigation item waits for global Compose idleness and can therefore hang until the CI timeout.
- Before the first Dashboard semantics click, set `mainClock.autoAdvance = false`, advance a bounded frame, and drain only a short main-looper slice. Wait for the Settings route while continuing bounded frame/looper advancement; then finish the finite outgoing `AnimatedContent` transition before restoring automatic clock advancement or calling `waitForIdle()`.
- The `finally` block must also recover to a finite Settings route before resetting state, including when an assertion fails during the Dashboard transition.
- CI diagnostic signature: test reports `STARTED` for this test but not `PASSED`, and the workflow's 8-minute unit-test watchdog expires. This is a test clock/lifecycle deadlock, not evidence of a failure in USB/Bluetooth/radio production logic.


## 2026-12-27 — Keep observed USB playback separate from explicit-pause resume intent

- A factory isPlaying=true callback/getter remains a real service observation even if the user has just requested Pause and the OEM snapshot is stale. Preserve that value in UsbState.isPlaying; do not rewrite the observation to false merely because the user-pause override is active.
- The explicit-pause flag is a separate policy guard: it prevents shouldAutoResumeOnReturn() from restarting playback and prevents stale isPlaying=true observations from refreshing the recent-play timestamp. It must not falsify the live playback state.
- Regression guard: VehicleLogicAndMcuTest explicitly simulates a stale factory snapshot after Pause and asserts both that the live state reflects the service's playing report and that userExplicitlyPaused stays true.


## 2026-12-27 — Restore only the preference changed by a focused ViewModel test

- `SettingsRedesignTest.viewModelSettingsUpdatePublishesDayNightChange` changes only `dayNightMode`; its cleanup must restore the original mode, not overwrite the entire DataStore-backed `LauncherSettings` object with constructor defaults. Broad cleanup can race or erase unrelated settings initialized by app migrations or neighboring integration tests.
- For asynchronous preferences tests, wait for both the update job to complete and the targeted `StateFlow` field to publish the requested value. In `finally`, await the same targeted restoration and assert the original field is visible again.
- The prior CI failure was in `resetSettingsAndAwait()` from this focused test's `finally`, not in its Day/Night update assertion. The revised test keeps unrelated settings intact and makes the actual contract explicit.


## 2026-12-27 — Never infer the factory USB queue from mount order or an unknown play mode

- The target unit's USB stick is observed under /storage/udisk2. Prefer that root when enumerating known USB mount candidates, but never assume the first mounted path is the active factory queue when multiple volumes exist.
- Query content://com.zhonghong.media/id3 for path,uuid; map UUID values to actual mounted StorageVolume identities. If multiple mounted roots remain plausible, require current factory metadata candidates to point to one root. Conflicting UUIDs or candidates across disks must remain unresolved.
- Reproduce the factory's PersiaAbsFileComparator literally: Persian-character detection uses [ء-ی]; paths are compared after the 40-entry rank transformation; unmapped characters are discarded from that key; non-Persian audio entries compare by case-sensitive file name. Do not substitute Collator, natural sort, lowercase matching or folder-scoped ordering.
- The factory comparator may return equality for distinct files. Preserve stable source order. The provider's _id is an integer primary key and is the best available reconstruction of insertion order, but because the exported provider ignores sortOrder, exact tie order is not contractually guaranteed.
- UsbMusicBinder does not forward its internal onPlayPath or onPlayMode callback to exported AIDL listeners. record_play_info/play_mode is inside the factory app's private preferences. A normal launcher must not read or invent that state.
- PlayListHelper chooses a fresh random row for every manual NEXT/PREV in RANDOM. Manual NEXT/PREV is cyclic for LOOP, SINGLE and ORDER. Therefore the absence of a mode observation means a different-file selection cannot be safely planned, even when the provider queue order is reproduced.
- Perform all disk, target-identity, current-track and mode preflight checks before switching Logic/USB source or silencing another audio player. A rejected tap must be side-effect free. Keep ordinary one-step NEXT/PREV commands functional.
- Regression tests must cover udisk2, multi-volume ambiguity, per-file UUID mismatches, factory comparator semantics, stable tie order, and fail-closed selection with RANDOM/UNKNOWN.


## 2026-12-27 — Verify USB safe-selection preflight on the observed udisk2 mount

- Do not keep USB integration fixtures on synthetic mount roots such as /udisk1 when production recognizes /storage/udisk2 and /storage/udisk1. Such tests can fail at disk resolution before reaching the play-mode guard.
- UsbMediaRepository accepts a mount-root list as a test seam only; the production default remains /storage/udisk2 first and /storage/udisk1 second. Use a temporary directory named udisk2 and place provider rows beneath it to exercise the same mounted-root and queue path.
- A valid single-disk queue plus a uniquely identified different target must still produce no TX_SET_MUSIC_SOURCE, TX_NEXT or TX_PREV when factory play mode is UNKNOWN. The current track must remain unchanged; preserve the independent resume-recovery and explicit-pause assertions.
- A different-track tap must not fail silently in the USB browser. Show a localized explanation that factory direct selection is unavailable because the exported player does not expose its play mode; continue to dispatch the current-track row so the player can be reactivated or resumed.
- Keep the repository preflight as a second safety boundary for non-UI callers; the UI guard is not a replacement for disk, identity and current-metadata validation.


## 2026-12-27 — Use a guarded in-app search bridge for closed-source regional map providers

- A package-scoped `geo:0,0?q=...` launch proves only that Android delivered an intent; it does not prove that a closed-source map app interpreted the query. Do not treat a Robolectric URI-construction test as provider search coverage.
- Keep Google Maps on its documented coordinate-biased `geo:lat,lon?q=...` contract. Public Neshan Android app-link references document coordinate markers/routes, and public Balad links document a location marker; neither reviewed interface documents a keyword-search deep link. Do not invent extra URL parameters or substitute the online REST search API for the downloaded-map local search requested by the owner.
- For an explicit Neshan/Balad search action, the existing `CockpitAccessibilityService` may enter the query in the selected app's own search UI. Read window nodes only while a one-shot request is pending and only when the active/visible root belongs to the exact target package. Do not persist the query or any other-app text.
- Locate the search input only when a visible, enabled editable node has an unambiguous search marker in its resource ID, hint, content description or label. If the input is not visible, click only one uniquely identified search control and retry. Reject ties, arbitrary EditTexts, clear/close controls and fixed screen-coordinate taps. Bound the attempt with a short timeout and cancel it if launch fails or the Accessibility service is interrupted.
- For nearby Neshan/Balad searches, a verified coordinate marker link may first centre the provider map at the fresh GPS position; the Accessibility bridge then enters the category text. This remains an inferred handoff sequence until provider result rendering is physically tested. Do not claim that the map returned results merely because `ACTION_SET_TEXT` succeeded.
- Resolve the same effective selected provider in both `NavigationScreen` and `AppCatalogRepository`. A blank/stale saved package must not make the UI display Neshan while the launch path sends an unscoped intent. Never silently switch map providers after an unsupported or failed search.
- Regression guard: test provider transport selection, selected-provider/default-package parity, exact package scoping, Persian search markers, ambiguous/hidden controls and destructive-control rejection. Keep saved-destination routing, map layout, GPS freshness, CAN, USB, radio and Bluetooth outside this search-only change. Actual Neshan/Balad search results and offline POI behavior still require a physical head-unit check.


## Validation and merge outcome — PR #251 (2026-12-27)

- The provider-specific navigation search change passed the exact PR head `60e502ebc45ddb38cd2df601ebc038f87852d287` in Build Android APK workflow #1372. The successful job completed the full `:app:testDebugUnitTest` suite, uploaded unit-test reports, completed `:app:lintDebug`, built `:app:assembleDebug`, verified that `app/build/outputs/apk/debug/app-debug.apk` existed, and uploaded the APK. Do not substitute a green PR label for checking each gate step and the exact validated head SHA.
- An earlier attempt, workflow #1371 on superseded head `9428015495f74a44562ecd565be739a9284e73ac`, failed at `:app:mergeDebugResources` while flattening the merged `accessibility_service_description` string. It never reached unit tests, Lint or APK build. The resource descriptions were simplified consistently across default, English, Arabic and Persian resources; the corrected exact head was then validated once in #1372. Count #1371 as a failed superseded attempt, not as part of the successful gate.
- Artifact evidence from #1372: `quick-cockpit-unit-test-reports` artifact 17943208516 and `quick-cockpit-debug-apk` artifact 17944391087. The APK artifact was 38,292,301 bytes when uploaded; artifact retention is time-limited.
- PR #251 was squash-merged after its exact head passed, producing code merge commit `fc1a2753365e840bfd613431bff1c67d96cb9727`. Verify that `main` points to the returned merge SHA before recording the merge as complete.
- Post-merge workflow #1373 successfully detected that the merged PR head already passed the full gate. Its validation-detection job succeeded and the duplicate APK build job was skipped. This is intentional: do not launch another full APK build simply because a push to `main` occurred after a successfully validated PR merge.
- The CI result proves build, automated tests and Lint only. It does not prove Neshan or Balad expose a searchable Accessibility node tree, render result lists, or return offline POIs on the physical Android 7.1.2 head unit. Record that hardware test as not performed until it is actually run.


## 2026-12-27 — Independent USB file index and exclusive local playback

- Do not use the OEM music provider as the only source of playable files. Scan the mounted removable-volume filesystem independently, then enrich matching canonical file paths with OEM ID3/provider metadata when available. A provider omission must not make a readable audio file disappear from the local playlist.
- During recursive USB scanning, canonicalize every child, require it to remain beneath the canonical mount root, track visited canonical directories, and check coroutine cancellation while walking. This prevents symlink escapes, cycles and stale results from a volume detached during scanning.
- Keep the factory library and local library in separate MediaState fields. Replacing the OEM track list globally can break legacy queue identity and existing factory controls.
- Logic source 15 is not an idle recovery target. Do not run old factory USB auto-resume logic while the local owner is active, and never equate the source number alone with Quick Cockpit ownership.
- Monitor ownership while preparing as well as playing. If a competing factory player resumes, pause the local engine first, then quiesce the factory player; do not leave both audio streams active while waiting for a factory PAUSE.
- Explicit Bluetooth transport commands must wait for local USB stop and audio-focus release before acquiring or controlling Bluetooth. A source-switch wrapper alone is insufficient if a separate BT button sends its transport command immediately after starting an asynchronous handoff.
- Unit tests cover recursive multi-root indexing, duplicate basenames on distinct volumes, provider metadata enrichment, path confinement, source-15 recovery exclusion and the complete set of ownership predicates. They do not prove factory focus arbitration or steering-wheel hardware events on the physical head unit.


## 2026-12-28 — USB queue modes, seeking and reverse-state polling

- Query Logic's live isInBackState getter for local USB arbitration. Do not rely on an old event timestamp or interpret an unknown back-state as safe.
- The numeric source 15 is not an ownership token. Roll back a failed source transition only when the local request was accepted and the known previous source was different; once playback was established, release only while source-scoped focus remains true.
- Queue progression is explicit: Order stops at the last item, Repeat All wraps, Repeat One restarts the current item, and Shuffle never immediately chooses the current item. A completed item in Order mode must rewind before a later Play command.
- Commit seek only when local ownership is revalidated; the visual scrub state must not mutate playback on every drag frame.


- Logic source 15 may already be occupied by another third-party player. When the local controller is not already active, require a known previous source other than 15 before issuing the source-15 request; the source ID and hasFocusById(15) alone cannot distinguish our ownership from an existing third-party owner.
- Pause competing Radio/BT/external audio after file and factory-pause preflight but before requesting source 15, not after focus acquisition; otherwise an old source may continue audibly during the ownership negotiation.
- For Kotlin character comparisons of Windows-style path separators, the character literal must contain exactly one escaped backslash; extra escaping in the generated file is an illegal Kotlin escape and is caught by compileDebugKotlin.


## 2026-12-28 — Factory USB auto-start and isolated local playback

- ZhongHong can auto-open its USB screen and start audio after `ACTION_MEDIA_MOUNTED`. Returning MainActivity is not sufficient: while the USB insertion-return window is active, issue an immediate factory AIDL PAUSE on IO, reissue it if delayed focus callbacks restart playback, and confirm a stable stopped state. Continue polling through the insertion window because factory auto-start may be delayed. Recheck the insertion policy during every poll so an intentional external launch cancels suppression. The explicit factory USB shortcut must clear the user-pause override before launch.
- The local filesystem scan is authoritative for selectable paths. Factory provider entries may enrich metadata but cannot be presented as locally playable when local permission/path validation is unavailable. Play All and Play Folder await a fresh index; folder selection includes descendants and the UI exposes ancestor folders.
- USB page transport controls are disabled until a verified local source-15 session exists and call only local-player actions. Never present Radio metadata as local USB metadata. Expose the local queue for preview and selection.
- Preserve desired playback state through MediaPlayer preparation and transient AudioFocus changes. User Pause during preparation must prevent onPrepared from starting. Avoid repeating full factory PAUSE stability waits on every track inside an already-verified local session. Decode errors should skip within a bounded queue traversal while preserving the user's pause/play intent.
- Regression tests cover recursive folder selection, prepared playback intent, local transport routing isolation, and the guard's default insertion window / cancellation behavior. Physical testing is still required for exact OEM autoplay/focus timing and audible source exclusivity.


## 2026-12-28 — Preserve source-transition and audio-focus callback ordering

- A source-transition mutex does not serialize a hardware operation launched asynchronously and returned immediately. Source selection, factory USB play/pause/track selection, radio playback, A2DP acquisition and Bluetooth serial transport need suspendable completion paths when called from a shared transition.
- Activity-resume recovery is a source transition too. It must use the same gate as local USB acquisition; checking local ownership before the gate is not atomic exclusion.
- Android audio-focus callbacks should be delivered through one FIFO consumer. Independent launches on a multi-threaded dispatcher can let GAIN overtake an earlier transient LOSS.
- Regression coverage should preserve FIFO focus events and hold the gate until awaited outgoing-source commands complete. Command acknowledgements do not prove physical OEM focus arbitration.

- Keep coroutine-test utilities compatible with the version already pinned by the project. When a new test only needs deterministic FIFO delivery, use an available dispatcher such as `Dispatchers.Unconfined` rather than adding or assuming a newer test API.
- A serialized focus-event consumer must isolate a failed callback and continue processing later events, while rethrowing `CancellationException` so normal scope shutdown still works.
- When leaving the Bluetooth music source, use the owner repository's allow-listed PAUSE command and wait for its serial write before dispatching the new source; a generic Android media key alone is not an equivalent acknowledgement.


- Do not block a Logic source transition merely because Bluetooth playback is reported active when the direct serial-control capability has not been confirmed. Await the owner PAUSE only when its capability probe passed; the acknowledged Logic source change is still the authoritative routing handoff.
- Activity-resume recovery should issue the factory USB source command once. Pass the confirmed selection into the common auto-resume path rather than repeating the same Binder command.


## 2026-12-28 — Source confirmation and teardown must cover every owner

- Roll back Logic source 15 only when this operation introduced it, a fresh read still reports 15, and Logic confirms focus for 15. Complete `releaseSourceIdSync(15)` before another source request; do not queue asynchronous rollback.
- A Binder/MCU command acknowledgement is not playback confirmation. Factory USB PLAY/PAUSE and MCU Radio PLAYSTATE require fresh stable readback. Source-transition pause must preserve explicit user-pause intent and resume timestamps.
- When local USB is about to claim source 15 from an active Bluetooth Logic source, unknown playback state is not proof of silence. Require a known stopped state or a confirmed allow-listed PAUSE.
- Recursive USB library scans carry a source-intent generation; a newer user selection invalidates the scan before it can reserve source 15.
- Route all Bluetooth music actions, including mute and route tests, through `MediaSourceCoordinator`; no UI or Logic media callback may trigger A2DP outside the shared gate.
- Teardown order is local MediaPlayer stop, source/focus release, OEM listener unregister, then service unbind.
- Integration tests crossing BT/Radio boundaries model the OEM Logic callback and RadioInfo readback and await completion; fixed 120ms sleeps are invalid for a 3-second A2DP handshake.

## 2026-12-28 — Keep the media coordinator API and awaited operations complete

- CockpitViewModel consumes the public MediaSourceCoordinator API. Compare all app.mediaCoordinator call sites against public methods after each coordinator rewrite; keep small USB navigation-folder/session delegates and a coordinator-level regression test.
- Factory track selection must return whether the requested item and playback state were actually confirmed. Re-check source-intent and USB browser-session generations during long NEXT/PREV traversals.
- A factory PAUSE used for source handoff is not an explicit user Pause. Preserve the prior explicit-pause flag and resume timestamps; only the USB insertion autoplay guard commits explicit pause, and only after stable fresh stopped readback.
- Bluetooth serial commands require a fresh live Logic source-3 read after A2DP acquisition. Never substitute a cached snapshot for a failed final live read. Once a serial write is queued under the shared source gate, wait for completion before releasing that gate, even if the initiating coroutine is cancelled.
- Activity-resume recovery is delayed source work. Carry its intent generation through both recovery passes so a newer explicit source request invalidates stale auto-resume.
- MediaPlayer teardown is resource cleanup, not best-effort UI work. Complete release and file-descriptor closure in a non-cancellable player-thread section before releasing source ownership and focus.


- Bluetooth-to-local-USB takeover is stricter than a normal Logic source handoff: a successful serial PAUSE write only produces an assumed UI state. Require a new MediaSession or vendor-broadcast PAUSED/STOPPED observation after the write, within the freshness window; never accept COMMAND_ASSUMED, stale pre-command state, AudioManager-only fallback, or a still-playing state.


- A Compose-only MediaHub test must not depend on the OEM A2DP broadcast or a live Logic service. Install the test Logic Binder, seed the already-acquired Bluetooth source, and restore the prior binder/source in a nested finally block so cleanup runs even when UI assertions fail.
- CI unit-test timeout must allow the complete Robolectric/Compose suite on a cold hosted runner to finish. Keep a finite timeout, but set it based on observed runtime rather than cutting the test task off before the report is complete.

## 2026-12-28 — Keep policy assertions aligned with their owning contract

- Keep Bluetooth-to-local-USB handoff predicate assertions in `UsbLocalPlaybackPolicyTest`, where the current two-input policy contract is exercised. Do not retain stale copies in the unrelated transition-gate test after the policy API changes.
- When a policy signature changes, update or remove every old call site. Do not expand production APIs solely to satisfy obsolete test arguments; verify that the policy-owner tests still cover the intended states.

## 2026-12-28 — Bound and isolate source-transition integration tests

- A Robolectric test that exercises Bluetooth, Radio and USB source selection must put the complete coordinator lifecycle in `try/finally`; always stop the coordinator and cancel its scope even when an assertion fails.
- Bound each awaited source selection and teardown separately. A fake A2DP broadcast alone does not prove Logic source 3 was read back; log the fake Binder acknowledgement and report which individual transition exceeded its limit instead of letting the full Gradle step expire.
- A Compose test that only verifies the active Bluetooth UI must seed the Logic source and wait for the rendered state. It must not call the real coordinator source-selection API and accidentally turn a presentation test into a second asynchronous hardware transition.
- Keep the Compose clock frozen while the dashboard's infinite media-cover animation is composed; wait for the finite source transition independently from the UI's other assertions.

- A Compose integration test that calls `CockpitViewModel.updateSettings()` must wait for the relevant `settings` StateFlow value as well as the unrelated UI/source state before asserting the saved preference. Compose idleness alone does not await a ViewModel coroutine running on IO/DataStore; `runOnUiThread` returns `Unit`, so use observable StateFlow readback rather than trying to capture its lambda's `Job`.


## 2026-12-28 — Keep factory USB confirmation and its tests on one monotonic timeline

- A coroutine loop paced by `delay()` must measure elapsed time with a monotonic JVM clock such as `System.nanoTime()`; Robolectric's shadow `SystemClock.elapsedRealtime()` does not necessarily advance with DefaultExecutor delays. Do not hide this mismatch by extending the timeout or weakening stable-state confirmation.
- Integration tests must await source-gated operations before issuing another command. Never combine a fire-and-forget USB track selection with a fixed sleep and then issue PAUSE; expose/use the coordinator's suspend-and-await path so the source gate and Binder command mutex are known to be released.
- Compose tests for an already-acquired Bluetooth presentation must seed Logic source 3 and use `selectSourceAndAwait(BLUETOOTH_MUSIC, triggerBtAcquire = false)`; do not ask Robolectric to reproduce the factory A2DP broadcast. Restore the previous settings and Logic Binder/source in `finally`.
- Test explicit Pause through `pauseByUserAndAwait()` when the assertion depends on confirmed factory stopped readback. A fire-and-forget `pause()` is intentionally asynchronous and must not be treated as a completion signal.


## 2026-12-28 — Compose fixture state must be seeded on the consumer dispatcher

- A repository StateFlow mutation made from the Robolectric test worker is not proof that a UI-scoped collector has consumed the new value. For application repositories using `Dispatchers.Main.immediate`, seed test-only Logic events on the Android main/UI thread, force a value change rather than reassigning the current source, then wait until both the repository and consuming ViewModel reflect the intermediate and final states.
- `AndroidComposeTestRule.runOnUiThread` is a synchronization helper that returns `Unit`; do not attempt to capture a `Job` from inside its lambda. After dispatching a ViewModel write, wait for the authoritative settings and media `StateFlow` values and the relevant rendered node. A Compose frame or helper return is not proof that DataStore publication has completed.
- UI presentation tests must not invoke source-selection transitions merely to manufacture presentation state. Seed the source snapshot directly, disable hardware/A2DP dependencies, and preserve/restore both source and third-source state plus the fake Binder even if assertions or settings restoration fail.
- On timeout, include the actual Logic source, third-source, ViewModel raw/active source, settings values, and route in the assertion so the next report identifies the unsatisfied condition instead of only returning a generic ComposeTimeoutException.


## 2026-12-28 — Wait for observable Compose state, not a UI-dispatch helper return

- `AndroidComposeTestRule.runOnUiThread` executes a block on the activity thread and returns `Unit`; the block's return value is not forwarded. Dispatch ViewModel mutations through it, then wait for the authoritative StateFlow values and semantics nodes that prove the requested settings/source reached the UI.
- For layout updates, verify the selected `LauncherSettings.layout` plus the rendered card node. For restoration, verify the complete previous settings snapshot. Do not assert completion of a coroutine handle that the Compose helper does not return.


## 2026-12-28 — Do not re-emit an unchanged Logic source in Compose tests

- `MutableStateFlow` suppresses equal values. A fixture that writes source 3 while the shared application Logic state is already 3 has not created an event and must not expect `MediaSourceCoordinator` to republish a stale media snapshot.
- Never mutate the application-wide Logic source in a UI test unless the test owns and restores that state. Static Settings-page tests must not change media source as an unrelated precondition.
- For source-presentation tests, install the fake Binder on the main thread, move to a neutral Logic source that differs from the current value, wait until `MediaState.rawLogicSourceId` and the third-source snapshot confirm that edge, then move to Bluetooth source 3 and wait for `MediaState.activeSource`. This tests the real StateFlow/Coordinator/ViewModel pipeline without a hardware A2DP operation.
- Each intermediate source transition must be observed before issuing the next one. Sending neutral and target values back-to-back can be conflated by StateFlow and does not prove that the consumer saw the neutral edge.


## 2026-12-28 — Bound Compose tests around active MediaCard animation

- A full-screen Dashboard can keep an intentional infinite MediaCard cover transition composed while the current route/settings are being tested. Calling `ComposeTestRule.waitForIdle()` from such a test can wait forever; a larger Gradle timeout only hides the non-terminating synchronization.
- In tests that keep the real MainActivity Dashboard composed, freeze `mainClock.autoAdvance` before the first idle wait, advance finite animation windows explicitly, and briefly drain the Android main looper. Inside `waitUntil`, advance a Compose frame before reading StateFlow/semantics state.
- Give the affected integration test a finite JUnit timeout as a final diagnostic guard, but keep the actual state and node assertions as the success condition.

## 2026-12-28 — Bind AndroidViewModel factories to the owning Activity Application
- AndroidX's default `SavedStateViewModelFactory` delegates `AndroidViewModel` creation to `AndroidViewModelFactory.getInstance(application)`, which is documented as a process-wide singleton. In Robolectric suites that create multiple Application instances in one test process, an Activity can receive a ViewModel constructed with an earlier Activity's Application and its stale repository graph.
- When an Activity's AndroidViewModel constructor requires only `Application` and does not use `SavedStateHandle`, override `defaultViewModelProviderFactory` with a per-Activity `ViewModelProvider.AndroidViewModelFactory(application)`. Keep it lazy until the Activity is attached. This keeps both `by viewModels()` and direct `ViewModelProvider(activity)` callers on the same Application.
- Add a regression assertion that `viewModel.getApplication() === activity.application`, and assert the ViewModel's app-scoped StateFlow is the exact StateFlow from that Application's repository/coordinator. Do not compensate by fetching repositories from whichever Application a stale ViewModel happens to hold.
- Verified incident on PR #254: #1397 proved the coordinator published Logic source -1 while the ViewModel still read 4096; #1399 proved Activity and ViewModel Application identity differed; #1400 showed the two targeted MediaHub/MediaCard tests passing after the fixture used the ViewModel-owned graph, while two other direct-ViewModelProvider tests still failed. The permanent Activity factory correction covers all consumers rather than special-casing individual tests.
- This is an AndroidViewModel dependency-graph isolation issue in the Robolectric test process, not a vehicle-source routing, Bluetooth, OEM USB, CAN or physical head-unit failure.


## 2026-12-28 — Use monotonic clocks for media ownership and confirmation windows
- Any elapsed-time timeout or stability window that suspends with `delay()` must use a monotonic source such as `System.nanoTime()`; never use `System.currentTimeMillis()`, which can jump after wall-clock/NTP changes.
- Apply this to both sides of the local USB takeover: OEM factory-player PAUSE must remain freshly observed as stopped for its full stability interval, and Logic source 15/focus/factory-stop agreement must remain continuously valid for the complete ownership interval. Reset the stability start whenever a fresh observation contradicts the required state.
- Keep wall-clock timestamps only for user-facing dates, persisted event times or diagnostics—not for measuring elapsed durations. Keep the OEM command/readback sequence and fail-closed checks unchanged.
- Regression coverage should exercise a non-zero minimum-observation and stable-stop interval, not only the zero-duration fast path.


## 2026-12-28 — Local USB playback must wait for OEM readiness and repeat a restarted PAUSE

- The filesystem-backed USB library is intentionally independent of the ZhongHong USB Music AIDL. The directory scan can publish rows before the asynchronous service connection has supplied the factory Binder. A visible song row is therefore not proof that the factory player can be queried or safely quiesced. Before local takeover, wait for both a live Binder and a currently mounted readable root, with a bounded timeout and a distinct readiness error.
- The factory player may restart from its own focus callback after a one-shot PAUSE. For an explicit local-player takeover, reissue PAUSE at a bounded interval while fresh isPlaying reads remain true; proceed only after a stable false observation. If the Binder read-back is unknown, the transaction is rejected, or the player never remains stopped, stop the takeover and never launch two players.
- Do not map all local USB acquisition failures to one generic message. Preserve separate states for OEM Binder unavailable, volume unavailable, factory player not confirmed stopped, Logic service/source ownership, Bluetooth/Radio handoff and Android audio focus. This lets a physical-device report identify the failing gate without exposing raw technical exceptions to the driver.
- A source-15 request can fail after the request was sent but before Logic reports the expected focus. If this transaction moved a known previous source to 15, synchronously roll back while 15 is still current; requiring focus to be true before compensating can strand this app's failed reservation and block every later attempt. After a confirmed local session, release the app-owned source-15 reservation synchronously on teardown if source 15 is still current.
- Regression coverage must model the factory focus-callback restart, missing Binder observations, failed Logic focus after reservation, Bluetooth/Radio handoff, reverse/call interruption, USB eject during preparation, process resume and ordered shutdown. Robolectric validates code contracts but cannot replace API 25 head-unit checks for the proprietary Binder/Logic behavior.


- A factory focus-resume can occur after the initial stable PAUSE has completed, because acquiring Logic source 15 may itself trigger an OEM source/focus callback. During the subsequent 1.2-second ownership stability window, fresh OEM playing observations must trigger another bounded PAUSE/re-read cycle while source 15 remains selected. If Logic has moved away from 15, abort local acquisition and never send PAUSE to the newly selected source.

- A current `isPlaying=false` sample is not a stable stop. The factory MediaCtrlManager can deliver a delayed focus-resume callback after a PAUSE; every takeover/track-replacement/handoff pause must issue PAUSE and observe the full requested stopped window, reissuing PAUSE on a restart.
- During orderly teardown keep the local Android focus request until the OEM USB pause and Logic source cleanup are complete. Abandoning Android focus first can deliver focus gain to the factory player while source 15 is still current, creating an audible overlap. When focus has already been lost, do not release active source 15; leave the lease fail-closed.
- `releaseSourceIdSync` only proves the active source is no longer 15; it does not prove it is the intended target. Re-read target source ID and `hasFocusById(target)` immediately before release, then read the destination back afterward. Vendor UI/source changes are outside the app's transition mutex and can race a handoff.

- Scope the strict focus/reverse interlock to local source-15 ownership and handoff. Adding a new source-scoped focus wait to ordinary Radio/USB/BT selection breaks factory route compatibility and can time out valid Bluetooth selection when the stock route ID is acknowledged before/without that app-scoped focus probe. Preserve the existing source-ID contract outside the local-USB lease; verify destination focus only before removing source 15.

## 2026-12-30 — Validate and merge a stacked USB/media change as one tree

- A follow-up PR targeting another feature branch does not necessarily receive the repository's normal PR workflow. In this repository, the Build Android APK workflow only runs for PRs targeting `main` or `master`; PR #255 originally targeted PR #254's branch and therefore had no workflow run or status.
- Before retargeting a stacked PR, verify that it includes the dependency PR's full commit history and inspect both PR heads. Retargeting the follow-up PR to `main` intentionally makes its diff and validation APK represent the combined dependency-plus-follow-up tree.
- A base-branch edit alone did not start the workflow. One synchronize event on the same finalized PR branch triggered exactly one full run; do not create another PR or parallel workflow to work around this.
- Validate the exact PR head SHA and each workflow step, not merely the run's existence: unit tests, report upload, Android Lint, Debug APK build, APK verification and APK artifact upload must all conclude successfully. Check that the artifact is attached to the same run/head before telling the owner it is ready to install.
- If the validated follow-up PR contains the dependency PR's complete changes, squash-merge the follow-up once and close the dependency PR as superseded/included. Do not merge both and duplicate the dependency commits.
- Verified result: Build Android APK #1411 passed on PR #255 head `972375d14d56d240eec5221e585ce3b472cd71d1`; both the `quick-cockpit-unit-test-reports` and `quick-cockpit-debug-apk` artifacts were uploaded. PR #255 was squash-merged as `f423af492f7e147ff464b364eeda131408ccd87a`. This CI result does not replace physical Android 7.1.2 head-unit acceptance of OEM Logic/Binder, Bluetooth and USB playback behavior.


## 2026-12-30 — Do not steal focus from the Bluetooth source being controlled

- `AudioManager.isMusicActive` is global and is true while the factory Bluetooth stream itself is playing. It is not proof that a different Android app is competing with the requested Bluetooth destination.
- A Bluetooth transport-button request while Logic source 3 is already confirmed and no local-USB source-15 lease exists should dispatch the one requested allow-listed `/dev/goc_serial` command directly. Do not rerun generic source selection just to deliver PLAY/PAUSE/NEXT/PREVIOUS; that path may briefly request `AUDIOFOCUS_GAIN` and abandon it, producing an OEM Bluetooth pause/resume callback.
- During explicit Bluetooth source selection, do not run competing-app focus cleanup when the destination is already the Bluetooth route (Logic 3 or 4099). Keep the existing A2DP recovery requirement for 4099, the local-USB handoff and call/reverse guards, and idempotent `AT#MS` only for deliberate source entry.
- Regression-test both decisions separately: direct transport dispatch is allowed only for source 3 without a local-USB lease; source 4099 avoids being mistaken for another app but still requires the existing focus-recovery path. Keep the playback-observation sample interval and authoritative-signal grace unchanged unless a separate measured finding justifies changing them.
