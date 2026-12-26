## >>> WHERE WE LEFT OFF (2026-12-26) <<<
Branch: feat/playlists (local, not pushed; includes main up to PR #4)
State: tasks 1 to 5 of 7 done, plus P10 (`seed()` runs on `Dispatchers.IO` itself). All four checks pass.
Note: `checkName` has no "own name" argument, so a rename leaves that name out of `taken`. Change a `Plan` only through its `with*`, `heavier` and `lighter` functions. `parseKg` returns null for empty text, so check for empty first.
NEXT: task 6. Saves that must outlive a screen run on the app `CoroutineScope` from Koin (main thread). `ShareQuestion(onAnswer, onCancel)` is ready to reuse.
Task 7 still to check: TalkBack, 320 dp, large text on the share and rename dialogs, rotation with a dialog open.
For task 6: catch a failing `loadBuiltIn()`, and don't offer "Create an exercise" while the list is empty (a built-in name could be taken twice); test that.
A real phone is on adb: set `ANDROID_SERIAL` to the emulator before any `installDebug` or `adb` command.

# Playlists plan
Spec: [playlists design](../specs/2026-12-26-playlists-design.md). Execution: subagent-driven (7 tasks), in order, one at a time. Read the spec first: exact copy, limits and lists are there and not repeated here.

Every task is one commit, and all four checks in `CLAUDE.md` must pass. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`, unless they say otherwise.

**Rules for every task**
- No database schema change: `app/schemas/.../1.json` must not change. If one seems needed, stop and ask.
- The only new library is `io.insert-koin:koin-compose-viewmodel` (version from `koin-bom`, 4.2.2). No icon library: draw icons as vector files in `res/drawable`, traced from the mockups.
- No `@Upsert` (see Gotchas).
- ViewModels expose one `uiState: StateFlow` and never send events. A result such as "playlist created" is a field in the state; the screen acts on it, then tells the ViewModel it is handled. Taps that only navigate call the navigator.
- All text goes in `strings.xml`, counts as plurals. Icon-only buttons have a spoken label and are at least 48 dp. No orange.

## Task 1: Rules
Files:
- Create: `domain/Names.kt`, `domain/ExerciseSearch.kt`, `domain/PlannedExercise.kt`, `domain/StarterPlaylists.kt`, a test file for each
- Modify: `domain/Rotation.kt`, `RotationTest.kt`

Do: plain Kotlin, no Android or Room imports.
- `checkName(typed, taken: List<String>): NameCheck`: `Ok(name)` trimmed, `Blank`, `TooLong` or `Taken(existing)`. Compare with `lowercase(Locale.ROOT)`. Used for playlists and own exercises.
- `Exercise(id, name, muscle, sharePercent: Int?, isCustom)` and `searchExercises(all, query, muscle: String?, yours: Set<String>, common: Set<String>): List<Exercise>`: spec order in groups, A to Z inside each. Matching ignores capitals, hyphens and spaces; every typed word must be somewhere in the name, so "pull up", "pullup" and "bench dumbbell" all work.
- `Plan(sets, reps: Int?, weightGrams: Long?)` with the spec's limits, the default (3, 10, blank), the weight steps (2,500 g; + from blank gives 2,500; never below 0), and `parseKg(text): Long?`, which accepts a point or a comma.
- `StarterPlaylists`: the three starter playlists and the 40 common exercises, held by exercise **id** with the name in a comment.
- `nextAfterRemovingPlaylist(items, nextId, playlistId): String?`: if the next item is that playlist's, the first later item of a different playlist, wrapping; null if none is left.

Tests, first:
- Names: spaces, blank, 40 and 41 characters, same name in other capitals, renaming to its own name in other capitals.
- Search: the three examples above, muscle filter, group order with and without a query, no match.
- Plan: each limit, steps from blank and at 0, "62.5", "62,5" and "abc".
- Starters: every id exists in `exercises.json` with the spec's name; 15 starters, 40 common; every starter has a known share.
- Rotation: the playlist is next, isn't next, repeats, is the only one, is last.

Done when: tests pass.
Review: no

## Task 2: Save playlists and the rotation
Files:
- Create: `data/PlaylistRepository.kt` (interface and Room implementation), `PlaylistRepositoryTest.kt`
- Modify: `data/db/PlaylistDao.kt`, `data/db/RotationDao.kt`, `di/AppModule.kt`, `AppModuleTest.kt`

Do:
- `playlists: Flow<List<PlaylistSummary>>` (id, name, exercise count, in rotation or not), visible only, in rotation order (first place counts), then A to Z.
- `rotation: Flow<List<RotationEntry>>` (item id, playlist name, isNext). Read the marker in the same query, so the screen never sees a half-changed rotation.
- `playlist(id): Flow<PlaylistDetail?>`: null once hidden. Exercises in order with their name, share and plan.
- `create(name): CreateResult` (the new id, or the `NameCheck` problem) and `rename(id, name)`: names are checked inside the transaction, against visible playlists.
- Creating adds the playlist at the end of the rotation. If the rotation was empty, it becomes next.
- `createStarters(filled: Boolean): Boolean`: in one transaction, false and no change if a visible playlist exists. When filled, call `ExerciseSeeder.seed()` first, outside the transaction.
- `delete(id)`: in one transaction, hide it, remove all its rotation items, move the marker with `nextAfterRemovingPlaylist`.
- `move(playlistId, exerciseId, up)`: swaps with its neighbour inside a transaction; does nothing at the ends.
- `savePlan(playlistId, exerciseId, plan)` updates only the plan columns; `removeExercise(playlistId, exerciseId)`.

Tests, first:
- Create, rename, a taken name, a deleted playlist's name reused.
- Rotation: first and second playlist; delete the next one, another one, a repeated one, the only one; create again after deleting them all.
- Deleting a playlist keeps its finished workouts.
- Starters: filled on an empty database, empty ones, twice gives three playlists, a failure partway leaves nothing.
- Move up and down, at both ends, and after a removal; plan saved and read back; `restSeconds` untouched.

Done when: tests pass and the schema file is unchanged.
Review: yes

## Task 3: Save exercises
Files:
- Create: `data/ExerciseRepository.kt` (interface and Room implementation), `ExerciseRepositoryTest.kt`
- Modify: `data/db/ExerciseDao.kt`, `data/db/PlaylistDao.kt`, `di/AppModule.kt`, `AppModuleTest.kt`

Do:
- `exercises: Flow<List<Exercise>>`, not hidden. `usedIds: Flow<Set<String>>`, exercises in any visible playlist.
- `loadBuiltIn()`: calls the seeder, for the picker's **Try again**.
- `addToPlaylist(playlistId, exerciseIds, shares: Map<String, Int>)`: one transaction. Saves the answered shares, then adds at the end in the given order with the default plan. Skips exercises already there. Refuses all of it if any share is still unknown.
- `createOwn(name, muscle, sharePercent): CreateResult`: equipment "other", `isCustom` true, name checked against all visible exercises. Move `CreateResult` somewhere shared.
- `setShare(exerciseId, percent)`: updates that column only; 0 to 100.

Tests, first: order kept; duplicates skipped; an unknown share refuses everything and saves nothing; answered shares are saved; a failure partway changes nothing; seeding again keeps an answered share; an own exercise with a built-in's name is refused; changing a share leaves logged sets as they were; an exercise only in a deleted playlist isn't "used".
Done when: tests pass and the schema file is unchanged.
Review: yes

## Task 4: First launch and the Playlists tab
Files:
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `di/AppModule.kt`, `ui/AppShell.kt`, `ui/theme/Type.kt`, `res/values/strings.xml`
- Create: `ui/navigation/PlaylistKeys.kt`, `ui/playlists/PlaylistsScreen.kt`, `PlaylistsViewModel.kt`, `FirstPlaylist.kt` (the two buttons and the prompt), `NameDialog.kt`, `ui/home/HomeScreen.kt`, `ui/components/ScreenColumn.kt`, icons, `PlaylistsViewModelTest.kt`

Do:
- `PlaylistKey(id)` in `PlaylistKeys.kt`. `AppShell` shows the tab bar only when the current stack is at its first screen. The bar must not flash or shift when it returns.
- Move `EmptyTab`'s insets, scrolling and `TabBarClearance` into `ScreenColumn` and use it for all three tabs.
- `PlaylistsViewModel` serves both tabs: Loading (shows only the title), None, or Playlists with the rotation. Home shows the offer for None and "No workouts yet" otherwise.
- Creating from Home or Playlists selects the Playlists tab, then opens the new page. The shortcut selects the Playlists tab.
- Ignore a second tap while a save is running. A failed save keeps the typed name and shows "Couldn't save. Try again."
- The playlist page is only a back arrow and the name for now; task 5 fills it.

Tests, first: Loading before data, never None first when playlists exist; None after the last delete; create, taken name, failed save keeps the text; double tap creates once; the prompt's two answers and dismissing.
Done when: on `Workout_Test`, a fresh install offers both choices, both prompt answers work, and **+** opens the new page.
Review: no

## Task 5: Playlist page and exercise panel
Files:
- Create: `ui/playlists/PlaylistScreen.kt`, `PlaylistViewModel.kt`, `ExercisePanel.kt`, `ShareQuestion.kt`, `PlanText.kt`, icons, `PlaylistViewModelTest.kt`, `PlanTextTest.kt`
- Modify: `di/AppModule.kt`, `WorkoutJournalApp.kt`, `ui/AppShell.kt`, `strings.xml`

Do:
- The page as in the spec: plan text, arrows (dimmed at the ends, "Move Pull-up up" for screen readers), three-dot menu with rename and delete, both confirmations. No Start button and no "Add exercise" yet.
- When the playlist becomes null after a delete, the page goes back once.
- The panel edits a draft. Changes go through one queue that always saves the newest whole plan last. Run saves in an app-wide `CoroutineScope` from Koin, not `viewModelScope`, so leaving at once doesn't lose the last one. On failure the draft returns to what is saved, with the message.
- Typing a number: digits keyboard, applied on Done or when the field loses focus or the panel closes; out-of-range values go to the nearest limit; an empty weight means blank; an empty sets or reps returns to the old value.
- `ShareQuestion` offers the spec's five choices and has a cancel. The panel's **Change** and task 6 both use it.

Tests, first: every plan text in the spec, plus "1 set" and "62.5 kg"; ten fast taps with slow saves end on the last value; leaving mid-save still saves; a failed save restores the draft; typed values at each limit; delete closes the page; cancelling the share question changes nothing.
Done when: on `Workout_Test`, trial steps 5 to 7 work with a filled starter playlist.
Review: no

## Task 6: Exercise picker
Files:
- Create: `ui/playlists/PickerScreen.kt`, `PickerViewModel.kt`, `OwnExerciseSheet.kt`, icons, `PickerViewModelTest.kt`
- Modify: `ui/navigation/PlaylistKeys.kt` (`PickerKey(playlistId)`), `ui/playlists/PlaylistScreen.kt` (**Add exercise**), `di/AppModule.kt`, `ui/AppShell.kt`, `strings.xml`

Do:
- `LazyColumn` with stable keys. Search runs on a background dispatcher; only the newest search counts.
- Ticks are an ordered list in the ViewModel, with the answered shares beside them. Unticking forgets the answer.
- Fix the "yours" set when the picker opens, so rows don't jump. An exercise created here joins it.
- **Add 4 exercises** stays visible above the keyboard, and is hidden at zero. After adding, go back once.
- The own-exercise form opens in the picker, so its result needs no passing between screens. Muscles come from the list, not a hard-coded copy.
- Empty list: **Try again**. No match: offer to create it.

Tests, first: ticks survive a search and a filter, and keep their order; unknown share asks, cancel leaves it unticked, an answer ticks it; already-added can't be ticked; an own exercise comes back ticked; double tap on Add adds once; a failed save keeps the ticks; an empty list then **Try again**.
Done when: on `Workout_Test`, trial steps 3 and 4 work, and scrolling and typing feel smooth.
Review: no

## Task 7: Check it all and hand over
Files:
- Modify: `docs/design/APP_FLOW.md`, `tracker/`, this plan's top block

Do:
- `APP_FLOW.md`: add the picker, first launch, exercise panel, and rename and delete rules in short, pointing to the spec. Remove F03 from "Still to design".
- On `Workout_Test`: the whole trial checklist from a fresh install; then the largest text size with the keyboard open on every form, 320 dp width, phone rotation in the picker and panel, back from each screen, and the app killed on a playlist page. Install over a build from `main` once. Count `exercise` rows after a filled shortcut tapped as early as possible.
- Run all four checks. Record in Progress what was and wasn't checked.

Tests: none new, unless a check finds a bug; then a failing test first.
Done when: the tracker says "ready to try", with the spec's trial checklist for the user and a warning that step 1 erases the app's data.
Review: no
