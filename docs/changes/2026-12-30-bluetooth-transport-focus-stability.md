# Bluetooth transport focus stability — 2026-12-30

## Request

- Recheck the working Bluetooth playback-state observation changes and their earlier dependencies; reduce any diagnosis delay only if the cause and a safe reduction are clear.
- Fix the Bluetooth Play/Pause control in both the dashboard MediaCard and Media Hub Bluetooth tab when one tap pauses phone music briefly and it resumes.

## Starting state and cause

- The shared dashboard and Media Hub transport button each dispatch one callback; both ultimately reach `MediaSourceCoordinator` Bluetooth transport handling.
- The Bluetooth transport handler always ran `selectSourceNow(BLUETOOTH_MUSIC)` before sending the requested command, even when Logic already reported focused Bluetooth source 3.
- That source-selection preamble treated `AudioManager.isMusicActive == true` as competing playback. Because this is a global signal, it is also true for the active Bluetooth stream itself. The coordinator then called `silenceCompetingAndroidApps(sendPauseKey = false)`, which briefly requested `AUDIOFOCUS_GAIN` and abandoned it after 120ms. That unnecessary focus loss/gain sequence could make the OEM Bluetooth player pause and resume around the user's toggle.
- The command path passes `ensureBluetoothPlayback = false`; it does not send the source-entry `AT#MS` command. The initial duplicate-`AT#MS` hypothesis was checked against the actual call and rejected.
- Playback observation remains read-only: factory MediaSession, verified vendor broadcasts, and the guarded Bluetooth-only AudioManager fallback.

## Planned result before coding

- When live Logic source 3 is already confirmed and no app-owned local-USB lease exists, route the requested Bluetooth transport command directly without repeating source selection or its audio-focus preamble.
- During an explicit Bluetooth source selection, do not classify the already-selected Bluetooth route (Logic 3/4099, or the previous Bluetooth route when Logic readback is unavailable) as a competing Android music app.
- Preserve A2DP recovery from source 4099, local-USB handoff, call/reverse interlocks, serial command allowlist/pacing/debounce, and source-entry idempotent PLAY.
- Leave the playback-state diagnosis timing unchanged: three consecutive 750ms fallback samples and the 4.5-second authoritative-signal grace remain intact.

## Implementation

- Added `BluetoothTransportSourcePolicy` to separate "already owns focused BT source" from "still needs Bluetooth route/focus recovery."
- Updated `MediaSourceCoordinator.dispatchBluetoothCommandAfterLocalHandoff` to bypass the general source-selection path only for Logic source 3 when no local-USB lease exists.
- Updated explicit source-selection focus arbitration so an already-selected Bluetooth destination is not treated as competing Android playback by the global AudioManager signal.
- Added `BluetoothTransportSourcePolicyTest` regression tests for source 3, source 4099, local-USB lease gating, existing competing-app protection and other factory destinations.
- No changes to `BluetoothRepository` playback observation, the serial AT# command wire strings, phone controls, CAN, Radio or USB behavior.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Source trace | GitHub main at `472e546e023b072c6d6a9b1f10e82b2e43a78071`; inspected `MediaSourceCoordinator`, `BluetoothRepository`, Dashboard/Media Hub callbacks and existing observation policy | Complete for the affected feature path |
| Focused test | `:app:testDebugUnitTest` (via the finalized PR gate) | Pending |
| Unit/Robolectric suite | `Build Android APK` on the exact finalized PR head | Pending |
| Android Lint | `Build Android APK` on the exact finalized PR head | Pending |
| Debug APK build / verification | `Build Android APK` on the exact finalized PR head | Pending |
| Physical head unit | Android 7.1.2 ZhongHong unit | Not performed; requires owner's on-device test |

## Delivery

- Branch: `fix/bluetooth-transport-focus-flap-20261230`
- PR: Pending creation.
- PR head SHA validated: Pending.
- Merge commit SHA: Not merged.
- Final main SHA verified: Pending.

## Remaining limitations / follow-up

- Robolectric and CI cannot prove how the proprietary factory Bluetooth app reacts to focus callbacks. Confirm on the head unit that one tap produces one pause/resume action and no automatic restart.
- Keep the existing playback-state fallback interval/grace until an on-device trace identifies a safely removable delay.
