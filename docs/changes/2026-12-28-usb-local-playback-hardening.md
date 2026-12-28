# USB local playback hardening — 2026-12-28

This change finalizes the isolated USB player without changing the factory Bluetooth serial protocol, radio control path, CAN decoder or vehicle-signal mapping.

- MediaPlayer uses a partial CPU wake lock during playback, relying on the already declared WAKE_LOCK permission.
- Temporary audio-focus duck requests lower the local player to 20% volume and restore full volume on focus gain. A full transient focus loss blocks new starts and preserves intent, resuming only if the user still wants playback.
- One shared source-transition gate covers local USB acquisition and queue replacement, ordinary source selection, factory-media launches and Bluetooth handoffs. Internal queue steps require an existing owner to prevent delayed next/previous or decode-skip requests from reacquiring source 15 after a handoff.
- The USB foreground notification title, body and channel labels follow the app's selected Arabic, Persian or English language.
- The compact-layout regression test measures inner USB browser/player controls against their cards and the route viewport, and exercises folder/all actions while Radio is active.

Automated CI cannot prove acoustic ducking, CPU wake behavior or proprietary factory focus arbitration on the API 25 head unit. Those remain device checks before merge.


## Follow-up review — 2026-12-28

The first post-hardening CI run passed unit tests but failed Android Lint on two misleading-indentation reports in the USB controller and source coordinator. Review also identified that Activity-resume recovery and several outgoing-source commands could continue after the shared transition mutex had been released, and that independently launched audio-focus callbacks could be handled out of order.

The follow-up routes focus callbacks through a FIFO event consumer; makes OEM USB, Radio and Bluetooth source operations await their command/handshake completion; puts Activity-resume recovery under the shared gate; and makes external-audio focus acquisition suspendable. Language-specific notification channel IDs ensure channel labels track the selected language if it changes after initial creation.

No CAN decoder, vehicle signal mapping, `/dev/goc_serial` allowlist, radio preset-navigation or generic Bluetooth transport implementation was intentionally changed. Exact CI and physical-device results will be appended after validation.

The first follow-up CI attempt (#1380, head f32c188830849e19d77156171370801524c16c02) stopped at unit-test compilation because the installed kotlinx-coroutines-test version does not expose `StandardTestDispatcher`. The FIFO test now uses the already available `Dispatchers.Unconfined` and no unavailable test-dispatcher helpers. The focus-event actor also isolates a failed callback while preserving coroutine cancellation, so one unexpected event failure cannot permanently stop later gain/loss processing.

A further review found that general source changes away from active Bluetooth music should issue and await the OEM Bluetooth PAUSE command, rather than relying only on Android's generic media-pause event. This is now part of the same source-transition gate.


The #1381 follow-up run reached Kotlin compilation and found that the controller does not expose the diagnostics logger used by the new callback. The callback now reports through Android Log instead. The test is a synchronous JUnit test with a dedicated Unconfined coroutine scope that is explicitly cancelled, avoiding a long-lived actor child keeping a `runTest` scope alive; a second test verifies that an exception in one focus event does not stop processing the next.


## Test harness follow-up — 2026-12-28

The first CI run after enforcing awaited source transitions exposed two integration tests that had no Logic Binder or radio/USB command acknowledgements. Their previous optimistic-source assertions were not exercising the newly required hardware read-back. The tests now inject a minimal Logic Binder implementing the real `getSourceId`/`setSourceId` transaction shape, and the source-switch test supplies acknowledging radio and factory USB fakes. Production transitions remain fail-closed when the real source command cannot be confirmed; no safety check was relaxed to make the tests pass.


The #1383 run exposed that a Bluetooth source marked as playing could block switching to Radio/USB when direct serial control had not been confirmed available. That must not trap the user on Bluetooth: the direct PAUSE is now awaited only when its capability probe has positively passed; otherwise the subsequent acknowledged Logic source change remains the authoritative handoff. The resume recovery path also avoids sending the same factory USB source command twice when its initial source restore already succeeded.


## Full dependency-path review and follow-up — 2026-12-28

The full review found and addressed additional lifecycle and concurrency gaps beyond the original CI failure: synchronous ownership-aware rollback for failed source-15 reservation; stable factory USB pause/play readback that preserves explicit user intent; stable MCU Radio PLAYSTATE readback; strict known-stopped Bluetooth observation for local source-15 acquisition; intent generations for slow USB scans; coordinator routing for every Bluetooth music control; and ordered local-player/service shutdown.

The A2DP and Radio integration fixtures model the OEM Logic source callback and RadioInfo readback and await the completed transition rather than sleeping for an assumed 120 ms. These automated fixtures validate protocol contracts, not physical proprietary head-unit behavior.

## Follow-up review — integration and lifecycle corrections

A review of the exact PR head found that two USB navigation delegates had been removed from MediaSourceCoordinator while CockpitViewModel still called them. Restored both delegates and added a coordinator-level regression assertion.

The follow-up also makes factory track selection report confirmed success, aborts obsolete traversal when its USB navigation session or source intent changes, separates transition PAUSE from the explicit insertion-autoplay override, requires live Logic source-3 confirmation before Bluetooth music writes, holds the source handoff until an already-queued serial write completes, invalidates stale resume recovery, and makes MediaPlayer/file cleanup non-cancellable.

No CAN decoding, MCU mappings, GOC serial allowlist/wire format, or /dev/goc_serial write protocol was changed.


A final race review tightened Bluetooth-to-local-USB handoff: a serial PAUSE acknowledgement updates an assumed state, not proof of silence. The coordinator now holds the source gate until a newer, recent, non-assumed MediaSession/vendor stopped observation arrives; it aborts the local takeover when no authoritative acknowledgement is available.


CI/test follow-up: the MediaHub presentation test now installs a deterministic fake Logic Binder with source 3, so it validates the Compose state without depending on the absent OEM A2DP broadcast in Robolectric. The fake Binder/source is restored in a nested finally block. The Android unit-test step timeout is 15 minutes because the previous run was terminated at its 8-minute step limit before the full suite completed.

## CI root-cause follow-up — 2026-12-28

Run #1388 reached the unit-test suite on the exact head but did not complete. The uploaded test log showed two independent issues:

- `mediaHubRestoresActiveBtTabAndTopBarRemainsCompactAndOrdered` still timed out waiting for the combined Bluetooth-source/weather/top-bar condition. The test was incorrectly dispatching a real source-selection request while trying to validate presentation. It now seeds Logic source 3 and waits only for that source to be reflected, leaving the BT controls and top-bar assertions as UI-only checks.
- `mediaCoordinatorSelectSourceSwitchesBetweenRadioUsbAndBt` began after that failure and remained active until the 15-minute Gradle step timeout. The test lacked phase-specific bounds and unconditional teardown. It now puts the whole coordinator lifecycle in `try/finally`, bounds Bluetooth/Radio/USB selection and cleanup separately, and emits stage markers so the next run identifies the exact blocking boundary rather than consuming the CI task timeout.

This change narrows and bounds the test harness; it does not weaken production source handoff, Logic readback, OEM play-state confirmation, audio focus, or Bluetooth serial safety.


The Compose follow-up also preserves the asynchronous settings persistence boundary: the presentation test waits for `showWeatherCard` to become true in the ViewModel StateFlow before asserting the top-bar treatment, rather than assuming a Compose frame implies DataStore completion.


## CI root-cause follow-up — run #1390 failures — 2026-12-28

The failed run completed 669 unit tests and exposed four test failures. The follow-up review traced them to three concrete harness issues and corrected them without relaxing production handoff safety:

- Factory playback confirmation measured stability and timeout using Android `SystemClock.elapsedRealtime()` while suspending with coroutine `delay()`. Under Robolectric those clocks can progress independently. The polling loop now uses `System.nanoTime()`, keeping stable-state confirmation monotonic and bounded on both device and JVM.
- A vehicle integration test launched factory USB track selection asynchronously, slept for 350 ms, then attempted PAUSE. It now awaits the coordinator-level selection result, and uses `pauseByUserAndAwait()` to assert an authoritative stopped state rather than assuming an async command has completed.
- The MediaCard and MediaHub Compose tests now seed the acquired Bluetooth source through the coordinator with A2DP acquisition disabled. These are presentation tests and must not depend on the OEM broadcast. The MediaCard test also restores its previous settings and Logic Binder/source in `finally`.

The four failures were: the two Compose BT presentation tests, the Radio→USB→BT source-transition test blocked in the factory PLAY confirmation loop, and the vehicle test racing a fire-and-forget USB selection against PAUSE. The Bluetooth-to-local-USB gate still requires a fresh authoritative stopped observation; no stale snapshot, assumed serial command, focus shortcut, CAN mapping, or factory protocol was relaxed.


## Compose fixture follow-up — run #1391 — 2026-12-28

Run #1391 passed the USB clock fix, the awaited track-selection/pause regression, and the radio/USB/Bluetooth source-transition test. Two Compose presentation tests still timed out. This established that the earlier coordinator call was not sufficient evidence that the app's main-thread StateFlow collector had consumed the injected Logic event. The fixtures now:
- install the fake Binder and emit both neutral third-source state (4096) and Bluetooth source 3 on the Android main/UI thread;
- avoid calling the coordinator merely to manufacture a UI presentation state;
- await completion of the Settings ViewModel job and the actual Logic + MediaState + LauncherSettings values;
- attach diagnostic state to any remaining timeout; and
- restore the previous settings, Logic source, third-source and Binder in nested `finally` blocks.

No production source-routing or handoff behavior was relaxed. The source-transition test and both vehicle/USB tests passed in #1391; this follow-up is limited to deterministic Compose test setup and cleanup.


## CI follow-up — run #1392 compile result — 2026-12-28

The #1392 run stopped at `compileDebugUnitTestKotlin` before executing tests. The compiler correctly reported that `runOnUiThread` returns `Unit`, not the value returned inside its lambda; the fixture had incorrectly treated it as returning the ViewModel `Job`. Removed all captures and `isCompleted` checks from the affected settings/layout/restore blocks. The tests now synchronize on the observable settings StateFlow, source StateFlow and rendered semantics node, which are the actual externally visible contract being tested. No production code was changed for this compile-only correction.


## Confirmed root cause of the remaining Compose failures — run #1391 — 2026-12-28

The uploaded JUnit XML fixes the failure scope precisely: the full suite completed 669 tests and only `mediaHubRestoresActiveBtTabAndTopBarRemainsCompactAndOrdered` and `mediaCardNeverClipsAndKeepsLtrTransportOrderAcrossAllSixLayoutsInRtl` failed. The Radio→USB→Bluetooth coordinator transition and USB repository regression passed.

The actual defect was test-state leakage plus StateFlow equality semantics, not an unconsumed A2DP handshake:
- JUnit ran `bluetoothSerialTestSectionIsRemovedFromSettings` before the two presentation tests. That static Settings test unnecessarily assigned the application-wide Logic source to 3 and did not restore it.
- Both later Compose fixtures read the already-3 value into `previousSource`, then assigned 3 again. `MutableStateFlow` suppresses equal-value assignments, so this did not create a new source event and could not force `MediaSourceCoordinator` to republish a stale `MediaState`.
- Earlier changes moved the write to the UI thread and altered the coordinator call, but still did not ensure the source value actually changed. That is why the two presentation tests kept failing.

Corrective change: remove the unrelated Logic mutation from the Settings-only test. The MediaCard and MediaHub tests now use one shared helper that installs the fake Binder on the UI thread, transitions to a neutral source distinct from the current source, waits until the ViewModel's raw Logic and third-source values prove the coordinator consumed that edge, transitions to source 3, and waits for the final Bluetooth MediaState before checking presentation. Diagnostics report both repository and ViewModel values at either boundary. No production StateFlow semantics, source routing, A2DP handling, USB handoff policy or CAN mapping was weakened or altered.

## Corrected root cause of the remaining Compose failures — runs #1397–#1399 — 2026-12-28
The earlier StateFlow-equality and test-state-leak explanation was incomplete. Equal StateFlow assignments are suppressed, but that behavior did not explain the persistent stale state in the two Compose tests.

The decisive evidence was:
- Run #1397 showed the coordinator collector active, with `lastAggregatedLogicSource=-1` and `lastPublishedLogicSource=-1`, while the fixture ViewModel still reported 4096. The coordinator had consumed and published the event; the test was observing a different StateFlow.
- Run #1398 showed that the ViewModel obtained from `MainActivity` still did not share the `mediaState` reference with the coordinator obtained separately from `activity.application`.
- Run #1399 confirmed the actual Robolectric mismatch: `vm.getApplication<QuickCockpitApplication>()` and `activity.application` were different `Application` instances. The fixture was mutating the LogicRepository and coordinator from one Application while its rendered Activity ViewModel observed another.

Corrective fixture:
- Obtain the exact ViewModel owned by `MainActivity`.
- Resolve the app-scoped repositories from `vm.getApplication<QuickCockpitApplication>()`, not from `activity.application`.
- Assert `vm.mediaState === app.mediaCoordinator.mediaState` before injecting the fake Logic Binder or asserting UI.
- Restore the original Logic Binder and source after each test as before.

The unsuccessful dispatcher and coordinator-lifecycle experiments were reverted. Production `MediaSourceCoordinator`, source routing, Bluetooth acquisition, factory USB handoff and `QuickCockpitApplication` startup remain unchanged by this final correction. This is a Robolectric test-fixture isolation fix, not a production audio-source behavior change.

## Final root cause and correction — PR #254 runs #1397–#1400 — 2026-12-28
The earlier diagnosis based on StateFlow equality and test-state leakage described a real fixture hazard, but it was not the complete cause of the persistent stale state.

AndroidX's `SavedStateViewModelFactory` delegates AndroidViewModel construction to `AndroidViewModelFactory.getInstance(application)`. That API returns a singleton. The Robolectric suite creates distinct `Application` instances for Activity tests in the same test process; a previously initialized singleton factory could consequently supply an earlier Application to a later Activity's `CockpitViewModel`. The ViewModel then exposed repositories and StateFlows from a different dependency graph than the Activity actually hosted.

Evidence:
- #1397: the coordinator collector was active and had both aggregated and published Logic source -1, while the ViewModel state being asserted remained 4096.
- #1398: the ViewModel obtained through MainActivity still exposed a different `mediaState` object from the coordinator obtained through `activity.application`.
- #1399: the test explicitly confirmed `viewModel.getApplication() !== activity.application`.
- #1400: resolving the graph from the ViewModel made the two original MediaHub/MediaCard tests pass, but TPMS and Phase Four tests that used direct `ViewModelProvider(activity)` still timed out. This proved that changing individual fixtures was not a complete fix.

Permanent correction: `MainActivity.defaultViewModelProviderFactory` now lazily creates `ViewModelProvider.AndroidViewModelFactory(application)` for that Activity. The existing `CockpitViewModel` constructor accepts only `Application` and does not use `SavedStateHandle`, so this preserves its required construction contract without relying on the global singleton. All tests that resolve this ViewModel through either the Activity delegate or `ViewModelProvider(activity)` assert Application identity. A dedicated regression verifies ViewModel instance reuse and identity of the coordinator's StateFlow.

No production media routing, Bluetooth acquisition, OEM USB command sequence, Logic source/focus safety gate, CAN mapping or local player ownership behavior is changed by this correction. Physical head-unit acceptance remains separate from Robolectric/CI evidence.


## Monotonic timing for OEM pause and source-15 ownership — 2026-12-28
The final code review found two elapsed-time safety windows in the local USB path still measured with `System.currentTimeMillis()` while suspending with coroutine `delay()`: the OEM factory-player pause confirmation and the 1.2-second Logic source-15 ownership confirmation. Wall-clock corrections can move forward and make either window appear stable before its required real elapsed duration has passed.

Both windows now use `System.nanoTime()` for their timeout, minimum-observation, reissue and stability calculations. Wall-clock timestamps retained for persisted/diagnostic state remain unchanged. The USB repository pause-state test now exercises a non-zero stable/minimum-observation interval in addition to its immediate-confirmation cases. This is a narrow source-ownership safety correction; it does not change the OEM Binder transactions, source IDs, focus rules, call/reverse interlocks or media commands.


## Physical head-unit finding and corrective follow-up — 2026-12-28

The owner tested the unmerged PR head on the target head unit. The filesystem-backed scan successfully populated the USB track list, but selecting a track displayed the generic safe-start failure and no audio started. This separates basic mount/file discovery from the later OEM/Logic/audio-focus takeover.

The review found that the visible library can finish scanning before the asynchronous OEM USB Binder connection is ready. The old controller rejected the tap immediately when serviceBound was still false, even though the independent scanner had already published rows. The controller now waits briefly for both a live OEM Binder and a readable mounted USB root, and reports which prerequisite remained unavailable on timeout.

The local takeover now reissues the OEM PAUSE when the factory player is observed to restart during the confirmation window. It still requires fresh stable stopped read-back and remains fail-closed if the Binder response is missing, the player cannot be stopped, or the request is superseded.

The previous generic UI message hid whether a failure came from OEM readiness, volume state, factory pause, Logic ownership, Bluetooth/Radio handoff or Android audio focus. These failure states now have separate Arabic/Persian/English messages. The coordinator no longer silently discards a local-play request before the controller can publish its call/reverse safety error.

The source-15 compensation path was tightened: when this request changed a known previous source to 15 but ownership confirmation then failed, the failed reservation is synchronously rolled back while 15 remains current. A confirmed local session releases its own still-current source reservation synchronously on shutdown.

Automated regression coverage models an OEM focus-callback restart and source-15 rollback. These changes do not alter CAN decoding, MCU mappings, the Bluetooth serial allowlist/wire format, factory USB AIDL descriptor/transaction IDs, radio tuning or USB path containment. The exact new PR-head CI result and any further physical acceptance result must be recorded separately; no physical retest is claimed by this change.

## Final teardown and delayed factory-resume hardening — 2026-12-28

The factory pause gate no longer short-circuits when the first `isPlaying` read is already false. It always sends the OEM PAUSE transaction and observes a continuous stopped window, reissuing PAUSE if the factory media controller resumes. This accounts for delayed focus-resume callbacks rather than treating a single false sample as stable.

Orderly teardown stops the local MediaPlayer and closes its file descriptor, retains Android duckable focus while verifying the factory USB pause and releasing source 15, then abandons Android focus. If that Android focus was already lost and source 15 remains current, the controller retains its lease rather than triggering Logic `resumeLastSource` while another app may own audio focus. Inactive source-15 cleanup rechecks the destination ID/focus immediately before release and verifies it again afterward.

## Keep strict gates scoped to isolated local USB

The final CI review exposed two compatibility regressions caused by applying local-handoff requirements globally: ordinary Bluetooth selection was made to wait for a new source-scoped focus probe, and an unknown reverse-state read blocked all normal route changes. The coordinator now preserves the established source-ID acknowledgement for ordinary Radio/USB/Bluetooth routes and uses the fail-closed unknown-reverse policy only while a local source-15 lease exists. The local-USB handoff finalizer continues to require the destination source ID and its source-scoped focus before releasing the lease. Regression tests retain the existing factory route recovery contract while adding independent policy coverage for retained source-15 fallback blocking.
