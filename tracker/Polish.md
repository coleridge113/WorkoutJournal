# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P01 | Tabs are listed twice, in `AppShell.kt` and `TabBar.kt`; one added only to the bar would crash when tapped. Use one shared list. | Navigation | Open | F01 review | – |
| P02 | The space under each screen (`TabBarClearance` in `EmptyTab.kt`) depends on the bar's 20 dp margin in `AppShell.kt`, but nothing links them. Share both values. | UI | Open | F01 review | Do before F03 adds real screens |
| P03 | The splash rebuilds its text style and font on every animation frame: `SplashHost.kt` reads the plate colors during composition. Read them at draw time and move the name's `TextStyle` out of that path. | Splash | Open | F12 review | Nothing looks wrong today |
| P04 | Two redundant icon files: `ic_launcher_round.xml` is identical to `ic_launcher.xml` (drop it and `android:roundIcon`), and `ic_launcher_background.xml` can be `@color/black`. | Icon | Open | F12 review | – |
| P05 | The logo's coordinates are copied across five drawables. Add a comment in each naming `docs/design/logo.svg` as the source. | Icon, splash | Open | F12 review | – |
