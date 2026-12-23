# Change Record — 2026-12-23: Provider-aware nearby-place search

## Request

- Make the Navigation page's nearby-category actions perform a search in the currently selected map app rather than simply opening the user's current position.
- Preserve the existing category labels and Persian search terms, and support Neshan, Balad, Google Maps and other installed navigation apps where their external search contracts allow it.

## Root cause

- All typed/nearby keyword searches were passed through `launchNavigationUri()` as the same `geo:latitude,longitude?q=query` Intent regardless of provider.
- `launchNavigationUri()` then tried the preferred package, Neshan and every other installed navigation package in sequence, treating a non-throwing `startActivity()` as proof that the text query had been processed. This let a selected Neshan app open its current map position while ignoring the unsupported keyword query, and could silently send a failed search to another provider.
- The current Balad package `com.baladmaps` was missing from `NAV_CANDIDATE_PACKAGES`; only the older `ir.balad` identifier was listed.

## Implementation

- Add a provider-specific search intent policy shared by nearby categories and typed destination search.
- Use Android's standard navigation-app search shape: `ACTION_VIEW` + `CATEGORY_DEFAULT` with `geo:` data and a `q` search term, not generic `ACTION_SEARCH`.
- Google Maps receives the documented `geo:lat,lon?q=category` query with GPS coordinate bias.
- Neshan, Balad and other selected providers receive package-scoped `geo:0,0?q=category` queries. For nearby categories the query adds `نزدیک من`; typed destination queries remain unchanged. The GPS coordinates are no longer included in these providers' URI, avoiding a coordinate marker that can take precedence over the search text.
- The reviewed Neshan Android references do not provide a verified package-targeted keyword-search URI. Its official starter documents a separate REST place-search endpoint `/v1/search?term=...&lat=...&lng=...`; using that service requires the developer/service credential and an in-app result-selection flow. The generic Android `geo:0,0?q=...` contract is attempted without inventing a Neshan-specific URI. If the installed Neshan app ignores `q`, true Neshan-native search remains dependent on configuring that service key.
- Search requests stay pinned to the user's selected package. No search falls through to Neshan or another map app without user selection.
- Recognize current Balad package `com.baladmaps` while retaining the legacy `ir.balad` identifier. Also discover other installed launcher apps that register a default `ACTION_VIEW` `geo:` handler, without requesting broad package visibility.
- Add Arabic/English/Persian feedback for a selected provider that does not expose external text search.

## Invariants

- [x] Existing nearby category Persian query terms are unchanged.
- [x] Current GPS is passed only for nearby-category actions; Google Maps uses it as a coordinate bias, while other providers receive `geo:0,0?q=` with an explicit nearby qualifier.
- [x] Saved-destination coordinate routing and current-location launch paths remain untouched.
- [x] Neshan coordinate/deep-link routing and offline-map fallback remain untouched.
- [x] Navigation layout, GPS freshness policy, CAN/MCU/Bluetooth/radio/USB paths remain untouched.
- [x] No new dependency or API key.
- [ ] Physical app behavior for Balad/Neshan and other closed-source providers remains to be verified on the Android 7.1.2 head unit.
- [ ] Neshan REST-search integration remains conditional on a configured service API key if the installed app does not handle the generic Android `geo:` query.

## Regression coverage

- Intent-plan tests cover Google GPS-biased search, Neshan/Balad/unknown-provider package-scoped generic search, nearby qualifier, typed-search behavior, blank query, invalid GPS and no cross-provider fallback. App-catalog policy checks both known packages and other installed apps that expose a `geo:` handler.
- Navigation UI integration coverage checks all five category buttons retain their provider query and current GPS coordinates.
- PR CI #1263 failed in `NavigationSearchIntentPolicyTest`: the test called `Uri.getQueryParameter("q")` on opaque `geo:` URIs, which Android rejects. The intent construction is retained; the assertions now parse `schemeSpecificPart` explicitly. This was a test-harness issue, not a failed search URI construction.
- Android intent contracts: [Android navigation-app search intents](https://developer.android.com/develop/devices/assistant/intents-assistant-nav-app) and [Google Maps geo search](https://developer.android.com/guide/components/google-maps-intents).
- Neshan service search reference: [Neshan Android starter — Search](https://github.com/NeshanMaps/android-neshan-maps-starter/wiki/جستجو).
- Final CI/head SHA and merge details: to be completed after the one final Android gate.
