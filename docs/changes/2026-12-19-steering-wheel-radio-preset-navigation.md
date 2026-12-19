# Change Record — 2026-12-19: route steering-wheel radio preset navigation

## Request

- Make steering-wheel previous/next select the same saved Radio stations as the working dashboard buttons.
- Preserve current Radio UI controls, manual RF seek, USB, Bluetooth, configured Bluetooth key routes, MCU integration and all unrelated launcher behavior.

## Starting state and cause

- Dashboard and foreground Android media NEXT/PREVIOUS were routed through `CockpitViewModel.stepDashboardMedia()` and `RadioPresetNavigationPolicy`.
- ZhongHong Logic Domain 2 media-button events were collected by `CockpitViewModel` but passed to `MediaSourceCoordinator.onLogicMediaButton()`, where NEXT/PREVIOUS still called generic `nextCurrent()` / `prevCurrent()`. Those generic functions map Radio to `RadioRepository.seekNext()` / `seekPrev()`, which send `RADIO_SREACH_R/L` and implement RF seek, not saved-station selection.
- `LogicRepository.LogicMediaButtonEvent` already carries the source ID captured from the event's callback payload, but the previous handler ignored it. This also left delayed events able to act on whichever source happened to be active at processing time.
- FM 87.5 MHz is the configured FM lower boundary (`FM_MIN = 8750`); the old steering route's directional seek could therefore land there. The source proves the route mismatch; the precise tuner firmware behavior at the boundary still requires physical validation.

## Planned result before coding

- Both dashboard/Android media NEXT/PREVIOUS and current-source steering-wheel Radio NEXT/PREVIOUS call one `RadioRepository` saved-preset operation.
- Saved stations are sorted within the current band and wrap at either end. Existing seek + APS discovery runs only if the current band's saved-station list is empty.
- A steering event is intercepted as Radio only when its captured source ID, current raw Logic source ID and resolved current MediaState all identify Radio. Mismatched or stale events are ignored, not rerouted to another source.
- For every non-radio source, the pre-existing steering NEXT/PREVIOUS transport call remains unchanged.
- Media Hub's explicit RF seek controls continue to call `radioSeekNext/Prev` and do not become preset navigation.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/media/RadioPresetNavigationPolicy.kt`
  - `app/src/main/java/com/example/media/RadioRepository.kt`
  - `app/src/main/java/com/example/media/MediaSourceCoordinator.kt`
  - `app/src/main/java/com/example/CockpitViewModel.kt`
  - `app/src/test/java/com/example/RadioPresetNavigationPolicyTest.kt`
  - `docs/PROJECT_MAP.md`
  - `docs/LESSONS_LEARNED.md`
  - `docs/changes/2026-12-19-steering-wheel-radio-preset-navigation.md`
- `RadioRepository.stepToSavedPreset()` now owns the single selection/fallback behavior. The dashboard ViewModel delegates to it, and the coordinator invokes it for source-validated steering events.
- Non-radio steering NEXT/PREVIOUS retain the existing `nextCurrent()` / `prevCurrent()` calls. The generic transport functions themselves were not changed.

## Invariants checked

- [x] Existing Media Hub manual Radio RF seek is still a separate method and callback path.
- [x] USB and Bluetooth generic transport paths and repositories are untouched.
- [x] Configured Bluetooth media-key mappings and serial command paths are untouched.
- [x] Radio MCU command names, domains, command pacing, APS logic and tuning format are untouched.
- [x] CAN, vehicle data, audio volume, USB storage/backup, navigation and alert paths are untouched.
- [x] Dashboard three-button media control layout and all screen geometry remain unchanged.
- [x] No theme, RTL layout, resource or dependency change.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | `:app:testDebugUnitTest --tests com.example.RadioPresetNavigationPolicyTest` | Pending exact-head CI |
| Unit/Robolectric suite | `:app:testDebugUnitTest` | Pending exact-head CI |
| Android Lint | Build Android APK workflow | Pending exact-head CI |
| Debug APK build / verification | Build Android APK workflow | Pending exact-head CI |
| PR CI (include run URL and exact head SHA) | Build Android APK workflow | Pending exact-head CI |
| Physical head unit (describe actual check; otherwise write Not performed) | Device steering buttons, USB/BT routing and FM/AM tuner | Not performed |

## Delivery

- Branch: `fix/steering-wheel-radio-presets-20261219`
- PR: Pending creation.
- PR head SHA validated: Pending.
- Merge commit SHA: Pending.
- Final main SHA verified: Pending.

## Remaining limitations / follow-up

- The physical head unit must confirm that the Logic callback's `extra` source ID is 0 for Radio, that each steering press creates one expected NEXT/PREVIOUS event, and that the radio tuner accepts the selected saved frequency.
- Physical USB and Bluetooth button interactions were not re-run; code scope and automated routing-policy tests are the protection currently available.
