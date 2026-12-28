# Handover — 2026-12-28, F10 in review

Start with: `/freya:plan-feature F15` (Opus), after the F10 PR is merged

## Next step
Merge the F10 PR ([PR #15](https://github.com/coleridge113/WorkoutJournal/pull/15)), then plan F15. A `/simplify` pass is due, in its own session after the merge; it could cover P49 to P51 and F10.

## Waiting on the user
- Merge the F10 PR before giving anyone a build: the privacy policy link is "not found" until then.
- After F10: plan F15 (warm-up sets), then F19, F13, F14, F16, F17 and F18; seed notes are in `tracker/Features.md`. `tracker/Ideas.md` keeps the ideas not picked, and one sync-format check to make during F10.
- The date fix on the Playlists tab (made after the F05 trial) has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.

## Context the next chat would otherwise rediscover
- `docs/design/login-create-account-handoff.zip` is untracked on purpose: its files are committed in `docs/design/login-create-account/`. The user can delete the zip.
- The user's phone is often on adb. `.freya/guard` blocks agents' `adb` and install commands that don't name an emulator; it reads the command only, not scripts it runs.
- `Workout_Test` holds "Arms" (Barbell Curl and Pull-up) with three workouts on 27 Dec, and "Big", a playlist with no workouts. "Arms" is next. No workout is left open; body weight 80.01 kg; set to kg with a 1:30 rest.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
