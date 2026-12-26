## >>> WHERE WE LEFT OFF (2026-12-26) <<<
Branch: feat/workout-logging (from `main` after PR #5)
State: tasks 1–11 of 12 done, all four checks green.
NEXT: task 12, docs, upgrade check and hand over.
Task 11: not checked: deep sleep, app swiped away, repeated rests, refused permission, vibrate-only with the app in view. The countdown notification is also up while the app is in view (spec says off screen).
Task 10: a skipped or undone rest comes back if Android closes the app within the rest length (nothing about rest is saved). The panel's Rest row uses the 90 s constant, not `settings.defaultRestSeconds` (F09 must connect them).
From task 9 on, the user wants emulator checks kept to the happy path. Task 12: skip the full trial list, 320 dp, TalkBack, app-killed and clock checks; keep one upgrade-install check over `main`. Skipped in task 9: "Don't keep activities", cold-start comparison.
Task 8: the spec doesn't say which exercise shows after Remove (the opening rule picks). New copy: "Swap for today", "Swap exercise", "Remove for today". Back during a swap save still saves but may not show the new one.
Task 7: its new tests failed only at compile time before the code. New copy to tell the user: "Nothing is logged yet.", "20 to 300 kg". An empty extra row stays open after undo and can't be closed (never saved).
Task 6, for task 12: Home's card has no "Change" link (`APP_FLOW.md` and the mockup have one; spec lists none), so fix `APP_FLOW.md`. "Not finished" on the card is new copy. A start of a playlist emptied meanwhile does nothing.
Not yet checked on the emulator from task 5: 320 dp, TalkBack, double tap, "Don't keep activities", an empty workout dropped on leaving (task 12). `WorkoutRepository.preFill` has no caller in the app (Review & ship).
Task 4 review nits, for Review & ship: `requireSetValues` has no upper limits (screens must keep to 1,000 kg and 100 reps); unused `val workout` at `WorkoutRepositoryTest.kt:838`; stale test name at `:217`; share set limits and the add-exercises code; move today's-list tests to their own file.
Choices made in task 3, to tell the user: an empty open workout over 12 hours old is replaced, not resumed; a refused delete has an "OK" button.
Task 3 review nits, for Review & ship: two comments in `WorkoutRepository` overstate (`startNow` "another day", `start` "dropped first"); "open with no sets" is worked out in three places; `PlaylistRepository.delete` wants early returns; untested: resume after the playlist is emptied, `finishAndStart` over an empty workout.
For Review & ship (task 1 review, nit): `WorkoutRepositoryTest.kt:137` undo test would pass if undo sorted by time; make `loggedAt` disagree with `sequence`. Also: drop the Kotlin default `sequence = 0`; share one migration list between the app and `MigrationTest`.

# Workout logging plan
Spec: [workout logging design](../specs/2026-12-26-workout-logging-design.md). Execution: subagent-driven (12 tasks), in order, one at a time. Read the spec first: copy, limits and rules are there and not repeated here.

Every task is one commit, and all four checks in `CLAUDE.md` must pass. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`, unless they say otherwise.

**Rules for every task**
- Only task 1 changes the schema, and `1.json` never changes. If another change seems needed, stop and ask.
- No new library. `NotificationCompat` comes from `core-ktx`, already in the build, so P12 must not remove it.
- No `@Upsert` (see Gotchas). Hand-written fakes.
- One `uiState: StateFlow` per ViewModel, no events: a result is a field the screen acts on, then reports as handled (as `PlaylistViewModel.goBack` does).
- Workout writes run on the app-wide `CoroutineScope`, in order, through one queue (see `PlanSaver` for the pattern).
- Text in `strings.xml`, counts as plurals. Icon-only buttons have a spoken label and are at least 48 dp. Orange only for volume.
- A real phone may be on adb: set `ANDROID_SERIAL` to the emulator before any `installDebug` or `adb` command.

## Task 1: Database version 2
Files:
- Create: `data/db/WorkoutExerciseEntity.kt`, `data/db/Migrations.kt`, `MigrationTest.kt`, `app/schemas/.../2.json` (generated)
- Modify: `data/db/AppDatabase.kt`, `LoggedSetEntity.kt`, `PlaylistExerciseEntity.kt`, `SettingsEntity.kt`, `WorkoutDao.kt`, `data/WorkoutRepository.kt`, `WorkoutJournalApp.kt`, `AppDatabaseTest.kt`

Do:
- `workout_exercise`: `id`, `workoutId` (cascade), `exerciseId` (restrict), `position`, `plannedSets`, `plannedReps?`, `plannedWeightGrams?`, `restSeconds?`. Unique on (`workoutId`, `exerciseId`), index on `exerciseId`.
- `logged_set.sequence INTEGER NOT NULL DEFAULT 0` (the entity declares the same default), numbered from 1 per workout by `rowid`. `settings.exerciseListVersion INTEGER`, nullable. Drop the two indexes.
- `MIGRATION_1_2`, a Room 3 `Migration` (its `migrate` is a suspend function on `SQLiteConnection`), added to the app's database builder. No destructive fallback.
- `lastSet` and `sets` order by `sequence`. `logSet` saves the workout's highest plus one.

Tests, first: build a version 1 file by running the SQL in `1.json` (tables, indexes, `room_master_table` and `user_version`), with rows in every table and sets of two workouts mixed together. Open it through Room with the migration: every row is unchanged, sequences are right, and Room accepts the schema. Undo follows `sequence` when `rowid` and `loggedAt` disagree.
Done when: tests pass and `git diff` shows `1.json` untouched.
Review: yes

## Task 2: Rules
Files:
- Create: `domain/VolumeGoal.kt`, `domain/OpenWorkout.kt`, `domain/Rest.kt`, a test file for each
- Modify: `domain/PlannedExercise.kt`, `PlannedExerciseTest.kt`

Do: plain Kotlin.
- `volumeGoal(volumeGrams, earlierVolumes): VolumeGoal`: the live level (from `rateWorkout`, so it always equals the saved one), the bar's fraction, and one of `NeedsMore(finished)`, `ToUsual(grams)`, `ToBest(grams)`, `MatchesBest`, `NewBest`. No level before the first set.
- Kilogram text: volume rounds to the nearest kg, distances round up.
- `isStale(lastActivity, now)`: over 12 hours; false if the clock moved back.
- `nextUnfinished(exercises, currentId)`: wraps; null when all are done. `setsLeft(exercises)`.
- `swapSplit(plannedSets, loggedSets)`: sets kept by the old exercise and given to the new one.
- `Plan` gets `restSeconds: Int?` (null is the default), `withRest`, `longerRest()`, `shorterRest()`: steps of 15, 0 to 600. `restLength(exerciseRest, defaultRest)`.

Tests, first: the pull day example; 2 and 3 earlier workouts; usual equal to best; every edge between goals; a distance of 1 g; exactly 12 hours; extra sets don't count as sets left; rest at both ends and from the default.
Done when: tests pass.
Review: no

## Task 3: Start, finish, discard, delete
Files:
- Modify: `data/WorkoutRepository.kt`, `data/PlaylistRepository.kt`, `data/db/WorkoutDao.kt`, `data/db/PlaylistDao.kt`, `domain/Workout.kt`, `ui/playlists/PlaylistViewModel.kt`, `PlaylistScreen.kt`, `strings.xml`, their tests and `FakePlaylistRepository.kt`
- Create: `FakeWorkoutRepository.kt` (test)

Do:
- `start(playlistId): StartResult`: `Started(workoutId)` (new, or already open for this playlist), `OtherOpen(workoutId, playlistName)`, or `CannotStart` (empty or deleted). Copies the playlist's exercises into `workout_exercise`. Drops an open workout without sets first.
- `finishAndStart(openWorkoutId, playlistId): StartResult`, one transaction, sharing `finishOpen`.
- `finish`: the end time is the last set's when the workout is stale, else now.
- `discard(workoutId)`, `discardIfEmpty(workoutId)`: both do nothing to a finished workout.
- `openWorkout: Flow<OpenWorkout?>` with id, playlist name, date, last activity and set count. `lastFinished: Flow<FinishedSummary?>` with playlist name and volume.
- `preFill` reads the plan from `workout_exercise`.
- `PlaylistRepository.delete(id): Boolean`: false if its open workout has sets; drops an empty one. The delete dialog shows the spec's message.

Tests, first: each `StartResult`; the copy keeps order, plan and rest; editing the playlist afterwards changes nothing in the workout; finish-and-start failing partway leaves the old one open and the rotation unmoved; stale and fresh end times; discard with and without sets; every delete case.
Done when: tests pass.
Review: yes

## Task 4: Today's list, corrections, body weight
Files:
- Modify: `data/WorkoutRepository.kt`, `data/ExerciseRepository.kt`, `data/db/WorkoutDao.kt`, `data/db/SettingsDao.kt`, their tests and fakes

Do:
- `workout(id): Flow<WorkoutDetail?>`: playlist name, date, body weight, earlier volumes, and each exercise with name, share, plan, rest, today's sets and last time's sets. Null once finished or gone.
- `logSet(workoutId, exerciseId, setNumber, weightGrams, reps): Boolean`: false, saving nothing, if that isn't the next number. The exercise must be in today's list.
- `correctSet(setId, weightGrams, reps)`: those two columns only, in an unfinished workout.
- `addExercises(workoutId, exerciseIds, shares): Boolean`, `swapExercise(workoutId, oldId, newId, shares): Boolean`, `removeExercise(workoutId, exerciseId): Boolean`. Save answered shares and refuse unknown ones, sharing that code with `addToPlaylist`. Keep positions free of duplicates.
- `setBodyWeight(grams)`: one transaction, a single-column update in `SettingsDao` (the body-weight part of P06) plus the open workout's sets. 20 to 300 kg.

Tests, first: the same set number twice saves one; a correction keeps number, sequence, share and time, and changes the total; swap with none, some and all sets logged; swap for one already there; a failed swap changes nothing; remove refused with sets logged or as the last one; body weight leaves finished workouts, rest, unit and the rotation marker alone, and works with no settings row.
Done when: tests pass.
Review: yes

## Task 5: Workout screen
Files:
- Create: `ui/navigation/WorkoutKey.kt`, `ui/workout/WorkoutScreen.kt`, `WorkoutViewModel.kt`, `SetText.kt`, `VolumeHeader.kt`, icons, `WorkoutViewModelTest.kt`, `SetTextTest.kt`
- Modify: `ui/navigation/Navigator.kt`, `NavigatorTest.kt`, `ui/AppShell.kt`, `di/AppModule.kt`, `AppModuleTest.kt`, `ui/playlists/PlaylistScreen.kt`, `PlaylistViewModel.kt`, `strings.xml`

Do:
- `WorkoutKey(workoutId)`. `Navigator.openWorkout(id)` does nothing if a workout is already on top; `closeWorkout()` removes it from every stack and shows Home.
- Everything in the spec's "The workout screen" except **Add a set** and the three-dot menu. Reuse the F03 number field and step buttons; move them to `ui/components/` if needed.
- Edited numbers are kept per exercise in the ViewModel. Ignore Log while saving and for 500 ms after.
- A null workout closes the screen once. Down arrow and Back leave, then `discardIfEmpty`, in the same queue as the sets.
- **Start workout** on the playlist page for `Started`; task 6 adds the question.
- Until task 7, body-weight exercises can't be logged without a saved body weight; the button is disabled.

Tests, first: pre-fill on opening, after logging and after switching; blank weight and reps; slow save with a double tap; failed save keeps the numbers; leaving while the first set saves keeps the workout; next and finish buttons; undo switches exercise; which exercise shows on reopening; every set text.
Done when: on `Workout_Test`, a filled Push day can be logged and finished from its page.
Review: no

## Task 6: Starting from everywhere
Files:
- Create: `ui/workout/StartWorkout.kt` (the state holder and the question), `ui/home/HomeCard.kt`, `StartWorkoutTest.kt`
- Modify: `ui/home/HomeScreen.kt`, `ui/playlists/PlaylistsScreen.kt`, `PlaylistsViewModel.kt`, `PlaylistScreen.kt`, `PlaylistViewModel.kt`, `data/PlaylistRepository.kt` and `data/db/RotationDao.kt` (`RotationEntry` gets the playlist id and exercise count), `strings.xml`, tests

Do: one state holder used by both playlist ViewModels, so the question is written once. Home's card with its three buttons and the "Last workout" line. New wording on History.

Tests, first: `OtherOpen` asks, and each answer; a double tap starts once; a failed start says so; the card for next, unfinished, empty and no rotation; nothing shows before the data has loaded.
Done when: on `Workout_Test`, trial step 6 works.
Review: no

## Task 7: Corrections, extra sets, body weight, finishing
Files:
- Create: `ui/workout/SetPanel.kt`, `BodyWeightDialog.kt`, `WorkoutDialogs.kt`
- Modify: `ui/workout/WorkoutScreen.kt`, `WorkoutViewModel.kt`, `WorkoutViewModelTest.kt`, `strings.xml`

Do: tap a logged set to correct it; **Add a set**; the body-weight question and line; the finish, discard and 12-hour questions; **Discard workout** in the three-dot menu.

Tests, first: a correction updates untouched numbers but not edited ones; an extra set, a second one, and undoing it; body weight asked once, cancelled, then changed; finish with sets left, none left and none logged; discard asks twice; stale asks once, **Keep going** doesn't ask again, stale without sets is dropped.
Done when: on `Workout_Test`, trial steps 2, 3, 7 and 8 work.
Review: no

## Task 8: Swap and add for today
Files:
- Modify: `ui/playlists/PickerViewModel.kt`, `PickerScreen.kt`, `ui/navigation/PlaylistKeys.kt`, `ui/AppShell.kt`, `di/AppModule.kt`, `ui/workout/WorkoutScreen.kt`, `WorkoutViewModel.kt`, `strings.xml`, tests

Do: the picker takes a target: a playlist, today's list, or a swap. The target says which exercises are already there, how many can be ticked (a swap: one, and ticking another replaces it) and how to save. The **+** button and the menu's swap and remove. After a swap the new exercise is shown.

Tests, first: F03's picker tests pass with only the constructor changed; add keeps the ticked order; a swap ticks one; unknown share asks; a double tap swaps once; a failed save keeps the tick.
Done when: on `Workout_Test`, trial step 4 works, including after killing the app.
Review: no

## Task 9: Reopen after the splash
Files:
- Create: `ui/LaunchViewModel.kt`, `LaunchViewModelTest.kt`
- Modify: `MainActivity.kt`, `ui/splash/SplashHost.kt`, `ui/AppShell.kt`, `di/AppModule.kt`

Do: read the open workout during the splash; hold the splash up to 2 seconds past its minimum; then build the app with the workout on top of Home, or Home. A launch restored by Android keeps its own saved screens and doesn't open it again. Leave room for F06, which also waits for Home's data.

Tests, first: open, none, failing, slower than 2 seconds.
Done when: on `Workout_Test`, swiping away and reopening returns to the workout without showing Home; "Don't keep activities" never shows two workout screens; cold start isn't slower than `main`.
Review: no

## Task 10: Rest timer
Files:
- Create: `ui/workout/RestTimer.kt`, `RestTimerTest.kt`
- Modify: `ui/workout/WorkoutViewModel.kt`, `WorkoutScreen.kt`, `ui/playlists/ExercisePanel.kt`, `PlaylistViewModel.kt`, `data/PlaylistRepository.kt`, `data/PlaylistEntries.kt`, `data/db/PlaylistDao.kt`, `di/AppModule.kt`, `strings.xml`, tests

Do:
- `RestTimer`, one for the app: `start(length, next)`, `stop()`, and a `StateFlow` holding the end time. Count from the time since the phone started, not the clock. It calls a `RestAlarm` interface (`set`, `cancel`) that does nothing until task 11.
- If the app was closed mid-rest, work out what is left from the last set's time.
- The rest row with **Skip**. The panel's Rest row, saved with the plan by `PlanSaver`; `savePlan` now writes `restSeconds` too.

Tests, first: starts, restarts, skip, undo, finish and discard; "Off"; not after the last set; an exercise's own length; still right after the app was away; fast taps in the panel end on the last value.
Done when: on `Workout_Test`, the countdown is right after a minute in another app.
Review: no

## Task 11: Rest notification
Files:
- Create: `notification/AndroidRestAlarm.kt`, `notification/RestReceiver.kt`, icon
- Modify: `AndroidManifest.xml`, `di/AppModule.kt`, `ui/workout/WorkoutScreen.kt`, `WorkoutJournalApp.kt`, `strings.xml`

Do:
- `setExactAndAllowWhileIdle` with `ELAPSED_REALTIME_WAKEUP` and a broadcast to `RestReceiver` (not exported). Permissions: `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM` up to API 32, `POST_NOTIFICATIONS`, `VIBRATE`. If exact alarms aren't allowed, use `setAndAllowWhileIdle`.
- Two channels: a silent countdown (low importance, `setUsesChronometer` counting down, `setTimeoutAfter`) and "Rest is over" (high importance, vibration, no sound). With the app in view, vibrate without a notification.
- Tapping opens the app as the launcher does, without a second copy of the activity.
- Ask for the permission after the first set that starts a rest. Don't ask if `shouldShowRequestPermissionRationale` is true: it was refused.
- Lint may flag `USE_EXACT_ALARM`; suppress only that, with the reason from the spec.

Tests: none new beyond task 10's; Android calls are checked on the device.
Done when: on `Workout_Test`, the alert comes on time with the screen off, with the app swiped away, and several rests in a row under `adb shell dumpsys deviceidle force-idle`; refusing the permission breaks nothing. Record how late each was.
Review: no

## Task 12: Check it all and hand over
Files:
- Modify: `docs/design/APP_FLOW.md`, `tracker/`, this plan's top block

Do:
- `APP_FLOW.md`: swap and add, corrections, extra sets, rest, starting and leaving rules in short, pointing to the spec; the data model gets the workout's exercise list and set order. Include the refused delete of a playlist with an unfinished workout.
- On `Workout_Test`: install over a build from `main` with playlists in it, then the whole trial checklist; then 320 dp width, TalkBack on the workout screen, the app killed on every new screen, and the clock moved back mid-workout.
- Run all four checks. Record in Progress what was and wasn't checked.

Tests: none new, unless a check finds a bug; then a failing test first.
Done when: the tracker says "ready to try", with the spec's trial checklist and a reminder to install over the current app without clearing data.
Review: no
