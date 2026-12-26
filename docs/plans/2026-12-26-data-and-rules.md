## >>> WHERE WE LEFT OFF (2026-12-26) <<<
Branch: feat/data-and-rules
State: tasks 1 to 4 done, checks green. Task 1 review: no fixes needed; task 4 must break `loggedAt` ties when undoing, and move the rotation marker with its own query, not a whole-settings save. Database tests run locally under `testDebugUnitTest` (`sqlite-bundled-jvm`). The five DAOs were created in task 1 with just what its tests need; tasks 3 and 4 extend them. Room 3 names its converters `@ColumnTypeConverter`.
Body-weight exercise-ball entries have an unknown share (the spec's rule, over task 3's "0 for the rest"), as do 9 body-weight moves the task 3 review found under equipment. Unknown is now 103.
NEXT: review of task 4, then task 5.

# Data and rules plan
Spec: [data and rules design](../specs/2026-12-26-data-and-rules-design.md). Execution: main session.

Every task is one commit, and all four checks in `CLAUDE.md` must pass. The dependencies below are approved; any other needs asking. Paths are under `app/src/main/java/com/luna/workoutjournal/` unless they say otherwise.

**Versions:** `androidx.room3` 3.0.3 (runtime, compiler, testing, Gradle plugin), `androidx.sqlite:sqlite-bundled` 2.7.1, KSP 2.3.16, Koin 4.2.2 (`koin-bom`, `koin-android`, `koin-test`), coroutines-test 1.11.0, `kotlinx-serialization-json` 1.13.0 (reads the exercise list; same family as the serialization library already used).

## Task 1: Database and schema
Files:
- Modify: `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`
- Create: `data/db/AppDatabase.kt`, `data/db/Converters.kt`, one entity file per table in `data/db/`, `app/schemas/` (generated, committed), `app/src/test/.../data/db/AppDatabaseTest.kt`

Do:
- First prove one in-memory database test runs under `testDebugUnitTest`. The Android `sqlite-bundled` has no desktop library, so try `sqlite-bundled-jvm` 2.7.1 on the test classpath. If two attempts fail, put database tests in `androidTest`, run them on `Workout_Test`, add `connectedDebugAndroidTest` to Checks in `CLAUDE.md`, and tell the user.
- Tables. Ids are UUID text; weights are `Long` grams; times are epoch milliseconds; dates are `LocalDate` as ISO text.
  - `settings`: one row; bodyWeightGrams?, defaultRestSeconds = 90, unit (KG or LBS), nextRotationItemId?
  - `exercise`: id, name, muscle, equipment, bodyWeightSharePercent? (null means unknown), isCustom, hiddenAt?
  - `playlist`: id, name, hiddenAt?
  - `playlist_exercise`: id, playlistId, exerciseId, position, plannedSets, plannedReps?, plannedWeightGrams?, restSeconds?; unique on playlist + exercise
  - `rotation_item`: id, playlistId, position
  - `workout`: id, playlistId, date, startedAt, finishedAt?, volumeGrams?, usualGrams?, level?
  - `logged_set`: id, workoutId, exerciseId, setNumber, weightGrams, reps, bodyWeightGrams, sharePercent, loggedAt; unique on workout + exercise + set number; deleted with its workout
- Foreign keys on, indexes on every foreign key. Deleting a playlist or exercise that is in use is refused.
- Schema export through the Room Gradle plugin. No destructive fallback anywhere. Leave `allowBackup` and the backup rules alone.

Tests: write and read back a row of each table; a duplicate set number is refused; deleting a workout deletes its sets; deleting an exercise with sets is refused.
Done when: `app/schemas/.../1.json` is committed and the tests pass.
Review: yes

## Task 2: Rules
Files:
- Create: `domain/Volume.kt`, `domain/HeatLevel.kt`, `domain/Rotation.kt`, `domain/PreFill.kt`, with a test file for each
- Modify: `docs/design/APP_FLOW.md`

Do: plain Kotlin, no Android or Room imports.
- `setVolumeGrams(weightGrams, reps, bodyWeightGrams, sharePercent): Long`
- `rateWorkout(volumeGrams, earlierVolumes: List<Long>): Rating`, earlier volumes newest first. `Rating` holds `usualGrams: Long?` and `HeatLevel` (ONE to FOUR, NEW_BEST). Usual uses the first 8, best uses all. Halves round up (`Math.round`).
- Rotation: `nextAfterFinish(items, nextId, finishedPlaylistId)`: moves one on only if the finished playlist is the next item's playlist, wrapping at the end; otherwise unchanged. `nextAfterRemoving(items, nextId, removedId)`: the item after it, wrapping, or null when empty.
- `preFill(setNumber, lastTimeSets, todaySets, planned): PreFill(weightGrams?, reps?)`, following the spec's table. Blank is null.
- `APP_FLOW.md`: remove rest days as rotation items (rules, Edit rotation, data model), state that a day without a workout is a rest day, change the out-of-order rule to "leaves what's next unchanged", and add the blank-reps rule.

Tests, first:
- The full pull day: every row and the 6,830 kg total. A 65% push-up.
- All five color examples. Percent at −5, −4, −1, 0, 4 and 5; 4.5 and −4.5; equal to best; 2 versus 3 earlier workouts; a 9th workout ignored for usual but counted for best; usual of 0.
- Rotation: the `APP_FLOW.md` example; out of order leaves it unchanged; a playlist outside it; a repeated playlist; wrapping; one item; empty; removing the next item, another item and the last item.
- Pre-fill: each cell of the table, and today's weight changed after set 1.

Done when: all pass, and `APP_FLOW.md` no longer mentions rest days as items.
Review: no

## Task 3: Exercise list
Files:
- Create: `app/src/main/assets/exercises.json`, `data/ExerciseSeeder.kt`, `data/db/ExerciseDao.kt`, `app/src/test/.../data/ExerciseSeederTest.kt`

Do:
- Build the asset once from `https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/dist/exercises.json` (Unlicense) with a throwaway script outside the repo. Keep categories strength, powerlifting and olympic weightlifting (657 entries). Fields: id, name, muscle (first primary), equipment, share.
- Ids are name-based UUIDs (version 5) made from the source id, so they are the same on every phone.
- Share: 100 for pull-ups, chin-ups, dips and muscle-ups, excluding band-assisted pull-ups and bench dips (unknown); 65 for flat push-ups; null for every other "body only" entry and for body-weight entries filed under "other" (inverted and suspended rows, rope climb and similar); 0 for the rest. Weighted pull-ups are 100. List every "other" entry given null or 100 in the commit message, for review.
- Tidy only clumsy common names: "Pullups" to "Pull-up", "Pushups" to "Push-up".
- `ExerciseSeeder.seed()` inserts entries whose id is missing and never updates existing rows.

Tests: the asset has 657 entries with unique ids and names, and no blank fields; seeding twice adds nothing; an edited share and a hidden exercise survive seeding again; a new entry is added to an existing list.
Done when: tests pass.
Review: yes

## Task 4: Save and finish a workout
Files:
- Create: `data/WorkoutRepository.kt` (interface and Room implementation), `data/db/WorkoutDao.kt`, `data/db/RotationDao.kt`, `data/db/SettingsDao.kt`, `app/src/test/.../data/WorkoutRepositoryTest.kt`

Do:
- `start(playlistId): Workout`: returns the open workout if there is one. The date is the local date at the start; take the clock and time zone as constructor parameters.
- `openWorkout: Flow<Workout?>`, `logSet(workoutId, exerciseId, weightGrams, reps)`, `undoLastSet(workoutId)`, `preFill(workoutId, exerciseId)`, `finish(workoutId): FinishResult` (Finished with rating, or Discarded).
- `logSet` stores the current body weight and share. It refuses an unknown share, a missing body weight when the share is above 0, reps below 1, a weight below 0, and a finished workout.
- `finish` runs in one transaction: volume, rating, workout row, rotation marker. No sets: delete the workout and leave the rotation. Already finished: return the saved result, change nothing.
- "Last time" is the finished workout with the latest start that contains the exercise, in any playlist.

Tests: log, undo and finish; the body weight changes later and the old volume doesn't; two starts give one workout; a finish that fails partway leaves everything as it was; finishing twice moves the rotation once; finishing empty; a start before midnight finished after keeps the start date; the unfinished workout is ignored for usual and "last time"; "last time" from another playlist; each refusal in `logSet`.
Done when: tests pass.
Review: yes

## Task 5: Connect it and hand over
Files:
- Create: `WorkoutJournalApp.kt` (`Application`), `di/AppModule.kt`, `app/src/test/.../di/AppModuleTest.kt`
- Modify: `AndroidManifest.xml` (`android:name`), `CLAUDE.md`, `tracker/`, this plan's top block

Do:
- Koin module: database (bundled SQLite driver, file `workout.db`), DAOs, seeder, repository, clock. Start Koin in the `Application`, then seed on a background dispatcher.
- `CLAUDE.md` Boundaries still say to ask before a schema change; from now on that includes a migration and its test.
- On `Workout_Test`, always with `-s emulator-5554`: install over the version from `main` and open it; check `exercise` has 657 rows (`run-as`, or the app inspector); compare cold start (`am start -W`, 5 runs each) with `main`; force-stop and reopen.
- Run all four checks. Record what was and wasn't checked in Progress.

Tests: the Koin graph resolves.
Done when: the app opens as before, the list is loaded, and the tracker says "ready to try".
Review: no
