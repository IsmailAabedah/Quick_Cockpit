# CI Validation Policy — Strict Run Discipline

_Last updated: 2026-12-22_

This policy prevents unnecessary GitHub Actions runs, keeps the final Android validation focused on the actual deliverable, and ensures that an outdated check never delays the latest revision.

## 0. Non-negotiable rule: one final run, newest revision wins

This is a hard operating rule for every Quick Cockpit task:

1. **Do not launch the full Android workflow while implementation is still in progress.** Do not publish intermediate commits, push partial revisions, or open/update a PR merely to watch a check. Finish the requested changes, relevant tests, required documentation, and complete-diff review first.
2. **Use exactly one full Android gate for the finalized code/test/build change set.** Do not create a sequence of 3–6 full runs for successive intermediate versions, and do not start a duplicate `workflow_dispatch` or second PR check for the same source tree.
3. **The newest run must supersede an older run on the same PR/ref.** The older pending run must be replaced, and the older in-progress run must be cancelled automatically. The latest full gate must not sit queued behind an obsolete run.
4. **Verify supersession rather than assuming it.** When a necessary code correction is made after a run has started, confirm that the older same-PR run becomes `cancelled` and that the newer run is testing the latest head. If it remains queued behind an older run, stop and inspect the event/ref/concurrency group before proceeding; do not create still more runs.
5. **Do not rerun a successful gate without a relevant change.** A new full run is justified only if app source, tests, build configuration, or app assets changed after the successful run, or if logs establish a transient infrastructure failure that needs a retry.
6. **Hard stop if stale-run cancellation cannot be confirmed.** Before launching a replacement run, enumerate same-PR/ref runs. If an older run is pending or in progress, cancel it first and verify `cancelled` (or wait for actual completion). `cancel-in-progress: true` is not proof that cancellation occurred. If no cancellation action is available or its result cannot be verified, do not launch the replacement; ask the user to cancel the obsolete run manually, then re-check. Never queue a new full run behind an obsolete run.

A completed run cannot be cancelled retroactively; it remains in history. This is why batching before the first full run is mandatory. Automatic cancellation is a safeguard for an unavoidable correction, not a substitute for batching.

## 1. Classify the complete change set

The `Build Android APK` workflow is required for changes to application code, tests, Gradle/build configuration, or app assets.

A change limited to `docs/**`, `.github/workflows/**`, or the root `README.md` does not need an Android APK. The current `.github/workflows/build-apk.yml` already excludes these paths from its `push` and `pull_request` triggers.

**Important GitHub behavior:** path filters evaluate the changed files in the whole PR against its base branch, not only the latest commit. If a PR contains Kotlin/app/test changes and a later commit changes only documentation, the PR is still a mixed code PR and the full APK workflow runs again. The latest commit being documentation-only does not change the PR's overall classification.

Therefore:
- Include all necessary documentation in the implementation branch before its first full validation run; or
- After an application PR has passed, put later documentation-only work in a separate docs-only PR.
- Never add a docs-only follow-up commit to an already validated application PR.
- Never manually dispatch the Android workflow for a docs-only task. Review the documentation diff; do not generate an APK.

## 2. Batch implementation before publishing

For each requested task:

1. Read the applicable project rules and map, then inspect the relevant implementation and regression tests.
2. Complete the planned code, tests, and required task records as one coherent change. Do not publish incremental checkpoints just to trigger CI. Do not commit solely to obtain an intermediate check.
3. Review the full final diff, including neighboring behavior and test coverage.
4. Commit/push the completed revision and open the PR only after the task branch is ready. Prefer one cohesive commit. If multiple commits are needed, create them on the task branch before opening the PR.
5. Let one full Android gate validate the final PR head. Do not launch an equivalent manual workflow or duplicate PR check for the same source tree.

A second full run is justified only when relevant source/test/build inputs changed after the previous gate, or when a genuinely transient infrastructure failure requires a retry after its logs have been reviewed.

## 3. Supersede stale runs automatically — mandatory

The workflow-level concurrency safeguard in `.github/workflows/build-apk.yml` is mandatory and must remain enabled:

- The concurrency group is scoped to the workflow and Git ref. For a `pull_request` run, GitHub uses the stable PR merge ref, so updates to the same PR share the same group.
- `cancel-in-progress: true` cancels the older run that is still running when a newer run enters the same group.
- GitHub keeps at most one pending run in a concurrency group. A newer pending run replaces the older pending run rather than waiting behind it.
- Different PRs use different refs/groups and must remain independent. Never use the commit SHA in the group key: that would give each revision a different group and defeat supersession.

Operational requirements:
- When a new revision is unavoidable, rely on this same-ref supersession; do not start an extra independent full run.
- Confirm the superseded run is `cancelled` (or was already completed before the newer revision arrived) and that the latest run's head SHA matches the newest PR head.
- If an older run is still active or the newest run is queued behind it, do not accept that as normal. Inspect the workflow event, `github.ref`, concurrency group and workflow configuration, then correct the cause before launching further validation.
- If the older run remains pending/in progress and the available tools cannot cancel it, stop. Do not start a replacement that would queue behind it. The user must cancel it manually; verify its final state before any new full run is allowed.
- Do not use `workflow_dispatch` as a routine way to check a PR revision. A manual run may use a branch ref rather than the PR merge ref and therefore may not share the PR's concurrency group.
- Do not weaken or remove cancellation to make runs appear more orderly. It is the mechanism that prevents an obsolete full test from delaying the newest one.

Automatic cancellation has a precise limit: it stops only pending or in-progress runs. A completed run remains in GitHub history and cannot be retroactively cancelled. This is why batching changes before the first full run is mandatory; concurrency is the safety net for an unavoidable later correction, not permission to create unnecessary commits.

## 4. Exact-head acceptance rule

A PR is validated only when the latest successful `Build Android APK` run corresponds to the exact current PR head SHA. A green run for an older SHA does not validate a newer revision.

After the exact head passes:
- Do not add further app, test, Gradle, or build changes unless another full gate is intentionally required.
- Do not add documentation-only commits to that same mixed PR; use a separate docs-only PR.
- Do not rerun the successful full workflow merely for reassurance.

When a run fails, inspect the failed job, step, and logs first. Fix the confirmed cause before starting a fresh full gate. If no source change is needed and the failure is clearly transient/infrastructure-related, prefer rerunning only the failed job when that option is available instead of repeating all successful jobs.

## 5. Incident that established this rule

On 2026-12-21, the clock-emphasis PR had these relevant revisions:

- Build Android APK run [#1215](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50888410311) passed on code/test head `c774b8050de28ba36b160b91863f40731e8640cd`.
- After that success, a documentation-only commit `9e40240a187f3dd8a25536a70a4c57391c1ee4a2` was added to the same PR.
- Because the PR still contained app/test changes, its complete diff was mixed. The docs path filter could not suppress the PR workflow, so run [#1216](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50889866040) started again. That run later timed out in an unrelated Compose test; it did not invalidate the application-code result from #1215.

The workflow already had `cancel-in-progress: true`. That setting could not cancel #1215 because it had already completed before the documentation commit arrived. The root prevention is therefore to batch all changes before the first gate and keep post-validation documentation in its own docs-only PR. Automatic cancellation remains mandatory for any obsolete run that is still pending or running.

## 6. Maintainer checklist

Before publishing a task branch:
- [ ] All planned implementation, test, and documentation changes are complete.
- [ ] The complete diff has been reviewed.
- [ ] The PR's entire file set is classified correctly (code PR or docs-only PR).
- [ ] No intermediate revision, duplicate PR check, or manual full workflow has been launched.

After publishing:
- [ ] Only the final full gate is relied upon for code changes.
- [ ] Any obsolete in-progress run is superseded/cancelled by the same-ref concurrency rule.
- [ ] The successful check SHA exactly matches the current PR head.
- [ ] No new relevant commit was added after that successful check.
- [ ] A docs-only task did not generate an APK.
