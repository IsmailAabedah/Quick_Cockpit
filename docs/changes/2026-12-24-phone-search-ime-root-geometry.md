# Change Record — 2026-12-24: Stabilize Phone IME geometry without a floating search field

## Request

Keep the Phone page anchored when the software keyboard opens. Contacts and History search must remain in their normal position and keep a usable frame. Preserve the global vehicle-alert banner's existing ability to compress the page without allowing that compression to be mistaken for keyboard height.

## Findings

- The previous Phone IME test supplied the same synthetic IME inset directly to the Scaffold and the responsive metric calculations. It did not cover a legacy/OEM path where `adjustResize` contracts the Activity content while the reported IME inset is absent or approximate.
- The previous fix replaced the real inline search field with a placeholder plus an absolute-offset TextField overlay. The overlay measured cached window coordinates and dynamically reduced its height to the remaining space below the tabs. In a compact viewport with both IME and alert compression, that band can become too small and collapse the frame.
- The global alert is not an Activity/window inset. It is a sibling in the page shell above `CockpitPageViewport`, so its height must reduce the route viewport without changing the Activity's IME baseline.

## Implementation

- Capture the pre-IME height from the Activity root while the Phone route is active and the effective keyboard inset is hidden.
- Resolve Phone's effective IME inset from the measured root-height delta whenever `adjustResize` changes the Activity content height. Use the reported `WindowInsets.ime` value when the root did not resize. This policy is scoped to the Phone route; Navigation retains its existing reported-inset path.
- Pass one consistent effective inset into root-shell, page-shell and `CockpitPageViewport` reference-height calculations. Keep actual measured constraints reduced so content remains clipped above the keyboard.
- Restore Contacts and History search to one inline `OutlinedTextField` under the library tabs. Remove the placeholder coordinate cache, `positionInWindow` conversion, absolute offset and dynamic height collapse.
- Explicitly fill the Phone route viewport in the Activity caller, matching the test fixture's parent constraints.
- Preserve the alert banner as a page-shell sibling. Its real height continues to reduce `CockpitPageViewport`; the Activity-root baseline does not change when the banner appears.

## Regression coverage added/updated

- Pure policy tests cover: zero/missing reported inset with an Activity-root resize, preference for the measured resize delta over an approximate report, reported IME fallback when the root does not resize, and isolation from alert-only route compression.
- `PhoneScreenImeViewportTest` now models a 150dp root resize while reporting zero IME inset. It asserts Contacts and History stay in their inline slot, keep a usable responsive height, retain separate query state, and remain within the visible route.
- The alert-during-input case verifies that the alert still moves/reduces only the route viewport, while both search tabs remain visible and the search frame does not collapse.

## Validation

- Focused tests and the single final `Build Android APK` PR gate are pending for the exact proposed commit.
- Physical keyboard behavior on the Android 7.1.2 head unit has not been tested. The API 25/API 36 Compose/Robolectric tests simulate root contraction and do not emulate the OEM keyboard's real `InputConnection` or window transition.
