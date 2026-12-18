# Change Record — 2026-12-18: audio master-volume spacing and Loudness row

## Request

- User's requested outcome: add separation around the master-volume title/value/mute row and the lower minus/slider/plus row; remove only the redundant Loudness title while retaining its explanatory sentence and the existing switch/effect.
- Explicitly out of scope: changing SYS_VOL, SYS_MUTE or SYS_LOUD routing; USB, Bluetooth, radio, steering-wheel buttons, factory launches, CAN, vehicle telemetry, or the Media Hub fixed toolbar.

## Starting state and cause

- The master-volume header and control rows filled the available card width without their own horizontal inset. The card's content inset was 7 dp, which left the header title and mute control visually too close to the outer edges.
- The two master-volume rows had only a 3 dp vertical arrangement gap. All descendants are measured inside `CockpitPageViewport` compact layout density, so local dp values must be assessed against the smallest scale.
- `CockpitSwitchRow` always composed a title `Text`; passing an empty label would leave an empty title line and keep the Loudness explanation lower than necessary.
- A test compile attempt also exposed a test-scope issue: the new assertion initially referred to `audioState`, which was only a parameter of the rendering helper, not a local value in the calling test.

## Planned result before coding

- Keep the existing Arabic RTL element order and all audio callbacks.
- Give both master-volume rows their own horizontal inset and a visible, measured vertical gap.
- Display the Loudness explanation directly beside its switch without the redundant title line.
- Measure the actual child/card bounds across the four design profiles; verify that Loudness still emits the established SYS_LOUD value.

## Implementation

- `app/src/main/java/com/example/ui/screens/AudioControlScreen.kt`: applied 8 dp horizontal padding to both master-volume rows and increased their local vertical gap to 16 dp. The 16 dp choice retains more than 12 host dp after the 0.88 compact scale.
- `app/src/main/java/com/example/ui/components/SettingsUiKit.kt`: `CockpitSwitchRow` now omits only the title Text when `label.isBlank()`; subtitle, switch, row hit target and callback remain intact.
- `app/src/test/java/com/example/MediaHubThemeIntegrationTest.kt`: extended the existing four-profile RTL geometry test to measure insets/gap, confirm the redundant title is absent, confirm the explanation remains visible and confirm the same SYS_LOUD write. The initial state object is declared in the test scope and shared with the render helper.

## Invariants checked

- [x] Arabic RTL ordering of title, value and mute button remains unchanged.
- [x] Existing SYS_VOL, SYS_MUTE and SYS_LOUD key/value mappings remain unchanged.
- [x] Shared CockpitSwitchRow call sites in SettingsSectionsPartA, SettingsSectionsPartB and AudioControlScreen were reviewed; the new blank-label behavior is used only by the subtitle-only Loudness row.
- [x] USB, Bluetooth, radio, steering-wheel routing, factory launches, CAN and vehicle data paths are unchanged.
- [x] Four theme profiles and the compact audio viewport are covered by the existing Compose integration test.
- [ ] Physical head-unit rendering and MCU/Binder behavior: not verified.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Initial PR gate, run #50309763761 | [Build Android APK](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50309763761), head `5a86808e625940ab149d3d5b136eac7b303794d9` | Failed before test execution: `compileDebugUnitTestKotlin` reported unresolved reference `audioState` in the new test. Android Lint and Debug APK assembly passed; APK verification/upload were skipped. |
| Scope correction | Commit `22c7b7e8da197f80dc294c251634610eb14db72e` | Declared `initialAudioState` in the test scope, passed it into the render helper and used it for the expected SYS_LOUD value. |
| Final exact-head PR gate, run #1035 | [Build Android APK](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50310797730), exact head `22c7b7e8da197f80dc294c251634610eb14db72e` | Success: Unit tests, Android Lint, Debug APK assembly, APK verification and artifact upload all succeeded. Both workflow jobs completed successfully; debug APK and unit-test report artifacts were uploaded. |
| Physical head unit | Not performed | No manual device/emulator test is claimed. |

## Delivery

- Branch: `polish/audio-panel-spacing`
- PR: [#161 — Refine master-volume spacing and Loudness display](https://github.com/IsmailAabedah/Quick_Cockpit/pull/161) (merged on 2026-12-18)
- PR head at record creation: `22c7b7e8da197f80dc294c251634610eb14db72e`
- Merge commit SHA: `68f272d2fbe6f774b187b7edf4837499afdeeb8b`
- Final main SHA verified: `68f272d2fbe6f774b187b7edf4837499afdeeb8b`

## Remaining limitations / follow-up

- Actual visual rendering on the physical 952×600 head unit remains unverified.
- The automated test verifies Compose geometry and callback routing; it does not prove real vehicle MCU/Binder response.
- PR #161 was squash-merged after the exact-head CI gate passed. Merge commit: `68f272d2fbe6f774b187b7edf4837499afdeeb8b`.
