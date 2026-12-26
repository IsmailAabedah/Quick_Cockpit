# Change Record — 2026-12-23: Navigation IME fix validation result

## Related implementation

- Application PR: [#211 — fix(navigation): isolate place-name IME draft state](https://github.com/IsmailAabedah/Quick_Cockpit/pull/211).
- Validated application head: `fd081433c5d59a36c058a4e636f9238050d8b3a4`.
- The implementation keeps the save/rename draft inside the Activity-root hosted modal and applies the Phone pre-IME responsive-metric policy to Navigation at all three Activity sizing levels.

## Final CI validation

| Check | Result | Evidence |
|---|---|---|
| Unit / Robolectric tests | Passed | Build Android APK [#1260](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51390280529), exact head `fd081433c5d59a36c058a4e636f9238050d8b3a4` |
| Unit test report upload | Passed | Artifact `quick-cockpit-unit-test-reports`, ID `17687462275` |
| Android Lint | Passed | Build Android APK #1260 |
| Debug APK build | Passed | `:app:assembleDebug` completed successfully |
| APK verification | Passed | Workflow found the generated Debug APK |
| APK artifact upload | Passed | Artifact `quick-cockpit-debug-apk`, ID `17687717060`, approximately 38.2 MB; retained until 2027-01-06 |

## CI failure analysis retained for traceability

- Run [#1257](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51386404612) failed because the test assumed a requested 400dp modifier would be the measured Activity height; the Robolectric Activity content was actually 320dp. The same run also exposed a wall-clock / `Dispatchers.Unconfined` race in an `AlertAudioQueueTest`.
- Run [#1258](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51388646769) was superseded and confirmed `cancelled` before the latest gate proceeded.
- Run [#1259](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51389047727) passed all AlertAudioQueue tests and the rename test, but revealed that viewport contraction itself legitimately recomposed the route viewport; the test was incorrectly comparing post-resize keystrokes to a pre-resize composition count.
- Run #1260 uses the measured pre-IME Activity height, refreshes the composition-count baseline after resize, and passed the full acceptance gate.

## Invariants and remaining verification

- No changes to CAN parsing, MCU, Bluetooth serial, radio, USB, GPS data parsing, or NavigationRepository.
- Arabic, Persian and English sequential input coverage remains in the application PR; save failure/retry retains the local draft; rename passes the exact entered string.
- `performTextInput()` is a Compose/Robolectric test API, not the physical OEM keyboard's composing `InputConnection` sequence.
- Physical head-unit verification has **not** been performed. Install the validated APK from the #1260 workflow artifact and confirm that the displayed and persisted save/rename names match the exact Arabic, Persian and English text typed with the car's keyboard.

## Delivery state

- PR #211 remains open and has not been merged.
- No merge was requested or performed.