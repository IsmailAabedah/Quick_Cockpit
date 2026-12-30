# Change Record — 2026-12-30: Editable fuel refill date

## Request

Replace the free-form note field in the fuel-entry form with a date selector. Default it to today's date, allow choosing an earlier refill date, and keep the interaction compact on the 952×600 head-unit display.

## Implementation

- Replaced the note input in the fuel form with a same-size date button. The button shows the selected date using the user's configured calendar and numeral style.
- Opening a new refill form resets the date to the current local date. Tapping the date opens the platform date picker with calendar grid hidden and spinner controls visible; future dates are disabled. The dialog overlays the page and does not alter the Compose page bounds.
- The chosen date is passed through MainActivity and CockpitViewModel into TripRepository, which stores it in the existing `FuelLogEntity.timestampMs` field.
- Kept the legacy Room `note` column for previously saved entries and backup compatibility; new entries write an empty note. No schema migration is needed.
- Fuel history displays the date without a time, because the date selector does not collect a refill time.
- Backdated entries are validated against the previous and next chronological odometer readings. This replaces the old “must not be lower than the newest entry” rule, which would reject legitimate older records.

## Regression coverage

- `FuelLogEntryPolicyTest` verifies date replacement preserves local time-of-day and checks odometer ordering for backdated, newest and invalid-between-neighbours entries.
- `TripMaintenanceThemeIntegrationTest` verifies that the date control is visible, localized and replaces the former note input while both refill classifications continue saving.

## Validation

- Focused and full unit/Robolectric tests: pending exact-head CI.
- Android Lint and Debug APK build/verification: pending exact-head CI.
- Compact physical head-unit dialog sizing and interaction: still requires on-device confirmation on Android 7.1.2.
