# Change Record — 2026-12-17: Center the Notification Center empty state

## Request

- Center the “لا توجد إشعارات قيد المتابعة” empty-state group in the Notification Center page.
- Keep the notification filters, existing localized empty-state messages, notification rows, scroll restoration and global alert banner behavior unchanged.

## Starting state and cause

- When the selected filter returned no events, `EmptyNotificationsState` was inserted as a normal `LazyColumn` item.
- A normal lazy item is measured at its content height and is placed at the start of the list. The icon and message therefore appeared just below the filter row instead of in the center of the available page area.
- Root cause: the empty item did not occupy the LazyColumn's remaining viewport; this was a layout sizing issue, not a localization or notification-data problem.

## Planned result before coding

- Keep the filter row in its existing position and preserve its horizontal scrolling behavior.
- In the empty case only, make the empty item fill the list's available parent viewport and center its existing icon/message group horizontally and vertically.
- Avoid hard-coded top offsets or spacer heights so the result follows the actual available list height, including changes caused by the global vehicle-alert banner.
- Leave the non-empty notification row path and list state/anchor observation untouched.

## Implementation

- Files changed by PR #149:
  - `app/src/main/java/com/example/ui/screens/NotificationCenterScreen.kt`
  - `app/src/test/java/com/example/NotificationThemeIntegrationTest.kt`
- The empty `LazyColumn` item now wraps `EmptyNotificationsState` in a `Box` with `Modifier.fillParentMaxSize()` and `contentAlignment = Alignment.Center`.
- The fill modifier exists only in the `visibleEvents.isEmpty()` branch. Actual notification rows continue to use the previous `items(visibleEvents)` path.
- Added stable test tags for the empty-state viewport and group; the message, icon, filters, notification data and event callbacks were not changed.
- Added a Compose regression test that renders the empty Notification Center at 634×400 dp in all four themes, confirms the Arabic empty-state phrase is displayed, then compares the horizontal and vertical centers of the empty-state group and event-list viewport within 1 dp.

## Invariants checked

- [x] Filter header remains outside the LazyColumn and keeps its existing order and callbacks.
- [x] Empty state uses measured remaining viewport space; no fixed vertical offset was introduced.
- [x] Actual notification rows, item keys, click callbacks and scroll-anchor observation remain unchanged.
- [x] Global vehicle-alert banner and its reserved page space were not changed.
- [x] 952×600 landscape / approximately 634×400 dp compact viewport tested.
- [x] Four themes covered by the centering regression.
- [x] Arabic empty-state message preserved; no language catalog or numeral policy changed.
- [x] No CAN, MCU, serial, Bluetooth, repository, persistence, manifest or route behavior changed.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused layout regression | `NotificationThemeIntegrationTest.emptyNotificationStateIsCenteredInTheRemainingPageAreaAcrossAllThemes` | Passed in the full test suite |
| Unit/Robolectric suite | [Workflow #49995548961](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49995548961), exact PR head `43d8a748b4e5cb58e1775ba61ed11c8a106bea1d` | Passed |
| Android Lint | Same workflow / exact head SHA | Passed |
| Debug APK build | Same workflow / exact head SHA | Passed |
| APK verification | Same workflow; “Verify APK” step | Passed |
| APK artifact upload | Artifact `17089113794`, `quick-cockpit-debug-apk` | Uploaded |
| Physical head unit | Not performed in this task | Not performed |

## Delivery

- Branch: `fix/notification-empty-state-centering`
- PR: [#149](https://github.com/IsmailAabedah/Quick_Cockpit/pull/149)
- PR head SHA validated: `43d8a748b4e5cb58e1775ba61ed11c8a106bea1d`
- Squash merge commit SHA: `4e396f6085a1a0854d8d81b99b47205a69829ddf`
- Final `main` SHA verified after merge: `4e396f6085a1a0854d8d81b99b47205a69829ddf`

## Remaining limitations / follow-up

- Automated UI geometry regression, full unit suite, lint and APK verification passed. Manual validation on the physical head unit was not performed in this task.
