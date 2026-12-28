# Handover — 2026-12-29, F14 and F20 shipped to pull requests

Start with: merge PR #27, change PR #28's base to `main`, merge it (merge commits for both), then `resume`

## Next step
Both PRs are marked ready and not merged. After merging, fill in the merge commits in `Features-done.md`. The user answered "Tried both, all good"; which steps or device were not said. No next feature is picked; open tickets are in `Polish.md`.

## Made during the run
A past set is read and saved with its own body weight share; a weight is not carried or compared across sets that differ on share > 0 (F14 spec, decision 11). The auto-decisions in both specs were not approved one by one.

## Heatmap squares are not square (user noticed 2026-12-29, not fixed, not from this run)
The width stretches to a seventh of the screen, the height is fixed (`HomeScreen.kt` 45 dp, 40 dp in a six-week month; `MonthHeatmap` default 40 dp, used by Finish). Measured 48 x 45 dp on `Workout_Test`. Offered: height follows width (grid grows about 13 dp, 45 dp in six-week months; check Start workout against the tab bar, see the home heatmap spec), or keep heights and narrow the squares (wider gaps). The user has not picked.

## Test environment
`Workout_Test` (serial from `adb devices`, was `emulator-5554`), its dev test account, and Firebase's local emulator. The user's phone is on adb: never touch it. Stop and ask before anything else that can't be undone.

## Waiting on the user (from before the run)
- P104: should a stale empty workout stay open while its note is being written? P112: guide lines past 1,500.
- The auto-decisions in earlier specs were not approved one by one.
- Paste `firestore.rules` into the production Firebase project before a release build syncs.
- The date fix on the Playlists tab has not been seen on a screen: look the day after a workout.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.

## Context the next chat would otherwise rediscover
- For P70 and P102 the user said "ship it", for F15, F19, F13 "tests seem good", for F16, F18, F17 "i tested the app, seems all good"; steps and device not said.
- `Workout_Test` holds made-up workouts and playlists, is now at database version 6 (the version 5 copy was only in the run's scratchpad), signed into a dev test account with the new rules pasted in the dev project. Body weight 80.01 kg; kg with a 1:30 rest.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread it before editing.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with Gradle, turn it off in `.claude/settings.local.json`.
