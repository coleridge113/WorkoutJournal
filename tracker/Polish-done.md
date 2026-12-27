# Polish done

| ID | Issue | Status | Outcome |
|---|---|---|---|
| P01 | Tabs were listed twice, in `AppShell.kt` and `TabBar.kt` | Fixed | One `TopTab` list in `TabKeys.kt`; a tab without a screen no longer compiles. |
| P02 | The space under each screen didn't follow the tab bar's margin | Fixed | `TabBarMargin` and `TabBarClearance` sit with the bar in `TabBar.kt`; `AppShell` and `EmptyTab` use them. |
| P03 | The splash rebuilt its text style and font on every animation frame | Fixed | Plate colors are read in a `graphicsLayer` block, so the animation no longer recomposes; the `TextStyle` stayed where it is. |
| P04 | Two redundant icon files | Fixed | `ic_launcher_round.xml`, `android:roundIcon` and `ic_launcher_background.xml` removed; the adaptive icon uses `@color/black`. |
| P05 | Logo coordinates copied across five drawables with no named source | Fixed | Each of the five has a comment naming `docs/design/logo.svg`; the monochrome one also says its page lines are cut-outs. |
| P10 | The seeder read and parsed the list on the caller's thread | Fixed | `seed()` switches to `Dispatchers.IO` itself; a test checks the list is read off the caller's thread. |
| P11 | Logged-set order rested on SQLite's `rowid` | Fixed | `logged_set.sequence`, added by the version 2 migration (F04). |
| P07 | A later fix to a built-in exercise's share never reaches a phone that already has the list, because the seeder only adds. Decide how corrections arrive without touching the user's edits. | Fixed | The list has a version; a changed one can correct a share the user left alone. No corrections shipped: `main` never had a wrong value (PR #7). |
| P08 | Every launch parses `exercises.json` and tries to insert all 657 entries. Skip it when the list hasn't changed. | Fixed | The list is read only when its version changes (PR #7). |
| P09 | Small database cleanups: drop the indexes on `logged_set.workoutId` and `playlist_exercise.playlistId` (the unique indexes already start with them) in the next migration, and query a workout's sets per exercise instead of filtering in `WorkoutRepository`. | Fixed | Indexes dropped in F04; sets are now queried per exercise (PR #7). |
| P13 | `save()` is written twice (`PickerViewModel`, `PlaylistViewModel`), and so is the name-error text (`NameDialog`, `OwnExerciseSheet`). | Fixed | One `save` helper and one name-error text (PR #7). |
| P14 | `FirstPlaylist` rewrites `SaveFailed` and repeats `MuscleChip`'s colors; no caller passes `ScreenColumn`'s `bottomPadding`. | Fixed | `SaveFailed` and the chip colors are shared; `bottomPadding` removed (PR #7). |
| P15 | `PlaylistDao` and `RotationDao` import models from `data`, which imports `data.db`. Move the row models to break the cycle. | Fixed | `PlaylistSummary` and `RotationEntry` moved to `domain` (PR #7). |
| P18 | Remove `WorkoutRepository.preFill`; only tests call it. | Fixed | Removed (PR #7). |
| P19 | "Open workout with no sets" is worked out in three places; put it in one. | Fixed | One `WorkoutDao.hasSets` (PR #7). |
| P20 | `addExercises` and `addToPlaylist` write the same add-exercises code twice. | Fixed | One `appendNew` for both lists (PR #7). |
