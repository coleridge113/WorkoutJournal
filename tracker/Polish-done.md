# Polish done

| ID | Issue | Status | Outcome |
|---|---|---|---|
| P01 | Tabs were listed twice, in `AppShell.kt` and `TabBar.kt` | Fixed | One `TopTab` list in `TabKeys.kt`; a tab without a screen no longer compiles. |
| P02 | The space under each screen didn't follow the tab bar's margin | Fixed | `TabBarMargin` and `TabBarClearance` sit with the bar in `TabBar.kt`; `AppShell` and `EmptyTab` use them. |
| P03 | The splash rebuilt its text style and font on every animation frame | Fixed | Plate colors are read in a `graphicsLayer` block, so the animation no longer recomposes; the `TextStyle` stayed where it is. |
