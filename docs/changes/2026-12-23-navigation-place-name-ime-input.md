# Change Record — 2026-12-23: Stabilize Navigation place-name input during IME resize

## Request

- Correct the Navigation page's “Save current location” name field, where characters could appear in the wrong order while typing Arabic, Persian or English.
- User confirmed the problem was isolated to this dialog; the Phone page's add-favorite name field did not exhibit it.

## Diagnosis

- The previous inline Navigation save dialog kept its form column bounded by `heightIn(max = dialogMaxHeight)`, then expanded it with `fillMaxHeight()`, then applied `verticalScroll(formScrollState)`.
- The 2026-12-22 Navigation redesign extracted the form into `NavigationPlaceNameDialog` but dropped `fillMaxHeight()` from that modifier chain.
- The Phone favorite form retained the bounded-height / fill-height / scroll order. Its name field uses the same simple string-state update pattern, which helped isolate the regression to the Navigation modal layout rather than shared keyboard behavior or language-specific text processing.
- The Navigation name callback only limits the input to 36 characters and clears the error state. It does not normalize, reverse, sort or otherwise transform characters.

## Implementation

- Restored `fillMaxHeight()` to the Navigation place-name form column between its maximum-height constraint and vertical scrolling.
- Kept the shared modal component and its save/rename callbacks, field value ownership, 36-character limit, styling, focus behavior, and Arabic/Persian/English support intact.
- Added `NavigationPlaceNameImeInputTest`: it enters Arabic, Persian and English names one character at a time; simulates the modal viewport shrinking while the field remains focused; verifies the exact final field value; and verifies that the exact string reaches the save callback on API 25 and API 36.
- No changes to the keyboard service, input-method configuration, global text direction, text normalization, phone fields, navigation repository, GPS behavior, CAN/MCU/Bluetooth paths or unrelated screens.

## Validation

- Initial Android CI run #1252 exposed two test-harness issues: the new input test compared the visible field label as well as editable text, and an existing Settings theme test polled Compose semantics from inside `waitUntil`, causing the unit-test step to time out. Both test issues were corrected before the next final gate.
- Final Android CI gate: pending on the corrected exact pull-request head.
- Physical head-unit/OEM keyboard test: not performed; the user-facing result should still be confirmed on the Android 7.1.2 unit after the validated APK is installed.
