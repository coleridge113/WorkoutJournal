# Handover — 2026-12-29, F21 planned, nothing built

Start with: `/freya:build-plan` (on Sonnet)

## Next step
**Build F21, weight per side with a bar**, on `feat/per-side-weight`: [plan](../docs/plans/2026-12-29-per-side-weight.md), task 1 first. Database version 7 and cloud format 5 are approved by the user. Don't install before task 7.

## Waiting on the user
- P104: should a stale empty workout stay open while its note is being written? P112: guide lines past 1,500.
- The auto-decisions in earlier specs, F14's and F20's included, were not approved one by one.
- The user said on 2026-12-29 that `firestore.rules` are updated; which project was not said. Production needs them before a release build syncs.
- The date fix on the Playlists tab has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.

## Context the next chat would otherwise rediscover
- A past set is read and saved with its own body weight share; a weight is not carried or compared across sets that differ on share > 0 (F14 spec, decision 11).
- For F14 and F20 the user answered "Tried both, all good", for P70 and P102 "ship it", for F15, F19, F13 "tests seem good", for F16, F18, F17 "i tested the app, seems all good"; steps and device not said.
- Another Claude session may work in this folder and edits the tracker: check `git status` and the branch before committing or switching.
- The user's phone is on adb: never touch it. `.freya/guard` blocks `adb` and install commands that don't name an emulator.
- `Workout_Test` holds made-up workouts, is at database version 6, signed into a dev test account. Never clear its data or sign out without asking. Body weight 80.01 kg; kg with a 1:30 rest.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread it before editing.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with Gradle, turn it off in `.claude/settings.local.json`.
