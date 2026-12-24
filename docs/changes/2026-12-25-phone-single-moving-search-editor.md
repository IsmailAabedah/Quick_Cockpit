# Change Record — 2026-12-25: Use one moving Phone search editor

## Request

Remove the duplicate Phone search trigger/editor arrangement. Keep one actual Contacts/History text field that appears in its normal library slot while idle and moves smoothly into a distinct floating panel when focused. Ensure typed characters remain visible while the keyboard is open. Avoid disrupting any other Phone page content, the global vehicle-alert banner, or shared IME-aware forms.

## Confirmed starting behavior

- PR #224 introduced a fixed inline search trigger and a separate editable TextField in the Activity-level modal host. Both displayed the same Contacts/History query state, but they were separate Compose inputs.
- The owner observed that entered characters did not appear in the expanded field while the IME was visible. The text became visible after hiding the keyboard or after committing Search and returning to the route field.
- The previous regression test checked the TextField EditableText semantics value, but did not check that the active text was actually visible in the expanded presentation.

## Implementation

- Keep exactly one Contacts/History OutlinedTextField in the PhoneScreen root overlay. It owns typing, selection, cursor, focus and the existing per-tab query state for the entire interaction.
- Replace the old clickable preview with a noninteractive measured anchor in the existing library layout. The anchor reserves the normal 56dp field slot and spacing; it is not another TextField.
- Keep the same editor mounted under one stable Phone root parent chain. When collapsed, position it over the anchor. When focused, animate only its position and width into a centered Phone-route panel. Keep its native 56dp height in both modes.
- Continuously measure the Phone root and anchor with onGloballyPositioned, then convert the anchor into Phone-root local coordinates with LayoutCoordinates.localPositionOf. Do not subtract transformed positionInRoot screen coordinates and apply that value again as a local offset, which double-applies CockpitPageViewport's geometry scale. The expanded panel uses current route constraints. No one-time coordinate cache, reparenting, separate Activity modal editor, or guessed keyboard-height offset is used.
- Render the search scrim and panel inside PhoneScreen. This dims the Phone viewport only; the Activity top strip, navigation rail and global alert banner are outside the route and remain untouched. Existing Activity-root IME fallback and global alert ownership are unchanged.
- Set editable text color explicitly to onSurface and text direction to Content. Keep Contacts and History query values independent, and keep Favorites without search.
- Close, Back, outside-scrim tap and the Search IME action return the same field to its original anchor. The shared CockpitImeAwareDialog remains unchanged for other forms.

## Files

- app/src/main/java/com/example/ui/screens/PhoneScreen.kt
- app/src/test/java/com/example/PhoneScreenImeViewportTest.kt
- app/src/test/java/com/example/PhoneScreenThemeIntegrationTest.kt
- docs/PROJECT_MAP.md
- docs/LESSONS_LEARNED.md
- docs/changes/2026-12-25-phone-single-moving-search-editor.md

## Invariants reviewed

- The toolbar and Contacts / History / Favorites / Refresh actions remain in their normal slots.
- Search keeps the existing Contacts/History query state and filtering behavior; no contact acquisition or call-history behavior is changed.
- The editor remains 56dp high; no responsive threshold replaces or reparents the focused TextField.
- The scrim is scoped to PhoneScreen and cannot cover the global alert banner, top strip or navigation rail.
- The Activity root remains the sole owner of IME-resize fallback measurement. The vehicle alert remains a page-shell sibling that reduces only route height.
- Shared CockpitImeAwareDialog behavior and other modal forms are not changed.
- No CAN, vehicle-data, Bluetooth, serial, dial-safety, favorite-persistence or factory-app behavior is changed.
- Arabic RTL, English and Persian presentation remain supported; no dependency or SDK changes are introduced.

## Validation

- Regression tests run on Robolectric API 25 and API 36. They check one TextField instance, stable semantics node identity through movement and IME contraction, exact mixed RTL/LTR editor contents while the keyboard is visible, field/panel containment inside the current Phone viewport, unchanged toolbar/action geometry, separate tab queries, Search/close return behavior, and alert-plus-IME independence.
- Initial CI run #1310 exposed two test/design details before merge: global `positionInRoot()` coordinates were being reused as local offsets under the responsive route scale, and an append-only test expected RTL-reversed insertion. The anchor now converts coordinates with `LayoutCoordinates.localPositionOf`, and the input regression expects the actual append order. The short-viewport panel header is also omitted early enough to keep the 56dp editor inside the remaining route.
- CI run #1311 then exposed that Compose `Modifier.offset(x = ...)` mirrors horizontal placement in RTL even when the value comes from physical root-local coordinates. Both the floating panel and the one editor now use `Modifier.absoluteOffset`, and the existing RTL geometry assertions remain enabled to guard the alignment.
- CI run #1312 showed that `absoluteOffset` alone still inherited the parent overlay Box's default `Alignment.TopStart`, which places its starting point at the right in RTL. CI run #1313 then caught that the pinned Compose API does not expose `Alignment.TopLeft`. The overlay now uses a temporary LTR composition-local only for its positioning container, then restores the captured Phone direction around the panel and TextField. The existing RTL assertions continue to check both anchor alignment and panel containment.
- The existing all-theme Phone layout test exercises the same single editor across all four design profiles.
- Final CI status and exact PR head SHA: pending.
- Physical Android 7.1.2 head-unit keyboard rendering, touch interaction and OEM IME behavior have not been tested. Robolectric viewport simulation is not physical-device validation.
