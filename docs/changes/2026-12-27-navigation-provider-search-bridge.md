# Change Record — 2026-12-27: provider-specific navigation search bridge

## Request

- User's requested outcome: make nearby category and typed-place searches match the selected map app, particularly Neshan and Balad, while retaining downloaded-map/local search rather than replacing it with an online-only API.
- Explicitly out of scope: navigation page redesign, saved-destination model, route-guidance engine inside Quick Cockpit, GPS freshness policy, CAN, MCU, USB, radio, Bluetooth and trip behavior.

## Starting state and cause

- PR #214 sent Google Maps a coordinate-biased `geo:` search, but sent Neshan, Balad and other providers the same `geo:0,0?q=...` pattern. A provider could open and still reject the location or ignore the keyword query.
- The original regression test verified only URI construction. `startActivity()` success did not establish that the provider displayed search results.
- Neshan's public Android links document coordinate markers and routes, not keyword-search links. Balad's public location link is also coordinate-based. Neshan's example REST search requires an online API key and is not a substitute for the local downloaded-map search required here.

## Planned result before coding

- Google Maps retains package-scoped coordinate-biased geo search.
- Neshan/Balad search requests enter the selected app's own search UI through the existing user-enabled Accessibility service.
- The same effective selected provider is used by both the visible selector and the repository launch path.
- No unsupported search is redirected to another map provider; ambiguous controls and missing Accessibility capability fail closed.

## Implementation

- Provider policy split into geo-intent and in-app Accessibility transports.
- A one-shot, package-scoped Accessibility bridge reads target nodes only while a navigation search is pending. It uses resource IDs and localized search markers, rejects ambiguity/destructive controls, has a bounded timeout, and never stores query/window text.
- Nearby Neshan and Balad searches first try their documented coordinate-marker links to centre the map at the current fresh GPS fix, then the bridge enters the Persian category term. Typed searches open the selected app directly before entering the term.
- Balad Offline is listed separately as `ir.balad.offlinemaps`; its search/offline POI coverage is not assumed.
- Updated the selected-provider resolver, localized service descriptions and typed error feedback; replaced URI-only tests and added Accessibility selector policy tests.

## Validation completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Unit/Robolectric suite | Build Android APK #1372, exact head `60e502ebc45ddb38cd2df601ebc038f87852d287` | Passed |
| Unit-test report upload | `quick-cockpit-unit-test-reports`, artifact 17943208516 | Uploaded successfully |
| Android Lint | `:app:lintDebug`, workflow #1372 | Passed |
| Debug APK build | `:app:assembleDebug`, workflow #1372 | Passed |
| APK verification | `app/build/outputs/apk/debug/app-debug.apk` existence check | Passed |
| Debug APK upload | `quick-cockpit-debug-apk`, artifact 17944391087 (38,292,301 bytes) | Uploaded successfully |
| Initial superseded PR attempt | Build Android APK #1371, head `9428015495f74a44562ecd565be739a9284e73ac` | Failed at `:app:mergeDebugResources` on merged accessibility-service description; corrected in the next PR head |
| Final PR CI | Build Android APK #1372, exact PR head `60e502ebc45ddb38cd2df601ebc038f87852d287` | All required steps passed |
| Merge | PR #251 squash merge | Merged as `fc1a2753365e840bfd613431bff1c67d96cb9727` |
| Post-merge workflow | Build Android APK #1373 on merge SHA | Validation detector passed; duplicate full APK build skipped |
| Physical head unit | Neshan/Balad search with downloaded maps and network disabled | Not performed |

## Invariants and limitations

- Existing navigation page geometry, controls and selected-app selector are preserved.
- Saved-destination coordinate routing and existing route links are not changed.
- The bridge confirms only that a query was entered into a uniquely identified target field; it cannot prove provider result rendering or offline POI lookup without physical testing.
- The service's window-content capability is enabled in the accessibility configuration. During this task it reads target-app nodes only for an explicit, pending Neshan/Balad search, does not persist/log contents, and makes no guessed screen-coordinate taps.
- The actual control tree may differ by app release; unrecognized or ambiguous layouts fail closed instead of performing a potentially wrong action.
- Balad main and Balad Offline are separate packages; availability of offline POI search in either installed release remains unverified.

## Delivery

- Base main SHA: `2005935aee5924b79326b4ec5919a6468168b02e`
- Branch: `fix/navigation-provider-accessibility-search-20261227`
- PR: [#251](https://github.com/IsmailAabedah/Quick_Cockpit/pull/251) — merged.
- PR head SHA validated: `60e502ebc45ddb38cd2df601ebc038f87852d287`.
- Successful full validation: Build Android APK #1372 — all unit tests, Lint, Debug APK build, APK existence verification and artifacts passed.
- Merge commit SHA: `fc1a2753365e840bfd613431bff1c67d96cb9727`.
- Post-merge check: #1373 succeeded at validation detection and skipped the duplicate build.
- Code merge SHA for PR #251: `fc1a2753365e840bfd613431bff1c67d96cb9727`.
- Documentation validation follow-up PR #252: squash-merged as `98e44f2b3dc0dc6623be0435cdceddafec4d88fe`; a post-merge read-back confirmed `main` at that SHA.
