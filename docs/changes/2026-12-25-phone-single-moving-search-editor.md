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
- Continuously measure the Phone root and anchor with `onGloballyPositioned`, then convert the anchor into Phone-root local coordinates with `LayoutCoordinates.localPositionOf` so both positions share an explicit origin. The expanded panel uses current route constraints. No one-time coordinate cache, reparenting, separate Activity modal editor, or guessed keyboard-height offset is used.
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
- CI run #1310 exposed the actual RTL geometry failure and the test's append-order expectation (`alert query`, not ` queryalert`). The initial field placement used a direction-aware offset, which mirrors X in RTL.
- CI run #1311 confirmed that `absoluteOffset` corrected the modifier's own X mirroring but the editor was still displaced. The remaining offset came from the parent `Box` aligning children with `Alignment.TopStart` under RTL.
- CI run #1312's measured rectangles isolated the root cause: the parent's RTL `TopStart` alignment added a right-edge origin before the physical X offset was applied. The correct fix is to make only the positioning Box LTR, retain `absoluteOffset`, and restore the Phone's captured direction inside the panel and TextField. CI #1313 showed that `Alignment.TopLeft` is unavailable in the pinned Compose API; use the LTR provider instead. CI #1314 caught a missing closing brace for that provider; it is fixed before the final full validation.
- The existing all-theme Phone layout test exercises the same single editor across all four design profiles.
- CI run #1315 (head `bd14e0f`) reached the unit tests and completed 555 tests; the two failures were the same incorrect mixed-direction expected string, repeated on API 25 and API 36. All Phone geometry/viewport checks and theme integration checks in that run passed. Lint and APK build were skipped because Gradle stopped at the failing unit-test task.
- Root cause of those two failures: the test entered `Amir` and then appended ` سراج` at the retained end cursor, but expected the visually reversed RTL reading sequence ` سراجAmir`. `EditableText` reports the logical inserted string `Amir سراج`; the production TextField does not reverse or transform the query. The three assertions now check the logical value without changing production behavior or weakening layout assertions.
- Final validation after this correction: Build Android APK workflow #1316 completed successfully on the exact PR head `92543120a8bfa43849baff604309571b3abf8d99`. The `:app:testDebugUnitTest` step, `:app:lintDebug`, `:app:assembleDebug`, APK existence verification and Debug APK artifact upload all succeeded. PR #225 was squash-merged as `78f62f20c4762381bfd3a770b3f0e116ac02a9ae`. No separate Build Android APK run was started for this documentation-only closure.
- Physical Android 7.1.2 head-unit keyboard rendering, touch interaction and OEM IME behavior have not been tested. Robolectric viewport simulation is not physical-device validation.
