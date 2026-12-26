# Handover — 2026-12-26 (Sonnet 5.6)

## Where things stand
- F03 (playlists) is in [PR #5](https://github.com/coleridge113/WorkoutJournal/pull/5), pushed, waiting to be merged.
- F04 (workout logging): spec and plan approved, nothing built. Its two files in `docs/specs/` and `docs/plans/` are untracked on purpose: commit them on `feat/workout-logging`, not in F03's PR.

## Next step
After PR #5 merges: `/freya:build-plan` for F04, on Sonnet.

## Waiting on the user
- Merge PR #5.
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- F04 assumptions, not confirmed: the rest timer only vibrates; P07 and P08 are a separate fix before real logging.
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- The user's phone is often on adb. Set `ANDROID_SERIAL` to the emulator for every `adb` or `installDebug`.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.

## Don't
- Don't copy the budget app's sign-in (F10): it replaces local data with the cloud copy.
