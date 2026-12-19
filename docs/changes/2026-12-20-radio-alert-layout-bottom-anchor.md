# Change Record — 2026-12-20: radio action deck bottom anchor and alert compression

## Request

- User requested that Save Current Station and APS Search sit close to the lower edge of the tuner-card frame in the normal state, with equal left/right/bottom margins.
- When the global vehicle alert reduces route height, both secondary actions must remain visible and usable; no radio-page controls should be dropped.
- Out of scope: radio behavior/callback changes, APS scan semantics, favorites storage, source selection, CAN/MCU, USB/Bluetooth and steering-wheel integrations.

## Starting state and cause

- The tuner card composed the header, frequency/metadata, fine-tuning panel and `RadioTransportDeck` sequentially in one `Column` without a weighted region. When content was shorter, the deck did not consume the spare space at the bottom. When the measured card became too short, earlier controls consumed the vertical budget before the lower action row.
- `tightRadioLayout` was disabled whenever `CockpitViewportMetrics.isUltraCompactHeight` was true, even if the tuner card's own measured interior was below 280 dp. The global alert reduces route height through `MainActivity.CockpitRoot` → `VehicleAlertCenterHost` → `CockpitPageViewport`; the screen therefore must use its actual remaining constraints.
- Relevant path: `MainActivity.CockpitRoot` reserves the banner above `CockpitPageViewport`; `CockpitPageViewport` publishes measured route metrics and applies compact density; `MediaHubScreen` reserves its source toolbar; `RadioTab` measures the tuner card with `BoxWithConstraints`; `RadioTransportDeck` owns the two existing action rows.

## Planned result before coding

- Normal state: the action frame is anchored at the bottom of the tuner card; its left, right and bottom insets equal the card's uniform content inset.
- Alert state: the deck remains fully visible and fixed at the bottom; the adjustment panel receives the remaining height and may scroll internally only when its content cannot fit.
- Preserve the header, frequency readout, station/signal metadata, fine-tuning controls, primary transport row and secondary action row.
- Keep RTL ownership/order, all four themes, existing touch targets and callbacks.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/screens/MediaHubScreen.kt`
  - `app/src/test/java/com/example/MediaHubThemeIntegrationTest.kt`
- The tuning panel is now the weighted, internally scrollable region. The existing two-row transport deck remains its fixed sibling after that region, so the deck consumes the card's lower content edge rather than floating above unused space.
- The second-stage compact tuner mode now depends on the measured tuner-card interior being below 280 dp, including when route metrics are ultra-compact.
- Regression tests assert equal left/right/bottom frame insets in the regular layout and exercise a 240 dp compressed route viewport across all four themes. They verify the deck and both rows stay inside the card/viewport, touch targets remain usable, the fine-tuning region can scroll to its last control, and the deck does not move while that region scrolls.
- No radio behavior, repository, parser, data model, command, USB/Bluetooth, CAN/MCU or steering-wheel code was changed.

## Invariants checked

- [x] Global alert banner remains in the root shell and still reserves route viewport height.
- [x] Top strip actions/order and existing navigation rail are unchanged.
- [x] Compact head-unit responsive metrics and measured viewport remain the sizing source.
- [x] Arabic RTL and existing Arabic/English/Persian button labels are preserved.
- [x] Four themes are covered by the radio layout regression tests.
- [x] CAN signals, live/stale states and warning semantics are untouched.
- [x] Vehicle sprite interactions/overlays are untouched.
- [x] Existing radio callbacks, APS start/stop behavior, tuning/seek logic, favorites persistence, metadata parsing and neighboring media tabs are unchanged.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused layout regression | `MediaHubThemeIntegrationTest` in `:app:testDebugUnitTest` | Passed in all four themes, including normal and alert-compressed cases. |
| Unit/Robolectric suite | Build Android APK workflow #1069, attempt 2 | Passed. The first attempt timed out in an unrelated SettingsRedesign test; the retry passed, including that same test. |
| Android Lint | Build Android APK workflow #1069, attempt 2 | Passed. |
| Debug APK build / verification | Build Android APK workflow #1069, attempt 2 | Build passed; APK verification passed. |
| Artifact upload | Build Android APK workflow #1069, attempt 2 | Unit-test reports and Debug APK uploaded successfully. |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50549160640 — exact head `5b89c4f4a4872f263077907c4b49f0de40993024`, attempt 2 | All required stages passed. |
| Physical head unit | ZhongHong API 25 head unit | Not performed; automated Compose/Robolectric evidence does not establish physical display/touch validation. |

## Delivery

- Branch: `fix/radio-alert-layout-bottom-anchor`
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/173
- PR head SHA validated: `5b89c4f4a4872f263077907c4b49f0de40993024`
- Merge commit SHA: `00d71346bb6378dede791061065a0001c4b3289a`
- Main SHA verified at application merge: `00d71346bb6378dede791061065a0001c4b3289a`

## Remaining limitations / follow-up

- Actual rendered spacing, touch feel and behavior with the live alert banner on the physical API 25 head unit remain unverified.
- In the most severely constrained test viewport, fine-tuning content remains reachable through the adjustment region's own scroll; the two-row action deck remains pinned and visible.