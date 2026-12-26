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

## Validation

- Focused regression checks added for theme polarity, contrast and geometry; final Android gate pending.
- Physical Android 7.1.2 head-unit appearance: pending; must be checked in daylight and night mode after installing the resulting APK.

## Delivery

- Branch: `fix/inline-divider-contrast-20261226`
- PR: pending.
- Final validated head SHA / workflow: pending.
- Merge SHA: pending.
