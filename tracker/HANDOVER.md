# Handover — 2026-12-28, F10 planned

Start with: `/freya:build-plan` (Sonnet)

## Next step
Build F10 on `feat/cloud-sync` (not pushed), from task 1. It runs subagent-driven; tasks 2, 4, 5, 6 and 7 each get their own review. A `/simplify` pass is due after F10 (none yet; it could cover P49 to P51).

## Waiting on the user
- F10, before the trial in task 9: paste `firestore.rules` into both Firebase projects, and sign a test Google account in on the emulator.
- F10, before release: choose where the privacy policy is hosted.
- The changes to autopilot proposed from its first run.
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
