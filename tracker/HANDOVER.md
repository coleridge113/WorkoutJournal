# Handover — 2026-12-28, autopilot run tried, ready to ship

Start with: `/freya:review-ship F15` (Sonnet, on `feat/notes`)

## Next step
Ship F15, then F19, then F13. The user reported "tests seem good" on 2026-12-28. Draft PRs, stacked: [#17](https://github.com/coleridge113/WorkoutJournal/pull/17) `feat/warm-up-sets`, [#18](https://github.com/coleridge113/WorkoutJournal/pull/18) `feat/past-workout`, [#19](https://github.com/coleridge113/WorkoutJournal/pull/19) `feat/notes`. The user marks them ready and merges in that order with merge commits (squashing breaks the stack). The tracker is newest on `feat/notes`, not `main`.

All three were reviewed in the run, so review-ship mostly sorts the inboxes and checks the PR claims. After them: P102 (muscle filter, with the swap search) and F20 (mixed kg and lb) are filed.

Playbook lessons to take to Freya: require "nothing changed" tests to prove they reach the code; review screen lifecycle (restore after a kill); start a fresh build agent every few tasks (they passed 400k tokens).

## Waiting on the user
- Paste `firestore.rules` into the production Firebase project before a release build syncs.
- Merging F13 changes the privacy policy the app links to.
- The date fix on the Playlists tab (made after the F05 trial) has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.

## Context the next chat would otherwise rediscover
- Another Claude session works in this same folder and edits the tracker: check `git status` and the branch before committing or switching.
- The user's phone is often on adb. `.freya/guard` blocks agents' `adb` and install commands that don't name an emulator; it reads the command only, not scripts it runs.
- `Workout_Test` holds "Arms" (Barbell Curl and Pull-up) with three workouts on 27 Dec, and "Big", a playlist with no workouts. "Arms" is next. No workout is left open; body weight 80.01 kg; set to kg with a 1:30 rest. The F10 trial on 2026-12-28 may have changed this.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
- `Workout_Test` is now at database version 5 (older builds can't open it) and signed into a dev test account, with the new rules pasted in the dev project. Never clear its data or sign out without asking.
