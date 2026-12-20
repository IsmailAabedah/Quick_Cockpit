# Change Record — 2026-12-20: premium translucent screensaver redesign

## Request

- Redesign all screensaver styles to look more like a modern premium automotive display.
- Remove the dark central-disc appearance and restore the original translucent center so the cockpit beneath remains faintly visible.
- Keep the screensaver's dismiss gesture, live information, language/number formatting, four theme profiles and user-selected content visibility.

## Baseline and verified cause

- Baseline: 1f848a9e1a3810b09b8be0f8ed105632a1e04e9.
- ScreensaverOverlay is composed above the existing cockpit shell in MainActivity.CockpitRoot; its radial background can reveal the launcher beneath when the gradient center has alpha below 1.
- Commit 509275f7f7b65fe632661128d158272c511293f3 added an extra opaque Color(0xFF02060C) background directly beneath the radial gradient. The earlier implementation at 51cea280a8cc49f8fcb49935365f8457e18cadf0 had no such opaque base. The extra layer prevented the intended center translucency and made the center read as a dark filled disc; the current composable contains no separate circular widget.
- The screen also used low-contrast text and plain chip/card treatments, with little visual hierarchy between the clock, vehicle data and media information.

## Implementation

- Removed the opaque underlay and retained a theme-aware radial vignette whose center is translucent; added a regression test that samples a rendered pixel over a known magenta underlay.
- Redesigned the header, digital clock hierarchy, accent rule, compact metric chips and glass-like vehicle/media panels with rounded-rectangle geometry. No centered circular plate, black disc, circular mask or circle decoration is introduced.
- Refined the three existing styles independently: Minimal remains clock/date focused; Digital centers the clock and optional quick metrics; Luxury uses a balanced split clock/vehicle composition with a separate media strip.
- Retained the existing four profile color families, three ScreensaverStyle values, Arabic/Persian/English labels where applicable, speed/temperature formatting, trip summary, media state, one-second clock refresh and tap-to-dismiss behavior.

## Scope and invariants

- Only ScreensaverOverlay.kt and its focused integration test are modified by the application change.
- No changes to screensaver activation/idle policy, settings persistence, brightness policy, MainActivity overlay order, cockpit backdrop, theme selection, vehicle-state data, media transport, audio, CAN, MCU, USB, Bluetooth, navigation or touch-feedback behavior.
- No new dependencies or Android APIs are introduced; target remains compatible with the Android 7.1.2 / API 25 head unit.

## Validation actually completed

- Source/history review: completed against main baseline 1f848a9e1a3810b09b8be0f8ed105632a1e04e9.
- Focused screensaver test: pending exact-head CI.
- Full unit/Robolectric suite, Android Lint, Debug APK build, APK verification and artifact upload: pending exact-head CI.
- Physical head unit visual/touch validation: Not performed.

## Delivery

- Branch: ui/premium-transparent-screensaver
- PR: pending.
- PR head SHA validated: pending.
- Merge commit SHA: not merged.
- Final main SHA verified: not applicable.

## Remaining limitations / follow-up

- The center remains intentionally translucent, so underlying cockpit content may be visible behind central clock content as it was in the original design.
- Physical API 25 rendering, actual sunlight visibility and touch feel remain unverified until installed on the head unit.
