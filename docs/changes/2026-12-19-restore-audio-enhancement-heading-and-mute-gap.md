# Change Record — 2026-12-19: restore audio enhancements heading and separate mute control

## Request

- User's requested outcome:
  - Restore the "تحسينات الصوت" section heading; the requested deletion was only the blank title line below it inside the Loudness row.
  - Increase the visible distance between the master-volume numeric badge and the mute button, which was still touching the value frame.
- Explicitly out of scope: changes to audio command meaning, MCU synchronization, volume limits, Bluetooth/call volume, USB, radio, steering-wheel controls, factory integrations, CAN, vehicle telemetry, the Media Hub toolbar or other pages.

## Starting state and cause

- Current observed behavior:
  - PR #163 had removed the whole parent section heading/icon row, not just the blank Loudness child title. The resulting card omitted the expected "تحسينات الصوت" heading.
  - The master-volume row placed the value pill immediately beside mute with only the default 4 dp Row spacing. The earlier test asserted relative ordering but did not require a minimum clear gap.
- Evidence and root cause:
  - AudioControlScreen.kt: the audio_enhancements_card contained only CockpitSwitchRow(label = "") after the parent heading was deleted.
  - SettingsUiKit.kt: CockpitSwitchRow skips its title Text when label.isBlank(), while retaining subtitle, switch, row click target and callbacks. The empty child title line was already removed; the parent header should not have been deleted.
  - AudioControlScreen.kt: the value badge was followed directly by the mute IconButton; the existing Row spacedBy(4.dp) left a visibly insufficient gap.
  - MediaHubThemeIntegrationTest.kt previously checked value-before-mute order but did not measure the actual bounds gap.
- Relevant parent/caller/shared-component path: MediaHubScreen audio tab -> AudioControlScreen -> CockpitGlassCard -> section heading Row + CockpitSwitchRow; master-volume controls are children of the same RTL Row.

## Planned result before coding

- Expected before-state: section heading absent; mute nearly touches the numeric value badge.
- Expected after-state:
  - Restore the localized section heading/icon.
  - Keep CockpitSwitchRow(label = "") so no second/blank child title line is composed; preserve subtitle and switch.
  - Place a dedicated 16 dp spacer between the value badge and mute button.
- Layout/behavior budget:
  - Keep content padding at 6 dp and do not add a separate vertical gap row under the section heading.
  - Existing master Row spacing is 4 dp; a 16 dp dedicated spacer adds a deliberate 20 dp local separation. Even at compact scale 0.88 that is 17.6 host dp before accounting for measured child padding.
  - Assert at least 12 host dp between the measured value node's left edge and mute node's right edge; cover the four theme profiles in Arabic RTL.
  - Ensure the Loudness subtitle is vertically centred in its switch row, proving the blank title line is not present.
- Nearby behavior that must remain unchanged: SYS_VOL / SYS_MUTE / SYS_LOUD keys and values, volume range 0–30, enabled/disabled gating, slider callback timing, subtitle wording and switch state.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/screens/AudioControlScreen.kt
  - app/src/test/java/com/example/MediaHubThemeIntegrationTest.kt
- Summary of the minimal change:
  - Restored the VolumeUp icon and localized "تحسينات الصوت" heading above the existing Loudness switch row.
  - Kept label = "" on CockpitSwitchRow; the shared component continues to omit only the blank label Text.
  - Added a 16 dp Spacer between the numeric badge and mute IconButton.
  - Extended the four-theme Compose test to assert the heading is present, old/empty child title remains absent, subtitle is vertically centred in the row, and the measured value-to-mute gap is at least 12 host dp.
- Rejected approach: removing the parent section heading to reduce card height. That removed meaningful section context and was not what the user asked for.

## Invariants checked

- [x] 952×600 landscape / approximately 634×400 dp compact viewport is represented by the existing compact Media Hub test host.
- [x] Arabic RTL element order and measured value-to-mute gap asserted.
- [x] Four themes asserted by the integration test.
- [x] Existing SYS_VOL, SYS_MUTE and SYS_LOUD callbacks/routes retained and tested.
- [x] No changes to CAN, freshness, warning semantics, Bluetooth/call volume, USB, radio, steering-wheel routing, factory launches, vehicle sprite or telemetry paths.
- [ ] Physical head-unit rendering and real MCU/Binder response: not performed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused Compose/Robolectric test | MediaHubThemeIntegrationTest.redesignedAudioControlsStayPinnedCompactAndModeAwareAcrossThemes | Passed as part of full unit-test stage, across all four design profiles. |
| Unit/Robolectric suite | [Build Android APK run #1040](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50394868499), exact PR head ce27f5c0aa7f3ed1e98d25fe906f4c5b7624543c | Success. |
| Android Lint | Same workflow run #1040 | Success. |
| Debug APK build / verification | Same workflow run #1040 | Debug APK build and APK verification succeeded. |
| APK artifact upload | Same workflow run #1040 | Debug APK artifact and unit-test report artifacts uploaded successfully. |
| PR CI | [Run #1040](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50394868499), exact head ce27f5c0aa7f3ed1e98d25fe906f4c5b7624543c | Completed with conclusion success; every required stage passed. |
| Post-merge workflow | [Run #1041](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50396003792), merge commit 4827f486f7c779d7c813217a7e825fea2466ba6f | Success; post-merge check confirmed prior exact-head PR validation and skipped the duplicate build. |
| Physical head unit | Not performed | No physical-device or live MCU/Binder validation is claimed. |

## Delivery

- Branch: fix/restore-audio-enhancements-heading-and-mute-gap
- PR: [#165 — Restore audio enhancements heading and separate mute control](https://github.com/IsmailAabedah/Quick_Cockpit/pull/165) (squash-merged).
- PR head SHA validated: ce27f5c0aa7f3ed1e98d25fe906f4c5b7624543c
- Merge commit SHA: 4827f486f7c779d7c813217a7e825fea2466ba6f
- Final main SHA verified before this documentation update: 4827f486f7c779d7c813217a7e825fea2466ba6f

## Remaining limitations / follow-up

- Actual visual appearance on the 952×600 physical head unit remains unverified.
- Automated UI tests verify Compose layout bounds and callback routing; they do not prove a real audio MCU accepted commands or that Binder/hardware state changed.
- No changes were made to hardware-facing audio synchronization or any unrelated media/vehicle subsystem.
