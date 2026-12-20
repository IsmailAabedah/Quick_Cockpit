# Change Record — 2026-12-21: Vehicle showroom action layout

## Request

- User's requested outcome: remove the camera-angle reset button under the 3D vehicle and split the remaining row space equally between Hood Preview and Vehicle Settings.
- Explicitly out of scope: change to sprite camera behavior, startup rotation, drag handling, animation, HUD/sensor overlays, CAN or vehicle telemetry, status/TPMS/lighting cards, and the factory settings callback.

## Starting state and cause

- Current observed behavior: the action row contained the Hood Preview chip, a camera-reset icon button, and Factory Car Settings. Hood Preview was content-sized, camera reset had a fixed 38/40dp square target, and only Factory Car Settings received the remaining weight.
- Evidence and root cause: VehicleDetailsScreen.kt owned a local resetCameraToken, passed it to QuickSpriteVehicleViewport, and rendered an IconButton tagged reset_camera_btn. The two remaining actions did not have equal layout weights.
- Relevant parent/caller/shared-component path: VehicleDetailsScreen → QuickSpriteVehicleViewport → VehicleSpriteCanvasView / VehicleShowcaseStateMachine. The page-level state and button were removed; reusable renderer camera and state-machine APIs were not broadly rewritten.

## Planned result before coding

- Expected before-state: three controls with unequal width allocation.
- Expected after-state: only Hood Preview and Factory Car Settings remain, with equal widths and equal heights.
- Layout/behavior budget: both row children use Modifier.weight(1f); both keep the existing responsive height (38dp compact, 40dp regular); the row retains its 6dp spacing. The measured action widths are asserted equal within 1dp at the 634×400dp fixture across all four palettes.
- Nearby behavior that must remain unchanged: the Hood Preview toggle and factory settings callback, the 3D sprite view, drag/rotation and animation behavior, live vehicle overlays, CAN/data freshness and safety presentation.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/screens/VehicleDetailsScreen.kt
  - app/src/test/java/com/example/ui/VehicleDetailsThemeIntegrationTest.kt
  - app/src/test/java/com/example/CockpitUiRedesignTest.kt
  - app/src/test/java/com/example/VehicleSpriteShowcaseTest.kt
  - .github/workflows/build-apk.yml (concurrency recovery suffix only)
- Summary of the minimal change: removed the screen's camera-reset IconButton, local token state and corresponding renderer argument; assigned equal weight and equal explicit height to the remaining two controls; tagged the settings action for regression coverage.
- Test correction: the first test update used assertDoesNotExist, which was not present in the repository's pinned Compose UI Test API. It was replaced with a supported zero-node assertion. The next full run exposed four stale expectations for reset_camera_btn in older route/showcase tests (the sprite-showcase test ran on both API 25 and 36). Those tests now assert the remaining settings action and the absence of the removed control. No tests were skipped or weakened.
- CI recovery: after stale Actions runs were observed, only the workflow concurrency recovery suffix was advanced to ci-recovery-v6; task commands, test timeout and validation gates were unchanged.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space: untouched.
- [x] Top strip actions/order and existing navigation rail: untouched.
- [x] 952×600 landscape / approximately 634×400dp compact viewport: exercised by vehicle-details UI tests.
- [x] Arabic RTL and supported language/numeral behavior: labels and language handling unchanged.
- [x] Four themes and day/night polarity: four-palette action geometry test passed; sprite showcase tests passed on API 25 and 36.
- [x] Six dashboard presets / combined navigation + trip information: untouched.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions: untouched.
- [x] Vehicle sprite interactions/overlays: shared renderer and state-machine behavior untouched; showcase regression tests passed.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations: factory settings callback path preserved; other integrations untouched.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | VehicleDetailsThemeIntegrationTest.vehicleDetailsSurfacesRenderAcrossAllFourThemesWithoutChangingLiveStatusPresentation within the full unit suite | Passed; measured widths equal within 1dp and the removed button has zero nodes. |
| Unit/Robolectric suite | ./gradlew :app:testDebugUnitTest --stacktrace --console=plain | 447/447 passed, 83 suites, 0 failures, 0 errors, 0 skipped. Report artifact inspected. |
| Android Lint | ./gradlew :app:lintDebug --stacktrace --console=plain | Passed. |
| Debug APK build / verification | ./gradlew :app:assembleDebug --stacktrace --console=plain plus workflow APK verification and upload | Build passed; APK verification and artifact upload passed. |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50683004031, exact head 8180adc6bc52a92a1b4f648b148eae8278618897 | Completed successfully; unit tests, report upload, Lint, Debug APK build, verification and upload all passed. |
| Physical head unit | Not performed | Actual visual confirmation on the 952×600 API 25 head unit remains outstanding. |

## Delivery

- Branch: fix/vehicle-showroom-action-layout-20261221
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/177
- PR head SHA validated: 8180adc6bc52a92a1b4f648b148eae8278618897
- Merge commit SHA: 5eb0a7b4b3d0d007211e2e5238256d099cd7f284
- Final main SHA verified: 5eb0a7b4b3d0d007211e2e5238256d099cd7f284

## Remaining limitations / follow-up

- Untested behavior: none in the automated checks described above.
- Device-specific uncertainty: physical appearance and touch behavior have not been retested on the actual head unit.
- Known follow-up: install the merged APK and visually confirm the two equal-width controls on the physical screen.
