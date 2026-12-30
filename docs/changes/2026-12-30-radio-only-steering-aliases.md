# Change Record — 2026-12-30: Radio-only steering rewind/fast-forward aliases

## Request

Restore steering-wheel previous/next operation while Radio is active, without changing working USB or Bluetooth controls.

## Finding

- The pre-PR-249 MediaSourceCoordinator accepted Logic key codes 90 and 89 as NEXT/PREVIOUS.
- PR #249 introduced LogicMediaButtonPolicy, correctly treating Android 90/89 as FAST_FORWARD/REWIND for generic media transport and ignoring them globally.
- That global ignore also removed the previous Radio behavior. If the target ZhongHong unit emits 90/89 for its radio seek buttons, Radio presses are discarded before reaching the Radio-specific navigation path.
- The exact physical key codes emitted by this vehicle have not yet been captured from a live Logic callback. This change restores the source-scoped compatibility path without asserting that 90/89 are definitely the vehicle's emitted codes.

## Implementation

- LogicMediaButtonPolicy.resolveLogicMediaButtonAction() accepts 90 (MEDIA_FAST_FORWARD) as Radio NEXT and 89 (MEDIA_REWIND) as Radio PREVIOUS only when the coordinator's live Logic/optimistic source policy confirms Radio.
- The coordinator computes the Radio ownership decision once per key callback and passes that same decision to both key interpretation and station routing, avoiding a source-decision race between the two stages.
- Radio aliases call the existing RadioRepository.stepToSavedPreset() operation: saved presets are selected first; when no different saved preset exists, the existing single directional RF seek is used. No automatic full-band APS is introduced for steering.
- Codes 89/90 remain ignored for USB, Bluetooth and every non-radio source. Existing 87/88 handling remains unchanged for all sources.
- Calls and an app-owned local USB source lease prevent the Radio-only alias from being treated as a Radio station command.
- Updated docs/PROJECT_MAP.md and docs/LESSONS_LEARNED.md.

## Regression coverage

- Radio-active 89 maps to PREVIOUS and 90 maps to NEXT.
- Without confirmed Radio ownership, 89 and 90 remain ignored.
- Existing 87/88, play/pause and explicit play/pause mappings remain covered by the existing policy test.

## Validation

| Check | Result |
|---|---|
| Focused LogicMediaButtonPolicyTest | Added; pending exact-head CI |
| Full unit/Robolectric suite | Pending |
| Android Lint | Pending |
| Debug APK build and verification | Pending |
| Physical Android 7.1.2 head unit | Not performed; capture actual onMediaButtonPressed key codes and confirm tuner response after installing the validated APK |

## Safety boundaries

- No Logic Binder callback parsing or vendor extra interpretation changes.
- No key-code remapping for USB/Bluetooth.
- No changes to USB AIDL, Bluetooth serial commands, MCU transaction formats, radio command payloads, manual Media Hub seek, APS UI, CAN or vehicle integration.
