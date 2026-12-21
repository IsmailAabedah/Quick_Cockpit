# Change Record — 2026-12-22: Stabilize Phone Search Layout Around the IME

## Request

- User's requested outcome: prevent the Contacts search frame from moving out of its intended position when the on-screen keyboard opens; verify whether the effect reaches other Phone page elements and make the correction comprehensive.
- Explicitly out of scope: changing contact filtering, phone data acquisition, Bluetooth/serial actions, the global keyboard mode, modal behavior, or unrelated routes.

## Starting state and cause

- Current observed behavior: the Activity uses `adjustResize`; opening the IME reduces its measured content height.
- Evidence and root cause: `MainActivity.CockpitRoot` built the root `CockpitViewportMetrics` directly from the resized `maxHeight`. `CockpitPageViewport` independently built route metrics from its own resized `maxHeight` and recomputed the compact `LocalDensity`. The Phone route inherits both results. This affects the page shell, top strip/spacing, toolbar, cards, tabs, search field and every descendant dp measurement; it is not isolated to the search field.
- Relevant parent/caller/shared-component path: `MainActivity.CockpitRoot → CockpitPageViewport → CockpitAnimatedContent → PhoneScreen → phone_library_panel`.

## Planned result before coding

- Expected before-state: IME height is incorrectly treated as a smaller physical display and changes responsive breakpoints/density while the real viewport also contracts.
- Expected after-state: root-shell, page-shell/nav-rail and Phone route responsive metrics use the pre-IME reference height (`available height + WindowInsets.ime.bottom`) while actual layout constraints remain resized. Fixed shell/search geometry stays anchored; both panel bodies adapt to the reduced height, including the keypad rows and weighted contacts/results content.
- Layout/behavior budget: preserve the 952×600 landscape / approximately 634×400 dp layout, RTL order, existing toolbar-to-panels gap, 50/52/54 dp search sizing, and alert-driven compression. Test by capturing the actual measured pre-IME route height, contracting that exact height by 150 dp, and supplying a simulated 150 dp IME inset.
- Nearby behavior that must remain unchanged: other routes' existing IME policy, Activity `adjustResize`, modal forms, search state/filtering, phone header actions, dial pad callbacks and all factory phone integrations.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/components/CockpitSurfaces.kt`
  - `app/src/main/java/com/example/MainActivity.kt`
  - `app/src/main/java/com/example/ui/screens/PhoneScreen.kt`
  - `app/src/test/java/com/example/ui/components/CockpitViewportImePolicyTest.kt`
  - `app/src/test/java/com/example/PhoneScreenImeViewportTest.kt`
  - `docs/PROJECT_MAP.md`
  - `docs/LESSONS_LEARNED.md`
  - This change record.
- Summary of the minimal change: add an IME-adjusted reference-height helper; use it for the Phone root metrics, page-shell/nav-rail metrics and the Phone route's `CockpitPageViewport` metrics without enlarging actual layout constraints; tag the weighted library results viewport for geometry regression assertions; add pure policy and focused-field viewport-contraction tests.
- Rejected or reverted approach: changing the search field's offset/padding or switching to `adjustNothing` would mask the shared viewport-geometry cause or alter keyboard handling for unrelated dialogs/routes.

## Invariants checked

- [x] Activity `adjustResize` remains unchanged; no global keyboard mode change.
- [x] Policy is enabled only on the Phone route; unrelated routes keep their current behavior.
- [x] Contacts/History/Favorites state, filtering, callbacks and factory integrations are unchanged.
- [x] Global alert banner still consumes real vertical space; IME inset is added back only to responsive reference metrics, not to the layout constraints.
- [x] Arabic RTL, search field height/insets, four themes and existing compact viewport behavior are preserved by keeping the same responsive reference when only the IME appears.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | Build Android APK #1222, exact head `f2e20e4191f95c8f3411352c890b9b0132601aa8` | Initial attempt: 493 tests completed, 2 failures in the new Phone IME regression (API 25 and 36). Second attempt failed the same geometry assertion: the test requested 400 dp but the Activity window provided a shorter measured height, then simulated 250 dp + 150 dp so it crossed a responsive breakpoint (toolbar measured 68 px before and 75 px after). Corrected the fixture to derive its baseline from the actual `BoxWithConstraints.maxHeight`, reduce that exact baseline by 150 dp, and restore the same inset for responsive metrics; Robolectric's own keyboard is hidden while focus is retained. Final validation is pending. |
| Unit/Robolectric suite | Build Android APK PR workflow | Pending |
| Android Lint | Build Android APK PR workflow | Pending |
| Debug APK build / verification | Build Android APK PR workflow | Pending |
| PR CI | Exact final PR head and workflow URL to be recorded after run | Pending |
| Physical head unit | Search keyboard tested on physical API 25 device | Not performed |

## Delivery

- Branch: `fix/phone-ime-viewport-stability-20261222`
- PR: Pending creation.
- PR head SHA validated: Pending.
- Merge commit SHA: Pending.
- Final main SHA verified: Pending.

## Remaining limitations / follow-up

- Untested behavior: actual vendor keyboard/window behavior on the physical head unit.
- Device-specific uncertainty: `WindowInsets.ime` reports on API 23+ when `adjustResize` and edge-to-edge are configured, but the OEM keyboard's exact height and transition remain device-specific.
- Known follow-up: validate the fixed search-frame location on the physical head unit when available.
