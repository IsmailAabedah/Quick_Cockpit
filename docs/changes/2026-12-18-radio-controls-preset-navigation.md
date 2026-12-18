# Change Record — 2026-12-18: radio preset navigation and APS controls

## Request

- Keep the dashboard media tile at exactly three controls: previous, play/pause, next.
- When Radio is the active source, previous/next on the dashboard and the foreground Android media keys must navigate saved stations. If the current band's list is empty, try to lock a receivable station, perform a full-band APS scan, save legal stations and restore a usable station.
- In Media Hub, retain true directional RF seek controls, add FM/AM band switching and manual frequency stepping, and provide APS start/stop plus one unified saved-station list with bank labels.
- Strictly preserve USB, Bluetooth, their media buttons, and the existing steering-wheel routing and configured Bluetooth key mappings.

## Starting state and identified code defects

- Dashboard, Media Hub radio, USB and Bluetooth previously shared `mediaNext()` / `mediaPrev()` entry points. In `MediaSourceCoordinator`, Radio mapped those generic commands to directional RF seek. The same callbacks were also used by the dashboard radio tile, so dashboard previous/next did not mean saved-station navigation.
- `RadioRepository.seekNext/seekPrev` sent a directional MCU command, waited a fixed 600 ms and took one snapshot. It did not wait for the seek flag to clear, a stable frequency, or a receiver lock.
- `RadioState.isScanning` represented the directional seek flag only; a distinct APS state was not modeled. Media Hub had an unused scan label, but no actual APS start/stop control.
- These are concrete software defects. They do not prove the cause of any particular static/noise event on the physical tuner.

## Planned result and implementation

- Add `RadioPresetNavigationPolicy` as a pure radio-only routing and station-order policy. It sorts within the current band, wraps at either end, and derives FM1/FM2/FM3 and AM1/AM2 tags in groups of six while keeping one unified list.
- Intercept dashboard and foreground Android NEXT/PREVIOUS only when the active source is Radio. For every non-radio source, delegate to the exact pre-existing `mediaNext()` / `mediaPrev()` path. Leave `MediaSourceCoordinator`, USB and Bluetooth repositories, Bluetooth key-route configuration and serial command handling unchanged.
- Wire Media Hub's radio search deck to dedicated `radioSeekNext/Prev` methods. Keep its USB and Bluetooth callbacks separate and unchanged.
- Expand radio state parsing to distinguish directional seek from APS and expose existing signal/RDS status values. Add FM/AM band selection and correct frequency steps (FM 0.1 MHz; AM 9 kHz).
- Serialize radio tune, directional seek and APS commands with one radio mutex. Directional seek waits for frequency stabilization and reported receiver lock where that field is available, rather than assuming that a changed frequency alone means a station was found.
- Add the Domain 1 radio data-change listener following the factory app's callback/Parcel contract, with regular readback polling retained as a fallback. This subscription is limited to Domain 1 radio data; it does not alter Logic Domain 2 media-button registration.
- Add APS start/stop handling. Persist only MCU-reported legal frequencies, de-duplicate by band/frequency, keep the UI responsive while scanning, and restore the pre-scan locked station or the first saved station after scan completion. If the MCU does not confirm that APS actually started, report that in diagnostics rather than claiming a successful scan.
- Add the Room v8→v9 migration and unique index on (band, frequencyRaw). The owner confirmed the current radio favorites database is empty.

## Explicitly protected behavior

- `MediaSourceCoordinator.kt` was not changed. Its `nextCurrent()` / `prevCurrent()` switch, including the USB and Bluetooth branches, remains untouched.
- `UsbMediaRepository.kt` and `BluetoothRepository.kt` were not changed.
- Bluetooth-specific button callbacks, route settings, Logic media-button event collection and the existing USB track navigation callbacks remain untouched.
- The dashboard tile still renders the existing three transport buttons; only the Dashboard callback supplied for NEXT/PREVIOUS now performs a radio-only dispatch.
- Media Hub USB and Bluetooth tab callback wiring remains unchanged.

## Validation plan

- [ ] Radio preset order, band isolation, wrap-around and bank labels.
- [ ] Radio snapshot parsing separates directional seek and APS.
- [ ] Regression checks confirm that USB and Bluetooth are not selected by the radio preset policy.
- [ ] Full unit/Robolectric suite.
- [ ] Android Lint.
- [ ] Debug APK build and repository CI for the exact pull-request head.
- [ ] Physical head-unit test for APS start/stop, Domain 1 callback registration and left/right directional seek.

## Current limitations

- Existing field evidence confirms Domain 1 read-all and one right-seek command changing the reported frequency, but does not confirm a station lock. APS writes, left seek and the new third-party Domain 1 callback registration have not been verified on the physical head unit.
- Automated tests and CI can validate source behavior and compile-time integration, but cannot prove that the radio firmware honors APS or the callback contract on this device.
- USB/Bluetooth hardware behavior was not altered and is additionally guarded by source-scope review; no physical USB/Bluetooth interaction test is claimed here.

## Delivery

- Branch: `radio-controls-preset-navigation-20261218`
- Starting main SHA: `6f52254dcc9cd930bbcd74377f07069594d7f604`
- PR, validated head SHA, build/test results and merge SHA: pending.
