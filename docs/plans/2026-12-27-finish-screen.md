## >>> WHERE WE LEFT OFF (2026-12-27) <<<
Branch: feat/finish-screen
State: all tasks done, checks green. NEXT: user trial.

Try it on your phone: `ANDROID_SERIAL=<phone> ./gradlew installRelease` (install over, never uninstall), then the spec's trial checklist:
1. Finish with everything logged: total shows, today's square warms up. Tap **Done** twice quickly: Home, no workout behind it.
2. Same playlist again, a heavier set on one exercise and a rep fewer on another: both show under "Since last ...", with the right total difference.
3. Finish early with sets left, then back swipe: Home.
4. Log a set and discard: Home, no Finish screen.
5. Playlists: last total and squares. A playlist page: usual or best and recent workouts. Drag an exercise.
6. "Remove animations" on, finish a workout: the square is filled at once.

Not checked on the emulator: the warm-up animation by eye, step 1 with everything logged and the double tap, steps 3, 4 and 6, TalkBack.

# Finish screen plan
Spec: [finish screen design](../specs/2026-12-27-finish-screen-design.md). Execution: main session, 6 tasks in order. Read the spec first: copy, limits and rules are there and not repeated here.

Every task is one commit, and all four checks in `CLAUDE.md` must pass. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`, unless they say otherwise.

**Rules for every task**
- No schema change (`app/schemas/` stays untouched) and no new library. If either seems needed, stop and ask.
- This feature only reads. The one write path, `WorkoutRepository.finish`, keeps its behavior.
- One `uiState: StateFlow` per ViewModel, no events: a result is a field the screen acts on.
- Text in `strings.xml`, counts as plurals. Orange only for volume. Dates use `Locale.ENGLISH`, as in `WorkoutDialogs.kt`.
- Emulator checks: happy path only. A real phone may be on adb, so set `ANDROID_SERIAL` to the emulator first.

## Task 1: Rules
Files:
- Create: `domain/MonthGrid.kt`, `domain/WorkoutResult.kt`, `domain/RecentWorkouts.kt`, with a test for each
- Modify: `domain/HeatLevel.kt`

Do:
- `HeatLevel.kt`: `percentOfUsual(volumeGrams, usualGrams): Long`, taken out of `rateWorkout` so the color and the text share it, and a shared function for the usual of a list of volumes (null under 3).
- `MonthGrid.kt`: `monthGrid(month: YearMonth, today: LocalDate, workouts: List<DayWorkout>)` gives the number of blank squares before day 1 (weeks start on Sunday) and one `DaySquare` per day: date, highest level or null, its workouts, and past, today or future. `DayWorkout`: workout id, date, playlist name, volume, level.
- `WorkoutResult.kt`: `ResultLine` (sealed: `NewBest`, `NeedsMore(finished)`, `NextTime`, `MatchesBest`, `AboveUsual(percent)`, `BelowUsual(percent)`, `SameAsUsual`) and `resultLine(volumeGrams, rating, earlierVolumes)`. `ExerciseChange` (sealed: `Weight(grams)`, `Reps(count)`), and `exerciseChange(today, lastTime)`, null when equal or missing on one side. The total's difference in whole kg, from the two rounded totals.
- `RecentWorkouts.kt`: `PlaylistRecord` (usual, best, count, recent workouts oldest first) and the rule for "today", weekday or date.

Tests, first:
- Months: 1st on a Sunday, 1st on a Saturday with 31 days (six weeks), February in a leap year; two workouts on one day; workout on the last day.
- Lines: every row of "Color levels" in `APP_FLOW.md`, and that line and level agree; 1st, 2nd and 3rd workout; equal to the best; volume 0 with usual 0 doesn't crash.
- Changes: heavier with fewer reps shows weight only; same weight with an extra set shows reps; drops; one-sided exercise; totals that differ by grams but show the same kg.
- Dates: today, 6 days ago, 7 days ago.

Done when: the existing `HeatLevelTest` passes unchanged.
Review: no

## Task 2: Reading results
Files:
- Create: `data/ResultRepository.kt`, `ResultRepositoryTest.kt`, `FakeResultRepository.kt` (test)
- Modify: `data/db/WorkoutDao.kt`, `di/AppModule.kt`

Do:
- `ResultRepository`, kept apart from `WorkoutRepository`, which is already long (P21):
  - `suspend fun result(workoutId): FinishedWorkout?`: name, date, volume, rating, earlier volumes, the previous workout's volume, and each exercise of today's list with its sets both times. Null if missing or unfinished. One read transaction.
  - `fun month(month: YearMonth): Flow<List<DayWorkout>>`: finished workouts only, deleted playlists included.
  - `val records: Flow<Map<String, PlaylistRecord>>`, by playlist id.
- "Earlier" and "previous" mean finished workouts of the same playlist other than this one, newest start first.
- `records` reads workout rows only, never sets.

Tests, against the database: this workout isn't in its own earlier volumes or previous; another playlist's workouts are ignored, even with the same exercise; an open workout is never counted; month edges (1st and last day in, neighbors out); a swapped-in exercise; `records` updates after a finish; a playlist with none is absent.
Done when: tests pass, `AppModuleTest` passes and `git status` shows no schema change.
Review: no (reads only)

## Task 3: The Finish screen
Files:
- Create: `ui/finish/FinishViewModel.kt`, `ui/finish/FinishScreen.kt`, `ui/components/MonthHeatmap.kt`, `FinishViewModelTest.kt`
- Modify: `ui/workout/VolumeHeader.kt` (move `heatColor` to `ui/theme/Color.kt`), `di/AppModule.kt`, `res/values/strings.xml`

Do:
- `FinishViewModel(workoutId, results, playlists, now, zone)`. State: loading, failed, gone (the screen closes), or the page: heading, total, line, month, the square's level before and after, changes, next playlist name or null.
- "Before" is the highest level of the day's other workouts; the square animates only if this workout's is higher.
- `MonthHeatmap` takes the grid, the day to outline and an optional "warm up from" level. No knowledge of the Finish screen, as F06 reuses it. Sizes from the mockup: 7 columns, 6 dp gaps, 40 dp high, 10 dp corners, 2.5 dp white outline, 1.5 dp grey ones.
- The animation runs once (`rememberSaveable`) and is skipped when `ValueAnimator.areAnimatorsEnabled()` is false, as in `SplashHost.kt`.
- Content scrolls; the next line and **Done** stay at the bottom.

Tests: page from a full result; first time (no "Since last"); second workout on the same day, lower and higher; empty rotation; failed read; missing workout; an old workout uses its own month.
Done when: tests pass. Nothing opens the screen yet.
Review: no

## Task 4: Opening it
Files:
- Create: `ui/navigation/FinishKey.kt`
- Modify: `ui/navigation/Navigator.kt`, `ui/AppShell.kt`, `ui/workout/WorkoutViewModel.kt`, `ui/workout/WorkoutScreen.kt`, `NavigatorTest.kt`, `WorkoutViewModelTest.kt`

Do:
- `WorkoutUiState` gets `showResult`: true with `close` when `finish` answered `Finished`; false for a discard, `Discarded` or leaving.
- While a finish or discard is on its way, the workout disappearing (`gone`) must not close the screen; it waits for the answer. If it is gone with nothing on its way, it closes to Home as now.
- `Navigator.showResult(workoutId)`: removes workouts from every stack, then shows `FinishKey` alone over Home. Does nothing if a `FinishKey` is already on top. `WorkoutScreen` gets `onFinished` beside `onClose`.
- `FinishKey` entry: no tab bar, `slideOutOnBack`, `SwipeBackLikeButton`; **Done** uses `goBackFrom(key)`.

Tests, first: gone before the answer, and answer before gone, both show the result once; discard and "nothing logged" go Home; a failed finish stays with its message; "Finish it" on an old workout shows the result. Navigator: started from Home, from the Playlists tab and from a playlist page; asked twice; Done twice stays on Home; the Playlists tab keeps its open page.
Done when: on `Workout_Test`, finishing opens the screen and **Done** returns to Home.
Review: no

## Task 5: Playlists tab and page
Files:
- Create: `ui/components/HeatSquares.kt`
- Modify: `ui/playlists/PlaylistsViewModel.kt`, `PlaylistsScreen.kt`, `PlaylistViewModel.kt`, `PlaylistScreen.kt`, `di/AppModule.kt`, `strings.xml`, `PlaylistsViewModelTest.kt`, `PlaylistViewModelTest.kt`

Do:
- Both view models combine in `ResultRepository.records`. A playlist's own content must not wait for it or fail with it: start from empty, and treat a failed read as empty.
- Tab rows: up to six 22 dp squares with one spoken label. Page: usual and best line, then five columns with 52 dp squares, total and date; fewer than five fill from the left at the same width.
- On the page they go inside the existing header item (`HEADER_KEY`), so the reorder keys don't change.

Tests: rows with none, one and more than six; not in the rotation with a last total; page with 0, 2, 3 and more than 5 workouts; records failing leaves the playlist usable. The existing reorder tests stay as they are.
Done when: on `Workout_Test`, both show the workout finished in task 4, and dragging an exercise still works.
Review: no

## Task 6: Rules document and full check
Files:
- Modify: `docs/design/APP_FLOW.md` (Finish, Playlists, Playlist detail), this plan's top block, `tracker/Features.md`, `tracker/Progress.md`

Do: bring `APP_FLOW.md` in line with the spec in short form, with a link. Run all four checks. Walk the happy path on `Workout_Test`: finish a workout, read the screen, Done, Playlists tab, playlist page. Write the Try-it notes in the top block, with what was not checked.
Done when: checks are green and the notes list the spec's trial steps for the user's phone.
Review: no
