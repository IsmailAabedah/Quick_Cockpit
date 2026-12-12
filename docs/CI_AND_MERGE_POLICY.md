# CI and Merge Policy

## Required validation

- The `Build Android APK` workflow performs the complete pre-merge gate for pull requests targeting `main` or `master`: unit tests, Android Lint, Debug APK assembly, APK verification, and APK artifact upload.
- A pull request must have a successful `Build APK` check before it is squash-merged.
- The full workflow is also available through `workflow_dispatch` for deliberate manual verification.

## Avoid duplicate work

- The full build does not run again on `push` to `main` after a successful PR check. A squash merge keeps the source tree that was validated by the PR workflow, so the second full build is redundant.
- Do not push changes directly to `main`. A direct push bypasses the automatic pull-request gate; for an exceptional direct change, manually dispatch `Build Android APK` against the exact resulting commit.
- The settings and vehicle-sprite diagnostic workflows are manual-only. The normal PR workflow already runs the complete unit-test suite; use the targeted diagnostics only when investigating a relevant failure.

## Build cache and artifacts

- Keep Gradle's project-level build cache enabled. Do not pass `--no-build-cache` to routine CI builds.
- Keep routine Gradle output at the default lifecycle level with `--stacktrace --console=plain`; use `--info` only for a deliberate diagnostic rerun.
- Publish the Debug APK artifact. Dashboard theme previews are not CI deliverables: the integration test retains its in-memory bitmap/rendering assertions but does not write preview PNGs or upload a `quick-cockpit-dashboard-theme-previews` artifact.

## Change batching

- Group related repository edits into one commit/tree update instead of issuing a separate contents-API commit for every file.
- Run focused diagnostics during investigation, then rely on one complete PR validation before merge.
