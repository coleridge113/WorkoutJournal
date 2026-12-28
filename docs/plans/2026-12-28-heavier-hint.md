## >>> WHERE WE LEFT OFF (2026-12-28) <<<
Branch: `feat/heavier-hint`, stacked on `feat/weekly-sets` (F18, not merged).
State: all tasks done and reviewed at bd7a359; review fixes in, four checks green (1331 tests; `assembleRelease` last run before the fixes). The typed-weight fix was not tried on a device. Auto-decisions not yet approved by the user. NEXT: user trial.
Note: the whole-workout expectation in `WorkoutRepositoryTest` gained `lastTimePlan`.

Try it: the trial checklist in the spec, with any exercise set to a few sets in a playlist.

Walked on `Workout_Test`: trial steps 1 to 7 in kg (60 to 62.5), step 3 in lb (132.3 to 135, unit put back to kg). With a two-line note and four sets the line is below the fold, reached by scrolling, and fits one line.
Not checked: the body-weight wording (a long line that would wrap), undo and swap on a screen, TalkBack, a narrow screen, a real phone.
The walk left on `Workout_Test` (signed in, so also in that account's cloud copy): "Big" gained Barbell Squat (2 × 5, 60 kg), Pull-up and Barbell Hip Thrust (now 4 × 5, with a note); three finished "Big" workouts with only Hip Thrust sets; the rotation now has Arms next. "Arms" was not touched.

# "Time to go heavier" hint plan
Spec: [heavier hint design](../specs/2026-12-28-heavier-hint-design.md). Execution: main session, 3 tasks in order. Read the spec first: the rule, wording and risks (R1 to R5) are there and not repeated here.

Every task is one commit with all four checks in `CLAUDE.md` passing. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`.

**Rules for every task**
- No schema, cloud or `firestore.rules` change, no new library, no setting. If one seems needed, stop and park.
- `Workout_Test` only, with `ANDROID_SERIAL=<emulator serial>` on the same line as each `adb` or `installDebug`. Never clear the app's data, uninstall or sign out.
- Stage files by name. `.DS_Store`, `design-export/` and `docs/design/*.zip` are the user's.

## Task 1: The rule and last time's plan
Files: create `domain/HeavierHint.kt`, `HeavierHintTest.kt`; modify `domain/Workout.kt`, `domain/Plan.kt`, `data/db/WorkoutDao.kt`, `data/WorkoutRepository.kt`, `WorkoutRepositoryTest.kt`, `WarmUpsDontCountTest.kt`, `PastWorkoutRepositoryTest.kt`

Do:
- `heavierFrom(lastTimeSets: List<SetValues>, lastTimePlan: Plan?, plan: Plan): Long?`: last time's weight if the spec's rule about last time holds, else null. Null when `lastTimePlan` or its reps are null. Weights are compared in grams. `WEIGHT_GRAMS` in `Plan.kt` becomes `internal` for the limit.
- `WorkoutExercise.lastTimePlan: Plan? = null`, last in the constructor: what was planned in the workout `lastTimeSets` is from; null if a later one missed the exercise.
- `WorkoutDao.lastListed(exerciseId): WorkoutExerciseEntity?`: the row of the finished workout with the latest start (then id, as in `lastTimeSets`) that lists the exercise with `plannedSets > 0`. A row at 0 was swapped out, so it isn't a missed session.
- In `detail()`: `lastTimePlan` is that row's `toPlan()` only if its `workoutId` is that of the `lastTimeSets` rows. That one comparison covers missed sessions.
- `lastTimeSets` and `preFill` stay as they are (R5).

Tests, first:
- Domain (R1): exactly the plan; a rep short in the last set; a set short; more reps than planned; two weights; an extra lighter set after the planned ones; a gap in the numbers; weight 0; at 1,000 kg; planned reps blank then, and blank today; today's plan asking more sets, more reps, fewer of both; one set of a plan cut to 1 with 3 planned today; no last time.
- Database (R2), in `WorkoutRepositoryTest`: the plan comes from the same workout as the sets with another playlist in between; editing the playlist later leaves it; a later finished workout with the exercise unlogged gives null, and logging it in the one after brings it back; a later workout without the exercise in its list changes nothing; the open workout itself never counts; swapped out after one set keeps the cut plan; swapped out after only a warm-up isn't a missed session.
- `WarmUpsDontCountTest`: add `lastTimePlan` to `Figures`; a later session of only warm-ups (planned sets above 0) gives null while `lastTimeSets` stays.
- `PastWorkoutRepositoryTest`: an added past workout gives its plan; deleting the later one gives the earlier one's.

Done when: checks pass. Review: no (reads only)

## Task 2: The line on the workout screen
Files: modify `ui/workout/WorkoutPages.kt`, `ui/workout/WorkoutUiState.kt`, `ui/workout/WorkoutViewModel.kt`, `ui/workout/WorkoutScreen.kt`, `strings.xml`, `WorkoutViewModelTest.kt`

Do:
- `ShownExercise.heavierFrom: Long? = null`: the weight the hint steps up from; null hides the line. Worked out in `shown()` by `WorkoutExercise.heavierFrom(screen: Screen): Long?`: null if `nextNumber()` isn't 1, `plannedDone()`, the warm-up switch is on (`warmUpOn`), or `numbers(screen).weightGrams` isn't the rule's weight.
- `WorkoutViewModel.goHeavier(unit: WeightUnit)`: `commitTyped()`, then the selected exercise's `heavierFrom` again (null does nothing, which is what stops a second tap), then `change(…, PlanField.Weight)` to `PreFill.heavier(unit)` of it. Nothing is written to the database.
- `HeavierLine` in `WorkoutScreen.kt`, right after `Dials` and inside the same `key`. The weight is `PreFill(heavierFrom).heavier(LocalWeightUnit.current)`, written with `weightWithUnit`. Same `TextButton` look as `UnderlinedButton`, which takes only a string id: give it a `String` version rather than a copy. `focus.tap` as for the others. Left edge on the boxes' edge, as **Add a set**.
- Strings: `heavier_hint` "You hit every set last time. Try %1$s" and `heavier_hint_body` "You hit every set last time. Try body weight + %1$s", the second when `sharePercent` is above 0.

Tests, first (R3, R4): shown with last time's weight in the box and nothing written; the tap fills in 62.5 kg, keeps the reps, hides the line, and the log saves it; a second tap changes nothing; + hides it and − brings it back; typing another weight hides it, typing the same one doesn't; warm-up on hides it, off brings it back, and so does a logged warm-up after the hint was tapped; gone after set 1, back after its undo; another exercise's hint is its own; in lb from 60 kg the box reads 135; a body-weight exercise with added weight has it, without has not; no `lastTimePlan`, no line.
Done when: checks pass, and on `Workout_Test` the line shows and fills in the weight. Review: no

## Task 3: Docs, checks and the walk
Files: modify `docs/design/APP_FLOW.md`, this plan, `tracker/`

Do:
- `APP_FLOW.md`: one line under "Filling in weight and reps" with the rule in short and a link to the spec; the hint in the list of figures a warm-up doesn't count in (Volume).
- All four checks and `assembleRelease`.
- `Workout_Test`, happy path: trial steps 1 to 5 and 7 in kg, and step 3 once in lb (put the unit back). Use the "Big" playlist or add to it, not "Arms", whose history other trials rely on; write down what the walk added.
- Look at the line with a note and four sets on screen: can it be reached by scrolling, and does it wrap cleanly?
- Write the Try-it notes and what wasn't checked in the block above.

Done when: checks pass and the branch is ready to try. Review: no

## Where each risk is caught
R1, R2: task 1. R3, R4: task 2, and R4 again in the walk. R5: tasks 1 and 2, existing tests unchanged.
