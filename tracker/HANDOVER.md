# Handover — 2026-12-26 (Opus 5.6)

## Where things stand
- F01 is merged (PR #1).
- F12 (splash screen and launcher icon) is merged (PR #2).
- F02 (data and rules) is reviewed; its PR is open from `feat/data-and-rules`, not merged.

## Next step
Merge the F02 PR, then `/freya:plan-feature F03` (P02 comes first). A `/simplify` pass is also due.

## Waiting on the user
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- `Preset_Test` boots but adb always reports it offline, so `Workout_Test` (same image and size) replaced it on 2026-12-26. `Preset_Test` was left as it is.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.

## Don't
- Don't copy the budget app's sign-in (F10): it replaces local data with the cloud copy.
