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
| Source/API review | Completed. No undocumented direct-play Binder transaction was added; the known transport/metadata AIDL allowlist remains unchanged. |
| USB metadata / identity policy tests | Passed in the full JUnit suite. |
| Media Hub folder filtering / theme tests | Passed in the full JUnit suite. |
| Unit / Robolectric suite | **519 passed, 0 failures, 0 errors, 0 skipped** on validated code SHA `ace81f51c092d15118f9d3d6535f2b9169f180d1`. JUnit artifact: `quick-cockpit-unit-test-reports`, artifact ID `17660019232`. |
| Android Lint | Passed. |
| Debug APK build | Passed. |
| APK verification | Passed. |
| APK artifact upload | Passed. Artifact ID `17660079605`; `app-debug.apk` (39,685,706 bytes), SHA-256 `b73aa7f19599fe5c760d501325c20b3a1172a632af5ab3b331f4f405d80c40ac`. |
| Physical Android 7.1.2 head unit | Not performed; hardware queue order, Binder timing and real-device behavior remain unverified. |

The successful full CI gate is Build Android APK run [#1249](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51327274821), completed successfully on code SHA `ace81f51c092d15118f9d3d6535f2b9169f180d1`.

CI stabilization performed before that successful gate:
- The Dashboard-to-Trip test now changes route directly through `CockpitViewModel`, freezes automatic Compose clock advancement, advances only the finite exit transition, and never polls semantics nodes while the infinite Dashboard animation remains composed.
- The fuel-entry test no longer invokes `fetchSemanticsNodes()` from inside `waitUntil`; it uses direct Compose actions/assertions and checks the fixture's synchronous saved-record callback directly.
- Unit-test, Lint and APK build steps have bounded timeouts; unit test reports are uploaded even after a test failure.

## Delivery

- Branch: `fix/usb-track-navigation-serialization-2026-12-23`
- PR: [#209](https://github.com/IsmailAabedah/Quick_Cockpit/pull/209) — open, not merged.
- Validated application/test code SHA: `ace81f51c092d15118f9d3d6535f2b9169f180d1`
- Exact-code-head CI: Build Android APK run #1249 passed all listed checks.
- Merge commit SHA: Not applicable; the PR has not been merged.
- A later documentation-only update to this record does not change the validated application or test code. Documentation-only paths are excluded from the Android build workflow.

## Remaining limitations / follow-up

- Provider row order is not proven to match the vendor player's internal queue. The implementation uses it only as an initial direction hint and verifies each live transition.
- Two different files exposing identical title/artist/album metadata cannot be distinguished through the known AIDL readback. Such a row is treated as ambiguous instead of risking selection of another file.
- Every multi-step transition requires an observable metadata change. If the service does not publish updated metadata within the bounded timeout, the repository stops instead of continuing blindly.
- The final queue order, timing and Binder response behavior require verification on the physical target head unit.
