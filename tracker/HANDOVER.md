# Handover — 2026-12-27, autopilot run (Opus 5.6)

Start with: `/freya:autopilot resume`

## The run
Features, in order: **F09**, then **F11** (stacked on F09). F10 is left out: it needs the user's Firebase project.

| Feature | State |
|---|---|
| F09 | Built and reviewed, PR open, waiting for the trial ([#13](https://github.com/coleridge113/WorkoutJournal/pull/13)) |
| F11 | Planned |

## Kickoff answers (the user accepted every recommendation)
1. F09: Settings also holds the default rest time.
2. F09: lbs show one decimal. In lbs, + and − jump to the next multiple of 5. A saved weight changes only when the user changes it. Totals switch to lbs too. Settings opens from a gear on Home.
3. F11: a finished workout allows correcting weight and reps, removing a set, and adding a missed set to an exercise already in it. No reopening, no date change, no new exercise.
4. F11: a fix recalculates only that workout, against the ones before it. Later workouts keep their saved colors; usual and best use the corrected numbers from then on. Rejected: recoloring later workouts.
5. F11: deleting asks first and is permanent. The rotation stays where it is. Removing the last set offers to delete the workout.
- No schema change and no new library cleared: a feature that needs one is parked.
- F11's changes to saved workouts get their own review.
- During the F09 build the user chose two decimals at most for kg (replaces the plan's "all decimals").

Pushing: **allowed** for the two feature branches, with a draft PR each. Never merge, release or touch the phone.

## Waiting on the user
- The date fix on the Playlists tab (made after the F05 trial) has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.
- F10 only: the user has created Firebase projects WorkoutJournal and WorkoutJournalDev; console setup is still to be confirmed.

## Context the next chat would otherwise rediscover
- The user's phone is often on adb. Set `ANDROID_SERIAL` to the emulator for every `adb` or `installDebug`.
- `Workout_Test` holds "Arms" (Barbell Curl and Pull-up) and "Big", a playlist with one absurd 2204.6 lb × 100 set made to test long numbers, so Barbell Curl now pre-fills with it. No workout is left open; body weight 80.01 kg; set to kg with a 1:30 rest.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
- A `/simplify` pass is due (none yet); it could cover P49 to P51.
