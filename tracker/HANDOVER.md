# Handover — 2026-12-29, polish run 3 in a pull request

Start with: `resume`

## Next step
Polish run 3 (`fix/polish-run-3`) is pushed for a pull request: the user tries it and merges. Queued: an ad-hoc close button (×) on the **Add lb** / **Add kg** box, on the workout screen and the set panel, removing that part of the weight; branch from this one until it is merged.

## Waiting on the user
- A `/simplify` pass over the recent merges was suggested.
- P164: see Log in and Create account, keyboard closed and open (never seen on a screen).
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
- The user's phone is on adb (a 192.168 address): never touch it. `.freya/guard` blocks `adb` and install commands that don't name an emulator.
- `Workout_Test` holds made-up workouts, is at database version 7, signed into a dev test account. Never clear its data or sign out without asking. Body weight 80.01 kg; kg with a 1:30 rest.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread it before editing.
- `Preset_Test` shows offline in adb even after a cold boot; use `Workout_Test`.
- Polish run 3 added test data to `Workout_Test`: exercise "P122 Test Nordic" and three workouts dated 2026-12-29.
- kotlinsense is on as a trial. If its errors disagree with Gradle, turn it off in `.claude/settings.local.json`.
