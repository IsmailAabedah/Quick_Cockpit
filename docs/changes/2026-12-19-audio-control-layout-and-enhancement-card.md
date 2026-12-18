# Change Record — 2026-12-19: audio control row layout and enhancement card height

## Request

- User's requested outcome: actually reduce the height of the audio-enhancements card after removing the Loudness title, and stop the master mute control from crowding the volume controls. The suggested arrangement was a shorter slider with the numeric value and mute control grouped on its physical left, separated from volume-up.
- Explicitly out of scope: changing audio command semantics, MCU synchronization, volume limits, Bluetooth/call volume, USB, radio, steering-wheel controls, factory integrations, CAN, vehicle telemetry, the Media Hub toolbar or other pages.

## Starting state and cause

- Current observed behavior:
  - The Loudness title text was hidden inside CockpitSwitchRow, but a separate parent-card heading row with a VolumeUp icon and the localized "تحسينات الصوت" title remained above it. The card therefore retained an unnecessary extra line.
  - Master volume used two vertically stacked rows: title/value/mute in the first, minus/slider/plus in the second. In Arabic RTL, mute and volume-up occupied the same physical left-side region at different heights. Increasing the gap between the rows or adding horizontal insets did not fix that alignment.
- Evidence and root cause:
  - AudioControlScreen.kt: audio_enhancements_card contained an independent heading Row before a subtitle-only CockpitSwitchRow(label = "").
  - AudioControlScreen.kt: audio_master_volume_card used a Column with two child Rows, which structurally aligned the mute and plus buttons at the same horizontal edge.
  - CockpitSwitchRow already skipped rendering a blank title Text while retaining the subtitle and Switch. The remaining height was in the parent heading, not that shared component.
- Relevant parent/caller/shared-component path: MediaHubScreen audio tab -> AudioControlScreen -> CockpitGlassCard, CockpitSwitchRow; the audio screen remains inside the existing scroll body beneath the fixed Media Hub toolbar.

## Planned result before coding

- Expected before-state: redundant title row remains; mute and plus occupy separate rows at the same physical edge.
- Expected after-state:
  - Enhancement card contains only the existing explanatory subtitle and Loudness Switch.
  - Master-volume controls share one RTL-aware row: title, minus, weighted/shorter slider, plus, a deliberate spacer, numeric value, mute.
- Layout/behavior budget:
  - Keep the current compact 952×600 landscape host target and four visual themes.
  - Use 10 dp horizontal inset for the one-row master controls, 4 dp baseline spacing and a dedicated 10 dp spacer after volume-up; Compose's RTL Row places numeric value and mute to the physical left of plus.
  - Reduce enhancement-card content padding from 9 dp to 6 dp after removing its redundant heading.
  - Verify measured control order, vertical alignment, slider width, edge insets, plus/value separation and final card heights in root bounds.
- Nearby behavior that must remain unchanged: SYS_VOL / SYS_MUTE / SYS_LOUD keys and values, volume range 0–30, enabled/disabled gating, slider callback timing, subtitle wording and switch state.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/screens/AudioControlScreen.kt
  - app/src/test/java/com/example/MediaHubThemeIntegrationTest.kt
- Summary of the minimal change:
  - Replaced the two master-volume rows with one RTL-aware Row. The slider remains weighted, so it takes the remaining width after reserving the title, buttons, number and mute control.
  - Added an explicit 10 dp spacer after volume-up, in addition to the baseline Row spacing, before the value/mute group.
  - Removed the separate "تحسينات الصوت" heading/icon Row from the enhancement card and reduced its content padding to 6 dp. The explanatory sentence, Switch, connected-state gating and SYS_LOUD callback remain.
  - Extended the four-theme Compose integration test to assert actual bounds and ordering for all six master-volume elements, the plus/value gap, useful slider width, edge insets, compact card heights and the unchanged SYS_MUTE / SYS_VOL / SYS_LOUD callback paths.
- Rejected or reverted approach: retaining two stacked master-volume rows and adding only more outer padding/gap; this cannot resolve the same-edge alignment between mute and volume-up.

## Invariants checked

- [x] 952×600 landscape / approximately 634×400 dp compact viewport is represented by the existing compact Media Hub Compose test host.
- [x] Arabic RTL order and measured control positions asserted.
- [x] Four themes asserted by the integration test.
- [x] Existing callbacks and MCU key/value routes retained and asserted.
- [x] No changes to CAN, freshness, warning semantics, Bluetooth/call volume, USB, radio, steering-wheel routing, factory launches, vehicle sprite or telemetry paths.
- [ ] Physical head-unit rendering and real MCU/Binder response: not performed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused Compose/Robolectric test | MediaHubThemeIntegrationTest.redesignedAudioControlsStayPinnedCompactAndModeAwareAcrossThemes | Passed as part of the full unit-test stage, covering all four design profiles. |
| Unit/Robolectric suite | [Build Android APK run #1038](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50392697375), exact PR head 10d5c02061475fb1d54743f2492809082396adc1 | Success. |
| Android Lint | Same workflow run #1038 | Success. |
| Debug APK build / verification | Same workflow run #1038 | Debug APK build and APK verification succeeded. |
| APK artifact upload | Same workflow run #1038 | Debug APK artifact and unit-test report artifacts uploaded successfully. |
| PR CI | [Run #1038](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50392697375), exact head 10d5c02061475fb1d54743f2492809082396adc1 | Completed with conclusion success; all required build-gate stages passed. |
| Physical head unit | Not performed | No physical-device or live MCU/Binder validation is claimed. |

## Delivery

- Branch: fix/audio-control-row-and-enhancements-height
- PR: [#163 — Fix audio controls layout and reduce enhancement card height](https://github.com/IsmailAabedah/Quick_Cockpit/pull/163) (squash-merged).
- PR head SHA validated: 10d5c02061475fb1d54743f2492809082396adc1
- Merge commit SHA: 527d414fd8ad0bb70022c4fb74a21fc73b9a51cb
- Final main SHA verified before this documentation update: 527d414fd8ad0bb70022c4fb74a21fc73b9a51cb

## Remaining limitations / follow-up

- Actual visual appearance on the 952×600 physical head unit remains unverified.
- Automated UI tests verify layout bounds and callback routing; they do not prove a real audio MCU accepted commands or that Binder/hardware state changed.
- No changes were made to hardware-facing audio synchronization or any unrelated media/vehicle subsystem.


## Follow-up correction — PR #165 (2026-12-19)

- The previous implementation removed the parent "تحسينات الصوت" heading, but the user's intended request was to keep that heading and remove only the blank title line inside the Loudness switch row. PR #165 restores the section heading/icon and retains CockpitSwitchRow(label = "") so the blank child title is not composed.
- The previous master-volume layout checked only that the number was left of the mute control; it did not enforce a minimum clear gap. PR #165 inserts a dedicated 16 dp Spacer after the value badge and before mute, and the four-theme test measures valueBounds.left - muteBounds.right against a 12 host dp minimum.
- Exact validated PR head: ce27f5c0aa7f3ed1e98d25fe906f4c5b7624543c. Exact-head workflow run #1040 passed unit tests, Android Lint, Debug APK build, APK verification and artifact upload. The follow-up correction was squash-merged as 4827f486f7c779d7c813217a7e825fea2466ba6f.
