# Settings confirmation dialog single-host correction

## Request

Prevent the double/flickering confirmation dialog that appeared when opening any of the three Settings → Data Cleanup & Reset operations: clear trip history, clear archived alerts, or reset launcher settings.

## Starting state and cause

The reported behavior was a brief confirmation followed by another confirmation for each of the three operations. Source inspection showed that all three AlertDialogs were owned by `VehicleSystemSection` inside category-level `CockpitAnimatedContent`, with three independent local Boolean states. AnimatedContent retains outgoing/incoming children during transitions; a Dialog hosted under that transient subtree has no single owner guaranteed across recomposition and disposal. The previous regression measured only button spacing and did not assert dialog cardinality or the absence of competing titles. No device trace was available to claim a specific frame-level sequence; the correction removes the structural lifecycle hazard by design.

## Planned result

One nullable typed request at the stable `SettingsScreen` root controls one confirmation AlertDialog outside category AnimatedContent; repeated requests are ignored while it is open. All three triggers route to that host; only the selected title/body appears. Confirm clears the pending request before invoking the existing operation callback. Cancel and outside dismissal only clear the request.

## Implementation

- `SettingsSectionsPartB.kt`: add `SettingsSystemConfirmation`, central dialog host, and route the three section buttons to the root callback. Keep emergency-exit confirmation separate.
- `SettingsScreen.kt`: own the one pending request and render its dialog beside, not inside, the animated category content.
- `SettingsRedesignTest.kt`: assert one dialog and one matching title for all three actions; retain the rendered button-gap assertion and verify dismissal before opening the next dialog.
- `PROJECT_MAP.md` and `LESSONS_LEARNED.md`: document the modal ownership invariant and regression guard.

## Invariants

- The 12dp Confirm/Cancel row spacing, RTL order, localized copy and reset-critical color remain unchanged.
- The clear-trip, clear-alert and reset callbacks remain dispatched only after Confirm.
- Factory emergency-exit confirmation, backup/restore flow, settings accordion behavior, global alert banner and navigation remain unchanged.
- No CAN, data repository, vehicle integration or Activity-level window behavior is changed.

## Validation

- Focused and full unit/Robolectric tests: pending PR gate.
- Android Lint and Debug APK verification: pending PR gate.
- Physical head-unit reproduction: not performed; the fix is verified structurally and by automated tests only.
