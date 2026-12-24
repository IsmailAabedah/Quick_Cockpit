# Settings confirmation RTL first-frame correction

## Request

Eliminate the brief left-to-right confirmation surface that appears before the correctly right-to-left dialog when clearing history, clearing alerts or resetting Settings.

## Starting state and cause

The previous fix established one state owner outside category `AnimatedContent`, but the single host still used Material3 `AlertDialog`. That component creates a separate Android Dialog window. The application RTL direction is provided by `QuickCockpitTheme` through Compose's `LocalLayoutDirection`, while the platform dialog also initializes its own window/decor layout direction. The reported initial LTR content followed by RTL content is consistent with the separate window's platform direction being visible before Compose's RTL direction is applied. The source path, unlike the prior fix, therefore still depended on a second window's layout-direction initialization.

## Planned result

Keep the existing single typed confirmation state at the stable `SettingsScreen` root, but render its content through `CockpitImeAwareDialog` using the existing `CockpitModalOverlayHost` in the Activity window. Explicitly provide the content's direction from `settings.language`: RTL for Arabic/Persian and LTR for English. There must be no separate Android Dialog window for these three confirmations.

## Implementation

- `SettingsSectionsPartB.kt`: replace the platform `AlertDialog` for the three destructive operations with the existing in-window modal host and a theme-matched `Surface`; explicitly provide the language's `LayoutDirection`.
- `SettingsRedesignTest.kt`: sample the physical Confirm/Cancel order on every frame for 500ms in the real Settings route for all three operations.
- `SettingsConfirmationDirectionTest.kt`: exercise the exact in-window host on API 25 and API 36 and verify the first-frame RTL order remains stable across 500ms for all confirmation types.
- `PROJECT_MAP.md` and `LESSONS_LEARNED.md`: document the platform-window direction hazard and the regression requirement.

## Invariants

- The single typed confirmation owner, operation callbacks, dismiss-before-dispatch behavior and duplicate-request guard remain unchanged.
- The 12dp button gap, RTL order, labels and reset-critical color remain unchanged.
- Factory emergency-exit confirmation continues to use its existing separate AlertDialog and is outside this change.
- Backup/restore modal presentation, navigation, global alert banner, route geometry, CAN data and vehicle integrations are unchanged.

## Validation

- Focused/full unit tests, Android Lint and APK build: pending PR gate.
- Physical head-unit reproduction: not performed; the automated direction regression samples the initial 500ms on API 25 and API 36.
