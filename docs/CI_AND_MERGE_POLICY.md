# CI and Merge Policy

## Required validation

- For pull requests that modify application/build inputs, the `Build Android APK` workflow performs the complete pre-merge gate for `main` or `master`: unit tests, Android Lint, Debug APK assembly, APK verification, and APK artifact upload.

## Path filtering — avoid non-runtime builds

- Both normal `push` and `pull_request` triggers ignore changes confined to `docs/**`, `.github/workflows/**`, and the root `README.md`. These files do not change the Android app binary, so an APK build for those changes alone wastes CI time and compute.
- The ignore list is intentionally narrow. If a commit/PR also changes any non-ignored path (application source, Gradle/build files, resources, assets, manifests, or other runtime inputs), GitHub runs the complete workflow.
- `workflow_dispatch` remains available for an intentional manual run. Do not dispatch it merely to validate a documentation-only edit; inspect the documentation diff instead.
- Workflow-definition-only changes are reviewed as CI configuration changes. They do not trigger the APK pipeline unless accompanied by a non-ignored application/build input.
- Any pull request that changes a non-ignored application/build path must have a successful `Build APK` check before it is squash-merged. A documentation-only or CI-workflow-only pull request is intentionally filtered out and does not need an APK check.
- The full workflow is also available through `workflow_dispatch` for deliberate manual verification.

## Avoid duplicate work

- For non-ignored changes, a push to `main` first runs a lightweight gate: it checks whether the pushed commit is associated with a merged PR and whether that PR's latest `Build APK` check succeeded. If both are true, it skips the duplicate full build. Documentation/CI-workflow-only pushes are filtered out before a runner is started.
- If a direct push is made, no associated merged PR exists, or the PR's latest `Build APK` check is missing or unsuccessful, the push automatically falls back to the full validation workflow. Prefer PR-based changes; direct pushes remain covered by the fallback.
- The settings and vehicle-sprite diagnostic workflows are manual-only. The normal PR workflow already runs the complete unit-test suite; use the targeted diagnostics only when investigating a relevant failure.

- The post-merge detector uses the GitHub API with read-only permissions. If its lookup fails, it defaults to running the complete build rather than skipping validation.

## Build cache and artifacts

- Keep Gradle's project-level build cache enabled. Do not pass `--no-build-cache` to routine CI builds.
- Keep routine Gradle output at the default lifecycle level with `--stacktrace --console=plain`; use `--info` only for a deliberate diagnostic rerun.
- Publish the Debug APK artifact. Dashboard theme previews are not CI deliverables: the integration test retains its in-memory bitmap/rendering assertions but does not write preview PNGs or upload a `quick-cockpit-dashboard-theme-previews` artifact.

## Change batching

- Group related repository edits into one commit/tree update instead of issuing a separate contents-API commit for every file.
- Run focused diagnostics during investigation, then rely on one complete PR validation before merge.
