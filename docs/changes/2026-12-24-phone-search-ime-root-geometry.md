# Change Record — 2026-12-24: Stabilize Phone IME geometry without a floating search field

## Request

Keep the Phone page anchored when the software keyboard opens. Contacts and History search must remain in their normal position and keep a usable frame. Preserve the global vehicle-alert banner's existing ability to compress the page without allowing that compression to be mistaken for keyboard height.

## Findings

- The previous Phone IME test supplied the same synthetic IME inset directly to the Scaffold and the responsive metric calculations. It did not cover a legacy/OEM path where `adjustResize` contracts the Activity content while the reported IME inset is absent or approximate.
- The previous fix replaced the real inline search field with a placeholder plus an absolute-offset TextField overlay. The overlay measured cached window coordinates and dynamically reduced its height to the remaining space below the tabs. In a compact viewport with both IME and alert compression, that band can become too small and collapse the frame.
- The global alert is not an Activity/window inset. It is a sibling in the page shell above `CockpitPageViewport`, so its height must reduce the route viewport without changing the Activity's IME baseline.

## Implementation

- Capture the pre-IME height from the Activity root while the effective keyboard inset is hidden, independent of which route is active, and retain the largest full-height baseline until the root returns or display configuration changes.
- Resolve Phone's effective IME inset from the measured root-height delta whenever `adjustResize` changes the Activity content height. Use the reported `WindowInsets.ime` value when the root did not resize. This policy is scoped to the Phone shell; Navigation retains its existing reported-inset path.
- Pass one consistent effective inset into root-shell and page-shell/nav-rail reference-height calculations. Do not pass it into the Phone `CockpitPageViewport`: that route must use its actual reduced measured height so responsive density and layout compact naturally. Navigation alone retains its existing pre-IME route form metrics.
- Replace the oversized pre-IME Phone content with a full-size route body. The route's compact density now follows the remaining height after both IME and alert compression, keeping the top anchored while allowing cards, gaps and controls to reflow.
- When the route falls below 220dp, keep the toolbar and dial-pad subtrees composed but collapse the toolbar's measured height and dial-pad's measured width to zero. The library then takes the full route width so tabs and the complete search frame remain visible without changing the focused editor's parent chain.
- Restore Contacts and History search to one inline `OutlinedTextField` under the library tabs. Remove the placeholder coordinate cache, `positionInWindow` conversion, absolute offset and dynamic height collapse. Keep a separate 56dp outer wrapper tagged `phone_search_field_frame`; the inner editor tag remains the focus/input node. In the ultra-compact IME+alert case, recover room from toolbar vertical chrome and symmetric card padding while preserving the 8dp toolbar gap and tab/search spacing.
- Explicitly fill the Phone route viewport in the Activity caller, matching the test fixture's parent constraints.
- Preserve the alert banner as a page-shell sibling. Its real height continues to reduce `CockpitPageViewport`; the Activity-root baseline does not change when the banner appears.

## Regression coverage added/updated

- Pure policy tests cover: zero/missing reported inset with an Activity-root resize, preference for the measured resize delta over an approximate report, reported IME fallback when the root does not resize, and isolation from alert-only route compression.
- `PhoneScreenImeViewportTest` models a 150dp Activity-root resize while reporting zero IME inset. It verifies root/top-strip/nav-rail baseline geometry, then verifies the Phone route body adopts the actual reduced height while remaining top-anchored.
- Contacts/History assertions use full, unclipped geometry for both the outer visual frame and inner editable semantics node. The wrapper must retain the 56dp height after the viewport's 0.88 minimum scale, remain below the tabs and inside the route; the inner editor must remain inside the wrapper and preserve focus/query state.
- The alert-during-input case verifies the alert still consumes only route height and that, below 220dp, the toolbar and dial pad yield their slots, the library takes the route width, and the complete 56dp search frame remains below the tabs while Contacts/History input focus and query state stay intact.
- The IME-only case now checks the measured route-height mode: regular-height routes retain RTL two-panel edge alignment; routes below 220dp use the library-only width. Search-frame padding is compared relative to the library card, not against stale absolute coordinates across the compact-density change.

## Validation

- The previous exact-head gate exposed two independent failure classes on API 25 and API 36: an earlier 44px height assertion measured the inner editor semantics node rather than a separately tagged outer outline frame, while the theme integration test caught the toolbar gap being reduced below its 7px design minimum. The outer wrapper test corrected the measurement, and the toolbar gap was restored to 8dp.
- The next gate then measured the actual outer frame at only 28px in the alert+IME case. This proved the remaining route height could not physically contain the toolbar, dial pad, tabs and 56dp field together. The final compact policy temporarily yields the toolbar/dial-pad slots while keeping their composables and the focused editor hierarchy alive; the library gets the full route width.
- The latest run passed the alert+IME case on API 25 and passed the theme integration tests; the remaining two failures (API 25 and API 36) came from the final tab-switch assertion querying the Contacts semantics tag after switching back to History. The editor is intentionally tab-specific, so the test now queries `phone_history_search` while History is active.
- Physical keyboard behavior on the Android 7.1.2 head unit has not been tested. The API 25/API 36 Compose/Robolectric tests simulate root contraction and do not emulate the OEM keyboard's real `InputConnection` or window transition.
