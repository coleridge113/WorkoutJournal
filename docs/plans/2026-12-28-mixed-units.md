## >>> WHERE WE LEFT OFF (2026-12-29) <<<
Branch: `feat/mixed-units`, from `feat/own-exercise-edit` (F14, PR #27, not merged). Reviewed at 2523bf3; draft PR #28, stacked on #27.
State: all tasks done, four checks green at 2523bf3 (1580 tests); `assembleRelease` and the walk ran before that commit. NEXT: user trial.
Walked on `Workout_Test`: the spec's seven failure cases and trial steps 1 to 8 hold. The emulator is now at database version 6.
Not checked: the dropped-weight Log on screen (it needs a merge to change body weight use under a focused box; unit tests only); in "closed right after Log or Save" every kill landed after the write; TalkBack; merges into a second phone; an older app being refused (only the rule, on Firebase's emulator: 4 over 3 allowed, 3 over 4 refused).

# Mixed units plan
Spec: [mixed units design](../specs/2026-12-28-mixed-units-design.md). Execution: main session, 8 tasks in order. Read the spec first; its decisions, two path tables and risks (R1 to R16) are not repeated here.

Every task is one commit with all four checks in `CLAUDE.md` passing. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`.

**Rules for every task**
- No new library. `firestore.rules` doesn't change; if it must, stop and park. Schema files 1 to 5 never change; 6 appears in task 2 and is final there.
- For each risk a task names: make the spec's break, see the test fail, undo it, note it at the end of this plan. A break that fails nothing means the test is wrong. After one that changes an entity: `./gradlew clean`, build with `--no-build-cache`, check no schema file changed.
- `Workout_Test` only, with `ANDROID_SERIAL=<emulator serial>` on the same line. **Don't install before task 8**: the first launch moves its database to version 6, and task 8 needs it at 5.
- Stage files by name. `.DS_Store`, `design-export/` and `docs/design/*.zip` are the user's.

## Task 1: The weight and its parts
Files: modify `domain/Weight.kt`, `WeightTest.kt`

Do:
- `Weight(grams: Long, lbPartGrams: Long? = null)`, and a factory `weightOf(grams, lbPartGrams)` that drops a part outside 0..grams, for rows and documents.
- `WeightBox(unit, shown)`: which box, and the exercise's shown unit. `isMain`. Everything that types or steps takes this one value.
- `Weight.part(box): Long` (a weight without parts is all in the main box), `Weight.isMixed(shown)`.
- On `Weight?`: `withPart(box, grams: Long?)` (decisions 2, 7, 8), `heavier(box)`, `lighter(box)` (a blank weight stays blank going down), `typed(box, text, vararg replaced: Weight?)` over `readWeight`, reading each replaced weight's part; unreadable text changes nothing.
- `Weight.stepUp(shown)` for the hint (decision 16); `Weight.readsAs(other, shown)`: both boxes show the same.
- Reuse the present step and reading functions for the parts. Nothing uses `Weight` yet.

Tests, first: R7, both shown units; 45 lb alone in kg and 20 kg alone in lb; back to one box leaves no part; adding the other unit keeps the first's grams; the limit from either box; blank in each box.
Done when: checks pass. Review: no

## Task 2: Version 6 and format 4
Files: modify `data/db/LoggedSetEntity.kt`, `ExerciseEntity.kt`, `AppDatabase.kt`, `Migrations.kt`, `Converters.kt` if needed, `data/cloud/CloudDocument.kt`, `DocumentParser.kt`, `DocumentReader.kt`, `Merge.kt`; `MigrationTest.kt`, `SyncCoverageTest.kt`, `DocumentParserTest.kt`, `DocumentReaderTest.kt`, `SyncMergerTest.kt`, `UploaderTest.kt`, `ExerciseSeederTest.kt`, others that write the format as a number; create `app/schemas/.../6.json` (generated)

Do:
- `lbPartGrams: Long? = null` and `weightUnit: WeightUnit? = null`, last in their entities. `MIGRATION_5_6`: two `ALTER TABLE ... ADD COLUMN`, `logged_set` first. No table rebuild: dropping one would take its sets. Add it to `MIGRATIONS`.
- `DOCUMENT_FORMAT = 4`. A set's `lbPartGrams`; `weightUnit` by name on own and built-in exercises, `CloudItem.BuiltInExercise.weightUnit` included.
- Parser: `longOrNone`, `enumOrNone`, as `stringOrNone`; the part through `weightOf` (decision 4).
- `DocumentReader`: a unit alone makes a built-in's document. `Merge.write`: the built-in's copy takes the unit.
- Update the format note in the cloud sync spec, as notes did.

Tests, first: R1, R2, R9, R10 without the rule, the reader half of R11, the seeder and rename parts of R12; a part above the total, below 0, and as text; an unknown unit; a merge of the same format 3 item changes nothing.
Done when: checks pass, schemas 1 to 5 unchanged. Review: yes

## Task 3: Every path carries the whole weight
Files: modify `domain/PreFill.kt`, `HeavierHint.kt`, `Workout.kt`, `PastDraft.kt`, `MissedWorkout.kt`, `WorkoutResult.kt`, `LiftHistory.kt`, `data/WorkoutRepository.kt`, `PastWorkoutRepository.kt`, `ResultRepository.kt`, `data/db/WorkoutDao.kt`, `ui/workout/WorkoutPages.kt`, `WorkoutUiState.kt`, `WorkoutScreenState.kt`, `WorkoutViewModel.kt`, `ui/past/FillInViewModel.kt`, `PastWorkoutViewModel.kt`, and what no longer compiles; their tests and fakes

Do:
- `weight: Weight` (or `Weight?`) replaces `weightGrams` in `SetValues`, `WorkoutSet`, `PreFill`, `DraftSet`, `MissedSet`, `LiftHistorySet` and `Correction` (with `loggedWeight`, `savedWeight`); `logSet`, both `correctSet` and `addSet` take a `Weight`. No overloads or constructors that take plain grams in main code: the compiler is the check. Tests may have a small `kg(…)` helper. `Plan`, `LiftSet` and `LiftTrend` stay as they are.
- `correctOpenSet` and `correctFinishedSet` set both columns. The "nothing changed" check compares the whole weight. `requireSetValues` refuses a part outside 0..total.
- `Draft` holds which fields were changed and a `PreFill`, not a map of numbers. `earnedWeight` compares totals and returns set 1's `Weight`.
- `DraftSet` is saved as `weightGrams`, `reps`, `loggedShare`, `lbPartGrams` through a flat serializer, so older text still reads.
- Boxes still type and step the main box only: pass `WeightBox(unit, unit)`.

Tests, first: R3, R4, R5, R6, R14, R16, one for each row of the spec's first table that this task reaches. The existing tests keep their numbers.
Done when: checks pass, and no `weightGrams: Long` is left in the types above. Review: yes

## Task 4: An exercise's own unit, saved and read
Files: modify `data/ExerciseRepository.kt`, `data/db/ExerciseDao.kt`, `PlaylistDao.kt`, `WorkoutDao.kt`, `data/PlaylistRepository.kt`, `WorkoutRepository.kt`, `PastWorkoutRepository.kt`, `ResultRepository.kt`, `domain/Workout.kt`, `PastWorkout.kt`, `PastDraft.kt`, `WorkoutResult.kt`, `LiftTrend.kt`, `LiftHistory.kt`; `FakeExerciseRepository.kt`, `SyncMarksTest.kt`, `ExerciseRepositoryTest.kt` and the readers' tests

Do:
- `ExerciseRepository.setUnit(exerciseId, unit: WeightUnit?)`: one write transaction through `markingChange`; one `UPDATE` of that column.
- `unit: WeightUnit?` (null: the app's) on `PlaylistEntry`, `WorkoutExercise`, `PastExercise`, `DraftExercise` (default null, for older drafts), `ResultExercise`, `LiftTrend`, `LiftHistory`, read from the exercise's row.

Tests, first: the rest of R11 and R12; each reader gives the unit, for own, built-in and deleted exercises; an open workout and a playlist read again after a change; an unchanged unit marks nothing.
Done when: checks pass. Review: yes

## Task 5: Showing it
Files: modify `ui/components/WeightText.kt`, `ui/workout/SetText.kt`, `WorkoutScreen.kt`, `SetPanel.kt`, `ui/past/TileText.kt`, `FillInScreen.kt`, `PastWorkoutScreen.kt`, `ui/history/LiftText.kt`, `LiftRows.kt`, `LiftScreen.kt`, `ui/finish/FinishViewModel.kt`, `FinishScreen.kt`, `ui/playlists/PlanText.kt`, `PlaylistScreen.kt`, `ExercisePanel.kt`, `PlaylistViewModel.kt`, `strings.xml`; their tests

Do:
- `setText`, `planText`, `tileWeight`, `weightWithUnit` and `withUnit` take the exercise's unit with no default, so every caller has to say. Volumes and body weight stay on `LocalWeightUnit`.
- The mark and its spoken words (decisions 9, 10); the unit in a set's text (decision 11).
- `SinceLast.changes(appUnit)` uses each exercise's unit. The lift page and its chart take `lift.unit ?: LocalWeightUnit.current` once, at the top.
- Boxes and steps use the exercise's unit, still the main box only.
- The panel's `PillSwitch` for the unit; `PlaylistViewModel.setUnit` commits typed text first, then `save`.

Tests, first: R13 for each place; the mark at each place that has it and none where it has none, "all lb" in both shown units; body weight wording; a failed unit save; typed plan text kept when the unit changes.
Done when: checks pass; `grep LocalWeightUnit` leaves only the app's unit where the spec wants it. Review: no

## Task 6: Typing both parts in the set panel
Files: modify `ui/workout/WorkoutUiState.kt`, `SetPanel.kt`, `ui/past/FillInScreen.kt`, `PastWorkoutScreen.kt`, `strings.xml`; `WorkoutViewModelTest.kt`, `PastWorkoutViewModelTest.kt`, `FillInViewModelTest.kt`

Do:
- `SetChange.Lighter`, `Heavier`, `TypedWeight` take a `WeightBox`; `SetChange.Mix` opens the other box. `Correction.mixing` stays true once it was opened or changed, so the row doesn't go while it is typed in.
- `SetPanel`: the other row or **Add lb** / **Add kg**; the total while the other part is above 0; each row in its own `PerUnit`.

Tests, first: each user of the panel (open workout, warm-up, past set, missed set, draft tile, draft add) types, steps and saves both parts; retyping what is shown saves nothing; blank in each box; the lb part to 0 leaves no parts.
Done when: checks pass. Review: no

## Task 7: Typing both parts in a workout
Files: modify `ui/workout/WorkoutScreen.kt`, `WorkoutViewModel.kt`, `WorkoutPages.kt`, `WorkoutUiState.kt`, `WorkoutScreenState.kt`, `strings.xml`; `WorkoutViewModelTest.kt`

Do:
- `Typing` holds the `WeightBox` it was started with. `lighter`, `heavier`, `startTyping` take one; `startTyping` for a weight can't be called without it.
- The other box is open for one exercise and its count of logged sets, so it closes after a log (spec, Screens).
- The hint: `Weight.stepUp`, shown only while the whole weight is last time's; `readingAs` through `readsAs`.
- P145: `commitTyped` says whether it dropped outdated text, and `log()` then saves nothing.

Tests, first: R8, R15, the workout rows of R5 and R6 through `log()`; both boxes typed and logged in one tap; the unit changed by a merge under each box; the hint with a mixed weight, with 45 lb alone, and gone once a part changes, the same total with other parts included; a warm-up with parts.
Done when: checks pass. Review: yes, for what `log()` saves

## Task 8: Docs, checks and the walk
Files: modify `docs/design/APP_FLOW.md`, this plan, `tracker/`

Do:
- `APP_FLOW.md`: the unit lines under Volume, the pre-fill and stepping lines, Settings' "changing every weight" (not exercises with their own), and the data model.
- All four checks and `assembleRelease`.
- The rule on Firebase's local emulator: 4 over 3 allowed, 3 over 4 refused (R10).
- `Workout_Test`: copy its version 5 database first, then the failure cases in the spec's order, migration first, then the trial checklist. Take triggers and renames back out.
- Move P145 to Polish-done. Write the Try-it notes and what wasn't checked in the block above.

Done when: checks pass, the failure cases hold, no trigger is left, and the branch is ready to try. Review: no

## Where each risk is caught
R7: task 1. R1, R2, R9, R10: task 2 (R10's rule: 8). R3, R4, R5, R6, R14, R16: task 3 (R5, R6 again: 6, 7). R11, R12: tasks 2 and 4. R13: task 5. R8, R15: task 7. R1, R2, R14 again on the emulator: task 8.

## Breaks made
- R7 (task 1): the other part from its shown text; no exact weight in reading. Both failed `WeightTest`.
- Task 2, all caught: R1 (delete unfinished workouts, fill the lb part with 0: `MigrationTest`), R2 (`MigrationTest`), R9 (each field left out of writing, reading and the built-in's merge: coverage, parser, reader, merger tests), R10 (either field required, format 3 sent: parser, merger, uploader), R11's reader half (`DocumentReaderTest`), R12's seeder, edit and rename (`ExerciseSeederTest`, `ExerciseRepositoryTest`, `SyncMergerTest`).
- Task 3, all caught: R3 (lb column left out of each correction), R4 (totals compared), R5 (total only passed on, in pre-fill, typed numbers, hint and its tap, log, correction, missed set, past fill-in with and without a share, draft set, kept draft, past save, lift page), R6 (each share check dropped), R14 (lb part written in a second statement, for log, both corrections and an added set), R16 (new field required). R14's open correction first passed: its trigger refused the clearing of the part too. It now refuses only a new part.
- Task 4, all caught: R11 (`setUnit` without its mark: `SyncMarksTest`). The unit left out of each read (playlist, open and past workout, draft, result, lift page, Lifts rows: `ExerciseUnitTest`).
- R13 (task 5), all caught: the app's unit used in set text, tiles and Finish changes; decision 11 dropped from sets and tiles; no mark; the unit left off the workout page and each panel. The unit picked inside composables (Lifts rows, lift page, hint, boxes, exercise panel, plan text) has no test: trial steps 5 and 6.
- Task 6, all caught: only the total saved; steps going to the main box; the logged weight not passed when typing; the opened box not remembered; `Mix` opening nothing.
- Task 7, all caught by `WorkoutViewModelTest`: R8 (typed text read by the unit at commit), R15 (check dropped), R5 (total only, in `log()` and in the pre-fill), R6 (share check dropped, in the pre-fill and for a changed weight), the hint comparing totals.
- Task 7 review fix, all caught: no ignore window, or one never started (4 tests each); the window started by `log()` and not by `commitTyped()` (2); text read by the current main box (11; the lb row fails on its own); a failed save dropping the drafts (3).
