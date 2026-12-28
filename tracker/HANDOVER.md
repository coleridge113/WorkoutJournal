# Handover — 2026-12-28, autopilot run (F16, F18, F17)

Start with: `/freya:autopilot resume`

## Next step
Autopilot is running. F16 is done (draft [#21](https://github.com/coleridge113/WorkoutJournal/pull/21), `feat/lift-page`). F18 is done (draft [#22](https://github.com/coleridge113/WorkoutJournal/pull/22), `feat/weekly-sets`). F17 is on `feat/heavier-hint`, stacked on it. P102 gets its own branch after the run. F19 and F13 reached `main` through #20 (merged 2026-12-28).

Autopilot kickoff: the user said "go" to every recommendation on 2026-12-28.
- Base: `main`.
- F16: best set by highest estimate; weight × (1 + reps ÷ 30), one rep is the weight, over 12 counts as 12; 3 months compares two 30-day periods from the latest session; body weight switches to an estimate once any set added weight; no warm-ups in session rows.
- F18: third view in History, this week and 7 before, working sets per main muscle, no target, grey bars.
- F17: shows when last time hit every planned set and rep at one weight; a line to tap that fills in 2.5 kg or 5 lb more; not for body weight without added weight or after a missed session; no schema change.
- Pushing the three branches and draft PRs is allowed. Never merge. Use `Workout_Test` without clearing it.

## Waiting on the user
- Paste `firestore.rules` into the production Firebase project before a release build syncs.
- Merging F13 changes the privacy policy the app links to.
- The date fix on the Playlists tab (made after the F05 trial) has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.

## Context the next chat would otherwise rediscover
- The user reported "tests seem good" on 2026-12-28 for F15, F19 and F13; which checklist steps or device were not said.
- Another Claude session may work in this same folder and edits the tracker: check `git status` and the branch before committing or switching.
- The user's phone is often on adb. `.freya/guard` blocks agents' `adb` and install commands that don't name an emulator; it reads the command only, not scripts it runs.
- `Workout_Test` holds "Arms" (Barbell Curl and Pull-up) with three workouts on 27 Dec, and "Big", a playlist with no workouts. "Arms" is next. The F16 review added six past "Arms" workouts (1 to 22 Dec) with Barbell Squat, Barbell Incline Bench Press and Pull-up. No workout is left open; body weight 80.01 kg; set to kg with a 1:30 rest. The F10 trial on 2026-12-28 may have changed this.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
- `Workout_Test` is now at database version 5 (older builds can't open it) and signed into a dev test account, with the new rules pasted in the dev project. Never clear its data or sign out without asking.
