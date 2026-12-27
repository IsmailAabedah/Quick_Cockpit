# Change Record — 2026-12-27: reconstruct the factory USB playlist safely

## Request

- Complete factory-list reconstruction on the existing USB Music AIDL transport.
- Use the owner's field observation that the physical USB stick mounts as /storage/udisk2.
- Preserve the factory player and current USB browser UI. Do not introduce a local MediaPlayer or open the factory Activity as a workaround.

## Source findings used

- The active com.zhonghong.yzmusic class is PersiaAbsFileComparator, not its _bk sibling. It uses [ء-ی], a fixed 40-character ranking, a Persian-first branch, and case-sensitive file-name comparison for paths without Persian-range characters. Its Persian branch compares transformed full paths and drops unmapped characters.
- MediaFileManager.updatePlayList() takes DiskInfo.getAudioFiles() for the disk containing the factory's play path/current play directory, adds the current file if missing, and applies stable Collections.sort. The browser's current folder is not the queue.
- The exported provider supports content://com.zhonghong.media/id3 with path and uuid. The factory scanner derives the UUID from the associated mounted StorageVolume; when the OS UUID is empty, it uses devicePath.replace('/', '_') + 'FFFF-FFFF'.
- UsbMusicBinder forwards ID3 and play-state callbacks, but its internal onPlayPath and onPlayMode callbacks only log and do not forward those values. The 12-operation AIDL contract has no current path or play-mode getter.
- PlayListHelper chooses a new random index for each manual NEXT/PREV in MODE_RANDOM. In LOOP, SINGLE and ORDER, manual NEXT/PREV cycles through the queue. MODE_SIGNLE is the factory enum's spelling.

## Implementation

- Prioritized the observed /storage/udisk2 path when enumerating known USB mounts; retained udisk1 as a secondary candidate without using path order as proof of the active disk.
- Added ID3 UUID lookup and StorageVolume UUID mapping. Resolve a multi-volume active queue only when current metadata candidate rows agree on one mounted root and any available UUID agrees. The sole mounted root is the only queue candidate on a single-drive setup.
- Added per-track storage UUID metadata and builds the factory queue separately from the browse inventory. Queue rows are restricted to one mount, conflicting UUID rows are excluded, and provider _id is used as the stable source order before the exact factory comparator.
- Reproduced the active Persia comparator's 40 ranks, regex branch and non-Persian file-name comparison. Tests protect mapped-letter order, Arabic/Persian versus Latin branch, case sensitivity, ignored-character ties and stable order.
- Reworked selection preflight to resolve the active disk, queue, target path and a fresh factory Binder metadata snapshot before any source switch or competing-player pause. It no longer interprets a metadata timeout as a queue boundary or probes the opposite direction.
- Kept ordinary transport NEXT/PREV unchanged. The repository selection planner supports deterministic LOOP/SINGLE/ORDER plans, but the actual factory play mode remains UNKNOWN because the exported interface does not expose it. Selection of a different file therefore fails closed; a uniquely confirmed already-current file may still be activated/played.
- Moved MediaSourceCoordinator source-switch/silence/optimistic-state side effects into the repository post-preflight callback. A rejected tap no longer changes the active source or pauses another player. Preserved the legacy display-only mounted-root fallback in MediaState.usbMountPath; it is not used for active-disk inference.
- Empty mounted USB directories are now detected as mounted based on StorageVolume state rather than requiring at least one child file. Read-only mounted volumes remain eligible for browsing/playback selection.
- Recompute the active queue root from the latest metadata inside the state lock and clear it when that fresh resolution is ambiguous; never retain an older disk inference after a metadata transition.

## Known limitations after this change

- The factory app's record_play_info preferences are private to com.zhonghong.yzmusic. The launcher does not attempt to read them.
- The provider ignores sortOrder; the application reconstructs stable tie order with audio table _id, but SQLite does not contractually guarantee the implicit row order used by the factory scan. Comparator equality ties remain a residual uncertainty.
- If multiple drives are mounted and current metadata cannot identify one root, the active disk remains unknown and tapped-file selection is rejected.
- Since the AIDL does not expose play mode or current path, Quick_Cockpit still cannot guarantee arbitrary different-file selection through factory NEXT/PREV. This change intentionally removes blind track hopping rather than claiming that limitation is solved.
- Physical validation remains required for udisk2 mount detection, StorageVolume UUID mapping, ID3 UUID correctness, and the actual factory player queue on the Android 7.1.2 head unit.

## Tests and validation

- Added/updated UsbTrackNavigationPolicyTest for the factory comparator, stable ties, selected-disk filtering, udisk2, UUID conflicts, multi-disk ambiguity and play-mode planning.
- Updated coordinator source switching so a rejected preflight does not pause/switch another source.
- Replaced the obsolete navigation integration assertion with a real temporary udisk2 mount fixture. The test proves the single-disk queue and target identity resolve, then asserts UNKNOWN mode sends no SET_SOURCE/NEXT/PREV and leaves the current track untouched; resume recovery and explicit-pause guards remain covered.
- Added localized USB browser feedback for taps on a different track. The current row remains actionable; other rows explain that the factory service does not expose play mode and advise using the transport controls. A repository-level fail-closed guard remains in place for non-UI callers.
- Previous full Android gate on f193fa207a70c678e23ecb2fffa1f93eab385d02 completed with 639 tests and one obsolete USB integration expectation failing; Lint/APK were skipped after that failure. The fixture and behavior assertions are corrected in the next commit; one full final gate on the updated exact head remains pending.
- Physical Android 7.1.2 head unit test: not performed.

## Delivery

- Branch: fix/usb-factory-playlist-udisk2-20261227
- Base SHA: fbe7f84822eeca4b0b3b1e93bd0b1d97c62ee379
- PR: #250 (open; not merged).
- Prior exact head: f193fa207a70c678e23ecb2fffa1f93eab385d02.
- Next exact head and its final CI result: pending.
