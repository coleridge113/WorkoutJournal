# Handover — 2026-12-26 (Sonnet 5.6)

## Where things stand
- F01 is merged (PR #1).
- F12 (splash screen and launcher icon) is built on `feat/splash-screen`, checks green. Local only; waiting for the phone trial.

## Next step
Your call: try F12 on your phone (trial checklist in the spec), then `/freya:review-ship`.

## Waiting on the user
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- `Preset_Test` boots but adb always reports it offline, so `Workout_Test` (same image and size) replaced it on 2026-12-26. `Preset_Test` was left as it is.
- For F02: Room 3's docs show migration tests running on a device; whether they run as local tests isn't stated. DAO functions must be `suspend` or return a Flow.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.

## Don't
- Don't copy the budget app's sign-in (F10): it replaces local data with the cloud copy.
