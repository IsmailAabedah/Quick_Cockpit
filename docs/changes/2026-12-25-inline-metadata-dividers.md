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

The following failed runs were diagnostic iterations on intermediate PR heads. Each exposed a distinct source/test issue; none is the accepted final validation:

| Workflow run | Confirmed failure | Correction carried into a later head |
|---|---|---|
| [#51793000619](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51793000619) | Kotlin compilation found an incorrectly scoped helper caused by a missing closing brace; the `HudPill` API change also broke existing text callers and placed composables inside a non-composable `forEachIndexed` callback. | Closed the composable scope correctly, preserved the text-based `HudPill` contract, added a distinct structured-items path and used a normal loop. |
| [#51797880817](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51797880817) | Application compilation found a missing `androidx.compose.foundation.layout.Row` import in `QuickSpriteVehicleViewport.kt`. | Added the required import. |
| [#51798137113](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51798137113) | Five UI tests failed because assertions still expected the old bullet-joined Text/semantics structure, or searched for labels at the old semantics node. | Updated assertions and tags to target the new row and its actual accessible text. |
| [#51811751820](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51811751820) | Unit-test compilation used unavailable `SemanticsNodeInteractionCollection.filter()` and `onFirst()` APIs. | Replaced those calls with APIs supported by the pinned Compose test dependency. |
| [#51812091970](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51812091970) | Unit-test compilation used an unavailable `onNode()` API. | Switched to supported tag-based Compose test matchers. |
| [#51812605101](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51812605101) | Application compilation passed, but unit-test compilation failed because `SemanticsConfiguration.getOrNull()` is not present in the pinned Compose BOM 2024.09.00. Lint and APK steps did not run. | Added an optional tag to the actual maintenance status-label Text and asserted it using `onNodeWithTag(..., useUnmergedTree = true).assertTextContains(...)`. |

**Accepted final gate:** [workflow #51816174959](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51816174959), on the exact PR head `227a53f4fdc683a24844769700841ba3b2e828e2`, completed with conclusion **success**. The Build APK job's unit tests, Android Lint, Debug APK build, APK verification and artifact upload all succeeded.

| Check | Final result |
|---|---|
| Application and unit-test compilation | Passed as part of the successful workflow |
| Unit/Robolectric tests | Passed |
| Android Lint | Passed |
| Debug APK assembly | Passed |
| APK verification | Passed |
| Debug APK artifact upload | Passed |
| Physical Android 7.1.2 head unit | Not performed |

## Delivery

- Application branch: `ui/inline-data-dividers-20261225`
- Pull request: [#239 — Unify inline metadata dividers across launcher](https://github.com/IsmailAabedah/Quick_Cockpit/pull/239)
- Validated PR head: `227a53f4fdc683a24844769700841ba3b2e828e2`
- Merge method: Squash
- Merge commit: `6a67794830b54a5eebdeebc81acb5fbf308cd2ab`
- Merge time: 2026-12-26T00:12:34Z
- Post-merge verification: PR state is `closed`, `merged = true`, and the refreshed `main` branch points to the same merge commit SHA.

## Remaining limitations / follow-up

- Physical appearance, touch behavior and integration on the actual Android 7.1.2 head unit have not been tested. Passing Compose/Robolectric tests, Lint and APK verification do not prove the screen's exact on-device rendering.
- No CAN, trip/maintenance data calculation or persistence, Bluetooth/USB/MCU transport, navigation or notification lifecycle behavior was changed by this UI task.
