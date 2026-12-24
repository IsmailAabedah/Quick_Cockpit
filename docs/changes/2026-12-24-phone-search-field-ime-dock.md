# Change Record — 2026-12-24: Dock Phone search above the keyboard while keeping tab actions fixed

## Request

Keep the Contacts / History / Favorites / Refresh actions away from the library card's border in normal use. When the software keyboard opens, keep those four actions in their existing positions and move only the search field so its complete frame remains above the keyboard.

## Confirmed cause

- The last Phone IME fix used the actual reduced route height for responsive breakpoints. Below 220dp, `ultraCompactViewport` collapsed the toolbar height and dial-pad width and removed the toolbar-to-panels gap. That moved the library and all four tab actions upward with the search field.
- The search field was a normal child immediately after the tab row in a `Column`; it could not independently follow the bottom of the resized library viewport.
- The tab row used the library card's compact content padding without its own inset. In the actual head-unit viewport this left the tab controls visually too close to the card border.

## Implementation

- Keep the Activity's existing `adjustResize` behavior and measured root-height IME fallback. Pass the effective IME inset to Phone's `CockpitPageViewport` with `preserveLayoutMetricsDuringIme=true`: responsive metrics stay at the pre-IME reference, while the actual measured route bounds remain reduced.
- Pass the resolved IME-visible state into `PhoneScreen`. Do not use the toolbar-free ultra-compact breakpoint as the keyboard response. The toolbar, dial-pad column, library panel and tab action row keep their reference positions and dimensions.
- Give the Contacts/History/Favorites/Refresh row a 4dp inset on all four sides in addition to the library card's own content padding.
- Move the library's tabs, results and search field under one stable `BoxWithConstraints` parent. With the keyboard hidden, the 56dp search frame remains below the tab row. With the keyboard visible, the results viewport yields the middle area and the same search-frame/editor subtree aligns to the bottom of the resized library content with a 4dp gap above the keyboard. The TextField is not re-created, re-parented, offset from cached coordinates or moved to another window.
- Preserve independent Contacts and History query state, Favorites' no-search behavior, existing button callbacks and all tab touch targets.

## Files and regression coverage

- `MainActivity.kt`: preserve Phone responsive reference metrics while forwarding actual IME visibility.
- `PhoneScreen.kt`: keep the tab row fixed, add button insets and dock only the search field to the IME-reduced library bottom.
- `PhoneScreenImeViewportTest.kt`: on API 25/API 36, assert toolbar/tab/button bounds stay unchanged when the Activity root shrinks; measure the entire 56dp field frame, its bottom inset and visible route containment; preserve focus and independent query state through Contacts/History switching; repeat with alert + IME.
- `PhoneScreenThemeIntegrationTest.kt`: assert library tab row's intentional added inset across all four palettes, connection states and alert-visible/hidden states.
- `PROJECT_MAP.md` and `LESSONS_LEARNED.md`: replace the former toolbar-collapse guidance for IME with field-only docking and record the superseded approach.

## Invariants

- The Activity root fallback still uses the measured root-height delta when `adjustResize` reports a missing/approximate inset.
- The global vehicle-alert banner still reduces the route only and is never counted as keyboard height.
- No changes to Bluetooth/serial command behavior, phone data acquisition, CAN, dial safeguards, favorites persistence or factory-app launches.
- Contacts/History use one stable input subtree with separate query state; Favorites has no search field.
- No touch targets are reduced to gain space.

## Validation

- Full `Build Android APK` PR gate: pending final exact-head run.
- Robolectric/Compose geometry coverage is intended for API 25 and API 36; this is not a physical OEM keyboard test.
- Physical Android 7.1.2 head-unit keyboard behavior has not yet been checked.
