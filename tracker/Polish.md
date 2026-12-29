# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P94 | The `firestore.rules` checks are not kept in the repo | Sync | Open | F15 review | They ran from a throwaway script on Firebase's local emulator (refuses a lower format, allows same and higher, refuses other users); keep a repeatable test |
| P104 | A workout left 12 hours with no sets closes its page and an open note's text with it, without a word | Notes | Open | F13 review | `checkStale` in `WorkoutViewModel` calls `leave` while the note dialog is up |
| P112 | Past 1,500 kg or lb the chart's guide lines bunch low | Lift page | Open | F16 review | `guideSteps` in `domain/LiftChart.kt` stops at 500, as the spec says |
| P118 | On a 320 dp wide screen "Quadriceps" or "Hamstrings" may break mid-word in the Muscles row | History | Open | F18 review | Not checked; `MuscleRow` in `MuscleRows.kt` |
| P122 | The body-weight wording of the heavier hint was never seen on screen | Workout | Open | F17 review | `heavier_hint_body` in `strings.xml`; it probably wraps |
| P135 | "Counts body weight" is still decided in two places | Code | Open | Polish run 2 review | `(sharePercent ?: 0) > 0` in `PastDraft.kt` and `shareCounts` in `WorkoutPages.kt`; keep one, in the domain. Also `sameWeightMeaning(share ?: 0, ...)` at each caller; let it take a null share |
| P136 | The plan fields are listed twice in the cloud parser | Sync | Open | Polish run 2 review | `DocumentParser.kt`; a new plan field must be added for both entities |
| P137 | `saveDragged` takes six arguments | UI | Open | Polish run 2 review | Three are lambdas over the state (`DragOrder.kt`); a small holder like `NoteEditing` would read better |
| P138 | The workout and past-workout view models each have a `Read` type and retry | Workout | Open | Polish run 2 review | Share one |
| P139 | Two more dialogs may show stale text after Android closes the app | UI | Open | Polish run 2 review | `ShareQuestion` and `BodyWeightDialog` use `rememberTextFieldState`. Not reproduced |
| P140 | `startTyping` without a unit compiles for the weight box, then crashes | UI | Open | Polish run 2 review | `unit` defaults to null in `WorkoutViewModel` and `PlaylistViewModel` |
| P141 | A muscle tapped before the picker catches up can be lost | Exercise picker | Open | Muscle filter review | `toggleMuscle` reads `uiState`; work it out inside `picking.update`. Also covers a tap while a swap still loads. Found by reading, not reproduced |
| P142 | Creating an exercise during a swap can clear the filter though it would have shown | Exercise picker | Open | Muscle filter review | A lats row made while swapping a middle back row is listed under "Other rows" |
| P143 | "Pull down" with a space is not read as a pulldown | Exercise picker | Open | Muscle filter review | `Movement.Pulldown` in `SwapList.kt` |
| P144 | The quiet grey and its + are written twice | UI | Open | Muscle filter review | `QuietPlus` and the button in `PastWorkoutScreen.kt` and `DayDetails.kt`; `HeatKey.kt` has the same grey |
| P146 | A logged set takes the share from the database at write time, not the one the page showed | Workout | Open | Own exercise edit review | `logSet` in `WorkoutRepository.kt`; past workouts and missed sets already pass the page's share |
| P147 | A draft set lacks `loggedShare` if a merge fills an unknown share between the picker's answer and Add | Past workout | Open | Own exercise edit review | `draftExercise` in `ResultRepository.kt` keeps it only while the share is unknown, so the weight is not compared |
| P148 | The lift page's chart, best set and estimate mix body-weight and plain sets | Lift page | Open | Own exercise edit review | `LiftHistory` and `plotted`; only the change is left out across the two (own exercise edit, decision 11) |
| P149 | A playlist's planned weight has no share, so a never-logged exercise still gets it after body weight use changes | Workout | Open | Own exercise edit review | `preFill` falls back to the plan whatever the share; a plan would have to say what its weight meant |
| P150 | Nothing makes a set's values carry their share | Code | Open | Own exercise edit review | `DraftSet` and `MissedSet` don't, so each path that saves or compares them has to remember; a type that always does would stop the next one forgetting |
| P151 | The merge clean-up and `deleteOwn` each remove from a playlist and mark it if it changed | Code | Open | Own exercise edit review | `removeDeletedExercises` in `Merge.kt`, `deleteOwn` in `ExerciseRepository.kt`; share one helper |
| P152 | `SyncMergerTest` and the deleted-exercise repository tests are long and mixed | Tests | Open | Own exercise edit review | Move the deleted-exercise cases into their own files |
| P153 | A weight typed while the share is unknown is dropped in a workout but kept in a past-workout draft | Code | Open | Own exercise edit review | `meantFor` reads unknown as 0; `PastDraft.changeSet` keeps what the user typed |
| P154 | The other box, or Add lb, with the Total line is written twice | Code | Open | Mixed units review | `WorkoutScreen.kt` and `SetPanel.kt`; share one composable. `showsOther` is also declared twice in `WorkoutUiState.kt` |
| P155 | `unit ?: LocalWeightUnit.current` is written in many composables, and the unit they pick has no test | Code | Open | Mixed units review | One helper, with tests for Lifts rows, the lift page, hint, boxes, exercise panel, plan text and Finish changes |
| P156 | Log stays enabled while a weight box holds text that isn't a number, and saves the previous weight | Workout | Open | Mixed units review | Older behaviour. `typed` in `domain/Weight.kt` keeps the weight when the text is unreadable; `log` in `WorkoutViewModel.kt` then saves it |
| P157 | `setShare` and `setNote` have no ordering lock | Data | Open | Mixed units review | `ExerciseRepository.kt`; `setUnit` takes a `Mutex` (see the Room gotcha in `CLAUDE.md`). Not reproduced |
| P158 | Mixed-weight test fixtures are copied across classes, and `WorkoutViewModelTest` is over 2,600 lines | Tests | Open | Mixed units review | Share the `both` fixture; move the mixed-weight cases into their own file |
| P159 | The lift page shows a mixed weight's total but not its parts | Lift page | Open | User, 2026-12-29 | Design approved: [mockup](https://claude.ai/artifact/Jy6ZngoFf9toWGxvav9AL1). Parts in small grey text ("55 kg + 45 lb"), exercise's unit first, a part of 0 left out: under the best set; on a second line for a tapped chart point (space kept on lifts with mixed weights, so the chart doesn't jump); under the weight in Best reps, from the set holding the record; in Sessions always, one line per different mix ("75.41* = 55 kg + 45 lb"). Read aloud too. Estimates and the heading stay totals; unmixed weights look as now. `LiftScreen.kt`, `LiftText.kt`, `BestReps` in `LiftHistory.kt`; no schema change |
| P160 | The workout screen and the set panel repeat the per-side row, "Add lb" and total block | Workout | Open | F21 review | `Dials` in `WorkoutScreen.kt` and `SetPanel.kt`; pull out one composable |
| P161 | The workout screen takes the app's unit from two places | Workout | Open | F21 review | `detail.unit` picks the bar and `LocalWeightUnit` the boxes; use one |
| P162 | `NumberField` doesn't say that it keeps the `onType` it was tapped with | UI | Open | F21 review | `NumberInput.kt`; unlike `onCommit`. It caused the bar typing bug. Document it, or update it as `onCommit` is |
| P163 | `assertTotals` in `MigrationTest` is named vaguely | Tests | Open | F21 review | It checks that per side is off and no bar is picked |
