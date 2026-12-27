## >>> WHERE WE LEFT OFF (2026-12-27) <<<
Branch: `feat/workout-detail`, stacked on `feat/settings` (F09, draft PR #13). Local, not pushed.
State: all tasks done, checks green, 743 tests. Tasks 1 to 3 reviewed; 4 to 6 not yet. `PastWorkoutViewModel` also takes `Today`, for the page's date.
Checked on `Workout_Test`: trial steps 1 to 7 (2 and 3 in lbs), a correction in a running workout, a deletion (Home, History, Lifts, playlist, rotation), and R12 in August 2026, current and earlier, at 411 dp, and at 360 dp as an earlier month.
Not checked on a screen: failed save or load, TalkBack, back swipe, turning the phone, app killed, a deleted playlist's workout, the body weight message, a caption with a year, a real phone.
NEXT: final review of the branch, then the user's trial.

# Workout detail plan
Spec: [workout detail design](../specs/2026-12-27-workout-detail-design.md). Execution: main session, 6 tasks in order. Read the spec first: copy, rules, decision and risk numbers (R1 to R13) are there and not repeated here.

Every task is one commit, and all four checks in `CLAUDE.md` must pass. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`, unless they say otherwise.

**Rules for every task**
- `app/schemas/` stays untouched, and no new library. If either seems needed, stop: the feature is parked.
- `RoomWorkoutRepository`'s methods for the live workout keep their behavior, and their tests stay as they are (R8). The one removal is `lastFinished`, in task 5.
- Weights follow F09: grams in data, a `WeightUnit` with every action on a weight, text in `strings.xml`, kg strings with an lb twin picked only in `WeightText.kt`.
- Reread `AppShell.kt` before editing: the user tunes its animations.
- Never read `local.properties`, `google-services.json`, keystores or `~/.gradle/gradle.properties`.
- Emulator: `Workout_Test` only, happy path only, with made-up workouts. A real phone with real data may be on adb. **`ANDROID_SERIAL=<emulator serial>` goes on the same line as every `adb` and `./gradlew installDebug` command**; an earlier `export` doesn't last between calls. Never `installRelease`.

## Task 1: Reading a finished workout, and one order for all
Files: create `domain/PastWorkout.kt`, `data/PastWorkoutRepository.kt`, `PastWorkoutRepositoryTest.kt`, `FakePastWorkoutRepository.kt`; modify `data/db/WorkoutDao.kt`, `data/WorkoutRepository.kt` (shared helpers only), `di/AppModule.kt`, `AppModuleTest.kt`, `ResultRepositoryTest.kt`

Do:
- One order (decision 1): every query that sorts by `startedAt` also sorts by `id` in the same direction. In `recentLiftSets` that turns the id around, to match `liftTrend`. Remove P56 from `tracker/Polish.md` and add it to `Polish-done.md`.
- `PastWorkout(workout: DayWorkout, exercises: List<PastExercise>)`. `PastExercise(exerciseId, name, sharePercent: Int?, plan: Plan, sets: List<WorkoutSet>, basis: SetBasis?)`. `SetBasis(bodyWeightGrams, sharePercent)` is what a missed set would count (decision 4); null when it can't be counted.
- `setBasis(...)` is a pure function in `PastWorkout.kt`. Live sets store the body weight even at share 0 and 0 when none was known, so "has one" means above 0. A share of 0 needs no body weight.
- `PastWorkoutRepository.workout(id): Flow<PastWorkout?>`: null for a missing or unfinished workout. Same shape as `RoomWorkoutRepository.workout`: tables watched, read in one transaction, distinct. A deleted playlist's name still comes from its row.
- Share `toWorkoutSet` and `requireSetValues` between the two repositories instead of copying them.

Tests, first: equal starts give the same latest workout in history, records, lifts and last-time sets. `setBasis`, each case of decision 4, and none known (R6). The flow: list order, an exercise without sets, a deleted and a renamed playlist, null for unfinished and missing, follows a change.

Done when: checks pass, `app/schemas/` unchanged. Review: no

## Task 2: Fixing and deleting
Files: modify `data/PastWorkoutRepository.kt`, `data/db/WorkoutDao.kt`, `data/WorkoutRepository.kt` (share the volume sum), `PastWorkoutRepositoryTest.kt`, `FakePastWorkoutRepository.kt`

Do, each in one write transaction that first checks the workout is finished:
- `correctSet(setId, weightGrams, reps)`: throws if the set is gone or its workout unfinished. Equal numbers: return without writing (R10). Otherwise update those two columns only.
- `addSet(workoutId, exerciseId, setNumber, weightGrams, reps): Boolean`: false, saving nothing, unless `setNumber` is the next one, as in `logSet`, so a double tap saves one. The exercise must be in the workout's list and have a basis. `sequence` is the workout's highest plus 1, `loggedAt` the workout's `finishedAt` (decision 5).
- `removeSet(setId): Boolean`: false, changing nothing, for the workout's only set (R7). After the delete, move later sets of that exercise down one at a time, lowest first: SQLite checks the unique index row by row (R5). `sequence` keeps its gap.
- `delete(workoutId)`: a finished one only; a missing one is no error; an unfinished one throws. The sets and list go by cascade. No rotation call.
- After the first three: sum the sets, `rateWorkout` against a new query `volumesBefore(playlistId, startedAt, id)` (finished, same playlist, before by decision 1, newest first), and save with a new update of `volumeGrams`, `usualGrams` and `level` only, `WHERE finishedAt IS NOT NULL`. Not `@Update` of the whole row (R2).

Tests, first:
- R3: fix the middle of five with a heavier later one, another playlist's and an unfinished one around it; equal starts; more than eight before; fewer than three before, also after a delete. A fix up to new best, and down from it.
- R2: snapshot all rows of every table; after each of the four calls only the expected ones differ, with an unfinished workout of the same playlist present. `finishedAt`, `startedAt`, `date`, marker and settings are equal.
- R1: with the fixture's `fail("UPDATE OF volumeGrams ON workout")`, each fix throws and leaves every row as it was.
- R5, R6, R7, R8, R10 as in the spec; limits refused.
- R4, through the real repositories after a fix and after a delete: month, history, records, lifts, the unfinished workout's last-time sets and earlier volumes, and `result` of a workout finished afterwards. A later workout keeps its level and usual while records use the new volume.

Done when: checks pass, `app/schemas/` unchanged. Review: yes (changes saved workouts)

## Task 3: The page's logic and a shared set panel
Files: create `ui/past/PastWorkoutViewModel.kt`, `PastWorkoutViewModelTest.kt`; modify `ui/workout/SetPanel.kt`, `WorkoutUiState.kt` (`Correction`), `WorkoutViewModel.kt`, `WorkoutScreen.kt`, `di/AppModule.kt`, `AppModuleTest.kt`

Do:
- No fourth weight box. `SetPanel` takes a `Correction` and plain callbacks instead of `WorkoutViewModel`, plus an optional `onRemove` that shows **Remove set**. It keeps its `key(unit)`. The live screen passes no `onRemove` and looks as before.
- Move the edits of a correction (`lighter`, `heavier`, `fewerReps`, `moreReps`, `typed`) from `WorkoutViewModel` to functions on `Correction`, used by both view models. `Correction.setId` becomes nullable: null is a set not saved yet.
- `PastWorkoutViewModel(workoutId, past, queue)`: one `uiState` (loading, failed, or the page with panel, question and failed save, and `goBack`). `openSet`, `addSet(exerciseId)`, the panel's edits, `save`, `closePanel`, `askRemove`, `remove`, `askDelete`, `delete`, `closeQuestion`, `retry`, `wentBack`.
- Every write goes through `WorkoutQueue`, one at a time. While one runs, further saves, removes and deletes are ignored.
- A missed set starts from decision 7, with that weight as `loggedWeightGrams`.
- Remove asks about the set, or about the workout when it is the only one. If the repository answers false, ask about the workout.
- `goBack` when the read gives null after loading, once, as in `PlaylistViewModel`.

Tests, first: R9 in both units, for a correction and a missed set: open, focus and save keeps the grams. Type and save; blank weight with and without body weight; add with sets, with none, and with a plan. Double save writes once. Failures: panel stays open, page message, retry works. The only set; a refused removal (R7). Deleted by this page or elsewhere: `goBack` once (R11). A read that fails, then works. The live view model's correction tests pass unchanged.

Done when: checks pass. Review: yes (decides what is saved to a finished workout)

## Task 4: The page, opened from History
Files: create `ui/past/PastWorkoutScreen.kt`, `ui/navigation/PastWorkoutKey.kt`, `ui/components/UsualText.kt`; modify `ui/AppShell.kt`, `ui/history/HistoryScreen.kt`, `ui/history/WorkoutRows.kt`, `ui/home/DayDetails.kt`, `ui/playlists/PlaylistScreen.kt`, `NavigatorTest.kt`, `strings.xml`

Do:
- The page as the spec describes, header like `SettingsScreen`, set text with `setText`, dialogs with `Question` (`StackedChoices.kt`) and `Confirmation`, moved out of `PlaylistScreen` to `ui/components/`. Destructive color for **Remove set**, as in `ExercisePanel`. Orange only in the heat square.
- `UsualText.kt`: the one mapping from a comparison to "5% above your usual" and its siblings, used by this page, `DayDetails` and the spoken half of `WorkoutRows`. That settles P53; move it to `Polish-done.md`.
- `PastWorkoutKey(workoutId)` as a `PushedPage` with `slideOutOnBack`; open with `navigateFrom(HistoryKey, …)`, close with `goBackFrom(key)`.
- History's rows become buttons. Their `clearAndSetSemantics` must not swallow the click: put `clickable` outside it.
- The History list keeps its filter and scroll position on return.

Tests: navigator: tapping twice opens one page, asked twice to go back leaves History showing (R11). No Compose UI tests: they would need a new library.

Done when: checks pass, and on `Workout_Test` a workout opened from History can be corrected, get a set, lose it, and be deleted. Review: no

## Task 5: Earlier months, and opening from Home
Files: create `res/drawable/ic_earlier.xml`, `res/drawable/ic_later.xml`; modify `data/ResultRepository.kt`, `data/WorkoutRepository.kt`, `data/db/WorkoutDao.kt`, `domain/Workout.kt`, `ui/home/HomeSource.kt`, `HomeViewModel.kt`, `HomeScreen.kt`, `DayDetails.kt`, `ui/components/Dates.kt`, `ui/AppShell.kt`, `di/AppModule.kt`, `strings.xml`, and the tests and fakes that name `lastFinished`

Do:
- `ResultRepository.firstDate: Flow<LocalDate?>`, the earliest date of a finished workout. `HomeCardData.everFinished` becomes `firstDate`, and `lastFinished` with `FinishedSummary` goes. That settles P43; move it to `Polish-done.md`.
- `HomeSource` keeps reading this month only, since the splash waits for it and it outlives the page. The month and day being looked at live in `HomeViewModel`, which reads another month itself from `ResultRepository`.
- A choice of month or day made on another date is ignored, so a new day returns to today.
- ‹ and › step from the month asked for, not the one shown, so two quick taps go two months; the shown month's total, grid and lines always belong together (R13).
- `MonthPage` gets its month, the selected day, and whether each arrow works. The default day: today, or in an earlier month its last day with a workout, else its last day. Opening a workout pins its day, so a fix or delete doesn't move the selection.
- Leaving (decision 13): the screen tells the view model from `onDispose`; it resets unless a workout was just opened from here.
- The arrows sit at the end of the caption line under the gear, drawn 48 dp tall without adding height, with the layout trick of `CardLink`. They aren't part of the total's merged heading.
- Each finished line in `DayDetails` is a button, at least 44 dp, opening with `navigateFrom(HomeKey, …)`.

Tests, first: back and forward, both limits, no workouts, the year in the caption's choice of format; two quick taps with slow reads (R13); the default day with and without workouts; leaving resets, opening a workout doesn't, and the leave after that does; a new day resets; a failed earlier month, then retry; a fix changes an earlier month; deleting the month's only workout keeps the month shown; deleting the last workout with no playlists brings the offer back; an unfinished workout never counts in `firstDate`. Existing Home tests keep their expectations.

Done when: checks pass. Review: no

## Task 6: Docs, checks and the walk
Files: modify `docs/design/APP_FLOW.md`, this plan

Do:
- `APP_FLOW.md`: the screen map (Workout detail, from Home and History), a short section linking the spec, months under Home, what a saved "New best" means and the order of equal starts under "Heatmap color", and "Still to design" removed.
- Run all four checks.
- Walk trial steps 1 to 7 on `Workout_Test`, in lbs for steps 2 and 3, then back to kg.
- R12: move the emulator's date to August 2026 (six weeks; see `CLAUDE.md` Gotchas), finish a made-up workout there, and check **Start workout** is fully above the tab bar with the gear and arrows. Turn auto time back on, go back to August with ‹, and check again. Check too that "kg lifted in August" and the arrows fit on one line at 360 dp, and restore the size.
- Delete the made-up workouts. Update the top block with what was and wasn't checked.

Done when: checks pass and the branch is ready to try. Review: no

## Where each risk is caught
- R1 half saved, R2 something else touched, R3 later workouts, R5 set numbers, R8 live guarantees, R10 unchanged save: task 2 and its review.
- R4 old numbers on a screen: task 2, trial steps 2, 5 and 7.
- R6 body weight: tasks 1 and 2.
- R7 no sets: tasks 2 and 3, trial step 4.
- R9 exact grams: task 3 and its review.
- R11 a page on a deleted workout: tasks 3 and 4.
- R12 six weeks: task 6, on the emulator.
- R13 quick taps: task 5.
