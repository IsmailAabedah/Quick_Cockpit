# Change Record — 2026-12-23: route steering-wheel Radio by the resolved active source

## Request

- Restore steering-wheel previous/next navigation for Radio.
- Preserve USB, Bluetooth and every other steering-wheel media behavior exactly.

## Starting state and cause

- User reported that steering-wheel NEXT/PREVIOUS continued to work for other media/features but did nothing for Radio after PR #170.
- `LogicRepository.handleEvent("onMediaButtonPressed")` reads the key code from callback `value` and copies the callback `extra` string into `LogicMediaButtonEvent.sourceId` when numeric; otherwise it substitutes the current raw Logic source ID.
- The project does not contain a verified target-head-unit observation or vendor contract proving that `extra` is the current audio source ID for every `onMediaButtonPressed` event.
- PR #170 made Radio dispatch conditional on `event.sourceId == 0`, `MediaState.rawLogicSourceId == 0`, and `MediaState.activeSource == RADIO`. A nonzero/unrelated `extra` value or unresolved/mismatched raw Logic state silently discarded the key. The PR's unit test supplied all three expected Radio values directly, so it proved only the policy for a synthetic event, not the callback contract on the head unit.
- The actual defect was the unsupported source-ID gate on the Radio steering path. The radio preset repository operation and generic non-radio transport functions do not need to be changed to correct this dispatch issue.

## Planned result before coding

- Keep the existing key-code recognition unchanged.
- Determine which media path owns a steering NEXT/PREVIOUS event using the coordinator's current resolved `MediaState.activeSource`, the same source decision already used by `nextCurrent()` / `prevCurrent()`.
- If the resolved source is RADIO, call `RadioRepository.stepToSavedPreset(forward)`.
- For every other active source, call the original `nextCurrent()` / `prevCurrent()` unchanged.
- Do not use `LogicMediaButtonEvent.sourceId` or `rawLogicSourceId` as a radio ownership gate.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/media/MediaSourceCoordinator.kt`
  - `app/src/main/java/com/example/media/RadioPresetNavigationPolicy.kt`
  - `app/src/test/java/com/example/RadioPresetNavigationPolicyTest.kt`
  - `docs/PROJECT_MAP.md`
  - `docs/LESSONS_LEARNED.md`
  - `docs/changes/2026-12-23-radio-steering-unresolved-source.md`
- The steering handler no longer passes the vendor event source tag into Radio validation. It routes by resolved active source only.
- Only Radio is diverted to saved-preset navigation. All non-radio keys still use the same `nextCurrent()` / `prevCurrent()` functions as before.
- No edits to `LogicRepository`, `RadioRepository`, MCU command domains/payloads, USB, Bluetooth, serial controls, key-code mappings or manual Radio RF seek.

## Invariants checked

- [x] NEXT/PREVIOUS key-code values and play/pause/stop handling are unchanged.
- [x] USB, Bluetooth, AUX, Video, Phone Link, Third Party and other non-radio sources retain the original generic route.
- [x] Dashboard Radio saved-preset routing and Media Hub manual RF seek remain separate.
- [x] Radio preset ordering, wrapping, no-preset seek/APS fallback and MCU tune operation are unchanged.
- [x] No UI, theme, RTL, CAN, vehicle, Bluetooth serial, MCU protocol or dependency changes.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused policy test | Build Android APK #1240 unit-test job (exact head) | Passed as part of the unit suite; no separate invocation |
| Unit/Robolectric suite | [Build Android APK #1240](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51174929791) | Passed |
| Android Lint | [Build Android APK #1240](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51174929791) | Passed |
| Debug APK build / verification | [Build Android APK #1240](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51174929791) | Passed |
| PR CI | [Build Android APK #1240](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51174929791), exact head `fc13b3e4dca5b5dd6ef644dc92ae772dd25c0fc3` | Passed |
| Physical head unit | Steering-wheel Radio NEXT/PREVIOUS, plus regression check for USB/Bluetooth | Not performed for this correction |

## Delivery

- Branch: `fix/radio-steering-source-fallback-2026-12-23`
- PR: [#208](https://github.com/IsmailAabedah/Quick_Cockpit/pull/208)
- PR head SHA validated: `fc13b3e4dca5b5dd6ef644dc92ae772dd25c0fc3`
- Squash merge commit: `9be992e2a3ac12081d7a56b664a5be023d7963bd`
- GitHub confirmed PR #208 was merged to `main`.

## Remaining limitations / follow-up

- The code no longer relies on an unverified interpretation of callback `extra`. Physical verification is still required to prove that the vendor Logic callback is emitted for each steering press and that the MCU accepts the saved-frequency command on the target Android 7.1.2 head unit.
- Automated policy tests and CI do not prove physical steering-wheel or tuner behavior.