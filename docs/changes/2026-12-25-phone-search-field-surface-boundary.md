# Change Record — 2026-12-25: Bound the raised Phone search fill to its outline

## Request

The raised Contacts/History search field appeared to have a white background extending farther than its brown/gold outline. The visible border should be the final edge of the input surface.

## Root cause

- The raised editor is a Material 3 `OutlinedTextField` drawn as a sibling above the Phone search panel.
- Material 3 gives `OutlinedTextField` a transparent container by default; it draws the outline but does not provide an opaque fill unless container colors are specified.
- The panel behind it also used `MaterialTheme.colorScheme.surface`. In daylight themes that surface is white, so the panel's white area remained visible around and beyond the editor outline. The input's fill and its surrounding panel therefore looked like one oversized white surface.
- This was a surface-ownership/color contract issue, not a width/offset or RTL measurement error.

## Implementation

- Add one `PhoneSearchSurfacePalette` as the shared source for the raised editor and its parent panel.
- Keep the actual TextField container on `MaterialTheme.colorScheme.surface`; explicitly set the focused, unfocused, disabled and error container colors to that same surface through `OutlinedTextFieldDefaults.colors`.
- Give only the surrounding floating panel `MaterialTheme.colorScheme.surfaceVariant`, making the opaque input fill visually stop at the existing rounded outline.
- Preserve the existing TextField shape, focused/unfocused border policy, 56dp height, single editor instance, animation, RTL placement, query ownership, focus handling and IME behavior.

## Files

- `app/src/main/java/com/example/ui/screens/PhoneScreen.kt`
- `app/src/test/java/com/example/PhoneScreenImeViewportTest.kt`
- `docs/LESSONS_LEARNED.md`
- `docs/PROJECT_MAP.md`

## Regression coverage

- `PhoneScreenImeViewportTest.searchFieldAndFloatingPanelUseDistinctThemeSurfacesAcrossAllPalettes` verifies that the field fill resolves to `surface`, the outer panel resolves to `surfaceVariant`, and the two remain distinct for all four design profiles in daylight mode.
- Existing API 25 / API 36 Phone IME tests still cover the same field node, focus, movement, exact query state, fixed library actions, panel containment, RTL and global-alert interaction.
- The all-theme Phone layout test continues to cover geometry and field placement.

## Preserved behavior

- No changes to search behavior, contacts/history filtering, Favorites, dial actions, phone-data acquisition, Activity IME fallback, global alert ownership, CAN, Bluetooth or serial paths.
- No new dependencies, SDK changes or device-specific workarounds.

## Validation

- Final exact-head Build Android APK workflow #1318 succeeded on PR head `2536fc8defa56a9837464cc40faee38bec3093d1`: unit tests, unit-test report upload, Android Lint, Debug APK build, APK existence verification and artifact upload all passed. [Workflow run #1318](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51679459766).
- PR #226 was squash-merged as `1ebcf860637042a153c6cbb9efcfe8ce9768f105`.
- Post-merge workflow #1319 correctly completed its validation-detection job and skipped a duplicate APK build because the exact PR head had already passed the full gate. [Workflow run #1319](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51680329267).
- Physical Android 7.1.2 head-unit appearance and touch behavior remain separate from Robolectric validation.
- Physical Android 7.1.2 head-unit appearance and touch behavior remain separate from Robolectric validation.
