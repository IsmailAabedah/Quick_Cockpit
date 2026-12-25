# Change Record — 2026-12-25: Home USB card playback status layout

## Request

- Hide the artist line in the USB section of the home-page music card and move the playback state directly under the track title in a dedicated full-width row.
- Explicitly out of scope: the standalone Music / Media Hub page, its USB tab, USB data retrieval, transport controls, and all non-USB source presentation.

## Starting state and cause

- The home `MediaCard` built its subtitle from `MediaState.artist`. The previous USB label policy suppressed the artist only when it duplicated the localized live badge after ignoring Unicode FORMAT characters.
- When a real artist name existed, the Compose content column therefore rendered title → artist → playback badge. The playback state was the third line in a vertically constrained media card, causing it to be cramped or clipped in compact layouts.
- `DashboardScreen` and `PremiumHomeDashboard` compose the home `MediaCard` in their dashboard layouts. `MediaHubScreen` has independent USB/music presentation and does not use this content path. `UsbMediaRepository` supplies title/artist/album metadata; those reads were not the source of the layout issue.

## Planned result

- USB home card: title on the first metadata line; one status line directly below it.
- Status priority: unmounted USB → localized unavailable label; mounted and playing → localized live badge; mounted and not playing → localized not-playing label.
- Hide artist metadata in this card regardless of whether an artist is present.
- Give the status text the full metadata-column width. Retain the existing title sizing/wrapping and surrounding card geometry.
- Keep all other source presentations and the standalone Media Hub unchanged.

## Implementation

- Files changed in the application PR:
  - `app/src/main/java/com/example/ui/components/MediaCard.kt`
  - `app/src/main/java/com/example/ui/components/MediaCardLabelPolicy.kt`
  - `app/src/test/java/com/example/MediaCardUsbHomePresentationTest.kt` (new)
  - `app/src/test/java/com/example/ui/components/MediaCardLabelPolicyTest.kt`
- The USB-only display policy now resolves the single status row independently of artist metadata. The Compose branch renders that status as the second line and fills the metadata column.
- Added Compose/Robolectric regression coverage for all four themes, regular and ultra-compact card sizes, Arabic/English/Persian paused and unavailable states, and unchanged Bluetooth artist/status presentation. The focused policy tests cover mounted/playing, mounted/not-playing, unmounted priority and localized labels.
- No changes to `MediaHubScreen`, `UsbMediaRepository`, `MediaState`, localization definitions, transport commands or source-selection callbacks.

## Invariants checked

- [x] Home scope is the Dashboard `MediaCard`; standalone Media Hub remains outside the changed file set.
- [x] USB title/artist/album data retrieval and all USB transport behavior remain unchanged.
- [x] Bluetooth artist and playback status remain on the existing rendering path.
- [x] Arabic, English and Persian status strings reuse existing localized labels.
- [x] The full-width second row is asserted using rendered Compose bounds at regular and ultra-compact sizes.
- [x] All four dashboard theme palettes are included in the live USB presentation test.
- [x] No CAN, vehicle-data, alert-banner, navigation, trip or hardware-control code was changed.

## Validation actually completed

| Check | Exact workflow | Result |
|---|---|---|
| Initial PR gate | Build Android APK #1336, run [#51763066340](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51763066340), head `09471aa766a6201b81711d27bf21a740e129a06f` | Failed at test-source compilation because the new test imported unsupported Compose assertion `assertDoesNotExist`. Replaced it with supported `onAllNodesWithText/onAllNodesWithTag(...).fetchSemanticsNodes().isEmpty()` assertions before the final gate. |
| Unit / Robolectric suite | Build Android APK #1337, run [#51763509328](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51763509328), exact head `cf3416e49080f7c642d16ebc48a1a4d11286ae0f` | Passed |
| Android Lint | Build Android APK #1337, same exact head | Passed |
| Debug APK build | Build Android APK #1337, same exact head | Passed |
| APK verification | Build Android APK #1337, same exact head | Passed |
| APK artifact upload | Build Android APK #1337, artifact `quick-cockpit-debug-apk`, ID `17839772338` | Passed |
| Physical head unit | Not performed | No claim of physical display or Android 7.1.2 behavior validation. |

## Delivery

- Application branch: `fix/home-usb-card-playback-status-20261225`
- Application PR: [#235](https://github.com/IsmailAabedah/Quick_Cockpit/pull/235), merged by squash.
- PR head SHA validated: `cf3416e49080f7c642d16ebc48a1a4d11286ae0f`
- Merge commit SHA: `2cac56a5f128a12248e99bd12380e4105ba06eac`
- Final `main` SHA verified: `2cac56a5f128a12248e99bd12380e4105ba06eac`
- Post-merge workflow: run [#51764952800](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51764952800) recognized the successful PR gate; the duplicate APK build was skipped.

## Remaining limitations / follow-up

- Physical rendering on the target Android 7.1.2 head unit has not been inspected. Robolectric validates the Compose presentation contract at the configured test environment only.
- No known application-code follow-up.