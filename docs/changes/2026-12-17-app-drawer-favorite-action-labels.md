# Change Record — 2026-12-17: State-aware App Drawer favorite actions

## Request

- Show “Remove from favorites” for an app already marked as a favorite when its App Drawer item is long-pressed.
- Show “Add to favorites” for an app that is not currently a favorite.
- Preserve the existing favorite toggle and persistence behavior.

## Starting state and cause

- The App Drawer long-press options dialog rendered the same fixed `strings.favoriteToggle` value for every app.
- The UI did not express the action available in the current state, so an already-favorited app still appeared to offer “Favorite”.
- Root cause: the dialog's confirm-button label did not inspect `target.isFavorite`; the existing callback itself already toggled the item correctly.

## Planned result before coding

- `target.isFavorite == false` → “Add to favorites”.
- `target.isFavorite == true` → “Remove from favorites”.
- Keep the action callback, favorite persistence, app filtering/sorting, launch behavior and other dialog actions unchanged.
- Localize both action labels for Arabic, English and Persian.
- Test both state transitions after reopening the menu, in both grid and list layouts.

## Implementation

- Files changed by PR #148:
  - `app/src/main/java/com/example/ui/screens/AppDrawerScreen.kt`
  - `app/src/main/java/com/example/ui/strings/LocalizedStrings.kt`
  - `app/src/test/java/com/example/AppDrawerFavoriteActionTest.kt`
- The dialog now selects `strings.removeFromFavorites` or `strings.addToFavorites` from `target.isFavorite`.
- Added dedicated translations:
  - Arabic: “إضافة إلى المفضلة” / “إزالة من المفضلة”.
  - English: “Add to favorites” / “Remove from favorites”.
  - Persian: “افزودن به علاقه‌مندی‌ها” / “حذف از علاقه‌مندی‌ها”.
- The existing `onToggleFavorite(target)` callback remains the same. No repository, DataStore, persistence schema, preference migration or favorite-state calculation was changed.
- The regression test exercises add and remove in grid and list layouts, reopening the long-press menu after each state update, across all three supported locales. It also asserts the callback receives the app's previous favorite state.

## Invariants checked

- [x] Favorite toggle callback and persistence path unchanged.
- [x] App launch callback, app information and uninstall actions unchanged.
- [x] Grid/list display modes both covered by the regression test.
- [x] Arabic RTL, English and Persian action labels supplied.
- [x] No changes to CAN, MCU, serial, Bluetooth, hardware integrations, routes or manifest.
- [x] No changes to app filtering, sorting or default App Drawer tab behavior.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused regression test | `AppDrawerFavoriteActionTest.longPressActionLabelTracksFavoriteStateInGridAndListAcrossAllLocales`; result XML reports tests=1, failures=0, errors=0 | Passed |
| App Drawer existing tests | `AppDrawerThemeIntegrationTest` (5), `AppDrawerFilterTest` (3) in the same suite | Passed |
| Unit/Robolectric suite | [Workflow #49933497879](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/49933497879), exact PR head `3d8f6463b718278e4289c7f02589e3bb6f79df68` | Passed |
| Android Lint | Same workflow and exact PR head | Passed |
| Debug APK build / verification | Same workflow; “Build Debug APK”, “Verify APK” and artifact upload all completed successfully | Passed |
| Debug APK artifact | Artifact `17062586017`, `quick-cockpit-debug-apk`, uploaded by workflow #49933497879 | Uploaded |
| Physical head unit | Not performed in this task | Not performed |

## Delivery

- Branch: `fix/app-drawer-favorite-action-labels`
- PR: [#148](https://github.com/IsmailAabedah/Quick_Cockpit/pull/148)
- PR head SHA validated: `3d8f6463b718278e4289c7f02589e3bb6f79df68`
- Squash merge commit SHA: `f27a27e57a98173737fc269eec9be001ab495f88`
- Final `main` SHA verified after merge: `f27a27e57a98173737fc269eec9be001ab495f88`

## Remaining limitations / follow-up

- Automated regression validation is complete. Manual confirmation on the physical head unit was not performed in this task.
