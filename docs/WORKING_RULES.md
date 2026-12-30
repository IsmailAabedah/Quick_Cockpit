# Quick Cockpit — Working Rules and Maintainer Agreement

These rules capture the project owner's standing constraints and the agreed implementation process. Apply them automatically to every relevant task; do not ask the owner to repeat fixed facts.

## 1. Fixed project profile

- Target hardware: ZhongHong `zh_dragon`, Android 7.1.2 / API 25, 32-bit ARM.
- Display: 952×600 px landscape; approximately 634×400 dp at density 1.5.
- Current Gradle values: `minSdk = 23`, `targetSdk = 36`; inspect `app/build.gradle.kts` before changing them.
- Product: Saipa Quick Automatic Full Plus (1402, CVT).
- UI: Arabic-first RTL. Arabic, Persian and English must remain supported.
- No root access, system UID, privileged/system-app conversion, partition edits or changes to the head unit's system image. Do not introduce dependencies or runtime features that compromise the legacy 32-bit / Android 7.1.2 target.
- The on-device Android navigation buttons are not available as usable screen controls. Do not design around visible Android Back/Home buttons.

## 2. Non-negotiable UI and behavior invariants

### Global alert banner and screen geometry

- The global vehicle-alert banner is part of the normal `CockpitRoot` page shell, below `TopStatusStrip` and at the top of the route-content column beside the full-height `CockpitNavRail`.
- Its width is limited to the route-content column; in the Arabic RTL layout it begins immediately to the left of the right-hand navigation rail and never spans over or reduces the rail's touch targets.
- When active, it consumes real vertical space from the route-content viewport only. Keep a nested `CockpitPageViewport` below it so route metrics and responsive geometry still use the actual remaining height; the navigation rail remains at the full page-shell height and shell metrics.
- Never overlap, clip, duplicate or cover the banner. Preserve its click-through to the notification center, count/severity semantics and active-alert source. The explicitly approved exception is `CockpitRoute.NOTIFICATION_CENTER`: do not compose the summary banner on that route because it already displays the complete notification inbox/history. This is presentation-only; do not mark alerts read, resolve them, clear their count, or suppress the top-strip notification bell. On every other route, show the banner whenever active alerts exist.
- Every dashboard/page sizing change must reason about both banner-visible and banner-hidden states. Use measured parent/child constraints and the established viewport metrics, never a fixed horizontal offset or an assumed banner state.
- Do not change the top strip's action order, meaning, callbacks or position as a side effect of another feature.

### Transient operation feedback

- Use the root `LauncherFeedbackHost` and typed `LauncherFeedbackEvent` for short user-operation confirmations. Do not add a second Toast/Snackbar channel or emit arbitrary raw strings.
- Emit success only after the owning repository/service confirms the requested operation. Distinguish completed, failed, unavailable and no-op/empty cases; never report success merely because a button was pressed, an intent was attempted, or a fire-and-forget hardware command was sent.
- Resolve every feedback message in Arabic, English and Persian. Keep the text short and user-facing; log technical causes to diagnostics rather than exposing exception details.
- Keep the feedback host as a non-layout overlay outside the weighted page column. It must not consume viewport height, cover/reorder the global vehicle-alert banner, change touch targets, or add a sidebar.
- Do not toast repetitive transport changes (track/volume/seek/source selection), live vehicle/CAN changes, telemetry, or unacknowledged MCU/Bluetooth commands. The live vehicle-alert system and its persistent notification center remain separate.
- Keep long-running backup/restore progress and detailed outcomes inside the backup dialog; do not duplicate the same outcome in the floating feedback channel.
- Preserve single-message/no-backlog behavior, safe dismissal keyed to the event ID, a brief exit animation, and deduplication of rapid identical feedback.

### Navigation and compact display

- Preserve the current `CockpitNavRail` item set and dimensions. Do not add another sidebar, extra right-side items, or new navigation chrome without explicit authorization.
- Avoid consuming additional horizontal or vertical space on the compact head unit. Do not shrink neighboring controls or truncate their labels as an unrequested workaround.
- Preserve Arabic RTL ordering, alignment, numeral behavior and the current language options.
- Do not assume a standard on-screen Android navigation bar is present.

### Themes and dashboard composition

- Exactly four user-facing design profiles are supported: Midnight Luxury, Obsidian Sport, Champagne Titanium and Daylight Silver.
- Day/night polarity is independent of theme identity.
- The six dashboard layout presets are a separate setting; do not conflate a dashboard layout with a theme.
- Preserve the established home information architecture. Under the default 3D/home presentation, the four-slide sequence remains intact and slide four contains both navigation and trip information together. Do not remove or move that information to another slide as an incidental redesign.
- Preserve all existing dashboard modules, live values, controls, touch targets and callbacks unless the task explicitly names a behavior change.
- Keep semantic green/amber/red good/warning/critical colors meaningful; do not recolor safety states to match decorative accents.
- Do not trade visual quality or information clarity for premature code-size/performance optimization.

### Vehicle, CAN and safety data

- Treat the CAN decoder, frame IDs, bit positions, raw polarities, gear mapping, odometer sources, TPMS conversion, timestamp/freshness rules and warning thresholds as protected behavior.
- Do not change `CanSignalDecoder`, the vehicle data pipeline or signal meaning during a UI-only task. When a data change is explicitly requested, trace the decoder, repository, coordinator, evaluator, models, all call sites and tests first; record what is known, unknown and physically verified.
- Preserve live/stale/unavailable distinctions. Do not silently turn stale or missing data into a plausible live value.
- The product has no physical OBD adapter in the current setup. Do not add a generic/full OBD section or invent OBD data.
- Preserve the current 3D/sprite vehicle presentation: startup rotation, direction/transition behavior while moving and stopping, manual drag, and live light/brake/TPMS overlays. Do not remove or downgrade the active sprite pack until every code, manifest and asset reference has been checked.
- Simulation must remain explicitly controlled and clearly indicated; never silently activate simulated vehicle state on real head-unit hardware.

### Floating return button and platform integrations

- Preserve the established floating-button gestures: tap = Back; long press = return to the launcher/Home. It is a workaround for the missing on-screen Back control, not a decorative shortcut.
- Do not reintroduce a full-screen welcome flow, screen pinning, or an automatic drive/stop mode as an incidental feature. Existing explicit screensaver behavior is separate and must not be rewritten under that label.
- Bluetooth/audio integration is device-specific. Preserve the current factory-app/MCU command path, pacing and safety gates. Playback observation is read-only: subscribe only to an already-published `com.zhonghong.bluetooth` MediaSession when the factory app exposes one, and use its real callback state/metadata; never publish a synthetic session or fabricate metadata. Keep only the existing verified vendor broadcast actions and known Boolean extras. `AudioManager.isMusicActive` is global, so it may be used only as a visibly assumed fallback while Logic source is 3/4099, Bluetooth is connected, no Bluetooth call is active and three consecutive samples agree; it must not override a recent explicit MediaSession or vendor observation. Do not use it for other sources. Never route Bluetooth music transport through MediaSession; preserve the confirmed `/dev/goc_serial` `AT#` command allowlist, one-write pacing, debounce and phone/call safety.
- Keep navigation compatible with the existing Neshan/offline-map use case; do not replace downloaded-map local search with an online-only API. Search requests must remain scoped to the selected map package. For closed-source Neshan/Balad providers, the existing AccessibilityService may enter text only after an explicit search action and only in a uniquely identified visible search control belonging to that exact package. Never use guessed screen coordinates, silently switch map providers, or persist other-app window contents.
- Keep the alert audio, call safety, reverse-camera/factory app launches and steering-wheel/MCU actions outside unrelated UI changes.
- The local USB player is independent of the ZhongHong factory player. A filesystem library scan may complete before the factory USB Binder connects; do not treat visible rows as proof that playback handoff prerequisites are ready. Wait for a bounded readiness result before attempting the OEM PAUSE/source-15 handoff.
- A local USB takeover must repeat PAUSE if the OEM focus callback restarts the factory player, then require fresh stable stopped read-back before starting MediaPlayer. Never weaken the no-overlapping-audio rule to make a track start.
- Recheck OEM playback during the post-Logic source-15 stability window: reserving source 15 can itself trigger a delayed factory focus-resume callback. Reassert OEM PAUSE only while Logic still reports source 15; never pause a different source after the user or factory has switched away.
- Keep takeover failures distinguishable (factory Binder readiness, mounted volume, OEM stop confirmation, Bluetooth/Radio handoff, Logic ownership and Android audio focus). Log technical details and localize the safe user-facing reason in Arabic, English and Persian.
- If this app's source-15 reservation fails after it was requested, roll back only while source 15 is still current and the previous source was a known non-15 value. On teardown after confirmed local ownership, release the app's still-current source-15 reservation synchronously.

## 3. Required process before changing code

### A. Establish the exact baseline

1. Inspect the latest `main` commit and working-tree/branch state before creating a task branch.
2. Identify the exact files, feature owners, callers and relevant tests. Do not assume a prior conversation's branch or source snapshot is still current.
3. Read the complete relevant feature path, not just the visible composable:
   - parent layout and its siblings;
   - child composables and shared components;
   - call sites and state owners;
   - `Modifier` order, constraints, weights, padding, spacers and measured viewport;
   - design tokens, typography, RTL and compact metrics;
   - callbacks, routes, permission/platform dependencies and data sources;
   - tests, assets/manifests and current documentation.
4. Expand to a repository-wide review when a change is cross-cutting. Do not waste time reading unrelated files when a bounded feature dependency graph is sufficient.

### B. Form and inspect the visual/behavioral hypothesis *before coding*

- First describe the current layout from its actual Compose tree and modifier order.
- Mentally simulate the proposed after-state from code: parent bounds, available width/height, density conversion, padding, gaps, alignment, item order, text direction, clipping and neighboring content.
- For vertical layouts, explicitly budget the top strip, global alert banner when present, section gaps, outer insets and remaining page height.
- For shared components, inspect every relevant caller so a local improvement does not unexpectedly resize or restyle other screens.
- Decide what must change and what must remain pixel-/behavior-wise unchanged before editing.
- Do not create AI-generated mockups or routine screenshots as a prerequisite. The owner prefers code-based visual reasoning because routine image creation adds time and does not replace understanding the Compose layout.
- A real screenshot/device capture may be used only when the code leaves a material visual ambiguity, a runtime-specific behavior cannot be resolved from source, or the owner explicitly asks for it. If it is unavailable, state the remaining uncertainty honestly; never describe a mental simulation as a physical-device visual test.

### C. Implement narrowly

- Make the smallest coherent change that achieves the requested result.
- Avoid opportunistic redesigns, unrelated refactors, dependency additions, renaming or cleanup.
- Preserve public behavior, neighboring controls, callbacks, ordering, semantics and safety/data states outside the requested scope.
- Add or update a regression test that protects the reason for the change, not merely the existence of a modifier or a non-crashing render.

### IME-responsive forms and focused input

- Never use an IME/available-height threshold to switch a focused text field between distinct Compose branches, parent chains or keys. When the keyboard changes the viewport, that can dispose the focused field, dismiss the IME and create a repeated resize/focus loop.
- Keep the text field and its parent hierarchy stable for every viewport size. Height-dependent conditions may change visual metrics (padding, spacing, typography and dimensions), but must not reparent, replace or conditionally remove a focused field. Keep one stable scroll parent for compact forms; include the action row there when that is the chosen layout.
- For a regression test, start with a comfortably tall modal, scroll to and touch a real input field, assert focus, then shrink the measured modal viewport below the responsive threshold while it remains focused. Assert the same field node remains focused and visible and still accepts text. Run the case on the API 25 target and a modern API; an already-compact initial render or text injection without a touch/focus transition is insufficient.
- A simulated viewport contraction is not a physical keyboard test. Record actual emulator/head-unit keyboard behavior separately and never infer it from a green Robolectric run.

### D. Review the resulting code before spending time on broad tests

Before creating the implementation commit or launching the full test suite:

1. Inspect the entire diff, not only the edited lines.
2. Reconstruct the after-layout from the final code and compare it with the before-layout hypothesis.
3. Re-check parent constraints, neighboring components, shared callers, RTL, four themes, compact viewport and banner-visible/hidden behavior as relevant.
4. Check that tests assert the real requirement and do not merely validate an implementation detail.
5. Correct any issue found at this stage. Do not use a long test run as a substitute for this review.

## 4. Validation and delivery

### Strict CI run discipline (mandatory)

- Treat the full `Build Android APK` workflow as the final acceptance gate, not as a progress indicator. Do not push intermediate code revisions or create commits just to obtain another check while a requested change is still being implemented.
- Complete the entire planned change set first: inspect the relevant source and tests, implement the coherent solution, update its required records, review the complete diff, and only then push/open the PR and allow the full gate to run. Prefer one cohesive final commit. If several commits are unavoidable, finish them on the task branch before opening the PR so they do not each trigger a PR synchronization run.
- For one finalized PR head, launch only one full Android gate. Do not run an equivalent manual `workflow_dispatch`, duplicate PR, or additional full workflow merely to watch progress. A focused check is justified only when it answers a distinct question and will not duplicate the full gate.
- The existing `.github/workflows/build-apk.yml` concurrency rule is a required safeguard: its group is scoped to the workflow and Git ref, and `cancel-in-progress: true` must remain enabled. New commits to the same PR/ref must supersede and cancel an older in-progress run; an older pending run must not hold up the latest revision. Keep different PRs/branches in separate groups. Do not add the commit SHA to the group key, because that would give each revision a different group and defeat supersession.
- Automatic cancellation is a backstop, not a batching strategy. It can cancel only pending or still-running work; it cannot erase a completed run from GitHub history. Avoid unnecessary runs by not publishing intermediate revisions in the first place. A cancelled superseded run may remain visible in history; the latest run for the latest head is the one that matters.

- **Hard stop when cancellation is unavailable or unconfirmed:** before launching a replacement full run, inspect every existing run for the same PR/ref. If an obsolete run is pending or in progress, cancel it and verify its state is `cancelled` (or wait until it has actually completed). Do not rely on `cancel-in-progress` as proof that cancellation happened. If no cancellation action is available, or the state cannot be confirmed, do not launch the replacement run; stop and ask for the user to cancel it manually, then re-check. Never create a newer queued run behind an older one as a workaround.
- Documentation-only changes must remain documentation-only across the entire PR diff. The workflow's `paths-ignore` rules prevent an APK build only when every changed path in the PR is ignored. A documentation-only commit added to an existing PR that still contains app/test/build changes is **not** a docs-only PR and will trigger the full Android workflow again.
- Never append a documentation-only commit to an application PR after its full gate has passed. Either include all required documentation before the first full gate, or create a separate docs-only PR after the application PR. Do not mix a later docs-only change into a previously validated code PR.
- Changes limited to `docs/**`, `.github/workflows/**`, or the root `README.md` must not build an APK under the current workflow filters. Preserve those filters. Do not weaken or remove them without a specific reason and an explicit explanation of the CI impact.
- If a necessary code change arrives while a same-PR run is active, let the new head supersede it through the concurrency rule; do not start a second independent full run. If cancellation is not occurring, inspect the event/ref and concurrency group before starting anything else.
- The final delivery gate is a successful `Build Android APK` run for the exact current PR head SHA. A success on an older SHA is stale as soon as a newer code/test/build commit is pushed. After the exact head passes, do not add further code/test/build changes without another gate; documentation needed afterward belongs in a separate docs-only PR.
- When a run fails, inspect its failed step and logs before retrying. Fix the confirmed cause first; do not blindly queue repeated full runs. Use a failed-job-only rerun only when no source change is needed and the failure is demonstrably transient/infrastructure-related.

See [CI_VALIDATION_POLICY.md](CI_VALIDATION_POLICY.md) for the operational checklist and the documented #1215/#1216 example.


- Do not launch the Android APK build for documentation-only or CI-workflow-only changes. The normal `push` and `pull_request` triggers in `.github/workflows/build-apk.yml` must ignore `docs/**`, `.github/workflows/**` and the root `README.md`. GitHub runs the workflow when at least one changed path is not ignored, so a mixed documentation-plus-application change still receives the complete gate. Keep `workflow_dispatch` available for deliberate manual validation.
- Start with the smallest focused test relevant to the changed feature when practical.
- For normal implementation PRs, the existing `Build Android APK` workflow is the pre-merge gate: `:app:testDebugUnitTest`, Android Lint, Debug APK assembly, APK verification and artifact upload.
- Run broader test combinations when the changed dependency graph or risk warrants them; do not indiscriminately run unrelated diagnostic workflows.
- A green unit test or CI run proves only what the test/build actually covers. It does not prove physical Binder, MCU, tuner, Bluetooth factory-app or head-unit behavior.
- Use a task branch based on the verified latest `main`; prefer one cohesive commit/tree update for related files and open a PR.
- Verify that the latest successful PR check belongs to the exact current PR head SHA. Do not merge a newer, unvalidated head.
- Squash-merge only after the required gate passes; use the expected head SHA when merging. Confirm the merge commit and refreshed `main` afterward.
- Never claim a test, build, artifact upload, screenshot inspection or physical-device check that was not actually completed.
- Keep the owner informed with durable findings, not generic progress messages. Do not promise background work.

## 5. Change records are part of implementation

For every substantive task that changes application code, UI, behavior, build configuration or assets, add a dated entry under `docs/changes/` using [CHANGE_RECORD_TEMPLATE.md](CHANGE_RECORD_TEMPLATE.md). Keep it concise but complete. It must record:

- the user's request and the actual starting behavior/cause;
- the affected dependency path and files;
- the intended visual/behavioral before-and-after result;
- the invariants explicitly checked as unaffected;
- tests/build/CI actually run, with pass/fail and exact PR/head/merge SHA;
- physical-device checks not performed and remaining uncertainty.

Record important rejected approaches or reversions when they explain a decision and prevent the same mistake. Update the record after the task's final outcome; do not leave it claiming a planned test or merge already happened.

## 6. Lessons learned, documentation and conflict resolution

- After a substantive fix is verified, add a concise reusable entry to `docs/LESSONS_LEARNED.md` describing the actual root cause, the proven solution and the regression guard. Do not record an unverified hypothesis as a lesson.
- Keep this file and `PROJECT_MAP.md` current when architecture or permanent constraints change.
- Treat the current source and tests as the implementation truth; use the map to find owners and call paths, not as permission to skip code review.
- When a newer explicit owner instruction conflicts with an older note, follow the newer instruction and update the note in the same task.
- Historical AI Studio prompts, stale phase notes and old chat summaries do not override the current repository or a newer owner-approved decision.


## Local USB player ownership and integration

- Entering/opening the USB tab is an explicit Quick Cockpit local-playback request: if a local session already owns source 15, leave it running; if a suspended local session exists, resume its exact track, queue and saved position; otherwise start the first track of the selected folder, or the first track in the complete mounted USB library when no folder is selected. Preserve the folder choice across source-tab changes while Media Hub remains mounted. This uses the app-owned MediaPlayer and the existing source-15/factory-pause safety gates; do not issue OEM factory PLAY as a side effect of page entry.
- Keep the OEM USB Binder/provider alive and untouched. Never force-stop, unbind, replace or mutate the ZhongHong music application. The local library scans mounted USB paths independently; OEM ContentProvider metadata is optional enrichment only.
- Before local start require a readable canonical audio file contained inside a currently mounted USB root, a bound/live OEM service, a stable stopped OEM player state, Logic source 15 readback, hasFocusById(15) == true, and Android audio focus. Any unknown result fails closed.
- During preparation and playback, continuously verify source-15 focus, OEM playback stopped state and that the selected file remains inside a mounted volume. Pause Quick Cockpit locally before attempting to pause an OEM player that has resumed; then stop/release local ownership on any loss of proof.
- Keep the local playlist independent from the factory playlist and from the browser folder selection after a track starts. A new folder browsing action must not replace the active queue.
- Route Logic media callbacks 85/79, 87/88, 126 and 127 to the local player only while its verified owner state is true. Keep existing radio preset navigation and Bluetooth serial transport unchanged when the local owner is inactive.
- When switching from local USB to Radio, Bluetooth, AUX, Video or another source, await local player stop/audio-focus release before dispatching the next source command. All dedicated Bluetooth transport buttons must obey the same handoff order.
- The USB page must use the CockpitPageViewport-derived metrics, not fixed screen assumptions. Re-evaluate toolbar, panel padding, player artwork and touch targets in both banner-visible and banner-hidden layouts.


- Reverse-camera state must be freshly queried from the Logic AIDL getter during USB local playback. Unknown, malformed or unavailable reverse state blocks local start or stops an active session; a stale cached false value is not proof of safe operation.
- Never release Logic source 15 solely because the numeric source ID remains 15. For an established session, release only while hasFocusById(15) still confirms our source focus. For a failed initial reservation, roll back only a transition this handoff successfully requested from a different known prior source.
- USB playback modes (Order, Repeat All, Repeat One and Shuffle) remain inside Quick Cockpit and never change the OEM player's queue. Seeking must revalidate ownership before applying the position.


- Never adopt Logic source 15 when the local controller is not already the established owner. A known previous source other than 15 is required before requesting source 15; an unknown or already-15 source fails closed without taking it over.
- Once the exact file has passed validation and the factory player is confirmed stopped, pause competing launcher Radio/BT/external audio before requesting Logic source 15. Do not wait until after source-15 focus is acquired while another launcher source may still be audible.

- Every local-to-factory/player handoff must send an OEM USB PAUSE and observe a continuous stopped window even when the first isPlaying read already says false. A single false sample cannot rule out the delayed factory MediaCtrlManager focus-resume callback.
- On orderly teardown, stop/release the local MediaPlayer and close its file descriptor first; keep Android duckable audio focus while re-pausing/confirming OEM USB and synchronously cleaning the Logic source-15 entry. Only then abandon Android focus. If Android focus has already been lost and source 15 is still current, retain the lease instead of restoring the previous factory player under another app.
- Before releasing an inactive source-15 stack entry, read the active destination and its hasFocusById value again immediately before release; then verify the active destination again after release. If any read is unknown or changes, keep the handoff fail-closed.

- Do not add a new source-scoped focus wait to ordinary factory source selection, or treat an unknown reverse read as a global media-route block; both change existing non-local source behaviour and can prevent factory Bluetooth/USB recovery. Preserve the existing acknowledged Logic source-ID contract for ordinary Radio/USB/BT routes. Apply fail-closed unknown-reverse checks only while acquiring, retaining, or handing off the isolated local USB source-15 lease; before releasing that lease, still require the concrete destination's source-scoped focus.

## 2026-12-30 — Stacked PRs and pre-merge APK validation

- Do not leave a feature PR stacked on another open PR when the owner needs to install and test the complete result before merging. The repository workflow is gated by PR base branch; a stacked PR targeting a feature branch may receive no full Android gate at all.
- Before changing a stacked PR's base, inspect both PRs, their exact head SHAs and the merge-base/diff. Retargeting the follow-up PR to `main` makes its diff include the dependency PR's commits; describe that explicitly so the owner knows the APK is the combined tree.
- Trigger the existing workflow with one final synchronize event only after the full implementation and documentation are ready. Do not create a duplicate PR or run a parallel manual build. Verify the run's exact head SHA, every required step (unit tests, Lint, APK build, APK verification and artifact upload), and the artifact itself before calling the build successful.
- If the follow-up PR already contains the dependency PR's full commit history and passes the combined gate, merge the follow-up PR once into `main`; then close the dependency PR as superseded/included, not as a second merge. This avoids duplicate application of the same commits.
- Keep physical head-unit acceptance distinct from CI acceptance. A green workflow proves the JVM/Robolectric, lint and APK tasks completed; it does not validate proprietary Logic/Binder focus arbitration, MCU behavior, Bluetooth timing or real-device audio.
- Verified on PR #255: the original stacked target prevented the workflow from running. Retargeting #255 to `main` and one documentation synchronize event triggered Build Android APK #1411 on exact head `972375d14d56d240eec5221e585ce3b472cd71d1`. Unit tests, Android Lint, Debug APK build, APK verification and artifact upload all succeeded. The APK artifact was `quick-cockpit-debug-apk`. The combined PR was squash-merged as `f423af492f7e147ff464b364eeda131408ccd87a`; physical head-unit acceptance remains outstanding.
