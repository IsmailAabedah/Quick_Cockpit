# Change Record — 2026-12-26: inline metadata divider contrast

## Request

- User reported that the thin vertical divider replacing inline metadata bullets was almost invisible on the physical display in daylight and requested a professional correction.
- The night-mode appearance had not yet been physically evaluated; the fix therefore needs an explicit, regression-tested policy for both light and dark polarity.

## Root cause

- `CockpitInlineSeparator` used `MaterialTheme.colorScheme.outlineVariant` with `tokens.separatorAlpha`.
- In Daylight Silver, `outlineVariant` is already a pale steel tone and the profile sets the shared separator alpha to only 0.22. Compositing that low-opacity color over light surfaces makes the vertical mark nearly disappear.
- The same `separatorThickness` / `separatorAlpha` pair also drives horizontal section separators. Increasing those shared values would unintentionally make unrelated horizontal rules too prominent.
- A single fixed color treatment is also inappropriate across day/night: the day palettes use dark outlines, while night palettes provide light `onSurfaceVariant` foreground colors.

## Implementation

- Give vertical inline metadata dividers dedicated design tokens for width and day/night opacity; preserve the existing horizontal separator tokens unchanged.
- Resolve daylight dividers from the palette's `outline` role and night dividers from `onSurfaceVariant`, with a small explicit tint override for the amber vehicle-door warning pill.
- Increase the divider width to 1.25 dp (approximately 1.9 px on the target 1.5-density head unit) so it rasterizes as a stable two-pixel line without changing row spacing or separator height.
- Add theme-coverage regression checks for all four palettes in both day and night modes, including a minimum 3:1 divider-to-surface contrast check and compact-width geometry.
- Update the design-system reference and reusable lessons. No data, CAN, trip lifecycle, maintenance persistence, audio, navigation, or hardware behavior is in scope.

## Validation actually completed

- **Accepted final gate:** [Build Android APK #1351](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/51982912090) completed with conclusion **success** against the exact application PR head `db5f17101f80126e7b3720f8e4d2dfcaeb55d8df`.
- Unit tests, Android Lint, Debug APK assembly, APK verification and artifact upload all completed successfully.
- The new divider regression coverage passed: all four design palettes were checked in DAY and NIGHT polarity for a minimum 3:1 divider-to-`surface` contrast; existing layout tests also verified divider bounds, vertical orientation, RTL/LTR ordering and the target-width threshold.
- No additional full Android workflow was launched after this successful gate.
- Physical Android 7.1.2 head-unit appearance/interaction was **not performed**. The daylight report that initiated the change came from the user's physical test; the corrected build still needs visual confirmation on the device in daylight and night mode.

## Delivery

- Application branch: `fix/inline-divider-contrast-20261226`
- Application PR: [#243 — improve inline divider contrast in day and night themes](https://github.com/IsmailAabedah/Quick_Cockpit/pull/243)
- Validated application head SHA: `db5f17101f80126e7b3720f8e4d2dfcaeb55d8df`
- Merge method: Squash
- Merge commit: `34b29c7331b223864ed4545e2a8c8927691aa9d0`
- Merge time: 2026-12-26T17:39:21Z
- Post-merge verification: PR #243 is closed and merged, and refreshed `main` points to the exact merge commit SHA.
- Documentation follow-up: this validation record and the verified lesson were updated separately in a docs-only PR, avoiding a redundant Android build.
