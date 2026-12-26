# Change Record — 2026-12-26: reliable Bluetooth playback-state observation

## Request

- User asked for a practical fix for the factory head unit not updating the dashboard/media display when playback is paused from the paired phone.
- Out of scope: changing Bluetooth transport commands, phone/call commands, A2DP acquisition, USB/Radio control, CAN, vehicle telemetry, or UI layout redesign.

## Starting state and cause

- Baseline `main`: `112b6e78e21a11cc59b96f704391422c580a9daf`.
- `MediaSourceCoordinator` uses `bt.isPlaying` for `BLUETOOTH_MUSIC`.
- `BluetoothRepository.refreshCoarseState()` sampled `AudioManager.isMusicActive` only into `audioManagerMusicActive`, not `isPlaying`; refresh occurred at startup/connect/resume, not as a playback monitor.
- Existing vendor broadcast parsing carried the prior `isPlaying` value forward when the broadcast had no Boolean playback extra. A phone pause that did not emit a recognized explicit state could therefore leave the previous live state visible.
- An existing helper queried active sessions for transport routing, but the repository did not register an active-session listener or `MediaController.Callback` for observation.

## Planned result before coding

- Expected before-state: the Bluetooth card can remain live after phone-side pause because no authoritative playback-state observation reaches `BtState.isPlaying`.
- Expected after-state: observe the factory app's already-published MediaSession (when available), retain existing explicit vendor broadcasts as secondary input, and use only a tightly scoped, visibly assumed AudioManager fallback when stronger observations are unavailable/stale.
- No new UI surfaces, layout dimensions, dependencies, permissions or device-level privileges.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/media/BluetoothPlaybackStatePolicy.kt` (new pure observation policy).
  - `app/src/main/java/com/example/media/BluetoothRepository.kt`.
  - `app/src/main/java/com/example/service/CockpitServices.kt`.
  - `app/src/test/java/com/example/media/BluetoothPlaybackStatePolicyTest.kt` (new).
  - `app/src/test/java/com/example/MediaCardUsbHomePresentationTest.kt`.
  - `docs/WORKING_RULES.md`, `docs/PROJECT_MAP.md`, `docs/LESSONS_LEARNED.md`.
- Repository registers a read-only active-session listener using the existing Notification Listener component, filters the exact factory package, observes playback/metadata callbacks, and tears down on session/service/repository lifecycle changes.
- Vendor playback parsing preserves explicit Boolean false and does not treat missing/malformed state as the old state.
- A 750ms polling fallback requires three agreeing samples, only on Logic BT source 3/4099 while connected and outside an active BT call. It cannot supersede the most recent explicit MediaSession/vendor observation until it is 4.5 seconds old and is marked `playbackStateAssumed`.
- Existing BT transport command allowlist, `/dev/goc_serial`, serial pacing/debounce, phone commands, call flow, A2DP acquire path, USB/Radio, CAN and vehicle paths are unchanged.

## Invariants checked

- [x] No dashboard/media layout or navigation change.
- [x] Bluetooth observation is read-only; no MediaSession transport-control command was introduced.
- [x] Global AudioManager fallback is source-scoped, call-gated, stable-sample gated and explicitly assumed.
- [x] Existing factory vendor broadcast action names and known extras are retained; no guessed extra names or new vendor broadcast actions were added.
- [x] USB, Radio, phone calls, third-party sources, CAN and vehicle telemetry are outside the fallback path.
- [x] `/dev/goc_serial` `AT#` command protocol and pacing are not changed.
- [ ] Physical factory Bluetooth playback/phone pause/resume validation on the head unit (not performed).

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused policy tests | `BluetoothPlaybackStatePolicyTest` (part of `:app:testDebugUnitTest`) | Passed in PR workflow #1358 |
| Unit/Robolectric suite | `:app:testDebugUnitTest` | Passed; workflow run [#1358](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51998255772) |
| Android Lint | Build Android APK workflow #1358 | Passed |
| Debug APK build / verification | Build Android APK workflow #1358 | Build, verification and APK artifact upload passed |
| PR CI exact head | PR head `200d558aeff3a5bf676b6af4c5e2d81d89b459bd` | All jobs successful in [run #1358](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51998255772) |
| Post-merge workflow | Push run #1359 on merge SHA | Completed successfully; validation-detection succeeded and duplicate Build APK job was skipped because PR head had already passed |
| Superseded CI | Earlier PR run #1357 on `4e29cf2953b8173e07c7ff317fdcfae7c39c76de` | Cancelled; not counted as final validation |
| Physical head unit | Factory Bluetooth app + paired-phone pause/resume on ZhongHong `zh_dragon` | Not performed |

## Delivery

- Branch: `fix/bluetooth-playback-observation-20261226`.
- PR: [#247](https://github.com/IsmailAabedah/Quick_Cockpit/pull/247), squash-merged successfully.
- PR head SHA validated: `200d558aeff3a5bf676b6af4c5e2d81d89b459bd`.
- Merge commit SHA: `fe53abb61c59bf735dc4fe53305ed49a43b72e62`.
- Final `main` SHA verified after merge: `fe53abb61c59bf735dc4fe53305ed49a43b72e62`.

## Remaining limitations / follow-up

- MediaSession monitoring works only if the factory Bluetooth app publishes an active session visible through Android's MediaSessionManager and the Notification Listener service is actually enabled/connected.
- AudioManager fallback is inherently heuristic because `isMusicActive` is global. It is marked assumed and cannot provide a 100% Bluetooth-specific guarantee if another app/system sound is active simultaneously.
- The factory's exact session package, session-state callbacks and vendor broadcast behavior must be observed on the physical head unit to confirm which observation layer is available.
