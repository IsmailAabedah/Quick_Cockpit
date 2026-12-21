# Change Record — 2026-12-21: adjustable Loudness bass reduction

## Request

- User's requested outcome: add a level control beneath the Music page's bass-compensation (Loudness) switch because the factory Loudness setting produces excessive drum/low-frequency output.
- Explicitly out of scope: changing the MCU protocol, inventing an undocumented sound key, changing the three EQ bands' meaning, altering Bluetooth/USB/radio routing, master volume synchronization, navigation audio, call/alert audio, or any unrelated screen layout.

## Starting state and cause

- Current observed behavior: the Music audio settings exposed only an on/off switch mapped to MCU Domain 2 `SYS_LOUD`.
- Evidence and root cause:
  - `McuRepository.CONFIRMED_DOMAIN2_WRITE_KEYS` allowlists `SYS_LOUD` as a scalar setting; `readDomain2Sound()` reads it as Boolean and the application only writes 0/1.
  - No separate numeric Loudness-strength field is implemented or verified in the repository's current MCU contract.
  - The MCU also exposes a separate `bass` EQ key with a confirmed 0..14 range and read-back/rollback behavior; neutral is 7.
- Relevant parent/caller/shared-component path: `MainActivity` → `MediaHubScreen` → `AudioControlScreen` → `CockpitViewModel` → `McuRepository` Domain 2. Preferences are stored by `SettingsRepository`.

## Planned result before coding

- Expected before-state: enabling Loudness applies the factory's fixed compensation with no user-adjustable amount.
- Expected after-state: while Loudness is enabled, a localized 0..7 slider controls additional bass-band attenuation; 0 preserves the original bass target and 7 applies the maximum supported attenuation, clamped within the MCU's 0..14 bass range.
- Hardware/data budget: use only the already-confirmed `bass` and `SYS_LOUD` keys; every write stays in the existing serialized read/write/read-back/rollback path. Do not modify the MCU protocol, system audio streams, CAN, Bluetooth or media transport.
- Nearby behavior that must remain unchanged: logical EQ preset values, custom bass target, middle/treble bands, balance/fade, master volume, mute/beep, factory sound tools, backup/restore behavior and all other Media Hub controls.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/model/AudioControlPolicy.kt`
  - `app/src/main/java/com/example/model/SettingsModels.kt`
  - `app/src/main/java/com/example/data/SettingsRepository.kt`
  - `app/src/main/java/com/example/vehicle/McuRepository.kt`
  - `app/src/main/java/com/example/CockpitViewModel.kt`
  - `app/src/main/java/com/example/ui/screens/AudioControlScreen.kt`
  - `app/src/main/java/com/example/ui/screens/MediaHubScreen.kt`
  - `app/src/main/java/com/example/MainActivity.kt`
  - `app/src/test/java/com/example/AudioControlPolicyTest.kt`
  - `docs/PROJECT_MAP.md`
  - `.github/workflows/build-apk.yml` (concurrency recovery suffix only; all test/build/lint gates and commands remain unchanged)
  - `docs/changes/2026-12-21-loudness-bass-compensation-control.md`
- Summary of the minimal change:
  - Added a bounded 0..7 bass-reduction policy and localized slider shown only when `SYS_LOUD` is on and the MCU is connected.
  - Persisted the selected reduction and the separate logical bass base through DataStore, fast cache and portable settings backups. Existing complete backups remain valid when these newer optional fields are absent. Launcher settings reset retains these two audio-operation values so it cannot forget an offset still applied to hardware.
  - Kept EQ presets and custom bass editing based on the logical bass target; the MCU receives only the compensated value while Loudness is active.
  - Added a serialized two-step MCU transition with reverse-order rollback on failure. Slider changes use the existing confirmed bass write path.
  - Reset compensation to zero after the existing factory-audio restore succeeds.
  - Added regression tests for clamping, disabled/enabled behavior, missing logical-base recovery, external/factory EQ drift reconciliation and the MCU bass range.
  - Reconcile the stored logical bass base against the latest confirmed MCU value before changing Loudness or its reduction; factory EQ changes become a new base rather than being overwritten by a stale one.
- Rejected approach: no undocumented MCU strength key, no Android global BassBoost effect (the actual audio session/source is not established), and no direct reuse of the EQ slider as the compensation control without keeping a separate logical bass target.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space: no changes.
- [x] Top strip actions/order and existing navigation rail: no changes.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport: existing scrollable audio settings page retained; slider uses the established compact audio slider component.
- [x] Arabic RTL and supported language behavior: Arabic, English and Persian labels/subtitles added.
- [x] Four themes and day/night polarity: uses existing theme-aware card and slider components.
- [x] Six dashboard presets / navigation + trip information: no changes.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions: no changes.
- [x] Vehicle sprite interactions/overlays: no changes.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations: retained; new callback is optional at the end of screen signatures for source compatibility.

## Validation actually completed

- CI recovery history: early runs were superseded while the implementation was being corrected; run #1176 exposed one incorrect boundary-test expectation (`expected 0, actual 7`), which was corrected without changing the implementation. The workflow concurrency suffix was advanced from `ci-recovery-v14` to `ci-recovery-v15` only to release the stale queue; no test/build/lint command or gate was weakened.

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused policy tests | `AudioControlPolicyTest` within the Build Android APK PR workflow | Passed as part of the full unit/Robolectric suite |
| Unit/Robolectric suite | Build Android APK run #1181 | Passed |
| Android Lint | `:app:lintDebug` in run #1181 | Passed (`BUILD SUCCESSFUL`) |
| Debug APK build / verification | Debug APK build and `Verify APK` steps in run #1181 | Passed; artifact uploaded |
| PR CI | [Build Android APK #1181](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50798686864), exact PR head `f0d956e41728cd16a9109394d630e0cceb435fbe` | All required jobs/steps passed |
| Main push verification | [Build Android APK #1182](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50801390940), merge commit `4690363a615b3e0d47c317cdcbf64d6b4c747671` | Passed by the workflow's already-validated-PR-merge guard; the full APK job was intentionally skipped to avoid duplicating the exact successful PR build |
| Physical head unit | ZhongHong API 25 head unit | Not performed; audible tuning and device-specific response require physical validation. |

## Delivery

- Branch: `fix/loudness-bass-compensation-20261221`
- PR: [#190 — Add adjustable bass reduction to Loudness audio enhancement](https://github.com/IsmailAabedah/Quick_Cockpit/pull/190) (squash-merged 2026-12-21)
- PR head SHA validated: `f0d956e41728cd16a9109394d630e0cceb435fbe`
- Merge commit SHA: `4690363a615b3e0d47c317cdcbf64d6b4c747671`
- Final `main` SHA verified: `4690363a615b3e0d47c317cdcbf64d6b4c747671`

## Remaining limitations / follow-up

- Untested behavior: physical subjective sound quality and the actual OEM Loudness DSP response. Factory EQ drift is handled by reconciling the persisted logical base with the latest confirmed MCU read; this behavior is covered by policy tests but was not tested on the physical head unit.
- Device-specific uncertainty: current source verifies only the Boolean `SYS_LOUD` switch and the separate `bass` EQ key; it does not prove that the head unit offers a native numeric Loudness-strength property.
- Known follow-up: compare slider steps on the real vehicle and tune the user-facing range/description only from actual listening, not from assumptions about the MCU's internal DSP. The pushed `main` workflow run #1182 confirmed the merge SHA and skipped redundant rebuilding because PR #190's exact head had already passed run #1181.