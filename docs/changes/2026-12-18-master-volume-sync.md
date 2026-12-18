# Master-volume synchronization

**Date:** 2026-12-18  
**Pull request:** [#159](https://github.com/IsmailAabedah/Quick_Cockpit/pull/159)  
**Baseline:** `fae41c43d7e066ad75edd12c1b798f9d94cf2d76`  
**Implementation head at record creation:** `17526f818e182ac2b8111a6200945e73f96d45dc`

## Request and previous behavior

The master-volume control in the audio centre had to remain consistent with the physical factory volume keys. Before this change, the launcher wrote `SYS_VOL` directly to MCU Domain 2. The factory steering-wheel volume handler instead reads and changes Android `AudioManager.STREAM_MUSIC`; its volume-change receiver mirrors that stream back into MCU `SYS_VOL`. Because the launcher's write did not update the Android stream, the next factory volume-key action could start from a stale value and overwrite the slider's newer setting.

## Implementation and affected path

- Added `audio/MasterVolumeCoordinator.kt` with a narrow stream abstraction and MCU port, serialized operations, 0–30 clamping, Android stream read-back, bounded MCU confirmation, safe no-op reconciliation, and debounced broker-triggered MCU refresh.
- Routed only `SYS_VOL` in `CockpitViewModel.setMcuSoundKey` through the coordinator. Other MCU sound settings continue through their existing confirmed Domain 2 write.
- Wired the coordinator in `QuickCockpitApplication` after the vehicle repositories are started.
- Updated the restore sequence: after the existing MCU snapshot restore is confirmed, align `STREAM_MUSIC` to restored `SYS_VOL`, then reapply the saved `SYS_MUTE` because the factory receiver clears mute on a master-stream change.
- Added `audio/MasterVolumeCoordinatorTest.kt` covering stream/factory mirroring, no-op equality and reconciliation, unavailable MCU reads, stream maximum, mirror failure, broker debounce, restoration and limits.

## Before / after

**Before:** launcher slider -> direct MCU `SYS_VOL`; factory wheel -> Android `STREAM_MUSIC` -> factory mirror -> MCU `SYS_VOL`. The two starting values could drift.

**After:** launcher slider -> Android `STREAM_MUSIC` -> factory mirror -> MCU `SYS_VOL` -> fresh MCU confirmation. Physical factory volume keys continue on their pre-existing path; broker volume events trigger a delayed fresh MCU read instead of becoming an independent writer.

If the stream is already at the requested value and Android emits no change broadcast, the coordinator reads MCU first and performs a confirmed direct MCU reconciliation only when necessary. It never direct-writes MCU after a stream change whose factory mirror failed.

## Protected behavior reviewed

No changes were made to `BluetoothRepository`, USB media, `MediaSourceCoordinator`, `LogicRepository`, Bluetooth serial commands, radio, CAN parsing, `MainActivity.onKeyDown`, or steering-wheel key mappings. Bluetooth-call `STREAM_VOICE_CALL` / `SYS_BTVOL` and navigation audio remain separate. The factory's existing unmute-on-master-stream-change behavior is retained; the restore sequence explicitly reapplies the saved mute state to avoid losing it during restoration.

## Validation status

- The full `:app:testDebugUnitTest` suite passed on the exact final PR head; the nine focused coordinator regression tests are included in that run.
- Android Lint, Debug APK assembly, APK verification and Debug APK artifact upload all passed in Build Android APK workflow run #1022.
- Source/diff review was completed for the application, MCU restore, coordinator, test and documentation paths.
- Physical head-unit and manual emulator testing were not performed, in accordance with the owner's preference. CI confirms compilation, automated tests, static analysis and APK packaging; live Binder/factory receiver behavior on the head unit was not physically exercised.
- The exact final PR head, workflow run, artifact checksum and merge SHA are recorded in the section below.


## Final validation and merge

- **Final PR head:** `9cc8564540fa94e4eb1c34c9a4ec5168e0571b8e`.
- **Build Android APK workflow:** run #1022, ID `50269857809`, completed successfully on that exact PR head.
- **Validated steps:** full `:app:testDebugUnitTest` suite passed; Android Lint passed; Debug APK assembly passed; APK existence/verification passed; Debug APK artifact upload passed. Unit-test reports were also uploaded.
- **Debug APK artifact:** `quick-cockpit-debug-apk`, artifact ID `17215028991`, SHA-256 `7bc00242c0ab1435157a5a6a58b1008835311b5ddc379e368adf49308874cd31`.
- **Merged:** PR #159 was squash-merged into `main` as commit `aa45acabe8085031b08fc31dc131e94e1858d2ff`.
- **Physical device/manual validation:** not performed, in accordance with the owner's preference. CI confirms application compilation, automated test suite, static analysis and APK packaging; it does not establish live Binder/factory receiver behavior on the head unit.
