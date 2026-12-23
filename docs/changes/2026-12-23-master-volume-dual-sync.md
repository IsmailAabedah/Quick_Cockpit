# Master-volume dual-source synchronization

**Date:** 2026-12-23  
**Baseline:** `eff36ec393a56c775e3143e9e8c9b0b289641c3d`  
**Branch:** `fix/master-volume-dual-sync-20261223`

## Request and observed behaviour

The master-volume slider began reporting that the controller did not confirm the requested setting after the earlier stream-first change. Before that change, a slider write to MCU `SYS_VOL` worked, but the next physical steering-wheel volume press started from the old Android stream value and overwrote the slider's setting.

## Source review and cause

- The factory steering-wheel volume path reads Android `STREAM_MUSIC`; its receiver normally mirrors stream changes into MCU Domain 2 `SYS_VOL`.
- The previous coordinator changed `STREAM_MUSIC` and waited for the factory receiver to update `SYS_VOL`. If that asynchronous OEM mirror did not arrive, it returned failure and deliberately did not use the existing confirmed MCU writer. The tests had simulated the OEM mirror callback, so they did not cover the missing-mirror condition.
- The main branch manifest also omitted `android.permission.MODIFY_AUDIO_SETTINGS`; the permission declaration existed only on the unmerged #174 branch. A build from main therefore did not contain the required permission to change the shared Android stream.

## Correction

- Declare `MODIFY_AUDIO_SETTINGS` in the application manifest.
- Change and read back `STREAM_MUSIC` before any MCU write, preserving the source used by the factory wheel path.
- If MCU already reports the target, accept the OEM mirror. Otherwise use the existing confirmed `SYS_VOL` transaction; both paths apply the same target.
- If confirmation fails, best-effort restore `STREAM_MUSIC` to the latest MCU value, or to its pre-operation value when MCU read-back is unavailable.
- Apply the same no-OEM-mirror-safe reconciliation after restore synchronizes the stream to a saved MCU volume.

## Preserved behaviour

No changes to the native 0–30 volume range, steering-wheel key interception/mapping, MCU Binder protocol, `SYS_MUTE` semantics or restore-time mute reapplication, EQ, Bluetooth call stream / `SYS_BTVOL`, navigation audio / `SYS_GPSVOL`, USB, radio, CAN, Bluetooth serial or source coordination.

## Validation

- Added coordinator regression tests for absent and already-completed OEM mirror paths, stream-before-MCU ordering, rejected Android stream updates, failed MCU write rollback, no-op reconciliation, external broker refresh, restore synchronization and 0–30 clamping.
- Added Robolectric checks that the merged manifest requests `MODIFY_AUDIO_SETTINGS` and that the Android adapter reads back `STREAM_MUSIC` without scaling on API 25 and 36.
- Exact-head Android CI status: pending at PR creation; record the completed workflow result after validation.
- Physical Android 7.1.2 head-unit test: not yet performed. CI cannot validate the closed-source factory receiver or physical MCU Binder path.
