# Change Record — 2026-12-25: inline metadata dividers

## Request

- User requested replacing unattractive inline middle-dot separators with a consistent vertical divider throughout independent launcher metadata rows, including trip, maintenance and other relevant screens.
- Explicitly out of scope: CAN decoding/data meaning, trip lifecycle/calculations, maintenance scheduling/persistence, Bluetooth/USB/MCU transports, navigation, notifications lifecycle, or any hardware command behavior.

## Starting state and cause

- Independent metadata values were often flattened into one Text string with a literal middle dot. This made visual alignment and localization/RTL handling inconsistent.
- The initial implementation introduced a shared Compose row and theme-token-driven thin vertical divider. During validation, test semantics and test-API compatibility exposed several issues:
  - Earlier test run #51798137113 reported five runtime failures caused by old bullet-joined text expectations and test tags/semantics moving from Text nodes to merged rows. Those assertions were corrected to match the new accessible row structure.
  - The latest completed run at the time of this corrective change, #51812605101 on head 968e0275a2002b08e400cd899c921caa8289aeda, failed before executing tests: MaintenanceScreenLayoutTest called SemanticsConfiguration.getOrNull(), which is not available in the project's pinned Compose BOM 2024.09.00. Android Lint and APK steps were consequently skipped.
- Relevant path: CockpitStatusPill -> Maintenance schedule item -> MaintenanceScreenLayoutTest. The incorrect API usage was test-only; application Kotlin compilation had completed successfully.

## Planned result before coding

- Expected before-state: independent values separated by inconsistent inline bullet characters.
- Expected after-state: short metadata values render in a single measured Compose row with a narrow theme-token divider; RTL/LTR ordering is inherited from the surrounding layout; explanatory prose and meaningful status punctuation remain unchanged.
- Layout budget: divider thickness and alpha come from existing theme design tokens; row callers select compact heights/gaps; text remains single-line and ellipsized except where the caller explicitly requests wrapping. The head-unit reference viewport remains approximately 634×400 dp.
- Nearby behavior that must remain unchanged: all data, calculations, callbacks, screen navigation, state lifecycle, warning colors and hardware integrations.

## Implementation

- Files changed in the application PR:
  - app/src/main/java/com/example/ui/components/CockpitSurfaces.kt
  - app/src/main/java/com/example/ui/components/Gauges.kt
  - app/src/main/java/com/example/ui/components/QuickSpriteVehicleViewport.kt
  - app/src/main/java/com/example/ui/screens/BackupFileBrowserDialog.kt
  - app/src/main/java/com/example/ui/screens/BackupManagerDialog.kt
  - app/src/main/java/com/example/ui/screens/DashboardScreen.kt
  - app/src/main/java/com/example/ui/screens/DiagnosticsScreen.kt
  - app/src/main/java/com/example/ui/screens/MediaHubScreen.kt
  - app/src/main/java/com/example/ui/screens/NotificationCenterScreen.kt
  - app/src/main/java/com/example/ui/screens/ScreensaverOverlay.kt
  - app/src/main/java/com/example/ui/screens/TripAndMaintenanceScreen.kt
  - app/src/main/java/com/example/ui/screens/VehicleDetailsScreen.kt
  - app/src/test/java/com/example/CockpitInlineDataRowTest.kt
  - app/src/test/java/com/example/MaintenanceScreenLayoutTest.kt
  - app/src/test/java/com/example/MediaHubThemeIntegrationTest.kt
  - app/src/test/java/com/example/VehicleDetailsThemeIntegrationTest.kt
- Shared CockpitInlineSeparator and CockpitInlineDataRow provide the visual divider and structured metadata layout. The row merges its text descendants for accessibility while keeping decorative separators out of the spoken content.
- The maintenance regression test now targets the actual status-label Text with its own optional test tag. The existing status-container test tag remains in place. The test uses Compose's supported assertTextContains matcher instead of directly inspecting SemanticsConfiguration internals.
- No runtime data path or dependency was changed.

## Invariants checked

- [x] No CAN, trip, maintenance persistence/calculation, transport or hardware behavior changed in the reviewed diff.
- [x] Existing status-pill appearance and container tag remain unchanged; the new text tag is optional and only used for the targeted maintenance row.
- [x] The generic divider test covers all four theme profiles, Arabic/Persian RTL, English LTR and empty metadata.
- [x] Compact row heights and gaps remain caller-controlled; no extra navigation rail or banner layout was introduced.
- [ ] Physical head-unit appearance/interaction has not been tested.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Application Kotlin compilation | Build Android APK workflow #51812605101, head 968e0275a2002b08e400cd899c921caa8289aeda | Passed before test compilation |
| Unit-test source compilation | Same workflow, compileDebugUnitTestKotlin | Failed: unresolved SemanticsConfiguration.getOrNull() in MaintenanceScreenLayoutTest |
| Unit/Robolectric suite on that head | Same workflow | Not executed; compilation stopped first |
| Earlier runtime regression attempt | Workflow #51798137113 on an earlier head | 5 test failures; the corresponding assertions/semantics were subsequently revised |
| Android Lint | #51812605101 | Skipped because unit-test compilation failed |
| Debug APK build / verification | #51812605101 | Skipped because unit-test compilation failed |
| Final workflow for the corrective head | To be triggered after this consolidated correction | Pending |
| Physical head unit | Device interaction | Not performed |

## Delivery

- Branch: ui/inline-data-dividers-20261225
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/239
- Head SHA described above is the pre-correction head; validate the new exact head before delivery.
- Merge commit SHA: none; PR remains open and unmerged.
- Final main SHA verified: not applicable; main was not modified.

## Remaining limitations / follow-up

- The corrected status-label assertion must still pass the full PR workflow on the new exact head; no guarantee of success is claimed before that result.
- Automated Compose tests do not prove rendering on the physical Android 7.1.2 head unit. Physical verification remains not performed.
