# Quick Cockpit

Arabic-first native Android (Kotlin + Jetpack Compose) automotive launcher and vehicle dashboard built for a **Saipa Quick Automatic Full Plus (1402, CVT)** equipped with a **ZhongHong (`zh_dragon`) Android 7.1.2 head unit**.

## Key Features
- **6 Distinct Dashboard Layouts:** Sport Digital, Luxury Cockpit, Classic Automotive, Minimal Drive, Information & Trip, and Wide Media — with live Preview before applying.
- **4 Cockpit Design Themes:** Midnight Luxury, Obsidian Sport, Champagne Titanium, and Daylight Silver, backed by one profile-aware design-token system for shapes, ambient backgrounds, card surfaces, typography, headers, controls, icon wells, metric surfaces, separators and dial geometry; retired saved palette values remain backward-compatible.
- **Theme-Aware Secondary Surfaces:** Dashboard home tiles, vehicle preview, sensor status rows, navigation app icons, trip metrics and layout-preview banner; digital, minimal and luxury screensaver surfaces; Trip, fuel, TPMS-history and maintenance panels, metric tiles, fuel-entry fields, service cards and maintenance forms; Settings search, category selectors, theme-palette choices, settings panels, permission notices and system-action buttons; Phone dial pad, connection header, favorites editor, contacts/history rows and controls; app drawer search/view toggle/app icons; Media Hub source controls, tuner, favorites, USB/Bluetooth/AUX/video panels and audio controls; navigation hub and dashboard shortcut; vehicle details; diagnostics; alert banners; and notification cards follow the active cockpit shape system. Shared top-status indicators, demo/emergency-exit controls, media artwork/transport surfaces, settings value badges/switches/mode tiles, TPMS wheel-history tiles, all four speedometer layouts, gear-selector strips, and vehicle door/trunk HUD pills also use active theme shape tokens. Dedicated glass-card styling, call-safety gating, warning/critical semantics, functional callbacks, and live/stale status behavior remain preserved.
- **Arabic-First RTL + English & Persian:** Switchable inside Settings independent of the head unit's `fa-IR` locale, with Western (`0-9`) or Arabic-Indic (`٠-٩`) numerals and Gregorian / Solar Hijri / Hijri calendars.
- **Saipa Quick CAN Telemetry (Read-Only):** Speed (with GPS fallback), `P / R / N / D / S1–S6` CVT gear, corroborated engine-running detection, 32-bit BCM & ICM odometer, 5 door/trunk sensors, exterior lighting outputs, TPMS pressure/temperature/alerts, and ambient temperature.
- **Media & Radio Hub:** ZhongHong Radio (MCU Domain 1/4), USB Music (`com.zhonghong.media`), Bluetooth Audio + EasyConnected / Phone-Link shortcuts, Video/AUX/Pictures factory launches, and moving-locked custom streams.
- **Arabic Voice Alerts:** 11 local bundled `.wav` alerts (doors, trunk, handbrake, TPMS, lights left on, greeting) with transient ducking audio focus.
- **Trips, Fuel & Saipa Maintenance:** Automatic trip tracking (ignition vs engine time), manual refuel log (`L/100 km`), 26-item editable Saipa Quick maintenance book, and ZhongHong factory `Settings.System` reminder reader.
- **Steering Wheel Keys & Safety Controls:** 8-button MCU Domain 4 mapper, MCU 3-band EQ & audio restore, screen brightness slider, idle screensaver, and 2-second Emergency Factory UI exit (`com.zhonghong.launcher`).

## Project Documentation
Start with these documents before making a change:

- [Project map](docs/PROJECT_MAP.md) — entry points, package ownership, route composition and data flows.
- [Working rules](docs/WORKING_RULES.md) — fixed device/UI constraints, protected behavior and the agreed change/review process.
- [Change record template](docs/CHANGE_RECORD_TEMPLATE.md) — required notes for each substantive implementation task.
- [Project status](PROJECT_STATUS.md) — cumulative feature and validation history.
- [CI and merge policy](docs/CI_AND_MERGE_POLICY.md) — build gate, batched commits and safe CI concurrency.
- [Quality lessons](docs/QUALITY_LESSONS.md) — verified failures and prevention rules that apply across the project.
- [Cockpit design system](docs/COCKPIT_DESIGN_SYSTEM.md) — themes and shared visual tokens.
- [Home dashboard compositions](docs/HOME_DASHBOARD_THEME_COMPOSITIONS.md) — six presets and theme-specific layouts.
- [Four-theme final validation](docs/FOUR_THEME_FINAL_VALIDATION.md) — automated coverage and physical-device checklist.

## Build & Test Commands
```bash
# Run unit & Robolectric JVM tests
./gradlew :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Build Debug APK
./gradlew :app:assembleDebug
```
- **Debug APK Output:** `app/build/outputs/apk/debug/app-debug.apk`
- **Current Gradle SDK configuration:** `minSdk 23`, `targetSdk 36` (see `app/build.gradle.kts`).
- **Build & Architecture Details:** See [Project Map](docs/PROJECT_MAP.md) and [Project Status](PROJECT_STATUS.md).
