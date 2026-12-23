# Change Record — 2026-12-23: make USB track navigation deterministic and serialized

## Request

- Correct unreliable USB next/previous navigation from the Dashboard and Media page.
- Correct selection of a specific song from the USB library list.
- Repair closely related defects found while tracing and implementing the correction.

## Starting state and cause

- Dashboard and Media Hub transport controls both routed USB NEXT/PREV through `MediaSourceCoordinator.nextCurrent()/prevCurrent()` and `UsbMediaRepository.next()/prev()`; the two UI surfaces did not use separate USB command handlers.
- Folder-scoped navigation stored provider row indexes. The target was calculated in folder order, then `selectTrackAtIndex()` chose the shorter direction in the global provider list. This could reverse the requested direction when folder rows were far apart in the global list.
- The folder scope was cleared on media-source changes and library refreshes, but the USB browser had no disposal cleanup. A folder chosen on the Media page could remain active after leaving that page and constrain Dashboard transport buttons.
- Tapped-row selection trusted the UI's old numeric index after refreshing the provider list, ignored the supplied track object as a stable identity, and matched the current song by title/name/path with a first-candidate fallback. Duplicate titles could resolve to the wrong row.
- Multi-step selection sent repeated NEXT/PREV transactions with a fixed 55 ms delay and only queried metadata at the end. It did not wait for an observed track change per step. Track-selection cancellation, normal transport commands, callback-triggered reads and provider refreshes were not serialized through one command lock.
- The known vendor AIDL transaction allowlist exposes transport and metadata operations but no verified direct play-by-file/path call. The implementation does not invent a transaction.

## Implementation

- Replaced integer folder scope with a path-based scope; clear it on media-source changes and when the USB browser leaves composition.
- Refresh the ContentProvider library before folder navigation and before resolving a tapped list item.
- Resolve a tapped item from its normalized file path in the refreshed library rather than its previous UI index.
- Match current playback metadata using title/name/path plus available artist and album fields. Return an explicit ambiguous/not-found result instead of silently choosing the first duplicate.
- Serialize repository-owned USB transport commands, current-player reads, library refreshes, and multi-step selection behind one mutex.
- Replace fixed-delay command bursts with one-step-at-a-time traversal that waits for the service metadata to change after each NEXT/PREV. Apply this confirmation to ordinary unscoped NEXT/PREV as well as folder navigation and list selection.
- Folder-scoped NEXT/PREV always use the requested transport direction while scanning the live player sequence for a track in the selected folder; they no longer choose an opposite shorter path in the global provider list.
- When list selection reaches a queue boundary in the initially preferred direction, try the opposite direction once, still confirming each step. A full player cycle, unavailable metadata, ambiguous current-track identity, transaction failure, or bounded scan limit stops the operation without claiming selection succeeded.
- The USB list highlights a row only when live playback metadata uniquely identifies it.
- Check the Binder `transact()` handled result and preserve the last confirmed metadata when a read transaction is unavailable.

## Files changed

- `app/src/main/java/com/example/media/UsbMediaRepository.kt`
- `app/src/main/java/com/example/media/UsbTrackNavigationPolicy.kt`
- `app/src/main/java/com/example/media/MediaSourceCoordinator.kt`
- `app/src/main/java/com/example/ui/screens/MediaHubScreen.kt`
- `app/src/main/java/com/example/ui/screens/MediaHubPolicy.kt`
- `app/src/main/java/com/example/CockpitViewModel.kt`
- `app/src/main/java/com/example/MainActivity.kt`
- `app/src/test/java/com/example/media/UsbTrackNavigationPolicyTest.kt`
- `app/src/test/java/com/example/MediaHubPolicyTest.kt`
- `app/src/test/java/com/example/MediaHubThemeIntegrationTest.kt`
- `docs/PROJECT_MAP.md`
- `docs/LESSONS_LEARNED.md`

## Invariants checked

- [x] Dashboard and Media Hub continue to use the same central USB NEXT/PREV route.
- [x] Existing USB AIDL interface descriptor and transaction-code values remain unchanged.
- [x] Radio, Bluetooth, AUX, video, steering-wheel source routing and factory-app launch paths are not intentionally changed.
- [x] USB list display order and folder filtering remain based on the existing ContentProvider rows.
- [x] Arabic RTL, four themes, compact viewport and global alert layout are not intentionally changed.
- [x] CAN decoding, vehicle state, MCU protocol, Bluetooth serial and dependency versions remain unchanged.
- [x] No direct-play Binder transaction or undocumented provider update was invented.

## Validation actually completed

| Check | Result |
|---|---|
| Source/API review | Completed. The existing ZhongHong USB AIDL descriptor and known transaction codes are unchanged; no undocumented direct-play transaction was introduced. |
| USB metadata / identity policy tests | Passed. |
| Media Hub folder filtering / navigation-session cleanup tests | Passed. |
| Unit / Robolectric suite | **519 passed, 0 failures, 0 errors, 0 skipped**, across 93 JUnit XML suites. Verified from run #1250's uploaded JUnit artifact `17660649006` on exact PR head `9eb1fcfcdfb2c7a717b1b75780b793420a080a15`. |
| Trip Maintenance Compose regressions | All 3 test cases passed, including fuel-entry cases on API 25 and API 36, and four-theme Trip/Fuel/Maintenance/TPMS rendering. |
| Android Lint | Passed on PR head `9eb1fcfcdfb2c7a717b1b75780b793420a080a15`. |
| Debug APK build | Passed on the same PR head. |
| APK verification | Passed. |
| APK artifact upload | Passed. Artifact ID `17659309952`. Extracted `app-debug.apk`: 39,685,708 bytes; SHA-256 `86060db576d505d7db8ec4774207080f8dd4cffc5bc782ac15bf8371ab589437`. |
| Post-merge workflow | Run [#1251](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51351722042) passed on merge commit `6091b8d1123a489c4a6b8b212b6858209f142fd8`. Its merge-detection job confirmed the successful PR gate; the duplicate APK job was correctly skipped. |
| Physical Android 7.1.2 head unit | Not performed. Real vendor-player queue order, Binder timing and on-device NEXT/PREV/list-selection behavior remain unverified. |

The authoritative full PR gate is Build Android APK run [#1250](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51328990971), completed successfully on exact PR head `9eb1fcfcdfb2c7a717b1b75780b793420a080a15`. JUnit report artifact: `17660649006`; APK artifact: `17659309952`.

CI stabilization required to reach the successful gate:
- The Dashboard-to-Trip test enters the route through `CockpitViewModel`, pauses automatic Compose clock advancement, advances only the finite exit transition, and avoids semantics synchronization while the continuously animated Dashboard remains composed.
- The fuel-entry test no longer runs `fetchSemanticsNodes()` inside `waitUntil`; direct Compose actions/assertions synchronize the static fixture, and the synchronous saved-record callback is asserted directly.
- Unit-test, Lint and APK build steps have bounded timeouts; test reports are uploaded even when the test step fails.

## Delivery

- Branch: `fix/usb-track-navigation-serialization-2026-12-23`
- PR: [#209](https://github.com/IsmailAabedah/Quick_Cockpit/pull/209) — merged by squash on 2026-12-23.
- Validated PR head SHA: `9eb1fcfcdfb2c7a717b1b75780b793420a080a15`
- Exact-head PR CI: Build Android APK run #1250 passed all tests, Android Lint, APK assembly, verification and artifact upload.
- Squash merge commit: `6091b8d1123a489c4a6b8b212b6858209f142fd8`, verified as `main` immediately after merge.
- Post-merge CI: run #1251 succeeded; duplicate APK assembly was skipped because the merged PR head already passed the full gate.
- This record-only follow-up on `main` documents the completed merge and validation; it does not modify application or test source.

## Remaining limitations / follow-up

- Provider row order is not proven to match the vendor player's internal queue. The implementation uses it only as an initial direction hint and verifies each live transition.
- Two different files exposing identical title/artist/album metadata cannot be distinguished through the known AIDL readback. Such a row is treated as ambiguous instead of risking selection of another file.
- Every multi-step transition requires an observable metadata change. If the service does not publish updated metadata within the bounded timeout, the repository stops instead of continuing blindly.
- The final queue order, timing and Binder response behavior require verification on the physical target head unit.
