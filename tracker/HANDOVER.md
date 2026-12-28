# Handover — 2026-12-28, autopilot run started (F15, F19, F13)

Start with: `/freya:autopilot resume`

## Next step
Autopilot, in this order: F15 (with P72, P76, P77), F19, F13. F15 (`feat/warm-up-sets`, PR #17) and F19 (`feat/past-workout`, stacked on it) are built and reviewed, not tried by the user. Next: plan F13, branching from `feat/past-workout`. The user signed a test account in on `Workout_Test` and pasted the new rules into the dev project only: never clear the app's data or sign out there without asking.

After the run (agreed with the user, not part of it): file the mixed kg/lb feature as F20 and the swap search filter as an adhoc change. Details are in auto-memory (`mixed-units-feature-agreed`, `swap-search-agreed`).

## Kickoff answers (user said "go" to every recommendation)
- **Pushing allowed:** push the three feature branches and open draft PRs, stacked. Never merge.
- **Schema and cloud approved:** a new database version with a tested migration for F15 and for F13, a newer cloud document format, and a `firestore.rules` change (P76). Edit the file only; the user pastes it into both Firebase projects at ship. No new libraries.
- **F15:** a "Warm-up" switch by the log button, off by default, applies to one set then turns off. Warm-ups don't count as planned sets, playlists can't plan them, numbered apart (set 1 is the first working set). A set in a finished workout can be marked from its edit panel, which rates the workout again. A workout of warm-ups only can't be finished, only discarded.
- **F19:** rated against earlier workouts only; later ones keep their color. Rotation moves only if the playlist is next and no finished workout is later. Any past day Home can show. Allowed with another workout unfinished, which isn't touched. Body weight that day doesn't change Settings. Changing a number unticks the exercise. A day with two workouts gets one grey + for the day.
- **F13:** optional plain text, 200 characters for an exercise, 500 for a workout; long notes show two lines until tapped; History marks workouts with a note; no mockup, built from existing parts. For a built-in exercise, the newer copy wins note and share together.
- **Testing:** `Workout_Test`, debug build, dev Firebase, made-up data; the emulator's app data is upgraded in place.
- **Leave out of commits:** `.DS_Store`, `design-export/`, `docs/design/*.zip`.

## Waiting on the user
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
