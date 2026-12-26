## >>> WHERE WE LEFT OFF (2026-12-26) <<<
Branch: feat/clean-slate
State: all tasks done, checks green (10 tests).
Notes: `compileSdk` is 37.1, not 37 (Compose BOM 2026.12.00 requires it). Emulator checks passed: back from History and on Home, "Don't keep activities", process death, largest text, wide window.
NEXT: try the tab animation on a phone (added after the trial), then merge PR #1.

# Clean slate plan
Spec: [clean slate design](../specs/2026-12-26-clean-slate-design.md). Execution: main session.

Every task is one commit. From task 2 on, all four checks in `CLAUDE.md` must pass; in task 1, all but Format.

## Task 1: Remove the old app and move to current versions
Files:
- Delete: everything under `app/src/main/java/com/luna/workoutjournal/` except `MainActivity.kt`; `app/src/test/.../ExampleUnitTest.kt`; `app/src/androidTest/`
- Modify: `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/wrapper/*`, `AndroidManifest.xml`, `res/values/strings.xml` (keep `app_name` only), `res/values/colors.xml` (keep black and white), `MainActivity.kt`, `tracker/Spec.md`

Do:
- Versions: Kotlin 2.5.0, AGP 9.4.1, Gradle 9.6.0 (with its published SHA-256), Compose BOM 2026.12.00, Navigation 3 1.2.2, `lifecycle-viewmodel-navigation3` 2.11.1, serialization core 1.13.0. Move core-ktx, activity-compose and lifecycle to their newest stable. JDK stays 21, `compileSdk` 37, `targetSdk` 36. `minSdk` becomes 26.
- Keep only: core-ktx, activity-compose, lifecycle-runtime-compose, Compose (ui, ui-graphics, tooling, tooling-preview, material3), Navigation 3 runtime and ui, lifecycle-viewmodel-navigation3, serialization core and its plugin, JUnit. Remove the rest from both the build file and the catalog, including KSP, Koin and `testInstrumentationRunner`.
- Remove `android:name` (the Application class) from the manifest. `MainActivity` shows an empty black screen for now.
- Don't touch: `applicationId`, `namespace`, launcher icons, `allowBackup`, the backup XML files, `local.properties`.
- **Throwaway Room check, never committed.** First commit the clean build. Then add KSP 2.3.16, `androidx.room3` 3.0.3 (plugin, runtime, compiler) and `androidx.sqlite:sqlite-bundled` 2.7.1, with `room3 { schemaDirectory("$projectDir/schemas") }`. Declare one entity with a UUID text id and a `Long`, a DAO with `suspend` functions, and a database using `BundledSQLiteDriver`. Insert and read back a row from `MainActivity` on `Preset_Test` and log it. Note the debug APK size before and after.
- If the versions clash, lower Kotlin first (with a KSP that matches), then KSP. Amend the clean build to the working set.
- Remove the check by restoring only the files it changed and deleting only the files it added. Record the result in `tracker/Spec.md` section 4: working versions, size added, anything surprising. Amend it into this task's commit (not pushed yet).

Tests: none; no logic.
Done when: the app installs on `Preset_Test` and shows black; the row was read back; `git grep -iE "room3|ksp|koin|retrofit" -- app gradle build.gradle.kts` finds nothing.
Review: no

## Task 2: Formatter
Files: modify `gradle/libs.versions.toml`, `build.gradle.kts`, `CLAUDE.md`; create `.editorconfig`, `.freya/pre-commit` (executable)
Do:
- Spotless 8.12.0 with ktlint 1.8.0. Copy the `ktlintRules` map, `spotless` block, `.editorconfig` and pre-commit script from `~/dev/personal/budget/android` (`build.gradle.kts`, `.editorconfig`, `.freya/pre-commit`). Don't copy its `buildscript` block.
- Run `./gradlew spotlessApply`.
- In `CLAUDE.md` Checks, delete "Not set up until F01."

Tests: none.
Done when: `spotlessCheck` passes, and fails on a deliberately badly indented line (then undone).
Review: no

## Task 3: Theme and typeface
Files:
- Create: `ui/theme/Color.kt`, `ui/theme/Type.kt`, `ui/theme/Theme.kt`, `app/src/main/res/font/archivo.ttf`, `docs/licenses/Archivo-OFL.txt`
- Modify: `res/values/themes.xml`, `MainActivity.kt`

Do:
- Font: `Archivo[wdth,wght].ttf` and `OFL.txt` from `github.com/google/fonts`, folder `ofl/archivo`. Rename the font to `archivo.ttf` (resource names must be lowercase, no symbols).
- `archivo(weight: Int, width: Float): FontFamily`, built with `FontVariation.Settings(FontVariation.weight(..), FontVariation.width(..))`.
- Type styles: page title (34 sp, line 44, weight 850, width 115, spacing −0.03 em), body (16/22, 400), secondary (14/20, 400), tab label (15 sp, 700). Numbers use `fontFeatureSettings = "tnum"`. Add other sizes when a screen needs them.
- `WorkoutJournalTheme(content)`: always `darkColorScheme` with the spec's values, no dynamic color, no light scheme. Primary is white, onPrimary black.
- `HeatColors` object: `level1` to `level4`, `newBest`. Not referenced from the color scheme.
- XML theme: parent `android:Theme.Material.NoActionBar`, black `windowBackground`; on Android 12 and later a black `windowSplashScreenBackground` (`values-v31`).
- `enableEdgeToEdge` with `SystemBarStyle.dark(TRANSPARENT)` for both bars.

Tests: none; checked by eye.
Done when: on the emulator in light mode, launch is black throughout, and a temporary "Playlists" title is visibly as wide as in `docs/design/screenshots/Playlists.png`.
Review: no

## Task 4: Tab navigation rules
Files: create `ui/navigation/TabKeys.kt`, `ui/navigation/NavigationState.kt`, `ui/navigation/Navigator.kt`; test `app/src/test/java/com/luna/workoutjournal/ui/navigation/NavigatorTest.kt`

Do:
- `@Serializable data object` keys `HomeKey`, `PlaylistsKey`, `HistoryKey`, each a `NavKey`.
- Follow Google's `multiplestacks` recipe (`NavigationState.kt`, `Navigator.kt` in `github.com/android/nav3-recipes`; Apache 2.0, so keep its copyright header on adapted files): one `rememberNavBackStack` per tab, `toDecoratedEntries` with the saveable-state and ViewModel-store decorators per stack.
- The recipe calls `rememberNavKey`, which isn't defined in those files. Find it in the recipes repo, or save the current tab with an equivalent.
- `class Navigator(state: NavigationState)`: `navigate(key: NavKey)`, `selectTab(tab: NavKey)`, `goBack()`. Drop the recipe's `reselectEvents`; the project uses no event flows. `selectTab` on the current tab trims its stack to the first screen.
- `Navigator` and `NavigationState` must be constructible in a plain unit test, without a composition.

Tests (write first; use a private test key as a deeper screen):
- starts on Home
- selecting another tab shows its first screen
- `navigate` adds to the current tab only
- switching away and back keeps a tab's deeper screen
- selecting the current tab returns it to its first screen; when already there, nothing changes
- back on a deeper screen removes only that screen
- back at the first screen of Playlists or History goes to Home
- back at Home's first screen leaves the state unchanged and never empties the stack

Done when: these tests pass.
Review: no

## Task 5: Tab shell
Files:
- Create: `ui/AppShell.kt`, `ui/components/TabBar.kt`, `ui/components/EmptyTab.kt`, `res/drawable/ic_tab_home.xml`, `ic_tab_playlists.xml`, `ic_tab_history.xml`
- Modify: `MainActivity.kt`, `res/values/strings.xml`, `AndroidManifest.xml`

Do:
- Icons: vector drawables from the SVG paths in the `<nav>` of `docs/design/screens/Main.dc.html` (24 viewport, stroke 2.2, the same caps and joins).
- `TabBar(currentTab, onSelectTab, modifier)`: sizes and colors from the spec and the mockup's `<nav>` (padding 6, gap 4, outer radius 32, inner radius 26, weights 1.5 / 1 / 1). Use `selectableGroup`, and `selectable` with `Role.Tab`. Every tab has a spoken name, said once: the selected tab's icon has no description because its label is read. Label is one line with an ellipsis.
- `EmptyTab(title, message)`: title marked as a heading, padding 20 at the sides, scrollable, insets applied, bottom space for the bar.
- `AppShell()`: `NavDisplay` with the three entries, `onBack = navigator::goBack`, and the bar on top. Titles and lines exactly as in the spec, from `strings.xml`.
- Manifest: `android:screenOrientation="portrait"` on the activity, with a `tools:ignore` for the lint warning it raises.
- Previews for `TabBar` and `EmptyTab`.

Tests: covered by task 4 and the agent checks in task 6.
Done when: the three tabs match the mockups' title and tab bar on the emulator.
Review: no

## Task 6: Check everything and write the Try-it notes
Files: modify `tracker/Spec.md` (current state, minimum Android version), `tracker/Features.md`, this plan's top block

Do:
- Run all four checks from `CLAUDE.md`.
- On `Preset_Test`, each with a screenshot kept out of the repo:
  - back from History goes to Home; back on Home leaves the app
  - with "Don't keep activities" on, open Playlists, leave and return: still on Playlists (turn the setting off after)
  - largest system text: titles and bar usable
  - a wide window (`adb shell wm size 1600x2560`, then `wm size reset`): nothing broken
- Confirm `applicationId` and the launcher icon files are unchanged against `main`.
- Copy the spec's trial checklist into the "ready to try" message, noting anything seen on the emulator.

Tests: the full suite.
Done when: checks pass, every emulator check has a stated result, and the app is ready for the user's trial.
Review: no
