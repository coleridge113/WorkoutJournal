# Handover — 2026-12-29, autopilot run on F14 and F20 finished

Start with: the user's trial on `feat/mixed-units`, then `/freya:review-ship F14`

## The run
1. F14, edit or delete your own exercises. Base: `main`. **Done**: draft PR #27, reviewed at 264b337, tickets P145 to P153.
2. F20, mixed kg and lb weights. Base: `feat/own-exercise-edit`. **Done**: draft PR #28, stacked on #27, reviewed at 2523bf3, tickets P154 to P158.

Pushing the two feature branches and opening draft PRs is allowed (user said "go" on 2026-12-28). Never merge.

## Kickoff answers (the user accepted every recommendation)
F14:
1. Editable: name, main muscle, body weight use. A rename shows in past workouts; a new muscle moves past sets in the weekly counts; a body weight change affects new sets only.
2. Deleting asks first, names the playlists it is in and takes it out of them. Past workouts keep it. Rejected: refusing until removed by hand.
3. An unfinished workout that holds it keeps it until finished.
4. A deleted name can be reused, as a new exercise with no history. No "bring back" screen.
5. An out-of-date phone may bring a deleted exercise back (newer edit wins, as for playlists).

F20 (seed notes in Features.md also hold):
6. Approved: database version 6 (lb part of a set, an exercise's own unit; total stays in grams; tested migration) and cloud format 4. No `firestore.rules` change expected, no new libraries.
7. Any exercise can have its own unit, built-in too; same in every playlist; copied to the cloud.
8. Its weights show in that unit everywhere (workout, history, lift page, plans). Volume totals stay in the app's unit.
9. A mixed weight can be typed wherever a set is entered (workout, correction, past workout). Playlist plans keep one unit.
10. A mixed weight shows as the total with a small mark; tapping the set shows the kg and lb parts; both are filled in next time.

Run:
11. `Workout_Test` may move to database version 6 and its dev test account may get format 4 documents. Save a copy of the database first. Never clear its data or sign out.
12. Leave the untracked `design-export/`, design zips and `.DS_Store` alone.

F14 decision made during the run (also binds F20): a past set is read and saved with its own body weight share; a weight is not carried or compared across sets that differ on share > 0 (F14 spec, decision 11, risk R11).

## Next
The user tries both on `feat/mixed-units` (the trial checklists in the two 2026-12-28 specs: own-exercise-edit and mixed-units), then `/freya:review-ship` for F14 and then F20. Merge #27 then #28 with merge commits. Nothing is merged or tried by the user.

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
