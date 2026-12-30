# USB and Bluetooth source handoff, autoplay and resume — 2026-12-30

## Reported on-device behavior

The local USB player started correctly from the Media Hub. After changing the source to Bluetooth and then choosing USB again, the local player rejected the takeover with the message that Bluetooth had not been confirmed stopped. Switching to Radio and then back to USB allowed the selected USB track to play. The user also requested automatic Bluetooth playback on opening the Bluetooth music source, and preservation of the USB track/queue/progress when changing source or page.

## Root causes found

1. BluetoothRepository.pauseAndAwaitAuthoritativeStopped() captured the playback-observation revision in the serial command's completion callback. The OEM MediaSession/vendor STOPPED callback can arrive between the PAUSE write and that completion callback. In that race, the baseline advanced past the valid callback, so the coordinator waited for another callback and timed out.
2. When an authoritative stop observation was genuinely unavailable, the coordinator failed closed immediately. The Radio detour worked because it selected another confirmed Logic source before the later USB attempt. A verified factory-USB source-1 bridge can perform that route transfer directly without treating an assumed Bluetooth state as proof.
3. A successful source-15 release called stopPlayerLocked(clearState = true), deleting the current track, queue and progress. This was source-handoff teardown, not page disposal; the application-scoped controller itself remained alive.
4. Bluetooth source acquisition only selected A2DP/Logic source 3; it did not send a PLAY command, so opening the Bluetooth music tab could leave a connected player paused.

## Changes

- Capture the Bluetooth playback revision before dispatching PAUSE. A fresh authoritative STOPPED event received during serial-write completion remains eligible; old/stale observations still do not satisfy the gate.
- When strict Bluetooth stop confirmation times out, move Logic to existing factory USB source 1, require a source-1 read-back and confirmed source-1 focus, explicitly confirm that the prior Bluetooth source has lost focus, then require a stable factory USB isPlaying == false Binder observation. Only after those independent checks can the local controller continue to source 15. If any check fails, the local player does not start. If a source-15 reservation must be rolled back to source 1, pause the factory USB player again after confirming source 1 has regained focus.
- On confirmed source handoff, save the exact current MediaPlayer position and previous play intent. Release MediaPlayer, file descriptor, foreground playback service and Android audio focus, but retain the selected track, queue, queue index, mode and progress as a suspended session.
- When USB is explicitly selected again, revalidate the selected file against mounted USB roots, reacquire the source-15 ownership checks, rebuild the local player, seek to the saved position and resume only if playback was active before the handoff. An explicit user-paused session remains paused. A first page entry without a suspended session now starts the first file in the selected folder, or the full library when no folder is selected.
- After an explicit Bluetooth source selection and successful A2DP acquisition, wait briefly for the startup serial-port capability probe, then send the verified idempotent PLAY command (AT#MS) when the direct serial-control capability is available. Do not use the toggle command, which could pause a track already playing.
- Keep page-navigation behavior application-scoped; leaving the Media Hub page does not reset the session.

## Regression coverage added

- Bluetooth authoritative STOPPED observations that arrive before serial-write completion remain newer than the pre-PAUSE baseline; equality with the baseline remains rejected.
- Bluetooth automatic source-entry uses AT#MS, distinct from the toggle command AT#MA.
- Bluetooth-to-source-1 takeover is rejected by default and allowed only when the coordinator confirms the bridge; both prior Logic source 3 and 4099 are covered.
- Resume-position clamping covers negative, in-range, beyond-duration and short-duration inputs.

## Follow-up: USB-page entry autoplay and folder scope

The owner clarified that merely opening the USB music page must start playback. The entry rule is now:

1. A currently owned local session is not restarted.
2. A suspended local session resumes its existing track, queue and saved progress.
3. With no existing session, start index zero of the selected folder queue.
4. With no selected folder, start index zero of the complete mounted USB library.
5. If a remembered folder is absent from a newly mounted USB volume, fall back to the complete library rather than silently refusing to autoplay.

The folder selection is lifted to MediaHubScreen scope so switching between Radio/Bluetooth/USB tabs does not silently reset it. The first-page entry path requests READ_EXTERNAL_STORAGE / READ_MEDIA_AUDIO permission before scanning and starting. If permission was denied on first entry, the in-page permission action retries the same folder-aware open request after permission is granted. The USB page-entry path does not send factory PLAY; the isolated local-player ownership, stable factory PAUSE, Logic source-15, focus and call/reverse checks still gate audible playback.

A static review of the previous handoff branch also found and fixed an undefined nullable Bluetooth source variable in the source-1 bridge confirmation. Regression tests were added for page-entry action priority and full-library/folder queue selection. The unit tests, Android Lint, APK build and physical head-unit checks have not yet been run on this follow-up head.

## Safety boundaries and remaining acceptance

The local player still requires the normal source-15 ownership, Android audio focus, mounted-file validation, call/reverse interlocks and a confirmed factory USB pause. No CAN mapping, telephone serial command, navigation ducking command, or factory Bluetooth observation source was changed. A failed source/focus/factory-stop read-back remains fail-closed.

The new and existing regression tests plus the Android Lint / APK gate must pass on the final PR head before merge. Physical acceptance on the target Android 7.1.2 head unit is still required for the Bluetooth pause callback timing, Logic source-1 focus transfer, factory USB restart suppression, Bluetooth AT#MS autoplay, USB first-entry autoplay and resume-position accuracy after real source switches.

## Pre-merge CI validation setup — 2026-12-30

PR #255 was retargeted from the stacked PR #254 feature branch to `main` so the repository's existing **Build Android APK** gate can validate the complete resulting tree before any merge. This is intentionally one validation run on the existing PR, not a duplicate PR or a second parallel workflow.

Because PR #255 was stacked on PR #254, the diff against `main` includes both PR #254's isolated USB player and PR #255's Bluetooth/source-handoff, session-resume and page-entry autoplay changes. The review/build artifact therefore represents the combined tree. PR #254 remains open and unmerged; no code has been merged.

The first base-branch edit did not start Actions because the current workflow listens for PR open/synchronize/reopen events, not base-branch edits. A single documentation update on this same PR branch is being used to produce the required synchronize event. The PR already includes application/test files, so the existing docs-only path exclusions do not suppress the full gate.

Acceptance remains pending until the workflow completes successfully on the resulting exact head SHA, including unit tests, Android Lint, debug APK generation and artifact upload. This CI result does not replace physical head-unit testing.
