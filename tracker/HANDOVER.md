# Handover — 2026-12-27, autopilot run finished

Start with: `/freya:review-ship F09` (Sonnet)

## Next step
F09 and F11 are built, reviewed and tried by the user on 2026-12-27: everything seems good. To ship:
1. `/freya:review-ship F09`, then `/freya:review-ship F11`. The fix commit 8802044 was reviewed after PR #14 opened: no blockers, nits are P68.
2. Merge [PR #13](https://github.com/coleridge113/WorkoutJournal/pull/13) first, then [PR #14](https://github.com/coleridge113/WorkoutJournal/pull/14) (F11), both with merge commits, never squash.

## Waiting on the user
- The date fix on the Playlists tab (made after the F05 trial) has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.

## Context the next chat would otherwise rediscover
- The user's phone is often on adb. `.freya/guard` blocks agents' `adb` and install commands that don't name an emulator; it reads the command only, not scripts it runs.
- `Workout_Test` holds "Arms" (Barbell Curl and Pull-up) with three workouts on 27 Dec, and "Big", a playlist with no workouts. "Arms" is next. No workout is left open; body weight 80.01 kg; set to kg with a 1:30 rest.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
- A `/simplify` pass is due (none yet); it could cover P49 to P51.
