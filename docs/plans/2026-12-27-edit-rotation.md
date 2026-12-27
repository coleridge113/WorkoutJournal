## >>> WHERE WE LEFT OFF (2026-12-27) <<<
Branch: `feat/edit-rotation`, local only. State: all tasks done, checks green (560 tests). NEXT: user trial.
On `Workout_Test`: add, repeat, make next, drag, ✕, kept after a restart, both empty states, **Edit rotation** from Home with Back to Playlists, and a finish moving the rotation on. Not checked: quick repeated taps (trial step 3), removing one copy of a repeat on screen (step 4 is covered by tests), a failed save, edge scrolling with a long list, long names, back swipe, TalkBack, a real phone.
From the task 2 review, for Review & ship: the "add after a removal" database test can't catch a count-based position (remove two places first); the fake's `create` and `delete` reset `showRotation`; place-removal and position-write loops are duplicated.

# Edit rotation plan
Spec: [edit rotation design](../specs/2026-12-27-edit-rotation-design.md). Execution: main session, 5 tasks in order. Read the spec first: copy and rules are there and not repeated here.

Every task is one commit, and all four checks in `CLAUDE.md` must pass. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`, unless they say otherwise.

**Rules for every task**
- No schema change (`app/schemas/` stays untouched) and no new library. If either seems needed, stop and ask.
- A place in the rotation is always named by its `itemId`, never by its playlist.
- One `uiState: StateFlow` per ViewModel, no events. Text in `strings.xml`. Orange only for volume.
- Reread `AppShell.kt`, `HomeCard.kt` and `PlaylistsScreen.kt` before editing: F06's review may have changed them, and the user tunes the animations in `AppShell.kt`.
- Emulator checks: happy path only. A real phone may be on adb, so set `ANDROID_SERIAL` to the emulator first.

## Task 1: What's coming up
Files: modify `domain/Rotation.kt`, `RotationTest.kt`

Do: `comingUp(rotation: List<RotationEntry>, count: Int = 6): List<String>`, the playlist names starting with the next one and going round again. If none is marked next, start with the first.

Tests, first: the spec's Push, Pull, Legs example; the last one is next; one place gives its name six times; a repeated playlist; eight places give six names; empty gives none.

Done when: checks pass. Review: no

## Task 2: Saving rotation edits
Files: modify `data/PlaylistRepository.kt`, `data/db/RotationDao.kt`, `FakePlaylistRepository.kt`, `PlaylistRepositoryTest.kt`

Do, on `PlaylistRepository`:
- `addToRotation(playlistId)`: a new place at the end, after the highest position (removals leave gaps). Next if the rotation was empty. Does nothing if the playlist is deleted. Share the insert with the private `add(name)`.
- `removeFromRotation(itemId)`: uses the existing `nextAfterRemoving`. Does nothing if it is already gone.
- `reorderRotation(itemIds)`: uses `inOrder`, like `reorder`. "Next" is not touched.
- `makeNext(itemId)`: does nothing if the place is gone.
- Each runs in one write transaction, inside one new `Mutex` shared by all four, taken first (see Gotchas in `CLAUDE.md` for why).
- New DAO queries: delete by id, set position.
- The fake records each call, and follows its `gate`, `failing` and `publishing` switches. It must be able to hold repeated playlists.

Tests, first:
- Add: to the end, to an empty rotation, a repeat, a deleted playlist, after a removal in the middle.
- Remove: the next, the last while next, another one, the only one, one copy of a repeat (the other stays, and stays next), twice in a row.
- Reorder: "next" keeps its place's id; unknown ids ignored; places not listed go last.
- Make next: the second copy of a repeat; a removed place.
- Edits started together land in the order they were made. A remove that fails partway changes neither the list nor "next".
- After `makeNext`, finishing that playlist moves to the place after it (`WorkoutRepositoryTest`).

Done when: checks pass and `app/schemas/` is unchanged. Review: yes, data

## Task 3: The page's ViewModel
Files: create `ui/rotation/RotationViewModel.kt`, `RotationViewModelTest.kt`; modify `di/AppModule.kt`

Do:
- `RotationUiState`: `rotation: List<RotationEntry>?` (null while loading), `playlists` to add (id and name, A to Z ignoring capitals), `comingUp: List<String>`, `saveFailed`.
- `movePlace(fromId, toId)`, `saveOrder()`, `move(itemId, up)`, `remove(itemId)`, `add(playlistId)`, `makeNext(itemId)`.
- Copy the order handling from `PlaylistViewModel` (`order`, `moved`, `savingOrders`, `dropSavedOrder`). Don't extract a shared class now: note it for the next `/simplify` pass.
- Only a dragged order shows before it is saved. Other changes show when the database reports them. `comingUp` uses the shown order.
- Save through `save(appScope, ...)`, so leaving doesn't stop them. It is `internal` in `ui/playlists/Save.kt` and can be imported from there.
- Any new change clears `saveFailed`. `makeNext` on the next one saves nothing.

Tests, first: loading, then filled; add buttons A to Z and unmoved by a reorder; a drag updates `comingUp` before saving; two quick drags with slow saves keep the last; add, remove or make next while an order is saving; the page is left mid-save and the save still lands; a failed order goes back to the saved one; a failed add, remove and make next show the message; the first and last can't move past the ends; removing one copy of a repeat.

Done when: checks pass, including `AppModuleTest`. Review: no

## Task 4: The page, and Edit on Playlists
Files: create `ui/rotation/RotationScreen.kt`, `ui/navigation/RotationKey.kt`; modify `ui/AppShell.kt`, `ui/playlists/PlaylistsScreen.kt`, `NavigatorTest.kt`, `res/drawable/ic_close.xml` (new), `strings.xml`

Do:
- `RotationKey`: a serializable `data object`, shown in a `PushedPage` with `slideOutOnBack`, as `PlaylistKey` is. Back uses `goBackFrom`.
- One `LazyColumn` for the whole page, copying `PlaylistScreen`'s `ReorderableItem` rows, edge scrolling, haptic and screen reader actions. Rows are keyed by `itemId`; the other items need keys no id can be.
- Rows at least 60 dp, 18 dp corners, 8 dp apart; handle and ✕ 48 dp each. Add buttons in a `FlowRow`, 44 dp high.
- "Coming up" is a polite live region, except while a row is dragged.
- Rotation card: always shown when there are playlists. **Edit** is an underlined link, at least 44 dp. Move `ChangeLink` out of `HomeCard.kt` to `ui/components/` and use it for both. The card merges its text for screen readers, so keep the link outside the merged part.
- Empty card: the spec's line instead of the names.
- Edit opens with `navigateFrom(PlaylistsKey, RotationKey)`, so a double tap opens one page.

Tests: `NavigatorTest` for a double tap on Edit, and for Back from the page.

Done when: on `Workout_Test`, Edit opens the page, and drag, ✕, add and tap to make next all work and are kept after reopening. Review: no

## Task 5: Home with an empty rotation, docs, and final run
Files: modify `ui/home/HomeCard.kt`, `ui/home/HomeScreen.kt`, `ui/home/HomeViewModel.kt`, `ui/AppShell.kt`, `HomeViewModelTest.kt`, `strings.xml`, `docs/design/APP_FLOW.md`

Do:
- Add `HomeCardContent.EmptyRotation`. `cardFor` returns it when nothing is open and nothing is next, so `BottomSection.Card.content` is no longer nullable.
- Its **Edit rotation** button calls `navigator.showOn(PlaylistsKey, RotationKey)`.
- `APP_FLOW.md`: the Rotation rules, the Home, Playlists and Edit rotation screens, and the screen map (Home also leads to Edit rotation).
- Run all four checks. Walk trial steps 1, 2, 5 and 6 on `Workout_Test`. Update the top block with what was and wasn't checked.

Tests, first: change `with an empty rotation there is no card` to expect the new card; an unfinished workout still wins; no playlists still gives the offer.

Done when: checks pass and the branch is ready to try. Review: no

## Where each risk is caught
- Saves in the wrong order: tasks 2 and 3, trial step 3.
- The wrong copy of a repeated playlist: tasks 2 and 3, trial step 4.
- "Next" on a removed place: task 2 and its review.
- Adding a deleted playlist: task 2.
- A failed save: task 3.
- No way back with an empty rotation: task 5, trial step 5.
