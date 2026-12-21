# Change Record — 2026-12-21: launcher feedback pill sizing and centering

## Request

- User's requested outcome: Center the text inside the launcher operation-feedback pill and make the pill width follow the displayed sentence, with clean side margins.
- Explicitly out of scope: Changing feedback producers, message wording/priority/duration/deduplication, root overlay placement, the global vehicle-alert banner, navigation rail, dashboard geometry or hardware integrations.

## Starting state and cause

- Current observed behavior: The feedback pill remained at its 180dp minimum width for both short and long messages; the text was visually displaced by the status icon and could be clipped.
- Evidence and root cause: The prior width calculation used a one-line text measurement with ordinary word-break spaces. The resulting Arabic layout measured only 55px (the longest unbreakable word) and set that as the fixed text width; the pill consequently remained at its 180dp minimum. The first two CI corrections did not remove that measurement behavior.
- Relevant parent/caller/shared-component path: `MainActivity.CockpitRoot` overlays `LauncherFeedbackHost` at `Alignment.BottomCenter`; `LauncherFeedbackHost` renders a `Surface` containing an icon and message in a `Row`. The feedback host remains outside the weighted route viewport.

## Planned result before coding

- Expected before-state: The icon shifts the message off-centre and a longer message does not expand the pill.
- Expected after-state: The message's measured one-line width determines the pill width; its rendered text is centred on the pill in RTL and LTR; long content remains a single visible line with ellipsis only when it reaches the width cap.
- Layout/behavior budget: Keep the existing 180–500dp pill bounds, 8dp external horizontal padding, 13dp internal horizontal padding, 8dp vertical inner padding, 18dp icon, 13sp semi-bold text and existing bottom-centred overlay. Cap text width at 420dp. Reserve equal 27dp slots on the left (18dp icon + 9dp gap) and right so the message centre matches the pill centre.
- Nearby behavior that must remain unchanged: Feedback event lifecycle, timer, event ID dismissal, visual severity colors, localization content, root alert banner and page viewport.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/feedback/LauncherFeedback.kt`
  - `app/src/test/java/com/example/LauncherFeedbackLayoutTest.kt`
  - `app/src/test/java/com/example/CockpitTwelveFixesTest.kt`
  - This change record.
- Summary of the minimal change: Measure a single unbroken copy of the sentence (replace ordinary spaces with non-breaking spaces for measurement only), then give the original displayed text that measured width up to 420dp. Keep the icon, centre-aligned text and balanced side slots. Add layout assertions for Arabic and English growth, one-line complete rendering, centring and external margins. The CI investigation also found that `MediaCard` owns an intentional infinite cover-rotation transition; the MainActivity integration tests now freeze automatic Compose clock advancement, advance finite transitions explicitly, and use a 1ms main-looper drain rather than an unbounded drain while that animation is active.
- Rejected or reverted approach: Intrinsic width, `widthIn(max)` alone and `softWrap=false` did not solve the 55px measurement. Increasing the CI timeout would mask the unbounded Compose/Looper wait and is not used.

## Invariants checked

- [x] Global alert banner position, visibility, count and reserved viewport space: production root shell and alert host unchanged.
- [x] Top strip actions/order and existing navigation rail: production components unchanged.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport: regression test uses `land-hdpi-952x600` and a 634×400dp root.
- [x] Arabic RTL and English LTR message centring and full-line rendering asserted by the new layout test; Persian strings and existing catalog are unchanged.
- [x] Four themes and day/night polarity: no theme or palette changes.
- [x] Six dashboard presets / combined navigation + trip information: dashboard production UI unchanged; existing six-layout media geometry regression remains in place.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions: untouched.
- [x] Vehicle sprite interactions/overlays: untouched.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations: feedback producers and all production route/hardware behavior untouched.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused layout test | `LauncherFeedbackLayoutTest`, API 25 and 36 | Pending on the corrected head. |
| Unit/Robolectric suite | `:app:testDebugUnitTest` | Previous run #1196 on head `0f7d01381153fe9b7bdf3ae0fe8b6f59aaecc961` timed out at 12 minutes. The last test began `CockpitTwelveFixesTest.mediaCardNeverClipsAndKeepsLtrTransportOrderAcrossAllSixLayoutsInRtl`; the test's unbounded Compose/Looper idle wait was the cause under investigation. |
| Android Lint | Build Android APK workflow | Skipped after the unit-test timeout. |
| Debug APK build / verification | Build Android APK workflow | Skipped after the unit-test timeout. |
| PR CI (include run URL and exact head SHA) | [Run #1196](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50820614518), head `0f7d01381153fe9b7bdf3ae0fe8b6f59aaecc961` | Failed by the 12-minute unit-test step timeout; corrected test synchronization is pending a fresh run. |
| Physical head unit | Not performed. | The API 25/36 Robolectric layout assertions do not replace device visual confirmation. |

## Delivery

- Branch: `fix/launcher-feedback-centered-pill-20261221`
- PR: [#191](https://github.com/IsmailAabedah/Quick_Cockpit/pull/191)
- Current PR head SHA: `9f4510ddcc0cfcf490ac8e839b8382e8044f5aff` (validation pending).
- Merge commit SHA: Pending.
- Final main SHA verified: Pending.

## Remaining limitations / follow-up

- Untested behavior: The corrected full CI gate and the physical head-unit rendering.
- Device-specific uncertainty: No API 25 physical head-unit capture or visual confirmation has been performed.
- Known follow-up: Replace the pending validation entries with the exact final run/head and merge SHAs after all gates pass.


- CI investigation update: [Run #1199](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50826604499), exact head `01fa629a1cd7b29badd8d37707112f5aa16f4363`, timed out at 12 minutes. The last test started was `CockpitTwelveFixesTest.neuralArabicVoicePersonasAndSpeedControlsWork`; the current test fix resumes auto-advance after the finite Settings transition before scroll-into-view actions.
