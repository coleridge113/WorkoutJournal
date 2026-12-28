## >>> WHERE WE LEFT OFF (2026-12-28) <<<
Branch: `feat/warm-up-sets`, from `main`. Local, not pushed. Built in the main session, not subagent-driven.
State: all tasks done, checks green, `assembleRelease` builds. NEXT: the user's trial, then `/freya:review-ship`.
Try it: install on the phone as usual (`ANDROID_SERIAL=<phone> ./gradlew installRelease`); the upgrade to database version 4 can't be undone, and an older build then can't open the data. Follow the spec's trial checklist.
Rules: the user pasted `firestore.rules` into the dev project. Before syncing a release build, paste it into the production project too (Firebase console, Firestore, Rules, paste the whole file, Publish).
Checked on `Workout_Test`: trial steps 1 to 7; offline, killed after logging, killed while marking, failed save, failed load; step 8 as far as "Everything is uploaded".
Not checked: a kill during the upgrade itself (the stop landed before the migration began); "Try again" pressed after the failed load is repaired; restoring warm-ups on a cleared app and a merge stopping halfway (both need the app's data cleared); an older app refused by the dev project's rules (tried only on Firebase's local emulator); notifications; a real phone.
Change from the plan: P72's `booleanOr` moved to task 2, where something reads it.
After a break that changes an entity, the build can rewrite an old schema file from stale output: `./gradlew clean`, then build with `--no-build-cache`.

# Warm-up sets plan
Spec: [warm-up sets design](../specs/2026-12-28-warm-up-sets-design.md). Execution: subagent-driven, 8 tasks in order; the session commits. Read the spec first: decisions, copy and risks (R1 to R14) are there and not repeated here.

Every task is one commit with all four checks in `CLAUDE.md` passing. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`, unless they say otherwise.

**Rules for every task**
- No new library. Schema files 1, 2 and 3 in `app/schemas/` never change; 4 appears in task 2 and is final there.
- **Breaks:** for each risk a task names, make the spec's break, see the named test fail, undo it, and list break and failing test in the task report. A break that fails nothing means the test is wrong. Never commit one.
- Never read `local.properties`, `google-services.json`, keystores or `~/.gradle/gradle.properties`. Never deploy rules or run `firebase` against a real project.
- Emulator only, with `ANDROID_SERIAL=<emulator serial>` on the same line as each `adb` or `installDebug`. Never `installRelease`, never uninstall.
- Stage files by name. `.DS_Store`, `design-export/` and `docs/design/*.zip` are the user's.

## Task 1: Get sync ready for a new field (P72, P76, P77)
Files: modify `data/cloud/CloudDocument.kt`, `data/cloud/DocumentParser.kt`, `firestore.rules`, `DocumentParserTest.kt`; create `data/cloud/SyncCoverageTest.kt`

Do:
- P72: `Fields.booleanOr(name, default)`: absent gives the default; there but null or not a Boolean is a bad field. Private and generic enough that F13 can add a text twin. If the compiler or lint objects to it being unused, add it in task 2 instead.
- P77: the plan fields shared by `PlaylistExerciseEntity` and `WorkoutExerciseEntity` are written by one function and read by one. The documents stay exactly as they are.
- P77 test, with Java reflection (`declaredFields`, no new library): two instances of each entity that differ in every property. Assert every field differs, naming the one that doesn't, so a column added with a default fails. Then both round-trip `toDocument` and `parse`. For `SettingsEntity`, and the fields a parent supplies or a built-in exercise leaves out, compare the field names with explicit lists of synced and left out on purpose (`exerciseListVersion`).
- P76: split `allow write`. Read, create and delete as today; update also needs `request.resource.data.get('format', 0) >= resource.data.get('format', 0)`. Comment why.
- Try the rules on Firebase's local emulator from the scratchpad, with a temporary `firebase.json`, project `demo-warmup` (a `demo-` project never reaches a real one), `firebase emulators:exec --only firestore`, and REST calls with an unsigned token for a made-up uid. Cases in R6. The first run downloads the emulator to the CLI's cache; nothing goes in the repo. If it can't run, say R6 is unchecked in the block above and the report.

Tests: `booleanOr` absent, true, null, text; unknown fields inside `sets[]` are ignored; existing parser tests unchanged.
Breaks: R6, R7. The throwaway column of R7 makes the build rewrite `app/schemas/.../3.json`: restore it with git.
Done when: checks pass and the rules cases are reported one by one. Review: yes

## Task 2: The column, the migration and format 2
Files: modify `data/db/LoggedSetEntity.kt`, `AppDatabase.kt` (version 4), `Migrations.kt`, `WorkoutJournalApp.kt`, `data/cloud/CloudDocument.kt`, `DocumentParser.kt`, `MigrationTest.kt`, `SyncMergerTest.kt`, `DocumentParserTest.kt`, and the tests that write the format as a number; create `app/schemas/.../4.json` (generated)

Do:
- `@ColumnInfo(defaultValue = "0") val isWarmUp: Boolean = false`, last. Unique index on `workoutId, exerciseId, isWarmUp, setNumber`; keep the one on `exerciseId`.
- `MIGRATION_3_4`: add the column, drop `index_logged_set_workoutId_exerciseId_setNumber`, create the new index with Room's name from `4.json`. No table rebuild. Create it without `IF NOT EXISTS`, so a clash fails instead of passing.
- `DOCUMENT_FORMAT = 2L`; the set's `isWarmUp` is written always and read with `booleanOr`. Update the comment over `parse`, which says nothing checks the format before a send: the rules now do.
- Nothing marks items for upload (decision 5).

Tests, first:
- R1: from versions 1, 2 and 3 with every table filled: rows equal, every set not a warm-up. A set 1 and a warm-up 1 of one exercise can then both be saved; two set 1 can't.
- R2: a version 3 file that already has an index of the new name: opening throws, `user_version` is 3, rows equal; drop it and the database opens.
- R4, R5: a warm-up round-trips; a format 1 document without the field parses, merges, and an identical phone item counts as the same and isn't marked; a merge brings set 1 and warm-up 1 of one exercise to an empty phone; format 3 is `Newer`.

Breaks: R1, R2, R4, R5.
Done when: checks pass, schemas 1 to 3 unchanged. Review: yes

## Task 3: No figure counts a warm-up
Files: modify `data/db/WorkoutDao.kt`, `data/WorkoutRepository.kt`, `PastWorkoutRepository.kt`, `ResultRepository.kt`, `domain/Workout.kt`, `domain/PastWorkout.kt`; tests for each; create `data/WarmUpsDontCountTest.kt`

Do:
- `WorkoutExercise` and `PastExercise` get `warmUps: List<WorkoutSet> = emptyList()`; `sets` holds working sets only. Both repositories split them, each by number.
- `WorkoutDetail`: `volumeGrams` stays null without a working set; add `loggedCount` over both lists. `lastActivity` stays over all sets.
- `List<LoggedSetEntity>.volumeGrams()` leaves warm-ups out; it is the only sum for finish and rate.
- `lastTimeSets`: both the inner and the outer query take working sets only. `recentLiftSets`: filter inside, before the ranking, so a session of warm-ups doesn't use one of the five.
- `ResultRepository.result`: working sets only, today's and last time's.
- `setBasis` gets all sets of the exercise and takes the last by `sequence`, not by number.
- Stay over all sets: `lastSet`, `sets(...)`, `hasSets`, `openSummary`, `setOpenBodyWeight`, `finishedSets`. Say so in their comments where it isn't plain.

Tests: `WarmUpsDontCountTest` (R3): the same history built with and without a heavy warm-up before and after the working sets of each workout, then equal: live volume and goal, saved volume, usual and level, earlier volumes, last-time sets and pre-fill, records, month, history, lifts, and the finished result with its changes. Plus: last time was warm-ups only, so the workout before it is used; an exercise only ever warmed up counts as never logged.

Breaks: R3, each filter on its own.
Done when: checks pass. Review: yes

## Task 4: Logging, finishing, starting and swapping
Files: modify `data/WorkoutRepository.kt`, `data/db/WorkoutDao.kt`, `domain/Workout.kt`, `ui/workout/StartWorkout.kt`, `FakeWorkoutRepository.kt`, `WorkoutRepositoryTest.kt`, `TodaysListTest.kt`, `SyncMarksTest.kt`, `StartWorkoutTest.kt`, `strings.xml`

Do:
- `logSet(..., warmUp: Boolean = false)`: `setNumber` must be the next of its own kind. `sequence` runs over both.
- `finish` with sets but no working one: `FinishResult.OnlyWarmUps`, changing nothing. With no sets at all it still discards.
- `StartResult.OtherOpen` gets `canFinish: Boolean = true`. `finishAndStart` with only warm-ups open changes nothing and answers `OtherOpen(canFinish = false)`.
- New `discardAndStart(openWorkoutId, playlistId): StartResult`, one transaction: the playlist must be startable, else `CannotStart` and nothing is deleted; it deletes that open workout only if it has no working set, else answers `OtherOpen`.
- `StartWorkout` asks with the spec's copy when it can't be finished, and stops the rest only after a start, as `finishAndStart` does.
- `swapExercise`: the split counts working sets, but the old entry is deleted only if it has no set of either kind. With only warm-ups it stays with `plannedSets = 0`.
- `FakeWorkoutRepository` adds " warm-up" to the recorded call only when it is one, so existing tests stay as they are.

Tests, first: numbering of both kinds, mixed; a repeated number saves one; undo across kinds; finish times with a warm-up last; R10: finish, finish and start, start the same and another playlist, leave, each with only warm-ups; discard and start: works, playlist gone, working set logged meanwhile, failure partway (use `fail`); R11, also with undo and remove afterwards; the shown swap in `WorkoutDetail.replacement`; the new write in `SyncMarksTest`.

Breaks: R10, R11.
Done when: checks pass. Review: yes

## Task 5: Marking a set in a finished workout
Files: modify `data/PastWorkoutRepository.kt`, `data/db/WorkoutDao.kt`, `FakePastWorkoutRepository.kt`, `PastWorkoutRepositoryTest.kt`, `SyncMarksTest.kt`

Do:
- `correctSet(setId, weightGrams, reps, warmUp: Boolean): Boolean`, one transaction. Nothing changed: true, nothing written. It would leave no working set: false, nothing written. Otherwise write, renumber if the kind changed, then `rate`.
- Renumber that exercise's sets in that workout: first give every one a number that can't clash (minus its place in the order logged; minus the number would clash, as warm-up 1 and set 1 both become -1), then number both kinds from 1 by `sequence`. SQLite checks the unique index row by row.
- `addSet`: next number among working sets; always a working set.
- `removeSet`: later sets of the same kind move down. A warm-up can always go; the only working set gives false.

Tests, first: R9: mark and unmark first, middle, last, in both orders, with another exercise and a second workout untouched; marking with new numbers at once. R8: with `fail`, the renumbering, results update and upload mark each leave every row as it was. R13. Volume, usual and level against earlier workouts only, later ones kept. Unmarking restores the volume. Every screen's source reads the new numbers. `SyncMarksTest`: mark, unmark, refused, unchanged.

Breaks: R8, R9, R13, R14.
Done when: checks pass. Review: yes

## Task 6: The workout screen
Files: modify `ui/workout/WorkoutViewModel.kt`, `WorkoutPages.kt`, `WorkoutScreenState.kt`, `WorkoutUiState.kt`, `WorkoutScreen.kt`, `WorkoutDialogs.kt`, `SetPanel.kt` (title), `strings.xml`, `WorkoutViewModelTest.kt`; create `ui/components/SwitchRow.kt`

Do:
- `SwitchRow(label, on, onChange, enabled, caption)`: Material's `Switch` in the app's black and white, the whole row toggles, at least 48 dp, read as one switch. No orange.
- `Screen.warmUp`: the exercise and warm-up number it is on for, as `extraSets` does, so it lapses once that number is logged. Also clear it on a successful log, and in `select`. `setWarmUp(on)` commits typing first and is ignored while `settling` or `ending`.
- `MainButton.Log` and `ShownExercise` say whether a warm-up is next. `log()` passes it, and on success drops that exercise's draft unless it changed since the tap. The rest after a warm-up leads to the next working set.
- Use both kinds in: `newestSetExercise`, `resumeRest`, `canUndo`, `canRemove`, and "nothing in it" in `checkStale` (today it reads `volumeGrams == null`).
- `openCorrection` takes a set's id, since two sets can share a number. The live panel has no switch.
- `WorkoutQuestion.Discard` and `Stale` know when only warm-ups are logged. `FinishResult.OnlyWarmUps` keeps the screen open and asks to discard.
- Rows, copy and place of the switch as in the spec. "Warm-up 1" needs more than the 56 dp "Set 1" has.

Tests, first: R12: off by default; on for one; label and saved call; double tap; failed save keeps it; other exercise; undo doesn't turn it on; numbers unchanged by the switch; pre-fill after a warm-up, with typed numbers and for an exercise never logged. Planned count, tabs, "Now", extra set. Only warm-ups: finish, stale, leave, undo. Rest started, and taken up again after a restart.

Breaks: R12.
Done when: checks pass, and on `Workout_Test` trial steps 2 and 3 work. Review: no

## Task 7: Workout detail
Files: modify `ui/past/PastWorkoutViewModel.kt`, `PastWorkoutScreen.kt`, `ui/workout/SetPanel.kt`, `WorkoutUiState.kt` (`Correction`), `strings.xml`, `PastWorkoutViewModelTest.kt`

Do:
- `Correction` keeps what the set was saved as (title, remove question) apart from the switch. `SetPanel` takes an optional callback for the switch and shows it only then; `PastWorkoutScreen` passes it for a saved set, not for a new one.
- The only working set: switch disabled with its line. Removing it asks to delete the workout, with the copy for whether warm-ups are left. A warm-up can be removed freely.
- `save`: a false answer to a correction shows the failure and keeps the number; only a refused new set takes the next number.
- Rows and delete count as in the spec.

Tests, first: mark, unmark, mark with new numbers; unchanged save; the only working set, also when it becomes that meanwhile; failed save keeps the panel with the switch as set; double save writes once; remove questions for each kind; add a set is never a warm-up.

Done when: checks pass, and trial step 5 works on `Workout_Test`. Review: yes

## Task 8: Docs, checks and the walk
Files: modify `docs/design/APP_FLOW.md`, `docs/specs/2026-12-28-cloud-sync-design.md` (format 2, the rule), `tracker/Polish.md`, `tracker/Polish-done.md`, this plan

Do:
- `APP_FLOW.md`: warm-ups under Volume, Filling in, During a workout, Workout detail and the Logged set record, linking the spec. Move P72, P76, P77 to `Polish-done.md`.
- All four checks and `assembleRelease`.
- On `Workout_Test`: install over a build of `main` that has made-up workouts, never clearing first, then trial steps 1 to 7 and every failure case. For the trigger and the renamed table: stop the app, copy `workout.db` and its `-wal` out with `run-as`, change them with `sqlite3`, copy them back, and keep the untouched copy until the end. Step 8 and the sync cases need an account in the dev project; without one signed in, say they are unchecked. The rules can't be tried there before the user pastes them.
- Turn airplane mode off and remove the trigger and made-up workouts. Write the Try-it notes in the block above, with the steps to paste `firestore.rules` into both projects, and what wasn't checked.

Done when: checks pass and the branch is ready to try. Review: no

## Where each risk is caught
R6, R7: task 1. R1, R2, R4, R5: task 2. R3: task 3. R10, R11: task 4. R8, R9, R13, R14: task 5. R12: task 6. On a device: task 8.
