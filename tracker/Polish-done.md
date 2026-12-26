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
