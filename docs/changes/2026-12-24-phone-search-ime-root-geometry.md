# Change Record — 2026-12-24: Stabilize Phone IME geometry without a floating search field

## Request

Keep the Phone page anchored when the software keyboard opens. Contacts and History search must remain in their normal position and keep a usable frame. Preserve the global vehicle-alert banner's existing ability to compress the page without allowing that compression to be mistaken for keyboard height.

## Findings

- The previous Phone IME test supplied the same synthetic IME inset directly to the Scaffold and the responsive metric calculations. It did not cover a legacy/OEM path where `adjustResize` contracts the Activity content while the reported IME inset is absent or approximate.
- The previous fix replaced the real inline search field with a placeholder plus an absolute-offset TextField overlay. The overlay measured cached window coordinates and dynamically reduced its height to the remaining space below the tabs. In a compact viewport with both IME and alert compression, that band can become too small and collapse the frame.
- The global alert is not an Activity/window inset. It is a sibling in the page shell above `CockpitPageViewport`, so its height must reduce the route viewport without changing the Activity's IME baseline.

## Implementation

- Capture the pre-IME height from the Activity root while the Phone route is active and the effective keyboard inset is hidden.
- Resolve Phone's effective IME inset from the measured root-height delta whenever `adjustResize` changes the Activity content height. Use the reported `WindowInsets.ime` value when the root did not resize. This policy is scoped to the Phone shell; Navigation retains its existing reported-inset path.
- Pass one consistent effective inset into root-shell and page-shell/nav-rail reference-height calculations. Do not pass it into the Phone `CockpitPageViewport`: that route must use its actual reduced measured height so responsive density and layout compact naturally. Navigation alone retains its existing pre-IME route form metrics.
- Replace the oversized pre-IME Phone content with a full-size route body. The route's compact density now follows the remaining height after both IME and alert compression, keeping the top anchored while allowing cards, gaps and controls to reflow.
- Restore Contacts and History search to one inline `OutlinedTextField` under the library tabs. Remove the placeholder coordinate cache, `positionInWindow` conversion, absolute offset and dynamic height collapse. Preserve the Material3 56dp intrinsic field height; recover room from the alert-mode panel padding and library/header gaps instead of compressing the outline.
- Explicitly fill the Phone route viewport in the Activity caller, matching the test fixture's parent constraints.
- Preserve the alert banner as a page-shell sibling. Its real height continues to reduce `CockpitPageViewport`; the Activity-root baseline does not change when the banner appears.

## Regression coverage added/updated

- Pure policy tests cover: zero/missing reported inset with an Activity-root resize, preference for the measured resize delta over an approximate report, reported IME fallback when the root does not resize, and isolation from alert-only route compression.
- `PhoneScreenImeViewportTest` models a 150dp Activity-root resize while reporting zero IME inset. It verifies root/top-strip/nav-rail baseline geometry, then verifies the Phone route body adopts the actual reduced height while remaining top-anchored.
- Contacts/History assertions use full, unclipped semantics geometry to ensure the actual TextField frame (not just its clipped visible fragment) remains below the tabs, at a usable height, and wholly inside the route. Query state remains independent.
- The alert-during-input case verifies the alert still consumes only route height and that the Phone contents compact again while the complete 56dp search field stays visible.

## Validation

- The previous exact-head gate exposed four failures (the two Phone IME scenarios on API 25 and API 36): the fixed pre-IME page clipped 18px of the inline search field, and the alert+IME case clipped enough of the frame to fail its usable-height assertion. A follow-up check also showed the alert-mode 50dp constraint was below Material3's 56dp intrinsic field height. The current patch preserves 56dp and reclaims space from decorative padding/gaps.
- Focused tests and the single final `Build Android APK` PR gate are pending for the exact proposed commit.
- Physical keyboard behavior on the Android 7.1.2 head unit has not been tested. The API 25/API 36 Compose/Robolectric tests simulate root contraction and do not emulate the OEM keyboard's real `InputConnection` or window transition.
