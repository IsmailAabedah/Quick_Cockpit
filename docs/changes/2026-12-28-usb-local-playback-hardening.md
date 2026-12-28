# USB local playback hardening — 2026-12-28

This change finalizes the isolated USB player without changing the factory Bluetooth serial protocol, radio control path, CAN decoder or vehicle-signal mapping.

- MediaPlayer uses a partial CPU wake lock during playback, relying on the already declared WAKE_LOCK permission.
- Temporary audio-focus duck requests lower the local player to 20% volume and restore full volume on focus gain. A full transient focus loss blocks new starts and preserves intent, resuming only if the user still wants playback.
- One shared source-transition gate covers local USB acquisition and queue replacement, ordinary source selection, factory-media launches and Bluetooth handoffs. Internal queue steps require an existing owner to prevent delayed next/previous or decode-skip requests from reacquiring source 15 after a handoff.
- The USB foreground notification title, body and channel labels follow the app's selected Arabic, Persian or English language.
- The compact-layout regression test measures inner USB browser/player controls against their cards and the route viewport, and exercises folder/all actions while Radio is active.

Automated CI cannot prove acoustic ducking, CPU wake behavior or proprietary factory focus arbitration on the API 25 head unit. Those remain device checks before merge.
