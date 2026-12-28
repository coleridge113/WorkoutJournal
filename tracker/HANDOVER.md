# Handover — 2026-12-28, F16, F18 and F17 shipped to PRs

Start with: merge #21, #22, #23 in that order, then P102

## Next step
F16, F18 and F17 are closed in the tracker. The user merges the PRs in order:
- F16: [#21](https://github.com/coleridge113/WorkoutJournal/pull/21), `feat/lift-page`, base `main`.
- F18: [#22](https://github.com/coleridge113/WorkoutJournal/pull/22), `feat/weekly-sets`, stacked on #21.
- F17: [#23](https://github.com/coleridge113/WorkoutJournal/pull/23), `feat/heavier-hint`, stacked on #22.

Before merging, each branch must be pushed (`git status -sb` shows if not) and its PR body updated and marked ready.

**Before merging a stacked PR, change its base to `main`.** Last time #18 and #19 merged into the lower branches instead.

P102 is next, on its own branch. A `/simplify` pass is due (six features closed since the last one). F19 and F13 reached `main` through #20 (merged 2026-12-28).

Autopilot kickoff: the user said "go" to every recommendation on 2026-12-28.
- F16: best set by highest estimate; weight × (1 + reps ÷ 30), one rep is the weight, over 12 counts as 12; 3 months compares two 30-day periods from the latest session; body weight switches to an estimate once any set added weight; no warm-ups in session rows.
- F18: third view in History, this week and 7 before, working sets per main muscle, no target, grey bars.
- F17: shows when last time hit every planned set and rep at one weight; a line to tap that fills in 2.5 kg or 5 lb more; not for body weight without added weight or after a missed session; no schema change.
- Pushing the three branches and draft PRs is allowed. Never merge. Use `Workout_Test` without clearing it.

## Waiting on the user
- Merge #21, #22 and #23. The auto-decisions in the three specs were not approved one by one.
- Paste `firestore.rules` into the production Firebase project before a release build syncs.
- The date fix on the Playlists tab (made after the F05 trial) has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.

## Context the next chat would otherwise rediscover
- For F16, F18 and F17 the user reported "i tested the app, seems all good" on 2026-12-28; which steps or device were not said.
- The user reported "tests seem good" on 2026-12-28 for F15, F19 and F13; which checklist steps or device were not said.
- Another Claude session may work in this same folder and edits the tracker: check `git status` and the branch before committing or switching.
- The user's phone is often on adb. `.freya/guard` blocks agents' `adb` and install commands that don't name an emulator; it reads the command only, not scripts it runs.
- `Workout_Test` holds extra made-up workouts. "Arms" had three on 27 Dec, and the F16 review added six past ones (1 to 22 Dec) with Barbell Squat, Barbell Incline Bench Press and Pull-up. The F17 walk gave "Big" Barbell Squat (2 × 5, 60 kg), Pull-up and Barbell Hip Thrust (4 × 5, with a note) and three finished workouts with only Hip Thrust sets; the rotation then had Arms next. It is signed in, so these are in that test account's cloud copy too. No workout was left open; body weight 80.01 kg; kg with a 1:30 rest.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
- `Workout_Test` is at database version 5 (older builds can't open it) and signed into a dev test account, with the new rules pasted in the dev project. Never clear its data or sign out without asking.
