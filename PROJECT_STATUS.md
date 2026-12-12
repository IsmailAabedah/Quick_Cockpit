# Quick Cockpit — Project Status

## Target Vehicle & Hardware Profile
- **Vehicle:** Saipa Quick Automatic Full Plus (1402, CVT, white body / black roof & mirrors)
- **Head Unit:** ZhongHong `zh_dragon` (`Android 7.1.2` / API 25, 32-bit ARM `armeabi-v7a` / `armeabi`, `952×600` landscape, system `fa-IR`, `Asia/Tehran`)
- **Application ID:** `com.aistudio.quickcockpit.sxqdrv` (`minSdk = 23`, `targetSdk = 36` for Android 7.1.2 head unit & modern Android emulators)

## 1. Fully Implemented & Verified Locally (Unit + Robolectric JVM Tests)
- **Arabic-First RTL Launcher Shell & 6 Distinct Dashboard Layouts:** `SPORT_DIGITAL`, `LUXURY_COCKPIT`, `CLASSIC_AUTOMOTIVE`, `MINIMAL_DRIVE`, `INFORMATION_TRIP`, `WIDE_MEDIA`; four primary cockpit design themes (`MIDNIGHT_LUXURY`, `OBSIDIAN_SPORT`, `CHAMPAGNE_TITANIUM`, `DAYLIGHT_SILVER`) plus a separate custom-accent option. Legacy palette keys remain readable and map visually to the nearest supported theme. Includes bundled local `.ttf` fonts (`IBM Plex Sans Arabic`, `Vazirmatn`, `Inter`, `Chakra Petch`), Western & Arabic-Indic digits, and Gregorian / Solar Hijri / Hijri calendars.
- **CAN Signal Decoder (`CanSignalDecoder`):** Intel/little-endian bit extraction, 32-bit ODO (BCM frame 800 & ICM frame 1219), gear selector (`P/R/N/D/S/S1–S6`), doors & trunk (frame 564 inverted `0 = open`), power distribution & anti-theft (frame 577), lighting outputs & start/stop green LED (frame 963), TPMS bar/°C formulas + readiness gating (frames 1042/1043), ambient temperature (frame 695), and full 159-signal dictionary.
- **Signal Integrity & Corroboration (`VehicleStateEvaluator`):** 2-second power-off debounce, corroborated green-LED + inverted anti-theft engine-running state, indicator blink window, transmission warning filter, GPS speed fallback when CAN reports `0 km/h` while moving, and BCM/ICM odometer mismatch detection.
- **Local Persistence (Room + DataStore):** Live & historical trips (distinguishing ignition vs engine-running time), 0–100 km/h private-track timer (arms only at `0 km/h`), manual fuel log (L/100 km across full tanks), 26-item Saipa Quick maintenance book, radio favorites, custom streams, steering wheel mappings, quick-dial favorites, and alert history.
- **Arabic Voice Alert Engine (`AlertEngine` + `ArabicAudioManager`):** 11 bundled local `.wav` Arabic alerts (including `"مرحباً إسماعيل"` greeting) with transient `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`, hysteresis, quiet hours, and per-alert toggles.
- **Diagnostics, Alerts & Emergency Exit:** Diagnostic panels, on-demand simulation tools, global alert banners, and notification cards use active cockpit shape tokens across all four design themes while retaining semantic severity colors; privacy-sanitized diagnostic log & `FileProvider` export (redacting `VIN_DATA`/`TUID`), Emergency Factory UI action (`com.zhonghong.launcher/.activity.LauncherActivity` with Android Settings fallback), and custom adaptive launcher icon.

## 2. Simulated / Development-Only
- **Explicit Demo Mode (`SimulationVehicleProvider`):** Available only when manually toggled on in Diagnostics or automatically on standard x86/non-ZhongHong Android emulators where ZhongHong binders do not exist. Displays a persistent `"SIMULATION MODE"` / `"وضع المحاكاة"` badge in `TopStatusStrip` and never activates silently on real ZhongHong hardware.

## 3. Source-Supported / On-Vehicle Hardware Integrations (Verified on Head Unit Only)
- **ZhongHong Binder/AIDL Adapters:** `CanService` (`zhonghong.can`, `CAN_CALLBACK`), `LogicService` (`zhonghong.logic`, `ILogicCallback` + `sourceId`/`thirdSourceId`), `McuService` (`zhonghong.mcu`, non-standard reply Parcel + allow-listed Domain 2 sound read/write/restore + Domain 4 steering hard-key listener), `SystemStateService`/`SystemStateService2` (paired `notifyBTPhoneState` deduplication + `sys.btcall`), `UsbMediaRepository` (`com.zhonghong.media` AIDL + ContentProvider), `RadioRepository` (Domain 1 FM + Domain 4 seek), and `MaintenanceRepository` factory `Settings.System` parser.
- **Device Environment Limitations:** Compilation and JVM/Robolectric tests ran on the cloud build container; live hardware Binder transactions, MCU audio read-back, FM tuner hardware, and EasyConnected broadcasts require verification on the physical `zh_dragon` head unit in the car.

## 4. Optional / Heuristic Vehicle Reminder
- **Remote-Key Reminder (`ExperimentalRemoteKeyDetector`):** Retained as an optional, default-OFF reminder. It requires the engine to be confirmed running, a fresh side-door open/close cycle, fresh PEPS frame data, and a sustained candidate anomaly. PEPS fields remain heuristic and do not prove that the key is outside the vehicle.
- **Bluetooth A2DP music acquisition:** The standard, single-handshake acquisition path remains active. The duplicate experimental broadcast/rollback path and its Settings switch were removed; Bluetooth music control and the separate phone-call command path remain intact.
- **Radio:** Existing FM controls and saved AM-favorite tuning remain. The unused scan toggle and misleading experimental Settings switch were removed; the previous-seek control is now available alongside next-seek.
