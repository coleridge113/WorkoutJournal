## >>> WHERE WE LEFT OFF (2026-12-29) <<<
Branch: `feat/per-side-weight`, from `main` at ec1e52a. Not pushed.
State: all tasks done, checks green. All four checks and `assembleRelease` pass. `Workout_Test` is at database version 7 with this build.
NEXT: user trial (spec's Trial checklist), then `/freya:review-ship`.
Walked on `Workout_Test`, happy path: trial steps 1 to 8; the upgrade from version 6 kept every row count. The rule on Firebase's local emulator: 5 over 4 allowed, 4 over 5 refused.
Not tried on a device (unit tests only): raising a weight below the bar, a failed save, a mixed set in History, the hint per side, a restored app, TalkBack, a real phone, cloud sync to a second phone.
For the trial: a bar changed while the warm-up switch is on keeps the plates for the warm-up; the working set after it is filled from last time's total again, so its plates change.
Noted: `Correction.barFor(shown)` works out the panel's mode from the weight it opened with, so the past screens pass no unit (the plan said they would). `stepUp` and `goHeavier` take the main box; the lb bars are constants. `setLoading` takes the same mutex as `setUnit`. `ExerciseEntity.loading()` is the one mapper. For task 5: `ShownExercise.barGrams` (null: totals) is also the bar button's, `offersPerSide` shows the toggle, `uiState.bar` is the sheet.

# Per-side weight plan
Spec: [per-side weight design](../specs/2026-12-29-per-side-weight-design.md). Execution: main session, 7 tasks in order. Read the spec first; its decisions, tables and risks (R1 to R13) are not repeated here.

Every task is one commit with all four checks in `CLAUDE.md` passing. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`.

**Rules for every task**
- No new library. `firestore.rules` doesn't change. Schema files 1 to 6 never change; 7 appears in task 2 and is final there.
- For each risk a task names: make the spec's break, see the test fail, undo it, note it at the end of this plan. After a break that changes an entity: `./gradlew clean`, build with `--no-build-cache`, check no schema file changed.
- `Workout_Test` only, with `ANDROID_SERIAL=<emulator serial>` on the same line. **Don't install before task 7**: the first launch moves its database to version 7.
- Stage files by name. `.DS_Store`, `design-export/` and `docs/design/*.zip` are the user's.

## Task 1: Sides and the bar, as rules
Files: create `domain/Loading.kt`, `LoadingTest.kt`; modify `domain/Weight.kt`, `WeightTest.kt`; what no longer compiles

Do:
- `Loading(perSide: Boolean = false, pickedBarGrams: Long? = null, isBarbell: Boolean = false)`, `@Serializable`. `barGrams(shown)` gives the picked bar or the default (decision 8). `barFor(shown, sharePercent): Long?` is null for totals: toggle off, or share above 0. `BAR_GRAMS = 0L..100_000L`; `barChoices(shown)`; bar steps of 0.5 kg and 1 lb.
- `WeightBox` gets a third value, `barGrams: Long?`; null is totals. **No default**, so every caller has to say; callers pass null until their task. The bar counts only in the main box; in the other it only means per side.
- `part(box)` stays the whole part. New `Weight.inBox(box): Long`, what the box shows: the part, or one side of it without the bar.
- `heavier`, `lighter`, `typed`, `stepUp` follow the box's mode: per-side steps, doubling before rounding, never below the bar. `stepUp` takes the main box, and steps the other one where the main holds no plates and the weight is mixed. `withPart` keeps taking whole parts.
- `Weight.holdingBar(barGrams, shown)`: decision 2. `Weight.withBar(from, to, shown)`: same plates, other bar, within the limit.

Tests, first: R3; 45 lb per side weighs as 90 lb; steps from odd numbers in both units; blank in each box; limit reached from either box and by the bar; raising with parts (total kept, total raised, other part used up); no bar; default bar in both units, picked bar after a unit change; every present test with null unchanged.
Done when: checks pass, nothing on screen has changed. Review: no

## Task 2: Database version 7 and cloud format 5
Files: modify `data/db/ExerciseEntity.kt`, `ExerciseDao.kt`, `Migrations.kt`, `AppDatabase.kt`, `data/ExerciseRepository.kt`, `data/cloud/CloudDocument.kt`, `DocumentParser.kt`, `DocumentReader.kt`, `Merge.kt`; `MigrationTest.kt`, `SyncCoverageTest.kt`, `DocumentParserTest.kt`, `DocumentReaderTest.kt`, `SyncMergerTest.kt`, `UploaderTest.kt`, `ExerciseSeederTest.kt`, `ExerciseRepositoryTest.kt`, `SyncMarksTest.kt`, `FakeExerciseRepository.kt`; create `app/schemas/.../7.json` (generated); the format note in `docs/specs/2026-12-28-cloud-sync-design.md`

Do:
- `perSide: Boolean` (`@ColumnInfo(defaultValue = "0")`) and `barGrams: Long? = null`, last in the entity. `MIGRATION_6_7`: two `ALTER TABLE ... ADD COLUMN`, `perSide` first; no table rebuild. Add it to `MIGRATIONS`.
- `DOCUMENT_FORMAT = 5`; both fields on own and built-in documents, `CloudItem.BuiltInExercise` included; `DocumentReader`'s condition; `Merge.write` for a built-in.
- `ExerciseRepository.setLoading(exerciseId, perSide: Boolean, barGrams: Long?)`: one write transaction through `markingChange`, one `UPDATE` of both columns. Refuses a missing exercise and a bar outside `BAR_GRAMS`.

Tests, first: R1, R2, R8, R9 without the rule, R10; a bar out of range, as text, null and absent.
Done when: checks pass, schemas 1 to 6 unchanged. Review: yes

## Task 3: Every reader gives the loading
Files: modify `domain/Workout.kt`, `PastWorkout.kt`, `PastDraft.kt`, `data/WorkoutRepository.kt`, `PastWorkoutRepository.kt`, `ResultRepository.kt` (whichever builds each type); `ExerciseUnitTest.kt`, `PastDraftTest.kt`

Do:
- `loading: Loading` on `WorkoutExercise`, `PastExercise` and `DraftExercise` (default there, for older drafts), read from the exercise's row; `isBarbell` is equipment `"barbell"`. One mapper on `ExerciseEntity`, used by all.
- `WorkoutDetail.unit`: the app's, from the settings already read there. The view model needs it to know which part holds the bar.

Tests, first: R13; each reader gives it for a built-in barbell lift, another built-in, an own and a deleted exercise; an open workout read again after `setLoading` and after a unit change.
Done when: checks pass. Review: no

## Task 4: The workout's boxes, without the screen
Files: modify `ui/workout/WorkoutViewModel.kt`, `WorkoutPages.kt`, `WorkoutUiState.kt`, `WorkoutScreenState.kt`; `WorkoutViewModelTest.kt` or a new `PerSideWorkoutTest.kt` beside it (see P158)

Do:
- `Screen.loadings: Map<String, Loading>`: this screen's choices, used over the saved ones and kept until it closes (decision 9, R5).
- `numbers(screen)` ends with `holdingBar`, so `log()`, the button and the boxes agree.
- `setPerSide(on)`: commits typed text, pins the shown weight in the draft if it would otherwise change, then writes through `queue`. `openBar()`, `changeBar(grams)`, `closeBar()`: the change moves the draft with `withBar`; closing writes, and only if it changed.
- `ShownExercise` carries `barGrams: Long?` (null: totals), whether the toggle is offered, and the bar for its button. `WorkoutUiState.bar` while the sheet is open.
- The hint: `heavierFrom` compares the raised weight; `goHeavier` takes the main box.

Tests, first: R4, R5, R7, R11, R12; toggle off after a raise keeps the raised weight; blank stays blank; set 2 after a log; the hint's step equals +; it is hidden after a raise.
Done when: checks pass. Review: yes, for what `log()` saves

## Task 5: The workout screen
Files: modify `ui/workout/WorkoutScreen.kt`, `ui/components/WeightText.kt`, `strings.xml`; create `ui/components/PerSide.kt` (toggle and bar button, `BarChoices`, the total line), `ui/workout/BarSheet.kt`, `PerSideTextTest.kt`

Do:
- Copy and layout as in the spec's Screens; `FlowRow` for the row. Box labels and values from `inBox`. "Total: …" stays for a mixed weight in total mode.
- `BarSheet` is an `AppSheet` around `BarChoices`; Done, swipe and back all close and save. The typed bar uses `NumberField`.
- The hint's per-side text.

Tests, first: the sum's text (bar, no bar, mixed, both shown units), the hint's text, the presets of each unit.
Done when: checks pass. Review: no

## Task 6: The set panel
Files: modify `ui/workout/WorkoutUiState.kt` (`Correction`, `SetChange`), `SetPanel.kt`, `WorkoutViewModel.kt`, `WorkoutScreen.kt`, `ui/past/PastWorkoutViewModel.kt`, `PastWorkoutScreen.kt`, `FillInViewModel.kt`, `FillInScreen.kt`; their tests

Do:
- `Correction.loading`; the screens pass the shown unit when they open a set, and `perSide` is fixed there (decision 10), so the mode can't flip while typing. `SetChange.PerSide(on, shown)` and `SetChange.Bar(grams, shown)` change the correction only.
- `SetPanel` uses the pieces of `PerSide.kt`, with `BarChoices` opening in place.

Tests, first: R6 for each use (open workout, warm-up, past set, missed set, draft tile, draft add), and that none of them calls `setLoading`.
Done when: checks pass. Review: no

## Task 7: Docs, checks and the walk
Files: modify `docs/design/APP_FLOW.md`, this plan, `tracker/`

Do:
- `APP_FLOW.md`: per side and the bar beside "Mixed weights" (which says a box holds both sides), the stepping lines, the hint, the Exercise row of the data model.
- All four checks and `assembleRelease`.
- The rule on Firebase's local emulator: 5 over 4 allowed, 4 over 5 refused (R9).
- `Workout_Test`: copy its version 6 database first, install, check the row counts, then trial steps 1 to 8. Happy path only; list the failure cases as covered by unit tests, not tried on a device.
- Write the Try-it notes and what wasn't checked in the block above.

Done when: checks pass and the branch is ready to try. Review: no

## Where each risk is caught
R3: task 1. R1, R2, R8, R9, R10: task 2 (R9's rule: 7). R13: task 3. R4, R5, R7, R11, R12: task 4 (R7 again in 6). R6: task 6. R1 again on the emulator: task 7.

## Breaks made
- R3 (task 1): a per-side weight rebuilt from the typed side every time fails `WeightTest`. Undone.
- R1, R2 (task 2): bar filled with 0, open workouts deleted in the migration, second statement's error caught: `MigrationTest` fails. Undone.
- R8 (task 2): each field left out of writing, reading and the built-in's merge: the data tests fail. Undone.
- R9 (task 2): either field required; format 4 sent: parser and cloud tests fail. Undone.
- R10 (task 2): mark dropped; a share correction wiping the loading: `SyncMarksTest`, `ExerciseSeederTest` fail. Undone.

- R13 (task 3): the draft's loading marked as required: `PastDraftTest` fails. Undone.
- R4 (task 4): raised only for display: `PerSideWorkoutTest` fails. Undone.
- R5 (task 4): the bar taken from the last read: fails. Undone.
- R7 (task 4): text read by the mode at commit: fails. Undone.
- R11 (task 4): written outside the queue; the screen's choice dropped on a failed save: fails. Undone.
- R12 (task 4): the share check dropped: fails. Undone.
- R6 (task 6): decision 10 dropped: the panel tests fail. Undone.
