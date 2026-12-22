# Change Record — 2026-12-23: restore steering-wheel radio navigation when Logic source is unresolved

## Request

- Restore steering-wheel previous/next navigation for Radio.
- Preserve USB, Bluetooth and all other steering-wheel media controls exactly as they currently work.

## Starting state and cause

- User-reported behavior after PR #170: steering-wheel buttons continue to work for other media/features but do nothing for Radio.
- LogicRepository.handleEvent("onMediaButtonPressed") reads the event source ID from the callback's numeric extra, falling back to the current Logic source ID when the callback omits it. Logic's unresolved source is 4096 (NONE) and may also be -1 (UNKNOWN).
- MediaSourceCoordinator.resolveActiveSource() can resolve RADIO from the live radio repository state even while Logic reports NONE/UNKNOWN.
- The PR #170 policy incorrectly required the event source ID and current raw Logic source ID to both equal Radio ID 0. Thus a valid event tagged NONE/UNKNOWN was silently rejected even though the coordinator's resolved active source was Radio. The previous strict condition was stronger than the actual source-resolution contract.

## Planned result before coding

- Continue to route steering-wheel NEXT/PREVIOUS to RadioRepository.stepToSavedPreset() only when the coordinator currently resolves Radio.
- Accept event/current Logic IDs that MediaSourceType.fromLogicId() classifies as Radio, NONE or UNKNOWN in that resolved-Radio state, while rejecting positively identified different sources.
- Leave the non-radio nextCurrent()/prevCurrent() path and every USB/Bluetooth repository, key mapping and command unchanged.

## Implementation

- Files changed:
  - app/src/main/java/com/example/media/RadioPresetNavigationPolicy.kt
  - app/src/test/java/com/example/RadioPresetNavigationPolicyTest.kt
  - docs/LESSONS_LEARNED.md
  - docs/changes/2026-12-23-radio-steering-unresolved-source.md
- Replaced the strict-three-way Radio-ID requirement with resolved-source validation plus a narrow allowlist of IDs classified as Radio/NONE/UNKNOWN.
- Added regression cases for NONE/4096 and UNKNOWN/-1 fallback, and for rejection of a positively identified USB event and non-radio active sources.
- No changes to MediaSourceCoordinator, LogicRepository, RadioRepository, MCU commands, USB, Bluetooth or any other media path.

## Invariants checked

- [x] USB and Bluetooth steering NEXT/PREVIOUS dispatch remains unchanged in MediaSourceCoordinator.stepFromSteeringWheel().
- [x] Non-radio event IDs are rejected by the Radio policy.
- [x] Radio dashboard controls, manual RF seek, preset ordering and tuner command implementation are unchanged.
- [x] No UI, theme, RTL, CAN, vehicle, Bluetooth serial, MCU protocol or dependency changes.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | Pending | Pending |
| Unit/Robolectric suite | Pending | Pending |
| Android Lint | Pending | Pending |
| Debug APK build / verification | Pending | Pending |
| PR CI (include run URL and exact head SHA) | Pending | Pending |
| Physical head unit | Not yet performed for this correction | Not performed |

## Delivery

- Branch: fix/radio-steering-source-fallback-2026-12-23
- PR: Pending
- PR head SHA validated: Pending
- Merge commit SHA: Pending
- Final main SHA verified: Pending

## Remaining limitations / follow-up

- The new policy covers the known Logic NONE/UNKNOWN fallback contract. Physical verification is still required to confirm the vendor callback payload on the target Android 7.1.2 head unit and that the tuner accepts each selected preset.
- No software change can guarantee hardware behavior without that physical check; automated tests validate routing policy, not the vendor Logic callback or MCU tuner.