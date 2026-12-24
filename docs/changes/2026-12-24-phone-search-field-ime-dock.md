# Change Record — 2026-12-24: Dock Phone search above the keyboard while keeping tab actions fixed

## Request

Keep the Contacts / History / Favorites / Refresh actions away from the library card's border in normal use. When the software keyboard opens, keep those four actions in their existing positions and move only the search field so its complete frame remains above the keyboard.

## Confirmed cause

- The last Phone IME fix used the actual reduced route height for responsive breakpoints. Below 220dp, `ultraCompactViewport` collapsed the toolbar height and dial-pad width and removed the toolbar-to-panels gap. That moved the library and all four tab actions upward with the search field.
- The search field was a normal child immediately after the tab row in a `Column`; it could not independently follow the bottom of the resized library viewport.
- The tab row used the library card's compact content padding without its own inset. In the actual head-unit viewport this left the tab controls visually too close to the card border.

## Implementation

- Keep the Activity's existing `adjustResize` behavior and measured root-height IME fallback. Pass the effective IME inset to Phone's `CockpitPageViewport` with `preserveLayoutMetricsDuringIme=true`: responsive metrics stay at the pre-IME reference, while actual measured route bounds remain reduced.
- Preserve the toolbar card's measured height while the IME is active. The same Contacts/History editor remains under the screen-level Phone Box; normally it appears below the library tab row inside the library column, and during text entry it moves into the top toolbar slot. The toolbar's non-library shortcuts temporarily yield that slot. The library panel, dial panel, tab row and all four tab actions remain at their existing positions.
- Increase the Contacts/History/Favorites/Refresh row inset to 8dp on all sides, in addition to the library card's own content padding. Keep the full 56dp Material3 field frame and independent Contacts/History query state; Favorites has no search field.
- Do not shrink the field, bottom-align it in an undersized library remainder, create a second TextField, reparent the active editor, or use cached coordinates/absolute offsets.

## Files and regression coverage

- `PhoneScreen.kt`: preserve toolbar/card geometry while the focused editor uses the top slot during IME; add deliberate tab-action insets.
- `PhoneScreenImeViewportTest.kt`: on API 25/API 36, assert toolbar/tab/button bounds remain unchanged when the Activity root shrinks; measure the full 56dp field, ensure it is below tabs in normal use and above the first tab button during IME, preserve focus/query state through Contacts/History switching, cover alert + IME, and verify restoration after keyboard close.
- `PROJECT_MAP.md` and `LESSONS_LEARNED.md`: document the root-slot geometry and reject the prior bottom-dock approach.

## Invariants

- The Activity root fallback still uses the measured root-height delta when `adjustResize` reports a missing/approximate inset.
- The global vehicle-alert banner still reduces the route only and is never counted as keyboard height.
- No changes to Bluetooth/serial command behavior, phone data acquisition, CAN, dial safeguards, favorites persistence or factory-app launches.
- Contacts/History use one stable input subtree with separate query state; Favorites has no search field.
- No touch targets are reduced to gain space.

## Validation

- Previous exact-head gate #1304 failed four IME viewport assertions on API 25/API 36; logs showed tab overlap and a 48px clipped field in the alert+IME case. The root-slot implementation and revised no-overlap/restoration assertions are included for the final exact-head gate.
- Robolectric/Compose geometry coverage targets API 25 and API 36; it is not a physical OEM keyboard test.
- Physical Android 7.1.2 head-unit keyboard behavior has not yet been checked.
