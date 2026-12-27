## >>> WHERE WE LEFT OFF (2026-12-27) <<<
Branch: `feat/home-heatmap`, local only. State: all tasks done, checks green (520 tests).
Try it: the spec's trial checklist, on the phone.
Checked on `Workout_Test`: Home filled on opening, tapping a past, today and a future day, Change, Start, leave, Resume, finish, two workouts on a day, a six-week January.
Not checked: the first-playlist offer on the new Home (with or without past workouts), the load-failure message, passing midnight with the app open, TalkBack, a real phone.
Task 1 also reads `usualGrams` in `finishedOf`, the third query that builds `DayWorkout`.
Polish landed as: `domain/Today.kt` (`date`, refreshed in `MainActivity.onStart`), `ui/components/Dates.kt` and `Messages.kt`, `NameForm.typed`, `PushedPage` in `AppShell.kt`.
NEXT: user trial.

# Home and heatmap plan
Spec: [home and heatmap design](../specs/2026-12-27-home-heatmap-design.md). Execution: main session, 6 tasks in order. Read the spec first: copy, limits and rules are there and not repeated here.

Every task is one commit, and all four checks in `CLAUDE.md` must pass. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`, unless they say otherwise.

**Rules for every task**
- No schema change (`app/schemas/` stays untouched) and no new library. If either seems needed, stop and ask.
- This feature only reads. Starting a workout and creating playlists keep their behavior.
- One `uiState: StateFlow` per ViewModel, no events.
- Text in `strings.xml`. Orange only for volume. Dates in English.
- Emulator checks: happy path only. A real phone may be on adb, so set `ANDROID_SERIAL` to the emulator first.

## Before task 1: what the Polish tickets left
This plan was written while they were being done. Read what landed, and use its names over the ones here.

| Ticket | This plan needs | If it isn't there |
|---|---|---|
| P41 | One injected source of today: a flow of `LocalDate` that updates when the app comes back to the front, and that tests can move | Extend that source. Never add a second one, or a `LocalDate.now()` |
| P32 | Playlist records read only by the Playlists tab | Task 5 takes Home off `PlaylistsViewModel`, which fixes Home's half |
| P37 | The name-form handlers, shared | Task 3 builds on them. Without P37, task 3 extracts them for `PlaylistsViewModel` only |
| P24, P36 | `SaveFailed` in a shared components file | Import it from where it is |
| P25 | Shared English date formatters | Add "Mon 21 Dec" and the month's full name to the shared set, or make the set |
| P38 | `AppShell` tidied | Reread `AppShell.kt` before editing it, in any case: the user tunes its animations |

## Task 1: Rules, and the usual with each workout
Files:
- Create: `domain/DayLine.kt`, `DayLineTest.kt`
- Modify: `domain/MonthGrid.kt`, `domain/WorkoutResult.kt`, `data/db/WorkoutDao.kt`, `MonthGridTest.kt`, `ResultRepositoryTest.kt`

Do:
- `DayWorkout` gets `usualGrams: Long? = null`, last, so existing callers and tests stay as they are. Add `workout.usualGrams` to both queries that build it: `finishedBetween` and `finishedByPlaylist`. The column already exists.
- `WorkoutResult.kt`: take the percent part of `resultLine` out as `compareWithUsual(volumeGrams, usualGrams): ResultLine` (above, below or same), used by both screens.
- `DayLine` (sealed): `Done(workout, comparison: ResultLine?, newBest: Boolean)`, `Rest`, `TodayEmpty`, `TodayUnfinished`, `Ahead`. `dayLines(day: DaySquare, openWorkoutDate: LocalDate?): List<DayLine>`, one per finished workout, otherwise exactly one.
- `MonthGrid`: `totalGrams` (rounded to kg only when shown) and `weeks`.

Tests, first:
- Every row of the spec's day table. Two workouts in the order given. A finished and an unfinished one today: only the finished. An unfinished one from yesterday: yesterday is a rest day, today is empty.
- Above, below, same, no usual, new best, new best at 0%, usual of 0. The percent agrees with the color for "Color levels" in `APP_FLOW.md`.
- Total: none is 0, two on one day, first and last day. Weeks: 5 for December 2026, 6 for January 2027.
- Database: `month` gives the saved usual, and null for one of the first three workouts. The existing month-edge and open-workout tests stay.

Done when: `WorkoutResultTest`, `FinishViewModelTest` and `RecentWorkoutsTest` pass unchanged.
Review: no

## Task 2: Home's data, and a splash that waits for it
Files:
- Create: `ui/home/HomeSource.kt`, `HomeSourceTest.kt`
- Modify: `ui/LaunchViewModel.kt`, `di/AppModule.kt`, `FakeResultRepository.kt`, `LaunchViewModelTest.kt`, `AppModuleTest.kt` if needed

Why a shared source: Home's ViewModel doesn't exist until the splash is done (`SplashHost` builds nothing before that), so if it did its own reading, Home would show empty first. Rejected: building Home under the splash, because the back stack needs the unfinished workout's id first, and it can't be tested in a ViewModel.

Do:
- `HomeSource`, a Koin `single` in the app's own scope: `data: StateFlow<HomeData>` and `retry()`. Shared with `SharingStarted.Lazily`, so it stays current and nothing is read until launch asks.
- `HomeData` has two parts, each loading, failed or loaded, neither waiting for the other:
  - Month: today and that month's workouts, always from the same emission: `flatMapLatest` from today to `results.month(...)`. Never `combine` a new today with the old month's workouts.
  - Card: playlists, rotation, the unfinished workout, and whether any workout was ever finished (`WorkoutRepository.lastFinished`).
  - `settled`: neither part is loading.
- Catch failures inside each part, so a failed month reads again on a new day. Today an uncaught failure in the card's flows crashes the app. `retry()` re-reads both parts, and the old answer stays until the new one arrives.
- `LaunchViewModel(workouts, home)`: both reads start together. An unfinished workout opens at once, without waiting for Home. Otherwise it is ready when Home's data has settled. The 3 seconds cover everything (`LIMIT_MILLIS`), not each read.

Tests, first:
- Source: month and card arrive in either order; each fails alone; retry recovers; a finish changes the month; today moves within the month and into the next, never with the wrong month's workouts; a new day after a failure.
- Launch: waits for both parts; one or both failed still opens Home at once; Home's data hangs, so ready at 3 seconds and not before; unfinished workout with Home hanging opens straight away. The existing tests stay, with Home settled where they expect Home.

Done when: tests pass. Home itself looks the same.
Review: no

## Task 3: Creating playlists, apart from the Playlists tab
Files:
- Create: `ui/playlists/NewPlaylist.kt`
- Modify: `ui/playlists/PlaylistsViewModel.kt`, `ui/playlists/FirstPlaylist.kt`, `ui/playlists/PlaylistsScreen.kt`, `ui/home/HomeScreen.kt`

Do:
- Move the name form, the starters question and their results out of `PlaylistsViewModel` into `NewPlaylist(repository, scope)` with its own `state`. Copy the pattern of `StartWorkout`: a ViewModel holds one and puts its state in what it shows.
- `FirstPlaylist` and `PlaylistCreation` take that state and holder, not the ViewModel, so Home can use them from its own.
- No change in behavior.

Tests: the creation tests in `PlaylistsViewModelTest` keep every assertion; only how they reach the functions may change.
Done when: they pass, and creating a playlist from the Playlists tab still opens it.
Review: no

## Task 4: A heatmap you can tap
Files:
- Create: `ui/components/HeatKey.kt` (weekday letters and color key)
- Modify: `ui/components/MonthHeatmap.kt`, `strings.xml`

Do:
- `MonthHeatmap` gets optional parameters: `squareHeight` (default 40 dp), `selected: LocalDate?`, `onSelect: ((LocalDate) -> Unit)?` and the spoken label for a day. Without them, drawing, layout and labels stay exactly as the Finish screen has them.
- `outlined` stays the white outline (today, on Home). A selected day other than that gets the mockup's ring: 2 dp black, then 2 dp white, outside the square. It fits the 6 dp gap.
- With `onSelect`, each cell is a button that covers its square plus 3 dp on every side, with no space between cells. The grid is 3 dp wider than the column on each side, so squares still line up with the text and edge cells are full size. Cells announce their label and whether they are selected.
- Weekday letters and the key's squares are hidden from TalkBack; the key's words are not. Sizes from `Main.dc.html`.

Tests: none new (drawing only). `FinishViewModelTest` is unchanged.
Done when: on `Workout_Test`, a finished workout's square still warms up on the Finish screen.
Review: no

## Task 5: Home
Files:
- Create: `ui/home/HomeViewModel.kt`, `ui/home/DayDetails.kt`, `HomeViewModelTest.kt`
- Modify: `ui/home/HomeScreen.kt`, `ui/home/HomeCard.kt`, `ui/playlists/PlaylistsViewModel.kt`, `ui/navigation/Navigator.kt`, `ui/AppShell.kt`, `di/AppModule.kt`, `strings.xml`, `NavigatorTest.kt`, `StartWorkoutTest.kt`, `PlaylistsViewModelTest.kt`

Do:
- `HomeViewModel` holds a `StartWorkout` and a `NewPlaylist` and builds its state from `HomeSource`. Its first value comes from `HomeSource.data.value`, so the first frame is already filled.
- What shows, once the card part has settled (nothing before that, so a new user never sees a zero month):

| Playlists | Ever finished one | Home shows |
|---|---|---|
| None | No | "Home" title and the first-playlist offer |
| None | Yes | Month, then the offer |
| Some | Either | Month, then the card if there is one |

- A failed month shows the spec's message and **Try again** in its place. A failed card does the same in the card's place. Both failed: one message.
- The state has the total, the month, today, and each day's lines. The selected day lives in the screen: `remember(today) { mutableStateOf(today) }`. Leaving Home forgets it, and a new day resets it. Not `rememberSaveable`, which would bring the old day back.
- One function turns a day's lines into words, for both the line and the spoken label.
- Square height: 40 dp when `weeks` is 6, otherwise 45. The total uses the mockup's size and is the page's heading, read together with its caption.
- **Change** on the next playlist's card only, at least 44 dp high. New `Navigator.showFirst(tab)`: switches and returns that tab to its first screen. The existing `showPlaylists` isn't enough: after starting from a playlist page and leaving, that page is still open on the tab.
- Move `HomeCardContent` and the card rule here. Remove from `PlaylistsViewModel` what only Home used (card, last finished), and the "Last workout" string.

Tests, first:
- The first value is already filled when the source is. Loading, then filled.
- Each row of the table; next, next without exercises, resume, empty rotation (move these from `StartWorkoutTest`).
- Month failed with the card working, the reverse, both, and retry.
- An open workout isn't in the total and shows as unfinished today; finishing it changes the total, the square and the card.
- The clock moves a day, and into January: today, month and total follow.
- `showFirst`: from Home with a page open on Playlists, and twice in a row.

Done when: on `Workout_Test`, Home opens filled in, tapping days works, and Change, Start and Resume work.
Review: no

## Task 6: Rules document and full check
Files:
- Modify: `docs/design/APP_FLOW.md` (Home), this plan's top block, `tracker/Features.md`, `tracker/Progress.md`

Do:
- Bring Home in `APP_FLOW.md` in line with the spec in short form, with a link. Remove "[Not built]" from Change.
- Run all four checks. Walk the happy path on `Workout_Test`: open, tap a workout day, a rest day and a future day, start, leave, resume, finish.
- Set the emulator's date to January 2027, which has six weeks: **Start workout** must be fully above the tab bar. Put the date back.
- Write the Try-it notes in the top block, with what was not checked.

Done when: checks are green and the notes list the spec's trial steps for the user's phone.
Review: no

## Named risks

| Risk | Caught by |
|---|---|
| The splash hangs, or Home shows empty first | Task 2 launch tests; task 5 first-value test; trial step 1 |
| The total counts an unfinished workout or misses an edge day | Task 1 and existing database tests; task 5 open-workout test; trial step 2 |
| Today or the month is stale, or mixed, after midnight | Task 2 and 5 clock tests; trial step 6. Depends on P41 |
| The shared heatmap breaks the warm-up | New parameters are optional; its tests unchanged; task 4 check; trial step 5 |
| A six-week month hides Start workout | Task 6 check in January 2027 |
| Start, Resume or first launch break as Home leaves `PlaylistsViewModel` | Task 3 keeps its tests; task 5 card and offer tests; trial steps 4 and 7 |
| The selected day isn't reset after leaving Home (screen state, no unit test) | Trial steps 6 and 7 |
