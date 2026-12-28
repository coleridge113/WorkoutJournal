# Handover — 2026-12-28, F15, F19 and F13 shipped to PRs

Start with: `resume`

## Next step
The user merges [#17](https://github.com/coleridge113/WorkoutJournal/pull/17), [#18](https://github.com/coleridge113/WorkoutJournal/pull/18) and [#19](https://github.com/coleridge113/WorkoutJournal/pull/19) in that order with merge commits (squashing breaks the stack). Then fill the merge commits in `Features-done.md` and start `/freya:autopilot` for F16, F18, F17 from `main`; P102 gets its own branch after that run. The tracker is newest on `feat/notes` until the merges.

Autopilot kickoff: the user said "go" to every recommendation on 2026-12-28.
- Start from `main` once the three PRs are merged.
- F16: best set by highest estimate; weight × (1 + reps ÷ 30), one rep is the weight, over 12 counts as 12; 3 months compares two 30-day periods from the latest session; body weight switches to an estimate once any set added weight; no warm-ups in session rows.
- F18: third view in History, this week and 7 before, working sets per main muscle, no target, grey bars.
- F17: shows when last time hit every planned set and rep at one weight; a line to tap that fills in 2.5 kg or 5 lb more; not for body weight without added weight or after a missed session; no schema change.
- Pushing the three branches and draft PRs is allowed. Never merge. Use `Workout_Test` without clearing it.

## Waiting on the user
- Merge #17, #18, #19 in that order.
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
- `Workout_Test` holds "Arms" (Barbell Curl and Pull-up) with three workouts on 27 Dec, and "Big", a playlist with no workouts. "Arms" is next. No workout is left open; body weight 80.01 kg; set to kg with a 1:30 rest. The F10 trial on 2026-12-28 may have changed this.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
- `Workout_Test` is now at database version 5 (older builds can't open it) and signed into a dev test account, with the new rules pasted in the dev project. Never clear its data or sign out without asking.
