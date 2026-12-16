# Change Record — 2026-12-16: launcher touch feedback

## Request

- User's requested outcome: add a short, consistent sound and clear press response to suitable launcher controls, including media next/previous, without generating noise for continuous controls or hardware-originated actions.
- Explicitly out of scope: vehicle warning audio, Arabic navigation/TTS, MCU/CAN parsing, Bluetooth/steering-wheel command paths, media command semantics, dashboard redesign, and changing head-unit stream volumes.

## Starting state and cause

- Current observed behavior: actions across the launcher were handled by a mix of Foundation Modifier.clickable, custom shared controls and Material 3 controls. They retained their existing default visual indications but had no unified sound acknowledgement.
- Evidence and root cause: custom controls live in ui/components/CockpitSurfaces.kt; page-level clickables and Material 3 controls are spread across dashboard, media, navigation, phone, maintenance, diagnostics, settings and the top status strip. Media actions also have non-UI entry points in CockpitViewModel (Android media keys and factory Logic media events), so placing sound in media action methods would incorrectly sound for hardware/system commands.
- During review, three implementation defects were found and corrected before merge: the settings switch's controller reference had been scoped in the slider composable instead of the switch row; Compose can emit `PressInteraction.Release` at the end of a long press, so combined tap/long-press controls must play from actual click callbacks rather than the release stream; and Android `View.performClick()` can play a platform sound, so the floating Back overlay now disables that native effect to prevent a second click sound. SoundPool initialization/loading was also hardened to fail silently (with diagnostics) rather than ever block launcher startup.
- Relevant parent/caller/shared-component path: MainActivity.CockpitRoot → Compose root providers → page/control components; application singleton lives in QuickCockpitApplication; launcher preferences live in LauncherSettings and SettingsRepository.

## Planned result before coding

- Expected before-state: controls may provide normal ripple/pressed UI but have no consistent click sound; raw motion events and ViewModel media commands are unsuitable trigger points.
- Expected after-state: one short, low-level UI click sound is emitted on a completed screen press; native ripple remains and launcher-owned controls also show a restrained pressed tint; cancelled presses, sliders, dragging and scrolling remain silent.
- Layout/behavior budget: no dashboard/page geometry changes, no nav rail or top-bar item reordering, and no change to the weighted viewport or the alert-banner insertion point. Only a compact scrollable section is added inside the existing appearance settings category. Arabic, Persian and English labels are provided.
- Nearby behavior that must remain unchanged: media transport command paths, Android media keys, MCU/CAN, factory audio, alert speech and safety warnings, Bluetooth calls, steering-wheel control, and existing screen callbacks.

## Implementation

- Files changed:
  - app/src/main/java/com/example/ui/touch/CockpitTouchFeedback.kt
  - app/src/main/java/com/example/QuickCockpitApplication.kt
  - app/src/main/java/com/example/MainActivity.kt
  - app/src/main/java/com/example/model/SettingsModels.kt
  - app/src/main/java/com/example/data/SettingsRepository.kt
  - app/src/main/java/com/example/service/CockpitServices.kt
  - app/src/main/java/com/example/ui/components/CockpitSurfaces.kt
  - app/src/main/java/com/example/ui/components/CockpitNavRail.kt
  - app/src/main/java/com/example/ui/components/TopStatusStrip.kt
  - app/src/main/java/com/example/ui/components/MediaCard.kt
  - app/src/main/java/com/example/ui/components/VehicleAlertCenter.kt
  - app/src/main/java/com/example/ui/components/SettingsUiKit.kt
  - app/src/main/java/com/example/ui/components/QuickSpriteVehicleViewport.kt
  - app/src/main/java/com/example/ui/components/QuickVehicleGraphic.kt
  - app/src/main/java/com/example/ui/screens/DashboardScreen.kt
  - app/src/main/java/com/example/ui/screens/PremiumHomeDashboard.kt
  - app/src/main/java/com/example/ui/screens/MediaHubScreen.kt
  - app/src/main/java/com/example/ui/screens/AppDrawerScreen.kt
  - app/src/main/java/com/example/ui/screens/AppDrawerAppsContent.kt
  - app/src/main/java/com/example/ui/screens/AudioControlScreen.kt
  - app/src/main/java/com/example/ui/screens/BackupManagerDialog.kt
  - app/src/main/java/com/example/ui/screens/NavigationScreen.kt
  - app/src/main/java/com/example/ui/screens/TripAndMaintenanceScreen.kt
  - app/src/main/java/com/example/ui/screens/VehicleDetailsScreen.kt
  - app/src/main/java/com/example/ui/screens/DiagnosticsScreen.kt
  - app/src/main/java/com/example/ui/screens/NotificationCenterScreen.kt
  - app/src/main/java/com/example/ui/screens/PhoneScreen.kt
  - app/src/main/java/com/example/ui/screens/SettingsScreen.kt
  - app/src/main/java/com/example/ui/screens/SettingsSectionsPartA.kt
  - app/src/main/java/com/example/ui/screens/SettingsSectionsPartB.kt
  - app/src/test/java/com/example/ui/touch/TouchFeedbackPolicyTest.kt
  - docs/PROJECT_MAP.md
- Summary of the minimal change:
  - One application-scoped SoundPool controller uses a 58ms generated WAV click and AudioAttributes for assistance sonification. It does not request audio focus or write any system stream volume. SoundPool setup/load failures are logged and degrade to silent feedback rather than crashing the launcher.
  - Foundation custom clickables/selectables preserve their ripple and add a restrained pressed tint; Material 3 controls keep their native pressed indication through a pass-through interaction source. Tap+long-press app rows use a separate source and play only from the actual tap/double-tap callbacks, keeping the options long-press silent even though Compose may emit a release interaction when the finger lifts.
  - Touch sounds are throttled and muted while reversing, during an active Bluetooth call, while the screensaver is visible, or while ArabicAudioManager reports active priority alert/navigation speech. A persistent alert state alone does not keep touch sounds muted after its audio ends.
  - Sliders and drag/scroll gestures intentionally do not use the sound source. The top-bar custom exit gesture and floating Android Back overlay acknowledge only normal taps, not long-press/drag behavior. The overlay's Android View sound effect is disabled to prevent duplication with SoundPool. Intentional vehicle viewport taps are covered while its horizontal drag remains silent.
  - User preferences default to enabled at 35%, persist in DataStore and the fast cache, and participate in the existing generic settings backup path.
  - The settings category includes translated enable/disable, 5% volume step controls and a test button.
- Rejected or reverted approach: hooking MainActivity.dispatchTouchEvent or media/ViewModel methods would sound on drags and non-screen hardware events; a LocalIndication-only approach would miss Material 3 controls that own their interaction source. The final implementation uses explicit interaction-source adapters for both control families.

## Invariants checked

- [ ] Global alert banner position, visibility, count and reserved viewport space (when relevant).
- [ ] Top strip actions/order and existing navigation rail (when relevant).
- [ ] 952×600 landscape / approximately 634×400 dp compact viewport.
- [ ] Arabic RTL and supported language/numeral behavior.
- [ ] Four themes and day/night polarity (when relevant).
- [ ] Six dashboard presets / combined navigation + trip information (when relevant).
- [ ] CAN, freshness, warning semantics and live/stale/unavailable distinctions (when relevant).
- [ ] Vehicle sprite interactions/overlays (when relevant).
- [ ] Existing callbacks, route behavior, neighboring controls and hardware integrations.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | :app:testDebugUnitTest | Pending |
| Unit/Robolectric suite | :app:testDebugUnitTest | Pending |
| Android Lint | :app:lintDebug | Pending |
| Debug APK build / verification | :app:assembleDebug and PR workflow verification | Pending |
| PR CI (include run URL and exact head SHA) | Pending PR creation | Pending |
| Physical head unit | Not performed; no physical unit session is available in this cloud task | Not performed |

## Delivery

- Branch: feature/cockpit-touch-feedback
- PR: Pending.
- PR head SHA validated: Pending.
- Merge commit SHA: Pending.
- Final main SHA verified: Pending.

## Remaining limitations / follow-up

- Untested behavior: physical output level and actual sonification routing on the target head unit while music/navigation are playing.
- Device-specific uncertainty: factory head-unit audio mixer behavior for USAGE_ASSISTANCE_SONIFICATION needs on-device confirmation.
- Known follow-up: install the verified APK on the 952×600 unit and test music, navigation speech, active alert, reverse, call, settings toggle and volume level.
