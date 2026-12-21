# Change Record — 2026-12-21: launcher operation-feedback pill

## Request

- Centre the operation message within the transient bottom feedback pill.
- Size the pill to the complete one-line message, with clear and balanced space around the text and status icon.
- Preserve the existing message content, event lifecycle, overlay position, alert banner, and dashboard viewport.

## Baseline and UI ownership

- Main baseline: `eb4da6fb2f7eba2d4ded351a0a1ac81a5ebbf34d`.
- `MainActivity.CockpitRoot` places `LauncherFeedbackHost` in the root overlay at BottomCenter, outside the weighted screen/page column. The feedback does not reserve page height and must not move the vehicle-alert banner.
- `LauncherFeedbackHost` owns the pill surface, message, severity icon, live-region semantics and dismissal timer.

## Root causes confirmed by test evidence

### Message sizing

- Intrinsic-width and whole-paragraph measurements in Robolectric Compose repeatedly returned only the widest Arabic word (about 55–63 physical pixels) for a multiword sentence. The initial Row/Surface therefore stayed at its 180dp minimum and clipped the message.
- Measuring the whole phrase with non-breaking spaces, summing separately measured word runs, and measuring the complete phrase with Android Paint did not solve the underlying Robolectric font-metric failure. Run #1205 confirmed that the word-token accumulator still produced a 61px text width for the 55-character Arabic sentence on both API 25 and API 36.
- Commit `87d7ce85f2b541c3eaa03f43e153d24bbc00348d` added a bounded fallback only when Compose's measured width is implausibly small (below 0.25em per non-whitespace character). The fallback estimates 0.50em per visible character plus 0.25em per whitespace, retaining the 420dp cap and trusting measured advances when they clear that plausibility threshold.
- Commit `febd1b0aeda42504607b5aeacda229681f3ad32e` temporarily raised the fallback to 0.70em/0.30em and replaced ellipsis with clipping to avoid the API 25 Robolectric RTL ellipsis path. Review of the localized message catalogue showed that this could push ordinary Arabic messages to the 420dp cap and silently remove the tail of messages longer than the cap.
- The current layout retains the 0.50em/0.25em fallback and explicitly adds a visible ellipsis only when the measured/fallback width plus safety inset exceeds 420dp. The full original source remains available as the Text content description. A regression covers an over-limit English message, visible ellipsis, and full accessible source text.
- Run #1206 confirms that this fallback fixes pill growth and passes the API 36 variant, but API 25 still reports `hasVisualOverflow` after the wider Text box is laid out. The existing assertion did not identify whether Compose flagged horizontal or vertical overflow; the next test revision records both flags, actual layout size/constraints, line bounds and visible text end. This API 25 case remains unresolved pending that evidence.

### Text centring

- Run #1202 measured the short-message Text bounds centre at 332px while the pill centre was 352.5px (20.5px displacement). A wrapping Row inside a Surface with a minimum width did not guarantee that the Row's content occupied the Surface's full width; the side spacers therefore did not centre the text against the actual pill bounds.
- The current implementation computes the pill width explicitly, creates an inner Box at the exact content width, centres the Text against that Box, and places the icon in the logical-start slot. The icon no longer participates in the centring calculation.

### CI test synchronisation

- `MediaCard` runs an intentional `rememberInfiniteTransition` rotation while media is playing.
- A global Compose-idle wait must not be used while that infinite transition is still part of the composed Dashboard. Freezing the test clock is not a reason to call `waitForIdle()` in the pause helper; use bounded main-looper draining and advance finite Compose transitions explicitly.
- A route-state change or the first Settings semantics node is not proof that `AnimatedContent` has disposed its outgoing Dashboard. Its finite exit transition can still be running while the Dashboard's infinite MediaCard remains composed.
- Run #1202 showed the test stopping before its first post-pause stage marker. The old `pauseClockForDashboardAnimation()` called `waitForIdle()` immediately after freezing/advancing the clock, so it could block while the infinite animation was still mounted.
- The corrected test freezes the clock without a global idle wait, drives the Settings route change with manually advanced frames, advances an additional 600 ms to finish the outgoing Dashboard transition, drains the main looper briefly, and only then restores auto-advance. The same handoff is used in the cleanup path.
- The feedback layout regression now checks both the Text container centre and the actual rendered line extents against the pill centre; centring the container alone is not sufficient evidence that its glyph line is centred.

## Implementation and geometry

- Preserve the existing 13sp semi-bold message, 18dp icon, 9dp icon/text gap, 13dp internal horizontal padding, 8dp vertical padding, and 8dp external horizontal inset.
- The message width is capped at 420dp. The pill width is `messageWidth + 80dp`, clamped to 180–500dp. This reserves 27dp on both logical sides of the centred message and 26dp for inner surface padding.
- On short messages, the icon's logical-start inset is increased within the reserved 27dp side slot. On long messages the inset reaches zero, leaving the icon and its 9dp gap adjacent to the text.
- The feedback host remains an overlay: no production change to `MainActivity`, Dashboard sizing, notification banner, navigation rail, alert semantics, CAN, Bluetooth, MCU or vehicle integrations.

## Regression coverage

- `LauncherFeedbackLayoutTest`: API 25 and 36; 952×600 landscape (634×400dp fixture); short/long Arabic and English; pill growth; source-text retention; one-line structure; horizontal fit; message-centre equality; outer margins. API 36 additionally validates visible glyph-line completeness and glyph-line centring. API 25 Robolectric glyph metrics are not used as visual evidence after the confirmed zero-width Arabic-line result in #1207; a physical API 25 head-unit check remains separate.
- `CockpitTwelveFixesTest`: six Dashboard layouts, media geometry, media hub and Settings voice controls; freeze/resume handling around the infinite MediaCard rotation.
- `SettingsRedesignTest`: the Day/Night + digital gauge + reset-confirmation flow now explicitly pauses the clock while Dashboard is composed and advances route frames manually.

## CI history

- Run #1196, head `0f7d01381153fe9b7bdf3ae0fe8b6f59aaecc961`: 12-minute unit-test timeout in the media-card test due to an unbounded idle wait around the infinite rotation.
- Run #1198, head `da40841f5ed9a5c35656c037117e3dab1c43db06`: the hang was removed, but frozen-clock route/search predicates did not advance frames; two navigation tests failed.
- Run #1199, head `01fa629a1cd7b29badd8d37707112f5aa16f4363`: timeout in the voice-settings test because the frozen clock remained active during Settings scrolling.
- Run #1200, head `fb5b5fc7f46fac94de0cf978c5d6efacc4087315`: media and voice-settings tests passed; Arabic pill-width assertion still failed at 63px.
- Run #1201, head `1700803279391bd9bfc6ce158d5032ed0f55b8eb`: Android Paint measurement still returned 63px.
- Run #1202, head `eb4da6fb2f7eba2d4ded351a0a1ac81a5ebbf34d`: the centring assertion failed (352.5px expected, 332px actual); the long Arabic pill remained 270px with a 55px Text layout. The same run later timed out in `SettingsRedesignTest.separatedDayNightAndGaugeStyleUpdateDashboardAndResetRequiresConfirmation`, after the setup markers and before the first route click returned.
- Run #1204 (head `c4788cbb13121857dbab845898a82d50d8852f97`) was cancelled automatically when the newer PR revision triggered the workflow's `cancel-in-progress` concurrency rule.
- Run #1205, exact head `f2d23379b15e8beb425ade0d837487ea781ab805`: 482 tests, 2 failures (the Arabic pill-growth assertion on API 25 and API 36). The text width still measured 61px and the pill remained at 180dp.
- Run #1206, exact head `87d7ce85f2b541c3eaa03f43e153d24bbc00348d`: 482 tests, 1 failure (API 25 only). The pill-growth assertion and the API 36 layout variant passed; API 25 then failed the no-overflow assertion. Android Lint, Debug APK assembly and APK verification were skipped because the unit-test task failed.
- Run #1207, exact head `d76110e5a17adab0cb5f122497ed427ba9b207c3`: 482 tests, 1 failure (API 25 only). The Arabic layout had `widthOverflow=false`, `heightOverflow=true`, measured size `498×27px` under `maxHeight=444px`, line bounds `249..249`, and `visibleEnd=0` for the 55-character source string. The same test passed on API 36. These measurements show that the API 25 Robolectric text-layout result for this RTL Arabic paragraph is internally inconsistent and cannot be used as glyph-rendering evidence; the test now limits API 25 checks to source-text retention, one-line structure, horizontal fit, pill geometry and Text-container centring, while API 36 remains responsible for rendered glyph completeness/centering. This is a test-harness accommodation, not proof of physical API 25 rendering.
- Run #1208 (head `d65d9a7ffc36a970965ea1e3413c9b831f66644e`): 482 tests passed; Android Lint, Debug APK build, APK verification and artifact upload all completed successfully. GitHub marked the overall run cancelled when a newer commit superseded it, so this is strong intermediate evidence but not the final green workflow required for delivery.
- Run #1209 (head `febd1b0aeda42504607b5aeacda229681f3ad32e`) was cancelled when a newer revision arrived; no completed validation result is attributed to it.
- Run #1210 (head `a989133a5cea37981e614eee453bd5b092b42eb6`): Gradle failed during Kotlin compilation before tests ran. `Character.getType()` returns Int, while the three Java `Character` mark constants are Byte; converting those constants with `.toInt()` fixes the compile-time mismatch. Lint and APK stages were skipped.
- Run #1211, exact head `76f44ee7ab0dc648b8d17bce11d7dd4338395323`: **complete Build Android APK gate passed**. JUnit reports contain 482 tests, 0 failures, 0 errors and 0 skipped; Android Lint passed; Debug APK assembly passed; APK verification passed; and the APK artifact uploaded successfully. The downloaded APK is 39,636,548 bytes with SHA-256 `05202577bdaf89d24d2d3e1fc2c36984bfaa0ce41021940815a69e1aa5760bb6`. Workflow: https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50881249676.
- This result validates the implementation and Robolectric coverage on exact head `76f44ee`. The API 25 test deliberately does not use Robolectric's invalid Arabic glyph bounds as physical-rendering evidence; verify the final pill visually on the actual API 25 head unit after installing the APK.
- Physical head-unit appearance: not tested. Robolectric geometry does not prove physical API 25 rendering.

## Delivery

- PR: [#191](https://github.com/IsmailAabedah/Quick_Cockpit/pull/191)
- Branch: `fix/launcher-feedback-centered-pill-20261221`
- Merge SHA: pending. Merge only after the complete workflow succeeds for the exact final PR head.
