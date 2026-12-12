# Home Dashboard — Four Theme Compositions

## Scope and invariants

This phase changes the visual composition of the active `PremiumHomeDashboard` while retaining its existing module composables and data owners. The selected dashboard layout remains an independent setting with six supported presets. A theme must never remove modules, change vehicle data, reinterpret telemetry, or alter a module callback.

The production dashboard receives the height remaining after the launcher top strip and optional global alert banner. Grid cell height is calculated from this measured viewport and the actual sequential item spans. If the viewport is too short for readable controls, the existing internal scroll fallback remains in effect.

## Theme compositions

| Theme | Home-grid composition | Tile treatment |
|---|---|---|
| Midnight Luxury | Balanced two-lane arrangement that follows the selected preset | Spacious spacing, layered surfaces and restrained metallic navigation accents |
| Obsidian Sport | Three-lane instrument-board grid; important wide modules span two or three lanes according to the preset | Tighter gutters, compact speed/vehicle cards, angular icon wells, and a full-width navigation/trip strip on the Luxury and Information & Trip presets |
| Champagne Titanium | Balanced two-lane layout with more generous gutters | More breathing room around the speed and vehicle modules, warm navigation surface, and individually surfaced trip metrics |
| Daylight Silver | Clear two-lane layout with restrained spacing | Simplified divider treatment, clean neutral metric wells, and reduced visual density |

The six preset module orders remain unchanged:
- Luxury Cockpit: speed, vehicle, media, navigation + trip.
- Sport Digital: speed, vehicle, media, navigation.
- Classic Automotive: vehicle, speed, media, navigation.
- Minimal Drive: speed, navigation, vehicle, media.
- Information & Trip: navigation + trip, vehicle, media.
- Wide Media: media, vehicle, navigation.

Custom module editing remains restricted to its existing Luxury Cockpit path. Theme-specific grid composition does not rewrite custom module order or visibility.

## Combined navigation and trip card

The Luxury Cockpit default keeps one combined card containing:
- Navigation app icon/name and launch action.
- GPS fix/availability badge with its existing semantic status color.
- Navigation settings action.
- Trip distance, average speed, and elapsed trip time.

The same combined module remains present in the Information & Trip preset. Metric values continue to come from the existing `LiveTripMetrics` and numeral-formatting paths. No trip calculation or GPS status logic is modified.

## Compatibility and validation

- Physical test viewport: **952×600 px**, landscape, HDPI; approximately **634.67×400 dp**.
- Test fixture reserves a top strip and alert-banner height before measuring the dashboard viewport.
- Robolectric coverage exercises all **4 themes × 6 layouts** in Arabic RTL, checks the profile-specific grid column count, verifies the combined navigation/trip metric values remain composed, and exercises both navigation launch and settings callbacks.
- Four PNG previews are captured from the same Luxury Cockpit layout and fixture data, one per theme, at the target viewport for direct visual review.
- CAN parsing, vehicle telemetry semantics, warning thresholds, GPS state, audio/Bluetooth, alerts, service callbacks, and the interactive 3D vehicle renderer remain outside the styling scope.
