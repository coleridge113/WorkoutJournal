# Handover — 2026-12-26 (Opus 5.6)

## Where things stand
- F01 is built on `feat/clean-slate`, PR #1 open. Phone trial passed and checks pass. Its final review was started, but nothing from it has been acted on.
- F12 (splash screen and launcher icon) is planned on `feat/splash-screen`, which was created from `feat/clean-slate`. Nothing built.

## Next step
1. Finish `/freya:review-ship` for F01, on `feat/clean-slate`.
2. Then `/freya:build-plan` for F12, on `feat/splash-screen`. Its plan says how to bring in F01's fixes.

## Waiting on the user
- Merge PR #1 once its review is done.
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- For F02: Room 3's docs show migration tests running on a device; whether they run as local tests isn't stated. DAO functions must be `suspend` or return a Flow.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.

## Don't
- Don't open F12's PR before PR #1 merges; it would include all of F01.
- Don't copy the budget app's sign-in (F10): it replaces local data with the cloud copy.
