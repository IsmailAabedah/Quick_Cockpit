# Change Record — 2026-12-27: USB Music AIDL and transport hardening

## Request

- Repair all USB Music / Logic media-button defects confirmed from the factory source and current launcher.
- Preserve other media sources, Bluetooth serial safety, radio behavior, vehicle integrations and the existing USB browser UI.
- Do not claim exact file selection is solved while the factory AIDL exposes no direct play-by-path operation.

## Starting state and cause

- The launcher registered its USB listener using `IUsbMusicDataChangeListener`; the factory callback descriptor is `IUsbMusicAidlListener`, so callback transactions could be rejected despite a successful service bind.
- The factory ID3 callback writes title, album, artist, while the launcher read title, artist, album.
- Player snapshots use separate Binder getter transactions. A callback arriving between those reads could be overwritten by a stale snapshot.
- NEXT/PREV captured the previous metadata after sending the command, so a fast metadata update could occur before the baseline was recorded.
- The provider inventory and the path traversal used for tapped-file selection both had an arbitrary 400-row cap.
- The factory player's queue contains all audio files on its selected disk; its folder list is only a browsing view. The launcher incorrectly sent repeated NEXT/PREV commands to emulate a folder-only queue.
- Logic media-button routing treated rewind/fast-forward codes 89/90 as next/previous, key 86 as Stop, and explicit Play/Pause codes 126/127 as toggle. Factory codes 89/90 are distinct rewind/fast-forward actions; the exported USB AIDL does not provide those operations.

## Implementation

- Corrected the listener descriptor and ID3 parcel order through a tested wire-contract helper.
- Added callback-revision protection around multi-getter snapshots and invalidate in-flight reads on unmount/reset or service disconnect.
- Preserved the factory's observed isPlaying state when a stale post-Pause callback/getter still reports playing; userExplicitlyPaused remains the separate guard that blocks auto-resume and recent-play timestamp refresh.
- Capture the metadata baseline before each NEXT/PREV Binder transaction.
- Removed the arbitrary 400-row cap from provider inventory and tapped-file traversal.
- Kept folder filtering in the browser while restoring one-step native NEXT/PREV on the factory disk-wide queue.
- Added a tested Logic key policy: NEXT/PREV 87/88, toggle 85/79, explicit Play/Pause 126/127; 86 is ignored, 89/90 are left unused rather than misrouted because USB AIDL has no rewind/fast-forward calls, and unknown codes are ignored. Policy tests prove the synchronous Logic source wins over a stale combined snapshot and active calls are guarded.
- Routed Logic toggle and explicit Play/Pause using the current synchronous Logic source rather than lagging combined MediaState or the unverified callback extra: USB Binder play/pause, Radio's existing MCU operation, Bluetooth's approved AT#MA/AT#MS/AT#MJ commands, and serialized plain Android media keys for phone-link/third-party/video playback. The non-Bluetooth path does not perform an A2DP handshake. Page-button behavior remains on its existing MediaState path.
- Kept tapped-file selection as metadata-confirmed traversal. No undocumented Binder transaction, provider mutation or app-owned player was introduced.

## Files changed

- `app/src/main/java/com/example/media/UsbMediaRepository.kt`
- `app/src/main/java/com/example/media/UsbMusicAidlContract.kt` (new)
- `app/src/main/java/com/example/media/LogicMediaButtonPolicy.kt` (new)
- `app/src/main/java/com/example/media/MediaSourceCoordinator.kt`
- `app/src/main/java/com/example/media/BluetoothRepository.kt`
- `app/src/test/java/com/example/media/UsbMusicAidlContractTest.kt` (new)
- `app/src/test/java/com/example/media/LogicMediaButtonPolicyTest.kt` (new)
- `app/src/test/java/com/example/media/BluetoothMusicCommandTest.kt`
- `docs/PROJECT_MAP.md`
- `docs/LESSONS_LEARNED.md`

## Invariants checked

- [x] USB service AIDL descriptor and existing transaction-code values remain unchanged.
- [x] No direct play-by-path transaction or undocumented provider write was invented.
- [x] Folder selection remains a browser filter; only transport follows the factory disk-wide queue.
- [x] Bluetooth explicit PLAY/PAUSE use existing allow-listed serial commands; no VC/VD or new Bluetooth MediaSession transport control was added.
- [x] Radio explicit PLAY/PAUSE use the existing RadioRepository/MCU owner.
- [x] Unsupported rewind/fast-forward/stop-like events are not reinterpreted as other transport actions.
- [x] Source selection, phone/call handling, `/dev/goc_serial` pacing/debounce, CAN, audio MCU protocol, steering-wheel source authority and UI layouts were not intentionally changed.
- [ ] Physical device behavior on the Android 7.1.2 head unit.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Added/updated tests | `UsbMusicAidlContractTest`, `LogicMediaButtonPolicyTest`, `UsbTrackNavigationPolicyTest`, `BluetoothMusicCommandTest` | Added; pending final PR gate |
| Unit/Robolectric suite | Build Android APK PR gate | First attempt timed out in `SettingsRedesignTest.settingsAccordionAndSearchNavigateToTheExactGroup`; second run passed that test and reached 624 tests but exposed the stale-post-Pause observation regression at `VehicleLogicAndMcuTest.kt:1139`; separated observed playback state from the explicit-pause auto-resume guard; final rerun pending |
| Android Lint | Build Android APK PR gate | Pending |
| Debug APK build / verification | Build Android APK PR gate | Pending |
| Physical head unit | ZhongHong `zh_dragon`, Android 7.1.2 / API 25 | Not performed |

## Delivery

- Branch: `fix/usb-media-aidl-transport-20261227`
- PR: Pending creation.
- PR head SHA validated: Pending.
- Merge commit SHA: Pending.
- Final main SHA verified: Pending.

## Remaining limitations / follow-up

- Factory AIDL has no direct play-file path operation or current-file-path getter. Tapped-file selection remains a best-effort metadata traversal and cannot disambiguate identical title/artist/album metadata.
- The service exposes neither active disk identity nor play mode; multiple mounted disks and Random/Loop modes prevent universal prediction of factory player traversal from the provider inventory.
- Complete provider inventory increases memory use relative to the old arbitrary 400-row cap; actual large-library traversal time and callbacks require measurement.
- Verify listener callbacks, explicit play/pause, disk-wide next/previous, reset during an in-flight snapshot, and multi-USB behavior on the physical head unit.
- Re-run the full Android unit suite after the stale factory snapshot handling fix; require all 624+ tests, including the media subpackage tests, to pass before Lint/APK validation.
- Re-run the full unit suite after the Dashboard animation test fix; confirm the media-package test classes are reached before treating the USB/Logic policy tests as validated.
