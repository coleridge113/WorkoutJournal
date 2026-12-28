# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P44 | `MonthPage.totalGrams` copies `grid.totalGrams` | Home | Open | F06 review | Keep one |
| P45 | The heatmap's 6 dp gap is written in two files | UI | Open | F06 review | `GAP` in `MonthHeatmap.kt` and `WeekdayLetters` in `HeatKey.kt`; share it so letters stay over their columns |
| P46 | The large total's text style is defined on both Home and Finish | UI | Open | F06 review | One shared style that takes a size |
| P47 | Two small review findings on Home | Home | Open | F06 review | With a failed card read, today says "Nothing logged yet" despite an unfinished workout (`HomeViewModel`, `openOn = null`); a second failed **Try again** changes nothing on screen |
| P48 | Two weak or missing tests, and a fake that loses repeats | Tests | Open | F07 review | `adding after a removal in the middle still goes last` (`PlaylistRepositoryTest`) should remove two places first; no test gives the Playlists tab an empty rotation; `FakePlaylistRepository` `create` and `delete` reset `showRotation` |
| P49 | The rotation and playlist pages duplicate their reorder code | UI | Open | F07 review | Drag order handling in `RotationViewModel` and `PlaylistViewModel`; drag handle, lift and "Move up/down" actions in `RotationScreen` and `PlaylistScreen` |
| P50 | Repeated write steps in the data layer | Data | Open | F07 review | The position-writing loop in `reorder` and `reorderRotation`; "work out next, move the marker" in `removeFromRotation`, `delete` and `moveRotationOn` (`WorkoutRepository`) |
| P51 | The rotation page imports `save` from the playlists package | UI | Open | F07 review | Move `ui/playlists/Save.kt` somewhere shared |
| P52 | History repeats the tab screen padding | UI | Open | F08 review | `HistoryScreen.Page` copies the insets and padding of `ScreenColumn`; share them so titles stay aligned across tabs |
| P54 | `finishedByPlaylist()` has a misleading name | Data | Open | F08 review | It returns every finished workout, newest first; used by `records` and `history` (`ResultRepository`) |
| P55 | History keeps reading while its tab isn't showing | Data | Open | F08 review | `SharingStarted.Lazily` in `HistoryViewModel` re-runs the lifts query after every logged set; try `WhileSubscribed` |
| P57 | The body weight question is handled twice, and Cancel during a save hides a failure | UI | Open | F09 review | Ask, cancel and save are duplicated in `SettingsViewModel` and `WorkoutViewModel` |
| P58 | `key(unit)` around the weight box is repeated | UI | Open | F09 review | `Dials`, `SetPanel` and `ExercisePanel` |
| P59 | Three small leftovers of the unit work | UI | Open | F09 review | `kg` parameter names in `SetText.kt` carry either unit; reps and sets boxes pass a unit they never use; the comment at `Plan.kt:13` is over 100 characters |
| P60 | A failed read of the unit retries every second forever | Data | Open | F09 review | `LaunchViewModel`; also in the background |
| P61 | The default rest is read through two repositories | Data | Open | F09 review | `PlaylistRepository.defaultRestSeconds` and `SettingsRepository.settings` |
| P62 | A six-digit total breaks over two lines on Finish | Finish | Open | F09 review | "220,460 lb" at 360 dp wraps before the last digit; Home fits |
| P63 | Workout detail and History each write a date with the year and add ", new best" their own way | UI | Open | F11 review | The date choice is in `PastWorkoutScreen.Summary` and `WorkoutRow`; the suffix is added in two places. One helper for each |
| P64 | The back button is written out on five pages | UI | Open | F11 review | One shared composable |
| P65 | `HomeViewModel` also does all the month browsing | Home | Open | F11 review | Move the choice of month and day and the earlier-month reading into its own class |
| P66 | Leftovers around `Correction` | UI | Open | F11 review | One helper to build it from a `WorkoutSet`; its name and private `with`; `setCount()` and `nextNumber()` in `PastWorkoutViewModel` repeat `WorkoutPages.kt` |
| P67 | `PastWorkoutRepositoryTest` has helpers in the middle of the class | Tests | Open | F11 review | `finished()` nearly repeats the fixture's `bench()` |
| P68 | Small leftovers after a failed read or save | Home, Workout detail | Open | F11 review | An earlier month that can't load doesn't say which month it is; `delete()` keeps an old "Couldn't save" in the panel (`failed = false`, as in `remove()`); after a failed delete, turning the phone scrolls to the top again; no test for a failed removal followed by a failed re-read |
| P69 | No test for the unit fallback after a restore | UI | Open | F09 review | `MainActivity.kt` uses the last unit when `Ready.unit` is null; the launch tests only prove null is emitted. Move the choice into a small tested function |
| P70 | Replace the "Add a set" rows on Workout detail with a grey + beside each exercise name | Workout detail | Open | User design 2026-12-28 | Handoff in `docs/design/workout-detail-add-set-handoff.zip` (not in git). Also names the exercise in the set panel and moves the body-weight message into it. After F10, on its own branch |
| P71 | A merge reads and compares cloud documents starting on the main thread | Sync | Open | F10 review | Move parsing and comparing off it, and time a merge of a few hundred workouts |
| P72 | The cloud parser can't read a new field as optional | Sync | Open | F10 review | Add an "absent means default" reader, with a test for unknown fields inside `sets[]`. Needed by F13 and F15. F15 should raise `DOCUMENT_FORMAT` |
| P73 | A corrected built-in share changes a document without a mark | Sync | Open | F10 review | Do before the bundled list changes (version 2), or a new phone can get the old value |
| P74 | Five repositories repeat the same `sync.mark(...)` call | Data | Open | F10 review | One shared helper |
| P75 | `AccountRepository` mixes sign-in, deletion and merge scheduling | Accounts | Open | F10 review | Move the scheduling out |
