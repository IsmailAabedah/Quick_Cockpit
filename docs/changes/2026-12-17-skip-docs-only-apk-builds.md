# CI path filtering — documentation-only changes

## Request
Prevent an Android APK rebuild when a commit or pull request changes only documentation or CI workflow definitions.

## Previous behavior and cause
The normal `Build Android APK` workflow listened to every push and pull request targeting `main` or `master`. Its post-merge job ran only after a push had already started a workflow, so it could suppress a duplicate build but could not prevent a docs-only workflow invocation.

## Change
- Added identical `paths-ignore` rules to `push` and `pull_request` in `.github/workflows/build-apk.yml`: `docs/**`, `.github/workflows/**`, and root `README.md`.
- Kept `workflow_dispatch` unchanged.
- Documented the path-filter contract in `WORKING_RULES.md`, `CI_AND_MERGE_POLICY.md`, `PROJECT_MAP.md`, and `LESSONS_LEARNED.md`.

## Expected behavior
- Docs-only, workflow-definition-only, or root-README-only changes do not start the APK workflow.
- A mixed change containing any non-ignored file still starts the complete unit-test, lint, APK build, verification and artifact workflow.
- This is a CI trigger filter only; it does not change app source, Gradle configuration, dependencies, assets or runtime behavior.

## Validation
- Reviewed the workflow trigger block and all documentation changes against the current `main` baseline.
- No Android build or unit-test run is warranted for this workflow/documentation-only change; the filter itself prevents that unnecessary run.
- Physical app behavior is unaffected because no application files are changed.
