# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P06 | `SettingsDao.save` replaces the whole row, so a screen holding an old copy could undo a rotation move. Add single-column updates for body weight, rest and unit, as `moveMarker` does. | Data | Open | F02 review | Do before F09. Also create the settings row when the database opens, so each update needn't insert it first. The body-weight part is in F04 task 4 |
| P07 | A later fix to a built-in exercise's share never reaches a phone that already has the list, because the seeder only adds. Decide how corrections arrive without touching the user's edits. | Exercises | Open | F02 review | Decided 2026-12-26: give the list a version; on a new one, add entries and correct a share only if the saved one still matches what the old list shipped. Do with P08, before real logging. Can use `settings.exerciseListVersion`, added by F04 |
| P08 | Every launch parses `exercises.json` and tries to insert all 657 entries. Skip it when the list hasn't changed. | Startup | Open | F02 review | – |
| P09 | Small database cleanups: drop the indexes on `logged_set.workoutId` and `playlist_exercise.playlistId` (the unique indexes already start with them) in the next migration, and query a workout's sets per exercise instead of filtering in `WorkoutRepository`. | Data | Open | F02 review | The index part needs a migration. The index part is in F04 task 1 |
| P11 | Logged-set order, which undo relies on, rests on SQLite's `rowid`; a table rebuild or restore could change it. Add a per-workout sequence column. | Data | Open | /simplify, 2026-12-26 | Schema change: ask first. Cheapest before F04. In F04 task 1 |
| P12 | Small cleanups: unused `core-ktx` dependency; the same fade written twice in `AppShell`; the same SQL in `WorkoutDao.open` and `openFlow`; a private `EaseOut` that Compose already has; the same workout lookup twice in `WorkoutRepository`. | Various | Open | /simplify, 2026-12-26 | Keep `core-ktx`: F04 uses it for notifications |
| P13 | `save()` is written twice (`PickerViewModel`, `PlaylistViewModel`), and so is the name-error text (`NameDialog`, `OwnExerciseSheet`). | Playlists | Open | F03 review | – |
| P14 | `FirstPlaylist` rewrites `SaveFailed` and repeats `MuscleChip`'s colors; no caller passes `ScreenColumn`'s `bottomPadding`. | Playlists | Open | F03 review | – |
| P15 | `PlaylistDao` and `RotationDao` import models from `data`, which imports `data.db`. Move the row models to break the cycle. | Data | Open | F03 review | – |
| P16 | Two unverified points: order saves have no queue, so two drags milliseconds apart might land reversed; and nobody has checked that the shrunk release build restores navigation after Android kills the app. | Playlists | Open | F03 review | Stress-test against a real database; on the emulator, open the picker, `adb shell am kill`, reopen. |
