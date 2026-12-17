# Change Record — 2026-12-17: phone screen controls and RTL contact layout

## Request

- Keep only one of the two factory Bluetooth / factory phone header shortcuts because they opened the same factory window.
- Replace the Phone Link swap icon with a glyph that better communicates its function.
- Move signal strength and phone battery beside the connection label, separated by a thin vertical line.
- Remove the inaccessible in-launcher call-control strip while the factory call app owns the foreground UI.
- Right-align each contact number beneath its name while preserving call and favorite actions on the left.

## Starting state and cause

- The header exposed both `phone_bt_settings` and `open_factory_dialer_btn`. Their callbacks reached different factory actions in the same factory Bluetooth package; the owner reported that both displayed the same factory window. The settings/recovery entry is still useful while disconnected, so the duplicate dialer shortcut was the one removed.
- Phone connection text, signal and battery were separate header elements rather than a single adjacent status group.
- `phone_active_call_bar` was composed by Quick Cockpit while the vendor factory phone application appeared in the foreground for calls. The owner could not reach that second bar in the real interaction, so it added inaccessible controls and consumed scarce page height. Its elapsed-call timer existed solely to feed that bar.
- The contact number had a text region with no explicit end alignment. In the RTL row this left the number too close to the left-side actions instead of aligning it at the right edge.

## Planned result

- Retain one factory Bluetooth settings/recovery shortcut and leave it available while disconnected.
- Preserve the existing EasyConnected/Phone Link launch callback while using a screen-mirroring glyph.
- Group the connected label, signal, separator and battery in one RTL header cluster; show the separator only when both telemetry readings exist.
- Remove the duplicate call strip and its call-duration-only ViewModel state/collector, without changing the ordinary serial command, dial or safety paths.
- Align the contact number to the row's right edge beneath the name. Keep the call hit area and separate favorite action in their existing left-side positions.

## Implementation

- Files changed:
  - `app/src/main/java/com/example/ui/screens/PhoneScreen.kt`
  - `app/src/main/java/com/example/MainActivity.kt`
  - `app/src/main/java/com/example/CockpitViewModel.kt`
  - `app/src/test/java/com/example/PhoneScreenThemeIntegrationTest.kt`
  - `app/src/test/java/com/example/MaintenanceScreenLayoutTest.kt`
  - `app/src/test/java/com/example/CockpitUiRedesignTest.kt`
- Removed the duplicate factory-dialer header button and its PhoneScreen/MainActivity callback parameter; retained the Bluetooth settings/recovery shortcut.
- Replaced the Phone Link glyph with `ScreenShare`, retaining `launchEasyConnected(7)`.
- Grouped connection text, signal and battery with a conditional 1dp vertical divider.
- Removed the active-call control bar and the elapsed-call timer StateFlow/collector that existed only for that bar.
- Right-aligned the contact number with `TextAlign.End`; kept the call and favorite controls in place.
- Added geometry/visibility regression assertions for the header and contact row, updated the other PhoneScreen test call site and corrected the navigation test's expected header shortcut.
- Test iteration lessons: one nested text/call tag was inside a merged clickable semantic node, so bounds queries were changed to the unmerged semantics tree; a broader screen test also still expected the removed factory-dialer tag. Both were corrected before the final successful run.

## Invariants checked

- [x] Header recovery shortcut remains usable while the phone is disconnected.
- [x] EasyConnected Phone Link launch callback is unchanged.
- [x] Dial pad, call/redial controls and advanced serial-command callback remain in the screen.
- [x] Call safeguards and floating-return service/policy were not modified.
- [x] Contact call hit area and favorite action remain separate and in place.
- [x] Compact 634×400dp layout and Arabic RTL geometry are covered by UI tests.
- [x] Vehicle CAN, data freshness, global alert banner and vehicle sprite paths were not changed.
- [x] No physical head-unit interaction is claimed.

## Validation actually completed

| Check | Exact workflow / evidence | Result |
|---|---|---|
| Unit/Robolectric suite | [GitHub Actions run #50028262360](https://github.com/IsmailAabedah/Quick_Cockpit/actions/runs/50028262360), final PR head `1f0fff634637a27f91652bdf81634dff82e5dd12`; downloaded XML report artifact | 412 tests, 0 failures, 0 errors, 0 skipped |
| Android Lint | Same run, `Run Android Lint` step | Success |
| Debug APK build | Same run, `Build Debug APK` step | Success |
| APK verification | Same run, `Verify APK` step | Success |
| APK upload | Artifact `quick-cockpit-debug-apk`, 37,909,079 bytes | Success |
| PR CI | [PR #152](https://github.com/IsmailAabedah/Quick_Cockpit/pull/152), run #50028262360 | Success on exact final PR head SHA above |
| Physical head unit | Not performed | Device-specific factory-window behavior remains unverified on hardware |

## Delivery

- Branch: `fix/phone-screen-toolbar-layout-2026-12-17`
- PR: [#152](https://github.com/IsmailAabedah/Quick_Cockpit/pull/152)
- PR head SHA validated: `1f0fff634637a27f91652bdf81634dff82e5dd12`
- Merge method: Squash
- Merge commit SHA: `1eba5cc5f86a18302d5124b55ddc0389c1321596`
- `main` was verified at the merge commit before this documentation-only update.

## Remaining limitations / follow-up

- Physical testing of the factory phone/Bluetooth foreground window and the new header arrangement on the ZhongHong head unit remains outstanding.
- Automated Compose geometry tests establish layout semantics, not vendor launcher/window behavior.
