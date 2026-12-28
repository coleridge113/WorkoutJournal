## >>> WHERE WE LEFT OFF (2026-12-28) <<<
Branch: `feat/weekly-sets`, stacked on `feat/lift-page` (F16, not merged). Not pushed.
State: all tasks done, checks green (1294 tests, `assembleRelease` passes). Auto-decisions still not approved by the user. NEXT: user trial.
Try it: History → Muscles, trial checklist in the spec.
Walked on `Workout_Test` (date 28 Dec): trial 1 to 5. Week of 27 Dec and last week match Workout detail; 27 Dec (a Sunday) counts as this week. Trial 6: the Workouts scroll position survives a visit to Lifts.
Not checked: scrolling the Muscles list (four rows fit the screen), the Saturday to Sunday move with the app open, nothing in eight weeks, loading and failure, TalkBack, a real phone.
The walk added an "Arms" workout on 28 Dec (two Pull-up sets) to the emulator; "Big" is next.

# Weekly sets plan
Spec: [weekly sets design](../specs/2026-12-28-weekly-sets-design.md). Execution: main session, 4 tasks in order. Read the spec first: wording, sizes, colors and risks (R1 to R6) are there and not repeated here.

Every task is one commit with all four checks in `CLAUDE.md` passing. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`.

**Rules for every task**
- Read only: no schema, cloud or `firestore.rules` change, no new library. If one seems needed, stop and park.
- `Workout_Test` only, with `ANDROID_SERIAL=<emulator serial>` on the same line as each `adb` or `installDebug`. Never clear the app's data, uninstall or sign out.
- Stage files by name. `.DS_Store`, `design-export/` and `docs/design/*.zip` are the user's.

## Task 1: Weeks and counts
Files: create `domain/WeeklySets.kt`, `WeeklySetsTest.kt`; modify `domain/LiftChart.kt`

Do, plain Kotlin:
- `weekStart(date): LocalDate`, the Sunday on or before it. `LiftChart.kt`'s private `week` uses it instead of its own rule.
- `const val WEEKS_SHOWN = 8` and `firstDayShown(today): LocalDate`, the Sunday seven weeks before this week's.
- `MuscleDay(muscle: String, date: LocalDate, sets: Int)`: what the database counts. `MuscleSets(days: List<MuscleDay>, muscles: List<String>)`, `muscles` being all of the exercise list's.
- `WeeklySets(rows: List<MuscleWeeks>, without: List<String>)`, `MuscleWeeks(muscle: String, sets: List<Int>)` with eight counts, oldest first, and `thisWeek`, `lastWeek`.
- `weeklySets(read: MuscleSets, today: LocalDate): WeeklySets`: ignores days outside the eight weeks, in either direction; order of rows and of `without` from the spec.
- `barHeights(sets: List<Int>, most: Int): List<Float>`, 0 to 1, all 0 when `most` is 0. `WeeklySets.most` is the highest single count.

Tests, first: R1 (Saturday and Sunday side by side, today a Sunday and a Saturday, across 1 January, the first day shown and the day before it, a day next week), R4; several days of a week add up; a week without sets is 0; order and ties; a muscle with only older sets is in `without`; a muscle with sets but missing from `muscles` (its exercises are hidden) still has its row. `LiftChartTest` stays green unchanged.
Done when: checks pass. Review: no

## Task 2: Reading the counts
Files: modify `data/db/WorkoutDao.kt`, `data/db/ExerciseDao.kt`, `data/ResultRepository.kt`, `FakeResultRepository.kt`, `ResultRepositoryTest.kt`, `WarmUpsDontCountTest.kt`

Do:
- `WorkoutDao.muscleDays(first: LocalDate): Flow<List<MuscleDay>>`: `COUNT(*)` of working sets of finished workouts dated `first` or later, grouped by `exercise.muscle` and `workout.date`. Joins as in `liftSets`; no join on `playlist`.
- `ExerciseDao.muscles(): Flow<List<String>>`: distinct, not hidden.
- `ResultRepository.muscleSets(first: LocalDate): Flow<MuscleSets>`, the two combined, `distinctUntilChanged`.
- The fake gets a flow, a failing switch and the list of dates asked for, like `month`.

Tests, first: R2; two exercises of one muscle add up, two muscles stay apart; two workouts on one day add up; a deleted playlist's workout and a hidden exercise count; `first` itself is in, the day before is out; a correction to a warm-up and a deleted workout each give new counts; `muscles` leaves out one whose only exercise is hidden. Add the counts to `Figures` in `WarmUpsDontCountTest`. The fixture's `exercise()` is always "lats": insert an `ExerciseEntity` for other muscles.
Done when: checks pass. Review: no

## Task 3: The Muscles view
Files: create `ui/history/MuscleRows.kt`; modify `ui/history/HistoryViewModel.kt`, `ui/history/HistoryScreen.kt`, `strings.xml`, `HistoryViewModelTest.kt`

Do:
- `HistoryView.MUSCLES`, last in the enum. `Page` gets `weekly: WeeklySets`. `muscleList = LazyListState()` beside `liftList`.
- `read()` also collects `muscleSets(firstDayShown(date))`, asked again only when that first day changes: `today.date.map(::firstDayShown).distinctUntilChanged().flatMapLatest { … }`. `page()` works out `weeklySets(read, today)` from the raw days, so old counts can never sit under the wrong week while the new read is on its way.
- `Muscles(page, list, padding)` in the pattern of `Lifts`: heading as the first item, rows keyed by muscle, the closing line as the last item.
- `MuscleRow` in the pattern of `LiftRow`: same text styles, spacing and divider, no click, `clearAndSetSemantics` with the spec's sentence. Bars in a `Canvas`.
- `muscleLabel` (`ui/playlists/PickerScreen.kt`) for the names in rows; lower case in the closing line.
- Plurals for "9 sets" and "9 sets this week"; plain strings for the rest.

Tests, first: R3; loading until the counts are there; a failed read and a retry; the page carries the counts; switching views and filtering leaves them alone. The test helper `finished()` must emit counts too, or every test stays on Loading.
Done when: checks pass, and on `Workout_Test` the view opens and looks at home beside Lifts. Review: no

## Task 4: Docs, checks and the walk
Files: modify `docs/design/APP_FLOW.md`, this plan, `tracker/`

Do:
- `APP_FLOW.md`: the switch has three views, a **Muscles** line under History linking the spec, and "Muscles" in the list of figures a warm-up doesn't count in (Volume).
- All four checks and `assembleRelease`.
- `Workout_Test`, happy path: trial steps 1 to 6. The emulator holds "Arms" workouts from 1 to 27 December: compare two weeks with Workout detail, and check that 27 December (a Sunday) counts as this week when the emulator's date is 27 December to 2 January. In step 5 put the set back.
- Write the Try-it notes and what wasn't checked in the block above.

Done when: checks pass and the branch is ready to try. Review: no

## Where each risk is caught
R1, R4: task 1. R2: task 2. R3: task 3. R5: tasks 2 and 3, and the walk. R6: task 4 on the emulator.
