# Change Record — 2026-12-23: Stabilize Navigation place-name IME input

## Request

- User's requested outcome: fix corrupted character order in the Navigation page's save-current-location name field for Arabic, Persian and English.
- Explicitly out of scope: global keyboard settings, CAN/navigation data parsing, text normalization changes, other forms, and physical-device/system configuration.

## Starting state and cause

- The earlier #210 change restored `fillMaxHeight()` in the modal's bounded scroll column, but the owner confirmed that saved names still arrived corrupted.
- `NavigationPlaceNameDialog` is rendered by the Activity-root `CockpitModalOverlayHost`, while the draft was owned by `NavigationScreen`. Each text update therefore travelled from the root overlay field into route-owned state and refreshed the hosted content lambda; this unnecessary cross-composition update happened for every composing/committed character event.
- In addition, MainActivity preserved pre-IME responsive metrics at the root shell, page shell and `CockpitPageViewport` only for `PHONE`, not `NAVIGATION`. Opening the keyboard could reclassify the Navigation viewport and its density.
- The source path shows a credible mechanism for disrupting third-party IME composition, but no physical-device `InputConnection` event trace has been captured; that final runtime point remains unproven until the head-unit check.

## Planned result before coding

- Expected before-state: every character updates route-owned draft state while the actual field is composed in the root modal overlay; Navigation metrics shrink/re-scale with `adjustResize`.
- Expected after-state: the draft is remembered by the hosted modal content and passed to Navigation only on confirmation; route metrics remain based on the pre-IME reference while real constraints still shrink to fit above the keyboard.
- Nearby behavior unchanged: field tags, 36-character limit, Arabic/Persian/English text, save/rename validation, duplicate/position failures, modal scroll layout, Phone input behavior and all vehicle/hardware integrations.

## Implementation

- Files changed: `MainActivity.kt`, `NavigationScreen.kt`, `NavigationPlaceNameImeInputTest.kt`, `AlertAudioQueueTest.kt`, `docs/PROJECT_MAP.md`, `docs/LESSONS_LEARNED.md`.
- The place-name editor now holds its draft locally inside the root-hosted modal. Route state is not updated for each normal keystroke; visible validation errors clear through a conditional edit callback. Save and rename receive only the trimmed final draft.
- The three responsive metric calculations now use one shared PHONE-or-NAVIGATION condition, matching the existing Phone strategy without altering actual measured viewport constraints.
- Regression coverage models the root overlay as a sibling of the page viewport; derives IME compensation from the Activity's measured initial content height rather than assuming a requested 400dp modifier becomes the actual maxHeight; checks exact sequential Arabic/Persian/English input, route-owner non-recomposition per keystroke, stable route metrics across contraction, and draft retention after a rejected save causes a parent recomposition.

## Invariants checked

- [x] Existing `CockpitImeAwareDialog` root-host path retained; no additional Android Dialog window.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport modeled.
- [x] Arabic, Persian and English cases retained.
- [x] 36-character name limit and save/rename callbacks retained.
- [x] Actual viewport remains contracted; only responsive reference metrics are stabilized.
- [x] CAN, MCU, Bluetooth, radio, USB and vehicle-data paths untouched.
- [ ] Physical head-unit keyboard / OEM `InputConnection` behavior: not yet performed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Source review | Full relevant Navigation, Activity root, modal host, viewport helper, repository and regression test paths | Completed; no repository-side name reordering found |
| Focused test | Pending final PR gate | Not run independently |
| Unit/Robolectric suite | Pending final PR gate | Pending |
| Android Lint | Pending final PR gate | Pending |
| Debug APK build / verification | Pending final PR gate | Pending |
| PR CI #1257 | Build Android APK run #1257 on exact head `87f2d5600a348b635abaded6b56d1fa9c290b636` | Failed in unit tests: the new viewport assertion assumed 400dp although the measured Activity content height was 320dp on the Robolectric fixture; a separate `AlertAudioQueueTest` timing race also failed. Lint/APK stages skipped. |
| PR CI #1259 | Build Android APK run #1259 on exact head `7d5b9aa1a4f6c556653e18ee0f0724c534fae1e3` | 523 tests completed, 2 failures, both API variants of the IME test at the post-resize per-keystroke composition-count assertion. Eight `AlertAudioQueueTest` cases passed after conversion to virtual time; rename test passed. Lint/APK stages skipped. Root cause: test compared post-resize composition to a pre-resize baseline even though viewport contraction itself caused two route compositions. |

## Delivery

- Branch: to be created from `main` SHA `2033619187b812fb3766b75e0668fc8a1650d5b6`.
- PR / validated head SHA / run URL / merge SHA: pending.
- No merge requested or performed.

## Remaining limitations / follow-up

- `performTextInput()` is a Compose text-input test API and does not recreate the OEM keyboard's actual composing/commit `InputConnection` sequence.
- The #1259 composition-count assertion compared post-resize input with a pre-resize baseline; it is now reset after the viewport geometry change to isolate keystroke-only recomposition.
- The `AlertAudioQueueTest` coalescing case now uses `runTest`, `backgroundScope` and the test scheduler's virtual clock so candidate updates and the queue worker are serialized on one deterministic scheduler instead of mixing `Dispatchers.Unconfined` timer resumptions with runBlocking updates.
- After the final PR gate succeeds, record its exact run URL, result and head SHA in a separate documentation-only PR; do not add a documentation commit to the validated code PR.
- Install the validated APK on the head unit and verify that the displayed and persisted names match the exact typed text in all three scripts.