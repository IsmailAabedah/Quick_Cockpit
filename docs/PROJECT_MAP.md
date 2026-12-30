# Quick Cockpit — Project Map

_Baseline source inspected from main at merge commit 78f62f20c4762381bfd3a770b3f0e116ac02a9ae after PR #225 introduced the single moving Phone search editor (2026-12-25). This is an orientation map, not a substitute for inspecting current source._

## 1. Product and runtime profile

Quick Cockpit is an Arabic-first native Android launcher and vehicle dashboard for a Saipa Quick Automatic Full Plus (1402, CVT), designed around a ZhongHong `zh_dragon` head unit.

| Item | Current repository / device fact |
|---|---|
| Android app module | `:app` |
| Kotlin namespace | `com.example` |
| Installed application ID | `com.aistudio.quickcockpit.sxqdrv` |
| Physical head unit | ZhongHong `zh_dragon`, Android 7.1.2 / API 25, 32-bit ARM |
| Physical display | 952×600 px, landscape; approximately 634×400 dp at density 1.5 |
| Gradle SDK configuration | `minSdk = 23`, `targetSdk = 36`; read `app/build.gradle.kts` before changing |
| UI framework | Kotlin + Jetpack Compose / Material 3 |
| Languages and direction | Arabic-first RTL; Arabic, Persian and English are supported |

**Important configuration distinction:** the device OS/API and the app's configured target SDK are different facts. The checked-in Gradle file currently says target SDK 36. Do not silently replace that value with the device API level or change it as part of an unrelated task.

## 2. Runtime architecture at a glance

```text
Android lifecycle
  MainActivity
    └── CockpitRoot (Compose application shell)
          ├── collects StateFlows from CockpitViewModel
          ├── QuickCockpitTheme + responsive CockpitViewportMetrics
          ├── TopStatusStrip
          ├── VehicleAlertCenterHost (only while active alerts exist)
          └── CockpitPageViewport (remaining weighted height)
                ├── CockpitNavRail
                └── CockpitAnimatedContent(currentRoute)
                      └── one route screen
          ├── LauncherFeedbackHost (transient action feedback; overlay, no page-height cost)
          └── ScreensaverOverlay (only while explicitly active)

QuickCockpitApplication (lazy application-level dependency container)
  ├── repositories / Room database / DataStore / diagnostics
  ├── VehicleDataCoordinator
  ├── MediaSourceCoordinator
  ├── AlertEngine + Arabic alert/navigation audio output
  └── CockpitTouchFeedbackController (independent short UI click audio)

CockpitViewModel
  ├── exposes repository/service StateFlows to the UI
  ├── owns route and transient UI state
  └── forwards user actions to repositories and platform services
```

There is no separate navigation framework at the root-shell call site: `MainActivity.CockpitRoot` routes through `CockpitAnimatedContent` and a `when (route)` block. Preserve that current structure unless a task explicitly calls for a navigation redesign.

## 3. Main screen shell — critical layout relationship

The current composition order in `MainActivity.kt` is:

1. `QuickCockpitTheme`.
2. `Scaffold` and `CockpitAmbientBackdrop`.
3. `BoxWithConstraints` measures the available viewport and provides `CockpitViewportMetrics` through `LocalCockpitMetrics`.
4. A `Column` lays out, in order:
   - `TopStatusStrip`.
   - A weighted `BoxWithConstraints` for the remaining full-height page shell; it measures shell width/height before any alert reduces route height.
5. The shell provides its measured `CockpitViewportMetrics` without applying the route's compact density to the rail. Its `Row` places the existing `CockpitNavRail` beside a weighted route-content `Column`.
6. The route-content column places `VehicleAlertCenterHost` first only when active alerts exist and the current route is not `NOTIFICATION_CENTER`; then it places a nested `CockpitPageViewport` and the `CockpitAnimatedContent` route switch.
7. The optional screensaver is composed above the page when its explicit state is active.

### Global vehicle-alert banner

This remains a structural part of the screen layout, not a floating overlay. It is placed at the top of the route-content column beside the navigation rail. Its width ends at the route-content column boundary (to the left of the right-hand rail in RTL), so it cannot cover or consume the rail's touch area. When present, it reserves vertical space from the route-content viewport only; the navigation rail keeps the full page-shell height and shell metrics. The nested route viewport still measures the height remaining below the banner and drives responsive route geometry from that real space. The banner retains the root metrics used before the move, displays the first alert in the sorted active-alert list and applicable count, and routes a tap to the notification center. It is intentionally not composed while `CockpitRoute.NOTIFICATION_CENTER` is active because that route already shows the complete inbox and history; the route viewport receives the reclaimed height. The underlying active-alert state and the top-strip notification bell/count remain unchanged, and the banner reappears automatically on other routes while an active alert remains.

Consequences for every UI change:

- Never position route content as though the banner were absent.
- Never cover, clip, overlap or duplicate the banner, and never let it span across the navigation rail. The sole route-scoped exception is `NOTIFICATION_CENTER`, where the banner is deliberately not composed because the complete notification center replaces its summary.
- Preserve the route viewport's measured remaining height and its compact-layout behavior while keeping the rail at full shell height.
- Treat banner-visible and banner-hidden states as distinct layout conditions whenever a change can affect page geometry.

The durable event history is a separate concern: `NotificationEventRepository` persists notification events downstream from the live `AlertEngine`. It must not be mistaken for the live alert source or made responsible for live banner visibility/audio.

### Existing navigation rail

`CockpitNavRail` is already part of the page shell. It is not a proposal to add another sidebar. Preserve its current route set, dimensions, compact behavior and placement. Do not add extra right-side items or a second rail to solve a layout problem without an explicit request.

## 4. Route-level screens

The current `MainActivity.CockpitRoot` route switch composes these screens:

| Route | Main screen |
|---|---|
| `DASHBOARD` | `DashboardScreen` |
| `NAVIGATION` | `NavigationScreen` |
| `APP_DRAWER` | `AppDrawerScreen` |
| `MEDIA` | `MediaHubScreen` |
| `VEHICLE_DETAILS` | `VehicleDetailsScreen` |
| `TRIP_MAINTENANCE` | `TripAndMaintenanceScreen` |
| `PHONE` | `PhoneScreen` |
| `SETTINGS` | `SettingsScreen` |
| `DIAGNOSTICS` | `DiagnosticsScreen` |
| `NOTIFICATION_CENTER` | `NotificationCenterScreen` |

### Navigation workspace ownership

- `MainActivity.CockpitRoot` supplies the Navigation route with `CockpitViewModel` state and callbacks. `NavigationScreen` is a destination/search launcher and saved-place manager; it is **not** an embedded map or a turn-by-turn guidance engine.
- The route's primary panel is destination search, nearby categories and saved destinations; the secondary panel is current GPS quality, preferred navigation-app selection and launch/current-location/save actions. In Arabic RTL, the first Row panel is on the right. Keep the search/places panel wider than the GPS panel and preserve responsive behavior when the global alert banner shortens the route viewport.
- Navigation launches are owned by `AppCatalogRepository` and provider policies. Google Maps receives its coordinate-biased `geo:` keyword search. Neshan and Balad do not have a verified public keyword-search deep link in the reviewed Android references, so an explicit search request uses the existing `CockpitAccessibilityService` to enter text into a uniquely identified search control in the exact selected app. The service reads window nodes only while a one-shot request is pending and only for the target package; it does not persist query or other-app window text. If search controls are missing or ambiguous, it fails closed. Preserve Neshan's downloaded/offline-map use case; do not replace local search with an online-only REST endpoint. Coordinate marker and route links remain separate from keyword search. Do not claim that the launcher receives provider result lists, route geometry, traffic, ETA or maneuver events.
- Current GPS state comes from `ConnectivityRepository` / `ConnectivityState`. Keep `GpsFreshnessPolicy` semantics unchanged: dynamic speed/bearing freshness is 4 seconds and location-coordinate freshness is 15 seconds. The route may display the measured accuracy and a moving-direction arrow only when a fresh bearing and the established speed gate are available. Never show stale coordinates as current.
- `NavigationRepository` stores up to 16 local destinations in SharedPreferences and participates in the existing backup/restore payload. A destination may be pinned; at most four may be pinned at once. The additive `isPinned` field defaults to false when restoring older records. Keep rename/pin/delete mutations persisted and included in backup snapshots.
- Nearby-category labels remain localized; the underlying Persian terms remain the established category strings. One effective selected package is resolved identically by the selector and the launch path. Google Maps receives package-scoped `geo:lat,lon?q=...` with fresh GPS used only as a search bias. Neshan, Balad and the separately catalogued Balad Offline package use the guarded in-app Accessibility search bridge because no public keyword-search URI was verified. The bridge is available only when the existing Accessibility service is enabled and connected; it opens only the selected package, identifies a visible search field or button by resource ID or localized search markers, rejects ambiguous controls, and times out rather than tapping guessed coordinates. For nearby Neshan/Balad requests, the existing provider-specific coordinate link first centres the map on the fresh GPS fix when supported; the search text is then entered into the provider's own search UI. Other selected apps use a package-scoped `geo:` query only when that package resolves the handler. Never fall through to a different map app after an unsupported or failed search. A successful `startActivity()` proves only a handoff, and a successful `ACTION_SET_TEXT` proves only text entry, not provider result rendering or offline POI coverage.
- Regression owners: `NavigationThemeIntegrationTest`, `NavigationRepositoryTest` and `NavigationUiStringsTest`.

### Settings accordion behavior

- `SettingsScreen` has six categories; `SettingsSectionBlock` instances share a category-scoped `SettingsAccordionController`.
- An empty active section key means every accordion in that category is collapsed. Each category starts with an empty key; category selection alone must never open the first section.
- `expandedSectionsByCategory` retains the section the user explicitly opened while switching categories. Search-result navigation is the intentional exception: it sets the matching category and section key so the chosen result opens directly.
- Do not add `initiallyExpanded = true` to settings accordions. The three former overrides in Language, Navigation App and Odometer were removed so every settings section has the same closed-by-default behavior, including when composed without the page-level controller.
- Regression coverage is in `SettingsRedesignTest.settingsAccordionAndSearchNavigateToTheExactGroup`: it checks the first accordion in all six categories is collapsed on entry, returning to the first category remains collapsed, and manual toggle/search expansion still work.

### Settings confirmation actions

- Reset settings, clear trip history and clear archived alerts submit a typed `SettingsSystemConfirmation` request from `VehicleSystemSection` to the `SettingsScreen` root. One `SettingsSystemConfirmationDialog` is hosted outside the category-level `CockpitAnimatedContent`; never put its state back inside animated category content.
- Render the confirmation through `CockpitImeAwareDialog` / `CockpitModalOverlayHost` inside the Activity window, not Material3 `AlertDialog`'s separate Android window. Provide `LocalLayoutDirection` explicitly from `settings.language` inside the dialog content: Arabic/Persian = RTL, English = LTR. This prevents a platform-LTR first frame on an Arabic confirmation.
- Keep the filled Confirm and outlined Cancel controls in the shared `SettingsConfirmationActions` row with an explicit 12dp gap. Preserve reset-critical color, localized labels and original operation callbacks. Regression coverage asserts one active surface, the requested title, correct physical RTL button order from the first frame through 500ms, measured button gap and Cancel behavior.

The dashboard route is further divided in `DashboardScreen.kt`; it selects one of six dashboard layout presets and delegates the active home composition to `PremiumHomeDashboard`. The six presets are preferences, not six design themes.
### Speed tile and circular gauge layout

- `SpeedHomeTile` owns the speed card. `SEGMENTED`, `DIGITAL` and `MINIMALIST` keep the established `CockpitSectionHeader` → weighted `AdaptiveSpeedometer` → `GearSelectorStrip` Column.
- In both circular and non-circular home speed modes, only the home-tile `GearSelectorStrip` is visually lowered by 1dp inside its unchanged 32dp gearbox surface. The two local call sites enable `boldLabels = true`; the shared component default remains false for all other screens/callers.
- `CIRCULAR` alone uses a weighted measured layout: title and source badge are measured independently in opposing header positions, and the centre-lane width is based on the wider measured item plus a safe gap on both sides.
- In centre-lane mode, the circular gauge viewport begins at the **top of the header row** (inside the card's real content padding) and ends at the top of the fixed gearbox surface. The circle uses the empty middle between the two header items without using the card's outer padding.
- If the measured horizontal centre lane is too narrow, the circular gauge stacks below the complete header. Both modes use live card constraints; they do not assume the global alert banner is absent. A compact tile can reduce the fixed gearbox slot to preserve header-to-gear separation.
- Geometry checks measure the actual title, badge, circular dial canvas, content viewport and gearbox wrapper in RTL/LTR, across four profiles, with an alert-reduced viewport and narrow/short fixtures. Automated tests do not replace physical head-unit validation.
- `SpeedHomeTileLayoutTest` asserts the 1dp downward displacement using rounded density pixels and verifies that the row and every gear cell remain within the fixed surface; it also preserves equal cell widths, uniform gaps and selected/unavailable gear coverage.


## 5. Source tree by responsibility

### `app/src/main/java/com/example/`

- `MainActivity.kt` — Android activity lifecycle, Compose root shell, route composition, permission launchers, top-level layout and overlays.
- `CockpitViewModel.kt` — UI-facing state flows, route state, user commands, action-result coordination and typed transient feedback events.
- `QuickCockpitApplication.kt` — application scope and lazy dependency/repository construction.

| Package | Responsibility / representative files |
|---|---|
| `alerts/` | Live alert audio output/queue/engine and alert policy. |
| `data/` | Room database/entities, DataStore-backed settings and repositories for trips, maintenance, navigation, connectivity, weather, app catalogue, TPMS history, notifications and backups. |
| `data/backup/` | Backup archive codec, modules, scheduling, import, preview and restore coordination. |
| `ui/screens/BackupManagerDialog.kt` + `BackupFileBrowserDialog.kt` | One IME-aware backup/restore modal with internal manager, browser, preview and confirmation stages; browser content is not a second Android Dialog. |
| `media/` | Bluetooth A2DP acquisition/control, USB media, radio, phone integration, and media source coordination. |
| `ui/screens/AudioControlScreen.kt` | Scrollable audio controls embedded in `MediaHubScreen`; the title/back toolbar is a fixed sibling above the body. Presets gate the custom three-band EQ; cabin balance/fade reuses the local `SettingsSectionBlock` accordion. |
| `model/` | Shared state/data models and pure policies for vehicle, settings, media, navigation, trips, GPS freshness and audio. |
| `service/` | Android services/receivers, floating return button, accessibility bridge, USB eject guard and lights-exit reminder. |
| `ui/alerts/` | Conversion of active alert state into localized presentation. |
| `ui/feedback/` | Typed, transient success/error/warning/info messages for completed user operations; rendered by the root overlay. |
| `ui/touch/` | Touch acknowledgement policy, SoundPool controller, and interaction-source adapters used by Compose controls. |
| `ui/components/` | Shared Compose building blocks: top strip, navigation rail, surfaces, gauges, vehicle graphic/viewport, alert center and TPMS history. |
| `ui/screens/` | Route-level screens and dashboard compositions. |
| `ui/strings/` | Localized labels and string selection. |
| `ui/theme/` | Theme palettes, four design profiles, typography, numeral formatting and design tokens. |
| `vehicle/` | ZhongHong vehicle adapters, CAN decoder, polling, signal freshness/evaluation, simulation and vehicle-state coordination. |
| `vehicle/sprite/` | Sprite manifest/cache/canvas renderer and vehicle showcase state machine. |

### Assets and resources

- `app/src/main/assets/vehicle/quick_pack_3/` — current vehicle sprite pack. Do not remove or replace assets until all code and manifest references have been checked.
- `app/src/main/res/` — localized Android resources, fonts, launcher icons, raw audio and XML configuration.
- `docs/vehicle/` — vehicle-model integration and validation material.
- `public/aistudio/` — imported AI Studio briefs/specification files. Treat these as supporting history/reference; verify every instruction against current source and newer project decisions before applying it.

## 6. Important data and event flows

### Vehicle telemetry

```text
CanRepository + LogicRepository + McuRepository + SystemStateRepository
                         + SimulationVehicleProvider
                                  ↓
                         VehicleDataCoordinator
                                  ↓
                         VehicleState (StateFlow)
                                  ↓
                       CockpitViewModel / Compose
```

- `CanRepository` is the read-only ZhongHong CAN Binder adapter and supplies frame snapshots/timestamps.
- `CanSignalDecoder` owns byte/bit decoding; `VehicleStateEvaluator` owns freshness, corroboration and derived-state policies.
- `VehicleDataCoordinator` composes CAN, logic, MCU, system-state and permitted simulation inputs into `VehicleState`.
- Diagnostics exposes adapters, raw frames and logs for investigation.
- Signal values, raw polarities, frame IDs, timestamps, freshness limits and warning thresholds are behavior-critical. Verify current source and tests before changing them; do not alter the CAN parser or signal semantics during a visual task.

### Media and phone

`MediaSourceCoordinator` joins USB, Bluetooth and Radio repositories with the existing Logic/MCU/SystemState integrations. Phone integration and connection state have their own repository/policy paths. Existing factory-app launches, source-selection logic, command pacing, call safeguards and vehicle-motion gating must be traced before changes.

- `UsbMediaRepository` owns the ZhongHong USB AIDL transport and ContentProvider library. Serialize Binder command/read sequences and player snapshot queries. The browser selected folder filters visible rows only; the factory NEXT/PREV queue contains all audio files on its active disk, so each transport action sends one native step rather than repeatedly seeking inside the browser folder. Read the complete provider inventory instead of truncating it at 400 rows. Match the listener descriptor exactly (`IUsbMusicAidlListener`) and decode ID3 parcels as title, album, artist; use callback revisions so an in-flight multi-getter snapshot cannot overwrite a newer listener update or lifecycle reset. Resolve tapped rows by stable file path and verify each traversal step from live title/artist/album metadata because the AIDL interface has no direct play-by-path transaction or current-path getter. Provider row order is not proof of factory queue order; duplicate metadata remains ambiguous, so exact tapped-file selection remains best-effort pending a separate playback-owner decision.
- Factory Logic media-button codes are resolved by `LogicMediaButtonPolicy`: 87/88 = next/previous, 85/79 = toggle, and 126/127 = explicit play/pause. The target-unit Domain 2 capture records Radio steering as 113=NEXT and 114=PREVIOUS (event source 0); accept these two vendor codes only while the live Logic/optimistic source policy confirms Radio. Codes 89/90 (Android rewind/fast-forward) remain ignored. Resolve Logic media-button events from synchronous `LogicRepository.state.sourceId` rather than lagging combined `MediaState` or unverified callback extra. Do not add a second MCU Domain 4 transport execution path: the factory already performs the default key action. Guard active calls, retain Bluetooth's approved serial transport, and use serialized generic Android keys for non-Bluetooth sessions without triggering A2DP acquisition. Do not force a source switch during ordinary USB NEXT/PREV; only tapped-file selection uses its existing source-selection callback.

- Radio-only station behavior is owned by `RadioRepository`, `RadioSnapshotParser` and `RadioPresetNavigationPolicy`. Keep directional seek state separate from APS scan state; serialize radio tune/seek/scan commands, and only persist stations reported as legal by the MCU. Dashboard/Android media NEXT/PREVIOUS and steering-wheel NEXT/PREVIOUS use `RadioRepository.stepToSavedPreset()`. For steering keys, prefer the live `LogicRepository.state.sourceId` because the combined `MediaState` can lag a source callback; honor only a still-current optimistic source request, and use MediaState as a fallback only for NONE/UNKNOWN when the tuner is active. Never gate on `LogicMediaButtonEvent.sourceId` because it is copied from the vendor callback's unverified `extra`. A preset step reads fresh Domain 1 state, rejects overlapping tuner seek/APS activity and unavailable favorites storage, selects a valid station in the current FM/AM band, and only counts tuning as successful after a fresh exact band/frequency read-back (including an apparent no-op tune). Timeout loops use a monotonic clock; cancellation propagates. Steering NEXT/PREVIOUS performs one directional RF seek when no different saved station exists and never starts full-band APS; the existing Dashboard/Android previous-next caller opts into the legacy empty-list seek + APS population fallback. If Logic has switched to non-radio while combined MediaState still reports Radio, defer the original generic transport call briefly until the combined source catches up; never run that generic dispatch against a stale Radio snapshot. Keep every non-radio steering key on the original `nextCurrent()` / `prevCurrent()` path. Media Hub manual RF seek remains separate; USB and Bluetooth repositories, button mappings and serial paths remain unchanged.
- `McuRepository` receives the optional Domain 1 radio data-change callback and retains explicit readback polling as a fallback. This listener is radio-only; do not route or reinterpret Domain 2 Bluetooth/USB media-button events as part of radio changes. APS/left-seek callback behavior still requires physical head-unit validation.
- The Dashboard home MediaCard keeps a Phone Link source chip as a launch-only screen-mirroring action: it displays the localized phoneLinkLaunch string (Arabic: انعكاس الهاتف) and calls onLaunchPhoneLink, forwarded from MainActivity through DashboardScreen and PremiumHomeDashboard to MediaCard. The callback reuses CockpitViewModel.launchEasyConnected(7) / AppCatalogRepository.launchEasyConnected(7); do not send PHONE_LINK to onSelectSource when the user requests mirroring. The other four media source chips retain their source-selection callbacks.
- The home Dashboard `MediaCard` keeps its existing layout and callbacks, but its USB source chip is a local-player Play/Resume command routed through `MediaSourceCoordinator.selectUsbFromDashboard()`; it must not select factory Logic source 1. If a local source-15 player is already active, resume the same MediaPlayer without reopening the file; a suspended track resumes at its saved position. A new session starts the first track of the app-selected folder or All tracks.
- The selected USB folder is app-scoped in `MediaSourceCoordinator` / `MediaState.usbSelectedFolderPath`, not owned by the MediaHub Compose lifetime or `UsbMediaRepository`'s transient factory-list navigation session. Clearing the latter on page disposal must not erase the former. Explicit Play All clears the app selection; explicit Play Folder normalizes and publishes it.
- Local USB transport reads the current `MediaSourceIntentCounter` generation without incrementing it. A NEXT/PREV pressed while a USB acquisition is pending waits behind the transition gate instead of invalidating the acquisition; a genuinely newer source request still changes the generation and cancels stale transport work.
- Dashboard, MediaHub and local-owner steering NEXT/PREV use the same current filesystem index and `resolveUsbQueueScope` policy. An active track inside the selected folder steps within that folder; if the current track is outside a newly selected folder, Next starts at its first track and Previous at its last. With no folder selected, the scope is the complete mounted library. If a stored folder no longer exists on a replacement USB drive, reset the selection to All tracks.
- Both Dashboard and MediaHub Pause operations must capture `MediaPlayer.currentPosition` synchronously on its player thread before publishing the paused state; an older polling snapshot is not sufficient to guarantee resume at the exact pause point.
- The home Dashboard `MediaCard` has a USB-only presentation contract: never render the artist ID3 subtitle; show one localized playback-state row (live when mounted and playing, not-playing when mounted but stopped, unavailable when unmounted) immediately below the track title and across the full metadata-column width. This is presentation-only: preserve `UsbMediaRepository` metadata reads and transport behavior, all non-USB source presentation, and the standalone `MediaHubScreen` USB tab, which has its own UI.
- MediaHubScreen keeps an explicit user-selected source tab visible while a source handoff is pending. Reconcile the pending tab against both the raw Logic source ID and the resolved media owner; do not let a stale `MediaState.activeSource` observation bounce the page back to the previous source. A USB request is confirmed only by the local app-owned source-15 session (`usbLocalPlaybackActive`), never by source 1, which is only the temporary OEM USB bridge. Once the requested owner is confirmed, return to normal active-source following for external source changes.
- MediaHubScreen intentionally has no separate Phone Link / screen-sharing toolbar action. Its five source tabs (Radio, USB, Bluetooth, AUX and Video) use equal measured widths across the weighted tab viewport beside the Audio action. PHONE_LINK telemetry still maps to the Bluetooth tab; this does not add a sixth media tab or remove the phone-page launch shortcut.
- `MediaHubScreen.RadioTab` owns the radio presentation: its RTL right-hand tuner card contains frequency/tuning and one rounded, responsive two-row transport deck. Previous, play/pause and next stay together in the upper row; Save Current Station and APS Search occupy the lower row inside the same frame. The deck is a fixed sibling at the bottom of the tuner card; its left, right and bottom insets follow the card's uniform content inset. The frequency/metadata surface remains above it. Tuning controls occupy the weighted remaining region and use an internal vertical scroll only when the measured card cannot fit the full adjustment panel, so the two-row action deck stays pinned and reachable under the global alert. The second-stage compact mode is based on the tuner card's measured interior height below 280 dp even when the route is ultra-compact; preserve the ultra-compact 34 dp lower row and test its measured host-coordinate hit target (at least 29 dp), plus regular/compact action targets. Regression tests cover symmetric normal-state frame insets and a 240 dp alert-compressed viewport across all four themes; they assert that the action deck remains stationary while the tuning region scrolls. The left-hand card is reserved for saved stations. Station metadata comes from `RADIO_NAME` / `RADIO_TEXT`; show `signlevel` raw only when the key is present because its range/unit is not established; use a dash when absent. Keep this UI separate from radio command ownership and USB/Bluetooth tabs.

- `MainActivity.CockpitRoot` composes `PhoneScreen` with `phoneProbeSummary`, persisted favorites and ViewModel callbacks. `PhoneScreen` owns the dial pad and the Contacts / History / Favorites library.
- The phone header has one factory Bluetooth recovery shortcut, tagged `phone_bt_settings`, wired to `CockpitViewModel.openFactoryBtSettings()`. It stays enabled while disconnected so the user can reopen the factory Bluetooth surface and reconnect. Do not reintroduce the duplicate factory-dialer button on this header.
- The Phone Link action is `phone_link_button`, wired to `launchEasyConnected(7)`. Its `ScreenShare` glyph is a presentation cue; preserve the established EasyConnected launch path.
- When connected, the header groups the connection label, signal indicator, a thin separator, and battery indicator. Signal/battery values remain sourced from `PhoneProbeSummary`; the separator appears only when both readings exist.
- The factory phone application owns its foreground call UI. The launcher no longer renders a second active-call control bar or maintains a call-start timer solely for that bar. Keep the normal dial/advanced command callbacks, serial command pacing, call safeguards, and floating-return visibility policy unchanged.
- In contact rows, the contact name remains above the phone number. The number is right-aligned with `TextAlign.End`; the call hit area and separate favorite action remain in their established left-side positions in Arabic RTL. When testing icon/text descendants inside a clickable Compose parent, use the unmerged semantics tree for child-specific tags; the merged tree exposes the parent action instead.

#### Phone page layout and compact viewport

- The phone page starts with a dedicated status/shortcut card, followed by a responsive gap before the two weighted content panels. The toolbar-to-panels gap is 8/9/10 dp for alert-reduced/compact/regular phone viewports; the panels retain a separate horizontal gap.
- The dial options MoreVert menu is in the number-entry row, visually immediately to the left of Backspace/Delete in Arabic RTL. Its menu actions and callbacks are the existing ones; there is no extra options-only row above the number field.
- The Contacts/History/Favorites/Refresh action row stays in its ordinary library-card slot with an 8dp all-around inset beyond the card's measured content padding. Contacts and History share exactly one 56dp `OutlinedTextField`, composed once in the Phone root overlay. Its original library slot is only a measured, noninteractive anchor that reserves the same space; it is not a second field or clickable duplicate. The actual field sits over that anchor while collapsed and moves with a short position/width animation into a centred Phone-route panel when focused. The route-local scrim dims only the Phone viewport; the alert banner, top strip and navigation rail remain outside it. Continuously refresh root and anchor coordinates using `onGloballyPositioned` and convert the anchor into Phone-root local coordinates with `LayoutCoordinates.localPositionOf`, temporarily provide `LayoutDirection.Ltr` to the positioning Box so its `TopStart` is physically left, restore the captured Phone page direction inside the panel and TextField, then apply those physical root-local coordinates to both with `absoluteOffset` (not layout-direction-aware `offset`, which mirrors X in RTL); keep the measured anchor position and the receiving overlay in the Phone root's own coordinate space; use `LayoutCoordinates.localPositionOf` rather than mixing window/screen coordinates with parent-local offsets. The RTL placement origin is controlled by the overlay Box's `LayoutDirection`, not by the coordinate conversion. Do not cache one-time coordinates, reparent the focused field, or calculate its position from a guessed keyboard height. Keep the Material field at 56dp and explicitly use `onSurface` text color / content text direction so live input remains legible. Contacts and History retain independent `rememberSaveable` query values; Favorites has no search control.
- Keypad rows/columns and the Call/Redial controls use independent responsive gaps. Keep their original touch targets and callbacks; improve visual separation through spacing rather than shrinking the actions.
- The factory-app shortcut still uses the `phone_bt_settings` tag and `openFactoryBtSettings()` callback, but its glyph is `Icons.AutoMirrored.Filled.OpenInNew`, matching the external-open icon used elsewhere in the launcher. Phone Link remains the `ScreenShare` action using `launchEasyConnected(7)`. The refresh action uses `CockpitSecondaryButton` with the same profile-aware frame as the adjacent tabs while retaining its narrower 30/34 dp square target and original callback/gating.
- Alert-driven compression: the global alert banner remains between `TopStatusStrip` and the weighted page viewport and continues to consume real height. `CockpitPageViewport` applies the same measured-height geometry scale to Phone as to Dashboard and every other route: `(heightDp / 340).coerceIn(0.88, 1.0)`, with inverse `fontScale` compensation. There is no longer a Phone-only 0.94 floor.
- Dashboard's home grid calculates available height after gutters/gaps and allocates its rows with weights. Phone applies the same principle inside the measured dial card: `CockpitGlassCard` content padding is the sole symmetric top/bottom/side inset; the number field has responsive height; a separate 48 dp parent row reserves Call/Redial interaction targets while centering the theme-sized visuals; and the four keypad rows share the remaining height equally with weights. There is no fixed key-height floor or `SpaceBetween` distribution that can push controls past the card when the global alert banner is visible.
- The dial panel's `phone_dialpad_content` tag identifies its padded content bounds separately from the outer card frame; use `useUnmergedTree = true` when measuring it so Compose's merged semantics do not conflate content bounds and the parent card.
- The Phone and Navigation shells keep responsive root/page-shell/nav-rail metrics based on the pre-IME Activity height while their actual measured constraints remain reduced. The Activity root captures that baseline while the IME is hidden and resolves the effective Phone IME inset from the measured root-height delta when `adjustResize` contracts it, falling back to the reported inset when the root does not resize. The global alert banner is a page-shell sibling, not a window inset; it reduces only the Phone route viewport and must never be counted in the Activity IME baseline. Phone's `CockpitPageViewport` preserves its pre-IME responsive reference metrics while its real route constraints shrink. The toolbar and Contacts/History/Favorites/Refresh row remain in their normal positions. Phone search is now entirely route-owned: one editable TextField remains mounted under one stable Phone root hierarchy, and only its measured position/width and its decorative panel change. The scrim is clipped to the current Phone viewport, so it cannot cover the alert banner or navigation rail. The alert can independently compress the route; the root IME baseline and page-shell alert ownership are unchanged. Navigation retains its existing pre-IME route form metrics; other routes keep their current IME behavior.
- The moving Phone search editor has an opaque `surface` container and its floating panel uses `surfaceVariant` in all four themes. When the measured Phone route falls below 124dp, the panel header and vertical padding are omitted and its horizontal padding must also be zero: the panel bounds then coincide with the 56dp TextField, leaving no pale panel band outside the gold outline. In short and regular viewports, retain the panel's normal inset and header/close-control breathing room.
- `PhoneScreenImeViewportTest` exercises the single moving Contacts/History editor on API 25 and API 36. It asserts exactly one TextField exists before/during search, its Compose semantics node identity remains stable as it moves and the IME contracts the route, and exact mixed RTL/LTR input is still present while the keyboard is visible. It verifies the editor/panel remain inside the measured Phone viewport, the 56dp field remains full height, and the toolbar and all four library actions keep their bounds. Search-keyboard action returns the same editor to its anchor. In the alert+IME case, the banner shortens only the route, and the same route-owned field/panel remain inside the new route bounds; the Activity-level modal host is not used for Phone search. Viewport contraction is a test simulation, not physical OEM keyboard validation.
- `PhoneScreenThemeIntegrationTest.phoneLayoutKeepsIntentionalSpacingAndFitsWithAndWithoutGlobalAlertBanner` checks toolbar/card insets, panel alignment, number-row/menu RTL order, refresh frame geometry, the single search editor and its original anchor, placeholder containment, keypad and call-action spacing, content bottom inset, and control containment across all four design profiles, connected/disconnected phone states and banner-visible/hidden states. It opens the same field in each theme, verifies entry/clearing and closes back to its normal slot. This test does not claim physical head-unit validation.


### Floating return button and external-window recovery

- `FloatingReturnController` owns visibility policy. The overlay is suppressed while the launcher is foreground, in reverse, during a known active call, and during the reverse-exit grace interval. Preserve these safety conditions.
- `FloatingReturnForegroundArbiter` is the only writer of the policy's `launcherForeground` field. `MainActivity.onStart()` / `onResume()`, window-focus regain and direct touch/key input delivered to the Activity confirm foreground. `onPause()` and `onStop()` start the same single 600 ms background candidate; repeated candidates do not restart its deadline, and a resume or direct input cancels it. Accessibility `TYPE_WINDOW_STATE_CHANGED` package events never mutate foreground ownership because they identify a topmost window, not Activity lifecycle state.
- `CockpitViewModel` updates overlay enablement, focus, reverse and call state, but must not pass a raw Activity foreground flag through its general settings/connectivity/vehicle/media collector. Its `onUserInteraction()` path forwards direct Activity input as positive foreground evidence, including when the ViewModel's lifecycle mirror is already true but the controller was previously demoted. Keep foreground ownership in the arbiter so unrelated data-flow emissions cannot reassert stale lifecycle state.
- `FloatingReturnService` owns the native `WindowManager` view and the established gestures: a short tap performs Back, a long press returns to Quick Cockpit, and a drag moves the button without edge snapping. The chosen position is persisted separately in `FloatingReturnPositionStore`. The service applies stabilized policy changes immediately; do not add a second show debounce on top of the arbiter.
- A factory/system call window can interrupt the overlay input channel while the service and view remain alive. A visible/hidden transition alone is not always enough to restore touch input. When the controller changes from hidden to visible, the service cancels any interrupted gesture and reattaches the same view and layout parameters (`removeViewImmediate` then `addView`); a guarded update/add fallback handles vendor detach differences.
- `CockpitAccessibilityService` already observes `TYPE_WINDOW_STATE_CHANGED`. `FloatingReturnExternalWindowTracker` uses that signal without reading window content: it remembers only the previously active external package while another package covers it, ignores generic `android` / `com.android.systemui` packages as return targets, and clears the pending target when Quick Cockpit returns. On the return transition it sends a package-scoped recovery broadcast. This tracking is strictly for touch-window recovery and never sets launcher foreground. `FloatingReturnService` debounces the broadcast and refreshes the touch window only when the button remained visible; if the button was hidden, the controller's visibility transition owns the reattach.
- Recovery must not restart the service, recreate the button, alter its saved position, or run on every focus event. Keep it debounced and gate it with the current visibility policy so reverse/call suppression is not bypassed.
- `TYPE_PHONE` / `FLAG_LAYOUT_IN_SCREEN` drag coordinates use the physical display coordinate space on the legacy head unit. Use `Display.getRealSize` with resource-metrics fallback for both initial restoration and live drag calculations. Use zero artificial margin and clamp only enough to keep the entire button on-screen; do not add right-edge/vertical locks or snap-to-edge behavior.
- Idle transparency applies to the disk fill only (`alpha=92` at rest, `214` while touched). Keep the white arrow opaque, the dark outer contrast ring strong, and the cyan accent ring fully opaque so the control remains findable over video and varied backgrounds.
### Alerts and notification history

- `AlertEngine` owns the active vehicle-alert stream and audio lifecycle.
- `VehicleAlertCenterHost` presents the global banner from active vehicle alerts.
- `NotificationEventRepository` is a durable event inbox/history; it reconciles active and terminal events and exposes them to `NotificationCenterScreen`.
- Maintenance due reminders are produced by `MaintenanceRepository`, not by the live vehicle `AlertEngine`. They are written to the maintenance category in `notification_events` and separately posted to Android's notification manager.
- `NotificationCenterPolicy.attentionCount` is the top-bar bell's independent pending-attention count: every `ACTIVE` `VEHICLE` event remains counted until its producer resolves/cancels it, regardless of `isRead`; active `MAINTENANCE` and `SYSTEM` reminders count only while unread. Unknown future categories default to read-to-dismiss until their lifecycle is explicitly defined.
- `NotificationCenterPolicy.counts(...).unread` and the `UNREAD` filter remain strictly read-state based. Do not wire the bell back to the general unread count.
- `CockpitViewModel.openNotificationTarget` / `openExternalNotificationTarget` mark events read but do not finish them. Thus a read vehicle condition stays pending, while a read maintenance/system reminder leaves the badge but remains `ACTIVE` in the inbox until its normal completion path.
- Notification deep-link routing is resolved by `NotificationTargetNavigationPolicy`. The maintenance list's actual lazy-item order is header/status at index 0, the composite factory-reminders card at index 1, and user-maintenance rows beginning at index 2. A composite card counts as one lazy item regardless of how many reminders it renders internally.
- `LazyListNavigation.animateScrollToItemCenteredWhenPossible` first brings the owning card into view, then centres it only when the measured card fits the usable viewport and the list can scroll in the required direction. Oversized cards and targets at a content boundary remain naturally edge-aligned; nested fixed targets such as doors, seatbelt signals and individual TPMS wheels stay highlighted inside their owning card rather than becoming synthetic list rows.
- Keep the maintenance navigation effect keyed to the notification request, resolved target index and the narrow initial-data wait condition. Do not key it to entire maintenance/factory data lists: unrelated repository emissions must not restart a target scroll after navigation.
- Banner visibility, event read state, resolved/cancelled state, badge count, Android notifications and live audio are related but separate state machines.

### Transient operation feedback

- `CockpitViewModel` emits one typed `LauncherFeedbackEvent` at a time. Message keys resolve through `LauncherFeedbackText` for Arabic, English and Persian; event kind selects semantic status styling and a bounded display duration.
- `LauncherFeedbackHost` is composed in the root measured `Box`, outside the weighted page `Column`. It overlays briefly at the bottom and must not consume page height, alter `CockpitViewportMetrics`, or move the vehicle-alert banner.
- Success is emitted only after the owning repository/service confirms persistence or completion. Missing/no-op targets use an informational/warning result; exceptions are logged and surfaced as a safe localized message, never as raw stack/error text.
- The host keeps only the latest event (no stale message backlog), suppresses identical rapid repeats, uses a keyed dismissal so an old timer cannot clear a newer event, and preserves the outgoing content for its exit animation.
- This channel is not the live vehicle-alert channel: CAN/AlertEngine alerts, safety audio, persistent notification history, media transport/volume changes and unacknowledged MCU/Bluetooth commands are not duplicated as operation toasts.
- Backup creation/restore keeps its detailed progress and result in the backup dialog; do not add a competing transient success/failure message for the same operation.

### Launcher touch feedback

- `QuickCockpitApplication.touchFeedbackController` owns one application-scoped `CockpitTouchFeedbackController`; it loads a short 58ms generated PCM/WAV click into `SoundPool` and plays it with `USAGE_ASSISTANCE_SONIFICATION`.
- `CockpitRoot` provides `LocalTouchFeedbackController` and refreshes the controller's live policy from `LauncherSettings`, active alerts, reverse state, Bluetooth call phase and screensaver visibility.
- Foundation clickables/selectables use `touchFeedbackClickable` and `touchFeedbackSelectable`; Material 3 controls that accept an external interaction source use `rememberTouchFeedbackInteractionSource()` and retain their native pressed indication. Material Switch controls instead use `rememberTouchFeedbackCheckedChange`: the original checked-change callback runs first, then the optional click acknowledgement is scheduled, while the Switch keeps its native interaction/toggle path. `CockpitSwitchRow` retains a full-row click target in addition to the Switch's own thumb/track target; avoid replacing it with a label-only target. The tap+long-press app rows use `touchFeedbackCombinedClickable`, which emits sound only from the actual `onClick` / `onDoubleClick` callbacks. This distinction matters because Compose can also emit `PressInteraction.Release` after a long press; using the raw release signal there would make an options long-press sound like a tap. Cancelled presses, drags and scrolling remain silent.
- The regression test `SettingsRedesignTest.fixedWeatherCityPersistsCoordinatesAndDisablesVehicleGpsMode` targets the unmerged Switch node, scrolls that exact node into the visible viewport, asserts it is displayed, then injects pointer input and checks ViewModel state and the rendered checked state independently.
- The Android floating Back overlay plays the same acknowledgement only on its short Back tap. Its native View sound effect is disabled so `performClick()` does not add a second system click; accessibility click dispatch remains intact. The vehicle viewport's intentional tap uses the same controller; its horizontal drag/rotation remains silent.
- SoundPool construction, sample generation and loading are fail-safe: a missing/unavailable audio service is logged and touch sound becomes silent without preventing launcher startup or UI actions.
- `LauncherSettings.touchFeedbackEnabled` and `touchFeedbackVolumePercent` are persisted in DataStore and the fast cache. They are included automatically in generic settings backup export/restore. The existing appearance category exposes enable/disable, 5% volume steps and a sound-test button.
- The touch controller does not request audio focus, duck or change `STREAM_MUSIC`, `STREAM_NAVI` or alert stream volumes. It is independent of `ArabicAudioManager`, media transport, CAN and MCU commands. Touch audio is suppressed while reverse is selected, a Bluetooth call is active, the screensaver is visible, or `ArabicAudioManager` reports active priority alert/navigation speech. A persistent alert state alone does not mute clicks after its audio has ended.
- Continuous sliders, seek/tune controls, and drag/scroll gestures deliberately do not use the touch acknowledgement source. The top-bar factory-exit gesture plays only for its tap path, not the long-press path.

### Maintenance ledger — source of truth and lifecycle

- `maintenance_history` is the authoritative record of completed service operations. Each row belongs to one `maintenance_items` row and retains its own date, odometer, cost, workshop and work/parts notes.
- `maintenance_items.intervalKm`, `intervalDays`, `notificationsEnabled` and general `notes` are schedule/configuration fields. `lastServiceDateMs` and `lastServiceOdoKm` are a derived current snapshot of the newest history row (ordered by service date, then row ID); they are not directly editable through schedule settings.
- Creating or correcting a history row runs in a Room transaction and rebuilds the item snapshot from the newest remaining row. Backfilled older operations remain in history but do not roll back the current schedule or acknowledge a factory reminder.
- `MaintenanceSchedulePolicy` evaluates due status using only the configured fresh odometer source and/or a valid service date. A temporarily unavailable odometer must not be interpreted as a resolved reminder.
- `CockpitViewModel` re-evaluates reminders when the selected live odometer's integer kilometre changes, on an hourly calendar-time check, on resume, and after schedule/service/history mutations. `MaintenanceRepository` coalesces rapid evaluations and reconciles the Android notification payload without repeatedly alerting for every single kilometre.
- Factory maintenance values in `Settings.System` remain a separate external source, but now receive the same selected, freshness-checked odometer that the user-owned maintenance ledger uses.

### Fuel log classification, refill date and history display

- FuelLogTab captures the refill type and selected refill date when a new entry is created. The fullTank flag is false by default (partial refill); the “Full tank” checkbox sets it before the save callback is invoked.
- The refill date control defaults to the current local date and opens a compact spinner-style platform DatePickerDialog (calendar grid hidden) so it does not resize/reflow the compact page. Future dates are disabled. The selected date is stored in the existing FuelLogEntity.timestampMs field; the history row displays the date only because the form does not collect a refill time.
- CockpitViewModel.addFuelLog passes the chosen flag and timestamp to TripRepository.addFuelLog. The repository writes the supplied timestamp and leaves the legacy note column empty for new records; do not remove or rename the Room column because existing data/backups may contain notes.
- FuelLogEntryPolicy preserves the local time component while replacing the calendar date and validates a backdated odometer against the chronologically adjacent readings, rather than rejecting every reading lower than the newest log.
- FuelLogHistoryCard presents the stored state in two ways: an explicit localized status pill (fullLabel / partialLabel) and the passive FuelFillStatusIcon, whose tank fill level reflects the same fullTank value. The icon has no click action; deleting a row remains a separate explicit action.
- Do not reintroduce a history-row toggle for this status. A correction workflow, if required later, should be an explicit edit action with a clear resulting-state confirmation, not a status indicator that silently changes analytics input.
- FuelAnalyticsCalculator treats full-tank markers as meaningful boundaries: consecutive full entries define measured full-to-full intervals (including intervening refills), while uninterrupted partial-only runs can produce clearly estimated readings. Do not change these calculations when changing entry dates.
- TripMaintenanceThemeIntegrationTest.fuelEntrySavesBothClassificationsAndHistoryIconsRemainReadOnly exercises both entry-form choices, verifies that the current date control replaces the old note input, and confirms each history icon remains passive. Its deterministic screen fixture uses an in-memory callback; it is UI behavior coverage, not a Room persistence test.

### Persistence and backup

Room is created by `AppDatabase`; feature repositories own their queries and policies. Settings use `SettingsRepository` / DataStore. Backup code is isolated under `data/backup/` and is coordinated with maintenance/notification repositories. A screen should not bypass its owning repository with ad hoc persistence.

### Backup storage and platform paths

- `BackupRestoreCoordinator` is the single archive/restore boundary. URI-based SAF and direct-file overloads both use the same `BackupArchiveCodec`, `LegacyBackupImporter`, module validation, restore journal, safety snapshot and rollback sequence; do not duplicate archive parsing or module application in UI code.
- `BackupStorageRepository` is exclusively for backup/restore file navigation. It must remain independent from `UsbMediaRepository`; the latter's `/storage/udisk1` and `/storage/udisk2` paths are not permission to change or reuse its media lifecycle.
- API 23–28 use the backup-only file browser and direct `File` access after mode-specific runtime permissions. Restore needs read access; creating a file or choosing an automatic destination needs read access plus a successful temporary write/fsync/read/delete probe. A `canWrite()` result alone is not proof.
- API 29+ keep the SAF `OpenDocument`, `CreateDocument` and `OpenDocumentTree` flows. The app targets API 36; never use legacy direct shared-storage paths or request `MANAGE_EXTERNAL_STORAGE` as a workaround for scoped storage.
- The direct browser recognizes only internal shared storage, verified mounted `/storage/udisk1` / `/storage/udisk2` volumes, and a clearly labelled app-private fallback. A USB root must be confirmed as mounted, then re-resolved by its stable root ID. Persist root ID + relative folder path, never an absolute path; a disconnected selected volume is unavailable and must never silently redirect to internal storage.
- Directory traversal is constrained by canonical-path containment; symbolic links are excluded from the listing; hidden/system directories are suppressed. Restore selection is limited to `.qcbak`, `.zip` and legacy `.json` files, then passed through the existing importer and validation. Manual exports do not overwrite existing files. Automatic retention may prune only `QuickCockpit-Auto-Backup-*.qcbak` and matching pending files.
- Files in `filesDir/backup_browser` are app-private, not ordinary user-visible shared files, and may be deleted on uninstall. The browser must disclose this before the user saves there.
- `BackupSettingsStore` continues to recognize existing `destination_tree_uri` SAF settings and additionally stores direct destinations as stable root/path identities. `BackupAutoJobService` must resolve the stored destination at execution time and retry on missing/unwritable media.

## Text input, dialogs and software-keyboard resizing

- In normal launcher use, MainActivity.CockpitRoot mounts CockpitModalOverlayHost inside the Activity window. CockpitImeAwareDialog registers its content with that host, so data-entry forms avoid a separate Android dialog-window focus transfer. The component retains a standalone Dialog fallback for isolated composition/tests.
- The Activity window uses its existing adjustResize policy; the modal host measures inside WindowInsets.safeDrawing, including the IME inset. Do not add a second page-wide imePadding() to screens under this policy.
- The standalone fallback in ui/components/CockpitImeAwareDialog.kt sets DialogProperties(decorFitsSystemWindows = false) and explicitly uses SOFT_INPUT_ADJUST_RESIZE through Android R/API 30 and SOFT_INPUT_ADJUST_NOTHING on Android S/API 31 and above. Its inset handling is separate from the normal Activity-hosted path.
- Navigation saved-place create/rename keeps its editable draft state inside the `CockpitImeAwareDialog` content hosted by the Activity-root overlay. Do not send every `onValueChange` character back into `NavigationScreen`: the overlay field and route owner are in separate composition scopes, so a route-state round trip on each composing/committed IME update is unnecessary and can destabilize third-party keyboard input. Pass the trimmed draft to the save/rename callback only when the user confirms; clear a visible validation error locally with at most one route update.
- `CockpitImeAwareDialog` retains its original two-argument call shape. A named `useHostOverlay = false` overload is reserved for a modal that must appear above another Android Dialog window; do not change the default host-overlay route for ordinary in-launcher forms.
- BackupManagerDialog owns one CockpitImeAwareDialog using the default CockpitModalOverlayHost path. Its browserMode switches between manager and BackupFileBrowserContent inside the same modal; do not stack a second Android Dialog or open a nested restore-confirmation AlertDialog.
- API 23–28 direct-file browsing is an internal stage of that modal. API 29+ retain the existing SAF document-picker flows. BackupRestoreCoordinator remains the sole archive/preview/restore boundary for both URI and File inputs.
- In the browser, keep roots, breadcrumb, warnings and entries in one weighted LazyColumn. Keep the filename or new-folder editor, typed operation/result panel and action footer outside that list. Show only the relevant editor at a time so keyboard entry does not compete with multiple fields. Preserve the same input parent chain while the IME changes the measured viewport.
- In the manager stage, keep its header, operation/result panel and footer fixed around the weighted scroll region. Restore preview and the explicit restore confirmation remain internal content states inside the same modal. Do not duplicate progress/results in LauncherFeedbackHost.
- New folders are single path segments (maximum 64 characters); reject hidden/dot/traversal/separator/control-character/trailing-dot-or-space names. Resolve the parent under the selected stable storage root, verify canonical containment and write access, then verify the created directory; safely remove it if verification fails.
- The compact geometry target is 952×600 px / approximately 634×400 dp. The dialog bounds itself from the measured available height (maximum 366 dp), while the browser list takes the remaining height; do not replace measured constraints with a screen-size constant or remove/recreate the focused text field.
- **Critical focus invariant:** every focused text field must retain the same Compose parent chain when the live available height changes. A maxHeight / compact-IME threshold may adjust dimensions, spacing and typography only; it must not switch between compact/regular branches that remove and recreate or reparent focused fields.
- The affected modal forms use one stable scrollable Column containing their title, fields and action row. MaintenanceFormDialog is shared by maintenance-schedule editing, custom maintenance-item creation, and service-record add/edit. PhoneScreen applies the same stable-tree rule to favorite add/edit. NavigationScreen's saved-place editor additionally owns its draft inside the hosted modal so per-keystroke input does not recompose the route owner.
- Fuel entry remains inline in FuelLogTab with its existing scrollable form region. Phone Contacts/History uses its single route-owned moving TextField; navigation search, Settings search and App Drawer search retain their existing inline paths. Do not migrate unrelated search fields into dialogs as an IME workaround.
- **Input digit normalization:** every editable Compose text field that participates in app input uses `NumeralFormatter.normalizedInputCallback` at its `onValueChange` boundary. It converts Arabic-Indic digits (U+0660–U+0669) and Persian digits (U+06F0–U+06F9) to ASCII before existing field filters, validation, or state updates. It also maps the Arabic decimal separator (U+066B) to `.`, removes the Arabic thousands separator (U+066C), and normalizes the Unicode minus sign (U+2212).
- The wrapper is applied to inline fuel fields through `CompactFuelField`, maintenance schedule/service/custom-item fields, navigation saved-place and destination-search fields, phone favorite entry, Settings search, and App Drawer search. Existing per-field character limits and filters remain in place and run after normalization. Phone's route-owned Contacts/History search preserves the exact query string instead of rewriting characters during IME composition.
- Keep input normalization separate from output presentation: `NumeralFormatter.formatDigits` continues to choose the displayed numeral style for gauges and read-only values. Do not alter live CAN/vehicle values or display formatting when changing user-input handling.
- `NumeralFormatterInputTest`, `TripMaintenanceThemeIntegrationTest` and `MaintenanceScreenLayoutTest` cover localized digit normalization and fuel-entry classification propagation (including passive full/partial history icons), plus representative maintenance, phone and navigation fields. The full/partial screen fixture is deterministic and callback-backed; use a separate DAO/repository test when Room persistence itself is the subject.
- MaintenanceScreenLayoutTest adds touch/focus regression coverage for the phone-favorite, navigation-save-place and maintenance-service modal forms. NavigationPlaceNameImeInputTest verifies exact sequential Arabic, Persian and English text through the root modal host, confirms keystrokes do not recompose the route owner before and after the viewport resize (using a fresh composition baseline after geometry changes), contracts the measured Activity content viewport to 220dp while retaining the initially measured pre-IME route metrics, and checks that an error-state parent recomposition does not discard the editor draft before a successful retry. These Compose/Robolectric checks run on API 25 and API 36; `performTextInput()` does not emulate a physical OEM keyboard's composing `InputConnection` sequence, so head-unit keyboard behavior must still be checked separately. The standalone fallback's soft-input window policy is tested separately.


## Master-volume synchronization (shared Android/MCU path)

- The audio control centre calls `CockpitViewModel.setMcuSoundKey`; only `SYS_VOL` is routed through `audio/MasterVolumeCoordinator`. Other MCU sound keys retain the existing `McuRepository.writeConfirmedSoundKey` path.
- The physical factory steering-wheel volume path reads Android `AudioManager.STREAM_MUSIC`; keep that as the first value changed by the launcher. The app manifest must request `android.permission.MODIFY_AUDIO_SETTINGS` so the stream write is authorized.
- After setting `STREAM_MUSIC`, verify its read-back before touching MCU `SYS_VOL`. If the factory `MainLogic.VolumeReceiver` has already mirrored the exact target, no extra MCU write is needed. Otherwise use the existing allow-listed `McuRepository.writeConfirmedSoundKey("SYS_VOL", target)` transaction, including its MCU read-back confirmation. Both operations use the same target; do not depend exclusively on an OEM broadcast being delivered.
- A direct MCU write is safe only after `STREAM_MUSIC` has been changed and verified (or when the stream already equals the target). Never write MCU first or use an MCU-only fallback after a refused stream change; that would leave the next steering-wheel press using a stale Android baseline.
- If MCU confirmation fails after the stream changed, read the live MCU value and best-effort restore `STREAM_MUSIC` to that value; use the pre-operation stream value if MCU read-back is unavailable. Do not leave the two sources intentionally divergent.
- `SystemStateRepository.state.volume` remains only a debounced refresh trigger after external factory volume events. The broker value is not copied as authoritative audio state.
- After `McuRepository.restoreInitialAudioSettings()` confirms its snapshot, `CockpitViewModel.restoreMcuAudio()` aligns `STREAM_MUSIC` with restored `SYS_VOL`, ensures the MCU value remains confirmed, then re-applies saved `SYS_MUTE` because the factory receiver may clear mute on a master-stream change.
- Keep Bluetooth call stream / `SYS_BTVOL`, navigation audio stream / `SYS_GPSVOL`, Bluetooth serial commands, USB media, source coordination, Logic media keys, radio, CAN and physical steering-wheel key handling separate and unchanged.
- Regression coverage lives in `audio/MasterVolumeCoordinatorTest.kt` and `audio/MasterVolumeAndroidStreamTest.kt`. Tests cover the absent-OEM-mirror path, already-mirrored path, stream permission, Android stream read-back, failed MCU confirmation and rollback, no-op reconciliation, broker refresh, restore synchronization and the native 0–30 scale. Robolectric cannot emulate the closed-source factory receiver; the physical head unit remains the final integration check.

### Loudness bass attenuation control

- MCU Domain 2 exposes `SYS_LOUD` as a confirmed Boolean switch; the currently used MCU contract does not expose a separate numeric Loudness-strength field. Do not invent or send an undocumented MCU key.
- The Music page displays a 0..7 bass-reduction slider only while `SYS_LOUD` is active. The reduction is implemented through the already-confirmed Domain 2 `bass` EQ value, not through a claimed native Loudness DSP strength control.
- `LauncherSettings.loudnessBassBase` stores the logical EQ bass target separately from the value temporarily written to the MCU. `loudnessBassReduction` is persisted in DataStore and the fast cache; both are included in settings backups, with old complete backups treating them as optional.
- `AudioControlPolicy.effectiveBassForLoudness` computes effective bass from the logical target each time, so reduction is not accumulated across slider moves or EQ preset changes. `resolveLogicalBassTarget` reuses a stored target only while the live MCU bass matches its expected compensated value; otherwise it adopts the latest MCU read as the new base to respect factory EQ changes. Keep built-in preset selection and custom EQ semantics based on the logical target, not the attenuated MCU read-back.
- `McuRepository.setLoudnessEnabled` serializes and confirms the two-part transition: attenuate bass before enabling Loudness; disable Loudness before restoring logical bass. On a failed second operation, roll back the first. ViewModel audio commands use a separate command mutex to serialize the preference/hardware halves of the operation.
- Changing the reduction while Loudness is enabled writes only the effective `bass` key using the existing read-back/rollback transaction. Turning Loudness off restores the logical base. Restoring factory audio resets the reduction to zero and records the restored bass as the new base.
- The slider is a compensating EQ adjustment, not proof of a separate hardware Loudness-strength control. Actual audible calibration requires the physical head unit and speakers; automated policy tests do not establish subjective sound quality.

## 7. UI design and responsive system

- The code exposes exactly four cockpit design profiles: Midnight Luxury, Obsidian Sport, Champagne Titanium and Daylight Silver.
- Day/night polarity is separate from the selected design profile.
- Six dashboard layout presets are separate from those four themes.
- `QuickCockpitTheme` provides the design-token composition locals; shared surfaces and gauges consume those tokens.
- `CockpitViewportMetrics` / `LocalCockpitMetrics` provide responsive sizing from the measured viewport. Use the canonical measured page height; avoid a second independent measurement that classifies the same area differently.
- Arabic RTL, numeral formatting, text scaling and compact sizing are part of the layout contract.

The four-theme design language is documented in [COCKPIT_DESIGN_SYSTEM.md](COCKPIT_DESIGN_SYSTEM.md). Home-grid structure and its six preset arrangements are documented in [HOME_DASHBOARD_THEME_COMPOSITIONS.md](HOME_DASHBOARD_THEME_COMPOSITIONS.md). The final hardware checklist is in [FOUR_THEME_FINAL_VALIDATION.md](FOUR_THEME_FINAL_VALIDATION.md).

## 8. Tests, build and CI

- Main JVM/unit/Robolectric tests live in `app/src/test/java/`.
- Android instrumentation tests live in `app/src/androidTest/java/`.
- Run the normal JVM suite with `./gradlew :app:testDebugUnitTest`.
- Run static analysis with `./gradlew :app:lintDebug`.
- Build the debug APK with `./gradlew :app:assembleDebug`.
- BackupDialogWorkflowTest exercises the single-modal direct-save lifecycle at API 36 with a land-hdpi-952x600 Compose/Robolectric viewport; BackupStorageRepositoryTest runs on API 25 and covers safe child-folder creation and rejected duplicate/traversal/unsafe names. These validate software/UI behavior, not physical USB/keyboard interaction on the head unit.
- PR #185 (010a7faaf49cc858f447a2578d8065af5ea8d117) passed 458 unit/Robolectric tests (0 failures/errors), Android Lint, Debug APK assembly, APK verification and artifact upload in Build Android APK run #1138, then squash-merged as ecc13872106b98d16f554e3de85d5016cd25291a.
- `.github/workflows/build-apk.yml` is the normal validation gate for application/build changes: tests, lint, Debug APK, APK verification and artifact upload. Its `push` and `pull_request` triggers ignore docs-only, CI-workflow-only and root README-only changes; any mixed change containing a non-ignored path still runs the full gate.
- The settings-revision and sprite-cache diagnostic workflows are manual/targeted investigations, not substitutes for the normal PR gate.
- See [CI_AND_MERGE_POLICY.md](CI_AND_MERGE_POLICY.md) for the existing CI/merge policy.

## 9. Documentation map and authority

| Document | Use it for |
|---|---|
| `README.md` | Product overview and entry links. |
| `PROJECT_STATUS.md` | Cumulative feature/status record; some entries are phase history, not proof of current runtime behavior. |
| `docs/PROJECT_MAP.md` | Architecture, package ownership and cross-feature flow orientation. |
| `docs/WORKING_RULES.md` | Maintainer agreement, fixed constraints and change workflow. |
| `docs/CHANGE_RECORD_TEMPLATE.md` | Required after-task record for each substantive implementation task. |
| `docs/LESSONS_LEARNED.md` | Verified root causes and implementation patterns to avoid recurring defects. |
| `docs/changes/` | Dated records of substantive implementation tasks and their actual validation/delivery evidence. |
| `docs/CI_AND_MERGE_POLICY.md` | Build, test, CI and merge requirements. |
| `docs/COCKPIT_DESIGN_SYSTEM.md` | Four themes and shared visual tokens. |
| `docs/HOME_DASHBOARD_THEME_COMPOSITIONS.md` | Six dashboard layouts, theme-specific arrangement and combined navigation/trip tile. |
| `docs/FOUR_THEME_FINAL_VALIDATION.md` | Automated coverage and pending physical-device checklist. |

**Authority when sources disagree:** current code and its callers/tests; current Gradle/manifest/workflow configuration for build behavior; explicitly verified hardware facts and current user-approved constraints; then project documentation. Older AI Studio briefs and historical phase notes never override current source or newer approved decisions.


### Bluetooth playback-state ownership and observation

- `BluetoothRepository` is the single owner of Bluetooth playback observation and transport-command state. `MediaSourceCoordinator` maps its resolved `BtState.isPlaying` to `MediaState.isPlaying` only while Logic source resolves to `BLUETOOTH_MUSIC`.
- Playback observation is read-only and layered: (1) the already-published `com.zhonghong.bluetooth` `MediaSession`, when the OEM app exposes one and the Notification Listener is enabled; (2) existing verified vendor playback broadcasts with their known Boolean extras; (3) a visibly assumed `AudioManager.isMusicActive` fallback, sampled only while Logic source is 3/4099, Bluetooth is connected, and no Bluetooth call is active. The fallback requires three consecutive matching 750ms samples and cannot override the latest explicit MediaSession/vendor observation until it is 4.5 seconds old.
- `CockpitNotificationListenerService` publishes connection changes to repository observers so the media-session listener is attached/detached with permission-service lifecycle. `BluetoothRepository` owns the `MediaSessionManager.OnActiveSessionsChangedListener`, selected factory `MediaController.Callback`, metadata updates, and teardown on session/service/repository lifecycle changes.
- `AudioManager.isMusicActive` is global, not intrinsically Bluetooth-specific. Its result is retained as an assumed observation (BT playback assumed), not as factory-confirmed playback; it is not sampled for USB, Radio, phone calls or other Logic sources. If neither the OEM session nor a stable fallback can identify playback, state remains unknown rather than being fabricated.
- Do not use MediaSession transport controls for Bluetooth. Existing music commands continue through the established `/dev/goc_serial` `AT#` allowlist; phone commands, A2DP acquisition, CAN/vehicle telemetry, and Radio/USB ownership remain separate.
- When Logic already confirms focused Bluetooth source 3 and there is no app-owned local-USB lease, a Bluetooth transport button dispatches only its single allow-listed serial command; it must not rerun the general source-selection preamble. That preamble's temporary `AUDIOFOCUS_GAIN` request/abandon can make the factory Bluetooth player pause and resume. Do not classify `AudioManager.isMusicActive` as competing playback when the destination Bluetooth route is already source 3 or 4099. Source 4099 still uses the existing A2DP focus-recovery path; explicit Bluetooth source selection still keeps its idempotent PLAY behavior.
- Regression owners: `BluetoothPlaybackStatePolicyTest` covers session-state mapping, malformed/explicit-false vendor extras, fallback hysteresis, source scoping and authoritative-signal freshness; `BluetoothTransportSourcePolicyTest` covers redundant source-selection and audio-focus suppression. `MediaCardUsbHomePresentationTest` covers the user-visible assumed-paused label. Physical factory Bluetooth behavior still requires head-unit verification.


## 2026-12-27 — USB factory playlist reconstruction and disk identity

- The target unit's observed physical USB mount is /storage/udisk2; keep it first among known mount candidates, but do not equate mount-list order with the factory player's active queue disk. /storage/udisk1 remains a secondary candidate.
- ZhongHong's com.zhonghong.media/id3 table exposes per-file uuid. The factory scanner assigns this from StorageVolume.getUuid(); when that UUID is empty, it uses devicePath.replace('/', '_') + FFFF-FFFF. Map each provider row's UUID to its mounted root and use playback metadata to resolve the active disk only when candidate rows agree on one root. With one mounted USB root, that root is the only eligible disk; with multiple roots and conflicting/ambiguous metadata, keep the active disk unknown.
- Reproduce the active PersiaAbsFileComparator, not a generic locale collation: [ء-ی] detection on the full path; Persian paths first; both non-Persian files compare case-sensitive name; both Persian paths compare the 40-entry rank key which omits unmapped characters. The factory uses stable Collections.sort. The source audio table's _id is its integer primary key and represents insertion order; sort by _id before the stable comparator to preserve tie order as closely as the exported provider allows.
- Keep browse inventory and factory queue separate. The factory queue includes only audio files on one selected disk, independent of the currently browsed folder. Keep full path identity; never use UI row indexes from a prior provider snapshot.
- UsbMusicBinder exposes only title/album/artist/play state and transport calls. Its internal onPlayPath and onPlayMode callbacks do not forward path/mode to the external listener. The current mode is persisted in the factory app's private record_play_info preferences; a normal launcher process cannot treat that private value as readable.
- PlayListHelper chooses a new random index for every manual NEXT/PREV in MODE_RANDOM; in LOOP, SINGLE and ORDER it cycles through the queue for manual NEXT/PREV. Because the AIDL does not expose the current mode, reject selecting a different tapped track before switching sources or issuing transport commands. Keep ordinary NEXT/PREV controls unchanged.
- A factory-comparator tie may occur for different paths because its Persian key deliberately ignores unmapped characters. Keep a deterministic stable source order and document that exact provider ordering is not contractually guaranteed because the factory ContentProvider ignores sortOrder.
- Regression guards: comparator rank/branch tests, udisk2 and path-boundary tests, ID3 UUID conflict tests, multi-disk ambiguity tests, selection-plan tests for LOOP/SINGLE/ORDER versus RANDOM/UNKNOWN, and a coordinator preflight test/review proving a rejected tap cannot pause/switch another source.
- UsbMediaRepository accepts injectable mount roots for isolated tests; production defaults remain /storage/udisk2 first and /storage/udisk1 second. Its integration fixture uses a temporary udisk2 root to prove that a valid mounted single-disk queue still rejects a different-track tap with UNKNOWN play mode before source/transport side effects. The USB browser explains this limitation on a non-current row tap and only dispatches the confirmed current row.
- CI and emulator tests do not prove actual StorageVolume UUID values, ID3 UUID population, or factory playback mode on the head unit. Those remain physical-device observations.


## Local USB library and player architecture (2026-12-27)

- UsbLocalLibraryRepository scans the canonical mounted USB roots independently of ZhongHong's audio ContentProvider. It handles multiple roots, recursive folders, duplicate filenames on different drives, symlink/path-boundary safety and cancellation when a mount changes. It uses the OEM provider only to enrich matching files with title/artist/album/UUID.
- UsbLocalPlaybackController owns a separate Android MediaPlayer on a dedicated HandlerThread, an independent visible-folder queue, progress state and source-15 ownership checks. The controller remains application-scoped when the Media Hub page is left.
- The Dashboard MediaCard USB source chip uses the same app-owned source-15 MediaPlayer as the MediaHub USB tab. Treat the chip as Play/Resume, not the OEM factory USB source-1 selector; preserve the same paused track and position when the user returns to USB from either page.
- Store the selected folder in the application-scoped coordinator and publish it through MediaState. The MediaHub's disposal may clear its transient OEM playlist-navigation job, but must not clear the user's folder selection. Play All explicitly clears the scope; Play Folder updates it.
- Route local USB Next/Previous from MediaCard, MediaHub and Logic steering events through the same fresh-library folder resolver. The active song may remain the same when the filter changes, but the next directional action must enter the selected scope at its first/last track. Empty/stale folder selections normalize to All tracks.
- Capture currentPosition on the MediaPlayer handler thread when pausing from either screen; don't depend on the periodic progress monitor to persist the pause point.
- A confirmed source change suspends, rather than deletes, the local queue: capture the live position and play intent, release MediaPlayer/file descriptors and Android focus, and retain the selected track, queue, index and progress in the application-scoped state. Returning to USB revalidates the mounted file, reacquires source 15 and seeks a newly prepared player to the saved position. On a first page entry with no prior local session, start the first track of the selected folder, or the first track of the complete mounted library when no folder is selected. An existing suspended session always takes priority over starting a new queue.
- UsbPlaybackForegroundService keeps the launcher process in a media-playback foreground state for the app-owned player. It is private and does not bind to or control factory services.
- MediaSourceCoordinator maps local track metadata and progress into MediaState only while the controller's verified ownership flag is true. Local owner callbacks receive Logic media buttons 85/79, 87/88, 126 and 127. Factory source-1 navigation is preserved when the local owner is false.
- On a Bluetooth-to-local-USB handoff, first require a fresh authoritative post-PAUSE stop observation. If the OEM Bluetooth stack does not publish one, use the established Logic source 1 as a bridge only after source-ID read-back, explicit loss of focus by the prior Bluetooth source, source-1 focus confirmation and a stable factory USB stopped read-back; only then reserve source 15. If source-15 rollback restores source 1 after a failed takeover, re-confirm factory USB PAUSE. Do not treat serial-write acceptance or assumed Bluetooth playback state as stop proof.
- The local file index is exposed through MediaState.usbLocalTracks and rendered in the existing two-panel USB page. CockpitPageViewport geometry shrinks under the global vehicle-alert banner; the USB panels apply tighter spacing/artwork when the resulting height becomes ultra-compact.
- The independent scan does not prove target USB mount paths, media formats, OEM pause behavior or exclusive Logic focus on every head-unit build. Physical head-unit verification remains a separate acceptance gate.


- The local USB queue mode is application-owned: Order stops after the final file, Repeat All wraps, Repeat One replays the current file on completion, and Shuffle chooses a different index than the current one.
- Seeking is a local-player-only operation. The UI previews the target during dragging and commits once at gesture completion after controller ownership/duration validation.


### USB player and insertion recovery (2026-12-28)

- Factory USB auto-start is independent of launcher foreground recovery. The insertion guard keeps MainActivity on the Media/USB tab and suppresses OEM AIDL playback only while the insertion-return window remains active. The first PAUSE is immediate, followed by restart-aware AIDL confirmation and recurring checks until the window expires. Intentional external launches cancel suppression; the explicit factory USB shortcut clears the pause override before opening the OEM app.
- The local USB file index is authoritative. Folder options include ancestor directories, folder queues include descendants, and Play All / Play Folder await a fresh local index. The USB page transport targets only the local player and remains disabled outside a verified local session.
- The local queue is exposed in a compact pop-up for preview and selection. Player intent survives preparation/focus changes, undecodable files are skipped with a bounded traversal, and already-owned local sessions avoid repeating the full factory pause wait for each track.


## Media source transition details — final review 2026-12-28

- `MediaSourceIntentCounter` invalidates stale USB scans when a newer source/playback action arrives.
- All Bluetooth music actions (including mute and route tests) are coordinator-owned and serialized before A2DP/serial work.
- Local USB source-15 acquisition first waits for an authoritative Bluetooth STOPPED observation after PAUSE. If that telemetry is missing, a tightly scoped fallback can bridge through Logic source 1 only after source-1 focus and factory USB stopped-state read-backs are both confirmed; source 15 is never taken on the basis of a serial acknowledgement or assumed state.
- Selecting Bluetooth from the Media Hub waits for the startup serial-control probe (bounded) and then sends the idempotent OEM PLAY command (AT#MS) after the A2DP source handshake when the verified serial-control capability is available; it must not use TOGGLE_PLAY_PAUSE for automatic page-entry playback.
- Factory USB and Radio source transitions require fresh stable playback readback; transition pause does not overwrite explicit user-pause intent.
- `MediaSourceCoordinator.stopAndAwait()` releases local MediaPlayer/source/focus before OEM USB listener unregistration and service unbind.

- `pauseFactoryWhileLocalSourceSelected` always issues the OEM USB PAUSE and waits for a continuous false `isPlaying` window, even if the first sample is false; delayed factory focus-resume callbacks are a known source of overlap. During orderly teardown, local MediaPlayer/FD is stopped first, Android focus is held through verified factory pause and Logic cleanup, then Android focus is abandoned. Active source-15 release is refused if Android focus was already lost; inactive source-15 cleanup requires a freshly rechecked concrete destination/focus both before and after release.

  Preserve normal factory Radio/USB/Bluetooth route semantics: ordinary source selection waits for the established Logic source-ID acknowledgement and must not acquire a new global focus/reverse gate. The stronger source-scoped focus confirmation and fail-closed unknown-reverse check are scoped to the isolated local source-15 lease/handoff; the handoff finalizer still verifies destination focus before removing that lease.
