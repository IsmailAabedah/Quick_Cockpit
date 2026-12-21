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
| Focused IME regression | `PhoneScreenImeViewportTest`, Build Android APK #1224 | Passed on both Robolectric API 25 and API 36. The test focuses the real Contacts field, hides Robolectric's platform keyboard while retaining focus, contracts the actual measured viewport by 150 dp, and confirms the field stays focused/accepts text while fixed geometry remains anchored. |
| Viewport policy tests | `CockpitViewportImePolicyTest`, Build Android APK #1224 | 3/3 passed. |
| Unit/Robolectric suite | Build Android APK #1224 | 493 tests passed; 0 failures, 0 errors, 0 skipped. |
| Android Lint | Build Android APK #1224 | Passed. |
| Debug APK build / verification | Build Android APK #1224 | Debug APK assembled, verified and uploaded successfully. Artifact ID: `17483474544`; size: `39,636,553` bytes; SHA-256: `f8db5b96a7ae6ba549d283a5fb8cde93ead49c7c03b7455f05006ccd8e5f0f60`. |
| PR CI | [Build Android APK #1224](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50909035590), exact validated head `213a38829074c845d5597134e91cabd40aedfa44` | Successful; all required workflow steps completed. |
| Physical head unit | Contacts search with the actual OEM keyboard on the 952×600 API 25 head unit | Not performed. The API 25/API 36 Compose test uses a measured viewport contraction simulation and is not a physical keyboard test. |

## Delivery

- Branch: `fix/phone-ime-viewport-stability-20261222`
- PR: [#198](https://github.com/IsmailAabedah/Quick_Cockpit/pull/198) — merged.
- PR head SHA validated: `213a38829074c845d5597134e91cabd40aedfa44`.
- Merge commit SHA: `019f80bebc44c88a1519a9e9a77cdf2ae35ceda9`.
- Final main SHA verified: `019f80bebc44c88a1519a9e9a77cdf2ae35ceda9`.

## Remaining limitations / follow-up

- Untested behavior: actual vendor keyboard/window behavior on the physical head unit.
- Device-specific uncertainty: `WindowInsets.ime` reports on API 23+ when `adjustResize` and edge-to-edge are configured, but the OEM keyboard's exact height and transition remain device-specific.
- Known follow-up: validate the fixed search-frame location on the physical head unit when available.
