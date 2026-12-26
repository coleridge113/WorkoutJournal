# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P01 | Tabs are listed twice, in `AppShell.kt` and `TabBar.kt`; one added only to the bar would crash when tapped. Use one shared list. | Navigation | Open | F01 review | – |
| P02 | The space under each screen (`TabBarClearance` in `EmptyTab.kt`) depends on the bar's 20 dp margin in `AppShell.kt`, but nothing links them. Share both values. | UI | Open | F01 review | Do before F03 adds real screens |
| P03 | The splash rebuilds its text style and font on every animation frame: `SplashHost.kt` reads the plate colors during composition. Read them at draw time and move the name's `TextStyle` out of that path. | Splash | Open | F12 review | Nothing looks wrong today |
| P04 | Two redundant icon files: `ic_launcher_round.xml` is identical to `ic_launcher.xml` (drop it and `android:roundIcon`), and `ic_launcher_background.xml` can be `@color/black`. | Icon | Open | F12 review | – |
| P05 | The logo's coordinates are copied across five drawables. Add a comment in each naming `docs/design/logo.svg` as the source. | Icon, splash | Open | F12 review | – |
| P06 | `SettingsDao.save` replaces the whole row, so a screen holding an old copy could undo a rotation move. Add single-column updates for body weight, rest and unit, as `moveMarker` does. | Data | Open | F02 review | Do before F09 |
| P07 | A later fix to a built-in exercise's share never reaches a phone that already has the list, because the seeder only adds. Decide how corrections arrive without touching the user's edits. | Exercises | Open | F02 review | Decided 2026-12-26: give the list a version; on a new one, add entries and correct a share only if the saved one still matches what the old list shipped. Do with P08, before real logging. |
| P08 | Every launch parses `exercises.json` and tries to insert all 657 entries. Skip it when the list hasn't changed. | Startup | Open | F02 review | – |
| P09 | Small database cleanups: drop the indexes on `logged_set.workoutId` and `playlist_exercise.playlistId` (the unique indexes already start with them) in the next migration, and query a workout's sets per exercise instead of filtering in `WorkoutRepository`. | Data | Open | F02 review | The index part needs a migration |
