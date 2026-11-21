# QUICK COCKPIT
## Unified Product, Vehicle Integration, and Engineering Specification

**Target vehicle:** Saipa Quick Automatic Full Plus, model year 1402, CVT, white/black exterior  
**Target head unit:** ZhongHong `zh_dragon`, Android 7.1.2 (API 25), 32-bit ARM  
**Document purpose:** A standalone, self-contained implementation contract for an AI coding agent or Android developer.  
**Revision date:** 21 November 2026 — AI Studio-ready unified technical and product specification (revision 2.0)  
**Primary development environment:** Google AI Studio Build — native Android platform  
**Deliverables:** Installable APK (debug and release where the environment permits), complete source project ZIP, reproducible Gradle build instructions, and automated tests.


> **IMPORTANT — THIS DOCUMENT IS THE COMPLETE PROJECT BRIEF AND BUILD TASK FOR THE AI CODING AGENT.**
> Your task is to create the complete Quick Cockpit Android application specified below. This is an actionable build instruction, not background reading or a request for a proposal. This file is intended to be the only specification supplied to Google AI Studio Build or another coding agent. It contains the product requirements, target-device facts, tested integration contracts, implementation guidance, and delivery criteria. Do not rely on any previous chat, external project, source archive, previous launcher, or separate report. Do not ask the owner to upload earlier files.
>
> **If you are Google AI Studio Build:** select the **Android** platform, not Web. Read this entire document before changing code. Build a native Kotlin/Jetpack Compose Android application that acts as a normal Android HOME launcher on the target head unit. This is a standard Android AOSP device, not an Android Automotive OS target.
>
> Start with a short technical assessment and project structure, then continue implementation phase by phase in the same project. Do not stop after producing a plan or a visual mock-up. Compile and verify after each major phase, repair build errors, retain working functionality, and continue until the documented deliverables are produced. Do not ask the owner to repeat tests already represented by the confirmed results in this document. Where the environment or emulator cannot verify vehicle-specific behaviour, implement a clean simulation path and a runtime diagnostic page, clearly separating simulated results from live vehicle data.
>
> The owner wants to provide **this document alone** and allow the agent to make reasonable engineering decisions. Use sound judgment and creativity for implementation details while preserving the stated product goals, device compatibility, confirmed hardware contracts, and safety boundaries. If a requested feature has an unverified path, explore alternative adapters and isolate experiments rather than silently deleting the feature or allowing it to destabilize the launcher.

---

# 1. Mission and product vision

Build a premium, modern, Arabic-first Android car launcher and vehicle dashboard for the specified Saipa Quick. It should feel like a purpose-built factory infotainment interface rather than a generic Android home screen. It must also make the Android applications and system tools already installed on the head unit accessible through a polished app library and useful shortcuts.

The launcher has four equally important roles:

1. **Vehicle cockpit:** show live vehicle information using the verified CAN, MCU, Logic, and system-state interfaces.
2. **Infotainment hub:** provide a coherent experience for radio, USB music, Bluetooth phone music, navigation, phone-link/screen-mirroring applications, video, and pictures.
3. **Android home and app gateway:** act as the default HOME application, expose launchable factory and user applications, provide access to settings/file management/browser/installation flows, and make returning to the launcher easy.
4. **Personalized driver environment:** offer genuinely different dashboard layouts, visual themes, configurable shortcuts, alerts, local Arabic voice recordings, trip history, maintenance records, weather, and optional advanced modules.

The result should be visually impressive but practical on a 2017-era Android platform. Driving information must be readable at a glance. The home screen should not be overcrowded: information belongs on the most relevant screen or expandable page, not all on one dashboard.

The application must be useful without internet access. Vehicle integration, the app drawer, core settings, USB media, trip calculations, and local alerts must not require a cloud service.

# 2. Product principles and implementation freedom

## 2.1 Evidence-aware, not feature-restrictive

The implementation must distinguish among:

- **Field-confirmed capability:** a third-party application has successfully read, written, or received the item on this actual head unit.
- **Source-supported capability:** a matching interface, action, or data path is present in the available Android/factory implementation, but its behaviour has not been confirmed in every runtime situation.
- **Experimental capability:** a reasonable Android or manufacturer integration path exists, but availability or behaviour may vary.
- **Unavailable capability:** the tested provider/service returned no usable data, or no supported implementation path is currently known.

These labels are engineering guidance, not a reason to abandon a requested feature. Explore suitable, safe alternatives when a preferred route is unavailable. For example, a media feature may try the manufacturer AIDL service, then a public Android media route, then a supported broadcast, and finally open the corresponding factory application.

## 2.2 Capability adapter strategy

Implement features through small interchangeable adapters rather than hard-coding one access method into the UI.

For every feature that has more than one plausible access path:

1. Discover available packages, services, providers, receivers, permissions, and public Android facilities at runtime.
2. Probe candidate adapters independently using a short timeout and safe read-only operation where possible.
3. Prefer the highest-confidence working adapter.
4. Retain alternate adapters as fallbacks; do not call all adapters repeatedly after one has proved reliable.
5. Catch expected failures (`RemoteException`, `DeadObjectException`, `SecurityException`, `IllegalArgumentException`, null cursors, missing packages, malformed parcels/JSON, and service timeouts) inside the adapter boundary.
6. Record a concise diagnostic result without storing private identifiers or sensitive contact data.
7. If an experimental adapter fails, disable only that adapter or feature, keep the rest of the launcher running, and provide a fallback action.
8. Where an action changes source, volume, mute, brightness, or another reversible setting, capture the previous state and implement restoration/rollback.

Use feature flags for experimental features. A feature may be enabled by the owner in Settings, or automatically promoted after a safe capability probe succeeds. Do not make an experimental feature a dependency of the home screen or vehicle dashboard.

The goal is to maximize functionality without allowing one unsupported service, missing permission, or unexpected response to crash or freeze the entire launcher.

## 2.3 Safety boundary

The app may observe vehicle data and control infotainment settings. It is not a vehicle controller. Do not send CAN actuator commands, alter engine/gearbox behaviour, change safety-system configuration, update firmware, or send power/reset commands. Read-only vehicle information and safe, reversible infotainment settings are the intended integration surface.

Do not open or compete for factory-owned serial devices. In particular, the internal GOC Bluetooth serial port (`/dev/goc_serial`) is owned by the factory Bluetooth process; direct concurrent reads/writes can interfere with Bluetooth audio and calls. Prefer the tested Binder, Android media, and broadcast routes. An experimental route must never destabilize the factory Bluetooth stack. The owner has already confirmed that the factory reverse-camera hand-off works correctly while a third-party launcher is the active HOME: selecting R automatically displays the factory camera, and leaving R automatically restores the launcher. Preserve this native behaviour; do not replace the camera or add a separate camera-preview feature.

# 3. Hardware and Android environment

| Item | Target value |
|---|---|
| Vehicle | Saipa Quick Automatic Full Plus, 1402, CVT |
| Exterior appearance for visual assets | White body with black trim/roof details as specified by the owner |
| Head-unit board | `zh_dragon`, reported manufacturer NEXELL |
| Android | 7.1.2, API/SDK 25, build `N2G48H`, userdebug/release-keys |
| Kernel | 4.4.83 |
| ABI | `armeabi-v7a` and `armeabi` only; 32-bit |
| Display | 952 × 600 pixels, landscape, approximately 7 inches |
| Density | 1.5 / 240 dpi; approximately 634 × 400 dp |
| Touch | Goodix touchscreen |
| Input devices | Goodix touchscreen is the only normal input device; steering-wheel buttons do not appear as a normal Android InputDevice and arrive through manufacturer/Logic/MCU routes |
| MCU version observed | `24.01.06` |
| Build fingerprint | `Android/aosp_zh_dragon/zh_dragon:7.1.2/N2G48H/...:userdebug/release-keys` (the exact build fingerprint is not a code dependency) |
| SELinux | `ro.boot.selinux=permissive` was observed; do not rely on this as a permission or security guarantee |
| Factory app-store state | Google Play is absent or non-working; app installation is normally via USB and the installed file manager/package installer |
| Bluetooth adapter API | `BluetoothAdapter` returned no ordinary Android adapter on the observed unit; built-in phone Bluetooth is managed by the factory GOC stack |
| System locale | `fa-IR` |
| Time zone | `Asia/Tehran` |
| Factory HOME | `com.zhonghong.launcher/.activity.LauncherActivity` is a known factory launcher component/HOME candidate |
| File manager | `com.estrongs.android.pop` (ES File Explorer) |
| Browser | `com.xbrowser.play` |
| USB mount points | Commonly `/storage/udisk1`, `/storage/udisk2` |
| Navigation apps | Neshan, Google Maps, and Target/Polnav are known installed targets; discover current availability dynamically |
| Phone-link/screen-mirroring | Discover the installed CyberLink/CarbitLink/EasyConnected or equivalent app dynamically; do not hard-code one product label as guaranteed |
| App store | Google Play is absent or non-working on the target unit |

The board name and vendor properties contain references to more than one chipset family. A probe reported `ro.board.platform=s5p4418`, while other vendor properties mention `nxp4330`; do not infer or hard-code the physical SoC model from these strings. The known 32-bit ABI and Android build are the relevant build constraints. The observed process context was an ordinary `untrusted_app` application (`uid=10030`); the tested Binder interfaces and callbacks were reachable without root or system UID.

# 4. Build, package, and permission requirements

## 4.1 Application format

- Build a new, standalone native Android APK in Kotlin.
- Use a new package ID; do not depend on another launcher or on a cloud service.
- `minSdkVersion`: **21 preferred** because Jetpack Compose supports API 21 and above. The actual head unit is API 25. Audit every transitive dependency; if a stable required library needs a higher minimum, the final `minSdk` must still be **25 or lower**. Never produce an APK that cannot install on API 25.
- `targetSdkVersion`: **22** for compatibility with the unit's older permission model and lack of a usable runtime permission UI. Confirm the final merged manifest and Gradle configuration actually retain this target.
- `compileSdk`: use the current SDK level supported by the AI Studio Android build environment. A high `compileSdk` does not mean the runtime target has changed; continue to guard or avoid runtime APIs newer than API 25.
- Use a modern, reproducible Android Gradle build environment, with Kotlin DSL where the generated project uses it. Pin compatible dependency versions rather than relying on dynamic versions.
- Include 32-bit ARM-compatible native libraries only. Do not ship a native dependency that supports only `arm64-v8a`.
- Keep the source modular and fully rebuildable.
- Do not require root, system UID, privileged installation, system-partition changes, firmware changes, or paid APIs.

## 4.2 Permission policy

Request only permissions needed for enabled features. The legacy target SDK can cause dangerous permissions to be granted at installation on this Android version, but do not assume every special permission or app-op is granted. Check each relevant permission/capability at runtime and disable only the dependent feature when unavailable.

Candidate permissions, depending on the actual implemented modules:

- `INTERNET` and `ACCESS_NETWORK_STATE`: weather, online maps, optional streaming, network status.
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`: GPS speed fallback, compass, weather-by-location, trip start/end location, parking location.
- `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`: local media and user-selected files, subject to Android 7 storage behaviour.
- `BLUETOOTH` / `BLUETOOTH_ADMIN`: Bluetooth status and optional external OBD adapter integration. Do not use them to open the head unit's internal GOC UART.
- `ACCESS_WIFI_STATE` / `CHANGE_WIFI_STATE`: Wi-Fi status and, where Android permits, Wi-Fi toggle.
- `READ_CONTACTS`, `READ_CALL_LOG`, and `CALL_PHONE`: only if the corresponding optional phone integration is implemented and permissions are actually granted. Do not request them merely to make the manifest look complete.
- `WRITE_SETTINGS`: screen brightness and supported system settings. Check `Settings.System.canWrite(context)` before use.
- `SYSTEM_ALERT_WINDOW`: optional floating return-to-launcher affordance only. An overlay was successfully created on this unit, but it must never obscure reverse camera or factory call UI.
- `RECEIVE_BOOT_COMPLETED`: optional startup handling; HOME resolution remains the primary launcher mechanism.

Do not request camera permission: the owner has no additional camera and has explicitly excluded an independent camera-preview feature. The vehicle reverse camera is the original factory system and has already been confirmed to appear automatically on R and disappear when leaving R. Do not require accessibility or overlay permissions for the basic launcher. An optional AccessibilityService may be offered for global Back/Home/Recent-app gestures only after a clear explanation and explicit activation by the owner; the launcher must remain fully usable without it.

## 4.3 App installation and Android access

The launcher should make normal Android use practical despite the restricted factory home screen:

- App drawer must enumerate all installed activities that are genuinely launchable by the current app, including factory apps that do not appear in the stock drawer.
- Provide search, categories, favourites, recent apps/shortcuts where available, and a long-press app information action.
- Provide shortcuts to Android Settings, file manager, browser, factory settings, and APK installation workflow.
- APK installation should invoke the system package installer using the supported Android intent/URI flow and let the system show its confirmation UI. Do not attempt silent installation or package-manager privilege escalation.
- Do not promise that non-exported/private activities can be launched. Discover `ResolveInfo` and test the launch path at runtime.
- Expose the installed phone-link/screen-mirroring application in the app drawer if it is launchable.

## 4.4 Google AI Studio Build: platform-specific implementation contract

This project is intended to be authored in **Google AI Studio Build using its native Android platform option**. The following instructions adapt the product requirements to the current AI Studio Android workflow. Re-check the live Build environment if Google changes its scaffolding or export behaviour.

### 4.4.1 Select and use the correct project type

- In AI Studio Build, select **Android** from the platform selector before creating the project. Do not create a Web/React app and do not wrap a web app in a WebView as the launcher.
- The deliverable is a standard native Android application written in Kotlin with Jetpack Compose. The app must declare Android HOME/LAUNCHER intent filters and run as a normal third-party application on the target AOSP head unit. It is not an Android Automotive OS app.
- Use Compose for the UI. Do not generate Java implementation files or XML-based Android view layouts. `AndroidManifest.xml`, Gradle files, and required Android resource/configuration XML remain normal parts of the project.
- AI Studio's documented Android baseline uses a single Activity and a single application module. Keep one app Gradle module for the AI Studio workspace unless the live Android Build environment explicitly supports additional modules and successfully builds/tests them. A single Activity does **not** mean a single screen: implement all screens with Compose Navigation or a clear in-app navigation/state architecture. Organize source into feature-oriented Kotlin packages and repositories.
- Avoid NDK/C/C++ requirements and native-only libraries. The required ZhongHong integrations can be implemented through Kotlin/Java Android Binder, Parcel, reflection, ContentResolver, broadcasts, and standard Android APIs.

### 4.4.2 Use AI Studio's Android tooling effectively

- Let the Build agent use its Android CLI/Gradle toolchain for project scaffolding, dependency management, documentation lookup, and actual builds.
- Use the embedded Android emulator for UI, navigation, state-management, local database, typography, animation, and audio-asset playback checks. Use the HD preview and screenshot-to-agent workflow to refine the 952×600 landscape layout. Use the audio-enabled emulator to hear the bundled Arabic alert recordings.
- Use custom font support to add suitable Arabic, Persian, and Latin typefaces. Select properly licensed fonts, bundle them locally, and include their licence notices in the project. Do not make font rendering depend on a network download at runtime.
- The emulator does not contain this vehicle's proprietary ZhongHong services, CAN data, MCU service, internal GOC Bluetooth stack, physical steering-wheel controls, or reverse camera. Do not claim these have been tested by emulator success. Implement the real adapters from the contracts in this document and a separate simulation provider for emulator previews.
- AI Studio may offer Firebase, Firestore, Google Sign-In, Firebase AI Logic, and other full-stack features. **Do not enable or add them for the core launcher.** This application is designed to work locally and offline; it does not need user sign-in, a cloud database, Gemini runtime calls, or an app backend. Local Room/SQLite/DataStore or SharedPreferences are appropriate for local data, subject to API 25 compatibility. Online weather, map tiles, or optional streaming may use their own network requests and caches, but their failure must not affect the core launcher.

### 4.4.3 Compatibility and dependency rules

- Keep the final app installable on Android 7.1.2 / API 25. Verify the actual `minSdk`, `targetSdk`, merged manifest, dependency manifests, desugaring requirements, and generated DEX compatibility. Do not assume the default settings generated by AI Studio match this device.
- Prefer stable Compose and AndroidX libraries that work on the target device. Avoid alpha/beta dependencies unless a required capability justifies them and a stable alternative is unavailable. Do not accept a library solely because it builds in the cloud emulator; inspect its minimum SDK and runtime requirements.
- Use Kotlin coroutines or a bounded executor for Binder and I/O work, but select versions compatible with the final Android toolchain and API 25. No Binder call, database operation, disk read, or network request may block the Compose/UI thread.
- The target has only 32-bit ARM ABIs (`armeabi-v7a`, `armeabi`). Pure Kotlin/Java code is architecture-independent. Any dependency that contains native libraries must include a compatible 32-bit ARM build; reject arm64-only native dependencies.
- Compile against the SDK supported by AI Studio while keeping runtime behaviour compatible with API 25. Use guarded API calls, AndroidX compatibility helpers, and graceful fallbacks. Do not raise `targetSdk` merely to satisfy a library; replace the library or isolate the functionality if it conflicts with the device's legacy permission model.

### 4.4.4 Build artifacts: APK is required, AAB alone is insufficient

- The owner installs applications from USB storage using the device's file manager/package installer. The project must therefore produce a real **`.apk`** file. A Play Store `.aab` is not a substitute for the USB-installable APK.
- Use the Android/Gradle build workflow to run at least `:app:assembleDebug` and verify that an APK is created under the app module's `build/outputs/apk/` directory (normally `app/build/outputs/apk/debug/`). Do not report success until the artifact exists and its package ID, minSdk, targetSdk, version, and ABI/native-library contents have been checked.
- Also prepare a release build when possible. Configure release signing securely; never place private signing passwords or keystore contents in source code or the delivered specification. Ensure the release APK has a v1 signature for compatibility with Android 7.1.2 and a v2 signature where supported. A debug APK is acceptable for initial on-car installation if a release keystore is not yet configured.
- AI Studio's Play publishing workflow produces an Android App Bundle (`.aab`) for Play distribution. It is optional and is not the primary delivery route for this project. Do not publish the launcher to Play merely to obtain an installable build.
- Download/export the complete Gradle/Kotlin project as a ZIP and include all source, resources, local fonts, audio assets, tests, and build instructions. If the current AI Studio workspace exposes a direct Git or source export option, it may be used as an additional backup, but the complete ZIP remains required.
- If the AI Studio environment cannot expose a direct APK download, still run and verify the Gradle APK task, preserve the complete project ZIP, and state exactly where the APK was generated or what platform limitation prevented its download. Never claim that an AAB or source ZIP is an APK.

### 4.4.5 Autonomous, phased execution inside AI Studio

- Read the complete specification, including all appendices, before implementation. Treat the document as the full source of product and integration requirements. Do not ask for previous files, prior chat context, or another report.
- Begin by inspecting the current Android Build template/toolchain and creating a concise architecture/phase plan. Then continue implementing; do not stop at the plan, a clickable prototype, or a static dashboard mock-up.
- Implement in the phases in Section 26. After every phase: run a Gradle build, run relevant tests, fix failures, inspect the emulator screenshot, and preserve a working project state before proceeding. Avoid large destructive rewrites of previously completed work.
- Maintain a `PROJECT_STATUS.md` or equivalent in the source project recording implemented features, simulated features, real-device-only integrations, current build status, known issues, and the next implementation task. Update it after each phase. This file supplements but does not replace this specification.
- Do not ask the owner to approve routine internal engineering decisions. Make reasonable choices consistent with this document. Ask only when a genuinely blocking decision cannot be resolved from the specification; otherwise choose the safest reversible option and document it.
- Do not claim that an emulator test proves vehicle integration. Use a clear real-device diagnostics screen and keep vehicle-only features isolated until installed on the head unit.

# 5. Product interface and visual design

## 5.1 Design goals

Create a premium automotive interface with:

- Arabic-first RTL layout, correct shaping, clean hierarchy, strong contrast, and generous touch targets.
- A landscape-first design for 952 × 600 px.
- No large launcher-name title at the top. Use the top area for useful status information instead.
- A calm, low-clutter driving screen. Do not put every available value on the primary home page.
- A consistent design system across Arabic, English, and Persian.
- Smooth transitions and restrained motion, not heavy animation.
- A clear distinction between active warnings, normal status, unavailable data, and experimental estimates.

## 5.2 Distinct dashboard layouts

Provide at least five genuinely different layouts. The differences must include component arrangement, scale, hierarchy, and information density, not only colour changes.

1. **Sport Digital:** large digital speedometer using a modern segmented/digital numeral style; prominent P/R/N/D/S gear; compact trip, temperature, and media cards.
2. **Luxury Cockpit:** premium, restrained layout with a central speed display, refined typography, soft lighting, and a high-quality vehicle illustration.
3. **Classic Automotive:** two large circular or semi-circular instrument motifs, with digital readouts and a central gear indicator.
4. **Minimal Drive:** speed, gear, time, essential warnings, and a small media source card only.
5. **Information/Trip:** denser driver-information screen for trip data, TPMS, outside temperature, lighting, and vehicle-state details.
6. **Wide Media:** optional layout emphasizing media/navigation while retaining speed, gear, and critical warnings.

The user must be able to switch layouts instantly and preview a layout before applying it. Save the chosen layout independently from colour theme.

## 5.3 Theme and personalization system

Provide separate controls for:

- Layout (structural composition).
- Colour palette (dark, light, sport, luxury, custom accent colours).
- Background (solid, gradient, or user-selected local image).
- Gauge style (digital, segmented, circular, minimalist).
- Numeral style (Western Arabic digits and Arabic-Indic digits; use one consistent option across the interface).
- Gear display style.
- Card visibility and position where a layout allows it.
- Clock and date style.
- Icon pack or a coherent built-in icon family.
- Animation intensity (off/subtle/normal).

At least one layout should include a dynamic vehicle silhouette/illustration based on the Saipa Quick Automatic Full Plus shape. Use a white body with black roof/trim details matching the owner's car. The visual can show:

- Individual side doors opening when the respective door signal is open.
- Trunk opening/closed state when its lower-confidence signal is available.
- Position, low-beam, high-beam, fog, daytime-running, hazard, and indicator lamps illuminating or flashing when their signals indicate that state.
- Brake/handbrake indication and a tyre status marker when relevant.

Use a high-quality lightweight vector illustration or layered 2D asset with subtle animation. A full real-time 3D model is optional, not required. Do not add bonnet/window/wiper animations because the corresponding signals are not reliable. If a state is unavailable, keep that section visually neutral rather than inventing an open/closed state.

## 5.4 Vehicle-inspired visual reference

Use the body proportions of the Saipa Quick Plus/Automatic: compact raised hatchback/crossover profile, roof rails, dark lower cladding, wheel-arch trim, and the model's distinctive headlamp/grille/rear-light silhouette. Use the owner's white/black colour treatment. Do not copy third-party brand logos or another car manufacturer's dashboard identity. The visual asset should be original and optimized for a small landscape display.

Reference vehicle photos for proportions only:
- https://car.ir/587-saipa-quick-plus-1397-1403
- https://1car.ir/ns-16410

## 5.5 Typography

Use readable, professionally paired fonts and bundle appropriately licensed font files with the application:

- Arabic: Noto Sans Arabic or IBM Plex Sans Arabic.
- Persian: Vazirmatn or Noto Sans Arabic with verified Persian glyph shaping.
- Latin/English: Inter or Roboto.
- Optional digital speed numerals: a clean seven-segment/segmented display face, used for speed only and never for paragraphs or small labels.

Use consistent weight and baseline across scripts. Validate Arabic shaping, Persian Yeh/Kaf forms, punctuation, RTL numbers, and mixed-script labels. Avoid thin weights for speed, gear, warnings, or small text. Provide a font-size setting with sensible minimum/maximum values.

## 5.6 Motion and animation

Use restrained animations for:
- Indicator blinking and hazard lights.
- Door opening/closing on the vehicle illustration.
- Gear changes.
- Theme/layout transitions.
- Warning state entry.

Do not animate the entire dashboard continuously. Reduce or disable animation when performance is low, the user chooses minimal mode, or the display is in a driving-critical state.

# 6. Main-screen information architecture

The home screen may use a compact top status strip, a central dashboard area, and a bottom/side navigation rail. Adapt to the selected layout.

## 6.1 Top status strip

Show compact, clearly recognizable status indicators for:

- Current time and date.
- Bluetooth connection state.
- Wi-Fi connection state and signal.
- GPS/location availability.
- USB media presence.
- Network/internet availability.
- Current media source (Radio / USB / Bluetooth / Phone Link / AUX / Other).
- Weather icon and outside temperature when available.
- Optional device/ACC state indicator.

Provide quick actions for Bluetooth and Wi-Fi. On Android 7.1.2, attempt public `BluetoothAdapter` and `WifiManager` toggles when permissions and system behaviour allow; if a toggle is denied, open the relevant Android settings page. GPS should be shown as status with a shortcut to location settings; do not assume a normal third-party app can toggle secure location settings directly. For other connectivity controls, expose status and open the appropriate settings page when direct control is unavailable.

## 6.2 Clock, date, and weather

- Large or compact clock depending on the selected layout.
- User-selectable 12/24-hour time.
- Gregorian date by default; optional Persian Solar Hijri and Hijri calendar display if implemented with a tested local calendar library.
- Do not change Android system locale, time zone, or system clock. Use Android's local clock and timezone (`Asia/Tehran` on the observed unit) as the display authority. MCU clock fields may represent UTC and may not match local time; do not use MCU time as the primary clock.
- Weather is optional and may use a no-cost source such as Open-Meteo. Cache the last valid result, show update time, and remain useful offline.
- Distinguish vehicle outside-air temperature from internet weather temperature; they are different data sources and must not be conflated.

## 6.3 Primary vehicle widgets

Prioritize:
- Speed (km/h).
- Gear: P, R, N, D, or S (Sport), with optional sub-step display.
- Odometer (km).
- Trip distance and trip time.
- Four side doors and trunk where available.
- Handbrake and brake state.
- Engine-running state, separately from ignition/ACC.
- Central-lock state where the stable actuator signal is available.
- Actual exterior lighting output states.
- Outside temperature.
- TPMS pressure/temperature when ready.
- Active warning indicator.

Additional information should live on a swipeable vehicle-information page or expandable details panel.

## 6.4 Media card

The media card must understand the actual active source rather than assuming the user is always listening through the launcher.

Show a source selector for:
- Radio.
- USB music.
- Bluetooth phone music.
- Phone-link music when supported.
- AUX.
- Other active audio source where detectable.

Show relevant track/station metadata only when a real source provides it. Include play/pause/next/previous controls only when a working control adapter is available. Keep the card compact and let the user open the factory music/radio application for functions that are not safely replicated.

The launcher should continue observing media/source state when the user opens the factory music or radio screen. When the user returns, refresh the card from the actual system source and current service state. Do not automatically seize audio focus or switch sources merely because the launcher resumed.

# 7. Navigation and app switching

## 7.1 User-selectable navigation app

Provide a Settings option to select the preferred navigation application from installed, resolvable map/navigation apps. Known candidates include Neshan, Google Maps, and Target/Polnav; discover current installed versions and other eligible applications at runtime.

- Store the chosen application identifier and revalidate it before launch.
- Provide a chooser/reset option.
- Use appropriate `geo:` or package-specific launch intents where supported; fall back to the app's main activity.
- Do not hard-code one map application as the only navigation target.
- A small in-launcher navigation status/HUD card may display information only when a supported source provides it.

## 7.2 External application experience

Android 7.1.2 does not provide a general supported mechanism to embed arbitrary third-party Activities inside a custom launcher's own view hierarchy. Therefore:

- Embed the launcher's own widgets and supported WebView content inside the launcher.
- Launch native factory or third-party applications as their own Activities when necessary.
- Provide a clear in-app Home/Return control and, optionally, a floating return affordance when safe and permission is available.
- Preserve current media and vehicle state while an external application is in the foreground.
- Do not promise seamless in-window embedding for arbitrary applications.
- The owner has tested reverse-camera operation with a third-party HOME launcher: factory camera appears automatically on R and disappears on leaving R. The new launcher must preserve this normal factory flow; it must not draw over or intercept the camera.

## 7.3 Phone mirroring / CyberLink / CarbitLink / EasyConnected

Discover the installed phone projection/screen-mirroring application by package inventory, launchable activities, labels, and known manufacturer actions. The UI should present it as a first-class app shortcut if present.

When possible:
- Show whether phone mirroring/linking is active.
- Offer direct launch to the installed app's main page or supported navigation/music page.
- Preserve audio source and focus while mirroring is active.
- Do not send source-changing broadcasts repeatedly.
- Listen to supported link/mirror state notifications if the installed app exposes them.
- When projection closes, return cleanly to the launcher or let the user's normal navigation action decide.

Known EasyConnected-related actions available on the target software include:
- `net.easyconn.start.ec` with integer extra `ec_app_type` (1 navigation, 2 music, 3 voice assistant, 7 main, 14 native music; other known values may be exposed as optional shortcuts after runtime resolution).
- `net.easyconn.connect.checkstatus` and `net.easyconn.link.checkstatus` with possible replies `net.easyconn.mirror.in/out` and `net.easyconn.link.in/out`.
- `net.easyconn.bt.checkstatus` with possible replies `net.easyconn.bt.connected`, `net.easyconn.bt.opened`, or `net.easyconn.bt.closed`.

The application may expose additional status broadcasts. Register dynamically and tolerate no response. Do not call an exported service that handles licence/UUID identifiers as if it were a control API.

# 8. Android app drawer, settings access, and emergency exit

## 8.1 App drawer

Build a polished app library with:
- Grid and list views.
- Search by localized label and package name.
- Categories such as Navigation, Media, Phone, System, Utilities, and User Apps.
- Favourites and recently used apps.
- Pin/unpin shortcuts on the dashboard.
- Long-press options: App info, add/remove favourite, and uninstall route when Android permits.
- Optional show/hide factory/system applications filter.

Discover launchable apps dynamically. At minimum, include known factory targets from Section 18.

## 8.2 Launcher return/navigation

Provide a reliable return method even when the head unit lacks visible Android navigation buttons:

- Dedicated on-screen Home/Return button.
- Optional edge-swipe Back/Home gesture inside the launcher's own UI.
- Optional configurable floating return button when overlay permission is granted and the system is not in reverse or a native call screen.
- Optional steering-wheel mapping to Home/Back where the received event exposes a usable Android key event.
- Optional AccessibilityService global actions (Back, Home, Recents) for navigating external applications, after owner activation. Do not require this permission for the main launcher.

Do not depend on a physical Home button.

## 8.3 Emergency exit to factory interface

Provide a clearly discoverable but visually discreet **Emergency / Factory UI** button in Settings and a long-press gesture on a dedicated on-screen control.

- Long press duration: approximately 2 seconds, configurable within a safe range.
- On activation, attempt to launch the known factory launcher component `com.zhonghong.launcher/.activity.LauncherActivity`, after confirming that it resolves and is exported/launchable.
- If that activity is unavailable, provide fallback shortcuts to Android Settings, the factory file manager, or a HOME-app chooser/settings page.
- Do not simply kill the launcher process; leaving the system without a working HOME can make recovery harder.
- A steering-wheel long-press action may be offered only when the event route provides reliable down/up duration. The MCU domain-4 listener observed on this unit emits a single press event without a release event, so do not infer a long press from that channel.

# 9. Software architecture

Use clean modular architecture. UI components must not call Binder synchronously or parse raw CAN frames directly.

Suggested logical components/packages (keep them inside the single app module for the AI Studio build unless multi-module support is explicitly available and verified):

- `CanRepository`: CAN service binding, callbacks, frame store, bit extraction, typed signal decoding.
- `LogicRepository`: Logic service getters, callbacks, audio source/focus, ACC, reverse, illumination.
- `McuRepository`: MCU reads/writes/listeners and custom Parcel protocol.
- `SystemStateRepository`: SystemStateService and optional SystemStateService2.
- `MediaSourceCoordinator`: active source tracking and source-specific media adapters.
- `UsbMediaRepository`: USB music AIDL and media library provider.
- `BluetoothRepository`: connection/call state, media-key dispatch, EasyConnected integration, experimental adapters.
- `RadioRepository`: MCU domain 1 and domain 4 radio operations, factory radio fallback.
- `PhoneIntegrationRepository`: contacts/call log/call notifications/call UI adapters.
- `NavigationRepository`: installed map-app discovery and selected app.
- `AppCatalogRepository`: installed/launchable activities and factory shortcuts.
- `ConnectivityRepository`: Wi-Fi/Bluetooth/GPS/network/USB state and quick actions.
- `TripRepository`: trip lifecycle, distance, speed statistics, parking location.
- `MaintenanceRepository`: maintenance records and reminders.
- `AlertEngine`: signal validation, debounce, prioritization, visual/audio alert delivery.
- `ArabicAudioManager`: local recordings, audio focus, muting, voice settings.
- `WeatherRepository`: optional weather data and cache.
- `SettingsRepository`: layouts, themes, language, units, shortcuts, widgets, alert rules.
- `DiagnosticCenter`: feature discovery results, adapter health, bounded logs, export.
- UI: main dashboard, theme renderer, app drawer, settings, media, calls, trip, maintenance, vehicle details, diagnostic pages.

## 9.1 Service lifecycle and data freshness

- Execute Binder calls off the main/UI thread.
- Register callbacks once per live binder and unregister them cleanly.
- On service disconnection or Binder death, invalidate the affected connection, reconnect with bounded backoff, re-register callbacks, and take a fresh state snapshot.
- Avoid tight polling. Use event callbacks as the primary update mechanism, with low-rate refresh reads only where required.
- CAN callbacks report a module change; call `getElementDataInfo(moduleType)` again to obtain the current frame collection.
- Keep a timestamp for each frame/signal. Mark data stale after a configurable age and unavailable after a longer timeout.
- Distinguish `LIVE`, `STALE`, `UNKNOWN`, and `UNAVAILABLE` internally. The UI may display an em dash, grey status, or a short unavailable label rather than a fabricated reading.
- Do not spawn a thread/timer per signal. Use a controlled worker/dispatcher and throttle UI rendering.
- Use defensive parsing for nested JSON, missing keys, null values, malformed parcels, and service version differences.

## 9.2 Experimental adapter framework

Every experimental feature should implement a contract similar to:

- `isSupported(): Boolean`
- `probe(): CapabilityResult`
- `readState(): Result<State>`
- `perform(action): Result<ActionResult>`
- `restore(previousState): Result<Unit>` when the adapter changes a reversible state.

Use timeouts, rate limits, a circuit breaker, and feature-specific logging. An adapter failure must not crash the application. Keep a diagnostic page showing which route is active (for example, USB AIDL, Bluetooth media key, factory activity, or ContactsContract) and why another route was not selected.

## 9.3 Real-vehicle and simulation providers

Implement two separate data providers behind the same typed application state model:

- **RealVehicleProvider:** obtains live state from the documented CAN, Logic, MCU, and system-state services. It is the production provider on the head unit.
- **SimulationVehicleProvider:** supplies configurable, deterministic sample state for emulator previews, UI development, screenshots, automated tests, and demonstrations when proprietary vehicle services are absent. It should simulate normal states and meaningful transitions: ignition, engine running, P/R/N/D/S1–S6, doors, trunk, lights, indicators, braking, TPMS readiness/errors, speed, media sources, and alerts.

Simulation must be explicitly enabled by a developer/demo setting or by a detected absence of vehicle services in a non-production emulator. Never silently substitute simulated values when the real head unit is connected. Display a clear DEMO/SIMULATED banner and expose the active provider in diagnostics. On the real head unit, prefer RealVehicleProvider and show unknown/unavailable states until real data arrives. The UI must not need to know which provider supplies the typed state.

# 10. ZhongHong services and integration contracts

## 10.1 CAN service

**Field-confirmed from a normal third-party app.**

- Component: `com.zhonghong.can/.CanService`
- AIDL descriptor: `com.zhonghong.cancommon.ICanInterface`
- Bind explicitly to the service component. The ServiceManager name `zh_can_service` is not registered on this unit; direct binding to the package/component works.

| Transaction | Method | Use |
|---:|---|---|
| 1 | `registerCallback(ICanDataCallback)` | Subscribe to CAN module changes |
| 2 | `unregisterCallback(ICanDataCallback)` | Unsubscribe |
| 3 | `execCmd(int cmd, String value)` | Not part of the supported read-only vehicle integration |
| 4 | `execExtraCmd(int cmd, String value, String extra)` | Not part of the supported read-only vehicle integration |
| 5 | `getElementDataInfo(int moduleType)` | Read a module's current frames |

Callback descriptor: `com.zhonghong.cancommon.ICanDataCallback`; transaction 1 receives `onCanDataNotify(int moduleType)`. Re-read the module after notification.

Module types:

- 1: CarSet; frames 963, 800, 722, 1219, 1218.
- 2: TPMS; frames 1042, 1043.
- 3: CarStatus; frames 564, 577.
- 4: AmbientTemp; frame 695.

`ElementData` parcel after `readException()`:

- `int hasValue`; if non-zero, `int size`.
- For each frame: `int frameId`, `int len` (written as a Parcel byte), then a byte array if `len > 0`.
- A frame byte array has 3 header bytes followed by 8 data bytes.
- CAN bit extraction is Intel/little-endian: bit 0 is the least significant bit. Absolute array bit position is `(3 + dataByteIndex) * 8 + startBit + bitOffset`.

Do not read or write `/dev/ttyAMA*` or other raw CAN UART devices. The factory service owns the transport.

## 10.2 Logic service

**Field-confirmed getters and callbacks.**

- Service name: `_logic_service`
- Descriptor: `com.logic.common.aidl.ILogicInterface`
- Obtain with reflection: `Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "_logic_service")`.

| Transaction | Method |
|---:|---|
| 1 | `registerLogicCallback(int domain, ILogicCallback cb)` |
| 2 | `unregisterLogicCallback(int domain, ILogicCallback cb)` |
| 3 | `setCmd(String cmd, String value, String extra)` |
| 4 | `getValue(String key, String extra)` |

Callback descriptor: `com.logic.common.aidl.ILogicCallback`, transaction 1: `onEventChanged(String event, String value, String extra)`.

Register both domains:

- Domain 1: `onAccStateChanged`, `onPowerStateChanged`, `onBackStateChanged`, `onAvmStateChanged`, `onRunningStateChanged`, `onIllStateChanged`, `onAuxStateChanged`.
- Domain 2: `onSourceChanged`, `onThirdSourceChanged`, `onFoucsStateChanged`, `receiverFoucsStateChanged`, `onMediaButtonPressed`.
- Domains 3 and 4 are declared by the interface but are not routed in this firmware build.

Known getters: `getSourceId`, `getThirdSourceId`, `hasFocusById` (extra = source ID), `getFocusStateById` (extra = source ID), `getFocusState`, `getAvmState`, `isAccOn`, `isAuxState`, `isIllon`, `isInBackState`, `isPowerOn`, `isRunning`.

The commands supported for launcher use are `setSourceId` and `releaseSourceId`, both field-tested. Although `closeSourceId` appears in the factory implementation, do not call it from the launcher: use `releaseSourceId` to relinquish a source and restore the prior source state.

Logic audio source IDs:

| ID | Source |
|---:|---|
| 0 | Radio |
| 1 | USB/general music |
| 2 | Video |
| 3 | Bluetooth music |
| 4 | Online music |
| 5 | Online radio |
| 6 | News |
| 7 | Online program |
| 8 | Online video |
| 9 | SD music |
| 10 | SD video |
| 11 | AUX |
| 12 | CarLife/phone link |
| 13 | Bluetooth phone call |
| 14 | Voice |
| 15 | Third-party audio application |
| 4096 | Null/no source |
| 4097 | Factory constant labelled ARM off; interpretation overlaps the possible `4096+n` encoding and must not be generalized |
| 4098 | Factory constant labelled MCU off; interpretation overlaps the possible `4096+n` encoding and must not be generalized |
| 4099 | Observed as Bluetooth music source 3 without focus before the EasyConnected acquisition hand-off |

Logic source IDs differ from MCU source values. Bluetooth music is Logic source 3 and may appear as MCU source 13. The factory/source evidence suggests values `4096+n` may encode source `n` without focus (for example, 4099 was observed for Bluetooth music source 3 without focus). However, 4097 and 4098 are also named factory ARM-off/MCU-off constants, so do not generalize the formula to every value. Use event context, focus callbacks, and getters to disambiguate.

## 10.3 MCU service

**Field-confirmed read/write access from a normal third-party app.**

- Service name: `zhonghong.mcu`
- Descriptor: `android.zhonghong.IMcuService`
- The wire format is non-standard; replies do not use the ordinary exception header.

| Transaction | Method | Description |
|---:|---|---|
| 3 | `obtainInfo(domain, cmd, in, out)` | Read information |
| 4 | `sendInfo(domain, cmd, parcel)` | Write JSON data |
| 5 | `registDataChangedListener(domain, listener)` | Subscribe |
| 6 | `unregistDataChangedListener(domain, listener)` | Unsubscribe |

Read-all request: `obtainInfo(domain, 1, in, out)` where `in` contains `writeByteArray("{\"all\":0}")`. The returned wrapper includes `class`, a `result` field containing JSON text, and `status`. Parse the `result` string as a second JSON document. A radio status of `off` means the tuner is not active; keyed frequency reads may not be available then.

Single-key read request: `{"KEY":0}`. Not every key in a factory codebase is present or readable on this unit.

Write request: `sendInfo(domain, 1, parcel)` where the parcel contains `writeByteArray(jsonBytes)` and the JSON object contains one or more key/value pairs. Reply integer 1 indicates acceptance; always read back to confirm the resulting value.

MCU listener descriptor: `android.zhonghong.IDataChangedListener`; transaction 2 callback: `notify(int domain, int cmd, int arg, Parcel data)`.

Domains:

- 1 radio.
- 2 sound/display settings.
- 3 system state.
- 4 MCU hard-key events and radio seek commands.
- 5 CAN information at MCU layer.
- 6 customer information.
- 7 ATest.
- 8 offline configuration.
- 4608 system key registration.
- 4864 touch.

Do not use firmware update, power/reset, or undocumented actuator-style commands.

## 10.4 Confirmed MCU sound controls

The following Domain 2 keys were read, written reversibly, read back, and restored successfully:

- `SYS_VOL`
- `SYS_MUTE`
- `SYS_LOUD`
- `SYS_BEEP`
- `SYS_BEEPVOL`
- `bass`
- `SYS_MID`
- `treb`
- `audiobal`
- `audiofade`
- `SYS_GPSVOL`
- `SYS_TTSVOL`
- `SYS_BTVOL`

Use integer writes for the confirmed keys; the Boolean-looking keys `SYS_MUTE`, `SYS_LOUD`, and `SYS_BEEP` accepted integer 0/1. Read current values first, keep changes within the actual factory UI range, and support restoration/reset.

The available tone controls are three-band bass/mid/treble plus balance/fade. Do not assume a six-band equalizer exists on this unit. Keys such as `AM_LIMITER`, `FM_LIMITER`, and `SYS_AUDIOMODE` may be readable but are not confirmed for editing; expose them only if a safe capability probe and read-back succeeds.

## 10.5 Screen brightness, day/night, and screen-off

- `Settings.System.screen_brightness` can be read and written.
- Observed maximum: 230.
- Factory brightness levels include 70, 110, 150, 190, and 230.
- Check `Settings.System.canWrite(context)`.
- Save the previous value before adjustment and offer Reset/Restore.
- An MCU key named `brightness` is absent; do not use it as the primary brightness path.
- `screen_brightness_mode` and factory day/night keys exist. The factory settings implementation uses `com.zhonghong.action.ill` for illumination-state handling. If adding day/night control through that path, discover the exact accepted extras and validate with read-back; otherwise provide launcher-only day/night themes based on the confirmed illumination callback.
- The broadcast `com.zhonghong.logic.close_screen` was confirmed to turn the display off; touch wakes it. Offer an optional screen-off control and a customizable idle clock/screensaver. Keep a visible, easy-to-reach wake/return affordance before invoking screen-off.
- The broadcast `com.zhonghong.android.key` with integer extra `data=4608` was confirmed to produce a system beep. This may be used for a test tone or short UI confirmation with a user setting.

## 10.6 System-state broker

Service component: `com.zhonghong.aidlserver/.service.SystemStateService`  
Interface: `com.zhonghong.aidlib.state.SystemStateInterface`

| Transaction | Method |
|---:|---|
| 1 | `registerCallBack(SystemStateCallBack)` |
| 2 | `unregisterCallBack(SystemStateCallBack)` |
| 3 | `getTuidNumber()` |
| 4 | `getNetworkState()` |
| 5 | `getBluetoothConnectState()` |
| 6 | `getBluetoothInCallState()` |

Callbacks: `notifyHeadlampState(boolean)`, `notifyVOL(int)`, `notifyBTPhoneState(int)`, `notifyACC(boolean)`, `notifyBTState(boolean)`, `notifyNetworkState(boolean)`, `notifyBackState(boolean)`, `notifyPowerState(boolean)`.

Binding, callback registration, volume notifications, reverse notifications, and Bluetooth phone-state events are field-confirmed. Use callbacks as primary updates and getters for initial snapshots/cross-checks. Do not call `getTuidNumber()`; it exposes a device identifier and is not needed by the launcher.

## 10.7 SystemStateService2

Binding and interface lookup are confirmed. `SystemStateInterface2` exposes `getBooleanInfo(category,type)` via transaction 8, `getIntInfo(category,type)` via transaction 9, `getStringInfo` via transaction 10, and callback registration/unregistration via transactions 1/2. The `StateCallback` exposes transaction 1 `notifyBoolean(int,boolean)`, transaction 2 `notifyInt(int,int)`, and transaction 3 `notifyString(int,String)`. Do not use its setters or notify methods for this launcher.

Confirmed mappings:

- `(category=1000, type=1001)`: Boolean ACC.
- `(1000,1003)`: Boolean power.
- `(1000,1004)`: Integer volume (transaction 9); values matched `notifyVOL`.
- `(2000,2001)`: Boolean Bluetooth connection.
- `(1000,1007)`: Boolean-like illumination/backlight constant exists, but semantic interpretation is not fully confirmed despite returning true in the observed snapshot; prefer the confirmed Logic illumination and CAN lamp outputs for day/night decisions.

Other declared type mappings remain candidates rather than confirmed live states: system `(1000,1002/1005/1006/1009/1010/1012)` and Bluetooth `(2000,2002–2005)`. Bluetooth type `(2000,2005)` is described in source as A2DP state, but the factory provider does not reliably implement it. Use other connection/state sources as cross-checks.

# 11. Vehicle data model and CAN signal rules

## 11.1 General decoding rules

- CAN integration is read-only.
- Use callbacks, then refresh the notified module.
- Frame data contains 3 header bytes followed by 8 data bytes.
- Bit positions are Intel/little-endian.
- Prefer frame 963 output states for actual lamp output, not momentary switch input fields.
- Give each decoded signal a type, unit, validity rule, last-updated timestamp, and confidence label.
- Use the most recent valid module result; do not copy sample values into production constants.

## 11.2 Speed, odometer, and transmission

| Item | Source | Meaning |
|---|---|---|
| Vehicle speed | Frame 1218, data byte 5 | km/h; field-confirmed while driving |
| BCM odometer | Frame 800 | 32-bit raw count; 1 count = 1 metre |
| ICM odometer | Frame 1219 | 32-bit raw count; 1 count = 1 metre |
| Display odometer | 32-bit raw / 1000 | km |
| Gear selector | Frame 1218, byte 1, bit 2, 4 bits | P=9, R=10, N=11, D=12 |
| Sport mode entry | Same gear field | 13 indicates entry into Sport mode |
| Sport step | Same field | Values 1–6 are the current stepped ratio/gear indication within Sport mode |

**Display terminology:** the vehicle's manual/step mode is named **Sport (S)** in the launcher. Do not label it M. Show `S` for the Sport mode state (raw value 13). When the data reports a stepped value 1–6 within Sport, the UI may show `S1` … `S6` or show `S` with a smaller step indicator. Treat this as presentation of the raw transmission indication, not as a claim that the CVT has six fixed physical gears.

Example odometer payload `5E D0 15 02` in little-endian = `0x0215D05E` = 34,984,030 metres = 34,984.03 km. The 17 November 2026 live ICM-derived reading was 35,179 km and matched the instrument-cluster display. This is a historical example only; always decode live bytes.

For display, prefer ICM odometer for maintenance calculations, and compare BCM/ICM. If they differ beyond a small configurable tolerance, show a data-quality warning in the diagnostic page rather than silently choosing an inconsistent reading.

Speed strategy:
- CAN speed is the primary source.
- GPS may be used as a fallback if CAN is stale/unavailable and GPS accuracy is acceptable.
- If CAN remains 0 while good GPS reports >10 km/h for 5 seconds, switch to the GPS estimate and mark its source.
- Do not use an old/stale CAN value as live speed.

Gear strategy:
- Use P/R/N/D/S labels from the mapping above.
- For reverse, Logic/broker reverse state is the primary event signal; gear R is a cross-check.
- For any unrecognized raw value, show an explicit transition/unknown indicator and preserve the last valid gear briefly rather than mislabel it D.

## 11.3 Ignition and power states

| Signal | Frame | Values |
|---|---:|---|
| `PowerDistributionStatus` | 577 | 0=Off, 1=ACC, 2=Ignition ON, 3=Cranking |
| `Start_Switch_Status` | 564 | 0=Off, 1=ACC, 2=Ignition ON, 3=Cranking |
| `ACCRelaySt`, `IG1RelaySt`, `IG2RelaySt`, `StartRelaySt` | 577 | 1=relay energized |

Keep Off, ACC, Ignition ON, and Cranking as four separate states. `onAccStateChanged` may briefly become false for about 0.8 seconds during cranking; do not treat that transient as shutdown. Confirm shutdown only when `PowerDistributionStatus == 0` continuously for at least 2 seconds.

**Engine-running state is field-confirmed by the 17 November 2026 test.** Use the following pair of CAN signals:

- `Start_Stop_Green_LED_Output_Status` (frame 963): `1` = engine running; `0` = ignition ON with the engine stopped, in the tested states.
- `Anti_theft_status_indication` (frame 577): `0` = engine running; `1` = engine stopped, in the tested states. This is a corroborating signal and is inverted relative to the green LED signal.
- The two signals were separated and checked through two ignition cycles with the gear selector held fixed. Use a short stability/debounce interval and show an unknown state if the signals disagree or become stale.
- `CAR_RUN` in MCU Domain 3 and Logic `isRunning` are not reliable engine-running indicators: they may remain true with ignition ON and the engine stopped.

`KeyPositionStatus` is a short PEPS/key-detection pulse around ignition changes, not a stable key-present state. Do not use it alone as a key-fob presence indicator. The remote-key-left alert may use the now-confirmed engine-running state as one input, but key-absence detection itself remains experimental.

## 11.4 Doors, trunk, braking

| Signal | Frame / position | Meaning |
|---|---|---|
| `Front_LH_Door_Switch_Status` | 564, byte 1 bit 0 | 0=open, 1=closed |
| `Front_RH_Door_Switch_Status` | 564, byte 1 bit 1 | 0=open, 1=closed |
| `Rear_LH_Door_Switch_Status` | 564, byte 1 bit 2 | 0=open, 1=closed |
| `Rear_RH_Door_Switch_Status` | 564, byte 1 bit 3 | 0=open, 1=closed |
| `Trunk_Lid_Switch_Status` | 564, byte 1 bit 4 | 0=open, 1=closed; repeated physical cycles confirmed the polarity |
| `Bonnet_Switch_Status` | 564, byte 1 bit 5 | No usable transition; the bonnet signal did not change when exercised |
| `Brake_Pedal_Switch_Status` | 564/577/963 | 1=pressed, 0=released |
| `Hand_Brake_Switch_Status` | 564, byte 4 bit 2 | 1=engaged, 0=released |

The four side-door signals were individually exercised. The trunk signal was exercised in repeated open/close cycles and follows the same polarity (`0=open`, `1=closed`). Display it with normal freshness handling. The bonnet signal did not change when exercised and is not usable.

Do not show a seat-belt section: the owner explicitly excludes both driver and passenger belt UI. Passenger belt data did not change during the long drive; the vehicle is reported to have no passenger-belt sensor. Window and wiper signals have not shown useful transitions and are not requested features.

Central-lock state is available through `FLH_Actuator_Switch_Status`: `1=locked`, `0=unlocked` (stable state observed after commands). `Door_Lock_Output__Status` is an action pulse, not the persistent state: `2=lock command`, `1=unlock command` (unlock may pulse twice). Use the stable actuator state for the dashboard and treat output pulses as event diagnostics only.

## 11.5 Exterior lighting and other confirmed vehicle indicators

Use frame 963 for output state wherever possible.

Useful signals include:

- `Daylight_Status`: daytime-running-light state; 1 during the tested ignition-on/lights-off condition.
- `Position_Lamp_Status`: agrees with Logic illumination state.
- `Low_Beam_Status` and `High_Beam_Status`.
- `Front_Fog_Lamp_Status` and `Rear_Fog_Lamp_Status`.
- `Left_Indicator_Lamp_Status` and `Right_Indicator_Lamp_Status`; these are blink signals, so aggregate over a time window.
- `Hazard_LED_Output_Status`; aggregate both indicator sides and hazard state.
- `Brake_Lamp_Status` and `Reversing_Lamp_Status`.
- `Roof_Lamp_Status` and corner-lamp outputs when useful.
- `Screen_Heater_Relay__Status`: rear-window defroster/heater output.
- `Child_Lock_LED_Indicator_Output_Status`: child-lock indicator; display status only, do not control the lock.
- `Winter_Mode_Status` in frame 1218: 1=Winter mode on (pattern-based).
- `Transmission_Warning_Lamp` in frame 1218: a brief startup self-check pulse was observed; warn only if the signal persists beyond a self-check/debounce interval.
- Horn/relay signals may also be used by remote-lock confirmation sounds; do not treat the horn relay as an unambiguous manual horn event.

Lamp switches may be momentary; actual output signals are stronger evidence of current lamp state. Indicators must be rendered as blinking/active over a time window rather than inferred from a single sample.

## 11.6 TPMS

Module 2 frames:

- Frame 1042: raw pressure values FL/FR/RL/RR in bytes 0–3; raw tyre temperatures in bytes 4–7.
- Frame 1043: configuration, self-localization, pressure/temperature status, TPMS error, leak error, and sensor-battery state.

Conversions:

- `pressureBar = ceil(raw * 1.378 + 100) / 100`
- `temperatureC = raw - 40`
- Factory display format is one decimal place and unit `bar`; preserve internal precision but show one decimal by default.

Examples: raw pressure 94 = 2.30 bar (display `2.3`); raw 69 = 1.96 bar (display `2.0`); raw temperature 65 = 25 °C.

Show a wheel only when all readiness conditions hold:

1. `PEPS_TPMSSystemConfiguration == 1`.
2. The wheel's `SelfLocalizationStatus == 1`.
3. The wheel's `TPMSError == 0`.
4. The module data is recent enough to be considered live.

The 17 November 2026 test and the owner's comparison with the factory TPMS screen confirm that valid readings can be displayed from startup; vehicle movement is not required. The previous proposed rule requiring the raw pressure to change after app startup is superseded and must not be used. A raw value of 94 (2.30 bar) was observed as a common initial value in earlier sessions; the configuration/localization/error readiness conditions are the primary validity gate, with a freshness check as an additional safeguard.

Status codes:

- Pressure: 0 normal, 1 very low, 2 slightly low, 3 slightly high, 4 very high.
- Temperature: 0 normal, 3 slightly high, 4 very high.
- `TPMSError == 1`: sensor error.
- `AirLeakError == 1`: leak indication.
- `SensorLowBattery == 1`: sensor battery low.

Display each wheel separately, with pressure and temperature. Offer configurable alerts for low/high pressure, high temperature, leak, sensor error, and low sensor battery. Avoid duplicate alerts while the condition remains unchanged.

## 11.7 Ambient temperature

Frame 695, raw value in byte 0:

`temperatureC = raw * 0.5 - 40`

Raw values >=254 indicate unavailable. Smooth small one-degree variations for display, but retain the latest raw reading for diagnostics. Weather-app temperature and vehicle ambient sensor temperature must be displayed as separate readings.

## 11.8 PEPS, remote key, and security-related candidates

The following fields exist in the data model or vehicle frames, but their exact user-facing meanings are not fully established:

- `PEPS_ICMInd`
- `PEPS_ICMAlarm`
- `Anti_theft_status_indication`
- `IGSwitchSteerlockStatus`
- `PKE_RKE_LuggageUnlockSignal`
- Key-battery/PEPS status fields where present
- Remote lock/unlock and luggage-release event signals

Do not label raw bits directly as “key inside”, “key outside”, “key battery low”, or “anti-theft fault” without a reliable interpretation. However, the requested “remote key/fob has left the vehicle while the vehicle remains running” warning should be investigated as an experimental feature. See Section 15.7.

# 12. Steering-wheel controls and navigation keys

## 12.1 MCU hard-key listener

Field-confirmed registration:

- `registDataChangedListener(domain=4, listener)` returns 1 on success.
- Observed event: `domain=4, cmd=3, arg=4`.
- Payload integers: `[2, 0, 2, X]`.
- Raw key code: `X & 0xFF`.
- The high byte was consistently the key code +63.
- This listener emits one press event; it does not expose a release event.

Observed physical button map:

| Physical action | MCU code |
|---|---:|
| Volume up | 23 |
| Volume down | 24 |
| MODE | 13 |
| MUTE | 15 |
| Green phone button | 93 |
| Red phone button | 92 |
| Button labelled/identified by owner as Next | 100 |
| Button labelled/identified by owner as Previous | 99 |

## 12.2 Other button routes

- Volume up/down also reach the System State broker; avoid handling the same volume action twice.
- Next/previous arrive through `android.intent.action.MEDIA_BUTTON` and Android KeyEvents to the foreground Activity.
- Android media key 88 = `KEYCODE_MEDIA_PREVIOUS`; 87 = `KEYCODE_MEDIA_NEXT`.
- The physical next/previous labels and actual direction are not conclusively aligned. Use a configurable mapping rather than assuming direction.
- Logic domain 2 callback `onMediaButtonPressed` reports media key and source. Examples observed in code/runtime records include `88|3` and `87|3` for Bluetooth music and radio-related codes `114|0` / `113|0`.
- Do not depend on MediaSession as the only steering-key path.

The manufacturer hard-key event map also contains additional codes that may be useful if they are delivered on this unit:

`POWER 12`, `PREV 19`, `NEXT 20`, `PLAY_PAUSE 17`, `PLAY 49`, `PAUSE 48`, `FF 21`, `REW 22`, `RADIO 60`, `GPS 120`, `GPS_NAVI 126`, `USB 107`, `DIAL 95`, `HANG_UP 92`, `PICK_UP 93`, `BACK_CALL 169`, `BACK 171`, `HOME 172`, `MENU 173`, `SCREENSAVE 174`, `EQ 28`, `TFT_LAMP 117`, `TFT_RESUME 84`, `TFTOFF 1003`, `ONE_KEY_SAVE 181`, `SEL_DEC 182`, `SEL_INC 183`, `ENTER 37`, `UP 44`, `DOWN 45`, `LEFT 46`, `RIGHT 47`.

Treat these additional values as candidate mappings, not as confirmed physical buttons on this vehicle.

## 12.3 Custom button mapping

Create a steering-wheel assignment page:

- Display each recognized physical event and allow the owner to assign an action.
- Actions may include volume, mute, next, previous, play/pause, Home, Back, open music, open radio, open navigation, open app drawer, switch dashboard layout, or open a selected app.
- Persist mapping locally.
- Provide a safe default mapping and a reset button.
- Prevent a single event from being handled by both the system factory app and the launcher in a way that doubles volume or media commands.
- A long-press mapping is supported only on routes that expose reliable key-down and key-up timing. Do not infer press duration from the MCU listener's single event.
- Green/red phone buttons should be observed as inputs, but do not claim they can answer/reject calls through the launcher until a permitted call-control adapter succeeds.

# 13. Media architecture: source awareness and smooth switching

## 13.1 MediaSourceCoordinator

The launcher must know whether the current active source is Radio, USB, Bluetooth music, Bluetooth call, AUX, video, phone-link, or a third-party app.

Use:

- Logic `getSourceId()` and `getThirdSourceId()`.
- Logic domain 2 callbacks `onSourceChanged`, `onThirdSourceChanged`, and `onFoucsStateChanged`. In `onSourceChanged(value, extra)`, the first value is the new source and the second is the previous source (field-correlation confirmed during USB insertion/removal).
- `getFocusState`, `hasFocusById`, and `getFocusStateById` where appropriate.
- MCU `MCU_SOURCE` as a cross-check, not as the same ID namespace.
- System state and Settings.System Bluetooth indicators.

Persist the user's **preferred media card/source** separately from the **actual active source**. The card should always report actual source state where available. Do not force a source switch when the launcher opens or resumes.

The media coordinator must continue to observe factory media applications while they are in the foreground. When the user returns to the launcher, refresh the displayed state instead of resetting it to a default source.

## 13.2 USB music

Service component:

`com.zhonghong.yzmusic/com.zhonghong.music.model.service.UsbMusicService`

AIDL descriptor:

`com.zhonghong.mediaaidl.usbmusic.IUsbMusicAidlInterface`

Transactions:

| Code | Method |
|---:|---|
| 1 | `registerDataChange(listener)` |
| 2 | `unregisterDataChange(listener)` |
| 3 | `isPlaying()` |
| 4 | `getTitle()` |
| 5 | `getAlbum()` |
| 6 | `getArtist()` |
| 7 | `setMusicSource()` |
| 8 | `next()` |
| 9 | `prev()` |
| 10 | `playPause()` |
| 11 | `play()` |
| 12 | `pause()` |

Listener:

- 1 `onId3(String title, String artist, String album)`
- 2 `onPlayState(boolean playing)`

The latest field integration confirms binding, listener registration, metadata reads, and all listed transport commands. `playState` may flicker during track changes; re-query `isPlaying()` after a state event before presenting the final play state.

Media library provider:

`content://com.zhonghong.media`

Tables/paths:

- `audio(_id, path, name, parent_path, title, album, artist)`
- `id3(path, title, album, artist, name, parent_path, uuid, file_size)`
- `video(_id, path, name, parent_path)`
- `image(_id, path, name, parent_path)`
- `txt(_id, path, name, parent_path)`
- `status(path, state)` and `scan_state`

There is no confirmed AIDL method to start an arbitrary file by path. The launcher may implement its own browse/favourites list and then open the factory USB music list for exact track selection, or experiment with a supported intent if one is discovered. Keep the factory activity as fallback.

Handle USB insertion/removal, rescanning, empty library, null ID3 fields, duplicate file names, and stale metadata. Listen for `USB_DEVICE_ATTACHED/DETACHED`, `MEDIA_MOUNTED`, `MEDIA_UNMOUNTED`, and `MEDIA_EJECT`. On detach, the service emitted empty ID3 fields and `onPlayState(false)` and the active source returned to the pre-handshake state. On insertion, mount and source events arrived before ID3/play-state callbacks, and the factory player automatically began playback in the tested case. Clear old metadata immediately when the USB device is removed or source changes.

## 13.3 Bluetooth phone music

Field-confirmed:

- Connection state is readable through `Settings.System` keys such as `bt_connected` and through SystemState callbacks/getters.
- `AudioManager.dispatchMediaKeyEvent(KEYCODE_MEDIA_PLAY_PAUSE=85)` changed the phone's playback state while Bluetooth music was the active source.
- Broadcast `net.easyconn.a2dp.acquire` to `com.zhonghong.bluetooth` prepares/acquires the factory Bluetooth music source. The expected Logic source is 3; the MCU source equivalent may be 13. A pre-handshake value 4099 may appear.
- After the acquisition path, steering-wheel media buttons can be routed through the Logic source callback in the supported lifecycle.
- `zhbt_service` is not registered on this firmware. The manifest-declared `BtCtrlManagerService` returns null from `onBind()`.
- The Bluetooth provider's `btmusic` row exists but its useful metadata fields were null. The phone provider returned null/empty contacts and call-log data in the tested queries.
- Outgoing-call event sequence observed three times: `notifyBTPhoneState` emits `0` then `2` as a same-millisecond pair at call start (and a repeated `0`/`2` pair roughly 2–2.5 seconds later), then `7` followed by `3` at call end. Act on the second value of each pair. Logic focus changes to `-2` near call start and `1` at call end; `onThirdSourceChanged` reports Bluetooth phone source `13` at start and `4096` at end. `sys.btcall` is `true` during the observed call and `false` afterwards; before its first initialization it may be unset, which means UNKNOWN rather than idle. Incoming calls and ringing-versus-answered distinction remain unconfirmed.
- The GOC internal Bluetooth stack parses title/artist/album, but no usable public external metadata interface has been established for ordinary A2DP.

Implementation strategy:

1. Monitor coarse Bluetooth connectivity and call state.
2. Try public Android media-key dispatch for play/pause.
3. Where the owner explicitly enables advanced Bluetooth control, try the factory `net.easyconn.a2dp.acquire` hand-off and observe Logic domain 2/source/focus.
4. Use MediaSession/MediaBrowser or notification-based metadata only if a compatible session/notification source is actually exposed to the app at runtime.
5. Use `net.easyconn.music.status` metadata only when the linked phone is playing music inside the supported phone-link application; it is not a generic A2DP metadata source.
6. If track metadata is unavailable, show connected device / source / play-state with a factory Bluetooth Music shortcut. Do not display stale track text as current.

The Bluetooth helper lifecycle has known weaknesses: when source 3 is already active, an acquire path may skip callback registration; a release handler is not reliably present; and source/mute cleanup may be incomplete. Therefore advanced control must be isolated behind a feature toggle, must avoid repeated acquire broadcasts, must capture previous source/mute/focus state, and must attempt restoration on disconnect/focus loss. If restoration cannot be confirmed, return to the factory BT Music UI fallback without affecting the rest of the launcher.

Do not open `/dev/goc_serial` or share the factory Bluetooth serial stream. That path can compete with the factory process.

## 13.4 Radio

MCU Domain 1 read-all keys include:

`getfreq`, `freq`, `scan`, `loc`, `st`, `stind`, `aps`, `RADIO_AREA`, `RADIO_SREACH_STATE`, `RADIO_PLAYSTATE`, `AUX_PLAYSTATE`, `signlevel`, `HAVESIG`, `RADIO_NAME`, `RADIO_TEXT`, `PTY`, `TP`, `TP_INFO`, `TA_MODE`, `RDS_ON_OFF`, `RDS_TA_MODE`, `AF`, `EON`, `INTRO`, `LAGEL_FREG`.

Frequency encoding:

- FM: band 0, frequency units 10 kHz; range 8750–10800, step 10. Example 10510 = 105.10 MHz.
- AM: band 3, frequency in kHz; range 522–1620, step 9.
- Encoded frequency: `(band << 14) | (frequency & 16383)`.

Field-confirmed:

- Domain 1 read-all works, but if radio status is `off`, frequency fields may be unavailable.
- A right-seek request `{"RADIO_SREACH_R":0}` in Domain 4 moved the station from 10510 to 10550.

Factory-code-supported operations include:

- `setSourceId(0)` for radio source.
- Domain 1 `{"RADIO_PLAYSTATE":0}` play and `1` pause.
- Domain 1 `{"freq":encodedValue}` tune.
- Domain 4 `{"RADIO_SREACH_R":0}` / `{"RADIO_SREACH_L":0}` seek.
- Domain 1 `{"scan":0}` and `{"stop_scan":0}`.

Implement radio controls through a `RadioAdapter` with read-after-write confirmation and a factory-screen fallback. Provide FM first; AM and RDS features may be exposed as experimental controls when the tuner is active and the read-back succeeds. Keep local favourite stations in the launcher; factory presets are stored in the factory app's private database.

Factory radio Activity: `com.zh.yzradio/.MainActivity`.

## 13.5 Video, pictures, and AUX

- USB video's declared Binder service does not provide a usable Binder on this firmware. Open the factory video Activity: `com.zhonghong.video_activity`.
- Picture viewing can use the factory picture activity/package after runtime resolution.
- AUX factory Activity: `com.zh.auxin/.MainActivity`; Logic source 11; `Settings.System system_state_aux` may indicate AUX state.
- Inline/PiP playback is not a requirement. An embedded local WebView or custom player may be considered only for formats and playback engines that are demonstrably compatible with Android 7.1.2 and the unit's codecs.
- Never provide a setting that bypasses the factory video lock while the vehicle is moving. Do not autoplay videos at startup.

# 14. Phone calls, contacts, and call history

The owner wants a polished phone experience. Implement the best supported experience without assuming a missing manufacturer interface exists.

## 14.1 Call-state observation

Available signals:

- `sys.btcall`: `true`, `false`, or absent/unset.
- `SystemStateInterface.getBluetoothInCallState()`.
- System-state callback `notifyBTPhoneState(int)`.

The field-observed call sequence included paired callbacks, and the second value of each pair was useful. Use `sys.btcall` as an active-call indicator after it has been set at least once; before that, treat absent/unset as unknown, not false. Cross-check with the broker getter/callback.

The state source can support a small call-status card, call timer, phone shortcut, and audio-announcement suppression. It does not expose the contact name or number.

## 14.2 Contact and call-log discovery chain

Try these adapters separately when the Phone page is opened:

1. Manufacturer Bluetooth provider `content://com.zhonghong.bluetooth.provider.btinfo` (`btbase`, `btmusic`, `btcontacts`).
2. Manufacturer phone provider `content://com.car.phone_data/contacts`, `/contacts_favorite`, `/call_log`, `/force_contactes`, `/force_calllog`.
3. Standard Android `ContactsContract` and `CallLog.Calls`, after checking permissions.
4. Any public, exported contact/call integration service or broadcast discoverable from installed packages.
5. User-created local favourites/manual contacts as a local convenience.

The tested manufacturer provider queries returned null/empty useful data, but this should not stop the application from safely checking other public Android stores. Do not assume an empty provider is populated by Bluetooth PBAP. If a provider becomes usable, paginate, close cursors, and handle deleted/duplicate contacts.

If no usable contact source is available, provide a polished factory BT dialer shortcut and an optional favourites list entered manually by the owner.

## 14.3 Incoming-call interface and call controls

- Keep the factory Bluetooth call UI as the primary interaction while it is active. A custom overlay may be hidden beneath the native call UI; do not depend on overlay precedence.
- The launcher may display an incoming/active-call card when it receives a reliable state/notification event, with caller details only if a real contact/number source is available. An optional `NotificationListenerService` adapter may be explored for call notifications if the system exposes them and the owner explicitly enables notification access.
- Add Answer / Reject / End controls as an **experimental call-control adapter**, not as assumed working functionality. Candidate methods include: actions/`PendingIntent`s supplied by the native call notification (if present), supported public Android Telecom/call intents where applicable, supported public headset/media-key dispatch, or an explicitly exposed factory action discovered at runtime. Probe each route independently and retain the factory dialer as fallback. Do not use hidden APIs, privileged input injection, or guessed broadcasts.
- Never trigger answer/reject automatically from a guessed key code. A green/red steering-wheel event is an observed input code, not proof that a third-party app can issue the corresponding call command.
- If no permitted call-control route succeeds, open `android.bluetooth_btdial` and allow the factory UI to handle the call.
- Do not show fake contact names, numbers, call history, or call duration.

Factory phone screens:

- `android.bluetooth_btdial`
- `android.bluetooth_btsettings`
- `android.bluetooth_btmusic`

# 15. Vehicle alerts and local Arabic audio

## 15.1 Alert engine

Create a centralized alert engine with:

- Event validation and freshness checks.
- Severity levels (informational, warning, critical).
- Per-alert enable/disable controls.
- User-configurable delay, threshold, and repeat interval where appropriate.
- Debounce and deduplication; do not repeat a message continuously while a state remains unchanged.
- Visual alerts and optional audio recordings.
- Alert history with timestamp and source signal.
- Mute-all, night quiet mode, and per-alert volume/category settings.

Potential supported alerts:

1. Side door open.
2. Trunk open (field-observed; offer an independent enable/disable setting).
3. Parking brake still engaged while vehicle speed is above a user threshold.
4. Engine-running state with a door opened or another owner-configured condition, using the field-confirmed engine-running state.
5. TPMS pressure too low/high, tyre temperature high, sensor error, leak, or low sensor battery after readiness checks.
6. Transmission warning lamp that remains active after the startup self-check interval.
7. Maintenance due/overdue.
8. User-configured overspeed warning.
9. Exterior lights remaining on after ignition/power transitions off, provided the actual lamp-output signal is still active after debounce.
10. Optional winter-mode, rear-defroster, and child-lock status notifications; these should normally be visual status, not repeated spoken alarms.
11. Remote-key/fob-left-vehicle warning (experimental; Section 15.7).

Do not include seat-belt widgets in the standard dashboard, consistent with the agreed product scope. Bonnet, wiper, and window signals are not currently useful enough for normal widgets, but their adapters may remain as disabled experimental candidates if another reliable source is discovered. Do not use raw airbag-health/crash flags, unverified fuel-low data, or pulse-only central-lock signals to generate normal alerts.

## 15.2 Arabic recorded voice alerts

The head unit has no Arabic text-to-speech engine. Use local Arabic audio recordings for the initial release. The recording library should be replaceable and extensible so the owner can supply better voice files later.


Suggested recording set:

- “مرحباً إسماعيل”
- “انتبه، الباب الأمامي الأيسر مفتوح”
- “انتبه، الباب الأمامي الأيمن مفتوح”
- “انتبه، الباب الخلفي الأيسر مفتوح”
- “انتبه، الباب الخلفي الأيمن مفتوح”
- “انتبه، الصندوق مفتوح”
- “انتبه، فرامل اليد مفعّلة”
- “انتبه، ضغط أحد الإطارات منخفض”
- “انتبه، يوجد خلل في حساس ضغط الإطارات”
- “انتبه، الأضواء ما زالت تعمل”
- “تنبيه، السيارة قد تكون في وضع التشغيل والريموت خارجها” (only if the experimental remote-key detector is enabled and reaches its configured confidence/time threshold).

Use separate audio files for each fixed phrase. Do not concatenate Arabic words or rely on unavailable TTS to construct variable sentences.

## 15.3 Startup greeting

Provide independent settings for:

- Enable/disable startup greeting.
- Select greeting clip and volume.
- Play once per ignition/session transition, after power state has stabilized.
- Do not repeat on every callback or process resume.
- Suppress greeting during a call, reverse, another higher-priority alert, or while the owner has muted voice announcements.

## 15.4 Audio focus and alert priority

Suggested priority:

1. Critical vehicle warning.
2. Factory call/phone interaction.
3. Important vehicle warning.
4. Navigation announcement.
5. Informational announcement.
6. Startup greeting.

The alert manager must not leave media muted, steal focus permanently, or create a volume jump. Store/restore previous audio state when an alert adapter changes it. Respect the user's global mute and per-category settings. The factory audio stack exposes a custom `STREAM_NAVI = 10`; use this only after checking the stream is accepted by the current audio service. The `navi_mix_value` setting was not available in the observed settings database, so do not assume a writable navigation-mix slider exists. Prefer the factory focus/ducking behaviour; a separate mixer is an optional experimental adapter.

## 15.6 Mute and customization

Settings must include:

- Master voice-alert enable/disable.
- Startup greeting enable/disable.
- Separate controls for door, trunk, tyre, handbrake, overspeed, maintenance, remote-key, and system alerts.
- Voice-alert volume and optional quiet-hours schedule.
- Test-play button for each recording.
- Choice of voice/recording pack if the owner later installs another pack.

## 15.7 Experimental remote-key/fob-left alert

The owner specifically wants a warning if the remote fob is taken away from the car while the vehicle remains in a running/operating state.

No single reliable third-party signal has been established for this exact event. The software should investigate the available PEPS/anti-theft/keyless candidate fields and any public factory events, including:

- `PEPS_ICMInd`
- `PEPS_ICMAlarm`
- `Anti_theft_status_indication`
- `IGSwitchSteerlockStatus`
- `PKE_RKE_LuggageUnlockSignal`
- Other decoded PEPS/key-battery/remote signals available in frames 564/577 or related modules.

Implementation proposal:

- Create an experimental detector that correlates candidate keyless state transitions with the four-state power/ignition model and confirmed engine-running state.
- Use a state machine and stable-duration thresholds, not a single raw bit.
- Record diagnostic transitions locally (without VIN/TUID/device identifiers) so the developer can inspect the pattern.
- Keep the alert disabled by default until one unambiguous condition can be distinguished from ordinary door unlock, ignition, lock, and luggage-release events.
- If a plausible but not fully certain detector is enabled by the owner, label it as experimental and provide sensitivity/disable settings. Never present a raw PEPS field as confirmed key-outside state.
- Use the local Arabic recording only after the detector reaches its configured confidence/time threshold.

This feature should be a separable module so its signal interpretation can improve without changing the dashboard architecture.

# 16. Trip computer and driving information

Provide a proper trip-computer section similar to modern automotive dashboards.

## 16.1 Core trip metrics

- Current trip distance.
- Trip elapsed time.
- Average speed.
- Maximum speed.
- Start and end time.
- Odometer at start and end.
- Distance derived from ODO delta; optionally cross-check with integrated CAN speed.
- Average/maximum outside temperature and valid tyre readings during the trip.
- Event/alert timeline.
- Optional GPS start/end location and saved parking position.

The engine-running signal is now field-confirmed. The trip module may separately record ignition-session duration and engine-running duration; keep these as distinct metrics because ACC/ignition time is not the same as engine runtime.

## 16.2 Trip lifecycle

- Start an ignition session when power enters ACC/ignition ON. Track engine-running intervals separately from `Start_Stop_Green_LED_Output_Status` and its corroborating signal.
- Distinguish short ACC transitions and START/cranking from true shutdown.
- End the session only when `PowerDistributionStatus == 0` has persisted for at least 2 seconds, then apply a short grace period for service reconnect/sleep transitions.
- On process restart, reconcile the persisted session with current ODO/time and close/recover it without duplicating a trip.
- Support manual start/stop/reset for unusual cases.

## 16.3 Fuel log and efficiency

There is no confirmed native CAN fuel-consumption source in the vehicle integration. Provide:

- Manual refuelling record: date, litres, cost (optional), ODO, and note.
- Manual tank/full-tank tracking and average consumption calculation when there are enough user-entered records.
- Optional OBD-derived fuel values only when an external adapter actually provides the relevant PID.
- Mark estimates and manual values distinctly from live ECU values.

Do not show a fabricated fuel level or consumption number.

## 16.4 Driving statistics

Optional statistics may include:

- Speed distribution and distance/time bands.
- Smoothness events based on speed/brake changes, with conservative thresholds.
- Acceleration-time measurements computed from recorded speed samples, saved for later review.
- An optional 0–100 km/h performance page only for controlled/private testing and not as a primary driving widget. Do not encourage performance testing on public roads or while the driver is interacting with the screen.

# 17. Maintenance manager

Build a local maintenance book with editable intervals by distance, time, or date. Include reminders, service history, notes, and reset-after-service actions.

Suggested default catalogue (owner-editable):

1. Engine coolant inspection.
2. Engine oil level inspection.
3. Tyres and wheels inspection.
4. Windscreen washer fluid inspection.
5. Alternator/A-C belt inspection.
6. Engine oil replacement.
7. Engine oil filter replacement.
8. Timing belt inspection.
9. Spark plug inspection.
10. Engine air filter inspection/replacement.
11. Fuel line inspection.
12. Battery inspection.
13. Electrical system inspection.
14. Brake pipes/hoses inspection.
15. Parking brake inspection.
16. Brake fluid inspection/replacement.
17. Brake pads and discs inspection.
18. Suspension inspection.
19. Brake pedal inspection.
20. Cabin A/C filter replacement.
21. Transmission fluid inspection.
22. Coolant replacement.
23. External fuel filter replacement.
24. Tyre inspection/replacement.
25. CVT fluid and filter service.
26. Internal fuel filter replacement.

Do not hard-code service intervals from another vehicle or a generic launcher. Provide editable distance/time intervals and leave them unconfigured until the owner enters the correct Saipa schedule or confirms the factory schedule.

## 17.1 Factory maintenance values

Read these `Settings.System` keys where present:

- `CAR_ENGINE_OIL_CHANGE_REMAIN_TYPE`
- `CAR_ENGINE_OIR_FILTER_CHANGE_REMAIN_TYPE`
- `CAR_ENGINE_AIR_FILTER_CHANGE_REMAIN_TYPE`
- `CAR_FUEL_FILTER_CHANGE_REMAIN_TYPE`

The stored string format is `targetInterval_previousServiceOdometer`, for example `4000_33926`.

Factory-style calculation:

`remainingKm = targetInterval - (currentOdometerKm - previousServiceOdometerKm)`

A previous sample showed `4000_33926` for the four listed records. The current odometer later matched 35,179 km on the instrument cluster, so that old sample must not be used as a current remaining-distance figure. Read the current values dynamically and let the owner confirm/edit maintenance history.

Keep factory-derived reminders separate from the launcher's manually recorded service history.

# 18. Additional optional modules

## 18.1 Weather

- Current conditions, temperature, wind, and short forecast.
- User-selected location or GPS-based location.
- No-cost provider where possible; cache last successful response.
- Offline state should show last update time or unavailable, not a false current reading.
- Weather temperature must be kept distinct from the vehicle ambient-temperature sensor.

## 18.2 Maps and compass

- User-selectable installed navigation app.
- Optional lightweight OSM map card using an Android-7-compatible map library.
- GPS position, bearing/compass, and parking location.
- Tile caching only in accordance with the chosen map provider's terms and usage policies.
- The launcher must not delay startup while a map loads.

## 18.3 OBD-II / ECU diagnostics (external adapter required)

An optional diagnostics module may support a compatible ELM327 Bluetooth adapter, separate from the factory CAN Binder service.

Potential functions:

- Connect/disconnect adapter.
- Read standard diagnostic trouble codes (DTCs).
- Display code, description, status, and timestamp.
- Provide a clear distinction between generic OBD codes and manufacturer-specific CVT information.
- Read live PIDs only when the adapter reports support.
- Do not clear codes or run actuator tests in the initial implementation.
- Do not claim a Bluetooth adapter is available merely because the vehicle's built-in Bluetooth is connected. The head unit's `BluetoothAdapter` returned no ordinary Android adapter in the observed environment; the built-in phone Bluetooth is managed by a factory GOC stack. Discover an OBD adapter over Bluetooth, Wi-Fi, or USB at runtime rather than assuming Bluetooth SPP is available.
- Handle possible conflicts between the external OBD adapter and the factory Bluetooth phone/music connection.

## 18.4 Custom IPTV / streaming page

An optional page may allow the owner to add personal, lawful stream URLs or playlists. Do not bundle unlicensed channel lists, auto-start video, or show video while the vehicle is moving. If no URL has been added, hide the page or show an add-source action.

## 18.5 Picture and local file utilities

- Open local image gallery and factory picture viewer.
- Offer image/file browsing from mounted USB drives.
- Do not assume the root of `/storage/udiskN` is writable. Use app-private external storage or internal storage for exports.

## 18.6 Vehicle information and help

Provide a vehicle information page for:

- Vehicle model and owner-editable details.
- Live CAN data summary.
- Service records and useful driver notes.
- Explanation of the CVT P/R/N/D/S selector and Sport mode.
- Safe parking/operating guidance sourced from the correct Saipa owner manual.

Do not present generic CVT adaptation, throttle reset, or transmission relearn instructions as verified procedures for this exact vehicle without an applicable official manual. Do not execute these procedures electronically.

# 19. Settings and customization center

A complete launcher Settings section is required. Use categories and searchable settings; avoid one very long undifferentiated screen.

## 19.1 Appearance

- Layout/theme selection with previews.
- Customizable idle clock/screensaver (layout, date/time, dimming, and start delay).
- Colour palette and custom accents.
- Background and vehicle illustration settings.
- Widget visibility/size/placement where supported.
- Digital/analog speed gauge style.
- Numeral style.
- Font size and font pairing.
- Animation intensity.
- Day/night: Auto / Day / Night.

## 19.2 Language and regional formats

- Arabic default.
- English option.
- Persian option.
- Correct translations and automotive terminology in each language.
- 12/24-hour clock.
- Gregorian / optional Solar Hijri / optional Hijri date.
- km/h default, with mph as an optional unit setting if desired.
- Celsius default; Fahrenheit optional.
- Bar default for TPMS; other units optional if implemented.

## 19.3 Media and audio

- Preferred media card source.
- Auto-detect actual source.
- Factory app shortcuts.
- Media key mapping.
- Volume, mute, bass, mid, treble, balance, fade, beep and separate navigation/TTS/BT levels.
- Screen brightness and reset.
- Optional media visualizer with a performance-friendly mode.

## 19.4 Alerts and voice

- Per-alert toggles and thresholds.
- Global voice mute.
- Greeting toggle and recording choice.
- Voice-alert volume.
- Quiet hours.
- Experimental remote-key alert toggle and sensitivity.

## 19.5 Apps and navigation

- Preferred navigation app.
- App drawer categories and favourites.
- Dashboard shortcuts.
- Phone-link application shortcut.
- Default file manager/browser shortcut.
- Emergency/factory UI shortcut and long-press delay.
- Optional floating return button.

## 19.6 Vehicle, trip, and maintenance

- Trip-session rules and auto/manual controls.
- Save GPS trip locations toggle.
- Odometer source preference (ICM/BCM/auto).
- Maintenance intervals and history.
- Fuel/refuelling log.
- Speed warning threshold.
- TPMS alert threshold options.

## 19.7 Diagnostics and privacy

- Service binding status.
- Active adapter per feature.
- Data freshness and last-update timestamps.
- Last error per adapter.
- Export diagnostic logs with VIN/TUID/device identifiers excluded.
- Clear cached locations/trip history.
- Reset launcher settings without changing vehicle settings.

# 20. Factory applications and useful system entry points

Check that an Intent resolves before launching. Known targets include:

| Function | Known action/component/package |
|---|---|
| USB music | `com.zhonghong.intent.action.music` or `com.zhonghong.usb_music_activity` |
| USB music list | `com.zhonghong.usb_music_list` |
| USB video | `com.zhonghong.video_activity` |
| Radio | `com.zh.yzradio/.MainActivity` |
| Bluetooth dialer | `android.bluetooth_btdial` |
| Bluetooth settings | `android.bluetooth_btsettings` |
| Bluetooth music | `android.bluetooth_btmusic` |
| Sound/system settings | `com.zhonghong.action.set` |
| Equalizer | `com.zhonghong.action.eq` |
| Car settings / TPMS / passenger-airbag factory page | `com.zhonghong.carsetting/.MainActivity` |
| AUX | `com.zh.auxin/.MainActivity` |
| Factory launcher media page | `com.zhonghong.launcher.MEDIA_ACTION` |
| Factory launcher navigation page | `com.zhonghong.launcher.NAVI_ACTION` |
| File manager | `com.estrongs.android.pop` |
| Browser | `com.xbrowser.play` |
| Target/Polnav | `com.polstar.polnav6` |
| Neshan | `org.rajman.neshan.traffic.tehran.navigator` |
| Google Maps | Discover installed package/activity dynamically |
| Android Settings | `com.android.settings` |
| Factory HOME | `com.zhonghong.launcher/.activity.LauncherActivity` |

Other known factory packages include `com.zhonghong.can`, `com.zhonghong.aidlserver`, `com.zhonghong.bluetooth`, `com.zhonghong.carsetting`, `com.zhonghong.launcher`, `com.zhonghong.logic`, `com.zhonghong.mcu`, `com.zhonghong.mediascan2`, `com.zhonghong.yzmusic`, `com.zhonghong.yzvideo`, `com.zhonghong.yzpicture`, `com.zh.settings`, `com.zh.yzradio`, and `com.zh.auxin`. Enumerate launchable activities at runtime and make the app drawer adaptable to package changes. A manifest declaration or successful `resolveActivity` only proves that a target can be found; it does not guarantee that every activity can be launched from a third-party app. Attempt the launch safely and retain a fallback.

Do not expose factory update, MCU firmware update, or factory test tools as ordinary dashboard buttons. They may remain in a hidden service/diagnostic list only if an explicit developer mode is implemented, and they must not be invoked by normal users.

# 21. Connectivity and device-status controls

Provide a compact Connectivity Center page and top-strip indicators for:

- Bluetooth state and paired/connected device name where available.
- Wi-Fi enabled/connected state, SSID/signal where permitted.
- GPS/location state.
- Network reachability.
- USB attached/mounted state.
- Optional battery/ACC status where the platform exposes it.

Quick actions:

- Bluetooth toggle via public Android API where permitted; otherwise open Bluetooth settings.
- Wi-Fi toggle via `WifiManager` where permitted; otherwise open Wi-Fi settings.
- GPS: status plus direct Settings shortcut; do not claim a third-party toggle succeeded if Android blocks it.
- USB: display current mounted drives and open file/media browser.
- Phone link: launch its installed app.

A status icon must reflect the actual device state after the action, not merely the button press.

# 22. Performance and reliability on Android 7.1.2

The target is older and 32-bit. Optimize from the beginning:

- Prefer native Android Views/RecyclerView/custom drawing over a heavyweight UI stack.
- Keep the initial dashboard lightweight and render the selected layout only.
- Avoid loading large images or maps during initial launch.
- Use vector assets and compressed local images.
- Keep animation limited and pause nonessential animation when the screen is inactive or data is stale.
- Throttle chart redraws and status refreshes.
- Avoid continuous high-frequency polling; use callbacks and low-rate refresh.
- Use bounded caches and background executors.
- Avoid memory leaks from callbacks, Activities, Services, and static references.
- Ensure the app does not block the main thread during Binder reconnect, media scanning, network requests, or database work.
- Keep a watchdog for adapter-level timeouts, not a watchdog that force-kills the whole app.
- Use a crash-safe local database migration strategy.

# 23. Data storage and privacy

Use Room/SQLite or another Android-7-compatible local persistence layer for:

- User settings.
- Layout/theme selection.
- App shortcuts/favourites.
- Steering-wheel mappings.
- Alert settings and event history.
- Trip history.
- Maintenance records.
- Manual fuel logs.
- User map/navigation preference.
- User-added IPTV/stream URLs.

Do not store VIN, TUID, serial number, or other device identifiers. Save GPS trip locations only when the user enables the feature, and provide clear deletion controls. Diagnostic logs should be bounded, local, and exportable without private identifiers.

Use the system time zone `Asia/Tehran` and do not change system time. The UI language and calendar display are launcher settings, independent of Android locale.

# 24. Alerts and safety presentation rules

- Never cover the factory reverse camera. The owner has confirmed that the original system switches to the factory camera automatically when R is selected and returns when leaving R, while a third-party launcher is in use. Preserve that system behaviour; do not create a replacement camera or overlay.
- Do not open a new full-screen dashboard over the reverse camera.
- Do not display seat-belt widgets.
- Do not display bonnet, wiper, or window widgets in the standard release; retain the option to add them later if a reliable signal source is discovered and validated.
- Do not infer airbag health, crash condition, or passenger-airbag cutoff from raw frame-722 values. Provide a shortcut to the factory car-settings page.
- Do not show a persistent central-lock state from pulse signals.
- Do not label an ignition state as confirmed engine running.
- Do not show stale TPMS or media values as current.
- Keep factory call UI able to own the screen when a call arrives.
- Video/streaming pages must not be shown or operated while the vehicle is moving. Do not provide a bypass for any factory video safety lock.
- Audio alerts must not mask factory reverse sensor tones or call audio.
- Keep controls large and avoid multi-step interactions on the primary driving screen.

# 25. UX benchmark: expected modern car-launcher features

Current car-launcher products commonly emphasize customizable home layouts, app grids/favourites, widgets, trip computers, speedometers, media controls, weather, compass, connectivity status indicators, adjustable clocks/screensavers, one-touch access to applications, and customizable widget actions. These are useful design patterns, not a reason to copy another product's branding or exact artwork.

Incorporate the following feature set where it fits this head unit:

- Multiple home pages and genuinely different dashboard layouts.
- App drawer with search, favourites, folders/categories, and quick launch.
- Customizable shortcuts and widgets.
- Trip computer with current/day/history statistics.
- Speedometer using CAN first and GPS fallback.
- Media integration across multiple sources.
- Weather and compass.
- Connectivity status indicators and quick actions.
- Day/night themes and adjustable clock/screensaver.
- Custom backgrounds and font sizing.
- Local notifications/alerts.
- Optional system-app access and a fast return-to-home control.

Do not add features simply because another launcher advertises them. Prefer functions grounded in this vehicle's interfaces or implementable locally without external hardware.

# 26. Implementation phases

Implement in phases so the product remains buildable and usable throughout. The owner should not be asked to repeat a long series of already completed vehicle experiments. Use the known integration contracts in this document and build diagnostic tooling into the application. The AI Studio agent should continue through the phases autonomously, compiling and preserving a working state after each phase.

## Phase 0 — AI Studio project setup and technical validation

- Select the native Android platform in Google AI Studio Build.
- Inspect the generated Kotlin/Compose/Gradle template and current Android CLI capabilities.
- Establish the single-activity, single-app-module project baseline, package structure, app ID, Gradle configuration, and API 25 compatibility strategy.
- Set `minSdk` to 21 where all selected dependencies permit it; never allow a final `minSdk` above 25. Set `targetSdk` to 22.
- Verify that an APK can be generated with `:app:assembleDebug` before building the full product.
- Add the local simulation provider and a minimal diagnostic page early so the emulator has meaningful vehicle states.
- Save the initial source ZIP/checkpoint and create `PROJECT_STATUS.md`.

## Phase 1 — Native launcher shell

- Kotlin project, manifest, HOME/LAUNCHER declarations, 32-bit packaging.
- Arabic/English/Persian resource framework.
- App drawer and factory-app catalogue.
- Settings navigation and emergency factory-UI return.
- Five or more dashboard layouts and separate theme engine.
- Local persistence.

## Phase 2 — Vehicle data core

- CAN, Logic, MCU, and SystemState repositories.
- Signal decoder and validity/freshness layer.
- Speed, odometer, P/R/N/D/S, doors, trunk, brakes, lights, ambient temperature, TPMS.
- Dynamic vehicle illustration.
- Reverse-camera pass-through behaviour.

## Phase 3 — Media and connectivity

- MediaSourceCoordinator.
- USB music controls and media library.
- Bluetooth connection/call state and standard media-key control.
- Experimental Bluetooth source hand-off with source/focus restoration.
- Radio read/control adapter and factory fallback.
- Wi-Fi/Bluetooth/GPS/USB top-bar state and quick actions.
- Phone-link app discovery and status.

## Phase 4 — Driver utilities

- Trip computer, session history, parking location.
- Maintenance manager and factory reminder reader.
- Alert engine and Arabic local recordings.
- Vehicle status details page.
- Navigation app selector.

## Phase 5 — Optional and experimental modules

- Contacts/call-history discovery adapters and experimental call control.
- Remote-key/fob-left experimental detector.
- Weather, OSM map, compass.
- OBD-II/ELM327 adapter.
- Custom IPTV/URL page.
- Optional performance statistics.

# 27. Engineering tests and acceptance criteria

The developer should implement automated unit tests and safe integration checks using the known signal definitions and sample payloads. These are development/QA tasks, not a request for the owner to repeat prior vehicle experiments.

## 27.1 Unit tests

At minimum:

- CAN Intel/little-endian extraction.
- Frame 1218 speed conversion and stale-data handling.
- Frame 800/1219 32-bit odometer decode and kilometre conversion.
- P/R/N/D/S mapping and unknown/transition values.
- Side-door and trunk polarity.
- Brake and handbrake polarity.
- PowerDistributionStatus states and cranking false-pulse handling.
- Shutdown debounce of at least 2 seconds.
- Lamp output and blink-window aggregation.
- TPMS formula, status maps, configuration/localization/error gating.
- Ambient temperature conversion and unavailable sentinel.
- Nested MCU JSON wrapper parser.
- MCU write/read-back/restore flow for each confirmed key.
- USB missing device, empty library, null metadata, stale metadata, play-state re-query, insertion/removal.
- Bluetooth `sys.btcall` true/false/unset logic and source restoration.
- Adapter timeout, exception, retry/backoff, and circuit-breaker behaviour.
- Arabic RTL, Persian and English layout shaping.
- 952×600 responsive layout and minimum touch targets.
- Theme/layout persistence and process-restart restoration.

## 27.2 App-level acceptance

- APK installs without root and runs on Android 7.1.2 API 25, 32-bit ARM.
- It can be selected as HOME and returns to its own dashboard using the in-app Home control.
- Factory HOME emergency exit launches the factory interface when available.
- The app drawer discovers and launches resolvable factory and user applications.
- No Binder call blocks the UI thread.
- Binder death/reconnect does not duplicate callback registrations.
- A missing service/provider/permission cannot crash the launcher.
- One experimental feature failure does not affect any other module.
- Active media source is detected without unwanted automatic source switching.
- USB media state refreshes after insertion/removal.
- Bluetooth experimental flow restores previous source/mute/focus state or falls back safely.
- Local Arabic alert clips play with correct priority and mute handling.
- Weather/map/IPTV network failure does not affect the vehicle dashboard.
- App remains usable without internet.
- Reverse-camera behaviour is preserved; no launcher overlay is drawn over the factory camera.
- No independent camera feature is included.
- No raw serial device access is used in the production integration path.
- No firmware, power, reset, or vehicle actuator operation is present.
- Source code, build steps, and final APK are delivered.

## 27.3 Post-install smoke check

Keep the owner-facing check short. Confirm:

1. The launcher opens and can be selected as HOME.
2. Main vehicle readings appear and refresh.
3. The factory reverse-camera transition still works automatically.
4. Factory applications can be opened and the launcher can be returned to.

Do not require the owner to repeat the previous long road test or revalidate every known CAN signal.

# 28. Final delivery requirements

Deliver all of the following:

1. Complete Kotlin/Jetpack Compose Android project, downloadable as a full source ZIP compatible with Android Studio.
2. Installable APK for Android 7.1.2/API 25, built through Gradle `assembleDebug`; include a securely signed release APK when available. A Play `.aab` alone is not sufficient.
3. Reproducible Gradle Kotlin DSL build configuration, README, and exact APK output path/build command.
4. Arabic, English, and Persian string resources, with Arabic as default.
5. All layouts, themes, icon assets, vehicle illustration, and local audio-recording integration points.
6. Independent repositories/adapters for CAN, Logic, MCU, system state, media, radio, phone, apps, connectivity, trip, maintenance, weather, and optional modules.
7. Unit tests for decoders, state machines, lifecycle, and fallbacks.
8. A diagnostic page describing detected capabilities and active adapter choices.
9. A concise delivery note that identifies experimental features and their current adapter status without blocking delivery of the stable launcher.
10. No dependency on any external source project or separate report. This document contains the implementation requirements and known integration contracts.

**Definition of success:** The owner can use the new application as the normal home screen, access installed Android and factory apps, see accurate vehicle information, operate supported USB/radio/Bluetooth functions smoothly, customize the design extensively, manage alerts/trips/maintenance, and return to the factory interface in an emergency. The launcher remains responsive and safe even when optional integrations are unavailable.

---

# Appendix A — Vehicle appearance references

The following public vehicle references were used only to understand the Saipa Quick Plus/Automatic body proportions. The developer does not need any additional source application, source archive, or prior report to implement this specification.

- https://car.ir/587-saipa-quick-plus-1397-1403
- https://1car.ir/ns-16410

The dashboard and feature requirements are fully described in this document. Build an original interface and vehicle graphic for the owner's white/black Saipa Quick Automatic Full Plus; do not copy third-party branding, proprietary artwork, or code.

# Appendix B — Full vehicle CAN signal dictionary (159 decoder signals)

This is the complete field dictionary extracted from the vehicle manufacturer's CAN decoder and mapped to the modules used by this head unit. It contains raw decoded names and bit locations, not a claim that every signal has a meaningful or usable vehicle-level interpretation. Use the semantic rules in Section 11 for confirmed values; treat the remaining names as candidates for future optional features.

**Bit convention:** `byte N bit B len L` means data-byte index `N` (add 3 to obtain the index in the complete frame byte array), starting bit `B`, length `L`; Intel/little-endian across bytes. Frame arrays contain 3 header bytes followed by the 8 data bytes. The signal inventory covers CarStatus frames 564 and 577; CarSet frames 963, 800, 722, 1219 and 1218; TPMS frames 1042 and 1043; AmbientTemp frame 695.

```text
## CarStatusInfo
  -- frame 564
   LH_Indicator_Switch_Status                   byte0  bit0  len1
   RH_Indicator_Switch_Status                   byte0  bit1  len1
   Position_Lamp_Switch_Status                  byte0  bit2  len1
   Low_Beam_Switch_Status                       byte0  bit3  len1
   High_Beam_Lamp_Switch_Status                 byte0  bit4  len1
   Front_Fog_Lamp_Switch_Status                 byte0  bit5  len1
   Rear_Fog_Lamp_Switch_Status                  byte0  bit6  len1
   Horn_Switch_Status                           byte0  bit7  len1
   Front_LH_Door_Switch_Status                  byte1  bit0  len1
   Front_RH_Door_Switch_Status                  byte1  bit1  len1
   Rear_LH_Door_Switch_Status                   byte1  bit2  len1
   Rear_RH_Door_Switch_Status                   byte1  bit3  len1
   Trunk_Lid_Switch_Status                      byte1  bit4  len1
   Bonnet_Switch_Status                         byte1  bit5  len1
   Wash_Pump_Switch_Status                      byte2  bit0  len1
   Wiper_INT_Switch_Status                      byte2  bit1  len1
   Wiper_Low_Speed_Switch_Status                byte2  bit2  len1
   Wiper_High_Speed_Switch_Status               byte2  bit3  len1
   Wiper_Auto_Switch_Status                     byte2  bit4  len1
   Rear_Wiper_Switch_Status                     byte2  bit5  len1
   Rear_Wash_Pump_Switch_Status                 byte2  bit6  len1
   Front_Wiper_Return_Switch_Status             byte2  bit7  len1
   Start_Switch_Status                          byte3  bit0  len2
   AC_Switch_Status                             byte3  bit2  len1
   Screen_Heater_Switch_Status                  byte4  bit0  len1
   Brake_Pedal_Switch_Status                    byte4  bit1  len1
   Hand_Brake_Switch_Status                     byte4  bit2  len1
   Reverse_Gear_Switch_Status                   byte4  bit3  len1
   Driver_Seat_Belt_Switch_Status               byte4  bit4  len1
   Passanger_Seat_Belt_Switch_Status            byte4  bit5  len1
   Passanger_Load_Cell_Switch_Status            byte4  bit6  len1
   Remote_Status                                byte5  bit0  len2
   Global_Lock_Unlock_Status                    byte5  bit2  len2
   FLH_Actuator_Switch_Status                   byte5  bit4  len1
   FRH_Actuator_Switch_Status                   byte5  bit5  len1
   Master_Lock_Switch_Status                    byte5  bit6  len1
   Anti_theft_Status                            byte5  bit7  len1
   LH_Window_Switch_Status                      byte6  bit0  len2
   RH_Window_Switch_Status                      byte6  bit2  len2
   Hazard_Switch_Status                         byte7  bit0  len1
   Trunk_Lid_Command_Switch_Status              byte7  bit1  len1
   Indicator_Lamps_Command                      byte7  bit2  len2
   Shock_Sensor_Command                         byte7  bit4  len1
   Resons_For_Lock_change_status                byte7  bit5  len2
  -- frame 577
   PowerDistributionStatus                      byte0  bit0  len2
   PKE_RKE_UnlockSignal                         byte0  bit2  len2
   PKE_RKE_LockSignal                           byte0  bit4  len2
   PKE_RKE_LuggageUnlockSignal                  byte0  bit6  len2
   BrakePedalStatus                             byte1  bit0  len2
   RemoteWindowUpSignal                         byte1  bit2  len1
   RemoteWindowDownSignal                       byte1  bit3  len1
   SearchCarSignal                              byte1  bit4  len1
   KeyInCarAlarmSignal                          byte1  bit5  len1
   KeyBatteryStatus                             byte1  bit6  len1
   RemoteAlarmCommand                           byte2  bit0  len4
   KeyPositionStatus                            byte2  bit4  len3
   Key_Position_Light_Command                   byte3  bit0  len3
   UnlockModeTransitionSignal                   byte3  bit3  len1
   UnallowStartupSignal                         byte3  bit4  len4
   PERequestButtonSignal                        byte4  bit0  len2
   Anti_theft_status_indication                 byte4  bit2  len2
   PEPS_Fail_Status                             byte4  bit4  len1
   PEPS_Anti_theft_Command                      byte4  bit5  len1
   IGSwitchSteerlockStatus                      byte4  bit6  len2
   IGSwitchSteerlockFaultBit                    byte5  bit0  len1
   ESCLLock_UnlockFailIndication                byte5  bit1  len2
   PEPS_AlarmStatus                             byte5  bit3  len2
   PEPS_ICMAlarm                                byte6  bit0  len4
   PEPS_ICMInd                                  byte6  bit4  len4
   ACCRelaySt                                   byte7  bit0  len1
   IG1RelaySt                                   byte7  bit1  len1
   IG2RelaySt                                   byte7  bit2  len1
   StartRelaySt                                 byte7  bit3  len1
## CarSetInfo
  -- frame 963
   Left_Indicator_Lamp_Status                   byte0  bit0  len2
   Right_Indicator_Lamp_Status                  byte0  bit2  len2
   Position_Lamp_Status                         byte0  bit4  len2
   Low_Beam_Status                              byte0  bit6  len2
   High_Beam_Status                             byte1  bit0  len2
   Front_Fog_Lamp_Status                        byte1  bit2  len2
   Rear_Fog_Lamp_Status                         byte1  bit4  len2
   Daylight_Status                              byte1  bit6  len2
   Roof_Lamp_Status                             byte2  bit0  len2
   Brake_Lamp_Status                            byte2  bit2  len2
   Reversing_Lamp_Status                        byte2  bit4  len2
   Left_Corner_Lamp_Status                      byte2  bit6  len2
   Right_Corner_Lamp_Status                     byte3  bit0  len2
   Vehicle_Type                                 byte3  bit2  len4
   Front_Wiper_Output_Status                    byte4  bit0  len3
   Rear_Wiper_Output_Status                     byte4  bit3  len2
   Wash_Output_Status                           byte4  bit5  len2
   Horn_Relay__Status                           byte5  bit0  len2
   Screen_Heater_Relay__Status                  byte5  bit2  len2
   Isolator_Relay__Status                       byte5  bit4  len2
   Veco_Relay__Status                           byte5  bit6  len2
   Door_Lock_Output__Status                     byte6  bit0  len2
   Trunk_Output__Status                         byte6  bit2  len2
   Buzzer_Output__Status                        byte6  bit4  len2
   Reaview_Mirror_Output__Status                byte6  bit6  len2
   Hazard_LED_Output_Status                     byte7  bit1  len1
   Master_Lock_LED_Output_Status                byte7  bit2  len1
   Child_Lock_LED_Indicator_Output_Status       byte7  bit3  len1
   Anti_theft_Indicator_Output_Status           byte1  bit4  len1
   Start_Stop_Amber_LED_Output_Status           byte1  bit5  len1
   Start_Stop_Green_LED_Output_Status           byte1  bit6  len1
  -- frame 800
   ODO_calculated_By_BCM                        byte0  bit0  len16
  -- frame 722
   Checksum_of_message_Airbag_1                 byte0  bit0  len8
   The_crash_intensity_describes_whether_there_is_a_crash byte1  bit0  len3
   Driver_seatbelt_lock_recognition             byte2  bit0  len2
   Passenger_seatbelt_lock_recognition          byte2  bit2  len2
   Airbag_counter_for_live_check                byte4  bit4  len4
   Error_flag_of_the_airbag_ECU                 byte5  bit1  len1
   Passenger_airbag_cut_off_status              byte5  bit2  len1
  -- frame 1219
   ODO_calculated_By_ICM                        byte0  bit0  len16
  -- frame 1218
   Torque_Reserve_Request                       byte0  bit0  len8
   Transmission_EOL_Status                      byte1  bit0  len8
   Fuel_Cut_Off_Assist_Flag                     byte1  bit1  len1
   Shifter_Lever_Signals                        byte1  bit2  len4
   Winter_Mode_Status                           byte1  bit6  len1
   Transmission_Warning_Lamp                    byte2  bit0  len1
   OBD_Warning_Flag_Request                     byte2  bit1  len1
   Clutch_Temperature_Warning                   byte2  bit2  len1
   Transmision_Temperature_Warning              byte2  bit3  len1
   Overal_Ratio                                 byte3  bit0  len16
   Vehicle_Speed                                byte5  bit0  len8
## TpmsInfo
  -- frame 1042
   FLTyrePressureValue                          byte0  bit0  len8
   FRTyrePressureValue                          byte1  bit0  len8
   RLTyrePressureValue                          byte2  bit0  len8
   RRTyrePressureValue                          byte3  bit0  len8
   FLTyreTemperatureValue                       byte4  bit0  len8
   FRTyreTemperatureValue                       byte5  bit0  len8
   RLtyreTemperatureValue                       byte6  bit0  len8
   RRTyreTemperatureValue                       byte7  bit0  len8
  -- frame 1043
   FLtyrePressureStatus                         byte0  bit0  len3
   FLtyreTemperatureStauts                      byte0  bit3  len3
   FLTPMSError                                  byte0  bit6  len1
   FLAirLeakError                               byte0  bit7  len1
   FRTyrePressureStatus                         byte1  bit0  len3
   FRTyreTemperatureStauts                      byte1  bit3  len3
   FRTPMSError                                  byte1  bit6  len1
   FRAirLeakError                               byte1  bit7  len1
   RLTyrePressureStatus                         byte2  bit0  len3
   RLtyreTemperatureStauts                      byte2  bit3  len3
   RLTPMSError                                  byte2  bit6  len1
   RLAirLeakError                               byte2  bit7  len1
   RRtyrePressureStatus                         byte3  bit0  len3
   RRTyreTemperatureStauts                      byte3  bit3  len3
   RRTPMSError                                  byte3  bit6  len1
   RRAirLeakError                               byte3  bit7  len1
   FLTyreSelfLocalizationStatus                 byte4  bit0  len2
   FRTyreSelfLocalizationStatus                 byte4  bit2  len2
   RLTyreSelfLocalizationStatus                 byte4  bit4  len2
   RRTyreSelfLocalizationStatus                 byte4  bit6  len2
   PEPS_TPMSSystemConfiguration                 byte5  bit0  len2
   FLSensorLowBattery                           byte5  bit2  len1
   FRSensorLowBattery                           byte5  bit3  len1
   RLSensorLowBattery                           byte5  bit4  len1
   RRSensorLowBattery                           byte5  bit5  len1
   is413CanValid                                byte8  bit0  len8
## AmbientTempInfo
  -- frame 695
   AmbientTemp                                  byte0  bit0  len8
```

## B.1 Signal interpretation notes

- The dictionary is intentionally comprehensive so future UI modules can use more than the initial dashboard subset. Before promoting any raw field into a user-facing feature, determine whether it is a stable state, a momentary command, a counter, checksum, or manufacturer-internal status. The decoder dictionary labels `ODO_calculated_By_BCM` and `ODO_calculated_By_ICM` as 16-bit fields at byte 0, but the factory parser combines the low and high 16-bit halves from data bytes 0–3 into a 32-bit odometer. The production implementation must use the verified 32-bit decode in Section 11.2, not the isolated 16-bit dictionary length.
- Signals named `Checksum`, `counter`, `is413CanValid`, and live-message counters are not dashboard values. The `is413CanValid` decoder entry references byte 8; check the actual frame payload length before attempting to read it.
- Bonnet, wiper, window, passenger-belt and airbag/crash fields must not become user-facing vehicle-state claims based on the raw names alone. The bonnet did not change when tested; wiper/window fields were not useful; passenger seat-belt sensing was absent; airbag fields did not have verified semantics.
- Additional candidates suitable for research/diagnostic pages include A/C switch state, winter mode, rear defroster, child-lock indicator, remote lock/unlock pulses, luggage unlock, horn/relay outputs, transmission warning, OBD warning request, clutch/transmission temperature warnings, and `Overal_Ratio`. Some of these have field observations; use the confirmed semantic table in Section 11 before display or alerting.

# Appendix C — Complete MCU key inventory and write contract

## C.1 MCU access contract

Service: `zhonghong.mcu`; interface descriptor: `android.zhonghong.IMcuService`.

| Transaction | Method | Request / response |
|---:|---|---|
| 2 | `getTest()` | Standard integer reply; returned 100 in the probe. |
| 3 | `obtainInfo(domain, cmd, in, out)` | Non-standard reply. Request includes interface token, domain, cmd, then raw appended input Parcel. For cmd 1, input Parcel contains `writeByteArray(UTF-8("{\"all\":0}"))`. The response's final 4 bytes are an integer result (`1` = success); preceding bytes contain `int len`, `int type`, and a byte array of length `len`, UTF-8 JSON terminated by NUL. Remove the trailing NUL. The JSON is a wrapper with `class`, `result` (a second JSON string), and `status`; parse `result` again. |
| 4 | `sendInfo(domain, cmd, parcel)` | Request contains token, domain, cmd=1, then appended Parcel containing `writeByteArray(UTF-8(json))`. Reply final integer `1` means accepted. Always read the value back after a short settling interval. |
| 5 | `registDataChangedListener(domain, listener)` | Register listener; integer 1 indicates success. |
| 6 | `unregistDataChangedListener(domain, listener)` | Unregister the same listener. |

The `android.zhonghong.IDataChangedListener` callback uses transaction 2: `notify(int domain, int cmd, int arg, Parcel data)`. The observed hard-key callback is Domain 4, `cmd=3`, `arg=4`; after these values, the remaining payload contains integers `[2,0,2,X]`.

## C.2 Domain 1 — Radio keys

Read-all is available when the radio is active. When `status="off"`, do not assume that keyed frequency values are populated.

| Key | Type / example | Read/write status |
|---|---|---|
| `freq` | integer; e.g. 10510 = 105.10 MHz | Read/write confirmed on Domain 1 (`{"freq":N}`); FM tuning read-back succeeded |
| `getfreq` | integer frequency | Read observed; keyed read may fail while radio is off |
| `RADIO_AREA` | integer; observed 0 | Read |
| `RADIO_NAME` | string | Read |
| `RADIO_PLAYSTATE` | integer | Read; write path is source-code-derived, not part of the confirmed write list |
| `RADIO_SREACH_STATE` | Boolean | Read; exact in-search semantics unresolved |
| `RADIO_TEXT` | string | Read |
| `AF`, `PTY`, `scan` | integer | Read; use `scan` write only as an experimental reversible/observable route |
| `EON`, `HAVESIG`, `TA_MODE`, `TP`, `aps`, `loc`, `st`, `stind` | Boolean or integer depending on key | Read |
| `TP_INFO`, `RDS_ON_OFF`, `RDS_TA_MODE`, `INTRO`, `LAGEL_FREG`, `AUX_PLAYSTATE`, `signlevel` | mixed | Present in factory/source inventory; inspect actual type and availability at runtime |

Confirmed FM frequency encoding: Domain 1 `{"freq":N}`; 10 kHz units, range 8750–10800, step 10. A test set 10520 and read back 10520. AM is source-supported but not field-confirmed: band 3, kHz range 522–1620, step 9; encoded frequency may use `(band << 14) | (frequency & 16383)` if using the combined-frequency path. Seek-next is confirmed on Domain 4 with `{"RADIO_SREACH_R":0}`. Seek-previous `RADIO_SREACH_L`, full scan, and scan-stop remain experimental.

## C.3 Domain 2 — Sound and settings keys

The following keys are present in the observed unit's read-all JSON. A write test changed a value by one step or toggled it, read it back, and restored the original for the confirmed list. The factory's integer write format was accepted even for JSON Boolean keys.

| Key | Observed type/example | Status |
|---|---|---|
| `SYS_VOL` | integer; values 7–14 observed | Write confirmed |
| `SYS_MUTE` | Boolean read | Write confirmed with integer 0/1 |
| `SYS_LOUD` | Boolean read | Write confirmed with integer 0/1 |
| `SYS_BEEP` | Boolean read | Write confirmed with integer 0/1 |
| `SYS_BEEPVOL` | integer; sample 2 | Write confirmed |
| `SYS_GPSVOL` | integer; sample 10 | Write confirmed |
| `SYS_TTSVOL` | integer; sample 0 | Write confirmed |
| `SYS_BTVOL` | integer; sample 12 | Write confirmed |
| `bass`, `SYS_MID`, `treb` | integers; samples 10, 7, 7 | Write confirmed; keep changes within a conservative range around current/factory values unless actual UI ranges are discovered |
| `audiobal`, `audiofade` | integers; samples 7, 7 | Write confirmed |
| `SYS_USER_BASS`, `SYS_USER_MID`, `SYS_USER_TREB` | integers; sample 7 | Read only; do not assume the user keys are writable |
| `SYS_AUDIOMODE` | integer; sample 5 | Read only / write not confirmed |
| `backlight` | integer; sample 80 | Read only; use `Settings.System.screen_brightness` for brightness |
| `setautobrighton`, `TFT1` | Boolean; sample true | Read only / write not confirmed |
| `carspeed_volume` | integer; sample 0 | Read only / write not confirmed |
| `defvol` | integer; sample 25 | Read only |
| `AM_LIMITER`, `FM_LIMITER` | integers; sample 10 and 9 | Read only |
| `SYS_ARMSAVE1..3`, `SYS_FLAG`, `SYS_SYSFLAG2`, `SYS_TIME12H` | numeric/Boolean | Read only; never use as a write path without a new justified investigation |
| `SYS_YEAR`, `SYS_MONTH`, `SYS_DAY`, `SYS_HOUR`, `SYS_MINUTE`, `SYS_SECOND` | numeric | Read only; observed MCU time appeared to be UTC, not local time |
| `canver`, `mcuver`, `mcu103ver`, `mcuverinside` | strings | Read-only diagnostic version data |
| `VIN_DATA`, `TUID_DATA`, `PART_NUM_DATA`, `PRODUCT_ID_DATA` | strings | Do not read, store, display, transmit, or log; device/vehicle identifiers |

Do not assume absent keys work because they appear in another factory code path. The following were absent from the observed Domain 2 JSON or not supported by the active unit: `EQ40`, `EQ80`, `EQ500`, `EQ1k`, `EQ5k`, `EQ16k`, `brightness`, `3D_AUDIO_SW`, `SYS_TBOXVOL`, `TFT2`, `vicebacklight`, `FORCE_MUTE`, `LANG_SEL`, `UNLOCK_STATE`, `WELCOME_REQ`, `PRODUCT_INFO`, `CAN_COMPANY`, `RRS_AUTO_LEVEL`, `RRS_AUTO_REQ`, `RRS_RTURN_EN`, `setwheel`. The usable sound controls are bass/mid/treble, balance/fade, loudness, mute, beep, master volume and the listed per-stream volumes.

## C.4 Domain 3 — System state keys (read only)

Present keys observed in the unit's read-all JSON:

`ACC_STATE`, `BACK_SIGNAL`, `BPOWER_ON`, `CAR_RUN`, `ILL_STATE`, `MCU_SOURCE`, `MCU_STATE`, `NEED_SHOWDIALOG`, `POWER_STATE`, `RADAR_BEEP`, `RESERVED_BLOCK`, `SOURCE_VAILFLAG`.

`CAR_RUN` may remain true when ignition is ON and the engine is stopped. It is not the engine-running signal. Use the confirmed CAN outputs described in Section 11.3. `MCU_SOURCE` uses a different number space from Logic source IDs; Bluetooth music was seen with MCU value 13, and other snapshots showed 15. Do not use it as the sole media-source truth.

Keys defined in factory code but absent or command-only in the active read-all result include `BRIGHT_TURNER`, `ENTER_ANIMATION`, `MCU_STATE_CLEAR`, `MCU_STATE_SET`, `MCU_TIME`, `MUTE_1S`, `NAVI_VOICE`, `REQ_BEEP`, `REQ_POWERON`, `REQ_RESET`, `REQ_UNREAL_POWEROFF`, `SYSREADY`, `SYS_TIME`, `VICEDIRVER_HEADPHONE`, `power_key`, `reset_key`, `update_state`. Do not send these power/reset/update or state-control commands.

## C.5 Domain 4 — Hard keys and radio search

- Confirmed Domain 4 write: `{"RADIO_SREACH_R":0}` for seek-next.
- Confirmed listener registration: `registDataChangedListener(4, listener)`.
- Do not send undocumented Domain 4 commands. Do not send `REQ_*`, `power_key`, `reset_key`, `update_state`, or firmware/service-control payloads.

# Appendix D — Observed events, broadcasts, settings, and properties

## D.1 Logic callback event catalog

Interface: `ILogicCallback.onEventChanged(event, value, extra)`. Register domains 1 and 2.

| Event | Observed values / interpretation |
|---|---|
| `onAccStateChanged` | `true` / `false` |
| `onBackStateChanged` | `true` / `false` |
| `onSourceChanged` | `(newSource, previousSource)`; examples include `(1,4099)` on USB insertion and `(4099,1)` on removal |
| `onFoucsStateChanged` | focus values including 1, with source in extra where observed |
| `receiverFoucsStateChanged` | `-2` near call start; `1` at call end |
| `onThirdSourceChanged` | `13` near Bluetooth call start; `4096` at call end |
| `onMediaButtonPressed` | `(87,3)`, `(88,3)`, `(87,15)`, `(88,15)`, `(87,4099)`, `(88,4099)`, `(113,0)`, `(114,0)` observed |
| `onPowerStateChanged`, `onAvmStateChanged`, `onRunningStateChanged`, `onIllStateChanged`, `onAuxStateChanged` | Declared/routed in domain 1; exact availability varies by event/session. Use getters and CAN output as cross-checks |

For source events, the first value is the new source and the second is the previous source. For Bluetooth call-state value pairs from the SystemState broker, act on the second value in the same-millisecond pair. Do not assume all callbacks arrive in a fixed ordering across services.

## D.2 System State Broker event values

`SystemStateService` callbacks observed:

- `notifyACC(boolean)`: ACC 0/1.
- `notifyBackState(boolean)`: reverse 0/1.
- `notifyPowerState(boolean)`: power state.
- `notifyVOL(int)`: master volume values (7–14 observed across sessions).
- `notifyBTState(boolean)`: Bluetooth coarse connection state.
- `notifyBTPhoneState(int)`: phone-state events 0, 2, 3, and 7; the outgoing-call pairs are detailed in Section 14.
- `notifyHeadlampState(boolean)`: declared; use CAN/Logic cross-checks for the actual lamp output.
- `notifyNetworkState(boolean)`: declared and available for a compact status indicator.

## D.3 Broadcasts received by a normal app

Listen dynamically, as needed, for:

- `android.intent.action.MEDIA_BUTTON` — next/previous and transport events.
- `android.media.VOLUME_CHANGED_ACTION` — volume changes.
- `android.media.MASTER_MUTE_CHANGED_ACTION` — master mute changes.
- `net.easyconn.bt.connected` — EasyConnected/Bluetooth connection status response.
- `net.easyconn.mirror.out`, `net.easyconn.link.out` — phone-link disconnection/status.
- `android.intent.action.MEDIA_MOUNTED`, `MEDIA_UNMOUNTED`, `MEDIA_EJECT`.
- `android.hardware.usb.action.USB_DEVICE_ATTACHED`, `USB_DEVICE_DETACHED`.
- `android.intent.action.TIME_SET` — system clock changed/initialized.
- `android.net.conn.CONNECTIVITY_CHANGE` and `android.net.wifi.WIFI_STATE_CHANGED`.

The factory broadcasts below were observed as usable actions from an ordinary app:

- `com.zhonghong.android.key` with integer extra `data=4608`: system beep.
- `com.zhonghong.logic.close_screen`: display off; touch wakes it.
- `net.easyconn.a2dp.acquire` explicitly targeted to package `com.zhonghong.bluetooth`: Bluetooth music source hand-off; experimental/owner opt-in because the factory path has lifecycle weaknesses.
- `net.easyconn.bt.checkstatus`, `net.easyconn.connect.checkstatus`, `net.easyconn.link.checkstatus`: status queries that may result in broadcasts.

Do not send `com.zhonghong.bluetooth.call_last_number` (it can redial the last number), `action.radio.RDS_TRAFFIC`, or undocumented factory broadcasts as a shortcut or guessed control.

## D.4 Settings.System keys and properties observed

| Setting / property | Observed value or meaning | Implementation note |
|---|---|---|
| `Settings.System.back_state` | Boolean text; true while reversing | Fallback/cross-check for Logic and reverse camera state |
| `Settings.System.bt_connected` | true while phone connected | Coarse Bluetooth state |
| `Settings.System.key_bluetooth_state` | sample 2 | Exact enumeration not fully documented |
| `Settings.System.key_signal_state` | sample 5 | Exact enumeration not fully documented |
| `Settings.System.key_battery_state` | sample 3 | Exact enumeration not fully documented |
| `Settings.System.screen_brightness` | sample 230 | Writable; observed maximum 230 |
| `Settings.System.screen_brightness_mode` | absent in one read | Discover dynamically; don't assume present |
| `Settings.System.navi_mix_value` | absent | Do not rely on it for navigation ducking |
| `Settings.System.system_state_aux` | sample 0 | AUX-related state |
| `Settings.System.time_12_24` | sample 24 | 12/24-hour preference |
| `sys.btcall` | unset before initial observed call; true during call; false afterwards | Unset means UNKNOWN, not idle |
| `sys.stream.duckvalue` | unset in the observed non-navigation state | Candidate only; do not assume navigation mixing value is available |
| `sys.innavi` | unset in observed snapshot | Candidate only |
| `sys.carlifevr` | false | Phone-link/VR state candidate |
| `zh.navi.pidlist` | list of navigation app PIDs | Optional diagnostics; avoid treating as a navigation activity API |
| `persist.sys.default.launcher` | factory HOME package/component | Read-only diagnostic hint; do not write system properties |
| `ro.kernel.android.mcu` | `ttyAMA2` | Factory-owned serial device; do not open |
| `ro.kernel.android.bt` | `goc_serial` | Factory-owned GOC Bluetooth serial device; do not open |
| `persist.phone.easyconnect` | true | EasyConnected integration property |
| `ro.zh.multi.audio_channel` | true | Multi-audio-channel build property |
| `ro.boot.selinux` | permissive | Not a security contract; do not rely on it |

Android's `BluetoothAdapter` returned no normal adapter object on the tested unit. `AudioManager` stream snapshots were observed (`stream 3=7`, `stream 0=12`, `stream 10=10` at one point), but these are not a stable mapping to MCU per-source volume keys; do not assume the numerical values always match.

# Appendix E — Low-level Binder/Parcel implementation reference

## E.1 Standard AIDL transaction recipe

For CAN, Logic, SystemState, and USB services, the observed low-level transaction pattern is:

```java
Parcel data = Parcel.obtain();
Parcel reply = Parcel.obtain();
data.writeInterfaceToken(DESCRIPTOR);
// write method arguments in the exact declared order
binder.transact(TRANSACTION_CODE, data, reply, 0);
reply.readException();
// read return value according to the method signature
```

A callback is implemented as a Binder subclass using `attachInterface(null, CALLBACK_DESCRIPTOR)`. In `onTransact`, enforce the callback descriptor, read the callback parameters in order, execute the local callback, then write `reply.writeNoException()` when a synchronous acknowledgement is expected. Recycle every Parcel in `finally` blocks. Perform all Binder calls off the main thread.

## E.2 Hidden ServiceManager access

`android.os.ServiceManager` is not part of the public SDK but `getService(String)` worked through reflection from a normal third-party `untrusted_app` on this firmware:

```java
IBinder binder = (IBinder) Class.forName("android.os.ServiceManager")
    .getMethod("getService", String.class)
    .invoke(null, serviceName);
```

Check for null and `isBinderAlive()`. Link a `DeathRecipient` where appropriate. This is a firmware-specific integration technique; isolate it behind a repository and fall back gracefully if Android behaviour changes.

## E.3 CAN `ElementData` decoding

After `readException()`, read `int hasValue`. If nonzero, read `int frameCount`, then for each frame `int frameId`, one byte length (unsigned 0–255), and the byte array. The frame array has 3 header bytes followed by 8 data bytes. The full 159-signal dictionary is in Appendix B.

## E.4 MCU read-all / write layout

MCU does not return an ordinary exception header. The response body ends with the result integer; parse the body before the final 4-byte result. Do not call `readException()` on the MCU reply. For read-all, decode the outer wrapper, then parse its `result` string as JSON. For a write, inspect the final integer, wait for the observed settling interval (typically about 0.5 seconds), and re-read the key.

## E.5 Safe write model

Every write operation in the launcher must use this sequence:

1. Read and persist the previous value.
2. Validate the key against the confirmed allow-list in Appendix C.3 or a specifically implemented experimental adapter.
3. Validate the new value against a bounded range and user action.
4. Send one key/value per write where practical.
5. Wait for the device to settle and read back.
6. If read-back fails or is inconsistent, immediately attempt restoration and mark the adapter unhealthy.
7. Restore original values after temporary changes, process termination recovery, or feature disable.
8. Never send power, reset, update, VIN/TUID, or undocumented actuator commands.

# Appendix F — Factory activity and package launch inventory

The following target activities/actions are known from the device's installed package manifests. Runtime-resolve them before use; manifest visibility does not guarantee that a normal third-party caller can launch every activity. Keep a fallback route and a useful diagnostic message.

| Function | Package / component / action | Notes |
|---|---|---|
| Factory HOME | `com.zhonghong.launcher/.activity.LauncherActivity` | Emergency factory-interface exit target; verify resolve/launch at runtime |
| Factory media page | `com.zhonghong.launcher.MEDIA_ACTION` | Factory launcher media area |
| Factory navigation page | `com.zhonghong.launcher.NAVI_ACTION` | Factory launcher navigation area |
| USB music | `com.zhonghong.yzmusic` / `com.zhonghong.usb_music_activity` | Factory player |
| USB music list | `com.zhonghong.usb_music_list` | Exact track selection fallback |
| USB video | `com.zhonghong.yzvideo` / `com.zhonghong.video_activity` | Video Binder returns null; use factory activity |
| Bluetooth dialer | `com.zhonghong.bluetooth` / `android.bluetooth_btdial` | Phone, contacts, call history factory screen |
| Bluetooth settings | `com.zhonghong.bluetooth` / `android.bluetooth_btsettings` | Factory BT settings |
| Bluetooth music | `com.zhonghong.bluetooth` / `android.bluetooth_btmusic` | Factory BT music screen |
| Radio | `com.zh.yzradio/.MainActivity` | Read MCU after the factory tuner is active |
| Sound/system settings | `com.zh.settings` / `com.zhonghong.action.set` | Factory settings UI |
| Equalizer | `com.zh.settings` / `com.zhonghong.action.eq` | Factory EQ UI; don't assume six-band EQ keys exist |
| Vehicle settings | `com.zhonghong.carsetting/.MainActivity` | Includes original TPMS and passenger-airbag settings |
| AUX | `com.zh.auxin/.MainActivity` | Factory AUX input UI |
| Picture viewer | `com.zhonghong.yzpicture` | Factory picture viewer |
| File manager | `com.estrongs.android.pop` | USB file access and APK installation route |
| Browser | `com.xbrowser.play` | Factory/installed browser target |
| Neshan | `org.rajman.neshan.traffic.tehran.navigator` | Runtime discover and validate |
| Target / Polnav | `com.polstar.polnav6` | Runtime discover and validate |
| Google Maps | Discover package/activity | May vary by installation |
| Android Settings | `com.android.settings` | System settings fallback |

# Appendix G — Final confirmed/candidate/unavailable capability matrix

Use this as the engineering index; it does not restrict experimentation. The application may probe new paths, but should isolate them and keep fallbacks.

| Capability | Current evidence | Product treatment |
|---|---|---|
| CAN read and live callbacks for modules 1–4 | Field-confirmed from ordinary third-party app | Primary vehicle data source |
| 159 CAN field locations | Manufacturer decoder inventory | Use complete map in Appendix B; semantic confidence remains per-signal |
| Engine running | `Start_Stop_Green_LED_Output_Status` plus inverted anti-theft status confirmed across two cycles | Display engine-running state with freshness/debounce and cross-check |
| Speed and units | 31 October drive; km/h | Primary speed source; GPS fallback if CAN stale/unavailable |
| Odometer | 32-bit metres; ICM value matched 35,179 km cluster on 17 November | Use ICM for service calculations; compare BCM/ICM |
| P/R/N/D/S and S1–S6 | CAN frame 1218 | Display as observed Sport stepped indication |
| Doors, trunk, brake, handbrake | Physical status tests | Dashboard and appropriate alerts |
| Central-lock locked/unlocked | Stable `FLH_Actuator_Switch_Status` with lock/unlock outputs | Display state and optional event history |
| Exterior lamps, indicators, hazard, DRL | Physical tests and frame 963 outputs | Dynamic vehicle illustration and status |
| TPMS pressure/temperature/status | Matched factory TPMS screen; config/localization/error gating | Display per wheel when ready |
| Ambient temperature | Frame 695 formula | Vehicle outside temperature, separate from weather |
| Winter mode, rear defroster, child-lock indicator | Physical event correlation; some pattern-derived | Status page; configurable visual status |
| MCU audio writes and brightness | Reversible writes/read-back | Settings controls with save/restore |
| Audio source acquire/release source 15 | Field-confirmed | Optional launcher-sound integration; restore previous source |
| Steering-wheel eight-button listener | Field-confirmed on Domain 4 | Configurable steering-button page; avoid double-handling native actions |
| USB music controls and listener | All transport commands field-confirmed | Integrated media card |
| USB mount/unmount state handling | Broadcast/service event sequence field-observed | Refresh media state and clear stale metadata |
| Bluetooth play/pause and EasyConnected acquire | Field-confirmed in tested states | Experimental/default-off advanced BT module with rollback |
| BT track metadata/artwork | No usable ordinary-app metadata source identified | Continue discovery; show source/device/play state fallback |
| FM frequency setting and seek-next | Field-confirmed | Radio UI; preserve factory fallback |
| AM tuning / seek-previous / complete scan | Source-supported but not field-confirmed | Experimental controls, hidden until probe/owner enable |
| Outgoing-call start/end monitoring | Field-observed | Call-active indicator and route to factory call screen |
| Incoming-call phase and programmatic call control | Not established | Native call UI fallback; experimental adapter research allowed |
| Contacts/call history via external provider | Null/empty cursors | Factory dialer shortcut; no false contact list |
| Camera rear-view hand-off | Owner confirmed with a third-party HOME launcher | Preserve native factory switch; no overlay or input interception |
| Arabic recorded alerts | Local audio files can be bundled | Core feature; Local recorded audio is the default |
| Weather/maps/compass/trips/maintenance/app library | Android/application-layer feature | Build as independent launcher modules |
| OBD-II | External adapter needed | Optional discovery module; no built-in OBD assumption |
| External camera | Owner has no additional camera | Excluded |
| Seatbelt UI, bonnet, wipers, windows, airbag diagnosis from raw CAN | Unavailable/owner-excluded/unsafe inference | Do not present as live vehicle state; factory airbag settings shortcut remains |
| Lighter-socket device / cruise-control buttons | No usable head-unit signals | Excluded from vehicle integration |

# Appendix H — Google AI Studio Build workflow and official platform references

This appendix records the intended AI Studio workflow for this project. Platform features can change; the coding agent should inspect the live Build environment at the time of implementation and adapt without changing the product requirements.

## H.1 Current native Android workflow

Google AI Studio Build supports a native Android project path using Kotlin and Jetpack Compose. The Android Build agent uses Android development tooling/Android CLI for project scaffolding, documentation lookup, and Gradle builds. The current workflow includes an embedded Android emulator, HD preview, audio playback in the emulator, screenshot-to-agent iteration, and custom font integration.

Recommended workflow:

1. Open Google AI Studio Build and select the **Android** platform option.
2. Attach/use this complete Markdown specification as the project brief. Do not select Web.
3. Have the Build agent inspect the generated Android project and toolchain, then implement the phases in Section 26.
4. Use the emulator for UI, local logic, typography, audio clips, persistence, and simulation tests. Use screenshots to refine layouts and visual hierarchy at the target landscape aspect ratio.
5. Build an APK using Gradle `:app:assembleDebug`; verify the output artifact.
6. Download/export the complete project ZIP and keep it as the authoritative source backup.
7. Install the APK on the physical head unit using the established USB/file-manager/package-installer workflow, or a suitable ADB route if the owner deliberately enables it.

## H.2 Important AI Studio constraints and workarounds

- The current Android-specific AI Studio documentation describes a single-Activity, single-module Android project baseline. Keep the project in one app Gradle module for reliable AI Studio compatibility unless the live environment demonstrably supports and successfully builds more modules. Split the implementation into Kotlin packages, repositories, ViewModels, and feature components rather than forcing extra Gradle modules.
- The native Android path is Kotlin/Compose-oriented. Do not build the launcher as a Web app. Avoid Java UI implementation, XML view layouts, NDK code, or native C/C++ dependencies. Android Manifest and required resource/configuration XML are still normal project files.
- AI Studio's newer Android CLI tooling supports Gradle builds and more complex multi-screen implementations. Use its actual available commands rather than assuming a web-app workflow.
- AI Studio may offer Firebase/Firestore/Auth/Gemini API provisioning. These capabilities are unnecessary for the core Quick Cockpit app and should not be enabled unless a future requirement explicitly demands them.
- The Android emulator is not the vehicle head unit. It cannot reproduce the proprietary ZhongHong Binder services, CAN data, factory Bluetooth GOC stack, steering-wheel events, real reverse-camera hand-off, or vehicle network state. Use SimulationVehicleProvider for emulator work and the real adapters for the head unit.
- AI Studio's Play publishing flow builds an Android App Bundle (`.aab`). This is a separate distribution path and is not the USB-installable APK required here. Use Gradle APK build tasks.
- The source ZIP is mandatory. A project that exists only in an AI Studio preview or only as a Play AAB is not a complete handover.

## H.3 APK and project verification checklist

Before claiming delivery, verify:

- Gradle build task `:app:assembleDebug` succeeds.
- A real `.apk` exists under `app/build/outputs/apk/` (normally `debug/app-debug.apk`).
- Package/application ID is stable and matches the manifest.
- `minSdk` is no greater than 25; `targetSdk` is 22.
- The app declares the correct HOME and LAUNCHER intents and landscape orientation.
- Required native libraries, if any, contain `armeabi-v7a`/`armeabi` support; no arm64-only native library is packaged. Prefer no native libraries.
- The APK is signed and can be installed by Android 7.1.2. For release builds, retain v1 signature compatibility and v2 signing where supported.
- The ZIP includes all Kotlin source, Gradle wrapper/configuration, manifest, resources, fonts and licence notices, audio assets, tests, and README.
- The build report states whether the artifact is debug or release, its version, package ID, file size, and exact location.

## H.4 Official platform references (checked 21 November 2026)

- Google Developers Blog, **Build full-stack Android apps with Gemini in Google AI Studio** (17 November 2026): https://developers.googleblog.com/en/build-full-stack-android-apps-with-gemini-in-google-ai-studio/
- Google AI Studio Build documentation: https://ai.google.dev/gemini-api/docs/aistudio-build-mode
- Jetpack Compose setup and minimum supported API guidance: https://developer.android.com/develop/ui/compose/setup
- Jetpack Compose release information: https://developer.android.com/jetpack/androidx/releases/compose

These references describe the external build environment only. The product requirements and vehicle integration contracts are contained in this document itself.

---

# Appendix I — Runtime and deployment notes

## I.1 Device properties and storage

- System locale: `fa-IR`; timezone: `Asia/Tehran`. The launcher UI must manage its own Arabic/English/Persian locale and must not change the system locale.
- Screen: 952×600 px, landscape, density 1.5 (240 dpi bucket), approximately 634×400 dp.
- ABI: `armeabi-v7a`, `armeabi`; no 64-bit ABI was reported.
- Storage: internal app storage under `/sdcard` / emulated storage. USB sticks commonly mount under `/storage/udisk1`, `/storage/udisk2`; a normal app may write to app-private external directories, while the USB root may not be writable.
- `/dev/ttyAMA0` is associated with GPS NMEA, `/dev/ttyAMA2` is the factory MCU UART, and `/dev/goc_serial` is the factory Bluetooth GOC UART. Do not open or read/write these factory-owned serial paths from the launcher.
- `service list` included `_logic_service`, `zhonghong.mcu`, and `zhupdate_service`. Do not use the update service in the launcher. `zh_can_service` and `zhbt_service` were not registered; bind CAN to its package service instead.

## I.2 Permission and installation reality

The tested integration probe ran as a normal third-party `untrusted_app`; it did not require root or system UID. Relevant permissions included location, external storage, overlay, Bluetooth, `WRITE_SETTINGS`, and audio settings. There is no useful runtime permission-grant UI on the unit. The launcher must perform runtime checks for special permissions and disable only the dependent feature when missing.

APK installation is normally performed by copying the APK to USB storage, opening it through the installed file manager, and using Android's package installer. A previous parse-error pattern was traced to damaged file copies rather than APK signing; build artifacts should be hashed and checked after copying. Include v1 and v2 signatures for compatibility with the device package installer; include v3 only if supported by the build configuration and signing tools.

## I.3 Process lifetime and restart recovery

- A long ACC-off period of approximately 18 hours resulted in a full Android reboot; the process did not survive.
- During a 42-minute drive session, the probe process remained alive through multiple short ACC-off/on cycles and Bluetooth calls.
- Short 5–15 minute off periods have not been characterised. Implement for both sleep/resume and full-reboot possibilities.
- HOME selection is the primary startup mechanism. `BOOT_COMPLETED` may be an additional startup signal but must not be the sole mechanism.
- After process or service restart, re-read CAN modules 1–4, Logic state/source/focus, MCU domains 1–3, broker state, USB service state and installed USB media. Do not wait for a callback to reconstruct the initial dashboard.
- Persist original values before any temporary write so they can be restored after a crash/reboot.
- System time may be corrected during startup; observe `TIME_SET` and use the Android local clock as the display source.

## I.4 Android audio stream observations

The build exposes a custom audio stream constant `STREAM_NAVI = 10` in factory code. Observed `AudioManager` stream snapshots at one moment included stream 3=7, stream 0=12, stream 10=10. These do not prove a stable mapping to the MCU keys `SYS_VOL`, `SYS_BTVOL`, or `SYS_GPSVOL`; query current audio state and use supported factory callbacks. Do not hard-code these example values.



# Final instruction to the AI coding agent

Treat this file as the complete and sole specification. Begin in Google AI Studio Build with the native Android platform. Implement the complete application in the same project, following the phases and acceptance criteria. Use the confirmed vehicle contracts as the first-choice integration paths, explore safe alternative adapters for experimental features, and isolate every uncertain route. Do not stop at a proposal or prototype. Deliver a reproducible source ZIP and a verified USB-installable APK for the specified Android head unit, together with a concise status report distinguishing implemented, simulated, experimentally integrated, and on-vehicle-verified functionality.
