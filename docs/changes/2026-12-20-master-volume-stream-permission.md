# Master-volume stream permission and factory synchronization

**Date:** 2026-12-20  
**Baseline:** 1f848a9e1a3810b09b8be0f8ed105632a1e04e9e  
**Branch:** fix/master-volume-stream-permission

## Request and verified behaviour

The master-volume slider previously changed MCU SYS_VOL, but the next physical steering-wheel volume press used the old Android volume as its starting point. The later stream-synchronization change fixed the intended ownership direction but the slider now reports that the controller did not confirm the requested setting.

Factory-source review of sources/com.zhonghong.logic/sources/com/zhonghong/logic/MainLogic.java confirms the contract:

- handleVolumeKey() reads AudioManager.getStreamVolume(3), increments/decrements that value for wheel key codes 23/24, clamps it to getStreamMaxVolume(3), and calls setStreamVolume(3, ...).
- VolumeReceiver listens for android.media.VOLUME_CHANGED_ACTION. For stream type 3 it calls mStateProxy.setVolume(curvol) and mMcuProxy.getSettings().setVol(curvol).
- Factory SettingsProxy.setVol() writes {"SYS_VOL": n} to MCU Domain 2.
- The owner independently verified that the factory UI uses the 0–30 master-volume range. The launcher must preserve that native scale and must not invent a 0–15 remapping.

This establishes that STREAM_MUSIC is the authoritative shared starting value for the slider and physical volume keys. A direct MCU-only slider write is not a valid fix for the original stale-baseline defect.

## Root cause and correction

The app already used AudioManager.setStreamVolume(STREAM_MUSIC, value, 0) through MasterVolumeCoordinator, but its manifest did not request android.permission.MODIFY_AUDIO_SETTINGS. This is a normal Android permission required for an app that modifies global audio settings; it is granted automatically when requested and does not need a runtime prompt.

The correction adds that permission and guards the contract with Robolectric tests on API 25 and 36. The existing synchronization policy is deliberately retained:

1. When the requested level differs from the current stream, change STREAM_MUSIC; let the factory receiver mirror it to SYS_VOL; then confirm by a fresh MCU read.
2. Do not write MCU directly as a fallback after changing the stream. That would make the displayed MCU value diverge from the value the next wheel press reads.
3. When the stream already equals the requested level, no stream-change broadcast is expected. Only in that no-op case, compare MCU and use the existing confirmed SYS_VOL transaction if reconciliation is needed.

## Preserved paths

No changes to the slider UI, 0–30 clamp, SYS_MUTE, SYS_LOUD, EQ, MCU protocol, SystemState broker callbacks, steering-wheel key interception, Bluetooth call stream / SYS_BTVOL, navigation audio, USB, radio, CAN or serial integrations. Factory unmute-on-stream-change behaviour and restore-time mute reapplication remain unchanged.

## Validation

- Added a Robolectric check that MODIFY_AUDIO_SETTINGS is present in the merged app manifest on API 25 and 36. A prior attempt to inspect PackageManager.getPermissionInfo(...).protectionLevel returned -1 in Robolectric, so that unsupported framework-metadata assertion was removed; the test now verifies the manifest contract directly.
- Added a Robolectric check that the Android adapter changes and reads back STREAM_MUSIC without scaling its value, and drains queued main-looper volume callbacks after restoring the test stream value.
- Added a coordinator regression test: when the platform refuses the stream write, the operation fails visibly and does not silently write a different MCU-only value.
- Existing coordinator tests continue to cover the factory mirror, the no-op-only direct reconciliation, failed mirror without direct fallback, broker refresh, restore synchronization and 0–30 bounds.
- The first CI run generated 84 XML suites / 450 test cases: all ten MasterVolumeCoordinatorTest cases and the Android stream adapter read/write test passed; only the two API variants of the unsupported protectionLevel assertion failed. On the corrected attempt, Run unit tests hit the configured 8-minute step timeout (23:49:17–23:57:29); Android Lint and Debug APK assembly passed, but APK verification and upload were skipped. The report-upload step had no XML files because the timed-out Gradle task did not complete. The full suite timeout was increased to 12 minutes. Full unit tests, Android Lint, Debug APK build/verification and artifact upload are still required on the exact final PR head before merge.
- The physical head unit has not yet been retested with the corrected APK. CI cannot prove the live MainLogic.VolumeReceiver or MCU behaviour on-device.
