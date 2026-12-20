# Change Record — 2026-12-20: premium opaque screensaver backgrounds

## Request

- Redesign all screensaver styles to look more like a modern premium automotive display.
- Remove the dark central-disc appearance and restore the original translucent center so the cockpit beneath remains faintly visible.
- Keep the screensaver's dismiss gesture, live information, language/number formatting, four theme profiles and user-selected content visibility.

## Baseline and verified cause

- Baseline: 1f848a9e1a3810b09b8be0f8ed105632a1e04e9.
- ScreensaverOverlay is composed above the existing cockpit shell in MainActivity.CockpitRoot; its radial background can reveal the launcher beneath when the gradient center has alpha below 1.
- Commit 509275f7f7b65fe632661128d158272c511293f3 added an extra opaque Color(0xFF02060C) background directly beneath the radial gradient. The earlier implementation at 51cea280a8cc49f8fcb49935365f8457e18cadf0 had no such opaque base. The extra layer prevented the intended center translucency and made the center read as a dark filled disc; the current composable contains no separate circular widget.
- The screen also used low-contrast text and plain chip/card treatments, with little visual hierarchy between the clock, vehicle data and media information.
- The `main` baseline also retained the previously observed flaky `SettingsRedesignTest` pattern: asynchronous state waits drained the main looper with unbounded `ShadowLooper.idle()` while MainActivity could still compose its infinite-animation screensaver. PR #174 already contains a validated test-only correction for this root cause; that narrow correction is carried into this branch so unrelated settings tests cannot randomly block validation of the screensaver UI.

## Implementation

- Replaced the previous translucent radial backdrop with four fully opaque, low-luminance profile backgrounds. Each profile has its own dark identity and bright accent: sapphire/champagne, graphite/race red, warm titanium/gold, and cool silver/steel. The initial pixel-capture regression test failed inside Robolectric's WindowCapture.forceRedraw (2-second ComposeTimeoutException), not in application rendering. Replaced it with a deterministic test of the exact radial-stop colors consumed by the production Brush for all four profiles and both ends of the glow clamp; this avoids unsupported Android-window capture while guarding the central alpha contract.
- Redesigned the header, digital clock hierarchy, accent rule, compact metric chips and glass-like vehicle/media panels with rounded-rectangle geometry. No centered circular plate, black disc, circular mask or circle decoration is introduced.
- Refined the three existing styles independently: Minimal remains clock/date focused; Digital centers the clock and optional quick metrics; Luxury uses a balanced split clock/vehicle composition with a separate media strip.
- Retained the existing four profile color families, three ScreensaverStyle values, Arabic/Persian/English labels where applicable, speed/temperature formatting, trip summary, media state, one-second clock refresh and tap-to-dismiss behavior.

## Scope and invariants

- Application behavior changes remain limited to ScreensaverOverlay.kt. Test/CI reliability changes are confined to SettingsRedesignTest.kt and `.github/workflows/build-apk.yml`, plus documentation.
- No changes to screensaver activation/idle policy, settings persistence, brightness policy, MainActivity overlay order, cockpit backdrop, theme selection, vehicle-state data, media transport, audio, CAN, MCU, USB, Bluetooth, navigation or touch-feedback behavior. The separate test fix only changes Robolectric setup/waits; it does not change production screensaver behavior.
- No new dependencies or Android APIs are introduced; target remains compatible with the Android 7.1.2 / API 25 head unit.

## Validation actually completed

- Source/history review: completed against main baseline 1f848a9e1a3810b09b8be0f8ed105632a1e04e9.
- Focused screensaver test: a first CI attempt exposed a test-harness limitation in captureToImage/WindowCapture under Robolectric; the test now verifies the exact production gradient-stop values without capturing a window. Re-run pending on the corrected exact head.
- Initial exact-head run #1076 on 225270f9f01c64f24cc9604c170567c96cd6306e: 446 tests across 83 suites; exactly one failure, the new screensaver pixel-capture test; all other tests passed. Android Lint and Debug APK build passed; APK verification/upload were skipped because the unit-test gate failed. Corrected exact-head full CI is pending.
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


## Owner clarification and revised design direction

- The owner explicitly rejected a transparent center and clarified that the screensaver must not show the launcher underneath. This newer instruction replaces the earlier request to restore transparency.
- The background is now a solid, opaque layered gradient with restrained metallic contours near the edges and a quiet dark field behind the central clock. The decorative strokes are composited over an already-opaque base; they do not expose the launcher.
- Vehicle/media panels and chips use fully opaque dark profile surfaces rather than letting the backdrop bleed through. The clock, date, trip and status text retain high contrast.
- Removed continuous background glow animation to avoid visual distraction and unnecessary repeated rendering. Time updates and tap-to-dismiss remain unchanged.
