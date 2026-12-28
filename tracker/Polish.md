# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P59 | The reps and sets boxes pass a unit they never use | UI | Open | F09 review | Left over from the polish run: `startTyping`, `typed` and `correctionTyped` in the ViewModels require a unit |
| P70 | Replace the "Add a set" rows on Workout detail with a grey + beside each exercise name | Workout detail | Open | User design 2026-12-28 | Handoff in `docs/design/workout-detail-add-set-handoff.zip` (not in git). Also names the exercise in the set panel and moves the body-weight message into it. After F10, on its own branch |
| P88 | The cloud reader builds playlist and workout items in two places | Sync | Open | Polish run review | `DocumentReader.items()` repeats the `item(...)` helpers that `read()` uses; one builder for each |
| P89 | No test that a merge ending the open workout stops its rest | Tests | Open | Polish run review | Deleting `timer.watch(...)` in `di/AppModule.kt` leaves the suite green; test it with a real database |
| P90 | The rotation and playlist pages still repeat the reorder save and its failure handling | UI | Open | Polish run review | `saveOrder` in `RotationViewModel` and `PlaylistViewModel`; move it next to `DragOrder` |
| P91 | `DragOrder` has no direct tests | Tests | Open | Polish run review | `hasNewer` and `caughtUp` are covered only through the ViewModels |
| P92 | The shared `GAP` in `MonthHeatmap.kt` has a vague name | UI | Open | Polish run review | It is package-wide now |
| P93 | A read error on the workout screen would crash the app | Workout | Open | F15 review | `WorkoutViewModel` reads the workout with no `.catch`; show load-failed with retry, as Workout detail does |
| P94 | The `firestore.rules` checks are not kept in the repo | Sync | Open | F15 review | They ran from a throwaway script on Firebase's local emulator (refuses a lower format, allows same and higher, refuses other users); keep a repeatable test |
| P95 | Each change of the shown exercise has to remember to clear the warm-up switch | Workout | Open | F15 review | A `Screen.showing(exerciseId)` helper in place of the copies in `WorkoutViewModel` |
| P96 | What follows a warm-up is decided in two places | Workout | Open | F15 review | `startRest` in `WorkoutViewModel` and `nextAfter` in `WorkoutPages.kt`; one rule |
| P97 | "Only warm-ups are logged" is worked out twice from the volume | Workout | Open | F15 review | Name it once as `WorkoutDetail.onlyWarmUps`; `question` and `discardQuestion` use it |
| P98 | A saved draft that can't be read would crash the fill-in page | Add a past workout | Open | F19 review | `savedDraft()` in `FillInViewModel` decodes outside `load()`'s `try`, and runs as the view model is built; fall back to filling in afresh |
| P99 | The fill-in page holds its way out in three flags | Add a past workout | Open | F19 review | `saving`, `leaving` and `left` in `FillScreen`; one phase enum |
| P100 | "Go to Playlists" is two navigator calls, the second unguarded | Navigation | Open | F19 review | `onShowPlaylists` in `AppShell.kt`: `goHomeFrom` then `showFirst`; one function that does both only while the page is on top |
| P101 | With two workouts on a day, the first volume sits left of the second | Home | Open | F19 walk | The + takes its width from the first line only (`DayDetails.kt`) |
| P102 | Finding a muscle in the exercise picker means scrolling a long row of pills | Exercise picker | Open | User design 2026-12-28 | See P102 below |
| P103 | A character typed as **Save** is tapped can be dropped if that save fails | Notes | Open | F13 review | Pass the field's text with Save (`NoteDialog`, `NoteEditing.save`) |
| P104 | A workout left 12 hours with no sets closes its page and an open note's text with it, without a word | Notes | Open | F13 review | `checkStale` in `WorkoutViewModel` calls `leave` while the note dialog is up |
| P105 | Finish has a second state flow for the note | Notes | Open | F13 review | Fold `noteForm` in `FinishViewModel` into `uiState` |
| P106 | Other dialogs may show stale text after Android closes the app | UI | Open | F13 review | `rememberTextFieldState` in `NameDialog`, `OwnExerciseSheet` and `ResetPassword`; see the line in `Learnings.md`. Not reproduced |
| P107 | Four pages repeat the same note dialog wiring | Notes | Open | F13 review | `NoteDialog` is hosted in the workout, playlist, Finish and workout detail screens; one shared host |
| P108 | The lift chart writes its point picking twice | Lift page | Open | F16 review | `pick` in the tap and the drag `pointerInput` in `ui/history/LiftChart.kt` |
| P109 | Grams per pound is written twice | Lift page | Open | F16 review | `GRAMS_PER_POUND` in `ui/history/LiftChart.kt` and `domain/Weight.kt`; add one unrounded helper |
| P110 | The chart caption groups the sessions a second time | Lift page | Open | F16 review | `chartCaption` in `LiftText.kt` calls `plotted(history)` again; pass the grouping in |
| P111 | The best set is searched for on every read | Lift page | Open | F16 review | `LiftHistory.best` goes through every session each time; make it lazy. `change()` searches again too, and `LiftScreen.kt` calls it on every newly picked point |
| P112 | Past 1,500 kg or lb the chart's guide lines bunch low | Lift page | Open | F16 review | `guideSteps` in `domain/LiftChart.kt` stops at 500, as the spec says |
| P113 | `MuscleRow` and `LiftRow` repeat the same row frame | History | Open | F18 review | One shared row with a slot for the drawing (`MuscleRows.kt`, `LiftRows.kt`) |
| P114 | The grey heading text is written twice | History | Open | F18 review | Lifts and Muscles in `HistoryScreen.kt`; make it one composable |
| P115 | `muscleLabel` lives in the exercise picker and History uses it | UI | Open | F18 review | Move it from `ui/playlists/PickerScreen.kt` to `ui/components` |
| P116 | The muscle counts are sorted in SQL and again in the domain | History | Open | F18 review | `muscleDays` and `muscles()` sort, then `weeklySets` sorts again; keep the domain sort |
| P117 | `lowercase()` on the muscles without sets does nothing for the built-in muscles | History | Open | F18 review | `Muscles` in `HistoryScreen.kt`, the closing line |
| P118 | On a 320 dp wide screen "Quadriceps" or "Hamstrings" may break mid-word in the Muscles row | History | Open | F18 review | Not checked; `MuscleRow` in `MuscleRows.kt` |
| P119 | The next weight of the heavier hint is worked out twice | Workout | Open | F17 review | `HeavierLine` in `WorkoutScreen.kt` and `goHeavier` in `WorkoutViewModel.kt`; one shared helper |
| P120 | "Counts body weight" is written four times | Workout | Open | F17 review | `(sharePercent ?: 0) > 0` in `WorkoutScreen.kt` and `WorkoutPages.kt`; add `countsBodyWeight` to `ShownExercise` |
| P121 | `heavierFrom` names a domain function, an extension and a field | Workout | Open | F17 review | Rename the domain function (`domain/HeavierHint.kt`) to `earnedWeight` |
| P122 | The body-weight wording of the heavier hint was never seen on screen | Workout | Open | F17 review | `heavier_hint_body` in `strings.xml`; it probably wraps |
| P123 | In lb, stepping down to last time's shown weight does not always bring the heavier hint back | Workout | Open | F17 review | 97.5 or 220 kg: hint, then −, holds a few grams off (`heavierFrom` in `WorkoutPages.kt`), so use the earned grams. With it: a weight typed with the warm-up switch on is not matched; write the typed exception into `APP_FLOW.md`; end the lb test with `log()` |
| P124 | A replaced workout's rest is stopped by each caller, not by the timer | Rest timer | Open | Simplify pass 2026-12-28 | `watch` in `ui/workout/RestTimer.kt` stops only when no workout is open. Stop when the open id changes, then drop the stops in `StartWorkout.endAndStart` and `WorkoutViewModel.end` (with its `OnlyWarmUps` exception). Those are also the fallback if watching fails. Test a change from one workout to another |
| P125 | "Last time's sets" is written as two near-identical queries | Data | Open | Simplify pass 2026-12-28 | `lastTimeSets` and `lastTimeSetsBefore` in `WorkoutDao.kt`; one query with an optional date. With it: `lastListed` can be skipped when there is no last time (`WorkoutRepository.kt`) |
| P126 | A playlist item's plan is built by hand, and the plain rep count is written twice | Data | Open | Simplify pass 2026-12-28 | Add `PlaylistExerciseEntity.toPlan()` for `ResultRepository.fillIn`, so a new plan field can't be missed; `PLAIN_REPS` restates the default of `Plan.reps` |
| P127 | A logged set forgets that it was a warm-up | Data | Open | Simplify pass 2026-12-28 | `toWorkoutSet()` drops `isWarmUp`, so `WorkoutViewModel`, `PastWorkoutViewModel` and `WorkoutPages.kt` test which list the set is in; carry it on `WorkoutSet` |
| P128 | Three view models repeat the set panel's controls | UI | Open | Simplify pass 2026-12-28 | Weight and rep steps and typing in `FillInViewModel`, `PastWorkoutViewModel` and `WorkoutViewModel`; `SetPanel` could take one `onChange` |
| P129 | `PlanFields` is a layer between the plan and its cloud fields that adds little | Sync | Open | Simplify pass 2026-12-28 | `CloudDocument.kt` and `DocumentParser.kt`; map each entity directly |
| P130 | The fill-in view model repeats work the draft already does | Add a past workout | Open | Simplify pass 2026-12-28 | `tick` checks the same blockers as `PastDraft.tick`; `load` decodes the saved draft a second time; `open` looks up the exercise its callers just found |
| P131 | Small controls are written again instead of shared | UI | Open | Simplify pass 2026-12-28 | The "Add" row (`FillInScreen`, `PlaylistScreen`, `PastWorkoutScreen`), the 40 dp heat square (three screens), the overflow menu (four), and a private `Caption` in `LiftScreen.kt` with the shared one's name |
| P132 | Leftover copies from the last six features | Code | Open | Simplify pass 2026-12-28 | `past_done` repeats `done`; `LiftText.kt` repeats `monthAndYear` from `Dates.kt`; nothing outside tests reads `LiftHistory.exerciseId`; `LiftTextTest` and `SetTextTest` each have a `SetWords` fake |
| P133 | The lift chart may lay its text out again on every drag step | Lift page | Open | Simplify pass 2026-12-28 | A full chart draws up to 9 strings and `rememberTextMeasurer()` keeps 8; pass a larger cache size (`LiftChart.kt`). From reading the code, not measured |
| P134 | Each character typed in a note rebuilds the whole page | Notes | Open | Simplify pass 2026-12-28 | `notes.state` feeds the main `combine` in `WorkoutViewModel` and `PastWorkoutViewModel`; add the note after the page is built, as `restLeft` is |

## P102: muscle filter in a bottom sheet
Design, read-only: https://claude.ai/artifact/EaEBRoUpyD4Bi4kNKdxwSd. The user asked for several muscles at once and no **All** button (2026-12-28). On its own branch; no schema change or new library.
- **Filter button** beside the search box replaces the row of pills (`MuscleFilter` in `PickerScreen.kt`), when swapping an exercise too. White while a filter is on.
- **Sheet "Filter by muscle":** every muscle, grouped. Choose as many as you like; tap again to undo. The list shows exercises of any chosen muscle and follows each tap, so closing the sheet any way keeps the choice. The main button closes it: "Show 68 exercises" (counting the typed search too), "Show all exercises" with none chosen, "No exercise matches" at zero. **Clear** appears only while a muscle is chosen, and leaves the sheet open.
- **Groups, in this order:** Arms (triceps, biceps, forearms) · Chest and shoulders (chest, shoulders) · Back and neck (lats, middle back, lower back, traps, neck) · Core (abdominals) · Legs (quadriceps, hamstrings, glutes, calves, adductors, abductors). A test checks that every muscle in `exercises.json` is in exactly one group.
- The list keeps its order: yours, common, then A to Z.
- **While a filter is on,** each chosen muscle has a pill under the search box ("Triceps ✕"), in the sheet's order; tapping one removes that muscle. The row scrolls sideways when they don't fit. Ticked exercises stay ticked when the filter changes.
- **Create an exercise** (`OwnExerciseSheet.kt`): the same groups for "Main muscle", still one muscle only.
- After creating an exercise, a filter that would hide it is cleared, as now; one that includes its muscle stays.
- Update the picker rules in `APP_FLOW.md` ("one muscle filter at a time").
- **Swapping an exercise** (agreed 2026-12-28): the sheet opens with the swapped exercise's muscle already chosen; exercises with the same movement in their name (row, press, curl, raise, pulldown, fly) are listed first, then an "Other rows" style group from other muscles (some rows are filed under lats). No data change.
