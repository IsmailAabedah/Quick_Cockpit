# Change Record — 2026-12-25: Remove the residual Phone search halo in very-short viewports

## Request

The device screenshot after PR #226 still showed a pale band extending beyond the focused search field's gold outline. The outline must be the visible outer edge of the search input when the keyboard leaves only a very short route viewport.

## Starting state and actual cause

- PR #226 correctly made the Material 3 `OutlinedTextField` container opaque and separated its `surface` from the floating panel's `surfaceVariant`, but that did not remove the remaining band in the screenshot.
- In `PhoneScreen.kt`, `veryShortSearchViewport` is selected when `maxHeight < 124.dp`. This branch already removes the panel header and vertical padding, but it still assigned `panelHorizontalPadding = 8.dp`.
- The floating `Surface` therefore remained 16dp wider than the TextField. Its pale `surfaceVariant` was visibly exposed on both sides outside the gold outline. This is a geometry/inset issue in the ultra-short branch, not an incorrect TextField width, RTL offset, or a need for another fill-color change.
- The previous palette test only checked that the two surface colors were unequal; it did not test the visible panel/editor bounds in the very-short layout. The earlier conclusion that the color change alone was sufficient was incomplete.

## Planned and implemented result

- Use `0.dp` horizontal padding only when `veryShortSearchViewport` is true. In that branch the panel's height is already exactly the 56dp field height, so the panel and TextField now share the same position and bounds.
- Preserve 12dp/16dp horizontal padding and the existing header/vertical chrome in short/regular layouts.
- Keep the existing TextField container colors, shape, border policy, single editor instance, animation, RTL placement, query ownership, focus handling and IME behavior.

## Files

- `app/src/main/java/com/example/ui/screens/PhoneScreen.kt`
- `app/src/test/java/com/example/PhoneScreenImeViewportTest.kt`
- `docs/LESSONS_LEARNED.md`
- `docs/PROJECT_MAP.md`

## Regression coverage

- Add `PhoneScreenImeViewportTest.veryShortImeViewportAlignsSearchPanelExactlyToOutlinedField`.
- The test simulates a 250dp keyboard inset, asserts the Phone route actually enters the `maxHeight < 124.dp` branch, confirms that the decorative header is absent, and requires exact panel/TextField outer-bounds equality while the same editor remains focused and visible. It deliberately does not compare the tiny-viewport semantics bounds to an unscaled 56dp value; existing regular-viewport tests continue to protect the normal field height.
- The test is configured for API 25 and API 36. This is a measured-layout regression test, not a physical OEM keyboard screenshot test.

## Preserved behavior

- No changes to search behavior, contacts/history filtering, Favorites, dial actions, phone-data acquisition, Activity IME fallback, global alert ownership, CAN, Bluetooth or serial paths.
- No changes to normal/short viewport panel spacing or close/header controls.
- No new dependencies, SDK changes or device-specific workarounds.

## Validation

- First full CI run #1320 failed only the added fixed-56dp semantics-bounds assertion on API 25 and API 36; the exact panel/editor bounds assertion passed. The unsupported fixed-dp condition was removed, leaving a non-zero visibility assertion while the existing regular-viewport tests continue to protect normal field height.
- Final full Build Android APK run #1321 succeeded on the corrected PR head `b692d4610e1802b6d80c27ff500bbce1c2f59680`: all unit tests, unit-test report upload, Android Lint, Debug APK build, APK verification and Debug APK artifact upload passed. [Workflow run #1321](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51684146417).
- Debug APK artifact: `quick-cockpit-debug-apk` (artifact ID `17808981132`, 38,223,290 bytes); unit-test report artifact ID `17808217427`.
- PR #228 was squash-merged after the exact-head gate passed. Merge commit: `db4fab25000cf2db940859d01eedd2d4bd5ea3f9`; verified `main` points to this commit.
- Physical Android 7.1.2 head-unit appearance and touch behavior: not performed in this environment; the layout regression is covered by the API 25/API 36 Compose test, not a physical screenshot.
