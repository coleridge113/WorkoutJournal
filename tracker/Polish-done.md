# Polish done

| ID | Issue | Status | Outcome |
|---|---|---|---|
| P01 | Tabs were listed twice, in `AppShell.kt` and `TabBar.kt` | Fixed | One `TopTab` list in `TabKeys.kt`; a tab without a screen no longer compiles. |
| P02 | The space under each screen didn't follow the tab bar's margin | Fixed | `TabBarMargin` and `TabBarClearance` sit with the bar in `TabBar.kt`; `AppShell` and `EmptyTab` use them. |
| P03 | The splash rebuilt its text style and font on every animation frame | Fixed | Plate colors are read in a `graphicsLayer` block, so the animation no longer recomposes; the `TextStyle` stayed where it is. |
| P04 | Two redundant icon files | Fixed | `ic_launcher_round.xml`, `android:roundIcon` and `ic_launcher_background.xml` removed; the adaptive icon uses `@color/black`. |
| P05 | Logo coordinates copied across five drawables with no named source | Fixed | Each of the five has a comment naming `docs/design/logo.svg`; the monochrome one also says its page lines are cut-outs. |
| P10 | The seeder read and parsed the list on the caller's thread | Fixed | `seed()` switches to `Dispatchers.IO` itself; a test checks the list is read off the caller's thread. |
| P11 | Logged-set order rested on SQLite's `rowid` | Fixed | `logged_set.sequence`, added by the version 2 migration (F04). |
| P07 | A later fix to a built-in exercise's share never reaches a phone that already has the list, because the seeder only adds. Decide how corrections arrive without touching the user's edits. | Fixed | The list has a version; a changed one can correct a share the user left alone. No corrections shipped: `main` never had a wrong value (PR #7). |
| P08 | Every launch parses `exercises.json` and tries to insert all 657 entries. Skip it when the list hasn't changed. | Fixed | The list is read only when its version changes (PR #7). |
| P09 | Small database cleanups: drop the indexes on `logged_set.workoutId` and `playlist_exercise.playlistId` (the unique indexes already start with them) in the next migration, and query a workout's sets per exercise instead of filtering in `WorkoutRepository`. | Fixed | Indexes dropped in F04; sets are now queried per exercise (PR #7). |
| P13 | `save()` is written twice (`PickerViewModel`, `PlaylistViewModel`), and so is the name-error text (`NameDialog`, `OwnExerciseSheet`). | Fixed | One `save` helper and one name-error text (PR #7). |
| P14 | `FirstPlaylist` rewrites `SaveFailed` and repeats `MuscleChip`'s colors; no caller passes `ScreenColumn`'s `bottomPadding`. | Fixed | `SaveFailed` and the chip colors are shared; `bottomPadding` removed (PR #7). |
| P15 | `PlaylistDao` and `RotationDao` import models from `data`, which imports `data.db`. Move the row models to break the cycle. | Fixed | `PlaylistSummary` and `RotationEntry` moved to `domain` (PR #7). |
| P18 | Remove `WorkoutRepository.preFill`; only tests call it. | Fixed | Removed (PR #7). |
| P19 | "Open workout with no sets" is worked out in three places; put it in one. | Fixed | One `WorkoutDao.hasSets` (PR #7). |
| P20 | `addExercises` and `addToPlaylist` write the same add-exercises code twice. | Fixed | One `appendNew` for both lists (PR #7). |
| P06 | `SettingsDao.save` replaces the whole row, so a screen holding an old copy could undo a rotation move. Add single-column updates for body weight, rest and unit, as `moveMarker` does. | Fixed | Rest and unit now have single-column updates. The settings row is still added on first write, not when the database opens. |
| P12 | Small cleanups: unused `core-ktx` dependency; the same fade written twice in `AppShell`; the same SQL in `WorkoutDao.open` and `openFlow`; a private `EaseOut` that Compose already has; the same workout lookup twice in `WorkoutRepository`. | Fixed | Shared fade, Compose `EaseOut`, one unfinished-workout lookup. The duplicate SQL was already gone; `core-ktx` stays. |
| P16 | Two unverified points: order saves have no queue, so two drags milliseconds apart might land reversed; and nobody has checked that the shrunk release build restores navigation after Android kills the app. | Fixed | Order saves could land reversed (reproduced in a test); a lock in the repository fixes it. The release build does restore its screens after Android kills it. |
| P17 | A skipped or undone rest comes back if Android kills the app and it is reopened within the rest length: nothing about the skip is saved (`WorkoutViewModel.resumeRest`). | Fixed | The time of the last skip or undo is kept in the app preferences. |
| P21 | Split `WorkoutViewModel.kt` (about 800 lines; corrections and body weight can move out), and move the today's-list tests out of `WorkoutRepositoryTest`. | Fixed | `WorkoutViewModel.kt` split into state, screen state and page files; today's-list tests have their own file. |
| P22 | Unreproduced: tap the down arrow, then Resume on Home during the slide; the reused screen may ignore Back, Log and Finish. Try with animations slowed. | Fixed | Reproduced and fixed: the reused `ViewModel` still thought it had left (`shownAgain`). |
| P23 | `appendNew` takes unnamed `Pair<String, Int>` entries, and it and `saveAnsweredShares` serve both lists from `ExerciseRepository.kt`. Name the type and move them to their own file. | Fixed | `ListEntry` and the shared add code are in `AddToList.kt`; `addExercises` is on `PlaylistRepository`. |
| P24 | Shared pieces sit in screen files: `SaveFailed` (`PlaylistScreen.kt`), `chipColors` (`PickerScreen.kt`), `nameError` (`NameDialog.kt`). Move them to a shared components file. | Fixed | Shared messages are in `ui/components/Messages.kt`. |
| P25 | Five files each define their own English date formatter with the same comment (`PlaylistsScreen`, `FinishScreen`, `HeatSquares`, `MonthHeatmap`, `WorkoutDialogs`). Share one set. | Fixed | One set of date formats in `ui/components/Dates.kt`. |
| P26 | `PlaylistRecord.count` is read only by tests. Remove it. | Fixed | Removed. |
| P27 | `FinishScreen` imports `formatKg` from `ui.playlists`. Move it beside `volumeKgText`. | Fixed | `formatKg` is in `domain`. |
| P28 | `PlaylistViewModelTest` and `PlaylistsViewModelTest` have the same `record(count)` helper. Share it. | Fixed | Shared in `TestRecords.kt`. |
| P29 | The playlist exercise panel counts rest from `DEFAULT_REST_SECONDS`, but workouts use `settings.defaultRestSeconds`, which writes 90 again (`SettingsEntity`). Feed the saved value to the panel and drop the parameter defaults in `PlannedExercise.kt`. | Fixed | The panel counts from the saved default. |
| P30 | During a rest the whole workout state is rebuilt every second (`restLeft` is in the same `combine` as `state()`). Copy `restLeft` onto the built state, and read it in its own composable. | Fixed | The page is no longer rebuilt each second. The screen itself still reads the count in one place. |
| P31 | Every logged set re-reads each exercise and all its history one at a time (`WorkoutRepository.detail`), and the picker runs the same load only to get exercise ids. Read history once per exercise list; give the picker an ids query. | Fixed | The picker asks for ids only. History is still read on each change: caching it saves little and would go stale once past workouts can be edited. |
| P32 | Playlist records are computed where unused: `HomeScreen` shares `PlaylistsViewModel` but never reads them, and the playlist page computes every playlist to keep one. | Fixed | The playlist page reads its own record. Home stops using this view model in F06. |
| P33 | A `Plan` stands in for a set's weight and reps, with conversions both ways, and `SetField` repeats `PlanField`. Add a small domain type for weight and reps that owns limits, steps and typed input. | Fixed | `PreFill` owns the limits and steps; `SetField` is gone. |
| P34 | "Next set number" is written three times (twice in `WorkoutViewModel`, once in `WorkoutRepository`), and "stay on this exercise, else the next unfinished" twice (`nextSet`, `openingExercise`). One domain function for each. | Fixed | `nextSetNumber` and `stayOrNext` in `domain`. |
| P35 | `OtherWorkoutQuestion` (`StartWorkout.kt`) rebuilds the stacked-choice dialog in `WorkoutDialogs.kt`. Reuse `Question` and its choice buttons. | Fixed | Reuses `Question` and its buttons (`StackedChoices.kt`). |
| P36 | Copied UI pieces: the keyboard-safe dialog setup (`ShareQuestion`, `BodyWeightDialog`), the bottom-sheet shell (`ExercisePanel`, `SetPanel`, `OwnExerciseSheet`), the `tap` focus helper (three files) and `Note`/`Caption`. Move them to `ui/components`. | Fixed | `KeyboardSafeDialog`, `AppSheet`, `tap` and `Caption` in `ui/components`. |
| P37 | `RestRow` rebuilds `NumberRow`'s layout, and the name-form handlers are the same in `PlaylistViewModel` and `PlaylistsViewModel`. Share each. | Fixed | `StepRow` and `NameForm.typed`. |
| P38 | `AppShell` repeats the pushed-page wrapper and the "second tap does nothing" guard for each page. Add a `PushedPage` composable and `Navigator.navigateFrom`, next to `goBackFrom`. | Fixed | `PushedPage` and `Navigator.navigateFrom`. |
| P39 | The swapped-in exercise is relayed from the picker through `AppShell` and `WorkoutScreen` into `arriving`. Have `WorkoutViewModel.read()` work it out from the old and new lists. | Fixed | Worked out from the old and new lists. After Android kills the app on the picker, the workout opens on its usual exercise instead. |
| P40 | The five DAO singletons in `AppModule.kt` are resolved only by `AppModuleTest`. Remove them and those assertions. | Fixed | Removed. |
| P41 | "Keep today current" lives inside `PlaylistsScreen` with its own `LocalDate.now()`. Use one injected, testable source of today that view models put in their state. | Fixed | `domain/Today.kt`, refreshed when the app comes back to the front. F06 uses it. |
| P42 | Unit tests fail now and then: a Room read left by an earlier test resumes on `Dispatchers.Main` after it is reset, and the next `LaunchViewModelTest` reports it. Find the test that leaks (`AppModuleTest` is a suspect) and cancel its work before the reset. | Fixed | `AppModuleTest` now finishes the launch read before resetting the main thread. |
| P56 | Two orders for workouts with the same start time | Fixed | One order everywhere: of equal starts the higher id is the later. |
| P53 | The comparison wording is mapped twice | Fixed | `usualText` in `ui/components/UsualText.kt`. |
| P43 | `lastFinished` is read only to know whether any workout was finished | Fixed | `ResultRepository.firstDate` replaces it. |
| P44 | `MonthPage.totalGrams` copies `grid.totalGrams` | Fixed | Home reads the grid's total. |
| P45 | The heatmap's 6 dp gap is written in two files | Fixed | One shared `GAP`. |
| P46 | The large total's text style is defined on both Home and Finish | Fixed | One `totalStyle` for Home and Finish. |
| P47 | Two small review findings on Home | Fixed | A failed card read shows today as date only; Try again blanks briefly before the failure returns. |
| P48 | Two weak or missing tests, and a fake that loses repeats | Fixed | Tests added or strengthened; the fake keeps the rotation. |
| P49 | The rotation and playlist pages duplicate their reorder code | Fixed | Shared `DragOrder` and `components/Reorder.kt`. |
| P50 | Repeated write steps in the data layer | Fixed | `saveOrder` and `moveNext`. |
| P51 | The rotation page imports `save` from the playlists package | Fixed | `Save.kt` moved to `ui`, shared with the workout queue. |
| P52 | History repeats the tab screen padding | Fixed | Shared tab padding. |
| P54 | `finishedByPlaylist()` has a misleading name | Fixed | Renamed `finishedNewestFirst()`. |
| P55 | History keeps reading while its tab isn't showing | Fixed | Stops reading 5 s after History is left. |
| P57 | The body weight question is handled twice, and Cancel during a save hides a failure | Fixed | One `BodyWeightAsking`; a save that fails after Cancel now shows. |
| P58 | `key(unit)` around the weight box is repeated | Fixed | `PerUnit`. |
| P60 | A failed read of the unit retries every second forever | Fixed | Five retries with backoff (1 to 16 s), then stops until the next launch. |
| P61 | The default rest is read through two repositories | Fixed | Only `SettingsRepository` reads it. |
| P62 | A six-digit total breaks over two lines on Finish | Fixed | The Finish total shrinks to fit one line. |
| P63 | Workout detail and History each write a date with the year and add ", new best" their own way | Fixed | `workoutDate` and `withNewBest`. |
| P64 | The back button is written out on five pages | Fixed | `BackButton`, also on the account pages. |
| P65 | `HomeViewModel` also does all the month browsing | Fixed | Month browsing is in `MonthBrowser`. |
| P66 | Leftovers around `Correction` | Fixed | `toCorrection()` and shared counters; the class name stays. |
| P67 | `PastWorkoutRepositoryTest` has helpers in the middle of the class | Fixed | Helpers moved; `benched()`. |
| P68 | Small leftovers after a failed read or save | Fixed | The failed month is named, the old message clears, no scroll jump, test added. |
| P69 | No test for the unit fallback after a restore | Fixed | `unitOr`, tested. |
| P71 | A merge reads and compares cloud documents starting on the main thread | Fixed | Merge work is off the main thread, one query per table. Timing with many workouts not measured. |
| P73 | A corrected built-in share changes a document without a mark | Fixed | A corrected marked share is marked again. A phone lost before getting the new list can still leave the old value in the cloud. |
| P74 | Five repositories repeat the same `sync.mark(...)` call | Fixed | `SyncMarking.kt`. |
| P75 | `AccountRepository` mixes sign-in, deletion and merge scheduling | Fixed | `MergeScheduler`. |
| P78 | A merge that fails for a lasting reason runs again at every return to the app | Fixed | `NeedsUpdate` waits for a restart or account change; other failures 10 minutes. |
| P79 | A merge downloads the four cloud collections one after another | Fixed | Collections read together. |
| P80 | A first upload reloads the pending list after nearly every confirmation | Fixed | The uploader rests 500 ms after each pass. |
| P81 | Account actions on Settings are held in four fields that exclude each other | Fixed | One `AccountAction`. |
| P82 | Log in and Create account are near-copies | Fixed | One `CredentialsScreen`. |
| P83 | Four data rules are each written more than once | Fixed | One place for each rule. |
| P84 | Small duplications and derivable state in the screens | Fixed | `reportText`, shared write, computed flags, one `combine`. |
| P85 | Two leftovers in the sync code | Fixed | Counter removed; `readAll` is test-only code. |
| P86 | Test helpers for failures and the fake cloud are repeated | Fixed | `failWhen` and hooks on `FakeCloudStore`. |
| P87 | The merge has to tell the rest timer to stop | Fixed | The rest timer watches the open workout. |
| P72 | The cloud parser can't read a new field as optional | Fixed | `booleanOr` reads an absent field as its default; a test ignores unknown fields inside `sets[]` (F15). |
| P76 | An older app can write over a newer-format cloud document and drop its new fields | Fixed | `firestore.rules` refuses an update with a lower `format` (F15). |
| P77 | A new database column can be left out of sync and nothing fails | Fixed | `SyncCoverageTest` fails for a column or table neither copied nor left out on purpose; plan fields are written once (F15). |
| P59 | The reps and sets boxes pass a unit they never use | Fixed | Reps and sets boxes pass no unit; weight checks for one. |
| P88 | The cloud reader builds playlist and workout items in two places | Fixed | One item builder each in `DocumentReader`. |
| P89 | No test that a merge ending the open workout stops its rest | Fixed | A test with a real database covers a finish written by a merge. |
| P90 | The rotation and playlist pages still repeat the reorder save and its failure handling | Fixed | `saveDragged` in `DragOrder.kt` holds both reorder saves. |
| P91 | `DragOrder` has no direct tests | Fixed | `DragOrderTest` added. |
| P92 | The shared `GAP` in `MonthHeatmap.kt` has a vague name | Fixed | Renamed `HEATMAP_GAP`. |
| P93 | A read error on the workout screen would crash the app | Fixed | A failed read shows load-failed with retry and hides the page. |
| P95 | Each change of the shown exercise has to remember to clear the warm-up switch | Fixed | `Screen.showing(exerciseId)`. |
| P96 | What follows a warm-up is decided in two places | Fixed | One rule, `restLeadsTo`. |
| P97 | "Only warm-ups are logged" is worked out twice from the volume | Fixed | `WorkoutDetail.onlyWarmUps`. |
| P98 | A saved draft that can't be read would crash the fill-in page | Fixed | An unreadable draft is filled in afresh. |
| P99 | The fill-in page holds its way out in three flags | Fixed | One `Phase` enum. |
| P100 | "Go to Playlists" is two navigator calls, the second unguarded | Fixed | `Navigator.showFirstFrom`. |
| P101 | With two workouts on a day, the first volume sits left of the second | Fixed | Later workout lines leave the same space as the +. |
| P103 | A character typed as **Save** is tapped can be dropped if that save fails | Fixed | Save passes the field text. |
| P105 | Finish has a second state flow for the note | Fixed | The note is part of `uiState`. |
| P106 | Other dialogs may show stale text after Android closes the app | Fixed | The three dialogs use `remember { TextFieldState }`. Never reproduced. |
| P107 | Four pages repeat the same note dialog wiring | Fixed | `NoteDialogHost`. |
| P108 | The lift chart writes its point picking twice | Fixed | Tap and drag share `pointAt`. |
| P109 | Grams per pound is written twice | Fixed | `unroundedWeight`. |
| P110 | The chart caption groups the sessions a second time | Fixed | `chartCaption` takes the grouping. |
| P111 | The best set is searched for on every read | Fixed | Best set and change are computed once. |
| P113 | `MuscleRow` and `LiftRow` repeat the same row frame | Fixed | Shared `DrawnRow`. |
| P114 | The grey heading text is written twice | Fixed | One `Heading`. |
| P115 | `muscleLabel` lives in the exercise picker and History uses it | Fixed | `muscleLabel` is in `ui/components`. |
| P116 | The muscle counts are sorted in SQL and again in the domain | Fixed | Only the domain sorts. |
| P117 | `lowercase()` on the muscles without sets does nothing for the built-in muscles | Fixed | `lowercase()` removed. |
| P119 | The next weight of the heavier hint is worked out twice | Fixed | `weightAbove`. |
| P120 | "Counts body weight" is written four times | Fixed | `ShownExercise.countsBodyWeight`. |
| P121 | `heavierFrom` names a domain function, an extension and a field | Fixed | Domain function renamed `earnedWeight`. |
| P123 | In lb, stepping down to last time's shown weight does not always bring the heavier hint back | Fixed | Steps snap to the earned grams; the typed exception is in `APP_FLOW.md`. |
| P124 | A replaced workout's rest is stopped by each caller, not by the timer | Fixed | The timer stops when the open workout changes and retries a failed read. |
| P125 | "Last time's sets" is written as two near-identical queries | Fixed | One query with an optional date. |
| P126 | A playlist item's plan is built by hand, and the plain rep count is written twice | Fixed | `PlaylistExerciseEntity.toPlan()`. |
| P127 | A logged set forgets that it was a warm-up | Fixed | `WorkoutSet.isWarmUp`. |
| P128 | Three view models repeat the set panel's controls | Fixed | `SetPanel` takes one `onChange`. |
| P129 | `PlanFields` is a layer between the plan and its cloud fields that adds little | Fixed | `PlanFields` removed; cloud fields unchanged. |
| P130 | The fill-in view model repeats work the draft already does | Fixed | The view model asks the draft. |
| P131 | Small controls are written again instead of shared | Fixed | `AddRow`, `HeatSquare`, `OverflowMenu`; the lift caption is `ChartNote`. |
| P132 | Leftover copies from the last six features | Fixed | Copies removed. |
| P133 | The lift chart may lay its text out again on every drag step | Fixed | Text cache of 16. Effect not measured. |
| P134 | Each character typed in a note rebuilds the whole page | Fixed | The note is added after the page is built. |
| P70 | Replace the "Add a set" rows on Workout detail with a grey + beside each exercise name | Fixed | The grey + replaces the rows; the panel names the exercise and says a missing body weight. |
| P102 | Finding a muscle in the exercise picker means scrolling a long row of pills | Fixed | Filter button and grouped sheet; swaps list the same movement first, others from the same group only. |
| P145 | Should fix: a merge that changes the share while a weight box is focused logs 0 in place of the number in the box | Fixed | With F20: the dropped text makes Log do nothing for half a second, whichever of the tap or the focus loss comes first. |
