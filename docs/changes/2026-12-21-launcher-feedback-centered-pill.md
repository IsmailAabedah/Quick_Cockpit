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

- Intrinsic-width and whole-paragraph measurements in the Robolectric Compose environment consistently returned only the widest Arabic word (55–63 physical pixels) for a multiword sentence. The Surface consequently stayed at its 180dp minimum and the displayed long phrase was clipped.
- The earlier Android Paint measurement was not an acceptable substitute for the actual font/layout path used by Compose; it returned the same under-sized value in CI.
- The current implementation shapes each whitespace-delimited word run through the same Compose TextMeasurer and separately preserves every whitespace run using non-breaking spaces. The word advances are then summed, capped at 420dp, and used for the real Text width. This avoids asking Compose/Robolectric for the intrinsic width of a multiword Arabic paragraph in one operation.

### Text centring

- Run #1202 measured the short-message Text bounds centre at 332px while the pill centre was 352.5px (20.5px displacement). A wrapping Row inside a Surface with a minimum width did not guarantee that the Row's content occupied the Surface's full width; the side spacers therefore did not centre the text against the actual pill bounds.
- The current implementation computes the pill width explicitly, creates an inner Box at the exact content width, centres the Text against that Box, and places the icon in the logical-start slot. The icon no longer participates in the centring calculation.

### CI test synchronisation

- `MediaCard` runs an intentional `rememberInfiniteTransition` rotation while media is playing.
- `performClick()`, `performScrollTo()` and `waitForIdle()` can wait for global Compose idleness. That condition cannot occur while the Dashboard hosts a playing `MediaCard`.
- `SettingsRedesignTest` hid the screensaver, restored automatic test-clock advancement, and then invoked its first Dashboard-to-Settings semantics click. If a prior test left Bluetooth playback active, the Dashboard still had the infinite cover rotation and that click never returned. Run #1202 stopped at this test immediately after the setup markers.
- The affected test now freezes the Compose clock before Dashboard semantics actions, advances the finite route transition explicitly, and restores automatic advancement only after Settings has replaced the Dashboard.

## Implementation and geometry

- Preserve the existing 13sp semi-bold message, 18dp icon, 9dp icon/text gap, 13dp internal horizontal padding, 8dp vertical padding, and 8dp external horizontal inset.
- The message width is capped at 420dp. The pill width is `messageWidth + 80dp`, clamped to 180–500dp. This reserves 27dp on both logical sides of the centred message and 26dp for inner surface padding.
- On short messages, the icon's logical-start inset is increased within the reserved 27dp side slot. On long messages the inset reaches zero, leaving the icon and its 9dp gap adjacent to the text.
- The feedback host remains an overlay: no production change to `MainActivity`, Dashboard sizing, notification banner, navigation rail, alert semantics, CAN, Bluetooth, MCU or vehicle integrations.

## Regression coverage

- `LauncherFeedbackLayoutTest`: API 25 and 36; 952×600 landscape (634×400dp fixture); short/long Arabic and English; pill growth; one-line completeness; no overflow; message-centre equality; outer margins.
- `CockpitTwelveFixesTest`: six Dashboard layouts, media geometry, media hub and Settings voice controls; freeze/resume handling around the infinite MediaCard rotation.
- `SettingsRedesignTest`: the Day/Night + digital gauge + reset-confirmation flow now explicitly pauses the clock while Dashboard is composed and advances route frames manually.

## CI history

- Run #1196, head `0f7d01381153fe9b7bdf3ae0fe8b6f59aaecc961`: 12-minute unit-test timeout in the media-card test due to an unbounded idle wait around the infinite rotation.
- Run #1198, head `da40841f5ed9a5c35656c037117e3dab1c43db06`: the hang was removed, but frozen-clock route/search predicates did not advance frames; two navigation tests failed.
- Run #1199, head `01fa629a1cd7b29badd8d37707112f5aa16f4363`: timeout in the voice-settings test because the frozen clock remained active during Settings scrolling.
- Run #1200, head `fb5b5fc7f46fac94de0cf978c5d6efacc4087315`: media and voice-settings tests passed; Arabic pill-width assertion still failed at 63px.
- Run #1201, head `1700803279391bd9bfc6ce158d5032ed0f55b8eb`: Android Paint measurement still returned 63px.
- Run #1202, head `eb4da6fb2f7eba2d4ded351a0a1ac81a5ebbf34d`: the centring assertion failed (352.5px expected, 332px actual); the long Arabic pill remained 270px with a 55px Text layout. The same run later timed out in `SettingsRedesignTest.separatedDayNightAndGaugeStyleUpdateDashboardAndResetRequiresConfirmation`, after the setup markers and before the first route click returned.
- Current PR head: pending validation of the word-run width, explicit Box geometry and Settings test-clock correction.
- Android Lint and APK build/verification: not yet run on a passing unit-test head.
- Physical head-unit appearance: not tested. Robolectric geometry does not prove physical API 25 rendering.

## Delivery

- PR: [#191](https://github.com/IsmailAabedah/Quick_Cockpit/pull/191)
- Branch: `fix/launcher-feedback-centered-pill-20261221`
- Merge SHA: pending. Merge only after the complete workflow succeeds for the exact final PR head.
