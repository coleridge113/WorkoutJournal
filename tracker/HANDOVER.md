# Handover — 2026-12-26 (Opus 5.6)

## Where things stand
- F01 is reviewed with no blockers and pushed; PR #1 is open. The tab animation was added after the phone trial and hasn't been seen running.
- F12 (splash screen and launcher icon) is planned on `feat/splash-screen`, with F01's fixes merged in. Local only, nothing built.

## Next step
`/freya:build-plan` for F12, on `feat/splash-screen`.

## Waiting on the user
- Try the tab animation on a phone, then merge PR #1.
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- `Preset_Test` boots but adb reports it offline; see the F12 plan.
- For F02: Room 3's docs show migration tests running on a device; whether they run as local tests isn't stated. DAO functions must be `suspend` or return a Flow.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.

## Don't
- Don't open F12's PR before PR #1 merges; it would include all of F01.
- Don't copy the budget app's sign-in (F10): it replaces local data with the cloud copy.
