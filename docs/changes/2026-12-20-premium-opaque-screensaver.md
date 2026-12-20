# Change Record — 2026-12-20: premium opaque screensaver redesign

## Request

- Redesign the three screensaver styles so they look like a modern premium automotive display.
- Use a fully opaque, attractive background. The launcher underneath must never show through.
- Avoid a flat black centre or a large black circular plate, and preserve clear reading of the clock, date and vehicle/media information.
- Preserve the existing theme identities, live information, language/number formatting, visibility settings and tap-to-dismiss behavior.

## Baseline and root-cause review

- Main baseline: `1f848a9e1a3810b09b8be0f8ed105632a1e04e9e`.
- `ScreensaverOverlay` is rendered above the launcher shell. Its full-screen root must paint an opaque surface before any decorative detail is added; a translucent radial center exposes the underlying launcher and is not acceptable under the owner's clarified requirement.
- The earlier implementation used a dark radial gradient and opaque dark underlay. There is no separate circular widget in the Compose tree; the large dark-disc impression came from the backdrop treatment, not an actual circle component.
- The current owner instruction explicitly supersedes the earlier request to restore transparency. The screensaver is now designed as a completely opaque surface.

## Implementation

- Added four low-luminance, fully opaque background palettes:
  - Midnight Luxury: deep sapphire/blue-black with champagne and titanium highlights.
  - Obsidian Sport: graphite/charcoal with restrained race-red accents.
  - Champagne Titanium: warm espresso/black with satin-gold highlights.
  - Daylight Silver: deep cool-slate with ice-silver highlights, kept dark enough for bright information text.
- Added static Compose-drawn metallic contour rails and fine edge details. The central clock/date field is deliberately quiet and dark; decorative geometry stays near the screen edges and lower contour.
- Made the vehicle panel, media panel, header mark and quick-metric chips use opaque profile surfaces rather than allowing the background artwork to show through them.
- Removed the continuous background glow animation. Time refresh and tap-to-dismiss remain unchanged.
- Retained Minimal, Digital and Luxury composition, all four theme profiles, Arabic/Persian/English labels, speed/temperature and trip/media data, user visibility preferences and existing formatting.

## Scope and invariants

- Production UI change: `ScreensaverOverlay.kt`.
- Test-only changes: `ScreensaverThemeIntegrationTest.kt` and the already-reviewed Robolectric settings-test synchronization fix in `SettingsRedesignTest.kt`.
- CI change: bounded test waits, retained Gradle console output, 12-minute unit-test allowance, stop-on-test-failure gating, and the isolated concurrency group.
- No changes to screensaver activation policy, settings persistence, brightness policy, MainActivity overlay ordering, vehicle-state data, media transport, audio, CAN/MCU, USB, Bluetooth, navigation, or touch-feedback behavior.
- No new assets, dependencies or Android APIs were added; the implementation remains Compose-native for the API 25 / 32-bit head unit.

## Regression coverage

- The screensaver palette test asserts every background and information-panel gradient stop has alpha = 1 and verifies the profile clock accent has sufficient contrast over the background layers.
- It verifies high contrast for white clock/date/information text and the profile accent over every background and panel stop.
- The integration test still exercises all three styles across all four profiles, checks visible sections, and confirms tap-to-dismiss.
- `SettingsRedesignTest` now dismisses the animated screensaver before settings waits and uses bounded looper drains; this addresses the previously observed unrelated Robolectric hang.

## Validation actually completed

- Exact final PR head: `d88ac7533e3a4dbd7a439e04b715e8a9df3630cb`.
- Build Android APK run #50594133292: **success** — `:app:testDebugUnitTest`, Android Lint, Debug APK assembly, APK verification and artifact upload all completed successfully.
- JUnit reports: **446 tests across 83 test suites, zero failures, zero errors, zero skipped**. The opaque background/panel alpha assertions and foreground contrast assertions passed across all four design profiles; the integration test covered all three screensaver styles across four palettes and tap-to-dismiss.
- Unit-test report artifact: `quick-cockpit-unit-test-reports` (205,001 bytes).
- Debug APK artifact: `quick-cockpit-debug-apk` (38,058,644 bytes); GitHub artifact expires 2027-01-03.
- PR #175 was squash-merged using expected head SHA `d88ac7533e3a4dbd7a439e04b715e8a9df3630cb`.
- Merge commit and refreshed main SHA: `0f5b0b69abf03d835ef9b9401697cff3287c4bc6`.
- Physical API 25 appearance, sunlight readability and touch feel have **not** been tested on the actual head unit.

## Remaining limitations

- The visual artwork is drawn with Compose gradients and vector strokes rather than a raster wallpaper; this avoids image decoding cost and keeps the centre/layout responsive, but actual physical-head-unit appearance still requires a device check.
- The user-facing clock/date contrast is covered by color-stop calculations; ambient-light readability and perceived brightness must still be checked on the installed display.
