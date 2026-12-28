## >>> WHERE WE LEFT OFF (2026-12-28) <<<
Branch: `feat/own-exercise-edit`, pushed, draft PR #27 against `main`.
State: all tasks and review fixes done, reviewed at 264b337, all four checks green, 1457 tests. `assembleRelease` and the walk not rerun since the last fix.
NEXT: user trial, then `/freya:review-ship F14`. P145 is the first follow-up.

**Try it:** `./gradlew installRelease` with `ANDROID_SERIAL` set to the phone, then the spec's trial checklist. No database or cloud format change.

**Walked on `Workout_Test`:** trial steps 1 to 8 and all six failure cases passed. Closing right after Delete or Save gave the whole change each time, so a stop before the write landed was not seen. The walk's exercises, playlists and workouts were deleted afterwards; no trigger is left.
**Not checked:** the merge cases on a device, playlists that can't be read on a device, TalkBack, a swap or a past workout in the picker.
**Off the spec:** with one playlist the question says "taken out of it".
**After the final review:** a past set is read with its own share (spec decision 11, R11). Trial step 9 passed on `Workout_Test`.
**Still across body weight use:** the lift page's chart, best set and estimate; a playlist's planned weight.

# Own exercise edit plan
Spec: [own exercise edit design](../specs/2026-12-28-own-exercise-edit-design.md). Execution: main session, 6 tasks in order. Read the spec first; decisions and risks (R1 to R10) are there and not repeated here.

Every task is one commit with all four checks in `CLAUDE.md` passing. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`.

**Rules for every task**
- No database version, cloud format or `firestore.rules` change, no new library. If one seems needed, stop and park.
- For each risk a task covers: make the spec's break, see the test fail, undo it, and note it in the commit body or the block above.
- `Workout_Test` only, with `ANDROID_SERIAL=<emulator serial>` on the same line. Never clear the app's data, uninstall or sign out.
- Stage files by name. `.DS_Store`, `design-export/` and `docs/design/*.zip` are the user's.

## Task 1: Saving an edit
Files: modify `data/ExerciseRepository.kt`, `data/db/ExerciseDao.kt`, `FakeExerciseRepository.kt`, `ExerciseRepositoryTest.kt`, `SyncMarksTest.kt`, `ResultRepositoryTest.kt`

Do:
- `ExerciseRepository.editOwn(id, name, muscle, sharePercent: Int): NameCheck?`: null, changing nothing, if it is deleted or missing; refused (`require`) for a built-in one; otherwise the check, where `Ok` means saved. An unchanged name skips the check; else `checkName` against the other visible names.
- `ExerciseDao.edit(...)`: one `UPDATE` of name, muscle and share only, `WHERE id = :id AND isCustom = 1 AND hiddenAt IS NULL`. Wrapped in `sync.markingChange(EXERCISE, …)` inside one write transaction.

Tests, first: R8, R9, R10 (all but the merge case), the edit halves of R2 and R3; share outside 0 to 100; the new name in a finished workout, `lift` and `lifts`; the new muscle in `muscleSets`.
Done when: checks pass. Review: yes

## Task 2: Deleting, and keeping it deleted
Files: modify `data/ExerciseRepository.kt`, `data/db/ExerciseDao.kt`, `data/db/PlaylistDao.kt`, `data/AddToList.kt`, `data/WorkoutRepository.kt`, `FakeExerciseRepository.kt`, `ExerciseRepositoryTest.kt`, `SyncMarksTest.kt`, `TodaysListTest.kt`, `WorkoutRepositoryTest.kt`, `PastWorkoutRepositoryTest.kt`, `AddPastWorkoutTest.kt`

Do:
- `ExerciseRepository.deleteOwn(id)`: one write transaction; refused for a built-in one, nothing if already deleted or missing; sets `hiddenAt`, marks the exercise, then removes it from each visible playlist that holds it through `markingChange(PLAYLIST, …)`. Positions may keep a gap, as `removeExercise` leaves.
- `ExerciseRepository.playlistsWith(id): List<String>`: names of visible playlists, A to Z.
- `ExerciseRepository.exercise(id): Exercise?`, deleted ones too, for the swap's starting filter (task 5).
- `appendNew` leaves deleted exercises out of what it adds; `swapExercise` returns false for a deleted `newId` before it changes anything. `PastWorkoutRepository.add` stays as it is: a draft that holds a deleted exercise still saves.

Tests, first: R1, R7, the delete halves of R2, R3 and R9, and R6 without the merge: with the exercise deleted during an unfinished workout, log both kinds, correct, undo, note, swap out, remove, finish, discard; then `addSet`, `correctSet` and `removeSet` on the finished one; a draft with it saves; a deleted name is reused and has no `lastTimeSets`; the unfinished workout's playlist left empty.
Done when: checks pass. Review: yes

## Task 3: The merge
Files: modify `data/cloud/Merge.kt`, `data/db/PlaylistDao.kt`, `SyncMergerTest.kt`

Do:
- A step in `Merge.run` after every item is taken and phone-only ones are marked, before `numberPlaylists()`: for each visible playlist, remove the entries whose exercise is hidden, and `mark` the playlist if any was removed. One DAO query returning the number removed.
- `renames` and the numbering stay as they are.

Tests, first: R4, R5, the merge part of R6, the merge case of R10, and every row of the spec's merge table; a failure in the new step leaves every table as it was.
Done when: checks pass. Review: yes

## Task 4: Editing in the picker
Files: modify `ui/playlists/PickerViewModel.kt`, `ui/playlists/PickerScreen.kt`, `ui/playlists/OwnExerciseSheet.kt`, `PickerViewModelTest.kt`, `strings.xml`

Do:
- `PickerUiState.canChangeOwn`: false for `PickerTarget.Past`. A row with `isCustom` then gets an `OverflowMenu`, outside the row's `toggleable`, so it works on "Added" rows and isn't merged into them.
- `OwnForm` gets what is being edited (null when creating) and the answer to go back to when the share question is cancelled. `editOwn(id)` opens it filled in; `saveOwn` creates or edits. Null from the repository closes the sheet. A share unknown on the exercise starts unanswered.
- The sheet's title, button and the "new sets only" line follow the form. Editing doesn't tick or untick.

Tests, first: opens filled in; saves once on a double tap; taken, blank and failed keep the sheet and text; cancel of the share question restores the old percent, and still clears it when creating; filter cleared only if the new muscle isn't in it; no menu for a past workout; the ticks stay.
Done when: checks pass, and an edit works on `Workout_Test`. Review: no

## Task 5: Deleting in the picker
Files: modify `ui/playlists/PickerViewModel.kt`, `ui/playlists/PickerScreen.kt`, `PickerViewModelTest.kt`, `strings.xml`

Do:
- `askDelete(id)` reads `playlistsWith`, then sets `deleting: DeleteQuestion(id, name, playlists)`; `cancelDelete()`, `delete()` on `appScope`. Deleting unticks it and drops its share.
- `Confirmation` with question and message. The list of names is a small function with its own test: one, two, five, and more than five.
- `PickerViewModel.swapped` uses `exercises.exercise(id)`, so swapping out a deleted exercise keeps its filter and headings.

Tests, first: the question's names; failed read asks nothing and says so; failed delete keeps it and its tick; success unticks; double tap deletes once; **Add** is off while deleting; the swap of a deleted exercise.
Done when: checks pass, and a delete works on `Workout_Test`. Review: no

## Task 6: Docs, checks and the walk
Files: modify `docs/design/APP_FLOW.md`, this plan, `tracker/`

Do:
- `APP_FLOW.md`: under **Exercise picker**, replace "It can't be renamed or deleted yet." with the menu, what an edit changes and what deleting does, linking the spec; one line under During a workout for a deleted exercise.
- All four checks and `assembleRelease`.
- `Workout_Test`: save a copy of the database, then the spec's trial checklist and **Failure cases**, on exercises made for it. Triggers go in as in the earlier walks and are dropped after.
- Write the Try-it notes and what wasn't checked in the block above.

Done when: checks pass, the failure cases hold, no trigger is left, and the branch is ready to try. Review: no

## Where each risk is caught
R8, R9, R10: task 1. R1, R7: task 2. R2, R3: tasks 1 and 2. R6: tasks 2 and 3. R4, R5: task 3. R2 again on the emulator: task 6.
