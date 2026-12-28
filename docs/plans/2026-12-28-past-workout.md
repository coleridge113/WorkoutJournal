## >>> WHERE WE LEFT OFF (2026-12-28) <<<
Branch: `feat/past-workout`, from `feat/warm-up-sets`. Local, not pushed.
State: all tasks done, checks green (1149 tests), `assembleRelease` builds (not installed). NEXT: user trial.

Try it: the trial checklist in the spec, on the phone.

Walked on `Workout_Test`: trial steps 1 to 8 and every failure case; a six-week month (May 2027); `am kill` on the page and with the picker on top. The database ended as it began.

Not checked: TalkBack; back by swipe (the back key only); the share question; no body weight in Settings; "Create a playlist first."; long names and four or more sets; an exercise created in the picker.

The 5,585.5 below is a typo for 5,586.

# Past workout plan
Spec: [past workout design](../specs/2026-12-28-past-workout-design.md). Execution: main session, 7 tasks in order. Read the spec first: decisions, copy and risks (R1 to R12) are there and not repeated here. Sizes and colors: `PAST_WORKOUT.md` in `docs/design/past-workout-handoff.zip` (unzip it outside the repo) and its screenshots.

Every task is one commit with all four checks in `CLAUDE.md` passing. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`.

**Rules for every task**
- No new library. No change to any entity, `app/schemas/`, `DOCUMENT_FORMAT` or `firestore.rules`. If one turns out to be needed, stop and park.
- **Breaks:** for each risk a task names, make the spec's break, see the test fail, undo it, and note break and failing test. A break that fails nothing means the test is wrong. Never commit one.
- Never read `local.properties`, `google-services.json`, keystores or `~/.gradle/gradle.properties`.
- `Workout_Test` only, with `ANDROID_SERIAL=<emulator serial>` on the same line as each `adb` or `installDebug`. It is signed in to a dev test account: never clear the app's data, uninstall or sign out.
- Stage files by name. `.DS_Store`, `design-export/` and `docs/design/*.zip` are the user's.

## Task 1: The rules of a draft
Files: create `domain/PastDraft.kt`, `PastDraftTest.kt`; modify `domain/Weight.kt`, `WeightTest.kt`

Do:
- `@Serializable`, plain Kotlin: `PastDraft(exercises, bodyWeightGrams: Long?, changed: Boolean)`, `DraftExercise(exerciseId, name, sharePercent: Int?, plan fields, sets, ticked)`, `DraftSet(weightGrams: Long?, reps)`. Give it its own plan fields or make `Plan` serializable. A blank weight is null, and only when the share isn't above 0; a body-weight set starts at 0.
- Edits as functions returning a new draft: change, add and remove a set, tick, remove exercise, append exercises, set body weight, answer a share. Untick rules, fill-forward and `changed` live here, not in the view model. An edit that changes nothing returns an equal draft.
- `volumeGrams` through `setVolumeGrams` (blank counts 0); `left`: what the save bar says, in the spec's order; `firstBlank(exerciseId)`.
- `pastStart(day, zone, latestThatDay: Long?): Long` (decision 1).
- Body-weight steps of 0.5 kg and 1 lb beside `heavier` and `lighter`, sharing their rounding, kept in `BODY_WEIGHT_GRAMS`; up from blank gives the lowest.

Tests, first: the handover's worked example (5,585.5; 5,599.5 with 70.5 kg; 4,413.5 without bench); R9, R11 (rules part), R7 (start time part); removing the only set; every save bar state; JSON there and back.
Breaks: R7, R9, R11 where they apply here.
Done when: checks pass. Review: no

## Task 2: Saving it
Files: modify `data/PastWorkoutRepository.kt`, `data/WorkoutRepository.kt`, `data/RotationMarker.kt`, `data/db/WorkoutDao.kt`, `di/AppModule.kt`, `FakePastWorkoutRepository.kt`, `SyncMarksTest.kt`, `WarmUpsDontCountTest.kt` and `PastWorkoutRepositoryTest.kt` (constructor); create `AddPastWorkoutTest.kt`

Do:
- `suspend fun add(workout: MissedWorkout)` on `PastWorkoutRepository`. `MissedWorkout(id, playlistId, date, bodyWeightGrams: Long?, exercises: List<MissedExercise>, shares: Map<String, Int>)`, in `domain/`; an exercise has its id, `Plan` and sets.
- `RoomPastWorkoutRepository` also takes `zone: () -> ZoneId`, as `RoomWorkoutRepository` does.
- One write transaction: return if the id exists; refuse decision 10's cases with `require`; `saveAnsweredShares`, marking changed ones; insert the workout with `finishedAt` set, its list, and its sets (`isWarmUp = false`, `sequence` from 1 across the workout, the exercise's saved share, the given body weight or 0); then the existing `rate(workout)`, which also marks it; then the rotation.
- Queries: latest start among the finished workouts with that `date`; whether any finished workout comes after a start and id, ordered as `volumesBefore` is.
- Move the private `moveRotationOn` out of `WorkoutRepository` so both use it, settings mark included. Call it only if nothing finished is later.
- Never call `setOpenBodyWeight` or a settings update other than the marker.

Tests, first: R1 (with `failWhen`), R2 (repository), R3 to R7, R10, R11 (refusals); a deleted playlist; an unknown share refused. `SyncMarksTest`: next, not next, with a share, same id again.
Breaks: R1 to R7, R10, R11.
Done when: checks pass, existing rotation tests unchanged. Review: yes

## Task 3: Reading what to fill in
Files: modify `data/ResultRepository.kt`, `data/db/WorkoutDao.kt`, `di/AppModule.kt`, `FakeResultRepository.kt`; create `domain/FillIn.kt`, `FillInTest.kt`

Do:
- On `ResultRepository`, which only reads (a suspend read on `PastWorkoutRepository` would count as a write in `SyncMarksTest`): `suspend fun fillIn(playlistId, date, workoutId): FillIn?` in one read transaction, giving the playlist's name, last date or null, the saved body weight, the earlier volumes to preview the level, and the exercises as `DraftExercise`s. It reads a deleted playlist too.
- `suspend fun lastSets(exerciseIds, before: LocalDate): List<DraftExercise>`, for the picker.
- Queries limited by `workout.date < :before`, finished, working sets, the latest start first. `RoomResultRepository` takes the zone, to work out the same start as task 2.
- Last done per playlist before a day: a plain function over `history`.

Tests, first: R8; an exercise added to the playlist since, removed since, or skipped last time; blank planned reps; a planned weight stays blank; first time; the previewed level equals the one `add` saves.
Breaks: R8.
Done when: checks pass. Review: no

## Task 4: The fill-in view model and the picker
Files: create `ui/past/FillInViewModel.kt`, `ui/past/PickedExercises.kt`, `ui/navigation/AddWorkoutKeys.kt`, `FillInViewModelTest.kt`; modify `ui/navigation/PlaylistKeys.kt`, `ui/playlists/PickerViewModel.kt`, `ui/workout/WorkoutUiState.kt` if `Correction` needs it, `di/AppModule.kt`, `PickerViewModelTest.kt`, `AppModuleTest.kt`

Do:
- `ChoosePlaylistKey(epochDay: Long)` and `FillInKey(playlistId, epochDay: Long, workoutId)`. The id is made when the playlist is tapped, so it survives with the back stack.
- `FillInViewModel(key, results, past, queue, today, picked, saved: SavedStateHandle)`. The draft is one JSON string in `saved`, written on each edit, so tests need no Android `Bundle`. Reads `fillIn` each time; a saved draft wins over what it reads. An open panel needn't survive.
- On opening, if `past.workout(id)` exists, leave for Home. `save()` goes through `WorkoutQueue`, takes no second tap, and refuses edits and back while it runs.
- Panels work on a copy (`Correction` or a small twin) and touch the draft only on **Done**.
- `PickerTarget.Past(workoutId, epochDay, added: Set<String>)`: the picker shows `added` as there, and on add reads `lastSets` and puts the exercises and shares in `PickedExercises`, an app-wide holder by workout id. The fill-in view model takes them out once. A failed read says so in the picker, as a failed save does.
- `SavedStateHandle` comes from the entry's view model store (Koin's `get()`); it is the first use in the app. `AppModuleTest` passes one in.

Tests, first: R2 (view model), R12; failed save keeps all and works again; leave question with and without changes; each edit reaches the state; body weight missing; picks after the view model was rebuilt; picker cases for the new target.
Breaks: R2, R12.
Done when: checks pass. Review: yes

## Task 5: The fill-in page
Files: create `ui/past/FillInScreen.kt`, icons for the dashed and plain tick circle if `Canvas` won't do; modify `ui/workout/SetPanel.kt`, `ui/components/Confirmation.kt`, `ui/past/PastWorkoutScreen.kt` (share its square and total block), `ui/AppShell.kt`, `ui/navigation/Navigator.kt`, `NavigatorTest.kt`, `strings.xml`

Do:
- Layout, tiles, save bar, panels, dialog, copy and spoken labels as in the spec and handover. The save bar stays above the navigation area.
- `SetPanel` gets optional parameters: exercise name, button label, whether the button works. Existing callers look the same. P70 will reuse the name.
- `Confirmation` gets an optional cancel label ("Keep editing").
- `PushedPage` takes an optional `onBack`, so the page can ask first; without changes it pops as now. `Navigator.goHomeFrom(page)`: only while `page` is on top, clears its tab's stack to the first screen and shows the start tab.
- Entries for `FillInKey` and the picker's new target in `AppShell`. The user tunes the animations there: reread it, change none.

Tests: `goHomeFrom`, also asked twice; tile text in kg, lbs, body and blank, as `SetTextTest` does.
Done when: checks pass. It can't be opened until task 6. Review: no

## Task 6: The way in
Files: create `ui/past/ChoosePlaylistScreen.kt`, `ChoosePlaylistViewModel.kt`, `ChoosePlaylistViewModelTest.kt`; modify `ui/home/DayDetails.kt`, `HomeScreen.kt`, `ui/AppShell.kt`, `di/AppModule.kt`, `AppModuleTest.kt`, `strings.xml`

Do:
- `DayDetails` gets today's date and `onAdd(date)`. The + shows for `Rest`, and for `Done` only on a date before today, beside the first line. Its 48 dp tap area mustn't make the line taller (see `MonthArrows` for the `layout` trick). The text and the + are separate targets for a screen reader.
- Call `viewModel.openingWorkout()` before opening, as for a past workout, so the day stays selected.
- "Which playlist?" as in the spec, from `playlists` and `history`. The button to Playlists leaves Home's stack at its first screen.

Tests, first: `ChoosePlaylistViewModelTest`: order, left out, last done before the day only, none left, failed load; `HomeViewModelTest`: day kept after coming back.
Done when: checks pass, and on `Workout_Test` trial steps 1, 2 and 5 work, also in a six-week month without Start workout moving. Review: no

## Task 7: Docs, checks and the walk
Files: modify `docs/design/APP_FLOW.md`, this plan

Do:
- `APP_FLOW.md`, linking the spec: screen map and tab bar line, Home, Rotation (an added workout moves it only if nothing finished is later), color rules (rated against earlier ones only), a short part for the two pages.
- All four checks and `assembleRelease`.
- On `Workout_Test`: trial steps 1 to 8, then every failure case. For the trigger and the renamed table: with the app stopped, copy `workout.db` and its `-wal` out with `run-as`, change them with `sqlite3`, copy them back; keep an untouched copy until the end. `am kill` works only once the app is in the background; reopen it as the launcher does (`CLAUDE.md`, Gotchas).
- Afterwards: airplane mode off, trigger gone, the unit back to kg, workouts added by the walk deleted on their pages, and what's next put back. Write the Try-it notes in the block above, with what wasn't checked.

Done when: checks pass and the branch is ready to try. Review: no

## Where each risk is caught
R9, and part of R7 and R11: task 1. R1 to R7, R10, R11: task 2. R8: task 3. R2, R12: task 4. On a device (R1, R2, R12): task 7.

## Proven breaks
Each was made on purpose, failed the named test, and was undone.

| Risk | Break | Failing test |
|---|---|---|
| R1 | `add` without its transaction | `when any part can't be saved, nothing is` |
| R2 | a new id inside `add` | `the same id again saves and marks nothing` |
| R2 | no saving check in the view model | `a double tap on Save writes once` |
| R2 | stay on a page already saved | `opened again after it was saved, it leaves` |
| R3 | `finishedVolumes` for `volumesBefore` | `it is rated against the earlier workouts of its playlist only` |
| R3 | the added workout counts itself | the same |
| R4 | `setOpenBodyWeight`; then the body weight to Settings | `no other saved data changes` |
| R5 | no "later" check | both `a later finished workout of ... leaves the rotation` |
| R5 | "later" in the same playlist only | `a later finished workout of another playlist leaves the rotation` |
| R6 | no workout mark; then no settings mark | `SyncMarksTest`, `every document a write changes is pending` |
| R7 | noon in UTC | `it starts at noon on its day where the phone is` |
| R7 | always noon | `it goes after a late workout that day` |
| R8 | no date limit, unfinished too, warm-ups too (page read) | `it is filled in from the last finished workout before the day` |
| R8 | the same three (picker read), and the inner warm-up filter alone | `a picked exercise is filled from its last time before the day, anywhere` |
| R9 | keep the number shown (draft) | `weights nothing was changed in stay to the gram` |
| R9 | Done, then save, with the number shown | `weights seen and left alone are saved to the gram` |
| R10 | body weight from Settings in `add` | `the body weight and shares of the page are what is counted` |
| R11 | no untick | `every change to a ticked exercise's numbers unticks it` |
| R11 | no blank check on tick; then on the save bar | `a blank weight blocks the tick and the save` |
| R11 | the view model saves while not ready | `save does nothing until the bar says Save` |
| R11 | no refusals in `add`; then no body-weight check | `what can't be counted is refused` |
| R12 | ticks left out of saved state | `a page built again from saved state is the same, ticks included` |
