# Settings confirmation button spacing

## Scope

The three confirmation dialogs opened from Settings → Category 5 → Data Cleanup & Reset (reset settings, clear trip history and clear archived alerts).

## Root cause

The filled Confirm and outlined Cancel controls occupied separate Material3 AlertDialog action slots. The compact default FlowRow separation was visually insufficient between the project's full button surfaces on the compact landscape UI, so their borders appeared joined.

## Fix

A shared `SettingsConfirmationActions` renders both controls in one full-width Row with an explicit 12dp inter-button gap. The original labels, RTL order, reset-critical colors and operation callbacks are preserved. The unrelated emergency-exit confirmation is unchanged.

## Regression coverage

`SettingsRedesignTest` measures the two rendered button bounds in all three dialogs and requires at least 10dp of visible separation. The existing Cancel interactions remain in place to confirm that dismissing a dialog does not apply its destructive action.
