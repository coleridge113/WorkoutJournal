# Handover — 2026-12-28, F15, F19 and F13 closed locally, not pushed

Start with: `resume` (on `feat/notes`), then push and update the three PRs once the user says so.

## Next step
F15, F19 and F13 are closed in the tracker, on local commits only. Left to do, on the user's OK:
1. Push `feat/warm-up-sets`, `feat/past-workout` and `feat/notes`.
2. Put the new bodies on [#18](https://github.com/coleridge113/WorkoutJournal/pull/18) and [#19](https://github.com/coleridge113/WorkoutJournal/pull/19) (drafts are in `/private/tmp/claude-501/s/561215988067/scratchpad/` as `pr18-body.md` and `pr19-body.md`; a reboot can clear them). The bodies on #18, #19 and [#17](https://github.com/coleridge113/WorkoutJournal/pull/17) still say "not tried by the user"; #17 has no new draft.
3. Mark them ready. The user merges #17, #18, #19 in that order with merge commits (squashing breaks the stack). The tracker is newest on `feat/notes`, not `main`.
4. Sort the inboxes: `Learnings.md` (not cleared yet) and this folder's auto-memory. The moves need the user's OK.

After a merge: fill the merge commits in `Features-done.md`. Filed for later: P102 (muscle filter, with the swap search) and F20 (mixed kg and lb).

Playbook lessons to take to Freya: require "nothing changed" tests to prove they reach the code; review screen lifecycle (restore after a kill); start a fresh build agent every few tasks (they passed 400k tokens).

## Waiting on the user
- OK to push the three branches and update the PRs.
- Paste `firestore.rules` into the production Firebase project before a release build syncs.
- Merging F13 changes the privacy policy the app links to.
- The date fix on the Playlists tab (made after the F05 trial) has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.

## Context the next chat would otherwise rediscover
- The user reported "tests seem good" on 2026-12-28 for F15, F19 and F13; which checklist steps or device were not said.
- Another Claude session works in this same folder and edits the tracker: check `git status` and the branch before committing or switching.
- The user's phone is often on adb. `.freya/guard` blocks agents' `adb` and install commands that don't name an emulator; it reads the command only, not scripts it runs.
- `Workout_Test` holds "Arms" (Barbell Curl and Pull-up) with three workouts on 27 Dec, and "Big", a playlist with no workouts. "Arms" is next. No workout is left open; body weight 80.01 kg; set to kg with a 1:30 rest. The F10 trial on 2026-12-28 may have changed this.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
- `Workout_Test` is now at database version 5 (older builds can't open it) and signed into a dev test account, with the new rules pasted in the dev project. Never clear its data or sign out without asking.
