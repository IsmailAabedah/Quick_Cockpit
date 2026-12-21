# CI Validation Policy — Strict Run Discipline

_Last updated: 2026-12-22_

This policy prevents unnecessary GitHub Actions runs, keeps the final Android validation focused on the actual deliverable, and ensures that an outdated check never delays the latest revision.

## 1. Classify the complete change set

The `Build Android APK` workflow is required for changes to application code, tests, Gradle/build configuration, or app assets.

A change limited to `docs/**`, `.github/workflows/**`, or the root `README.md` does not need an Android APK. The current `.github/workflows/build-apk.yml` already excludes these paths from its `push` and `pull_request` triggers.

**Important GitHub behavior:** path filters evaluate the changed files in the whole PR against its base branch, not only the latest commit. If a PR contains Kotlin/app/test changes and a later commit changes only documentation, the PR is still a mixed code PR and the full APK workflow runs again. The latest commit being documentation-only does not change the PR's overall classification.

Therefore:
- Include all necessary documentation in the implementation branch before its first full validation run; or
- After an application PR has passed, put later documentation-only work in a separate docs-only PR.
- Never add a docs-only follow-up commit to an already validated application PR.

## 2. Batch implementation before publishing

For each requested task:

1. Read the applicable project rules and map, then inspect the relevant implementation and regression tests.
2. Complete the planned code, tests, and required task records as one coherent change. Do not publish incremental checkpoints just to trigger CI.
3. Review the full final diff, including neighboring behavior and test coverage.
4. Commit/push the completed revision and open the PR only after the task branch is ready. Prefer one cohesive commit. If multiple commits are needed, create them on the task branch before opening the PR.
5. Let one full Android gate validate the final PR head. Do not launch an equivalent manual workflow or duplicate PR check for the same source tree.

A second full run is justified only when relevant source/test/build inputs changed after the previous gate, or when a genuinely transient infrastructure failure requires a retry after its logs have been reviewed.

## 3. Supersede stale runs automatically

The workflow already has the required safeguard:

- A concurrency group scoped to the workflow and Git ref.
- `cancel-in-progress: true`.

Keep this behavior. Updates to the same PR share the PR merge ref, so a newer PR revision cancels an older run that is still running. A newer pending run replaces an older pending run. Different PRs/branches remain independent and must not cancel one another.

Do not put the commit SHA in the concurrency group key: that would create a separate group per revision and would prevent newer commits from superseding older runs.

Automatic cancellation has a precise limit: it stops only pending or in-progress runs. A completed run remains in GitHub history and cannot be retroactively cancelled. This is why batching changes before the first full run is mandatory; concurrency is the safety net for an unavoidable later correction, not permission to create unnecessary commits.

If a new revision is pushed while a same-PR run is active, allow the existing concurrency rule to cancel the obsolete run. Do not start an additional manual run. If GitHub does not cancel it, inspect the workflow event, ref, and concurrency-group value before launching anything else.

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
- [ ] No intermediate revision or duplicate manual workflow has been published.

After publishing:
- [ ] Only the final full gate is relied upon for code changes.
- [ ] Any obsolete in-progress run is superseded by the same-ref concurrency rule.
- [ ] The successful check SHA exactly matches the current PR head.
- [ ] No new relevant commit was added after that successful check.
