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
