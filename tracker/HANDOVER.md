# Handover — 2026-12-28, F16, F18 and F17 merged

Start with: `@task-runner do P102` on a new branch from `main`, or `/freya:adhoc` for it

## Next step
F16, F18 and F17 are on `main` (merged 2026-12-28). Next: P102, the muscle filter, on its own branch (see its section in `Polish.md`). The simplify pass is done (P124 to P134 filed, not started).

## Waiting on the user
- The auto-decisions in the three specs were not approved one by one.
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
