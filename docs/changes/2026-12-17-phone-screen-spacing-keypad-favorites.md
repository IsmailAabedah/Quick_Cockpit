# Change Record — 2026-12-17: Phone screen spacing, keypad and favorites refinement

## Request

- Make the first controls inside both Phone cards use symmetric top and side insets.
- Give Factory App and Phone Link the shared launcher button frames.
- Remove excess vertical whitespace around the dial number and the keypad/call controls; enlarge the number row, keypad buttons and digits.
- Make the keypad use the available card height in the clear state and responsively contract when the global vehicle-alert banner is present, without clipping any controls.
- Widen Refresh slightly while keeping Contacts, History and Favorites equally wide and Refresh narrower than each.
- Remove the redundant favorites heading and saved-on-device helper line; move Add to the physical bottom-left and count to bottom-right.

## Starting behavior and root causes

- `CockpitGlassCard` already applies a uniform content padding on all four sides. Phone then added another 4–5 dp top inset and a separate bottom inset inside the dial panel, causing the inner controls to sit farther from the top than from the sides.
- The dial panel initially used `Arrangement.SpaceBetween` with fixed 26/32 dp keypad keys. The later manual height formula still reserved only the Call/Redial painted height; CI repeatedly measured the clickable child bounds extending 7 px below the content box. A minimum keypad-height floor could also overrun the alert-reduced height. The corrected split reserves the number field and a 48 dp non-clickable action parent explicitly, then gives the keypad only the remaining weighted height.
- The Factory App and Phone Link controls were plain Material icon buttons and did not use the theme-aware `CockpitSecondaryButton` frame used by other launcher actions.
- The favorites branch put its heading, count and Add button above the list, and a saved-on-device helper sentence below the list. Both occupied vertical space unrelated to the actual saved contacts.

## Implementation

- `app/src/main/java/com/example/ui/screens/PhoneScreen.kt`
  - Removed the extra dial/library top offsets and dial-only bottom offset; the existing shared `CockpitGlassCard` padding now determines matching top, bottom and side insets.
  - Rebuilt the dial panel around `BoxWithConstraints` using the measured card content. The number row remains responsive; a separate 48 dp non-clickable Call/Redial parent row reserves the full interaction area while centering visual controls at the theme's `controlHeight`. The keypad receives `weight(1f)` in the remaining space, with four equally weighted rows and no forced minimum-height floor. Keys remain themed fixed-fill surfaces using the shared pressed overlay and touch-feedback modifier.
  - Replaced the two header icon buttons with `CockpitSecondaryButton`, retaining their tags, localized descriptions, callbacks and Phone Link enable gate.
  - Kept the three library tabs on equal weights and made Refresh 38/40/42 dp wide (alert-reduced/compact/regular), still narrower than each tab and retaining the original height, callback and loading/connection checks.
  - Removed the favorites heading and helper sentence. The saved-contact list owns the flexible body area; a bottom footer puts Add on the physical left and the count on the physical right regardless of UI direction. The count keeps a minimum label width for legible localized text.
- `app/src/test/java/com/example/PhoneScreenThemeIntegrationTest.kt`
  - Extends the existing four-theme × connected/disconnected × alert-hidden/visible layout matrix to assert symmetric margins, equal weighted keypad-row heights, the action parent's full target height and each clickable child's containment, larger Refresh geometry and stable favorites footer placement. The dial-number-row test tag is attached before its inner text padding so the measured bounds describe the frame itself.
  - Keeps the existing callback checks for favorite add/edit and factory recovery.
- `docs/LESSONS_LEARNED.md`
  - Supersedes the fixed-height/extra-inset Phone advice and records the measured-height allocation and regression requirements.

## Invariants explicitly kept

- Global vehicle-alert banner placement, count, source and real viewport consumption are unchanged.
- Shared `CockpitPageViewport` scaling, top status bar, navigation rail and Dashboard are unchanged.
- Phone number state, RTL/LTR keypad digit order, call confirmation, direct-control safety gates, dial/serial command callbacks and advanced command flow are unchanged.
- Factory Bluetooth recovery remains available while disconnected; Phone Link still requires a connected phone and available phone address.
- Refresh retains its existing connected/address/loading gates and callback.
- Favorite persistence, IDs, list rows, add/edit/delete handlers and duplicate checking remain unchanged.
- Four themes, language-specific strings and search behavior remain supported.
- No CAN, vehicle data, safety threshold, audio, Bluetooth transport or system integration code is changed.

## Validation

- Earlier PR attempts exposed separate issues: a missing Material `Button` import, a row test tag placed after internal padding, an incorrect exact-match favorite-count assertion and a malformed Compose brace edit. The latest repeated runtime failure was an action-child bounds overflow; the final structure now reserves a distinct 48 dp parent action row instead of budgeting only the painted controls.
- Validation for this weighted-layout revision is pending on the exact PR head: unit/Robolectric tests, Android Lint, Debug APK build and APK verification/upload.
- Physical head-unit interaction and screenshots are not performed as part of this source/CI change.

## Final CI and merge evidence

- PR: #155 (open; merge withheld until the complete validation gate succeeds).
- Validated PR head SHA: pending.
- CI workflow run for the weighted-layout revision: pending.
- Test report: pending.
- Merge commit: not performed.
- Post-merge main SHA: not applicable.

## Remaining limitations

- Robolectric layout tests validate the measured viewport and Compose semantics, not vendor-specific rendering/touch response on the physical head unit.
- Actual head-unit layout and tactile behavior remain to be checked after installing the produced APK.
