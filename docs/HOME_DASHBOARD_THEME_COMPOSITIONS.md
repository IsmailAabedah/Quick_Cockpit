# Home Dashboard — Four Theme Compositions

## Scope and invariants

This phase changes the visual composition of the active `PremiumHomeDashboard` while retaining its existing module composables and data owners. The selected dashboard layout remains an independent setting with six supported presets. A theme must never remove modules, change vehicle data, reinterpret telemetry, or alter a module callback.

The production dashboard receives the height remaining after the launcher top strip and optional global alert banner. Grid cell height is calculated from this measured viewport, the actual sequential item spans, and the profile's outer display gutters. On the compact head unit, the Luxury Cockpit preset places the combined navigation/trip card in the first row (next to the speed card in Midnight, or the media card in the three-lane profiles); all other modules remain present, and the second row can use the existing internal scroll fallback without clipping the primary navigation/trip values.

## Theme compositions

| Theme | Home-grid composition | Tile treatment |
|---|---|---|
| Midnight Luxury | Balanced two-lane 2×2 composition (three lanes only for Sport Digital) | Spacious layered surfaces, soft metallic accents, and an even visual weight across the four home modules |
| Obsidian Sport | Three equal instrument lanes; the navigation/trip module becomes a full-width lower strip on the Luxury and Information & Trip presets | Angular panel rhythm, tight gutters, high-contrast controls, and compact instrument styling |
| Champagne Titanium | Three-lane 2:1 mosaic. On Luxury Cockpit, speed occupies two lanes and vehicle one; media occupies one lane and navigation/trip two. The wide/narrow emphasis adapts to the other five presets. | Warm metallic surfaces, generous internal breathing room, and a balanced alternating wide-module rhythm |
| Daylight Silver | Three-lane open mosaic with the leading emphasis reversed from Champagne: on Luxury Cockpit, vehicle occupies two lanes and speed one; media one lane and navigation/trip two. Other presets retain the same two-row budget with their own span pattern. | Crisp neutral surfaces, restrained separators, and a clearer distinction between vehicle showcase and telemetry modules |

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
- Robolectric coverage exercises all **4 themes × 6 layouts** in Arabic RTL, checks the profile-specific grid column count and a two-row fit for every preset, verifies the combined navigation/trip metric values remain composed, and exercises both navigation launch and settings callbacks.
- Four PNG previews are captured from the same Luxury Cockpit layout using meaningful preview-only speed, gear, odometer, trip and radio values, one per theme, at the target viewport for direct visual review. Preview values never enter production state.
- CAN parsing, vehicle telemetry semantics, warning thresholds, GPS state, audio/Bluetooth, alerts, service callbacks, and the interactive 3D vehicle renderer remain outside the styling scope.
