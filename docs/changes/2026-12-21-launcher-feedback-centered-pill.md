# Change Record — 2026-12-21: launcher feedback pill sizing and centering

## Request

- Center the message inside the transient operation-feedback pill.
- Size the pill to the actual one-line message width, with balanced side insets and a safe maximum width.
- Preserve the feedback host as a non-layout overlay. Do not affect the global vehicle-alert banner or route viewport.

## Baseline and dependency path

- Main baseline: `82101d6e2ebd4c68e57366c7ff6825822102c739`.
- Actual shell path: `MainActivity.CockpitRoot` places `LauncherFeedbackHost` in the root `Box`, aligned BottomCenter and outside the weighted route/page column. The optional bottom padding is applied at the call site.
- The host path is `AnimatedVisibility` → `Surface` → padded `Row` → 18dp status icon, 9dp gap, message `Text`, and a balancing 27dp trailing slot. The surface has a 180dp minimum and 500dp maximum; the message is capped at 420dp.
- Before-state: the Surface stayed at the 180dp minimum for both short and long Arabic messages. The status icon also shifted the visual message centre away from the pill centre.

## Root cause established from CI measurements

- The earlier approach tried intrinsic width, non-breaking-space measurement, `Layout.getDesiredWidth`, and Android `TextPaint.measureText`, then assigned that separate measurement as a fixed Compose `Text` width.
- Across those attempts, CI repeatedly measured the long Arabic phrase at only 55–63px. With the 1.5 density, that is roughly 37–42dp. The row's fixed side slots and 26dp horizontal padding still left the total below the Surface's 180dp minimum, so the pill never grew.
- The underlying design defect was measuring the phrase outside the actual Compose text layout and then treating that value as the rendered width. The measurement did not match the Arabic shaping/line calculation used by Compose; subsequent modifiers could not correct the undersized input.
- The CI workflow had a separate test-harness issue: the dashboard MediaCard has an intentional infinite cover rotation. Global Compose-idle waits and unbounded main-looper drains could wait forever. Freezing the test clock fixed that wait, but it also had to be resumed after leaving the dashboard for Settings scrolling to work.

## Current implementation

- Measure the actual Compose text layout using `rememberTextMeasurer` with the exact message style, current `LayoutDirection`, one line, no wrapping, and the real 420dp maximum constraint.
- Derive the message width from `TextLayoutResult.getLineRight(0) - getLineLeft(0)`. When Compose reports visual overflow at the cap, keep the 420dp cap and let the displayed Text use one-line ellipsis.
- Keep the measured width and the visible Text in the same Compose font/layout system. Keep equal 27dp leading/trailing visual slots around the text so the text's centre coincides with the pill centre.
- Keep the test-only animation handling narrow: freeze while the infinite Dashboard media rotation exists, advance finite route transitions, then resume auto-advance after Settings has replaced the Dashboard.

## Regression coverage

- `LauncherFeedbackLayoutTest`: API 25 and 36, 952×600 landscape / 634×400dp root. It asserts growth from short to long Arabic and English messages, one-line complete visibility, no visual overflow, centred line and outer horizontal margins.
- `CockpitTwelveFixesTest`: preserves the six-layout media geometry, Bluetooth media hub, Settings search/voice controls and surrounding assertions while preventing non-terminating idle waits.

## Invariants preserved

- No change to feedback event policy, event lifetime, deduplication, dismissal callback, priority colors or localized messages.
- No change to `MainActivity` overlay placement, root shell, route viewport, vehicle-alert banner, rail or touch targets.
- No changes to dashboard content, four themes, six layouts, CAN/vehicle data, Bluetooth/MCU paths or factory integrations.
- No new dependency or API above the Android 7.1.2 / API 25 target.

## CI history and current validation

- Run #1196, head `0f7d01381153fe9b7bdf3ae0fe8b6f59aaecc961`: timed out at the 12-minute unit-test limit in the media-card test due to continuous animation/global-idle waiting.
- Run #1198, head `da40841f5ed9a5c35656c037117e3dab1c43db06`: no timeout, but two navigation/settings wait predicates failed to advance Compose frames and the feedback width remained 55px.
- Run #1199, head `01fa629a1cd7b29badd8d37707112f5aa16f4363`: timed out in the voice-settings test because the frozen clock was still active during Settings scroll-into-view.
- Run #1200, head `fb5b5fc7f46fac94de0cf978c5d6efacc4087315`: the media and voice-settings tests passed after advancing route frames and resuming auto-advance for Settings. The only remaining unit-test failures were the Arabic pill width assertions; the computed text width stayed 63px.
- Run #1201, head `1700803279391bd9bfc6ce158d5032ed0f55b8eb`: the same width failure persisted after switching to Android Paint measurement; CI still reported 63px and the pill remained at 180dp.
- Current PR head: `PENDING`. The Compose-native constrained line measurement is the next implementation under validation.
- Lint/APK verification: not yet run on a passing unit-test head.
- Physical head-unit confirmation: not performed. Robolectric layout assertions do not prove physical API 25 font rasterization or visual appearance.

## Delivery

- PR: [#191](https://github.com/IsmailAabedah/Quick_Cockpit)
- Branch: `fix/launcher-feedback-centered-pill-20261221`
- Merge SHA: pending. Do not merge until the successful workflow run matches the exact current PR head SHA.
