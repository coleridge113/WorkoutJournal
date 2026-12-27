# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P43 | `lastFinished` / `FinishedSummary` is read only to know whether any workout was finished | Data | Open | F06 review | Replace with an "ever finished" query; drop the unused name and volume (`HomeSource.readCard`) |
| P44 | `MonthPage.totalGrams` copies `grid.totalGrams` | Home | Open | F06 review | Keep one |
| P45 | The heatmap's 6 dp gap is written in two files | UI | Open | F06 review | `GAP` in `MonthHeatmap.kt` and `WeekdayLetters` in `HeatKey.kt`; share it so letters stay over their columns |
| P46 | The large total's text style is defined on both Home and Finish | UI | Open | F06 review | One shared style that takes a size |
| P47 | Three small review findings on Home | Home | Open | F06 review | With a failed card read, today says "Nothing logged yet" despite an unfinished workout (`HomeViewModel`, `openOn = null`); a second failed **Try again** changes nothing on screen; `PlaylistsViewModelTest` setup still emits `lastFinished` |
