# Change Record — YYYY-MM-DD: short task name

> Copy this file to `docs/changes/YYYY-MM-DD-short-task-name.md` for each substantive implementation task.

## Request

- User's requested outcome:
- Explicitly out of scope:

## Starting state and cause

- Current observed behavior:
- Evidence and root cause (file/symbol/line or test):
- Relevant parent/caller/shared-component path:

## Planned result before coding

- Expected before-state:
- Expected after-state:
- Layout/behavior budget (bounds, dp, padding, gaps, order, RTL, banner state, theme/state variants as relevant):
- Nearby behavior that must remain unchanged:

## Implementation

- Files changed:
- Summary of the minimal change:
- Rejected or reverted approach (if relevant):

## Invariants checked

- [ ] Global alert banner position, visibility, count and reserved viewport space (when relevant).
- [ ] Top strip actions/order and existing navigation rail (when relevant).
- [ ] 952×600 landscape / approximately 634×400 dp compact viewport.
- [ ] Arabic RTL and supported language/numeral behavior.
- [ ] Four themes and day/night polarity (when relevant).
- [ ] Six dashboard presets / combined navigation + trip information (when relevant).
- [ ] CAN, freshness, warning semantics and live/stale/unavailable distinctions (when relevant).
- [ ] Vehicle sprite interactions/overlays (when relevant).
- [ ] Existing callbacks, route behavior, neighboring controls and hardware integrations.

## Validation actually completed

| Check | Exact command / workflow | Result |
|---|---|---|
| Focused test | | |
| Unit/Robolectric suite | | |
| Android Lint | | |
| Debug APK build / verification | | |
| PR CI (include run URL and exact head SHA) | | |
| Physical head unit (describe actual check; otherwise write Not performed) | | |

## Failures and lessons learned

- CI/test/build failure(s) observed (or write None):
- Verified root cause and corrective batch:
- Related lesson ID(s) in `docs/QUALITY_LESSONS.md` (or write None):
- Exact failed/corrected run and head SHA(s):

## Delivery

- Branch:
- PR:
- PR head SHA validated:
- Merge commit SHA:
- Final main SHA verified:

## Remaining limitations / follow-up

- Untested behavior:
- Device-specific uncertainty:
- Known follow-up:
