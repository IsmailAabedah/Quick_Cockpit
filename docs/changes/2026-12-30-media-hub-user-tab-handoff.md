# Media Hub tab intent during USB/Bluetooth handoff — 2026-12-30

## Physical symptom

When the user was in the Bluetooth tab and tapped USB, the USB page appeared, then the tab changed back to Bluetooth, then returned to USB about a second later when the song began.

## Root cause

The Media Hub automatically followed `mediaState.activeSource` on every source-state update, including after a manual tab selection. The USB page-open request scans the local library before it starts the local-player takeover. Throughout that interval Logic can still report Bluetooth, so the combined MediaState remains Bluetooth and the active-source effect overrides the user's USB tab selection. When source-15 ownership is later confirmed, MediaState resolves to local USB and the same effect moves the tab back.

This is a UI synchronization race. It does not by itself demonstrate that Bluetooth was reselected as an audio source or that the USB player had started and stopped. The source handoff still has its own serialized coordinator and ownership checks.

## Changes

- Distinguish a pending user-requested tab from passive active-source following.
- Keep a manually selected Radio/USB/Bluetooth/AUX tab visible until Logic read-back and the resolved media owner agree on the destination.
- Treat USB as confirmed only when Logic is on source 15, the local USB controller reports ownership, and MediaState resolves to USB. Source 1 is the factory USB bridge and must not prematurely complete the UI handoff.
- While leaving local USB, retain the requested destination tab until the local owner releases its lease and MediaState resolves to that destination.
- Resume passive source following as soon as the request is confirmed. Failed or superseded requests leave the user's selected page visible.
- Leave Video as a view-only tab; it does not issue an audio-source selection.

## Regression coverage

Policy tests cover the previous Bluetooth snapshot, the temporary factory source-1 bridge, source-15 ownership, local-lease teardown during USB-to-Bluetooth, Radio/AUX transitions, and automatic source following after confirmation.

## Safety boundary and validation

No playback command, OEM Binder operation, source ID, Bluetooth serial command, A2DP policy, Android audio-focus request, CAN mapping, or USB takeover timing is changed. The existing source-15, call/reverse, factory-pause and audio-focus safeguards remain the gates for starting local playback.

The final Build Android APK workflow must pass on the exact PR head. Then verify on the target head unit that the USB tab stays selected during preparation and that playback begins only after the previously validated ownership handshake. Automated tests cannot simulate the timing of the vehicle's Logic/Binder callbacks.
