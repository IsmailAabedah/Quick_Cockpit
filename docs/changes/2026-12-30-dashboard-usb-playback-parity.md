# Dashboard and Media Hub USB playback parity — 2026-12-30

## Requested behavior

- Keep the Dashboard MediaCard's existing visual design unchanged.
- Selecting USB from the Dashboard starts the USB flash-drive player automatically.
- If playback was paused from either the Dashboard card or the Media Hub USB tab, selecting USB from the Dashboard resumes the same track at its saved position instead of starting at track zero.
- NEXT/PREVIOUS from the Dashboard and Media Hub must follow the folder selected in the Media Hub USB browser; when no folder is selected, navigation uses all mounted tracks.

## Root causes

1. The Dashboard USB chip flowed through generic source selection, which selected the OEM factory USB Logic route (source 1). The Media Hub USB page instead used the isolated local MediaPlayer and source-15 ownership. The two screens therefore did not share one playback owner.
2. The USB folder choice existed only in the MediaHubScreen composition and the OEM repository's transient navigation session. Leaving the Media Hub disposed that screen and cleared its navigation session; the Dashboard had no durable folder scope to apply to Next/Previous.
3. The local player's transport step used the queue captured when the song was started. A later folder-filter change did not rebuild the directional scope for Dashboard transport.
4. Pause in the local controller could publish a state before the periodic progress monitor had sampled the latest MediaPlayer position, so the stored position could lag the exact pause point.

## Implementation

- Route only the Dashboard's USB source-chip callback through `selectUsbFromDashboard()`. This is a Play/Resume command for the app-owned local player, not OEM source-1 selection. Keep the MediaCard composable and layout unchanged.
- If the local session is already owned, resume idempotently without reopening an already-playing track. If paused, use the same prepared MediaPlayer. If suspended after a source handoff, rebuild the same track at the saved position. With no session, scan and autoplay the first item in the selected folder or the full library.
- Store the selected folder in the application-scoped coordinator and publish it as `MediaState.usbSelectedFolderPath`. Keep the factory repository's OEM browser navigation session separate; disposing MediaHub clears only that transient session.
- Centralize folder/all-track resolution in `resolveUsbQueueScope` and route Dashboard, MediaHub and local-owner steering Next/Previous through the fresh library index. If the current song is outside the selected folder, Next enters at its first track and Previous at its last. A missing folder on a replaced flash drive resets to All tracks.
- Explicit Play All clears the app-selected folder; Play Folder updates it. The Media Hub filter UI mirrors the app-scoped state.
- Capture the MediaPlayer position on its dedicated HandlerThread during Pause from either interface. Preserve the existing stable OEM PAUSE, Logic source-15 ownership, Android audio-focus and call/reverse safety gates.

- NEXT/PREV reads the current source-intent generation without changing it. It waits behind an in-flight USB acquisition and acts only after source-15 ownership is verified; a newer source selection still invalidates it.

## Regression coverage

- Policy tests verify full-library vs selected-folder/descendant scope, missing-folder fallback, and directional Next/Previous entry when the current track is outside the chosen folder.
- Coordinator integration coverage verifies that the app-selected folder remains in MediaState after MediaHub clears the transient factory navigation session.
- Existing playback ownership, source-handoff and MediaPlayer lifecycle tests remain part of the full Android gate.

## Safety boundaries and acceptance

No Dashboard MediaCard geometry/styling, Bluetooth serial command, A2DP routing, OEM Binder transaction ID, CAN mapping, MCU mapping, factory-player protocol or source-15 safety gate is changed. The Dashboard USB path does not create a second player; it reuses UsbLocalPlaybackController.

The final Build Android APK gate must pass on the exact PR head. Physical Android 7.1.2 head-unit testing must confirm first-entry autoplay, Dashboard ↔ Media Hub pause/resume at the same position, folder-scoped Next/Previous, All tracks behavior and no overlapping OEM/local playback. CI cannot prove those device callback timings.
