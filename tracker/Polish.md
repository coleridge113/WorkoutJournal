# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P06 | `SettingsDao.save` replaces the whole row, so a screen holding an old copy could undo a rotation move. Add single-column updates for body weight, rest and unit, as `moveMarker` does. | Data | Open | F02 review | Do before F09. Also create the settings row when the database opens, so each update needn't insert it first. The body-weight part is done (F04) |
| P12 | Small cleanups: unused `core-ktx` dependency; the same fade written twice in `AppShell`; the same SQL in `WorkoutDao.open` and `openFlow`; a private `EaseOut` that Compose already has; the same workout lookup twice in `WorkoutRepository`. | Various | Open | /simplify, 2026-12-26 | Keep `core-ktx`: F04 uses it for notifications |
| P16 | Two unverified points: order saves have no queue, so two drags milliseconds apart might land reversed; and nobody has checked that the shrunk release build restores navigation after Android kills the app. | Playlists | Open | F03 review | Stress-test against a real database; on the emulator, open the picker, `adb shell am kill`, reopen. |
| P17 | A skipped or undone rest comes back if Android kills the app and it is reopened within the rest length: nothing about the skip is saved (`WorkoutViewModel.resumeRest`). | Workout | Open | F04 review | – |
| P21 | Split `WorkoutViewModel.kt` (about 800 lines; corrections and body weight can move out), and move the today's-list tests out of `WorkoutRepositoryTest`. | Workout | Open | F04 review | – |
| P22 | Unreproduced: tap the down arrow, then Resume on Home during the slide; the reused screen may ignore Back, Log and Finish. Try with animations slowed. | Workout | Open | F04 review | – |
| P23 | `appendNew` takes unnamed `Pair<String, Int>` entries, and it and `saveAnsweredShares` serve both lists from `ExerciseRepository.kt`. Name the type and move them to their own file. | Data | Open | PR #7 review | – |
| P24 | Shared pieces sit in screen files: `SaveFailed` (`PlaylistScreen.kt`), `chipColors` (`PickerScreen.kt`), `nameError` (`NameDialog.kt`). Move them to a shared components file. | Playlists | Open | PR #7 review | – |
| P25 | Five files each define their own English date formatter with the same comment (`PlaylistsScreen`, `FinishScreen`, `HeatSquares`, `MonthHeatmap`, `WorkoutDialogs`). Share one set. | UI | Open | F05 review | – |
| P26 | `PlaylistRecord.count` is read only by tests. Remove it. | Domain | Open | F05 review | – |
| P27 | `FinishScreen` imports `formatKg` from `ui.playlists`. Move it beside `volumeKgText`. | UI | Open | F05 review | – |
| P28 | `PlaylistViewModelTest` and `PlaylistsViewModelTest` have the same `record(count)` helper. Share it. | Tests | Open | F05 review | – |
