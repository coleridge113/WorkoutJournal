# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P01 | Tabs are listed twice, in `AppShell.kt` and `TabBar.kt`; one added only to the bar would crash when tapped. Use one shared list. | Navigation | Open | F01 review | – |
| P02 | The space under each screen (`TabBarClearance` in `EmptyTab.kt`) depends on the bar's 20 dp margin in `AppShell.kt`, but nothing links them. Share both values. | UI | Open | F01 review | Do before F03 adds real screens |
