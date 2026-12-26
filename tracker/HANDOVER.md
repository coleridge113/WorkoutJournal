# Handover — 2026-12-27 (Sonnet 5.6)

## Where things stand
- F04 (workout logging) is in [PR #6](https://github.com/coleridge113/WorkoutJournal/pull/6), waiting to be merged.
- The user's phone has a release build without the double-tap fix (`81a0870`); install over it, never uninstall.

## Next step
After PR #6 merges: a small fix for P07 and P08 before real logging, or `/freya:plan-feature F05`.

## Waiting on the user
- Merge PR #6.
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Rest ending with the phone locked has not been tried.
- Not confirmed: the rest timer only vibrates; P07 and P08 are a separate fix before real logging. The phone can now log real workouts, so decide soon.
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- Emulator checks: happy path only (the user's call); they report bugs from their phone.
- The user's phone is often on adb. Set `ANDROID_SERIAL` to the emulator for every `adb` or `installDebug`.
- `Workout_Test` was left running, with test data and a debug build, so `installRelease` fails on it with a signature mismatch.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.

## Don't
- Don't copy the budget app's sign-in (F10): it replaces local data with the cloud copy.
