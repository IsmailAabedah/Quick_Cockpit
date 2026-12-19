# Change Record — 2026-12-20: radio secondary actions on a lower row

## Request

- User's requested outcome: Put Save Current Station and Search Stations directly below Previous, Play/Pause and Next, in a second row inside the same button frame; rename the save action to “حفظ المحطة الحالية”.
- Explicitly out of scope: Radio command behavior, tuning/seek logic, favorites persistence, APS scan start/stop logic, station metadata/signlevel parsing, USB/Bluetooth, MCU serial and steering-wheel bindings.

## Starting state and cause

- Current observed behavior: All five radio actions occupied one horizontal transport strip. The deck used a single 48/58/64 dp row, and the 2 secondary actions competed for the same narrow width as seek and play/pause. After the two-row redesign, a 320 dp host window clamped the nominal 342 dp test fixture; the tuner card's compact children consumed more height than remained, so the lower row measured only 16 dp.
- Evidence and root cause: Initial cause: `MediaHubScreen.kt`, `RadioTransportDeck`; five controls were laid out as direct weighted children of one `Row`. Follow-up measured cause: the parent `RadioTab` `Column` placed header, metric, fine-tuning and transport deck sequentially. In the 320 dp host window, the earlier compact sections left only 16 dp for the lower row; `Column` silently constrained the deck's declared 38 dp child. Run #1066 diagnostics showed `row=16dp`, `save=16dp`, `search=16dp`, `frame=60dp`, `tuner=254.67dp`, `viewport=320dp`. The issue was vertical budget exhaustion, not a clickable padding inset.
- Relevant parent/caller/shared-component path: `MainActivity.CockpitRoot` → `CockpitPageViewport` → `MediaHubScreen` → `RadioTab` → `RadioTransportDeck`. The RTL tuner panel fills the measured route height; its sibling is the saved-stations panel.

## Planned result before coding

- Expected before-state: Five equally weighted controls in one row.
- Expected after-state: One rounded frame with Previous / Play-Pause / Next in the upper row and Save Current Station / Search Stations in the lower row; lower controls use horizontal icon/label alignment.
- Layout/behavior budget: Responsive row heights selected from actual viewport metrics (ultra-compact 36/34 dp; compact 40/38 dp; regular 44/42 dp), 2–3 dp inter-row gap, 2 dp inner frame inset, adaptive top spacing. The entire deck and every action must remain within the tuner panel and the actual remaining content viewport, including the 284 dp alert-compressed test viewport.
- Nearby behavior that must remain unchanged: All five callbacks and existing button enabled states, manual seek/tuning, frequency/band, favorites, APS scan lifecycle and radio telemetry; no USB/Bluetooth/CAN/MCU/steering-wheel changes.

## Implementation

- Files changed: `MediaHubScreen.kt`, `MediaHubThemeIntegrationTest.kt`, `PROJECT_MAP.md`, `LESSONS_LEARNED.md`, this change record.
- Summary of the minimal change: Replace the single weighted row with a rounded Column containing two explicit action rows; keep seek/play/next vertical icon/label layout and place save/search in wider horizontal icon/label buttons. Localize the new current-station save label. Then add a second-stage measured-height compact mode inside the tuner card for short host windows: reclaim vertical room from nonessential gaps, frequency/tuning insets and fine-tune dimensions while keeping the source toolbar, readout, station/signal information, tuning controls and both action rows visible. The lower row keeps a 40 dp local height in this case, above 36 host dp after route density scaling.
- Rejected or reverted approach: Do not add a separate card or move controls to the favorites panel; the user's request is specifically a second row inside the existing deck frame.

## Invariants checked

- [x] Alert-reduced content viewport: the 284 dp reduced-viewport geometry test passed across all four themes; banner rendering/count code was not changed.
- [x] Top strip actions/order and existing navigation rail unchanged.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport considered.
- [x] Arabic RTL and supported Arabic, English and Persian labels.
- [x] Four themes and day/night polarity remain unchanged.
- [x] Six dashboard presets / combined navigation + trip information untouched.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions untouched.
- [x] Vehicle sprite interactions/overlays untouched.
- [x] Radio callbacks, source routes, tuning/favorite behavior and neighboring media controls: covered by Compose/Robolectric tests; no USB/Bluetooth/CAN/MCU/steering-wheel integration code changed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused geometry/callback tests | `MediaHubThemeIntegrationTest` normal and 284 dp alert-compressed cases across all four themes | Passed; lower actions retained at least 36 host dp in the short-card case and at least 29 host dp in the ultra-compact case. |
| Unit/Robolectric suite | `:app:testDebugUnitTest`, workflow #1067 | Passed: 445 tests across 83 suites, 0 failures, 0 errors, 0 skipped. |
| Android Lint | `:app:lintDebug`, workflow #1067 | Passed. |
| Debug APK build / verification | `:app:assembleDebug` and Verify APK, workflow #1067 | Passed; APK artifact uploaded as `quick-cockpit-debug-apk` (artifact ID `17332928209`). |
| PR CI (include run URL and exact head SHA) | [Workflow #1067](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50546306663), exact head `904b1638346e5c6e4ba720893c333bec506ac3c8` | All steps succeeded, including test reports, lint, APK build, verification and upload. |
| Physical head unit | Not performed. | API 25 head-unit rendering, actual global alert-banner interaction and physical touch ergonomics remain device-validation items. |

## Delivery

- Branch: `feat/radio-secondary-controls-row-20261220`
- PR: [#172](https://github.com/IsmailAabedah/Quick_Cockpit/pull/172) — merged.
- PR head SHA validated: `904b1638346e5c6e4ba720893c333bec506ac3c8`
- Merge commit SHA: `092af6aae8983a46052a30315ff19a103d7bef3d`
- Main code merge SHA verified: `092af6aae8983a46052a30315ff19a103d7bef3d`

## Remaining limitations / follow-up

- Untested behavior: Physical display and touch behavior on the actual API 25 head unit. Software geometry tests passed for the measured-height short-card case and the 284 dp ultra-compact notification viewport across all four themes.
- Device-specific uncertainty: Actual API 25 head-unit touch ergonomics and physical notification-banner rendering remain unverified.
- Known follow-up: Physical head-unit verification only; the exact-head CI gate is complete and PR #172 is merged.
