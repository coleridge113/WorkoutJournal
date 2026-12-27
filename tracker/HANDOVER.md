# Handover — 2026-12-27 (Opus 5.6)

## Where things stand
- F07 is shipped and merged (PR #11). Polish P43 to P51 are open.
- F08 is shipped as PR #12 from `feat/history`, not merged.

## Next step
The user merges PR #12. Then Opus: `/freya:plan-feature F11` or `F09`. A `/simplify` pass is also due (none yet); it could cover P49 to P51.

## Waiting on the user
- The date fix on the Playlists tab (made after the F05 trial) has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- The user's phone is often on adb. Set `ANDROID_SERIAL` to the emulator for every `adb` or `installDebug`.
- `Workout_Test` is shut down. It holds "Arms" (with test workouts) and an empty "Core" playlist.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
