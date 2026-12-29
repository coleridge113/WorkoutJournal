# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P150 | Nothing makes a set's values carry their share | Code | Open | Own exercise edit review | `DraftSet` and `MissedSet` don't, so each path that saves or compares them has to remember; a type that always does would stop the next one forgetting |
| P170 | The keep-only-the-latest-kind rule is written in both `LiftHistory.kt` and `LiftTrend.kt`, and `bestReps`, `addedToBodyWeight` and `savedWeight` still write `sharePercent > 0` | Code | Open | Polish run 3 review | One helper; use `countsBodyWeight` |
| P171 | `editOwn` writes the share without the `choosing` lock `setShare` takes | Data | Open | Polish run 3 review | `ExerciseRepository.kt` |
| P172 | `WorkoutPages.shownUnit` copies `orApp`, and `AppUnitTest` skips that whole file | Code | Open | Polish run 3 review | Call `orApp`, drop the exception |
| P173 | `FakeWorkoutRepository.logSet` records the share only above 0, so null and 0 look the same | Tests | Open | Polish run 3 review | Record it always |
| P174 | On the lift page an exercise once logged with weight, now plain at 0, shows a 0 kg estimate and a flat chart instead of reps | Lift page | Open | Polish run 3 review | Needs a yes: changes lift page spec decision 2; `LiftHistory.countsReps` |
