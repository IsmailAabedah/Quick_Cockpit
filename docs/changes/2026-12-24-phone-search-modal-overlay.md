# Change Record — 2026-12-24: Make Phone search a dimmed IME-aware modal

## Request

Keep the Contacts / History / Favorites / Refresh row in its normal position when search is activated. The editor must not float awkwardly over other Phone content. Present it as a clear dialog or dim the background, and preserve the separate route compression caused by the global vehicle-alert banner.

## Confirmed cause

- PR #223 kept one editable TextField in a screen-level Phone Box and moved it to the top of the route when the IME appeared. Although the tab actions were nominally fixed, the editor still occupied page chrome instead of a true modal surface.
- The toolbar card's content was conditionally removed during IME use, making the header appear compressed/empty.
- The root-positioned field used calculated top padding and could visually cover unrelated page content. A precise offset did not create clear modal hierarchy.

## Implementation

- Keep a fixed 56dp search trigger directly below the library's Contacts/History/Favorites/Refresh row.
- Open the actual, focused Contacts/History TextField through the existing Activity-level `CockpitImeAwareDialog` / `CockpitModalOverlayHost`; reuse its dim scrim, outside-tap dismissal, Back handling and IME-safe window bounds.
- Add a clear modal heading, close action, query-clear action and Search keyboard action. Preserve separate saveable Contacts and History query state.
- Keep the regular Phone toolbar and all four library actions in their normal slots. Do not dock or absolutely offset the editable field in the route.
- Leave the Activity root-height IME fallback, `CockpitPageViewport` reference metrics and global alert sibling ownership unchanged.

## Files and regression coverage

- `PhoneScreen.kt`: replace the moved root-level TextField with a fixed inline trigger and a focused modal editor.
- `CockpitImeAwareDialog.kt`: tag the existing dim scrim for regression coverage; its rendering and behavior are unchanged.
- `MainActivity.kt`: clarify that Phone uses the root modal host; no viewport/inset behavior changed.
- `PhoneScreenImeViewportTest.kt`: exercise the root host on API 25/36, assert scrim and focus, preserve toolbar/tab/four-action bounds during IME contraction, compare exact editable values through `SemanticsProperties.EditableText` for mixed RTL/LTR input, verify independent queries, and prove alert compression changes only the route while the modal host remains fixed.
- `PhoneScreenThemeIntegrationTest.kt`: exercise the standalone modal fallback across all four themes.
- `PROJECT_MAP.md` and `LESSONS_LEARNED.md`: replace the superseded docking rule with the modal-host contract and its regression guards.

## Invariants

- The alert banner remains between the top strip and route; it still reduces only route height and is never included in the keyboard-height fallback.
- The Activity root remains the only source for resolving the legacy `adjustResize` fallback.
- No changes to CAN, vehicle data, Bluetooth/serial commands, phone-data acquisition, dial safeguards, favorites persistence or factory-app launches.
- Arabic RTL and English/Persian strings remain supported; no new dependencies or separate Android Dialog window are introduced.
- No touch targets are reduced to gain space.

## Validation

- Regression coverage is added in this change. The final exact-head Build Android APK gate has not yet run at record creation.
- Physical Android 7.1.2 head-unit keyboard, notification arrival and touch behavior have not been checked; Robolectric viewport contraction does not prove OEM behavior.
