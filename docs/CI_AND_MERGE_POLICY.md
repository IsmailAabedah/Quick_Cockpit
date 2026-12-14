# CI and Merge Policy

## Required validation

- The `Build Android APK` workflow performs the complete pre-merge gate for pull requests targeting `main` or `master`: unit tests, Android Lint, Debug APK assembly, APK verification, and APK artifact upload.
- A pull request must have a successful `Build APK` check before it is squash-merged.
- The full workflow is also available through `workflow_dispatch` for deliberate manual verification.

## Avoid duplicate work

- A push to `main` first runs a lightweight gate: it checks whether the pushed commit is associated with a merged PR and whether that PR's latest `Build APK` check succeeded. If both are true, it skips the duplicate full build.
- If a direct push is made, no associated merged PR exists, or the PR's latest `Build APK` check is missing or unsuccessful, the push automatically falls back to the full validation workflow. Prefer PR-based changes; direct pushes remain covered by the fallback.
- The settings and vehicle-sprite diagnostic workflows are manual-only. The normal PR workflow already runs the complete unit-test suite; use the targeted diagnostics only when investigating a relevant failure.

- The post-merge detector uses the GitHub API with read-only permissions. If its lookup fails, it defaults to running the complete build rather than skipping validation.

## Build cache and artifacts

- Keep Gradle's project-level build cache enabled. Do not pass `--no-build-cache` to routine CI builds.
- Keep routine Gradle output at the default lifecycle level with `--stacktrace --console=plain`; use `--info` only for a deliberate diagnostic rerun.
- Publish the Debug APK artifact. Dashboard theme previews are not CI deliverables: the integration test retains its in-memory bitmap/rendering assertions but does not write preview PNGs or upload a `quick-cockpit-dashboard-theme-previews` artifact.

## Change batching and workflow concurrency

- Complete the dependency trace, production change, focused regression tests and documentation updates as one batch before publishing.
- Use one cohesive tree update and one initial implementation commit for related files. Do not create a commit per file or use repeated micro-commits to discover issues.
- Run focused checks before publishing when practical; after the finished batch is pushed, allow one complete PR workflow to validate that exact head.
- The workflow concurrency group uses `cancel-in-progress: true`. Never push another commit to the same PR branch while its run is queued or active; the newer run can cancel the previous one. Wait for the current run to become terminal before preparing a corrective batch.
- On failure, inspect the exact job, test XML/report artifact and logs, then group every verified related fix into one corrective commit. Allow one new PR workflow for that corrected head.
- Do not close/reopen a PR, edit metadata, or create an empty/dummy commit to trigger validation. For a confirmed transient runner failure with no code changes required, use the supported GitHub Actions rerun operation once the original run is terminal.
- Keep one full PR validation as the only pre-merge gate; focused tests are investigation tools, not additional competing CI runs.
