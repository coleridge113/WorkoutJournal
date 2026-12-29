# Workout Journal

A personal weightlifting log for Android (package `com.luna.workoutjournal`, Kotlin + Jetpack Compose, JDK 21). Tracker in `tracker/`; Freya playbook applies (global rules).

## Checks
Must pass before every commit:
- Format: `./gradlew spotlessCheck` (fix with `./gradlew spotlessApply`).
- Lint: `./gradlew lintDebug`
- Tests: `./gradlew testDebugUnitTest` (single test: `./gradlew testDebugUnitTest --tests "*ClassName.testName"`)
- Build: `./gradlew assembleDebug`

When `firestore.rules` changes, also run (local emulator only; not one of the pre-commit checks): `firebase emulators:exec --only firestore --project demo-workoutjournal "$(command -v node) --test firestore-tests/rules.test.mjs"`

## Try it
- Agent: `Workout_Test` emulator (`~/Library/Android/sdk/emulator/emulator -avd Workout_Test`), then `ANDROID_SERIAL=emulator-5554 ./gradlew installDebug` (serial from `adb devices`). `.freya/guard` blocks any install or `adb` command that doesn't name an emulator.
- User: tries changes on their own phone.
- Release: `./gradlew installRelease`, signed with the user's key (`~/keys/`, password in `~/.gradle/gradle.properties`; read neither). Without the password it builds unsigned. The phone holds real data: never uninstall the app from it or install on it.

## Boundaries
- Never touch: `local.properties`, `google-services.json`, keystores.
- Ask first: pushes, Room or Firestore schema changes, new dependencies, releases.
- A Room schema change comes with a new database version, a migration and a test of it. The database is never wiped instead.

## Paths
- Tracker: `tracker/`
- Specs: `docs/specs/` · Plans: `docs/plans/`
- Design: `docs/design/APP_FLOW.md` holds the behavior rules and test examples; `screens/` and `screenshots/` hold the look. Where they differ, `APP_FLOW.md` wins.
- Worktrees: work in place on a feature branch (gitignored files are needed to build).

## Architecture
The target for the rebuild (F01 on). Follows Google's recommendations: https://developer.android.com/topic/architecture/recommendations. One module; layers are packages.
- UI: Compose screens, one ViewModel per screen exposing a single `uiState: StateFlow`, collected with `collectAsStateWithLifecycle`.
- No events from ViewModel to UI (no navigation `Channel`). Taps that only navigate call the navigator directly; results become state.
- Text size is fixed at 100% (`MainActivity`), so don't design or test for larger text.
- Domain: plain Kotlin, no Android imports. Use cases only for shared or complex rules (volume, heat level, rotation, pre-fill); otherwise a ViewModel calls the repository.
- Data: repositories over Room 3 (`androidx.room3`, KSP). Room is the source of truth; every screen reads from it. Firestore is a copy behind the same repositories, written only when signed in (F10).
- Injection: Koin, constructor injection, with a test that verifies the graph.
- Navigation 3: one saved back stack per tab, after Google's `multiplestacks` recipe (github.com/android/nav3-recipes); back from another tab returns to Home. ViewModels are scoped to their entry. Workout, Finish, Playlist detail and Edit rotation hide the tab bar.
- Tests: hand-written fakes, no mocking library.
- Every record's id is a UUID. Weights are `Long` grams everywhere; convert to kg or lbs only in the UI.
- Export the Room schema from version 1 so migrations can be tested.

## Gotchas
- Android 12+ fades its own splash out over the app's first frames, even with a transparent icon, hiding about 200 ms of an opening animation. `splashScreen.setOnExitAnimationListener { it.remove() }` stops it.
- Local database tests run on a stub `android.database.SQLException` that has no message, so Room's `@Upsert` (which reads it) fails on the second save. Use `@Insert(onConflict = REPLACE)` or `IGNORE` where that is safe.
- A tall `AlertDialog` with a text field is pushed under the keyboard, buttons and all. Use `decorFitsSystemWindows = false` with `safeDrawingPadding()`, and keep the title inside the scrolling part (see `ShareQuestion.kt`).
- Navigation 3 (1.2.2) drops a popped page as soon as a back swipe is released, so it has no exit animation. Pushed pages take the swipe over with a `BackHandler` (`PushedPage` in `AppShell.kt`).
- `./gradlew installRelease` installs on every connected device, and fails on an emulator holding a debug build (signature mismatch). Set `ANDROID_SERIAL` to the phone on the same line.
- Room moves a write to its own thread before it queues for the database, so two writes started in turn can land reversed. Where order matters, take a `Mutex` first (`PlaylistRepository.reorder`).
- To test a restore after Android kills the app on the emulator, launch it as the icon does (`am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER`). A plain `am start -n` stacks a second activity, and nothing restores.
- To move the emulator's date (`adb shell date` is refused on `Workout_Test`): `adb shell settings put global auto_time 0`, then `adb shell cmd alarm set-time <epoch millis>`. Turn auto time back on afterwards.
- `rememberTextFieldState` in a dialog whose view model state doesn't survive a kill restores into the next dialog. Use `remember(id) { TextFieldState(...) }` (see `NoteDialog.kt`).
- After a deliberate schema break, `git checkout app/schemas` isn't enough: the next build rewrites the JSON from stale output. Run `./gradlew clean`, then build with `--no-build-cache`.
- `adb exec-in run-as <pkg> sh -c 'cat > file'` can leave no file and report nothing; restoring a database that way opened the app on an empty one. Use `adb push` to `/data/local/tmp`, `run-as <pkg> cp`, and compare checksums before launching.
- Each theme text style's family holds one weight of the variable font, so a bold `SpanStyle` shows no bold. Give the span `archivo(700, 100f)` too.
- `NumberField` keeps the `onType` it had when the box was tapped, so it must not read a value that changes while typing. Wrap such a value in `rememberUpdatedState` (see `BarChoices` in `PerSide.kt`).
