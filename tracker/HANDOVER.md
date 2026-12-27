# Handover — 2026-12-27 (Sonnet 5.6)

## Where things stand
- F06 is shipped as a PR from `feat/home-heatmap`, not merged.
- F07 is being planned in a separate session, in this same folder; its spec is untracked.

## Next step
The user merges F06's PR. Then finish planning F07 (Opus), and commit its files on F07's own branch from the updated `main`.

## Waiting on the user
- The date fix on the Playlists tab (made after the F05 trial) has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- The user's phone is often on adb. Set `ANDROID_SERIAL` to the emulator for every `adb` or `installDebug`.
- `Workout_Test` is shut down. It was found empty on 2026-12-27 and now holds an "Arms" playlist with test workouts.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
