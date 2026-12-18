# Change Record — 2026-12-19: align the audio-enhancement subtitle with its heading

## Request

- User's requested outcome: remove the unnecessary horizontal space between the “تحسينات الصوت” heading and the explanation “يعوّض انخفاض الجهير تلقائياً عند خفض مستوى الصوت.” by aligning their text starts.
- Explicitly out of scope: change the section heading or icon, reposition the Loudness switch, alter card dimensions, touch mute/volume spacing, or change any audio command, MCU, Bluetooth, USB, radio, steering-wheel, CAN or vehicle behavior.

## Starting state and cause

- Current observed behavior: the section title and its explanation were both visible, but their text starts did not align horizontally in the Arabic RTL card.
- Evidence and root cause:
  - The header Row contains a 19 dp VolumeUp icon followed by a 7 dp gap and the title Text.
  - CockpitSwitchRow's subtitle-only text Column begins at the row's regular content start. The switch row already has 4 dp directional horizontal padding, but no extra space corresponding to the header icon and gap.
  - As a result, the explanatory text starts 26 dp closer to the card's start edge than the heading text; the discrepancy is caused by two separate composable rows with different internal leading content, not by vertical card spacing.
- Relevant parent/caller/shared-component path: MediaHubScreen audio tab → AudioControlScreen → audio_enhancements_card → localized heading Row + CockpitSwitchRow → subtitle Text and Switch.

## Planned result before coding

- Expected before-state: Arabic title begins after its icon, but the subtitle begins at the full subtitle-column edge, leaving an unnecessary horizontal offset between the two text starts.
- Expected after-state: the subtitle's logical reading-start edge aligns with the title Text's reading-start edge; the icon, heading, switch and card boundaries stay in their previous positions.
- Layout/behavior budget:
  - Add a directional start inset only to the subtitle text Column.
  - Use 22 dp: 19 dp header icon + 7 dp header gap − 4 dp existing switch-row start padding.
  - Keep the switch sibling outside the inset so its location and touch target do not move.
  - Assert the measured Arabic RTL right edges of the title Text and subtitle Text differ by no more than 2 host dp.
  - Preserve the existing vertical-centering assertion and all four theme profiles.
- Nearby behavior that must remain unchanged: section heading and icon, subtitle copy, SYS_LOUD callback/key and enabled state, master volume controls, mute gap, and all unrelated media/vehicle integrations.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/components/SettingsUiKit.kt
  - app/src/main/java/com/example/ui/screens/AudioControlScreen.kt
  - app/src/test/java/com/example/MediaHubThemeIntegrationTest.kt
- Summary of the minimal change:
  - Added an optional `textStartInset: Dp = 0.dp` parameter to CockpitSwitchRow; the default preserves all existing callers.
  - Applied the inset to the label/subtitle Column only.
  - Set `textStartInset = 22.dp` for the Loudness row. The 22 dp directional inset exactly accounts for the title icon/gap while compensating for the switch row's existing 4 dp padding.
  - Added a Compose regression assertion comparing the measured title and subtitle Text bounds within 2 dp in Arabic RTL across all four design profiles.
- Rejected approach: padding the entire CockpitSwitchRow. That would move the Switch and modify its available width/touch geometry to solve a text-only alignment issue.

## Invariants checked

- [x] Arabic RTL measurement and four design profiles covered by the Compose integration test.
- [x] Section heading/icon, subtitle wording and existing blank-child-title behavior preserved.
- [x] Switch position is outside the added text inset; existing SYS_LOUD callback assertion remains.
- [x] Master-volume mute/value spacing and master-volume keys untouched.
- [x] No changes to CAN, vehicle telemetry, Bluetooth/call volume, USB, radio, steering-wheel routing, factory launches or MCU command mapping.
- [ ] Physical head-unit rendering: not performed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Compose regression / unit suite | [Build Android APK run #1042](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50397130853), exact PR head `7e4a0a35b45f5fd7506b6643ef101cee91656496` | Passed; unit tests and report upload succeeded. |
| Android Lint | Same workflow run #1042 | Passed. |
| Debug APK build | Same workflow run #1042 | Passed. |
| APK verification | Same workflow run #1042 | Passed. |
| APK artifact upload | Same workflow run #1042 | Passed. |
| Exact-head CI | Same workflow run #1042, head `7e4a0a35b45f5fd7506b6643ef101cee91656496` | Completed with conclusion success; every required stage passed. |
| Physical head unit | Not performed | No physical-device visual validation is claimed. |

## Delivery

- Branch: fix/audio-enhancement-text-start-alignment
- PR: [#167 — Align Loudness description with audio enhancement heading](https://github.com/IsmailAabedah/Quick_Cockpit/pull/167) (squash-merged).
- PR head SHA validated: 7e4a0a35b45f5fd7506b6643ef101cee91656496
- Merge commit SHA: 23290a667b83135421fd4278f0ec916a45c8b50d
- Final main SHA verified: 23290a667b83135421fd4278f0ec916a45c8b50d

## Remaining limitations / follow-up

- Actual text rendering on the 952×600 physical head unit remains unverified.
- Automated Compose bounds prove the tested layout geometry under Robolectric; they do not prove physical-device rendering or a hardware/MCU response.
