# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P43 | `lastFinished` / `FinishedSummary` is read only to know whether any workout was finished | Data | Open | F06 review | Replace with an "ever finished" query; drop the unused name and volume (`HomeSource.readCard`) |
| P44 | `MonthPage.totalGrams` copies `grid.totalGrams` | Home | Open | F06 review | Keep one |
| P45 | The heatmap's 6 dp gap is written in two files | UI | Open | F06 review | `GAP` in `MonthHeatmap.kt` and `WeekdayLetters` in `HeatKey.kt`; share it so letters stay over their columns |
| P46 | The large total's text style is defined on both Home and Finish | UI | Open | F06 review | One shared style that takes a size |
| P47 | Three small review findings on Home | Home | Open | F06 review | With a failed card read, today says "Nothing logged yet" despite an unfinished workout (`HomeViewModel`, `openOn = null`); a second failed **Try again** changes nothing on screen; `PlaylistsViewModelTest` setup still emits `lastFinished` |
| P48 | Two weak or missing tests, and a fake that loses repeats | Tests | Open | F07 review | `adding after a removal in the middle still goes last` (`PlaylistRepositoryTest`) should remove two places first; no test gives the Playlists tab an empty rotation; `FakePlaylistRepository` `create` and `delete` reset `showRotation` |
| P49 | The rotation and playlist pages duplicate their reorder code | UI | Open | F07 review | Drag order handling in `RotationViewModel` and `PlaylistViewModel`; drag handle, lift and "Move up/down" actions in `RotationScreen` and `PlaylistScreen` |
| P50 | Repeated write steps in the data layer | Data | Open | F07 review | The position-writing loop in `reorder` and `reorderRotation`; "work out next, move the marker" in `removeFromRotation`, `delete` and `moveRotationOn` (`WorkoutRepository`) |
| P51 | The rotation page imports `save` from the playlists package | UI | Open | F07 review | Move `ui/playlists/Save.kt` somewhere shared |
| P52 | History repeats the tab screen padding | UI | Open | F08 review | `HistoryScreen.Page` copies the insets and padding of `ScreenColumn`; share them so titles stay aligned across tabs |
| P53 | The comparison wording is mapped twice | UI | Open | F08 review | `compared()` in `WorkoutRows.kt` and `doneNote()` in `DayDetails.kt` map `ResultLine` to the same three strings |
| P54 | `finishedByPlaylist()` has a misleading name | Data | Open | F08 review | It returns every finished workout, newest first; used by `records` and `history` (`ResultRepository`) |
| P55 | History keeps reading while its tab isn't showing | Data | Open | F08 review | `SharingStarted.Lazily` in `HistoryViewModel` re-runs the lifts query after every logged set; try `WhileSubscribed` |
| P56 | Two orders for workouts with the same start time | Data | Open | F08 review | `recentLiftSets` treats the lower id as latest, `liftTrend` the higher |
