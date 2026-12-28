# Handover — 2026-12-28, polish run built

Start with: `/freya:review-ship` (Sonnet)

## Next step
The polish run (37 tickets) is on `fix/polish-run`, committed and not pushed, with the simplify pass's tracker edits (`docs/simplify-pass` has no commits of its own). All four checks pass, 975 tests. Not tried on a device or reviewed. Then `/freya:plan-feature F15` (Opus), with P72, P76 and P77.

## Waiting on the user
- Try the polish run on the phone: Finish, dragging to reorder, Settings body weight and account actions, Log in, sync.
- Plan F15 (warm-up sets), then F19, F13, F14, F16, F17 and F18; seed notes are in `tracker/Features.md`. `tracker/Ideas.md` keeps the ideas not picked.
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
