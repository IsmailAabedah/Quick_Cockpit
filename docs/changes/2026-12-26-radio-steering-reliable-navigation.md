# Change Record — 2026-12-26: reliable radio steering navigation

## Request

- Restore reliable steering-wheel NEXT/PREVIOUS behavior for Radio and prevent a no-op or incorrect tuner result.
- Keep all non-radio steering behavior, especially USB and Bluetooth, unchanged.
- Do not change Logic callback parsing, key-code mappings, or unrelated MCU protocols.

## Starting state and cause

- Before PR #170, steering NEXT/PREVIOUS reached the generic coordinator route; for Radio this invoked directional RF seek instead of saved-station navigation and could jump to the FM lower edge.
- PR #170 then required the unverified vendor `event.extra` value, current raw Logic source and combined active source to all equal Radio. Because `extra` is copied verbatim and its source-ID meaning is unknown, valid Radio presses could be silently discarded. PR #208 removed that unsupported value gate.
- The PR #208 path still used only `MediaState.activeSource`, which is emitted by a combine flow and may briefly lag the Logic callback's synchronous `LogicRepository.state` update.
- `RadioRepository.stepToSavedPreset()` selected from cached band/frequency state, treated any non-null read-back as tune success, returned the only already-current favorite as its own target, and launched full-band APS after an empty-list seek. This made it possible for a press to appear ineffective or to wait through a long scan without a station change.

## Planned result

- Route Radio steering using the live Logic source at callback time, with only a current explicit optimistic selection and an active-tuner fallback for Logic NONE/UNKNOWN. A call takes precedence. Never use the unverified event `extra`.
- Keep non-radio NEXT/PREVIOUS on the original generic coordinator functions and leave USB/Bluetooth repositories, key mappings, and serial command paths untouched.
- Read a fresh Domain 1 snapshot before each preset selection. Filter invalid frequencies, keep AM/FM independent, preserve sorted wraparound, and avoid selecting the same sole preset.
- Require fresh MCU read-back of the requested band and frequency before considering a tune confirmed, including an apparent no-op tune. Use a monotonic clock for seek/APS timeout loops and preserve coroutine cancellation.
- If no different preset exists, perform one directional RF seek. Keep full-band APS as an explicit UI operation, not an automatic steering-key side effect.

## Implementation

- `app/src/main/java/com/example/vehicle/RadioMcuPort.kt` — narrow radio-only MCU port used to test the actual repository command/read-back path.
- `app/src/main/java/com/example/vehicle/McuRepository.kt` — implements the port; Binder transaction format, Domain IDs and payloads remain unchanged.
- `app/src/main/java/com/example/media/RadioPresetNavigationPolicy.kt` — callback-time Radio ownership policy, tuner-active fallback, valid station filtering, and single-current-preset handling.
- `app/src/main/java/com/example/media/MediaSourceCoordinator.kt` — Radio-only routing decision uses live Logic state; if non-radio Logic leads stale Radio MediaState, waits up to 500 ms before calling the unchanged generic `nextCurrent()` / `prevCurrent()` path.
- `app/src/main/java/com/example/media/RadioRepository.kt` — fresh tuner snapshot, validated preset selection, steering-only one-seek fallback, opt-in legacy Dashboard APS fallback, exact read-back polling, monotonic timeout clock and cancellation-safe outcomes.
- `app/src/main/java/com/example/CockpitViewModel.kt` — Dashboard/Android previous-next explicitly retains its legacy APS discovery fallback when the current band's favorites are empty.
- `app/src/test/java/com/example/RadioPresetNavigationPolicyTest.kt` — source race, optimistic selection, call priority and station edge cases.
- `app/src/test/java/com/example/RadioRepositorySteeringNavigationTest.kt` — repository-level fake-MCU tests for FM/AM, direction, wraparound, single/empty favorites, seek failure, stale read-back, busy tuner, missing favorites DAO, rapid sequential presses, and the preserved Dashboard APS fallback.
- `docs/PROJECT_MAP.md` and `docs/LESSONS_LEARNED.md` — ownership and superseded source-gate lesson updated.

## Invariants checked

- [x] Logic Domain 2 callback parsing and key-code recognition are unchanged.
- [x] No `event.sourceId` / vendor `extra` source gate.
- [x] USB and Bluetooth repository code, generic transport functions, mappings, and serial paths are unchanged.
- [x] No changes to the MCU Binder Parcel contract, command transaction IDs, Domain IDs or existing radio payload keys.
- [x] Media Hub manual directional seek and explicit APS controls remain separate.
- [x] A steering press does not overlap an already-running tuner seek or APS operation.
- [x] A missing favorite database does not fall through to an arbitrary RF seek.
- [x] No CAN, vehicle telemetry, call handling, audio-volume, UI layout, resource or dependency changes.
- [x] Full unit/Robolectric suite, Android Lint and APK validation — passed on the exact PR head in Build Android APK run #51986470119.
- [ ] Physical head-unit steering and tuner behavior — not performed; this requires device verification after installing the validated APK.

## Validation

| Check | Result |
|---|---|
| Focused radio policy/repository regression tests | Added and passed in the exact-head CI run |
| Full `:app:testDebugUnitTest` | Passed |
| Android Lint | Passed |
| Debug APK build and verification | Passed |
| Final exact-head workflow | Passed — [run #51986470119](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51986470119), head `dbf82eaf4464e11147dbe32c237ca16095c2d01d` |
| Physical ZhongHong radio / steering-wheel behavior | Not performed; still requires installation and on-device verification |

## Delivery

- Branch: `fix/radio-steering-reliable-navigation-20261226`
- Pull request: [#245 — Fix reliable steering-wheel Radio NEXT/PREVIOUS navigation](https://github.com/IsmailAabedah/Quick_Cockpit/pull/245) — merged.
- Validated PR head SHA: `dbf82eaf4464e11147dbe32c237ca16095c2d01d`.
- Exact-head Build Android APK workflow: [run #51986470119](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51986470119) — completed successfully.
- Squash merge commit SHA: `45f3b8948c3350841f523c2273db152fcdafb3e2`.
- Final `main` SHA after merge: `45f3b8948c3350841f523c2273db152fcdafb3e2`.

## Remaining limitations

- Automated tests prove the software routing and repository command/read-back decisions, not the target unit's tuner firmware behavior.
- The actual vendor callback's `extra` field remains intentionally uninterpreted.
