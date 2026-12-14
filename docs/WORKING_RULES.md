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

- The global vehicle-alert banner is part of the normal `CockpitRoot` vertical layout, after `TopStatusStrip` and before the weighted `CockpitPageViewport`.
- It appears when active alerts exist and consumes real vertical space. The page height is the remaining measured space, not the full screen height.
- Never overlap, hide, clip, remove, duplicate or cover the banner to make another component fit. Preserve its insertion point, click-through to the notification center, count/severity semantics and active-alert source unless the user explicitly asks to change alert behavior.
- Every dashboard/page sizing change must reason about both banner-visible and banner-hidden states. Use the existing viewport metrics rather than fixed offsets based on an assumed banner state.
- Do not change the top strip's action order, meaning, callbacks or position as a side effect of another feature.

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
- Bluetooth/audio integration is device-specific. Preserve the current factory-app/MCU command path, pacing and safety gates. Do not invent playback titles/state, add MediaSession/PlaybackState/metadata or alternative broadcast tricks that are not supported by the device.
- Keep navigation compatible with the existing Neshan/offline-map use case; do not make an unrelated change require an online-only map provider.
- Keep the alert audio, call safety, reverse-camera/factory app launches and steering-wheel/MCU actions outside unrelated UI changes.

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

### B. Reassess after every failed validation before changing code

1. Do not respond to a failed CI run by immediately publishing another commit.
2. Wait until the workflow is terminal, then inspect the full JUnit XML, Gradle/Lint logs and exact source/test lines for every failure.
3. Classify each failure as a production defect, test/fixture defect, build/tooling defect or infrastructure failure. Record which downstream assertions/tasks did not execute.
4. Revisit the full parent/child measurement and modifier chain. Do not infer a production defect from a test assertion that stopped execution before the production behavior was checked.
5. Write down the verified root cause and regression check before editing. If evidence is insufficient, continue analysis and do not publish a commit.
6. Batch the verified production, test and documentation changes into one corrective commit. Start the next full CI only after the previous run has terminated; do not send speculative commits to probe the failure.

### C. Form and inspect the visual/behavioral hypothesis *before coding*

- First describe the current layout from its actual Compose tree and modifier order.
- Mentally simulate the proposed after-state from code: parent bounds, available width/height, density conversion, padding, gaps, alignment, item order, text direction, clipping and neighboring content.
- For vertical layouts, explicitly budget the top strip, global alert banner when present, section gaps, outer insets and remaining page height.
- For shared components, inspect every relevant caller so a local improvement does not unexpectedly resize or restyle other screens.
- Decide what must change and what must remain pixel-/behavior-wise unchanged before editing.
- Do not create AI-generated mockups or routine screenshots as a prerequisite. The owner prefers code-based visual reasoning because routine image creation adds time and does not replace understanding the Compose layout.
- A real screenshot/device capture may be used only when the code leaves a material visual ambiguity, a runtime-specific behavior cannot be resolved from source, or the owner explicitly asks for it. If it is unavailable, state the remaining uncertainty honestly; never describe a mental simulation as a physical-device visual test.

### D. Implement narrowly

- Make the smallest coherent change that achieves the requested result.
- Avoid opportunistic redesigns, unrelated refactors, dependency additions, renaming or cleanup.
- Preserve public behavior, neighboring controls, callbacks, ordering, semantics and safety/data states outside the requested scope.
- Add or update a regression test that protects the reason for the change, not merely the existence of a modifier or a non-crashing render.

### E. Review the resulting code before spending time on broad tests

Before creating the implementation commit or launching the full test suite:

1. Inspect the entire diff, not only the edited lines.
2. Reconstruct the after-layout from the final code and compare it with the before-layout hypothesis.
3. Re-check parent constraints, neighboring components, shared callers, RTL, four themes, compact viewport and banner-visible/hidden behavior as relevant.
4. Check that tests assert the real requirement and do not merely validate an implementation detail.
5. Correct any issue found at this stage. Do not use a long test run as a substitute for this review.

### F. Batch implementation, commits and CI

- Treat a task as one complete implementation batch. Finish tracing and editing all relevant production files, callers, tests and required documentation before publishing the branch.
- Run the smallest useful focused checks locally/in the available development environment first. Review the complete final diff and fix obvious issues before the first GitHub commit.
- Prefer one cohesive Git tree update and one implementation commit for the complete batch. Do not publish a sequence of micro-commits for individual files or small trial adjustments.
- Open or update the PR once the batch is ready. Do not push another commit to that PR branch while its CI run is queued or active: `.github/workflows/build-apk.yml` uses `cancel-in-progress: true`, so a newer run on the same PR can cancel the one already running.
- Do not close/reopen a PR, edit PR metadata, or create dummy commits to provoke another validation run. These actions create avoidable workflow events and can cause cancellations or extra queued runs.
- If CI fails, let the current workflow finish and become terminal first. Inspect the exact failing step, logs and uploaded test reports; identify the verified root cause; then combine all related fixes, tests and documentation updates into one corrective commit. Only then allow one new PR validation run.
- When code is already correct and a completed run failed for a confirmed transient infrastructure reason, use the repository's supported GitHub Actions rerun action once after the original run is terminal; do not manufacture a new commit just to rerun the same code.
- Do not start overlapping diagnostic or duplicate full-suite workflows. A focused local check is useful during investigation; the PR workflow is the single complete pre-merge gate.

## 4. Validation and delivery

- Start with the smallest focused test relevant to the changed feature when practical.
- For normal implementation PRs, the existing `Build Android APK` workflow is the pre-merge gate: `:app:testDebugUnitTest`, Android Lint, Debug APK assembly, APK verification and artifact upload.
- Run broader test combinations when the changed dependency graph or risk warrants them; do not indiscriminately run unrelated diagnostic workflows.
- A green unit test or CI run proves only what the test/build actually covers. It does not prove physical Binder, MCU, tuner, Bluetooth factory-app or head-unit behavior.
- Use a task branch based on the verified latest `main`. Publish one cohesive commit/tree update for the finished initial batch, then open one PR.
- Keep the PR branch unchanged while its CI run is queued or active. If a correction is needed, wait for the prior run to become terminal, then publish one consolidated corrective commit; allow that commit to trigger one new full PR validation.
- Verify that the successful PR check belongs to the exact current PR head SHA. Do not merge a newer, unvalidated head.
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

Record important rejected approaches or reversions when they explain a decision and prevent the same mistake. If a build/test/CI failure reveals a reusable prevention lesson, link its lesson ID from [QUALITY_LESSONS.md](QUALITY_LESSONS.md) and record exact failing/corrected heads and runs. Update the record after the task's final outcome; do not leave it claiming a planned test or merge already happened.

## 6. Project-wide quality lessons

- Maintain [QUALITY_LESSONS.md](QUALITY_LESSONS.md) as an append-only, project-wide prevention log. It is not limited to the screen or component that exposed the failure; lessons from test fixtures, Kotlin/API compatibility, Compose measurement, build configuration, CI concurrency and cross-feature interactions apply wherever relevant.
- Add an entry when an actual failure exposes a reusable rule or a regression risk. Record the observed symptom, verified root cause, preventive rule and the regression check that guards it.
- Keep entries concise and actionable. Do not copy entire logs, speculate about an unverified cause, log secrets, or add trivial failures that have no transferable lesson.
- Before implementing or testing a task, scan the relevant lessons even when they came from another feature area. Apply any general testing/process rule that fits the current change.
- Mark a lesson as guarded only after the corrective test/check has actually passed; keep pending validation explicit.


## 7. Documentation and conflict resolution

- Keep this file and `PROJECT_MAP.md` current when architecture or permanent constraints change.
- Treat the current source and tests as the implementation truth; use the map to find owners and call paths, not as permission to skip code review.
- When a newer explicit owner instruction conflicts with an older note, follow the newer instruction and update the note in the same task.
- Historical AI Studio prompts, stale phase notes and old chat summaries do not override the current repository or a newer owner-approved decision.
