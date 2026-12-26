# Cockpit Design System

## Scope

The launcher exposes exactly four selectable appearance themes. Dashboard layouts remain a separate six-option preference; changing a theme must never change the chosen layout, vehicle data, or screen actions.

The design system is a small, immutable Compose token layer. `QuickCockpitTheme` resolves the selected `CockpitDesignProfile` once and provides its `CockpitDesignTokens` through `LocalCockpitDesignTokens`. Shared components consume those tokens instead of maintaining independent profile-specific dimensions and opacity values.

## Supported visual identities

| Profile | Visual language | Surface treatment |
|---|---|---|
| Midnight Luxury | Clear, premium midnight navy with champagne-metal highlights and restrained titanium contrast | Rounded but structured cards, one consistent 10dp action-control radius, opaque layered surfaces, refined gold focus states and high-contrast day/night palettes |
| Obsidian Sport | Technical, angular, high-contrast graphite with racing red | Compact geometry, horizontal card treatment, sharp section markers and stronger active-control emphasis |
| Champagne Titanium | Warm, balanced and refined | Satin metallic highlights, warm borders, taller section markers and measured spacing |
| Daylight Silver | Clear, precise and low-glare | Cool neutral surfaces, restrained glow, clean borders and high legibility in light and dark polarity |

Day/night polarity changes the Material color scheme, not the selected profile identity or its geometry. Midnight Luxury uses a warm champagne primary, cool titanium secondary, high-contrast neutral text and unchanged semantic green/amber/red status colours in both polarities.

For Midnight Luxury, action buttons and selectable controls share one 10dp corner radius. Circular forms are reserved for purpose-specific controls such as media transport, slider thumbs and status indicators. Card radii remain a separate hierarchy. Shared glass cards enforce a minimum 6dp content inset and metric surfaces enforce a 4dp inset so borders never crowd their values.

## Token groups

- **Geometry:** Material shape radii, card and metric corner treatment, header marker dimensions and badge radii.
- **Backgrounds, cards and surfaces:** Ambient backdrop glow/grid/lane alpha, gradient direction and stops, variant-surface placement, border widths/alphas, top sheen, accent stripes, highlight glow and edge lines.
- **Headers and controls:** Header marker, badge fill/border, segmented-control height/padding/selected and idle states, status-pill fill and border.
- **Reusable content wells:** Icon-container size/radius/fill/border and metric-surface radius/fill/border/accent.
- **Instrumentation:** Dial sweep/start angles, track cap, stroke scale, bezel, tick weights, track and center-glow alpha. Horizontal section separators and compact inline metadata dividers have separate thickness/contrast tokens; inline dividers resolve against `outline` in daylight and `onSurfaceVariant` at night.
- **Typography:** Per-profile headline and title weights are stored in the same design-token source, while Arabic, Persian and English retain their existing font families and user-selected font scaling.

## Shared Compose primitives

- `CockpitGlassCard` consumes the central card geometry, gradient and edge tokens.
- `CockpitAmbientBackdrop`, `CockpitSectionHeader`, `CockpitSegmentedTab` and `CockpitStatusPill` consume the central background/header/control tokens.
- `CockpitIconContainer`, `CockpitMetricSurface` and `CockpitSeparator` provide reusable shells for the next screen-redesign phases.
- Circular and minimalist speedometer tracks consume profile dial tokens. Gauge scale, speed source, animation and warning thresholds remain unchanged.

## Hardware and behavior constraints

- The physical panel remains **952×600 landscape**. At the head unit's 1.5 density this is approximately **634×400 dp**; compact viewport metrics remain responsible for fitting content into the actual remaining height.
- Keep the Arabic interface RTL. Do not add a side rail or consume the global alert strip's reserved space.
- Theme switching must preserve six dashboard layouts, all data values, callbacks, live/stale indicators, and warning/critical semantics.
- Status colors are semantic and must not be recolored to match a decorative theme accent.
- No remote assets, additional runtime dependencies, continuous animation, blur, or expensive rendering layers are introduced by this token system.

## Delivery boundaries

This phase establishes the shared design language and token-backed primitives. It does **not** claim that the home dashboard or all secondary screens have already received their final visual redesign. The next phase compares the same home-screen data under all four profiles at the target viewport before extending the treatment to more screens.