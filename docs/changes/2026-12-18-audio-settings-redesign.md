# Change Record — 2026-12-18: audio settings screen redesign

## Request

- User's requested outcome: redesign the Media Hub audio settings opened by the "الصوت" action; compact master volume; improve profile selection; show equalizer only for Custom; make cabin distribution collapsible and initially closed; simplify sound enhancement copy; retain advanced tools; keep the title/back toolbar visible during body scrolling.
- Explicitly out of scope: changes to USB, Bluetooth, radio, media source selection, steering-wheel button routing, factory audio launches, MCU key contracts, alert banner placement, or root navigation layout.

## Starting state and cause

- Current observed behavior: audio screen displayed a tall three-row volume card with redundant min/max footer, profile buttons touched their heading, the custom three-band EQ appeared for every profile, cabin balance/fade could not be collapsed, and the title/back row used a cramped 36 dp strip.
- Evidence and root cause: MediaHubScreen.kt composes the back row as a sibling of AudioControlScreen, while AudioControlScreen.kt owns a separate verticalScroll. The UI had not reused the launcher's existing SettingsSectionBlock for cabin distribution. AudioEqPreset already carries real band values and McuRepository.applyEqPreset() confirms the existing three writes.
- Relevant parent/caller/shared-component path: Media Hub -> MediaHubScreen audio panel state -> fixed audio toolbar -> weighted AudioControlScreen scroll body. Preset callbacks flow through CockpitViewModel.applyEqPreset() to McuRepository.applyEqPreset().

## Planned result before coding

- Expected before-state: redundant volume row and excessive vertical space, fixed toolbar with minimal edge clearance, always-visible equalizer, non-collapsible cabin settings.
- Expected after-state: two-row compact master control; padded 48 dp sticky title/back toolbar with a 48 dp hit target; profile heading separated from a balanced two-row profile grid; custom EQ only for Custom; cabin section closed initially using the shared Settings accordion; a short Loudness feature label plus one explanatory line; advanced factory/beep controls unchanged.
- Layout/behavior budget: 952×600 landscape / about 634×400 dp; inner audio body is the only scrolling region; keep fixed toolbar outside it; maintain RTL order (title right, value/mute left; minus-slider-plus from right to left); cards use existing theme surfaces and adaptive compact padding; compressed viewport must retain toolbar while scrolling body.
- Nearby behavior that must remain unchanged: SYS_VOL uses the existing master-volume coordinator; mute remains SYS_MUTE; EQ preset selection continues using only bass, SYS_MID, treb; cabin sliders continue to write audiobal and audiofade; Loudness uses SYS_LOUD; Advanced callbacks remain unchanged.

## Implementation

- Files changed: AudioControlScreen.kt, MediaHubScreen.kt, SettingsModels.kt, MediaHubThemeIntegrationTest.kt, PROJECT_MAP.md, LESSONS_LEARNED.md.
- Summary: compact two-row volume card; 48 dp fixed title/back toolbar with a 48 dp hit target; two-row preset grid with Rock/Jazz/Classical/Spoken Word presets; custom-only equalizer; foldable closed-by-default cabin distribution; a non-duplicated Loudness label/explanation. No new hardware protocol keys or audio path was introduced.
- Rejected or reverted approach: did not put the back toolbar inside the vertical scroll; did not create new MCU commands or a custom accordion.

## Invariants checked

- [x] Global alert banner/root shell untouched; compressed route viewport exercised in UI regression fixture.
- [x] Top strip actions/order and navigation rail untouched.
- [x] 952×600 landscape / compact viewport exercised by Robolectric fixture.
- [x] Arabic RTL tested with measured title/value/mute ordering.
- [x] Four palettes exercised in the audio UI regression.
- [x] CAN, telemetry, vehicle sprites unchanged.
- [x] USB/Bluetooth/radio paths and factory callbacks unchanged.
- [x] Existing MCU keys and MasterVolumeCoordinator path retained.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Initial PR test compile | :app:testDebugUnitTest on head 3cebcbfe4472e2febc5cdb2f56acb140e99b5195 | Failed before test execution: unsupported assertDoesNotExist import; corrected with a pinned-API semantics-node absence check. |
| Full PR gate, run #1028 | [Build Android APK](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50299499489), head `8cafc366c73fefc152d089f727e7c6ccf957cf0c` | Failed: 433 tests, 3 failures. Lint and Debug APK assembly passed; APK verification and upload were skipped because the unit-test step failed. |
| Failure 1 — stale audio UI test | `CockpitUiRedesignTest.audioControlCenterFitsCompactHeadUnitAndUsesTheVehicleZeroToThirtyScale` | Expected removed `audio_master_volume_max_label`, always-visible equalizer, and initially expanded cabin sliders. Updating regression coverage to assert the slider's 0..30 semantics, Custom-only EQ and explicit cabin expansion. |
| Failure 2 — back hit area | `MediaHubThemeIntegrationTest.redesignedAudioControlsStayPinnedCompactAndModeAwareAcrossThemes` | Logical 48dp was compressed by `CockpitPageViewport`'s 0.88 compact density. Compensating the local dp size by the measured compact scale keeps a physical 48dp target. |
| Failure 3 — test fixture teardown | `MaintenanceScreenLayoutTest.maintenanceToolbarAndAddDialogFitHeadUnitLayout` | Suppressed Room exception showed an IO coroutine still ending a transaction after `MaintenanceRepositoryNotificationTest.tearDown` closed its in-memory database. Teardown now cancels and joins the scope before database close. |
| Corrective PR head validation | Full `.github/workflows/build-apk.yml` | Pending after the corrective commit; exact new PR head must pass all test, Lint, APK verification and upload steps. |
| Physical head unit | Not performed | No manual device/emulator testing requested or claimed. |
| Physical head unit | Not performed | No manual device/emulator testing requested or claimed |

## Delivery

- Branch: redesign/audio-settings
- PR: Pending
- PR head SHA validated: Pending
- Merge commit SHA: Pending
- Final main SHA verified: Pending

## Remaining limitations / follow-up

- Untested behavior: actual MCU/Binder interactions and visual rendering on the physical head unit.
- Device-specific uncertainty: platform/vendor Slider touch behavior and factory firmware response require device validation; the source-level command path is unchanged.
- Known follow-up: none unless exact-head automated tests expose a regression.
