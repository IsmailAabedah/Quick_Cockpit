# Change Record — 2026-12-21: balance home speed gear strip

## Request

- User's requested outcome: visually balance the top and bottom clearance around the P/R/N/D/S gear strip in the home speed tile by lowering it a very small amount, and verify the gear labels' bold emphasis.
- Explicitly out of scope: changing the speed gauge, card dimensions, 32dp gear-surface height, CAN decoding, gear mapping, other gear-strip callers, or other dashboard modules.

## Starting state and cause

- Current observed behavior: the home speed tile renders the gear strip in a fixed 32dp surface in both circular and non-circular gauge layouts.
- Evidence and root cause: SpeedHomeTile in PremiumHomeDashboard.kt passes a full-size modifier to GearSelectorStrip; the component's home-tile call sites already enable boldLabels = true. The surface and child row remain the same measured size, but the complete strip artwork needs a 1dp downward visual correction to balance its perceived vertical clearance.
- Relevant parent/caller/shared-component path: PremiumHomeDashboard → HomeModuleTile("speed") → SpeedHomeTile → GearSelectorStrip → CockpitMetricSurface.

## Planned result before coding

- Expected before-state: gear strip appears slightly high within its allocated area.
- Expected after-state: gear strip is visually lowered by 1dp in both speed-gauge modes, with no change to its measured 32dp surface or other layout dimensions.
- Layout/behavior budget: exactly +1dp visual y-offset at the two SpeedHomeTile call sites; keep RTL, equal-width gear cells, P/R/N/D/S ordering, active-state colors, boldLabels, and existing compact typography.
- Nearby behavior that must remain unchanged: gauge size/position, all other gear-strip instances, CAN state and gear mapping, card layout, alert-compressed viewport behavior.

## Implementation

- Files changed: app/src/main/java/com/example/ui/screens/PremiumHomeDashboard.kt.
- Summary: apply Modifier.offset(y = 1.dp) only to the GearSelectorStrip instances owned by the home speed tile (circular and non-circular branches). No shared component defaults or other call sites changed.
- Rejected or reverted approach: changing the 32dp surface height or card padding would affect neighboring geometry and is unnecessary.

## Invariants checked

- [x] Global alert banner position and reserved viewport space remain untouched.
- [x] Top strip actions and navigation rail remain untouched.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport: the measured gear surface remains 32dp.
- [x] Arabic RTL and supported numeral behavior remain untouched.
- [x] Four themes use the same local 1dp correction; theme tokens and day/night polarity remain unchanged.
- [x] Six dashboard presets and combined navigation/trip information remain untouched.
- [x] CAN, freshness, warning semantics and live/stale/unavailable distinctions remain untouched.
- [x] Vehicle sprite interactions/overlays remain untouched.
- [x] Existing callbacks, route behavior, neighboring controls and hardware integrations remain untouched.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | Not added; run existing full unit/Robolectric suite | Pending |
| Unit/Robolectric suite | Build Android APK workflow #1140 | Pending |
| Android Lint | Build Android APK workflow #1140 | Pending |
| Debug APK build / verification | Build Android APK workflow #1140 | Pending |
| PR CI | https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50747380753 (head 61bb7c4b51e222b6234052bdcd00da2a41c2c7f9) | In progress at record creation |
| Physical head unit | Not performed | Not performed |

## Delivery

- Branch: fix/home-speed-gear-strip-balance
- PR: https://github.com/IsmailAabedah/Quick_Cockpit/pull/186
- PR head SHA validated: Pending
- Merge commit SHA: Pending
- Final main SHA verified: Pending

## Remaining limitations / follow-up

- Physical API 25 head-unit appearance and touch behavior remain unverified.
- CI geometry tests do not replace a real display inspection.