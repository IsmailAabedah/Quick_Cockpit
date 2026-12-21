# Change Record — 2026-12-21: unified backup and restore modal workflow

## Request

- User's requested outcome: make backup creation, file selection, restore preview/confirmation and operation feedback work as one professional workflow on the compact head-unit display, including safe direct-file folder creation on Android 7.1.2.
- Explicitly out of scope: archive format/codec changes, restore transaction/rollback redesign, retention-policy changes, automatic scheduling policy changes, CAN/MCU/USB-media/Bluetooth/audio/navigation behavior, root/system partition access, and physical-device claims without a real device test.

## Starting state and cause

- Current observed behavior: API 23–28 opened a direct-file browser above the backup manager. The manager, browser and restore confirmation could therefore become stacked dialog/window stages; the progress/result behavior was not one continuous in-place workflow.
- Evidence and root cause: BackupManagerDialog previously delegated to a separate BackupFileBrowserDialog; the latter owned its own modal. The compact screen is 952×600 px (approximately 634×400 dp at density 1.5), so stacked windows and independent keyboard/inset handling risked reducing or destabilizing the usable entry area.
- Relevant parent/caller/shared-component path: SettingsScreen → BackupManagerDialog → CockpitImeAwareDialog / CockpitModalOverlayHost; the direct browser content uses BackupStorageRepository, while file/URI creation and restore remain owned by BackupRestoreCoordinator and CockpitViewModel.

## Planned result before coding

- Expected before-state: manager, direct-file browser and restore confirmation can be separate dialog/window stages.
- Expected after-state: one default-host CockpitImeAwareDialog with internal manager/browser/preview/confirmation states, fixed operation feedback and footer, and a weighted list that uses the measured height remaining after IME insets.
- Layout/behavior budget: landscape 952×600 px / approximately 634×400 dp; modal maximum height is derived from the measured host height and capped at 366 dp. Browser roots/breadcrumb/entries scroll in one LazyColumn; file-name or new-folder input, status/results and commit footer remain outside that list. Only the relevant input editor is shown at a time.
- Nearby behavior that must remain unchanged: Arabic RTL and English/Persian strings; API 23–28 permissions and direct-file roots; API 29+ SAF; stable storage-root identity and no silent USB fallback; archive codec/module validation/restore safety snapshot/rollback; existing backup scheduling/retention; all non-backup hardware paths.

## Implementation

- Files changed:
  - app/src/main/java/com/example/CockpitViewModel.kt
  - app/src/main/java/com/example/data/backup/BackupModels.kt
  - app/src/main/java/com/example/data/backup/BackupStorageRepository.kt
  - app/src/main/java/com/example/ui/screens/BackupManagerDialog.kt
  - app/src/main/java/com/example/ui/screens/BackupFileBrowserDialog.kt
  - app/src/main/java/com/example/ui/screens/SettingsScreen.kt
  - app/src/test/java/com/example/BackupDialogWorkflowTest.kt
  - app/src/test/java/com/example/data/backup/BackupStorageRepositoryTest.kt
  - .github/workflows/build-apk.yml (concurrency recovery suffix only; Gradle commands and timeout/task semantics unchanged).
- Summary of the minimal change:
  - Unified manager, API 23–28 browser, restore preview and confirmation under one modal host.
  - Added typed operation and result severity state; kept progress/outcomes inside the modal.
  - Added safe child-folder creation with single-segment validation, canonical containment, write probe and post-create verification/cleanup.
  - Retained direct-file and SAF archive operations through the same coordinator.
  - Removed duplicate ViewModel lifecycle helpers/imports and restored the existing home customization composable in SettingsScreen after compile diagnostics exposed those omissions.
- Rejected or reverted approach: no nested Dialog/AlertDialog stage and no test-timeout or build-command workaround for CI.

## Invariants checked

- [x] 952×600 landscape / approximately 634×400 dp compact viewport represented by the Compose/Robolectric test fixture.
- [x] Arabic-first UI with Arabic, English and Persian browser/manager messages retained.
- [x] Existing backup archive/restore coordinator, validation and rollback path retained.
- [x] CAN, MCU, USB media, Bluetooth, audio, navigation and vehicle-signal source files were not part of this PR's implementation diff.
- [x] API 23–28 direct-file path remains distinct from API 29+ SAF.
- [x] The workflow's test, lint, build and verification commands were not weakened.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused UI test | :app:testDebugUnitTest — BackupDialogWorkflowTest.directFileSaveKeepsOneDialogOpenThroughProgressAndResult | Passed on API 36 Robolectric using land-hdpi-952x600. |
| Storage tests | :app:testDebugUnitTest — BackupStorageRepositoryTest | 8 passed on API 25, including verified folder creation and unsafe/duplicate/traversal rejection. |
| Unit/Robolectric suite | Build Android APK run #1138, downloaded XML report artifact | 458 tests across 84 suites; 0 failures, 0 errors, 0 skipped. |
| Android Lint | Build Android APK run #1138 | Passed. |
| Debug APK build / verification | Build Android APK run #1138 | :app:assembleDebug, APK verification and artifact upload all passed; quick-cockpit-debug-apk artifact uploaded. |
| PR CI | [Run #1138](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50742895398), exact head 010a7faaf49cc858f447a2578d8065af5ea8d117 | All required jobs/steps passed. |
| Physical head unit | API 25 vehicle display, actual keyboard and mounted USB | Not performed. |

## Delivery

- Branch: feature/backup-dialog-workflow
- PR: [#185](https://github.com/IsmailAabedah/Quick_Cockpit/pull/185)
- PR head SHA validated: 010a7faaf49cc858f447a2578d8065af5ea8d117
- Merge commit SHA: ecc13872106b98d16f554e3de85d5016cd25291a (squash merge)
- Final main SHA verified: ecc13872106b98d16f554e3de85d5016cd25291a

## Remaining limitations / follow-up

- Untested behavior: physical USB mount discovery, permissions dialogs, keyboard resize/focus retention and touch ergonomics on the actual API 25 head unit.
- Device-specific uncertainty: vendor ROM storage mount exposure and actual on-device IME behavior can differ from Robolectric and must be checked on the head unit before claiming hardware validation.
- Known follow-up: perform a real head-unit save/restore test with internal storage and a mounted USB volume when the device is available; confirm the selected volume is not silently changed when unplugged.
