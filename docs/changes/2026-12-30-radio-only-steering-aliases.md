# Change Record — 2026-12-30: Radio-specific Logic steering key mapping

## Request

Restore steering-wheel previous/next operation while Radio is active, without changing working USB or Bluetooth controls.

## Verified root cause

The vehicle-specific field record in `forDel3/tests_study/ZhongHong_HeadUnit_Integration_Handoff_v6 (2).md`, sections 5.2 and Appendix C, records these Domain 2 Logic callback tuples:

- Radio NEXT: `onMediaButtonPressed(113, 0)`.
- Radio PREVIOUS: `onMediaButtonPressed(114, 0)`.
- USB/Bluetooth NEXT/PREVIOUS: `(87, sourceId)` / `(88, sourceId)`.

The current `LogicMediaButtonPolicy` recognized 87/88 but did not recognize 113/114. Those Radio events therefore reached `IGNORE` and never called `RadioRepository`. The earlier 89/90 hypothesis was not supported by the vehicle capture and is removed.

## Implementation

- `LogicMediaButtonPolicy.resolveLogicMediaButtonAction()` maps 113 to Radio NEXT and 114 to Radio PREVIOUS only when the live Logic/optimistic source policy confirms Radio.
- `MediaSourceCoordinator` calculates the Radio ownership decision once for the callback and passes it into both key interpretation and station routing.
- The existing `RadioRepository.stepToSavedPreset()` remains the single station-selection owner: valid saved stations first, then one directional RF seek when no different saved station exists. Steering does not start APS.
- 87/88, play/pause mappings and non-radio generic transport paths remain unchanged. 89/90 are ignored and are not repurposed.
- No parallel MCU Domain 4 station command was added. The factory already performs the default hard-key action, so a second execution path could cause duplicate station changes.
- Updated project map and lessons learned.

## Regression coverage

- 113 maps to NEXT and 114 maps to PREVIOUS with Radio confirmed.
- 113/114 are ignored for non-Radio sources.
- 89/90 remain ignored, and existing 87/88/play/pause mapping tests remain intact.

## Validation

| Check | Result |
|---|---|
| Focused `LogicMediaButtonPolicyTest` | Added/updated; pending exact-head CI |
| Full unit/Robolectric suite | Pending |
| Android Lint | Pending |
| Debug APK build and verification | Pending |
| Physical Android 7.1.2 head unit | Field capture establishes key codes; post-fix on-device tuner response still requires a stationary-car test |

## Safety boundaries

- No Logic Binder callback parsing or vendor `extra` interpretation changes.
- No USB/Bluetooth key-code remapping.
- No MCU transaction, USB AIDL, Bluetooth serial, manual Media Hub seek, APS UI, CAN or vehicle integration changes.
